package pro.fazeclan.river.stupid_express.role.arsonist;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.AllowGameEnd;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.GameUtils.WinStatus;
import pro.fazeclan.river.stupid_express.StupidExpress;

public class ArsonistWinChecker {
    public static void registerEvent() {
        AllowGameEnd.EVENT.register((serverWorld, winStatus, isLooseEndsMode) -> {
            if (isLooseEndsMode)
                return WinStatus.NOT_MODIFY;
            var game = SREGameWorldComponent.KEY.get(serverWorld);
            if (!game.isRunning()) return WinStatus.NOT_MODIFY;
            for (var player : serverWorld.getPlayers(GameUtils::isPlayerAliveAndSurvival)) {
                var data = ArsonistRoleData.of(player);
                if (data == null || data.settlementUnlocked) continue;
                if (data.win()) return WinStatus.CUSTOM;
                if (winStatus != WinStatus.TIME && (data.introTicks > 0
                        || (data.arsonMoment || StupidExpress.CONFIG.rolesSection.arsonistSection.arsonistKeepsGameGoing)
                        && (winStatus == WinStatus.KILLERS || winStatus == WinStatus.PASSENGERS))) {
                    return WinStatus.NONE;
                }
            }
            return WinStatus.NOT_MODIFY;
        });
    }
}
