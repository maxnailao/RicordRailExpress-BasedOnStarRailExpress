package org.agmas.noellesroles.client.screen;

import java.lang.reflect.Method;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

/**
 * 软反射桥接 {@code TACZ-ForRicordRailExpress} 的骨骼武器皮肤枪声开关（{@code com.tacz.guns.rreskin.RreSkinRegistry}）。
 * 零编译期强依赖：当未安装 TaCZ 皮肤扩展时返回 {@code null}，不显示多余按钮。
 */
public final class TaczGunSoundBridge {

    private static boolean resolved;
    private static Method isEnabledMethod;
    private static Method toggleMethod;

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
        } catch (Throwable ignored) {
        }
    }

    public static boolean isAvailable() {
        resolve();
        return isEnabledMethod != null && toggleMethod != null;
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

    public static Component label(boolean enabled) {
        return Component.literal(enabled ? "枪声：开" : "枪声：关")
                .withStyle(enabled ? ChatFormatting.GREEN : ChatFormatting.GRAY);
    }

    public static Component plainLabel(boolean enabled) {
        return Component.literal(enabled ? "枪声：开" : "枪声：关");
    }

    public static Tooltip tooltip(boolean enabled) {
        return Tooltip.create(Component.literal(enabled
                ? "当前已开启 TaCZ 武器皮肤专属枪声与换弹机械音效（点击关闭）"
                : "当前已关闭 TaCZ 武器皮肤专属音效，将使用原版枪声（点击开启）"));
    }

    @Nullable
    public static VintageTrainTicketTheme.TicketButton createTicketButton(int x, int y, int w, int h) {
        if (!isAvailable()) {
            return null;
        }
        boolean enabled = isGunSoundEnabled();
        VintageTrainTicketTheme.TicketButton btn = new VintageTrainTicketTheme.TicketButton(
                x, y, w, h,
                plainLabel(enabled),
                b -> {
                    boolean now = toggleGunSound();
                    b.setMessage(plainLabel(now));
                    if (b instanceof VintageTrainTicketTheme.TicketButton tb) {
                        tb.setStyle(now
                                ? VintageTrainTicketTheme.ButtonStyle.PRIMARY
                                : VintageTrainTicketTheme.ButtonStyle.BRASS);
                    }
                    b.setTooltip(tooltip(now));
                },
                enabled ? VintageTrainTicketTheme.ButtonStyle.PRIMARY : VintageTrainTicketTheme.ButtonStyle.BRASS);
        btn.setTooltip(tooltip(enabled));
        return btn;
    }

    @Nullable
    public static Button createVanillaButton(int x, int y, int w, int h) {
        if (!isAvailable()) {
            return null;
        }
        boolean enabled = isGunSoundEnabled();
        Button btn = Button.builder(label(enabled), b -> {
            boolean now = toggleGunSound();
            b.setMessage(label(now));
            b.setTooltip(tooltip(now));
        }).pos(x, y).size(w, h).build();
        btn.setTooltip(tooltip(enabled));
        return btn;
    }
}
