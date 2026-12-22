package io.wifi.starrailexpress.content.vote.client;

import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import io.wifi.starrailexpress.content.vote.ClientPlayerOption;
import net.exmo.sre.loading.CinemaUiBridge;
import io.wifi.starrailexpress.content.vote.VoteOption;
import io.wifi.starrailexpress.content.vote.network.VoteCastC2SPacket;
import io.wifi.starrailexpress.content.vote.network.VoteSyncS2CPacket;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

import java.util.*;

/**
 * 星穹铁道投票界面 —— 黄铜仪表盘主题。
 *
 * 视觉目标：
 * - 深棕底色 + 黄铜边框 + 暖金高光，整体更像精密机械面板。
 * - 标题、状态、选项列表、确认区各自有固定节奏，留白更规整。
 * - 结果展示时按票数排序；已选项保持靠前；最终用原始索引兜底，投票协议不受影响。
 */
public class VoteScreen extends Screen {

    private static final int BUTTON_WIDTH = 304;
    private static final int BUTTON_HEIGHT = 32;
    private static final int BUTTON_SPACING = 5;
    private static final int PANEL_PAD_X = 18;
    private static final int PANEL_PAD_Y = 14;
    private static final int HEADER_H = 58;
    private static final int FOOTER_H = 38;
    private static final int SCROLL_WIDTH = 4;
    private static final int SCROLL_MIN_THUMB = 22;
    private static final int ICON_SIZE = 16;
    private static final int CONFIRM_W = 126;
    private static final int CONFIRM_H = 24;

    private static final int COL_OVERLAY_TOP = SRETheme.SCREEN_TOP;
    private static final int COL_OVERLAY_BOT = SRETheme.SCREEN_BOTTOM;

    private static final int COL_SHADOW_SOFT = 0x42000000;
    private static final int COL_SHADOW_HARD = 0x64000000;
    private static final int COL_PANEL_BG_TOP = SRETheme.SURFACE_TOP;
    private static final int COL_PANEL_BG_BOT = SRETheme.SURFACE_BOTTOM;
    private static final int COL_PANEL_RIM_DARK = SRETheme.CARD_BORDER;
    private static final int COL_PANEL_RIM = SRETheme.GOLD;
    private static final int COL_PANEL_RIM_HI = SRETheme.GILT;
    private static final int COL_PANEL_INSET = SRETheme.OBSIDIAN;
    private static final int COL_PANEL_GROOVE = 0x44100E16;

    private static final int COL_TITLE = SRETheme.TITLE;
    private static final int COL_TEXT_NORMAL = SRETheme.BODY;
    private static final int COL_TEXT_MUTED = SRETheme.MUTED;
    private static final int COL_TEXT_DARK = SRETheme.OBSIDIAN_DEEP;
    private static final int COL_TEXT_HOVER = SRETheme.IVORY;
    private static final int COL_TEXT_SELECTED = SRETheme.GILT;
    private static final int COL_TEXT_HINT = SRETheme.GOLD;

    private static final int COL_BRASS_DARK = SRETheme.BORDER;
    private static final int COL_BRASS_DIM = SRETheme.GOLD_DIM;
    private static final int COL_BRASS_LIGHT = SRETheme.GILT;
    private static final int COL_BRASS_SOFT = SRETheme.DECOR_LINE;
    private static final int COL_GREEN = SRETheme.GREEN;

    private static final int COL_TIMER_NORMAL = SRETheme.GILT;
    private static final int COL_TIMER_WARN = SRETheme.AMBER;
    private static final int COL_TIMER_URGENT_A = SRETheme.EMBER;
    private static final int COL_TIMER_URGENT_B = SRETheme.SIGNAL;
    private static final int COL_TIMER_PAUSED = SRETheme.MUTED;

    private static final int COL_BTN_TOP = 0xFF33210F;
    private static final int COL_BTN_BOT = 0xFF211509;
    private static final int COL_BTN_HOV_TOP = 0xFF4B3217;
    private static final int COL_BTN_HOV_BOT = 0xFF2C1C0C;
    private static final int COL_BTN_SEL_TOP = 0xFF60421D;
    private static final int COL_BTN_SEL_BOT = 0xFF3A260F;
    private static final int COL_BTN_BOR = 0xFF704516;
    private static final int COL_BTN_BOR_HOV = 0xFFD49B45;
    private static final int COL_BTN_BOR_SEL = 0xFFFFD47A;

    private static final int COL_BAR_BG = 0xFF1A1007;
    private static final int COL_BAR_FG_TOP = 0xFFC58A36;
    private static final int COL_BAR_FG_BOT = 0xFF81501D;
    private static final int COL_BAR_SEL_TOP = 0xFFFFD47A;
    private static final int COL_BAR_SEL_BOT = 0xFFD17435;

    private static final int COL_CONFIRM_OFF = 0xFF4A3118;
    private static final int COL_CONFIRM_ON_TOP = 0xFFC58A36;
    private static final int COL_CONFIRM_ON_BOT = 0xFF7F4F1B;
    private static final int COL_CONFIRM_HOV_TOP = 0xFFFFD47A;
    private static final int COL_CONFIRM_HOV_BOT = 0xFFC58A36;

    private int contentX;
    private int contentY;
    private int panelX;
    private int panelY;
    private int panelW;
    private int panelH;
    private int tickCounter;
    private int scrollOffset;
    private int maxScroll;

    private final List<WidgetButton> buttons = new ArrayList<>();
    private boolean hasVoted;

    private final Set<Integer> selectedIndices = new LinkedHashSet<>();
    private boolean multiSelectMode;
    private int maxSelect;

    public VoteScreen() {
        super(ClientVoteCache.getTitle());
    }

    @Override
    protected void init() {
        this.multiSelectMode = ClientVoteCache.getMaxSelectCount() > 1;
        this.maxSelect = ClientVoteCache.getMaxSelectCount();
        if (!ClientVoteCache.isAllowReVote() || !hasVoted) {
            selectedIndices.clear();
            hasVoted = false;
        }

        updateLayout();
        restoreStateFromCache();
        rebuildWidgets();
    }

    private void restoreStateFromCache() {
        this.hasVoted = ClientVoteCache.hasVoted();
        this.selectedIndices.clear();

        List<VoteOption> options = ClientVoteCache.getOptions();
        for (int idx : ClientVoteCache.getSelectedIndices()) {
            if (idx >= 0 && idx < options.size()) {
                this.selectedIndices.add(idx);
            }
        }
    }

    @Override
    public void tick() {
        super.tick();
        tickCounter++;
    }

    @Override
    public void resize(Minecraft minecraft, int width, int height) {
        super.resize(minecraft, width, height);
        updateLayout();
        rebuildWidgets();
    }

    private void updateLayout() {
        contentX = (width - BUTTON_WIDTH) / 2;
        panelW = BUTTON_WIDTH + PANEL_PAD_X * 2;
        panelH = Math.min(height - 18, Math.max(146, height - 24));
        panelX = (width - panelW) / 2;
        panelY = Math.max(8, (height - panelH) / 2);
        contentY = panelY + HEADER_H + PANEL_PAD_Y;
    }

    public void updateData(VoteSyncS2CPacket packet) {
        restoreStateFromCache();
        rebuildWidgets();
    }

    public void rebuildWidgets() {
        buttons.clear();
        List<VoteOption> options = ClientVoteCache.getOptions();
        for (int i = 0; i < options.size(); i++) {
            buttons.add(new WidgetButton(i));
        }
        if (SREClientConfig.instance().autoSortVotes) {
            sortButtons();
        }

        int totalContent = buttons.isEmpty() ? 0 : buttons.size() * (BUTTON_HEIGHT + BUTTON_SPACING) - BUTTON_SPACING;
        int available = scrollAreaH();
        maxScroll = Math.max(0, totalContent - available);
        scrollOffset = Mth.clamp(scrollOffset, 0, maxScroll);
    }

    private void sortButtons() {
        Map<Integer, Integer> results = ClientVoteCache.getResults();
        boolean showResults = ClientVoteCache.isShowResults();
        if (!showResults)
            return;
        buttons.sort(Comparator
                .comparing((WidgetButton btn) -> !selectedIndices.contains(btn.optionIndex))
                .thenComparing((WidgetButton btn) -> showResults ? -results.getOrDefault(btn.optionIndex, 0) : 0)
                .thenComparingInt(btn -> btn.optionIndex));
    }

    private int scrollAreaH() {
        int footer = showConfirmButton() || (hasVoted && ClientVoteCache.isAllowReVote()) ? FOOTER_H : PANEL_PAD_Y;
        int bottom = panelY + panelH - footer;
        return Math.max(34, bottom - contentY);
    }

    private int getRemainingSeconds() {
        return ClientVoteCache.getRemainingSeconds();
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        drawBackdrop(g);
        super.render(g, mouseX, mouseY, partialTick);

        int scrollH = scrollAreaH();
        drawPanel(g);
        drawHeader(g);

        if (multiSelectMode) {
            Component hint = Component.translatable("vote.multi_select_hint", maxSelect, selectedIndices.size());
            drawSmallCaps(g, hint.getString(), contentX, contentY - 12, BUTTON_WIDTH, COL_TEXT_HINT);
        }

        drawOptionList(g, mouseX, mouseY, scrollH);

        if (maxScroll > 0) {
            drawScrollbar(g, scrollH);
        }

        if (showConfirmButton()) {
            drawConfirmButton(g, mouseX, mouseY, scrollH);
        }

        if (hasVoted && ClientVoteCache.isAllowReVote()) {
            Component revote = Component.translatable("vote.can_revote");
            drawStatusPill(g, revote.getString(), panelY + panelH - 26, COL_GREEN);
        }

        renderOptionTooltip(g, mouseX, mouseY);
    }

    private void drawBackdrop(GuiGraphics g) {
        UiSurface.backdrop(g, width, height);
    }

    private void drawPanel(GuiGraphics g) {
        int x = panelX;
        int y = panelY;
        int w = panelW;
        int h = panelH;

        g.fill(x + 4, y + 5, x + w + 4, y + h + 5, COL_SHADOW_SOFT);
        UiSurface.obsidianPanel(g, x, y, w, h, SRETheme.GOLD, 1.0F);
        UiSurface.brassRailDivider(g, x + 14, y + HEADER_H, w - 28, SRETheme.GOLD, 0.90F);
    }

    private void drawCornerBolts(GuiGraphics g, int x, int y, int w, int h) {
        int[][] points = {
                { x + 8, y + 8 },
                { x + w - 11, y + 8 },
                { x + 8, y + h - 11 },
                { x + w - 11, y + h - 11 }
        };

        for (int[] point : points) {
            g.fill(point[0], point[1], point[0] + 3, point[1] + 3, COL_BRASS_DARK);
            g.fill(point[0] + 1, point[1], point[0] + 2, point[1] + 3, COL_BRASS_LIGHT);
            g.fill(point[0], point[1] + 1, point[0] + 3, point[1] + 2, COL_BRASS_LIGHT);
        }
    }

    private void drawRulerTicks(GuiGraphics g, int x, int y, int h) {
        for (int yy = y; yy < y + h; yy += 8) {
            int tick = yy % 24 == 0 ? 5 : 3;
            g.fill(x, yy, x + tick, yy + 1, COL_PANEL_GROOVE);
        }
    }

    private void drawHeader(GuiGraphics g) {
        int centerX = panelX + panelW / 2;
        String titleText = clipText(title.getString(), BUTTON_WIDTH - 44);

        g.fill(panelX + 14, panelY + 12, panelX + panelW - 14, panelY + 13, COL_BRASS_DARK);
        g.fill(panelX + 24, panelY + 13, panelX + panelW - 24, panelY + 14, COL_BRASS_SOFT);

        g.drawCenteredString(font, titleText, centerX, panelY + 20, COL_TITLE);

        int titleW = font.width(titleText);
        int left = centerX - titleW / 2 - 12;
        int right = centerX + titleW / 2 + 12;
        g.fill(panelX + 24, panelY + 24, Math.max(panelX + 24, left), panelY + 25, COL_BRASS_DIM);
        g.fill(Math.min(panelX + panelW - 24, right), panelY + 24, panelX + panelW - 24, panelY + 25, COL_BRASS_DIM);

        int sec = getRemainingSeconds();
        String timeStr = sec >= 0 ? formatTime(sec) : "PAUSED";
        int timerColor = timerColor(sec);
        drawStatusPill(g, timeStr, panelY + 38, timerColor);
    }

    private int timerColor(int sec) {
        if (sec < 0) {
            return COL_TIMER_PAUSED;
        }
        if (sec <= 10) {
            return tickCounter % 20 < 10 ? COL_TIMER_URGENT_A : COL_TIMER_URGENT_B;
        }
        if (sec <= 30) {
            return COL_TIMER_WARN;
        }
        return COL_TIMER_NORMAL;
    }

    private void drawStatusPill(GuiGraphics g, String text, int y, int accent) {
        String clipped = clipText(text, BUTTON_WIDTH - 60);
        int w = font.width(clipped) + 20;
        int x = panelX + (panelW - w) / 2;
        UiSurface.badgeChip(g, font, x, y, 14, Component.literal(clipped), accent);
    }

    private void drawSmallCaps(GuiGraphics g, String text, int x, int y, int w, int color) {
        String clipped = clipText(text, w - 20);
        g.fill(x + 32, y + 4, x + w - 32, y + 5, COL_BRASS_DARK);
        g.drawCenteredString(font, clipped, x + w / 2, y, color);
    }

    private void drawOptionList(GuiGraphics g, int mouseX, int mouseY, int scrollH) {
        if (buttons.isEmpty()) {
            drawEmptyState(g, scrollH);
            return;
        }

        g.enableScissor(contentX, contentY, contentX + BUTTON_WIDTH, contentY + scrollH);
        int drawY = contentY - scrollOffset;
        for (WidgetButton btn : buttons) {
            btn.render(g, mouseX, mouseY, drawY, selectedIndices.contains(btn.optionIndex));
            drawY += BUTTON_HEIGHT + BUTTON_SPACING;
        }
        g.disableScissor();
    }

    private void drawEmptyState(GuiGraphics g, int scrollH) {
        int y = contentY + Math.max(0, scrollH / 2 - 12);
        g.fill(contentX, y - 10, contentX + BUTTON_WIDTH, y + 22, 0x66211509);
        g.renderOutline(contentX, y - 10, BUTTON_WIDTH, 32, COL_BTN_BOR);
        g.drawCenteredString(font, Component.literal("NO OPTIONS"), contentX + BUTTON_WIDTH / 2, y + 2, COL_TEXT_MUTED);
    }

    private void drawScrollbar(GuiGraphics g, int scrollH) {
        int sx = contentX + BUTTON_WIDTH + 6;
        int total = buttons.size() * (BUTTON_HEIGHT + BUTTON_SPACING) - BUTTON_SPACING;
        double ratio = (double) scrollH / total;
        int thumbH = Math.max(SCROLL_MIN_THUMB, (int) (scrollH * ratio));
        int thumbY = contentY + (int) ((scrollH - thumbH) * ((double) scrollOffset / maxScroll));
        UiSurface.scrollbar(g, sx, contentY, scrollH, thumbY, thumbH, false);
    }

    private void drawConfirmButton(GuiGraphics g, int mouseX, int mouseY, int scrollH) {
        int bx = contentX + (BUTTON_WIDTH - CONFIRM_W) / 2;
        int by = contentY + scrollH + 8;
        boolean canConfirm = !selectedIndices.isEmpty();
        boolean hovered = canConfirm && mouseX >= bx && mouseX < bx + CONFIRM_W && mouseY >= by
                && mouseY < by + CONFIRM_H;

        UiSurface.controlCard(g, bx, by, CONFIRM_W, CONFIRM_H, hovered ? 1.0F : 0.0F, canConfirm, canConfirm, SRETheme.GOLD, 1.0F);
        g.drawCenteredString(font, Component.translatable("vote.confirm"), bx + CONFIRM_W / 2, by + 8,
                !canConfirm ? COL_TEXT_MUTED : (hovered ? SRETheme.GILT : SRETheme.IVORY));
    }

    private void renderOptionTooltip(GuiGraphics g, int mouseX, int mouseY) {
        int drawY = contentY - scrollOffset;
        for (WidgetButton btn : buttons) {
            VoteOption opt = ClientVoteCache.getOptions().get(btn.optionIndex);
            if (!isInsideOption(mouseX, mouseY, drawY)) {
                drawY += BUTTON_HEIGHT + BUTTON_SPACING;
                continue;
            }

            if (opt instanceof VoteOption.ItemOption itemOpt) {
                var itemStack = itemOpt.stack();
                List<Component> tooltipList = new ArrayList<>(Screen.getTooltipFromItem(this.minecraft, itemStack));
                if (opt.description() != null && !opt.description().getString().isBlank()) {
                    tooltipList.addFirst(opt.description());
                }
                g.renderTooltip(font, tooltipList, itemStack.getTooltipImage(), mouseX, mouseY);
            } else if (opt.description() != null && !opt.description().getString().isBlank()) {
                g.renderTooltip(font, font.split(opt.description(), 300), mouseX, mouseY);
            }
            break;
        }
    }

    private boolean isInsideOption(double mouseX, double mouseY, int optionY) {
        return mouseX >= contentX
                && mouseX < contentX + BUTTON_WIDTH
                && mouseY >= optionY
                && mouseY < optionY + BUTTON_HEIGHT
                && mouseY >= contentY
                && mouseY < contentY + scrollAreaH();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (showConfirmButton()) {
            int scrollH = scrollAreaH();
            int bx = contentX + (BUTTON_WIDTH - CONFIRM_W) / 2;
            int by = contentY + scrollH + 8;
            if (mouseX >= bx && mouseX < bx + CONFIRM_W && mouseY >= by && mouseY < by + CONFIRM_H) {
                if (!selectedIndices.isEmpty()) {
                    playClickSound();
                    castMultiVote();
                }
                return true;
            }
        }

        int drawY = contentY - scrollOffset;
        for (WidgetButton btn : buttons) {
            if (btn.mouseClicked(mouseX, mouseY, drawY)) {
                handleOptionClick(btn.optionIndex);
                return true;
            }
            drawY += BUTTON_HEIGHT + BUTTON_SPACING;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private void handleOptionClick(int optionIndex) {
        playClickSound();
        if (multiSelectMode) {
            if (hasVoted && !ClientVoteCache.isAllowReVote()) {
                return;
            }

            if (selectedIndices.contains(optionIndex)) {
                selectedIndices.remove(optionIndex);
            } else if (selectedIndices.size() < maxSelect) {
                selectedIndices.add(optionIndex);
            } else {
                minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.VILLAGER_NO, 1.0f));
                return;
            }

            sortButtons();
            if (ClientVoteCache.isAllowReVote()) {
                castMultiVote();
            }
            return;
        }

        if (hasVoted && !ClientVoteCache.isAllowReVote()) {
            return;
        }
        selectedIndices.clear();
        selectedIndices.add(optionIndex);
        castVote(optionIndex);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (maxScroll > 0) {
            scrollOffset = Mth.clamp(scrollOffset - (int) scrollY * (BUTTON_HEIGHT + BUTTON_SPACING), 0, maxScroll);
        }
        return true;
    }

    private void castVote(int optionIndex) {
        if (hasVoted && !ClientVoteCache.isAllowReVote()) {
            return;
        }
        ClientPlayNetworking.send(new VoteCastC2SPacket(List.of(optionIndex)));
        ClientVoteCache.onVoteSubmitted(List.of(optionIndex));
        afterVote();
    }

    private void castMultiVote() {
        if (hasVoted && !ClientVoteCache.isAllowReVote()) {
            return;
        }
        if (selectedIndices.isEmpty()) {
            return;
        }

        List<Integer> vote = new ArrayList<>(selectedIndices);
        ClientPlayNetworking.send(new VoteCastC2SPacket(vote));
        ClientVoteCache.onVoteSubmitted(vote);
        afterVote();
    }

    private void afterVote() {
        hasVoted = true;
        if (!ClientVoteCache.isAllowReVote()) {
            onClose();
        }
    }

    private void playClickSound() {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
    }

    @Override
    public void onClose() {
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private String formatTime(int totalSeconds) {
        return String.format(Locale.ROOT, "%d:%02d", totalSeconds / 60, totalSeconds % 60);
    }

    private boolean showConfirmButton() {
        return multiSelectMode && !hasVoted && !ClientVoteCache.isAllowReVote();
    }

    private String clipText(String text, int maxWidth) {
        if (font.width(text) <= maxWidth) {
            return text;
        }
        String ellipsis = "...";
        return font.plainSubstrByWidth(text, Math.max(0, maxWidth - font.width(ellipsis))) + ellipsis;
    }

    private class WidgetButton {
        final int optionIndex;

        WidgetButton(int index) {
            this.optionIndex = index;
        }

        void render(GuiGraphics g, int mouseX, int mouseY, int baseY, boolean selected) {
            int x = contentX;
            int y = baseY;
            int w = BUTTON_WIDTH;
            int h = BUTTON_HEIGHT;

            if (y + h < contentY || y > contentY + scrollAreaH()) {
                return;
            }

            boolean hovered = isInsideOption(mouseX, mouseY, y);
            UiSurface.controlCard(g, x, y, w, h, hovered ? 0.9F : 0.0F, selected, true, SRETheme.GOLD, 1.0F);

            VoteOption option = ClientVoteCache.getOptions().get(optionIndex);
            drawOptionIcon(g, option, x + 14, y + (h - ICON_SIZE) / 2);
            drawOptionText(g, option, x, y, w, h, selected, hovered);
            drawResultBar(g, x, y, w, h, selected);
            drawSelectionMark(g, x, y, w, h, selected);
        }

        private void drawOptionIcon(GuiGraphics g, VoteOption option, int iconX, int iconY) {
            if (option instanceof VoteOption.ItemOption itemOpt) {
                g.renderFakeItem(itemOpt.stack(), iconX, iconY);
            } else if (option instanceof ClientPlayerOption playerOpt) {
                UiSurface.drawPlayerAvatar(g, playerOpt.uuid(), iconX, iconY, ICON_SIZE, 1.0F, false);
            }
        }

        private void drawOptionText(GuiGraphics g, VoteOption option, int x, int y, int w, int h,
                boolean selected, boolean hovered) {
            boolean hasIcon = option instanceof VoteOption.ItemOption || option instanceof ClientPlayerOption;
            int voteReserve = ClientVoteCache.isShowResults() ? 38 : 0;
            int checkReserve = selected ? 18 : 0;
            int textColor = selected ? COL_TEXT_SELECTED : (hovered ? COL_TEXT_HOVER : COL_TEXT_NORMAL);
            String display = clipText(option.display().getString(),
                    w - (hasIcon ? 62 : 34) - voteReserve - checkReserve);

            if (hasIcon) {
                g.drawString(font, display, x + 36, y + 7, textColor);
            } else {
                g.drawString(font, display, x + 16, y + 7, textColor);
            }
        }

        private void drawResultBar(GuiGraphics g, int x, int y, int w, int h, boolean selected) {
            if (!ClientVoteCache.isShowResults()) {
                return;
            }

            Map<Integer, Integer> results = ClientVoteCache.getResults();
            int totalVotes = Math.max(0, ClientVoteCache.getTotalVotes());
            if (totalVotes <= 0) {
                totalVotes = results.values().stream().mapToInt(Integer::intValue).sum();
            }

            int votes = results.getOrDefault(optionIndex, 0);
            float pct = totalVotes > 0 ? (float) votes / totalVotes : 0f;
            int barX = x + 10;
            int barY = y + h - 7;
            int barW = w - 20;
            UiSurface.progressRail(g, barX, barY, barW, 4, pct, selected ? SRETheme.GILT : SRETheme.GOLD);

            String voteStr = String.valueOf(votes);
            g.drawString(font, voteStr, x + w - 12 - font.width(voteStr), y + 7, COL_TEXT_MUTED);
        }

        private void drawSelectionMark(GuiGraphics g, int x, int y, int w, int h, boolean selected) {
            if (!selected) {
                return;
            }
            CinemaUiBridge.drawDiamond(g, x + w - 14, y + h / 2, 4, SRETheme.GILT);
        }

        boolean mouseClicked(double mx, double my, int baseY) {
            return isInsideOption(mx, my, baseY);
        }
    }
}
