package io.wifi.starrailexpress.backpack;

import io.wifi.starrailexpress.network.CardTradePayload.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.Util;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.*;

/** 在线换卡。所有申请仅在服务端主线程维护，发出时不扣卡，关闭界面不撤单。 */
public final class CardTradeService {
    private static final int MAX_PENDING = 12;
    private static final long LIFETIME_MS = 300_000L;
    private static final Map<UUID, Trade> pending = new LinkedHashMap<>();
    private static final Map<UUID, Notice> latest = new HashMap<>();
    private static final Map<UUID, Long> lastSend = new HashMap<>();

    private record Notice(Result result, String peer) {}

    private record Trade(UUID id, UUID sender, UUID receiver, TradeCard give, TradeCard take, long expires) {
        boolean involves(UUID player) {
            return sender.equals(player) || receiver.equals(player);
        }

        UUID other(UUID player) {
            return sender.equals(player) ? receiver : sender;
        }
    }

    private CardTradeService() {}

    public static void register() {
        ServerPlayNetworking.registerGlobalReceiver(Request.ID, (request, context) ->
                context.server().execute(() -> handle(context.server(), context.player(), request)));
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (!pending.isEmpty() && server.getTickCount() % 20 == 0) clearClosed(server, null);
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            UUID id = handler.getPlayer().getUUID();
            clearClosed(server, id);
            latest.remove(id);
            lastSend.remove(id);
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            pending.clear();
            latest.clear();
            lastSend.clear();
        });
    }

    private static void handle(MinecraftServer server, ServerPlayer player, Request request) {
        UUID actor = player.getUUID();
        if (server.getPlayerList().getPlayer(actor) != player) return;
        if (request.action() == Action.QUERY) {
            sync(player, Result.NONE, "");
            return;
        }
        if (request.action() == Action.SEND) {
            propose(server, player, request);
            return;
        }

        Trade trade = pending.get(request.id());
        if (trade == null || !actor.equals(request.action() == Action.CANCEL ? trade.sender : trade.receiver)) {
            sync(player, Result.INVALID, "");
            return;
        }
        // 客户端只能确认原单，不能改动卡种或代替另一方同意。先摘单，重复确认无效。
        pending.remove(trade.id);
        ServerPlayer peer = server.getPlayerList().getPlayer(trade.other(actor));
        if (peer == null) {
            sync(player, Result.OFFLINE, "");
            return;
        }
        Result result = trade.expires <= Util.getMillis() ? Result.EXPIRED : switch (request.action()) {
            case CANCEL -> Result.CANCELLED;
            case DECLINE -> Result.DECLINED;
            case ACCEPT -> BackpackManager.exchange(peer, player, trade.give, trade.take);
            default -> Result.INVALID;
        };
        sync(player, result, peer.getGameProfile().getName());
        sync(peer, result, player.getGameProfile().getName());
    }

    private static void propose(MinecraftServer server, ServerPlayer sender, Request request) {
        UUID from = sender.getUUID();
        UUID to = request.id();
        ServerPlayer target = server.getPlayerList().getPlayer(to);
        if (target == null || !ServerPlayNetworking.canSend(target, Snapshot.ID)) {
            sync(sender, Result.OFFLINE, "");
            return;
        }
        if (from.equals(to) || request.give() == request.take()) {
            sync(sender, Result.INVALID, "");
            return;
        }
        long now = Util.getMillis();
        if (now - lastSend.getOrDefault(from, -1000L) < 1000L) {
            sync(sender, Result.BUSY, "");
            return;
        }
        Result check = BackpackManager.checkTrade(sender, request.give(), request.take());
        if (check != Result.NONE) {
            sync(sender, check, "");
            return;
        }
        int sent = 0, received = 0;
        for (Trade trade : pending.values()) {
            if (trade.expires <= now) continue;
            if (trade.involves(from) && trade.involves(to)) {
                sync(sender, Result.DUPLICATE, "");
                return;
            }
            if (trade.sender.equals(from)) sent++;
            if (trade.receiver.equals(to)) received++;
        }
        if (sent >= MAX_PENDING || received >= MAX_PENDING) {
            sync(sender, Result.LIMIT, "");
            return;
        }

        UUID id = UUID.randomUUID();
        pending.put(id, new Trade(id, from, to, request.give(), request.take(), now + LIFETIME_MS));
        lastSend.put(from, now);
        sync(sender, Result.SENT, target.getGameProfile().getName());
        sync(target, Result.NONE, "");
    }

    private static void clearClosed(MinecraftServer server, UUID leaving) {
        long now = Util.getMillis();
        Set<UUID> changed = new HashSet<>();
        pending.values().removeIf(trade -> {
            if (trade.expires > now && !trade.involves(leaving)) return false;
            changed.add(trade.sender);
            changed.add(trade.receiver);
            return true;
        });
        changed.remove(leaving);
        for (UUID id : changed) {
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player != null) sync(player, leaving == null ? Result.EXPIRED : Result.OFFLINE, "");
        }
    }

    private static void sync(ServerPlayer viewer, Result result, String name) {
        UUID id = viewer.getUUID();
        if (result != Result.NONE) latest.put(id, new Notice(result, name));
        Notice notice = latest.getOrDefault(id, new Notice(Result.NONE, ""));
        List<Offer> offers = new ArrayList<>();
        long now = Util.getMillis();
        for (Trade trade : pending.values()) {
            if (!trade.involves(id) || trade.expires <= now) continue;
            ServerPlayer peer = viewer.getServer().getPlayerList().getPlayer(trade.other(id));
            if (peer == null) continue;
            boolean incoming = trade.receiver.equals(id);
            offers.add(new Offer(trade.id, peer.getGameProfile().getName(), incoming,
                    incoming ? trade.take : trade.give, incoming ? trade.give : trade.take,
                    (int) ((trade.expires - now + 999) / 1000)));
        }
        ServerPlayNetworking.send(viewer, new Snapshot(offers, notice.result, notice.peer));
    }
}
