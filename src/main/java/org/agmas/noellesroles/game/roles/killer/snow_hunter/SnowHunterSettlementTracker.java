package org.agmas.noellesroles.game.roles.killer.snow_hunter;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.OnPlayerDeathWithKiller;
import io.wifi.starrailexpress.game.GameUtils;
import org.agmas.noellesroles.role.ModRoles;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 服务端记录本局被雪原猎手击杀的玩家，供对局结算界面播放专属「瞄准镜锁定 → 狙击枪射击弹孔 → 红 X」处决动画。
 */
public final class SnowHunterSettlementTracker {

    private static final Map<UUID, Long> VICTIM_KILL_TIME_MS = new ConcurrentHashMap<>();
    private static boolean registered = false;

    private SnowHunterSettlementTracker() {
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        OnPlayerDeathWithKiller.FINAL_EVENT.register((victim, killer, deathReason) -> {
            if (victim == null || victim.level().isClientSide()) {
                return;
            }
            SREGameWorldComponent game = SREGameWorldComponent.KEY.get(victim.level());
            if (killer != null && game != null && game.isRole(killer, ModRoles.SNOW_HUNTER)) {
                VICTIM_KILL_TIME_MS.put(victim.getUUID(), System.currentTimeMillis());
            } else {
                // 若被其他角色击杀（例如复活后再死于他人），清除雪原猎手击杀标记
                VICTIM_KILL_TIME_MS.remove(victim.getUUID());
            }
        });
    }

    /** 判断指定玩家在本局是否最终死于雪原猎手之手。 */
    public static boolean wasKilledBySnowHunterThisRound(UUID victimUuid) {
        if (victimUuid == null) {
            return false;
        }
        Long killMs = VICTIM_KILL_TIME_MS.get(victimUuid);
        if (killMs == null) {
            return false;
        }
        long roundStart = GameUtils.startTime;
        return roundStart <= 0L || killMs >= roundStart - 1000L;
    }

    public static void clearAll() {
        VICTIM_KILL_TIME_MS.clear();
    }
}
