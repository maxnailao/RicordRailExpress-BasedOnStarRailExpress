package io.wifi.starrailexpress.client.gui.screen;

import io.wifi.starrailexpress.backpack.BackpackState;
import io.wifi.starrailexpress.client.data.ClientPlayerDataCache;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import io.wifi.starrailexpress.progression.ProgressionState;
import io.wifi.starrailexpress.progression.ProgressionState.FactionCardType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.client.widget.custom_button.ModernButton;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

public class ProgressionPassScreen extends Screen {

    // private static final long OPEN_ANIM_MS = 180L;
    // private static final long CLOSE_ANIM_MS = 150L;

    // ------- layout constants -------
    /** 每行任务高度 */
    private static final int ROW_H = 36;
    /** 行间距 */
    private static final int ROW_STRIDE = ROW_H + 4;
    /** 顶部标题区高度: 标题 + 等级行 + 经验条 + 内边距 */
    private static final int HDR_H = 72;
    /** 统计卡片区高度: 卡片 36 + 间距 8 */
    private static final int SUM_H = 44;
    /** Tab 按钮行高度: 按钮 20 + 间距 4 */
    private static final int TAB_H = 24;
    /** 任务区顶部偏移 = HDR_H + SUM_H + TAB_H */
    private static final int QUEST_TOP = HDR_H + SUM_H + TAB_H; // 140
    /** 分页行高度 */
    private static final int PG_H = 22;
    /** 底部区域高度: 信息文字 + 阵营按钮 */
    private static final int BT_H = 70;

    // ------- 组件状态 -------
    private ProgressionState progression;
    // 阵营卡牌已迁移至场外背包；卡按钮计数改读背包分区
    private BackpackState backpack;
    private final List<Button> cardButtons = new ArrayList<>();

    private int activeTab = 0; // 0 = 每日, 1 = 周常, 2 = 永久
    private int dailyPage = 0;
    private int weeklyPage = 0;
    private int permanentPage = 0;

    // ------- 布局缓存 (computeLayout → init，render 直接读取) -------
    private int panelX, panelY, panelW, panelH;
    private int questAreaY, questAreaH, rowsPerPage;

    // private long openAnimStartMs;
    private boolean closing;
    // private long closeAnimStartMs;

    private LocalPlayer player;

    public ProgressionPassScreen() {
        super(Component.translatable("sre.pass.name"));
        this.player = Minecraft.getInstance().player;
        this.progression = ClientPlayerDataCache.progression(player.getUUID());
        this.backpack = ClientPlayerDataCache.backpack(player.getUUID());
    }

    // =========================================================================
    // 布局计算
    // =========================================================================

    private void computeLayout() {
        panelW = Math.max(240, this.width - 8);
        panelH = Math.max(280, this.height - 8);
        panelX = (this.width - panelW) / 2;
        panelY = (this.height - panelH) / 2;
        questAreaY = panelY + QUEST_TOP;
        questAreaH = Math.max(ROW_STRIDE, panelH - QUEST_TOP - PG_H - BT_H);
        rowsPerPage = Math.max(1, questAreaH / ROW_STRIDE);
    }

    // =========================================================================
    // 界面初始化
    // =========================================================================

    @Override
    protected void init() {
        clearWidgets();
        cardButtons.clear();
        this.progression = ClientPlayerDataCache.progression(player.getUUID());
        this.backpack = ClientPlayerDataCache.backpack(player.getUUID());
        computeLayout();

        // openAnimStartMs = System.currentTimeMillis();
        closing = false;
        // closeAnimStartMs = 0L;

        // 限制页码在合法范围内
        int dSz = progression.getActiveDailyQuests().size();
        int wSz = progression.getActiveWeeklyQuests().size();
        int pSz = progression.getActivePermanentQuests().size();
        dailyPage = Math.min(dailyPage, Math.max(0, (dSz - 1) / rowsPerPage));
        weeklyPage = Math.min(weeklyPage, Math.max(0, (wSz - 1) / rowsPerPage));
        permanentPage = Math.min(permanentPage, Math.max(0, (pSz - 1) / rowsPerPage));

        // ---- Tab 按钮 ----
        int tabY = panelY + HDR_H + SUM_H;
        int tabW = Math.min(120, (panelW - 64) / 3);
        addRenderableWidget(
                ModernButton.builder(Component.translatable("sre.pass.day"), btn -> {
                    activeTab = 0;
                    init();
                }).accentBar(ModernButton.AccentSide.TOP)
                        .bounds(panelX + 24, tabY, tabW, 20)
                        .accentColor(activeTab == 0 ? SRETheme.GILT : SRETheme.BORDER)
                        .build());
        addRenderableWidget(
                ModernButton.builder(Component.translatable("sre.pass.weekly"), btn -> {
                    activeTab = 1;
                    init();
                }).accentBar(ModernButton.AccentSide.TOP)
                        .bounds(panelX + 24 + tabW + 8, tabY, tabW, 20)
                        .accentColor(activeTab == 1 ? SRETheme.GOLD : SRETheme.BORDER)
                        .build());
        addRenderableWidget(
                ModernButton.builder(Component.translatable("sre.pass.permanent"), btn -> {
                    activeTab = 2;
                    init();
                }).accentBar(ModernButton.AccentSide.TOP)
                        .bounds(panelX + 24 + (tabW + 8) * 2, tabY, tabW, 20)
                        .accentColor(activeTab == 2 ? SRETheme.AMBER : SRETheme.BORDER)
                        .build());

        // ---- 分页按钮 ----
        int pgY = questAreaY + questAreaH + 4;
        addRenderableWidget(
                ModernButton.builder(Component.literal("<"), btn -> {
                    if (activeTab == 0)
                        dailyPage = Math.max(0, dailyPage - 1);
                    else if (activeTab == 1)
                        weeklyPage = Math.max(0, weeklyPage - 1);
                    else
                        permanentPage = Math.max(0, permanentPage - 1);
                }).accentBar(ModernButton.AccentSide.LEFT).bounds(panelX + panelW / 2 - 60, pgY, 48, 20)
                        .accentColor(SRETheme.BORDER).build());
        addRenderableWidget(
                ModernButton.builder(Component.literal(">"), btn -> {
                    int total = activeTab == 0 ? progression.getActiveDailyQuests().size()
                            : activeTab == 1 ? progression.getActiveWeeklyQuests().size()
                                    : progression.getActivePermanentQuests().size();
                    int pages = Math.max(1, (total + rowsPerPage - 1) / rowsPerPage);
                    if (activeTab == 0)
                        dailyPage = Math.min(pages - 1, dailyPage + 1);
                    else if (activeTab == 1)
                        weeklyPage = Math.min(pages - 1, weeklyPage + 1);
                    else
                        permanentPage = Math.min(pages - 1, permanentPage + 1);
                }).accentBar(ModernButton.AccentSide.RIGHT).bounds(panelX + panelW / 2 + 12, pgY, 48, 20)
                        .accentColor(SRETheme.BORDER).build());

        // ---- 阵营卡按钮 ----
        int bottomY = panelY + panelH - 38;
        int cardBtnW = Math.max(60, Math.min(120, (panelW - 48 - 144 - 24) / 3));
        cardButtons.add(addRenderableWidget(
                createCardButton(panelX + 24, bottomY, cardBtnW, FactionCardType.KILLER, 0xFFB84141)));
        cardButtons.add(addRenderableWidget(
                createCardButton(panelX + 24 + (cardBtnW + 8), bottomY, cardBtnW, FactionCardType.CIVILIAN,
                        0xFF4EA5D9)));
        cardButtons.add(addRenderableWidget(
                createCardButton(panelX + 24 + (cardBtnW + 8) * 2, bottomY, cardBtnW, FactionCardType.NEUTRAL,
                        0xFFD9A44E)));

        // ---- 关闭按钮 ----
        addRenderableWidget(
                ModernButton.builder(Component.translatable("sre.pass.close"), button -> this.onClose())
                        .bounds(panelX + panelW - 144, bottomY, 128, 22)
                        .accentColor(0xFFE8E8F2)
                        .build());
    }

    private Button createCardButton(int x, int y, int width, FactionCardType type, int accentColor) {
        int count = backpack.cards.getOrDefault(type, 0);
        Component label = Component.literal(
                Component.translatable("sre.pass.faction." + type.questKey).getString() + " x" + count);
        var btn = ModernButton.builder(label, b -> {
            if (count > 0) {
                if (type == FactionCardType.CIVILIAN) {
                    // 平民卡：先选具体平民职业，选完才扣卡
                    Minecraft.getInstance().setScreen(
                            org.agmas.noellesroles.client.screen.SelfSelectCardScreen.forCivilianCard(this));
                    return;
                }
                sendCommand("sre:pass activate " + type.questKey);
                onClose();
            }
        })
                .bounds(x, y, width, 22).accentColor(accentColor).build();
        btn.active = count > 0;
        return btn;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        if (!closing) {
            closing = true;
            // closeAnimStartMs = System.currentTimeMillis();
            return;
        }
        super.onClose();
    }

    // =========================================================================
    // 渲染
    // =========================================================================

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        float animVisibility = getAnimationVisibility();
        if (closing && animVisibility <= 0.01f) {
            super.onClose();
            return;
        }
        int animAlpha = Math.max(0, Math.min(255, (int) (animVisibility * 255.0f)));
        super.render(g, mouseX, mouseY, partialTick);

        // ---- 标题栏 ----
        g.drawString(font, Component.translatable("sre.pass.name"), panelX + 24, panelY + 18,
                applyAlpha(SRETheme.TITLE, animAlpha), true);
        g.drawString(font, "Lv." + progression.level
                + "  "
                + Component.translatable("sre.pass.exp_progress", progression.experience,
                        progression.getExperienceForNextLevel()).getString(),
                panelX + 24, panelY + 33, applyAlpha(SRETheme.MUTED, animAlpha), false);

        // ---- 统计卡片 ----
        renderSummaryCards(g, panelX + 24, panelY + HDR_H);

        // ---- 任务行 ----
        List<ProgressionState.PassQuest> quests = activeTab == 0 ? progression.getActiveDailyQuests()
                : activeTab == 1 ? progression.getActiveWeeklyQuests()
                        : progression.getActivePermanentQuests();
        int curPage = activeTab == 0 ? dailyPage : activeTab == 1 ? weeklyPage : permanentPage;
        int start = curPage * rowsPerPage;
        int end = Math.min(start + rowsPerPage, quests.size());
        int rowY = questAreaY + 4;
        for (int i = start; i < end; i++) {
            renderQuestRow(g, panelX + 24, rowY, panelW - 48, quests.get(i), animAlpha);
            rowY += ROW_STRIDE;
        }
        if (quests.isEmpty()) {
            g.drawString(font, Component.translatable("sre.no_quest"), panelX + 24 + 16, questAreaY + 16,
                    applyAlpha(SRETheme.MUTED, animAlpha), false);
        }

        // ---- 分页页码标签 ----
        int totalPages = Math.max(1, (quests.size() + rowsPerPage - 1) / rowsPerPage);
        String pgLabel = (curPage + 1) + " / " + totalPages;
        int pgY = questAreaY + questAreaH + 4;
        g.drawString(font, pgLabel, panelX + panelW / 2 - font.width(pgLabel) / 2, pgY + 6,
                applyAlpha(SRETheme.GILT, animAlpha), false);

        // ---- 底部信息 ----
        int infoY = panelY + panelH - 62;
        long dailyRem = Math.max(0L, progression.lastQuestRefreshTime
                + 24L * 60L * 60L * 1000L - System.currentTimeMillis());
        long weeklyRem = Math.max(0L, progression.lastWeeklyRefreshTime
                + 7L * 24L * 60L * 60L * 1000L - System.currentTimeMillis());
        g.drawString(font, Component.translatable("sre.pass.daily_refresh", formatDuration(dailyRem)).getString(),
                panelX + 24, infoY + 12, applyAlpha(SRETheme.MUTED, animAlpha), false);
        g.drawString(font, Component.translatable("sre.pass.weekly_refresh", formatDuration(weeklyRem)).getString(),
                panelX + panelW / 2 + 8, infoY + 12, applyAlpha(SRETheme.GOLD_DIM, animAlpha), false);

        int overlayAlpha = 255 - animAlpha;
        if (overlayAlpha > 0) {
            g.fill(0, 0, width, height, (overlayAlpha << 24));
        }
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        float animVisibility = getAnimationVisibility();
        int animAlpha = Math.max(0, Math.min(255, (int) (animVisibility * 255.0f)));

        UiSurface.backdrop(g, width, height);
        UiSurface.obsidianPanel(g, panelX, panelY, panelW, panelH, SRETheme.GOLD, animVisibility);
        UiSurface.brassRailDivider(g, panelX + 20, panelY + 46, panelW - 40, SRETheme.GOLD, animVisibility * 0.75F);
        renderProgressBar(g, panelX + 24, panelY + 53, panelW - 48, 9, animAlpha);
        UiSurface.card(g, panelX + 24, questAreaY, panelW - 48, questAreaH,
                SRETheme.withAlpha(SRETheme.OBSIDIAN_DEEP, 0.76F * animVisibility),
                SRETheme.withAlpha(SRETheme.BORDER, 0.75F * animVisibility), UiSurface.RADIUS_ROW);
    }

    // =========================================================================
    // 子渲染器
    // =========================================================================

    private void renderProgressBar(GuiGraphics g, int x, int y, int width, int height, int animAlpha) {
        float ratio = progression.experience / (float) Math.max(1, progression.getExperienceForNextLevel());
        UiSurface.progressRail(g, x, y, width, height, ratio, SRETheme.GOLD);
    }

    private void renderSummaryCards(GuiGraphics g, int startX, int y) {
        int cardW = (panelW - 72) / 3;
        UiSurface.statPlaque(g, font, startX, y, cardW, 36,
                Component.translatable("sre.pass.total_exp"),
                String.valueOf(progression.totalExperience), SRETheme.GOLD);
        UiSurface.statPlaque(g, font, startX + cardW + 12, y, cardW, 36,
                Component.translatable("sre.pass.coin_reward"),
                String.valueOf(progression.claimedCoinRewards), SRETheme.AMBER);
        UiSurface.statPlaque(g, font, startX + cardW * 2 + 24, y, cardW, 36,
                Component.translatable("sre.pass.loot_count"),
                String.valueOf(progression.claimedLootRewards), SRETheme.GILT);
    }

    private void renderQuestRow(GuiGraphics g, int questX, int rowY, int questW,
            ProgressionState.PassQuest quest, int animAlpha) {
        int innerX = questX + 10;
        int innerW = questW - 20;
        int accent = quest.rewarded ? SRETheme.GREEN : SRETheme.GOLD;
        UiSurface.card(g, innerX, rowY, innerW, ROW_H, SRETheme.CARD_BG,
                quest.rewarded ? SRETheme.withAlpha(SRETheme.GREEN, 0.72F) : SRETheme.CARD_BORDER,
                UiSurface.RADIUS_ROW);
        g.fill(innerX + 1, rowY + 3, innerX + 3, rowY + ROW_H - 3, applyAlpha(accent, animAlpha));

        // 右列：进度比 + 黄铜进度轨
        int barW = Math.min(160, Math.max(50, innerW / 3));
        int barX = innerX + innerW - barW - 10;
        String frac = quest.progress + "/" + quest.target;
        int fracW = font.width(frac);
        g.drawString(font, frac, barX - fracW - 8, rowY + 14, applyAlpha(SRETheme.IVORY, animAlpha), false);
        float ratio = quest.progress / (float) Math.max(1, quest.target);
        UiSurface.progressRail(g, barX, rowY + 15, barW, 6, ratio, accent);

        // 左列：标题 / 描述 / 奖励
        int maxTextW = Math.max(60, barX - fracW - innerX - 24);
        int titleColor = quest.rewarded ? SRETheme.GREEN : SRETheme.IVORY;
        g.drawString(font, font.plainSubstrByWidth(quest.title, maxTextW), innerX + 10, rowY + 3, applyAlpha(titleColor, animAlpha), false);
        g.drawString(font, font.plainSubstrByWidth(quest.description, maxTextW), innerX + 10, rowY + 14, applyAlpha(SRETheme.MUTED, animAlpha), false);
        String rwd = "+" + quest.rewardExperience + "exp  +" + quest.rewardCoins + "g"
                + (quest.rewardLoot > 0 ? "  +" + quest.rewardLoot + "L" : "")
                + (quest.rewardCard != FactionCardType.NONE
                        ? "  " + Component.translatable("sre.pass.faction." + quest.rewardCard.questKey,
                                Component.translatable(quest.rewardCard.displayName)).getString()
                        : "");
        g.drawString(font, font.plainSubstrByWidth(rwd, maxTextW), innerX + 10, rowY + 25, applyAlpha(SRETheme.GILT, animAlpha), false);
    }

    // =========================================================================
    // 输入处理
    // =========================================================================

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY > 0) {
            if (activeTab == 0)
                dailyPage = Math.max(0, dailyPage - 1);
            else if (activeTab == 1)
                weeklyPage = Math.max(0, weeklyPage - 1);
            else
                permanentPage = Math.max(0, permanentPage - 1);
        } else if (scrollY < 0) {
            int total = activeTab == 0 ? progression.getActiveDailyQuests().size()
                    : activeTab == 1 ? progression.getActiveWeeklyQuests().size()
                            : progression.getActivePermanentQuests().size();
            int pages = Math.max(1, (total + rowsPerPage - 1) / rowsPerPage);
            if (activeTab == 0)
                dailyPage = Math.min(pages - 1, dailyPage + 1);
            else if (activeTab == 1)
                weeklyPage = Math.min(pages - 1, weeklyPage + 1);
            else
                permanentPage = Math.min(pages - 1, permanentPage + 1);
        }
        return true;
    }

    // =========================================================================
    // 工具方法
    // =========================================================================

    private void sendCommand(String command) {
        if (minecraft == null || minecraft.player == null || minecraft.player.connection == null)
            return;
        minecraft.player.connection.sendCommand(command.startsWith("/") ? command.substring(1) : command);
    }

    private static String formatDuration(long millis) {
        Duration d = Duration.ofMillis(millis);
        return d.toHours() + "h " + d.toMinutesPart() + "m";
    }

    private float getAnimationVisibility() {
        // long now = System.currentTimeMillis();
        if (closing) {
            return 0;
        }
        // float t = (now - openAnimStartMs) / (float) OPEN_ANIM_MS;
        return 1;
    }

    // private static float clamp01(float value) {
    // return Math.max(0.0f, Math.min(1.0f, value));
    // }

    // private static float easeOutCubic(float t) {
    // float inv = 1.0f - t;
    // return 1.0f - inv * inv * inv;
    // }

    private static int applyAlpha(int color, int alpha) {
        int a = (color >>> 24) & 0xFF;
        int scaled = (a * alpha) / 255;
        return (scaled << 24) | (color & 0x00FFFFFF);
    }
}
