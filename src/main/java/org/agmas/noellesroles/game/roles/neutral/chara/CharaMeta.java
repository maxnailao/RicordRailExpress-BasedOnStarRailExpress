package org.agmas.noellesroles.game.roles.neutral.chara;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.*;
import io.wifi.starrailexpress.event.*;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import java.util.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.event.player.*;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.nbt.CompoundTag;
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
import net.minecraft.world.level.ClipBlockStateContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.apocalypse.SeventhSealManager;
import org.agmas.noellesroles.game.moment.*;
import org.agmas.noellesroles.init.*;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.game.roles.vigilante.cowboy.CowboyDuelManager;
import org.agmas.noellesroles.game.roles.neutral.pelican.PelicanManager;
import org.agmas.noellesroles.utils.RoleUtils;

import static org.agmas.noellesroles.game.moment.MomentType.CHARA_JUDGEMENT;
import static org.agmas.noellesroles.game.roles.neutral.chara.CharaRole.*;

/** 每个对局独立保存不可被 LOAD 回滚的次数和效果。 */
public final class CharaMeta {
    static final Map<Level, CharaMeta> ROUNDS = new IdentityHashMap<>();
    final CharaPeaceManager peace = new CharaPeaceManager();
    final CharaVisionManager vision = new CharaVisionManager(this);
    final Map<UUID, Long> vulnerableUntil = new HashMap<>();
    private final Set<UUID> fallenPlayers = new HashSet<>();
    static final Map<ServerLevel, Set<UUID>> PACIFIED_AT_END = new IdentityHashMap<>();
    private static final Map<ServerLevel, Set<UUID>> FALLEN_AT_END = new IdentityHashMap<>();
    private static final Set<UUID> COMMAND_FORCED_CHARA = new HashSet<>();

    public static void onRoleForcedByCommand(ServerPlayer executor, ServerPlayer target, SRERole previousRole, SRERole newRole) {
        if (target == null || target.hasDisconnected()) return;
        if (newRole == ModRoles.CHARA) {
            COMMAND_FORCED_CHARA.add(target.getUUID());
            if (executor == null || executor == target) {
                CharaPackets.say(target, "meta.cmd_force_self");
            } else {
                if (!executor.hasDisconnected()) CharaPackets.say(executor, "meta.cmd_force_other", target.getScoreboardName());
                CharaPackets.say(target, "meta.cmd_force_target", executor.getScoreboardName());
            }
        } else if (previousRole == ModRoles.CHARA) {
            COMMAND_FORCED_CHARA.remove(target.getUUID());
            var listener = executor != null && !executor.hasDisconnected() ? executor : target;
            CharaPackets.say(listener, "meta.cmd_force_cancel");
        }
    }

    public static void onRoleReassigned(ServerPlayer target, SRERole oldRole, SRERole newRole) {
        if (target == null || target.hasDisconnected()) return;
        if (newRole == ModRoles.CHARA) {
            COMMAND_FORCED_CHARA.remove(target.getUUID());
            CharaPackets.say(target, "meta.cmd_change_in");
        } else if (oldRole == ModRoles.CHARA) {
            CharaPackets.say(target, "meta.cmd_change_out");
        }
    }

    static boolean consumeCommandForced(UUID id) {
        return id != null && COMMAND_FORCED_CHARA.remove(id);
    }

    static void clearCommandForced(UUID id) {
        if (id != null) COMMAND_FORCED_CHARA.remove(id);
    }

    static void clearAllCommandForced() {
        COMMAND_FORCED_CHARA.clear();
    }

    static void markFallen(ServerPlayer player) {
        if (player != null) round(player.serverLevel()).fallenPlayers.add(player.getUUID());
    }

    public static boolean isSettlementFrisk(ServerLevel level, UUID id) {
        if (level == null || id == null) return false;
        var online = level.getServer().getPlayerList().getPlayer(id);
        var d = CharaRole.data(online);
        if (d != null) return d.level < 2;
        var round = ROUNDS.get(level);
        if (round != null && round.fallenPlayers.contains(id)) return false;
        return !FALLEN_AT_END.getOrDefault(level, Set.of()).contains(id);
    }

    static CharaMeta round(ServerLevel level) {
        return ROUNDS.computeIfAbsent(level, ignored -> new CharaMeta());
    }

    static void markRecentKill(ServerLevel level, UUID id, int ticks) {
        CharaPeaceManager.markRecentKill(level, id, ticks);
    }

    static void markRecentBody(ServerLevel level, UUID id, int ticks) {
        CharaPeaceManager.markRecentBody(level, id, ticks);
    }

    static boolean hasRecentKill(ServerLevel level, UUID id) {
        return CharaPeaceManager.hasRecentKill(level, id);
    }

    static boolean hasRecentBody(ServerLevel level, UUID id) {
        return CharaPeaceManager.hasRecentBody(level, id);
    }

    static void grantSaveImmunity(ServerPlayer player, int ticks) {
        CharaPeaceManager.grantSaveImmunity(player, ticks);
    }

    static boolean isSaveImmune(ServerLevel level, UUID id) {
        return CharaPeaceManager.isSaveImmune(level, id);
    }

    private static void syncPacifiedToKillers(ServerLevel level) {
        CharaPeaceManager.syncPacifiedToKillers(level);
    }

    private static java.util.function.Predicate<Player> localPacified = player -> false;

    public static void setLocalPacifiedProbe(java.util.function.Predicate<Player> probe) {
        localPacified = probe;
    }

    public static boolean isPacified(Level level, Player player) {
        if (level != null && level.isClientSide) return localPacified.test(player);
        return CharaPeaceManager.isPacified(level, player);
    }

    public static boolean hasPacified(ServerLevel level) {
        return CharaPeaceManager.hasPacified(level);
    }

    public static boolean checkBeforeSettlement(ServerLevel level) {
        var round = ROUNDS.get(level);
        if (round == null || !round.running || round.owner == null || paused(level)) return false;
        var data = data(round.owner);
        if (data != null && GameUtils.isPlayerAliveAndSurvival(round.owner)) round.checkJudgement(level, data);
        return locked(level);
    }

    static boolean wasPacified(ServerLevel level, Player player) {
        return CharaPeaceManager.wasPacified(level, player);
    }

    public static boolean pacify(ServerLevel level, ServerPlayer target, ServerPlayer frisk) {
        return CharaPeaceManager.pacify(level, target, frisk);
    }

    public static boolean disarmed(Player player) {
        return CharaPeaceManager.disarmed(player);
    }

    static void calm(ServerPlayer owner, ServerPlayer target) {
        CharaPeaceManager.calm(owner, target);
    }

    static void protect(ServerPlayer owner, ServerPlayer target) {
        CharaPeaceManager.protect(owner, target);
    }

    static void withdraw(ServerPlayer owner) {
        CharaPeaceManager.withdraw(owner);
    }

    static boolean hasWard(ServerPlayer target) {
        return CharaPeaceManager.hasWard(target);
    }

    private static boolean saveLife(Player victim, Player killer) {
        return CharaPeaceManager.saveLife(victim, killer);
    }

    private static boolean canWake(ServerLevel level, ServerPlayer rescuer, ServerPlayer pacified) {
        return CharaPeaceManager.canWake(level, rescuer, pacified);
    }

    private static void touchWake(ServerLevel level, ServerPlayer rescuer, ServerPlayer pacified) {
        CharaPeaceManager.touchWake(level, rescuer, pacified);
    }

    private void tickPeace(ServerLevel level) {
        peace.tickPeace(level);
    }

    private record PendingSlash(ServerPlayer caster, CharaPackets.Slash slash, boolean aimedBell) {}
    private final Map<UUID, Long> cuts = new HashMap<>();
    final Map<UUID, Judge> judges = new HashMap<>();
    ServerPlayer owner;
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
    int bells, pulse, duration, eraseEnd;
    private int timeRemaining, initialDuration, maxDuration;
    boolean armed, running, previouslyFrozen;

    static final class Judge {
        boolean miss = true, shield = true;
        long safeUntil;
    }


    static void track(ServerPlayer p) {
        round(p.serverLevel()).hasChara = true;
    }

    private static void noisy(ServerPlayer p) {
        CharaVisionManager.noisy(p);
    }

    private void clearVision(ServerPlayer p) {
        vision.clearVision(p);
    }

    private boolean hasChara;
    int lockUntil = -1, nextLock = 120;

    int lockInterval() { return judges.size() == 1 ? 80 : 120; }

    private void vision(ServerLevel level) {
        vision.vision(level);
    }

    static void flashVessel(ServerPlayer victim, ServerPlayer attacker) {
        CharaVisionManager.flashVessel(victim, attacker);
    }


    private void syncForms(ServerLevel level) {
        vision.syncForms(level);
    }

    static void register() {
        OnRevolverUsed.EVENT.register((p, target) -> noisy(p));
        OnKillPlayerTriggered.EVENT.register((victim, body, killer, reason, forced) -> {
            if (killer instanceof ServerPlayer p) noisy(p);
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            syncPacifiedToKillers(handler.player.serverLevel());
            var round = ROUNDS.get(handler.player.serverLevel());
            if (round != null) {
                round.vision.observers.remove(handler.player.getUUID());
                round.sendAtmosphere(handler.player);
                if (round.phase == Finale.PHASE_CHOICE) CharaPackets.play(handler.player, CharaPackets.Scene.WAIT);
                if (round.phase == Finale.PHASE_ERASE) CharaPackets.play(handler.player, CharaPackets.Scene.ERASE);
            }
        });
        OnGameStarted.EVENT.register(level -> {
            PACIFIED_AT_END.remove(level);
            FALLEN_AT_END.remove(level);
            reset(level);
            var tag = new CompoundTag();
            tag.putBoolean("charaRoundStart", true);
            each(level, p -> ServerPlayNetworking.send(p, new CharaPackets.State(tag)));
        });
        OnRoleSkillUse.BEFORE.register((player, role) -> !isPacified(player.level(), player));
        AfterShieldAllowPlayerDeathWithKiller.EVENT.register(CharaRole.CHARA_WARD_PHASE,
                (victim, killer, reason) -> bypassHealth(victim, reason) || !saveLife(victim, killer));
        AllowPlayerDeathWithKiller.EVENT.register((victim, killer, reason) ->
                GameUtils.isForcedDeathInProgress(victim) || (killer == null || !isPacified(victim.level(), killer)) && !dodge(victim, killer));
        OnGameEnd.EVENT.register((level, game) -> {
            var round = ROUNDS.get(level);
            var fallen = new HashSet<UUID>();
            if (round != null) {
                var redeemedAlive = new HashSet<UUID>();
                each(level, player -> {
                    if (round.peace.redeemedKillers.contains(player.getUUID()) && GameUtils.isPlayerAliveAndSurvival(player))
                        redeemedAlive.add(player.getUUID());
                });
                PACIFIED_AT_END.put(level, Set.copyOf(redeemedAlive));
                fallen.addAll(round.fallenPlayers);
            }
            // 结算只公开卡片所需的最终身份，不下发旁观者的血量、阶段或灵魂状态。
            var identities = new CompoundTag();
            each(level, p -> {
                var d = CharaRole.data(p);
                if (d != null) {
                    boolean isFallen = d.level >= 2;
                    if (isFallen) fallen.add(p.getUUID());
                    else fallen.remove(p.getUUID());
                    identities.putBoolean(p.getStringUUID(), isFallen);
                }
            });
            for (UUID id : fallen) identities.putBoolean(id.toString(), true);
            FALLEN_AT_END.put(level, Set.copyOf(fallen));
            if (!identities.isEmpty()) {
                var tag = new CompoundTag();
                tag.put("charaSettlement", identities);
                each(level, p -> ServerPlayNetworking.send(p, new CharaPackets.State(tag)));
            }
            reset(level);
        });
        ServerWorldEvents.UNLOAD.register((server, level) -> {
            PACIFIED_AT_END.remove(level);
            FALLEN_AT_END.remove(level);
            reset(level);
        });
        ServerTickEvents.END_WORLD_TICK.register(level -> {
            var round = ROUNDS.get(level);
            if (round == null) return;
            if (SREGameWorldComponent.KEY.get(level).getGameStatus() == SREGameWorldComponent.GameStatus.ACTIVE)
                round.syncForms(level);
            round.tickPeace(level);
            round.tickPendingSlashes(level);
            if (round.owner != null) round.tick(level);
            if (!round.running && round.hasChara && level.getGameTime() % 10 == 0) {
                round.hasChara = false;
                round.vision(level);
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
                leave(handler.player.serverLevel(), handler.player));
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((p, from, to) -> {
            if (CowboyDuelManager.isInDuel(p.getUUID()) || from != to && CowboyDuelManager.CUSTOM_LEVEL != null
                    && (from == CowboyDuelManager.CUSTOM_LEVEL || to == CowboyDuelManager.CUSTOM_LEVEL)) return;
            leave(from, p);
        });
        // 最终死亡事件发生在掉落之后，临时枪必须提前回收。
        OnPlayerDeathWithKiller.EVENT.register((victim, killer, reason) -> {
            var r = ROUNDS.get(victim.level());
            if (r != null && r.duration > 0 && victim instanceof ServerPlayer p) strip(p);
        });
        OnPlayerDeathWithKiller.FINAL_EVENT.register((victim, killer, reason) -> {
            if (!(victim instanceof ServerPlayer sp)) return;
            var round = ROUNDS.get(sp.level());
            var data = data(sp);
            if (data != null) data.judgeLoss = round != null && round.owner == sp && round.running
                    && (Noellesroles.id("chara_genocide_timeout").equals(reason)
                    || killer != null && round.judges.containsKey(killer.getUUID()));
            boolean byChara = round != null && round.running && killer == round.owner && sp != round.owner;
            boolean fell = round != null && round.running && round.judges.containsKey(sp.getUUID());
            leave(sp.serverLevel(), sp);
            if (fell) round.judgeFell(sp, byChara);
            else if (byChara) {
                int bonus = round.addTime(sp.serverLevel(), 100);
                round.broadcast(sp.serverLevel(), "kill", sp, bonus > 0 ? 5 : 0);
            }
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
        return disarmed(p) && CharaItems.killerTool(stack) || sealed(p) && defensive(stack);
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
        if (round.duration > 0 && round.owner != p) return;
        if (round.owner == null || !GameUtils.isPlayerAliveAndSurvival(round.owner) || d.level >= 19) round.owner = p;
        round.updateAtmosphere(level, Math.max(round.publicTier, d.level >= 13 ? 13 : 7));
        if (previous < 7) d.equip();
        CharaReplay.levelMilestone(p, previous, d.level);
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
            CharaReplay.eraseChoice(p);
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
        CharaReplay.eraseDone(owner);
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
        Vec3 end = start.add(look.scale(isGenocideOwner(player) ? 11 : 9));
        Vec3 offset = data.level >= 13 ? Vec3.directionFromRotation(0, player.getYRot() + 90).scale(.85).add(0, .32, 0) : Vec3.ZERO;
        var first = data.level >= 13 ? clip(player, start, start.add(offset)) : start;
        var second = data.level >= 13 ? clip(player, start, start.subtract(offset)) : start;
        var slash = new CharaPackets.Slash(first, clip(player, first, end.subtract(offset)), second,
                data.level >= 13 ? clip(player, second, end.add(offset)) : second, player.level().getGameTime() + 17, false);
        boolean aimed = player.isShiftKeyDown() && (bell || crossesBell(player.serverLevel(), slash));
        round.pendingSlashes.put(player.getUUID(), new PendingSlash(player, slash, aimed));
        data.slashCooldown = isGenocideOwner(player) ? 280 : 560;
        player.getCooldowns().addCooldown(CharaItems.CUT, data.slashCooldown);
        soundWorld(player, CharaSounds.SLASH_WARN);
        round.broadcastSlash(player.serverLevel(), slash);
        data.publish();
    }

    private static Vec3 clip(ServerPlayer caster, Vec3 from, Vec3 to) {
        var delta = to.subtract(from);
        if (delta.lengthSqr() < 1.0E-8) return from;
        int range = isGenocideOwner(caster) ? 11 : 9;
        if (delta.lengthSqr() > range * range) to = from.add(delta.normalize().scale(range));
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
            boolean newlyArmed = !armed && bells < 2;
            if (newlyArmed) {
                armed = true;
                CharaReplay.bellArm(caster);
            }
            tell(caster, armed ? "armed" : "spent");
        }
        long now = level.getGameTime();
        var hits = new java.util.concurrent.atomic.AtomicInteger();
        var struck = new ArrayList<ServerPlayer>();
        each(level, target -> {
            if (target == caster || locked(level) || !GameUtils.isPlayerAliveAndSurvival(target)
                    || !intersects(target, slash)) return;
            hits.incrementAndGet();
            if (dodge(target, caster, false) || parry(target, caster)) return;
            struck.add(target);
            var id = target.getUUID();
            flashVessel(target, caster);
            CharaRole.breakShield(target, caster);
            cuts.put(id, now + 120);
            vulnerableUntil.put(id, now + 160);
            if (blockedTool(target, target.getUseItem())) target.stopUsingItem();
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, 0));
            target.addEffect(new MobEffectInstance(MobEffects.GLOWING, 60, 0));
            CharaPackets.play(target, CharaPackets.Scene.CUT);
        });
        CharaReplay.slashHit(caster, struck, slash.count() > 1);
        if (hits.get() == 0 && !entry.aimedBell) {
            var d = data(caster);
            if (d != null) d.later(8, () -> CharaPackets.say(caster, "slash_whiff"));
        }
    }

    static int bellCutsUsed(ServerLevel level) {
        var round = ROUNDS.get(level);
        return round == null ? 0 : round.bells;
    }

    public static boolean interceptBell(ServerLevel level) {
        var round = ROUNDS.get(level);
        if (round == null || !round.armed) return false;
        round.armed = false;
        round.bells++;
        if (round.owner != null && !round.owner.hasDisconnected()) {
            var ownerData = data(round.owner);
            if (ownerData != null) ownerData.publish();
        }
        CharaReplay.bellCut();
        each(level, round::sendAtmosphere);
        var tag = new CompoundTag();
        tag.putInt("nobodyCameTicks", 240);
        each(level, p -> {
            tell(p, "nobody");
            ServerPlayNetworking.send(p, new CharaPackets.State(tag));
        });
        return true;
    }

    private static boolean paused(ServerLevel level) {
        var round = ROUNDS.get(level);
        if (round != null && round.owner != null
                && (CowboyDuelManager.isDueling(round.owner) || ModEffects.isInAnyDomain(round.owner))) return true;
        var refugee = pro.fazeclan.river.stupid_express.modifier.refugee.cca.RefugeeComponent.KEY.get(level);
        return net.exmo.sre.meeting.MeetingManager.isActive(level) || refugee.isAnyRevivals
                || refugee.isPendingRestore || SeventhSealManager.frozen(level) || SeventhSealManager.isBuffering(level)
                || SeventhSealManager.battle(level)
                || MomentManager.isDesperadoActive(level) || SREGameTimeComponent.KEY.get(level).isTimeFrozen();
    }

    public static boolean isExemptRole(SREGameWorldComponent game, ServerPlayer player) {
        var role = game.getRole(player);
        return role == ModRoles.ZHUIMU || role == ModRoles.PIGE || role == ModRoles.MONOKUMA;
    }

    public static boolean isCountedAlive(ServerPlayer player) {
        return GameUtils.isPlayerAliveAndSurvival(player) || PelicanManager.isStashedAlive(player);
    }

    private void begin(ServerLevel level) {
        var clock = SREGameTimeComponent.KEY.get(level);

        var game = SREGameWorldComponent.KEY.get(level);
        var officers = new ArrayList<ServerPlayer>();
        var others = new ArrayList<ServerPlayer>();
        var rivals = new ArrayList<ServerPlayer>();
        each(level, player -> {
            if (player == owner || !isCountedAlive(player) || isExemptRole(game, player) || PelicanManager.isStashed(player)) return;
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
        initialJudges = judges.size();
        initialSurvivors = 0;
        each(level, p -> {
            if (p != owner && isCountedAlive(p) && !isExemptRole(game, p)) initialSurvivors++;
        });
        soloPreview = initialJudges == 0 && initialSurvivors == 0;
        hurrySent = false;
        initialDuration = Math.min(2700, 1800 + initialJudges * 300);
        maxDuration = initialDuration + 600;
        timeRemaining = initialDuration;
        duration = initialDuration;
        CharaReplay.genocideStart(owner, officers, initialDuration);
        if (clock.getTime() < initialDuration) clock.setTime(initialDuration);
        var ownerData = data(owner);
        if (ownerData != null) ownerData.awaken(owner);
        each(level, officer -> {
            if (!judges.containsKey(officer.getUUID())) return;
            if (!officer.getInventory().hasAnyMatching(CharaItems::gun)) {
                var gun = new ItemStack(TMMItems.REVOLVER);
                CustomData.update(DataComponents.CUSTOM_DATA, gun, tag -> tag.putBoolean("chara_judge_gun", true));
                if (!officer.getInventory().add(gun)) officer.getInventory().placeItemBackInInventory(gun);
                CharaPackets.say(officer, "genocide_judge_gun");
            }
        });
        openingSent = false;
        lockUntil = -1;
        nextLock = lockInterval();
        setRunning(level, !paused(level));
    }

    private void setRunning(ServerLevel level, boolean value) {
        running = value;
        buffs(owner, value);
        updateLastJudge(level);

        var d = data(owner);
        if (d != null) {
            d.judgementActive = value;
            d.publish();
        }
        if (value) {
            boolean opening = !openingSent;
            if (opening) {
                openingSent = true;
                SREWorldBlackoutComponent.KEY.get(level).triggerBlackout(false, 70);
                each(level, officer -> {
                    if (judges.containsKey(officer.getUUID()) && GameUtils.isPlayerAliveAndSurvival(officer))
                        CharaPackets.fx(officer, CharaPackets.FxType.JUDGE_AWAKEN, officer.position());
                });
                if (d != null) d.later(12, () -> {
                    if (!running || owner == null || owner.hasDisconnected()) return;
                    CharaPackets.say(owner, "judgement_start");
                    each(level, player -> {
                        if (judges.containsKey(player.getUUID()) && GameUtils.isPlayerAliveAndSurvival(player))
                            CharaPackets.say(player, "resolve");
                    });
                });
            }
            broadcast(level, opening ? "start" : "", null);
            vision(level);
        } else each(level, p -> {
            clearVision(p);
            CharaPackets.play(p, CharaPackets.Scene.END_JUDGE);
        });
    }

    private int initialJudges, initialSurvivors;
    private boolean openingSent, soloPreview, hurrySent;
    private static final AttributeModifier SPEED = new AttributeModifier(Noellesroles.id("chara_genocide_speed"), .12, Operation.ADD_MULTIPLIED_TOTAL);
    private static final AttributeModifier KB = new AttributeModifier(Noellesroles.id("chara_genocide_kb"), .40, Operation.ADD_VALUE);
    private static final AttributeModifier LAST = new AttributeModifier(Noellesroles.id("chara_last_judge_speed"), .08, Operation.ADD_MULTIPLIED_TOTAL);

    private static void buffs(ServerPlayer p, boolean enabled) {
        if (p == null) return;
        var speed = p.getAttribute(Attributes.MOVEMENT_SPEED);
        var kb = p.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
        if (speed != null) {
            speed.removeModifier(SPEED.id());
            if (enabled) speed.addTransientModifier(SPEED);
        }
        if (kb != null) {
            kb.removeModifier(KB.id());
            if (enabled) kb.addTransientModifier(KB);
        }
    }

    private void updateLastJudge(ServerLevel level) {
        if (running && judges.size() == 1) nextLock = Math.min(nextLock, pulse + 80);
        each(level, p -> {
            var speed = p.getAttribute(Attributes.MOVEMENT_SPEED);
            if (speed == null) return;
            speed.removeModifier(LAST.id());
            if (running && judges.size() == 1 && judges.containsKey(p.getUUID())) speed.addTransientModifier(LAST);
        });
    }

    private static void strip(ServerPlayer p) {
        var speed = p.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) speed.removeModifier(LAST.id());
        p.getInventory().clearOrCountMatchingItems(stack -> stack.getOrDefault(DataComponents.CUSTOM_DATA,
                CustomData.EMPTY).copyTag().getBoolean("chara_judge_gun"), -1, p.inventoryMenu.getCraftSlots());
    }

    static boolean isGenocideOwner(ServerPlayer player) {
        var round = ROUNDS.get(player.level());
        return round != null && round.running && round.owner == player;
    }

    static boolean counter(ServerPlayer player, Player attacker, CharaRoleData d) {
        var round = round(player.serverLevel());
        long now = player.level().getGameTime();
        round.vision.parried.put(attacker.getUUID(), now + 60);
        if (!isGenocideOwner(player)) return false;
        d.knifeAt = 0;
        player.getCooldowns().removeCooldown(CharaItems.KNIFE);
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 30, 1));
        if (!(attacker instanceof ServerPlayer target) || target.level() != player.level()
                || player.distanceToSqr(target) > 324) return false;
        var start = player.getEyePosition();
        var end = target.position().add(0, target.getBbHeight() * .65, 0);
        round.broadcastSlash(player.serverLevel(), new CharaPackets.Slash(start, end, start, start, now, true));
        flashVessel(target, player);
        breakShield(target, player);
        round.vulnerableUntil.merge(target.getUUID(), now + 80, Math::max);
        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 0));
        target.addEffect(new MobEffectInstance(MobEffects.GLOWING, 40, 0));
        soundWorld(target, CharaSounds.HEAVY_DAMAGE);
        d.narrate(player, "genocide_counter");
        return true;
    }

    private void judgeFell(ServerPlayer victim, boolean byChara) {
        if (owner == null || owner.hasDisconnected()) return;
        var level = victim.serverLevel();
        if (!byChara) {
            CharaReplay.judgeFell(victim, 0);
            broadcast(level, "fell", victim, 0);
            return;
        }
        var d = data(owner);
        if (d != null && d.slashCooldown > 0) {
            d.slashCooldown /= 2;
            owner.getCooldowns().removeCooldown(CharaItems.CUT);
            if (d.slashCooldown > 0) owner.getCooldowns().addCooldown(CharaItems.CUT, d.slashCooldown);
            d.publish();
        }
        if (judges.isEmpty()) CharaPackets.say(owner, "genocide_last_judge_dead");
        int bonus = addTime(level, 300);
        int bonusSeconds = Math.ceilDiv(bonus, 20);
        CharaReplay.judgeFell(victim, bonusSeconds);
        broadcast(level, "fell", victim, bonusSeconds);
    }

    private int addTime(ServerLevel level, int ticks) {
        int before = timeRemaining;
        timeRemaining = Math.min(maxDuration, timeRemaining + ticks);
        var clock = SREGameTimeComponent.KEY.get(level);
        if (clock.getTime() < timeRemaining) clock.setTime(timeRemaining);
        duration = Math.max(duration, timeRemaining);
        return timeRemaining - before;
    }

    void broadcast(ServerLevel level, String event, ServerPlayer dead) {
        broadcast(level, event, dead, 0);
    }

    private void broadcast(ServerLevel level, String event, ServerPlayer dead, int bonusSeconds) {
        if (owner == null) return;
        var tag = new CompoundTag();
        tag.putString("judgement", event);
        tag.putBoolean("running", running);
        tag.putUUID("owner", owner.getUUID());
        tag.putInt("time", timeRemaining);
        tag.putInt("duration", Math.max(1, Math.max(initialDuration, timeRemaining)));
        tag.putInt("bonus", bonusSeconds);
        tag.putInt("initial", initialJudges);
        tag.putInt("initialSurvivors", initialSurvivors);
        tag.putInt("judges", judges.size());
        if ("start".equals(event)) {
            tag.putDouble("x", owner.getX());
            tag.putDouble("y", owner.getY());
            tag.putDouble("z", owner.getZ());
        }
        each(level, p -> {
            if (p != owner && p != dead && isCountedAlive(p) && !isExemptRole(SREGameWorldComponent.KEY.get(level), p))
                tag.putInt("survivors", tag.getInt("survivors") + 1);
        });
        each(level, p -> {
            var packet = tag.copy();
            var judge = judges.get(p.getUUID());
            packet.putInt("viewer", p == owner ? 2 : judge == null ? 0 : 1);
            packet.putBoolean("blue", judge != null && judge.shield);
            packet.putBoolean("miss", judge != null && judge.miss);
            ServerPlayNetworking.send(p, new CharaPackets.State(packet));
        });
    }

    public static int gunCooldown(ServerPlayer player, int ticks) {
        var round = ROUNDS.get(player.level());
        return round != null && round.running && round.judges.containsKey(player.getUUID())
                ? Math.round(ticks * .7F) : ticks;
    }

    public static boolean dodge(Player victim, Player attacker) {
        return dodge(victim, attacker, true);
    }

    public static boolean dodge(Player victim, Player attacker, boolean allowMiss) {
        if (!(victim instanceof ServerPlayer p)) return false;
        var round = ROUNDS.get(p.level());
        if (round == null || !round.running) return false;
        var judge = round.judges.get(p.getUUID());
        if (judge == null) return false;
        long now = p.level().getGameTime();
        if (now < judge.safeUntil) return true;
        if (allowMiss && judge.miss && attacker == round.owner) {
            judge.miss = false;
            judge.safeUntil = now + 18;
            var side = p.getLookAngle().cross(new net.minecraft.world.phys.Vec3(0, 1, 0)).normalize();
            if (!p.level().noCollision(p, p.getBoundingBox().move(side))) side = side.scale(-1);
            if (p.level().noCollision(p, p.getBoundingBox().move(side))) {
                p.push(side.x * .48, .08, side.z * .48);
                p.hurtMarked = true;
            }
            CharaPackets.fx(p, CharaPackets.FxType.MISS, p.position().add(0, 2, 0));
            CharaReplay.judgeMiss(p, attacker);
            for (var viewer : List.of(p, round.owner)) {
                CharaPackets.say(viewer, "miss");
                sound(viewer, CharaSounds.JUDGE_EYEFLASH);
            }
            round.broadcast(p.serverLevel(), "", null);
            return true;
        }
        if (!judge.shield || attacker == null || attacker == victim) return false;
        judge.shield = false;
        judge.safeUntil = now + 12;
        CharaReplay.judgeShield(p, attacker);
        sound(p, CharaSounds.HEART_CRACK);
        round.broadcast(p.serverLevel(), "", null);
        return true;
    }

    public static boolean locked(Level level) {
        if (!(level instanceof ServerLevel)) return false;
        var round = ROUNDS.get(level);
        return round != null && round.phase != null;
    }

    private void checkJudgement(ServerLevel level, CharaRoleData data) {
        var game = SREGameWorldComponent.KEY.get(level);
        int oldJudges = data.judges, oldSurvivors = data.survivors;
        data.judges = data.survivors = 0;
        data.limit = Math.max(1, game.getStartingPlayerCount() / 5);
        each(level, player -> {
            if (player == owner || !isCountedAlive(player) || isExemptRole(game, player)) return;
            if (judges.containsKey(player.getUUID())) data.judges++;
            data.survivors++;
        });
        if (!soloPreview && data.judges == 0 && data.survivors <= data.limit && data.level == 19) {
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
        if (owner != null && owner.serverLevel() != level && CowboyDuelManager.isInDuel(owner.getUUID())) {
            if (running) setRunning(level, false);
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
        if (!running) return;
        timeRemaining = Math.max(0, timeRemaining - 1);
        if (timeRemaining == 300 && !hurrySent) {
            hurrySent = true;
            CharaPackets.say(owner, "genocide_hurry");
        }
        if (timeRemaining == 0) {
            checkJudgement(level, d);
            if (locked(level) || !running || d.level >= 20) return;
            var doomed = owner;
            d.judgeLoss = true;
            CharaReplay.genocideTimeout(doomed);
            CharaPackets.say(doomed, "genocide_timeout");
            each(level, p -> {
                sound(p, CharaSounds.HEART_SHATTER);
                CharaPackets.hud(p, "genocide.timeout", 0xFF3047);
            });
            GameUtils.forceKillPlayer(doomed, true, null, Noellesroles.id("chara_genocide_timeout"));
            if (running || duration > 0) stop(level);
            return;
        }
        if (++pulse % 10 == 0) {
            checkJudgement(level, d);
            if (running) vision(level);
            if (running && pulse % 20 == 0) broadcast(level, "", null);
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
        if (CharaRole.fallen(player)) round.fallenPlayers.add(id);
        round.vision.observers.remove(id);
        if (round.duration > 0) strip(player);
        if (round.judges.remove(id) != null) round.updateLastJudge(level);
        round.clearVision(player);
        round.vision.lastPos.remove(id);
        round.vision.noise.remove(id);
        round.vision.parried.remove(id);
        round.peace.wards.remove(id);
        round.peace.wakeups.remove(id);
        round.peace.wakeups.values().removeIf(progress -> progress.rescuer().equals(id));
        round.peace.stashedWeapons.remove(id);
        round.peace.redeemedKillers.remove(id);
        if (round.peace.pacifiedKillers.remove(id)) syncPacifiedToKillers(level);
        round.cuts.remove(id);
        round.vulnerableUntil.remove(id);
        round.pendingSlashes.remove(id);
        if (player == round.owner) {
            buffs(player, false);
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
        if (round.owner != null && !player.hasDisconnected()) CharaPackets.play(player, CharaPackets.Scene.CLEAR);
    }

    private static void reset(ServerLevel level) {
        var round = ROUNDS.remove(level);
        syncPacifiedToKillers(level);
        if (round != null) {
            round.bells = 0;
            round.peace.redeemedKillers.clear();
            round.peace.stashedWeapons.clear();
            round.peace.wakeups.clear();
            round.stop(level);
        }
    }

    private void stop(ServerLevel level) {
        if (phase != null) unlock(level);
        if (running) setRunning(level, false);
        if (duration > 0) MomentManager.end(level, CHARA_JUDGEMENT);
        if (duration > 0) each(level, CharaMeta::strip);
        each(level, this::clearVision);
        duration = pulse = 0;
        timeRemaining = initialDuration = maxDuration = 0;
        lockUntil = -1;
        nextLock = 120;
        openingSent = false;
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
