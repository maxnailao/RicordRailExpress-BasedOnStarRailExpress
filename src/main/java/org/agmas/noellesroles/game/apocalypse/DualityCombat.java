package org.agmas.noellesroles.game.apocalypse;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.*;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.event.OnShieldBroken;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.util.ParticleFx;
import io.wifi.starrailexpress.index.TMMEntities;
import net.minecraft.world.phys.AABB;
import org.agmas.noellesroles.game.roles.neutral.pelican.PelicanManager;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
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
import org.agmas.noellesroles.game.roles.innocence.xundaozhe.XundaozhePlayerComponent;
import org.agmas.noellesroles.game.roles.killer.ma_chen_xu.SackGhostItems;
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
        final Deque<UUID> strikes = new ArrayDeque<>();
        int judgeKills;
        int judgeTimeRemaining, judgeTimeTotal;
        boolean judgeTimerActive, judgeBufferDisarmed;
        UUID warrantTarget, trialJudge;
        int trialMark, contemptExpose;
        boolean contemptTriggered, guiltyVictim;
        int kills, reviveCount, reviveCd, sanctuaryCd, sight, gold, silence, gunCd;
        boolean qualifiedVictim, qualifiedKill, triggered;
        PlayerBodyEntity corpse;
        Vec3 origin;
        int remaining;
        int delay;

        void stopTimer() {
            judgeTimerActive = false;
            judgeTimeRemaining = judgeTimeTotal = 0;
        }
    }

    public static boolean soulCannotShoot(Player player, ItemStack stack) {
        return CorruptionTracker.isRealGun(stack) && RoleUtils.getPlayerRole(player) == Knight.SOUL.role();
    }

    static void register() {
        io.wifi.starrailexpress.event.OnRoleSkillUse.BEFORE.register((p, role) -> !silenced(p));
        net.fabricmc.fabric.api.event.player.AttackEntityCallback.EVENT.register((p, level, hand, target, hit) ->
                silenced(p) || disarmed(p) ? net.minecraft.world.InteractionResult.FAIL : net.minecraft.world.InteractionResult.PASS);
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) ->
                !(source.getDirectEntity() instanceof ServerPlayer attacker) || !disarmed(attacker));
        net.fabricmc.fabric.api.event.player.UseItemCallback.EVENT.register((p, level, hand) -> {
            var stack = p.getItemInHand(hand);
            boolean blocked = silenced(p)
                    || soulCannotShoot(p, stack)
                    || ((CorruptionTracker.isRealGun(stack) || stack.is(io.wifi.starrailexpress.index.TMMItems.GRENADE)) && disarmed(p));
            return blocked ? net.minecraft.world.InteractionResultHolder.fail(stack)
                    : net.minecraft.world.InteractionResultHolder.pass(stack);
        });
        OnShieldBroken.EVENT.register((victim, killer) -> interrupt(victim));
        ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, amount, taken, blocked) -> {
            if (entity instanceof ServerPlayer player && !blocked && taken > 0) interrupt(player);
        });
    }

    /**
     * 躺倒后的躯干中心。模型躯干跨 0～12 像素，中心在 6/16；翻转 Y 并缩放后高度为
     * (1.501 - 6/16) × 0.9375。末次绕 Y 旋转不改变此轴，绕 Z 正转 90° 将高度投到 -X，
     * 抵消局部 +X 平移 1。绕 Y 转 90° - bodyYaw 后 +X 指向 (sin yaw, 0, -cos yaw)，
     * 即朝向的反向。服务端使用生成时同步的实体 yaw，客户端与渲染器同取 yBodyRot。
     */
    public static Vec3 corpseVisualCenter(PlayerBodyEntity body) {
        float yaw = body.level().isClientSide() ? body.yBodyRot : body.getYRot();
        double torsoHeight = (1.501F - 6.0 / 16) * .9375;
        Vec3 offset = Vec3.directionFromRotation(0, yaw).scale(torsoHeight - 1).add(0, .15, 0);
        return body.position().add(offset.scale(body.getScale()));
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
        eachPlayer(player.serverLevel(), payload::send);
        log(player, event);
    }

    static void log(ServerPlayer player, String event) {
        ReplayEventLog.record("replay.event.apocalypse." + event, ReplayEventLog.player(player));
    }

    static int soulDeaths(Round round) {
        var settings = config();
        // 旧配置可能保留较低的共鸣门槛，不能绕过本局破茧前置。
        return round.revealed.contains(Knight.JUDGEMENT)
                ? Math.max(settings.soulDeaths, settings.soulResonanceDeaths) : settings.soulDeaths;
    }

    public static int soulGold(ServerPlayer player) {
        var settings = config();
        int threshold = round(player.serverLevel()).revealed.contains(Knight.JUDGEMENT)
                ? Math.max(settings.soulGold, settings.soulResonanceGold) : settings.soulGold;
        return Math.max(XundaozhePlayerComponent.REVIVAL_COST, threshold);
    }

    static List<Line> trial(ServerPlayer player, Knight knight, Progress progress, Round round,
                            List<ServerPlayer> live, boolean frozen) {
        if (knight == Knight.SOUL) return progress.sealed ? List.of() : soulTrial(player, round);
        var settings = config();
        var state = progress.dual;
        int kills = settings.judgeKills;
        int limit = settings.judgeSurvivorPercent;
        int goal = ticks(settings.judgeTrialSeconds);
        long remaining = ticks(settings.act2TrialStartDelaySeconds)
                - SREGameTimeComponent.KEY.get(player.serverLevel()).getTicksFromGameStart();
        boolean awake = remaining <= 0;
        var moment = CorruptCopPlayerComponent.KEY.get(player).getCorruptCopTime();
        boolean triggered = moment.isActive() || moment.isHasBeenTriggered();
        boolean order = triggered || live.size() * 100 <= round.startingCount * limit
                || !round.sheriffs.isEmpty() && round.sheriffs.stream()
                        .noneMatch(id -> alive(player.serverLevel().getPlayerByUUID(id)));
        boolean ready = awake && state.kills >= kills && state.qualifiedKill && order;
        if (!frozen) {
            if (ready && triggered) {
                issueSeal(player, Knight.JUDGEMENT);
            } else if (ready && CorruptionTracker.isRealGun(player.getMainHandItem())
                    && !player.isInvisible() && !silenced(player)) {
                if (++progress.trial == 1)
                    player.playNotifySound(SoundEvents.BELL_RESONATE, SoundSource.MASTER, .45F, .55F);
                if (progress.trial >= goal) issueSeal(player, Knight.JUDGEMENT);
            } else {
                progress.trial = Math.max(0, progress.trial - 2);
            }
        }
        return List.of(awake ? check("judgement.awake", true) : check("judgement.sleep", false, (remaining + 19) / 20),
                check("judgement.kills", state.kills >= kills, state.kills, kills),
                check("judgement.armed", state.qualifiedKill),
                check("judgement.order", order, limit),
                trialLine(triggered ? "judgement.instant" : "judgement.trial", progress, triggered ? 0 : goal));
    }

    private static List<Line> soulTrial(ServerPlayer player, Round round) {
        var revival = XundaozhePlayerComponent.KEY.get(player);
        boolean active = revival.isCocoonRevival();
        int deaths = soulDeaths(round);
        int gold = soulGold(player);
        int balance = SREPlayerShopComponent.KEY.get(player).balance;
        boolean eligible = round.corruptCopStarted && round.omen.deaths >= deaths;
        return List.of(round.corruptCopStarted ? check("soul.started", true) : check("soul.waiting", false),
                check("soul.deaths", round.omen.deaths >= deaths, round.omen.deaths, deaths),
                active ? check("soul.paid", true, XundaozhePlayerComponent.REVIVAL_COST)
                        : check("soul.gold", balance >= gold, balance, gold, XundaozhePlayerComponent.REVIVAL_COST),
                line(eligible ? "soul.trial" : "soul.sacrifice", LineState.TRIAL,
                        active ? revival.revivalTicks : 0, XundaozhePlayerComponent.REVIVAL_DURATION,
                        config().soulBellExposeRange));
    }

    public static void cocoonBell(ServerPlayer martyr, PlayerBodyEntity body, int elapsed) {
        Vec3 pos = corpseVisualCenter(body);
        if (elapsed == 0) fx(martyr, "revive", pos, XundaozhePlayerComponent.REVIVAL_DURATION,
                martyr.getId(), body.getYRot());
        double range = config().soulBellExposeRange;
        // 按尸体位置筛选听众，音量覆盖外圈，避免原版 16 格衰减提前静音。
        var bell = new ClientboundSoundPacket(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(SoundEvents.BELL_RESONATE),
                SoundSource.PLAYERS, pos.x, pos.y, pos.z, Math.max(1F, (float) range / 16F + .25F),
                .7F, martyr.getRandom().nextLong());
        eachPlayer(martyr.serverLevel(), listener -> {
            if (listener.distanceToSqr(pos) > range * range) return;
            listener.connection.send(bell);
            if (elapsed != 0 || !listener.isAlive() || !alive(listener)) return;
            var role = RoleUtils.getPlayerRole(listener);
            if (role == Knight.JUDGEMENT.host() || role == Knight.JUDGEMENT.role())
                listener.displayClientMessage(message("soul.warning").withColor(0xFFFFB347), true);
        });
    }

    public static void breakCocoon(ServerPlayer martyr, Vec3 pos, int elapsed) {
        fx(martyr, "break", pos, 12, martyr.getId(), (float) elapsed / XundaozhePlayerComponent.REVIVAL_DURATION);
    }

    public static boolean cocoonBlocked(ServerPlayer player) {
        return player.hasEffect(ModEffects.SKILL_BANED) || player.hasEffect(ModEffects.MOVE_BANED)
                || player.hasEffect(ModEffects.TIME_STOP);
    }

    private static Line trialLine(String key, Progress progress, int goal) {
        return line(key, progress.sealed ? LineState.COMPLETE : LineState.TRIAL,
                progress.sealed ? goal : Math.min(goal, progress.trial / 5 * 5), goal);
    }

    static void cancelTrial(ServerPlayer player, Progress p) {
        if (p.trial > 0) fx(player, "cancel", player.position(), 1, player.getId());
        p.trial = 0;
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
        if (knight == Knight.JUDGEMENT) {
            if (!io.wifi.starrailexpress.util.SREItemUtils.hasItem(player,
                    io.wifi.starrailexpress.index.TMMItems.CROWBAR)) {
                var crowbar = new ItemStack(io.wifi.starrailexpress.index.TMMItems.CROWBAR);
                if (!inventory.add(crowbar) && !crowbar.isEmpty()) player.drop(crowbar, false, false);
            }
            if (!io.wifi.starrailexpress.util.SREItemUtils.hasItem(player,
                    org.agmas.noellesroles.init.ModItems.PATROLLER_REVOLVER)) {
                var patroller = new ItemStack(org.agmas.noellesroles.init.ModItems.PATROLLER_REVOLVER);
                if (!inventory.add(patroller) && !patroller.isEmpty()) player.drop(patroller, false, false);
            }
            if (!io.wifi.starrailexpress.util.SREItemUtils.hasItem(player,
                    io.wifi.starrailexpress.index.TMMItems.GRENADE)) {
                var grenade = new ItemStack(io.wifi.starrailexpress.index.TMMItems.GRENADE);
                if (!inventory.add(grenade) && !grenade.isEmpty()) player.drop(grenade, false, false);
            }
            player.inventoryMenu.slotsChanged(inventory);
            player.containerMenu.broadcastChanges();
            player.inventoryMenu.broadcastChanges();
        }
    }

    static void nightVision(ServerPlayer p) {
        var vision = p.getEffect(MobEffects.NIGHT_VISION);
        if (vision == null || vision.getDuration() < 240)
            p.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 400, 0, false, false, false));
    }

    static void remove(ServerPlayer p, Progress progress) {
        if (progress != null) {
            progress.dual.stopTimer();
            progress.dual.judgeBufferDisarmed = false;
            progress.dual.warrantTarget = null;
            progress.dual.strikes.clear();
        }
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
        return body.getComponent().isAshen() || body.getTags().contains("seventh_seal_ash")
                || SeventhSealManager.ashen(body.level(), body.getPlayerUuid());
    }

    static PlayerBodyEntity aimedBody(ServerPlayer player) {
        var eye = player.getEyePosition();
        var end = player.pick(4, 1, false).getLocation();
        PlayerBodyEntity target = null;
        double best = 16.01;
        var bounds = new AABB(eye, end).inflate(.15);
        for (var b : player.serverLevel().getEntities(TMMEntities.PLAYER_BODY,
                bounds, ApocalypseManager::realBody)) {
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
        Vec3 center = corpseVisualCenter(body);
        fx(p, "revive", center, s.remaining, p.getId(), body.getYRot());
        announce(p, "bell", center, s.remaining);
        return true;
    }

    static boolean validSoulBody(PlayerBodyEntity corpse) {
        return realBody(corpse) && !corpse.isNonInteractable() && !ash(corpse);
    }

    public static boolean canRevive(ServerPlayer p, PlayerBodyEntity corpse) {
        if (!validSoulBody(corpse)) return false;
        var target = findPlayer(p.serverLevel(), corpse.getPlayerUuid());
        return target != null && target.isSpectator() && !PelicanManager.isStashed(target)
                && !SackGhostItems.isFinalDeath(target);
    }

    static void interrupt(Player player) {
        if (!(player instanceof ServerPlayer p)) return;
        if (RoleUtils.getPlayerRole(p) == Knight.SOUL.host()) XundaozhePlayerComponent.KEY.get(p).interruptCocoon();
        interrupt(p, currentRound(p.serverLevel()));
    }

    static void interrupt(ServerPlayer p, Round r) {
        var progress = r == null ? null : r.progress.get(p.getUUID());
        if (progress == null) return;
        var s = progress.dual;
        if (s.corpse == null) return;
        var pos = corpseVisualCenter(s.corpse);
        s.corpse = null;
        s.reviveCd = ticks(config().reviveCooldownSeconds) / 2;
        SREPlayerShopComponent.KEY.get(p).addToBalance(config().reviveCost / 2);
        if (currentRound(p.serverLevel()) != r) return;
        fx(p, "break", pos, 12, p.getId(), 1f - (float) s.remaining / Math.max(1, config().reviveTicks));
        announce(p, "broken", pos, 12);
    }

    private static void revive(ServerPlayer p, State s, Round r) {
        if (!alive(p) || RoleUtils.getPlayerRole(p) != Knight.SOUL.role() || controlled(p)
                || s.silence > 0 || p.position().distanceToSqr(s.origin) > .0625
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
        var pos = p.position();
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
        if (!usable(p, k) || disarmed(p) || p.hasEffect(ModEffects.USED_BANED) || p.getCooldowns().isOnCooldown(item)) return false;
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

    public static boolean disarmed(Player player) {
        if (!(player instanceof ServerPlayer judge) || !SeventhSealManager.isBuffering(judge.serverLevel())) return false;
        var current = currentRound(judge.serverLevel());
        var progress = current == null ? null : current.progress.get(judge.getUUID());
        return progress != null && progress.dual.judgeBufferDisarmed
                && RoleUtils.getPlayerRole(judge) == Knight.JUDGEMENT.role();
    }

    static void startJudgement(ServerPlayer judge, State state, Round round) {
        var level = judge.serverLevel();
        state.judgeBufferDisarmed = false;
        if (!SeventhSealManager.isActiveOrResolved(level)) {
            var settings = config();
            int targets = BloodJudgeRole.countRemainingTargets(level, judge);
            int minimum = Math.max(1, settings.judgeMinTimeSeconds);
            int duration = Math.clamp(settings.judgeBaseTimeSeconds + (long) targets * settings.judgeTimePerTargetSeconds,
                    minimum, Math.max(minimum, settings.judgeMaxTimeSeconds));
            state.judgeTimeRemaining = state.judgeTimeTotal = ticks(Math.min(duration, Integer.MAX_VALUE / 20 - 31));
            state.judgeTimerActive = true;
        }
        refreshWarrant(level, judge, state, round);
    }

    static void tickJudgement(ServerPlayer judge, Round round) {
        if (!judge.isAlive() || !alive(judge) || RoleUtils.getPlayerRole(judge) != Knight.JUDGEMENT.role()) return;
        var level = judge.serverLevel();
        var state = round.progress(judge).dual;
        if (!state.judgeTimerActive || --state.judgeTimeRemaining > 0) return;
        state.stopTimer();
        if (BloodJudgeRole.countRemainingTargets(level, judge) == 0) return;
        if (ApocalypseChronicleSavedData.get(level).seventhSealReady()) {
            SeventhSealManager.loosenFromJudgeDefeat(level, "timeout");
            return;
        }
        round.timeoutDeaths.add(judge.getUUID());
        SackGhostItems.sealFinalDeath(judge);
        GameUtils.forceKillPlayer(judge, true, null, JUDGE_TIMEOUT);
        level.getServer().getPlayerList().broadcastSystemMessage(message("judge.backlash", judge.getScoreboardName()), false);
    }

    static void refreshWarrant(ServerLevel level, ServerPlayer judge, State state, Round round) {
        if (state.warrantTarget != null && BloodJudgeRole.isValidTarget(level, judge, findPlayer(level, state.warrantTarget))) return;
        state.warrantTarget = null;
        var candidates = new ArrayList<ServerPlayer>();
        var priority = new ArrayList<ServerPlayer>();
        eachPlayer(level, other -> {
            if (!BloodJudgeRole.isValidTarget(level, judge, other)) return;
            candidates.add(other);
            if (!round.omen.inside(other) && guilty(other, round)) priority.add(other);
        });
        if (candidates.isEmpty()) return;
        var pool = priority.isEmpty() ? candidates : priority;
        var chosen = pool.get(judge.getRandom().nextInt(pool.size()));
        state.warrantTarget = chosen.getUUID();
        signal(judge, "warrant");
        judge.playNotifySound(SoundEvents.BELL_RESONATE, SoundSource.MASTER, .4F, .5F);
        chosen.displayClientMessage(Component.translatable("apocalypse.dual.warrant_marked"), true);
    }

    static void completeWarrant(ServerPlayer judge, ServerPlayer victim, State state, Round round) {
        if (!victim.getUUID().equals(state.warrantTarget)) return;
        state.warrantTarget = null;
        if (state.judgeTimerActive) {
            state.judgeTimeRemaining = Math.min(state.judgeTimeTotal + ticks(30),
                    state.judgeTimeRemaining + Math.max(0, config().judgeWarrantKillBonusSeconds) * 20);
        }
        if (!round.progress(victim).dual.guiltyVictim) {
            if (state.gunCd > 60) {
                state.gunCd = Math.max(60, state.gunCd - 50);
                if (judge.getCooldowns().isOnCooldown(ApocalypseItems.JUDGEMENT_REVOLVER))
                    judge.getCooldowns().addCooldown(ApocalypseItems.JUDGEMENT_REVOLVER, state.gunCd);
            }
            judge.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 40, 0, false, false));
        }
        signal(judge, "warrant_done");
        fx(judge, "warrant_done", victim.position(), 20, victim.getId());
        judge.displayClientMessage(Component.translatable("apocalypse.dual.warrant_done", victim.getScoreboardName()), true);
        refreshWarrant(judge.serverLevel(), judge, state, round);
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
            var shooter = r.progress(p).dual;
            int before = shooter.kills;
            if (!pierced || armor.getArmor() == 0) {
                shooter.gunCd = cooldown;
                GameUtils.killPlayer(victim, true, p, Noellesroles.id("judgement_revolver"));
                cooldown = shooter.gunCd;
            } else {
                // 命中多层盾未能直接击杀时冷却减半，避免陷入长空窗
                cooldown = Math.max(40, cooldown / 2);
            }
            if (!alive(victim) || shooter.kills > before) hitType = guilty ? 3 : 2;
            else if (pierced) hitType = 1;
            if (guilty && shooter.kills > before) {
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
        if (!usable(p, Knight.JUDGEMENT) || disarmed(p) || controlled(p)) return false;
        var c = config();
        var r = round(p.serverLevel());
        var progress = r.progress(p);
        var s = progress.dual;
        s.sight = 200;
        double coneRangeSq = c.courtRange * c.courtRange;
        double nearRangeSq = c.courtPerimeterRange * c.courtPerimeterRange;
        Vec3 eye = p.getEyePosition();
        Vec3 look = p.getLookAngle();
        var candidates = new ArrayList<ServerPlayer>();
        var guiltyTargets = new HashSet<UUID>();
        eachPlayer(p.serverLevel(), other -> {
            if (other == p || !alive(other) || r.omen.inside(other)) return;
            double distance = p.distanceToSqr(other);
            if (distance > nearRangeSq && (distance > coneRangeSq
                    || look.dot(other.getEyePosition().subtract(eye).normalize()) < .45)) return;
            if (guilty(other, r)) guiltyTargets.add(other.getUUID());
            candidates.add(other);
        });
        var targets = candidates.stream()
                .sorted(Comparator.comparing((ServerPlayer target) -> !guiltyTargets.contains(target.getUUID()))
                        .thenComparingDouble(p::distanceToSqr))
                .limit(Math.max(1, c.courtMaxTargets)).toList();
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

    private static void tickTrialMark(ServerPlayer defendant, State state, Round round) {
        if (state.contemptExpose > 0) state.contemptExpose--;
        if (state.trialMark <= 0) return;
        if (--state.trialMark == 0 || !alive(defendant)) {
            state.trialMark = 0;
            state.trialJudge = null;
            state.contemptTriggered = false;
            return;
        }
        if (state.contemptTriggered || round.omen.inside(defendant)) return;
        var judge = findPlayer(defendant.serverLevel(), state.trialJudge);
        if (!alive(judge) || RoleUtils.getPlayerRole(judge) != Knight.JUDGEMENT.role()
                || defendant.distanceToSqr(judge) <= 10.0 * 10.0) return;
        state.contemptTriggered = true;
        state.contemptExpose = 40;
        defendant.addEffect(new MobEffectInstance(ModEffects.MOVE_BANED, 24, 0, false, false));
        fx(defendant, "contempt", defendant.position(), 24, defendant.getId());
        var message = Component.translatable("apocalypse.dual.contempt", defendant.getScoreboardName());
        defendant.displayClientMessage(message, true);
        judge.displayClientMessage(message, true);
    }

    static void tick(ServerPlayer p, State s, Round r) {
        tickTrialMark(p, s, r);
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
        if (!alive(target) || !alive(p) || disarmed(p) || RoleUtils.getPlayerRole(p) != Knight.JUDGEMENT.role()) return;
        applyCourtSilence(target, r, config().courtSilenceTicks);
        var targetState = r.progress(target).dual;
        targetState.trialMark = Math.max(targetState.trialMark, 80);
        targetState.trialJudge = p.getUUID();
        targetState.contemptTriggered = false;
    }
}
