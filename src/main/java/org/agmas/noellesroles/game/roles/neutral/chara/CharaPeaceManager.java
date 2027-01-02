package org.agmas.noellesroles.game.roles.neutral.chara;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import java.util.*;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.server.level.*;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.Noellesroles;

import static org.agmas.noellesroles.game.roles.neutral.chara.CharaRole.*;

/** 和平线保护、感化与唤醒状态，按对局隔离。 */
final class CharaPeaceManager {
    final Set<UUID> pacifiedKillers = new HashSet<>();
    final Set<UUID> redeemedKillers = new HashSet<>();
    final Map<UUID, Long> recentKillUntil = new HashMap<>();
    final Map<UUID, Long> recentBodyUntil = new HashMap<>();
    final Map<UUID, Long> saveImmuneUntil = new HashMap<>();
    final Map<UUID, List<ItemStack>> stashedWeapons = new HashMap<>();
    final Map<UUID, WakeProgress> wakeups = new HashMap<>();
    record WakeProgress(UUID rescuer, int ticks, long interactUntil) {}
    final Map<UUID, Ward> wards = new HashMap<>();
    record Ward(ServerPlayer owner, long until) {}

    private static CharaPeaceManager round(ServerLevel level) { return CharaMeta.round(level).peace; }
    private static CharaPeaceManager find(Level level) {
        var round = CharaMeta.ROUNDS.get(level);
        return round == null ? null : round.peace;
    }
    static void markRecentKill(ServerLevel level, UUID id, int ticks) {
        round(level).recentKillUntil.put(id, level.getGameTime() + ticks);
    }

    static void markRecentBody(ServerLevel level, UUID id, int ticks) {
        round(level).recentBodyUntil.put(id, level.getGameTime() + ticks);
    }

    static boolean hasRecentKill(ServerLevel level, UUID id) {
        return round(level).recentKillUntil.getOrDefault(id, 0L) > level.getGameTime();
    }

    static boolean hasRecentBody(ServerLevel level, UUID id) {
        return round(level).recentBodyUntil.getOrDefault(id, 0L) > level.getGameTime();
    }

    static void grantSaveImmunity(ServerPlayer player, int ticks) {
        round(player.serverLevel()).saveImmuneUntil.merge(player.getUUID(), player.level().getGameTime() + ticks, Math::max);
    }

    static boolean isSaveImmune(ServerLevel level, UUID id) {
        return round(level).saveImmuneUntil.getOrDefault(id, 0L) > level.getGameTime();
    }

    static void syncPacifiedToKillers(ServerLevel level) {
        var round = find(level);
        var game = SREGameWorldComponent.KEY.get(level);
        var allies = new ListTag();
        if (round != null) round.pacifiedKillers.forEach(id -> allies.add(StringTag.valueOf(id.toString())));
        each(level, viewer -> {
            var tag = new CompoundTag();
            tag.put("pacifiedAllies", game.isKillerTeam(viewer) ? allies : new ListTag());
            ServerPlayNetworking.send(viewer, new CharaPackets.State(tag));
        });
    }

    static boolean isPacified(Level level, Player player) {
        if (!(level instanceof ServerLevel)) return false;
        var round = find(level);
        return player != null && round != null && round.pacifiedKillers.contains(player.getUUID());
    }

    static boolean hasPacified(ServerLevel level) {
        var round = find(level);
        return round != null && !round.pacifiedKillers.isEmpty();
    }

    static boolean wasPacified(ServerLevel level, Player player) {
        if (player == null) return false;
        var round = find(level);
        var id = player.getUUID();
        return round != null && (round.pacifiedKillers.contains(id) || round.redeemedKillers.contains(id))
                || CharaMeta.PACIFIED_AT_END.getOrDefault(level, Set.of()).contains(id);
    }

    static boolean pacify(ServerLevel level, ServerPlayer target, ServerPlayer frisk) {
        var game = SREGameWorldComponent.KEY.get(level);
        if (target.level() != level || !game.isKillerTeam(target) || !GameUtils.isPlayerAliveAndSurvival(target)
                || game.getGameStatus() != SREGameWorldComponent.GameStatus.ACTIVE
                || !round(level).pacifiedKillers.add(target.getUUID())) return false;
        round(level).redeemedKillers.add(target.getUUID());
        target.stopUsingItem();
        round(level).stashWeapons(target);
        syncPacifiedToKillers(level);
        if (frisk != null) {
            var data = data(frisk);
            if (data != null) {
                if (data.firstSavedName.isEmpty()) data.firstSavedName = target.getScoreboardName();
                data.notebook.remember(target, CharaNotebook.SAVED);
                data.afterSaveSuccess(frisk);
            }
            CharaPackets.say(frisk, "saved_killer", target.getScoreboardName());
            CharaReplay.saveSuccess(frisk, target);
        }
        CharaPackets.say(target, "saved_self");
        CharaPackets.hud(target, "pacified_guide", 0x66D9FF);
        CharaPackets.fx(target, CharaPackets.FxType.REFUSE_3D, target.position().add(0, 1, 0));
        return true;
    }

    void stashWeapons(ServerPlayer target) {
        var inventory = target.getInventory();
        boolean changed = false;
        for (var slots : List.of(inventory.items, inventory.offhand)) {
            for (int slot = 0; slot < slots.size(); slot++) {
                var stack = slots.get(slot);
                if (stack.isEmpty() || !CharaItems.killerTool(stack)) continue;
                stashedWeapons.computeIfAbsent(target.getUUID(), ignored -> new ArrayList<>()).add(stack.copy());
                slots.set(slot, ItemStack.EMPTY);
                changed = true;
            }
        }
        var carried = target.containerMenu.getCarried();
        if (!carried.isEmpty() && CharaItems.killerTool(carried)) {
            stashedWeapons.computeIfAbsent(target.getUUID(), ignored -> new ArrayList<>()).add(carried.copy());
            target.containerMenu.setCarried(ItemStack.EMPTY);
            changed = true;
        }
        if (changed) {
            inventory.setChanged();
            target.containerMenu.broadcastChanges();
        }
    }

    static boolean disarmed(Player player) {
        return isPacified(player.level(), player);
    }

    static void calm(ServerPlayer owner, ServerPlayer target) {
        target.stopUsingItem();
        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 50, 0));
        grantSaveImmunity(target, 240);
        CharaPackets.fxOnly(owner, CharaPackets.FxType.BOND, target.position());
        CharaPackets.fxOnly(target, CharaPackets.FxType.BOND, target.position());
        CharaPackets.say(target, "calm_target");
    }

    static void protect(ServerPlayer owner, ServerPlayer target) {
        round(owner.serverLevel()).wards.put(target.getUUID(), new Ward(owner, owner.level().getGameTime() + 240));
    }

    static void withdraw(ServerPlayer owner) {
        var round = find(owner.level());
        if (round != null) round.wards.values().removeIf(ward -> ward.owner == owner);
    }

    static boolean hasWard(ServerPlayer target) {
        var round = find(target.level());
        if (round == null) return false;
        var ward = round.wards.get(target.getUUID());
        return ward != null && ward.until > target.level().getGameTime() && human(ward.owner)
                && !ward.owner.hasDisconnected() && ward.owner.level() == target.level();
    }

    static boolean saveLife(Player victim, Player killer) {
        if (!(victim instanceof ServerPlayer target) || GameUtils.isForcedDeathInProgress(target)
                || !GameUtils.isPlayerAliveAndSurvival(target)) return false;
        var round = find(target.level());
        if (round == null) return false;
        var data = data(target);
        if (data != null && (data.bond != null || target.level().getGameTime() <= data.saveExposedUntil)) return false;
        var ward = round.wards.remove(target.getUUID());
        if (ward == null || ward.until <= target.level().getGameTime() || !human(ward.owner)
                || ward.owner.hasDisconnected() || ward.owner.level() != target.level()) return false;
        data(ward.owner).notebook.remember(target, CharaNotebook.RESCUED);
        data(ward.owner).hope(ward.owner, 30, true);
        CharaReplay.protectSave(ward.owner, target, killer);
        if (GameUtils.isPlayerAliveAndSurvival(ward.owner)) CharaPackets.say(ward.owner, "ward_saved");
        if (killer != null && killer != target) CharaRole.repel(target, killer, 60);
        CharaPackets.say(target, "refused_self");
        CharaPackets.play(target, CharaPackets.Scene.REFUSE_LITE);
        CharaPackets.fx(target, CharaPackets.FxType.REFUSE_3D, target.position().add(0, 1, 0));
        return true;
    }

    static boolean canWake(ServerLevel level, ServerPlayer rescuer, ServerPlayer pacified) {
        if (rescuer == pacified || rescuer.hasDisconnected() || rescuer.level() != level || pacified.level() != level
                || !isPacified(level, pacified) || isPacified(level, rescuer) || rescuer.distanceToSqr(pacified) > 9.0) return false;
        var game = SREGameWorldComponent.KEY.get(level);
        return game.getGameStatus() == SREGameWorldComponent.GameStatus.ACTIVE && game.isKillerTeam(rescuer)
                && GameUtils.isPlayerAliveAndSurvival(rescuer) && GameUtils.isPlayerAliveAndSurvival(pacified)
                && !blocked(rescuer) && rescuer.hasLineOfSight(pacified);
    }

    static void touchWake(ServerLevel level, ServerPlayer rescuer, ServerPlayer pacified) {
        var wakeups = round(level).wakeups;
        var previous = wakeups.get(pacified.getUUID());
        if (previous != null && !previous.rescuer.equals(rescuer.getUUID())) return;
        wakeups.put(pacified.getUUID(), new WakeProgress(rescuer.getUUID(), previous == null ? 0 : previous.ticks,
                level.getGameTime() + 12));
    }

    void tickWake(ServerLevel level, ServerPlayer pacified, long now) {
        var id = pacified.getUUID();
        var progress = wakeups.get(id);
        var previous = progress == null ? null : level.getPlayerByUUID(progress.rescuer);
        ServerPlayer rescuer = null;
        if (previous instanceof ServerPlayer current && (current.isShiftKeyDown() || progress.interactUntil > now)
                && canWake(level, current, pacified)) {
            rescuer = current;
        } else {
            for (var candidate : level.players()) {
                try {
                    if (!candidate.isShiftKeyDown() || !canWake(level, candidate, pacified)) continue;
                    rescuer = candidate;
                    progress = new WakeProgress(candidate.getUUID(), 0, 0);
                    break;
                } catch (RuntimeException | LinkageError error) {
                    Noellesroles.LOGGER.warn("Chara wake {}", candidate.getUUID(), error);
                }
            }
        }
        if (rescuer == null) {
            wakeups.remove(id);
            return;
        }
        int ticks = progress.ticks + 1;
        wakeups.put(id, new WakeProgress(rescuer.getUUID(), ticks, progress.interactUntil));
        if (ticks == 1 || ticks % 4 == 0) {
            int percent = ticks * 100 / 40;
            CharaPackets.hud(rescuer, "waking_ally", 0xFFD84D, pacified.getScoreboardName(), percent);
            CharaPackets.hud(pacified, "being_woken", 0xFFD84D, rescuer.getScoreboardName(), percent);
            level.sendParticles(DustParticleOptions.REDSTONE, pacified.getX(), pacified.getY() + 1, pacified.getZ(),
                    6, .32, .45, .32, .02);
        }
        if (ticks >= 40) wakeUp(level, pacified, rescuer);
    }

    void wakeUp(ServerLevel level, ServerPlayer pacified, ServerPlayer rescuer) {
        var id = pacified.getUUID();
        pacifiedKillers.remove(id);
        redeemedKillers.remove(id);
        wakeups.remove(id);
        var weapons = stashedWeapons.remove(id);
        if (weapons != null) {
            for (var stack : weapons) {
                if (!pacified.getInventory().add(stack) || !stack.isEmpty()) pacified.drop(stack, false);
            }
            pacified.getInventory().setChanged();
            pacified.containerMenu.broadcastChanges();
        }
        grantSaveImmunity(pacified, 500);
        grantSaveImmunity(rescuer, 500);
        soundWorld(pacified, CharaSounds.CUT_BUTTON);
        CharaPackets.fx(pacified, CharaPackets.FxType.REFUSE_3D, pacified.position().add(0, 1, 0));
        syncPacifiedToKillers(level);
        CharaReplay.wakeAlly(rescuer, pacified);
        CharaPackets.say(pacified, "woken_self");
        CharaPackets.say(rescuer, "woken_ally", pacified.getScoreboardName());
        each(level, frisk -> {
            if (human(frisk) && GameUtils.isPlayerAliveAndSurvival(frisk))
                CharaPackets.say(frisk, "woken_frisk", pacified.getScoreboardName());
        });
    }

    void tickPeace(ServerLevel level) {
        long now = level.getGameTime();
        wards.values().removeIf(ward -> ward.until <= now);
        recentKillUntil.values().removeIf(until -> until <= now);
        recentBodyUntil.values().removeIf(until -> until <= now);
        saveImmuneUntil.values().removeIf(until -> until <= now);
        if (now % 5 == 0 && !wards.isEmpty()) each(level, target -> {
            var ward = wards.get(target.getUUID());
            if (ward != null) level.sendParticles(ward.owner, net.minecraft.core.particles.ParticleTypes.WAX_ON, false,
                    target.getX(), target.getY() + .08, target.getZ(), 4, .24, .04, .24, .012);
        });
        if (pacifiedKillers.isEmpty()) return;
        for (var id : List.copyOf(pacifiedKillers)) {
            try {
                if (!(level.getPlayerByUUID(id) instanceof ServerPlayer pacified) || pacified.hasDisconnected()
                        || !GameUtils.isPlayerAliveAndSurvival(pacified)) {
                    wakeups.remove(id);
                    pacifiedKillers.remove(id);
                    redeemedKillers.remove(id);
                    syncPacifiedToKillers(level);
                    continue;
                }
                if (now % 5 == 0) stashWeapons(pacified);
                tickWake(level, pacified, now);
                if (now % 120 == 0 && pacifiedKillers.contains(id) && !wakeups.containsKey(id))
                    CharaPackets.hud(pacified, "pacified_guide", 0x66D9FF);
            } catch (RuntimeException | LinkageError error) {
                Noellesroles.LOGGER.warn("Chara pacified {}", id, error);
            }
        }
    }
}
