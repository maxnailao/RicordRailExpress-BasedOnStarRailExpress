package io.wifi.starrailexpress.battlepass.client;

import com.mojang.blaze3d.vertex.BufferBuilder;
import io.wifi.starrailexpress.battlepass.BattlePassGlobalConfig;
import io.wifi.starrailexpress.battlepass.BattlePassPlayerState;
import io.wifi.starrailexpress.battlepass.BattlePassSeasonConfig;
import io.wifi.starrailexpress.battlepass.GildedVoucherState;
import io.wifi.starrailexpress.battlepass.PassReward;
import io.wifi.starrailexpress.battlepass.network.PassDossierRevealS2CPayload;
import io.wifi.starrailexpress.client.gui.lobby.LobbyLiveSyncBus;
import io.wifi.starrailexpress.client.gui.screen.ingame.LobbySubscreenRenderer;
import io.wifi.starrailexpress.client.ui.CinemaSculptAssets;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import net.exmo.sre.loading.CinemaUiBridge;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/**
 * 玩家端赛季通行证 V2 全屏剧场界面（纯 2D 月夜曜石黄铜 + Skija 3× 超采样实体雕塑）。
 * <ul>
 *     <li>顶部「动态星海午夜特快」：5 节 Skija 黄金车厢随等级逐节亮灯，下方直连玩家自选道岔航线；</li>
 *     <li>星轨车票页：每 10 级枢纽站可扳动黄铜道岔，双轨采用带真实物品图标的实体打孔火漆车票，领奖触发检票钳火花；</li>
 *     <li>密室三选一火漆案卷：大里程碑站弹出三封滴蜡密封信封，亲手拆封保底主奖 + 惊喜加码；</li>
 *     <li>悬疑案卷与密约页：左侧红线串联案卷任务，右侧每日签契「午夜火漆密约」带入下一场对局；</li>
 *     <li>赛季兑换阁：展示礼包真实物品图标，二次确认防误购。</li>
 * </ul>
 */
@Environment(EnvType.CLIENT)
public class BattlePassScreen extends Screen {

    private static final int TAB_TRACK = 0;
    private static final int TAB_QUESTS = 1;
    private static final int TAB_SHOP = 2;
    private static final int TAB_RULES = 3;

    private static final CinemaUiBridge.SpriteId[] CARRIAGE_SPRITES = {
            CinemaUiBridge.SpriteId.CAR_CABOOSE,
            CinemaUiBridge.SpriteId.CAR_DISPATCH,
            CinemaUiBridge.SpriteId.CAR_DINING,
            CinemaUiBridge.SpriteId.CAR_SLEEPER,
            CinemaUiBridge.SpriteId.CAR_LOCOMOTIVE
    };

    @Nullable
    private final Screen parent;

    private int activeTab = TAB_TRACK;
    private int questSubTab = 0;
    private int trackScrollCol = 0;
    private int questScrollRow = 0;
    private int shopScrollRow = 0;
    private int rulesScrollRow;

    // 午夜火漆密约选择态
    private int selectedPactIdx = 0;
    private boolean selectedPactRisky = false;

    // 弹层状态
    @Nullable
    private String confirmModalKey = null; // "premium" | "exchange:<id>"
    private int dossierLevel = -1;
    private boolean dossierPremium = false;
    private boolean dossierWaitingServer = false;
    @Nullable
    private PassDossierRevealS2CPayload dossierReveal = null;

    // 检票钳动画与火花粒子
    private float punchFxX, punchFxY;
    private long punchFxStartMs = 0L;
    private final CinemaUiBridge.FrameClock clock = new CinemaUiBridge.FrameClock();
    private float sparkStep;
    private final List<Spark> sparks = new ArrayList<>();
    private final Random fxRng = new Random();

    private final List<HitBox> hitBoxes = new ArrayList<>();
    private String hoverFooterHint = "";

    private int panelX, panelY, panelW, panelH;
    private int stageY, stageH;
    private int tabBarY, tabBarH;
    private int contentX, contentY, contentW, contentH;
    private int footerY, footerBtnH;

    private record HitBox(int x, int y, int w, int h, Runnable action, String hint) {
        boolean contains(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    private static final class Spark {
        float x, y, vx, vy, life, maxLife;
        int rgb;

        Spark(float x, float y, float vx, float vy, float maxLife, int rgb) {
            this.x = x; this.y = y; this.vx = vx; this.vy = vy;
            this.life = 0F; this.maxLife = maxLife; this.rgb = rgb;
        }
    }

    public BattlePassScreen() {
        this(null);
    }

    public BattlePassScreen(@Nullable Screen parent) {
        super(Component.literal("子夜航迹"));
        this.parent = parent;
    }

    /** 服务端回传三选一火漆案卷拆封结果时触发。 */
    public void onDossierRevealed(PassDossierRevealS2CPayload payload) {
        if (payload == null) return;
        this.dossierLevel = payload.level();
        this.dossierPremium = payload.premium();
        this.dossierWaitingServer = false;
        this.dossierReveal = payload;
        spawnSparks(this.width * 0.5F, this.height * 0.46F, 26, 0xF4C95D);
        playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.35F, 0.55F);
    }

    @Override
    protected void init() {
        super.init();
        int marginX = this.width >= 520 ? 16 : 6;
        int topMargin = this.height >= 260 ? 15 : 10;
        int botMargin = this.height >= 300 ? 10 : 4;
        panelW = Math.min(780, this.width - marginX * 2);
        panelH = Math.min(454, Math.max(216, this.height - topMargin - botMargin));
        panelX = (this.width - panelW) / 2;
        panelY = Math.max(topMargin, (this.height - panelH) / 2 + 4);
        panelY = Math.min(panelY, Math.max(0, this.height - panelH - botMargin));

        stageY = panelY + 32;
        stageH = panelH >= 360 ? 60 : (panelH >= 290 ? 50 : 40);
        tabBarY = stageY + stageH + 3;
        tabBarH = panelH >= 290 ? 20 : 18;

        int padX = panelW >= 540 ? 14 : 10;
        contentX = panelX + padX;
        contentW = panelW - padX * 2;
        contentY = tabBarY + tabBarH + 5;

        footerBtnH = panelH >= 290 ? 20 : 18;
        footerY = panelY + panelH - footerBtnH - 5;
        contentH = Math.max(60, (footerY - 6) - contentY);

        BattlePassClientCache.requestSync();
        jumpToCurrentLevel();
    }

    private void jumpToCurrentLevel() {
        BattlePassSeasonConfig cfg = BattlePassClientCache.season();
        int curLv = BattlePassClientCache.currentLevel();
        int visibleCols = visibleTrackCols();
        int totalCols = cfg.maxLevel + (cfg.overflow != null && cfg.overflow.enabled ? 1 : 0);
        trackScrollCol = Math.max(0, Math.min(Math.max(0, totalCols - visibleCols), Math.max(0, curLv - 2)));
    }

    private int visibleTrackCols() {
        int leftLabelW = contentW >= 520 ? 48 : 38;
        int areaW = Math.max(120, contentW - leftLabelW - 6);
        return Math.max(3, Math.min(6, areaW / 98));
    }

    private boolean hasAnyModal() {
        return confirmModalKey != null || dossierLevel > 0;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // 空实现：彻底阻断原版模糊遮罩
    }

    @Override
    public void onClose() {
        if (dossierLevel > 0) {
            dossierLevel = -1;
            dossierReveal = null;
            dossierWaitingServer = false;
            return;
        }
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
        sparkStep = clock.tick() * 60;
        hitBoxes.clear();
        hoverFooterHint = "";

        BattlePassSeasonConfig cfg = BattlePassClientCache.season();
        BattlePassGlobalConfig global = BattlePassClientCache.global();
        BattlePassPlayerState state = BattlePassClientCache.playerState();
        GildedVoucherState voucher = BattlePassClientCache.voucherState();
        int accent = cfg.accentColorArgb();

        LobbySubscreenRenderer.background(g, this.width, this.height);
        UiSurface.obsidianPanel(g, panelX, panelY, panelW, panelH, accent, 1.0F);
        String remStatus = BattlePassClientCache.remainingWindowText();
        int closeX = panelX + panelW - 26;
        int remW = font.width(remStatus);
        int statusX = closeX - 8 - remW;
        int maxHeaderTitleW = Math.max(60, statusX - (panelX + 24) - 10);
        String rawHeaderTitle = cfg.title + (cfg.subtitle.isEmpty() ? "" : ("  |  " + cfg.subtitle));
        String headerTitle = font.width(rawHeaderTitle) > maxHeaderTitleW
                ? font.plainSubstrByWidth(rawHeaderTitle, Math.max(16, maxHeaderTitleW - 6)) + "..."
                : rawHeaderTitle;
        LobbySubscreenRenderer.header(g, font, panelX + 1, panelY + 1, panelW - 2, headerTitle, null);
        if (!remStatus.isEmpty() && statusX > panelX + 90) {
            g.drawString(font, remStatus, statusX, panelY + 11, SRETheme.MUTED, false);
        }

        // 角落黄铜雕花装饰
        CinemaSculptAssets.draw(g, CinemaSculptAssets.Art.PANEL_CORNER_DECO, panelX + 2, panelY + panelH - 22, 20, 20, 0x88E5C068);
        CinemaSculptAssets.draw(g, CinemaSculptAssets.Art.PANEL_CORNER_DECO, panelX + panelW - 22, panelY + panelH - 22, 20, 20, 0x88E5C068, true);

        drawMiniBtn(g, closeX, panelY + 5, 20, 20, "X", SRETheme.SIGNAL, mouseX, mouseY, this::onClose, "关闭页面");

        // 1. 顶部动态星海午夜特快 5 节车厢舞台
        renderMidnightExpressStage(g, cfg, state, voucher, accent, mouseX, mouseY);

        // 2. 页签导航
        renderTabBar(g, cfg, state, accent, mouseX, mouseY);

        // 3. 主内容
        if (!global.enabled) {
            g.drawCenteredString(font, "服务器当前已暂停子夜航迹系统", panelX + panelW / 2, contentY + contentH / 2 - 6, SRETheme.MUTED);
        } else {
            switch (activeTab) {
                case TAB_TRACK -> renderTrackTab(g, cfg, state, accent, mouseX, mouseY);
                case TAB_QUESTS -> renderQuestsAndPactTab(g, cfg, global, state, accent, mouseX, mouseY);
                case TAB_SHOP -> renderShopTab(g, cfg, state, voucher, accent, mouseX, mouseY);
                case TAB_RULES -> renderRulesTab(g, cfg, global, state, voucher, accent);
                default -> {
                }
            }
        }

        // 4. 底部操作栏
        renderFooterBar(g, cfg, state, accent, mouseX, mouseY);

        // 5. 检票钳咬口特效 & 火花粒子
        renderPunchFxAndSparks(g);

        // 6. 弹层（高 Z 轴隔离防 ModernUI 穿字）
        if (dossierLevel > 0) {
            renderDossierModal(g, cfg, state, accent, mouseX, mouseY);
        } else if (confirmModalKey != null) {
            renderConfirmModal(g, cfg, state, voucher, accent, mouseX, mouseY);
        }

        super.render(g, mouseX, mouseY, partialTick);
    }

    // =========================================================================
    // 顶部动态星海午夜特快舞台（5 节 Skija 车厢逐段亮灯 + 航线道岔色轨）
    // =========================================================================

    private void renderMidnightExpressStage(GuiGraphics g, BattlePassSeasonConfig cfg,
                                            BattlePassPlayerState state, GildedVoucherState voucher,
                                            int accent, int mx, int my) {
        int sx = contentX;
        int sy = stageY;
        int sw = contentW;
        int sh = stageH;
        float t = CinemaUiBridge.continuousSeconds();
        boolean motion = CinemaUiBridge.motionEnabled();
        boolean compact = sh < 48;

        // 车厢宽度取决于两侧控件，管理员比普通玩家多一个编辑按钮。
        int badgeW = Math.min(84, Math.max(70, sw / 6));
        int badgeX = sx + 5;
        int badgeRight = badgeX + badgeW;

        boolean isOp = minecraft != null && minecraft.player != null && minecraft.player.hasPermissions(2);
        int topBtnH = compact ? 16 : 19;
        int topBtnY = sy + (compact ? 3 : 6);
        int opW = isOp ? (sw >= 500 ? 60 : 36) : 0;
        int opX = sx + sw - 5 - opW;

        String premLabel = state.premiumUnlocked
                ? "鎏金航迹"
                : (sw >= 500 ? ("解锁鎏金(" + cfg.premiumPriceVouchers + "券)") : ("鎏金(" + cfg.premiumPriceVouchers + "券)"));
        if (sw < 360 && font.width(premLabel) > 72) premLabel = "解锁鎏金";
        int premW = state.premiumUnlocked
                ? Math.max(58, font.width(premLabel) + 12)
                : Math.max(sw >= 500 ? 98 : 78, font.width(premLabel) + 10);
        int premX = (isOp ? (opX - 4) : (sx + sw - 5)) - premW;

        String vTxt = "曜金券 " + voucher.balance;
        int vH = compact ? 16 : 19;
        int vW = Math.max(86, font.width(vTxt) + 26);
        int vx = sx + sw - 5 - vW;
        int vy = sy + sh - vH - (compact ? 3 : 5);

        int rightClusterLeft = Math.min(premX, vx);
        int trainAvailLeft = badgeRight + 8;
        int trainAvailW = rightClusterLeft - trainAvailLeft - 8;

        // 午夜星幕渐变背景
        UiSurface.card(g, sx, sy, sw, sh, 0xEE0B0A14, 0x995B4828, UiSurface.RADIUS_ROW);
        g.enableScissor(sx + 1, sy + 1, sx + sw - 1, sy + sh - 1);
        try {
            // 流动星尘与高架铁轨光带
            BufferBuilder q = CinemaUiBridge.beginQuads(g);
            Matrix4f m = g.pose().last().pose();
            CinemaUiBridge.putVGradient(q, m, sx + 1, sy + 1, sx + sw - 1, sy + sh - 1, 0xFF0A0D1E, 0xFF171122);
            int starRange = Math.max(10, sh - 18);
            int stars = CinemaUiBridge.fast() ? 0 : Math.round(24 * clock.densityScale());
            for (int i = 0; i < stars; i++) {
                float speed = 10.0F + (i % 4) * 7.0F;
                float px = sx + (((i * 67.0F) - (motion ? t * speed : 0.0F)) % sw + sw) % sw;
                float py = sy + 4.0F + ((i * 23) % starRange);
                float tw = motion ? (0.45F + 0.55F * Mth.sin(t * 2.4F + i)) : 0.8F;
                int starCol = SRETheme.withAlpha((i % 3 == 0) ? 0xFFFFE5A0 : 0xFFB8D4FF, tw * 0.72F);
                CinemaUiBridge.putRect(q, m, px, py, px + 1.6F, py + 1.6F, starCol);
            }
            // 高架黄铜轨道与流动枕木
            int railY = sy + sh - (compact ? 8 : 12);
            CinemaUiBridge.putRect(q, m, sx + 4, railY, sx + sw - 4, railY + 2, 0xAA9A7836);
            float sleeperShift = motion ? ((t * 44.0F) % 14.0F) : 0.0F;
            for (float rx = sx + 4 - sleeperShift; rx < sx + sw - 4; rx += 14.0F) {
                CinemaUiBridge.putRect(q, m, rx, railY + 2, rx + 5.0F, railY + 4, 0x775E4925);
            }
            CinemaUiBridge.finishBatch(q, false);

            int curLv = cfg.levelForTotalXp(state.totalSeasonXp);
            int trainW = Math.min(340, trainAvailW);
            if (trainW >= 68) {
                int carGap = 2;
                int carW = (trainW - carGap * 4) / 5;
                int carH = Math.min(24, Math.max(14, railY - sy - 8));
                int trainX = trainAvailLeft + (trainAvailW - trainW) / 2;
                int baseCarY = railY - carH - 2;

                // 车头暖金前照灯径向光束
                CinemaUiBridge.fillRadialGlow(g, trainX + trainW + 14, baseCarY + carH * 0.55F, 36, 13,
                        0x55FFE08A, 0x00FFE08A, true);

                for (int c = 0; c < 5; c++) {
                    final int segIdx = c;
                    int cx = trainX + c * (carW + carGap);
                    float bob = motion ? Mth.sin(t * 4.5F + c * 0.75F) * 0.8F : 0.0F;
                    int cy = Math.round(baseCarY + bob);
                    int segStartLv = c * 10 + 1;
                    boolean lit = curLv >= segStartLv;
                    String branch = state.branchForSegment(c);
                    int branchCol = BattlePassSeasonConfig.branchColor(branch);

                    int tint = lit ? 0xFFFFFFFF : 0x66706A82;
                    CinemaUiBridge.drawSprite(g, CARRIAGE_SPRITES[c], cx, cy, carW, carH, tint);

                    // 车厢下方道岔色航线段
                    int segBarColor = lit ? branchCol : 0x44504A60;
                    g.fill(cx + 2, railY - 1, cx + carW - 2, railY + 2, segBarColor);

                    boolean hov = !hasAnyModal() && mx >= cx && mx < cx + carW && my >= cy && my < railY + 5;
                    if (hov) {
                        g.renderOutline(cx - 1, cy - 1, carW + 2, carH + 2, 0xCCFFE599);
                        hoverFooterHint = "点击跳转 " + cfg.getSegmentBranch(c).carriageName
                                + " · 当前道岔：" + BattlePassSeasonConfig.branchChineseName(branch);
                    }
                    if (!hasAnyModal()) {
                        hitBoxes.add(new HitBox(cx, cy, carW, railY + 5 - cy, () -> {
                            playClick();
                            activeTab = TAB_TRACK;
                            int maxS = Math.max(0, cfg.maxLevel + (cfg.overflow.enabled ? 1 : 0) - visibleTrackCols());
                            trackScrollCol = Math.max(0, Math.min(maxS, segIdx * 10));
                        }, ""));
                    }
                }
            }
        } finally {
            g.disableScissor();
        }

        // 左侧等级印章
        int curLv = cfg.levelForTotalXp(state.totalSeasonXp);
        boolean isMax = curLv >= cfg.maxLevel;
        int stepCur = cfg.xpIntoCurrentStep(state.totalSeasonXp);
        int stepMax = cfg.xpStepDenominator(state.totalSeasonXp);

        int badgePadY = compact ? 3 : 5;
        int badgeH = sh - badgePadY * 2;
        UiSurface.card(g, badgeX, sy + badgePadY, badgeW, badgeH, 0xEE181322, accent, UiSurface.RADIUS_ROW);
        String lvStr = isMax ? ("Lv." + curLv + " MAX") : ("Lv." + curLv + "/" + cfg.maxLevel);
        int barH = compact ? 4 : 6;
        int lvY = sy + badgePadY + (compact ? 3 : 5);
        int barY = sy + badgePadY + (badgeH - barH) / 2;
        int xpY = sy + badgePadY + badgeH - 10;
        g.drawCenteredString(font, font.plainSubstrByWidth(lvStr, badgeW - 6), badgeX + badgeW / 2, lvY, accent);
        UiSurface.progressRail(g, badgeX + 6, barY, badgeW - 12, barH, stepCur / (float) Math.max(1, stepMax), accent);
        g.drawCenteredString(font, font.plainSubstrByWidth(stepCur + "/" + stepMax, badgeW - 6),
                badgeX + badgeW / 2, xpY, SRETheme.MUTED);

        // 右侧操作簇：OP 赛季编辑 + 鎏金航迹状态 + 曜金券胶囊
        if (isOp) {
            drawActionBtn(g, opX, topBtnY, opW, topBtnH, sw >= 500 ? "赛季编辑" : "编辑",
                    0xFF7CAEE8, true, mx, my, () -> {
                        playClick();
                        BattlePassClientCache.openAdminEditor();
                    }, "打开零代码图标货架与全功能管理员编辑器");
        }
        if (state.premiumUnlocked) {
            UiSurface.card(g, premX, topBtnY, premW, topBtnH, 0xEE261C0E, 0xFFF4C95D, UiSurface.RADIUS_ROW);
            g.drawCenteredString(font, premLabel, premX + premW / 2, topBtnY + (topBtnH - 8) / 2, 0xFFF4C95D);
        } else {
            drawActionBtn(g, premX, topBtnY, premW, topBtnH, premLabel,
                    0xFFF4C95D, true, mx, my, () -> {
                        playClick();
                        confirmModalKey = "premium";
                    }, "花费 " + cfg.premiumPriceVouchers + " 曜金券开通鎏金航迹，立即可补领全部已达等级的鎏金奖励");
        }
        UiSurface.card(g, vx, vy, vW, vH, 0xEE1A140C, 0xFFF4C95D, UiSurface.RADIUS_ROW);
        PassRewardIconRenderer.drawIcon(g, font, PassReward.voucher(1), vx + 4, vy + Math.max(0, (vH - 14) / 2), 14, false);
        g.drawString(font, vTxt, vx + 22, vy + (vH - 8) / 2, 0xFFF4C95D, false);
    }

    private void renderTabBar(GuiGraphics g, BattlePassSeasonConfig cfg,
                              BattlePassPlayerState state, int accent, int mx, int my) {
        int y = tabBarY;
        int claimable = state.countClaimable(cfg);
        boolean pactReady = !state.hasActivePact()
                && (BattlePassClientCache.global().dailyPactLimit == 0
                || state.pactsUsedToday < BattlePassClientCache.global().dailyPactLimit);
        int gap = 5;
        int tabW = Math.min(148, (contentW - gap * 3) / 4);
        boolean tight = tabW < 116;
        String[] labels = tight ? new String[]{
                claimable > 0 ? ("星轨(" + claimable + ")") : "星轨车票",
                pactReady ? "案卷密约(可签)" : "案卷与密约",
                "兑换阁",
                "规则限额"
        } : new String[]{
                claimable > 0 ? ("星轨车票 (" + claimable + "可领)") : "星轨车票",
                pactReady ? "悬疑案卷与密约 (可签)" : "悬疑案卷与密约",
                "赛季兑换阁",
                "规则与限额"
        };
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            int tx = contentX + i * (tabW + gap);
            boolean active = activeTab == i;
            boolean hov = !hasAnyModal() && mx >= tx && mx < tx + tabW && my >= y && my < y + tabBarH;
            UiSurface.controlCard(g, tx, y, tabW, tabBarH, hov ? 0.9F : 0.0F, active, true,
                    active ? accent : SRETheme.BORDER, 1.0F);
            g.drawCenteredString(font, font.plainSubstrByWidth(labels[i], tabW - 8),
                    tx + tabW / 2, y + (tabBarH - 8) / 2,
                    active ? 0xFFFFF4CC : (hov ? SRETheme.IVORY : SRETheme.MUTED));
            if (!hasAnyModal()) {
                hitBoxes.add(new HitBox(tx, y, tabW, tabBarH, () -> {
                    playClick();
                    activeTab = idx;
                }, ""));
            }
        }
        UiSurface.brassRailDivider(g, contentX, y + tabBarH + 2, contentW, accent, 0.55F);
    }

    // =========================================================================
    // Tab 1 · 星轨车票（黄铜道岔抉择条 + 实体打孔火漆车票双轨）
    // =========================================================================

    private void renderTrackTab(GuiGraphics g, BattlePassSeasonConfig cfg,
                                BattlePassPlayerState state, int accent, int mx, int my) {
        int visibleCols = visibleTrackCols();
        boolean hasOverflow = cfg.overflow != null && cfg.overflow.enabled;
        int totalCols = cfg.maxLevel + (hasOverflow ? 1 : 0);
        int maxScroll = Math.max(0, totalCols - visibleCols);
        trackScrollCol = Math.max(0, Math.min(maxScroll, trackScrollCol));

        // 顶部：当前浏览车段的「黄铜道岔抉择条」
        int focusSeg = BattlePassSeasonConfig.segmentOfLevel(Math.min(cfg.maxLevel, trackScrollCol + 1));
        int branchH = contentH >= 165 ? 26 : (contentH >= 115 ? 21 : 18);
        int branchGap = contentH >= 115 ? 4 : 2;
        renderSegmentBranchBar(g, cfg, state, focusSeg, contentX, contentY, contentW, branchH, mx, my);

        int gridTop = contentY + branchH + branchGap;
        int gridH = contentH - branchH - branchGap;
        int leftLabelW = contentW >= 520 ? 48 : 38;
        int areaX = contentX + leftLabelW + 6;
        int areaW = contentW - leftLabelW - 6;
        int gap = contentW >= 520 ? 6 : 4;
        int colW = (areaW - gap * (visibleCols - 1)) / visibleCols;

        int headH = contentH >= 165 ? 18 : (contentH >= 115 ? 14 : 13);
        int headGap = contentH >= 115 ? 3 : 2;
        int rowGap = contentH >= 165 ? 6 : (contentH >= 115 ? 4 : 2);
        int headerY = gridTop;
        int freeY = gridTop + headH + headGap;
        int rowH = Math.max(24, (gridH - headH - headGap - rowGap) / 2);
        int premY = freeY + rowH + rowGap;

        // 左侧轨道铭牌
        UiSurface.card(g, contentX, freeY, leftLabelW, rowH, 0xCC14111E, SRETheme.BORDER, UiSurface.RADIUS_ROW);
        if (rowH >= 42) {
            g.drawCenteredString(font, "免费", contentX + leftLabelW / 2, freeY + rowH / 2 - 9, SRETheme.IVORY);
            g.drawCenteredString(font, "车票", contentX + leftLabelW / 2, freeY + rowH / 2 + 2, SRETheme.MUTED);
        } else {
            g.drawCenteredString(font, "免费", contentX + leftLabelW / 2, freeY + (rowH - 8) / 2, SRETheme.IVORY);
        }

        UiSurface.card(g, contentX, premY, leftLabelW, rowH, 0xCC21180E, 0xFFF4C95D, UiSurface.RADIUS_ROW);
        if (rowH >= 42) {
            g.drawCenteredString(font, "鎏金", contentX + leftLabelW / 2, premY + rowH / 2 - 9, 0xFFF4C95D);
            g.drawCenteredString(font, state.premiumUnlocked ? "已开" : "待锁",
                    contentX + leftLabelW / 2, premY + rowH / 2 + 2,
                    state.premiumUnlocked ? SRETheme.GREEN : 0xFFE3A84B);
        } else {
            g.drawCenteredString(font, "鎏金", contentX + leftLabelW / 2, premY + (rowH - 8) / 2, 0xFFF4C95D);
        }

        g.fill(areaX, headerY + headH / 2, areaX + areaW, headerY + headH / 2 + 2, 0x668A7340);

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
                boolean dossier = tier != null && tier.sealedDossier;
                int segCol = BattlePassSeasonConfig.branchColor(state.branchForSegment(BattlePassSeasonConfig.segmentOfLevel(lv)));

                int headBg = reached ? (dossier ? 0xEE3C181C : (milestone ? 0xEE3B2B0F : 0xDD251E14)) : 0xCC12101B;
                int headBorder = reached ? (dossier ? 0xFFE05A5A : segCol) : SRETheme.BORDER;
                UiSurface.card(g, cx, headerY, colW, headH, headBg, headBorder, UiSurface.RADIUS_ROW);
                String lvTitle = dossier ? ("案卷 Lv." + lv) : ("Lv." + lv);
                g.drawCenteredString(font, font.plainSubstrByWidth(lvTitle, colW - 6), cx + colW / 2, headerY + (headH - 8) / 2,
                        reached ? (dossier ? 0xFFFFD4D4 : 0xFFFFF4CC) : SRETheme.MUTED);

                List<PassReward> freeRewards = tier == null ? List.of() : tier.free;
                boolean freeClaimed = state.claimedFreeLevels.contains(lv);
                boolean freeCanClaim = reached && !freeClaimed && !freeRewards.isEmpty();
                renderTicketCardSlot(g, cx, freeY, colW, rowH, freeRewards,
                        reached, freeClaimed, freeCanClaim, false, dossier, mx, my, () -> {
                            if (dossier) {
                                playClick();
                                openDossierModal(lv, false);
                            } else {
                                triggerPunchFx(cx + colW * 0.5F, freeY + rowH * 0.5F, 0xF4C95D);
                                BattlePassClientCache.claimFree(lv);
                                LobbyLiveSyncBus.notifyAction("battle_pass", "已检票领取 Lv." + lv + " 免费车票", accent);
                            }
                        });

                List<PassReward> premRewards = tier == null ? List.of() : tier.premium;
                boolean premClaimed = state.claimedPremiumLevels.contains(lv);
                boolean premLocked = !state.premiumUnlocked;
                boolean premCanClaim = reached && !premLocked && !premClaimed && !premRewards.isEmpty();
                renderTicketCardSlot(g, cx, premY, colW, rowH, premRewards,
                        reached, premClaimed, premCanClaim, premLocked, dossier, mx, my, () -> {
                            if (premLocked) {
                                playClick();
                                confirmModalKey = "premium";
                            } else if (dossier) {
                                playClick();
                                openDossierModal(lv, true);
                            } else {
                                triggerPunchFx(cx + colW * 0.5F, premY + rowH * 0.5F, 0xFFD86B);
                                BattlePassClientCache.claimPremium(lv);
                                LobbyLiveSyncBus.notifyAction("battle_pass", "已检票领取 Lv." + lv + " 鎏金车票", 0xFFF4C95D);
                            }
                        });
            } else {
                renderOverflowColumn(g, cfg, state, ovEarned, cx, headerY, headH, freeY, colW, rowH * 2 + rowGap, mx, my);
            }
        }
    }

    private void renderSegmentBranchBar(GuiGraphics g, BattlePassSeasonConfig cfg,
                                        BattlePassPlayerState state, int segIdx,
                                        int x, int y, int w, int h, int mx, int my) {
        BattlePassSeasonConfig.SegmentBranchConfig segCfg = cfg.getSegmentBranch(segIdx);
        String chosen = state.branchForSegment(segIdx);
        boolean claimed = state.claimedSegmentBranches.contains(segIdx);
        boolean canClaim = state.canClaimSegmentBranch(cfg, segIdx);
        int unlockLv = Math.min(cfg.maxLevel, segIdx * 10 + 5);

        UiSurface.card(g, x, y, w, h, 0xDD15121F,
                chosen.isEmpty() ? SRETheme.GOLD : BattlePassSeasonConfig.branchColor(chosen), UiSurface.RADIUS_ROW);

        int btnH = Math.max(15, h - 6);
        int btnY = y + (h - btnH) / 2;

        // 1. 先算最右侧领取按钮
        String claimLabel = claimed ? "支线已领"
                : (canClaim ? "领支线礼" : (chosen.isEmpty() ? "先扳道岔" : ("Lv." + unlockLv + "可领")));
        int claimW = Math.min(82, Math.max(54, font.width(claimLabel) + 12));
        int claimX = x + w - claimW - 5;
        drawActionBtn(g, claimX, btnY, claimW, btnH, claimLabel,
                canClaim ? BattlePassSeasonConfig.branchColor(chosen) : SRETheme.BORDER, canClaim, mx, my, () -> {
                    triggerPunchFx(claimX + claimW * 0.5F, y + h * 0.5F, BattlePassSeasonConfig.branchColor(chosen) & 0xFFFFFF);
                    BattlePassClientCache.claimBranch(segIdx);
                }, "达到 Lv." + unlockLv + " 可领取所选道岔的专属车段补给");

        // 2. 左侧车段名严格限宽
        int maxTitleW = w >= 540 ? Math.min(130, w / 4) : Math.min(88, w / 5);
        String title = segCfg.carriageName;
        int range = title.indexOf(" (Lv.");
        if (range > 0 && font.width(title) > maxTitleW) title = title.substring(0, range);
        String shownTitle = font.plainSubstrByWidth(title, maxTitleW);
        g.drawString(font, shownTitle, x + 7, y + (h - 8) / 2, 0xFFFFF4CC, false);
        int bx = x + 7 + Math.min(maxTitleW, font.width(shownTitle)) + 8;

        // 3. 三线道岔按钮严格限定在 [bx, claimX - 6] 内
        int availBtnsW = Math.max(90, (claimX - 6) - bx);
        int btnGap = 4;
        boolean compactBtns = availBtnsW < 210;
        String[] labels = new String[BattlePassSeasonConfig.ALL_BRANCHES.size()];
        int[] widths = new int[labels.length];
        int totalDesired = btnGap * (labels.length - 1);
        for (int i = 0; i < labels.length; i++) {
            String br = BattlePassSeasonConfig.ALL_BRANCHES.get(i);
            boolean isSel = br.equals(chosen);
            String base = BattlePassSeasonConfig.branchChineseName(br);
            labels[i] = compactBtns
                    ? ((isSel ? "·" : "") + (base.length() > 2 ? base.substring(0, 2) : base))
                    : ((isSel ? "[选]" : "") + base);
            widths[i] = Math.max(compactBtns ? 38 : 58, font.width(labels[i]) + 10);
            totalDesired += widths[i];
        }
        if (totalDesired > availBtnsW) {
            int evenW = Math.max(30, (availBtnsW - btnGap * (labels.length - 1)) / labels.length);
            for (int i = 0; i < widths.length; i++) widths[i] = evenW;
        }
        for (int i = 0; i < BattlePassSeasonConfig.ALL_BRANCHES.size(); i++) {
            String br = BattlePassSeasonConfig.ALL_BRANCHES.get(i);
            boolean isSel = br.equals(chosen);
            int brCol = BattlePassSeasonConfig.branchColor(br);
            int bw = widths[i];
            if (bx + bw > claimX - 4) break;
            drawActionBtn(g, bx, btnY, bw, btnH, labels[i], isSel ? brCol : SRETheme.BORDER, !claimed, mx, my, () -> {
                playClick();
                BattlePassClientCache.selectBranch(segIdx, br);
            }, BattlePassSeasonConfig.branchChineseName(br) + "：" + BattlePassSeasonConfig.branchDesc(br));
            bx += bw + btnGap;
        }

        // 4. 仅在剩余安全空隙内绘制支线奖励预览图标
        List<PassReward> brRewards = segCfg.rewardsForBranch(chosen);
        int iconSize = Math.min(18, btnH);
        int iconX = claimX - iconSize - 5;
        int iconY = y + (h - iconSize) / 2;
        for (int i = brRewards.size() - 1; i >= 0 && iconX >= bx + 4; i--) {
            PassRewardIconRenderer.drawIcon(g, font, brRewards.get(i), iconX, iconY, iconSize, false);
            iconX -= iconSize + 3;
        }
    }

    private void renderTicketCardSlot(GuiGraphics g, int x, int y, int w, int h,
                                      List<PassReward> rewards, boolean reached,
                                      boolean claimed, boolean canClaim, boolean lockedPremium,
                                      boolean isDossier, int mx, int my, Runnable onClick) {
        boolean hov = !hasAnyModal() && mx >= x && mx < x + w && my >= y && my < y + h;
        CinemaSculptAssets.Art ticketArt = claimed
                ? CinemaSculptAssets.Art.TICKET_CARD_PUNCHED
                : CinemaSculptAssets.Art.TICKET_CARD;
        int ticketTint = claimed ? 0xAA88B89A
                : (canClaim ? (hov ? 0xFFFFFFFF : 0xFFEFE3C2)
                : (lockedPremium ? 0x88998878 : 0xBB968CA8));

        if (!CinemaSculptAssets.draw(g, ticketArt, x, y, w, h, ticketTint)) {
            UiSurface.card(g, x, y, w, h, 0xCC161321, canClaim ? 0xFFF4C95D : SRETheme.BORDER, UiSurface.RADIUS_ROW);
        }
        if (hov && (canClaim || lockedPremium)) {
            g.renderOutline(x, y, w, h, isDossier ? 0xFFE05A5A : 0xFFFFE599);
        }

        if (rewards.isEmpty()) {
            g.drawCenteredString(font, "-", x + w / 2, y + (h - 8) / 2, SRETheme.MUTED);
            return;
        }

        // 主奖励中文友好名
        String leadName = PassRewardIconRenderer.friendlyName(rewards.get(0), null);
        if (rewards.size() > 1) leadName = leadName + " 等" + rewards.size() + "项";

        // 底部状态标签
        String statusText;
        int statusBg, statusFg;
        if (claimed) {
            statusText = "已检票";
            statusBg = 0xCC245E42;
            statusFg = 0xFFD9FFE8;
        } else if (lockedPremium) {
            statusText = reached ? "解锁可领" : "鎏金专属";
            statusBg = 0xCC3B2B14;
            statusFg = 0xFFF4D488;
        } else if (canClaim) {
            statusText = isDossier ? "破蜡三选一" : "检票领取";
            statusBg = isDossier ? 0xDD9E2634 : 0xDDC99228;
            statusFg = 0xFFFFFFFF;
        } else {
            statusText = isDossier ? "密室案卷" : "未抵达";
            statusBg = 0x99242030;
            statusFg = 0xFFD8D0E0;
        }

        int pillH = h >= 68 ? 13 : 11;
        int pillPadBot = h >= 68 ? 4 : 2;
        int pillY0 = y + h - pillPadBot - pillH;
        int pillY1 = y + h - pillPadBot;
        g.fill(x + 6, pillY0, x + w - 6, pillY1, statusBg);
        g.drawCenteredString(font, font.plainSubstrByWidth(statusText, w - 14),
                x + w / 2, pillY0 + (pillH - 8) / 2, statusFg);

        if (h >= 54) {
            // 常规纵排：顶部居中物品图标 → 中部名称 → 底部状态条
            int nameY = pillY0 - 11;
            int iconAvailH = Math.max(16, nameY - (y + 3));
            int showCount = (w >= 96) ? Math.min(2, rewards.size()) : 1;
            int iconSize = Math.min(iconAvailH - 2, showCount == 1 ? (h >= 72 ? 24 : 20) : 18);
            int iconGap = 5;
            int totalIconW = showCount * iconSize + (showCount - 1) * iconGap;
            int ix = x + (w - totalIconW) / 2;
            int iy = y + 3 + Math.max(0, (iconAvailH - iconSize) / 2);
            for (int i = 0; i < showCount; i++) {
                PassRewardIconRenderer.drawIcon(g, font, rewards.get(i), ix + i * (iconSize + iconGap), iy, iconSize, true);
            }
            g.drawCenteredString(font, font.plainSubstrByWidth(leadName, w - 12),
                    x + w / 2, nameY, claimed ? 0xFF9AB8A6 : SRETheme.IVORY);
        } else {
            // 紧凑行把图标和名称并排放在状态条上方。
            int topH = pillY0 - y - 1;
            int iconSize = Math.min(16, topH - 2);
            int ix = x + 5;
            int iy = y + Math.max(1, (topH - iconSize) / 2);
            PassRewardIconRenderer.drawIcon(g, font, rewards.get(0), ix, iy, iconSize, false);
            int tx = ix + iconSize + 3;
            int tw = Math.max(20, x + w - tx - (canClaim || isDossier ? 14 : 5));
            g.drawString(font, font.plainSubstrByWidth(leadName, tw), tx, y + (topH - 8) / 2,
                    claimed ? 0xFF9AB8A6 : SRETheme.IVORY, false);
        }

        // 右上角脉动滴蜡火漆印（可领态 / 密室案卷站）
        if (!claimed && (canClaim || isDossier)) {
            float pulse = CinemaUiBridge.motionEnabled()
                    ? (0.85F + 0.15F * Mth.sin(CinemaUiBridge.continuousSeconds() * 5.0F + x)) : 1.0F;
            CinemaSculptAssets.Art seal = isDossier
                    ? CinemaSculptAssets.Art.WAX_SEAL_CRIMSON
                    : CinemaSculptAssets.Art.WAX_SEAL_GOLD;
            int baseSeal = h >= 68 ? 16 : (h >= 54 ? 13 : 10);
            int sealSize = Math.round(baseSeal * pulse);
            CinemaSculptAssets.draw(g, seal, x + w - sealSize - 2, y + 2, sealSize, sealSize,
                    canClaim ? 0xFFFFFFFF : 0x88CCCCCC);
        }

        StringBuilder desc = new StringBuilder();
        for (PassReward r : rewards) {
            if (!desc.isEmpty()) desc.append("  |  ");
            desc.append(PassRewardIconRenderer.friendlyName(r, null));
        }
        if (isDossier) desc.append("  [密室案卷：三选一额外惊喜加码]");
        if (hov) hoverFooterHint = desc.toString();
        if (!hasAnyModal() && (canClaim || lockedPremium)) {
            hitBoxes.add(new HitBox(x, y, w, h, onClick, desc.toString()));
        }
    }

    private void renderOverflowColumn(GuiGraphics g, BattlePassSeasonConfig cfg, BattlePassPlayerState state,
                                      int ovEarned, int cx, int headerY, int headH, int freeY, int colW, int fullH, int mx, int my) {
        UiSurface.card(g, cx, headerY, colW, headH, 0xEE33230E, 0xFFF4C95D, UiSurface.RADIUS_ROW);
        g.drawCenteredString(font, font.plainSubstrByWidth("满级循环", colW - 6), cx + colW / 2, headerY + (headH - 8) / 2, 0xFFF4C95D);

        int nextRound = state.overflowClaimedCount + 1;
        boolean canClaimOv = ovEarned > state.overflowClaimedCount;
        boolean hov = !hasAnyModal() && mx >= cx && mx < cx + colW && my >= freeY && my < freeY + fullH;
        UiSurface.card(g, cx, freeY, colW, fullH,
                canClaimOv ? 0xDD2B2010 : 0xCC15121F,
                canClaimOv ? (hov ? 0xFFFFE599 : 0xFFF4C95D) : SRETheme.BORDER,
                UiSurface.RADIUS_ROW);

        int btnY0 = freeY + fullH - 18;
        int btnY1 = freeY + fullH - 4;
        boolean showFifthHint = fullH >= 118;
        int contentBot = showFifthHint ? (btnY0 - 14) : (btnY0 - 4);

        int py = freeY + 6;
        g.drawCenteredString(font, font.plainSubstrByWidth("循环补给包", colW - 8), cx + colW / 2, py, 0xFFF4C95D);
        py += 12;
        g.drawCenteredString(font, font.plainSubstrByWidth("已领 " + state.overflowClaimedCount + "/" + ovEarned, colW - 8),
                cx + colW / 2, py, SRETheme.IVORY);
        py += 11;
        if (py + 10 <= contentBot) {
            g.drawCenteredString(font, font.plainSubstrByWidth("每 +" + cfg.overflow.xpStep + " XP", colW - 8),
                    cx + colW / 2, py, SRETheme.MUTED);
            py += 12;
        }

        List<PassReward> preview = cfg.rewardsForOverflowRound(nextRound);
        int itemStep = fullH >= 150 ? 21 : 17;
        for (int i = 0; i < Math.min(3, preview.size()) && py + 16 <= contentBot; i++) {
            PassReward r = preview.get(i);
            PassRewardIconRenderer.drawIcon(g, font, r, cx + 6, py, 16, false);
            g.drawString(font, font.plainSubstrByWidth(PassRewardIconRenderer.friendlyName(r, null), colW - 28),
                    cx + 25, py + 4, r.accentColor(), false);
            py += itemStep;
        }
        if (showFifthHint) {
            g.drawCenteredString(font, font.plainSubstrByWidth("逢5轮额外追赠", colW - 8),
                    cx + colW / 2, btnY0 - 12, 0xFF6CD6A4);
        }
        String btnText = canClaimOv ? ("检票第" + nextRound + "轮") : "满级后开启";
        g.fill(cx + 5, btnY0, cx + colW - 5, btnY1, canClaimOv ? 0xFFD4A438 : 0x55302B3D);
        g.drawCenteredString(font, font.plainSubstrByWidth(btnText, colW - 12),
                cx + colW / 2, btnY0 + 3, canClaimOv ? 0xFF140F18 : SRETheme.MUTED);

        if (hov) {
            hoverFooterHint = "满级后每 +" + cfg.overflow.xpStep + " XP 解锁循环补给，逢 5 轮额外追赠";
        }
        if (!hasAnyModal() && canClaimOv) {
            hitBoxes.add(new HitBox(cx, freeY, colW, fullH, () -> {
                triggerPunchFx(cx + colW * 0.5F, freeY + fullH * 0.5F, 0xF4C95D);
                BattlePassClientCache.claimOverflow();
            }, "领取第 " + nextRound + " 轮满级循环补给包"));
        }
    }

    // =========================================================================
    // Tab 2 · 悬疑案卷与红线签契板（左：任务案卷 / 右：午夜火漆密约）
    // =========================================================================

    private void renderQuestsAndPactTab(GuiGraphics g, BattlePassSeasonConfig cfg,
                                        BattlePassGlobalConfig global, BattlePassPlayerState state,
                                        int accent, int mx, int my) {
        int leftW = (int) (contentW * 0.59F);
        int rightX = contentX + leftW + 8;
        int rightW = contentW - leftW - 8;
        boolean compact = contentH < 165;

        // 左侧线索案卷板
        UiSurface.card(g, contentX, contentY, leftW, contentH, 0xCC12101A, 0x886E5835, UiSurface.RADIUS_ROW);
        CinemaSculptAssets.draw(g, CinemaSculptAssets.Art.BRASS_PAPERCLIP, contentX + 6, contentY - 4, 14, 24, 0xFFE8C678);

        int subY = contentY + 5;
        int subH = compact ? 16 : 18;
        String[] subs = {
                "每日(" + countDone(state.dailyQuests) + "/" + state.dailyQuests.size() + ")",
                "每周(" + countDone(state.weeklyQuests) + "/" + state.weeklyQuests.size() + ")",
                "赛季(" + countDone(state.seasonQuests) + "/" + state.seasonQuests.size() + ")"
        };
        int subStartX = contentX + 22;
        int subGap = 4;
        int sw = Math.max(36, (leftW - 28 - subGap * 2) / 3);
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            drawActionBtn(g, subStartX + i * (sw + subGap), subY, sw, subH, subs[i],
                    questSubTab == i ? accent : SRETheme.BORDER, true, mx, my, () -> {
                        playClick();
                        questSubTab = idx;
                        questScrollRow = 0;
                    }, "");
        }

        int listY = subY + subH + 4;
        if (questSubTab == 1 && cfg.weeklyMilestone != null) {
            int mh = compact ? 25 : 30;
            int doneW = state.countCompletedWeeklyQuests();
            int reqW = cfg.weeklyMilestone.requiredWeeklyCount;
            boolean ready = state.canClaimWeeklyMilestone(cfg);
            boolean claimed = state.weeklyMilestoneClaimed;
            UiSurface.card(g, contentX + 8, listY, leftW - 16, mh, 0xDD221910,
                    ready ? 0xFFF4C95D : accent, UiSurface.RADIUS_ROW);
            String wmBtnLabel = claimed ? "已领" : (ready ? "领活跃礼" : "待达成");
            int wmBtnW = Math.min(72, Math.max(48, font.width(wmBtnLabel) + 12));
            int wmBtnH = Math.min(18, mh - 6);
            int wmBtnX = contentX + leftW - 12 - wmBtnW;
            int wmBtnY = listY + (mh - wmBtnH) / 2;
            int wmTextMaxW = Math.max(40, wmBtnX - (contentX + 14) - 6);
            String wmTitle = "周常活跃礼 (" + doneW + "/" + reqW + ")";
            String bonus = " +" + cfg.weeklyMilestone.bonusXp + "XP";
            for (PassReward reward : cfg.weeklyMilestone.rewards) {
                if (PassReward.TYPE_VOUCHER.equals(reward.type)) bonus += " +" + reward.amount + "券";
            }
            if (font.width(wmTitle + bonus) <= wmTextMaxW) wmTitle += bonus;
            g.drawString(font, font.plainSubstrByWidth(wmTitle, wmTextMaxW),
                    contentX + 14, listY + (compact ? 3 : 4), 0xFFF4C95D, false);
            UiSurface.progressRail(g, contentX + 14, listY + mh - 9, wmTextMaxW, 5,
                    doneW / (float) Math.max(1, reqW), 0xFFF4C95D);
            drawActionBtn(g, wmBtnX, wmBtnY, wmBtnW, wmBtnH, wmBtnLabel,
                    ready ? 0xFFF4C95D : SRETheme.BORDER, ready, mx, my, () -> {
                        triggerPunchFx(wmBtnX + wmBtnW * 0.5F, wmBtnY + wmBtnH * 0.5F, 0xF4C95D);
                        BattlePassClientCache.claimWeeklyMilestone();
                    }, "完成每周活跃里程碑领取曜金券与额外经验");
            listY += mh + 4;
        }

        List<BattlePassPlayerState.QuestProgress> list = questSubTab == 0 ? state.dailyQuests
                : (questSubTab == 1 ? state.weeklyQuests : state.seasonQuests);
        int footReserve = 14;
        int listBottom = contentY + contentH - footReserve;
        int availH = Math.max(22, listBottom - listY);
        int rowH = availH >= 80 ? 35 : (availH >= 52 ? 26 : Math.max(20, availH - 2));
        int rowGap = availH >= 80 ? 4 : 3;
        int stride = rowH + rowGap;
        int perPage = Math.max(1, (availH + rowGap) / stride);
        questScrollRow = Math.max(0, Math.min(Math.max(0, list.size() - perPage), questScrollRow));

        int visibleCount = Math.min(perPage, Math.max(0, list.size() - questScrollRow));
        // 暗红线索丝线串联任务卡片
        if (visibleCount >= 2) {
            BufferBuilder line = CinemaUiBridge.beginQuads(g);
            Matrix4f m = g.pose().last().pose();
            int lineX = contentX + 14;
            int lineStartY = listY + rowH / 2;
            int lineEndY = Math.min(listBottom - 4, listY + (visibleCount - 1) * stride + rowH / 2);
            if (lineEndY > lineStartY) {
                CinemaUiBridge.putStrokeSegment(line, m, lineX, lineStartY, lineX, lineEndY, 1.4F, 0x88B8323A);
            }
            CinemaUiBridge.finishBatch(line, false);
        }

        for (int i = 0; i < perPage; i++) {
            int idx = questScrollRow + i;
            if (idx >= list.size()) break;
            BattlePassPlayerState.QuestProgress q = list.get(idx);
            int ry = listY + i * stride;
            if (ry + rowH > listBottom + 1) break;
            UiSurface.card(g, contentX + 20, ry, leftW - 28, rowH, SRETheme.CARD_BG,
                    q.completed ? 0x9948B87E : SRETheme.CARD_BORDER, UiSurface.RADIUS_ROW);
            CinemaUiBridge.drawDiamond(g, contentX + 14, ry + rowH / 2, 3, q.completed ? 0xFF6CD6A4 : 0xFFD03842);

            int barW = Math.min(92, Math.max(44, (leftW - 28) / 4));
            int barX = contentX + leftW - barW - 14;
            String frac = font.plainSubstrByWidth(q.completed ? "结案" : (q.progress + "/" + q.target), leftW / 3);
            int fracW = font.width(frac);
            int midY = ry + (rowH - 8) / 2;
            g.drawString(font, frac, barX - fracW - 5, midY, q.completed ? SRETheme.GREEN : SRETheme.IVORY, false);
            UiSurface.progressRail(g, barX, ry + (rowH - 5) / 2, barW, 5, q.progress / (float) Math.max(1, q.target),
                    q.completed ? SRETheme.GREEN : accent);

            int textW = barX - fracW - 8 - (contentX + 26);
            String rw = "+" + q.rewardXp + "XP"
                    + (q.rewardVouchers > 0 ? (" +" + q.rewardVouchers + "券") : "")
                    + (q.rewardCoins > 0 ? (" +" + q.rewardCoins + "金") : "");
            if (rowH >= 32) {
                g.drawString(font, font.plainSubstrByWidth(q.title, textW), contentX + 26, ry + 3,
                        q.completed ? SRETheme.GREEN : 0xFFFFF4CC, false);
                g.drawString(font, font.plainSubstrByWidth(q.description, textW), contentX + 26, ry + 14, SRETheme.MUTED, false);
                g.drawString(font, font.plainSubstrByWidth(rw, textW), contentX + 26, ry + 24, 0xFFF4C95D, false);
            } else {
                g.drawString(font, font.plainSubstrByWidth(q.title, textW), contentX + 26, ry + 3,
                        q.completed ? SRETheme.GREEN : 0xFFFFF4CC, false);
                g.drawString(font, font.plainSubstrByWidth(rw, textW), contentX + 26, ry + rowH - 11, 0xFFF4C95D, false);
            }
        }
        String cd = questSubTab == 0 ? ("每日刷新: " + untilMidnightText())
                : (questSubTab == 1 ? ("周期: " + state.weeklyKey) : "全赛季常驻累计");
        if (list.size() > perPage) {
            cd = cd + "  (滚轮 " + (questScrollRow + 1) + "-" + Math.min(list.size(), questScrollRow + perPage) + "/" + list.size() + ")";
        }
        g.drawString(font, font.plainSubstrByWidth(cd, leftW - 20), contentX + 10, contentY + contentH - 11, SRETheme.MUTED, false);

        // 右侧：午夜火漆密约签契台
        renderMidnightPactBoard(g, global, state, rightX, contentY, rightW, contentH, mx, my);
    }

    private void renderMidnightPactBoard(GuiGraphics g, BattlePassGlobalConfig global,
                                         BattlePassPlayerState state, int x, int y, int w, int h, int mx, int my) {
        boolean hasPact = state.hasActivePact();
        int border = hasPact ? (state.activePactRisky ? 0xFFE05A5A : 0xFFF4C95D) : 0xAA8E7334;
        UiSurface.card(g, x, y, w, h, 0xDD1A141E, border, UiSurface.RADIUS_ROW);

        String limTxt = global.dailyPactLimit > 0
                ? ("今日 " + state.pactsUsedToday + "/" + global.dailyPactLimit)
                : ("已签 " + state.pactsUsedToday);
        int limW = font.width(limTxt);
        g.drawString(font, font.plainSubstrByWidth("午夜火漆密约", Math.max(40, w - limW - 24)),
                x + 8, y + 6, 0xFFF4C95D, false);
        g.drawString(font, limTxt, x + w - limW - 8, y + 6, SRETheme.MUTED, false);
        UiSurface.brassRailDivider(g, x + 7, y + 17, w - 14, border, 0.55F);

        boolean showSummary = !state.lastPactSummary.isEmpty() && h >= 116;
        int bottomReserve = showSummary ? 14 : 3;
        int innerTop = y + (h >= 116 ? 21 : 18);
        int innerBot = y + h - bottomReserve;

        if (hasPact) {
            CinemaSculptAssets.Art seal = state.activePactRisky
                    ? CinemaSculptAssets.Art.WAX_SEAL_CRIMSON
                    : CinemaSculptAssets.Art.WAX_SEAL_GOLD;
            int availH = Math.max(40, innerBot - innerTop);
            int sealSize = availH >= 150 ? 46 : (availH >= 110 ? 32 : 22);
            int cy = innerTop + 3;
            CinemaSculptAssets.draw(g, seal, x + (w - sealSize) / 2, cy, sealSize, sealSize, 0xFFFFFFFF);
            cy += sealSize + 5;
            g.drawCenteredString(font, font.plainSubstrByWidth("密约已落印 · 待下局核验", w - 14), x + w / 2, cy,
                    state.activePactRisky ? 0xFFFF8C8C : 0xFFF4C95D);
            cy += 13;
            g.drawCenteredString(font, BattlePassSeasonConfig.pactChineseName(state.activePactObjective),
                    x + w / 2, cy, 0xFFFFF4CC);
            cy += 13;
            String rewardInfo = state.activePactRisky
                    ? ("猩红：XP x" + global.riskyPactXpMult + " +" + global.riskyPactVoucherBonus + "券 +" + global.riskyPactDrawBonus + "抽")
                    : ("金蜡：XP x" + global.safePactXpMult + " +" + global.safePactVoucherBonus + "券 (无损)");
            int rewardY = Math.min(innerBot - 11, cy + 22);
            String desc = BattlePassSeasonConfig.pactDesc(state.activePactObjective);
            for (var seq : font.split(Component.literal(desc), Math.max(60, w - 18))) {
                if (cy + 10 > rewardY - 3) break;
                g.drawCenteredString(font, seq, x + w / 2, cy, SRETheme.MUTED);
                cy += 10;
            }
            if (cy + 9 <= innerBot) {
                g.drawCenteredString(font, font.plainSubstrByWidth(rewardInfo, w - 12), x + w / 2,
                        Math.min(innerBot - 10, cy + 4), 0xFF7AF0AD);
            }
        } else {
            // 先预留档位和签契按钮，剩余高度决定密约列表排几行。
            int signBtnH = h >= 175 ? 20 : (h >= 116 ? 17 : 15);
            int tierBtnH = h >= 175 ? 18 : (h >= 116 ? 16 : 14);
            int btnGapY = h >= 116 ? 3 : 2;
            int signY = innerBot - signBtnH;
            int tierY = signY - btnGapY - tierBtnH;
            int listAvailH = Math.max(24, (tierY - 3) - innerTop);

            List<String> pacts = BattlePassSeasonConfig.ALL_PACTS;
            if (listAvailH >= pacts.size() * 23 + (pacts.size() - 1) * 3) {
                // 宽裕高度：单列 4 项
                int gap = 3;
                int bh = Math.min(28, (listAvailH - gap * (pacts.size() - 1)) / pacts.size());
                int py = innerTop;
                for (int i = 0; i < pacts.size(); i++) {
                    final int idx = i;
                    String pid = pacts.get(i);
                    boolean sel = selectedPactIdx == i;
                    boolean hov = !hasAnyModal() && mx >= x + 7 && mx < x + w - 7 && my >= py && my < py + bh;
                    UiSurface.controlCard(g, x + 7, py, w - 14, bh, hov ? 0.9F : 0.0F, sel, true,
                            sel ? 0xFFF4C95D : SRETheme.BORDER, 1.0F);
                    g.drawString(font, font.plainSubstrByWidth(BattlePassSeasonConfig.pactChineseName(pid), w - 24),
                            x + 12, py + 3, sel ? 0xFFFFF4CC : SRETheme.IVORY, false);
                    if (bh >= 22) {
                        g.drawString(font, font.plainSubstrByWidth(BattlePassSeasonConfig.pactDesc(pid), w - 24),
                                x + 12, py + bh - 10, SRETheme.MUTED, false);
                    }
                    if (hov) {
                        hoverFooterHint = BattlePassSeasonConfig.pactChineseName(pid) + "：" + BattlePassSeasonConfig.pactDesc(pid);
                    }
                    if (!hasAnyModal()) {
                        hitBoxes.add(new HitBox(x + 7, py, w - 14, bh, () -> {
                            playClick();
                            selectedPactIdx = idx;
                        }, ""));
                    }
                    py += bh + gap;
                }
            } else {
                int gapX = 4;
                int gapY = h >= 116 ? 3 : 2;
                int cellW = Math.max(40, (w - 14 - gapX) / 2);
                int cellH = Math.max(12, (listAvailH - gapY) / 2);
                for (int i = 0; i < pacts.size(); i++) {
                    final int idx = i;
                    String pid = pacts.get(i);
                    int col = i % 2;
                    int row = i / 2;
                    int cx = x + 7 + col * (cellW + gapX);
                    int cy = innerTop + row * (cellH + gapY);
                    boolean sel = selectedPactIdx == i;
                    boolean hov = !hasAnyModal() && mx >= cx && mx < cx + cellW && my >= cy && my < cy + cellH;
                    UiSurface.controlCard(g, cx, cy, cellW, cellH, hov ? 0.9F : 0.0F, sel, true,
                            sel ? 0xFFF4C95D : SRETheme.BORDER, 1.0F);
                    if (cellH >= 24) {
                        g.drawString(font, font.plainSubstrByWidth(BattlePassSeasonConfig.pactChineseName(pid), cellW - 8),
                                cx + 4, cy + 3, sel ? 0xFFFFF4CC : SRETheme.IVORY, false);
                        g.drawString(font, font.plainSubstrByWidth(BattlePassSeasonConfig.pactDesc(pid), cellW - 8),
                                cx + 4, cy + cellH - 10, SRETheme.MUTED, false);
                    } else {
                        g.drawCenteredString(font, font.plainSubstrByWidth(BattlePassSeasonConfig.pactChineseName(pid), cellW - 6),
                                cx + cellW / 2, cy + (cellH - 8) / 2, sel ? 0xFFFFF4CC : SRETheme.IVORY);
                    }
                    if (hov) {
                        hoverFooterHint = BattlePassSeasonConfig.pactChineseName(pid) + "：" + BattlePassSeasonConfig.pactDesc(pid);
                    }
                    if (!hasAnyModal()) {
                        hitBoxes.add(new HitBox(cx, cy, cellW, cellH, () -> {
                            playClick();
                            selectedPactIdx = idx;
                        }, ""));
                    }
                }
            }

            // 火漆档位切换：金蜡稳健 vs 猩红豪赌
            int halfW = (w - 18) / 2;
            String safeLabel = halfW >= 96
                    ? ("金蜡 " + global.safePactXpMult + "x +" + global.safePactVoucherBonus + "券")
                    : ("金蜡 " + global.safePactXpMult + "x");
            String riskyLabel = halfW >= 96
                    ? ("猩红 " + global.riskyPactXpMult + "x +" + global.riskyPactVoucherBonus + "券")
                    : ("猩红 " + global.riskyPactXpMult + "x");
            drawActionBtn(g, x + 7, tierY, halfW, tierBtnH, safeLabel,
                    !selectedPactRisky ? 0xFFF4C95D : SRETheme.BORDER, true, mx, my, () -> {
                        playClick();
                        selectedPactRisky = false;
                    }, "稳健密约：XP x" + global.safePactXpMult + " +" + global.safePactVoucherBonus + "券，失败无损");
            drawActionBtn(g, x + 11 + halfW, tierY, halfW, tierBtnH, riskyLabel,
                    selectedPactRisky ? 0xFFE05A5A : SRETheme.BORDER, true, mx, my, () -> {
                        playClick();
                        selectedPactRisky = true;
                    }, "豪赌密约：XP x" + global.riskyPactXpMult + " +" + global.riskyPactVoucherBonus + "券 +" + global.riskyPactDrawBonus + "抽");

            boolean canSign = global.dailyPactLimit == 0 || state.pactsUsedToday < global.dailyPactLimit;
            drawActionBtn(g, x + 7, signY, w - 14, signBtnH,
                    canSign ? (selectedPactRisky ? "落下猩红火漆 · 签契" : "落下金蜡火漆 · 签契") : "今日密约次数已用完",
                    canSign ? (selectedPactRisky ? 0xFFE05A5A : 0xFFF4C95D) : SRETheme.BORDER, canSign, mx, my, () -> {
                        String pid = BattlePassSeasonConfig.ALL_PACTS.get(selectedPactIdx % BattlePassSeasonConfig.ALL_PACTS.size());
                        triggerPunchFx(x + w * 0.5F, signY + signBtnH * 0.5F, selectedPactRisky ? 0xE05A5A : 0xF4C95D);
                        BattlePassClientCache.signPact(pid, selectedPactRisky);
                    }, "签契后不影响局内数值平衡，下一场有效对局结算自动核验");
        }

        if (showSummary) {
            g.drawString(font, font.plainSubstrByWidth("上局: " + state.lastPactSummary, w - 14),
                    x + 7, y + h - 11, SRETheme.MUTED, false);
        }
    }

    // =========================================================================
    // Tab 3 · 赛季兑换阁（展示真实礼包物品图标）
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
        int gap = 6;
        int cardW = (contentW - gap * (cols - 1)) / cols;
        int rowsVisible = contentH >= 176 ? 2 : 1;
        int cardH = rowsVisible == 2 ? Math.min(104, (contentH - gap) / 2) : Math.min(104, contentH);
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

                // 左侧物品图标簇（按卡宽自适应图标数量）
                int maxIcons = cardW >= 180 ? 3 : (cardW >= 145 ? 2 : 1);
                int iconCount = Math.min(maxIcons, offer.rewards.size());
                int iconSize = cardH >= 88 ? 20 : 18;
                int iconStep = iconSize + 3;
                for (int k = 0; k < iconCount; k++) {
                    PassRewardIconRenderer.drawIcon(g, font, offer.rewards.get(k), cx + 7 + k * iconStep, cy + 5, iconSize, true);
                }

                int textX = cx + 9 + iconCount * iconStep;
                int textW = Math.max(36, cx + cardW - textX - 6);
                g.drawString(font, font.plainSubstrByWidth(offer.name, textW), textX, cy + 6, 0xFFFFF4CC, false);
                if (cardH >= 86) {
                    g.drawString(font, font.plainSubstrByWidth(offer.description, textW), textX, cy + 17, SRETheme.MUTED, false);
                }

                StringBuilder rwStr = new StringBuilder();
                for (PassReward rw : offer.rewards) {
                    if (!rwStr.isEmpty()) rwStr.append(" + ");
                    rwStr.append(PassRewardIconRenderer.friendlyName(rw, null));
                }

                int btnH = cardH >= 88 ? 18 : 16;
                int btnY = cy + cardH - btnH - 5;
                int infoY = cy + (cardH >= 88 ? 31 : 26);
                if (infoY + 9 < btnY) {
                    g.drawString(font, font.plainSubstrByWidth("内含: " + rwStr, cardW - 14), cx + 7, infoY, 0xFF8BE5B5, false);
                }

                List<String> tags = new ArrayList<>();
                if (offer.requireLevel > 0) tags.add("需Lv." + offer.requireLevel);
                if (offer.requirePremium) tags.add("需鎏金航迹");
                tags.add(offer.limitPerPlayer > 0 ? ("限购 " + bought + "/" + offer.limitPerPlayer) : "不限购");
                int tagY = infoY + 12;
                if (tagY + 9 < btnY) {
                    g.drawString(font, font.plainSubstrByWidth(String.join(" · ", tags), cardW - 14), cx + 7, tagY, SRETheme.GILT, false);
                }

                String btnLabel = soldOut ? "已兑完"
                        : (!lvOk ? ("需 Lv." + offer.requireLevel)
                        : (!premOk ? "需解锁鎏金航迹"
                        : (!enough ? ("曜金券不足 (" + offer.costVouchers + ")")
                        : ("兑换 · " + offer.costVouchers + " 曜金券"))));

                drawActionBtn(g, cx + 7, btnY, cardW - 14, btnH, btnLabel,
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
        int plaqueH = contentH >= 145 ? 36 : 30;
        UiSurface.statPlaque(g, font, contentX, y, cardW, plaqueH,
                Component.literal("今日对局 XP"),
                font.plainSubstrByWidth(state.dailyMatchXpEarned + (global.dailyMatchXpCap > 0 ? ("/" + global.dailyMatchXpCap) : "/不限"), cardW - 8), accent);
        UiSurface.statPlaque(g, font, contentX + cardW + 6, y, cardW, plaqueH,
                Component.literal("本周 MVP 曜金券"),
                font.plainSubstrByWidth(state.weeklyMvpVouchersEarned + (global.weeklyMvpVoucherCap > 0 ? ("/" + global.weeklyMvpVoucherCap) : "/不限"), cardW - 8), 0xFFF4C95D);
        UiSurface.statPlaque(g, font, contentX + (cardW + 6) * 2, y, cardW, plaqueH,
                Component.literal("今日火漆密约"),
                font.plainSubstrByWidth(state.pactsUsedToday + (global.dailyPactLimit > 0 ? ("/" + global.dailyPactLimit) : "/不限"), cardW - 8), 0xFFE05A5A);
        UiSurface.statPlaque(g, font, contentX + (cardW + 6) * 3, y, cardW, plaqueH,
                Component.literal("曜金券账户"),
                font.plainSubstrByWidth("余" + voucher.balance + "/累" + voucher.totalEarned, cardW - 8), 0xFF6CD6A4);

        int boxY = y + plaqueH + 5;
        int boxH = Math.max(30, contentH - plaqueH - 5);
        UiSurface.card(g, contentX, boxY, contentW, boxH, SRETheme.OBSIDIAN_DEEP, SRETheme.BORDER, UiSurface.RADIUS_ROW);

        String[] lines = {
                "【1. 铁道道岔抉择】每 10 级车段可在「暗影快线 / 守夜专线 / 迷雾支线」间亲手扳动道岔，达该段第 5 级解锁专属支线礼；选择迷雾支线更有 "
                        + global.mistBranchCritChancePercent + "% 概率触发检票暴击加码。",
                "【2. 午夜火漆密约】每日免费签 " + global.dailyPactLimit + " 次个人高光挑战带入下一场有效对局（不影响局内公平）：金蜡稳健 "
                        + global.safePactXpMult + "x XP+" + global.safePactVoucherBonus + "券；猩红豪赌 "
                        + global.riskyPactXpMult + "x XP+" + global.riskyPactVoucherBonus + "券+" + global.riskyPactDrawBonus + "抽。",
                "【3. 密室三选一火漆案卷】大里程碑站领取时弹出三封密封火漆信封，100% 必得保底主奖，再叠加服务端掷骰的惊喜加码。",
                "【4. 对局防刷与有效门槛】最低 " + global.minPlayers + " 人且持续 " + global.minDurationSeconds
                        + " 秒才结算对局 XP 与任务；仅统计有效阵营击杀，挂机/逃跑不计完赛。",
                "【5. 赛季末自动邮寄】切期时所有已解锁但忘领的奖励自动打包发送至你的【列车邮箱】，离线跨多季上线也不会丢。"
        };
        var rows = new ArrayList<FormattedCharSequence>();
        for (String line : lines) rows.addAll(font.split(Component.literal(line), contentW - 22));
        int visible = (boxH - 12) / 11;
        rulesScrollRow = Math.clamp(rulesScrollRow, 0, Math.max(0, rows.size() - visible));
        for (int i = 0; i < Math.min(visible, rows.size()); i++) {
            g.drawString(font, rows.get(rulesScrollRow + i), contentX + 11, boxY + 6 + i * 11, SRETheme.IVORY, false);
        }
        if (rows.size() > visible) {
            hoverFooterHint = "滚轮查看规则 " + (rulesScrollRow + 1) + "–" + (rulesScrollRow + visible) + "/" + rows.size();
        }
    }

    // =========================================================================
    // 密室三选一火漆案卷拆封弹层 & 确认弹层
    // =========================================================================

    private void openDossierModal(int level, boolean premium) {
        this.dossierLevel = level;
        this.dossierPremium = premium;
        this.dossierWaitingServer = false;
        this.dossierReveal = null;
    }

    private void renderDossierModal(GuiGraphics g, BattlePassSeasonConfig cfg,
                                    BattlePassPlayerState state, int accent, int mx, int my) {
        g.flush();
        g.pose().pushPose();
        g.pose().translate(0.0F, 0.0F, 260.0F);
        try {
            g.fill(0, 0, width, height, 0xD408060F);
            int mw = Math.min(420, Math.max(320, width - 20));
            int mh = Math.min(234, Math.max(196, height - 16));
            int mx0 = (width - mw) / 2;
            int my0 = (height - mh) / 2;
            UiSurface.obsidianPanel(g, mx0, my0, mw, mh, 0xFFE05A5A, 1.0F);

            BattlePassSeasonConfig.TierConfig tier = cfg.getTier(dossierLevel);
            List<PassReward> baseRewards = tier == null ? List.of() : (dossierPremium ? tier.premium : tier.free);

            g.drawCenteredString(font, font.plainSubstrByWidth(
                    "午夜机密案卷 · Lv." + dossierLevel + (dossierPremium ? " 鎏金" : " 免费") + " 三选一拆封", mw - 20),
                    mx0 + mw / 2, my0 + 12, 0xFFF4C95D);

            StringBuilder baseTxt = new StringBuilder("100% 必得保底主奖：");
            for (int i = 0; i < baseRewards.size(); i++) {
                if (i > 0) baseTxt.append(" + ");
                baseTxt.append(PassRewardIconRenderer.friendlyName(baseRewards.get(i), null));
            }
            g.drawCenteredString(font, font.plainSubstrByWidth(baseTxt.toString(), mw - 24),
                    mx0 + mw / 2, my0 + 26, 0xFF8BE5B5);

            int envGap = mw >= 380 ? 14 : 8;
            int envW = Math.min(114, (mw - 28 - envGap * 2) / 3);
            int envY = my0 + 42;
            int footerReserve = dossierReveal != null ? 54 : 38;
            int envH = Math.max(88, (my0 + mh - footerReserve) - envY);
            int startX = mx0 + (mw - (envW * 3 + envGap * 2)) / 2;
            CinemaSculptAssets.Art[] seals = {
                    CinemaSculptAssets.Art.WAX_SEAL_CRIMSON,
                    CinemaSculptAssets.Art.WAX_SEAL_GOLD,
                    CinemaSculptAssets.Art.WAX_SEAL_SILVER
            };
            String[] envNames = {"案卷甲 · 猩红印", "案卷乙 · 鎏金印", "案卷丙 · 秘银印"};

            for (int i = 0; i < 3; i++) {
                final int envIdx = i;
                int ex = startX + i * (envW + envGap);
                boolean revealed = dossierReveal != null;
                boolean isPicked = revealed && dossierReveal.pickedIndex() == i;
                boolean hov = !revealed && !dossierWaitingServer
                        && mx >= ex && mx < ex + envW && my >= envY && my < envY + envH;

                int cardBg = isPicked ? 0xEE2B2010 : (revealed ? 0xBB14121E : (hov ? 0xEE231B2C : 0xDD171321));
                int cardBorder = isPicked ? 0xFFFFD86B : (hov ? 0xFFF4C95D : SRETheme.BORDER);
                UiSurface.card(g, ex, envY, envW, envH, cardBg, cardBorder, UiSurface.RADIUS_ROW);

                if (!revealed) {
                    int sealSize = Math.min(44, Math.max(28, envH - 54));
                    int sealY = envY + Math.max(8, (envH - 36 - sealSize) / 2);
                    CinemaSculptAssets.draw(g, seals[i], ex + (envW - sealSize) / 2, sealY, sealSize, sealSize, 0xFFFFFFFF);
                    g.drawCenteredString(font, font.plainSubstrByWidth(envNames[i], envW - 8),
                            ex + envW / 2, envY + envH - 30, hov ? 0xFFFFF4CC : SRETheme.IVORY);
                    g.drawCenteredString(font, font.plainSubstrByWidth(dossierWaitingServer ? "检票拆封中..." : "点击破蜡拆封", envW - 8),
                            ex + envW / 2, envY + envH - 16, hov ? 0xFFF4C95D : SRETheme.MUTED);
                    if (!dossierWaitingServer) {
                        hitBoxes.add(new HitBox(ex, envY, envW, envH, () -> {
                            dossierWaitingServer = true;
                            triggerPunchFx(ex + envW * 0.5F, envY + envH * 0.45F, 0xF4C95D);
                            BattlePassClientCache.openDossier(dossierLevel, dossierPremium, envIdx);
                        }, ""));
                    }
                } else {
                    String bonusLabel;
                    if (isPicked) {
                        bonusLabel = dossierReveal.pickedBonusLabel();
                    } else {
                        int offset = (i - dossierReveal.pickedIndex() + 3) % 3;
                        bonusLabel = offset == 1 ? dossierReveal.otherBonus0() : dossierReveal.otherBonus1();
                    }
                    g.drawCenteredString(font, font.plainSubstrByWidth(isPicked ? "已拆获惊喜加码" : "擦肩而过", envW - 8),
                            ex + envW / 2, envY + 14, isPicked ? 0xFFF4C95D : SRETheme.MUTED);
                    g.drawCenteredString(font, font.plainSubstrByWidth(bonusLabel, envW - 10),
                            ex + envW / 2, envY + envH / 2 - 6, isPicked ? 0xFF7AF0AD : 0xFFA69DB4);
                    if (isPicked && dossierReveal.mistCrit()) {
                        g.drawCenteredString(font, "迷雾暴击!", ex + envW / 2, envY + envH - 28, 0xFFC882F5);
                        g.drawCenteredString(font, font.plainSubstrByWidth(dossierReveal.mistCritLabel(), envW - 8),
                                ex + envW / 2, envY + envH - 15, 0xFFE3B8FF);
                    }
                }
            }

            if (dossierReveal != null) {
                g.drawCenteredString(font, font.plainSubstrByWidth("已全部入账：" + dossierReveal.baseSummary()
                        + " + " + dossierReveal.pickedBonusLabel(), mw - 24), mx0 + mw / 2, my0 + mh - 46, 0xFFFFF4CC);
                drawModalBtn(g, mx0 + (mw - 120) / 2, my0 + mh - 30, 120, 21, "收下并继续", 0xFFF4C95D, true, mx, my, () -> {
                    playClick();
                    dossierLevel = -1;
                    dossierReveal = null;
                });
            } else {
                drawModalBtn(g, mx0 + (mw - 100) / 2, my0 + mh - 30, 100, 21, "稍后再拆", SRETheme.BORDER, !dossierWaitingServer, mx, my, () -> {
                    playClick();
                    dossierLevel = -1;
                });
            }
        } finally {
            g.pose().popPose();
        }
    }

    private void renderConfirmModal(GuiGraphics g, BattlePassSeasonConfig cfg,
                                    BattlePassPlayerState state, GildedVoucherState voucher,
                                    int accent, int mx, int my) {
        g.flush();
        g.pose().pushPose();
        g.pose().translate(0.0F, 0.0F, 260.0F);
        try {
            g.fill(0, 0, width, height, 0xCC090810);
            int mw = 320;
            int mh = 154;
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
                g.drawCenteredString(font, "解锁头等沙龙 · 鎏金航迹", mx0 + mw / 2, my0 + 16, 0xFFF4C95D);
                g.drawCenteredString(font, "花费 " + cfg.premiumPriceVouchers + " 曜金券（当前余额 " + voucher.balance + "）",
                        mx0 + mw / 2, my0 + 38, SRETheme.IVORY);
                g.drawCenteredString(font, "解锁后立即补领 Lv.1~" + curLv + " 共 " + retroCount + " 级鎏金车票",
                        mx0 + mw / 2, my0 + 56, 0xFF8BE5B5);
                g.drawCenteredString(font, "鎏金航迹打满共回血 " + totalPremVoucher + " 枚曜金券",
                        mx0 + mw / 2, my0 + 74, SRETheme.GILT);

                boolean enough = voucher.balance >= cfg.premiumPriceVouchers;
                drawModalBtn(g, mx0 + 34, my0 + mh - 36, 114, 22,
                        enough ? "确认解锁" : "曜金券不足", enough ? 0xFFF4C95D : SRETheme.BORDER, enough, mx, my, () -> {
                            triggerPunchFx(mx0 + mw * 0.5F, my0 + mh * 0.5F, 0xF4C95D);
                            confirmModalKey = null;
                            BattlePassClientCache.buyPremium();
                            LobbyLiveSyncBus.notifyAction("battle_pass", "已解锁本赛季鎏金航迹", 0xFFF4C95D);
                        });
                drawModalBtn(g, mx0 + mw - 148, my0 + mh - 36, 114, 22, "取消", SRETheme.BORDER, true, mx, my, () -> {
                    playClick();
                    confirmModalKey = null;
                });
            } else if (confirmModalKey != null && confirmModalKey.startsWith("exchange:")) {
                String offerId = confirmModalKey.substring("exchange:".length());
                BattlePassSeasonConfig.ExchangeOffer offer = cfg.getOffer(offerId);
                if (offer == null) {
                    confirmModalKey = null;
                    return;
                }
                g.drawCenteredString(font, "确认兑换赛季商品", mx0 + mw / 2, my0 + 16, 0xFFF4C95D);
                g.drawCenteredString(font, font.plainSubstrByWidth(offer.name, mw - 24), mx0 + mw / 2, my0 + 38, SRETheme.IVORY);
                g.drawCenteredString(font, "消耗 " + offer.costVouchers + " 曜金券（余额 " + voucher.balance + "）",
                        mx0 + mw / 2, my0 + 58, 0xFFF4C95D);
                StringBuilder rw = new StringBuilder();
                for (PassReward r : offer.rewards) {
                    if (!rw.isEmpty()) rw.append(" + ");
                    rw.append(PassRewardIconRenderer.friendlyName(r, null));
                }
                g.drawCenteredString(font, font.plainSubstrByWidth("获得: " + rw, mw - 24),
                        mx0 + mw / 2, my0 + 78, 0xFF8BE5B5);

                boolean enough = voucher.balance >= offer.costVouchers;
                drawModalBtn(g, mx0 + 34, my0 + mh - 36, 114, 22, "确认兑换",
                        enough ? 0xFFF4C95D : SRETheme.BORDER, enough, mx, my, () -> {
                            triggerPunchFx(mx0 + mw * 0.5F, my0 + mh * 0.5F, 0xF4C95D);
                            confirmModalKey = null;
                            BattlePassClientCache.buyExchange(offer.id);
                            LobbyLiveSyncBus.notifyAction("battle_pass", "赛季兑换阁已兑换：" + offer.name, 0xFFF4C95D);
                        });
                drawModalBtn(g, mx0 + mw - 148, my0 + mh - 36, 114, 22, "取消", SRETheme.BORDER, true, mx, my, () -> {
                    playClick();
                    confirmModalKey = null;
                });
            }
        } finally {
            g.pose().popPose();
        }
    }

    // =========================================================================
    // 底部操作栏 & 检票钳火花特效
    // =========================================================================

    private void renderFooterBar(GuiGraphics g, BattlePassSeasonConfig cfg,
                                 BattlePassPlayerState state, int accent, int mx, int my) {
        int y = footerY;
        int bh = footerBtnH;
        UiSurface.brassRailDivider(g, contentX, y - 4, contentW, accent, 0.55F);

        int claimable = state.countClaimable(cfg);
        int rightX = contentX + contentW;

        int claimAllW = contentW >= 480 ? 110 : 88;
        rightX -= claimAllW;
        final int claimAllFxX = rightX + claimAllW / 2;
        String claimAllLabel = claimable > 0
                ? (contentW >= 480 ? ("一键检票 (" + claimable + ")") : ("一键领(" + claimable + ")"))
                : (contentW >= 480 ? "暂无可领车票" : "暂无可领");
        drawActionBtn(g, rightX, y, claimAllW, bh, claimAllLabel,
                claimable > 0 ? 0xFFF4C95D : SRETheme.BORDER, claimable > 0, mx, my, () -> {
                    triggerPunchFx(claimAllFxX, y + bh * 0.5F, 0xF4C95D);
                    BattlePassClientCache.claimAll();
                    LobbyLiveSyncBus.notifyAction("battle_pass", "已一键检票领取子夜航迹奖励", 0xFFF4C95D);
                }, "一键领取全部已解锁的双轨车票、道岔支线礼、满级循环与周常活跃礼");

        if (activeTab == TAB_TRACK) {
            int visibleCols = visibleTrackCols();
            int totalCols = cfg.maxLevel + (cfg.overflow != null && cfg.overflow.enabled ? 1 : 0);
            int maxScroll = Math.max(0, totalCols - visibleCols);

            rightX -= 5; rightX -= 22;
            drawActionBtn(g, rightX, y, 22, bh, ">", accent, trackScrollCol < maxScroll, mx, my,
                    () -> { playClick(); trackScrollCol = Math.min(maxScroll, trackScrollCol + visibleCols); }, "向后翻页");
            rightX -= 3; rightX -= 22;
            drawActionBtn(g, rightX, y, 22, bh, "<", accent, trackScrollCol > 0, mx, my,
                    () -> { playClick(); trackScrollCol = Math.max(0, trackScrollCol - visibleCols); }, "向前翻页");
            rightX -= 5;
            int curW = contentW >= 480 ? 58 : 44;
            rightX -= curW;
            drawActionBtn(g, rightX, y, curW, bh, contentW >= 480 ? "当前站" : "当前", accent, true, mx, my,
                    () -> { playClick(); jumpToCurrentLevel(); }, "快速定位至当前航迹等级");
        } else if (activeTab == TAB_SHOP) {
            int cols = contentW >= 580 ? 3 : 2;
            int rowsVisible = contentH >= 176 ? 2 : 1;
            int totalRows = (cfg.exchangeShop.size() + cols - 1) / cols;
            int maxRow = Math.max(0, totalRows - rowsVisible);
            if (maxRow > 0) {
                rightX -= 5; rightX -= 22;
                drawActionBtn(g, rightX, y, 22, bh, ">", accent, shopScrollRow < maxRow, mx, my,
                        () -> { playClick(); shopScrollRow = Math.min(maxRow, shopScrollRow + 1); }, "下一页商品");
                rightX -= 3; rightX -= 22;
                drawActionBtn(g, rightX, y, 22, bh, "<", accent, shopScrollRow > 0, mx, my,
                        () -> { playClick(); shopScrollRow = Math.max(0, shopScrollRow - 1); }, "上一页商品");
            }
        }

        String hint = hoverFooterHint.isEmpty() ? switch (activeTab) {
            case TAB_QUESTS -> "滚轮查看任务 · 悬停查看密约详情";
            case TAB_SHOP -> "滚轮翻页 · 点击商品下方按钮兑换";
            case TAB_RULES -> "赛季末未领奖励将自动邮寄至列车邮箱";
            default -> contentW < 360 ? "滚轮翻阅车票" : "滚轮翻阅车票 · 点击车厢跳转";
        } : hoverFooterHint;
        int maxHintW = Math.max(40, rightX - contentX - 8);
        g.drawString(font, font.plainSubstrByWidth(hint, maxHintW), contentX, y + (bh - 8) / 2,
                hoverFooterHint.isEmpty() ? SRETheme.MUTED : 0xFFFFE599, false);
    }

    private void triggerPunchFx(float cx, float cy, int rgb) {
        this.punchFxX = cx;
        this.punchFxY = cy;
        this.punchFxStartMs = System.currentTimeMillis();
        spawnSparks(cx, cy, 18, rgb);
        playSound(SoundEvents.UI_BUTTON_CLICK.value(), 1.38F, 0.55F);
        playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.25F, 0.35F);
    }

    private void spawnSparks(float cx, float cy, int count, int rgb) {
        if (!CinemaUiBridge.motionEnabled()) return;
        count = Math.round(count * clock.densityScale());
        for (int i = 0; i < count; i++) {
            float angle = fxRng.nextFloat() * (float) (Math.PI * 2.0);
            float spd = 1.2F + fxRng.nextFloat() * 3.8F;
            sparks.add(new Spark(cx, cy, Mth.cos(angle) * spd, Mth.sin(angle) * spd - 0.8F,
                    18.0F + fxRng.nextFloat() * 14.0F, rgb));
        }
    }

    private void renderPunchFxAndSparks(GuiGraphics g) {
        if (!CinemaUiBridge.motionEnabled()) {
            sparks.clear();
            return;
        }
        long age = System.currentTimeMillis() - punchFxStartMs;
        if (punchFxStartMs > 0L && age < 380L) {
            float p = age / 380.0F;
            float alpha = 1.0F - p;
            int col = SRETheme.withAlpha(0xFFFFFFFF, alpha);
            float angle = -28.0F + p * 34.0F;
            CinemaSculptAssets.drawRotated(g, CinemaSculptAssets.Art.TICKET_PUNCHER_JAW,
                    punchFxX, punchFxY - 6.0F * p, 48.0F, 34.0F, angle, col);
        }
        if (sparks.isEmpty()) return;
        BufferBuilder buf = CinemaUiBridge.beginQuads(g);
        Matrix4f m = g.pose().last().pose();
        Iterator<Spark> it = sparks.iterator();
        while (it.hasNext()) {
            Spark s = it.next();
            s.x += s.vx * sparkStep;
            s.y += (s.vy + 0.06F * (sparkStep - 1)) * sparkStep;
            s.vy += 0.12F * sparkStep;
            s.life += sparkStep;
            if (s.life >= s.maxLife) {
                it.remove();
                continue;
            }
            float a = 1.0F - (s.life / s.maxLife);
            int c = (Mth.clamp((int) (a * 255.0F), 0, 255) << 24) | (s.rgb & 0xFFFFFF);
            float r = 1.2F + 1.4F * a;
            CinemaUiBridge.putDiamond(buf, m, s.x, s.y, r, c);
        }
        CinemaUiBridge.finishBatch(buf, true);
    }

    // =========================================================================
    // 输入与工具
    // =========================================================================

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) return super.mouseClicked(mouseX, mouseY, button);
        for (int i = hitBoxes.size() - 1; i >= 0; i--) {
            HitBox hb = hitBoxes.get(i);
            if (hb.contains(mouseX, mouseY)) {
                hitBoxes.clear();
                hb.action().run();
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (hasAnyModal()) return true;
        int dir = scrollY > 0 ? -1 : (scrollY < 0 ? 1 : 0);
        if (dir == 0) return false;
        if (activeTab == TAB_TRACK) {
            BattlePassSeasonConfig cfg = BattlePassClientCache.season();
            int totalCols = cfg.maxLevel + (cfg.overflow != null && cfg.overflow.enabled ? 1 : 0);
            trackScrollCol = Math.max(0, Math.min(Math.max(0, totalCols - visibleTrackCols()), trackScrollCol + dir * 2));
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
        if (activeTab == TAB_RULES) {
            rulesScrollRow = Math.max(0, rulesScrollRow + dir);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    private void drawActionBtn(GuiGraphics g, int x, int y, int w, int h, String text,
                               int accent, boolean enabled, int mx, int my, Runnable action, String hint) {
        boolean hov = !hasAnyModal() && enabled && mx >= x && mx < x + w && my >= y && my < y + h;
        UiSurface.controlCard(g, x, y, w, h, hov ? 1.0F : 0.0F, false, enabled, accent, 1.0F);
        g.drawCenteredString(font, font.plainSubstrByWidth(text, w - 6), x + w / 2, y + (h - 8) / 2,
                enabled ? (hov ? 0xFFFFF4CC : SRETheme.IVORY) : SRETheme.MUTED);
        if (hov && hint != null && !hint.isEmpty()) hoverFooterHint = hint;
        if (!hasAnyModal() && enabled) {
            hitBoxes.add(new HitBox(x, y, w, h, action, hint == null ? "" : hint));
        }
    }

    private void drawModalBtn(GuiGraphics g, int x, int y, int w, int h, String text,
                              int accent, boolean enabled, int mx, int my, Runnable action) {
        boolean hov = enabled && mx >= x && mx < x + w && my >= y && my < y + h;
        UiSurface.controlCard(g, x, y, w, h, hov ? 1.0F : 0.0F, false, enabled, accent, 1.0F);
        g.drawCenteredString(font, text, x + w / 2, y + (h - 8) / 2,
                enabled ? (hov ? 0xFFFFF4CC : SRETheme.IVORY) : SRETheme.MUTED);
        if (enabled) hitBoxes.add(new HitBox(x, y, w, h, action, ""));
    }

    private void drawMiniBtn(GuiGraphics g, int x, int y, int w, int h, String text,
                             int accent, int mx, int my, Runnable action, String hint) {
        boolean hov = !hasAnyModal() && mx >= x && mx < x + w && my >= y && my < y + h;
        UiSurface.controlCard(g, x, y, w, h, hov ? 1.0F : 0.0F, false, true, accent, 1.0F);
        g.drawCenteredString(font, text, x + w / 2, y + (h - 8) / 2, hov ? 0xFFFFD8D8 : SRETheme.MUTED);
        if (!hasAnyModal()) hitBoxes.add(new HitBox(x, y, w, h, action, hint));
    }

    private static int countDone(List<BattlePassPlayerState.QuestProgress> list) {
        int n = 0;
        for (var q : list) if (q != null && q.completed) n++;
        return n;
    }

    private static String untilMidnightText() {
        ZonedDateTime now = ZonedDateTime.now(ZoneId.systemDefault());
        ZonedDateTime next = LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault());
        Duration d = Duration.between(now, next);
        return d.toHours() + "小时" + d.toMinutesPart() + "分";
    }

    private void playClick() {
        playSound(SoundEvents.UI_BUTTON_CLICK.value(), 1.08F, 0.42F);
    }

    private void playSound(net.minecraft.sounds.SoundEvent ev, float pitch, float vol) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(ev, pitch, vol));
    }
}
