package org.agmas.noellesroles.client.transition;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.client.ui.SRETheme;
import org.agmas.noellesroles.game.transition.RoleTransitionTheme;

record RoleTransitionPalette(int accent, int trim, int top, int bottom, int light) {
    static RoleTransitionPalette of(RoleTransitionTheme theme, SRERole role, int accentOverride) {
        var palette = switch (theme) {
            case AWAKENING -> new RoleTransitionPalette(0xF5D27A, 0x9D6934, 0x1F1A14, 0x140E0A, 0xFFF7E2);
            case CORRUPTION -> new RoleTransitionPalette(0xD93848, 0x7A1F2D, 0x1E0F15, 0x11080D, 0xFFF3E7);
            case DISGUISE -> new RoleTransitionPalette(0xA86BFF, 0x6845A8, 0x161224, 0x100C1B, 0x8EE8FF);
            case FATE -> new RoleTransitionPalette(0xE8A838, 0x80643A, 0x1B1712, 0x100E0B, 0x5CD6B8);
            case FACTION -> faction(role);
        };
        return accentOverride == 0 ? palette :
                new RoleTransitionPalette(accentOverride, palette.trim(), palette.top(), palette.bottom(), palette.light());
    }

    private static RoleTransitionPalette faction(SRERole role) {
        int accent = role.getColor() & 0xFFFFFF;
        if (Math.max(accent >>> 16, Math.max((accent >>> 8) & 255, accent & 255)) < 105) {
            accent = role.isVigilanteTeam() ? 0x52C8E8 : role.isNeutrals() ? 0xE8C44C
                    : role.isKillerTeam() ? 0xE04C58 : 0x55D97A;
        }
        return new RoleTransitionPalette(accent, SRETheme.blendColors(0x221C22, accent, 0.48F),
                SRETheme.blendColors(0x101014, accent, 0.13F), SRETheme.blendColors(0x08080D, accent, 0.06F),
                SRETheme.blendColors(accent, 0xFFF8ED, 0.69F));
    }
}
