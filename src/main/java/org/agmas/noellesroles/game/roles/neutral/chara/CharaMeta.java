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
import org.agmas.noellesroles.api.time.*;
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
    private final Deque<Map<UUID, TimeRewindSnapshot>> history = new ArrayDeque<>();
    private ServerPlayer owner, restoring;
    private TimeRewindOptions sampleOptions;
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
    private boolean armed, used, running, previouslyFrozen;
    private long narration, sampleAt;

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
        TimeRewindEvents.BEFORE_RESTORE.register((p, state) -> {
            var round = ROUNDS.get(p.level());
            if (round == null || round.restoring != p) return;
            // 物品可能已被交易、丢弃或消耗，不能依靠旧背包凭空复制。
            state.put("Inventory", p.getInventory().save(new net.minecraft.nbt.ListTag()));
            state.putInt("SelectedItemSlot", p.getInventory().selected);
        });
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
                || stack.is(TMMItems.XM_20) || stack.is(TMMItems.BAT)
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
        if (active(player) && !player.getCooldowns().isOnCooldown(CharaItems.CUT)) cut(player, null);
    }

    static void setLevel(ServerPlayer p, CharaRoleData d, int lv) {
        int previous = d.level;
        var round = ROUNDS.get(p.level());
        if (lv < previous && round != null && round.owner == p) round.stop(p.serverLevel());
        if (lv > 1) d.fall(p);
        if (lv < previous) {
            p.getInventory().clearOrCountMatchingItems(stack -> lv < 7 && stack.is(CharaItems.CUT)
                    || lv < 13 && stack.is(CharaItems.TEAR) || lv == 1 && stack.is(CharaItems.KNIFE),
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
        if (previous < 13 && d.level >= 13 && !round.used && !p.getInventory().hasAnyMatching(s -> s.is(CharaItems.TEAR)))
            give(p, new ItemStack(CharaItems.TEAR));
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
                sound(viewer, CharaSounds.ERASE_BURST);
                CharaPackets.play(viewer, CharaPackets.Scene.ERASE);
            });
        }
    }

    private static void give(ServerPlayer p, ItemStack stack) {
        if (!p.addItem(stack)) p.drop(stack, false);
    }

    static void cut(ServerPlayer p, Player target) {
        var d = data(p);
        var round = ROUNDS.get(p.level());
        if (d == null || d.level < 7 || round == null || round.owner != p) return;
        long now = p.level().getGameTime();
        if (p.isShiftKeyDown()) {
            if (now < round.narration) return;
            round.narration = now + 240;
            if (target instanceof ServerPlayer sp && p.hasLineOfSight(sp)) {
                sp.sendSystemMessage(Component.translatable("message.noellesroles.chara.guilt", sp.getScoreboardName())
                        .withStyle(ChatFormatting.RED));
                sound(sp, CharaSounds.TXT_CHARA);
            } else {
                int[] count = {0};
                each(p.serverLevel(), q -> { if (q != p && GameUtils.isPlayerAliveAndSurvival(q)) count[0]++; });
                each(p.serverLevel(), q -> {
                    q.sendSystemMessage(Component.translatable("message.noellesroles.chara.left", count[0]));
                    sound(q, CharaSounds.TXT_NARRATOR);
                });
            }
            return;
        }
        if (d.cutButtonCooldown > 0) return;
        if (target instanceof ServerPlayer sp && sp != p && p.distanceToSqr(sp) <= 100 && p.hasLineOfSight(sp)) {
            round.cuts.put(sp.getUUID(), now + 120);
            if (blockedTool(sp, sp.getUseItem())) sp.stopUsingItem();
            CharaPackets.play(sp, CharaPackets.Scene.CUT);
            sound(sp, CharaSounds.CUT_BUTTON);
            d.cutButtonCooldown = 700;
        } else {
            if (round.armed || round.bells >= 2) {
                tell(p, round.armed ? "armed" : "spent");
                return;
            }
            round.armed = true;
            tell(p, "armed");
            d.cutButtonCooldown = 1100;
        }
        sound(p, CharaSounds.CUT_BUTTON);
        p.getCooldowns().addCooldown(CharaItems.CUT, d.cutButtonCooldown);
        d.publish();
    }

    public static boolean interceptBell(ServerLevel level) {
        var round = ROUNDS.get(level);
        if (round == null || !round.armed) return false;
        round.armed = false;
        round.bells++;
        each(level, round::sendAtmosphere);
        each(level, p -> {
            tell(p, "nobody");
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

    private static boolean eligible(ServerPlayer p) {
        return GameUtils.isPlayerAliveAndSurvival(p) && !ModEffects.isInAnyDomain(p)
                && !TimeRewind.isSmoothRewinding(p) && !p.hasEffect(ModEffects.SAFE_TIME);
    }

    private void sample(ServerLevel level) {
        long now = level.getGameTime();
        if (now < sampleAt) return;
        sampleAt = now + 20;
        var frame = new HashMap<UUID, TimeRewindSnapshot>();
        each(level, p -> {
            if (!eligible(p)) return;
            // 只恢复原版状态，不把职业、商店和其他组件的整份数据写回。
            if (sampleOptions == null) {
                var options = TimeRewindOptions.builder();
                for (var key : ((org.ladysnake.cca.api.v3.component.ComponentProvider) p).getComponentContainer().keys())
                    options.excludeComponent(key);
                sampleOptions = options.build();
            }
            frame.put(p.getUUID(), TimeRewind.capture(p, sampleOptions));
        });
        if (history.size() == 4) history.removeFirst();
        history.addLast(frame);
    }

    static void tear(ServerPlayer p, ItemStack stack) {
        var level = p.serverLevel();
        var round = ROUNDS.get(level);
        var d = data(p);
        if (round == null || round.owner != p || d == null || d.level < 13 || d.timeTearUsed || round.used
                || paused(level) || !eligible(p) || round.history.size() < 4) {
            tell(p, "unavailable");
            return;
        }
        // 选择最接近三秒的采样点，避免在下一次采样前退回近四秒。
        var frame = level.getGameTime() >= round.sampleAt - 10
                ? round.history.stream().skip(1).findFirst().orElseThrow() : round.history.getFirst();
        var targets = new ArrayList<ServerPlayer>();
        each(level, q -> {
            var snapshot = frame.get(q.getUUID());
            if (q == p || q.distanceToSqr(p) > 576 || snapshot == null || !eligible(q)) return;
            long age = level.getGameTime() - snapshot.capturedAtGameTime();
            if (age >= 50 && age <= 70) targets.add(q);
        });
        if (targets.isEmpty()) {
            tell(p, "unavailable");
            return;
        }
        round.used = d.timeTearUsed = true;
        stack.shrink(1);
        d.publish();
        sound(p, CharaSounds.TIME_TEAR);
        for (var q : targets) {
            try {
                sound(q, CharaSounds.TIME_TEAR);
                CharaPackets.play(q, CharaPackets.Scene.LOAD);
                round.restoring = q;
                var result = TimeRewind.restore(q, frame.get(q.getUUID()));
                if (!result.isSuccess()) Noellesroles.LOGGER.warn("LOAD {} {}", q.getUUID(), result.failures());
            } catch (RuntimeException | LinkageError ex) {
                Noellesroles.LOGGER.warn("LOAD {}", q.getUUID(), ex);
            } finally {
                round.restoring = null;
            }
        }
        round.history.clear();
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
        if (d.level < 10 || d.erased) return;
        boolean pause = paused(level);
        if (pause) history.clear();
        else if (!used) sample(level);
        if (duration == 0) return;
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
        for (var frame : round.history) frame.remove(id);
        round.cuts.remove(id);
        round.judges.remove(id);
        if (player == round.owner) {
            round.stop(level);
            round.owner = null;
            player.getCooldowns().removeCooldown(CharaItems.CUT);
            var d = data(player);
            if (d != null) {
                d.cutButtonCooldown = 0;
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
        history.clear();
        publicTier = 0;
        each(level, p -> {
            CharaPackets.play(p, CharaPackets.Scene.CLEAR);
            sendAtmosphere(p);
        });
    }
}
