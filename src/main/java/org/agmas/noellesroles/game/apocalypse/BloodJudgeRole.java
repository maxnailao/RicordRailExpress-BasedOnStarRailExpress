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
        if (!ApocalypseManager.alive(player)) return WinStatus.NOT_MODIFY;
        var level = player.serverLevel();
        var round = ApocalypseManager.currentRound(level);
        boolean quotaMet = round != null && round.progress(player).dual.judgeKills >= ApocalypseManager.judgementWinQuota(round);
        boolean fullWipe = true;
        for (var other : level.players()) {
            if (other == player || !ApocalypseManager.alive(other)) continue;
            var role = RoleUtils.getPlayerRole(other);
            if (role != ModRoles.ZHUIMU && role != ModRoles.PIGE) {
                fullWipe = false;
                break;
            }
        }
        if (quotaMet || fullWipe) {
            if (round != null) {
                round.judgeDirectVictory = true;
                round.winningJudge = player.getUUID();
            }
            RoleUtils.customWinnerWin(level, identifier().getPath(), color());
            return WinStatus.CUSTOM;
        }
        if (status == WinStatus.TIME) {
            if (ApocalypseChronicleSavedData.get(level).seventhSealReady()
                    && !SeventhSealManager.isActiveOrResolved(level)
                    && SeventhSealManager.loosenFromJudgeDefeat(level, "timeout")) return WinStatus.NONE;
            return WinStatus.NOT_MODIFY;
        }
        return status == WinStatus.KILLERS || status == WinStatus.PASSENGERS
                ? WinStatus.NONE : WinStatus.NOT_MODIFY;
    }
}
