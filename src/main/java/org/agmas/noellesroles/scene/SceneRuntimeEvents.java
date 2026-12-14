package org.agmas.noellesroles.scene;

import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.block_entity.MinigameQuestBlockEntity;
import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

import org.agmas.noellesroles.content.entity.HurricaneEntity;
import org.agmas.noellesroles.init.ModEntities;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class SceneRuntimeEvents {
    private static final Map<UUID, Integer> ZERO_AIR_TICKS = new HashMap<>();

    private SceneRuntimeEvents() {
    }

    public static void register() {
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> BlizzardManager.sync(handler.player));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            SandstormEffects.remove(handler.player);
            MapStatusBarRuntime.forget(handler.player);
        });
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((player, origin, destination) -> {
            SandstormEffects.remove(player);
            MapStatusBarRuntime.forget(player);
            BlizzardManager.sync(player);
        });
        ServerWorldEvents.UNLOAD.register((server, world) -> BlizzardManager.reset(world));
        OnGameEnd.EVENT.register((world, gameWorldComponent) -> {
            clearHurricanes(world);
            ZERO_AIR_TICKS.clear();
            SceneEventManager.clear(world);
            BlizzardManager.reset(world);
            MapStatusBarRuntime.clear(world);
            resetSabotageMinigameQuestCooldowns(world);
        });
        ServerTickEvents.END_WORLD_TICK.register(level -> {
            if (level instanceof ServerLevel serverLevel) {
                tickOxygenDrowning(serverLevel);
                MapStatusBarRuntime.tick(serverLevel);
                SceneEventManager.tickSabotageAlarm(serverLevel);
                BlizzardManager.tick(serverLevel);
            }
        });
    }

    public static void clearHurricanes(ServerLevel level) {
        for (HurricaneEntity hurricane : level.getEntities(ModEntities.HURRICANE, entity -> true)) {
            hurricane.discard();
        }
    }

    private static void resetSabotageMinigameQuestCooldowns(ServerLevel level) {
        if (GameUtils.taskBlocks == null || GameUtils.taskBlocks.isEmpty()) {
            return;
        }
        for (var entry : GameUtils.taskBlocks.entrySet()) {
            int type = entry.getValue();
            if (type != 14 && type != 15) {
                continue;
            }
            if (level.getBlockEntity(entry.getKey()) instanceof MinigameQuestBlockEntity questBe
                    && questBe.isSabotageTrigger()
                    && questBe.getLastSabotageTime() != 0) {
                questBe.setLastSabotageTime(0);
            }
        }
    }

    private static void tickOxygenDrowning(ServerLevel level) {
        if (!SREGameWorldComponent.KEY.get(level).isRunning() || !isOxygenDrowningEnabled(level)) {
            clearOxygenDrowning(level);
            return;
        }
        for (ServerPlayer player : level.players()) {
            if (!GameUtils.isPlayerAliveAndSurvival(player)) {
                ZERO_AIR_TICKS.remove(player.getUUID());
                continue;
            }
            if (player.getAirSupply() <= 0) {
                int ticks = ZERO_AIR_TICKS.getOrDefault(player.getUUID(), 0) + 1;
                ZERO_AIR_TICKS.put(player.getUUID(), ticks);
                if (ticks >= 5 * 20) {
                    ZERO_AIR_TICKS.remove(player.getUUID());
                    player.setAirSupply(Player.TOTAL_AIR_SUPPLY);
                    GameUtils.killPlayer(player, true, null, GameConstants.DeathReasons.DROWNED);
                }
            } else {
                ZERO_AIR_TICKS.remove(player.getUUID());
            }
        }
    }

    private static boolean isOxygenDrowningEnabled(ServerLevel level) {
        return AreasWorldComponent.KEY.get(level).areasSettings.enableOxygenDrowning;
    }

    private static void clearOxygenDrowning(ServerLevel level) {
        for (ServerPlayer player : level.players()) {
            ZERO_AIR_TICKS.remove(player.getUUID());
        }
    }
}
