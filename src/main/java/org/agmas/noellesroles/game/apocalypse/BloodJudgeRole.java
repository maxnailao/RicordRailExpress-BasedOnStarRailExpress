package org.agmas.noellesroles.game.apocalypse;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils.WinStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.roles.neutral.pelican.PelicanManager;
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

    public static boolean isValidTarget(ServerLevel level, ServerPlayer judge, ServerPlayer other) {
        if (other == null || other == judge || !other.isAlive()) return false;
        var roles = SREGameWorldComponent.KEY.get(level).getRoles();
        if (!roles.containsKey(other.getUUID())) return false;
        if (!ApocalypseManager.alive(other) && !PelicanManager.isStashedAlive(other)) return false;
        var role = RoleUtils.getPlayerRole(other);
        return role != ModRoles.ZHUIMU && role != ModRoles.PIGE;
    }

    public static int countRemainingTargets(ServerLevel level, ServerPlayer judge) {
        int remaining = 0;
        for (var other : level.players()) {
            try {
                if (isValidTarget(level, judge, other)) remaining++;
            } catch (RuntimeException | LinkageError error) {
                Noellesroles.LOGGER.warn("Cannot check judgement target {}", other.getUUID(), error);
            }
        }
        return remaining;
    }

    @Override
    public WinStatus checkWin(ServerPlayer player, WinStatus status) {
        if (!player.isAlive() || !ApocalypseManager.alive(player)) return WinStatus.NOT_MODIFY;
        var level = player.serverLevel();
        if (org.agmas.noellesroles.game.moment.MomentManager.isDesperadoActive(level)) return WinStatus.NOT_MODIFY;
        if (SeventhSealManager.isBuffering(level) || SeventhSealManager.frozen(level)) return WinStatus.NONE;
        if (countRemainingTargets(level, player) == 0) {
            var round = ApocalypseManager.currentRound(level);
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
