package org.agmas.noellesroles.client.screen;

import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.client.data.ClientPlayerDataCache;
import io.wifi.starrailexpress.client.gui.screen.ingame.RoleCardScreen;
import io.wifi.starrailexpress.client.util.PinYinUtils;
import io.wifi.starrailexpress.progression.ProgressionState.FactionCardType;
import io.wifi.starrailexpress.progression.SelfSelectGate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import org.agmas.harpymodloader.Harpymodloader;
import org.agmas.harpymodloader.SREDisableManager;
import org.agmas.harpymodloader.modded_murder.PlayerRoleWeightManager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 复古列车 · 自选职业卡两步凭证 GUI。
 * <p>
 * 第一步：选择乘车阵营（杀手 / 平民 / 中立 / 杀手中立 / 警长），展示车票样式阵营票根与可选职业计数；
 * 第二步：平滑切换至该阵营的职业检录表，支持中文/ID/拼音即时检索，保留禁用/名额已满/人数门槛提示。
 * </p>
 */
public class SelfSelectCardScreen extends Screen {

    private static final int[] FACTION_TYPES = { 4, 1, 2, 3, 5 };
    private static final String[] FACTION_NAMES = { "杀手阵营", "平民阵营", "中立阵营", "杀手中立", "警长阵营" };
    private static final String[] FACTION_SUBTITLES = {
            "暗夜执刃 · 猎杀车厢旅客",
            "明察秋毫 · 守望列车安宁",
            "独行旅人 · 追逐独立终局",
            "潜锋暗影 · 游走杀手侧翼",
            "铁律警徽 · 裁决车厢秩序"
    };
    private static final int[] FACTION_COLORS = {
            0xFFA84236, // 杀手 - 复古朱红
            0xFF4B7F5C, // 平民 - 列车松绿
            0xFFC28B32, // 中立 - 琥珀古金
            0xFF84528F, // 杀手中立 - 暮紫
            0xFF466C9C  // 警长 - 钢青蓝
    };

    private static final int CIVILIAN_FACTION_TYPE = 1;

    private final Screen parent;
    private final boolean civilianCard;

    private int selectedFaction = -1;
    private final List<SRERole> allFactionRoles = new ArrayList<>();
    private final List<SRERole> selectableRoles = new ArrayList<>();
    private final Set<String> disabledRoleIds = new HashSet<>();
    private final Map<Integer, Integer> factionRoleCounts = new HashMap<>();
    private final float[] factionHoverAnim = new float[FACTION_TYPES.length];
    private int scrollOffset = 0;

    // 居中车票面板坐标
    private int ticketX, ticketY, ticketW, ticketH;
    private int gridX, gridY, gridW, gridH;
    private static final int ROLE_CARD_W = 148;
    private static final int ROLE_CARD_H = 26;
    private static final int ROLE_CARD_GAP = 6;
    private int cols = 3;

    // 搜索框
    private String searchText = "";
    private boolean searchFocused = false;
    private int searchX, searchY, searchW;
    private static final int SEARCH_H = 18;

    // 动效进度
    private float openAnim = 0.0f;
    private float stepAnim = 0.0f;

    // 底部按钮
    private VintageTrainTicketTheme.TicketButton backBtn;
    private VintageTrainTicketTheme.TicketButton cancelBtn;

    public SelfSelectCardScreen() {
        this((Screen) null);
    }

    public SelfSelectCardScreen(Screen parent) {
        this(parent, false);
    }

    private SelfSelectCardScreen(Screen parent, boolean civilianCard) {
        super(Component.literal(civilianCard ? "平民职业凭证" : "自选职业凭证"));
        this.parent = parent;
        this.civilianCard = civilianCard;
    }

    /** 平民职业卡的选职业界面：直接进入平民阵营职业选择 */
    public static SelfSelectCardScreen forCivilianCard(Screen parent) {
        return new SelfSelectCardScreen(parent, true);
    }

    @Override
    protected void init() {
        super.init();
        openAnim = 0.0f;
        stepAnim = 0.0f;

        ticketW = Math.min(width - 20, 540);
        ticketH = Math.min(height - 18, 344);
        if (ticketW < 300) ticketW = Math.max(240, width - 8);
        if (ticketH < 210) ticketH = Math.max(180, height - 8);
        ticketX = (width - ticketW) / 2;
        ticketY = (height - ticketH) / 2;

        searchW = Math.min(ticketW - 44, 300);
        searchX = ticketX + (ticketW - searchW) / 2;
        searchY = ticketY + 56;

        gridX = ticketX + 16;
        gridY = ticketY + 80;
        gridW = ticketW - 38;
        gridH = Math.max(54, ticketH - 118);
        cols = Math.max(1, (gridW - 6) / (ROLE_CARD_W + ROLE_CARD_GAP));

        recountFactionRoles();

        int btnY = ticketY + ticketH - 29;
        if (!civilianCard) {
            backBtn = new VintageTrainTicketTheme.TicketButton(
                    ticketX + ticketW / 2 - 144, btnY, 134, 19,
                    Component.literal("返回仓库"),
                    b -> handleBackAction(),
                    VintageTrainTicketTheme.ButtonStyle.BRASS);
            addRenderableWidget(backBtn);

            cancelBtn = new VintageTrainTicketTheme.TicketButton(
                    ticketX + ticketW / 2 + 10, btnY, 134, 19,
                    Component.literal("取消本局自选（退卡）"),
                    b -> {
                        var prev = RoleCardScreen.getLastSelectedRoleId();
                        sendCommand("sre:pass cancel selfselect");
                        RoleCardScreen.clearSelfSelectRequested();
                        org.agmas.noellesroles.game.roles.neutral.chara.client.CharaUiMeta.onRoleCardCancel(prev);
                        onClose();
                    },
                    VintageTrainTicketTheme.ButtonStyle.DANGER);
            addRenderableWidget(cancelBtn);
        } else {
            backBtn = new VintageTrainTicketTheme.TicketButton(
                    ticketX + ticketW / 2 - 76, btnY, 152, 19,
                    Component.literal("返回仓库"),
                    b -> onClose(),
                    VintageTrainTicketTheme.ButtonStyle.BRASS);
            addRenderableWidget(backBtn);
        }

        if (civilianCard && selectedFaction < 0) {
            selectFaction(CIVILIAN_FACTION_TYPE);
        }
        updateBackButtonText();
    }

    private void recountFactionRoles() {
        factionRoleCounts.clear();
        for (int ft : FACTION_TYPES) factionRoleCounts.put(ft, 0);
        for (SRERole role : TMMRoles.ROLES.values()) {
            if (denyReason(role) == SelfSelectGate.Deny.NOT_SELECTABLE) continue;
            int ft = roleFactionType(role);
            if (factionRoleCounts.containsKey(ft)) {
                factionRoleCounts.put(ft, factionRoleCounts.get(ft) + 1);
            }
        }
    }

    private void handleBackAction() {
        if (!civilianCard && selectedFaction >= 0) {
            selectedFaction = -1;
            scrollOffset = 0;
            searchFocused = false;
            stepAnim = 0.0f;
            updateBackButtonText();
            Minecraft.getInstance().getSoundManager().play(
                    SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 0.95f));
        } else {
            onClose();
        }
    }

    private void updateBackButtonText() {
        if (backBtn == null) return;
        if (civilianCard) {
            backBtn.setMessage(Component.literal("返回仓库"));
        } else {
            backBtn.setMessage(Component.literal(selectedFaction < 0 ? "返回仓库" : "◀ 重选阵营"));
        }
    }

    private String cardName() {
        return civilianCard ? "平民职业卡" : "自选职业卡";
    }

    // ==================== 渲染 ====================

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        float timeSec = VintageTrainTicketTheme.timeSeconds();
        openAnim = Math.min(1.0f, openAnim + 0.10f);
        stepAnim = Math.min(1.0f, stepAnim + 0.12f);

        VintageTrainTicketTheme.drawBackdrop(g, width, height, timeSec);

        int enterY = Math.round((1.0f - VintageTrainTicketTheme.easeOutCubic(openAnim)) * 10.0f);
        g.pose().pushPose();
        g.pose().translate(0, enterY, 0);

        // 居中车票主体
        VintageTrainTicketTheme.drawTicketPanel(g, font, ticketX, ticketY, ticketW, ticketH, timeSec, true);

        // 票头：标题 + 今日额度徽章 + 两步流程轨
        renderHeader(g, timeSec);

        if (selectedFaction < 0) {
            renderFactionStep(g, mouseX, mouseY - enterY, timeSec);
        } else {
            renderRoleStep(g, mouseX, mouseY - enterY, timeSec);
        }

        VintageTrainTicketTheme.drawPerforatedDividerHorizontal(g, ticketX + 16, ticketY + ticketH - 36, ticketW - 32);
        g.pose().popPose();

        super.render(g, mouseX, mouseY, delta);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
    }

    private void renderHeader(GuiGraphics g, float timeSec) {
        int cx = ticketX + ticketW / 2;
        int topY = ticketY + 14;

        // 左侧标题
        float p = 0.7f + 0.3f * Mth.sin(timeSec * 3.0f);
        VintageTrainTicketTheme.drawDiamondLamp(g, ticketX + 20, topY + 4, 3, VintageTrainTicketTheme.LAMP_AMBER, p);
        g.drawString(font, civilianCard ? "平民职业乘车凭证" : "自选职业乘车凭证",
                ticketX + 29, topY, VintageTrainTicketTheme.INK_DARK, false);

        // 右侧今日额度
        renderDailyQuotaBadge(g, topY);

        // 步骤指示条：① 选择阵营 ──▶ ② 选择职业
        int stepY = ticketY + 34;
        boolean step2 = selectedFaction >= 0;
        String s1 = step2 ? "✓ 01 阵营已选" : "01 选择阵营";
        String s2 = step2 ? "02 选择具体职业" : "02 选择具体职业";

        int railHalf = 26;
        g.fill(cx - railHalf, stepY + 3, cx + railHalf, stepY + 5,
                step2 ? VintageTrainTicketTheme.BRASS_MAIN : 0x668C6E44);

        int s1x = cx - railHalf - 14 - font.width(s1);
        VintageTrainTicketTheme.drawDiamondLamp(g, cx - railHalf - 7, stepY + 4, 3,
                step2 ? VintageTrainTicketTheme.LAMP_GREEN : VintageTrainTicketTheme.LAMP_AMBER,
                step2 ? 0.9f : p);
        g.drawString(font, s1, s1x, stepY,
                step2 ? VintageTrainTicketTheme.STAMP_GREEN : VintageTrainTicketTheme.INK_DARK, false);

        int s2x = cx + railHalf + 14;
        VintageTrainTicketTheme.drawDiamondLamp(g, cx + railHalf + 7, stepY + 4, 3,
                step2 ? VintageTrainTicketTheme.LAMP_AMBER : 0xFF8C7B66,
                step2 ? p : 0.25f);
        g.drawString(font, s2, s2x, stepY,
                step2 ? VintageTrainTicketTheme.INK_DARK : VintageTrainTicketTheme.INK_FAINT, false);

        VintageTrainTicketTheme.drawPerforatedDividerHorizontal(g, ticketX + 16, ticketY + 47, ticketW - 32);
    }

    private void renderDailyQuotaBadge(GuiGraphics g, int y) {
        if (minecraft == null || minecraft.player == null) return;
        var bp = ClientPlayerDataCache.backpack(minecraft.player.getUUID());
        boolean sameDay = java.time.LocalDate.now().toString().equals(bp.dailyUsageDay);
        int used = !sameDay ? 0 : (civilianCard
                ? Math.max(0, bp.dailyCardUses.getOrDefault(FactionCardType.CIVILIAN, 0))
                : Math.max(0, bp.dailySelfSelectUses));
        int effCap = civilianCard
                ? io.wifi.starrailexpress.backpack.DailyCardUsage.getEffectiveFactionLimit(bp, FactionCardType.CIVILIAN)
                : io.wifi.starrailexpress.backpack.DailyCardUsage.getEffectiveSelfSelectLimit(bp);
        String badge = effCap < 0
                ? "今日不限次数"
                : (effCap == 0 ? "今日禁止使用（0/0）" : ("今日 " + used + "/" + effCap + "（未生效不计次）"));
        int color = (effCap >= 0 && used >= effCap)
                ? VintageTrainTicketTheme.STAMP_CRIMSON : VintageTrainTicketTheme.INK_MUTED;
        g.drawString(font, badge, ticketX + ticketW - 18 - font.width(badge), y, color, false);
    }

    // ==================== 第一步：阵营选择票根 ====================

    private int factionCardW() {
        return Math.min(ticketW - 56, 376);
    }

    private int factionCardH() {
        int avail = ticketH - 112;
        return Mth.clamp((avail - 24) / FACTION_TYPES.length, 28, 38);
    }

    private int factionCardGap() {
        return 6;
    }

    private int factionStartY() {
        int totalH = FACTION_TYPES.length * factionCardH() + (FACTION_TYPES.length - 1) * factionCardGap();
        int areaTop = ticketY + 54;
        int areaBottom = ticketY + ticketH - 40;
        return areaTop + Math.max(4, (areaBottom - areaTop - totalH) / 2);
    }

    private void renderFactionStep(GuiGraphics g, int mouseX, int mouseY, float timeSec) {
        int cardW = factionCardW();
        int cardH = factionCardH();
        int gap = factionCardGap();
        int startX = ticketX + (ticketW - cardW) / 2;
        int startY = factionStartY();

        float slideBase = VintageTrainTicketTheme.easeOutCubic(stepAnim);

        for (int i = 0; i < FACTION_TYPES.length; i++) {
            float stagger = Mth.clamp((stepAnim * 1.4f) - i * 0.08f, 0f, 1f);
            float ease = VintageTrainTicketTheme.easeOutCubic(stagger);
            int animX = Math.round((1.0f - ease) * -18.0f);

            int y = startY + i * (cardH + gap);
            boolean hovered = inside(mouseX, mouseY, startX, y, cardW, cardH);
            factionHoverAnim[i] += ((hovered ? 1.0f : 0.0f) - factionHoverAnim[i]) * 0.25f;
            int hoverShift = Math.round(factionHoverAnim[i] * 5.0f);

            int x = startX + animX + hoverShift;
            int fColor = FACTION_COLORS[i];

            // 车票投影
            g.fill(x + 2, y + 2, x + cardW + 2, y + cardH + 2,
                    VintageTrainTicketTheme.withAlpha(0x001E130A, (int) (36 + factionHoverAnim[i] * 34)));

            // 车票底纸
            int bg = hovered ? VintageTrainTicketTheme.PAPER_CARD_SELECTED : VintageTrainTicketTheme.PAPER_CARD;
            g.fill(x, y, x + cardW, y + cardH, bg);

            // 左侧阵营色带
            g.fill(x, y, x + 6, y + cardH, fColor);
            // 外框
            VintageTrainTicketTheme.drawOutline(g, x, y, cardW, cardH,
                    hovered ? VintageTrainTicketTheme.BRASS_MAIN : 0x998C6E44);

            // 左侧发光菱形灯
            VintageTrainTicketTheme.drawDiamondLamp(g, x + 18, y + cardH / 2, 4,
                    fColor, hovered ? 1.15f : (0.55f + 0.2f * Mth.sin(timeSec * 2.5f + i)));

            // 阵营标题与副标题
            int textX = x + 30;
            g.drawString(font, FACTION_NAMES[i], textX, y + (cardH >= 34 ? 6 : 4),
                    VintageTrainTicketTheme.INK_DARK, false);
            if (cardH >= 32) {
                g.drawString(font, FACTION_SUBTITLES[i], textX, y + cardH - 13,
                        VintageTrainTicketTheme.INK_MUTED, false);
            }

            // 右侧副券撕票虚线
            int stubX = x + cardW - 88;
            for (int py = y + 3; py < y + cardH - 3; py += 5) {
                g.fill(stubX, py, stubX + 1, Math.min(py + 3, y + cardH - 3), 0x887A5B32);
            }

            // 右侧可选数量 + 箭头
            int cnt = factionRoleCounts.getOrDefault(FACTION_TYPES[i], 0);
            String cntStr = cnt + " 职业";
            g.drawCenteredString(font, cntStr, stubX + 44, y + (cardH >= 34 ? 6 : 4), fColor);
            String goStr = hovered ? "进入选职 ▸" : "点击选择 ▸";
            g.drawCenteredString(font, goStr, stubX + 44, y + cardH - 13,
                    hovered ? VintageTrainTicketTheme.INK_DARK : VintageTrainTicketTheme.INK_FAINT);
        }
        // 使用 slideBase 避免 unused 警告
        if (slideBase < 0f) {
            g.fill(0, 0, 0, 0, 0);
        }
    }

    // ==================== 第二步：职业选择检录表 ====================

    private void renderRoleStep(GuiGraphics g, int mouseX, int mouseY, float timeSec) {
        int slideX = Math.round((1.0f - VintageTrainTicketTheme.easeOutCubic(stepAnim)) * 22.0f);

        g.pose().pushPose();
        g.pose().translate(slideX, 0, 0);

        // 搜索框与当前阵营徽章
        renderSearchBox(g, mouseX - slideX, mouseY);

        // 职业网格凹槽
        VintageTrainTicketTheme.drawInsetWell(g, gridX, gridY, gridW, gridH);

        if (selectableRoles.isEmpty()) {
            String msg = allFactionRoles.isEmpty() ? "该阵营暂无可选职业" : "未找到匹配「" + searchText + "」的职业";
            g.drawCenteredString(font, msg, gridX + gridW / 2, gridY + gridH / 2 - 4,
                    VintageTrainTicketTheme.INK_MUTED);
            g.pose().popPose();
            return;
        }

        int usedW = cols * ROLE_CARD_W + (cols - 1) * ROLE_CARD_GAP;
        int padX = Math.max(4, (gridW - usedW) / 2);

        Component hoveredTip = null;
        g.enableScissor(gridX + 1, gridY + 1, gridX + gridW - 1, gridY + gridH - 1);

        int fColor = factionColorFor(selectedFaction);
        int startIdx = scrollOffset * cols;
        for (int i = startIdx; i < selectableRoles.size(); i++) {
            int rel = i - startIdx;
            int col = rel % cols;
            int row = rel / cols;
            int x = gridX + padX + col * (ROLE_CARD_W + ROLE_CARD_GAP);
            int y = gridY + 5 + row * (ROLE_CARD_H + ROLE_CARD_GAP);
            if (y > gridY + gridH) break;

            SRERole role = selectableRoles.get(i);
            boolean disabled = isDisabled(role);
            boolean claimed = isClaimedByOther(role);
            boolean tooFewPlayers = isPlayerCountGated(role);
            boolean unusable = disabled || claimed || tooFewPlayers;
            boolean hovered = inside(mouseX - slideX, mouseY, gridX, gridY, gridW, gridH)
                    && inside(mouseX - slideX, mouseY, x, y, ROLE_CARD_W, ROLE_CARD_H);

            int bg = unusable ? VintageTrainTicketTheme.PAPER_CARD_DISABLED
                    : (hovered ? VintageTrainTicketTheme.PAPER_CARD_SELECTED : VintageTrainTicketTheme.PAPER_CARD);
            g.fill(x, y, x + ROLE_CARD_W, y + ROLE_CARD_H, bg);
            // 左侧职业色条
            int accentCol = unusable ? 0xFF8C7E6D : (role.color() | 0xFF000000);
            g.fill(x, y, x + 4, y + ROLE_CARD_H, accentCol);
            VintageTrainTicketTheme.drawOutline(g, x, y, ROLE_CARD_W, ROLE_CARD_H,
                    unusable ? 0x777B6D5B : (hovered ? VintageTrainTicketTheme.BRASS_MAIN : 0x88937850));

            if (hovered && !unusable) {
                VintageTrainTicketTheme.drawDiamondLamp(g, x + 11, y + ROLE_CARD_H / 2, 2, fColor, 1.0f);
            }

            String badge = disabled ? "禁用" : (claimed ? "已满" : (tooFewPlayers ? "人数不足" : ""));
            int nameMaxW = ROLE_CARD_W - 18 - (badge.isEmpty() ? 0 : font.width(badge) + 8);
            String rName = VintageTrainTicketTheme.clampText(font, role.getName().getString(), nameMaxW);
            g.drawString(font, rName, x + (hovered && !unusable ? 17 : 10),
                    y + (ROLE_CARD_H - font.lineHeight) / 2 + 1,
                    unusable ? VintageTrainTicketTheme.INK_MUTED : VintageTrainTicketTheme.INK_DARK, false);

            if (!badge.isEmpty()) {
                int bx = x + ROLE_CARD_W - font.width(badge) - 5;
                g.drawString(font, badge, bx, y + (ROLE_CARD_H - font.lineHeight) / 2 + 1,
                        VintageTrainTicketTheme.STAMP_CRIMSON, false);
            }

            if (unusable && hovered) {
                if (disabled) {
                    hoveredTip = Component.literal("该职业已在本局禁用\n§7无法使用" + cardName() + "（卡牌不会被消耗）");
                } else if (tooFewPlayers) {
                    hoveredTip = Component.literal("人数不够，本局不会刷新该职业\n§7需要 "
                            + SelfSelectGate.describeRequirement(role) + "\n§7（卡牌不会被消耗）");
                } else {
                    hoveredTip = Component.literal("该职业本局名额已满\n§7上限 "
                            + claimCapacity(role) + " 人（卡牌不会被消耗）");
                }
            }
        }

        g.disableScissor();

        // 黄铜滚动条
        int visibleRows = Math.max(1, (gridH - 6) / (ROLE_CARD_H + ROLE_CARD_GAP));
        int totalRows = gridRows();
        int maxRows = Math.max(0, totalRows - visibleRows);
        if (scrollOffset > maxRows) scrollOffset = maxRows;
        if (maxRows > 0) {
            int thumbH = Math.max(16, gridH * visibleRows / Math.max(1, totalRows));
            int travel = Math.max(1, gridH - thumbH);
            int thumbY = gridY + (int) ((long) travel * scrollOffset / maxRows);
            VintageTrainTicketTheme.drawBrassScrollbar(g, gridX + gridW + 3, gridY, 5, gridH, thumbY, thumbH, false);
        }

        g.pose().popPose();

        if (hoveredTip != null) {
            g.renderTooltip(font, hoveredTip, mouseX, mouseY);
        }
    }

    private void renderSearchBox(GuiGraphics g, int mouseX, int mouseY) {
        // 左侧展示当前阵营名
        String fLabel = factionNameFor(selectedFaction);
        int fColor = factionColorFor(selectedFaction);
        if (searchX - (ticketX + 18) >= font.width(fLabel) + 10) {
            g.fill(ticketX + 16, searchY + 1, ticketX + 20, searchY + SEARCH_H - 1, fColor);
            g.drawString(font, fLabel, ticketX + 24, searchY + 5, VintageTrainTicketTheme.INK_DARK, false);
        }

        boolean hovered = isInSearchBox(mouseX, mouseY);
        int border = searchFocused ? VintageTrainTicketTheme.BRASS_MAIN
                : (hovered ? VintageTrainTicketTheme.BRASS_LIGHT : 0x998C6E44);
        g.fill(searchX, searchY, searchX + searchW, searchY + SEARCH_H, VintageTrainTicketTheme.PAPER_CARD_SELECTED);
        VintageTrainTicketTheme.drawOutline(g, searchX, searchY, searchW, SEARCH_H, border);

        String shown = searchText.isEmpty() ? "输入职业名 / ID / 拼音检索…" : searchText;
        int color = searchText.isEmpty() ? VintageTrainTicketTheme.INK_FAINT : VintageTrainTicketTheme.INK_DARK;
        g.drawString(font, VintageTrainTicketTheme.clampText(font, shown, searchW - 44),
                searchX + 6, searchY + 5, color, false);

        if (searchFocused && (System.currentTimeMillis() / 500L) % 2 == 0) {
            int cx = Math.min(searchX + searchW - 6, searchX + 6 + font.width(searchText));
            g.fill(cx, searchY + 3, cx + 1, searchY + SEARCH_H - 3, VintageTrainTicketTheme.INK_DARK);
        }

        if (!searchText.isEmpty()) {
            String cnt = selectableRoles.size() + " 项";
            g.drawString(font, cnt, searchX + searchW - 5 - font.width(cnt), searchY + 5,
                    VintageTrainTicketTheme.STAMP_GREEN, false);
        }
    }

    // ==================== 交互 ====================

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        if (button != 0) return false;

        if (selectedFaction >= 0 && isInSearchBox(mouseX, mouseY)) {
            searchFocused = true;
            return true;
        }
        searchFocused = false;

        if (selectedFaction < 0) {
            if (civilianCard) return false;
            int cardW = factionCardW();
            int cardH = factionCardH();
            int gap = factionCardGap();
            int startX = ticketX + (ticketW - cardW) / 2;
            int startY = factionStartY();
            for (int i = 0; i < FACTION_TYPES.length; i++) {
                int y = startY + i * (cardH + gap);
                if (inside(mouseX, mouseY, startX, y, cardW, cardH)) {
                    selectFaction(FACTION_TYPES[i]);
                    Minecraft.getInstance().getSoundManager().play(
                            SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 1.15f));
                    return true;
                }
            }
            return false;
        }

        // 第二步：点击职业卡片
        if (!inside(mouseX, mouseY, gridX, gridY, gridW, gridH)) return false;
        int usedW = cols * ROLE_CARD_W + (cols - 1) * ROLE_CARD_GAP;
        int padX = Math.max(4, (gridW - usedW) / 2);

        int startIdx = scrollOffset * cols;
        for (int i = startIdx; i < selectableRoles.size(); i++) {
            int rel = i - startIdx;
            int col = rel % cols;
            int row = rel / cols;
            int x = gridX + padX + col * (ROLE_CARD_W + ROLE_CARD_GAP);
            int y = gridY + 5 + row * (ROLE_CARD_H + ROLE_CARD_GAP);
            if (y > gridY + gridH) break;

            if (inside(mouseX, mouseY, x, y, ROLE_CARD_W, ROLE_CARD_H)) {
                SRERole role = selectableRoles.get(i);
                if (isDisabled(role) || isClaimedByOther(role) || isPlayerCountGated(role)) {
                    org.agmas.noellesroles.game.roles.neutral.chara.client.CharaUiMeta.onRoleCardPick(role, true);
                    return true;
                }
                if (minecraft != null && minecraft.player != null) {
                    var bp = ClientPlayerDataCache.backpack(minecraft.player.getUUID());
                    if (civilianCard) {
                        int before = bp.cards.getOrDefault(FactionCardType.CIVILIAN, 0);
                        RoleCardScreen.markCivilianCardRequested(before);
                    } else if (!RoleCardScreen.isSelfSelectMarkedUsed()) {
                        RoleCardScreen.markSelfSelectRequested(bp.selfSelectCards);
                    }
                }
                RoleCardScreen.setLastSelectedRoleId(role.identifier());
                org.agmas.noellesroles.game.roles.neutral.chara.client.CharaUiMeta.onRoleCardPick(role, false);
                Minecraft.getInstance().getSoundManager().play(
                        SimpleSoundInstance.forUI(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.2f));
                sendCommand(civilianCard
                        ? "sre:pass activate civilian " + role.identifier()
                        : "sre:pass selfselect " + role.identifier());
                onClose();
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        if (searchFocused && selectedFaction >= 0 && !Character.isISOControl(codePoint)) {
            searchText += codePoint;
            applySearchFilter();
            return true;
        }
        return super.charTyped(codePoint, modifiers);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (searchFocused && selectedFaction >= 0) {
            switch (keyCode) {
                case org.lwjgl.glfw.GLFW.GLFW_KEY_BACKSPACE -> {
                    if (!searchText.isEmpty()) {
                        searchText = searchText.substring(0, searchText.length() - 1);
                        applySearchFilter();
                    }
                    return true;
                }
                case org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE -> {
                    searchFocused = false;
                    return true;
                }
                case org.lwjgl.glfw.GLFW.GLFW_KEY_DELETE -> {
                    searchText = "";
                    applySearchFilter();
                    return true;
                }
                case org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER, org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER -> {
                    searchFocused = false;
                    return true;
                }
                default -> { }
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double deltaX, double deltaY) {
        if (selectedFaction >= 0) {
            int visibleRows = Math.max(1, (gridH - 6) / (ROLE_CARD_H + ROLE_CARD_GAP));
            int maxRow = Math.max(0, gridRows() - visibleRows);
            scrollOffset = Mth.clamp(scrollOffset - (int) Math.signum(deltaY), 0, maxRow);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, deltaX, deltaY);
    }

    // ==================== 职业筛选与校验逻辑（完整保留原有规则） ====================

    private void selectFaction(int factionType) {
        selectedFaction = factionType;
        scrollOffset = 0;
        searchText = "";
        searchFocused = true;
        stepAnim = 0.0f;
        allFactionRoles.clear();
        selectableRoles.clear();
        disabledRoleIds.clear();

        for (SRERole role : TMMRoles.ROLES.values()) {
            if (denyReason(role) == SelfSelectGate.Deny.NOT_SELECTABLE) continue;
            if (roleFactionType(role) != factionType) continue;
            allFactionRoles.add(role);
            if (SREDisableManager.isRoleDisabled(role)) {
                disabledRoleIds.add(role.identifier().toString());
            }
        }
        allFactionRoles.sort((a, b) -> a.getName().getString().compareTo(b.getName().getString()));
        applySearchFilter();
        updateBackButtonText();
    }

    private void applySearchFilter() {
        selectableRoles.clear();
        String q = searchText == null ? "" : searchText.trim();
        for (SRERole role : allFactionRoles) {
            if (q.isEmpty()) {
                selectableRoles.add(role);
                continue;
            }
            String name = role.getName().getString();
            if (name.toLowerCase().contains(q.toLowerCase())
                    || role.identifier().toString().toLowerCase().contains(q.toLowerCase())
                    || PinYinUtils.contains(q, name)) {
                selectableRoles.add(role);
            }
        }
        scrollOffset = 0;
    }

    private boolean isInSearchBox(double mx, double my) {
        return inside(mx, my, searchX, searchY, searchW, SEARCH_H);
    }

    private boolean isDisabled(SRERole role) {
        return role != null && disabledRoleIds.contains(role.identifier().toString());
    }

    private int gridRows() {
        return (selectableRoles.size() + cols - 1) / Math.max(1, cols);
    }

    private static int roleFactionType(SRERole role) {
        return PlayerRoleWeightManager.getRoleType(role);
    }

    private static String factionNameFor(int ft) {
        for (int i = 0; i < FACTION_TYPES.length; i++) {
            if (FACTION_TYPES[i] == ft) return FACTION_NAMES[i];
        }
        return "阵营";
    }

    private static int factionColorFor(int ft) {
        for (int i = 0; i < FACTION_TYPES.length; i++) {
            if (FACTION_TYPES[i] == ft) return FACTION_COLORS[i];
        }
        return VintageTrainTicketTheme.BRASS_MAIN;
    }

    private boolean isClaimedByOther(SRERole role) {
        if (minecraft == null || minecraft.player == null || role == null) return false;
        try {
            return Harpymodloader.isRoleOverflow(role, minecraft.player.getUUID());
        } catch (Throwable t) {
            return false;
        }
    }

    private SelfSelectGate.Deny denyReason(SRERole role) {
        if (!SelfSelectGate.isBaseSelectable(role)) {
            return SelfSelectGate.Deny.NOT_SELECTABLE;
        }
        int online = knownPlayerCount();
        if (online > 0) {
            int min = SelfSelectGate.minPlayers(role);
            if (min > 0 && online < min) return SelfSelectGate.Deny.PLAYER_COUNT;
            int max = SelfSelectGate.maxPlayers(role);
            if (max >= 0 && online > max) return SelfSelectGate.Deny.PLAYER_COUNT;
        }
        return SelfSelectGate.Deny.NONE;
    }

    private boolean isPlayerCountGated(SRERole role) {
        return denyReason(role) == SelfSelectGate.Deny.PLAYER_COUNT;
    }

    private int knownPlayerCount() {
        try {
            if (minecraft != null && minecraft.getConnection() != null) {
                return minecraft.getConnection().getOnlinePlayers().size();
            }
        } catch (Throwable ignored) {
        }
        return 0;
    }

    private int claimCapacity(SRERole role) {
        try {
            return Harpymodloader.getRoleCapacity(role);
        } catch (Throwable t) {
            return 1;
        }
    }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private void sendCommand(String command) {
        if (minecraft == null || minecraft.player == null || minecraft.player.connection == null) return;
        minecraft.player.connection.sendCommand(command.startsWith("/") ? command.substring(1) : command);
    }

    @Override
    public void onClose() {
        if (minecraft != null) {
            minecraft.setScreen(parent);
            if (parent instanceof CS2WarehouseScreen wh) {
                wh.refreshData();
            }
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
