package org.agmas.noellesroles.game.roles.neutral.chara;

import io.wifi.starrailexpress.cca.SREGameRoundEndComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import java.util.*;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaPackets.*;

public final class CharaArchiveSavedData extends SavedData {
    private static final Factory<CharaArchiveSavedData> FACTORY = new Factory<>(
            () -> new CharaArchiveSavedData(new CompoundTag()), (tag, lookup) -> new CharaArchiveSavedData(tag), null);
    private final CompoundTag root;
    private final CompoundTag players;
    // 签约资格只属于当前连接和本次结算，不随存档恢复。
    private final Set<UUID> offers = new HashSet<>();
    private final Map<UUID, UUID> opponents = new HashMap<>();

    private CharaArchiveSavedData(CompoundTag tag) {
        root = tag;
        players = tag.getCompound("players");
        root.put("players", players);
    }

    public static CharaArchiveSavedData get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(FACTORY, "noellesroles_chara_archive");
    }

    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider lookup) {
        return tag.merge(root);
    }

    public boolean lastRoundErased() { return root.getBoolean("lastRoundErased"); }
    public String lastEraserName() { return root.getString("lastEraserName"); }
    public long lastErasedAt() { return root.getLong("lastErasedAt"); }

    CompoundTag profile(UUID id) {
        String key = id.toString();
        if (!players.contains(key)) players.put(key, new CompoundTag());
        return players.getCompound(key);
    }

    void sync(ServerPlayer p, SyncReason reason) {
        var source = profile(p.getUUID());
        var tag = new CompoundTag();
        for (String key : source.getAllKeys()) {
            if (!key.equals("victims") && !key.equals("pendingNemesis")) tag.put(key, source.get(key).copy());
        }
        tag.putBoolean("lastRoundErased", lastRoundErased());
        ServerPlayNetworking.send(p, new CharaArchiveSyncS2C(tag, reason));
        var d = CharaRole.data(p);
        if (d != null) d.soulless = tag.getBoolean("soulless");
    }

    void start(ServerPlayer p) {
        UUID id = p.getUUID();
        offers.remove(id);
        opponents.remove(id);
        var tag = profile(id);
        if (tag.getBoolean("pendingNemesis") && tag.hasUUID("lastNemesisUuid")) opponents.put(id, tag.getUUID("lastNemesisUuid"));
        tag.remove("pendingNemesis");
        setDirty();
        sync(p, SyncReason.START);
    }

    void disconnect(UUID id) { offers.remove(id); }

    boolean nemesis(ServerPlayer p, UUID other) {
        return other.equals(opponents.get(p.getUUID()));
    }

    void killed(ServerPlayer victim, ServerPlayer killer) {
        var v = profile(victim.getUUID());
        v.putBoolean("pendingNemesis", true);
        v.putUUID("lastNemesisUuid", killer.getUUID());
        v.putString("lastNemesisName", killer.getScoreboardName());
        var k = profile(killer.getUUID());
        k.putInt("killedCharaCount", k.getInt("killedCharaCount") + 1);
        setDirty();
        sync(victim, SyncReason.UPDATE);
        sync(killer, SyncReason.UPDATE);
    }

    void finish(ServerLevel level, SREGameWorldComponent game) {
        var end = SREGameRoundEndComponent.KEY.get(level);
        boolean erased = end.getWinStatus() == GameUtils.WinStatus.CUSTOM && "chara".equals(end.CustomWinnerID)
                && end.CustomWinnerPlayers.size() == 1;
        root.putBoolean("lastRoundErased", erased);
        setDirty();
        if (!erased) {
            CharaRole.each(level, p -> sync(p, SyncReason.UPDATE));
            return;
        }
        UUID id = end.CustomWinnerPlayers.getFirst();
        var winner = level.getPlayerByUUID(id);
        root.putString("lastEraserName", winner == null ? id.toString() : winner.getScoreboardName());
        root.putLong("lastErasedAt", System.currentTimeMillis());
        var tag = profile(id);
        tag.putInt("erasedCount", tag.getInt("erasedCount") + 1);
        var victims = tag.getCompound("victims");
        for (UUID other : game.getRoles().keySet()) {
            if (id.equals(other)) continue;
            var v = profile(other);
            v.putInt("victimErasedCount", v.getInt("victimErasedCount") + 1);
            String key = other.toString();
            victims.putInt(key, victims.getInt(key) + 1);
        }
        tag.put("victims", victims);
        offers.add(id);
        CharaRole.each(level, p -> sync(p, p.getUUID().equals(id) ? SyncReason.OFFER : SyncReason.UPDATE));
    }

    void request(ServerPlayer p, SoulAction action) {
        UUID id = p.getUUID();
        if (action == SoulAction.ACCEPT && !offers.remove(id)) return;
        if (action == SoulAction.MISSING) {
            var tag = profile(id);
            if (!tag.getBoolean("soulless")) return;
            tag.putLong("lastTauntAt", System.currentTimeMillis());
            CharaRole.sound(p, CharaSounds.TXT_CHARA);
            narrate(p, "missing", p.getScoreboardName());
        }
        setSoul(p, action == SoulAction.ACCEPT);
    }

    void setSoul(ServerPlayer p, boolean value) {
        offers.remove(p.getUUID());
        var tag = profile(p.getUUID());
        tag.putBoolean("soulless", value);
        tag.putLong("soulAcceptedAt", value ? System.currentTimeMillis() : 0);
        setDirty();
        sync(p, value ? SyncReason.WRITE : SyncReason.DELETE);
    }

    private static void narrate(ServerPlayer p, String key, String name) {
        CharaRole.sound(p, CharaSounds.ENCOUNTER);
        p.sendSystemMessage(Component.translatable("message.noellesroles.chara." + key, name)
                .withStyle(ChatFormatting.RED));
    }

    private static void mark(ServerPlayer viewer, ServerPlayer target) {
        var tag = new CompoundTag();
        tag.putString("nemesis", target.getScoreboardName());
        ServerPlayNetworking.send(viewer, new State(tag));
    }

    void encounter(ServerPlayer p, CharaRoleData d) {
        var victims = profile(p.getUUID()).getCompound("victims");
        CharaRole.each(p.serverLevel(), other -> {
            UUID id = other.getUUID();
            if (other == p || d.met.contains(id) || p.distanceToSqr(other) > 196
                    || !GameUtils.isPlayerAliveAndSurvival(other)) return;
            boolean rival = nemesis(p, id);
            if (!rival && (victims.getInt(id.toString()) < 2 || p.tickCount < d.nextMemory)) return;
            d.met.add(id);
            if (rival) {
                mark(p, other);
                mark(other, p);
            } else d.nextMemory = p.tickCount + 120;
            d.narrate(p, rival ? "nemesis" : "memory", other.getScoreboardName());
            narrate(other, rival ? "rival" : "remember", p.getScoreboardName());
        });
    }
}
