package org.agmas.noellesroles.game.transition;

import org.jetbrains.annotations.Nullable;

public enum RoleTransitionTier {
    NORMAL("normal"),
    GRAND("grand");

    private final String id;

    RoleTransitionTier(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    @Nullable
    public static RoleTransitionTier byId(String id) {
        for (var tier : values()) {
            if (tier.id.equals(id)) {
                return tier;
            }
        }
        return null;
    }
}
