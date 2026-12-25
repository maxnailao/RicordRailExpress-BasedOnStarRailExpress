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
 * 赛季通行证游戏内全功能管理员可视化编辑器（仅权限 >= 2 可保存，纯 2D 月夜曜石黄铜风格）。
 * <p>
 * 支持：
 * <ul>
 *     <li>左栏：赛季切换、新建空白、一键生成 50 级标准骨架、复制选中赛季为新期、重载硬盘 JSON；</li>
 *     <li>子页 1：赛季基础参数与全局防刷门槛可视化配置；</li>
 *     <li>子页 2：1..N 级双轨奖励表逐级编辑（13 类奖励 + 服内资产目录快选）；</li>
 *     <li>子页 3：每日 / 每周 / 赛季任务池与周常活跃里程碑编辑；</li>
 *     <li>子页 4：赛季兑换阁商品编辑 + 在线玩家运营快捷台（发/扣曜金券、加 XP、授权进阶轨）。</li>
 * </ul>
 */
@Environment(EnvType.CLIENT)
public class BattlePassAdminScreen extends Screen {
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();

    private static final int SUB_BASIC = 0;
    private static final int SUB_TIERS = 1;
    private static final int SUB_QUESTS = 2;
    private static final int SUB_SHOP_OPS = 3;

    private static final List<String> FACTION_KEYS = List.of("killer", "civilian", "neutral", "neutral_for_killer");

    @Nullable
    private final Screen parent;

    private BattlePassClientCache.AdminSnapshot snapshot;
    private BattlePassSeasonConfig draftSeason;
    private BattlePassGlobalConfig draftGlobal;

    private int subTab = SUB_BASIC;
    private int editLevel = 1;
    private int questPoolKind = 0; // 0=每日, 1=每周, 2=赛季
    private int listScroll = 0;
    private int seasonListScroll = 0;

    // 奖励编辑器暂存状态
    private int rewardTypeIdx = 0;
    private int factionKeyIdx = 0;
    private int catalogPickCursor = 0;

    // 任务编辑器目标类型索引
    private int questObjIdx = 0;
    // 兑换阁新商品是否要求进阶轨
    private boolean offerRequirePremium = false;
    private int onlinePlayerPickCursor = 0;

    private String statusText = "";
    private boolean statusError = false;

    private int panelX, panelY, panelW, panelH;
    private int leftW, rightX, rightW, bodyY, bodyH;

    private final List<HitBox> hitBoxes = new ArrayList<>();

    // ── EditBox 控件集合（按当前子页重建） ──
    private EditBox newSeasonIdBox;
    // Sub 0: 基础 + 全局防刷
    private EditBox titleBox, subtitleBox, accentBox, startAtBox, endAtBox;
    private EditBox maxLevelBox, xpPerLevelBox, premPriceBox, ovStepBox, ovMaxBox;
    private EditBox minPlayersBox, minDurationBox, dailyCapBox, weeklyMvpCapBox, mvpVoucherBox;
    // Sub 1: 奖励编辑器
    private EditBox rwAmountBox, rwIdBox, rwItemTypeBox, rwSkinNameBox, rwCmdBox, rwDisplayBox, rwFallbackBox;
    // Sub 2: 任务池编辑器
    private EditBox qIdBox, qTitleBox, qDescBox, qKeyBox, qTargetBox, qXpBox, qVoucherBox, qCoinBox;
    private EditBox wmReqBox, wmXpBox, wmVoucherBox;
    // Sub 3: 兑换阁 + 玩家运营
    private EditBox exIdBox, exNameBox, exDescBox, exCostBox, exLimitBox, exReqLvBox;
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
    }

    public void applySnapshot(BattlePassClientCache.AdminSnapshot next) {
        if (next == null) return;
        this.snapshot = next;
        this.draftSeason = cloneSeason(next.selectedSeason());
        this.draftGlobal = next.globalConfig().copy();
        this.editLevel = Math.max(1, Math.min(this.draftSeason.maxLevel, this.editLevel));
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
        panelW = Math.min(790, Math.max(540, this.width - 20));
        panelH = Math.min(454, Math.max(300, this.height - 22));
        panelX = (this.width - panelW) / 2;
        panelY = (this.height - panelH) / 2;

        leftW = 152;
        rightX = panelX + leftW + 16;
        rightW = panelW - leftW - 26;
        bodyY = panelY + 66;
        bodyH = panelH - 102;

        rebuildWidgetsForTab();
    }

    private void rebuildWidgetsForTab() {
        clearWidgets();

        // 左栏：新建赛季 ID 输入框
        newSeasonIdBox = addInput(panelX + 10, panelY + panelH - 116, leftW - 10, 18, "新赛季ID (如 s2_winter)", "s2_new_season");

        switch (subTab) {
            case SUB_BASIC -> buildBasicInputs();
            case SUB_TIERS -> buildRewardInputs();
            case SUB_QUESTS -> buildQuestInputs();
            case SUB_SHOP_OPS -> buildShopAndOpsInputs();
            default -> {
            }
        }
    }

    private void buildBasicInputs() {
        int colW = (rightW - 16) / 2;
        int x1 = rightX;
        int x2 = rightX + colW + 16;
        int y = bodyY + 18;

        titleBox = addInput(x1 + 52, y, colW - 54, 16, "赛季标题", draftSeason.title);
        subtitleBox = addInput(x1 + 52, y + 22, colW - 54, 16, "副标题", draftSeason.subtitle);
        accentBox = addInput(x1 + 52, y + 44, colW - 54, 16, "#D4AF37", draftSeason.accentColor);
        startAtBox = addInput(x1 + 52, y + 66, colW - 54, 16, "yyyy-MM-dd", draftSeason.startAt);
        endAtBox = addInput(x1 + 52, y + 88, colW - 54, 16, "yyyy-MM-dd", draftSeason.endAt);

        maxLevelBox = addInput(x1 + 52, y + 114, 56, 16, "50", String.valueOf(draftSeason.maxLevel));
        xpPerLevelBox = addInput(x1 + 164, y + 114, Math.max(46, colW - 166), 16, "1000", String.valueOf(draftSeason.xpPerLevel));
        premPriceBox = addInput(x1 + 52, y + 136, 56, 16, "600", String.valueOf(draftSeason.premiumPriceVouchers));
        ovStepBox = addInput(x1 + 164, y + 136, Math.max(46, colW - 166), 16, "1000", String.valueOf(draftSeason.overflow.xpStep));
        ovMaxBox = addInput(x1 + 72, y + 158, 60, 16, "30", String.valueOf(draftSeason.overflow.maxClaims));

        // 右侧全局防刷门槛
        minPlayersBox = addInput(x2 + 86, y + 44, colW - 88, 16, "4", String.valueOf(draftGlobal.minPlayers));
        minDurationBox = addInput(x2 + 86, y + 66, colW - 88, 16, "60", String.valueOf(draftGlobal.minDurationSeconds));
        dailyCapBox = addInput(x2 + 86, y + 88, colW - 88, 16, "1200", String.valueOf(draftGlobal.dailyMatchXpCap));
        weeklyMvpCapBox = addInput(x2 + 86, y + 110, colW - 88, 16, "30", String.valueOf(draftGlobal.weeklyMvpVoucherCap));
        mvpVoucherBox = addInput(x2 + 86, y + 132, colW - 88, 16, "3", String.valueOf(draftGlobal.mvpVoucherPerMatch));
    }

    private void buildRewardInputs() {
        int formY = bodyY + bodyH - 96;
        int wHalf = (rightW - 14) / 2;
        rwAmountBox = addInput(rightX + 156, formY + 4, 52, 16, "数量", "100");
        rwFallbackBox = addInput(rightX + 278, formY + 4, Math.max(50, rightW - 282), 16, "重复折算金币", "100");

        rwIdBox = addInput(rightX + 58, formY + 26, wHalf - 62, 16, "资产ID (箱/钥/贴纸/音乐盒/称号)", "");
        rwDisplayBox = addInput(rightX + wHalf + 66, formY + 26, Math.max(60, wHalf - 66), 16, "自定义显示名(可选)", "");

        rwItemTypeBox = addInput(rightX + 58, formY + 48, 88, 16, "revolver/knife/hat", "revolver");
        rwSkinNameBox = addInput(rightX + 206, formY + 48, Math.max(60, rightW - 210), 16, "皮肤名称 skinName", "");

        rwCmdBox = addInput(rightX + 58, formY + 70, Math.max(80, rightW - 230), 16, "指令 (可用 {player} {uuid})", "");
    }

    private void buildQuestInputs() {
        int formY = bodyY + bodyH - 114;
        int col = (rightW - 12) / 3;
        wmReqBox = addInput(rightX + 106, bodyY + 2, 34, 15, "4", String.valueOf(draftSeason.weeklyMilestone.requiredWeeklyCount));
        wmXpBox = addInput(rightX + 186, bodyY + 2, 46, 15, "500", String.valueOf(draftSeason.weeklyMilestone.bonusXp));
        int curWmVoucher = 0;
        for (PassReward r : draftSeason.weeklyMilestone.rewards) {
            if (PassReward.TYPE_VOUCHER.equals(r.type)) curWmVoucher += r.amount;
        }
        wmVoucherBox = addInput(rightX + 286, bodyY + 2, 44, 15, "25", String.valueOf(curWmVoucher));

        qIdBox = addInput(rightX + 44, formY + 4, col - 48, 16, "任务ID", "q_custom_1");
        qTitleBox = addInput(rightX + col + 46, formY + 4, col - 50, 16, "标题", "新通行证任务");
        qKeyBox = addInput(rightX + col * 2 + 48, formY + 4, Math.max(40, col - 48), 16, "子键(可选)", "");

        qDescBox = addInput(rightX + 44, formY + 26, rightW - 190, 16, "任务说明", "完成对局目标");

        qTargetBox = addInput(rightX + 44, formY + 48, 48, 16, "目标数", "3");
        qXpBox = addInput(rightX + 132, formY + 48, 56, 16, "XP", "200");
        qVoucherBox = addInput(rightX + 236, formY + 48, 48, 16, "曜金券", "0");
        qCoinBox = addInput(rightX + 324, formY + 48, 56, 16, "金币", "50");
    }

    private void buildShopAndOpsInputs() {
        int formY = bodyY + bodyH - 126;
        int col = (rightW - 12) / 3;
        exIdBox = addInput(rightX + 42, formY + 2, col - 46, 16, "商品ID", "ex_item_1");
        exNameBox = addInput(rightX + col + 42, formY + 2, col - 46, 16, "商品名", "赛季限定礼");
        exCostBox = addInput(rightX + col * 2 + 48, formY + 2, Math.max(40, col - 48), 16, "曜金券", "150");

        exDescBox = addInput(rightX + 42, formY + 22, rightW - 230, 16, "描述", "赛季兑换阁限定");
        exLimitBox = addInput(rightX + rightW - 144, formY + 22, 42, 16, "限购", "1");
        exReqLvBox = addInput(rightX + rightW - 56, formY + 22, 46, 16, "需Lv", "10");

        // 新商品奖励字段（复用精简输入）
        rwAmountBox = addInput(rightX + 152, formY + 42, 46, 16, "数量", "1");
        rwIdBox = addInput(rightX + 242, formY + 42, Math.max(60, rightW - 350), 16, "资产ID/类型", "");

        // 玩家快捷运营行
        int opsY = bodyY + bodyH - 42;
        String defaultPlayer = snapshot.catalog().onlinePlayers().isEmpty()
                ? (minecraft != null && minecraft.player != null ? minecraft.player.getGameProfile().getName() : "")
                : snapshot.catalog().onlinePlayers().get(0);
        opPlayerBox = addInput(rightX + 48, opsY + 14, 118, 16, "在线玩家名", defaultPlayer);
        opNumBox = addInput(rightX + 206, opsY + 14, 58, 16, "数量", "100");
    }

    private EditBox addInput(int x, int y, int w, int h, String hint, String value) {
        EditBox box = new EditBox(font, x, y, Math.max(30, w), h, Component.literal(hint));
        box.setMaxLength(256);
        box.setValue(value == null ? "" : value);
        box.setHint(Component.literal(hint));
        addRenderableWidget(box);
        return box;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // 空实现防模糊
    }

    @Override
    public void onClose() {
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
                "赛季通行证 · 管理员全功能编辑器", "编辑对象：" + draftSeason.seasonId);

        drawBtn(g, panelX + panelW - 26, panelY + 5, 20, 20, "X", SRETheme.SIGNAL, true, mouseX, mouseY, this::onClose);

        // 顶部子页签 + 保存总按钮
        renderSubTabs(g, mouseX, mouseY);

        // 左栏赛季列表
        renderLeftSeasonSidebar(g, mouseX, mouseY);

        // 右栏当前编辑子页
        switch (subTab) {
            case SUB_BASIC -> renderBasicTab(g, mouseX, mouseY);
            case SUB_TIERS -> renderTiersTab(g, mouseX, mouseY);
            case SUB_QUESTS -> renderQuestsTab(g, mouseX, mouseY);
            case SUB_SHOP_OPS -> renderShopAndOpsTab(g, mouseX, mouseY);
            default -> {
            }
        }

        // 底部状态栏
        renderBottomStatus(g);

        super.render(g, mouseX, mouseY, partialTick);
    }

    private void renderSubTabs(GuiGraphics g, int mx, int my) {
        int y = panelY + 36;
        String[] tabs = {"1. 基础与防刷", "2. 双轨奖励表", "3. 任务与周常", "4. 兑换阁与运营"};
        int w = 98;
        for (int i = 0; i < tabs.length; i++) {
            final int idx = i;
            int tx = rightX + i * (w + 4);
            boolean active = subTab == i;
            drawBtn(g, tx, y, w, 22, tabs[i], active ? 0xFFF4C95D : SRETheme.BORDER, true, mx, my, () -> {
                syncInputsToDraft();
                playClick();
                subTab = idx;
                listScroll = 0;
                rebuildWidgetsForTab();
            });
        }
        // 右上角主保存按钮
        int saveW = 114;
        drawBtn(g, panelX + panelW - saveW - 10, y, saveW, 22, "校验并保存赛季", 0xFF5CE09A, true, mx, my, this::saveCurrentSeason);
        UiSurface.brassRailDivider(g, rightX, y + 25, rightW, SRETheme.GOLD, 0.55F);
    }

    private void renderLeftSeasonSidebar(GuiGraphics g, int mx, int my) {
        int x = panelX + 8;
        int y = panelY + 36;
        int w = leftW;
        int h = panelH - 68;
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
            boolean hov = mx >= x + 4 && mx < x + w - 4 && my >= ry && my < ry + rowH;
            UiSurface.controlCard(g, x + 4, ry, w - 8, rowH, hov ? 0.9F : 0.0F, selected, true,
                    s.active() ? 0xFFF4C95D : SRETheme.BORDER, 1.0F);
            String top = (s.active() ? "[当前] " : "") + s.seasonId();
            g.drawString(font, font.plainSubstrByWidth(top, w - 16), x + 8, ry + 4,
                    s.active() ? 0xFFF4C95D : SRETheme.IVORY, false);
            g.drawString(font, font.plainSubstrByWidth(s.title() + " (" + s.maxLevel() + "级)", w - 16),
                    x + 8, ry + 16, SRETheme.MUTED, false);
            hitBoxes.add(new HitBox(x + 4, ry, w - 8, rowH, () -> {
                playClick();
                BattlePassClientCache.sendAdminAction(PassAdminActionC2SPayload.ACT_SELECT_SEASON, s.seasonId(), "", "");
            }));
        }

        // 底部快捷运营按钮
        int by = panelY + panelH - 94;
        drawBtn(g, x + 2, by, w - 4, 18, "一键生成50级骨架", 0xFFF4C95D, true, mx, my, () -> {
            playClick();
            String id = newSeasonIdBox == null ? "s2_new" : newSeasonIdBox.getValue().trim();
            if (id.isEmpty()) { setLocalError("请先填写新赛季 ID"); return; }
            BattlePassClientCache.sendAdminAction(PassAdminActionC2SPayload.ACT_GENERATE_50, id, "", "");
        });
        drawBtn(g, x + 2, by + 20, w - 4, 18, "复制选中赛季为新期", 0xFF68B6E8, true, mx, my, () -> {
            playClick();
            String id = newSeasonIdBox == null ? "" : newSeasonIdBox.getValue().trim();
            if (id.isEmpty()) { setLocalError("请先填写目标新赛季 ID"); return; }
            BattlePassClientCache.sendAdminAction(PassAdminActionC2SPayload.ACT_CLONE_SEASON, draftSeason.seasonId, id, "");
        });
        drawBtn(g, x + 2, by + 40, (w - 8) / 2, 18, "建空白", SRETheme.BORDER, true, mx, my, () -> {
            playClick();
            String id = newSeasonIdBox == null ? "" : newSeasonIdBox.getValue().trim();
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
        int colW = (rightW - 16) / 2;
        int x1 = rightX;
        int x2 = rightX + colW + 16;
        int y = bodyY;

        g.drawString(font, "赛季基础设置（" + draftSeason.seasonId + "）", x1, y + 4, 0xFFF4C95D, false);
        int fy = y + 22;
        g.drawString(font, "标题", x1, fy, SRETheme.IVORY, false);
        g.drawString(font, "副标题", x1, fy + 22, SRETheme.IVORY, false);
        g.drawString(font, "主题色", x1, fy + 44, SRETheme.IVORY, false);
        g.drawString(font, "开始日", x1, fy + 66, SRETheme.IVORY, false);
        g.drawString(font, "结束日", x1, fy + 88, SRETheme.IVORY, false);
        g.drawString(font, "总级数", x1, fy + 114, SRETheme.IVORY, false);
        g.drawString(font, "每级XP", x1 + 116, fy + 114, SRETheme.IVORY, false);
        g.drawString(font, "进阶券", x1, fy + 136, SRETheme.IVORY, false);
        g.drawString(font, "循环XP", x1 + 116, fy + 136, SRETheme.IVORY, false);
        g.drawString(font, "循环上限轮", x1, fy + 158, SRETheme.IVORY, false);

        drawBtn(g, x1 + 140, fy + 154, Math.max(80, colW - 142), 20,
                draftSeason.overflow.enabled ? "满级循环：开启" : "满级循环：关闭",
                draftSeason.overflow.enabled ? 0xFF5CE09A : SRETheme.BORDER, true, mx, my, () -> {
                    playClick();
                    draftSeason.overflow.enabled = !draftSeason.overflow.enabled;
                });

        // 右栏：全局防刷门槛
        g.drawString(font, "全局运营开关与防刷门槛（0=关闭限制）", x2, y + 4, 0xFF7CAEE8, false);
        drawBtn(g, x2, fy - 2, colW / 2 - 3, 18,
                draftGlobal.enabled ? "通行证总开关：开" : "通行证总开关：关",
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

        g.drawString(font, "最低开局人数", x2, fy + 44, SRETheme.IVORY, false);
        g.drawString(font, "最低时长(秒)", x2, fy + 66, SRETheme.IVORY, false);
        g.drawString(font, "日对局XP上限", x2, fy + 88, SRETheme.IVORY, false);
        g.drawString(font, "周MVP券上限", x2, fy + 110, SRETheme.IVORY, false);
        g.drawString(font, "单次MVP给券", x2, fy + 132, SRETheme.IVORY, false);

        drawBtn(g, x2, fy + 158, colW, 22, "保存全局开关与防刷配置", 0xFF7CAEE8, true, mx, my, this::saveGlobalConfig);
    }

    // =========================================================================
    // 子页 2：双轨奖励逐级可视化编辑
    // =========================================================================

    private void renderTiersTab(GuiGraphics g, int mx, int my) {
        int y = bodyY;
        editLevel = Math.max(1, Math.min(draftSeason.maxLevel, editLevel));
        BattlePassSeasonConfig.TierConfig tier = draftSeason.getTier(editLevel);
        if (tier == null) return;

        // 顶部等级导航条
        drawBtn(g, rightX, y, 26, 20, "-5", SRETheme.BORDER, editLevel > 1, mx, my,
                () -> { playClick(); editLevel = Math.max(1, editLevel - 5); });
        drawBtn(g, rightX + 30, y, 22, 20, "<", SRETheme.GOLD, editLevel > 1, mx, my,
                () -> { playClick(); editLevel = Math.max(1, editLevel - 1); });
        UiSurface.card(g, rightX + 56, y, 86, 20, SRETheme.OBSIDIAN_DEEP, 0xFFF4C95D, UiSurface.RADIUS_ROW);
        g.drawCenteredString(font, "Lv." + editLevel + " / " + draftSeason.maxLevel, rightX + 99, y + 6, 0xFFF4C95D);
        drawBtn(g, rightX + 146, y, 22, 20, ">", SRETheme.GOLD, editLevel < draftSeason.maxLevel, mx, my,
                () -> { playClick(); editLevel = Math.min(draftSeason.maxLevel, editLevel + 1); });
        drawBtn(g, rightX + 172, y, 26, 20, "+5", SRETheme.BORDER, editLevel < draftSeason.maxLevel, mx, my,
                () -> { playClick(); editLevel = Math.min(draftSeason.maxLevel, editLevel + 5); });

        drawBtn(g, rightX + 206, y, 86, 20, tier.milestone ? "里程碑：是" : "里程碑：否",
                tier.milestone ? 0xFFF4C95D : SRETheme.BORDER, true, mx, my, () -> {
                    playClick();
                    tier.milestone = !tier.milestone;
                });

        // 左右两列显示该级免费轨与进阶轨已有奖励
        int listY = y + 26;
        int listH = bodyH - 128;
        int colW = (rightW - 10) / 2;

        renderRewardColumn(g, rightX, listY, colW, listH, "Lv." + editLevel + " 免费轨奖励", tier.free, SRETheme.GOLD, mx, my);
        renderRewardColumn(g, rightX + colW + 10, listY, colW, listH, "Lv." + editLevel + " 进阶轨奖励", tier.premium, 0xFFF4C95D, mx, my);

        // 底部：13 类奖励构造器
        int formY = bodyY + bodyH - 96;
        UiSurface.brassRailDivider(g, rightX, formY - 4, rightW, SRETheme.GOLD, 0.55F);
        String curType = PassReward.ALL_TYPES.get(rewardTypeIdx % PassReward.ALL_TYPES.size());

        drawBtn(g, rightX, formY + 3, 120, 18, "类型: " + PassReward.typeChineseName(curType), 0xFFF4C95D, true, mx, my, () -> {
            playClick();
            rewardTypeIdx = (rewardTypeIdx + 1) % PassReward.ALL_TYPES.size();
        });
        g.drawString(font, "数量", rightX + 126, formY + 8, SRETheme.IVORY, false);
        g.drawString(font, "重复折算", rightX + 216, formY + 8, SRETheme.IVORY, false);

        g.drawString(font, "资产ID", rightX, formY + 30, SRETheme.IVORY, false);
        g.drawString(font, "显示名", rightX + (rightW - 14) / 2 + 12, formY + 30, SRETheme.IVORY, false);
        g.drawString(font, "皮肤类", rightX, formY + 52, SRETheme.IVORY, false);
        g.drawString(font, "皮肤名", rightX + 154, formY + 52, SRETheme.IVORY, false);
        g.drawString(font, "指令", rightX, formY + 74, SRETheme.IVORY, false);

        // 快捷按钮：从资产库快选 / 切阵营卡 / 加入免费轨 / 加入进阶轨
        int bx = rightX + rightW - 224;
        String extraLabel = PassReward.TYPE_FACTION_CARD.equals(curType)
                ? ("卡:" + FACTION_KEYS.get(factionKeyIdx % FACTION_KEYS.size()))
                : "资产库快选";
        drawBtn(g, bx, formY + 69, 72, 18, extraLabel, 0xFF68B6E8, true, mx, my, () -> {
            playClick();
            if (PassReward.TYPE_FACTION_CARD.equals(curType)) {
                factionKeyIdx = (factionKeyIdx + 1) % FACTION_KEYS.size();
            } else {
                pickFromCatalog(curType);
            }
        });
        drawBtn(g, bx + 76, formY + 69, 72, 18, "+ 免费轨", SRETheme.GOLD, true, mx, my, () -> {
            PassReward built = buildRewardFromInputs(curType);
            if (built != null) {
                playClick();
                tier.free.add(built);
                setLocalOk("已添加到 Lv." + editLevel + " 免费轨：" + built.label() + "（记得点右上角保存）");
            }
        });
        drawBtn(g, bx + 152, formY + 69, 72, 18, "+ 进阶轨", 0xFFF4C95D, true, mx, my, () -> {
            PassReward built = buildRewardFromInputs(curType);
            if (built != null) {
                playClick();
                tier.premium.add(built);
                setLocalOk("已添加到 Lv." + editLevel + " 进阶轨：" + built.label() + "（记得点右上角保存）");
            }
        });
    }

    private void renderRewardColumn(GuiGraphics g, int x, int y, int w, int h, String title,
                                    List<PassReward> list, int accent, int mx, int my) {
        UiSurface.card(g, x, y, w, h, SRETheme.OBSIDIAN_DEEP, accent, UiSurface.RADIUS_ROW);
        g.drawString(font, title + " (" + list.size() + ")", x + 8, y + 6, accent, false);
        int ry = y + 20;
        for (int i = 0; i < list.size(); i++) {
            if (ry + 20 > y + h - 4) break;
            final int idx = i;
            PassReward r = list.get(i);
            UiSurface.card(g, x + 5, ry, w - 10, 18, SRETheme.CARD_BG, SRETheme.CARD_BORDER, UiSurface.RADIUS_ROW);
            g.drawString(font, font.plainSubstrByWidth(r.label(), w - 50), x + 10, ry + 5, r.accentColor(), false);
            drawBtn(g, x + w - 34, ry + 1, 26, 16, "删", SRETheme.SIGNAL, true, mx, my, () -> {
                playClick();
                list.remove(idx);
            });
            ry += 21;
        }
        if (list.isEmpty()) {
            g.drawCenteredString(font, "暂无奖励", x + w / 2, y + h / 2, SRETheme.MUTED);
        }
    }

    // =========================================================================
    // 子页 3：任务池与周常活跃里程碑
    // =========================================================================

    private void renderQuestsTab(GuiGraphics g, int mx, int my) {
        int y = bodyY;
        // 顶部周常活跃里程碑参数条
        g.drawString(font, "周常礼: 完成数", rightX, y + 5, 0xFFF4C95D, false);
        g.drawString(font, "送XP", rightX + 148, y + 5, SRETheme.IVORY, false);
        g.drawString(font, "送曜金券", rightX + 238, y + 5, 0xFFF4C95D, false);

        String[] poolNames = {"每日池", "每周池", "赛季挑战"};
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            drawBtn(g, rightX + 340 + i * 64, y, 60, 18, poolNames[i],
                    questPoolKind == i ? 0xFFF4C95D : SRETheme.BORDER, true, mx, my, () -> {
                        playClick();
                        questPoolKind = idx;
                        listScroll = 0;
                    });
        }

        List<BattlePassSeasonConfig.QuestTemplate> pool = currentQuestPool();
        int listY = y + 24;
        int listH = bodyH - 144;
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

        // 底部新增任务表单
        int formY = bodyY + bodyH - 114;
        int col = (rightW - 12) / 3;
        g.drawString(font, "ID", rightX, formY + 8, SRETheme.IVORY, false);
        g.drawString(font, "标题", rightX + col + 4, formY + 8, SRETheme.IVORY, false);
        g.drawString(font, "子键", rightX + col * 2 + 6, formY + 8, SRETheme.IVORY, false);
        g.drawString(font, "说明", rightX, formY + 30, SRETheme.IVORY, false);
        g.drawString(font, "目标", rightX, formY + 52, SRETheme.IVORY, false);
        g.drawString(font, "XP", rightX + 104, formY + 52, SRETheme.IVORY, false);
        g.drawString(font, "曜金券", rightX + 196, formY + 52, 0xFFF4C95D, false);
        g.drawString(font, "金币", rightX + 292, formY + 52, SRETheme.IVORY, false);

        String obj = BattlePassSeasonConfig.ALL_OBJECTIVES.get(questObjIdx % BattlePassSeasonConfig.ALL_OBJECTIVES.size());
        drawBtn(g, rightX + rightW - 140, formY + 25, 140, 18,
                "目标: " + BattlePassSeasonConfig.objectiveChineseName(obj), 0xFF68B6E8, true, mx, my, () -> {
                    playClick();
                    questObjIdx = (questObjIdx + 1) % BattlePassSeasonConfig.ALL_OBJECTIVES.size();
                });

        drawBtn(g, rightX, formY + 72, 130, 20, "+ 添加至当前任务池", 0xFF5CE09A, true, mx, my, () -> {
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
    // 子页 4：赛季兑换阁编辑 + 在线玩家运营快捷台
    // =========================================================================

    private void renderShopAndOpsTab(GuiGraphics g, int mx, int my) {
        int y = bodyY;
        int listH = bodyH - 134;
        List<BattlePassSeasonConfig.ExchangeOffer> offers = draftSeason.exchangeShop;
        UiSurface.card(g, rightX, y, rightW, listH, SRETheme.OBSIDIAN_DEEP, SRETheme.BORDER, UiSurface.RADIUS_ROW);
        g.drawString(font, "赛季兑换阁商品列表 (" + offers.size() + ")", rightX + 8, y + 6, 0xFFF4C95D, false);

        int rowH = 22;
        int visible = Math.max(1, (listH - 22) / (rowH + 3));
        listScroll = Math.max(0, Math.min(Math.max(0, offers.size() - visible), listScroll));

        for (int i = 0; i < visible; i++) {
            int idx = listScroll + i;
            if (idx >= offers.size()) break;
            BattlePassSeasonConfig.ExchangeOffer o = offers.get(idx);
            int ry = y + 20 + i * (rowH + 3);
            UiSurface.card(g, rightX + 5, ry, rightW - 10, rowH, SRETheme.CARD_BG, SRETheme.CARD_BORDER, UiSurface.RADIUS_ROW);
            String txt = o.name + "  [" + o.costVouchers + "券 | 限" + o.limitPerPlayer
                    + " | Lv." + o.requireLevel + (o.requirePremium ? " | 进阶" : "") + "]";
            g.drawString(font, font.plainSubstrByWidth(txt, rightW - 56), rightX + 10, ry + 7, SRETheme.IVORY, false);
            drawBtn(g, rightX + rightW - 40, ry + 2, 30, 18, "删", SRETheme.SIGNAL, true, mx, my, () -> {
                playClick();
                offers.remove(idx);
            });
        }

        // 新增兑换商品表单
        int formY = bodyY + bodyH - 126;
        int col = (rightW - 12) / 3;
        g.drawString(font, "ID", rightX, formY + 6, SRETheme.IVORY, false);
        g.drawString(font, "名称", rightX + col + 4, formY + 6, SRETheme.IVORY, false);
        g.drawString(font, "售价券", rightX + col * 2 + 4, formY + 6, 0xFFF4C95D, false);

        g.drawString(font, "描述", rightX, formY + 26, SRETheme.IVORY, false);
        g.drawString(font, "限购", rightX + rightW - 178, formY + 26, SRETheme.IVORY, false);
        g.drawString(font, "需Lv", rightX + rightW - 92, formY + 26, SRETheme.IVORY, false);

        String curType = PassReward.ALL_TYPES.get(rewardTypeIdx % PassReward.ALL_TYPES.size());
        drawBtn(g, rightX, formY + 41, 114, 18, "奖: " + PassReward.typeChineseName(curType), 0xFFF4C95D, true, mx, my, () -> {
            playClick();
            rewardTypeIdx = (rewardTypeIdx + 1) % PassReward.ALL_TYPES.size();
        });
        g.drawString(font, "数", rightX + 124, formY + 46, SRETheme.IVORY, false);
        g.drawString(font, "ID", rightX + 210, formY + 46, SRETheme.IVORY, false);

        drawBtn(g, rightX + rightW - 102, formY + 41, 102, 18,
                offerRequirePremium ? "需进阶：是" : "需进阶：否",
                offerRequirePremium ? 0xFFF4C95D : SRETheme.BORDER, true, mx, my, () -> {
                    playClick();
                    offerRequirePremium = !offerRequirePremium;
                });

        drawBtn(g, rightX, formY + 62, 130, 18, "+ 上架兑换商品", 0xFF5CE09A, true, mx, my, () -> {
            PassReward rw = buildCompactReward(curType);
            if (rw == null) return;
            BattlePassSeasonConfig.ExchangeOffer o = new BattlePassSeasonConfig.ExchangeOffer();
            o.id = val(exIdBox);
            o.name = val(exNameBox);
            o.description = val(exDescBox);
            o.costVouchers = parseInt(exCostBox, 100);
            o.limitPerPlayer = parseInt(exLimitBox, 1);
            o.requireLevel = parseInt(exReqLvBox, 0);
            o.requirePremium = offerRequirePremium;
            o.rewards.add(rw);
            o.normalized();
            draftSeason.exchangeShop.add(o);
            playClick();
            setLocalOk("已上架兑换商品「" + o.name + "」（请点右上角保存赛季）");
        });

        // 在线玩家快捷运营条
        int opsY = bodyY + bodyH - 42;
        UiSurface.brassRailDivider(g, rightX, opsY - 2, rightW, 0xFF7CAEE8, 0.55F);
        g.drawString(font, "玩家运营快捷台（即时生效，免手敲指令）", rightX, opsY + 2, 0xFF7CAEE8, false);
        g.drawString(font, "玩家", rightX, opsY + 18, SRETheme.IVORY, false);
        g.drawString(font, "数值", rightX + 174, opsY + 18, SRETheme.IVORY, false);

        int ox = rightX + 272;
        drawBtn(g, ox, opsY + 13, 46, 18, "选人", 0xFF68B6E8, !snapshot.catalog().onlinePlayers().isEmpty(), mx, my, () -> {
            List<String> ps = snapshot.catalog().onlinePlayers();
            if (!ps.isEmpty() && opPlayerBox != null) {
                playClick();
                opPlayerBox.setValue(ps.get(onlinePlayerPickCursor % ps.size()));
                onlinePlayerPickCursor++;
            }
        });
        drawBtn(g, ox + 50, opsY + 13, 54, 18, "+曜金券", 0xFFF4C95D, true, mx, my,
                () -> sendPlayerOp(PassAdminActionC2SPayload.ACT_PLAYER_VOUCHER_GIVE));
        drawBtn(g, ox + 108, opsY + 13, 54, 18, "-曜金券", SRETheme.SIGNAL, true, mx, my,
                () -> sendPlayerOp(PassAdminActionC2SPayload.ACT_PLAYER_VOUCHER_TAKE));
        drawBtn(g, ox + 166, opsY + 13, 50, 18, "+XP", 0xFF5CE09A, true, mx, my,
                () -> sendPlayerOp(PassAdminActionC2SPayload.ACT_PLAYER_ADD_XP));
        drawBtn(g, ox + 220, opsY + 13, Math.max(54, rightX + rightW - (ox + 220)), 18, "解锁进阶", 0xFFF4C95D, true, mx, my,
                () -> sendPlayerOp(PassAdminActionC2SPayload.ACT_PLAYER_UNLOCK_PREMIUM));
    }

    private void renderBottomStatus(GuiGraphics g) {
        int y = panelY + panelH - 22;
        UiSurface.brassRailDivider(g, panelX + 10, y - 4, panelW - 20, SRETheme.GOLD, 0.45F);
        String msg = statusText.isEmpty() ? "提示：所有编辑操作在点击「校验并保存赛季」后自动原子写回 JSON 并热同步全服。" : statusText;
        int color = statusText.isEmpty() ? SRETheme.MUTED : (statusError ? 0xFFFF7A7A : 0xFF7AF0AD);
        g.drawString(font, font.plainSubstrByWidth(msg, panelW - 24), panelX + 12, y + 2, color, false);
    }

    // =========================================================================
    // 数据回填与保存逻辑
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
            draftGlobal.normalized();
        } else if (subTab == SUB_QUESTS && wmReqBox != null) {
            draftSeason.weeklyMilestone.requiredWeeklyCount = parseInt(wmReqBox, 4);
            draftSeason.weeklyMilestone.bonusXp = parseInt(wmXpBox, 500);
            int wmV = parseInt(wmVoucherBox, 25);
            draftSeason.weeklyMilestone.rewards.removeIf(r -> PassReward.TYPE_VOUCHER.equals(r.type));
            if (wmV > 0) {
                draftSeason.weeklyMilestone.rewards.add(0, PassReward.voucher(wmV));
            }
        }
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

    @Nullable
    private PassReward buildRewardFromInputs(String type) {
        PassReward r = new PassReward();
        r.type = type;
        r.amount = parseInt(rwAmountBox, 1);
        r.id = val(rwIdBox);
        r.itemType = val(rwItemTypeBox);
        r.skinName = val(rwSkinNameBox);
        r.cardType = FACTION_KEYS.get(factionKeyIdx % FACTION_KEYS.size());
        r.command = val(rwCmdBox);
        r.displayName = val(rwDisplayBox);
        r.fallbackCoins = parseInt(rwFallbackBox, 0);
        String err = r.validate();
        if (err != null) {
            setLocalError(err);
            return null;
        }
        return r;
    }

    @Nullable
    private PassReward buildCompactReward(String type) {
        PassReward r = new PassReward();
        r.type = type;
        r.amount = parseInt(rwAmountBox, 1);
        String idVal = val(rwIdBox);
        if (PassReward.TYPE_SKIN.equals(type) && idVal.contains("/")) {
            int idx = idVal.indexOf('/');
            r.itemType = idVal.substring(0, idx);
            r.skinName = idVal.substring(idx + 1);
        } else if (PassReward.TYPE_FACTION_CARD.equals(type)) {
            r.cardType = idVal.isEmpty() ? "killer" : idVal;
        } else if (PassReward.TYPE_COMMAND.equals(type)) {
            r.command = idVal;
        } else {
            r.id = idVal;
        }
        String err = r.validate();
        if (err != null) {
            setLocalError("商品奖励参数有误：" + err + "（皮肤请按 itemType/skinName 格式填写 ID 栏）");
            return null;
        }
        return r;
    }

    private void pickFromCatalog(String type) {
        BattlePassClientCache.AssetCatalog cat = snapshot.catalog();
        List<String> source = switch (type) {
            case PassReward.TYPE_BOX, PassReward.TYPE_KEY -> cat.boxes();
            case PassReward.TYPE_STICKER -> cat.stickers();
            case PassReward.TYPE_MUSICBOX -> cat.musicBoxes();
            case PassReward.TYPE_TITLE -> cat.titles();
            default -> List.of();
        };
        if (source.isEmpty()) {
            setLocalError("当前类型无预置目录，可直接在资产ID栏手填");
            return;
        }
        String chosen = source.get(catalogPickCursor % source.size());
        catalogPickCursor++;
        if (rwIdBox != null) {
            rwIdBox.setValue(chosen);
        }
        setLocalOk("已从服务器目录填入：" + chosen);
    }

    private List<BattlePassSeasonConfig.QuestTemplate> currentQuestPool() {
        return switch (questPoolKind) {
            case 1 -> draftSeason.weeklyQuestPool;
            case 2 -> draftSeason.seasonQuests;
            default -> draftSeason.dailyQuestPool;
        };
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        if (button != 0) return false;
        for (int i = hitBoxes.size() - 1; i >= 0; i--) {
            HitBox hb = hitBoxes.get(i);
            if (hb.contains(mouseX, mouseY)) {
                hb.action().run();
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int dir = scrollY > 0 ? -1 : (scrollY < 0 ? 1 : 0);
        if (dir == 0) return false;
        if (mouseX < rightX) {
            seasonListScroll = Math.max(0, seasonListScroll + dir);
            return true;
        }
        listScroll = Math.max(0, listScroll + dir);
        return true;
    }

    private void drawBtn(GuiGraphics g, int x, int y, int w, int h, String text,
                         int accent, boolean enabled, int mx, int my, Runnable action) {
        boolean hov = enabled && mx >= x && mx < x + w && my >= y && my < y + h;
        UiSurface.controlCard(g, x, y, w, h, hov ? 1.0F : 0.0F, false, enabled, accent, 1.0F);
        g.drawCenteredString(font, font.plainSubstrByWidth(text, w - 6), x + w / 2, y + (h - 8) / 2,
                enabled ? (hov ? 0xFFFFF4CC : SRETheme.IVORY) : SRETheme.MUTED);
        if (enabled) {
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
        Minecraft mc = Minecraft.getInstance();
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.05F, 0.42F));
    }
}
