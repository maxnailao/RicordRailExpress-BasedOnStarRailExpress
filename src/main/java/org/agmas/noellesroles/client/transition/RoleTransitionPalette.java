package org.agmas.noellesroles.client.transition;

import org.agmas.noellesroles.game.transition.RoleTransitionTheme;

record RoleTransitionPalette(int accent, int trim, int top, int bottom, int light) {
    static RoleTransitionPalette of(RoleTransitionTheme theme, int accentOverride) {
        var palette = switch (theme) {
            case AWAKENING -> new RoleTransitionPalette(0xE2AB56, 0x855024, 0x21180E, 0x120D09, 0xFFF5DC);
            case CORRUPTION -> new RoleTransitionPalette(0xD93848, 0x7A1F2D, 0x1E0F15, 0x11080D, 0xFFF3E7);
            case DISGUISE -> new RoleTransitionPalette(0x76BCB9, 0x2C6368, 0x101C20, 0x091215, 0xE7FFFA);
            case FATE -> new RoleTransitionPalette(0xBF89DA, 0x674080, 0x1D1326, 0x120B18, 0xF7EAFF);
            case FACTION -> new RoleTransitionPalette(0x76A7DE, 0x335582, 0x111B2B, 0x0B111D, 0xE9F5FF);
        };
        return accentOverride == 0 ? palette :
                new RoleTransitionPalette(accentOverride, palette.trim(), palette.top(), palette.bottom(), palette.light());
    }
}
