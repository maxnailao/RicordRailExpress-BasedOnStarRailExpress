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
    private final List<Spark> sparks = new ArrayList<>();
    private final Random fxRng = new Random();

    private final List<HitBox> hitBoxes = new ArrayList<>();
    private String hoverFooterHint = "";

    private int panelX, panelY, panelW, panelH;
    private int stageY, stageH;
    private int contentX, contentY, contentW, contentH;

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
        super(Component.literal("赛季通行证"));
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
        panelW = Math.min(780, Math.max(480, this.width - 22));
        panelH = Math.min(454, Math.max(292, this.height - 24));
        panelX = (this.width - panelW) / 2;
        panelY = (this.height - panelH) / 2 + 6;

        stageY = panelY + 32;
        stageH = 62;

        contentX = panelX + 14;
        contentY = panelY + 124;
        contentW = panelW - 28;
        contentH = panelH - 160;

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
        return Math.max(4, Math.min(6, contentW / 112));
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

        // 角落黄铜雕花装饰
        CinemaSculptAssets.draw(g, CinemaSculptAssets.Art.PANEL_CORNER_DECO, panelX + 2, panelY + panelH - 22, 20, 20, 0x88E5C068);
        CinemaSculptAssets.draw(g, CinemaSculptAssets.Art.PANEL_CORNER_DECO, panelX + panelW - 22, panelY + panelH - 22, 20, 20, 0x88E5C068, true);

        drawMiniBtn(g, panelX + panelW - 26, panelY + 5, 20, 20, "X", SRETheme.SIGNAL, mouseX, mouseY, this::onClose, "关闭页面");

        // 1. 顶部动态星海午夜特快 5 节车厢舞台
        renderMidnightExpressStage(g, cfg, state, voucher, accent, mouseX, mouseY);

        // 2. 页签导航
        renderTabBar(g, cfg, state, accent, mouseX, mouseY);

        // 3. 主内容
        if (!global.enabled) {
            g.drawCenteredString(font, "服务器当前已暂停赛季通行证系统", panelX + panelW / 2, contentY + contentH / 2 - 6, SRETheme.MUTED);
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

        // 午夜星幕渐变背景
        UiSurface.card(g, sx, sy, sw, sh, 0xEE0B0A14, 0x995B4828, UiSurface.RADIUS_ROW);
        g.enableScissor(sx + 1, sy + 1, sx + sw - 1, sy + sh - 1);
        try {
            // 流动星尘与高架铁轨光带
            BufferBuilder q = CinemaUiBridge.beginQuads(g);
            Matrix4f m = g.pose().last().pose();
            CinemaUiBridge.putVGradient(q, m, sx + 1, sy + 1, sx + sw - 1, sy + sh - 1, 0xFF0A0D1E, 0xFF171122);
            for (int i = 0; i < 24; i++) {
                float speed = 10.0F + (i % 4) * 7.0F;
                float px = sx + (((i * 67.0F) - (motion ? t * speed : 0.0F)) % sw + sw) % sw;
                float py = sy + 5.0F + ((i * 23) % (sh - 26));
                float tw = motion ? (0.45F + 0.55F * Mth.sin(t * 2.4F + i)) : 0.8F;
                int starCol = SRETheme.withAlpha((i % 3 == 0) ? 0xFFFFE5A0 : 0xFFB8D4FF, tw * 0.72F);
                CinemaUiBridge.putRect(q, m, px, py, px + 1.6F, py + 1.6F, starCol);
            }
            // 高架黄铜轨道与流动枕木
            int railY = sy + sh - 14;
            CinemaUiBridge.putRect(q, m, sx + 4, railY, sx + sw - 4, railY + 2, 0xAA9A7836);
            float sleeperShift = motion ? ((t * 44.0F) % 14.0F) : 0.0F;
            for (float rx = sx + 4 - sleeperShift; rx < sx + sw - 4; rx += 14.0F) {
                CinemaUiBridge.putRect(q, m, rx, railY + 2, rx + 5.0F, railY + 4, 0x775E4925);
            }
            CinemaUiBridge.finishBatch(q, false);

            // 5 节 Skija 黄金特快车厢（每满 10 级点亮 1 节，点击直接跳到该车段）
            int curLv = cfg.levelForTotalXp(state.totalSeasonXp);
            int trainW = Math.min(340, sw - 220);
            if (trainW >= 180) {
                int carGap = 2;
                int carW = (trainW - carGap * 4) / 5;
                int carH = 24;
                int trainX = sx + 96;
                int baseCarY = sy + sh - 38;

                // 车头暖金前照灯径向光束
                CinemaUiBridge.fillRadialGlow(g, trainX + trainW + 18, baseCarY + 13, 44, 15,
                        0x55FFE08A, 0x00FFE08A, true);

                for (int c = 0; c < 5; c++) {
                    final int segIdx = c;
                    int cx = trainX + c * (carW + carGap);
                    float bob = motion ? Mth.sin(t * 4.5F + c * 0.75F) * 0.9F : 0.0F;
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

                    boolean hov = !hasAnyModal() && mx >= cx && mx < cx + carW && my >= cy && my < railY + 6;
                    if (hov) {
                        g.renderOutline(cx - 1, cy - 1, carW + 2, carH + 2, 0xCCFFE599);
                        hoverFooterHint = "点击跳转 " + cfg.getSegmentBranch(c).carriageName
                                + " · 当前道岔：" + BattlePassSeasonConfig.branchChineseName(branch);
                    }
                    if (!hasAnyModal()) {
                        hitBoxes.add(new HitBox(cx, cy, carW, carH + 10, () -> {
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

        // 左侧等级印章（压在舞台左侧）
        int curLv = cfg.levelForTotalXp(state.totalSeasonXp);
        boolean isMax = curLv >= cfg.maxLevel;
        int stepCur = cfg.xpIntoCurrentStep(state.totalSeasonXp);
        int stepMax = cfg.xpStepDenominator(state.totalSeasonXp);

        UiSurface.card(g, sx + 6, sy + 6, 84, sh - 12, 0xEE181322, accent, UiSurface.RADIUS_ROW);
        g.drawCenteredString(font, isMax ? ("Lv." + curLv + " MAX") : ("Lv." + curLv + "/" + cfg.maxLevel),
                sx + 48, sy + 12, accent);
        UiSurface.progressRail(g, sx + 12, sy + 26, 72, 6, stepCur / (float) Math.max(1, stepMax), accent);
        g.drawCenteredString(font, stepCur + "/" + stepMax, sx + 48, sy + 36, SRETheme.MUTED);

        // 右侧操作簇：曜金券余额 + 进阶轨状态 + OP 赛季编辑
        int rightX = sx + sw - 6;
        boolean isOp = minecraft != null && minecraft.player != null && minecraft.player.hasPermissions(2);
        if (isOp) {
            rightX -= 64;
            drawActionBtn(g, rightX, sy + 8, 64, 20, "赛季编辑", 0xFF7CAEE8, true, mx, my, () -> {
                playClick();
                BattlePassClientCache.openAdminEditor();
            }, "打开零代码图标货架与全功能管理员编辑器");
            rightX -= 5;
        }
        int premW = state.premiumUnlocked ? 76 : 108;
        rightX -= premW;
        if (state.premiumUnlocked) {
            UiSurface.card(g, rightX, sy + 8, premW, 20, 0xEE261C0E, 0xFFF4C95D, UiSurface.RADIUS_ROW);
            g.drawCenteredString(font, "头等进阶轨", rightX + premW / 2, sy + 14, 0xFFF4C95D);
        } else {
            drawActionBtn(g, rightX, sy + 8, premW, 20, "解锁进阶(" + cfg.premiumPriceVouchers + "券)",
                    0xFFF4C95D, true, mx, my, () -> {
                        playClick();
                        confirmModalKey = "premium";
                    }, "花费曜金券开通进阶轨，立即可补领全部已达等级的进阶奖励");
        }
        // 曜金券胶囊置于右下方，绝不遮挡车厢
        String vTxt = "曜金券 " + voucher.balance;
        int vW = Math.max(96, font.width(vTxt) + 28);
        int vx = sx + sw - vW - 6;
        int vy = sy + 33;
        UiSurface.card(g, vx, vy, vW, 21, 0xEE1A140C, 0xFFF4C95D, UiSurface.RADIUS_ROW);
        PassRewardIconRenderer.drawIcon(g, font, PassReward.voucher(1), vx + 4, vy + 2, 16, false);
        g.drawString(font, vTxt, vx + 24, vy + 7, 0xFFF4C95D, false);
    }

    private void renderTabBar(GuiGraphics g, BattlePassSeasonConfig cfg,
                              BattlePassPlayerState state, int accent, int mx, int my) {
        int y = stageY + stageH + 4;
        int claimable = state.countClaimable(cfg);
        boolean pactReady = !state.hasActivePact()
                && (BattlePassClientCache.global().dailyPactLimit == 0
                || state.pactsUsedToday < BattlePassClientCache.global().dailyPactLimit);
        String[] labels = {
                claimable > 0 ? ("星轨车票 (" + claimable + "可领)") : "星轨车票",
                pactReady ? "悬疑案卷与密约 (可签)" : "悬疑案卷与密约",
                "赛季兑换阁",
                "规则与限额"
        };
        int gap = 6;
        int tabW = Math.min(148, (contentW - gap * 3) / 4);
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            int tx = contentX + i * (tabW + gap);
            boolean active = activeTab == i;
            boolean hov = !hasAnyModal() && mx >= tx && mx < tx + tabW && my >= y && my < y + 21;
            UiSurface.controlCard(g, tx, y, tabW, 21, hov ? 0.9F : 0.0F, active, true,
                    active ? accent : SRETheme.BORDER, 1.0F);
            g.drawCenteredString(font, labels[i], tx + tabW / 2, y + 7,
                    active ? 0xFFFFF4CC : (hov ? SRETheme.IVORY : SRETheme.MUTED));
            if (!hasAnyModal()) {
                hitBoxes.add(new HitBox(tx, y, tabW, 21, () -> {
                    playClick();
                    activeTab = idx;
                }, ""));
            }
        }
        UiSurface.brassRailDivider(g, contentX, y + 24, contentW, accent, 0.55F);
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
        renderSegmentBranchBar(g, cfg, state, focusSeg, contentX, contentY, contentW, 28, mx, my);

        int gridTop = contentY + 34;
        int gridH = contentH - 34;
        int leftLabelW = 48;
        int areaX = contentX + leftLabelW + 6;
        int areaW = contentW - leftLabelW - 6;
        int gap = 6;
        int colW = (areaW - gap * (visibleCols - 1)) / visibleCols;

        int headerY = gridTop;
        int freeY = gridTop + 22;
        int rowH = Math.max(76, (gridH - 28) / 2);
        int premY = freeY + rowH + 6;

        // 左侧轨道铭牌
        UiSurface.card(g, contentX, freeY, leftLabelW, rowH, 0xCC14111E, SRETheme.BORDER, UiSurface.RADIUS_ROW);
        g.drawCenteredString(font, "免费", contentX + leftLabelW / 2, freeY + rowH / 2 - 9, SRETheme.IVORY);
        g.drawCenteredString(font, "车票", contentX + leftLabelW / 2, freeY + rowH / 2 + 3, SRETheme.MUTED);

        UiSurface.card(g, contentX, premY, leftLabelW, rowH, 0xCC21180E, 0xFFF4C95D, UiSurface.RADIUS_ROW);
        g.drawCenteredString(font, "进阶", contentX + leftLabelW / 2, premY + rowH / 2 - 9, 0xFFF4C95D);
        g.drawCenteredString(font, state.premiumUnlocked ? "已开" : "待锁",
                contentX + leftLabelW / 2, premY + rowH / 2 + 3,
                state.premiumUnlocked ? SRETheme.GREEN : 0xFFE3A84B);

        g.fill(areaX, headerY + 9, areaX + areaW, headerY + 11, 0x668A7340);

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
                UiSurface.card(g, cx, headerY, colW, 18, headBg, headBorder, UiSurface.RADIUS_ROW);
                String lvTitle = dossier ? ("案卷 Lv." + lv) : ("Lv." + lv);
                g.drawCenteredString(font, lvTitle, cx + colW / 2, headerY + 5,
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
                                LobbyLiveSyncBus.notifyAction("battle_pass", "已检票领取 Lv." + lv + " 进阶车票", 0xFFF4C95D);
                            }
                        });
            } else {
                renderOverflowColumn(g, cfg, state, ovEarned, cx, headerY, freeY, colW, rowH * 2 + 6, mx, my);
            }
        }
    }

    /** 渲染当前车段的「黄铜道岔抉择条」：可切换三条铁轨，并领取该车段支线礼。 */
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
        g.drawString(font, segCfg.carriageName, x + 8, y + 10, 0xFFFFF4CC, false);

        int bx = x + Math.min(138, font.width(segCfg.carriageName) + 18);
        for (String br : BattlePassSeasonConfig.ALL_BRANCHES) {
            boolean isSel = br.equals(chosen);
            int brCol = BattlePassSeasonConfig.branchColor(br);
            String label = (isSel ? "[已选]" : "") + BattlePassSeasonConfig.branchChineseName(br);
            int bw = Math.max(66, font.width(label) + 12);
            boolean enabled = !claimed;
            drawActionBtn(g, bx, y + 4, bw, 20, label, isSel ? brCol : SRETheme.BORDER, enabled, mx, my, () -> {
                playClick();
                BattlePassClientCache.selectBranch(segIdx, br);
            }, BattlePassSeasonConfig.branchChineseName(br) + "：" + BattlePassSeasonConfig.branchDesc(br));
            bx += bw + 4;
        }

        // 右侧展示选中支线的奖励图标 + 领取按钮
        List<PassReward> brRewards = segCfg.rewardsForBranch(chosen);
        int claimW = 86;
        int claimX = x + w - claimW - 6;
        String claimLabel = claimed ? "支线已领" : (canClaim ? "领支线礼" : (chosen.isEmpty() ? "先扳道岔" : ("Lv." + unlockLv + "可领")));
        drawActionBtn(g, claimX, y + 4, claimW, 20, claimLabel,
                canClaim ? BattlePassSeasonConfig.branchColor(chosen) : SRETheme.BORDER, canClaim, mx, my, () -> {
                    triggerPunchFx(claimX + claimW * 0.5F, y + 14.0F, BattlePassSeasonConfig.branchColor(chosen) & 0xFFFFFF);
                    BattlePassClientCache.claimBranch(segIdx);
                }, "达到 Lv." + unlockLv + " 可领取所选道岔的专属车段补给");

        int iconX = claimX - 24;
        for (int i = brRewards.size() - 1; i >= 0 && iconX > bx + 4; i--) {
            PassRewardIconRenderer.drawIcon(g, font, brRewards.get(i), iconX, y + 4, 20, true);
            iconX -= 22;
        }
    }

    /** 实体硬卡车票槽位（未领为完整车票+脉动火漆，已领为月牙打孔车票，正中绘制真实物品图标）。 */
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
            g.drawCenteredString(font, "-", x + w / 2, y + h / 2 - 4, SRETheme.MUTED);
            return;
        }

        // 正中绘制 1~2 个真实物品图标
        int showCount = Math.min(2, rewards.size());
        int iconSize = showCount == 1 ? 24 : 20;
        int totalIconW = showCount * iconSize + (showCount - 1) * 6;
        int ix = x + (w - totalIconW) / 2;
        int iy = y + 10;
        for (int i = 0; i < showCount; i++) {
            PassRewardIconRenderer.drawIcon(g, font, rewards.get(i), ix + i * (iconSize + 6), iy, iconSize, true);
        }

        // 主奖励中文友好名
        String leadName = PassRewardIconRenderer.friendlyName(rewards.get(0), null);
        if (rewards.size() > 1) leadName = leadName + " 等" + rewards.size() + "项";
        g.drawCenteredString(font, font.plainSubstrByWidth(leadName, w - 12),
                x + w / 2, y + h - 30, claimed ? 0xFF9AB8A6 : 0xFF2B2016);

        // 底部状态标签
        String statusText;
        int statusBg, statusFg;
        if (claimed) {
            statusText = "已检票";
            statusBg = 0xCC245E42;
            statusFg = 0xFFD9FFE8;
        } else if (lockedPremium) {
            statusText = reached ? "解锁可领" : "进阶专属";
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
        g.fill(x + 7, y + h - 18, x + w - 7, y + h - 5, statusBg);
        g.drawCenteredString(font, statusText, x + w / 2, y + h - 15, statusFg);

        // 右上角脉动滴蜡火漆印（可领态 / 密室案卷站）
        if (!claimed && (canClaim || isDossier)) {
            float pulse = CinemaUiBridge.motionEnabled()
                    ? (0.85F + 0.15F * Mth.sin(CinemaUiBridge.continuousSeconds() * 5.0F + x)) : 1.0F;
            CinemaSculptAssets.Art seal = isDossier
                    ? CinemaSculptAssets.Art.WAX_SEAL_CRIMSON
                    : CinemaSculptAssets.Art.WAX_SEAL_GOLD;
            int sealSize = Math.round(18 * pulse);
            CinemaSculptAssets.draw(g, seal, x + w - sealSize - 3, y + 3, sealSize, sealSize,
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
                                      int ovEarned, int cx, int headerY, int freeY, int colW, int fullH, int mx, int my) {
        UiSurface.card(g, cx, headerY, colW, 18, 0xEE33230E, 0xFFF4C95D, UiSurface.RADIUS_ROW);
        g.drawCenteredString(font, "满级循环", cx + colW / 2, headerY + 5, 0xFFF4C95D);

        int nextRound = state.overflowClaimedCount + 1;
        boolean canClaimOv = ovEarned > state.overflowClaimedCount;
        boolean hov = !hasAnyModal() && mx >= cx && mx < cx + colW && my >= freeY && my < freeY + fullH;
        UiSurface.card(g, cx, freeY, colW, fullH,
                canClaimOv ? 0xDD2B2010 : 0xCC15121F,
                canClaimOv ? (hov ? 0xFFFFE599 : 0xFFF4C95D) : SRETheme.BORDER,
                UiSurface.RADIUS_ROW);

        g.drawCenteredString(font, "循环补给包", cx + colW / 2, freeY + 10, 0xFFF4C95D);
        g.drawCenteredString(font, "已领 " + state.overflowClaimedCount + "/" + ovEarned,
                cx + colW / 2, freeY + 24, SRETheme.IVORY);
        g.drawCenteredString(font, "每 +" + cfg.overflow.xpStep + " XP", cx + colW / 2, freeY + 37, SRETheme.MUTED);

        List<PassReward> preview = cfg.rewardsForOverflowRound(nextRound);
        int py = freeY + 54;
        for (int i = 0; i < Math.min(3, preview.size()); i++) {
            PassReward r = preview.get(i);
            PassRewardIconRenderer.drawIcon(g, font, r, cx + 10, py, 18, false);
            g.drawString(font, font.plainSubstrByWidth(PassRewardIconRenderer.friendlyName(r, null), colW - 34),
                    cx + 32, py + 5, r.accentColor(), false);
            py += 22;
        }
        g.drawCenteredString(font, "逢5轮额外追赠", cx + colW / 2, freeY + fullH - 34, 0xFF6CD6A4);
        String btnText = canClaimOv ? ("检票第" + nextRound + "轮") : "满级后开启";
        g.fill(cx + 6, freeY + fullH - 20, cx + colW - 6, freeY + fullH - 5, canClaimOv ? 0xFFD4A438 : 0x55302B3D);
        g.drawCenteredString(font, btnText, cx + colW / 2, freeY + fullH - 17, canClaimOv ? 0xFF140F18 : SRETheme.MUTED);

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
        int leftW = (int) (contentW * 0.61F);
        int rightX = contentX + leftW + 10;
        int rightW = contentW - leftW - 10;

        // 左侧线索案卷板
        UiSurface.card(g, contentX, contentY, leftW, contentH, 0xCC12101A, 0x886E5835, UiSurface.RADIUS_ROW);
        CinemaSculptAssets.draw(g, CinemaSculptAssets.Art.BRASS_PAPERCLIP, contentX + 6, contentY - 4, 14, 24, 0xFFE8C678);

        int subY = contentY + 6;
        String[] subs = {
                "每日(" + countDone(state.dailyQuests) + "/" + state.dailyQuests.size() + ")",
                "每周(" + countDone(state.weeklyQuests) + "/" + state.weeklyQuests.size() + ")",
                "赛季(" + countDone(state.seasonQuests) + "/" + state.seasonQuests.size() + ")"
        };
        int sw = (leftW - 44) / 3;
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            drawActionBtn(g, contentX + 24 + i * (sw + 4), subY, sw, 18, subs[i],
                    questSubTab == i ? accent : SRETheme.BORDER, true, mx, my, () -> {
                        playClick();
                        questSubTab = idx;
                        questScrollRow = 0;
                    }, "");
        }

        int listY = subY + 24;
        if (questSubTab == 1 && cfg.weeklyMilestone != null) {
            int mh = 32;
            int doneW = state.countCompletedWeeklyQuests();
            int reqW = cfg.weeklyMilestone.requiredWeeklyCount;
            boolean ready = state.canClaimWeeklyMilestone(cfg);
            boolean claimed = state.weeklyMilestoneClaimed;
            UiSurface.card(g, contentX + 8, listY, leftW - 16, mh, 0xDD221910,
                    ready ? 0xFFF4C95D : accent, UiSurface.RADIUS_ROW);
            g.drawString(font, "周常活跃礼 (" + doneW + "/" + reqW + ")  +" + cfg.weeklyMilestone.bonusXp + "XP +25券",
                    contentX + 14, listY + 5, 0xFFF4C95D, false);
            UiSurface.progressRail(g, contentX + 14, listY + 19, leftW - 116, 6,
                    doneW / (float) Math.max(1, reqW), 0xFFF4C95D);
            final int wmBtnY = listY + 16;
            drawActionBtn(g, contentX + leftW - 88, listY + 6, 74, 20,
                    claimed ? "已领" : (ready ? "领取活跃礼" : "待达成"),
                    ready ? 0xFFF4C95D : SRETheme.BORDER, ready, mx, my, () -> {
                        triggerPunchFx(contentX + leftW - 50, wmBtnY, 0xF4C95D);
                        BattlePassClientCache.claimWeeklyMilestone();
                    }, "完成每周活跃里程碑领取曜金券与额外经验");
            listY += mh + 6;
        }

        List<BattlePassPlayerState.QuestProgress> list = questSubTab == 0 ? state.dailyQuests
                : (questSubTab == 1 ? state.weeklyQuests : state.seasonQuests);
        int availH = (contentY + contentH - 18) - listY;
        int rowH = 36;
        int stride = rowH + 5;
        int perPage = Math.max(1, availH / stride);
        questScrollRow = Math.max(0, Math.min(Math.max(0, list.size() - perPage), questScrollRow));

        // 暗红线索丝线串联任务卡片
        if (list.size() >= 2) {
            BufferBuilder line = CinemaUiBridge.beginQuads(g);
            Matrix4f m = g.pose().last().pose();
            int lineX = contentX + 15;
            CinemaUiBridge.putStrokeSegment(line, m, lineX, listY + 12, lineX,
                    listY + Math.min(perPage, list.size()) * stride - 16, 1.4F, 0x88B8323A);
            CinemaUiBridge.finishBatch(line, false);
        }

        for (int i = 0; i < perPage; i++) {
            int idx = questScrollRow + i;
            if (idx >= list.size()) break;
            BattlePassPlayerState.QuestProgress q = list.get(idx);
            int ry = listY + i * stride;
            UiSurface.card(g, contentX + 22, ry, leftW - 30, rowH, SRETheme.CARD_BG,
                    q.completed ? 0x9948B87E : SRETheme.CARD_BORDER, UiSurface.RADIUS_ROW);
            CinemaUiBridge.drawDiamond(g, contentX + 15, ry + rowH / 2, 3, q.completed ? 0xFF6CD6A4 : 0xFFD03842);

            int barW = Math.min(100, Math.max(54, (leftW - 30) / 4));
            int barX = contentX + leftW - barW - 14;
            String frac = q.completed ? "结案" : (q.progress + "/" + q.target);
            g.drawString(font, frac, barX - font.width(frac) - 6, ry + 14, q.completed ? SRETheme.GREEN : SRETheme.IVORY, false);
            UiSurface.progressRail(g, barX, ry + 15, barW, 5, q.progress / (float) Math.max(1, q.target),
                    q.completed ? SRETheme.GREEN : accent);

            int textW = Math.max(70, barX - font.width(frac) - (contentX + 34));
            g.drawString(font, font.plainSubstrByWidth(q.title, textW), contentX + 28, ry + 4,
                    q.completed ? SRETheme.GREEN : 0xFFFFF4CC, false);
            g.drawString(font, font.plainSubstrByWidth(q.description, textW), contentX + 28, ry + 15, SRETheme.MUTED, false);
            String rw = "+" + q.rewardXp + "XP"
                    + (q.rewardVouchers > 0 ? (" +" + q.rewardVouchers + "券") : "")
                    + (q.rewardCoins > 0 ? (" +" + q.rewardCoins + "金") : "");
            g.drawString(font, font.plainSubstrByWidth(rw, textW), contentX + 28, ry + 25, 0xFFF4C95D, false);
        }
        String cd = questSubTab == 0 ? ("每日刷新剩余: " + untilMidnightText())
                : (questSubTab == 1 ? ("当前周期: " + state.weeklyKey) : "全赛季常驻累计");
        g.drawString(font, cd, contentX + 12, contentY + contentH - 13, SRETheme.MUTED, false);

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
                : ("今日已签 " + state.pactsUsedToday);
        g.drawString(font, "午夜火漆密约", x + 10, y + 8, 0xFFF4C95D, false);
        g.drawString(font, limTxt, x + w - font.width(limTxt) - 10, y + 8, SRETheme.MUTED, false);
        UiSurface.brassRailDivider(g, x + 8, y + 20, w - 16, border, 0.55F);

        if (hasPact) {
            // 展示已落印的生效密约
            CinemaSculptAssets.Art seal = state.activePactRisky
                    ? CinemaSculptAssets.Art.WAX_SEAL_CRIMSON
                    : CinemaSculptAssets.Art.WAX_SEAL_GOLD;
            CinemaSculptAssets.draw(g, seal, x + (w - 52) / 2, y + 30, 52, 52, 0xFFFFFFFF);
            g.drawCenteredString(font, "密约已落印 · 待下局核验", x + w / 2, y + 88,
                    state.activePactRisky ? 0xFFFF8C8C : 0xFFF4C95D);
            g.drawCenteredString(font, BattlePassSeasonConfig.pactChineseName(state.activePactObjective),
                    x + w / 2, y + 104, 0xFFFFF4CC);
            String desc = BattlePassSeasonConfig.pactDesc(state.activePactObjective);
            int dy = y + 120;
            for (var seq : font.split(Component.literal(desc), w - 24)) {
                g.drawCenteredString(font, seq, x + w / 2, dy, SRETheme.MUTED);
                dy += 11;
            }
            String rewardInfo = state.activePactRisky
                    ? ("猩红豪赌：XP x" + global.riskyPactXpMult + " + " + global.riskyPactVoucherBonus + "券 + " + global.riskyPactDrawBonus + "抽")
                    : ("金蜡稳健：XP x" + global.safePactXpMult + " + " + global.safePactVoucherBonus + "券 (失败无损)");
            g.drawCenteredString(font, font.plainSubstrByWidth(rewardInfo, w - 16), x + w / 2, dy + 8, 0xFF7AF0AD);
        } else {
            // 挑选 4 项密约目标
            int py = y + 26;
            for (int i = 0; i < BattlePassSeasonConfig.ALL_PACTS.size(); i++) {
                final int idx = i;
                String pid = BattlePassSeasonConfig.ALL_PACTS.get(i);
                boolean sel = selectedPactIdx == i;
                int bh = 28;
                boolean hov = !hasAnyModal() && mx >= x + 8 && mx < x + w - 8 && my >= py && my < py + bh;
                UiSurface.controlCard(g, x + 8, py, w - 16, bh, hov ? 0.9F : 0.0F, sel, true,
                        sel ? 0xFFF4C95D : SRETheme.BORDER, 1.0F);
                g.drawString(font, BattlePassSeasonConfig.pactChineseName(pid), x + 14, py + 4,
                        sel ? 0xFFFFF4CC : SRETheme.IVORY, false);
                g.drawString(font, font.plainSubstrByWidth(BattlePassSeasonConfig.pactDesc(pid), w - 28),
                        x + 14, py + 15, SRETheme.MUTED, false);
                if (!hasAnyModal()) {
                    hitBoxes.add(new HitBox(x + 8, py, w - 16, bh, () -> {
                        playClick();
                        selectedPactIdx = idx;
                    }, "选择此项作为下一场有效对局的高光挑战"));
                }
                py += bh + 4;
            }

            // 火漆档位切换：金蜡稳健 vs 猩红豪赌
            int tierY = py + 2;
            int halfW = (w - 20) / 2;
            drawActionBtn(g, x + 8, tierY, halfW, 20, "金蜡 " + global.safePactXpMult + "x +" + global.safePactVoucherBonus + "券",
                    !selectedPactRisky ? 0xFFF4C95D : SRETheme.BORDER, true, mx, my, () -> {
                        playClick();
                        selectedPactRisky = false;
                    }, "稳健密约：达成获倍率与曜金券，失败无损");
            drawActionBtn(g, x + 12 + halfW, tierY, halfW, 20, "猩红 " + global.riskyPactXpMult + "x +" + global.riskyPactVoucherBonus + "券",
                    selectedPactRisky ? 0xFFE05A5A : SRETheme.BORDER, true, mx, my, () -> {
                        playClick();
                        selectedPactRisky = true;
                    }, "豪赌密约：高额倍率与额外抽奖次数，挑战极限操作");

            boolean canSign = global.dailyPactLimit == 0 || state.pactsUsedToday < global.dailyPactLimit;
            drawActionBtn(g, x + 8, tierY + 24, w - 16, 22,
                    canSign ? (selectedPactRisky ? "落下猩红火漆 · 签契" : "落下金蜡火漆 · 签契") : "今日密约次数已用完",
                    canSign ? (selectedPactRisky ? 0xFFE05A5A : 0xFFF4C95D) : SRETheme.BORDER, canSign, mx, my, () -> {
                        String pid = BattlePassSeasonConfig.ALL_PACTS.get(selectedPactIdx % BattlePassSeasonConfig.ALL_PACTS.size());
                        triggerPunchFx(x + w * 0.5F, tierY + 35.0F, selectedPactRisky ? 0xE05A5A : 0xF4C95D);
                        BattlePassClientCache.signPact(pid, selectedPactRisky);
                    }, "签契后不影响局内数值平衡，下一场有效对局结算自动核验");
        }

        if (!state.lastPactSummary.isEmpty()) {
            g.drawString(font, font.plainSubstrByWidth("上局: " + state.lastPactSummary, w - 16),
                    x + 8, y + h - 14, SRETheme.MUTED, false);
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
        int gap = 8;
        int cardW = (contentW - gap * (cols - 1)) / cols;
        int cardH = 104;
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

                // 左侧物品图标簇（最多横排 3 个真实物品图标）
                int iconCount = Math.min(3, offer.rewards.size());
                for (int k = 0; k < iconCount; k++) {
                    PassRewardIconRenderer.drawIcon(g, font, offer.rewards.get(k), cx + 8 + k * 24, cy + 7, 22, true);
                }

                int textX = cx + 10 + iconCount * 24;
                int textW = Math.max(40, cx + cardW - textX - 8);
                g.drawString(font, font.plainSubstrByWidth(offer.name, textW), textX, cy + 8, 0xFFFFF4CC, false);
                g.drawString(font, font.plainSubstrByWidth(offer.description, textW), textX, cy + 20, SRETheme.MUTED, false);

                StringBuilder rwStr = new StringBuilder();
                for (PassReward rw : offer.rewards) {
                    if (!rwStr.isEmpty()) rwStr.append(" + ");
                    rwStr.append(PassRewardIconRenderer.friendlyName(rw, null));
                }
                g.drawString(font, font.plainSubstrByWidth("内含: " + rwStr, cardW - 16), cx + 8, cy + 36, 0xFF8BE5B5, false);

                List<String> tags = new ArrayList<>();
                if (offer.requireLevel > 0) tags.add("需Lv." + offer.requireLevel);
                if (offer.requirePremium) tags.add("需进阶轨");
                tags.add(offer.limitPerPlayer > 0 ? ("限购 " + bought + "/" + offer.limitPerPlayer) : "不限购");
                g.drawString(font, font.plainSubstrByWidth(String.join(" · ", tags), cardW - 16), cx + 8, cy + 52, SRETheme.GILT, false);

                String btnLabel = soldOut ? "已兑完"
                        : (!lvOk ? ("需 Lv." + offer.requireLevel)
                        : (!premOk ? "需解锁进阶轨"
                        : (!enough ? ("曜金券不足 (" + offer.costVouchers + ")")
                        : ("兑换 · " + offer.costVouchers + " 曜金券"))));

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
        UiSurface.statPlaque(g, font, contentX, y, cardW, 38,
                Component.literal("今日对局 XP"),
                state.dailyMatchXpEarned + (global.dailyMatchXpCap > 0 ? ("/" + global.dailyMatchXpCap) : "/不限"), accent);
        UiSurface.statPlaque(g, font, contentX + cardW + 6, y, cardW, 38,
                Component.literal("本周 MVP 曜金券"),
                state.weeklyMvpVouchersEarned + (global.weeklyMvpVoucherCap > 0 ? ("/" + global.weeklyMvpVoucherCap) : "/不限"), 0xFFF4C95D);
        UiSurface.statPlaque(g, font, contentX + (cardW + 6) * 2, y, cardW, 38,
                Component.literal("今日火漆密约"),
                state.pactsUsedToday + (global.dailyPactLimit > 0 ? ("/" + global.dailyPactLimit) : "/不限"), 0xFFE05A5A);
        UiSurface.statPlaque(g, font, contentX + (cardW + 6) * 3, y, cardW, 38,
                Component.literal("曜金券账户"),
                "余" + voucher.balance + " / 累" + voucher.totalEarned, 0xFF6CD6A4);

        int boxY = y + 44;
        int boxH = contentH - 46;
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
        int ty = boxY + 8;
        int maxW = contentW - 22;
        for (String line : lines) {
            for (var seq : font.split(Component.literal(line), maxW)) {
                if (ty + 11 > boxY + boxH - 6) break;
                g.drawString(font, seq, contentX + 11, ty, SRETheme.IVORY, false);
                ty += 11;
            }
            ty += 3;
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
            int mw = 420;
            int mh = 234;
            int mx0 = (width - mw) / 2;
            int my0 = (height - mh) / 2;
            UiSurface.obsidianPanel(g, mx0, my0, mw, mh, 0xFFE05A5A, 1.0F);

            BattlePassSeasonConfig.TierConfig tier = cfg.getTier(dossierLevel);
            List<PassReward> baseRewards = tier == null ? List.of() : (dossierPremium ? tier.premium : tier.free);

            g.drawCenteredString(font, "午夜机密案卷 · Lv." + dossierLevel + (dossierPremium ? " 进阶" : " 免费") + " 三选一拆封",
                    mx0 + mw / 2, my0 + 14, 0xFFF4C95D);

            StringBuilder baseTxt = new StringBuilder("100% 必得保底主奖：");
            for (int i = 0; i < baseRewards.size(); i++) {
                if (i > 0) baseTxt.append(" + ");
                baseTxt.append(PassRewardIconRenderer.friendlyName(baseRewards.get(i), null));
            }
            g.drawCenteredString(font, font.plainSubstrByWidth(baseTxt.toString(), mw - 24),
                    mx0 + mw / 2, my0 + 30, 0xFF8BE5B5);

            // 3 封滴蜡密封信封
            int envW = 114;
            int envH = 118;
            int envGap = 16;
            int startX = mx0 + (mw - (envW * 3 + envGap * 2)) / 2;
            int envY = my0 + 50;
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
                    CinemaSculptAssets.draw(g, seals[i], ex + (envW - 44) / 2, envY + 20, 44, 44, 0xFFFFFFFF);
                    g.drawCenteredString(font, envNames[i], ex + envW / 2, envY + 74, hov ? 0xFFFFF4CC : SRETheme.IVORY);
                    g.drawCenteredString(font, dossierWaitingServer ? "检票拆封中..." : "点击破蜡拆封",
                            ex + envW / 2, envY + 92, hov ? 0xFFF4C95D : SRETheme.MUTED);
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
                    g.drawCenteredString(font, isPicked ? "已拆获惊喜加码" : "擦肩而过",
                            ex + envW / 2, envY + 18, isPicked ? 0xFFF4C95D : SRETheme.MUTED);
                    g.drawCenteredString(font, font.plainSubstrByWidth(bonusLabel, envW - 12),
                            ex + envW / 2, envY + 52, isPicked ? 0xFF7AF0AD : 0xFFA69DB4);
                    if (isPicked && dossierReveal.mistCrit()) {
                        g.drawCenteredString(font, "迷雾暴击!", ex + envW / 2, envY + 78, 0xFFC882F5);
                        g.drawCenteredString(font, font.plainSubstrByWidth(dossierReveal.mistCritLabel(), envW - 10),
                                ex + envW / 2, envY + 92, 0xFFE3B8FF);
                    }
                }
            }

            if (dossierReveal != null) {
                g.drawCenteredString(font, font.plainSubstrByWidth("已全部入账：" + dossierReveal.baseSummary()
                        + " + " + dossierReveal.pickedBonusLabel(), mw - 24), mx0 + mw / 2, my0 + mh - 52, 0xFFFFF4CC);
                drawModalBtn(g, mx0 + (mw - 120) / 2, my0 + mh - 32, 120, 22, "收下并继续", 0xFFF4C95D, true, mx, my, () -> {
                    playClick();
                    dossierLevel = -1;
                    dossierReveal = null;
                });
            } else {
                drawModalBtn(g, mx0 + (mw - 100) / 2, my0 + mh - 32, 100, 22, "稍后再拆", SRETheme.BORDER, !dossierWaitingServer, mx, my, () -> {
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
                g.drawCenteredString(font, "解锁头等沙龙 · 进阶通行证", mx0 + mw / 2, my0 + 16, 0xFFF4C95D);
                g.drawCenteredString(font, "花费 " + cfg.premiumPriceVouchers + " 曜金券（当前余额 " + voucher.balance + "）",
                        mx0 + mw / 2, my0 + 38, SRETheme.IVORY);
                g.drawCenteredString(font, "解锁后立即补领 Lv.1~" + curLv + " 共 " + retroCount + " 级进阶车票",
                        mx0 + mw / 2, my0 + 56, 0xFF8BE5B5);
                g.drawCenteredString(font, "进阶轨打满共回血 " + totalPremVoucher + " 枚曜金券",
                        mx0 + mw / 2, my0 + 74, SRETheme.GILT);

                boolean enough = voucher.balance >= cfg.premiumPriceVouchers;
                drawModalBtn(g, mx0 + 34, my0 + mh - 36, 114, 22,
                        enough ? "确认解锁" : "曜金券不足", enough ? 0xFFF4C95D : SRETheme.BORDER, enough, mx, my, () -> {
                            triggerPunchFx(mx0 + mw * 0.5F, my0 + mh * 0.5F, 0xF4C95D);
                            confirmModalKey = null;
                            BattlePassClientCache.buyPremium();
                            LobbyLiveSyncBus.notifyAction("battle_pass", "已解锁本赛季进阶通行证", 0xFFF4C95D);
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
                g.drawCenteredString(font, offer.name, mx0 + mw / 2, my0 + 38, SRETheme.IVORY);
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
        int y = panelY + panelH - 30;
        UiSurface.brassRailDivider(g, contentX, y - 5, contentW, accent, 0.55F);

        int claimable = state.countClaimable(cfg);
        int rightX = contentX + contentW;

        int claimAllW = 112;
        rightX -= claimAllW;
        final int claimAllFxX = rightX + claimAllW / 2;
        drawActionBtn(g, rightX, y, claimAllW, 21,
                claimable > 0 ? ("一键检票 (" + claimable + ")") : "暂无可领车票",
                claimable > 0 ? 0xFFF4C95D : SRETheme.BORDER, claimable > 0, mx, my, () -> {
                    triggerPunchFx(claimAllFxX, y + 10.0F, 0xF4C95D);
                    BattlePassClientCache.claimAll();
                    LobbyLiveSyncBus.notifyAction("battle_pass", "已一键检票领取通行证奖励", 0xFFF4C95D);
                }, "一键领取全部已解锁的双轨车票、道岔支线礼、满级循环与周常活跃礼");

        if (activeTab == TAB_TRACK) {
            int visibleCols = visibleTrackCols();
            int totalCols = cfg.maxLevel + (cfg.overflow != null && cfg.overflow.enabled ? 1 : 0);
            int maxScroll = Math.max(0, totalCols - visibleCols);

            rightX -= 6; rightX -= 24;
            drawActionBtn(g, rightX, y, 24, 21, ">", accent, trackScrollCol < maxScroll, mx, my,
                    () -> { playClick(); trackScrollCol = Math.min(maxScroll, trackScrollCol + visibleCols); }, "向后翻页");
            rightX -= 4; rightX -= 24;
            drawActionBtn(g, rightX, y, 24, 21, "<", accent, trackScrollCol > 0, mx, my,
                    () -> { playClick(); trackScrollCol = Math.max(0, trackScrollCol - visibleCols); }, "向前翻页");
            rightX -= 6; rightX -= 62;
            drawActionBtn(g, rightX, y, 62, 21, "当前站", accent, true, mx, my,
                    () -> { playClick(); jumpToCurrentLevel(); }, "快速定位至当前通行证等级");
        }

        String hint = hoverFooterHint.isEmpty()
                ? "点击上方车厢快跳车段 · 滚轮翻阅车票 · 赛季末未领奖励自动邮寄列车邮箱"
                : hoverFooterHint;
        int maxHintW = Math.max(60, rightX - contentX - 10);
        g.drawString(font, font.plainSubstrByWidth(hint, maxHintW), contentX, y + 6,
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
        for (int i = 0; i < count; i++) {
            float angle = fxRng.nextFloat() * (float) (Math.PI * 2.0);
            float spd = 1.2F + fxRng.nextFloat() * 3.8F;
            sparks.add(new Spark(cx, cy, Mth.cos(angle) * spd, Mth.sin(angle) * spd - 0.8F,
                    18.0F + fxRng.nextFloat() * 14.0F, rgb));
        }
    }

    private void renderPunchFxAndSparks(GuiGraphics g) {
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
            s.x += s.vx;
            s.y += s.vy;
            s.vy += 0.12F;
            s.life += 1.0F;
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
