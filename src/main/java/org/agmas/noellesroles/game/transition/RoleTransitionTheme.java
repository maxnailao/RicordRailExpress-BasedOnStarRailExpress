package org.agmas.noellesroles.game.transition;

import org.jetbrains.annotations.Nullable;

public enum RoleTransitionTheme {
    AWAKENING("awakening"),
    CORRUPTION("corruption"),
    DISGUISE("disguise"),
    FATE("fate"),
    FACTION("faction");

    private final String id;

    RoleTransitionTheme(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    @Nullable
    public static RoleTransitionTheme byId(String id) {
        for (var theme : values()) {
            if (theme.id.equals(id)) {
                return theme;
            }
        }
        return null;
    }
}
