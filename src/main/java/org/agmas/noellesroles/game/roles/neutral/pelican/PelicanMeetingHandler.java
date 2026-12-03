/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package org.agmas.noellesroles.game.roles.neutral.pelican;

import io.wifi.starrailexpress.event.MeetingParticipantEvent;
import io.wifi.starrailexpress.event.MeetingStartEvent;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.UUID;

/**
 * 普通鹈鹕在摇铃会议开始时无尸体处置腹中玩家，黑骑士在会议中保留胃袋。
 */
public final class PelicanMeetingHandler {
    private static boolean registered;

    public static void register() {
        if (registered)
            return;
        registered = true;
        MeetingParticipantEvent.ALLOW_PARTICIPANT.register(player -> {
            UUID ownerId = PelicanManager.getPelicanForStashed(player.getUUID());
            ServerPlayer owner = ownerId == null ? null
                    : player.serverLevel().getServer().getPlayerList().getPlayer(ownerId);
            return owner == null || !PelicanManager.isBlackKnight(owner);
        });
        MeetingStartEvent.EVENT.register((serverLevel, reporter) -> {
            for (UUID pelicanId : List.copyOf(PelicanManager.getStashedByPelican().keySet())) {
                ServerPlayer pelican = serverLevel.getServer().getPlayerList().getPlayer(pelicanId);
                if (pelican == null || pelican.serverLevel() != serverLevel || PelicanManager.isBlackKnight(pelican))
                    continue;
                Deque<UUID> belly = PelicanManager.getStashedByPelican().get(pelicanId);
                if (belly == null)
                    continue;
                for (UUID targetId : new ArrayList<>(belly)) {
                    ServerPlayer target = serverLevel.getServer().getPlayerList().getPlayer(targetId);
                    if (target != null) {
                        // 标记为鹈鹕吞噬死亡，Kill 但不留尸体
                        GameUtils.forceKillPlayer(target, false, pelican,
                                GameConstants.DeathReasons.PELICAN_EATEN);
                        if (PelicanManager.isStashed(target)) PelicanManager.onStashedPlayerDeath(target);
                    } else {
                        PelicanManager.markStashedDead(targetId);
                        belly.remove(targetId);
                    }
                }
            }
        });
    }
}
