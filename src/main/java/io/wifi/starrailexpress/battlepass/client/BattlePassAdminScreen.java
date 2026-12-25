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

    private int panelX, panelY, panelW, panelH;
    private int leftW, rightX, rightW, bodyY, bodyH;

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
        super(Component.literal("赛季通行证 · 管理员编辑器"));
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
        panelW = Math.min(800, Math.max(540, this.width - 18));
        panelH = Math.min(458, Math.max(300, this.height - 20));
        panelX = (this.width - panelW) / 2;
        panelY = (this.height - panelH) / 2;

        leftW = 148;
        rightX = panelX + leftW + 14;
        rightW = panelW - leftW - 22;
        bodyY = panelY + 66;
        bodyH = panelH - 100;

        rebuildWidgetsForTab();
    }

    private void rebuildWidgetsForTab() {
        clearWidgets();
        newSeasonIdBox = addInput(panelX + 10, panelY + panelH - 116, leftW - 8, 18, "新赛季ID", "s2_new_season");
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
        int colW = (rightW - 14) / 2;
        int x1 = rightX;
        int x2 = rightX + colW + 14;
        int y = bodyY + 18;

        titleBox = addInput(x1 + 50, y, colW - 52, 16, "赛季标题", draftSeason.title);
        subtitleBox = addInput(x1 + 50, y + 22, colW - 52, 16, "副标题", draftSeason.subtitle);
        accentBox = addInput(x1 + 50, y + 44, colW - 52, 16, "#D4AF37", draftSeason.accentColor);
        startAtBox = addInput(x1 + 50, y + 66, colW - 52, 16, "yyyy-MM-dd", draftSeason.startAt);
        endAtBox = addInput(x1 + 50, y + 88, colW - 52, 16, "yyyy-MM-dd", draftSeason.endAt);

        maxLevelBox = addInput(x1 + 50, y + 114, 54, 16, "50", String.valueOf(draftSeason.maxLevel));
        xpPerLevelBox = addInput(x1 + 158, y + 114, Math.max(46, colW - 160), 16, "1000", String.valueOf(draftSeason.xpPerLevel));
        premPriceBox = addInput(x1 + 50, y + 136, 54, 16, "600", String.valueOf(draftSeason.premiumPriceVouchers));
        ovStepBox = addInput(x1 + 158, y + 136, Math.max(46, colW - 160), 16, "1000", String.valueOf(draftSeason.overflow.xpStep));
        ovMaxBox = addInput(x1 + 68, y + 158, 56, 16, "30", String.valueOf(draftSeason.overflow.maxClaims));

        minPlayersBox = addInput(x2 + 84, y + 42, colW - 86, 16, "4", String.valueOf(draftGlobal.minPlayers));
        minDurationBox = addInput(x2 + 84, y + 63, colW - 86, 16, "60", String.valueOf(draftGlobal.minDurationSeconds));
        dailyCapBox = addInput(x2 + 84, y + 84, colW - 86, 16, "1200", String.valueOf(draftGlobal.dailyMatchXpCap));
        weeklyMvpCapBox = addInput(x2 + 84, y + 105, colW - 86, 16, "30", String.valueOf(draftGlobal.weeklyMvpVoucherCap));
        mvpVoucherBox = addInput(x2 + 84, y + 126, 48, 16, "3", String.valueOf(draftGlobal.mvpVoucherPerMatch));
        dailyPactBox = addInput(x2 + 190, y + 126, Math.max(40, colW - 192), 16, "2", String.valueOf(draftGlobal.dailyPactLimit));
        mistCritBox = addInput(x2 + 84, y + 147, colW - 86, 16, "25", String.valueOf(draftGlobal.mistBranchCritChancePercent));
    }

    private void buildQuestInputs() {
        int formY = bodyY + bodyH - 110;
        int col = (rightW - 12) / 3;
        wmReqBox = addInput(rightX + 104, bodyY + 2, 34, 15, "4", String.valueOf(draftSeason.weeklyMilestone.requiredWeeklyCount));
        wmXpBox = addInput(rightX + 184, bodyY + 2, 46, 15, "500", String.valueOf(draftSeason.weeklyMilestone.bonusXp));
        int curWmV = 0;
        for (PassReward r : draftSeason.weeklyMilestone.rewards) {
            if (PassReward.TYPE_VOUCHER.equals(r.type)) curWmV += r.amount;
        }
        wmVoucherBox = addInput(rightX + 282, bodyY + 2, 44, 15, "25", String.valueOf(curWmV));

        qIdBox = addInput(rightX + 42, formY + 4, col - 46, 16, "任务ID", "q_custom_1");
        qTitleBox = addInput(rightX + col + 44, formY + 4, col - 48, 16, "标题", "新通行证任务");
        qKeyBox = addInput(rightX + col * 2 + 46, formY + 4, Math.max(40, col - 46), 16, "子键(可选)", "");
        qDescBox = addInput(rightX + 42, formY + 26, rightW - 188, 16, "任务说明", "完成指定对局目标");
        qTargetBox = addInput(rightX + 42, formY + 48, 48, 16, "目标数", "3");
        qXpBox = addInput(rightX + 130, formY + 48, 56, 16, "XP", "200");
        qVoucherBox = addInput(rightX + 234, formY + 48, 48, 16, "曜金券", "0");
        qCoinBox = addInput(rightX + 322, formY + 48, 56, 16, "金币", "50");
    }

    private void buildShopInputs() {
        BattlePassSeasonConfig.ExchangeOffer cur = currentOffer();
        int splitW = (int) (rightW * 0.44F);
        int exX = rightX + splitW + 10;
        int exW = rightW - splitW - 10;
        int y = bodyY + 22;

        offerRequirePremium = cur != null && cur.requirePremium;
        exIdBox = addInput(exX + 44, y, exW - 48, 16, "商品ID", cur == null ? "" : cur.id);
        exNameBox = addInput(exX + 44, y + 21, exW - 48, 16, "商品显示名称", cur == null ? "" : cur.name);
        exDescBox = addInput(exX + 44, y + 42, exW - 48, 16, "商品介绍文案", cur == null ? "" : cur.description);
        exCostBox = addInput(exX + 44, y + 63, 56, 16, "售价券", cur == null ? "100" : String.valueOf(cur.costVouchers));
        exLimitBox = addInput(exX + 142, y + 63, 44, 16, "限购", cur == null ? "1" : String.valueOf(cur.limitPerPlayer));
        exReqLvBox = addInput(exX + 228, y + 63, Math.max(40, exW - 232), 16, "需Lv", cur == null ? "0" : String.valueOf(cur.requireLevel));
    }

    private void buildOpsInputs() {
        String defaultPlayer = snapshot.catalog().onlinePlayers().isEmpty()
                ? (minecraft != null && minecraft.player != null ? minecraft.player.getGameProfile().getName() : "")
                : snapshot.catalog().onlinePlayers().get(0);
        opPlayerBox = addInput(rightX + 68, bodyY + 28, 170, 18, "在线玩家名", defaultPlayer);
        opNumBox = addInput(rightX + 68, bodyY + 56, 120, 18, "数量 / XP", "100");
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
        LobbySubscreenRenderer.background(g, width, height);
        UiSurface.obsidianPanel(g, panelX, panelY, panelW, panelH, 0xFF7CAEE8, 1.0F);
        LobbySubscreenRenderer.header(g, font, panelX + 1, panelY + 1, panelW - 2,
                "赛季通行证 V2 · 零代码可视化编辑器", "编辑对象：" + draftSeason.seasonId);

        drawBtn(g, panelX + panelW - 26, panelY + 5, 20, 20, "X", SRETheme.SIGNAL, true, mouseX, mouseY, this::onClose);

        renderSubTabs(g, mouseX, mouseY);
        renderLeftSeasonSidebar(g, mouseX, mouseY);

        switch (subTab) {
            case SUB_BASIC -> renderBasicTab(g, mouseX, mouseY);
            case SUB_TIERS -> renderTiersAndBranchTab(g, mouseX, mouseY);
            case SUB_QUESTS -> renderQuestsTab(g, mouseX, mouseY);
            case SUB_SHOP -> renderExchangeShopEditorTab(g, mouseX, mouseY);
            case SUB_OPS -> renderPlayerOpsTab(g, mouseX, mouseY);
            default -> {
            }
        }

        renderBottomStatus(g);
        super.render(g, mouseX, mouseY, partialTick);

        // 零代码可视化物品图标货架弹窗（Z=+300 最高层）
        if (picker != null && picker.isOpen()) {
            picker.render(g, font, width, height, mouseX, mouseY, partialTick);
        }
    }

    private void renderSubTabs(GuiGraphics g, int mx, int my) {
        int y = panelY + 36;
        String[] tabs = {"1.基础防刷", "2.轨程与道岔", "3.任务周常", "4.赛季兑换阁", "5.玩家运营"};
        int saveW = 104;
        int avail = rightW - saveW - 8;
        int gap = 3;
        int w = (avail - gap * 4) / 5;
        for (int i = 0; i < tabs.length; i++) {
            final int idx = i;
            int tx = rightX + i * (w + gap);
            boolean active = subTab == i;
            drawBtn(g, tx, y, w, 22, tabs[i], active ? 0xFFF4C95D : SRETheme.BORDER, true, mx, my, () -> {
                syncInputsToDraft();
                playClick();
                subTab = idx;
                listScroll = 0;
                rebuildWidgetsForTab();
            });
        }
        drawBtn(g, panelX + panelW - saveW - 8, y, saveW, 22, "校验并保存赛季", 0xFF5CE09A, true, mx, my, this::saveCurrentSeason);
        UiSurface.brassRailDivider(g, rightX, y + 25, rightW, SRETheme.GOLD, 0.55F);
    }

    private void renderLeftSeasonSidebar(GuiGraphics g, int mx, int my) {
        int x = panelX + 8;
        int y = panelY + 36;
        int w = leftW;
        int h = panelH - 66;
        UiSurface.card(g, x, y, w, h, SRETheme.OBSIDIAN_DEEP, SRETheme.BORDER, UiSurface.RADIUS_ROW);
        g.drawString(font, "全部赛季列表", x + 8, y + 6, SRETheme.GILT, false);

        List<BattlePassSeasonConfig.SeasonSummary> list = snapshot.summaries();
        int listY = y + 20;
        int listH = h - 134;
        int rowH = 30;
        int visible = Math.max(1, listH / (rowH + 3));
        seasonListScroll = Math.max(0, Math.min(Math.max(0, list.size() - visible), seasonListScroll));

        for (int i = 0; i < visible; i++) {
            int idx = seasonListScroll + i;
            if (idx >= list.size()) break;
            BattlePassSeasonConfig.SeasonSummary s = list.get(idx);
            int ry = listY + i * (rowH + 3);
            boolean selected = s.seasonId().equals(draftSeason.seasonId);
            boolean hov = !isPickerOpen() && mx >= x + 4 && mx < x + w - 4 && my >= ry && my < ry + rowH;
            UiSurface.controlCard(g, x + 4, ry, w - 8, rowH, hov ? 0.9F : 0.0F, selected, true,
                    s.active() ? 0xFFF4C95D : SRETheme.BORDER, 1.0F);
            String top = (s.active() ? "[当前] " : "") + s.seasonId();
            g.drawString(font, font.plainSubstrByWidth(top, w - 16), x + 8, ry + 4,
                    s.active() ? 0xFFF4C95D : SRETheme.IVORY, false);
            g.drawString(font, font.plainSubstrByWidth(s.title() + " (" + s.maxLevel() + "级)", w - 16),
                    x + 8, ry + 16, SRETheme.MUTED, false);
            if (!isPickerOpen()) {
                hitBoxes.add(new HitBox(x + 4, ry, w - 8, rowH, () -> {
                    playClick();
                    BattlePassClientCache.sendAdminAction(PassAdminActionC2SPayload.ACT_SELECT_SEASON, s.seasonId(), "", "");
                }));
            }
        }

        int by = panelY + panelH - 94;
        drawBtn(g, x + 2, by, w - 4, 18, "一键生成50级骨架", 0xFFF4C95D, true, mx, my, () -> {
            playClick();
            String id = val(newSeasonIdBox);
            if (id.isEmpty()) { setLocalError("请先填写新赛季 ID"); return; }
            BattlePassClientCache.sendAdminAction(PassAdminActionC2SPayload.ACT_GENERATE_50, id, "", "");
        });
        drawBtn(g, x + 2, by + 20, w - 4, 18, "复制选中赛季为新期", 0xFF68B6E8, true, mx, my, () -> {
            playClick();
            String id = val(newSeasonIdBox);
            if (id.isEmpty()) { setLocalError("请先填写目标新赛季 ID"); return; }
            BattlePassClientCache.sendAdminAction(PassAdminActionC2SPayload.ACT_CLONE_SEASON, draftSeason.seasonId, id, "");
        });
        drawBtn(g, x + 2, by + 40, (w - 8) / 2, 18, "建空白", SRETheme.BORDER, true, mx, my, () -> {
            playClick();
            String id = val(newSeasonIdBox);
            if (id.isEmpty()) { setLocalError("请先填写新赛季 ID"); return; }
            BattlePassClientCache.sendAdminAction(PassAdminActionC2SPayload.ACT_CREATE_BLANK, id, "", "");
        });
        drawBtn(g, x + 4 + (w - 8) / 2, by + 40, (w - 8) / 2, 18, "设为当前", 0xFF5CE09A, true, mx, my, () -> {
            playClick();
            BattlePassClientCache.sendAdminAction(PassAdminActionC2SPayload.ACT_SWITCH_ACTIVE, draftSeason.seasonId, "", "");
        });
        drawBtn(g, x + 2, by + 60, w - 4, 18, "重载硬盘 JSON 配置", SRETheme.GOLD, true, mx, my, () -> {
            playClick();
            BattlePassClientCache.sendAdminAction(PassAdminActionC2SPayload.ACT_RELOAD_DISK, "", "", "");
        });
    }

    // =========================================================================
    // 子页 1：基础与防刷
    // =========================================================================

    private void renderBasicTab(GuiGraphics g, int mx, int my) {
        int colW = (rightW - 14) / 2;
        int x1 = rightX;
        int x2 = rightX + colW + 14;
        int y = bodyY;

        g.drawString(font, "赛季基础参数（" + draftSeason.seasonId + "）", x1, y + 4, 0xFFF4C95D, false);
        int fy = y + 22;
        g.drawString(font, "标题", x1, fy, SRETheme.IVORY, false);
        g.drawString(font, "副标题", x1, fy + 22, SRETheme.IVORY, false);
        g.drawString(font, "主题色", x1, fy + 44, SRETheme.IVORY, false);
        g.drawString(font, "开始日", x1, fy + 66, SRETheme.IVORY, false);
        g.drawString(font, "结束日", x1, fy + 88, SRETheme.IVORY, false);
        g.drawString(font, "总级数", x1, fy + 114, SRETheme.IVORY, false);
        g.drawString(font, "每级XP", x1 + 110, fy + 114, SRETheme.IVORY, false);
        g.drawString(font, "进阶券", x1, fy + 136, SRETheme.IVORY, false);
        g.drawString(font, "循环XP", x1 + 110, fy + 136, SRETheme.IVORY, false);
        g.drawString(font, "循环轮数", x1, fy + 158, SRETheme.IVORY, false);

        drawBtn(g, x1 + 132, fy + 154, Math.max(80, colW - 134), 20,
                draftSeason.overflow.enabled ? "满级循环：开启" : "满级循环：关闭",
                draftSeason.overflow.enabled ? 0xFF5CE09A : SRETheme.BORDER, true, mx, my, () -> {
                    playClick();
                    draftSeason.overflow.enabled = !draftSeason.overflow.enabled;
                });

        g.drawString(font, "全局运营开关、防刷门槛与密约设置", x2, y + 4, 0xFF7CAEE8, false);
        drawBtn(g, x2, fy - 2, colW / 2 - 3, 18,
                draftGlobal.enabled ? "总开关：开" : "总开关：关",
                draftGlobal.enabled ? 0xFF5CE09A : SRETheme.SIGNAL, true, mx, my, () -> {
                    playClick();
                    draftGlobal.enabled = !draftGlobal.enabled;
                });
        drawBtn(g, x2 + colW / 2 + 3, fy - 2, colW / 2 - 3, 18,
                draftGlobal.autoSeasonSwitch ? "自动切期：开" : "自动切期：关",
                draftGlobal.autoSeasonSwitch ? 0xFFF4C95D : SRETheme.BORDER, true, mx, my, () -> {
                    playClick();
                    draftGlobal.autoSeasonSwitch = !draftGlobal.autoSeasonSwitch;
                });

        g.drawString(font, "最低开局人数", x2, fy + 42, SRETheme.IVORY, false);
        g.drawString(font, "最低时长(秒)", x2, fy + 63, SRETheme.IVORY, false);
        g.drawString(font, "日对局XP上限", x2, fy + 84, SRETheme.IVORY, false);
        g.drawString(font, "周MVP券上限", x2, fy + 105, SRETheme.IVORY, false);
        g.drawString(font, "单MVP券", x2, fy + 126, SRETheme.IVORY, false);
        g.drawString(font, "日密约", x2 + 142, fy + 126, 0xFFE05A5A, false);
        g.drawString(font, "迷雾暴击%", x2, fy + 147, 0xFFC882F5, false);

        drawBtn(g, x2, fy + 172, colW, 22, "保存全局规则与防刷参数", 0xFF7CAEE8, true, mx, my, this::saveGlobalConfig);
    }

    // =========================================================================
    // 子页 2：双轨与道岔奖励表（全面零代码图标货架点选上架！）
    // =========================================================================

    private void renderTiersAndBranchTab(GuiGraphics g, int mx, int my) {
        int y = bodyY;
        editLevel = Math.max(1, Math.min(draftSeason.maxLevel, editLevel));
        BattlePassSeasonConfig.TierConfig tier = draftSeason.getTier(editLevel);
        if (tier == null) return;

        // 顶部等级与属性控制栏
        drawBtn(g, rightX, y, 26, 20, "-5", SRETheme.BORDER, editLevel > 1, mx, my,
                () -> { playClick(); editLevel = Math.max(1, editLevel - 5); });
        drawBtn(g, rightX + 30, y, 22, 20, "<", SRETheme.GOLD, editLevel > 1, mx, my,
                () -> { playClick(); editLevel = Math.max(1, editLevel - 1); });
        UiSurface.card(g, rightX + 56, y, 80, 20, SRETheme.OBSIDIAN_DEEP, 0xFFF4C95D, UiSurface.RADIUS_ROW);
        g.drawCenteredString(font, "Lv." + editLevel + "/" + draftSeason.maxLevel, rightX + 96, y + 6, 0xFFF4C95D);
        drawBtn(g, rightX + 140, y, 22, 20, ">", SRETheme.GOLD, editLevel < draftSeason.maxLevel, mx, my,
                () -> { playClick(); editLevel = Math.min(draftSeason.maxLevel, editLevel + 1); });
        drawBtn(g, rightX + 166, y, 26, 20, "+5", SRETheme.BORDER, editLevel < draftSeason.maxLevel, mx, my,
                () -> { playClick(); editLevel = Math.min(draftSeason.maxLevel, editLevel + 5); });

        drawBtn(g, rightX + 198, y, 76, 20, tier.milestone ? "里程碑：是" : "里程碑：否",
                tier.milestone ? 0xFFF4C95D : SRETheme.BORDER, true, mx, my, () -> {
                    playClick();
                    tier.milestone = !tier.milestone;
                });
        drawBtn(g, rightX + 278, y, 108, 20, tier.sealedDossier ? "密室火漆案卷：是" : "密室火漆案卷：否",
                tier.sealedDossier ? 0xFFE05A5A : SRETheme.BORDER, true, mx, my, () -> {
                    playClick();
                    tier.sealedDossier = !tier.sealedDossier;
                });

        // 中部左右两列：免费轨与进阶轨（均显示真实图标 + 一键点图标货架添加）
        int midY = y + 26;
        int midH = bodyH - 134;
        int colW = (rightW - 10) / 2;

        renderIconRewardColumn(g, rightX, midY, colW, midH,
                "Lv." + editLevel + " 免费车票奖励", tier.free, SRETheme.GOLD, mx, my);
        renderIconRewardColumn(g, rightX + colW + 10, midY, colW, midH,
                "Lv." + editLevel + " 进阶车票奖励", tier.premium, 0xFFF4C95D, mx, my);

        // 底部：当前车段的三线道岔附加礼（暗影快线 / 守夜专线 / 迷雾支线）
        int segIdx = BattlePassSeasonConfig.segmentOfLevel(editLevel);
        BattlePassSeasonConfig.SegmentBranchConfig segCfg = draftSeason.getSegmentBranch(segIdx);
        int brY = midY + midH + 6;
        int brH = bodyY + bodyH - brY;
        UiSurface.card(g, rightX, brY, rightW, brH, 0xCC13101D, 0x886E5835, UiSurface.RADIUS_ROW);
        g.drawString(font, "本车段道岔支线礼 · " + segCfg.carriageName + "（均点击物品图标直接添加）",
                rightX + 8, brY + 5, 0xFFFFF4CC, false);

        int bColW = (rightW - 24) / 3;
        renderMiniBranchSlot(g, rightX + 6, brY + 18, bColW, brH - 22, "暗影快线",
                segCfg.shadowBonus, BattlePassSeasonConfig.branchColor(BattlePassSeasonConfig.BRANCH_SHADOW), mx, my);
        renderMiniBranchSlot(g, rightX + 12 + bColW, brY + 18, bColW, brH - 22, "守夜专线",
                segCfg.vigilBonus, BattlePassSeasonConfig.branchColor(BattlePassSeasonConfig.BRANCH_VIGIL), mx, my);
        renderMiniBranchSlot(g, rightX + 18 + bColW * 2, brY + 18, bColW, brH - 22, "迷雾支线",
                segCfg.mistBonus, BattlePassSeasonConfig.branchColor(BattlePassSeasonConfig.BRANCH_MIST), mx, my);
    }

    private void renderIconRewardColumn(GuiGraphics g, int x, int y, int w, int h, String title,
                                        List<PassReward> list, int accent, int mx, int my) {
        UiSurface.card(g, x, y, w, h, SRETheme.OBSIDIAN_DEEP, accent, UiSurface.RADIUS_ROW);
        g.drawString(font, title + " (" + list.size() + ")", x + 8, y + 7, accent, false);
        drawBtn(g, x + w - 98, y + 3, 92, 17, "+ 图标货架添加", 0xFF5CE09A, true, mx, my, () -> {
            playClick();
            picker.open("添加到 " + title, snapshot.catalog(), rw -> {
                list.add(rw);
                setLocalOk("已上架至 " + title + "：" + PassRewardIconRenderer.friendlyName(rw, snapshot.catalog()));
            });
        });

        int ry = y + 24;
        for (int i = 0; i < list.size(); i++) {
            if (ry + 24 > y + h - 4) break;
            final int idx = i;
            PassReward r = list.get(i);
            UiSurface.card(g, x + 5, ry, w - 10, 22, SRETheme.CARD_BG, SRETheme.CARD_BORDER, UiSurface.RADIUS_ROW);
            PassRewardIconRenderer.drawIcon(g, font, r, x + 8, ry + 2, 18, false);
            String label = PassRewardIconRenderer.friendlyName(r, snapshot.catalog());
            g.drawString(font, font.plainSubstrByWidth(label, w - 68), x + 30, ry + 7,
                    PassRewardIconRenderer.qualityAccent(r), false);
            drawBtn(g, x + w - 34, ry + 3, 26, 16, "删", SRETheme.SIGNAL, true, mx, my, () -> {
                playClick();
                list.remove(idx);
            });
            ry += 25;
        }
        if (list.isEmpty()) {
            g.drawCenteredString(font, "暂无奖励 · 点右上角「+ 图标货架添加」", x + w / 2, y + h / 2, SRETheme.MUTED);
        }
    }

    private void renderMiniBranchSlot(GuiGraphics g, int x, int y, int w, int h, String name,
                                      List<PassReward> list, int accent, int mx, int my) {
        UiSurface.card(g, x, y, w, h, SRETheme.CARD_BG, accent, UiSurface.RADIUS_ROW);
        g.drawString(font, name, x + 6, y + 5, accent, false);
        drawBtn(g, x + w - 42, y + 3, 38, 15, "+加物", 0xFF5CE09A, true, mx, my, () -> {
            playClick();
            picker.open("添加道岔礼：" + name, snapshot.catalog(), rw -> {
                list.add(rw);
                setLocalOk("已添加到 " + name + "：" + PassRewardIconRenderer.friendlyName(rw, snapshot.catalog()));
            });
        });

        int ix = x + 6;
        int iy = y + 22;
        for (int i = 0; i < list.size(); i++) {
            if (ix + 24 > x + w - 4) break;
            final int idx = i;
            PassReward r = list.get(i);
            PassRewardIconRenderer.drawIcon(g, font, r, ix, iy, 20, true);
            boolean hov = !isPickerOpen() && mx >= ix && mx < ix + 20 && my >= iy && my < iy + 20;
            if (hov) {
                g.renderOutline(ix - 1, iy - 1, 22, 22, SRETheme.SIGNAL);
                statusText = "点击图标移除：" + PassRewardIconRenderer.friendlyName(r, snapshot.catalog());
                statusError = false;
            }
            if (!isPickerOpen()) {
                hitBoxes.add(new HitBox(ix, iy, 20, 20, () -> {
                    playClick();
                    list.remove(idx);
                }));
            }
            ix += 24;
        }
        if (list.isEmpty()) {
            g.drawString(font, "无支线礼", x + 6, iy + 6, SRETheme.MUTED, false);
        } else {
            g.drawString(font, font.plainSubstrByWidth("点击图标可移除", w - 12), x + 6, y + h - 12, SRETheme.MUTED, false);
        }
    }

    // =========================================================================
    // 子页 3：任务与周常活跃里程碑
    // =========================================================================

    private void renderQuestsTab(GuiGraphics g, int mx, int my) {
        int y = bodyY;
        g.drawString(font, "周常礼: 达标数", rightX, y + 5, 0xFFF4C95D, false);
        g.drawString(font, "送XP", rightX + 146, y + 5, SRETheme.IVORY, false);
        g.drawString(font, "送曜金券", rightX + 236, y + 5, 0xFFF4C95D, false);

        String[] poolNames = {"每日池", "每周池", "赛季挑战"};
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            drawBtn(g, rightX + 334 + i * 64, y, 60, 18, poolNames[i],
                    questPoolKind == i ? 0xFFF4C95D : SRETheme.BORDER, true, mx, my, () -> {
                        playClick();
                        questPoolKind = idx;
                        listScroll = 0;
                    });
        }

        List<BattlePassSeasonConfig.QuestTemplate> pool = currentQuestPool();
        int listY = y + 24;
        int listH = bodyH - 140;
        int rowH = 22;
        int visible = Math.max(1, listH / (rowH + 3));
        listScroll = Math.max(0, Math.min(Math.max(0, pool.size() - visible), listScroll));

        UiSurface.card(g, rightX, listY, rightW, listH, SRETheme.OBSIDIAN_DEEP, SRETheme.BORDER, UiSurface.RADIUS_ROW);
        for (int i = 0; i < visible; i++) {
            int idx = listScroll + i;
            if (idx >= pool.size()) break;
            BattlePassSeasonConfig.QuestTemplate q = pool.get(idx);
            int ry = listY + 4 + i * (rowH + 3);
            UiSurface.card(g, rightX + 5, ry, rightW - 10, rowH, SRETheme.CARD_BG, SRETheme.CARD_BORDER, UiSurface.RADIUS_ROW);
            String summary = q.title + " [" + BattlePassSeasonConfig.objectiveChineseName(q.objectiveType)
                    + " x" + q.target + "] +" + q.rewardXp + "XP"
                    + (q.rewardVouchers > 0 ? (" +" + q.rewardVouchers + "券") : "")
                    + (q.rewardCoins > 0 ? (" +" + q.rewardCoins + "金") : "");
            g.drawString(font, font.plainSubstrByWidth(summary, rightW - 56), rightX + 10, ry + 7, SRETheme.IVORY, false);
            drawBtn(g, rightX + rightW - 40, ry + 2, 30, 18, "删", SRETheme.SIGNAL, true, mx, my, () -> {
                playClick();
                pool.remove(idx);
            });
        }

        int formY = bodyY + bodyH - 110;
        int col = (rightW - 12) / 3;
        g.drawString(font, "ID", rightX, formY + 8, SRETheme.IVORY, false);
        g.drawString(font, "标题", rightX + col + 4, formY + 8, SRETheme.IVORY, false);
        g.drawString(font, "子键", rightX + col * 2 + 6, formY + 8, SRETheme.IVORY, false);
        g.drawString(font, "说明", rightX, formY + 30, SRETheme.IVORY, false);
        g.drawString(font, "目标", rightX, formY + 52, SRETheme.IVORY, false);
        g.drawString(font, "XP", rightX + 102, formY + 52, SRETheme.IVORY, false);
        g.drawString(font, "曜金券", rightX + 194, formY + 52, 0xFFF4C95D, false);
        g.drawString(font, "金币", rightX + 290, formY + 52, SRETheme.IVORY, false);

        String obj = BattlePassSeasonConfig.ALL_OBJECTIVES.get(questObjIdx % BattlePassSeasonConfig.ALL_OBJECTIVES.size());
        drawBtn(g, rightX + rightW - 140, formY + 25, 140, 18,
                "目标: " + BattlePassSeasonConfig.objectiveChineseName(obj), 0xFF68B6E8, true, mx, my, () -> {
                    playClick();
                    questObjIdx = (questObjIdx + 1) % BattlePassSeasonConfig.ALL_OBJECTIVES.size();
                });

        drawBtn(g, rightX, formY + 72, 134, 20, "+ 添加至当前任务池", 0xFF5CE09A, true, mx, my, () -> {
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
        int splitW = (int) (rightW * 0.44F);
        int leftX = rightX;
        int exX = rightX + splitW + 10;
        int exW = rightW - splitW - 10;

        // ── 左半屏：全部已上架商品货架列表（支持点击载入编辑、上下排序、复制、删除、新建） ──
        UiSurface.card(g, leftX, bodyY, splitW, bodyH, SRETheme.OBSIDIAN_DEEP, SRETheme.GOLD, UiSurface.RADIUS_ROW);
        g.drawString(font, "已上架商品 (" + draftSeason.exchangeShop.size() + ")", leftX + 8, bodyY + 6, 0xFFF4C95D, false);
        drawBtn(g, leftX + splitW - 76, bodyY + 3, 72, 17, "+ 新建商品", 0xFF5CE09A, true, mx, my, () -> {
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
            setLocalOk("已新建商品，请在右侧点「+ 从图标货架添加物品」自由拼装礼包");
        });

        List<BattlePassSeasonConfig.ExchangeOffer> offers = draftSeason.exchangeShop;
        int rowH = 38;
        int visible = Math.max(1, (bodyH - 26) / (rowH + 4));
        listScroll = Math.max(0, Math.min(Math.max(0, offers.size() - visible), listScroll));

        for (int i = 0; i < visible; i++) {
            int idx = listScroll + i;
            if (idx >= offers.size()) break;
            BattlePassSeasonConfig.ExchangeOffer o = offers.get(idx);
            int ry = bodyY + 24 + i * (rowH + 4);
            boolean sel = idx == selectedOfferIdx;
            boolean hov = !isPickerOpen() && mx >= leftX + 5 && mx < leftX + splitW - 5 && my >= ry && my < ry + rowH;
            UiSurface.controlCard(g, leftX + 5, ry, splitW - 10, rowH, hov ? 0.9F : 0.0F, sel, true,
                    sel ? 0xFFF4C95D : SRETheme.CARD_BORDER, 1.0F);

            if (!o.rewards.isEmpty()) {
                PassRewardIconRenderer.drawIcon(g, font, o.rewards.get(0), leftX + 9, ry + 8, 22, false);
            }
            int tx = leftX + 36;
            int tw = Math.max(40, splitW - 114);
            g.drawString(font, font.plainSubstrByWidth(o.name, tw), tx, ry + 5, sel ? 0xFFFFF4CC : SRETheme.IVORY, false);
            String meta = o.costVouchers + "券 · " + o.rewards.size() + "件 · "
                    + (o.limitPerPlayer > 0 ? ("限" + o.limitPerPlayer) : "不限");
            g.drawString(font, font.plainSubstrByWidth(meta, tw), tx, ry + 18, 0xFFF4C95D, false);

            // 点击卡片主体载入编辑
            if (!isPickerOpen()) {
                hitBoxes.add(new HitBox(leftX + 5, ry, splitW - 82, rowH, () -> {
                    if (selectedOfferIdx != idx) {
                        syncOfferInputsToSelected();
                        selectedOfferIdx = idx;
                        playClick();
                        rebuildWidgetsForTab();
                    }
                }));
            }

            // 操作微按钮：上移 / 下移 / 复制 / 删
            int bx = leftX + splitW - 72;
            drawBtn(g, bx, ry + 3, 16, 15, "^", SRETheme.BORDER, idx > 0, mx, my, () -> {
                syncOfferInputsToSelected();
                var tmp = offers.get(idx - 1);
                offers.set(idx - 1, offers.get(idx));
                offers.set(idx, tmp);
                selectedOfferIdx = idx - 1;
                playClick();
                rebuildWidgetsForTab();
            });
            drawBtn(g, bx + 18, ry + 3, 16, 15, "v", SRETheme.BORDER, idx < offers.size() - 1, mx, my, () -> {
                syncOfferInputsToSelected();
                var tmp = offers.get(idx + 1);
                offers.set(idx + 1, offers.get(idx));
                offers.set(idx, tmp);
                selectedOfferIdx = idx + 1;
                playClick();
                rebuildWidgetsForTab();
            });
            drawBtn(g, bx + 36, ry + 3, 30, 15, "复制", 0xFF68B6E8, true, mx, my, () -> {
                syncOfferInputsToSelected();
                BattlePassSeasonConfig.ExchangeOffer dup = GSON.fromJson(GSON.toJson(o), BattlePassSeasonConfig.ExchangeOffer.class);
                dup.id = o.id + "_copy";
                dup.name = o.name + "(副本)";
                offers.add(idx + 1, dup.normalized());
                selectedOfferIdx = idx + 1;
                playClick();
                rebuildWidgetsForTab();
            });
            drawBtn(g, bx + 36, ry + 20, 30, 15, "删除", SRETheme.SIGNAL, true, mx, my, () -> {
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
            g.drawCenteredString(font, "请点击左侧任意已上架商品编辑，或点「+ 新建商品」", exX + exW / 2, bodyY + bodyH / 2, SRETheme.MUTED);
            return;
        }

        g.drawString(font, "正在编辑商品 #" + (selectedOfferIdx + 1) + "（修改后点下方应用，最后点右上保存赛季）",
                exX + 8, bodyY + 6, 0xFFF4C95D, false);

        int fy = bodyY + 26;
        g.drawString(font, "ID", exX + 8, fy, SRETheme.IVORY, false);
        g.drawString(font, "名称", exX + 8, fy + 21, SRETheme.IVORY, false);
        g.drawString(font, "描述", exX + 8, fy + 42, SRETheme.IVORY, false);
        g.drawString(font, "售价券", exX + 8, fy + 63, 0xFFF4C95D, false);
        g.drawString(font, "限购", exX + 108, fy + 63, SRETheme.IVORY, false);
        g.drawString(font, "需Lv", exX + 194, fy + 63, SRETheme.IVORY, false);

        drawBtn(g, exX + 8, fy + 82, 118, 18,
                offerRequirePremium ? "要求解锁进阶轨：是" : "要求解锁进阶轨：否",
                offerRequirePremium ? 0xFFF4C95D : SRETheme.BORDER, true, mx, my, () -> {
                    playClick();
                    offerRequirePremium = !offerRequirePremium;
                    cur.requirePremium = offerRequirePremium;
                });

        drawBtn(g, exX + 132, fy + 82, exW - 140, 18, "+ 从图标货架添加礼包物品", 0xFF5CE09A, true, mx, my, () -> {
            syncOfferInputsToSelected();
            playClick();
            picker.open("添加物品到兑换阁商品：" + cur.name, snapshot.catalog(), rw -> {
                cur.rewards.add(rw);
                setLocalOk("已添加至商品礼包：" + PassRewardIconRenderer.friendlyName(rw, snapshot.catalog()));
            });
        });

        // 多奖励礼包图标区
        int packY = fy + 106;
        int packH = bodyY + bodyH - packY - 32;
        UiSurface.card(g, exX + 8, packY, exW - 16, packH, SRETheme.CARD_BG, SRETheme.CARD_BORDER, UiSurface.RADIUS_ROW);
        g.drawString(font, "礼包包含物品 (" + cur.rewards.size() + " 件，点击任意条目右侧可移除)",
                exX + 14, packY + 5, SRETheme.GILT, false);

        int iy = packY + 19;
        for (int i = 0; i < cur.rewards.size(); i++) {
            if (iy + 22 > packY + packH - 4) break;
            final int rIdx = i;
            PassReward rw = cur.rewards.get(i);
            UiSurface.card(g, exX + 12, iy, exW - 24, 21, 0xCC14111E, SRETheme.BORDER, UiSurface.RADIUS_ROW);
            PassRewardIconRenderer.drawIcon(g, font, rw, exX + 15, iy + 2, 17, false);
            g.drawString(font, font.plainSubstrByWidth(PassRewardIconRenderer.friendlyName(rw, snapshot.catalog()), exW - 86),
                    exX + 36, iy + 6, PassRewardIconRenderer.qualityAccent(rw), false);
            drawBtn(g, exX + exW - 44, iy + 2, 26, 16, "移", SRETheme.SIGNAL, true, mx, my, () -> {
                playClick();
                cur.rewards.remove(rIdx);
            });
            iy += 23;
        }
        if (cur.rewards.isEmpty()) {
            g.drawCenteredString(font, "商品礼包为空，请点上方「+ 从图标货架添加礼包物品」",
                    exX + exW / 2, packY + packH / 2, SRETheme.MUTED);
        }

        // 底部应用更新按钮
        drawBtn(g, exX + 8, bodyY + bodyH - 26, exW - 16, 20, "应用修改到此商品（实时刷新左侧列表）",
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
        g.drawString(font, "在线玩家即时运营台（无需手敲命令，服务端权限校验后立刻生效）",
                rightX + 12, bodyY + 10, 0xFF7CAEE8, false);
        g.drawString(font, "目标玩家：", rightX + 12, bodyY + 33, SRETheme.IVORY, false);
        g.drawString(font, "数量/经验：", rightX + 12, bodyY + 61, SRETheme.IVORY, false);

        drawBtn(g, rightX + 246, bodyY + 28, 108, 18, "切换在线玩家", 0xFF68B6E8,
                !snapshot.catalog().onlinePlayers().isEmpty(), mx, my, () -> {
                    List<String> ps = snapshot.catalog().onlinePlayers();
                    if (!ps.isEmpty() && opPlayerBox != null) {
                        playClick();
                        opPlayerBox.setValue(ps.get(onlinePlayerPickCursor % ps.size()));
                        onlinePlayerPickCursor++;
                    }
                });

        int by = bodyY + 92;
        drawBtn(g, rightX + 12, by, 104, 24, "+ 发放曜金券", 0xFFF4C95D, true, mx, my,
                () -> sendPlayerOp(PassAdminActionC2SPayload.ACT_PLAYER_VOUCHER_GIVE));
        drawBtn(g, rightX + 122, by, 104, 24, "- 扣除曜金券", SRETheme.SIGNAL, true, mx, my,
                () -> sendPlayerOp(PassAdminActionC2SPayload.ACT_PLAYER_VOUCHER_TAKE));
        drawBtn(g, rightX + 232, by, 114, 24, "+ 发放通行证XP", 0xFF5CE09A, true, mx, my,
                () -> sendPlayerOp(PassAdminActionC2SPayload.ACT_PLAYER_ADD_XP));
        drawBtn(g, rightX + 12, by + 32, 134, 24, "授权解锁进阶通行证", 0xFFF4C95D, true, mx, my,
                () -> sendPlayerOp(PassAdminActionC2SPayload.ACT_PLAYER_UNLOCK_PREMIUM));
        drawBtn(g, rightX + 152, by + 32, 134, 24, "重置今日火漆密约", 0xFFE05A5A, true, mx, my,
                () -> sendPlayerOp(PassAdminActionC2SPayload.ACT_PLAYER_RESET_PACT));
    }

    private void renderBottomStatus(GuiGraphics g) {
        int y = panelY + panelH - 22;
        UiSurface.brassRailDivider(g, panelX + 10, y - 4, panelW - 20, SRETheme.GOLD, 0.45F);
        String msg = statusText.isEmpty()
                ? "零代码上架提示：轨程、道岔与兑换阁均可直接点击「图标货架」选图标添加，无需手输代码标签。"
                : statusText;
        int color = statusText.isEmpty() ? SRETheme.MUTED : (statusError ? 0xFFFF7A7A : 0xFF7AF0AD);
        g.drawString(font, font.plainSubstrByWidth(msg, panelW - 24), panelX + 12, y + 2, color, false);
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
        if (mouseX < rightX) {
            seasonListScroll = Math.max(0, seasonListScroll + dir);
            return true;
        }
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
