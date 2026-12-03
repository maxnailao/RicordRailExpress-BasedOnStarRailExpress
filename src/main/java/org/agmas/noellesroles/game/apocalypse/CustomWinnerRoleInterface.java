package org.agmas.noellesroles.game.apocalypse;

import io.wifi.starrailexpress.game.GameUtils.WinStatus;
import net.minecraft.server.level.ServerPlayer;

public interface CustomWinnerRoleInterface {
    WinStatus checkWin(ServerPlayer player, WinStatus status);
}
