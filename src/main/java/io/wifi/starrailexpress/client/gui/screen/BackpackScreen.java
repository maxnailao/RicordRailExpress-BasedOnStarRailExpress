package io.wifi.starrailexpress.client.gui.screen;

import io.wifi.starrailexpress.backpack.BackpackState;
import io.wifi.starrailexpress.client.data.ClientPlayerDataCache;
import io.wifi.starrailexpress.client.gui.HudMoodRenderer;
import io.wifi.starrailexpress.client.ui.RoleFlagRenderer;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import io.wifi.starrailexpress.progression.ProgressionState.FactionCardType;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/**
 * 场外背包 GUI：展示各阵营卡牌计数，点击非空卡可激活（沿用 {@code sre:pass activate} 路径）。
 * 视觉风格参考 {@link MapIntroduceScreen}：暖金色描边 + 深棕渐变面板 + 手绘列表行。
 * 数据来自 {@link ClientPlayerDataCache#backpack}（由服务端 BackpackManager 通过通用 part 同步）。
 */
public class BackpackScreen extends Screen {

    // ---- 配色（月夜列车 · 曜石黄铜体系）----
    private static final int TEXT = SRETheme.IVORY;
    private static final int MUTED = SRETheme.MUTED;
    private static final int GOLD = SRETheme.GILT;
    private static final int PANEL_TOP = SRETheme.SURFACE_TOP;
    private static final int PANEL_BOTTOM = SRETheme.SURFACE_BOTTOM;
    private static final int OUTLINE = SRETheme.BORDER;

    /** 渲染顺序与各阵营卡按钮的强调色（与通行证界面保持一致，紫色为杀手中立）。 */
    private static final FactionCardType[] DISPLAY_ORDER = {
            FactionCardType.KILLER, FactionCardType.CIVILIAN,
            FactionCardType.NEUTRAL, FactionCardType.NEUTRAL_FOR_KILLER };
    private static final int[] ACCENT = { 0xFFC75450, 0xFF5EB7D8, 0xFFE0AD5B, 0xFFB18AE6 };

    private static final int PAD = 8;
    private static final int HEADER_H = 34;
    private static final int ROW_H = 38;
    private static final int ROW_GAP = 5;
    private static final int FOOTER_H = 22;

    private final LocalPlayer player;
    private BackpackState backpack;
    private Screen parent;

    private int panelX, panelY, panelW, panelH;
    private int rowX, rowW;

    public BackpackScreen(Screen parent) {
        super(Component.translatable("sre.backpack.title"));
        this.player = Minecraft.getInstance().player;
        this.backpack = ClientPlayerDataCache.backpack(player.getUUID());
        this.parent = parent;
    }

    @Override
    protected void init() {
        super.init();
        this.backpack = ClientPlayerDataCache.backpack(player.getUUID());
        computeLayout();
    }

    private void computeLayout() {
        panelW = Mth.clamp((int) (width * 0.55F), 260, 360);
        panelH = PAD * 2 + HEADER_H + DISPLAY_ORDER.length * (ROW_H + ROW_GAP) - ROW_GAP + FOOTER_H;
        panelX = (width - panelW) / 2;
        panelY = (height - panelH) / 2;
        rowX = panelX + PAD;
        rowW = panelW - PAD * 2;
    }

    private int rowY(int index) {
        return panelY + PAD + HEADER_H + index * (ROW_H + ROW_GAP);
    }

    private int count(FactionCardType type) {
        return backpack.cards.getOrDefault(type, 0);
    }

    // =========================================================================
    // 渲染
    // =========================================================================

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        
        computeLayout();

        drawPanelBg(g, panelX, panelY, panelW, panelH);

        // ---- 标题与黄铜分割轨 ----
        g.drawCenteredString(font, title, panelX + panelW / 2, panelY + PAD + 4, SRETheme.TITLE);
        int total = 0;
        for (FactionCardType type : DISPLAY_ORDER) {
            total += count(type);
        }
        Component subtitle = Component.translatable("sre.backpack.subtitle", total);
        g.drawCenteredString(font, subtitle, panelX + panelW / 2, panelY + PAD + 18, MUTED);
        UiSurface.brassRailDivider(g, panelX + PAD + 4, panelY + PAD + HEADER_H - 4, panelW - (PAD + 4) * 2, SRETheme.GOLD, 0.85F);

        // ---- 卡牌行 ----
        for (int i = 0; i < DISPLAY_ORDER.length; i++) {
            renderCardRow(g, i, mouseX, mouseY);
        }

        // ---- 底部提示 ----
        g.drawCenteredString(font, Component.translatable("sre.backpack.hint").withStyle(ChatFormatting.GRAY),
                panelX + panelW / 2, panelY + panelH - FOOTER_H + 6, MUTED);

    }

    private void renderCardRow(GuiGraphics g, int index, int mouseX, int mouseY) {
        FactionCardType type = DISPLAY_ORDER[index];
        int accent = ACCENT[index];
        int count = count(type);
        boolean owned = count > 0;
        int x = rowX;
        int y = rowY(index);
        boolean hovered = owned && inside(mouseX, mouseY, x, y, rowW, ROW_H);

        UiSurface.controlCard(g, x, y, rowW, ROW_H, hovered ? 1.0F : 0.0F, false, owned, accent, 1.0F);
        g.fill(x + 1, y + 3, x + 3, y + ROW_H - 3, owned ? accent : SRETheme.withAlpha(accent, 0.35F));

        var sprite = switch (type) {
            case KILLER -> HudMoodRenderer.MOOD_KILLER;
            case CIVILIAN -> HudMoodRenderer.MOOD_HAPPY;
            case NEUTRAL -> HudMoodRenderer.MOOD_NEU;
            case NEUTRAL_FOR_KILLER -> HudMoodRenderer.MOOD_JESTER;
            default -> HudMoodRenderer.MOOD_HAPPY;
        };
        RoleFlagRenderer.drawFramedFlag(g, sprite, x + 10, y + (ROW_H - 21) / 2, 1, accent, owned ? 1.0F : 0.45F, !owned);

        Component name = Component.translatable("sre.pass.faction." + type.questKey);
        g.drawString(font, name, x + 36, y + 8, owned ? TEXT : MUTED, false);
        Component hint = Component.translatable(owned ? "sre.backpack.click_activate" : "sre.backpack.unavailable");
        g.drawString(font, hint, x + 36, y + 22, owned ? SRETheme.GREEN : 0xFF7B6B54, false);

        String countText = "x" + count;
        int cw = font.width(countText);
        g.drawString(font, countText, x + rowW - 14 - cw, y + 14, owned ? GOLD : MUTED, false);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        UiSurface.backdrop(g, width, height);
    }

    // =========================================================================
    // 输入
    // =========================================================================

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            for (int i = 0; i < DISPLAY_ORDER.length; i++) {
                FactionCardType type = DISPLAY_ORDER[i];
                if (count(type) > 0 && inside(mouseX, mouseY, rowX, rowY(i), rowW, ROW_H)) {
                    if (type == FactionCardType.CIVILIAN) {
                        // 平民卡：先选具体平民职业，选完才扣卡
                        minecraft.setScreen(
                                org.agmas.noellesroles.client.screen.SelfSelectCardScreen.forCivilianCard(this));
                        return true;
                    }
                    sendCommand("sre:pass activate " + type.questKey);
                    onClose();
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        if (minecraft != null) {
            minecraft.setScreen(parent);
        }
    }

    // =========================================================================
    // 工具
    // =========================================================================

    private static boolean inside(double mouseX, double mouseY, int x, int y, int w, int h) {
        return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
    }

    private static void drawPanelBg(GuiGraphics g, int x, int y, int w, int h) {
        UiSurface.obsidianPanel(g, x, y, w, h, SRETheme.GOLD, 1.0F);
    }

    private static int blendColors(int c1, int c2, float t) {
        t = Mth.clamp(t, 0.0F, 1.0F);
        int a1 = c1 >>> 24, r1 = c1 >> 16 & 255, g1 = c1 >> 8 & 255, b1 = c1 & 255;
        int a2 = c2 >>> 24, r2 = c2 >> 16 & 255, g2 = c2 >> 8 & 255, b2 = c2 & 255;
        int a = (int) (a1 + (a2 - a1) * t);
        int r = (int) (r1 + (r2 - r1) * t);
        int gg = (int) (g1 + (g2 - g1) * t);
        int b = (int) (b1 + (b2 - b1) * t);
        return a << 24 | r << 16 | gg << 8 | b;
    }

    private void sendCommand(String command) {
        if (minecraft == null || minecraft.player == null || minecraft.player.connection == null) {
            return;
        }
        minecraft.player.connection.sendCommand(command.startsWith("/") ? command.substring(1) : command);
    }
}
