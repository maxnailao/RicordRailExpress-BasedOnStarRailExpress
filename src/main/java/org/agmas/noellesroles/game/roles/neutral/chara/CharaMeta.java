package org.agmas.noellesroles.game.roles.neutral.chara;

import io.wifi.starrailexpress.cca.*;
import io.wifi.starrailexpress.event.*;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import java.util.*;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.event.player.*;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.Noellesroles;
import io.wifi.starrailexpress.game.GameConstants;
import net.minecraft.world.level.ClipBlockStateContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.apocalypse.SeventhSealManager;
import org.agmas.noellesroles.game.moment.*;
import org.agmas.noellesroles.init.*;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;

import static org.agmas.noellesroles.game.moment.MomentType.CHARA_JUDGEMENT;
import static org.agmas.noellesroles.game.roles.neutral.chara.CharaRole.*;

/** 每个对局独立保存不可被 LOAD 回滚的次数和效果。 */
public final class CharaMeta {
    private static final Map<Level, CharaMeta> ROUNDS = new IdentityHashMap<>();
    private final Set<UUID> pacifiedKillers = new HashSet<>();
    private final Set<UUID> redeemedKillers = new HashSet<>();
    private final Map<UUID, Long> recentKillUntil = new HashMap<>();
    private final Map<UUID, Long> recentBodyUntil = new HashMap<>();
    private final Map<UUID, Long> saveImmuneUntil = new HashMap<>();
    private final Map<UUID, List<ItemStack>> stashedWeapons = new HashMap<>();
    private final Map<UUID, WakeProgress> wakeups = new HashMap<>();
    private record WakeProgress(UUID rescuer, int ticks, long interactUntil) {}
    private final Map<UUID, Long> vulnerableUntil = new HashMap<>();
    private final Map<UUID, Ward> wards = new HashMap<>();
    private record Ward(ServerPlayer owner, long until) {}
    private static final Map<ServerLevel, Set<UUID>> PACIFIED_AT_END = new IdentityHashMap<>();

    private static CharaMeta round(ServerLevel level) {
        return ROUNDS.computeIfAbsent(level, ignored -> new CharaMeta());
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

    static void revealFriskTool(ServerPlayer owner, int ticks) {
        var level = owner.serverLevel();
        var game = SREGameWorldComponent.KEY.get(level);
        var tag = new CompoundTag();
        tag.putString("revealTool", owner.getStringUUID());
        tag.putInt("revealTicks", ticks);
        var packet = new CharaPackets.State(tag);
        each(level, viewer -> {
            if (game.isKillerTeam(viewer)) ServerPlayNetworking.send(viewer, packet);
        });
    }

    private static void syncPacifiedToKillers(ServerLevel level) {
        var round = ROUNDS.get(level);
        var game = SREGameWorldComponent.KEY.get(level);
        var allies = new ListTag();
        if (round != null) round.pacifiedKillers.forEach(id -> allies.add(StringTag.valueOf(id.toString())));
        each(level, viewer -> {
            var tag = new CompoundTag();
            tag.put("pacifiedAllies", game.isKillerTeam(viewer) ? allies : new ListTag());
            ServerPlayNetworking.send(viewer, new CharaPackets.State(tag));
        });
    }

    public static boolean isPacified(Level level, Player player) {
        if (!(level instanceof ServerLevel)) return false;
        var round = ROUNDS.get(level);
        return player != null && round != null && round.pacifiedKillers.contains(player.getUUID());
    }

    public static boolean hasPacified(ServerLevel level) {
        var round = ROUNDS.get(level);
        return round != null && !round.pacifiedKillers.isEmpty();
    }

    public static boolean checkBeforeSettlement(ServerLevel level) {
        var round = ROUNDS.get(level);
        if (round == null || !round.running || round.owner == null || paused(level)) return false;
        var data = data(round.owner);
        if (data != null && GameUtils.isPlayerAliveAndSurvival(round.owner)) round.checkJudgement(level, data);
        return locked(level);
    }

    static boolean wasPacified(ServerLevel level, Player player) {
        if (player == null) return false;
        var round = ROUNDS.get(level);
        var id = player.getUUID();
        return round != null && (round.pacifiedKillers.contains(id) || round.redeemedKillers.contains(id))
                || PACIFIED_AT_END.getOrDefault(level, Set.of()).contains(id);
    }

    public static boolean pacify(ServerLevel level, ServerPlayer target, ServerPlayer frisk) {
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
            if (data != null) data.pacified = true;
            CharaPackets.say(frisk, "saved_killer", target.getScoreboardName());
        }
        CharaPackets.say(target, "saved_self");
        CharaPackets.fx(target, CharaPackets.FxType.REFUSE_3D, target.position().add(0, 1, 0));
        return true;
    }

    private void stashWeapons(ServerPlayer target) {
        var inventory = target.getInventory();
        boolean changed = false;
        for (var slots : List.of(inventory.items, inventory.offhand)) {
            for (int slot = 0; slot < slots.size(); slot++) {
                var stack = slots.get(slot);
                if (stack.isEmpty() || !CharaItems.weapon(stack)) continue;
                stashedWeapons.computeIfAbsent(target.getUUID(), ignored -> new ArrayList<>()).add(stack.copy());
                slots.set(slot, ItemStack.EMPTY);
                changed = true;
            }
        }
        var carried = target.containerMenu.getCarried();
        if (!carried.isEmpty() && CharaItems.weapon(carried)) {
            stashedWeapons.computeIfAbsent(target.getUUID(), ignored -> new ArrayList<>()).add(carried.copy());
            target.containerMenu.setCarried(ItemStack.EMPTY);
            changed = true;
        }
        if (changed) {
            inventory.setChanged();
            target.containerMenu.broadcastChanges();
        }
    }

    public static boolean disarmed(Player player) {
        return isPacified(player.level(), player);
    }

    static void calm(ServerPlayer target) {
        target.stopUsingItem();
        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 50, 0));
        grantSaveImmunity(target, 240);
        CharaPackets.fx(target, CharaPackets.FxType.BOND, target.position());
        CharaPackets.say(target, "calm_target");
    }

    static void protect(ServerPlayer owner, ServerPlayer target) {
        round(owner.serverLevel()).wards.put(target.getUUID(), new Ward(owner, owner.level().getGameTime() + 240));
    }

    static void withdraw(ServerPlayer owner) {
        var round = ROUNDS.get(owner.level());
        if (round != null) round.wards.values().removeIf(ward -> ward.owner == owner);
    }

    static boolean hasWard(ServerPlayer target) {
        var round = ROUNDS.get(target.level());
        if (round == null) return false;
        var ward = round.wards.get(target.getUUID());
        return ward != null && ward.until > target.level().getGameTime() && human(ward.owner)
                && !ward.owner.hasDisconnected() && ward.owner.level() == target.level();
    }

    private static boolean saveLife(Player victim, Player killer) {
        if (!(victim instanceof ServerPlayer target) || GameUtils.isForcedDeathInProgress(target)
                || !GameUtils.isPlayerAliveAndSurvival(target)) return false;
        var round = ROUNDS.get(target.level());
        if (round == null) return false;
        var data = data(target);
        if (data != null && (data.bond != null || target.level().getGameTime() <= data.saveExposedUntil)) return false;
        var ward = round.wards.remove(target.getUUID());
        if (ward == null || ward.until <= target.level().getGameTime() || !human(ward.owner)
                || ward.owner.hasDisconnected() || ward.owner.level() != target.level()) return false;
        data(ward.owner).hope(ward.owner, 25, true);
        CharaPackets.say(ward.owner, "refused", target.getScoreboardName());
        if (killer != null && killer != target) CharaRole.repel(target, killer, 60);
        CharaPackets.say(target, "refused_self");
        CharaPackets.play(target, CharaPackets.Scene.REFUSE_LITE);
        CharaPackets.fx(target, CharaPackets.FxType.REFUSE_3D, target.position().add(0, 1, 0));
        return true;
    }

    private static boolean canWake(ServerLevel level, ServerPlayer rescuer, ServerPlayer pacified) {
        if (rescuer == pacified || rescuer.hasDisconnected() || rescuer.level() != level || pacified.level() != level
                || !isPacified(level, pacified) || isPacified(level, rescuer) || rescuer.distanceToSqr(pacified) > 9.0) return false;
        var game = SREGameWorldComponent.KEY.get(level);
        return game.getGameStatus() == SREGameWorldComponent.GameStatus.ACTIVE && game.isKillerTeam(rescuer)
                && GameUtils.isPlayerAliveAndSurvival(rescuer) && GameUtils.isPlayerAliveAndSurvival(pacified)
                && !blocked(rescuer) && rescuer.hasLineOfSight(pacified);
    }

    private static void touchWake(ServerLevel level, ServerPlayer rescuer, ServerPlayer pacified) {
        var wakeups = round(level).wakeups;
        var previous = wakeups.get(pacified.getUUID());
        if (previous != null && !previous.rescuer.equals(rescuer.getUUID())) return;
        wakeups.put(pacified.getUUID(), new WakeProgress(rescuer.getUUID(), previous == null ? 0 : previous.ticks,
                level.getGameTime() + 12));
    }

    private void tickWake(ServerLevel level, ServerPlayer pacified, long now) {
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

    private void wakeUp(ServerLevel level, ServerPlayer pacified, ServerPlayer rescuer) {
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
        CharaPackets.say(pacified, "woken_self");
        CharaPackets.say(rescuer, "woken_ally", pacified.getScoreboardName());
        each(level, frisk -> {
            if (human(frisk) && GameUtils.isPlayerAliveAndSurvival(frisk))
                CharaPackets.say(frisk, "woken_frisk", pacified.getScoreboardName());
        });
    }

    private void tickPeace(ServerLevel level) {
        long now = level.getGameTime();
        wards.values().removeIf(ward -> ward.until <= now);
        recentKillUntil.values().removeIf(until -> until <= now);
        recentBodyUntil.values().removeIf(until -> until <= now);
        saveImmuneUntil.values().removeIf(until -> until <= now);
        if (now % 5 == 0 && !wards.isEmpty()) each(level, target -> {
            if (wards.containsKey(target.getUUID())) level.sendParticles(net.minecraft.core.particles.ParticleTypes.WAX_ON,
                    target.getX(), target.getY() + .08, target.getZ(), 4, .24, .04, .24, .012);
        });
        if (pacifiedKillers.isEmpty()) return;
        for (var id : List.copyOf(pacifiedKillers)) {
            try {
                if (!(level.getPlayerByUUID(id) instanceof ServerPlayer pacified) || pacified.hasDisconnected()
                        || !GameUtils.isPlayerAliveAndSurvival(pacified)) {
                    wakeups.remove(id);
                    continue;
                }
                if (now % 5 == 0) stashWeapons(pacified);
                tickWake(level, pacified, now);
            } catch (RuntimeException | LinkageError error) {
                Noellesroles.LOGGER.warn("Chara pacified {}", id, error);
            }
        }
    }

    private record PendingSlash(ServerPlayer caster, CharaPackets.Slash slash, boolean aimedBell) {}
    private final Map<UUID, Long> cuts = new HashMap<>();
    private final Map<UUID, Judge> judges = new HashMap<>();
    private ServerPlayer owner;
    private final Map<UUID, PendingSlash> pendingSlashes = new HashMap<>();
    private int publicTier;

    private void sendAtmosphere(ServerPlayer player) {
        var tag = new CompoundTag();
        tag.putInt("charaTier", publicTier);
        tag.putBoolean("bellCut", bells > 0);
        ServerPlayNetworking.send(player, new CharaPackets.State(tag));
    }

    private void updateAtmosphere(ServerLevel level, int tier) {
        if (tier == publicTier) return;
        publicTier = tier;
        each(level, this::sendAtmosphere);
    }

    private enum Finale { PHASE_CHOICE, PHASE_ERASE }
    private Finale phase;
    private final Map<UUID, Vec3> anchors = new HashMap<>();
    private int bells, pulse, duration, eraseEnd;
    private boolean armed, running, previouslyFrozen;

    private static final class Judge {
        boolean miss = true, shield = true;
        long safeUntil;
    }

    static void register() {
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            syncPacifiedToKillers(handler.player.serverLevel());
            var round = ROUNDS.get(handler.player.serverLevel());
            if (round != null) {
                round.sendAtmosphere(handler.player);
                if (round.phase == Finale.PHASE_CHOICE) CharaPackets.play(handler.player, CharaPackets.Scene.WAIT);
                if (round.phase == Finale.PHASE_ERASE) CharaPackets.play(handler.player, CharaPackets.Scene.ERASE);
            }
        });
        OnGameStarted.EVENT.register(level -> {
            PACIFIED_AT_END.remove(level);
            reset(level);
        });
        OnRoleSkillUse.BEFORE.register((player, role) -> !isPacified(player.level(), player));
        AfterShieldAllowPlayerDeathWithKiller.EVENT.register(CharaRole.CHARA_WARD_PHASE,
                (victim, killer, reason) -> bypassHealth(victim, reason) || !saveLife(victim, killer));
        AllowPlayerDeathWithKiller.EVENT.register((victim, killer, reason) ->
                GameUtils.isForcedDeathInProgress(victim) || (killer == null || !isPacified(victim.level(), killer)) && !dodge(victim, killer));
        OnGameEnd.EVENT.register((level, game) -> {
            var round = ROUNDS.get(level);
            if (round != null) PACIFIED_AT_END.put(level, Set.copyOf(round.redeemedKillers));
            reset(level);
        });
        ServerWorldEvents.UNLOAD.register((server, level) -> { PACIFIED_AT_END.remove(level); reset(level); });
        ServerTickEvents.END_WORLD_TICK.register(level -> {
            var round = ROUNDS.get(level);
            if (round == null) return;
            round.tickPeace(level);
            round.tickPendingSlashes(level);
            if (round.owner != null) round.tick(level);
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
                leave(handler.player.serverLevel(), handler.player));
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((p, from, to) -> leave(from, p));
        OnPlayerDeathWithKiller.FINAL_EVENT.register((victim, killer, reason) -> {
            if (!(victim instanceof ServerPlayer sp)) return;
            var round = ROUNDS.get(sp.level());
            var data = data(sp);
            if (data != null) data.judgeLoss = round != null && round.owner == sp && round.running
                    && killer != null && round.judges.containsKey(killer.getUUID());
            leave(sp.serverLevel(), sp);
        });
        UseItemCallback.EVENT.register((p, level, hand) -> {
            var stack = p.getItemInHand(hand);
            return blockedTool(p, stack) ? InteractionResultHolder.fail(stack) : InteractionResultHolder.pass(stack);
        });
        UseBlockCallback.EVENT.register((p, level, hand, hit) ->
                blockedTool(p, p.getItemInHand(hand)) ? InteractionResult.FAIL : InteractionResult.PASS);
        UseEntityCallback.EVENT.register((p, level, hand, target, hit) -> {
            if (hand == InteractionHand.MAIN_HAND && p instanceof ServerPlayer rescuer && target instanceof ServerPlayer pacified
                    && canWake(rescuer.serverLevel(), rescuer, pacified)) {
                touchWake(rescuer.serverLevel(), rescuer, pacified);
                return InteractionResult.SUCCESS;
            }
            return blockedTool(p, p.getItemInHand(hand)) ? InteractionResult.FAIL : InteractionResult.PASS;
        });
        AttackEntityCallback.EVENT.register((p, level, hand, target, hit) ->
                blockedTool(p, p.getItemInHand(hand)) ? InteractionResult.FAIL : InteractionResult.PASS);
    }

    public static boolean fireBlocked(ServerPlayer p) {
        return locked(p.level()) || sealed(p) || disarmed(p);
    }

    public static boolean blockedTool(Player p, ItemStack stack) {
        return disarmed(p) && CharaItems.weapon(stack) || sealed(p) && defensive(stack);
    }

    public static boolean defensive(ItemStack stack) {
        return (CharaItems.gun(stack) || stack.is(TMMItems.BAT)
                || stack.is(TMMItems.NUNCHUCK) || stack.is(TMMItems.DEFENSE_VIAL)
                || stack.is(TMMItems.VIRTUAL_DEFENSE_VIAL) || stack.is(ModItems.RIOT_SHIELD)
                || stack.is(ModItems.BATON) || stack.is(ModItems.FLASH_GRENADE)
                || stack.is(ModItems.SMOKE_GRENADE) || stack.is(TMMItems.FIRECRACKER));
    }

    public static boolean sealed(Player p) {
        if (!(p instanceof ServerPlayer)) return false;
        var round = ROUNDS.get(p.level());
        return round != null && round.cuts.getOrDefault(p.getUUID(), 0L) > p.level().getGameTime();
    }

    static boolean consumeVulnerable(Level level, Player target) {
        var round = ROUNDS.get(level);
        if (round == null || target == null) return false;
        Long until = round.vulnerableUntil.get(target.getUUID());
        if (until == null || until <= level.getGameTime()) return false;
        round.vulnerableUntil.remove(target.getUUID());
        return true;
    }

    public static void cutBell(ServerPlayer player) {
        cast(player, true);
    }

    static void setLevel(ServerPlayer p, CharaRoleData d, int lv) {
        int previous = d.level;
        var round = ROUNDS.get(p.level());
        if (lv < previous && round != null && round.owner == p) round.stop(p.serverLevel());
        if (lv > 1) d.fall(p);
        if (lv < previous) {
            p.getInventory().clearOrCountMatchingItems(stack -> lv < 7 && stack.is(CharaItems.CUT)
                    || lv == 1 && stack.is(CharaItems.KNIFE),
                    -1, p.inventoryMenu.getCraftSlots());
        }
        d.changeLevel(lv);
        d.souls = lv == 20 ? d.threshold + 20 : (Math.max(0, lv - 2) * d.threshold + 16) / 17;
        d.equip();
        advance(p, d, 0);
        d.publish();
    }

    static void advance(ServerPlayer p, CharaRoleData d, int previous) {
        if (d.level < 7 || !GameUtils.isPlayerAliveAndSurvival(p) || locked(p.level())) return;
        var level = p.serverLevel();
        var round = round(level);
        if (round.owner == null || !GameUtils.isPlayerAliveAndSurvival(round.owner) || d.level >= 19) round.owner = p;
        round.updateAtmosphere(level, Math.max(round.publicTier, d.level >= 13 ? 13 : 7));
        if (previous < 7) d.equip();
        if (d.level == 19 && previous < 19 && round.duration == 0) {
            round.owner = p;
            if (MomentManager.trigger(level, CHARA_JUDGEMENT)) round.begin(level);
            else {
                MomentManager.begin(level, CHARA_JUDGEMENT);
                round.begin(level);
            }
        }
        if (d.level == 20 && !locked(level)) {
            round.owner = p;
            d.erased = true;
            round.stop(level);
            round.phase = Finale.PHASE_CHOICE;
            round.eraseEnd = level.getServer().getTickCount() + 300;
            round.previouslyFrozen = SREGameTimeComponent.KEY.get(level).timeFrozen;
            SREGameTimeComponent.KEY.get(level).setTimeFrozen(true);
            each(level, viewer -> {
                round.anchors.put(viewer.getUUID(), viewer.position());
                CharaPackets.play(viewer, viewer == p ? CharaPackets.Scene.CHOICE : CharaPackets.Scene.WAIT);
            });
        }
    }

    static void chooseErase(ServerPlayer player) {
        var round = ROUNDS.get(player.level());
        if (round != null && round.owner == player && round.phase == Finale.PHASE_CHOICE)
            round.startErase(player.serverLevel());
    }

    private void startErase(ServerLevel level) {
        phase = Finale.PHASE_ERASE;
        eraseEnd = level.getServer().getTickCount() + 64;
        each(level, viewer -> CharaPackets.play(viewer, CharaPackets.Scene.ERASE));
    }

    private void unlock(ServerLevel level) {
        phase = null;
        anchors.clear();
        SREGameTimeComponent.KEY.get(level).setTimeFrozen(previouslyFrozen);
    }

    static void cast(ServerPlayer player, boolean bell) {
        var data = data(player);
        if (data == null || data.level < 7 || !active(player)
                || data.slashCooldown > 0 || player.getCooldowns().isOnCooldown(CharaItems.CUT)) return;
        var round = round(player.serverLevel());
        if (round.owner == null) round.owner = player;
        Vec3 eye = player.getEyePosition().add(0, -.28, 0);
        Vec3 look = player.getLookAngle();
        Vec3 start = clip(player, eye, eye.add(look.scale(.45)));
        Vec3 end = start.add(look.scale(9));
        Vec3 offset = data.level >= 13 ? Vec3.directionFromRotation(0, player.getYRot() + 90).scale(.85).add(0, .32, 0) : Vec3.ZERO;
        var first = data.level >= 13 ? clip(player, start, start.add(offset)) : start;
        var second = data.level >= 13 ? clip(player, start, start.subtract(offset)) : start;
        var slash = new CharaPackets.Slash(first, clip(player, first, end.subtract(offset)), second,
                data.level >= 13 ? clip(player, second, end.add(offset)) : second, player.level().getGameTime() + 17, false);
        boolean aimed = player.isShiftKeyDown() && (bell || crossesBell(player.serverLevel(), slash));
        round.pendingSlashes.put(player.getUUID(), new PendingSlash(player, slash, aimed));
        data.slashCooldown = 560;
        player.getCooldowns().addCooldown(CharaItems.CUT, data.slashCooldown);
        soundWorld(player, CharaSounds.SLASH_WARN);
        round.broadcastSlash(player.serverLevel(), slash);
        data.publish();
    }

    private static Vec3 clip(ServerPlayer caster, Vec3 from, Vec3 to) {
        var delta = to.subtract(from);
        if (delta.lengthSqr() < 1.0E-8) return from;
        if (delta.lengthSqr() > 81) to = from.add(delta.normalize().scale(9));
        return caster.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, caster)).getLocation();
    }

    private static boolean crossesBell(ServerLevel level, CharaPackets.Slash slash) {
        for (int index = 0; index < slash.count(); index++) {
            var hit = level.isBlockInLine(new ClipBlockStateContext(slash.from(index), slash.to(index), state -> state.is(Blocks.BELL)));
            if (hit.getType() == HitResult.Type.BLOCK) return true;
        }
        return false;
    }

    private void broadcastSlash(ServerLevel level, CharaPackets.Slash slash) {
        each(level, viewer -> {
            if (viewer.position().distanceToSqr(slash.start()) <= 64 * 64) ServerPlayNetworking.send(viewer, slash);
        });
    }

    private static boolean intersects(ServerPlayer target, CharaPackets.Slash slash) {
        var bounds = target.getBoundingBox();
        for (int index = 0; index < slash.count(); index++) {
            if (bounds.contains(slash.from(index)) || bounds.clip(slash.from(index), slash.to(index)).isPresent()) return true;
        }
        return false;
    }

    private void tickPendingSlashes(ServerLevel level) {
        if (pendingSlashes.isEmpty()) return;
        long now = level.getGameTime();
        var due = new ArrayList<PendingSlash>();
        var it = pendingSlashes.values().iterator();
        while (it.hasNext()) {
            var entry = it.next();
            if (now >= entry.slash.impact()) {
                due.add(entry);
                it.remove();
            }
        }
        for (var entry : due) detonate(level, entry);
    }

    private void detonate(ServerLevel level, PendingSlash entry) {
        var caster = entry.caster;
        if (caster == null || caster.hasDisconnected() || caster.serverLevel() != level || !active(caster)) return;
        var warning = entry.slash;
        var slash = new CharaPackets.Slash(warning.start(), clip(caster, warning.start(), warning.end()),
                warning.secondStart(), clip(caster, warning.secondStart(), warning.secondEnd()), warning.impact(), true);
        broadcastSlash(level, slash);
        soundWorld(caster, CharaSounds.HEAVY_DAMAGE);
        if (entry.aimedBell) {
            if (!armed && bells < 2) armed = true;
            tell(caster, armed ? "armed" : "spent");
        }
        long now = level.getGameTime();
        var hits = new java.util.concurrent.atomic.AtomicInteger();
        each(level, target -> {
            if (target == caster || locked(level) || !GameUtils.isPlayerAliveAndSurvival(target)
                    || !intersects(target, slash)) return;
            hits.incrementAndGet();
            if (dodge(target, caster) || parry(target, caster)) return;
            var id = target.getUUID();
            CharaRole.breakShield(target, caster);
            cuts.put(id, now + 120);
            vulnerableUntil.put(id, now + 160);
            if (blockedTool(target, target.getUseItem())) target.stopUsingItem();
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, 0));
            target.addEffect(new MobEffectInstance(MobEffects.GLOWING, 60, 0));
            CharaPackets.play(target, CharaPackets.Scene.CUT);
        });
        if (hits.get() == 0 && !entry.aimedBell) {
            var d = data(caster);
            if (d != null) d.later(8, () -> CharaPackets.say(caster, "slash_whiff"));
        }
    }

    public static boolean interceptBell(ServerLevel level) {
        var round = ROUNDS.get(level);
        if (round == null || !round.armed) return false;
        round.armed = false;
        round.bells++;
        each(level, round::sendAtmosphere);
        each(level, p -> {
            tell(p, "nobody");
            sound(p, CharaSounds.CHARA_NOBODY_CAME);
        });
        return true;
    }

    private static boolean paused(ServerLevel level) {
        var refugee = pro.fazeclan.river.stupid_express.modifier.refugee.cca.RefugeeComponent.KEY.get(level);
        return net.exmo.sre.meeting.MeetingManager.isActive(level) || refugee.isAnyRevivals
                || refugee.isPendingRestore || SeventhSealManager.frozen(level) || SeventhSealManager.isBuffering(level)
                || SeventhSealManager.battle(level)
                || MomentManager.isDesperadoActive(level) || SREGameTimeComponent.KEY.get(level).isTimeFrozen();
    }

    private void begin(ServerLevel level) {
        var clock = SREGameTimeComponent.KEY.get(level);
        if (clock.getTime() < 1800) clock.setTime(1800);
        duration = clock.getTime();
        CharaPackets.say(owner, "judgement_start");
        var game = SREGameWorldComponent.KEY.get(level);
        var officers = new ArrayList<ServerPlayer>();
        var others = new ArrayList<ServerPlayer>();
        var rivals = new ArrayList<ServerPlayer>();
        each(level, player -> {
            if (player == owner || !GameUtils.isPlayerAliveAndSurvival(player)) return;
            var role = game.getRole(player);
            if (role == null || role instanceof CharaRole) return;
            if (role.isVigilanteTeam()) officers.add(player);
            else if (role.isInnocent() && !game.isKillerTeam(player)) others.add(player);
            else rivals.add(player);
        });
        if (officers.isEmpty()) {
            var pool = others.isEmpty() ? rivals : others;
            Collections.shuffle(pool);
            pool.sort(Comparator.comparing(player -> !player.getInventory().hasAnyMatching(CharaItems::gun)));
            int count = game.getStartingPlayerCount() >= 12 ? 2 : 1;
            officers.addAll(pool.subList(0, Math.min(pool.size(), count)));
        }
        for (var officer : officers) judges.put(officer.getUUID(), new Judge());
        each(level, player -> {
            if (judges.containsKey(player.getUUID())) CharaPackets.say(player, "resolve");
        });
        var data = data(owner);
        if (data != null) data.later(13, () -> {
            if (running) each(level, listener -> sound(listener, CharaSounds.JUDGE_ALARM));
        });
        setRunning(level, !paused(level));
    }

    private void setRunning(ServerLevel level, boolean value) {
        running = value;

        var d = data(owner);
        if (d != null) {
            d.judgementActive = value;
            d.publish();
        }
        if (value) broadcast(level, false);
        else each(level, p -> CharaPackets.play(p, CharaPackets.Scene.END_JUDGE));
    }

    private void broadcast(ServerLevel level, boolean reveal) {
        var tag = new CompoundTag();
        tag.putFloat("judgement", (float) SREGameTimeComponent.KEY.get(level).getTime() / duration);
        each(level, p -> {
            var packet = tag.copy();
            var judge = judges.get(p.getUUID());
            if (reveal && judge != null) ServerPlayNetworking.send(p, new CharaPackets.WorldFx(
                    CharaPackets.FxType.PULSE, owner.position().add(0, 1, 0)));
            packet.putBoolean("blue", judge != null && judge.shield);
            ServerPlayNetworking.send(p, new CharaPackets.State(packet));
        });
    }

    public static int gunCooldown(ServerPlayer player, int ticks) {
        var round = ROUNDS.get(player.level());
        return round != null && round.running && round.judges.containsKey(player.getUUID())
                ? Math.round(ticks * .7F) : ticks;
    }

    static boolean dodge(Player victim, Player attacker) {
        if (!(victim instanceof ServerPlayer p)) return false;
        var round = ROUNDS.get(p.level());
        if (round == null || !round.running) return false;
        var judge = round.judges.get(p.getUUID());
        if (judge == null) return false;
        long now = p.level().getGameTime();
        if (now < judge.safeUntil) return true;
        if (judge.miss && attacker == round.owner) {
            judge.miss = false;
            judge.safeUntil = now + 18;
            var side = p.getLookAngle().cross(new net.minecraft.world.phys.Vec3(0, 1, 0)).normalize();
            if (!p.level().noCollision(p, p.getBoundingBox().move(side))) side = side.scale(-1);
            if (p.level().noCollision(p, p.getBoundingBox().move(side))) {
                p.push(side.x * .48, .08, side.z * .48);
                p.hurtMarked = true;
            }
            CharaPackets.fx(p, CharaPackets.FxType.MISS, p.position().add(0, 2, 0));
            for (var viewer : List.of(p, round.owner)) {
                CharaPackets.say(viewer, "miss");
                sound(viewer, CharaSounds.JUDGE_EYEFLASH);
            }
            return true;
        }
        if (!judge.shield || attacker == null || attacker == victim) return false;
        judge.shield = false;
        sound(p, CharaSounds.HEART_CRACK);
        round.broadcast(p.serverLevel(), false);
        return true;
    }

    public static boolean locked(Level level) {
        if (!(level instanceof ServerLevel)) return false;
        var round = ROUNDS.get(level);
        return round != null && round.phase != null;
    }

    private void checkJudgement(ServerLevel level, CharaRoleData data) {
        if (!SREGameTimeComponent.KEY.get(level).hasTime()) return;
        var game = SREGameWorldComponent.KEY.get(level);
        int oldJudges = data.judges, oldSurvivors = data.survivors;
        data.judges = data.survivors = 0;
        data.limit = Math.max(1, game.getStartingPlayerCount() / 5);
        each(level, player -> {
            if (player == owner || !GameUtils.isPlayerAliveAndSurvival(player)) return;
            if (judges.containsKey(player.getUUID())) data.judges++;
            data.survivors++;
        });
        if (data.judges == 0 && data.survivors <= data.limit && data.level == 19) {
            data.changeLevel(20);
            advance(owner, data, 19);
            data.publish();
        } else if (oldJudges != data.judges || oldSurvivors != data.survivors || pulse == 10) data.publish();
    }

    private void tick(ServerLevel level) {
        if (phase != null) {
            each(level, viewer -> {
                Vec3 anchor = anchors.computeIfAbsent(viewer.getUUID(), ignored -> viewer.position());
                viewer.setDeltaMovement(Vec3.ZERO);
                if (viewer.position().distanceToSqr(anchor) > .0001)
                    viewer.teleportTo(anchor.x, anchor.y, anchor.z);
            });
            if (level.getServer().getTickCount() - eraseEnd >= 0) {
                if (phase == Finale.PHASE_CHOICE) {
                    startErase(level);
                    return;
                }
                unlock(level);
                var end = SREGameRoundEndComponent.KEY.get(level);
                end.CustomWinnerPlayers.clear();
                // 结算统计晚于职业组件清理，必须在锁定结束时记下唯一胜者。
                end.CustomWinnerPlayers.add(owner.getUUID());
                end.CustomWinnerTitle = Component.translatable("message.noellesroles.chara.erase")
                        .withStyle(style -> style.withFont(org.agmas.noellesroles.Noellesroles.id("ut_pixel")));
                end.CustomWinnerSubtitle = null;
                RoleUtils.customWinnerWin(level, "chara", ModRoles.CHARA.color());
            }
            return;
        }
        var d = data(owner);
        if (d == null || !GameUtils.isPlayerAliveAndSurvival(owner) || owner.serverLevel() != level) {
            leave(level, owner);
            return;
        }
        cuts.values().removeIf(until -> until <= level.getGameTime());
        vulnerableUntil.values().removeIf(until -> until <= level.getGameTime());
        if (owner == null || duration == 0 || d.erased) return;
        boolean pause = paused(level);
        boolean active = !pause && MomentManager.isActive(level, CHARA_JUDGEMENT)
                && !MomentManager.isPaused(level, CHARA_JUDGEMENT);
        if (active != running) setRunning(level, active);
        if (running && ++pulse % 10 == 0) {
            checkJudgement(level, d);
            if (running && pulse % 20 == 0) broadcast(level, pulse % 120 == 0);
        }
    }

    public static void roleChanged(Level world, UUID id) {
        if (world instanceof ServerLevel level && ROUNDS.containsKey(level)
                && level.getPlayerByUUID(id) instanceof ServerPlayer sp) leave(level, sp);
    }

    static void leave(ServerLevel level, ServerPlayer player) {
        var round = ROUNDS.get(level);
        if (round == null) return;
        var id = player.getUUID();
        round.wards.remove(id);
        round.wakeups.remove(id);
        round.wakeups.values().removeIf(progress -> progress.rescuer.equals(id));
        round.stashedWeapons.remove(id);
        if (round.pacifiedKillers.remove(id)) syncPacifiedToKillers(level);
        if (round.owner == null) return;
        round.cuts.remove(id);
        round.vulnerableUntil.remove(id);
        round.pendingSlashes.remove(id);
        if (player == round.owner) {
            round.stop(level);
            round.owner = null;
            player.getCooldowns().removeCooldown(CharaItems.CUT);
            var d = data(player);
            if (d != null) {
                d.slashCooldown = 0;
                d.judgementActive = false;
                d.erased = false;
            }
        }
        if (!player.hasDisconnected()) CharaPackets.play(player, CharaPackets.Scene.CLEAR);
    }

    private static void reset(ServerLevel level) {
        var round = ROUNDS.remove(level);
        syncPacifiedToKillers(level);
        if (round != null) {
            round.bells = 0;
            round.redeemedKillers.clear();
            round.stashedWeapons.clear();
            round.wakeups.clear();
            round.stop(level);
        }
    }

    private void stop(ServerLevel level) {
        if (phase != null) unlock(level);
        if (running) setRunning(level, false);
        if (duration > 0) MomentManager.end(level, CHARA_JUDGEMENT);
        duration = pulse = 0;
        armed = false;
        cuts.clear();
        vulnerableUntil.clear();
        judges.clear();
        pendingSlashes.clear();
        publicTier = 0;
        each(level, p -> {
            CharaPackets.play(p, CharaPackets.Scene.CLEAR);
            sendAtmosphere(p);
        });
    }
}
