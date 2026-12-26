package org.agmas.noellesroles.game.apocalypse;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.*;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.event.OnShieldBroken;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.util.ParticleFx;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.level.ClipContext;
import org.agmas.noellesroles.gunfx.GunTracers;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.apocalypse.ApocalypseSyncPayload.Line;
import org.agmas.noellesroles.game.apocalypse.ApocalypseSyncPayload.LineState;
import org.agmas.noellesroles.game.economy.MoneyFlow;
import org.agmas.noellesroles.game.roles.neutral.corruptcop.CorruptCopPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.corruptcop.CorruptionTracker;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.utils.ReplayEventLog;
import org.agmas.noellesroles.utils.RoleUtils;

import java.util.*;

import static org.agmas.noellesroles.game.apocalypse.ApocalypseManager.*;

public final class DualityCombat {
    private DualityCombat() {}

    public static boolean silenced(Player player) {
        if (!(player instanceof ServerPlayer p)) return false;
        var r = currentRound(p.serverLevel());
        var progress = r == null ? null : r.progress.get(p.getUUID());
        return progress != null && progress.dual.silence > 0 && p.hasEffect(ModEffects.SKILL_BANED);
    }

    static final class State {
        final Set<UUID> mourned = new HashSet<>();
        final Deque<UUID> strikes = new ArrayDeque<>();
        int judgeKills;
        int kills, reviveCount, reviveCd, sanctuaryCd, sight, gold, silence, gunCd;
        boolean qualifiedVictim, qualifiedKill, triggered, ascendedResonance;
        PlayerBodyEntity ritual, corpse;
        Vec3 origin;
        int remaining;
        int delay;
    }

    static void register() {
        io.wifi.starrailexpress.event.OnRoleSkillUse.BEFORE.register((p, role) -> !silenced(p));
        net.fabricmc.fabric.api.event.player.AttackEntityCallback.EVENT.register((p, level, hand, target, hit) ->
                silenced(p) ? net.minecraft.world.InteractionResult.FAIL : net.minecraft.world.InteractionResult.PASS);
        net.fabricmc.fabric.api.event.player.UseItemCallback.EVENT.register((p, level, hand) ->
                silenced(p) || (RoleUtils.getPlayerRole(p) == Knight.SOUL.role()
                        && CorruptionTracker.isRealGun(p.getItemInHand(hand)))
                        ? net.minecraft.world.InteractionResultHolder.fail(p.getItemInHand(hand))
                        : net.minecraft.world.InteractionResultHolder.pass(p.getItemInHand(hand)));
        OnShieldBroken.EVENT.register((victim, killer) -> interrupt(victim));
        ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, amount, taken, blocked) -> {
            if (entity instanceof ServerPlayer player && !blocked && taken > 0) interrupt(player);
        });
    }

    static void fx(ServerPlayer owner, String kind, Vec3 pos, int duration, float... params) {
        ParticleFx.sendCustom(owner.serverLevel(), Noellesroles.id("dual_" + kind), pos, duration, params);
    }

    static void signal(ServerPlayer player, String event) {
        signal(player, event, null);
    }

    static void signal(ServerPlayer player, String event, java.util.function.Consumer<CompoundTag> extra) {
        var tag = new CompoundTag();
        tag.putString("event", event);
        if (extra != null) extra.accept(tag);
        packet(tag).send(player);
    }

    static ApocalypseChronicleSyncPayload packet(CompoundTag tag) {
        return new ApocalypseChronicleSyncPayload(ApocalypseChronicleSyncPayload.Event.DUALITY, tag);
    }

    // 车厢外的玩家也要收到方位和非位置音效，几何特效仍按距离发包。
    static void announce(ServerPlayer player, String event, Vec3 pos, int duration) {
        var tag = new CompoundTag();
        tag.putString("event", event);
        tag.putInt("id", player.getId());
        tag.putInt("duration", duration);
        tag.putDouble("x", pos.x);
        tag.putDouble("y", pos.y);
        tag.putDouble("z", pos.z);
        var payload = packet(tag);
        for (var viewer : player.serverLevel().players()) payload.send(viewer);
        log(player, event);
    }

    static void log(ServerPlayer player, String event) {
        ReplayEventLog.record("replay.event.apocalypse." + event, ReplayEventLog.player(player));
    }

    static List<Line> trial(ServerPlayer player, Knight knight, Progress p, Round r,
                            List<ServerPlayer> live, boolean resonance, boolean frozen) {
        var c = config();
        var s = p.dual;
        var lines = new ArrayList<Line>();
        boolean soul = knight == Knight.SOUL;
        int goal;
        boolean advance;
        int bodies = resonance ? 1 : c.soulBodies;
        PlayerBodyEntity body = null;
        if (soul) {
            int deaths = resonance ? c.soulResonanceDeaths : c.soulDeaths;
            int gold = resonance ? c.soulResonanceGold : c.soulGold;
            int balance = SREPlayerShopComponent.KEY.get(player).balance;
            goal = ticks(resonance ? c.soulResonanceSeconds : c.soulTrialSeconds);
            lines.add(check("soul.deaths", r.omen.deaths >= deaths, r.omen.deaths, deaths));
            lines.add(check("soul.gold", balance >= gold, balance, gold));
            lines.add(check("soul.bodies", s.mourned.size() >= bodies, s.mourned.size(), bodies));
            if (nearBody(player, r, Set.of())) {
                double range = c.ritualCorpseRange;
                body = r.bodies.stream().filter(b -> !b.isRemoved() && !b.isNonInteractable()
                        && !s.mourned.contains(b.getUUID()) && player.distanceToSqr(b) <= range * range)
                        .min(Comparator.comparingDouble(b -> b == s.ritual ? -1 : player.distanceToSqr(b))).orElse(null);
            }
            advance = r.omen.deaths >= deaths && balance >= gold;
            if (!frozen && advance && s.mourned.size() >= bodies) issueSeal(player, knight);
            advance &= body != null && !p.sealed;
        } else {
            int kills = resonance ? c.judgeResonanceKills : c.judgeKills;
            int limit = resonance ? c.judgeResonancePercent : c.judgeSurvivorPercent;
            goal = ticks(resonance ? c.judgeResonanceSeconds : c.judgeTrialSeconds);
            boolean order = CorruptCopPlayerComponent.KEY.get(player).getCorruptCopTime().isHasBeenTriggered()
                    || live.size() * 100 <= r.startingCount * limit
                    || !resonance && !r.sheriffs.isEmpty() && live.stream().noneMatch(v -> r.sheriffs.contains(v.getUUID()));
            lines.add(check("judgement.kills", s.kills >= kills, s.kills, kills));
            if (!resonance) lines.add(check("judgement.armed", s.qualifiedKill));
            lines.add(check(resonance ? "judgement.resonance" : "judgement.order", order, limit));
            advance = order && s.kills >= kills && (resonance || s.qualifiedKill)
                    && CorruptionTracker.isRealGun(player.getMainHandItem()) && !player.isShiftKeyDown() && !player.isInvisible();
        }
        if (!frozen) {
            if (silenced(player)) advance = false;
            if (!advance || body != s.ritual) cancelTrial(player, p);
            if (advance) {
                s.ritual = body;
                if (++p.trial == 1) fx(player, soul ? "mourning" : "pressure",
                        soul ? body.position() : player.position(), goal, player.getId());
                if (soul && (p.trial == 1 || p.trial % 20 == 0))
                    player.playNotifySound(SoundEvents.BEACON_AMBIENT, SoundSource.MASTER, .3f, .85f + .35f * p.trial / goal);
                if (!soul && p.trial % 60 == 0) announce(player, "siren", player.position(), 12);
                if (p.trial >= goal) {
                    if (soul) s.mourned.add(body.getUUID());
                    if (!soul || s.mourned.size() >= bodies) issueSeal(player, knight);
                    if (!p.sealed && soul) cancelTrial(player, p);
                }
            }
        }
        lines.add(line(knight.id() + ".trial", p.sealed ? LineState.COMPLETE : LineState.TRIAL,
                p.sealed ? goal : Math.min(goal, p.trial / 5 * 5), goal));
        return lines;
    }

    static void cancelTrial(ServerPlayer player, Progress p) {
        if (p.trial > 0) fx(player, "cancel", player.position(), 1, player.getId());
        p.trial = 0;
        p.dual.ritual = null;
    }

    static void prepare(ServerPlayer player, Knight knight) {
        if (knight == Knight.JUDGEMENT) {
            var time = CorruptCopPlayerComponent.KEY.get(player).getCorruptCopTime();
            round(player.serverLevel()).progress(player).dual.triggered = time.isHasBeenTriggered();
            time.handOverToJudge();
        }
        var inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            var stack = inventory.getItem(i);
            var bundle = stack.get(DataComponents.BUNDLE_CONTENTS);
            if (bundle != null && bundle.itemCopyStream().anyMatch(CorruptionTracker::isRealGun)) {
                var kept = new ArrayList<ItemStack>();
                for (var entry : bundle.itemCopyStream().toList()) {
                    if (!CorruptionTracker.isRealGun(entry)) kept.add(entry);
                    else if (knight == Knight.SOUL) player.drop(entry, false, false);
                }
                stack.set(DataComponents.BUNDLE_CONTENTS, new BundleContents(kept));
            }
            if (!CorruptionTracker.isRealGun(stack)) continue;
            var gun = inventory.removeItemNoUpdate(i);
            if (knight == Knight.SOUL) player.drop(gun, false, false);
        }
    }

    static void equip(ServerPlayer player, Knight knight) {
        if (knight == Knight.JUDGEMENT) {
            CorruptCopPlayerComponent.KEY.get(player).getCorruptCopTime()
                    .setHasBeenTriggered(round(player.serverLevel()).progress(player).dual.triggered);
            CorruptCopPlayerComponent.KEY.get(player).sync();
            nightVision(player);
        }
        var stack = new ItemStack(knight == Knight.SOUL ? ApocalypseItems.SOUL_LANTERN : ApocalypseItems.JUDGEMENT_REVOLVER);
        var inventory = player.getInventory();
        if (!inventory.add(stack) && !stack.isEmpty()) {
            player.drop(inventory.removeItemNoUpdate(inventory.selected), false, false);
            inventory.setItem(inventory.selected, stack);
        }
        if (knight == Knight.JUDGEMENT && !io.wifi.starrailexpress.util.SREItemUtils.hasItem(player,
                io.wifi.starrailexpress.index.TMMItems.CROWBAR)) {
            var crowbar = new ItemStack(io.wifi.starrailexpress.index.TMMItems.CROWBAR);
            if (!inventory.add(crowbar) && !crowbar.isEmpty()) player.drop(crowbar, false, false);
        }
    }

    static void nightVision(ServerPlayer p) {
        var vision = p.getEffect(MobEffects.NIGHT_VISION);
        if (vision == null || vision.getDuration() < 240)
            p.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 400, 0, false, false, false));
    }

    static void remove(ServerPlayer p, Progress progress) {
        if (progress != null && progress.dual.corpse != null) interrupt(p);
        RoleUtils.clearAllSatisfiedItems(p, ApocalypseItems.SOUL_LANTERN);
        RoleUtils.clearAllSatisfiedItems(p, ApocalypseItems.JUDGEMENT_REVOLVER);
        if (RoleUtils.getPlayerRole(p) == Knight.JUDGEMENT.role()) p.removeEffect(MobEffects.NIGHT_VISION);
    }

    private static boolean controlled(Player p) {
        return p.hasEffect(ModEffects.MOVE_BANED) || p.hasEffect(ModEffects.USED_BANED)
                || p.hasEffect(ModEffects.SKILL_BANED) || p.hasEffect(ModEffects.SKILL_FREEZED)
                || p.hasEffect(ModEffects.BEAR_TRAPPED) || p.hasEffect(ModEffects.TIME_STOP);
    }

    private static boolean ash(PlayerBodyEntity body) {
        return body.getTags().contains("seventh_seal_ash")
                || SeventhSealManager.ashen(body.level(), body.getPlayerUuid());
    }

    static PlayerBodyEntity aimedBody(ServerPlayer player) {
        var eye = player.getEyePosition();
        var end = player.pick(4, 1, false).getLocation();
        PlayerBodyEntity target = null;
        double best = 16.01;
        for (var b : bodies(player.serverLevel())) {
            if (b.isNonInteractable()) continue;
            var hit = b.getBoundingBox().inflate(.15).clip(eye, end);
            if (hit.isPresent() && eye.distanceToSqr(hit.get()) < best) {
                best = eye.distanceToSqr(hit.get());
                target = b;
            }
        }
        return target;
    }

    static boolean soul(ServerPlayer p) {
        if (!usable(p, Knight.SOUL) || controlled(p)) return false;
        var r = round(p.serverLevel());
        var s = r.progress(p).dual;
        if (s.corpse != null) return false;
        var body = aimedBody(p);
        var c = config();
        if (body == null) {
            if (s.sanctuaryCd > 0) return false;
            s.sanctuaryCd = ticks(c.sanctuaryCooldownSeconds);
            r.omen.sanctuary(p, ticks(c.sanctuarySeconds));
            return true;
        }
        var shop = SREPlayerShopComponent.KEY.get(p);
        if (ash(body)) {
            p.displayClientMessage(message("seventh.ash"), true);
            return false;
        }
        if (s.reviveCd > 0 || s.reviveCount >= c.reviveLimit || shop.balance < c.reviveCost
                || !canRevive(p, body)) return false;
        shop.spendCoins(c.reviveCost, MoneyFlow.ExpenseType.SKILL);
        s.origin = p.position();
        s.remaining = c.reviveTicks;
        s.corpse = body;
        s.reviveCd = ticks(c.reviveCooldownSeconds);
        fx(p, "revive", body.position(), s.remaining, p.getId());
        announce(p, "bell", body.position(), s.remaining);
        return true;
    }

    private static boolean canRevive(ServerPlayer p, PlayerBodyEntity corpse) {
        var target = findPlayer(p.serverLevel(), corpse.getPlayerUuid());
        return !corpse.isRemoved() && !ash(corpse) && target != null && target.isSpectator();
    }

    static void interrupt(Player player) {
        if (!(player instanceof ServerPlayer p)) return;
        var r = currentRound(p.serverLevel());
        if (r == null || !r.progress.containsKey(p.getUUID())) return;
        var s = r.progress(p).dual;
        if (s.corpse == null) return;
        var pos = s.corpse.position();
        s.corpse = null;
        s.reviveCd = ticks(config().reviveCooldownSeconds) / 2;
        SREPlayerShopComponent.KEY.get(p).addToBalance(config().reviveCost / 2);
        fx(p, "break", pos, 12, p.getId(), 1f - (float) s.remaining / config().reviveTicks);
        announce(p, "broken", pos, 12);
    }

    private static void revive(ServerPlayer p, State s, Round r) {
        if (!alive(p) || controlled(p) || s.silence > 0 || p.position().distanceToSqr(s.origin) > .0625
                || !canRevive(p, s.corpse)) {
            interrupt(p);
            return;
        }
        if (--s.remaining > 0) return;
        var target = findPlayer(p.serverLevel(), s.corpse.getPlayerUuid());
        GameUtils.revivePlayer(target, p.getX(), p.getY(), p.getZ());
        if (!alive(target)) {
            interrupt(p);
            return;
        }
        target.setHealth(target.getMaxHealth());
        var pos = s.corpse.position();
        s.corpse.discard();
        s.corpse = null;
        s.reviveCount++;
        SREArmorPlayerComponent.KEY.get(target).addTimedArmor(1, 400, true);
        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 160, 0, false, false));
        SREArmorPlayerComponent.KEY.get(p).addTimedArmor(1, 500, true);
        r.omen.push(35);
        fx(p, "ring", pos, 400, target.getId(), p.getId());
        announce(p, "risen", pos, 10);
    }

    static boolean use(ServerPlayer p, Knight k, Item item) {
        if (!usable(p, k) || p.hasEffect(ModEffects.USED_BANED) || p.getCooldowns().isOnCooldown(item)) return false;
        var r = round(p.serverLevel());
        if (k == Knight.SOUL) {
            p.getCooldowns().addCooldown(item, ticks(config().waveCooldownSeconds));
            Vec3 forward = Vec3.directionFromRotation(0, p.getYRot());
            var wave = new ArrayList<io.wifi.starrailexpress.network.packet.CustomParticleS2CPayload.Entry>();
            wave.add(io.wifi.starrailexpress.network.packet.CustomParticleS2CPayload.Entry.at(
                    Noellesroles.id("dual_wave"), p.getX(), p.getY(), p.getZ(), 7, p.getYRot()));
            for (var other : p.serverLevel().players()) {
                try {
                    if (other == p || !alive(other) || p.distanceToSqr(other) > 6.5 * 6.5) continue;
                    var dir = other.position().subtract(p.position()).multiply(1, 0, 1).normalize();
                    if (dir.dot(forward) < Math.cos(Math.toRadians(37.5))) continue;
                    other.push(dir.x * .74, .28, dir.z * .74);
                    other.hurtMarked = true;
                    var poison = SREPlayerPoisonComponent.KEY.get(other);
                    if (poison.poisonTicks > 0) poison.cure();
                    for (var effect : List.copyOf(other.getActiveEffects())) {
                        var type = effect.getEffect();
                        if (type.is(MobEffects.POISON) || type.is(MobEffects.DARKNESS) || type.is(MobEffects.MOVEMENT_SLOWDOWN)
                                || type.is(MobEffects.WEAKNESS) || type.is(MobEffects.BLINDNESS)
                                || type.unwrapKey().map(key -> key.location().getPath().contains("bleed")).orElse(false))
                            other.removeEffect(type);
                    }
                    if (wave.size() < 64)
                        wave.add(io.wifi.starrailexpress.network.packet.CustomParticleS2CPayload.Entry.at(
                                Noellesroles.id("dual_cleanse"), other.getX(), other.getY(), other.getZ(), 8, other.getId()));
                    r.progress(other).dual.gold = 60;
                } catch (RuntimeException | LinkageError error) {
                    Noellesroles.LOGGER.warn("Soul wave failed for {}", other.getUUID(), error);
                }
            }
            ParticleFx.sendCustomBatch(p.serverLevel(), p.position(), wave);
            log(p, "wave");
        } else shoot(p, item, r);
        return true;
    }

    static boolean guilty(ServerPlayer p, Round r) {
        var role = RoleUtils.getPlayerRole(p);
        boolean isKillerTeam = role != null && SREGameWorldComponent.KEY.get(p.level()).isKillerTeamRole(role);
        return isKillerTeam || r.progress(p).dual.kills > 0 || CorruptionTracker.hasRealGun(p);
    }

    public static HitResult judgementTarget(Player shooter, double range) {
        var level = shooter.level();
        Vec3 eye = shooter.getEyePosition();
        Vec3 end = eye.add(shooter.getViewVector(1).scale(range));
        var wall = level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, shooter) {
            @Override
            public net.minecraft.world.phys.shapes.VoxelShape getBlockShape(
                    net.minecraft.world.level.block.state.BlockState state,
                    net.minecraft.world.level.BlockGetter world, net.minecraft.core.BlockPos pos) {
                return GunTracers.isBarrierBlock(level, pos) ? net.minecraft.world.phys.shapes.Shapes.empty()
                        : super.getBlockShape(state, world, pos);
            }
        });
        var target = ProjectileUtil.getEntityHitResult(shooter, eye, wall.getLocation(),
                shooter.getBoundingBox().expandTowards(wall.getLocation().subtract(eye)).inflate(1),
                e -> e instanceof Player player && GameUtils.isPlayerAliveAndSurvival(player),
                eye.distanceToSqr(wall.getLocation()));
        return target == null ? wall : target;
    }

    private static void shoot(ServerPlayer p, Item gun, Round r) {
        var c = config();
        int cooldown = Math.max(40, ticks(c.judgementCooldownSeconds) - (r.omen.judgeDominant() ? 20 : 0));
        var hit = judgementTarget(p, c.judgementRange);
        var start = p.getEyePosition();
        int hitType = hit instanceof BlockHitResult block && hit.getType() == HitResult.Type.BLOCK
                && GunTracers.isGlassLike(p.level().getBlockState(block.getBlockPos())) ? 4 : 0;
        var end = hit.getLocation();
        boolean pierced = false;
        if (hit instanceof EntityHitResult entity && entity.getEntity() instanceof ServerPlayer victim) {
            boolean guilty = guilty(victim, r);
            var armor = SREArmorPlayerComponent.KEY.get(victim);
            if (armor.getArmor() > 0) {
                pierced = true;
                armor.removeArmor();
                SRE.REPLAY_MANAGER.breakArmor(victim.getUUID());
                OnShieldBroken.EVENT.invoker().onShieldBroken(victim, p);
            }
            int before = r.progress(p).dual.kills;
            if (!pierced || armor.getArmor() == 0) {
                GameUtils.killPlayer(victim, true, p, Noellesroles.id("judgement_revolver"));
            } else {
                // 命中多层盾未能直接击杀时冷却减半，避免陷入长空窗
                cooldown = Math.max(40, cooldown / 2);
            }
            if (!alive(victim) || r.progress(p).dual.kills > before) hitType = guilty ? 3 : 2;
            else if (pierced) hitType = 1;
            if (guilty && r.progress(p).dual.kills > before) {
                cooldown = Math.max(60, cooldown - ticks(c.judgementKillCooldownReductionSeconds));
                p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 80, 1, false, false));
                ApocalypseCombat.grantCappedTemporaryShield(p, c.judgementMaxTemporaryShields, c.temporaryShieldSeconds);
                r.omen.push(-20);
                fx(p, "trail", p.position(), 80, p.getId());
            }
        }
        r.progress(p).dual.gunCd = cooldown;
        p.getCooldowns().addCooldown(gun, cooldown);
        fx(p, "tracer", start, 17, (float) (end.x - start.x), (float) (end.y - start.y),
                (float) (end.z - start.z), (float) hitType, (float) p.getId(), pierced ? 1F : 0F);
        log(p, "shot");
    }

    static boolean court(ServerPlayer p) {
        if (!usable(p, Knight.JUDGEMENT) || controlled(p)) return false;
        var c = config();
        var r = round(p.serverLevel());
        var progress = r.progress(p);
        var s = progress.dual;
        s.sight = 200;
        double coneRangeSq = c.courtRange * c.courtRange;
        double nearRangeSq = c.courtPerimeterRange * c.courtPerimeterRange;
        Vec3 eye = p.getEyePosition();
        Vec3 look = p.getLookAngle();
        var targets = p.serverLevel().players().stream()
                .filter(v -> v != p && alive(v) && !r.omen.inside(v))
                .filter(v -> {
                    double distSq = p.distanceToSqr(v);
                    if (distSq <= nearRangeSq) return true;
                    if (distSq > coneRangeSq) return false;
                    return look.dot(v.getEyePosition().subtract(eye).normalize()) >= 0.45;
                })
                .sorted(Comparator.comparing((ServerPlayer v) -> !guilty(v, r))
                        .thenComparingDouble(p::distanceToSqr))
                .limit(Math.max(1, c.courtMaxTargets))
                .toList();
        s.strikes.clear();
        for (var v : targets) s.strikes.addLast(v.getUUID());
        s.delay = 4;
        ApocalypseCombat.grantCappedTemporaryShield(p, c.judgementMaxTemporaryShields, c.temporaryShieldSeconds);
        progress.queueSkillCooldown(Knight.JUDGEMENT, ticks(c.courtCooldownSeconds));
        r.omen.push(-35);
        fx(p, "gavel", p.position(), 40, p.getId());
        announce(p, "court", p.position(), 40);
        return true;
    }

    static void applyCourtSilence(ServerPlayer target, Round r, int silenceTicks) {
        int ticks = Math.max(20, silenceTicks);
        r.progress(target).dual.silence = Math.max(r.progress(target).dual.silence, ticks);
        r.combat.interruptHooks(target, true);
        interrupt(target);
        target.stopUsingItem();
        var ability = SREAbilityPlayerComponent.KEY.get(target);
        var casting = ability.getCastingSkill();
        if (casting != null) ability.stopCasting(casting);
        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, Math.max(20, ticks - 10), 1, false, false));
        target.addEffect(new MobEffectInstance(ModEffects.SKILL_BANED, ticks, 0, false, false));
        target.addEffect(new MobEffectInstance(ModEffects.USED_BANED, ticks, 0, false, false));
        fx(target, "chain", target.position(), ticks, target.getId());
        log(target, "chain");
    }

    static void tick(ServerPlayer p, State s, Round r) {
        if (s.gold > 0) s.gold--;
        if (s.silence > 0 && --s.silence == 0)
            fx(p, "release", p.position(), 1, p.getId());
        if (s.sight > 0) s.sight--;
        int step = SeventhSealManager.cooldownStep(p.level());
        s.gunCd = Math.max(0, s.gunCd - step);
        s.reviveCd = Math.max(0, s.reviveCd - step);
        s.sanctuaryCd = Math.max(0, s.sanctuaryCd - step);
        if (s.corpse != null) revive(p, s, r);
        if (alive(p) && RoleUtils.getPlayerRole(p) == Knight.JUDGEMENT.role()) nightVision(p);
        if (s.strikes.isEmpty() || --s.delay > 0) return;
        UUID nextId = s.strikes.pollFirst();
        s.delay = s.strikes.isEmpty() ? 0 : 2;
        var target = nextId == null ? null : findPlayer(p.serverLevel(), nextId);
        if (!alive(target) || !alive(p)) return;
        applyCourtSilence(target, r, config().courtSilenceTicks);
    }
}
