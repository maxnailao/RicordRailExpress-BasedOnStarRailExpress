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
                && "revolver_rsh12".equalsIgnoreCase(skinName);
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

    public static Component compactLabel(boolean enabled) {
        return Component.literal(enabled ? "枪声:开" : "枪声:关");
    }

    public static Tooltip tooltip(boolean enabled) {
        return Tooltip.create(Component.literal(enabled
                ? "当前已开启 TaCZ 枪皮专属枪声与换弹机械音效（点击关闭）"
                : "当前已关闭 TaCZ 枪皮专属音效，将使用原版枪声（点击开启）"));
    }

    public static void syncTicketButton(@Nullable VintageTrainTicketTheme.TicketButton btn) {
        if (btn == null) {
            return;
        }
        boolean enabled = isGunSoundEnabled();
        btn.setMessage(compactLabel(enabled));
        btn.setStyle(enabled
                ? VintageTrainTicketTheme.ButtonStyle.PRIMARY
                : VintageTrainTicketTheme.ButtonStyle.BRASS);
        btn.setTooltip(tooltip(enabled));
    }

    @Nullable
    public static VintageTrainTicketTheme.TicketButton createTicketButton(int x, int y, int w, int h) {
        if (!isAvailable()) {
            return null;
        }
        boolean enabled = isGunSoundEnabled();
        VintageTrainTicketTheme.TicketButton btn = new VintageTrainTicketTheme.TicketButton(
                x, y, w, h,
                compactLabel(enabled),
                b -> {
                    toggleGunSound();
                    if (b instanceof VintageTrainTicketTheme.TicketButton tb) {
                        syncTicketButton(tb);
                    }
                },
                enabled ? VintageTrainTicketTheme.ButtonStyle.PRIMARY : VintageTrainTicketTheme.ButtonStyle.BRASS);
        btn.setTooltip(tooltip(enabled));
        return btn;
    }
}
