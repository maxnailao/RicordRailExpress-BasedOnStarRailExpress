// GeneralStatsPanel.java
package io.wifi.starrailexpress.client.gui.screen;

import org.agmas.noellesroles.game.roles.neutral.chara.client.CharaUiMeta;
import com.mojang.blaze3d.systems.RenderSystem;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import io.wifi.starrailexpress.client.util.ClientSkinCache;
import io.wifi.starrailexpress.stats.PlayerStats;
import net.exmo.sre.nametag.NameTagInventoryComponent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

public class GeneralStatsPanel extends AbstractWidget {

    private final PlayerStats stats;
    private int scrollY = 0;
    private int maxScroll = 0;
    private boolean isDraggingScrollbar = false;
    private double dragStartY = 0;
    private int dragStartOffset = 0;
    private Font font;

    private static final int SCROLLBAR_WIDTH = 6;
    private static final int CONTENT_PAD = 10;
    private static final int CARD_SPACING = 8;

    public GeneralStatsPanel(int x, int y, int width, int height,
            PlayerStats stats, int screenWidth, int screenHeight) {
        super(x, y, width, height, Component.empty());
        this.stats = stats;
    }

    public void init() {
        updateScrollMax();
    }

    private void updateScrollMax() {
        int contentHeight = estimateContentHeight();
        maxScroll = Math.max(0, contentHeight - getHeight());
        scrollY = Mth.clamp(scrollY, 0, maxScroll);
    }

    private int estimateContentHeight() {
        int y = 0;
        y += 60;               // 玩家信息区
        y += 40;               // 通用统计标题
        y += 120;              // 通用统计两列（5行 × 20px + 20px 间距）
        y += CARD_SPACING;
        y += 4 * (70 + CARD_SPACING); // 四个阵营卡片
        return y;
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mx, int my, float delta) {
        font = Minecraft.getInstance().font;

        drawPanelBg(g, getX(), getY(), getWidth(), getHeight());

        int areaX = getX() + CONTENT_PAD;
        int areaY = getY() + CONTENT_PAD;
        int areaW = getWidth() - CONTENT_PAD * 2 - SCROLLBAR_WIDTH - 4;
        int areaH = getHeight() - CONTENT_PAD * 2;

        // Fix: 改用 GuiGraphics 自带 scissor，不再手动乘以 guiScale。
        //      原实现用 (int)getGuiScale() 截断非整数缩放，在 HiDPI 下会偏移。
        g.enableScissor(areaX, areaY, areaX + areaW, areaY + areaH);

        int currentY = areaY - scrollY;

        // ---- 玩家信息卡片 ----
        currentY = drawPlayerCard(g, areaX, currentY, areaW) + CARD_SPACING;

        // ---- 通用统计标题 ----
        drawSectionHeader(g, areaX, currentY, areaW,
                Component.translatable("screen." + SRE.MOD_ID + ".player_stats.general_stats"));
        currentY += 25;

        // ---- 通用统计两列 ----
        int statY = currentY;
        int rightX = areaX + areaW / 2 + 10;

        drawStatPair(g, areaX, statY,
                "screen." + SRE.MOD_ID + ".player_stats.total_play_time",
                formatPlayTime(stats.getTotalPlayTime()));
        drawStatPair(g, rightX, statY,
                "screen." + SRE.MOD_ID + ".player_stats.total_games_played",
                String.valueOf(stats.getTotalGamesPlayed()));
        statY += 20;

        drawStatPair(g, areaX, statY,
                "screen." + SRE.MOD_ID + ".player_stats.total_kills",
                String.valueOf(stats.getTotalKills()));
        drawStatPair(g, rightX, statY,
                "screen." + SRE.MOD_ID + ".player_stats.total_team_kills",
                String.valueOf(stats.getTotalTeamKills()));
        statY += 20;

        drawStatPair(g, areaX, statY,
                "screen." + SRE.MOD_ID + ".player_stats.total_deaths",
                String.valueOf(stats.getTotalDeaths()));
        drawStatPair(g, rightX, statY,
                "screen." + SRE.MOD_ID + ".player_stats.total_wins",
                String.valueOf(stats.getTotalWins()));
        statY += 20;

        drawStatPair(g, areaX, statY,
                "screen." + SRE.MOD_ID + ".player_stats.total_losses",
                String.valueOf(stats.getTotalLosses()));
        drawStatPair(g, rightX, statY,
                "screen." + SRE.MOD_ID + ".player_stats.win_rate",
                String.format("%.2f%%", getWinRate(stats.getTotalWins(), stats.getTotalGamesPlayed())));
        statY += 20;

        drawStatPair(g, areaX, statY,
                "screen." + SRE.MOD_ID + ".player_stats.total_lovers_wins",
                String.valueOf(stats.getTotalLoversWins()));

        currentY = statY + 30;

        // ---- 阵营统计卡片 ----
        drawFactionCard(g, areaX, currentY, areaW,
                Component.translatable("screen." + SRE.MOD_ID + ".player_stats.civilian_stats")
                        .withStyle(s -> s.withColor(0xFF44BB66)),
                stats.getTotalCivilianGames(), stats.getTotalCivilianWins(),
                stats.getTotalCivilianKills(), stats.getTotalCivilianDeaths());
        currentY += 70 + CARD_SPACING;

        drawFactionCard(g, areaX, currentY, areaW,
                Component.translatable("screen." + SRE.MOD_ID + ".player_stats.killer_stats")
                        .withStyle(s -> s.withColor(0xFFCC2233)),
                stats.getTotalKillerGames(), stats.getTotalKillerWins(),
                stats.getTotalKillerKills(), stats.getTotalKillerDeaths());
        currentY += 70 + CARD_SPACING;

        drawFactionCard(g, areaX, currentY, areaW,
                Component.translatable("screen." + SRE.MOD_ID + ".player_stats.neutral_stats")
                        .withStyle(s -> s.withColor(0xFFCCAA22)),
                stats.getTotalNeutralGames(), stats.getTotalNeutralWins(),
                stats.getTotalNeutralKills(), stats.getTotalNeutralDeaths());
        currentY += 70 + CARD_SPACING;

        drawFactionCard(g, areaX, currentY, areaW,
                Component.translatable("screen." + SRE.MOD_ID + ".player_stats.sheriff_stats")
                        .withStyle(s -> s.withColor(0xFF22BBCC)),
                stats.getTotalSheriffGames(), stats.getTotalSheriffWins(),
                stats.getTotalSheriffKills(), stats.getTotalSheriffDeaths());

        g.disableScissor();

        // 滚动条
        if (maxScroll > 0) {
            int sbX = getX() + getWidth() - CONTENT_PAD - SCROLLBAR_WIDTH;
            renderVScrollbar(g, sbX, areaY, areaH,
                    scrollY, maxScroll, estimateContentHeight(), mx, my, isDraggingScrollbar);
        }
    }

    private int drawPlayerCard(GuiGraphics g, int x, int y, int width) {
        int cardHeight = 52;
        UiSurface.card(g, x, y, width, cardHeight, SRETheme.CARD_BG, SRETheme.GOLD, UiSurface.RADIUS_ROW);

        var player = Minecraft.getInstance().player;
        if (player != null) {
            UiSurface.card(g, x + 7, y + 7, 38, 38, SRETheme.OBSIDIAN_DEEP, SRETheme.GOLD_DIM, UiSurface.RADIUS_CHIP);
            UiSurface.drawPlayerAvatar(g, player.getUUID(), x + 9, y + 9, 34, 1.0F, false);

            String name = player.getName().getString();
            g.drawString(font, Component.literal(name).withStyle(s -> s.withBold(true)),
                    x + 54, y + 12, SRETheme.GILT, true);

            String currentNameTag = NameTagInventoryComponent.KEY.get(player).CurrentNameTag;
            if (currentNameTag != null && !currentNameTag.isEmpty()) {
                g.drawString(font, Component.translatable(currentNameTag),
                        x + 54, y + 26, SRETheme.GREEN, false);
            }
        }
        return y + cardHeight;
    }

    private void drawSectionHeader(GuiGraphics g, int x, int y, int width, Component title) {
        UiSurface.sectionTitle(g, font, x, y + 2, width, title, SRETheme.GOLD);
    }

    private void drawStatPair(GuiGraphics g, int x, int y, String key, String value) {
        g.drawString(font, Component.translatable(key), x, y, SRETheme.MUTED, false);
        Component override = CharaUiMeta.formatStatsValue(key, value);
        if (override != null) g.drawString(font, override, x + 100, y, 0xFFFF263E, false);
        else g.drawString(font, Component.literal(value), x + 100, y, SRETheme.GILT, false);
    }

    private void drawFactionCard(GuiGraphics g, int x, int y, int width, Component title,
            int games, int wins, int kills, int deaths) {
        int titleColor = title.getStyle().getColor() != null
                ? (0xFF000000 | title.getStyle().getColor().getValue()) : SRETheme.GOLD;
        UiSurface.card(g, x, y, width, 65, SRETheme.CARD_BG, SRETheme.BORDER, UiSurface.RADIUS_ROW);
        g.fill(x + 1, y + 4, x + 3, y + 61, titleColor);
        g.drawString(font, title, x + 10, y + 7, titleColor, false);

        int left = x + 10;
        int right = x + width / 2 + 5;
        double rate = getWinRate(wins, games);
        g.drawString(font,
                Component.translatable("screen." + SRE.MOD_ID + ".player_stats.games", games),
                left, y + 22, SRETheme.BODY, false);
        g.drawString(font,
                Component.translatable("screen." + SRE.MOD_ID + ".player_stats.wins", wins),
                left, y + 35, SRETheme.BODY, false);
        g.drawString(font,
                Component.translatable("screen." + SRE.MOD_ID + ".player_stats.win_rate",
                        String.format("%.1f%%", rate)),
                right, y + 22, SRETheme.GILT, false);
        UiSurface.progressRail(g, left, y + 51, Math.max(40, width - 20), 6, (float) (rate / 100.0), titleColor);
    }

    private void drawCardBg(GuiGraphics g, int x, int y, int w, int h, int color) {
        UiSurface.card(g, x, y, w, h, SRETheme.CARD_BG, SRETheme.BORDER, UiSurface.RADIUS_ROW);
    }

    private void drawPanelBg(GuiGraphics g, int x, int y, int w, int h) {
        UiSurface.obsidianPanel(g, x, y, w, h, SRETheme.GOLD, 1.0F);
    }

    private void renderVScrollbar(GuiGraphics g, int x, int y, int h,
            int offset, int max, int totalH, int mx, int my, boolean dragging) {
        if (max <= 0) return;
        float ratio = Math.min(1f, (float) h / totalH);
        int thumbH = Math.max(20, (int) (h * ratio));
        int thumbY = y + (int) ((h - thumbH) * ((float) offset / max));
        boolean hl = dragging
                || (mx >= x && mx <= x + SCROLLBAR_WIDTH && my >= thumbY && my <= thumbY + thumbH);
        UiSurface.scrollbar(g, x, y, h, thumbY, thumbH, hl);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (!isVisible() || button != 0 || !isMouseOver(mx, my)) return false;
        int sbX = getX() + getWidth() - CONTENT_PAD - SCROLLBAR_WIDTH;
        int areaY = getY() + CONTENT_PAD;
        int areaH = getHeight() - CONTENT_PAD * 2;
        if (mx >= sbX && mx <= sbX + SCROLLBAR_WIDTH
                && my >= areaY && my <= areaY + areaH && maxScroll > 0) {
            isDraggingScrollbar = true;
            dragStartY = my;
            dragStartOffset = scrollY;
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        isDraggingScrollbar = false;
        return false;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (!isVisible() || !isDraggingScrollbar || maxScroll <= 0) return false;
        int areaH = getHeight() - CONTENT_PAD * 2;
        int totalH = estimateContentHeight();
        int thumbH = Math.max(20, (int) (areaH * Math.min(1f, (float) areaH / totalH)));
        double trackH = areaH - thumbH;
        if (trackH > 0) {
            scrollY = Mth.clamp(
                    (int) (dragStartOffset + (my - dragStartY) / trackH * maxScroll),
                    0, maxScroll);
        }
        return true;
    }

    public boolean isVisible() {
        return this.visible;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double horiz, double vert) {
        if (!isVisible() || !isMouseOver(mx, my)) return false;
        scrollY = Mth.clamp(scrollY - (int) (vert * 20), 0, maxScroll);
        return true;
    }

    @Override
    public boolean isMouseOver(double mx, double my) {
        return isVisible()
                && mx >= getX() && mx <= getX() + getWidth()
                && my >= getY() && my <= getY() + getHeight();
    }

    public void setVisible(boolean visible) {
        super.visible = visible;
    }

    @Override
    protected void updateWidgetNarration(
            net.minecraft.client.gui.narration.NarrationElementOutput out) {}

    // ---- 工具方法 ----

    private String formatPlayTime(long ticks) {
        long sec  = ticks / 20;
        long min  = sec / 60;
        long hour = min / 60;
        long day  = hour / 24;
        if (day  > 0) return day  + "d " + (hour % 24) + "h " + (min % 60) + "m";
        if (hour > 0) return hour + "h " + (min  % 60) + "m";
        if (min  > 0) return min  + "m " + (sec  % 60) + "s";
        return sec + "s";
    }

    @SuppressWarnings("unused")
    private double getKdRatio(int kills, int deaths) {
        return deaths == 0 ? kills : (double) kills / deaths;
    }

    private double getWinRate(int wins, int games) {
        return games == 0 ? 0 : (double) wins / games * 100;
    }
}
