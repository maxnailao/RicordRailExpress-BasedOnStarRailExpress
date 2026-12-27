package org.agmas.noellesroles.game.roles.neutral.chara;

import io.wifi.starrailexpress.cca.*;
import io.wifi.starrailexpress.event.*;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.index.tag.TMMItemTags;
import java.util.*;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.event.player.*;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.ai.attributes.*;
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
    private static final AttributeModifier SPEED = new AttributeModifier(Noellesroles.id("chara_judgement"),
            .06, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    private final Map<UUID, Long> cuts = new HashMap<>();
    private final Map<UUID, Judge> judges = new HashMap<>();
    private ServerPlayer owner;
    private CharaPackets.Slash pending;
    private boolean aimedBell, sneaking;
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

    private int bells, pulse, duration, eraseEnd;
    private boolean armed, running, previouslyFrozen;

    private static final class Judge {
        boolean miss = true, shield = true;
        long safeUntil;
    }

    static void register() {
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            var round = ROUNDS.get(handler.player.serverLevel());
            if (round != null) round.sendAtmosphere(handler.player);
        });
        OnGameStarted.EVENT.register(CharaMeta::reset);
        AllowPlayerDeathWithKiller.EVENT.register((victim, killer, reason) ->
                GameUtils.isForcedDeathInProgress(victim) || !dodge(victim, killer));
        OnGameEnd.EVENT.register((level, game) -> reset(level));
        ServerWorldEvents.UNLOAD.register((server, level) -> reset(level));
        ServerTickEvents.END_WORLD_TICK.register(level -> {
            var round = ROUNDS.get(level);
            if (round != null && round.owner != null) round.tick(level);
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
                leave(handler.player.serverLevel(), handler.player));
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((p, from, to) -> leave(from, p));
        OnPlayerDeathWithKiller.FINAL_EVENT.register((victim, killer, reason) -> {
            if (victim instanceof ServerPlayer sp) leave(sp.serverLevel(), sp);
        });
        UseItemCallback.EVENT.register((p, level, hand) -> {
            var stack = p.getItemInHand(hand);
            return blockedTool(p, stack) ? InteractionResultHolder.fail(stack) : InteractionResultHolder.pass(stack);
        });
        UseBlockCallback.EVENT.register((p, level, hand, hit) ->
                blockedTool(p, p.getItemInHand(hand)) ? InteractionResult.FAIL : InteractionResult.PASS);
        UseEntityCallback.EVENT.register((p, level, hand, target, hit) ->
                blockedTool(p, p.getItemInHand(hand)) ? InteractionResult.FAIL : InteractionResult.PASS);
        AttackEntityCallback.EVENT.register((p, level, hand, target, hit) ->
                blockedTool(p, p.getItemInHand(hand)) ? InteractionResult.FAIL : InteractionResult.PASS);
    }

    public static boolean fireBlocked(ServerPlayer p) {
        return locked(p.level()) || sealed(p);
    }

    public static boolean blockedTool(Player p, ItemStack stack) {
        return sealed(p) && (stack.is(TMMItemTags.GUNS) || stack.is(TMMItems.SNIPER_RIFLE)
                || stack.is(TMMItems.XM_20) || stack.is(ModItems.SHORT_SHOTGUN) || stack.is(TMMItems.BAT)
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
        d.level = lv;
        d.souls = lv == 20 ? d.threshold + 20 : (Math.max(0, lv - 2) * d.threshold + 16) / 17;
        d.equip();
        advance(p, d, 0);
        d.publish();
    }

    static void advance(ServerPlayer p, CharaRoleData d, int previous) {
        if (d.level < 7 || !GameUtils.isPlayerAliveAndSurvival(p) || locked(p.level())) return;
        var level = p.serverLevel();
        var round = ROUNDS.computeIfAbsent(level, ignored -> new CharaMeta());
        round.owner = p;
        round.updateAtmosphere(level, d.level >= 13 ? 13 : 7);
        if (previous < 7 && !p.getInventory().hasAnyMatching(s -> s.is(CharaItems.CUT)))
            give(p, new ItemStack(CharaItems.CUT));
        if (d.level == 19 && previous < 19 && round.duration == 0) {
            if (MomentManager.trigger(level, CHARA_JUDGEMENT)) round.begin(level);
            else if (previous == 0) {
                // 仅管理员调级可在降级后重开已触发过的审判。
                MomentManager.begin(level, CHARA_JUDGEMENT);
                round.begin(level);
            }
        }
        if (d.level == 20 && !locked(level)) {
            d.erased = true;
            round.stop(level);
            round.eraseEnd = level.getServer().getTickCount() + 100;
            round.previouslyFrozen = SREGameTimeComponent.KEY.get(level).timeFrozen;
            SREGameTimeComponent.KEY.get(level).setTimeFrozen(true);
            each(level, viewer -> {
                sound(viewer, CharaSounds.ERASE_SLASH);
                CharaPackets.play(viewer, CharaPackets.Scene.ERASE);
            });
        }
    }

    private static void give(ServerPlayer p, ItemStack stack) {
        if (!p.addItem(stack)) p.drop(stack, false);
    }

    static void cast(ServerPlayer player, boolean bell) {
        var data = data(player);
        var round = ROUNDS.get(player.level());
        if (data == null || data.level < 7 || round == null || round.owner != player || !active(player)
                || data.slashCooldown > 0 || player.getCooldowns().isOnCooldown(CharaItems.CUT)) return;
        Vec3 start = player.getEyePosition().add(0, -.28, 0);
        Vec3 view = player.getLookAngle();
        Vec3 side = Vec3.directionFromRotation(0, player.getYRot() + 90);
        Vec3 offset = data.level >= 13 ? side.scale(1.25).add(0, .38, 0) : Vec3.ZERO;
        var slash = new CharaPackets.Slash(start, start.add(view.scale(12)), offset, player.level().getGameTime() + 13, false);
        round.pending = slash;
        round.aimedBell = bell || crossesBell(player.serverLevel(), slash);
        round.sneaking = player.isShiftKeyDown();
        data.slashCooldown = data.judgementActive ? 280 : 400;
        player.getCooldowns().addCooldown(CharaItems.CUT, data.slashCooldown);
        soundWorld(player, CharaSounds.SLASH_WARN);
        round.broadcastSlash(slash);
        data.publish();
    }

    private static boolean crossesBell(ServerLevel level, CharaPackets.Slash slash) {
        for (int index = 0; index < slash.count(); index++) {
            var hit = level.isBlockInLine(new ClipBlockStateContext(slash.from(index), slash.to(index), state -> state.is(Blocks.BELL)));
            if (hit.getType() == HitResult.Type.BLOCK) return true;
        }
        return false;
    }

    private void broadcastSlash(CharaPackets.Slash slash) {
        each(owner.serverLevel(), viewer -> {
            if (viewer.position().distanceToSqr(slash.start()) <= 64 * 64) ServerPlayNetworking.send(viewer, slash);
        });
    }

    private static boolean intersects(ServerPlayer target, CharaPackets.Slash slash) {
        var bounds = target.getBoundingBox().inflate(.22);
        for (int index = 0; index < slash.count(); index++) {
            if (bounds.contains(slash.from(index)) || bounds.clip(slash.from(index), slash.to(index)).isPresent()) return true;
        }
        return false;
    }

    private void detonate(ServerLevel level) {
        var slash = pending;
        pending = null;
        if (!active(owner)) return;
        broadcastSlash(new CharaPackets.Slash(slash.start(), slash.end(), slash.offset(), slash.impact(), true));
        soundWorld(owner, CharaSounds.SLASH);
        soundWorld(owner, CharaSounds.HEAVY_DAMAGE);
        var targets = new ArrayList<ServerPlayer>();
        each(level, target -> {
            if (target != owner && GameUtils.isPlayerAliveAndSurvival(target) && intersects(target, slash)) targets.add(target);
        });
        if (aimedBell || sneaking && targets.isEmpty()) {
            if (!armed && bells < 2) armed = true;
            tell(owner, armed ? "armed" : "spent");
        }
        for (var target : targets) {
            if (locked(level) || owner == null) break;
            try {
                var armor = SREArmorPlayerComponent.KEY.get(target);
                boolean single = armor.getArmor() == 1 && !armor.hasPotionShield();
                GameUtils.killPlayer(target, true, owner, GameConstants.DeathReasons.KNIFE);
                if (single && armor.getArmor() == 0 && GameUtils.isPlayerAliveAndSurvival(target)) {
                    cuts.put(target.getUUID(), level.getGameTime() + 120);
                    if (blockedTool(target, target.getUseItem())) target.stopUsingItem();
                    CharaPackets.play(target, CharaPackets.Scene.CUT);
                    soundWorld(target, CharaSounds.CUT_BUTTON);
                }
            } catch (RuntimeException | LinkageError error) {
                Noellesroles.LOGGER.warn("Chara 空间红斩 {}", target.getUUID(), error);
            }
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
            CharaPackets.play(p, CharaPackets.Scene.MERCY);
            sound(p, CharaSounds.CUT_BUTTON);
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
        var game = SREGameWorldComponent.KEY.get(level);
        var priority = new ArrayList<ServerPlayer>();
        var others = new ArrayList<ServerPlayer>();
        each(level, p -> {
            sound(p, CharaSounds.JUDGE_ALARM);
            if (p == owner || !GameUtils.isPlayerAliveAndSurvival(p)) return;
            var role = game.getRole(p);
            if (role == null || role instanceof CharaRole) return;
            if (role.isVigilanteTeam() || p.getInventory().hasAnyMatching(s ->
                    (s.is(TMMItemTags.GUNS) || s.is(TMMItems.SNIPER_RIFLE) || s.is(TMMItems.XM_20))
                            && !s.is(ModItems.FAKE_REVOLVER))) priority.add(p);
            else if (role.isInnocent()) others.add(p);
        });
        Collections.shuffle(priority);
        Collections.shuffle(others);
        priority.addAll(others);
        int count = game.getStartingPlayerCount() >= 12 ? 2 : 1;
        for (var p : priority.subList(0, Math.min(priority.size(), count))) {
            judges.put(p.getUUID(), new Judge());
            p.sendSystemMessage(Component.translatable("message.noellesroles.chara.resolve").withStyle(ChatFormatting.AQUA));
        }
        setRunning(level, !paused(level));
    }

    private void setRunning(ServerLevel level, boolean value) {
        running = value;
        var speed = owner.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) {
            speed.removeModifier(SPEED.id());
            if (value) speed.addTransientModifier(SPEED);
        }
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
        if (reveal) {
            tag.putDouble("x", owner.getX());
            tag.putDouble("y", owner.getY());
            tag.putDouble("z", owner.getZ());
        }
        each(level, p -> {
            var packet = tag.copy();
            var judge = judges.get(p.getUUID());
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
            for (var viewer : List.of(p, round.owner)) {
                CharaPackets.play(viewer, CharaPackets.Scene.MISS);
                sound(viewer, CharaSounds.JUDGE_EYEFLASH);
                sound(viewer, CharaSounds.TXT_JUDGE);
                viewer.sendSystemMessage(Component.translatable("message.noellesroles.chara.miss")
                        .withStyle(ChatFormatting.AQUA));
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
        return round != null && round.eraseEnd != 0;
    }

    private void tick(ServerLevel level) {
        if (eraseEnd != 0) {
            if (eraseEnd - level.getServer().getTickCount() == 86) each(level, viewer -> sound(viewer, CharaSounds.ERASE_BURST));
            if (level.getServer().getTickCount() - eraseEnd >= 0) {
                eraseEnd = 0;
                var end = SREGameRoundEndComponent.KEY.get(level);
                end.CustomWinnerPlayers.clear();
                // 结算统计晚于职业组件清理，必须在锁定结束时记下唯一胜者。
                end.CustomWinnerPlayers.add(owner.getUUID());
                end.CustomWinnerTitle = Component.translatable("message.noellesroles.chara.erase");
                end.CustomWinnerSubtitle = null;
                SREGameTimeComponent.KEY.get(level).setTimeFrozen(previouslyFrozen);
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
        if (pending != null && level.getGameTime() >= pending.impact()) detonate(level);
        if (duration == 0 || d.erased) return;
        boolean pause = paused(level);
        boolean active = !pause && MomentManager.isActive(level, CHARA_JUDGEMENT)
                && !MomentManager.isPaused(level, CHARA_JUDGEMENT);
        if (active != running) setRunning(level, active);
        if (running && ++pulse % 20 == 0) broadcast(level, pulse % 120 == 0);
    }

    public static void roleChanged(Level world, UUID id) {
        if (world instanceof ServerLevel level && ROUNDS.containsKey(level)
                && level.getPlayerByUUID(id) instanceof ServerPlayer sp) leave(level, sp);
    }

    static void leave(ServerLevel level, ServerPlayer player) {
        var round = ROUNDS.get(level);
        if (round == null || round.owner == null) return;
        var id = player.getUUID();
        round.cuts.remove(id);
        round.judges.remove(id);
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
        if (round != null) {
            round.bells = 0;
            round.stop(level);
        }
    }

    private void stop(ServerLevel level) {
        if (eraseEnd != 0) {
            eraseEnd = 0;
            SREGameTimeComponent.KEY.get(level).setTimeFrozen(previouslyFrozen);
        }
        if (running) setRunning(level, false);
        if (duration > 0) MomentManager.end(level, CHARA_JUDGEMENT);
        duration = pulse = 0;
        armed = false;
        cuts.clear();
        judges.clear();
        pending = null;
        publicTier = 0;
        each(level, p -> {
            CharaPackets.play(p, CharaPackets.Scene.CLEAR);
            sendAtmosphere(p);
        });
    }
}
