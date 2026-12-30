package org.agmas.noellesroles.game.roles.neutral.chara;

import io.wifi.starrailexpress.game.GameUtils;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/** 本局私人笔记。调查与猎杀印记分开，记忆不会触发穿盾或赏金。 */
final class CharaNotebook {
    static final int SPARED = 1, WARD = 2, RESCUED = 4, SAVED = 8;
    private static final class Entry {
        final String name;
        String clue = "";
        int bonds;
        boolean reviewed, met, hurt, killed, dead;
        Entry(Player player) { name = player.getScoreboardName(); }
    }

    private final Map<UUID, Entry> entries = new LinkedHashMap<>();
    int hesitations;
    private boolean allGone;

    private Entry entry(Player target) {
        return entries.computeIfAbsent(target.getUUID(), id -> new Entry(target));
    }

    void observe(Player target, boolean uneasy) {
        entry(target).clue = uneasy ? "uneasy" : "clear";
    }

    void remember(Player target, int event) {
        entry(target).bonds |= event;
    }

    boolean review(Player target) {
        var e = entry(target);
        if (e.reviewed || e.clue.isEmpty()) return false;
        e.reviewed = true;
        return true;
    }

    boolean hadSavedAny() {
        return entries.values().stream().anyMatch(e -> (e.bonds & SAVED) != 0);
    }

    void inherit(ServerPlayer owner, CharaRoleData data) {
        for (var pair : entries.entrySet()) {
            var e = pair.getValue();
            if (e.clue.isEmpty()) continue;
            var target = owner.serverLevel().getPlayerByUUID(pair.getKey());
            if (target instanceof ServerPlayer p && GameUtils.isPlayerAliveAndSurvival(p))
                CharaPackets.mark(owner, p, 30, 0xFF3348);
        }
        if (hadSavedAny()) data.later(45, () -> CharaPackets.say(owner, "memory.after_save"));
    }

    void strike(ServerPlayer owner, Player target) {
        var e = entries.get(target.getUUID());
        if (e == null || e.hurt || (e.bonds & WARD) == 0) return;
        e.hurt = true;
        CharaPackets.say(owner, "memory.ward_hit");
    }

    void kill(ServerPlayer owner, Player victim, CharaRoleData data) {
        var e = entries.get(victim.getUUID());
        if (e == null || e.killed) return;
        e.killed = true;
        if ((e.bonds & (RESCUED | SAVED)) != 0)
            data.later(12, () -> CharaPackets.say(owner, "memory.rescued_kill"));
    }

    boolean refresh(ServerPlayer owner) {
        boolean changed = false, spared = false, gone = true, spoke = false;
        for (var pair : entries.entrySet()) {
            var e = pair.getValue();
            var p = owner.getServer().getPlayerList().getPlayer(pair.getKey());
            if (p != null) {
                boolean dead = !GameUtils.isPlayerAliveAndSurvival(p);
                changed |= e.dead != dead;
                e.dead = dead;
            }
            if ((e.bonds & SPARED) == 0) continue;
            spared = true;
            gone &= e.dead;
            if (!spoke && !e.met && !e.dead && p != null && p.level() == owner.level()
                    && p.distanceToSqr(owner) <= 36 && !p.isInvisibleTo(owner) && owner.hasLineOfSight(p)
                    && owner.getLookAngle().dot(p.getEyePosition().subtract(owner.getEyePosition()).normalize()) > .8) {
                e.met = spoke = true;
                CharaPackets.say(owner, "memory.reunion");
            }
        }
        if (spared && gone && !allGone) {
            allGone = true;
            CharaPackets.say(owner, "memory.none_left");
        }
        return changed;
    }

    void writePrivate(CompoundTag tag, boolean fallen) {
        var notes = new CompoundTag();
        var bonds = new CompoundTag();
        var dead = new CompoundTag();
        var forgiven = new CompoundTag();
        var hunts = tag.getCompound("huntNotes");
        for (var e : entries.values()) {
            if (!e.clue.isEmpty()) notes.putString(e.name, e.clue);
            if ((e.bonds & SPARED) != 0) forgiven.putBoolean(e.name, true);
            if (!fallen) continue;
            if (!hunts.contains(e.name)) hunts.putString(e.name, e.clue);
            bonds.putInt(e.name, e.bonds);
            if (e.dead) dead.putBoolean(e.name, true);
        }
        tag.put("notes", notes);
        tag.put("forgiven", forgiven);
        tag.put("bonds", bonds);
        tag.put("deadNotes", dead);
    }
}
