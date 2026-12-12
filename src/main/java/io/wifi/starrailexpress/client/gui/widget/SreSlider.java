package io.wifi.starrailexpress.client.gui.widget;

import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import io.wifi.starrailexpress.client.ui.UiText;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.function.Consumer;
import java.util.function.Function;

/**
 * SRE 的<b>黄铜滑杆</b>：左侧标签、右侧当前值、下方一根细轨道 + 圆形滑块，
 * 与 HUD 主题（深灰底 / 暗铜描边 / 明黄铜强调）一致，不再复用原版的灰度滑杆贴图。
 *
 * <p>
 * 只负责「0..1 的归一化值 ↔ 真实值」与交互；真实值写回哪里由 {@code onChange} 决定，
 * 所以同一个控件既能调贴纸大小，也能调旋转角度。
 *
 * <p>
 * 用 {@link #setValueSilently(double)} 从外部同步数值（例如切换选中的贴纸）时，
 * <b>不会</b>触发 {@code onChange}，避免「读数据 → 写回数据」的回环。
 */
@Environment(EnvType.CLIENT)
public class SreSlider extends AbstractSliderButton {

    private final Component label;
    private final float min;
    private final float max;
    private final Function<Float, String> formatter;
    private final Consumer<Float> onChange;

    public SreSlider(int x, int y, int width, int height, float min, float max, float initial,
            Component label, Function<Float, String> formatter, Consumer<Float> onChange) {
        super(x, y, width, height, Component.empty(), normalize(initial, min, max));
        this.min = min;
        this.max = max;
        this.label = label == null ? Component.empty() : label;
        this.formatter = formatter == null ? value -> String.format("%.2f", value) : formatter;
        this.onChange = onChange;
        updateMessage();
    }

    private static double normalize(float value, float min, float max) {
        if (max <= min) {
            return 0.0D;
        }
        return Mth.clamp((value - min) / (max - min), 0.0D, 1.0D);
    }

    /** 当前真实值。 */
    public float realValue() {
        return min + (max - min) * (float) this.value;
    }

    /** 外部同步数值：只改值，不触发回调。 */
    public void setValueSilently(float realValue) {
        this.value = normalize(realValue, min, max);
        this.updateMessage();
    }

    /** 外部同步可用状态（例如没有选中贴纸时禁用）。禁用后仍然画出来，只是变成灰色。 */
    public void setEnabledState(boolean enabled) {
        this.active = enabled;
    }

    @Override
    protected void updateMessage() {
        // 文案在 renderWidget 里按主题绘制，这里不用原版的 message
        this.setMessage(Component.empty());
    }

    @Override
    protected void applyValue() {
        if (onChange != null) {
            onChange.accept(realValue());
        }
    }

    @Override
    public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (!this.visible) {
            return;
        }
        int x = getX();
        int y = getY();
        int width = getWidth();
        int height = getHeight();
        boolean hover = this.active && isHovered();
        var font = Minecraft.getInstance().font;

        int textColor = this.active ? SRETheme.MUTED : SRETheme.CARD_BORDER;
        UiText.drawPlain(graphics, font, this.label, x, y, textColor);
        String valueText = this.formatter.apply(realValue());
        UiText.drawPlain(graphics, font, Component.literal(valueText), x + width - font.width(valueText), y,
                this.active ? (hover ? SRETheme.BRASS_BRIGHT : SRETheme.BRASS) : SRETheme.CARD_BORDER);

        int trackY = y + height - 7;
        int trackH = 4;
        UiSurface.roundRect(graphics, x, trackY, x + width, trackY + trackH, 2, SRETheme.SURFACE_BOTTOM_ALT);
        UiSurface.roundBorder(graphics, x, trackY, x + width, trackY + trackH, 2, 1, SRETheme.BORDER);
        int filled = x + Math.round((width - 1) * (float) this.value);
        if (filled > x) {
            UiSurface.roundRect(graphics, x, trackY, filled, trackY + trackH, 2,
                    this.active ? SRETheme.GOLD_DIM : SRETheme.CARD_BORDER);
        }
        int knobColor = this.active ? (hover ? SRETheme.BRASS_BRIGHT : SRETheme.BRASS) : SRETheme.MUTED;
        UiSurface.circleBox(graphics, filled - 4, trackY + trackH / 2 - 4, 8, knobColor);
    }
}
