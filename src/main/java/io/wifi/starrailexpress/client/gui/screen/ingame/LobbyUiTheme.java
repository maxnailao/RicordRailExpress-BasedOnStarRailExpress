package io.wifi.starrailexpress.client.gui.screen.ingame;

import io.wifi.starrailexpress.client.ui.SRETheme;

/**
 * 大厅子页统一色板（已收口至全项目统一的「月夜列车 · 曜石黄铜」体系）。
 * 保持常量名兼容，所有子页自动告别旧深青黑与高饱和柠檬黄。
 */
public final class LobbyUiTheme {
    public static final int BACKGROUND = SRETheme.SCREEN_TOP;
    public static final int PANEL = SRETheme.SURFACE_TOP;
    public static final int PANEL_SOLID = SRETheme.OBSIDIAN;
    public static final int CARD = SRETheme.CARD_BG;
    public static final int CARD_HOVER = SRETheme.CARD_BG_HOVER;
    public static final int ACCENT = SRETheme.GOLD;
    public static final int ACCENT_BRIGHT = SRETheme.GILT;
    public static final int BORDER = SRETheme.BORDER;
    public static final int TEXT = SRETheme.IVORY;
    public static final int TEXT_DIM = SRETheme.MUTED;
    public static final int TEXT_FAINT = 0xFF7B6B54;

    private LobbyUiTheme() {
    }
}
