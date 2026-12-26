package org.agmas.noellesroles.game.apocalypse;

import io.wifi.starrailexpress.game.GameUtils.WinStatus;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;

public final class BloodJudgeRole extends ApocalypseKnightRole implements CustomWinnerRoleInterface {
    public BloodJudgeRole() {
        super("sixth_seal_judgement", 0xC81E32, false, false, MoodType.FAKE, Integer.MAX_VALUE);
        setNeutrals(true);
        setCanUseInstinct(false);
        setCanSeeCoin(true);
        setCanSeeTime(true);
    }

    @Override
    public WinStatus checkWin(ServerPlayer player, WinStatus status) {
        if (status == WinStatus.TIME || !ApocalypseManager.alive(player)) return WinStatus.NOT_MODIFY;
        for (var other : player.serverLevel().players()) {
            if (other == player || !ApocalypseManager.alive(other)) continue;
            var role = RoleUtils.getPlayerRole(other);
            if (role != ModRoles.ZHUIMU && role != ModRoles.PIGE)
                return status == WinStatus.KILLERS || status == WinStatus.PASSENGERS
                        ? WinStatus.NONE : WinStatus.NOT_MODIFY;
        }
        if (SeventhSealManager.intercept(player.serverLevel(), WinStatus.CUSTOM)) return WinStatus.NONE;
        RoleUtils.customWinnerWin(player.serverLevel(), identifier().getPath(), color());
        return WinStatus.CUSTOM;
    }
}
