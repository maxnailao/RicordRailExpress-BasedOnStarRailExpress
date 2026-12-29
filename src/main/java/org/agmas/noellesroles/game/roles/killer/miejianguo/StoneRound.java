package org.agmas.noellesroles.game.roles.killer.miejianguo;

import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.event.OnDeathWithBody;
import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.event.OnGameStarted;
import io.wifi.starrailexpress.event.OnPlayerDeathWithKiller;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundRemoveMobEffectPacket;
import net.minecraft.network.protocol.game.ClientboundUpdateMobEffectPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.roles.killer.miejianguo.MieRole.Stone;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;

import java.util.*;

/** 按对局记录宝石归属限制和已发出的效果，施术者死亡或换职不重置次数。 */
final class StoneRound {
    private static final Map<ServerLevel, StoneRound> ROUNDS = new WeakHashMap<>();
    private final Set<UUID> corpses = new HashSet<>();
    private final Map<UUID, Flight> flights = new HashMap<>();
    private final Map<UUID, Long> fading = new HashMap<>();
    private UUID caster;
    private final Map<UUID, Integer> unlocked = new HashMap<>();
    private int used;

    private static StoneRound get(ServerLevel level) {
        return ROUNDS.computeIfAbsent(level, unused -> new StoneRound());
    }

    static boolean alive(ServerPlayer sp) {
        return sp != null && !sp.isRemoved() && sp.isAlive() && GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(sp)
                && SREGameWorldComponent.getInstance(sp).getRole(sp) != null;
    }

    static boolean civilian(ServerPlayer sp) {
        if (!alive(sp)) return false;
        var role = SREGameWorldComponent.getInstance(sp).getRole(sp);
        return role.isInnocent() && !role.isVigilanteTeam() && !role.isNeutrals();
    }

    static boolean reserved(ServerPlayer sp) {
        var level = sp.serverLevel();
        if (!get(level).corpses.isEmpty()) return true;
        var game = SREGameWorldComponent.getInstance(sp);
        for (var p : level.players()) {
            if (game.isRole(p, ModRoles.QIYIDAZHUAN) && alive(p)) return true;
        }
        return false;
    }

    static int stones(ServerPlayer sp) {
        return get(sp.serverLevel()).unlocked.getOrDefault(sp.getUUID(), 0);
    }

    static void saveStones(ServerPlayer sp, int stones) {
        get(sp.serverLevel()).unlocked.put(sp.getUUID(), stones);
    }

    static int spent(ServerPlayer sp) {
        return get(sp.serverLevel()).used;
    }

    static void mark(ServerPlayer sp, Stone stone) {
        get(sp.serverLevel()).used |= stone.bit();
    }

    static void register() {
        OnGameStarted.EVENT.register(StoneRound::reset);
        OnGameEnd.EVENT.register((level, game) -> reset(level));
        // 只登记实际生成的尸体。区块卸载时保留，销毁后释放购买限制。
        OnDeathWithBody.EVENT.register((victim, killer, cause, body) -> {
            if (victim instanceof ServerPlayer sp && body != null && !body.isRemoved()
                    && SREGameWorldComponent.getInstance(sp).isRole(sp, ModRoles.QIYIDAZHUAN))
                get(sp.serverLevel()).corpses.add(body.getUUID());
        });
        ServerEntityEvents.ENTITY_UNLOAD.register((entity, level) -> {
            if (!(entity instanceof PlayerBodyEntity)) return;
            var state = ROUNDS.get(level);
            var reason = entity.getRemovalReason();
            if (state != null && reason != null && reason.shouldDestroy())
                state.corpses.remove(entity.getUUID());
        });
        OnPlayerDeathWithKiller.EVENT.register((victim, killer, cause) -> {
            if (!(victim instanceof ServerPlayer sp)) return;
            var state = get(sp.serverLevel());
            state.flights.remove(sp.getUUID());
            if (state.fading.remove(sp.getUUID()) != null) removeFade(sp);
        });
        UseEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (player instanceof ServerPlayer sp && entity instanceof PlayerBodyEntity body && recover(sp, body))
                return InteractionResult.SUCCESS;
            return InteractionResult.PASS;
        });
        EntityTrackingEvents.START_TRACKING.register((entity, viewer) -> {
            if (entity instanceof ServerPlayer sp) {
                var effect = sp.getEffect(ModEffects.SNAP_FADE);
                if (effect != null) viewer.connection.send(new ClientboundUpdateMobEffectPacket(sp.getId(), effect, false));
            }
        });
        ServerTickEvents.END_WORLD_TICK.register(level -> {
            var state = ROUNDS.get(level);
            if (state != null && SREGameWorldComponent.getInstance(level).isRunning()) state.tick(level);
        });
    }

    private static void reset(ServerLevel level) {
        var state = ROUNDS.remove(level);
        if (state == null) return;
        for (var p : level.players()) {
            if (p.hasEffect(ModEffects.SNAP_FADE)) removeFade(p);
            p.removeEffect(ModEffects.TIME_STONE);
        }
    }

    static boolean recoverNearby(ServerPlayer sp) {
        for (var body : sp.serverLevel().getEntitiesOfClass(PlayerBodyEntity.class, sp.getBoundingBox().inflate(3)))
            if (recover(sp, body)) return true;
        return false;
    }

    private static boolean recover(ServerPlayer sp, PlayerBodyEntity body) {
        if (!GloveData.ready(sp) || sp.distanceToSqr(body) > 9 || !sp.hasLineOfSight(body)
                || body.isRemoved() || !get(sp.serverLevel()).corpses.contains(body.getUUID())) return false;
        if (!RoleData.test(GloveData.class, sp, data -> data.unlock(Stone.TIME))) return false;
        sp.displayClientMessage(MieRole.message("found"), true);
        return true;
    }

    static boolean snap(ServerPlayer sp) {
        var level = sp.serverLevel();
        var state = get(level);
        List<ServerPlayer> targets = new ArrayList<>();
        for (var p : level.players()) if (civilian(p)) targets.add(p);
        if (targets.isEmpty() || (state.used & Stone.SNAP.bit()) != 0) return false;
        mark(sp, Stone.SNAP);
        state.caster = sp.getUUID();
        Collections.shuffle(targets);
        level.playSound(null, sp.blockPosition(), SoundEvents.TRIPWIRE_CLICK_ON, SoundSource.PLAYERS, 1.6f, 1.45f);
        level.playSound(null, sp.blockPosition(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, .7f, 1.6f);
        for (var p : targets.subList(0, Math.max(1, targets.size() / 3))) {
            state.fading.put(p.getUUID(), level.getGameTime() + 400);
            applyFade(p, 400);
            p.sendSystemMessage(MieRole.message("erased"));
        }
        return true;
    }

    private static void applyFade(ServerPlayer p, int left) {
        var effect = new MobEffectInstance(ModEffects.SNAP_FADE, left, 0, false, false, false);
        p.addEffect(effect);
        var packet = new ClientboundUpdateMobEffectPacket(p.getId(), effect, false);
        PlayerLookup.tracking(p).forEach(viewer -> viewer.connection.send(packet));
    }

    private static void removeFade(ServerPlayer p) {
        p.removeEffect(ModEffects.SNAP_FADE);
        var packet = new ClientboundRemoveMobEffectPacket(p.getId(), ModEffects.SNAP_FADE);
        PlayerLookup.tracking(p).forEach(viewer -> viewer.connection.send(packet));
    }

    private void tick(ServerLevel level) {
        if (!flights.isEmpty()) flights.entrySet().removeIf(entry ->
                !(level.getPlayerByUUID(entry.getKey()) instanceof ServerPlayer p) || !alive(p) || entry.getValue().step(p));
        if (fading.isEmpty()) return;
        // 死亡回调也可能移除目标，不能在迭代原表时调用判杀。
        for (var id : List.copyOf(fading.keySet())) {
            if (!(level.getPlayerByUUID(id) instanceof ServerPlayer p)) continue;
            Long expiry = fading.get(id);
            if (expiry == null) continue;
            int left = (int) (expiry - level.getGameTime());
            if (!alive(p) || left <= 0) {
                fading.remove(id);
                removeFade(p);
                if (alive(p)) {
                    level.sendParticles(ParticleTypes.ASH, p.getX(), p.getY() + 1, p.getZ(), 80, .4, .7, .4, .12);
                    GameUtils.forceKillPlayer(p, false, level.getPlayerByUUID(caster), Noellesroles.id("snap"));
                }
            } else {
                if (!p.hasEffect(ModEffects.SNAP_FADE)) applyFade(p, left);
                if (left % 3 == 0) {
                    double y = p.getY() + p.getBbHeight() * left / 400d;
                    level.sendParticles(ParticleTypes.ASH, p.getX(), y, p.getZ(), 4, .24, .16, .24, .04);
                    level.sendParticles(ParticleTypes.REVERSE_PORTAL, p.getX(), y, p.getZ(), 2, .26, .14, .26, .08);
                }
            }
        }
    }

    static void launch(ServerPlayer sp, ServerPlayer target) {
        var direction = target.position().subtract(sp.position()).multiply(1, 0, 1);
        if (direction.lengthSqr() < .001) direction = Vec3.directionFromRotation(0, sp.getYRot());
        get(sp.serverLevel()).flights.put(target.getUUID(), new Flight(target.position(), direction.normalize()));
        target.stopUsingItem();
        target.stopRiding();
        sp.serverLevel().playSound(null, sp.blockPosition(), SoundEvents.IRON_GOLEM_ATTACK, SoundSource.PLAYERS, 1, .65f);
    }

    /** 十刻飞行，逐段扫掠防穿墙；撞墙或落地后开始计时。 */
    private static final class Flight {
        final Vec3 start, direction;
        int ticks;
        Flight(Vec3 start, Vec3 direction) {
            this.start = start;
            this.direction = direction;
        }

        boolean step(ServerPlayer p) {
            double t = ++ticks / 10d;
            Vec3 next = start.add(direction.scale(8 * t)).add(0, 3 * t * (1 - t), 0);
            if (next.distanceToSqr(p.position()) > 9) return true;
            if (!safe(p, next)) next = new Vec3(next.x, Math.min(next.y, p.getY()), next.z);
            if (safe(p, next)) {
                p.setDeltaMovement(Vec3.ZERO);
                p.teleportTo(next.x, next.y, next.z);
                if (ticks < 10) return false;
            }
            p.stopUsingItem();
            for (var effect : List.of(ModEffects.DOG_DOWN, ModEffects.MOVE_BANED, ModEffects.SKILL_BANED,
                    ModEffects.USED_BANED, ModEffects.TURN_BANED, MobEffects.BLINDNESS)) {
                p.addEffect(new MobEffectInstance(effect, 300, 0, false, false, false));
            }
            return true;
        }

        private boolean safe(ServerPlayer p, Vec3 next) {
            var box = p.getBoundingBox().expandTowards(next.subtract(p.position()));
            return p.level().getWorldBorder().isWithinBounds(box) && p.level().noCollision(p, box);
        }
    }
}
