package org.agmas.noellesroles.game.roles.neutral.chara;

import org.agmas.noellesroles.config.NoellesRolesConfig;

import io.wifi.starrailexpress.cca.SREGameRoundEndComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import java.util.*;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaPackets.*;

public final class CharaArchiveSavedData extends SavedData {
    private static final Factory<CharaArchiveSavedData> FACTORY = new Factory<>(
            () -> new CharaArchiveSavedData(new CompoundTag()), (tag, lookup) -> new CharaArchiveSavedData(tag), null);
    private boolean roundHijacked;
    private final CompoundTag root;
    private final CompoundTag players;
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

    public boolean isSoulless(UUID id) { return id != null && players.getCompound(id.toString()).getBoolean("soulless"); }
    public boolean lastRoundErased() { return root.getBoolean("lastRoundErased"); }
    public String lastEraserName() { return root.getString("lastEraserName"); }
    public long lastErasedAt() { return root.getLong("lastErasedAt"); }

    public void resetRoundHijack() { roundHijacked = false; }

    public void recordHijackStart(ServerPlayer player) {
        roundHijacked = true;
        root.putUUID("lastHijackerUuid", player.getUUID());
        root.putString("lastHijackerName", player.getScoreboardName());
        var tag = profile(player.getUUID());
        tag.putInt("hijackCount", tag.getInt("hijackCount") + 1);
        tag.putString("lastHijackOutcome", "");
        tag.putLong("lastHijackAt", System.currentTimeMillis());
        setDirty();
        sync(player, SyncReason.UPDATE);
    }

    public void recordHijackOutcome(ServerPlayer player, String outcome) {
        var tag = profile(player.getUUID());
        tag.putString("lastHijackOutcome", outcome);
        tag.putLong("lastHijackAt", System.currentTimeMillis());
        if ("erase".equals(outcome)) tag.putInt("hijackEraseCount", tag.getInt("hijackEraseCount") + 1);
        setDirty();
        sync(player, SyncReason.UPDATE);
    }
    CompoundTag profile(UUID id) {
        String key = id.toString();
        if (!players.contains(key)) players.put(key, new CompoundTag());
        return players.getCompound(key);
    }

    void sync(ServerPlayer p, SyncReason reason) {
        var source = profile(p.getUUID());
        var tag = new CompoundTag();
        for (String key : source.getAllKeys()) {
            if (!key.equals("victims") && !key.equals("pendingNemesis")
                    && !key.equals("killCounts") && !key.equals("killedByCounts")) tag.put(key, source.get(key).copy());
        }
        tag.putBoolean("lastRoundErased", lastRoundErased());
        tag.putBoolean("lastRoundHijacked", root.getBoolean("lastRoundHijacked"));
        tag.putBoolean("lastHijacker", root.getBoolean("lastRoundHijacked") && root.hasUUID("lastHijackerUuid") && p.getUUID().equals(root.getUUID("lastHijackerUuid")));
        boolean sameEraser = root.hasUUID("lastEraserUuid")
                ? p.getUUID().equals(root.getUUID("lastEraserUuid"))
                : p.getScoreboardName().equals(lastEraserName());
        tag.putBoolean("lastEraser", lastRoundErased() && sameEraser);
        ServerPlayNetworking.send(p, new CharaArchiveSyncS2C(tag, reason));
        var d = CharaRole.data(p);
        if (d != null) d.soulless = d.refugeeHijack || tag.getBoolean("soulless");
    }

    void start(ServerPlayer p) {
        UUID id = p.getUUID();
        opponents.remove(id);
        // 只有本局确实抽中 Chara 时才激活并消耗宿敌记忆，避免普通局白白清空跨局宿敌档案。
        if (CharaRole.data(p) != null) {
            var tag = profile(id);
            if (tag.getBoolean("pendingNemesis") && tag.hasUUID("lastNemesisUuid")) {
                opponents.put(id, tag.getUUID("lastNemesisUuid"));
                tag.remove("pendingNemesis");
                setDirty();
            }
        }
        sync(p, SyncReason.START);
    }

    boolean nemesis(ServerPlayer p, UUID other) {
        return other.equals(opponents.get(p.getUUID()));
    }

    void killed(ServerPlayer victim, ServerPlayer killer) {
        var v = profile(victim.getUUID());
        v.putBoolean("pendingNemesis", true);
        v.putUUID("lastNemesisUuid", killer.getUUID());
        v.putString("lastNemesisName", killer.getScoreboardName());
        var killedBy = v.getCompound("killedByCounts");
        String killerKey = killer.getUUID().toString();
        killedBy.putInt(killerKey, killedBy.getInt(killerKey) + 1);
        v.put("killedByCounts", killedBy);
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
        boolean wasHijacked = roundHijacked;
        roundHijacked = false;
        root.putBoolean("lastRoundHijacked", wasHijacked);
        setDirty();
        if (!erased) {
            CharaRole.each(level, p -> sync(p, SyncReason.UPDATE));
            return;
        }
        UUID id = end.CustomWinnerPlayers.getFirst();
        var winner = level.getPlayerByUUID(id);
        root.putUUID("lastEraserUuid", id);
        root.putString("lastEraserName", winner == null ? id.toString() : winner.getScoreboardName());
        root.putLong("lastErasedAt", System.currentTimeMillis());
        var tag = profile(id);
        tag.putInt("erasedCount", tag.getInt("erasedCount") + 1);
        tag.putInt("genocideRuns", tag.getInt("genocideRuns") + 1);
        var victims = tag.getCompound("victims");
        for (UUID other : game.getRoles().keySet()) {
            if (id.equals(other)) continue;
            var v = profile(other);
            v.putInt("victimErasedCount", v.getInt("victimErasedCount") + 1);
            String key = other.toString();
            victims.putInt(key, victims.getInt(key) + 1);
        }
        tag.put("victims", victims);
        tag.putBoolean("soulless", true);
        tag.putLong("soulAcceptedAt", System.currentTimeMillis());
        CharaRole.each(level, p -> sync(p, p.getUUID().equals(id) ? SyncReason.WRITE : SyncReason.UPDATE));
    }

    void request(ServerPlayer p, SoulAction action) {
        UUID id = p.getUUID();
        if (action == SoulAction.MISSING || action == SoulAction.FILE_EMPTIED || action == SoulAction.FILE_EDITED) {
            var tag = profile(id);
            if (!tag.getBoolean("soulless")) return;
            tag.putLong("lastTauntAt", System.currentTimeMillis());
            setDirty();
            narrate(p, switch (action) {
                case FILE_EMPTIED -> "file_emptied";
                case FILE_EDITED -> "file_edited";
                default -> "missing";
            }, p.getScoreboardName());
            // 玩家手动删掉 962 文件不能清除无魂标记：嘲讽后原样重新写回，只有邮箱焚信才能净化。
            sync(p, SyncReason.WRITE);
            return;
        }
        if (action == SoulAction.CLEANSE) setSoul(p, false);
    }

    public int hijackChance(UUID id) {
        var config = NoellesRolesConfig.instance();
        var tag = profile(id);
        int base = Math.clamp(config.soullessRefugeeCharaBaseChance, 0, 100);
        if (base == 0 || !tag.getBoolean("soulless")) return 0;
        long misses = Math.max(0, tag.getInt("refugeeHijackMisses"));
        return Math.clamp(base + misses * Math.clamp(config.soullessRefugeeCharaStepChance, 0, 100),
                0, Math.clamp(config.soullessRefugeeCharaMaxChance, 0, 100));
    }

    public void finishHijackRoll(ServerPlayer player, boolean success) {
        var tag = profile(player.getUUID());
        if (!success && hijackChance(player.getUUID()) == 0) return;
        tag.putInt("refugeeHijackMisses", success ? 0
                : Math.clamp((long) tag.getInt("refugeeHijackMisses") + 1, 1, Integer.MAX_VALUE));
        setDirty();
        sync(player, SyncReason.UPDATE);
    }

    void recordPeaceRun(ServerPlayer p) {
        var tag = profile(p.getUUID());
        tag.putInt("peaceRuns", tag.getInt("peaceRuns") + 1);
        setDirty();
        sync(p, SyncReason.UPDATE);
    }

    int recordCharaKill(ServerPlayer chara, ServerPlayer victim) {
        var tag = profile(chara.getUUID());
        var counts = tag.getCompound("killCounts");
        String key = victim.getUUID().toString();
        int count = counts.getInt(key) + 1;
        counts.putInt(key, count);
        tag.put("killCounts", counts);
        setDirty();
        return count;
    }

    void setSoul(ServerPlayer p, boolean value) {
        var tag = profile(p.getUUID());
        if (!value && tag.getBoolean("soulless")) {
            tag.putInt("cleansedCount", tag.getInt("cleansedCount") + 1);
            tag.putLong("lastCleansedAt", System.currentTimeMillis());
        }
        tag.putBoolean("soulless", value);
        if (!value) tag.putInt("refugeeHijackMisses", 0);
        tag.putLong("soulAcceptedAt", value ? System.currentTimeMillis() : 0);
        setDirty();
        sync(p, value ? SyncReason.WRITE : SyncReason.DELETE);
    }

    private static void narrate(ServerPlayer p, String key, Object... args) {
        CharaRole.sound(p, CharaSounds.ENCOUNTER);
        CharaPackets.say(p, key, args);
    }

    void encounter(ServerPlayer p, CharaRoleData d) {
        var victims = profile(p.getUUID()).getCompound("victims");
        CharaRole.each(p.serverLevel(), other -> {
            UUID id = other.getUUID();
            if (other == p || d.met.contains(id) || p.distanceToSqr(other) > 196
                    || !GameUtils.isPlayerAliveAndSurvival(other)) return;
            boolean rival = nemesis(p, id);
            String otherKey = id.toString();
            int killedMe = profile(p.getUUID()).getCompound("killedByCounts").getInt(otherKey);
            int iKilled = profile(p.getUUID()).getCompound("killCounts").getInt(otherKey) + victims.getInt(otherKey);
            if (killedMe >= 3 && (rival || p.tickCount >= d.nextMemory)) {
                d.met.add(id);
                if (!rival) d.nextMemory = p.tickCount + 120;
                d.narrate(p, "nemesis_veteran", other.getScoreboardName(), killedMe);
                narrate(other, "rival_veteran", p.getScoreboardName(), killedMe);
            } else if (!rival && iKilled >= 3 && p.tickCount >= d.nextMemory) {
                d.met.add(id);
                d.nextMemory = p.tickCount + 120;
                d.narrate(p, "memory_veteran", other.getScoreboardName(), iKilled);
                narrate(other, "remember_veteran", p.getScoreboardName(), iKilled);
            } else {
                if (!rival && (victims.getInt(otherKey) < 2 || p.tickCount < d.nextMemory)) return;
                d.met.add(id);
                if (!rival) d.nextMemory = p.tickCount + 120;
                d.narrate(p, rival ? "nemesis" : "memory", other.getScoreboardName());
                narrate(other, rival ? "rival" : "remember", p.getScoreboardName());
            }
        });
    }
}
