/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package io.wifi.starrailexpress.client.ui;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.util.Mth;

/**
 * <b>全项目统一的「月夜列车 · Art-Deco 曜石黄铜」界面色板与动效真源</b>。
 *
 * <p>与主标题屏同源色阶，保留所有既有公开常量名兼容全项目调用。</p>
 */
@Environment(EnvType.CLIENT)
public final class SRETheme {

    private SRETheme() {
    }

    // ==================== 曜石表面 / 玻璃底板 ====================

    public static final int OBSIDIAN = 0xFF111014;
    public static final int OBSIDIAN_DEEP = 0xFF08090F;
    public static final int SURFACE_TOP = 0xE614121A;
    public static final int SURFACE_TOP_SOFT = 0xC214121A;
    public static final int SURFACE_BOTTOM = 0xEE1B1722;
    public static final int SURFACE_BOTTOM_ALT = 0xE216131C;
    public static final int CARD_BG = 0xE41B1722;
    public static final int CARD_BG_TOP = 0xEC241E28;
    public static final int CARD_BG_BOTTOM = 0xF0131018;
    public static final int CARD_BG_HOVER = 0xF2362622;
    public static final int CARD_BG_HOVER_BOTTOM = 0xF4181319;
    public static final int SCREEN_TOP = 0xF0100F16;
    public static final int SCREEN_BOTTOM = 0xF607080E;

    // ==================== 基础色 ====================

    public static final int BLACK = 0xFF000000;
    public static final int TRANSPARENT = 0x00000000;
    public static final int RGB = 0x00FFFFFF;

    // ==================== 暗铜 / 黄铜 / 鎏金金属层 ====================

    public static final int BORDER = 0xFF5A452E;
    public static final int COPPER = BORDER;
    public static final int DECOR_LINE = 0x55F3CF83;
    public static final int CARD_BORDER = 0xFF3C2E21;
    public static final int COPPER_DIM = CARD_BORDER;
    public static final int ROW_SEPARATOR = 0x2AD9A441;
    public static final int ROW_HOVER = 0x2AD9A441;

    // ==================== 强调 / 文字（象牙白 × 鎏金） ====================

    public static final int GOLD = 0xFFD9A441;
    public static final int BRASS = GOLD;
    public static final int BRASS_BRIGHT = 0xFFF3CF83;
    public static final int GILT = BRASS_BRIGHT;
    public static final int GOLD_DIM = 0xFF9F7E4A;
    public static final int BRONZE = 0xFF453D35;
    public static final int IVORY = 0xFFEFE6D5;
    public static final int TEXT = IVORY;
    public static final int TITLE = GILT;
    public static final int MUTED = 0xFFAA9474;
    public static final int HINT = MUTED;
    public static final int BODY = 0xFFE4DAC8;
    public static final int PAPER = IVORY;
    public static final int INK = OBSIDIAN_DEEP;
    public static final int TEXT_SHADOW = INK;

    // ==================== 火漆蜡封与信号红 ====================

    public static final int WAX = 0xFF961F2A;
    public static final int SIGNAL = 0xFFD43A43;
    public static final int EMBER = 0xFFEF5E62;

    // ==================== 选中态 ====================

    public static final int SELECTED_TOP = blendColors(0xEE261F28, GOLD, 0.24F);
    public static final int SELECTED_BOTTOM = blendColors(0xF215121A, GOLD_DIM, 0.16F);

    // ==================== 胶囊开关 ====================

    public static final int SWITCH_TRACK_ON = GOLD;
    public static final int SWITCH_TRACK_ON_HOVER = GILT;
    public static final int SWITCH_TRACK_OFF = BRONZE;
    public static final int SWITCH_TRACK_OFF_HOVER = 0xFF5C5245;
    public static final int SWITCH_TRACK_EDGE = 0xFF28221D;
    public static final int SWITCH_TRACK_ON_EDGE = 0xFF8C6923;
    public static final int SWITCH_TRACK_OFF_EDGE = 0xFF332D27;
    public static final int SWITCH_KNOB = IVORY;
    public static final int SWITCH_KNOB_HIGHLIGHT = 0xFFFFFFFF;
    public static final int SWITCH_KNOB_EDGE = OBSIDIAN_DEEP;

    // ==================== 语义状态色 ====================

    public static final int BLUE = 0xFF5EB7D8;
    public static final int GREEN = 0xFF72C17B;
    public static final int RED = 0xFFE06B65;
    public static final int AMBER = 0xFFE0AD5B;

    // ==================== 滚动条 ====================

    public static final int SCROLL_TRACK = 0x660B0910;
    public static final int SCROLL_TRACK_INNER = 0x265A452E;
    public static final int SCROLL_THUMB = 0xFF856738;
    public static final int SCROLL_THUMB_LIGHT = GOLD;
    public static final int SCROLL_THUMB_HOVER = GOLD;
    public static final int SCROLL_THUMB_HOVER_LIGHT = GILT;

    // ==================== 混色与缓动工具 ====================

    public static int blendColors(int c1, int c2, float t) {
        float k = Mth.clamp(t, 0.0F, 1.0F);
        int a1 = c1 >>> 24, r1 = (c1 >> 16) & 0xFF, g1 = (c1 >> 8) & 0xFF, b1 = c1 & 0xFF;
        int a2 = c2 >>> 24, r2 = (c2 >> 16) & 0xFF, g2 = (c2 >> 8) & 0xFF, b2 = c2 & 0xFF;
        return ((int) (a1 + (a2 - a1) * k) << 24)
                | ((int) (r1 + (r2 - r1) * k) << 16)
                | ((int) (g1 + (g2 - g1) * k) << 8)
                | (int) (b1 + (b2 - b1) * k);
    }

    public static int withAlpha(int argb, int alpha) {
        return ((Mth.clamp(alpha, 0, 255)) << 24) | (argb & RGB);
    }

    public static int withAlpha(int argb, float alpha) {
        return withAlpha(argb, Math.round(Mth.clamp(alpha, 0.0F, 1.0F) * 255.0F));
    }

    public static int scaleAlpha(int argb, float factor) {
        int baseAlpha = (argb >>> 24) & 0xFF;
        return withAlpha(argb, Math.round(baseAlpha * Mth.clamp(factor, 0.0F, 1.0F)));
    }

    public static float easeOutCubic(float t) {
        float x = 1.0F - Mth.clamp(t, 0.0F, 1.0F);
        return 1.0F - x * x * x;
    }

    public static float easeOutQuart(float t) {
        float x = 1.0F - Mth.clamp(t, 0.0F, 1.0F);
        float x2 = x * x;
        return 1.0F - x2 * x2;
    }

    public static float easeInOutCubic(float t) {
        float x = Mth.clamp(t, 0.0F, 1.0F);
        return x < 0.5F ? 4.0F * x * x * x : 1.0F - (float) Math.pow(-2.0F * x + 2.0F, 3.0F) * 0.5F;
    }

    public static float easeOutBack(float t) {
        float x = Mth.clamp(t, 0.0F, 1.0F) - 1.0F;
        float c1 = 1.70158F;
        float c3 = c1 + 1.0F;
        return 1.0F + c3 * x * x * x + c1 * x * x;
    }

    public static float smoothStep(float t) {
        float x = Mth.clamp(t, 0.0F, 1.0F);
        return x * x * (3.0F - 2.0F * x);
    }

    public static float approach(float current, float target, float dtSeconds, float speed) {
        if (Math.abs(target - current) < 0.0005F) {
            return target;
        }
        float factor = 1.0F - (float) Math.exp(-Math.max(0.0F, dtSeconds) * speed);
        return Mth.lerp(factor, current, target);
    }
}
