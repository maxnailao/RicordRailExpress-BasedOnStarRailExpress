package org.agmas.noellesroles.game.transition;

import io.wifi.starrailexpress.api.SRERole;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.Nullable;

public final class RoleTransitionRules {
    private RoleTransitionRules() {
    }

    @Nullable
    public static RoleTransitionPayload resolve(ServerPlayer player, SRERole oldRole, SRERole newRole,
            boolean noEventCall) {
        if (ModRoles.PRE_WITCH_ID.equals(oldRole.identifier()) && ModRoles.MAJO_ID.equals(newRole.identifier())) {
            return createPreWitchPreview(false);
        }
        return null;
    }

    public static RoleTransitionPayload createPreWitchPreview(boolean quick) {
        return new RoleTransitionPayload(ModRoles.PRE_WITCH_ID, ModRoles.MAJO_ID, ModRoles.PRE_WITCH_ID,
                RoleTransitionTheme.CORRUPTION.id(), RoleTransitionTier.GRAND.id(), quick, 0, false);
    }
}
