package io.wifi.starrailexpress.battlepass.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import io.wifi.starrailexpress.battlepass.BattlePassGlobalConfig;
import io.wifi.starrailexpress.battlepass.BattlePassSeasonConfig;
import io.wifi.starrailexpress.battlepass.PassReward;
import io.wifi.starrailexpress.battlepass.network.PassAdminActionC2SPayload;
import io.wifi.starrailexpress.client.gui.screen.ingame.LobbySubscreenRenderer;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * 赛季通行证 V2 游戏内全功能管理员可视化编辑器（零代码点图标上架 + 可编辑兑换阁，彻底禁神话碎片）。
 */
@Environment(EnvType.CLIENT)
public class BattlePassAdminScreen extends Screen {
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();

    private static final int SUB_BASIC = 0;
    private static final int SUB_TIERS = 1;
    private static final int SUB_QUESTS = 2;
    private static final int SUB_SHOP = 3;
    private static final int SUB_OPS = 4;

    @Nullable
    private final Screen parent;

    private BattlePassClientCache.AdminSnapshot snapshot;
    private BattlePassSeasonConfig draftSeason;
    private BattlePassGlobalConfig draftGlobal;

    private int subTab = SUB_BASIC;
    private boolean seasonsOnly;
    private final RewardScroll freeScroll = new RewardScroll();
    private final RewardScroll premiumScroll = new RewardScroll();
    private final RewardScroll shadowScroll = new RewardScroll();
    private final RewardScroll vigilScroll = new RewardScroll();
    private final RewardScroll mistScroll = new RewardScroll();
    private final RewardScroll packScroll = new RewardScroll();
    private final List<RewardScroll> scrollAreas = new ArrayList<>();
    private int editLevel = 1;
    private int questPoolKind = 0;
    private int questObjIdx = 0;
    private int listScroll = 0;
    private int seasonListScroll = 0;

    // 兑换阁当前选中编辑的商品下标（-1 表示未选中）
    private int selectedOfferIdx = 0;
    private boolean offerRequirePremium = false;
    private int onlinePlayerPickCursor = 0;

    private String statusText = "";
    private boolean statusError = false;

    private PassAssetPickerOverlay picker;

    private static final int SPLIT_PANEL_WIDTH = 434;
    private int panelX, panelY, panelW, panelH;
    private int leftW, rightX, rightW, bodyY, bodyH, statusY;

    private final List<HitBox> hitBoxes = new ArrayList<>();

    // EditBox 控件
    private EditBox newSeasonIdBox;
    // Sub 0
    private EditBox titleBox, subtitleBox, accentBox, startAtBox, endAtBox;
    private EditBox maxLevelBox, xpPerLevelBox, premPriceBox, ovStepBox, ovMaxBox;
    private EditBox minPlayersBox, minDurationBox, dailyCapBox, weeklyMvpCapBox, mvpVoucherBox, dailyPactBox, mistCritBox;
    // Sub 2
    private EditBox qIdBox, qTitleBox, qDescBox, qKeyBox, qTargetBox, qXpBox, qVoucherBox, qCoinBox;
    private EditBox wmReqBox, wmXpBox, wmVoucherBox;
    // Sub 3: 独立兑换阁编辑器
    private EditBox exIdBox, exNameBox, exDescBox, exCostBox, exLimitBox, exReqLvBox;
    // Sub 4: 在线玩家运营
    private EditBox opPlayerBox, opNumBox;

    private record HitBox(int x, int y, int w, int h, Runnable action) {
        boolean contains(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    public BattlePassAdminScreen(@Nullable Screen parent, BattlePassClientCache.AdminSnapshot initial) {
        super(Component.literal("子夜航迹 · 管理员编辑器"));
        this.parent = parent;
        this.snapshot = initial;
        this.draftSeason = cloneSeason(initial.selectedSeason());
        this.draftGlobal = initial.globalConfig().copy();
        this.statusText = initial.feedbackMessage();
        this.statusError = initial.feedbackError();
        this.selectedOfferIdx = draftSeason.exchangeShop.isEmpty() ? -1 : 0;
    }

    public void applySnapshot(BattlePassClientCache.AdminSnapshot next) {
        if (next == null) return;
        this.snapshot = next;
        this.draftSeason = cloneSeason(next.selectedSeason());
        this.draftGlobal = next.globalConfig().copy();
        this.editLevel = Math.max(1, Math.min(this.draftSeason.maxLevel, this.editLevel));
        if (draftSeason.exchangeShop.isEmpty()) {
            selectedOfferIdx = -1;
        } else {
            selectedOfferIdx = Math.max(0, Math.min(draftSeason.exchangeShop.size() - 1, selectedOfferIdx));
        }
        this.statusText = next.feedbackMessage();
        this.statusError = next.feedbackError();
        rebuildWidgetsForTab();
    }

    private static BattlePassSeasonConfig cloneSeason(BattlePassSeasonConfig src) {
        BattlePassSeasonConfig copy = GSON.fromJson(GSON.toJson(src), BattlePassSeasonConfig.class);
        return copy == null ? BattlePassSeasonConfig.createStandard50Skeleton("s1_midnight_express", "第一赛季", "") : copy.normalized();
    }

    @Override
    protected void init() {
        super.init();
        if (picker == null) {
            picker = new PassAssetPickerOverlay(font);
        }
        int marginX = this.width >= 520 ? 14 : 6;
        int marginY = this.height >= 280 ? 12 : 4;
        panelW = Math.min(800, this.width - marginX * 2);
        panelH = Math.min(458, Math.max(220, this.height - marginY * 2));
        panelX = (this.width - panelW) / 2;
        panelY = (this.height - panelH) / 2;

        leftW = panelW >= 620 ? 148 : (panelW >= 500 ? 126 : 108);
        // 窄窗口把赛季列表单独展开，给编辑区保留两列输入框的宽度。
        if (panelW < SPLIT_PANEL_WIDTH) leftW = panelW - 12;
        else seasonsOnly = false;
        rightX = panelX + (panelW < SPLIT_PANEL_WIDTH ? 6 : leftW + 12);
        rightW = panelX + panelW - 8 - rightX;
        bodyY = panelY + 62;
        statusY = panelY + panelH - 18;
        bodyH = Math.max(120, (statusY - 7) - bodyY);

        rebuildWidgetsForTab();
    }

    private int sidebarBtnH() {
        return panelH >= 320 ? 17 : 15;
    }

    private int sidebarBotY() {
        return statusY - 6;
    }

    private int sidebarBtn4Y() {
        return sidebarBotY() - 4 - sidebarBtnH();
    }

    private int sidebarInputY() {
        int bh = sidebarBtnH();
        return sidebarBtn4Y() - (bh + 2) * 3 - 3 - bh;
    }

    private int basicRowStep() {
        return bodyH >= 225 ? 21 : (bodyH >= 185 ? 18 : 15);
    }

    private int questFormH() {
        return bodyH >= 210 ? 84 : 72;
    }

    private int shopSplitW() {
        return Math.min(230, rightW * 2 / 5);
    }

    private int shopRowStep() {
        return bodyH >= 220 ? 20 : (bodyH >= 160 ? 17 : 15);
    }

    // 绘制和滚轮命中共用同一块区域，防止滚动一列时另一列也跟着移动。
    private final class RewardScroll {
        private List<PassReward> items;
        private int offset;
        private int x, y, width, height;

        int start(List<PassReward> list, int visible, int x, int y, int w, int h) {
            if (items != list) offset = 0;
            items = list;
            offset = Math.clamp(offset, 0, Math.max(0, list.size() - visible));
            if (list.size() > visible) {
                this.x = x;
                this.y = y;
                this.width = w;
                this.height = h;
                scrollAreas.add(this);
            }
            return offset;
        }

        boolean contains(double mx, double my) {
            return mx >= x && mx < x + width && my >= y && my < y + height;
        }
    }

    private void rebuildWidgetsForTab() {
        clearWidgets();
        hitBoxes.clear();
        scrollAreas.clear();
        if (panelW >= SPLIT_PANEL_WIDTH || seasonsOnly) {
            newSeasonIdBox = addInput(panelX + 10, sidebarInputY(), leftW - 8, sidebarBtnH(), "新赛季ID",
                    newSeasonIdBox == null ? "s2_new_season" : newSeasonIdBox.getValue());
        }
        if (seasonsOnly) return;
        switch (subTab) {
            case SUB_BASIC -> buildBasicInputs();
            case SUB_QUESTS -> buildQuestInputs();
            case SUB_SHOP -> buildShopInputs();
            case SUB_OPS -> buildOpsInputs();
            default -> {
            }
        }
    }

    private void buildBasicInputs() {
        int colW = (rightW - 10) / 2;
        int x1 = rightX;
        int x2 = rightX + colW + 10;
        int step = basicRowStep();
        int boxH = Math.min(16, step - 3);
        int y = bodyY + 15;

        int lbl1 = 42;
        titleBox = addInput(x1 + lbl1, y, colW - lbl1 - 2, boxH, "赛季标题", draftSeason.title);
        subtitleBox = addInput(x1 + lbl1, y + step, colW - lbl1 - 2, boxH, "副标题", draftSeason.subtitle);
        accentBox = addInput(x1 + lbl1, y + step * 2, colW - lbl1 - 2, boxH, "#D4AF37", draftSeason.accentColor);
        startAtBox = addInput(x1 + lbl1, y + step * 3, colW - lbl1 - 2, boxH, "yyyy-MM-dd", draftSeason.startAt);
        endAtBox = addInput(x1 + lbl1, y + step * 4, colW - lbl1 - 2, boxH, "yyyy-MM-dd", draftSeason.endAt);

        int half1 = (colW - 4) / 2;
        int pLbl1 = 36;
        maxLevelBox = addInput(x1 + pLbl1, y + step * 5, half1 - pLbl1 - 2, boxH, "50", String.valueOf(draftSeason.maxLevel));
        xpPerLevelBox = addInput(x1 + half1 + 4 + pLbl1, y + step * 5, colW - (half1 + 4 + pLbl1) - 2, boxH, "1000", String.valueOf(draftSeason.xpPerLevel));
        premPriceBox = addInput(x1 + pLbl1, y + step * 6, half1 - pLbl1 - 2, boxH, "600", String.valueOf(draftSeason.premiumPriceVouchers));
        ovStepBox = addInput(x1 + half1 + 4 + pLbl1, y + step * 6, colW - (half1 + 4 + pLbl1) - 2, boxH, "1000", String.valueOf(draftSeason.overflow.xpStep));
        int ovBoxW = Math.max(34, Math.min(46, colW / 4));
        ovMaxBox = addInput(x1 + 42, y + step * 7, ovBoxW, boxH, "30", String.valueOf(draftSeason.overflow.maxClaims));

        int lbl2 = Math.min(68, Math.max(46, colW / 2 - 12));
        minPlayersBox = addInput(x2 + lbl2, y + step, colW - lbl2 - 2, boxH, "4", String.valueOf(draftGlobal.minPlayers));
        minDurationBox = addInput(x2 + lbl2, y + step * 2, colW - lbl2 - 2, boxH, "60", String.valueOf(draftGlobal.minDurationSeconds));
        dailyCapBox = addInput(x2 + lbl2, y + step * 3, colW - lbl2 - 2, boxH, "1200", String.valueOf(draftGlobal.dailyMatchXpCap));
        weeklyMvpCapBox = addInput(x2 + lbl2, y + step * 4, colW - lbl2 - 2, boxH, "30", String.valueOf(draftGlobal.weeklyMvpVoucherCap));
        int half2 = (colW - 4) / 2;
        int pLbl2 = 38;
        mvpVoucherBox = addInput(x2 + pLbl2, y + step * 5, half2 - pLbl2 - 2, boxH, "3", String.valueOf(draftGlobal.mvpVoucherPerMatch));
        dailyPactBox = addInput(x2 + half2 + 4 + 34, y + step * 5, colW - (half2 + 4 + 34) - 2, boxH, "2", String.valueOf(draftGlobal.dailyPactLimit));
        mistCritBox = addInput(x2 + lbl2, y + step * 6, colW - lbl2 - 2, boxH, "25", String.valueOf(draftGlobal.mistBranchCritChancePercent));
    }

    private void buildQuestInputs() {
        int curWmV = 0;
        for (PassReward r : draftSeason.weeklyMilestone.rewards) {
            if (PassReward.TYPE_VOUCHER.equals(r.type)) curWmV += r.amount;
        }
        int wmAvail = rightW >= 440 ? (rightW - 182) : rightW;
        int wmBox1 = Math.max(28, Math.min(34, (wmAvail - 130) / 3));
        int wmBox2 = Math.max(36, Math.min(44, (wmAvail - 130) / 3));
        wmReqBox = addInput(rightX + 56, bodyY + 1, wmBox1, 15, "4", String.valueOf(draftSeason.weeklyMilestone.requiredWeeklyCount));
        wmXpBox = addInput(rightX + 56 + wmBox1 + 26, bodyY + 1, wmBox2, 15, "500", String.valueOf(draftSeason.weeklyMilestone.bonusXp));
        wmVoucherBox = addInput(rightX + 56 + wmBox1 + 26 + wmBox2 + 24, bodyY + 1, wmBox1, 15, "25", String.valueOf(curWmV));

        int fH = questFormH();
        int formY = bodyY + bodyH - fH;
        int rowStep = fH >= 80 ? 20 : 17;
        int boxH = Math.min(16, rowStep - 3);
        int col = (rightW - 8) / 3;
        qIdBox = addInput(rightX + 22, formY + 2, col - 24, boxH, "任务ID", "q_custom_1");
        qTitleBox = addInput(rightX + col + 4 + 26, formY + 2, col - 28, boxH, "标题", "新航迹案卷任务");
        qKeyBox = addInput(rightX + (col + 4) * 2 + 26, formY + 2, rightW - ((col + 4) * 2 + 26) - 2, boxH, "子键(可选)", "");

        int typeBtnW = Math.min(132, Math.max(84, rightW / 3));
        qDescBox = addInput(rightX + 26, formY + 2 + rowStep, Math.max(40, rightW - typeBtnW - 32), boxH, "任务说明", "完成指定对局目标");

        int slotW = (rightW - 12) / 4;
        int sLbl = 26;
        qTargetBox = addInput(rightX + sLbl, formY + 2 + rowStep * 2, slotW - sLbl - 2, boxH, "目标", "3");
        qXpBox = addInput(rightX + (slotW + 4) + 22, formY + 2 + rowStep * 2, slotW - 24, boxH, "XP", "200");
        qVoucherBox = addInput(rightX + (slotW + 4) * 2 + 22, formY + 2 + rowStep * 2, slotW - 24, boxH, "券", "0");
        qCoinBox = addInput(rightX + (slotW + 4) * 3 + 22, formY + 2 + rowStep * 2, rightW - ((slotW + 4) * 3 + 22) - 2, boxH, "金", "50");
    }

    private void buildShopInputs() {
        BattlePassSeasonConfig.ExchangeOffer cur = currentOffer();
        if (cur == null) return;
        int splitW = shopSplitW();
        int exX = rightX + splitW + 8;
        int exW = rightW - splitW - 8;
        int step = shopRowStep();
        int boxH = Math.min(16, step - 3);
        int y = bodyY + 19;

        offerRequirePremium = cur.requirePremium;
        int lblW = 32;
        exIdBox = addInput(exX + lblW, y, exW - lblW - 8, boxH, "商品ID", cur.id);
        exNameBox = addInput(exX + lblW, y + step, exW - lblW - 8, boxH, "商品显示名称", cur.name);
        exDescBox = addInput(exX + lblW, y + step * 2, exW - lblW - 8, boxH, "商品介绍文案", cur.description);

        int row3Y = y + step * 3;
        int innerW = exW - 14;
        int slotW = (innerW - 8) / 3;
        int sLbl = slotW < 62 ? 14 : 26;
        exCostBox = addInput(exX + 7 + sLbl, row3Y, slotW - sLbl - 2, boxH, "券", String.valueOf(cur.costVouchers));
        exLimitBox = addInput(exX + 7 + (slotW + 4) + sLbl, row3Y, slotW - sLbl - 2, boxH, "限", String.valueOf(cur.limitPerPlayer));
        int lvBoxX = exX + 7 + (slotW + 4) * 2 + sLbl;
        exReqLvBox = addInput(lvBoxX, row3Y, Math.max(24, (exX + exW - 7) - lvBoxX), boxH, "Lv", String.valueOf(cur.requireLevel));
    }

    private void buildOpsInputs() {
        String defaultPlayer = snapshot.catalog().onlinePlayers().isEmpty()
                ? (minecraft != null && minecraft.player != null ? minecraft.player.getGameProfile().getName() : "")
                : snapshot.catalog().onlinePlayers().get(0);
        int pickW = Math.min(104, Math.max(72, rightW / 4));
        int playerBoxW = Math.min(170, Math.max(80, rightW - 76 - pickW - 12));
        opPlayerBox = addInput(rightX + 64, bodyY + 26, playerBoxW, 18, "在线玩家名", defaultPlayer);
        opNumBox = addInput(rightX + 64, bodyY + 52, Math.min(130, Math.max(80, playerBoxW)), 18, "数量 / XP", "100");
    }

    private EditBox addInput(int x, int y, int w, int h, String hint, String value) {
        EditBox box = new EditBox(font, x, y, Math.max(30, w), h, Component.literal(hint));
        box.setMaxLength(256);
        box.setValue(value == null ? "" : value);
        box.setHint(Component.literal(hint));
        addRenderableWidget(box);
        return box;
    }

    @Nullable
    private BattlePassSeasonConfig.ExchangeOffer currentOffer() {
        if (selectedOfferIdx < 0 || selectedOfferIdx >= draftSeason.exchangeShop.size()) return null;
        return draftSeason.exchangeShop.get(selectedOfferIdx);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
    }

    @Override
    public void onClose() {
        if (picker != null && picker.isOpen()) {
            picker.close();
            return;
        }
        if (this.minecraft != null) {
            this.minecraft.setScreen(this.parent);
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        hitBoxes.clear();
        scrollAreas.clear();
        LobbySubscreenRenderer.background(g, width, height);
        UiSurface.obsidianPanel(g, panelX, panelY, panelW, panelH, 0xFF7CAEE8, 1.0F);
        int closeX = panelX + panelW - 26;
        String editTag = "编辑对象：" + draftSeason.seasonId;
        int tagW = font.width(editTag);
        int tagX = closeX - 8 - tagW - (panelW < SPLIT_PANEL_WIDTH ? 58 : 0);
        int maxTitleW = Math.max(60, tagX - (panelX + 24) - 8);
        String adminTitle = font.plainSubstrByWidth(maxTitleW < 130 ? "航迹编辑器" : "子夜航迹 · 赛季编辑器", maxTitleW);
        LobbySubscreenRenderer.header(g, font, panelX + 1, panelY + 1, panelW - 2, adminTitle, null);
        if (tagX > panelX + 90) {
            g.drawString(font, editTag, tagX, panelY + 11, SRETheme.MUTED, false);
        }

        drawBtn(g, closeX, panelY + 5, 20, 20, "X", SRETheme.SIGNAL, true, mouseX, mouseY, this::onClose);

        if (panelW < SPLIT_PANEL_WIDTH) {
            drawBtn(g, closeX - 58, panelY + 5, 54, 20, seasonsOnly ? "返回编辑" : "赛季列表",
                    SRETheme.GOLD, true, mouseX, mouseY, () -> {
                        if (!seasonsOnly) syncInputsToDraft();
                        seasonsOnly = !seasonsOnly;
                        rebuildWidgetsForTab();
                    });
        }
        if (panelW >= SPLIT_PANEL_WIDTH || seasonsOnly) renderLeftSeasonSidebar(g, mouseX, mouseY);
        if (!seasonsOnly) {
            renderSubTabs(g, mouseX, mouseY);
            renderEditorTab(g, mouseX, mouseY);
        }
        renderBottomStatus(g, mouseX, mouseY);
        super.render(g, mouseX, mouseY, partialTick);
        if (isPickerOpen()) picker.render(g, font, width, height, mouseX, mouseY, partialTick);
    }

    private void renderEditorTab(GuiGraphics g, int mouseX, int mouseY) {
        switch (subTab) {
            case SUB_BASIC -> renderBasicTab(g, mouseX, mouseY);
            case SUB_TIERS -> renderTiersAndBranchTab(g, mouseX, mouseY);
            case SUB_QUESTS -> renderQuestsTab(g, mouseX, mouseY);
            case SUB_SHOP -> renderExchangeShopEditorTab(g, mouseX, mouseY);
            case SUB_OPS -> renderPlayerOpsTab(g, mouseX, mouseY);
            default -> {
            }
        }
    }

    private void renderSubTabs(GuiGraphics g, int mx, int my) {
        int y = panelY + 34;
        String[] tabs = rightW >= 460
                ? new String[]{"1.基础防刷", "2.轨程与道岔", "3.任务周常", "4.赛季兑换阁", "5.玩家运营"}
                : new String[]{"基础", "轨程", "任务", "兑换阁", "运营"};
        int saveW = rightW >= 460 ? 98 : 74;
        int avail = rightW - saveW - 6;
        int gap = 3;
        int w = (avail - gap * 4) / 5;
        for (int i = 0; i < tabs.length; i++) {
            final int idx = i;
            int tx = rightX + i * (w + gap);
            boolean active = subTab == i;
            drawBtn(g, tx, y, w, 20, tabs[i], active ? 0xFFF4C95D : SRETheme.BORDER, true, mx, my, () -> {
                syncInputsToDraft();
                playClick();
                subTab = idx;
                listScroll = 0;
                rebuildWidgetsForTab();
            });
        }
        drawBtn(g, rightX + rightW - saveW, y, saveW, 20,
                rightW >= 460 ? "校验并保存赛季" : "校验保存", 0xFF5CE09A, true, mx, my, this::saveCurrentSeason);
        UiSurface.brassRailDivider(g, rightX, y + 23, rightW, SRETheme.GOLD, 0.55F);
    }

    private void renderLeftSeasonSidebar(GuiGraphics g, int mx, int my) {
        int x = panelX + 6;
        int y = panelY + 34;
        int w = leftW;
        int botY = sidebarBotY();
        int h = Math.max(100, botY - y);
        UiSurface.card(g, x, y, w, h, SRETheme.OBSIDIAN_DEEP, SRETheme.BORDER, UiSurface.RADIUS_ROW);
        g.drawString(font, "全部赛季列表", x + 6, y + 5, SRETheme.GILT, false);

        int bh = sidebarBtnH();
        int inputY = sidebarInputY();
        List<BattlePassSeasonConfig.SeasonSummary> list = snapshot.summaries();
        int listY = y + 18;
        int listH = Math.max(26, (inputY - 4) - listY);
        int rowH = listH >= 64 ? 28 : 22;
        int visible = Math.max(1, listH / (rowH + 2));
        seasonListScroll = Math.max(0, Math.min(Math.max(0, list.size() - visible), seasonListScroll));

        for (int i = 0; i < visible; i++) {
            int idx = seasonListScroll + i;
            if (idx >= list.size()) break;
            BattlePassSeasonConfig.SeasonSummary s = list.get(idx);
            int ry = listY + i * (rowH + 2);
            if (ry + rowH > inputY - 2) break;
            boolean selected = s.seasonId().equals(draftSeason.seasonId);
            boolean hov = !isPickerOpen() && mx >= x + 4 && mx < x + w - 4 && my >= ry && my < ry + rowH;
            UiSurface.controlCard(g, x + 4, ry, w - 8, rowH, hov ? 0.9F : 0.0F, selected, true,
                    s.active() ? 0xFFF4C95D : SRETheme.BORDER, 1.0F);
            String top = (s.active() ? "[当前]" : "") + s.seasonId();
            g.drawString(font, font.plainSubstrByWidth(top, w - 14), x + 7, ry + 3,
                    s.active() ? 0xFFF4C95D : SRETheme.IVORY, false);
            if (rowH >= 26) {
                g.drawString(font, font.plainSubstrByWidth(s.title() + "(" + s.maxLevel() + "级)", w - 14),
                        x + 7, ry + 14, SRETheme.MUTED, false);
            }
            if (!isPickerOpen()) {
                hitBoxes.add(new HitBox(x + 4, ry, w - 8, rowH, () -> {
                    playClick();
                    BattlePassClientCache.sendAdminAction(PassAdminActionC2SPayload.ACT_SELECT_SEASON, s.seasonId(), "", "");
                }));
            }
        }

        int y4 = sidebarBtn4Y();
        int y3 = y4 - bh - 2;
        int y2 = y3 - bh - 2;
        int y1 = y2 - bh - 2;
        int halfW = (w - 10) / 2;
        drawBtn(g, x + 4, y1, w - 8, bh, w >= 126 ? "一键生成50级骨架" : "生成50级骨架", 0xFFF4C95D, true, mx, my, () -> {
            playClick();
            String id = val(newSeasonIdBox);
            if (id.isEmpty()) { setLocalError("请先填写新赛季 ID"); return; }
            BattlePassClientCache.sendAdminAction(PassAdminActionC2SPayload.ACT_GENERATE_50, id, "", "");
        });
        drawBtn(g, x + 4, y2, w - 8, bh, w >= 126 ? "复制选中赛季为新期" : "复制为新期", 0xFF68B6E8, true, mx, my, () -> {
            playClick();
            String id = val(newSeasonIdBox);
            if (id.isEmpty()) { setLocalError("请先填写目标新赛季 ID"); return; }
            BattlePassClientCache.sendAdminAction(PassAdminActionC2SPayload.ACT_CLONE_SEASON, draftSeason.seasonId, id, "");
        });
        drawBtn(g, x + 4, y3, halfW, bh, "建空白", SRETheme.BORDER, true, mx, my, () -> {
            playClick();
            String id = val(newSeasonIdBox);
            if (id.isEmpty()) { setLocalError("请先填写新赛季 ID"); return; }
            BattlePassClientCache.sendAdminAction(PassAdminActionC2SPayload.ACT_CREATE_BLANK, id, "", "");
        });
        drawBtn(g, x + 6 + halfW, y3, w - 10 - halfW, bh, "设为当前", 0xFF5CE09A, true, mx, my, () -> {
            playClick();
            BattlePassClientCache.sendAdminAction(PassAdminActionC2SPayload.ACT_SWITCH_ACTIVE, draftSeason.seasonId, "", "");
        });
        drawBtn(g, x + 4, y4, w - 8, bh, w >= 126 ? "重载硬盘 JSON 配置" : "重载硬盘配置", SRETheme.GOLD, true, mx, my, () -> {
            playClick();
            BattlePassClientCache.sendAdminAction(PassAdminActionC2SPayload.ACT_RELOAD_DISK, "", "", "");
        });
    }

    // =========================================================================
    // 子页 1：基础与防刷
    // =========================================================================

    private void renderBasicTab(GuiGraphics g, int mx, int my) {
        int colW = (rightW - 10) / 2;
        int x1 = rightX;
        int x2 = rightX + colW + 10;
        int y = bodyY;
        int step = basicRowStep();
        int boxH = Math.min(16, step - 3);
        int fy = y + 15;
        int textOff = Math.max(2, (boxH - 8) / 2);

        g.drawString(font, font.plainSubstrByWidth("赛季基础参数（" + draftSeason.seasonId + "）", colW),
                x1, y + 3, 0xFFF4C95D, false);
        g.drawString(font, "标题", x1, fy + textOff, SRETheme.IVORY, false);
        g.drawString(font, "副标", x1, fy + step + textOff, SRETheme.IVORY, false);
        g.drawString(font, "主题色", x1, fy + step * 2 + textOff, SRETheme.IVORY, false);
        g.drawString(font, "开始日", x1, fy + step * 3 + textOff, SRETheme.IVORY, false);
        g.drawString(font, "结束日", x1, fy + step * 4 + textOff, SRETheme.IVORY, false);

        int half1 = (colW - 4) / 2;
        g.drawString(font, "总级数", x1, fy + step * 5 + textOff, SRETheme.IVORY, false);
        g.drawString(font, "每级XP", x1 + half1 + 4, fy + step * 5 + textOff, SRETheme.IVORY, false);
        g.drawString(font, "鎏金券", x1, fy + step * 6 + textOff, SRETheme.IVORY, false);
        g.drawString(font, "循环XP", x1 + half1 + 4, fy + step * 6 + textOff, SRETheme.IVORY, false);
        g.drawString(font, "循环轮", x1, fy + step * 7 + textOff, SRETheme.IVORY, false);

        int ovBoxW = Math.max(34, Math.min(46, colW / 4));
        int ovBtnX = x1 + 42 + ovBoxW + 4;
        int ovBtnW = x1 + colW - ovBtnX;
        drawBtn(g, ovBtnX, fy + step * 7, ovBtnW, boxH + 1,
                draftSeason.overflow.enabled ? "循环：开" : "循环：关",
                draftSeason.overflow.enabled ? 0xFF5CE09A : SRETheme.BORDER, true, mx, my, () -> {
                    playClick();
                    draftSeason.overflow.enabled = !draftSeason.overflow.enabled;
                });

        g.drawString(font, font.plainSubstrByWidth("全局开关、防刷与密约设置", colW), x2, y + 3, 0xFF7CAEE8, false);
        int togW = (colW - 4) / 2;
        drawBtn(g, x2, fy, togW, boxH + 1,
                draftGlobal.enabled ? "总开关：开" : "总开关：关",
                draftGlobal.enabled ? 0xFF5CE09A : SRETheme.SIGNAL, true, mx, my, () -> {
                    playClick();
                    draftGlobal.enabled = !draftGlobal.enabled;
                });
        drawBtn(g, x2 + togW + 4, fy, colW - togW - 4, boxH + 1,
                draftGlobal.autoSeasonSwitch ? "自动切期：开" : "自动切期：关",
                draftGlobal.autoSeasonSwitch ? 0xFFF4C95D : SRETheme.BORDER, true, mx, my, () -> {
                    playClick();
                    draftGlobal.autoSeasonSwitch = !draftGlobal.autoSeasonSwitch;
                });

        int lbl2 = Math.min(68, Math.max(46, colW / 2 - 12));
        g.drawString(font, font.plainSubstrByWidth("最低人数", lbl2 - 2), x2, fy + step + textOff, SRETheme.IVORY, false);
        g.drawString(font, font.plainSubstrByWidth("最低时长(s)", lbl2 - 2), x2, fy + step * 2 + textOff, SRETheme.IVORY, false);
        g.drawString(font, font.plainSubstrByWidth("日XP上限", lbl2 - 2), x2, fy + step * 3 + textOff, SRETheme.IVORY, false);
        g.drawString(font, font.plainSubstrByWidth("周MVP上限", lbl2 - 2), x2, fy + step * 4 + textOff, SRETheme.IVORY, false);
        int half2 = (colW - 4) / 2;
        g.drawString(font, "单MVP", x2, fy + step * 5 + textOff, SRETheme.IVORY, false);
        g.drawString(font, "日密约", x2 + half2 + 4, fy + step * 5 + textOff, 0xFFE05A5A, false);
        g.drawString(font, font.plainSubstrByWidth("迷雾暴击%", lbl2 - 2), x2, fy + step * 6 + textOff, 0xFFC882F5, false);

        int saveGlobalY = Math.min(bodyY + bodyH - 18, fy + step * 7);
        int saveGlobalH = Math.max(15, Math.min(20, (bodyY + bodyH) - saveGlobalY));
        drawBtn(g, x2, saveGlobalY, colW, saveGlobalH, "保存全局规则与防刷参数", 0xFF7CAEE8, true, mx, my, this::saveGlobalConfig);
    }

    // =========================================================================
    // 子页 2：双轨与道岔奖励表（全面零代码图标货架点选上架！）
    // =========================================================================

    private void renderTiersAndBranchTab(GuiGraphics g, int mx, int my) {
        int y = bodyY;
        editLevel = Math.max(1, Math.min(draftSeason.maxLevel, editLevel));
        BattlePassSeasonConfig.TierConfig tier = draftSeason.getTier(editLevel);
        if (tier == null) return;

        boolean compactTop = rightW < 410;
        int jumpW = compactTop ? 22 : 26;
        int arrowW = compactTop ? 18 : 22;
        int lvBoxW = compactTop ? 62 : 76;
        int gap = 3;
        int cx = rightX;
        drawBtn(g, cx, y, jumpW, 19, "-5", SRETheme.BORDER, editLevel > 1, mx, my,
                () -> { playClick(); editLevel = Math.max(1, editLevel - 5); });
        cx += jumpW + gap;
        drawBtn(g, cx, y, arrowW, 19, "<", SRETheme.GOLD, editLevel > 1, mx, my,
                () -> { playClick(); editLevel = Math.max(1, editLevel - 1); });
        cx += arrowW + gap;
        UiSurface.card(g, cx, y, lvBoxW, 19, SRETheme.OBSIDIAN_DEEP, 0xFFF4C95D, UiSurface.RADIUS_ROW);
        g.drawCenteredString(font, "Lv." + editLevel + "/" + draftSeason.maxLevel, cx + lvBoxW / 2, y + 6, 0xFFF4C95D);
        cx += lvBoxW + gap;
        drawBtn(g, cx, y, arrowW, 19, ">", SRETheme.GOLD, editLevel < draftSeason.maxLevel, mx, my,
                () -> { playClick(); editLevel = Math.min(draftSeason.maxLevel, editLevel + 1); });
        cx += arrowW + gap;
        drawBtn(g, cx, y, jumpW, 19, "+5", SRETheme.BORDER, editLevel < draftSeason.maxLevel, mx, my,
                () -> { playClick(); editLevel = Math.min(draftSeason.maxLevel, editLevel + 5); });
        cx += jumpW + 5;

        int remW = Math.max(80, (rightX + rightW) - cx);
        int msW = Math.min(76, (remW - gap) * 42 / 100);
        int dosW = Math.min(110, remW - gap - msW);
        drawBtn(g, cx, y, msW, 19, tier.milestone ? "里程碑：是" : "里程碑：否",
                tier.milestone ? 0xFFF4C95D : SRETheme.BORDER, true, mx, my, () -> {
                    playClick();
                    tier.milestone = !tier.milestone;
                });
        drawBtn(g, cx + msW + gap, y, dosW, 19,
                dosW >= 92 ? (tier.sealedDossier ? "密室火漆案卷：是" : "密室火漆案卷：否")
                        : (tier.sealedDossier ? "火漆案卷：是" : "火漆案卷：否"),
                tier.sealedDossier ? 0xFFE05A5A : SRETheme.BORDER, true, mx, my, () -> {
                    playClick();
                    tier.sealedDossier = !tier.sealedDossier;
                });

        // 中部左右两列：免费轨与进阶轨
        int brH = bodyH >= 240 ? 92 : (bodyH >= 185 ? 74 : 60);
        int midY = y + 23;
        int midH = Math.max(54, bodyH - 23 - brH - 5);
        int colW = (rightW - 8) / 2;

        renderIconRewardColumn(g, rightX, midY, colW, midH,
                "Lv." + editLevel + " 免费车票", tier.free, freeScroll, SRETheme.GOLD, mx, my);
        renderIconRewardColumn(g, rightX + colW + 8, midY, colW, midH,
                "Lv." + editLevel + " 鎏金车票", tier.premium, premiumScroll, 0xFFF4C95D, mx, my);

        // 底部：当前车段的三线道岔附加礼
        int segIdx = BattlePassSeasonConfig.segmentOfLevel(editLevel);
        BattlePassSeasonConfig.SegmentBranchConfig segCfg = draftSeason.getSegmentBranch(segIdx);
        int brY = midY + midH + 5;
        int actualBrH = Math.max(46, (bodyY + bodyH) - brY);
        UiSurface.card(g, rightX, brY, rightW, actualBrH, 0xCC13101D, 0x886E5835, UiSurface.RADIUS_ROW);
        g.drawString(font, font.plainSubstrByWidth("本车段道岔支线礼 · " + segCfg.carriageName + "（点击图标移除）", rightW - 14),
                rightX + 7, brY + 4, 0xFFFFF4CC, false);

        int bColW = (rightW - 20) / 3;
        int slotH = Math.max(26, actualBrH - 19);
        renderMiniBranchSlot(g, rightX + 5, brY + 16, bColW, slotH, "暗影快线",
                segCfg.shadowBonus, shadowScroll, BattlePassSeasonConfig.branchColor(BattlePassSeasonConfig.BRANCH_SHADOW), mx, my);
        renderMiniBranchSlot(g, rightX + 10 + bColW, brY + 16, bColW, slotH, "守夜专线",
                segCfg.vigilBonus, vigilScroll, BattlePassSeasonConfig.branchColor(BattlePassSeasonConfig.BRANCH_VIGIL), mx, my);
        renderMiniBranchSlot(g, rightX + 15 + bColW * 2, brY + 16, rightW - 20 - bColW * 2, slotH, "迷雾支线",
                segCfg.mistBonus, mistScroll, BattlePassSeasonConfig.branchColor(BattlePassSeasonConfig.BRANCH_MIST), mx, my);
    }

    private void renderIconRewardColumn(GuiGraphics g, int x, int y, int w, int h, String title,
                                        List<PassReward> list, RewardScroll scroll, int accent, int mx, int my) {
        UiSurface.card(g, x, y, w, h, SRETheme.OBSIDIAN_DEEP, accent, UiSurface.RADIUS_ROW);
        int addW = w >= 200 ? 86 : 54;
        String addLabel = w >= 200 ? "+ 图标货架添加" : "+ 加物";
        g.drawString(font, font.plainSubstrByWidth(title + "(" + list.size() + ")", Math.max(36, w - addW - 14)),
                x + 6, y + 6, accent, false);
        drawBtn(g, x + w - addW - 4, y + 3, addW, 16, addLabel, 0xFF5CE09A, true, mx, my, () -> {
            playClick();
            picker.open("添加到 " + title, snapshot.catalog(), rw -> {
                list.add(rw);
                setLocalOk("已上架至 " + title + "：" + PassRewardIconRenderer.friendlyName(rw, snapshot.catalog()));
            });
        });

        int ry = y + 22;
        int visible = (h - 24) / 22;
        int first = scroll.start(list, visible, x, y, w, h);
        for (int i = first; i < Math.min(list.size(), first + visible); i++) {
            final int idx = i;
            PassReward r = list.get(i);
            UiSurface.card(g, x + 5, ry, w - 10, 20, SRETheme.CARD_BG, SRETheme.CARD_BORDER, UiSurface.RADIUS_ROW);
            PassRewardIconRenderer.drawIcon(g, font, r, x + 7, ry + 2, 16, false);
            String label = PassRewardIconRenderer.friendlyName(r, snapshot.catalog());
            g.drawString(font, font.plainSubstrByWidth(label, Math.max(24, w - 62)), x + 26, ry + 6,
                    PassRewardIconRenderer.qualityAccent(r), false);
            drawBtn(g, x + w - 31, ry + 2, 24, 16, "删", SRETheme.SIGNAL, true, mx, my, () -> {
                playClick();
                list.remove(idx);
            });
            ry += 22;
        }
        if (list.isEmpty()) {
            g.drawCenteredString(font, font.plainSubstrByWidth("暂无奖励 · 点右上角添加", w - 12),
                    x + w / 2, y + h / 2, SRETheme.MUTED);
        }
    }

    private void renderMiniBranchSlot(GuiGraphics g, int x, int y, int w, int h, String name,
                                      List<PassReward> list, RewardScroll scroll, int accent, int mx, int my) {
        UiSurface.card(g, x, y, w, h, SRETheme.CARD_BG, accent, UiSurface.RADIUS_ROW);
        int addW = w >= 100 ? 36 : 28;
        g.drawString(font, font.plainSubstrByWidth(name, Math.max(24, w - addW - 10)), x + 5, y + 4, accent, false);
        drawBtn(g, x + w - addW - 3, y + 2, addW, 14, w >= 100 ? "+加物" : "+", 0xFF5CE09A, true, mx, my, () -> {
            playClick();
            picker.open("添加道岔礼：" + name, snapshot.catalog(), rw -> {
                list.add(rw);
                setLocalOk("已添加到 " + name + "：" + PassRewardIconRenderer.friendlyName(rw, snapshot.catalog()));
            });
        });

        int iconSize = h >= 44 ? 18 : 14;
        int ix = x + 5;
        int iy = y + 18;
        int visible = (w - 5) / (iconSize + 4);
        int first = scroll.start(list, visible, x, y, w, h);
        for (int i = first; i < Math.min(list.size(), first + visible); i++) {
            final int idx = i;
            PassReward r = list.get(i);
            PassRewardIconRenderer.drawIcon(g, font, r, ix, iy, iconSize, h >= 44);
            boolean hov = !isPickerOpen() && mx >= ix && mx < ix + iconSize && my >= iy && my < iy + iconSize;
            if (hov) {
                g.renderOutline(ix - 1, iy - 1, iconSize + 2, iconSize + 2, SRETheme.SIGNAL);
                statusText = "点击图标移除：" + PassRewardIconRenderer.friendlyName(r, snapshot.catalog());
                statusError = false;
            }
            if (!isPickerOpen()) {
                hitBoxes.add(new HitBox(ix, iy, iconSize, iconSize, () -> {
                    playClick();
                    list.remove(idx);
                }));
            }
            ix += iconSize + 4;
        }
        if (list.isEmpty()) {
            g.drawString(font, "无支线礼", x + 5, iy + 3, SRETheme.MUTED, false);
        } else if (h >= 54) {
            g.drawString(font, font.plainSubstrByWidth("点击图标可移除", w - 10), x + 5, y + h - 11, SRETheme.MUTED, false);
        }
    }

    // =========================================================================
    // 子页 3：任务与周常活跃里程碑
    // =========================================================================

    private void renderQuestsTab(GuiGraphics g, int mx, int my) {
        int y = bodyY;
        int wmAvail = rightW >= 440 ? (rightW - 182) : rightW;
        int wmBox1 = Math.max(28, Math.min(34, (wmAvail - 130) / 3));
        int wmBox2 = Math.max(36, Math.min(44, (wmAvail - 130) / 3));
        g.drawString(font, "周常达标", rightX, y + 4, 0xFFF4C95D, false);
        g.drawString(font, "XP", rightX + 56 + wmBox1 + 6, y + 4, SRETheme.IVORY, false);
        g.drawString(font, "券", rightX + 56 + wmBox1 + 26 + wmBox2 + 6, y + 4, 0xFFF4C95D, false);

        String[] poolNames = {"每日池", "每周池", "赛季挑战"};
        int listY;
        if (rightW >= 440) {
            int pBtnW = 56;
            int pStartX = rightX + rightW - (pBtnW * 3 + 6);
            for (int i = 0; i < 3; i++) {
                final int idx = i;
                drawBtn(g, pStartX + i * (pBtnW + 3), y, pBtnW, 17, poolNames[i],
                        questPoolKind == i ? 0xFFF4C95D : SRETheme.BORDER, true, mx, my, () -> {
                            playClick();
                            questPoolKind = idx;
                            listScroll = 0;
                        });
            }
            listY = y + 21;
        } else {
            int pBtnW = (rightW - 6) / 3;
            for (int i = 0; i < 3; i++) {
                final int idx = i;
                drawBtn(g, rightX + i * (pBtnW + 3), y + 19, pBtnW, 16, poolNames[i],
                        questPoolKind == i ? 0xFFF4C95D : SRETheme.BORDER, true, mx, my, () -> {
                            playClick();
                            questPoolKind = idx;
                            listScroll = 0;
                        });
            }
            listY = y + 38;
        }

        int fH = questFormH();
        int formY = bodyY + bodyH - fH;
        List<BattlePassSeasonConfig.QuestTemplate> pool = currentQuestPool();
        int listH = Math.max(28, (formY - 4) - listY);
        int rowH = 20;
        int visible = Math.max(1, (listH - 6) / (rowH + 2));
        listScroll = Math.max(0, Math.min(Math.max(0, pool.size() - visible), listScroll));

        UiSurface.card(g, rightX, listY, rightW, listH, SRETheme.OBSIDIAN_DEEP, SRETheme.BORDER, UiSurface.RADIUS_ROW);
        for (int i = 0; i < visible; i++) {
            int idx = listScroll + i;
            if (idx >= pool.size()) break;
            BattlePassSeasonConfig.QuestTemplate q = pool.get(idx);
            int ry = listY + 3 + i * (rowH + 2);
            if (ry + rowH > listY + listH - 2) break;
            UiSurface.card(g, rightX + 4, ry, rightW - 8, rowH, SRETheme.CARD_BG, SRETheme.CARD_BORDER, UiSurface.RADIUS_ROW);
            String summary = q.title + " [" + BattlePassSeasonConfig.objectiveChineseName(q.objectiveType)
                    + " x" + q.target + "] +" + q.rewardXp + "XP"
                    + (q.rewardVouchers > 0 ? (" +" + q.rewardVouchers + "券") : "")
                    + (q.rewardCoins > 0 ? (" +" + q.rewardCoins + "金") : "");
            g.drawString(font, font.plainSubstrByWidth(summary, rightW - 50), rightX + 9, ry + 6, SRETheme.IVORY, false);
            drawBtn(g, rightX + rightW - 36, ry + 2, 28, 16, "删", SRETheme.SIGNAL, true, mx, my, () -> {
                playClick();
                pool.remove(idx);
            });
        }

        int rowStep = fH >= 80 ? 20 : 17;
        int boxH = Math.min(16, rowStep - 3);
        int tOff = Math.max(2, (boxH - 8) / 2);
        int col = (rightW - 8) / 3;
        g.drawString(font, "ID", rightX, formY + 2 + tOff, SRETheme.IVORY, false);
        g.drawString(font, "标题", rightX + col + 4, formY + 2 + tOff, SRETheme.IVORY, false);
        g.drawString(font, "子键", rightX + (col + 4) * 2, formY + 2 + tOff, SRETheme.IVORY, false);
        g.drawString(font, "说明", rightX, formY + 2 + rowStep + tOff, SRETheme.IVORY, false);

        int slotW = (rightW - 12) / 4;
        g.drawString(font, "目标", rightX, formY + 2 + rowStep * 2 + tOff, SRETheme.IVORY, false);
        g.drawString(font, "XP", rightX + (slotW + 4), formY + 2 + rowStep * 2 + tOff, SRETheme.IVORY, false);
        g.drawString(font, "券", rightX + (slotW + 4) * 2, formY + 2 + rowStep * 2 + tOff, 0xFFF4C95D, false);
        g.drawString(font, "金", rightX + (slotW + 4) * 3, formY + 2 + rowStep * 2 + tOff, SRETheme.IVORY, false);

        int typeBtnW = Math.min(132, Math.max(84, rightW / 3));
        String obj = BattlePassSeasonConfig.ALL_OBJECTIVES.get(questObjIdx % BattlePassSeasonConfig.ALL_OBJECTIVES.size());
        drawBtn(g, rightX + rightW - typeBtnW, formY + 2 + rowStep, typeBtnW, boxH + 1,
                "目标:" + BattlePassSeasonConfig.objectiveChineseName(obj), 0xFF68B6E8, true, mx, my, () -> {
                    playClick();
                    questObjIdx = (questObjIdx + 1) % BattlePassSeasonConfig.ALL_OBJECTIVES.size();
                });

        int addBtnY = formY + 2 + rowStep * 3;
        int addBtnH = Math.max(15, Math.min(19, (bodyY + bodyH) - addBtnY));
        drawBtn(g, rightX, addBtnY, Math.min(136, rightW), addBtnH, "+ 添加至当前任务池", 0xFF5CE09A, true, mx, my, () -> {
            BattlePassSeasonConfig.QuestTemplate tpl = new BattlePassSeasonConfig.QuestTemplate(
                    val(qIdBox), val(qTitleBox), val(qDescBox), obj, val(qKeyBox),
                    parseInt(qTargetBox, 1), parseInt(qXpBox, 200),
                    parseInt(qVoucherBox, 0), parseInt(qCoinBox, 0));
            tpl.normalized();
            pool.add(tpl);
            playClick();
            setLocalOk("已添加任务「" + tpl.title + "」（请点右上角保存赛季）");
        });
    }

    // =========================================================================
    // 子页 4：独立赛季兑换阁管理台（点击已上架商品全编辑 + 零代码图标礼包！）
    // =========================================================================

    private void renderExchangeShopEditorTab(GuiGraphics g, int mx, int my) {
        int splitW = shopSplitW();
        int leftX = rightX;
        int exX = rightX + splitW + 8;
        int exW = rightW - splitW - 8;

        // ── 左半屏：全部已上架商品货架列表 ──
        UiSurface.card(g, leftX, bodyY, splitW, bodyH, SRETheme.OBSIDIAN_DEEP, SRETheme.GOLD, UiSurface.RADIUS_ROW);
        int newBtnW = splitW >= 180 ? 68 : 48;
        g.drawString(font, font.plainSubstrByWidth("已上架 (" + draftSeason.exchangeShop.size() + ")", splitW - newBtnW - 12),
                leftX + 6, bodyY + 6, 0xFFF4C95D, false);
        drawBtn(g, leftX + splitW - newBtnW - 4, bodyY + 3, newBtnW, 16, splitW >= 180 ? "+ 新建商品" : "+新建",
                0xFF5CE09A, true, mx, my, () -> {
                    syncOfferInputsToSelected();
                    BattlePassSeasonConfig.ExchangeOffer created = new BattlePassSeasonConfig.ExchangeOffer();
                    created.id = "ex_offer_" + (draftSeason.exchangeShop.size() + 1);
                    created.name = "新兑换商品 #" + (draftSeason.exchangeShop.size() + 1);
                    created.description = "在右侧添加图标物品并修改价格";
                    created.costVouchers = 100;
                    created.limitPerPlayer = 1;
                    created.rewards.add(PassReward.draw(2));
                    created.normalized();
                    draftSeason.exchangeShop.add(created);
                    selectedOfferIdx = draftSeason.exchangeShop.size() - 1;
                    playClick();
                    rebuildWidgetsForTab();
                    setLocalOk("已新建商品，请在右侧点「+ 图标货架添加」自由拼装礼包");
                });

        List<BattlePassSeasonConfig.ExchangeOffer> offers = draftSeason.exchangeShop;
        int rowH = 36;
        int visible = Math.max(1, (bodyH - 25) / (rowH + 3));
        listScroll = Math.max(0, Math.min(Math.max(0, offers.size() - visible), listScroll));

        boolean tightList = splitW < 175;
        int opColW = tightList ? 47 : 66;
        for (int i = 0; i < visible; i++) {
            int idx = listScroll + i;
            if (idx >= offers.size()) break;
            BattlePassSeasonConfig.ExchangeOffer o = offers.get(idx);
            int ry = bodyY + 23 + i * (rowH + 3);
            if (ry + rowH > bodyY + bodyH - 3) break;
            boolean sel = idx == selectedOfferIdx;
            boolean hov = !isPickerOpen() && mx >= leftX + 4 && mx < leftX + splitW - 4 && my >= ry && my < ry + rowH;
            UiSurface.controlCard(g, leftX + 4, ry, splitW - 8, rowH, hov ? 0.9F : 0.0F, sel, true,
                    sel ? 0xFFF4C95D : SRETheme.CARD_BORDER, 1.0F);

            if (!o.rewards.isEmpty()) {
                PassRewardIconRenderer.drawIcon(g, font, o.rewards.get(0), leftX + 7, ry + 8, 20, false);
            }
            int tx = leftX + 31;
            int bx = leftX + splitW - opColW - 5;
            int tw = Math.max(24, bx - tx - 4);
            g.drawString(font, font.plainSubstrByWidth(o.name, tw), tx, ry + 5, sel ? 0xFFFFF4CC : SRETheme.IVORY, false);
            String meta = o.costVouchers + "券·" + o.rewards.size() + "件";
            g.drawString(font, font.plainSubstrByWidth(meta, tw), tx, ry + 18, 0xFFF4C95D, false);

            // 点击卡片主体载入编辑
            if (!isPickerOpen()) {
                hitBoxes.add(new HitBox(leftX + 4, ry, Math.max(20, bx - (leftX + 4) - 2), rowH, () -> {
                    if (selectedOfferIdx != idx) {
                        syncOfferInputsToSelected();
                        selectedOfferIdx = idx;
                        playClick();
                        rebuildWidgetsForTab();
                    }
                }));
            }

            int mvW = tightList ? 14 : 16;
            int actW = tightList ? 16 : 28;
            drawBtn(g, bx, ry + 2, mvW, 15, "^", SRETheme.BORDER, idx > 0, mx, my, () -> {
                syncOfferInputsToSelected();
                var tmp = offers.get(idx - 1);
                offers.set(idx - 1, offers.get(idx));
                offers.set(idx, tmp);
                selectedOfferIdx = idx - 1;
                playClick();
                rebuildWidgetsForTab();
            });
            drawBtn(g, bx + mvW + 1, ry + 2, mvW, 15, "v", SRETheme.BORDER, idx < offers.size() - 1, mx, my, () -> {
                syncOfferInputsToSelected();
                var tmp = offers.get(idx + 1);
                offers.set(idx + 1, offers.get(idx));
                offers.set(idx, tmp);
                selectedOfferIdx = idx + 1;
                playClick();
                rebuildWidgetsForTab();
            });
            drawBtn(g, bx + mvW * 2 + 3, ry + 2, actW, 15, tightList ? "复" : "复制", 0xFF68B6E8, true, mx, my, () -> {
                syncOfferInputsToSelected();
                BattlePassSeasonConfig.ExchangeOffer dup = GSON.fromJson(GSON.toJson(o), BattlePassSeasonConfig.ExchangeOffer.class);
                dup.id = o.id + "_copy";
                dup.name = o.name + "(副本)";
                offers.add(idx + 1, dup.normalized());
                selectedOfferIdx = idx + 1;
                playClick();
                rebuildWidgetsForTab();
            });
            drawBtn(g, bx + mvW * 2 + 3, ry + 19, actW, 15, tightList ? "删" : "删除", SRETheme.SIGNAL, true, mx, my, () -> {
                offers.remove(idx);
                selectedOfferIdx = offers.isEmpty() ? -1 : Math.min(idx, offers.size() - 1);
                playClick();
                rebuildWidgetsForTab();
            });
        }

        // ── 右半屏：选中商品完整编辑区 + 多奖励图标礼包编辑器 ──
        UiSurface.card(g, exX, bodyY, exW, bodyH, SRETheme.OBSIDIAN_DEEP, 0xFFF4C95D, UiSurface.RADIUS_ROW);
        BattlePassSeasonConfig.ExchangeOffer cur = currentOffer();
        if (cur == null) {
            g.drawCenteredString(font, font.plainSubstrByWidth("点击左侧商品编辑，或点「+新建」", exW - 14),
                    exX + exW / 2, bodyY + bodyH / 2, SRETheme.MUTED);
            return;
        }

        g.drawString(font, font.plainSubstrByWidth("正在编辑商品 #" + (selectedOfferIdx + 1) + "（修改后点下方应用）", exW - 14),
                exX + 7, bodyY + 5, 0xFFF4C95D, false);

        int step = shopRowStep();
        int boxH = Math.min(16, step - 3);
        int tOff = Math.max(2, (boxH - 8) / 2);
        int fy = bodyY + 19;
        g.drawString(font, "ID", exX + 7, fy + tOff, SRETheme.IVORY, false);
        g.drawString(font, "名称", exX + 7, fy + step + tOff, SRETheme.IVORY, false);
        g.drawString(font, "描述", exX + 7, fy + step * 2 + tOff, SRETheme.IVORY, false);

        int innerW = exW - 14;
        int slotW = (innerW - 8) / 3;
        g.drawString(font, "券", exX + 7, fy + step * 3 + tOff, 0xFFF4C95D, false);
        g.drawString(font, slotW < 62 ? "限" : "限购", exX + 7 + (slotW + 4), fy + step * 3 + tOff, SRETheme.IVORY, false);
        g.drawString(font, slotW < 62 ? "级" : "需Lv", exX + 7 + (slotW + 4) * 2, fy + step * 3 + tOff, SRETheme.IVORY, false);

        int btnRowY = fy + step * 4 + 1;
        int b1W = Math.min(118, (innerW - 4) * 45 / 100);
        int b2W = innerW - 4 - b1W;
        drawBtn(g, exX + 7, btnRowY, b1W, 17,
                b1W >= 100 ? (offerRequirePremium ? "需鎏金航迹：是" : "需鎏金航迹：否")
                        : (offerRequirePremium ? "鎏金：是" : "鎏金：否"),
                offerRequirePremium ? 0xFFF4C95D : SRETheme.BORDER, true, mx, my, () -> {
                    playClick();
                    offerRequirePremium = !offerRequirePremium;
                    cur.requirePremium = offerRequirePremium;
                });

        drawBtn(g, exX + 7 + b1W + 4, btnRowY, b2W, 17,
                b2W >= 112 ? "+ 图标货架添加物品" : "+ 加礼包物品", 0xFF5CE09A, true, mx, my, () -> {
                    syncOfferInputsToSelected();
                    playClick();
                    picker.open("添加物品到兑换阁商品：" + cur.name, snapshot.catalog(), rw -> {
                        cur.rewards.add(rw);
                        setLocalOk("已添加至商品礼包：" + PassRewardIconRenderer.friendlyName(rw, snapshot.catalog()));
                    });
                });

        // 多奖励礼包图标区
        int applyH = 18;
        int applyY = bodyY + bodyH - applyH - 4;
        int packY = btnRowY + 21;
        int packH = applyY - packY - 3;
        UiSurface.card(g, exX + 7, packY, exW - 14, packH, SRETheme.CARD_BG, SRETheme.CARD_BORDER, UiSurface.RADIUS_ROW);
        int itemRowH = packH >= 60 ? 19 : 16;
        boolean showHeading = packH >= 36;
        int inset = showHeading ? 16 : 1;
        int visibleItems = (packH - inset) / (itemRowH + 2);
        int first = packScroll.start(cur.rewards, visibleItems, exX + 7, packY, exW - 14, packH);
        if (showHeading) {
            String label = "礼包物品 (" + cur.rewards.size() + " 件，右侧按钮可移除)";
            g.drawString(font, font.plainSubstrByWidth(label, exW - 24), exX + 12, packY + 4, SRETheme.GILT, false);
        }
        int iy = packY + inset;
        for (int i = first; i < Math.min(cur.rewards.size(), first + visibleItems); i++) {
            final int rIdx = i;
            PassReward rw = cur.rewards.get(i);
            UiSurface.card(g, exX + 10, iy, exW - 20, itemRowH, 0xCC14111E, SRETheme.BORDER, UiSurface.RADIUS_ROW);
            PassRewardIconRenderer.drawIcon(g, font, rw, exX + 12, iy + 1, itemRowH - 2, false);
            g.drawString(font, font.plainSubstrByWidth(PassRewardIconRenderer.friendlyName(rw, snapshot.catalog()), Math.max(24, exW - 76)),
                    exX + 16 + itemRowH, iy + (itemRowH - 8) / 2, PassRewardIconRenderer.qualityAccent(rw), false);
            drawBtn(g, exX + exW - 38, iy + 1, 24, itemRowH - 2, "移", SRETheme.SIGNAL, true, mx, my, () -> {
                playClick();
                cur.rewards.remove(rIdx);
            });
            iy += itemRowH + 2;
        }
        if (cur.rewards.isEmpty()) {
            g.drawCenteredString(font, font.plainSubstrByWidth("商品礼包为空 · 点上方加物品", exW - 24),
                    exX + exW / 2, packY + (inset + packH - 8) / 2, SRETheme.MUTED);
        }

        // 底部应用更新按钮
        drawBtn(g, exX + 7, applyY, exW - 14, applyH,
                exW >= 220 ? "应用修改到此商品（实时刷新左侧列表）" : "应用修改到此商品",
                0xFFF4C95D, true, mx, my, () -> {
                    syncOfferInputsToSelected();
                    playClick();
                    setLocalOk("已更新商品「" + cur.name + "」（点击右上角「校验并保存赛季」写盘生效）");
                });
    }

    // =========================================================================
    // 子页 5：在线玩家快捷运营台
    // =========================================================================

    private void renderPlayerOpsTab(GuiGraphics g, int mx, int my) {
        UiSurface.card(g, rightX, bodyY, rightW, bodyH, SRETheme.OBSIDIAN_DEEP, 0xFF7CAEE8, UiSurface.RADIUS_ROW);
        g.drawString(font, font.plainSubstrByWidth("在线玩家即时运营台（服务端权限校验后立刻生效）", rightW - 20),
                rightX + 10, bodyY + 8, 0xFF7CAEE8, false);
        g.drawString(font, "目标玩家:", rightX + 10, bodyY + 31, SRETheme.IVORY, false);
        g.drawString(font, "数量/经验:", rightX + 10, bodyY + 57, SRETheme.IVORY, false);

        int pickW = Math.min(104, Math.max(72, rightW / 4));
        int playerBoxW = Math.min(170, Math.max(80, rightW - 76 - pickW - 12));
        drawBtn(g, rightX + 64 + playerBoxW + 6, bodyY + 26, pickW, 18, "切换在线玩家", 0xFF68B6E8,
                !snapshot.catalog().onlinePlayers().isEmpty(), mx, my, () -> {
                    List<String> ps = snapshot.catalog().onlinePlayers();
                    if (!ps.isEmpty() && opPlayerBox != null) {
                        playClick();
                        opPlayerBox.setValue(ps.get(onlinePlayerPickCursor % ps.size()));
                        onlinePlayerPickCursor++;
                    }
                });

        int by = bodyY + 84;
        int btnGap = 6;
        int bw3 = Math.min(114, (rightW - 20 - btnGap * 2) / 3);
        drawBtn(g, rightX + 10, by, bw3, 22, "+ 发放曜金券", 0xFFF4C95D, true, mx, my,
                () -> sendPlayerOp(PassAdminActionC2SPayload.ACT_PLAYER_VOUCHER_GIVE));
        drawBtn(g, rightX + 10 + bw3 + btnGap, by, bw3, 22, "- 扣除曜金券", SRETheme.SIGNAL, true, mx, my,
                () -> sendPlayerOp(PassAdminActionC2SPayload.ACT_PLAYER_VOUCHER_TAKE));
        drawBtn(g, rightX + 10 + (bw3 + btnGap) * 2, by, bw3, 22, "+ 发放航迹XP", 0xFF5CE09A, true, mx, my,
                () -> sendPlayerOp(PassAdminActionC2SPayload.ACT_PLAYER_ADD_XP));

        int bw2 = Math.min(138, (rightW - 20 - btnGap) / 2);
        drawBtn(g, rightX + 10, by + 28, bw2, 22, "授权解锁鎏金航迹", 0xFFF4C95D, true, mx, my,
                () -> sendPlayerOp(PassAdminActionC2SPayload.ACT_PLAYER_UNLOCK_PREMIUM));
        drawBtn(g, rightX + 10 + bw2 + btnGap, by + 28, bw2, 22, "重置今日火漆密约", 0xFFE05A5A, true, mx, my,
                () -> sendPlayerOp(PassAdminActionC2SPayload.ACT_PLAYER_RESET_PACT));
    }

    private void renderBottomStatus(GuiGraphics g, int mx, int my) {
        int y = statusY;
        UiSurface.brassRailDivider(g, panelX + 10, y - 4, panelW - 20, SRETheme.GOLD, 0.45F);
        String msg = statusText.isEmpty()
                ? "点击图标添加奖励，保存赛季后生效。"
                : statusText;
        for (RewardScroll area : scrollAreas) {
            if (area.contains(mx, my)) {
                msg = "滚轮查看其余奖励 · " + msg;
                break;
            }
        }
        int color = statusText.isEmpty() ? SRETheme.MUTED : (statusError ? 0xFFFF7A7A : 0xFF7AF0AD);
        g.drawString(font, font.plainSubstrByWidth(msg, panelW - 24), panelX + 12, y + 1, color, false);
    }

    // =========================================================================
    // 表单回填与保存
    // =========================================================================

    private void syncInputsToDraft() {
        if (subTab == SUB_BASIC && titleBox != null) {
            draftSeason.title = val(titleBox);
            draftSeason.subtitle = val(subtitleBox);
            draftSeason.accentColor = val(accentBox);
            draftSeason.startAt = val(startAtBox);
            draftSeason.endAt = val(endAtBox);
            draftSeason.maxLevel = parseInt(maxLevelBox, draftSeason.maxLevel);
            draftSeason.xpPerLevel = parseInt(xpPerLevelBox, draftSeason.xpPerLevel);
            draftSeason.premiumPriceVouchers = parseInt(premPriceBox, draftSeason.premiumPriceVouchers);
            draftSeason.overflow.xpStep = parseInt(ovStepBox, draftSeason.overflow.xpStep);
            draftSeason.overflow.maxClaims = parseInt(ovMaxBox, draftSeason.overflow.maxClaims);
            draftSeason.normalized();

            draftGlobal.minPlayers = parseInt(minPlayersBox, draftGlobal.minPlayers);
            draftGlobal.minDurationSeconds = parseInt(minDurationBox, draftGlobal.minDurationSeconds);
            draftGlobal.dailyMatchXpCap = parseInt(dailyCapBox, draftGlobal.dailyMatchXpCap);
            draftGlobal.weeklyMvpVoucherCap = parseInt(weeklyMvpCapBox, draftGlobal.weeklyMvpVoucherCap);
            draftGlobal.mvpVoucherPerMatch = parseInt(mvpVoucherBox, draftGlobal.mvpVoucherPerMatch);
            draftGlobal.dailyPactLimit = parseInt(dailyPactBox, draftGlobal.dailyPactLimit);
            draftGlobal.mistBranchCritChancePercent = parseInt(mistCritBox, draftGlobal.mistBranchCritChancePercent);
            draftGlobal.normalized();
        } else if (subTab == SUB_QUESTS && wmReqBox != null) {
            draftSeason.weeklyMilestone.requiredWeeklyCount = parseInt(wmReqBox, 4);
            draftSeason.weeklyMilestone.bonusXp = parseInt(wmXpBox, 500);
            int wmV = parseInt(wmVoucherBox, 25);
            draftSeason.weeklyMilestone.rewards.removeIf(r -> PassReward.TYPE_VOUCHER.equals(r.type));
            if (wmV > 0) draftSeason.weeklyMilestone.rewards.add(0, PassReward.voucher(wmV));
        } else if (subTab == SUB_SHOP) {
            syncOfferInputsToSelected();
        }
    }

    private void syncOfferInputsToSelected() {
        BattlePassSeasonConfig.ExchangeOffer cur = currentOffer();
        if (cur == null || exIdBox == null) return;
        cur.id = val(exIdBox);
        cur.name = val(exNameBox);
        cur.description = val(exDescBox);
        cur.costVouchers = parseInt(exCostBox, 100);
        cur.limitPerPlayer = parseInt(exLimitBox, 1);
        cur.requireLevel = parseInt(exReqLvBox, 0);
        cur.requirePremium = offerRequirePremium;
        cur.normalized();
    }

    private void saveCurrentSeason() {
        syncInputsToDraft();
        List<String> errs = draftSeason.validate();
        if (!errs.isEmpty()) {
            setLocalError("校验未通过：" + errs.get(0));
            return;
        }
        playClick();
        BattlePassClientCache.sendAdminAction(
                PassAdminActionC2SPayload.ACT_SAVE_SEASON,
                draftSeason.seasonId, "", GSON.toJson(draftSeason));
    }

    private void saveGlobalConfig() {
        syncInputsToDraft();
        playClick();
        BattlePassClientCache.sendAdminAction(
                PassAdminActionC2SPayload.ACT_SAVE_GLOBAL,
                draftSeason.seasonId, "", GSON.toJson(draftGlobal));
    }

    private void sendPlayerOp(String action) {
        String playerName = val(opPlayerBox);
        if (playerName.isEmpty()) {
            setLocalError("请输入在线玩家名");
            return;
        }
        playClick();
        BattlePassClientCache.sendAdminAction(action, playerName, val(opNumBox), "");
    }

    private List<BattlePassSeasonConfig.QuestTemplate> currentQuestPool() {
        return switch (questPoolKind) {
            case 1 -> draftSeason.weeklyQuestPool;
            case 2 -> draftSeason.seasonQuests;
            default -> draftSeason.dailyQuestPool;
        };
    }

    private boolean isPickerOpen() {
        return picker != null && picker.isOpen();
    }

    // =========================================================================
    // 输入事件转发（弹窗打开时完全拦截底层输入）
    // =========================================================================

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (isPickerOpen()) {
            return picker.mouseClicked(mouseX, mouseY, button);
        }
        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        if (button != 0) return false;
        for (int i = hitBoxes.size() - 1; i >= 0; i--) {
            if (hitBoxes.get(i).contains(mouseX, mouseY)) {
                hitBoxes.get(i).action().run();
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (isPickerOpen()) {
            return picker.mouseScrolled(mouseX, mouseY, scrollY);
        }
        int dir = scrollY > 0 ? -1 : (scrollY < 0 ? 1 : 0);
        if (dir == 0) return false;
        if (seasonsOnly || mouseX < rightX) {
            seasonListScroll = Math.max(0, seasonListScroll + dir);
            return true;
        }
        for (RewardScroll area : scrollAreas) {
            if (area.contains(mouseX, mouseY)) {
                area.offset += dir;
                return true;
            }
        }
        if (subTab == SUB_SHOP && mouseX >= rightX + shopSplitW()) return false;
        listScroll = Math.max(0, listScroll + dir);
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (isPickerOpen()) {
            return picker.keyPressed(keyCode, scanCode, modifiers);
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        if (isPickerOpen()) {
            return picker.charTyped(codePoint, modifiers);
        }
        return super.charTyped(codePoint, modifiers);
    }

    private void drawBtn(GuiGraphics g, int x, int y, int w, int h, String text,
                         int accent, boolean enabled, int mx, int my, Runnable action) {
        boolean hov = !isPickerOpen() && enabled && mx >= x && mx < x + w && my >= y && my < y + h;
        UiSurface.controlCard(g, x, y, w, h, hov ? 1.0F : 0.0F, false, enabled, accent, 1.0F);
        g.drawCenteredString(font, font.plainSubstrByWidth(text, w - 6), x + w / 2, y + (h - 8) / 2,
                enabled ? (hov ? 0xFFFFF4CC : SRETheme.IVORY) : SRETheme.MUTED);
        if (!isPickerOpen() && enabled) {
            hitBoxes.add(new HitBox(x, y, w, h, action));
        }
    }

    private void setLocalOk(String msg) {
        statusText = msg;
        statusError = false;
    }

    private void setLocalError(String msg) {
        statusText = msg;
        statusError = true;
    }

    private static String val(@Nullable EditBox box) {
        return box == null ? "" : box.getValue().trim();
    }

    private static int parseInt(@Nullable EditBox box, int def) {
        if (box == null) return def;
        try {
            return Integer.parseInt(box.getValue().trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private void playClick() {
        Minecraft.getInstance().getSoundManager()
                .play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.05F, 0.42F));
    }
}
