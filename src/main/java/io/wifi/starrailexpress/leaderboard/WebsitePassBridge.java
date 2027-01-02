package io.wifi.starrailexpress.leaderboard;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.battlepass.BattlePassConfigManager;
import io.wifi.starrailexpress.battlepass.BattlePassDataManager;
import io.wifi.starrailexpress.battlepass.BattlePassPlayerState;
import io.wifi.starrailexpress.battlepass.GildedVoucherManager;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/** 游戏线程生成只读进度摘要，网络异步执行。签到回执与余额一起保存后再确认。 */
final class WebsitePassBridge {
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(6)).build();
    private static final class Session {
        long due, progressDue;
        boolean busy;
        int credited;
    }
    private static final Map<UUID, Session> sessions = new HashMap<>();
    private static long nextTick, nextWarning;

    static void register() {
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
                sessions.put(handler.getPlayer().getUUID(), new Session()));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
                sessions.remove(handler.getPlayer().getUUID()));
        ServerLifecycleEvents.SERVER_STARTED.register(server ->
                SRE.LOGGER.info("[WebPass] 已加载进服查券与到账回执。"));
        ServerTickEvents.END_SERVER_TICK.register(WebsitePassBridge::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            sessions.clear();
            nextTick = nextWarning = 0;
        });
    }

    private static void tick(MinecraftServer server) {
        long now = System.currentTimeMillis();
        if (now < nextTick) return;
        nextTick = now + 100L;
        SREConfig c = SREConfig.instance();
        if (!c.leaderboardPushEnabled || c.leaderboardPushToken == null || c.leaderboardPushToken.isBlank()) return;
        String base = WebsiteEndpoints.sibling(c.leaderboardPushUrl, "pass/");
        if (!base.startsWith("https://")) { warn(); return; }
        int budget = 3;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            UUID id = player.getUUID();
            Session session = sessions.computeIfAbsent(id, ignored -> new Session());
            if (session.busy || !GildedVoucherManager.readyForWebsite(id)) continue;
            boolean walletOnly = now >= session.due;
            if (!walletOnly && (now < session.progressDue || !BattlePassDataManager.readyForWebsite(id))) continue;
            if (walletOnly) session.due = now + 5000L;
            else session.progressDue = now + 30000L;
            try {
                JsonObject body = snapshot(player, now, walletOnly);
                if (body == null) continue;
                HttpRequest request = HttpRequest.newBuilder(URI.create(base + (walletOnly ? "pending" : "sync")))
                        .timeout(Duration.ofSeconds(12)).header("Content-Type", "application/json")
                        .header("X-Ingest-Token", c.leaderboardPushToken)
                        .POST(HttpRequest.BodyPublishers.ofString(body.toString())).build();
                session.busy = true;
                HTTP.sendAsync(request, HttpResponse.BodyHandlers.ofString()).whenComplete((res, error) ->
                        server.execute(() -> {
                            if (sessions.get(id) != session) return;
                            session.busy = false;
                            if (server.getPlayerList().getPlayer(id) != player) return;
                            try {
                                if (error != null || res.statusCode() != 200) { warn(); return; }
                                JsonObject reply = JsonParser.parseString(res.body()).getAsJsonObject();
                                if (walletOnly) accept(player, body, reply, session);
                                else if (!reply.get("ok").getAsBoolean()) warn();
                            } catch (RuntimeException invalid) { warn(); }
                        }));
            } catch (RuntimeException failure) { session.busy = false; warn(); }
            if (--budget == 0) break;
        }
    }

    private static void warn() {
        long now = System.currentTimeMillis();
        if (now >= nextWarning) {
            nextWarning = now + 300000L;
            SRE.LOGGER.warn("[WebPass] 官网通行证同步失败，将自动重试。请检查服务器时间、HTTPS 和战绩推送设置。");
        }
    }

    private static JsonObject snapshot(ServerPlayer player, long now, boolean walletOnly) {
        var wallet = GildedVoucherManager.getSnapshot(player);
        JsonObject o = new JsonObject();
        o.addProperty("at", now);
        o.addProperty("gameId", player.getGameProfile().getName());
        o.addProperty("uuid", player.getUUID().toString());
        o.addProperty("wallet", wallet.webWallet);
        o.addProperty("receipt", wallet.webCheckInDay);
        o.addProperty("balance", wallet.balance);
        if (walletOnly) return o;
        o.addProperty("progressOnly", true);
        var cfg = BattlePassConfigManager.getActiveSeason();
        var state = BattlePassDataManager.get(player);
        if (cfg == null || !cfg.seasonId.equals(state.seasonId)) return null;
        o.addProperty("season", cfg.title);
        o.addProperty("subtitle", cfg.subtitle);
        o.addProperty("end", cfg.endAt);
        o.addProperty("active", BattlePassConfigManager.getGlobal().enabled && cfg.isActiveWindowAt(now));
        o.addProperty("premium", state.premiumUnlocked);
        o.addProperty("claimable", state.countClaimable(cfg));
        o.addProperty("level", cfg.levelForTotalXp(state.totalSeasonXp));
        o.addProperty("maxLevel", cfg.maxLevel);
        o.addProperty("xp", state.totalSeasonXp);
        o.addProperty("into", cfg.xpIntoCurrentStep(state.totalSeasonXp));
        o.addProperty("step", cfg.xpStepDenominator(state.totalSeasonXp));
        JsonArray tiers = new JsonArray();
        for (int lv = 1; lv <= cfg.maxLevel; lv++) {
            var tier = cfg.getTier(lv);
            JsonObject row = new JsonObject();
            row.addProperty("free", tier == null || tier.free.isEmpty() ? 0 : state.claimedFreeLevels.contains(lv) ? 2 : 1);
            row.addProperty("premium", tier == null || tier.premium.isEmpty() ? 0 : state.claimedPremiumLevels.contains(lv) ? 2 : 1);
            tiers.add(row);
        }
        o.add("tiers", tiers);
        JsonArray tasks = new JsonArray();
        append(tasks, state.dailyQuests, 0);
        append(tasks, state.weeklyQuests, 1);
        append(tasks, state.seasonQuests, 2);
        o.add("tasks", tasks);
        return o;
    }

    private static void append(JsonArray tasks, List<BattlePassPlayerState.QuestProgress> list, int group) {
        for (var q : list) {
            if (tasks.size() >= 120) break;
            JsonObject task = new JsonObject();
            task.addProperty("group", group);
            task.addProperty("name", q.title);
            task.addProperty("progress", q.progress);
            task.addProperty("target", q.target);
            task.addProperty("complete", q.completed);
            task.addProperty("xp", q.rewardXp);
            task.addProperty("vouchers", q.rewardVouchers);
            task.addProperty("coins", q.rewardCoins);
            tasks.add(task);
        }
    }

    private static void accept(ServerPlayer player, JsonObject sent, JsonObject reply, Session session) {
        if (!reply.get("ok").getAsBoolean()) { warn(); return; }
        if (!reply.has("uuid")) { session.due = System.currentTimeMillis() + 30000L; return; }
        for (String field : List.of("gameId", "uuid", "wallet")) {
            if (!sent.get(field).equals(reply.get(field))) return;
        }
        TreeMap<Integer, Integer> grants = new TreeMap<>();
        int today = (int) ((System.currentTimeMillis() + 28800000L) / 86400000L);
        for (var value : reply.getAsJsonArray("grants")) {
            var row = value.getAsJsonObject();
            int day = row.get("day").getAsInt(), amount = row.get("amount").getAsInt();
            if (day <= 0 || day > today || amount < 5 || amount > 10 || grants.put(day, amount) != null) return;
        }
        boolean prepare = reply.get("prepare").getAsBoolean();
        if (!prepare && grants.isEmpty()) {
            session.due = System.currentTimeMillis() + 30000L;
            if (session.credited > 0) {
                player.displayClientMessage(net.minecraft.network.chat.Component.literal(
                        "§6官网签到奖励已到账 +" + session.credited + " 曜金券"), false);
                session.credited = 0;
                session.progressDue = 0;
            }
            return;
        }
        int before = GildedVoucherManager.getBalance(player);
        GildedVoucherManager.applyWebsiteReply(player, sent.get("wallet").getAsString(), prepare, grants);
        int added = GildedVoucherManager.getBalance(player) - before;
        session.credited += added;
        // readyForWebsite blocks the next request until wallet and receipt are saved together.
        if (added > 0 || (prepare && !GildedVoucherManager.getSnapshot(player).webWallet.isEmpty()))
            session.due = 0;
    }

    private WebsitePassBridge() {}
}
