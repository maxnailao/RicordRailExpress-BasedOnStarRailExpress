package org.agmas.noellesroles.client.screen;

import java.lang.reflect.Method;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

/**
 * 软反射桥接 {@code TACZ-ForRicordRailExpress} 的骨骼武器皮肤枪声开关（{@code com.tacz.guns.rreskin.RreSkinRegistry}）。
 * 零编译期强依赖：仅在安装 TaCZ 皮肤扩展、且当前预览/选中的皮肤属于 TaCZ 枪皮时显示切换按钮。
 */
public final class TaczGunSoundBridge {

    private static boolean resolved;
    private static Method isEnabledMethod;
    private static Method toggleMethod;
    private static Method getModeMethod;
    private static Method cycleModeMethod;
    private static Method isTaczGunSkin2Method;
    private static Method isTaczGunSkin1Method;

    private TaczGunSoundBridge() {
    }

    private static void resolve() {
        if (resolved) {
            return;
        }
        resolved = true;
        try {
            Class<?> cls = Class.forName("com.tacz.guns.rreskin.RreSkinRegistry");
            isEnabledMethod = cls.getMethod("isGunSoundEnabled");
            toggleMethod = cls.getMethod("toggleGunSound");
            try {
                getModeMethod = cls.getMethod("getGunSoundMode");
                cycleModeMethod = cls.getMethod("cycleGunSoundMode");
            } catch (Throwable ignored) {
            }
            try {
                isTaczGunSkin2Method = cls.getMethod("isTaczGunSkin", String.class, String.class);
                isTaczGunSkin1Method = cls.getMethod("isTaczGunSkin", String.class);
            } catch (Throwable ignored) {
            }
        } catch (Throwable ignored) {
        }
    }

    public static boolean isAvailable() {
        resolve();
        return isEnabledMethod != null && toggleMethod != null;
    }

    public static boolean isTaczGunSkin(@Nullable String itemType, @Nullable String skinName) {
        if (!isAvailable() || skinName == null || skinName.isBlank()) {
            return false;
        }
        if (isTaczGunSkin2Method != null) {
            try {
                return Boolean.TRUE.equals(isTaczGunSkin2Method.invoke(null, itemType, skinName));
            } catch (Throwable ignored) {
            }
        }
        return ("revolver".equalsIgnoreCase(itemType) || "gun".equalsIgnoreCase(itemType))
                && ("revolver_rsh12".equalsIgnoreCase(skinName)
                        || "revolver_desert_eagle".equalsIgnoreCase(skinName));
    }

    public static boolean isTaczGunSkin(@Nullable String fullSkinId) {
        if (!isAvailable() || fullSkinId == null || fullSkinId.isBlank()) {
            return false;
        }
        if (isTaczGunSkin1Method != null) {
            try {
                return Boolean.TRUE.equals(isTaczGunSkin1Method.invoke(null, fullSkinId));
            } catch (Throwable ignored) {
            }
        }
        int slash = fullSkinId.indexOf('/');
        if (slash >= 0) {
            return isTaczGunSkin(fullSkinId.substring(0, slash), fullSkinId.substring(slash + 1));
        }
        return isTaczGunSkin("revolver", fullSkinId);
    }

    public static boolean isGunSoundEnabled() {
        resolve();
        if (isEnabledMethod == null) {
            return true;
        }
        try {
            return Boolean.TRUE.equals(isEnabledMethod.invoke(null));
        } catch (Throwable ignored) {
            return true;
        }
    }

    public static boolean toggleGunSound() {
        resolve();
        if (toggleMethod == null) {
            return true;
        }
        try {
            return Boolean.TRUE.equals(toggleMethod.invoke(null));
        } catch (Throwable ignored) {
            return true;
        }
    }

    public static int getGunSoundMode() {
        resolve();
        if (getModeMethod != null) {
            try {
                Object res = getModeMethod.invoke(null);
                if (res instanceof Integer i) {
                    return Math.floorMod(i, 3);
                }
            } catch (Throwable ignored) {
            }
        }
        return isGunSoundEnabled() ? 1 : 0;
    }

    public static int cycleGunSoundMode() {
        resolve();
        if (cycleModeMethod != null) {
            try {
                Object res = cycleModeMethod.invoke(null);
                if (res instanceof Integer i) {
                    return Math.floorMod(i, 3);
                }
            } catch (Throwable ignored) {
            }
        }
        return toggleGunSound() ? 1 : 0;
    }

    public static Component compactLabel(int mode) {
        return switch (Math.floorMod(mode, 3)) {
            case 1 -> Component.literal("枪声:特殊");
            case 2 -> Component.literal("枪声:原型");
            default -> Component.literal("枪声:无");
        };
    }

    public static Component compactLabel(boolean enabled) {
        return compactLabel(enabled ? 1 : 0);
    }

    public static Tooltip tooltip(int mode) {
        return switch (Math.floorMod(mode, 3)) {
            case 1 -> Tooltip.create(Component.literal("当前：特殊枪声（点击切换：无 → 特殊枪声 → 原型枪声）"));
            case 2 -> Tooltip.create(Component.literal("当前：原型枪声（点击切换：无 → 特殊枪声 → 原型枪声）"));
            default -> Tooltip.create(Component.literal("当前：无专属枪声，使用原版音效（点击切换：无 → 特殊枪声 → 原型枪声）"));
        };
    }

    public static Tooltip tooltip(boolean enabled) {
        return tooltip(enabled ? 1 : 0);
    }

    public static void syncTicketButton(@Nullable VintageTrainTicketTheme.TicketButton btn) {
        if (btn == null) {
            return;
        }
        int mode = getGunSoundMode();
        btn.setMessage(compactLabel(mode));
        btn.setStyle(mode == 0
                ? VintageTrainTicketTheme.ButtonStyle.BRASS
                : VintageTrainTicketTheme.ButtonStyle.PRIMARY);
        btn.setTooltip(tooltip(mode));
    }

    @Nullable
    public static VintageTrainTicketTheme.TicketButton createTicketButton(int x, int y, int w, int h) {
        if (!isAvailable()) {
            return null;
        }
        int mode = getGunSoundMode();
        VintageTrainTicketTheme.TicketButton btn = new VintageTrainTicketTheme.TicketButton(
                x, y, w, h,
                compactLabel(mode),
                b -> {
                    cycleGunSoundMode();
                    if (b instanceof VintageTrainTicketTheme.TicketButton tb) {
                        syncTicketButton(tb);
                    }
                },
                mode == 0 ? VintageTrainTicketTheme.ButtonStyle.BRASS : VintageTrainTicketTheme.ButtonStyle.PRIMARY);
        btn.setTooltip(tooltip(mode));
        return btn;
    }
}
