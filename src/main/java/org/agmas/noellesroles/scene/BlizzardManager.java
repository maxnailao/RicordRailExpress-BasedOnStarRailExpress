package org.agmas.noellesroles.scene;

import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.data.MapStatusBarType;
import net.exmo.sre.meeting.MeetingManager;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.packet.SnowguaiBlizzardInfoS2CPacket;
import org.agmas.noellesroles.packet.StormStateS2CPacket.Kind;
import org.agmas.noellesroles.packet.StormStateS2CPacket.Phase;
import org.agmas.noellesroles.role.ModRoles;
import pro.fazeclan.river.stupid_express.modifier.refugee.cca.RefugeeComponent;

public final class BlizzardManager {
    private static final StormCycle SNOW = new StormCycle(Kind.BLIZZARD);
    private static final StormCycle SAND = new StormCycle(Kind.SANDSTORM);
    private static MapStatusBarType originalBar;
    private static int clock;

    private BlizzardManager() {}

    static boolean paused(ServerLevel level) {
        var refugee = RefugeeComponent.KEY.get(level);
        return MeetingManager.isActive(level) || SREGameTimeComponent.KEY.get(level).isTimeFrozen()
                || refugee.rewindActive() || refugee.isPendingRestore;
    }

    public static void tick(ServerLevel level) {
        if (level.dimension() != Level.OVERWORLD || !SREGameWorldComponent.KEY.get(level).isRunning()) return;
        boolean freeze = paused(level) || level.players().isEmpty();
        if (!freeze) clock++;
        var settings = AreasWorldComponent.KEY.get(level).areasSettings;
        SNOW.tick(level, settings.bigsnowsnow, freeze, clock);
        SAND.tick(level, settings.sandstormEnabled, freeze, clock);
        if (!freeze && clock % 20 == 0) {
            byte type = SNOW.isFinal() ? SnowguaiBlizzardInfoS2CPacket.TYPE_FINAL
                    : SNOW.active() ? SnowguaiBlizzardInfoS2CPacket.TYPE_NORMAL : SnowguaiBlizzardInfoS2CPacket.TYPE_NONE;
            var game = SREGameWorldComponent.KEY.get(level);
            for (ServerPlayer player : level.players()) {
                if (game.isRole(player, ModRoles.SNOWGUAI_WOW)) {
                    ServerPlayNetworking.send(player, new SnowguaiBlizzardInfoS2CPacket(SNOW.next(), type, SNOW.remaining()));
                }
            }
        }
    }

    static void sync(ServerPlayer player) {
        if (player.level().dimension() != Level.OVERWORLD) return;
        SNOW.send(player);
        SAND.send(player);
    }

    // 两种天气可交叠，只保存首次覆盖前的地图设置。
    static void updateBar(ServerLevel level) {
        var areas = AreasWorldComponent.KEY.get(level);
        var settings = areas.areasSettings;
        if (originalBar == null) originalBar = settings.mapStatusBar;
        MapStatusBarType target = SAND.active() ? MapStatusBarType.THIRST
                : SNOW.active() ? MapStatusBarType.WARMTH : originalBar;
        if (!SNOW.active() && !SAND.active()) originalBar = null;
        if (settings.mapStatusBar != target) {
            settings.mapStatusBar = target;
            areas.sync();
            MapStatusBarRuntime.switchBar(level, target);
        }
    }

    public static void reset(ServerLevel level) {
        if (level.dimension() != Level.OVERWORLD) return;
        clock = 0;
        SAND.finish(level, Phase.RESET);
        SNOW.finish(level, Phase.RESET);
    }

    public static boolean triggerForcedBlizzard(ServerLevel level, int durationTicks) {
        return SNOW.start(level, Phase.FORCED, durationTicks);
    }

    public static void activateFinalBlizzard(ServerLevel level) {
        SNOW.start(level, Phase.FINAL, Integer.MAX_VALUE);
    }

    public static boolean forceStopAll(ServerLevel level) {
        return SNOW.finish(level, Phase.STOPPED);
    }

    public static boolean triggerSandstorm(ServerLevel level, int seconds) {
        return SAND.start(level, Phase.FORCED, seconds * 20);
    }

    public static boolean stopSandstorm(ServerLevel level) {
        return SAND.finish(level, Phase.STOPPED);
    }

    public static boolean isSandstormActive() {
        return SAND.active();
    }

    public static boolean isBlizzardActive() {
        return SNOW.active();
    }

    public static boolean isFinalBlizzardActive() {
        return SNOW.isFinal();
    }

    public static int getNextBlizzardIn() {
        return SNOW.next();
    }

    public static void delayNextBlizzard(int ticks) {
        SNOW.delay(ticks);
    }

    public static int getActiveRemainingTicks() {
        return SNOW.remaining();
    }
}
