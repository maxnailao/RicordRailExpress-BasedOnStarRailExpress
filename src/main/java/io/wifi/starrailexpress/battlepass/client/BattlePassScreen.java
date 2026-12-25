package io.wifi.starrailexpress.battlepass.client;

import io.wifi.starrailexpress.battlepass.BattlePassGlobalConfig;
import io.wifi.starrailexpress.battlepass.BattlePassPlayerState;
import io.wifi.starrailexpress.battlepass.BattlePassSeasonConfig;
import io.wifi.starrailexpress.battlepass.GildedVoucherState;
import io.wifi.starrailexpress.battlepass.PassReward;
import io.wifi.starrailexpress.client.gui.lobby.LobbyLiveSyncBus;
import io.wifi.starrailexpress.client.gui.screen.ingame.LobbySubscreenRenderer;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import org.jetbrains.annotations.Nullable;

import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 玩家端赛季通行证全屏界面（纯 2D 月夜曜石黄铜风格 V5）。
 * <p>
 * 包含四个页签：
 * <ol>
 *     <li>赛季轨程：双轨横向卷轴（免费轨 + 头等沙龙进阶轨 + 满级循环里程）与一键全领；</li>
 *     <li>通行证任务：每日任务 / 每周任务（含周常活跃里程碑） / 赛季挑战；</li>
 *     <li>赛季兑换阁：使用曜金券兑换本赛季限定物品与高阶补给；</li>
 *     <li>规则与限额：当日对局 XP 上限、本周 MVP 曜金券上限、防刷门槛与邮箱补发说明。</li>
 * </ol>
 */
@Environment(EnvType.CLIENT)
public class BattlePassScreen extends Screen {

    private static final int TAB_TRACK = 0;
    private static final int TAB_QUESTS = 1;
    private static final int TAB_SHOP = 2;
    private static final int TAB_RULES = 3;

    @Nullable
    private final Screen parent;

    private int activeTab = TAB_TRACK;
    private int questSubTab = 0; // 0=每日, 1=每周, 2=赛季
    private int trackScrollCol = 0;
    private int questScrollRow = 0;
    private int shopScrollRow = 0;

    // 确认弹层：null = 无；"premium" = 确认解锁进阶轨；"exchange:<offerId>" = 确认兑换阁购买
    @Nullable
    private String confirmModalKey = null;

    // 当帧点击热区与悬停提示
    private final List<HitBox> hitBoxes = new ArrayList<>();
    private String hoverFooterHint = "";

    private int panelX, panelY, panelW, panelH;
    private int contentX, contentY, contentW, contentH;

    private record HitBox(int x, int y, int w, int h, Runnable action, String hint) {
        boolean contains(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    public BattlePassScreen() {
        this(null);
    }

    public BattlePassScreen(@Nullable Screen parent) {
        super(Component.literal("赛季通行证"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        super.init();
        panelW = Math.min(760, Math.max(460, this.width - 28));
        panelH = Math.min(440, Math.max(270, this.height - 34));
        panelX = (this.width - panelW) / 2;
        panelY = (this.height - panelH) / 2 + 8;

        contentX = panelX + 14;
        contentY = panelY + 104;
        contentW = panelW - 28;
        contentH = panelH - 144;

        BattlePassClientCache.requestSync();
        jumpToCurrentLevel();
    }

    private void jumpToCurrentLevel() {
        BattlePassSeasonConfig cfg = BattlePassClientCache.season();
        int curLv = BattlePassClientCache.currentLevel();
        int visibleCols = visibleTrackCols();
        int totalCols = cfg.maxLevel + (cfg.overflow != null && cfg.overflow.enabled ? 1 : 0);
        int targetCol = Math.max(0, curLv - 2);
        trackScrollCol = Math.max(0, Math.min(Math.max(0, totalCols - visibleCols), targetCol));
    }

    private int visibleTrackCols() {
        return Math.max(4, Math.min(7, contentW / 104));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // 空实现：阻断原版模糊遮罩
    }

    @Override
    public void onClose() {
        if (confirmModalKey != null) {
            confirmModalKey = null;
            return;
        }
        if (LobbyLiveSyncBus.isSessionActive()) {
            LobbyLiveSyncBus.returnToHub(this.minecraft);
            return;
        }
        if (this.minecraft != null) {
            this.minecraft.setScreen(this.parent);
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        hitBoxes.clear();
        hoverFooterHint = "";

        BattlePassSeasonConfig cfg = BattlePassClientCache.season();
        BattlePassGlobalConfig global = BattlePassClientCache.global();
        BattlePassPlayerState state = BattlePassClientCache.playerState();
        GildedVoucherState voucher = BattlePassClientCache.voucherState();
        int accent = cfg.accentColorArgb();

        LobbySubscreenRenderer.background(g, this.width, this.height);
        UiSurface.obsidianPanel(g, panelX, panelY, panelW, panelH, accent, 1.0F);
        LobbySubscreenRenderer.header(g, font, panelX + 1, panelY + 1, panelW - 2,
                cfg.title + (cfg.subtitle.isEmpty() ? "" : ("  |  " + cfg.subtitle)),
                BattlePassClientCache.remainingWindowText());

        // 右上角关闭按钮
        int closeX = panelX + panelW - 26;
        int closeY = panelY + 5;
        drawMiniBtn(g, closeX, closeY, 20, 20, "X", SRETheme.SIGNAL, mouseX, mouseY, this::onClose, "关闭页面");

        // 顶部状态条（等级、进度轨、曜金券、解锁进阶、管理员入口）
        renderTopStatusBar(g, cfg, state, voucher, accent, mouseX, mouseY);

        // 页签栏
        renderTabBar(g, cfg, state, accent, mouseX, mouseY);

        // 主内容区
        if (!global.enabled) {
            g.drawCenteredString(font, "服务器当前已暂停赛季通行证系统", panelX + panelW / 2, contentY + contentH / 2 - 6, SRETheme.MUTED);
        } else {
            switch (activeTab) {
                case TAB_TRACK -> renderTrackTab(g, cfg, state, accent, mouseX, mouseY);
                case TAB_QUESTS -> renderQuestsTab(g, cfg, state, accent, mouseX, mouseY);
                case TAB_SHOP -> renderShopTab(g, cfg, state, voucher, accent, mouseX, mouseY);
                case TAB_RULES -> renderRulesTab(g, cfg, global, state, voucher, accent);
                default -> {
                }
            }
        }

        // 底部栏
        renderFooterBar(g, cfg, state, accent, mouseX, mouseY);

        // 确认弹层（抬高 Z 轴防 ModernUI 穿字）
        if (confirmModalKey != null) {
            renderConfirmModal(g, cfg, state, voucher, accent, mouseX, mouseY);
        }

        super.render(g, mouseX, mouseY, partialTick);
    }

    // =========================================================================
    // 顶部状态条 & 页签栏
    // =========================================================================

    private void renderTopStatusBar(GuiGraphics g, BattlePassSeasonConfig cfg,
                                    BattlePassPlayerState state, GildedVoucherState voucher,
                                    int accent, int mx, int my) {
        int y = panelY + 36;
        int x = contentX;

        int curLv = cfg.levelForTotalXp(state.totalSeasonXp);
        boolean isMax = curLv >= cfg.maxLevel;
        int stepCur = cfg.xpIntoCurrentStep(state.totalSeasonXp);
        int stepMax = cfg.xpStepDenominator(state.totalSeasonXp);

        // 等级徽章
        int badgeW = 86;
        UiSurface.card(g, x, y, badgeW, 34, SRETheme.OBSIDIAN_DEEP, accent, UiSurface.RADIUS_ROW);
        String lvText = isMax ? ("Lv." + curLv + " MAX") : ("Lv." + curLv + " / " + cfg.maxLevel);
        g.drawCenteredString(font, lvText, x + badgeW / 2, y + 6, accent);
        String trackTag = state.premiumUnlocked ? "头等进阶轨" : "免费基础轨";
        g.drawCenteredString(font, trackTag, x + badgeW / 2, y + 19,
                state.premiumUnlocked ? 0xFFF4C95D : SRETheme.MUTED);

        // 右侧操作区：OP 编辑按钮 + 进阶解锁/状态 + 曜金券胶囊
        int rightCursor = panelX + panelW - 14;
        boolean isOp = minecraft != null && minecraft.player != null && minecraft.player.hasPermissions(2);
        if (isOp) {
            int opW = 68;
            rightCursor -= opW;
            drawActionBtn(g, rightCursor, y + 6, opW, 22, "赛季编辑", 0xFF7CAEE8, true, mx, my,
                    () -> {
                        playClick();
                        BattlePassClientCache.openAdminEditor();
                    }, "打开管理员全功能赛季编辑器");
            rightCursor -= 6;
        }

        // 进阶轨解锁按钮 / 已解锁标识
        int premW = state.premiumUnlocked ? 84 : 114;
        rightCursor -= premW;
        if (state.premiumUnlocked) {
            UiSurface.card(g, rightCursor, y + 6, premW, 22, 0xCC241C10, 0xFFF4C95D, UiSurface.RADIUS_ROW);
            g.drawCenteredString(font, "进阶轨已开通", rightCursor + premW / 2, y + 13, 0xFFF4C95D);
        } else {
            String buyLabel = "解锁进阶 (" + cfg.premiumPriceVouchers + "券)";
            drawActionBtn(g, rightCursor, y + 6, premW, 22, buyLabel, 0xFFF4C95D, true, mx, my,
                    () -> {
                        playClick();
                        confirmModalKey = "premium";
                    }, "花费曜金券解锁本赛季进阶轨，可补领此前所有进阶奖励");
        }
        rightCursor -= 6;

        // 曜金券余额胶囊
        String voucherText = "曜金券: " + voucher.balance;
        int vW = Math.max(82, font.width(voucherText) + 18);
        rightCursor -= vW;
        UiSurface.card(g, rightCursor, y + 6, vW, 22, 0xDD1A150E, 0xFFF4C95D, UiSurface.RADIUS_ROW);
        g.drawCenteredString(font, voucherText, rightCursor + vW / 2, y + 13, 0xFFF4C95D);

        // 中间经验条
        int barX = x + badgeW + 10;
        int barW = Math.max(70, rightCursor - barX - 10);
        String expLabel = isMax
                ? ("满级循环进度 " + stepCur + " / " + stepMax + " XP  (已获 "
                + cfg.overflowEarnedForTotalXp(state.totalSeasonXp) + " 轮)")
                : ("升级经验 " + stepCur + " / " + stepMax + " XP  (总计 " + state.totalSeasonXp + ")");
        g.drawString(font, font.plainSubstrByWidth(expLabel, barW), barX, y + 5, SRETheme.IVORY, false);
        float ratio = stepCur / (float) Math.max(1, stepMax);
        UiSurface.progressRail(g, barX, y + 19, barW, 9, ratio, accent);
    }

    private void renderTabBar(GuiGraphics g, BattlePassSeasonConfig cfg,
                              BattlePassPlayerState state, int accent, int mx, int my) {
        int y = panelY + 76;
        int claimable = state.countClaimable(cfg);
        boolean weeklyReady = state.canClaimWeeklyMilestone(cfg);
        String[] labels = {
                claimable > 0 ? ("赛季轨程 (" + claimable + ")") : "赛季轨程",
                weeklyReady ? "通行证任务 (可领礼)" : "通行证任务",
                "赛季兑换阁",
                "规则与限额"
        };
        int gap = 6;
        int tabW = Math.min(132, (contentW - gap * 3) / 4);
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            int tx = contentX + i * (tabW + gap);
            boolean active = activeTab == i;
            boolean hov = confirmModalKey == null && mx >= tx && mx < tx + tabW && my >= y && my < y + 22;
            UiSurface.controlCard(g, tx, y, tabW, 22, hov ? 0.9F : 0.0F, active, true,
                    active ? accent : SRETheme.BORDER, 1.0F);
            g.drawCenteredString(font, labels[i], tx + tabW / 2, y + 7,
                    active ? 0xFFFFF4CC : (hov ? SRETheme.IVORY : SRETheme.MUTED));
            if (confirmModalKey == null) {
                hitBoxes.add(new HitBox(tx, y, tabW, 22, () -> {
                    playClick();
                    activeTab = idx;
                }, ""));
            }
        }
        UiSurface.brassRailDivider(g, contentX, y + 25, contentW, accent, 0.55F);
    }

    // =========================================================================
    // Tab 1 · 赛季轨程（双轨横向卷轴）
    // =========================================================================

    private void renderTrackTab(GuiGraphics g, BattlePassSeasonConfig cfg,
                                BattlePassPlayerState state, int accent, int mx, int my) {
        int visibleCols = visibleTrackCols();
        boolean hasOverflow = cfg.overflow != null && cfg.overflow.enabled;
        int totalCols = cfg.maxLevel + (hasOverflow ? 1 : 0);
        int maxScroll = Math.max(0, totalCols - visibleCols);
        trackScrollCol = Math.max(0, Math.min(maxScroll, trackScrollCol));

        int leftLabelW = 54;
        int areaX = contentX + leftLabelW + 6;
        int areaW = contentW - leftLabelW - 6;
        int gap = 6;
        int colW = (areaW - gap * (visibleCols - 1)) / visibleCols;

        int headerY = contentY + 2;
        int freeY = contentY + 28;
        int rowH = Math.max(76, (contentH - 36) / 2);
        int premY = freeY + rowH + 8;

        // 左侧轨道标识牌
        UiSurface.card(g, contentX, freeY, leftLabelW, rowH, 0xCC15121F, SRETheme.BORDER, UiSurface.RADIUS_ROW);
        g.drawCenteredString(font, "免费轨", contentX + leftLabelW / 2, freeY + rowH / 2 - 10, SRETheme.IVORY);
        g.drawCenteredString(font, "普通车厢", contentX + leftLabelW / 2, freeY + rowH / 2 + 2, SRETheme.MUTED);

        UiSurface.card(g, contentX, premY, leftLabelW, rowH, 0xCC211810, 0xFFF4C95D, UiSurface.RADIUS_ROW);
        g.drawCenteredString(font, "进阶轨", contentX + leftLabelW / 2, premY + rowH / 2 - 10, 0xFFF4C95D);
        g.drawCenteredString(font, state.premiumUnlocked ? "已开通" : "待解锁",
                contentX + leftLabelW / 2, premY + rowH / 2 + 2,
                state.premiumUnlocked ? SRETheme.GREEN : 0xFFE3A84B);

        // 顶部连接线
        g.fill(areaX, headerY + 11, areaX + areaW, headerY + 13, 0x668A7340);

        int curLv = cfg.levelForTotalXp(state.totalSeasonXp);
        int ovEarned = cfg.overflowEarnedForTotalXp(state.totalSeasonXp);

        for (int i = 0; i < visibleCols; i++) {
            int colIdx = trackScrollCol + i;
            if (colIdx >= totalCols) break;
            int cx = areaX + i * (colW + gap);

            if (colIdx < cfg.maxLevel) {
                int lv = colIdx + 1;
                BattlePassSeasonConfig.TierConfig tier = cfg.getTier(lv);
                boolean reached = lv <= curLv;
                boolean milestone = tier != null && tier.milestone;

                // 等级头节点
                int headBg = reached ? (milestone ? 0xEE3C2C10 : 0xDD272014) : 0xCC12101B;
                int headBorder = reached ? (milestone ? 0xFFFFD86B : accent) : SRETheme.BORDER;
                UiSurface.card(g, cx, headerY, colW, 22, headBg, headBorder, UiSurface.RADIUS_ROW);
                g.drawCenteredString(font, (milestone ? "里程 Lv." : "Lv.") + lv,
                        cx + colW / 2, headerY + 7, reached ? 0xFFFFF4CC : SRETheme.MUTED);

                // 免费轨槽位
                List<PassReward> freeRewards = tier == null ? List.of() : tier.free;
                boolean freeClaimed = state.claimedFreeLevels.contains(lv);
                boolean freeCanClaim = reached && !freeClaimed && !freeRewards.isEmpty();
                renderRewardSlot(g, cx, freeY, colW, rowH, freeRewards,
                        reached, freeClaimed, freeCanClaim, false, milestone, mx, my,
                        () -> {
                            playClick();
                            BattlePassClientCache.claimFree(lv);
                            LobbyLiveSyncBus.notifyAction("battle_pass", "已领取 Lv." + lv + " 免费轨奖励", accent);
                        });

                // 进阶轨槽位
                List<PassReward> premRewards = tier == null ? List.of() : tier.premium;
                boolean premClaimed = state.claimedPremiumLevels.contains(lv);
                boolean premLocked = !state.premiumUnlocked;
                boolean premCanClaim = reached && !premLocked && !premClaimed && !premRewards.isEmpty();
                renderRewardSlot(g, cx, premY, colW, rowH, premRewards,
                        reached, premClaimed, premCanClaim, premLocked, milestone, mx, my,
                        () -> {
                            playClick();
                            if (premLocked) {
                                confirmModalKey = "premium";
                            } else {
                                BattlePassClientCache.claimPremium(lv);
                                LobbyLiveSyncBus.notifyAction("battle_pass", "已领取 Lv." + lv + " 进阶轨奖励", 0xFFF4C95D);
                            }
                        });
            } else {
                // 满级循环里程专属列
                UiSurface.card(g, cx, headerY, colW, 22, 0xEE33230E, 0xFFF4C95D, UiSurface.RADIUS_ROW);
                g.drawCenteredString(font, "满级循环", cx + colW / 2, headerY + 7, 0xFFF4C95D);

                int nextRound = state.overflowClaimedCount + 1;
                boolean canClaimOv = ovEarned > state.overflowClaimedCount;
                int fullH = rowH * 2 + 8;
                boolean hov = confirmModalKey == null && mx >= cx && mx < cx + colW && my >= freeY && my < freeY + fullH;
                UiSurface.card(g, cx, freeY, colW, fullH,
                        canClaimOv ? 0xDD2A2010 : 0xCC15121F,
                        canClaimOv ? (hov ? 0xFFFFE599 : 0xFFF4C95D) : SRETheme.BORDER,
                        UiSurface.RADIUS_ROW);

                g.drawCenteredString(font, "循环补给包", cx + colW / 2, freeY + 12, 0xFFF4C95D);
                String roundStat = "已领 " + state.overflowClaimedCount + " / 已获 " + ovEarned
                        + (cfg.overflow.maxClaims > 0 ? (" (限" + cfg.overflow.maxClaims + ")") : "");
                g.drawCenteredString(font, font.plainSubstrByWidth(roundStat, colW - 8),
                        cx + colW / 2, freeY + 28, SRETheme.IVORY);
                g.drawCenteredString(font, "每 +" + cfg.overflow.xpStep + " XP",
                        cx + colW / 2, freeY + 42, SRETheme.MUTED);

                List<PassReward> preview = cfg.rewardsForOverflowRound(nextRound);
                int py = freeY + 60;
                for (int rIdx = 0; rIdx < Math.min(4, preview.size()); rIdx++) {
                    PassReward r = preview.get(rIdx);
                    g.drawCenteredString(font, font.plainSubstrByWidth(r.label(), colW - 10),
                            cx + colW / 2, py, r.accentColor());
                    py += 13;
                }
                if (!cfg.overflow.everyFifthBonusRewards.isEmpty()) {
                    g.drawCenteredString(font, "逢5轮额外追赠", cx + colW / 2, freeY + fullH - 36, 0xFF6CD6A4);
                }
                String btnText = canClaimOv ? ("领取第" + nextRound + "轮") : "满级后解锁";
                int statusBg = canClaimOv ? 0xFFD4A438 : 0x55302B3D;
                g.fill(cx + 6, freeY + fullH - 22, cx + colW - 6, freeY + fullH - 6, statusBg);
                g.drawCenteredString(font, btnText, cx + colW / 2, freeY + fullH - 18,
                        canClaimOv ? 0xFF140F18 : SRETheme.MUTED);

                if (confirmModalKey == null && canClaimOv) {
                    hitBoxes.add(new HitBox(cx, freeY, colW, fullH, () -> {
                        playClick();
                        BattlePassClientCache.claimOverflow();
                    }, "点击领取第 " + nextRound + " 轮满级循环补给包"));
                }
            }
        }
    }

    private void renderRewardSlot(GuiGraphics g, int x, int y, int w, int h,
                                  List<PassReward> rewards, boolean reached,
                                  boolean claimed, boolean canClaim, boolean lockedPremium,
                                  boolean milestone, int mx, int my, Runnable onClick) {
        boolean hov = confirmModalKey == null && mx >= x && mx < x + w && my >= y && my < y + h;
        int bg = claimed ? 0xBB101714 : (canClaim ? 0xDD282012 : (lockedPremium ? 0xBB15121B : 0xCC161321));
        int border = canClaim ? (hov ? 0xFFFFE596 : 0xFFF4C95D)
                : (claimed ? 0x9949A878 : (milestone ? 0xAA8E7334 : SRETheme.BORDER));
        UiSurface.card(g, x, y, w, h, bg, border, UiSurface.RADIUS_ROW);

        if (rewards.isEmpty()) {
            g.drawCenteredString(font, "-", x + w / 2, y + h / 2 - 4, SRETheme.MUTED);
            return;
        }

        // 顶部主奖励色条
        int leadColor = rewards.get(0).accentColor();
        g.fill(x + 2, y + 2, x + w - 2, y + 4, lockedPremium ? SRETheme.withAlpha(leadColor, 0.45F) : leadColor);

        // 展示最多 3 行奖励
        int textY = y + 10;
        int maxLines = Math.max(1, (h - 32) / 12);
        for (int i = 0; i < Math.min(maxLines, rewards.size()); i++) {
            PassReward r = rewards.get(i);
            String line = font.plainSubstrByWidth(r.label(), w - 10);
            int color = claimed ? SRETheme.MUTED : (lockedPremium ? SRETheme.withAlpha(r.accentColor(), 0.72F) : r.accentColor());
            g.drawCenteredString(font, line, x + w / 2, textY, color);
            textY += 12;
        }
        if (rewards.size() > maxLines) {
            g.drawCenteredString(font, "+" + (rewards.size() - maxLines) + " 项", x + w / 2, textY, SRETheme.MUTED);
        }

        // 底部状态条
        int footY = y + h - 18;
        String statusText;
        int statusBg;
        int statusFg;
        if (claimed) {
            statusText = "已领取";
            statusBg = 0x55296B4A;
            statusFg = 0xFF8BE5B5;
        } else if (lockedPremium) {
            statusText = reached ? "解锁可领" : "进阶专属";
            statusBg = 0x663B2C16;
            statusFg = 0xFFD9B266;
        } else if (canClaim) {
            statusText = "点击领取";
            statusBg = hov ? 0xFFF4C95D : 0xFFD4A438;
            statusFg = 0xFF140F18;
        } else {
            statusText = "未达成";
            statusBg = 0x44262233;
            statusFg = SRETheme.MUTED;
        }
        g.fill(x + 5, footY, x + w - 5, footY + 13, statusBg);
        g.drawCenteredString(font, statusText, x + w / 2, footY + 3, statusFg);

        StringBuilder fullDesc = new StringBuilder();
        for (PassReward r : rewards) {
            if (!fullDesc.isEmpty()) fullDesc.append("  |  ");
            fullDesc.append(r.label());
        }
        if (hov) {
            hoverFooterHint = fullDesc.toString();
        }
        if (confirmModalKey == null && (canClaim || lockedPremium)) {
            hitBoxes.add(new HitBox(x, y, w, h, onClick, fullDesc.toString()));
        }
    }

    // =========================================================================
    // Tab 2 · 通行证任务（每日 / 每周 + 活跃礼 / 赛季挑战）
    // =========================================================================

    private void renderQuestsTab(GuiGraphics g, BattlePassSeasonConfig cfg,
                                 BattlePassPlayerState state, int accent, int mx, int my) {
        int subY = contentY;
        String[] subs = {
                "每日任务 (" + countDone(state.dailyQuests) + "/" + state.dailyQuests.size() + ")",
                "每周任务 (" + countDone(state.weeklyQuests) + "/" + state.weeklyQuests.size() + ")",
                "赛季挑战 (" + countDone(state.seasonQuests) + "/" + state.seasonQuests.size() + ")"
        };
        int subW = 136;
        for (int i = 0; i < subs.length; i++) {
            final int idx = i;
            int sx = contentX + i * (subW + 6);
            boolean active = questSubTab == i;
            drawActionBtn(g, sx, subY, subW, 20, subs[i], active ? accent : SRETheme.BORDER, true, mx, my, () -> {
                playClick();
                questSubTab = idx;
                questScrollRow = 0;
            }, "");
        }
        // 右侧刷新倒计时
        String cdText = questSubTab == 0 ? ("今日刷新剩余: " + untilMidnightText())
                : (questSubTab == 1 ? ("本周周期: " + (state.weeklyKey.isEmpty() ? "--" : state.weeklyKey))
                : "全赛季常驻累计");
        g.drawString(font, cdText, contentX + contentW - font.width(cdText), subY + 6, SRETheme.MUTED, false);

        int listY = subY + 26;
        // 每周子页显示周常活跃里程碑横幅
        if (questSubTab == 1 && cfg.weeklyMilestone != null) {
            int mh = 34;
            int doneW = state.countCompletedWeeklyQuests();
            int reqW = cfg.weeklyMilestone.requiredWeeklyCount;
            boolean ready = state.canClaimWeeklyMilestone(cfg);
            boolean claimed = state.weeklyMilestoneClaimed;
            UiSurface.card(g, contentX, listY, contentW, mh, 0xDD1F1910,
                    ready ? 0xFFF4C95D : accent, UiSurface.RADIUS_ROW);

            StringBuilder rewardDesc = new StringBuilder();
            if (cfg.weeklyMilestone.bonusXp > 0) rewardDesc.append("+").append(cfg.weeklyMilestone.bonusXp).append(" XP");
            for (PassReward r : cfg.weeklyMilestone.rewards) {
                if (!rewardDesc.isEmpty()) rewardDesc.append("  ");
                rewardDesc.append(r.label());
            }
            g.drawString(font, "周常活跃里程碑 (" + doneW + "/" + reqW + ")  奖励: " + rewardDesc,
                    contentX + 10, listY + 6, 0xFFF4C95D, false);
            UiSurface.progressRail(g, contentX + 10, listY + 21, contentW - 130, 6,
                    doneW / (float) Math.max(1, reqW), 0xFFF4C95D);

            String btnTxt = claimed ? "本周已领" : (ready ? "领取活跃礼" : "待达成");
            drawActionBtn(g, contentX + contentW - 104, listY + 6, 94, 22, btnTxt,
                    ready ? 0xFFF4C95D : SRETheme.BORDER, ready, mx, my, () -> {
                        playClick();
                        BattlePassClientCache.claimWeeklyMilestone();
                    }, "完成周常活跃里程碑即可领取曜金券与经验");
            listY += mh + 6;
        }

        List<BattlePassPlayerState.QuestProgress> list = questSubTab == 0 ? state.dailyQuests
                : (questSubTab == 1 ? state.weeklyQuests : state.seasonQuests);

        int availH = (contentY + contentH) - listY;
        int rowH = 38;
        int stride = rowH + 5;
        int perPage = Math.max(1, availH / stride);
        int maxScroll = Math.max(0, list.size() - perPage);
        questScrollRow = Math.max(0, Math.min(maxScroll, questScrollRow));

        if (list.isEmpty()) {
            g.drawCenteredString(font, "当前周期暂无任务", contentX + contentW / 2, listY + 24, SRETheme.MUTED);
            return;
        }

        for (int i = 0; i < perPage; i++) {
            int idx = questScrollRow + i;
            if (idx >= list.size()) break;
            BattlePassPlayerState.QuestProgress q = list.get(idx);
            int ry = listY + i * stride;
            int rowAccent = q.completed ? SRETheme.GREEN : accent;
            UiSurface.card(g, contentX, ry, contentW, rowH, SRETheme.CARD_BG,
                    q.completed ? 0x9948B87E : SRETheme.CARD_BORDER, UiSurface.RADIUS_ROW);
            g.fill(contentX + 1, ry + 3, contentX + 4, ry + rowH - 3, rowAccent);

            int barW = Math.min(165, Math.max(70, contentW / 4));
            int barX = contentX + contentW - barW - 12;
            String frac = q.completed ? "已完成" : (q.progress + " / " + q.target);
            g.drawString(font, frac, barX - font.width(frac) - 10, ry + 15,
                    q.completed ? SRETheme.GREEN : SRETheme.IVORY, false);
            UiSurface.progressRail(g, barX, ry + 16, barW, 6, q.progress / (float) Math.max(1, q.target), rowAccent);

            int maxTextW = Math.max(80, barX - font.width(frac) - contentX - 24);
            g.drawString(font, font.plainSubstrByWidth(q.title, maxTextW), contentX + 12, ry + 4,
                    q.completed ? SRETheme.GREEN : SRETheme.IVORY, false);
            g.drawString(font, font.plainSubstrByWidth(q.description, maxTextW), contentX + 12, ry + 15,
                    SRETheme.MUTED, false);

            List<String> rw = new ArrayList<>();
            if (q.rewardXp > 0) rw.add("+" + q.rewardXp + " XP");
            if (q.rewardVouchers > 0) rw.add("+" + q.rewardVouchers + " 曜金券");
            if (q.rewardCoins > 0) rw.add("+" + q.rewardCoins + " 金币");
            g.drawString(font, font.plainSubstrByWidth("奖励: " + String.join("  ", rw), maxTextW),
                    contentX + 12, ry + 26, 0xFFF4C95D, false);
        }
    }

    // =========================================================================
    // Tab 3 · 赛季兑换阁
    // =========================================================================

    private void renderShopTab(GuiGraphics g, BattlePassSeasonConfig cfg,
                               BattlePassPlayerState state, GildedVoucherState voucher,
                               int accent, int mx, int my) {
        List<BattlePassSeasonConfig.ExchangeOffer> offers = cfg.exchangeShop;
        if (offers.isEmpty()) {
            g.drawCenteredString(font, "本赛季兑换阁暂未上架商品", contentX + contentW / 2, contentY + contentH / 2 - 6, SRETheme.MUTED);
            return;
        }
        int cols = contentW >= 580 ? 3 : 2;
        int gap = 8;
        int cardW = (contentW - gap * (cols - 1)) / cols;
        int cardH = 92;
        int rowsVisible = Math.max(1, contentH / (cardH + gap));
        int totalRows = (offers.size() + cols - 1) / cols;
        shopScrollRow = Math.max(0, Math.min(Math.max(0, totalRows - rowsVisible), shopScrollRow));

        int curLv = cfg.levelForTotalXp(state.totalSeasonXp);

        for (int r = 0; r < rowsVisible; r++) {
            int rowIdx = shopScrollRow + r;
            for (int c = 0; c < cols; c++) {
                int idx = rowIdx * cols + c;
                if (idx >= offers.size()) break;
                BattlePassSeasonConfig.ExchangeOffer offer = offers.get(idx);
                int cx = contentX + c * (cardW + gap);
                int cy = contentY + r * (cardH + gap);

                int bought = state.shopPurchased.getOrDefault(offer.id, 0);
                boolean soldOut = offer.limitPerPlayer > 0 && bought >= offer.limitPerPlayer;
                boolean lvOk = curLv >= offer.requireLevel;
                boolean premOk = !offer.requirePremium || state.premiumUnlocked;
                boolean enough = voucher.balance >= offer.costVouchers;
                boolean canBuy = !soldOut && lvOk && premOk && enough;

                UiSurface.card(g, cx, cy, cardW, cardH, SRETheme.CARD_BG,
                        canBuy ? accent : SRETheme.CARD_BORDER, UiSurface.RADIUS_ROW);

                g.drawString(font, font.plainSubstrByWidth(offer.name, cardW - 14),
                        cx + 8, cy + 7, 0xFFFFF4CC, false);
                g.drawString(font, font.plainSubstrByWidth(offer.description, cardW - 14),
                        cx + 8, cy + 19, SRETheme.MUTED, false);

                StringBuilder rwStr = new StringBuilder();
                for (PassReward rw : offer.rewards) {
                    if (!rwStr.isEmpty()) rwStr.append(" + ");
                    rwStr.append(rw.label());
                }
                g.drawString(font, font.plainSubstrByWidth("含: " + rwStr, cardW - 14),
                        cx + 8, cy + 32, 0xFF8BE5B5, false);

                // 门槛与限购信息
                List<String> tags = new ArrayList<>();
                if (offer.requireLevel > 0) tags.add("需Lv." + offer.requireLevel);
                if (offer.requirePremium) tags.add("需进阶轨");
                if (offer.limitPerPlayer > 0) tags.add("限购 " + bought + "/" + offer.limitPerPlayer);
                else tags.add("不限购");
                g.drawString(font, font.plainSubstrByWidth(String.join(" · ", tags), cardW - 14),
                        cx + 8, cy + 47, SRETheme.GILT, false);

                String btnLabel;
                if (soldOut) btnLabel = "已兑完";
                else if (!lvOk) btnLabel = "需 Lv." + offer.requireLevel;
                else if (!premOk) btnLabel = "需解锁进阶轨";
                else if (!enough) btnLabel = "曜金券不足 (" + offer.costVouchers + ")";
                else btnLabel = "兑换 · " + offer.costVouchers + " 曜金券";

                drawActionBtn(g, cx + 8, cy + cardH - 26, cardW - 16, 19, btnLabel,
                        canBuy ? 0xFFF4C95D : SRETheme.BORDER, canBuy, mx, my, () -> {
                            playClick();
                            confirmModalKey = "exchange:" + offer.id;
                        }, offer.name + "：" + rwStr);
            }
        }
    }

    // =========================================================================
    // Tab 4 · 规则与当日限额
    // =========================================================================

    private void renderRulesTab(GuiGraphics g, BattlePassSeasonConfig cfg,
                                BattlePassGlobalConfig global, BattlePassPlayerState state,
                                GildedVoucherState voucher, int accent) {
        int cardW = (contentW - 18) / 4;
        int y = contentY;
        UiSurface.statPlaque(g, font, contentX, y, cardW, 40,
                Component.literal("今日对局 XP"),
                state.dailyMatchXpEarned + (global.dailyMatchXpCap > 0 ? ("/" + global.dailyMatchXpCap) : "/不限"),
                accent);
        UiSurface.statPlaque(g, font, contentX + cardW + 6, y, cardW, 40,
                Component.literal("本周 MVP 曜金券"),
                state.weeklyMvpVouchersEarned + (global.weeklyMvpVoucherCap > 0 ? ("/" + global.weeklyMvpVoucherCap) : "/不限"),
                0xFFF4C95D);
        UiSurface.statPlaque(g, font, contentX + (cardW + 6) * 2, y, cardW, 40,
                Component.literal("有效对局门槛"),
                (global.minPlayers > 0 ? (global.minPlayers + "人/") : "不限人/")
                        + (global.minDurationSeconds > 0 ? (global.minDurationSeconds + "秒") : "不限时"),
                0xFF68B6E8);
        UiSurface.statPlaque(g, font, contentX + (cardW + 6) * 3, y, cardW, 40,
                Component.literal("曜金券总计"),
                "余" + voucher.balance + " / 累获" + voucher.totalEarned,
                0xFF6CD6A4);

        int boxY = y + 48;
        int boxH = contentH - 50;
        UiSurface.card(g, contentX, boxY, contentW, boxH, SRETheme.OBSIDIAN_DEEP, SRETheme.BORDER, UiSurface.RADIUS_ROW);

        String[] lines = {
                "【1. 对局自然产出】有效对局结算：完赛 +" + global.xpMatchFinish
                        + " / 胜利 +" + global.xpMatchWin
                        + " / 存活 +" + global.xpMatchSurvive
                        + " / 有效阵营击杀 +" + global.xpValidKill + "(单局限" + global.xpValidKillCapPerMatch + ")"
                        + " / 列车任务 +" + global.xpTrainTask + "(单局限" + global.xpTrainTaskCapPerMatch + ")"
                        + " / MVP +" + global.xpMvpBonus + " XP 与 +" + global.mvpVoucherPerMatch + " 曜金券。",
                "【2. 防刷守卫】仅统计有效阵营击杀（排除同阵营误杀与自杀）；挂机或中途退局不计完赛奖励。任务经验不受每日对局上限限制。",
                "【3. 曜金券获取途径】① 通行证免费轨与进阶轨节点返还（打满进阶轨可续杯下期）；② 周常活跃里程碑、赛季挑战与有效对局 MVP；③ 巡游活动、列车邮件与管理员发放。",
                "【4. 满级循环里程】达到 Lv." + cfg.maxLevel + " 后每满 " + cfg.overflow.xpStep
                        + " XP 即可在轨程末端领取循环补给包（逢 5 轮额外追赠奖励），单赛季上限 "
                        + (cfg.overflow.maxClaims > 0 ? (cfg.overflow.maxClaims + " 轮") : "无上限") + "。",
                "【5. 赛季末自动补发】赛季切换时，所有已解锁但忘记领取的双轨与循环奖励，均会自动打包发送至你的【列车邮箱】，跨赛季离线登录也不会丢失。",
                "【6. 职业卡容量保护】若某级包含阵营卡/自选卡且你的仓库已达上限，一键全领会自动保留该项为未领状态，绝不会吞卡。"
        };
        int ty = boxY + 10;
        int maxW = contentW - 24;
        for (String line : lines) {
            for (var seq : font.split(Component.literal(line), maxW)) {
                if (ty + 11 > boxY + boxH - 6) break;
                g.drawString(font, seq, contentX + 12, ty, SRETheme.IVORY, false);
                ty += 12;
            }
            ty += 4;
        }
    }

    // =========================================================================
    // 底部操作条 & 确认弹层
    // =========================================================================

    private void renderFooterBar(GuiGraphics g, BattlePassSeasonConfig cfg,
                                 BattlePassPlayerState state, int accent, int mx, int my) {
        int y = panelY + panelH - 32;
        UiSurface.brassRailDivider(g, contentX, y - 5, contentW, accent, 0.55F);

        int claimable = state.countClaimable(cfg);
        int rightX = contentX + contentW;

        // 一键全领按钮
        int claimAllW = 112;
        rightX -= claimAllW;
        drawActionBtn(g, rightX, y, claimAllW, 22,
                claimable > 0 ? ("一键领取 (" + claimable + ")") : "暂无可领奖励",
                claimable > 0 ? 0xFFF4C95D : SRETheme.BORDER, claimable > 0, mx, my, () -> {
                    playClick();
                    BattlePassClientCache.claimAll();
                    LobbyLiveSyncBus.notifyAction("battle_pass", "已一键领取赛季通行证奖励", 0xFFF4C95D);
                }, "一次性领取全部已解锁的双轨奖励、循环包与周常活跃礼");

        // 轨程页附加翻页与定位控件
        if (activeTab == TAB_TRACK) {
            int visibleCols = visibleTrackCols();
            int totalCols = cfg.maxLevel + (cfg.overflow != null && cfg.overflow.enabled ? 1 : 0);
            int maxScroll = Math.max(0, totalCols - visibleCols);

            rightX -= 6;
            rightX -= 26;
            drawActionBtn(g, rightX, y, 26, 22, ">", accent, trackScrollCol < maxScroll, mx, my,
                    () -> { playClick(); trackScrollCol = Math.min(maxScroll, trackScrollCol + visibleCols); }, "向后翻页");

            rightX -= 4;
            rightX -= 26;
            drawActionBtn(g, rightX, y, 26, 22, "<", accent, trackScrollCol > 0, mx, my,
                    () -> { playClick(); trackScrollCol = Math.max(0, trackScrollCol - visibleCols); }, "向前翻页");

            rightX -= 6;
            rightX -= 68;
            drawActionBtn(g, rightX, y, 68, 22, "定位当前", accent, true, mx, my,
                    () -> { playClick(); jumpToCurrentLevel(); }, "快速定位至当前通行证等级");
        }

        String hint = hoverFooterHint.isEmpty()
                ? "提示：支持鼠标滚轮滚动浏览 · 赛季末未领奖励自动邮寄列车邮箱"
                : hoverFooterHint;
        int maxHintW = Math.max(60, rightX - contentX - 10);
        g.drawString(font, font.plainSubstrByWidth(hint, maxHintW), contentX, y + 7,
                hoverFooterHint.isEmpty() ? SRETheme.MUTED : 0xFFFFE599, false);
    }

    private void renderConfirmModal(GuiGraphics g, BattlePassSeasonConfig cfg,
                                    BattlePassPlayerState state, GildedVoucherState voucher,
                                    int accent, int mx, int my) {
        g.flush();
        g.pose().pushPose();
        g.pose().translate(0.0F, 0.0F, 260.0F);
        try {
            g.fill(0, 0, width, height, 0xCC090810);
            int mw = 310;
            int mh = 152;
            int mx0 = (width - mw) / 2;
            int my0 = (height - mh) / 2;
            UiSurface.obsidianPanel(g, mx0, my0, mw, mh, 0xFFF4C95D, 1.0F);

            if ("premium".equals(confirmModalKey)) {
                int curLv = cfg.levelForTotalXp(state.totalSeasonXp);
                int retroCount = 0;
                int totalPremVoucher = 0;
                for (BattlePassSeasonConfig.TierConfig t : cfg.tiers) {
                    if (t.level <= curLv && !t.premium.isEmpty()) retroCount++;
                    for (PassReward r : t.premium) {
                        if (PassReward.TYPE_VOUCHER.equals(r.type)) totalPremVoucher += r.amount;
                    }
                }
                g.drawCenteredString(font, "解锁头等沙龙 · 进阶通行证", mx0 + mw / 2, my0 + 16, 0xFFF4C95D);
                g.drawCenteredString(font, "花费 " + cfg.premiumPriceVouchers + " 枚曜金券（当前余额 " + voucher.balance + "）",
                        mx0 + mw / 2, my0 + 38, SRETheme.IVORY);
                g.drawCenteredString(font, "解锁后立即补领 Lv.1~" + curLv + " 共 " + retroCount + " 级进阶奖励",
                        mx0 + mw / 2, my0 + 56, 0xFF8BE5B5);
                g.drawCenteredString(font, "本季进阶轨打满累计可回血 " + totalPremVoucher + " 枚曜金券",
                        mx0 + mw / 2, my0 + 74, SRETheme.GILT);

                boolean enough = voucher.balance >= cfg.premiumPriceVouchers;
                drawModalBtn(g, mx0 + 34, my0 + mh - 36, 110, 22,
                        enough ? "确认解锁" : "曜金券不足", enough ? 0xFFF4C95D : SRETheme.BORDER, enough, mx, my, () -> {
                            playClick();
                            confirmModalKey = null;
                            BattlePassClientCache.buyPremium();
                            LobbyLiveSyncBus.notifyAction("battle_pass", "已解锁本赛季进阶通行证", 0xFFF4C95D);
                        });
                drawModalBtn(g, mx0 + mw - 144, my0 + mh - 36, 110, 22, "取消", SRETheme.BORDER, true, mx, my, () -> {
                    playClick();
                    confirmModalKey = null;
                });
            } else if (confirmModalKey.startsWith("exchange:")) {
                String offerId = confirmModalKey.substring("exchange:".length());
                BattlePassSeasonConfig.ExchangeOffer offer = cfg.getOffer(offerId);
                if (offer == null) {
                    confirmModalKey = null;
                    return;
                }
                g.drawCenteredString(font, "确认兑换赛季商品", mx0 + mw / 2, my0 + 16, 0xFFF4C95D);
                g.drawCenteredString(font, offer.name, mx0 + mw / 2, my0 + 38, SRETheme.IVORY);
                g.drawCenteredString(font, "消耗 " + offer.costVouchers + " 曜金券（余额 " + voucher.balance + "）",
                        mx0 + mw / 2, my0 + 58, 0xFFF4C95D);
                StringBuilder rw = new StringBuilder();
                for (PassReward r : offer.rewards) {
                    if (!rw.isEmpty()) rw.append(" + ");
                    rw.append(r.label());
                }
                g.drawCenteredString(font, font.plainSubstrByWidth("获得: " + rw, mw - 24),
                        mx0 + mw / 2, my0 + 78, 0xFF8BE5B5);

                boolean enough = voucher.balance >= offer.costVouchers;
                drawModalBtn(g, mx0 + 34, my0 + mh - 36, 110, 22, "确认兑换",
                        enough ? 0xFFF4C95D : SRETheme.BORDER, enough, mx, my, () -> {
                            playClick();
                            confirmModalKey = null;
                            BattlePassClientCache.buyExchange(offer.id);
                            LobbyLiveSyncBus.notifyAction("battle_pass", "赛季兑换阁已兑换：" + offer.name, 0xFFF4C95D);
                        });
                drawModalBtn(g, mx0 + mw - 144, my0 + mh - 36, 110, 22, "取消", SRETheme.BORDER, true, mx, my, () -> {
                    playClick();
                    confirmModalKey = null;
                });
            }
        } finally {
            g.pose().popPose();
        }
    }

    // =========================================================================
    // 输入处理
    // =========================================================================

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) return super.mouseClicked(mouseX, mouseY, button);
        for (int i = hitBoxes.size() - 1; i >= 0; i--) {
            HitBox hb = hitBoxes.get(i);
            if (hb.contains(mouseX, mouseY)) {
                hb.action().run();
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (confirmModalKey != null) return true;
        int dir = scrollY > 0 ? -1 : (scrollY < 0 ? 1 : 0);
        if (dir == 0) return false;
        if (activeTab == TAB_TRACK) {
            BattlePassSeasonConfig cfg = BattlePassClientCache.season();
            int totalCols = cfg.maxLevel + (cfg.overflow != null && cfg.overflow.enabled ? 1 : 0);
            int maxScroll = Math.max(0, totalCols - visibleTrackCols());
            trackScrollCol = Math.max(0, Math.min(maxScroll, trackScrollCol + dir * 2));
            return true;
        }
        if (activeTab == TAB_QUESTS) {
            questScrollRow = Math.max(0, questScrollRow + dir);
            return true;
        }
        if (activeTab == TAB_SHOP) {
            shopScrollRow = Math.max(0, shopScrollRow + dir);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    // =========================================================================
    // 控件绘制与辅助
    // =========================================================================

    private void drawActionBtn(GuiGraphics g, int x, int y, int w, int h, String text,
                               int accent, boolean enabled, int mx, int my, Runnable action, String hint) {
        boolean hov = confirmModalKey == null && enabled && mx >= x && mx < x + w && my >= y && my < y + h;
        UiSurface.controlCard(g, x, y, w, h, hov ? 1.0F : 0.0F, false, enabled, accent, 1.0F);
        g.drawCenteredString(font, font.plainSubstrByWidth(text, w - 8), x + w / 2, y + (h - 8) / 2,
                enabled ? (hov ? 0xFFFFF4CC : SRETheme.IVORY) : SRETheme.MUTED);
        if (hov && hint != null && !hint.isEmpty()) {
            hoverFooterHint = hint;
        }
        if (confirmModalKey == null && enabled) {
            hitBoxes.add(new HitBox(x, y, w, h, action, hint == null ? "" : hint));
        }
    }

    private void drawModalBtn(GuiGraphics g, int x, int y, int w, int h, String text,
                              int accent, boolean enabled, int mx, int my, Runnable action) {
        boolean hov = enabled && mx >= x && mx < x + w && my >= y && my < y + h;
        UiSurface.controlCard(g, x, y, w, h, hov ? 1.0F : 0.0F, false, enabled, accent, 1.0F);
        g.drawCenteredString(font, text, x + w / 2, y + (h - 8) / 2,
                enabled ? (hov ? 0xFFFFF4CC : SRETheme.IVORY) : SRETheme.MUTED);
        if (enabled) {
            hitBoxes.add(new HitBox(x, y, w, h, action, ""));
        }
    }

    private void drawMiniBtn(GuiGraphics g, int x, int y, int w, int h, String text,
                             int accent, int mx, int my, Runnable action, String hint) {
        boolean hov = confirmModalKey == null && mx >= x && mx < x + w && my >= y && my < y + h;
        UiSurface.controlCard(g, x, y, w, h, hov ? 1.0F : 0.0F, false, true, accent, 1.0F);
        g.drawCenteredString(font, text, x + w / 2, y + (h - 8) / 2, hov ? 0xFFFFD8D8 : SRETheme.MUTED);
        if (confirmModalKey == null) {
            hitBoxes.add(new HitBox(x, y, w, h, action, hint));
        }
    }

    private static int countDone(List<BattlePassPlayerState.QuestProgress> list) {
        int n = 0;
        for (var q : list) {
            if (q != null && q.completed) n++;
        }
        return n;
    }

    private static String untilMidnightText() {
        ZonedDateTime now = ZonedDateTime.now(ZoneId.systemDefault());
        ZonedDateTime next = LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault());
        Duration d = Duration.between(now, next);
        return d.toHours() + "小时" + d.toMinutesPart() + "分";
    }

    private void playClick() {
        Minecraft mc = Minecraft.getInstance();
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.05F, 0.45F));
    }
}
