package pro.fazeclan.river.stupid_express.role.arsonist;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.MeetingEndEvent;
import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.event.OnPlayerDeathWithKiller;
import io.wifi.starrailexpress.game.GameUtils;
import org.agmas.noellesroles.game.moment.MomentManager;
import org.agmas.noellesroles.game.moment.MomentType;
import org.agmas.noellesroles.game.roles.killer.ma_chen_xu.SackGhostItems;
import org.agmas.noellesroles.component.DeathPenaltyComponent;
import org.agmas.noellesroles.init.ModEffects;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.exmo.sre.meeting.MeetingManager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.network.chat.Component;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.GameType;
import pro.fazeclan.river.stupid_express.constants.SEItems;

/** 统一注册死亡、附身、复活及退出清理；仅本次纵火时刻的新死者可以接力恢复。 */
public final class ArsonistEvents {
    private static final Map<UUID, ServerLevel> PENDING_REVIVALS = new HashMap<>();
    private ArsonistEvents() {}

    public static void init() {
        ArsonistPackets.register();
        ArsonistIntroManager.register();
        // 喷火枪不限制职业：非纵火犯的燃料与冷却由独立状态驱动，状态不占用职业数据组件。
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            List<ServerPlayer> online = server.getPlayerList().getPlayers();
            for (ServerPlayer p : online) {
                boolean holdsFlame = p.getMainHandItem().is(SEItems.FLAMETHROWER)
                        || SimpleFlamethrowerState.HOLDER_FIELDS.containsKey(p.getUUID());
                if (!holdsFlame) continue;
                // 纵火犯由自己的 RoleData 结算，这里不再为它建立独立状态。
                var data = ArsonistRoleData.of(p);
                if (data != null && data.arsonMoment) continue;
                FlamethrowerGun gun = FlamethrowerGun.stateOf(p);
                if (gun == null) continue;
                gun.serverTick(p);
                if (server.getTickCount() % 10 == 0) gun.maintainHeat(p);
            }
        });
        OnPlayerDeathWithKiller.FINAL_EVENT.register((victim, killer, reason) -> {
            if (!(victim instanceof ServerPlayer target)) return;
            if (reason.equals(ArsonistRules.IGNITED) || reason.equals(ArsonistRules.FAILED_IGNITE)) {
                ServerPlayNetworking.send(target, new ArsonistPackets.DeathFxS2C());
                io.wifi.starrailexpress.util.ParticleFx.sendCustom(target.serverLevel(),
                        pro.fazeclan.river.stupid_express.StupidExpress.id("arsonist_kill"),
                        target.position().add(0, 0.6D, 0), 4);
                target.serverLevel().playSound(null, target.blockPosition(), net.minecraft.sounds.SoundEvents.BLAZE_DEATH,
                        net.minecraft.sounds.SoundSource.PLAYERS, 0.8F, 1.05F);
            }
            var own = ArsonistRoleData.of(target);
            boolean paused = MomentManager.isPaused(target.serverLevel(), MomentType.ARSONIST);
            if (own != null && !paused) own.reset();
            SimpleFlamethrowerState.dropHeatOnDeath(target);
            SimpleFlamethrowerState.removeListener(target);
            if (paused) return;
            for (var p : target.serverLevel().players()) {
                var data = ArsonistRoleData.of(p);
                if (data != null && data.burnValues.containsKey(target.getUUID())) data.forgetTarget(target);
                if (data != null) data.onMomentDeath(target, reason);
            }
        });
        OnGameEnd.EVENT.register((level, game) -> {
            PENDING_REVIVALS.entrySet().removeIf(entry -> entry.getValue() == level);
            for (var p : level.players()) {
                var data = ArsonistRoleData.of(p);
                if (data != null) data.reset(false);
            }
            for (var p : level.players()) FlamethrowerGun.forget(p);
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> PENDING_REVIVALS.clear());
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % 10 != 0) return;
            for (var p : server.getPlayerList().getPlayers()) {
                var data = ArsonistRoleData.of(p);
                if (data != null && data.arsonMoment) data.maintainMomentSpectators();
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            var data = ArsonistRoleData.of(handler.player);
            if (data != null) data.reset();
            FlamethrowerGun.forget(handler.player);
            SimpleFlamethrowerState.removeListener(handler.player);
        });
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((player, origin, destination) -> {
            var data = ArsonistRoleData.of(player);
            if (data != null) {
                if (data.activeOilCan != null && origin.getEntity(data.activeOilCan) instanceof LargeOilCanEntity can) can.finish();
                data.reset();
            }
            syncPlayer(player);
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            revivePendingVictim(handler.player);
            syncPlayer(handler.player);
        });
        MeetingEndEvent.EVENT.register(level -> {
            if (PENDING_REVIVALS.isEmpty()) return;
            for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
                if (PENDING_REVIVALS.get(player.getUUID()) == level && !player.hasDisconnected()) {
                    revivePendingVictim(player);
                }
            }
        });
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            // 喷火枪不再限制职业：任何人在纵火时刻之外、或者其他职业拿着它时也能喷火。
            if (hand == InteractionHand.MAIN_HAND && player.getMainHandItem().is(SEItems.FLAMETHROWER)) {
                SEItems.FLAMETHROWER.use(level, player, hand);
                return InteractionResult.CONSUME;
            }
            // 其他物品继续正常方块交互，避免纵火时刻吞掉开锁器等道具的使用。
            return InteractionResult.PASS;
        });
    }

    private static void syncPlayer(ServerPlayer viewer) {
        int heat = 0;
        ArsonistIntroManager.join(viewer);
        for (var p : viewer.serverLevel().players()) {
            var data = ArsonistRoleData.of(p);
            if (data != null) {
                heat = Math.max(heat, data.burnValues.getOrDefault(viewer.getUUID(), 0));
                if (data.arsonMoment) ServerPlayNetworking.send(viewer,
                        new ArsonistPackets.MomentS2C(p.getUUID(), true, data.momentTicks));
                data.maintainMomentSpectators();
            }
            var gun = SimpleFlamethrowerState.existing(p);
            if (gun != null) heat = Math.max(heat, gun.burnValues.getOrDefault(viewer.getUUID(), 0));
        }
        ServerPlayNetworking.send(viewer, new ArsonistPackets.HeatS2C(heat));
    }

    /** 先消耗名单再调用本方法；离线或遇到会议的死者等待本局允许复活。 */
    static void releaseMomentVictims(ServerPlayer owner, ServerLevel roundLevel, Set<UUID> victims, boolean revive) {
        for (UUID id : victims) {
            ServerPlayer target = owner.server.getPlayerList().getPlayer(id);
            if (target == null || target.hasDisconnected()) {
                if (revive) PENDING_REVIVALS.put(id, roundLevel);
                continue;
            }
            var penalty = DeathPenaltyComponent.KEY.get(target);
            if (owner.getUUID().equals(penalty.limitCameraUUID)) {
                penalty.clear();
                for (var effect : java.util.List.of(ModEffects.MOVE_BANED, ModEffects.USED_BANED)) {
                    var current = target.getEffect(effect);
                    if (current != null && current.getAmplifier() == 0 && current.getDuration() <= 40) target.removeEffect(effect);
                }
            }
            if (revive) reviveMomentVictim(target, roundLevel);
            ServerPlayNetworking.send(target, new ArsonistPackets.SpectatorS2C(owner.getUUID(), false));
        }
        if (!victims.isEmpty()) org.agmas.noellesroles.init.ModEventsRegister.reJudgeSpectatorsPenalty(roundLevel);
    }

    private static void revivePendingVictim(ServerPlayer target) {
        ServerLevel pending = PENDING_REVIVALS.remove(target.getUUID());
        if (pending != null) reviveMomentVictim(target, pending);
    }

    private static void reviveMomentVictim(ServerPlayer target, ServerLevel roundLevel) {
        if (SREGameWorldComponent.KEY.get(roundLevel).getGameStatus() != SREGameWorldComponent.GameStatus.ACTIVE
                || GameUtils.isPlayerAliveAndSurvival(target) || SackGhostItems.isFinalDeath(target)
                || SackGhostItems.isFinalDeath(roundLevel, target.getUUID())) return;
        if (MeetingManager.isActive(roundLevel)) {
            PENDING_REVIVALS.put(target.getUUID(), roundLevel);
            return;
        }
        if (target.serverLevel() != roundLevel) {
            var spawn = roundLevel.getSharedSpawnPos();
            if (!target.teleportTo(roundLevel, spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5,
                    Set.of(), target.getYRot(), target.getXRot())) return;
        }
        var body = GameUtils.findPlayerBodyEntity(target);
        GameUtils.revivePlayerToItsRoom(target);
        if (target.gameMode.getGameModeForPlayer() != GameType.ADVENTURE) return;
        if (body != null) body.discard();
        target.removeEffect(pro.fazeclan.river.stupid_express.constants.SEEffects.BURNING);
        target.clearFire();
        target.sendSystemMessage(Component.translatable("message.stupid_express.arsonist.revived"));
    }
}
