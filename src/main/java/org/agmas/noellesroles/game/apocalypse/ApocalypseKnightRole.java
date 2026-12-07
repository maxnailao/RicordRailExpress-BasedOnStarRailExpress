package org.agmas.noellesroles.game.apocalypse;

import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.SRERole;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.Noellesroles;

abstract class ApocalypseKnightRole extends NormalRole {
    ApocalypseKnightRole(String id, int color, boolean innocent, boolean killer, MoodType mood, int sprint) {
        super(Noellesroles.id(id), color, innocent, killer, mood, sprint, !innocent);
        setDefaultMax(0);
        setCanSetSpawnInfoInConfig(false);
        setCanBeRandomedByOtherRoles(false);
        setSelfSelectable(false);
        setCanUseInstinct(true);
        setCanPickUpRevolver(false);
    }

    void awaken(ServerPlayer player) {
    }

    static boolean isKnight(SRERole role) {
        return role instanceof ApocalypseKnightRole;
    }
}
