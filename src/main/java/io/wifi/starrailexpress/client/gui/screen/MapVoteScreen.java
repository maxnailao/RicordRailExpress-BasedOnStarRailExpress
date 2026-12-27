/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package io.wifi.starrailexpress.client.gui.screen;

import com.mojang.blaze3d.vertex.BufferBuilder;
import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.MapVotingComponent;
import io.wifi.starrailexpress.client.gui.MapLoadProgressClient;
import io.wifi.starrailexpress.client.gui.OpeningPresentationCoordinator;
import io.wifi.starrailexpress.client.gui.screen.maprotation.MapIntroDetail;
import io.wifi.starrailexpress.client.gui.screen.mapui.MapIntroClientCache;
import io.wifi.starrailexpress.client.gui.screen.mapui.MapUiGraphics;
import io.wifi.starrailexpress.client.ui.CinemaSculptAssets;
import io.wifi.starrailexpress.client.ui.ProceduralMapStage;
import io.wifi.starrailexpress.client.ui.RoleFlagRenderer;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import io.wifi.starrailexpress.content.vote.client.OpeningRolePassDrawer;
import io.wifi.starrailexpress.content.vote.client.VoteFlowFrame;
import io.wifi.starrailexpress.content.vote.client.VoteFlowTransition;
import io.wifi.starrailexpress.content.vote.client.VoteModePresentation;
import io.wifi.starrailexpress.index.TMMSounds;
import io.wifi.starrailexpress.network.MapDisplayInfo;
import io.wifi.starrailexpress.network.MapIntroRequestPayload;
import io.wifi.starrailexpress.network.MapIntroSyncPayload;
import io.wifi.starrailexpress.network.VoteForMapPayload;
import net.exmo.sre.loading.CinemaUiBridge;
import net.exmo.sre.loading.CinemaUiBridge.FrameClock;
import net.exmo.sre.loading.CinemaUiBridge.Spring;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

/**
 * <b>第二～三幕 V5 · 午夜丝绒车票牌桌 × 实时伸缩加权命运转盘 × 五节特快真实加载里程轨</b>。
 *
 * <p>
 * 彻底摆脱“靠天气壁纸撑场面”的旧套路，回归极致的纯 2D 实体把玩感与多人抽签戏剧张力：
 * <ul>
 * <li><b>牌桌实体硬卡车票</b>：5~6 张候选站台化作摊开在午夜丝绒桌上的实体硬卡车票——悬停弹簧浮起并随鼠标角度掠过
 * 烫金箔反光；<b>右键（或按 Tab）180° 真实横向翻面</b>查看老式铁道时刻表规则背面；<b>左键按住举印、松手砸下 12 瓣绯红火漆</b>，
 * 同时叮当叠起发光黄铜筹码，改票/他人投票时筹码划出抛物线飞落票面！</li>
 * <li><b>实时伸缩加权命运转盘</b>：牌桌正上方嵌入一只真实的黄铜加权转盘，每张地图的扇区弧度随全服真实抽签占比（{@code lotteryShare}）
 * 实时弹性伸缩；倒计时归零时<b>同一只转盘轰然降落居中高速狂转</b>，铜钉棘轮逐格减速“哒哒哒”压线定胜负！</li>
 * <li><b>慢图专属真实进度铁轨</b>：转盘吐票 → 双颚黄铜检票钳“咔嚓”咬口（带职业卡联名副印）→ 白金蒸汽掀幕 →
 * 5 节 Art-Deco 午夜特快沿 {@link MapLoadProgressClient} 驱动的真实 {@code 0%→100%} 发光里程高架桥驶向终点站拱门，
 * 动态看门狗确保慢图加载 60 秒+ 绝不提前强退，抵达 100% 瞬间暖金探照灯虹膜无缝融入 3D 世界运镜！</li>
 * </ul>
 * </p>
 */
public class MapVoteScreen extends Screen {
    private static final float ROULETTE_SPIN_SEC = 2.15F;
    private static final float TICKET_PUNCH_AT = 0.48F;
    private static final float TICKET_SEAL_AT = 0.84F;
    private static final float EXPRESS_CRUISE_AT = 1.48F;
    private static final long STALE_SAFETY_CLOSE_MS = 20_000L;
    private static final int INTRO_REQUEST_MAX_ATTEMPTS = 8;
    private static final long INTRO_REQUEST_RETRY_MS = 2_000L;

    /** 扇区与车票丝带专属古典高雅色板（按候选站索引分配，随机站恒定暗曜鎏金）。 */
    private static final int[] WEDGE_PALETTE = {
            0xFFC84B52, // 绯红天鹅绒
            0xFF4BA87A, // 祖母绿丝绒
            0xFF538FD4, // 午夜星蓝
            0xFFD99A3B, // 琥珀黄铜
            0xFF9E64C8, // 暮光紫晶
            0xFF49B2B8  // 青铜松石
    };

    private final ProceduralMapStage stage = new ProceduralMapStage();
    private final FrameClock clock = new FrameClock();
    private final Spring ticketSpring = new Spring(0.0F, 240.0F, 18.0F);
    private final Spring sealSpring = new Spring(0.0F, 330.0F, 17.0F);
    private final Spring clapperSpring = new Spring(0.0F, 420.0F, 16.0F);
    private final List<MapCard> cards = new ArrayList<>();
    private final List<FlyingChip> flyingChips = new ArrayList<>();
    private final List<FrozenWedge> frozenLotteryWedges = new ArrayList<>();

    private int focusIndex;
    private int hoveredCardIndex = -1;
    private String votedMapId;
    private String resultMapId;
    private long openedAt;
    private long resultStartedAt;
    private long stampSlamAt;
    private int maxSecondsSeen = 30;
    private float deckScroll;
    private float deckScrollTarget;

    // 左键按住举印蓄力交互（按地图 ID 绑定，翻面/重建/缩放自动取消防误投）
    private String holdingStampMapId;
    private float stampHoldCharge;

    // 实时加权转盘状态
    private float wheelAngleDeg;
    private float spinStartAngleDeg;
    private float spinTargetAngleDeg;
    private int lastPinIndex = -1;
    private boolean spinLockPlayed;
    private boolean punchSoundPlayed;
    private boolean hornSoundPlayed;

    // 真实地图加载平滑进度
    private float displayLoadProgress;

    private long lastIntroRequestAt;
    private int introRequestAttempts;

    public MapVoteScreen() {
        super(Component.translatable("gui.sre.map_vote.logo"));
    }

    public static Screen create() {
        return SREClientConfig.instance().useLegacyMapSelector ? new MapSelectorScreen() : new MapVoteScreen();
    }

    @Override
    protected void init() {
        if (openedAt == 0L) {
            openedAt = System.currentTimeMillis();
            if (resultMapId == null && !MapLoadProgressClient.isActive()) {
                MapLoadProgressClient.clear();
            }
        }
        cancelStampHold();
        String focusedId = focused() == null ? null : focused().id();
        rebuildCards();
        int restored = indexOf(resultMapId != null ? resultMapId : focusedId);
        focusIndex = Mth.clamp(restored >= 0 ? restored : focusIndex, 0, Math.max(0, cards.size() - 1));
        stage.setTarget(targetMapId(), targetInfo(), true);
        introRequestAttempts = 0;
        requestMapIntrosIfEmpty();
    }

    private boolean hasMissingIntros() {
        return cards.isEmpty() || MapIntroClientCache.getCandidateIds().stream()
                .anyMatch(id -> !"random".equals(id) && MapIntroClientCache.get(id) == null);
    }

    private void requestMapIntrosIfEmpty() {
        if (!hasMissingIntros() || introRequestAttempts >= INTRO_REQUEST_MAX_ATTEMPTS
                || MapIntroClientCache.isRefreshPending()) {
            return;
        }
        introRequestAttempts++;
        lastIntroRequestAt = System.currentTimeMillis();
        MapIntroClientCache.beginRefresh(false);
        ClientPlayNetworking.send(new MapIntroRequestPayload(false));
    }

    public void updateIntroFromPacket(MapIntroSyncPayload view) {
        if (view == null || view.isIgnored()) {
            return;
        }
        introRequestAttempts = 0;
        rebuildCards();
    }

    private void rebuildCards() {
        String focusedId = focused() == null ? null : focused().id();
        List<MapCard> old = new ArrayList<>(cards);
        cards.clear();
        int idx = 0;
        for (MapDisplayInfo info : MapIntroClientCache.candidates()) {
            MapCard card = new MapCard(info, pickWedgeColor(info.id(), idx));
            // 保留已翻面与已见票数状态，防止同步包造成闪烁
            for (MapCard prev : old) {
                if (prev.id().equals(info.id())) {
                    card.flipped = prev.flipped;
                    card.flipProgress = prev.flipProgress;
                    card.backScrollLine = prev.backScrollLine;
                    card.lastKnownVotes = prev.lastKnownVotes;
                    card.smoothShare = prev.smoothShare;
                    break;
                }
            }
            if (card.lastKnownVotes < 0) {
                card.lastKnownVotes = rawVoteCount(info.id());
            }
            cards.add(card);
            idx++;
        }
        if (holdingStampMapId != null) {
            int heldIdx = indexOf(holdingStampMapId);
            if (heldIdx < 0 || cards.get(heldIdx).flipped) {
                cancelStampHold();
            }
        }
        int restored = indexOf(focusedId);
        focusIndex = Mth.clamp(restored >= 0 ? restored : focusIndex, 0, Math.max(0, cards.size() - 1));
    }

    private void cancelStampHold() {
        holdingStampMapId = null;
        stampHoldCharge = 0.0F;
    }

    public void showResult(String mapId) {
        resultMapId = mapId;
        resultStartedAt = System.currentTimeMillis();
        cancelStampHold();
        spinLockPlayed = false;
        punchSoundPlayed = false;
        hornSoundPlayed = false;
        displayLoadProgress = Math.max(0.02F, MapLoadProgressClient.normalizedProgress());
        ticketSpring.snap(0.0F);
        sealSpring.snap(0.0F);

        int winIdx = indexOf(mapId);
        if (winIdx >= 0) {
            focusIndex = winIdx;
            stage.setTarget(mapId, cards.get(winIdx).info, false);
        } else {
            stage.setTarget(mapId, MapIntroClientCache.get(mapId), false);
        }

        // 开奖瞬间冻结候选顺序与份额快照：确保旋转绘制与停靠目标角完全一致，绝不漂移错站！
        frozenLotteryWedges.clear();
        for (MapCard c : cards) {
            frozenLotteryWedges.add(new FrozenWedge(c.id(), c.wedgeColor, Math.max(0.015F, c.smoothShare)));
        }
        int frozenWinIdx = frozenWedgeIndex(mapId);
        if (frozenWinIdx < 0 && mapId != null && !mapId.isBlank()) {
            frozenLotteryWedges.add(new FrozenWedge(mapId, pickWedgeColor(mapId, frozenLotteryWedges.size()), 0.25F));
            frozenWinIdx = frozenLotteryWedges.size() - 1;
        }

        // 计算让胜出站台的冻结加权扇区精准压线停在 12 点钟黄铜棘轮指针下的目标旋转角！
        float targetCenterDeg = frozenWedgeMidAngleDeg(frozenWinIdx);
        float pointerDeg = -90.0F;
        float delta = pointerDeg - (targetCenterDeg + wheelAngleDeg);
        while (delta < 0.0F) {
            delta += 360.0F;
        }
        // 转满 5 整圈后压线急停（略带随机偏移让压线更有悬念，但稳稳落在胜出扇区内部！）
        float wedgeSpan = Math.max(6.0F, frozenWedgeSpanDeg(frozenWinIdx));
        float safeOffset = ((System.nanoTime() % 100) / 100.0F - 0.5F) * Math.min(wedgeSpan * 0.58F, 24.0F);
        spinStartAngleDeg = wheelAngleDeg;
        spinTargetAngleDeg = wheelAngleDeg + 360.0F * 5.0F + delta + safeOffset;
        lastPinIndex = -1;
    }

    public boolean isShowingResult() {
        return resultMapId != null;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return !isShowingResult() && !OpeningRolePassDrawer.SHARED.isExpanded();
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // 全屏自绘 2D 午夜丝绒牌桌与发车舞台，禁止原版模糊遮罩
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        float dt = clock.tick();
        float safeDt = Mth.clamp(dt, 0.0F, 0.05F);

        // 实时推进每个候选站的弹性权重扇区 & 侦测全服他人投票触发飞筹码脉冲！
        updateSharesAndDetectMultiplayerVotes(safeDt);
        updateFlyingChips(safeDt);

        float resultSec = isShowingResult() ? (System.currentTimeMillis() - resultStartedAt) / 1000.0F : 0.0F;
        boolean inRouletteSpin = isShowingResult() && resultSec < ROULETTE_SPIN_SEC;
        float postSpinSec = isShowingResult() ? Math.max(0.0F, resultSec - ROULETTE_SPIN_SEC) : 0.0F;

        // 镜头微震（砸火漆 / 转盘压线锁停 / 车票落印）
        float shakeX = 0.0F, shakeY = 0.0F;
        if (CinemaUiBridge.motionEnabled()) {
            float slamAge = stampSlamAt > 0L ? (System.currentTimeMillis() - stampSlamAt) / 1000.0F : 9.0F;
            if (slamAge >= 0.0F && slamAge < 0.22F) {
                float mag = (1.0F - slamAge / 0.22F) * 2.8F;
                shakeY += Mth.sin(slamAge * 72.0F) * mag;
            }
            if (isShowingResult() && postSpinSec >= 0.0F && postSpinSec < 0.26F) {
                float mag = (1.0F - postSpinSec / 0.26F) * 3.6F;
                shakeX += Mth.sin(postSpinSec * 92.0F) * mag;
                shakeY += Mth.cos(postSpinSec * 84.0F) * mag * 0.6F;
            }
        }

        g.pose().pushPose();
        g.pose().translate(shakeX, shakeY, 0.0F);

        // 1. 底幕：第二幕为午夜丝绒头等牌桌；第三幕发车巡航时平滑显化胜出地图的准确氛围舞台（绝不误变水图！）
        float scenicBlend = isShowingResult() ? SRETheme.easeInOutCubic(Mth.clamp((postSpinSec - 0.80F) / 0.70F, 0.0F, 1.0F)) : 0.0F;
        if (scenicBlend < 0.99F) {
            renderVelvetSalonTable(g, 1.0F - scenicBlend * 0.65F);
        }
        if (scenicBlend > 0.02F) {
            float normMx = width > 0 ? ((mouseX / (float) width) * 2.0F - 1.0F) : 0.0F;
            float normMy = height > 0 ? ((mouseY / (float) height) * 2.0F - 1.0F) : 0.0F;
            stage.setTarget(resultMapId, MapIntroClientCache.get(resultMapId), false);
            stage.update(safeDt, normMx, normMy, 2.2F);
            stage.renderStage(g, width, height, 0.64F, scenicBlend);
        }

        super.render(g, mouseX, mouseY, partialTick);

        VoteFlowFrame.Bounds board = VoteFlowFrame.layout(width, height);
        int rem = remainingSeconds();
        if (rem > maxSecondsSeen) {
            maxSecondsSeen = rem;
        }

        float drawerCover = OpeningRolePassDrawer.SHARED.expandedAlpha();
        boolean hideUnderDrawer = !isShowingResult() && drawerCover >= 0.96F;

        // 2. 顶部进度与怀表（展开职业卡选择界面时自动让位防穿字；发车巡航后温柔淡出）
        float headerFade = isShowingResult()
                ? (1.0F - SRETheme.easeOutCubic(Mth.clamp((postSpinSec - 1.15F) / 0.45F, 0.0F, 1.0F)))
                : 1.0F;
        if (!hideUnderDrawer && headerFade > 0.04F) {
            VoteFlowFrame.renderProgress(g, font, board, isShowingResult() ? 2 : 1, modeName(),
                    isShowingResult() ? -1 : rem, maxSecondsSeen);
        }

        // 3. 第二幕牌桌：5~6 张可悬浮、可右键 180° 翻面、可砸火漆飞筹码的实体硬卡车票！
        float tableVis = isShowingResult()
                ? (1.0F - SRETheme.easeOutCubic(Mth.clamp(resultSec / 0.42F, 0.0F, 1.0F)))
                : SRETheme.easeOutCubic(Mth.clamp((System.currentTimeMillis() - openedAt) / 360.0F, 0.0F, 1.0F));
        if (!hideUnderDrawer && tableVis > 0.02F) {
            renderVelvetTicketTable(g, board, mouseX, mouseY, safeDt, tableVis);
        }

        // 4. 实时伸缩加权命运转盘（第二幕嵌在牌桌正上方，第三幕轰然放大降落居中高速开奖！）
        float wheelDropT = isShowingResult()
                ? SRETheme.easeInOutCubic(Mth.clamp(resultSec / 0.48F, 0.0F, 1.0F))
                : 0.0F;
        float wheelExitT = isShowingResult()
                ? SRETheme.easeInOutCubic(Mth.clamp((postSpinSec - 0.08F) / 0.42F, 0.0F, 1.0F))
                : 0.0F;
        if (!hideUnderDrawer && wheelExitT < 0.99F && (!cards.isEmpty() || !frozenLotteryWedges.isEmpty())) {
            renderWeightedDestinyRoulette(g, board, safeDt, resultSec, inRouletteSpin, wheelDropT, 1.0F - wheelExitT);
        }

        // 5. 飞抛黄铜筹码粒子（本人改票 + 全服他人实时投票飞入！）
        if (!hideUnderDrawer) {
            renderFlyingChips(g);
        }

        // 6. 按住左键时跟随光标举起的实体黄铜火漆印柄
        if (holdingStampMapId != null && !isShowingResult() && !OpeningRolePassDrawer.SHARED.isExpanded()) {
            stampHoldCharge = Math.min(1.0F, stampHoldCharge + safeDt * 3.2F);
            renderHeldStampCursor(g, mouseX, mouseY, stampHoldCharge);
        } else {
            stampHoldCharge = 0.0F;
        }

        // 7. 第三幕：吐票 + 职业卡联名副印 + 双颚检票钳咬口 + 蒸汽掀幕 + 五节特快真实 0%→100% 里程进度轨！
        if (isShowingResult() && !inRouletteSpin) {
            renderDepartureAndProgressTrack(g, safeDt, postSpinSec);
        }

        g.pose().popPose();

        // 8. 贯通第一至三幕的左下角黄铜检票职业卡暗匣（第三幕保持「终检窗口」直至发车封箱！）
        List<SRERole> ctxRoles = focused() != null ? focused().specialRoles : List.of();
        OpeningRolePassDrawer.SHARED.render(g, font, width, height, mouseX, mouseY, safeDt,
                OpeningRolePassDrawer.doesModeSupportCards(rawPresetMode()), isShowingResult(), ctxRoles,
                isShowingResult() ? -1 : rem);

        VoteFlowTransition.render(g, width, height);
    }

    // ══════════════════════════════════════════════════════════════════
    // 1. 午夜头等丝绒牌桌表面（克制高级，零廉价壁纸干扰）
    // ══════════════════════════════════════════════════════════════════

    private void renderVelvetSalonTable(GuiGraphics g, float alpha) {
        g.fillGradient(0, 0, width, height,
                SRETheme.withAlpha(0xFF0C0E16, alpha),
                SRETheme.withAlpha(0xFF06070B, alpha));

        // 牌桌正上方头等车厢台灯暖金光池
        CinemaUiBridge.fillRadialGlow(g, width * 0.5F, height * 0.42F, width * 0.52F, height * 0.48F,
                SRETheme.withAlpha(0xFFE6B763, 0.14F * alpha), 0x00E6B763, true);
        // 桌面四周优雅的丝绒内嵌双黄铜镶边
        int inset = Math.max(8, Math.min(18, width / 44));
        int brassDim = SRETheme.withAlpha(SRETheme.BRONZE, 0.34F * alpha);
        int brassLine = SRETheme.withAlpha(SRETheme.GOLD, 0.22F * alpha);
        g.renderOutline(inset, inset, width - inset * 2, height - inset * 2, brassDim);
        g.renderOutline(inset + 3, inset + 3, width - (inset + 3) * 2, height - (inset + 3) * 2, brassLine);

        // 漂浮的微弱午夜金尘
        if (CinemaUiBridge.fast()) return;
        float t = CinemaUiBridge.motionEnabled() ? CinemaUiBridge.continuousSeconds() : 0.0F;
        BufferBuilder dust = CinemaUiBridge.beginQuads(g);
        Matrix4f m = g.pose().last().pose();
        for (int i = 0, count = Math.round(20 * clock.densityScale()); i < count; i++) {
            float seed = i * 0.6180339F;
            float px = ((seed * 17.3F + t * 0.014F) % 1.0F) * width;
            float py = ((seed * 13.7F + Mth.sin(t * 0.55F + i) * 0.015F) % 1.0F) * height;
            CinemaUiBridge.putDiamond(dust, m, px, py, 1.1F + (i % 2) * 0.5F,
                    SRETheme.withAlpha(SRETheme.GILT, (0.14F + (i % 4) * 0.05F) * alpha));
        }
        CinemaUiBridge.finishBatch(dust, true);
        CinemaUiBridge.drawCinemaVignette(g, width, height, 0.72F * alpha);
    }

    // ══════════════════════════════════════════════════════════════════
    // 2. 实时伸缩黄铜加权命运转盘（第二幕悬浮于顶中 → 第三幕放大降落开奖！）
    // ══════════════════════════════════════════════════════════════════

    private float dockRouletteRadius() {
        return height < 280 ? Mth.clamp(height * 0.105F, 22.0F, 34.0F)
                : Mth.clamp(height * 0.145F, 36.0F, 58.0F);
    }

    private int visibleCardCapacity() {
        return width >= 660 ? 6 : (width >= 500 ? 5 : 3);
    }

    private void renderWeightedDestinyRoulette(GuiGraphics g, VoteFlowFrame.Bounds board, float dt,
                                               float resultSec, boolean inSpin, float dropT, float alpha) {
        if (alpha <= 0.02F) {
            return;
        }
        int topSafeY = board.y() + (height < 280 ? 36 : 44);
        float dockR = dockRouletteRadius();
        float dockCx = width * 0.5F;
        float dockCy = topSafeY + dockR + (height < 280 ? 3.0F : 6.0F);

        float centerR = Mth.clamp(Math.min(width, height) * 0.28F, 56.0F, 118.0F);
        float centerCx = width * 0.5F;
        float centerCy = height * 0.50F;

        float r = Mth.lerp(dropT, dockR, centerR);
        float cx = Mth.lerp(dropT, dockCx, centerCx);
        float cy = Mth.lerp(dropT, dockCy, centerCy);

        // 推进旋转角度（投票浏览期极慢呼吸自转；开奖期 5 圈四次方减速精准压线停在胜出扇区！）
        if (inSpin) {
            float u = Mth.clamp(resultSec / ROULETTE_SPIN_SEC, 0.0F, 1.0F);
            float ease = 1.0F - (float) Math.pow(1.0F - u, 4.0F);
            wheelAngleDeg = Mth.lerp(ease, spinStartAngleDeg, spinTargetAngleDeg);
            // 侦测铜钉划过 12 点钟黄铜指针 → 触发清脆棘轮“哒哒哒”音效与指针弹跳！
            int curPin = Math.floorDiv(Math.round(wheelAngleDeg), 24);
            if (curPin != lastPinIndex) {
                lastPinIndex = curPin;
                clapperSpring.snap(-18.0F);
                playClick(1.36F - u * 0.46F);
            }
            if (u >= 0.985F && !spinLockPlayed) {
                spinLockPlayed = true;
                playClick(0.84F);
            }
        } else if (!isShowingResult() && CinemaUiBridge.motionEnabled()) {
            wheelAngleDeg = (wheelAngleDeg + dt * 9.5F) % 360.0F;
        }

        // 转盘背后光晕
        CinemaUiBridge.fillRadialGlow(g, cx, cy, r * 1.48F, r * 1.42F,
                SRETheme.withAlpha(inSpin ? SRETheme.GILT : SRETheme.GOLD, (inSpin ? 0.36F : 0.18F) * alpha),
                0x00D9A441, true);

        // 1. 绘制加权扇区：投票期随实时票数弹性伸缩，开奖期严格读取冻结快照杜绝落点偏移！
        BufferBuilder wheel = CinemaUiBridge.beginQuads(g);
        Matrix4f m = g.pose().last().pose();
        float innerR = r * 0.28F;
        float curAngle = wheelAngleDeg;
        boolean useFrozen = isShowingResult() && !frozenLotteryWedges.isEmpty();
        int wedgeCount = useFrozen ? frozenLotteryWedges.size() : cards.size();
        float totalShare = 0.0F;
        for (int i = 0; i < wedgeCount; i++) {
            totalShare += useFrozen
                    ? Math.max(0.015F, frozenLotteryWedges.get(i).share)
                    : Math.max(0.015F, cards.get(i).smoothShare);
        }

        int winIdx = useFrozen ? frozenWedgeIndex(resultMapId) : (isShowingResult() ? indexOf(resultMapId) : -1);
        for (int i = 0; i < wedgeCount; i++) {
            float share = useFrozen
                    ? Math.max(0.015F, frozenLotteryWedges.get(i).share)
                    : Math.max(0.015F, cards.get(i).smoothShare);
            int wedgeColor = useFrozen ? frozenLotteryWedges.get(i).color : cards.get(i).wedgeColor;
            float frac = share / Math.max(0.01F, totalShare);
            float sweep = frac * 360.0F;
            boolean isFocusOrWin = isShowingResult() ? (i == winIdx) : (i == focusIndex || i == hoveredCardIndex);
            float sectorR = r - 3.0F + (isFocusOrWin ? 3.0F : 0.0F);
            int fillCol = isFocusOrWin
                    ? SRETheme.blendColors(wedgeColor, SRETheme.GILT, 0.28F)
                    : SRETheme.blendColors(wedgeColor, 0xFF141118, 0.34F);
            CinemaUiBridge.putArc(wheel, m, cx, cy, innerR, sectorR, curAngle, Math.max(2.0F, sweep - 1.2F),
                    SRETheme.withAlpha(fillCol, (isFocusOrWin ? 0.94F : 0.78F) * alpha), Math.max(6, Math.round(sweep / 6.0F)));

            // 扇区分界黄铜辐条与边缘铜钉
            float rad = curAngle * Mth.DEG_TO_RAD;
            float cos = Mth.cos(rad), sin = Mth.sin(rad);
            CinemaUiBridge.putStrokeSegment(wheel, m, cx + cos * innerR, cy + sin * innerR,
                    cx + cos * (r - 1.0F), cy + sin * (r - 1.0F), 1.3F, SRETheme.withAlpha(SRETheme.GILT, 0.85F * alpha));
            CinemaUiBridge.putDiamond(wheel, m, cx + cos * (r - 2.0F), cy + sin * (r - 2.0F),
                    dropT > 0.4F ? 2.6F : 1.7F, SRETheme.withAlpha(SRETheme.IVORY, alpha));
            curAngle += sweep;
        }

        // 外围重型黄铜表圈与中心轴承
        CinemaUiBridge.putRing(wheel, m, cx, cy, r - 2.2F, r + 2.2F, SRETheme.withAlpha(SRETheme.GOLD, alpha), 56);
        CinemaUiBridge.putRing(wheel, m, cx, cy, r + 2.2F, r + 3.4F, SRETheme.withAlpha(SRETheme.GILT, 0.80F * alpha), 56);
        CinemaUiBridge.putRing(wheel, m, cx, cy, 0.0F, innerR, SRETheme.withAlpha(0xFF120F17, 0.96F * alpha), 32);
        CinemaUiBridge.putRing(wheel, m, cx, cy, innerR - 1.8F, innerR + 1.0F, SRETheme.withAlpha(SRETheme.GILT, alpha), 32);
        CinemaUiBridge.finishBatch(wheel, false);

        // 中心命运纹章或开奖期大字提示
        int centerCrest = Math.round(innerR * 1.45F);
        CinemaSculptAssets.draw(g, CinemaSculptAssets.Art.MAP_CREST_RANDOM,
                Math.round(cx - centerCrest * 0.5F), Math.round(cy - centerCrest * 0.5F),
                centerCrest, centerCrest, SRETheme.withAlpha(0xFFFFFFFF, alpha));

        // 2. 顶部 12 点钟黄铜棘轮拨片指针（过钉时物理弹跳！）
        float clapDeg = CinemaUiBridge.motionEnabled() ? clapperSpring.step(0.0F, dt) : 0.0F;
        var pose = g.pose();
        pose.pushPose();
        pose.translate(cx, cy - r - 4.0F, 0.0F);
        pose.mulPose(new Quaternionf().rotationZ(clapDeg * Mth.DEG_TO_RAD));
        BufferBuilder ptr = CinemaUiBridge.beginTriangles(g);
        Matrix4f pm = pose.last().pose();
        int pGold = SRETheme.withAlpha(SRETheme.GILT, alpha);
        int pRed = SRETheme.withAlpha(SRETheme.SIGNAL, alpha);
        CinemaUiBridge.putTriangle(ptr, pm, -6.5F, -4.0F, pGold, 6.5F, -4.0F, pGold, 0.0F, 14.0F, pRed);
        CinemaUiBridge.finishBatch(ptr, false);
        pose.popPose();

        // 3. 转盘左右两侧简洁信息标（绝不挤到卡片上！）
        if (dropT < 0.25F) {
            float labelA = (1.0F - dropT / 0.25F) * alpha;
            MapCard target = hoveredCardIndex >= 0 && hoveredCardIndex < cards.size()
                    ? cards.get(hoveredCardIndex) : focused();
            if (target != null && width >= 480) {
                int rightX = Math.round(cx + r + 16.0F);
                int maxW = Math.max(60, board.x() + board.w() - rightX - 8);
                int pct = Math.round(lotteryShare(target.id()) * 100);
                g.drawString(font, MapUiGraphics.clip(font, "实时加权转盘 - " + target.name(), maxW),
                        rightX, Math.round(cy - 10.0F), SRETheme.withAlpha(SRETheme.GILT, labelA), false);
                g.drawString(font, MapUiGraphics.clip(font, "当前抽中概率 " + pct + "% (" + displayVoteText(target.id()) + ")", maxW),
                        rightX, Math.round(cy + 4.0F), SRETheme.withAlpha(SRETheme.BODY, labelA), false);

                int leftRightEdge = Math.round(cx - r - 16.0F);
                int leftMaxW = Math.max(60, leftRightEdge - board.x() - 8);
                String guide1 = "左键按住盖印投票";
                String guide2 = "右键车票翻面查规则";
                g.drawString(font, MapUiGraphics.clip(font, guide1, leftMaxW),
                        Math.max(board.x() + 6, leftRightEdge - font.width(guide1)),
                        Math.round(cy - 10.0F), SRETheme.withAlpha(SRETheme.IVORY, labelA), false);
                g.drawString(font, MapUiGraphics.clip(font, guide2, leftMaxW),
                        Math.max(board.x() + 6, leftRightEdge - font.width(guide2)),
                        Math.round(cy + 4.0F), SRETheme.withAlpha(SRETheme.GOLD_DIM, labelA), false);
            }
        } else {
            // 开奖旋转期底部悬念文字
            String spinTitle = inSpin ? "命运转盘加权抽取中..." : ("已锁站: " + resultName());
            g.drawCenteredString(font, spinTitle, Math.round(cx), Math.round(cy + r + 16.0F),
                    SRETheme.withAlpha(SRETheme.GILT, alpha));
        }
    }

    // ══════════════════════════════════════════════════════════════════
    // 3. 午夜丝绒桌面：5~6 张可把玩、可右键 180° 翻面、可砸火漆的实体硬卡车票！
    // ══════════════════════════════════════════════════════════════════

    private void renderVelvetTicketTable(GuiGraphics g, VoteFlowFrame.Bounds board,
                                         int mouseX, int mouseY, float dt, float alpha) {
        if (cards.isEmpty()) {
            g.drawCenteredString(font, Component.translatable("gui.sre.map_vote.empty"),
                    width / 2, height / 2, SRETheme.withAlpha(SRETheme.MUTED, alpha));
            return;
        }
        int topSafeY = board.y() + (height < 280 ? 36 : 44);
        float dockR = dockRouletteRadius();
        int tableTop = Math.round(topSafeY + dockR * 2.0F + (height < 280 ? 10.0F : 20.0F));
        // 底部严格留足空间给左下角黄铜职业卡暗匣，小窗口同步压缩杜绝越界！
        int bottomReserve = height < 280 ? 52 : 64;
        int tableBottom = Math.max(tableTop + 68, height - bottomReserve);
        int tableH = Math.max(68, tableBottom - tableTop);

        int maxVisible = visibleCardCapacity();
        int count = cards.size();
        int shownCount = Math.min(count, maxVisible);
        int gap = width >= 620 ? 10 : 6;
        int availW = Math.max(240, board.w() - 16);
        int cardW = Mth.clamp((availW - gap * Math.max(0, shownCount - 1)) / Math.max(1, shownCount), 84, 134);
        int cardH = Mth.clamp(tableH - (height < 280 ? 6 : 12), Math.min(66, tableH), 156);

        float maxScroll = Math.max(0.0F, count - shownCount);
        deckScrollTarget = Mth.clamp(deckScrollTarget, 0.0F, maxScroll);
        deckScroll = SRETheme.approach(deckScroll, deckScrollTarget, dt, 14.0F);

        int totalRowW = shownCount * cardW + Math.max(0, shownCount - 1) * gap;
        float rowLeft = width * 0.5F - totalRowW * 0.5F;
        int baseCardY = tableTop + Math.max(4, (tableH - cardH) / 2) + Math.round((1.0F - alpha) * 32.0F);

        boolean drawerOpen = OpeningRolePassDrawer.SHARED.isExpanded();
        hoveredCardIndex = -1;

        // 先计算每张车票的屏幕中心并命中检测
        for (int i = 0; i < count; i++) {
            float rel = i - deckScroll;
            MapCard card = cards.get(i);
            card.visible = rel >= -0.45F && rel <= shownCount - 0.55F;
            if (!card.visible) {
                continue;
            }
            float fanU = rel - (shownCount - 1) * 0.5F;
            float cx = rowLeft + rel * (cardW + gap) + cardW * 0.5F;
            float cy = baseCardY + cardH * 0.5F + fanU * fanU * 2.8F;
            card.cx = cx;
            card.cy = cy;
            card.w = cardW;
            card.h = cardH;
            if (!drawerOpen && Math.abs(mouseX - cx) <= cardW * 0.50F && Math.abs(mouseY - cy) <= cardH * 0.54F) {
                hoveredCardIndex = i;
            }
        }
        if (hoveredCardIndex >= 0 && hoveredCardIndex != focusIndex && holdingStampMapId == null) {
            focusIndex = hoveredCardIndex;
        }

        // 先画未悬停牌，flush 后以更高 Z 平面画悬停牌，保证浮起车票绝不透底字！
        float t = CinemaUiBridge.motionEnabled() ? CinemaUiBridge.continuousSeconds() : 0.0F;
        for (int pass = 0; pass < 2; pass++) {
            if (pass == 1) {
                g.flush();
            }
            for (int i = 0; i < count; i++) {
                MapCard card = cards.get(i);
                if (!card.visible) {
                    continue;
                }
                boolean isHov = (i == hoveredCardIndex);
                if ((pass == 0 && isHov) || (pass == 1 && !isHov)) {
                    continue;
                }
                float rel = i - deckScroll;
                float fanU = rel - (shownCount - 1) * 0.5F;
                float hv = CinemaUiBridge.motionEnabled()
                        ? card.hoverSpring.step(isHov ? 1.0F : 0.0F, dt)
                        : (isHov ? 1.0F : 0.0F);
                float flipVal = CinemaUiBridge.motionEnabled()
                        ? card.flipSpring.step(card.flipped ? 1.0F : 0.0F, dt)
                        : (card.flipped ? 1.0F : 0.0F);
                card.flipProgress = flipVal;

                // 悬停时左右邻牌温柔让位
                float pushX = 0.0F;
                if (hoveredCardIndex >= 0 && hoveredCardIndex != i) {
                    pushX = (i < hoveredCardIndex ? -6.0F : 6.0F);
                }
                float drawCx = card.cx + pushX;
                float drawCy = card.cy - hv * 11.0F;
                float tiltDeg = fanU * 2.1F * (1.0F - hv * 0.90F);
                float scale = 1.0F + hv * 0.055F;

                renderSinglePhysicalTicket(g, card, i, drawCx, drawCy, isHov ? 30.0F : 0.0F,
                        cardW * scale, cardH * scale, tiltDeg, hv, flipVal, mouseX, mouseY, t, alpha);
            }
        }
        g.flush();

        // 超过一页时的左右翻页铜箭
        if (maxScroll > 0.05F) {
            int arrowY = baseCardY + cardH / 2 - 8;
            g.drawString(font, "<", Math.max(8, Math.round(rowLeft) - 14), arrowY,
                    SRETheme.withAlpha(deckScroll > 0.05F ? SRETheme.GILT : SRETheme.MUTED, alpha), false);
            g.drawString(font, ">", Math.min(width - 14, Math.round(rowLeft + totalRowW) + 8), arrowY,
                    SRETheme.withAlpha(deckScroll < maxScroll - 0.05F ? SRETheme.GILT : SRETheme.MUTED, alpha), false);
        }

        // 右下角与职业卡暗匣对称的轻量提示条（展示当前悬停站专属职业与快捷键，严格避开左下角！）
        MapCard active = hoveredCardIndex >= 0 && hoveredCardIndex < cards.size() ? cards.get(hoveredCardIndex) : focused();
        if (active != null && width >= 460) {
            String note = active.specialRoles.isEmpty()
                    ? ("已聚焦: " + active.name() + "  |  右键翻面看规则  |  左键盖印投票")
                    : ("本站专属职业: " + joinRoleNames(active.specialRoles) + "  (按 C 暗匣一键选职)");
            int availRight = Math.max(120, width - 210);
            String clipped = MapUiGraphics.clip(font, note, availRight);
            g.drawString(font, clipped, width - 16 - font.width(clipped), height - 22,
                    SRETheme.withAlpha(active.specialRoles.isEmpty() ? SRETheme.MUTED : SRETheme.GILT, alpha), false);
        }
    }

    /** 绘制单张实体硬卡车票：支持真实 180° 水平翻面（正面极简票面 / 背面老式铁道时刻表规则）+ 动态烫金扫光 + 叠放黄铜筹码！ */
    private void renderSinglePhysicalTicket(GuiGraphics g, MapCard card, int index,
                                            float cx, float cy, float cardZ, float w, float h, float tiltDeg,
                                            float hover, float flipVal, int mouseX, int mouseY,
                                            float t, float alpha) {
        boolean voted = card.id().equals(votedMapId);
        boolean backSide = flipVal > 0.5F;
        // 真实 180° 横向翻转投影：0→0.5 从 1 压到 0，0.5→1 从 0 展回 1
        float flipCos = Math.abs(Mth.cos(flipVal * Mth.PI));
        float scaleX = Math.max(0.03F, flipCos);

        var pose = g.pose();
        pose.pushPose();
        try {
            pose.translate(cx, cy, cardZ);
            if (Math.abs(tiltDeg) > 0.02F && CinemaUiBridge.motionEnabled()) {
                pose.mulPose(new Quaternionf().rotationZ(tiltDeg * Mth.DEG_TO_RAD));
            }
            pose.scale(scaleX, 1.0F, 1.0F);

            int x = Math.round(-w * 0.5F);
            int y = Math.round(-h * 0.5F);
            int iw = Math.max(48, Math.round(w));
            int ih = Math.max(64, Math.round(h));

            // 背后柔影与丝带色光晕 + 实底硬卡遮罩（杜绝相邻牌文字穿透）
            if (hover > 0.06F || voted) {
                CinemaUiBridge.fillRadialGlow(g, 0, 0, w * 0.66F, h * 0.64F,
                        SRETheme.withAlpha(voted ? SRETheme.GILT : card.wedgeColor, (voted ? 0.30F : 0.24F * hover) * alpha),
                        card.wedgeColor & 0x00FFFFFF, true);
            }
            g.fill(x + 3, y + 4, x + iw + 3, y + ih + 4, SRETheme.withAlpha(0xFF040307, 0.55F * alpha));
            g.fillGradient(x + 1, y + 1, x + iw - 1, y + ih - 1,
                    SRETheme.withAlpha(0xFF15121B, alpha), SRETheme.withAlpha(0xFF0A0910, alpha));

            int borderCol = voted ? SRETheme.GILT
                    : (hover > 0.15F ? SRETheme.blendColors(card.wedgeColor, SRETheme.GILT, 0.50F) : SRETheme.BORDER);
            UiSurface.obsidianPanel(g, x, y, iw, ih, borderCol, (card.info.canSelect() ? 0.96F : 0.72F) * alpha);

            // 顶部与转盘扇区同色的识别丝带（一眼建立“车票 ↔ 转盘扇区”的强视觉关联！）
            g.fillGradient(x + 3, y + 3, x + iw - 3, y + 8,
                    SRETheme.withAlpha(card.wedgeColor, alpha),
                    SRETheme.withAlpha(SRETheme.blendColors(card.wedgeColor, SRETheme.GILT, 0.40F), alpha));

            // 鼠标角度响应的 2D 烫金箔扫光（仅悬停且未翻转卡顿时触发）
            if (hover > 0.12F && scaleX > 0.45F && CinemaUiBridge.motionEnabled()) {
                float relX = Mth.clamp((mouseX - cx) / Math.max(20.0F, w * 0.5F), -1.0F, 1.0F);
                float gx = x + iw * (0.5F + relX * 0.42F);
                BufferBuilder glint = CinemaUiBridge.beginQuads(g);
                Matrix4f gm = pose.last().pose();
                int c0 = SRETheme.withAlpha(0xFFFFF2C8, 0.22F * hover * alpha);
                int c1 = 0x00FFF2C8;
                CinemaUiBridge.putQuad(glint, gm, gx - 16, y + 8, c1, gx, y + 8, c0,
                        gx - 18, y + ih - 4, c0, gx - 34, y + ih - 4, c1);
                CinemaUiBridge.finishBatch(glint, true);
            }

            if (backSide) {
                renderTicketBackDossier(g, card, x, y, iw, ih, alpha);
            } else {
                renderTicketFrontFace(g, card, index, x, y, iw, ih, voted, hover, alpha);
            }
        } finally {
            pose.popPose();
        }
    }

    private void renderTicketFrontFace(GuiGraphics g, MapCard card, int index, int x, int y, int w, int h,
                                       boolean voted, float hover, float alpha) {
        ProceduralMapStage.StageTheme th = ProceduralMapStage.themeFor(card.id(), card.info);
        int pct = Math.round(lotteryShare(card.id()) * 100);
        int votes = rawVoteCount(card.id());

        // 票号与右上翻面折角标
        g.drawString(font, String.format("NO.%02d", index + 1), x + 7, y + 12,
                SRETheme.withAlpha(SRETheme.GOLD_DIM, alpha), false);
        g.drawString(font, "[翻]", x + w - 24, y + 12,
                SRETheme.withAlpha(hover > 0.2F ? SRETheme.GILT : SRETheme.MUTED, alpha), false);

        // 中上部：精致迷你车站纹章（紧凑高度自动缩放，保证站名与底部筹码绝不挤压）
        int footY = y + h - (h < 92 ? 19 : 24);
        int crestSize = h < 92 ? 18 : Mth.clamp(h / 4, 22, 34);
        int crestY = y + (h < 92 ? 21 : 23);
        if (crestY + crestSize + 24 <= footY) {
            CinemaSculptAssets.draw(g, th.kind().crest, -crestSize / 2, crestY, crestSize, crestSize,
                    SRETheme.withAlpha(0xFFFFFFFF, alpha));
        }

        // 站名（清晰截断居中，绝不溢出）
        int nameY = (crestY + crestSize + 24 <= footY) ? (crestY + crestSize + 4) : (y + 24);
        String name = MapUiGraphics.clip(font, card.name(), w - 12);
        g.drawCenteredString(font, name, 0, nameY,
                SRETheme.withAlpha(voted ? SRETheme.GILT : (card.info.canSelect() ? SRETheme.IVORY : SRETheme.MUTED), alpha));

        // 容量与核心特征一行简标
        int subY = nameY + 12;
        if (subY + 9 < footY - 3) {
            String capStr = !card.info.canSelect() ? "人数不符" : ("random".equals(card.id()) ? "随机命运站" : shortCapacity(card.info));
            g.drawCenteredString(font, MapUiGraphics.clip(font, capStr, w - 12), 0, subY,
                    SRETheme.withAlpha(SRETheme.MUTED, alpha));
        }

        // 地图专属特殊职业微旗排（有专属职业且空间充裕时挂在票腹！）
        int midY = subY + 12;
        if (!card.specialRoles.isEmpty() && midY + 24 < footY - 4) {
            int maxFlags = Math.min(card.specialRoles.size(), Math.max(1, (w - 16) / 22));
            int totalFW = maxFlags * 20 + Math.max(0, maxFlags - 1) * 3;
            int fx0 = -totalFW / 2;
            for (int f = 0; f < maxFlags; f++) {
                SRERole role = card.specialRoles.get(f);
                int rc = role.getColor() != 0 ? (0xFF000000 | role.getColor()) : SRETheme.GOLD;
                RoleFlagRenderer.drawFramedFlag(g, RoleFlagRenderer.resolveRoleSprite(role),
                        fx0 + f * 23, midY, 1, rc, alpha, false);
            }
        }

        // 底部实感叠放黄铜筹码 + 抽签概率百分比
        g.fill(x + 6, footY - 3, x + w - 6, footY - 2, SRETheme.withAlpha(SRETheme.BORDER, 0.65F * alpha));

        int chips = Math.min(7, Math.max(0, votes));
        if (chips > 0) {
            BufferBuilder cb = CinemaUiBridge.beginQuads(g);
            Matrix4f m = g.pose().last().pose();
            int chipBaseX = x + 12;
            int chipBaseY = footY + 13;
            for (int c = 0; c < chips; c++) {
                float cy = chipBaseY - c * 2.2F;
                CinemaUiBridge.putRect(cb, m, chipBaseX, cy - 1.6F, chipBaseX + 12.0F, cy,
                        SRETheme.withAlpha(c == chips - 1 ? SRETheme.GILT : SRETheme.GOLD, alpha));
                CinemaUiBridge.putRect(cb, m, chipBaseX, cy, chipBaseX + 12.0F, cy + 0.8F,
                        SRETheme.withAlpha(0xFF4F3416, alpha));
            }
            CinemaUiBridge.finishBatch(cb, false);
        }
        String pctStr = pct + "%";
        g.drawString(font, pctStr, x + w - 8 - font.width(pctStr), footY + 4,
                SRETheme.withAlpha(voted ? SRETheme.GILT : card.wedgeColor, alpha), false);
        String voteMini = votes + "票";
        g.drawString(font, voteMini, x + (chips > 0 ? 28 : 8), footY + 4,
                SRETheme.withAlpha(SRETheme.BODY, alpha), false);

        // 本人已投：票面右下角压印 12 瓣绯红火漆印章！
        if (voted) {
            float sa = SRETheme.easeOutBack(Mth.clamp((System.currentTimeMillis() - stampSlamAt) / 340.0F, 0.0F, 1.0F));
            UiSurface.drawWaxSeal(g, font, x + w - 18.0F, y + 26.0F, 30.0F, "已投",
                    UiSurface.SealStyle.CRIMSON, 0.72F + 0.28F * sa, alpha);
        }
    }

    /** 车票 180° 翻面后的背面：复古铁道时刻表风格完整机制与简介（支持滚轮逐行翻阅完整档案！）。 */
    private void renderTicketBackDossier(GuiGraphics g, MapCard card, int x, int y, int w, int h, float alpha) {
        g.drawString(font, "时刻表档案", x + 7, y + 12, SRETheme.withAlpha(SRETheme.GILT, alpha), false);
        g.drawString(font, "[回]", x + w - 24, y + 12, SRETheme.withAlpha(SRETheme.MUTED, alpha), false);
        g.fill(x + 6, y + 23, x + w - 6, y + 24, SRETheme.withAlpha(card.wedgeColor, 0.65F * alpha));

        card.ensureBackLines(font, Math.max(44, w - 18));
        int topY = y + 27;
        int bottomLimit = y + h - 16;
        int lineH = 11;
        int visibleLines = Math.max(1, (bottomLimit - topY) / lineH);
        card.backVisibleLines = visibleLines;
        int maxLineScroll = Math.max(0, card.backLines.size() - visibleLines);
        card.backScrollLine = Mth.clamp(card.backScrollLine, 0, maxLineScroll);

        int curY = topY;
        int endLine = Math.min(card.backLines.size(), card.backScrollLine + visibleLines);
        for (int li = card.backScrollLine; li < endLine; li++) {
            g.drawString(font, card.backLines.get(li), x + 7, curY, SRETheme.withAlpha(SRETheme.BODY, alpha * 0.94F), false);
            curY += lineH;
        }
        // 可滚动时在右侧画极细黄铜滚动条 + 底部页标提示
        if (maxLineScroll > 0) {
            int trackH = Math.max(12, bottomLimit - topY);
            int thumbH = Math.max(8, Math.round(trackH * (visibleLines / (float) card.backLines.size())));
            int thumbY = topY + Math.round((trackH - thumbH) * (card.backScrollLine / (float) maxLineScroll));
            g.fill(x + w - 6, topY, x + w - 4, topY + trackH, SRETheme.withAlpha(SRETheme.BORDER, 0.45F * alpha));
            g.fill(x + w - 6, thumbY, x + w - 4, thumbY + thumbH, SRETheme.withAlpha(SRETheme.GILT, 0.90F * alpha));
            String footer = "滚轮翻阅 " + (card.backScrollLine + 1) + "/" + (maxLineScroll + 1);
            g.drawCenteredString(font, MapUiGraphics.clip(font, footer, w - 12), 0, y + h - 12,
                    SRETheme.withAlpha(SRETheme.GILT, alpha));
        } else {
            g.drawCenteredString(font, "右键翻回正面", 0, y + h - 12, SRETheme.withAlpha(SRETheme.GOLD_DIM, alpha));
        }
    }

    /** 左键按住举起一枚随光标微颤的黄铜火漆印柄，松手“咚”地砸落！ */
    private void renderHeldStampCursor(GuiGraphics g, int mx, int my, float charge) {
        float lift = 8.0F + charge * 6.0F;
        CinemaUiBridge.fillRadialGlow(g, mx, my, 24.0F + charge * 10.0F, 14.0F,
                SRETheme.withAlpha(SRETheme.SIGNAL, 0.30F + charge * 0.28F), 0x00C9363E, true);
        UiSurface.drawWaxSeal(g, font, mx, my - lift, 34.0F + charge * 6.0F, "盖印",
                UiSurface.SealStyle.CRIMSON, 1.0F + charge * 0.14F, 0.92F);
    }

    // ══════════════════════════════════════════════════════════════════
    // 4. 第三幕：实体出票 + 职业卡联名副印 + 双颚检票钳咬口 + 真实 0%→100% 加载进度高架轨
    // ══════════════════════════════════════════════════════════════════

    private void renderDepartureAndProgressTrack(GuiGraphics g, float dt, float sec) {
        String winName = resultName();
        ProceduralMapStage.StageTheme winTheme = stage.activeTheme();
        float cruiseBlend = SRETheme.easeInOutCubic(Mth.clamp((sec - EXPRESS_CRUISE_AT) / 0.62F, 0.0F, 1.0F));

        // 实时平滑追踪服务端地图加载进度（慢图 0%→100% 真实推进；免重置快图则自动优雅走满）
        float targetProg;
        int activeStage;
        String stageText;
        if (MapLoadProgressClient.isActive()) {
            targetProg = MapLoadProgressClient.normalizedProgress();
            activeStage = MapLoadProgressClient.stage();
            stageText = MapLoadProgressClient.stageLabel();
        } else if (MapLoadProgressClient.isCompleted()) {
            targetProg = 1.0F;
            activeStage = 3;
            stageText = "列车鸣笛入站";
        } else {
            // 免重置极速图或预览指令：优雅模拟 0.10→0.96 顺滑推进
            targetProg = Mth.clamp(0.10F + sec * 0.22F, 0.10F, 0.96F);
            activeStage = sec < 1.2F ? 0 : (sec < 2.4F ? 1 : 3);
            stageText = sec < 1.3F ? "签发车票与站台调度" : "列车全速驶向终点站";
        }
        targetProg = Math.max(displayLoadProgress, targetProg);
        displayLoadProgress = SRETheme.approach(displayLoadProgress, targetProg, dt, 4.5F);

        // 1. 下半屏：5 节 Art-Deco 午夜特快驶在真实 0%→100% 发光里程进度高架桥上！（零黑屏！）
        if (sec > 0.78F) {
            float trainAlpha = SRETheme.easeOutCubic(Mth.clamp((sec - 0.78F) / 0.50F, 0.0F, 1.0F));
            int railY = Math.round(height * 0.75F);
            float carH = Mth.clamp(height * 0.205F, 52.0F, 98.0F);
            float totalTrainW = carH * (240.0F / 100.0F) * 5.14F;

            // 列车车头沿高架桥随真实地图加载进度从左向右扎实推进，抵达 100% 时冲入右侧终点站拱门！
            float noseStart = width * 0.16F;
            float noseEnd = width * 0.94F + totalTrainW * 0.22F;
            float noseX = Mth.lerp(SRETheme.easeOutCubic(displayLoadProgress), noseStart, noseEnd);
            float trainOffsetX = noseX - totalTrainW;
            float wheelSpeed = displayLoadProgress >= 0.96F ? 2.8F : (1.15F + displayLoadProgress * 1.15F);
            float headlightSurge = Mth.clamp((displayLoadProgress - 0.88F) / 0.12F, 0.0F, 0.78F);

            stage.renderExpressDeparture(g, width, height, railY, trainOffsetX, wheelSpeed, headlightSurge, trainAlpha);
            stage.renderProgressRailOverlay(g, width, height, railY, displayLoadProgress, activeStage, trainAlpha);

            // 高架桥下方清晰可读的真实加载进度数值与阶段说明（严格避开左下角职业卡暗匣！）
            int infoLeft = Math.max(196, Math.round(width * 0.24F));
            int infoRight = width - 22;
            int infoY = railY + 24;
            int pctInt = Mth.clamp(Math.round(displayLoadProgress * 100.0F), 0, 100);
            String elapsedStr = MapLoadProgressClient.isActive()
                    ? String.format(Locale.ROOT, "  (%ds)", Math.max(0, (int) MapLoadProgressClient.elapsedSeconds()))
                    : "";
            String progressLine = stageText + "  " + pctInt + "%" + elapsedStr;
            if (infoRight > infoLeft + 80) {
                g.drawString(font, MapUiGraphics.clip(font, progressLine, infoRight - infoLeft),
                        infoLeft, infoY, SRETheme.withAlpha(SRETheme.GILT, trainAlpha), false);
                String slowHint = pctInt < 95 ? "大地图区块正在实时装载中，列车将在准备就绪后无缝驶入站台" : "站台已就绪，即将驶入地图";
                g.drawString(font, MapUiGraphics.clip(font, slowHint, infoRight - infoLeft),
                        infoLeft, infoY + 13, SRETheme.withAlpha(SRETheme.MUTED, trainAlpha), false);
            }
        }

        // 2. 实体头等硬卡车票（含职业卡暗匣联名烫金副印 + 双颚黄铜检票钳咬口！）
        float ticketVal = CinemaUiBridge.motionEnabled() ? ticketSpring.step(1.0F, dt) : 1.0F;
        boolean punched = sec >= TICKET_PUNCH_AT;
        boolean sealed = sec >= TICKET_SEAL_AT;
        if (punched && !punchSoundPlayed) {
            punchSoundPlayed = true;
            playClick(1.46F);
        }
        if (sealed && !hornSoundPlayed) {
            hornSoundPlayed = true;
            playTrainHorn();
        }

        float baseW = Mth.clamp(width * 0.50F, 300.0F, 424.0F);
        float baseH = baseW * (136.0F / 360.0F);
        float targetScale = Mth.lerp(cruiseBlend, 1.0F, 0.65F);
        float drawW = baseW * targetScale;
        float drawH = baseH * targetScale;
        float cx = width * 0.5F;
        float centerY = Mth.lerp(cruiseBlend,
                height * 0.44F + (1.0F - ticketVal) * 68.0F,
                Math.max(drawH * 0.5F + 10.0F, height * 0.145F));
        int tx = Math.round(cx - drawW * 0.5F);
        int ty = Math.round(centerY - drawH * 0.5F);
        int tw = Math.round(drawW);
        int th = Math.round(drawH);

        CinemaUiBridge.fillRadialGlow(g, cx, centerY, drawW * 0.62F, drawH * 0.88F,
                SRETheme.withAlpha(winTheme.glowColor(), 0.22F), 0x00D9A441, true);

        CinemaSculptAssets.Art ticketArt = punched
                ? CinemaSculptAssets.Art.TICKET_CARD_PUNCHED
                : CinemaSculptAssets.Art.TICKET_CARD;
        if (!CinemaSculptAssets.draw(g, ticketArt, tx, ty, tw, th, -1)) {
            UiSurface.obsidianPanel(g, tx, ty, tw, th, winTheme.accentColor(), 0.96F);
        }

        int stubW = Math.round(tw * (96.0F / 360.0F));
        int crestSize = Math.round(Math.min(stubW * 0.66F, th * 0.60F));
        CinemaSculptAssets.draw(g, winTheme.kind().crest,
                tx + (stubW - crestSize) / 2, ty + (th - crestSize) / 2,
                crestSize, crestSize, -1);

        int bodyX = tx + stubW + Math.round(14 * targetScale);
        int bodyW = Math.max(60, tw - stubW - Math.round(34 * targetScale));
        Component eyebrow = Component.translatable("gui.sre.map_vote.result_title");
        g.drawString(font, MapUiGraphics.clip(font, eyebrow.getString(), bodyW),
                bodyX, ty + Math.round(16 * targetScale), SRETheme.GOLD_DIM, false);

        int headlinePx = Math.max(12, Math.round(20 * targetScale));
        CinemaUiBridge.drawLeftText(g, winName, bodyX, ty + Math.round(34 * targetScale),
                headlinePx, bodyW, SRETheme.IVORY, true);

        String mode = modeName();
        int pctShow = Mth.clamp(Math.round(displayLoadProgress * 100.0F), 0, 100);
        String subLine = (mode != null && !mode.isBlank())
                ? (mode + " - 进站进度 " + pctShow + "%")
                : ("进站进度 " + pctShow + "%");
        g.drawString(font, MapUiGraphics.clip(font, subLine, bodyW),
                bodyX, ty + th - Math.round(24 * targetScale), SRETheme.GILT, false);

        // 职业卡暗匣联名烫金副印章（无缺字符号，绝不碰左侧眉标）
        if (OpeningRolePassDrawer.SHARED.hasEquippedPass()) {
            String passStr = OpeningRolePassDrawer.SHARED.equippedPassLabel();
            int eyebrowW = font.width(MapUiGraphics.clip(font, eyebrow.getString(), bodyW));
            int availForBadge = Math.max(44, bodyW - eyebrowW - 14);
            int badgeW = Math.min(availForBadge, font.width(passStr) + 12);
            int bx = tx + tw - Math.round(22 * targetScale) - badgeW;
            int by = ty + Math.round(13 * targetScale);
            if (bx > bodyX + eyebrowW + 6) {
                UiSurface.roundRect(g, bx, by, bx + badgeW, by + 14, 2, 0xCC241910);
                UiSurface.roundBorder(g, bx, by, bx + badgeW, by + 14, 2, 1, SRETheme.GILT);
                g.drawString(font, MapUiGraphics.clip(font, passStr, badgeW - 8), bx + 5, by + 3, SRETheme.GILT, false);
                ResourceLocation chosenFlag = OpeningRolePassDrawer.SHARED.equippedRoleFlag();
                if (chosenFlag != null && targetScale > 0.72F && bx - 22 > bodyX + eyebrowW + 4) {
                    RoleFlagRenderer.drawFramedFlag(g, chosenFlag, bx - 22, by - 4, 1, SRETheme.GILT, 1.0F, false);
                }
            }
        }

        // 双颚黄铜检票钳切入咬口动画（0.16s ~ 1.02s）
        if (sec >= 0.16F && sec <= 1.02F && CinemaUiBridge.motionEnabled()) {
            float puncherW = 86.0F * targetScale;
            float puncherH = 61.0F * targetScale;
            float slideIn;
            float biteDeg = 0.0F;
            if (sec < 0.44F) {
                slideIn = SRETheme.easeOutCubic((sec - 0.16F) / 0.28F);
            } else if (sec < 0.62F) {
                slideIn = 1.0F;
                biteDeg = -Mth.sin(((sec - 0.44F) / 0.18F) * Mth.PI) * 9.0F;
            } else {
                slideIn = 1.0F - SRETheme.easeInOutCubic((sec - 0.62F) / 0.40F);
            }
            CinemaSculptAssets.drawRotated(g, CinemaSculptAssets.Art.TICKET_PUNCHER_JAW,
                    Mth.lerp(slideIn, tx + tw + 90.0F, tx + tw + 16.0F), ty + th * 0.50F,
                    puncherW, puncherH, biteDeg, SRETheme.withAlpha(0xFFFFFFFF, Mth.clamp(slideIn * 1.3F, 0.0F, 1.0F)));
        }

        // 咬口纸屑
        if (punched && sec < 1.15F && CinemaUiBridge.motionEnabled()) {
            float pt = (sec - TICKET_PUNCH_AT) / 0.67F;
            float punchX = tx + tw - 4.0F;
            float punchY = ty + th * 0.50F;
            BufferBuilder chips = CinemaUiBridge.beginQuads(g);
            Matrix4f m = g.pose().last().pose();
            for (int i = 0; i < 10; i++) {
                float dx = (14.0F + i * 7.0F) * pt + Mth.sin(pt * 9.0F + i * 1.4F) * 6.0F;
                float dy = (i - 4.0F) * 6.0F * pt + 46.0F * pt * pt;
                CinemaUiBridge.putDiamond(chips, m, punchX + dx, punchY + dy, 2.2F * (1.0F - pt * 0.45F),
                        SRETheme.withAlpha(i % 2 == 0 ? SRETheme.IVORY : SRETheme.GILT, 1.0F - pt));
            }
            CinemaUiBridge.finishBatch(chips, true);
        }

        // 绯红滴蜡火漆盖印
        if (sealed) {
            float sealVal = CinemaUiBridge.motionEnabled() ? sealSpring.step(1.0F, dt) : 1.0F;
            float sx = tx + stubW;
            float sy = ty + th * 0.72F;
            float stampSize = 52.0F * targetScale;
            float impactScale = (1.0F + Math.max(0.0F, 1.0F - sealVal) * 0.44F) * Mth.clamp(sealVal, 0.0F, 1.06F);
            UiSurface.drawWaxSeal(g, font, sx, sy, stampSize,
                    Component.translatable("gui.sre.map_vote.seal_depart").getString(),
                    UiSurface.SealStyle.CRIMSON, impactScale, Mth.clamp(sealVal, 0.0F, 1.0F));
        }

        // 鸣笛白金蒸汽气浪掀幕（零黑屏！）
        if (sec >= TICKET_SEAL_AT && sec <= 1.88F && CinemaUiBridge.motionEnabled()) {
            stage.renderVolumetricSteamSweep(g, width, height, (sec - TICKET_SEAL_AT) / 1.04F, 0.92F);
        }
    }

    // ==================== 多人投票飞筹码脉冲与实时权重同步 ====================

    private void updateSharesAndDetectMultiplayerVotes(float dt) {
        if (cards.isEmpty() || isShowingResult()) {
            return;
        }
        for (int i = 0; i < cards.size(); i++) {
            MapCard card = cards.get(i);
            float targetShare = Math.max(0.015F, lotteryShare(card.id()));
            card.smoothShare = SRETheme.approach(card.smoothShare, targetShare, dt, 9.0F);
            int nowVotes = rawVoteCount(card.id());
            if (card.lastKnownVotes >= 0 && nowVotes > card.lastKnownVotes && card.visible) {
                // 侦测到新票落入：从牌桌外沿飞抛一枚发光黄铜筹码砸进该站车票！
                float startX = (i % 2 == 0) ? 24.0F : (width - 24.0F);
                spawnFlyingChip(startX, height * 0.28F, card.cx, card.cy + card.h * 0.25F, card.wedgeColor);
            }
            card.lastKnownVotes = nowVotes;
        }
    }

    private void spawnFlyingChip(float sx, float sy, float ex, float ey, int color) {
        if (!CinemaUiBridge.motionEnabled()) {
            return;
        }
        if (flyingChips.size() > 16) {
            flyingChips.removeFirst();
        }
        flyingChips.add(new FlyingChip(sx, sy, ex, ey, color));
    }

    private void updateFlyingChips(float dt) {
        Iterator<FlyingChip> it = flyingChips.iterator();
        while (it.hasNext()) {
            FlyingChip c = it.next();
            c.t += dt * 2.5F;
            if (c.t >= 1.0F) {
                it.remove();
            }
        }
    }

    private void renderFlyingChips(GuiGraphics g) {
        if (flyingChips.isEmpty()) {
            return;
        }
        BufferBuilder buf = CinemaUiBridge.beginQuads(g);
        Matrix4f m = g.pose().last().pose();
        for (FlyingChip c : flyingChips) {
            float u = SRETheme.easeInOutCubic(Mth.clamp(c.t, 0.0F, 1.0F));
            float px = Mth.lerp(u, c.sx, c.ex);
            float py = Mth.lerp(u, c.sy, c.ey) - Mth.sin(u * Mth.PI) * 56.0F;
            float fade = 1.0F - Math.max(0.0F, (u - 0.80F) / 0.20F);
            CinemaUiBridge.putRing(buf, m, px, py, 0.0F, 6.5F, SRETheme.withAlpha(c.color, 0.90F * fade), 14);
            CinemaUiBridge.putRing(buf, m, px, py, 4.5F, 6.8F, SRETheme.withAlpha(SRETheme.GILT, fade), 14);
        }
        CinemaUiBridge.finishBatch(buf, true);
    }

    // ==================== 交互输入（左键举印砸票 / 右键 180° 翻面 / C 暗匣） ====================

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (OpeningRolePassDrawer.SHARED.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        if (isShowingResult()) {
            return true;
        }
        if (hoveredCardIndex >= 0 && hoveredCardIndex < cards.size()) {
            MapCard card = cards.get(hoveredCardIndex);
            focusIndex = hoveredCardIndex;
            // 右键或点击右上 [翻] 角标：实体 180° 翻面看背面规则！
            boolean hitFlipCorner = button == 0
                    && mouseX >= card.cx + card.w * 0.5F - 30 && mouseY <= card.cy - card.h * 0.5F + 26;
            if (button == 1 || hitFlipCorner) {
                cancelStampHold();
                card.flipped = !card.flipped;
                card.backScrollLine = 0;
                playPageFlip();
                return true;
            }
            if (button == 0) {
                if (card.flipped) {
                    cancelStampHold();
                    card.flipped = false;
                    card.backScrollLine = 0;
                    playPageFlip();
                    return true;
                }
                holdingStampMapId = card.id();
                stampHoldCharge = 0.0F;
                playClick(1.22F);
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0 && holdingStampMapId != null) {
            String targetId = holdingStampMapId;
            cancelStampHold();
            if (!isShowingResult()) {
                int targetIdx = indexOf(targetId);
                if (targetIdx >= 0 && targetIdx < cards.size() && !cards.get(targetIdx).flipped) {
                    submitCard(targetIdx);
                }
            }
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (OpeningRolePassDrawer.SHARED.mouseScrolled(mouseX, mouseY, verticalAmount)) {
            return true;
        }
        if (isShowingResult()) {
            return true;
        }
        // 悬停在已翻面车票背面时：优先滚动背面时刻表完整规则档案！
        if (hoveredCardIndex >= 0 && hoveredCardIndex < cards.size()) {
            MapCard hov = cards.get(hoveredCardIndex);
            if (hov.flipped && hov.backLines.size() > hov.backVisibleLines && verticalAmount != 0) {
                int maxScroll = Math.max(0, hov.backLines.size() - Math.max(1, hov.backVisibleLines));
                hov.backScrollLine = Mth.clamp(hov.backScrollLine - (int) Math.signum(verticalAmount) * 2, 0, maxScroll);
                return true;
            }
        }
        double delta = verticalAmount != 0 ? verticalAmount : -horizontalAmount;
        if (delta != 0) {
            deckScrollTarget -= (float) delta * 1.15F;
            moveFocus(delta < 0 ? 1 : -1);
        }
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (OpeningRolePassDrawer.SHARED.keyPressed(keyCode, scanCode, modifiers)) {
            return true;
        }
        if (isShowingResult()) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE && minecraft != null) {
                minecraft.setScreen(new WithParentScreenPauseScreen(this, true));
            }
            return true;
        }
        switch (keyCode) {
            case GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_DOWN -> {
                moveFocus(1);
                return true;
            }
            case GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_UP -> {
                moveFocus(-1);
                return true;
            }
            case GLFW.GLFW_KEY_TAB -> {
                if (focused() != null) {
                    cancelStampHold();
                    focused().flipped = !focused().flipped;
                    focused().backScrollLine = 0;
                    playPageFlip();
                }
                return true;
            }
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER, GLFW.GLFW_KEY_SPACE -> {
                submitCard(focusIndex);
                return true;
            }
            default -> {
                return super.keyPressed(keyCode, scanCode, modifiers);
            }
        }
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        if (OpeningRolePassDrawer.SHARED.charTyped(codePoint, modifiers)) {
            return true;
        }
        return super.charTyped(codePoint, modifiers);
    }

    @Override
    public void tick() {
        super.tick();
        if (isShowingResult()) {
            // 慢图保护：严格按真实收包时间判断！只要 18 秒内持续收到服务端真实加载包就绝不提前关屏；
            // 若服务端停止发包超过 STALE_SAFETY_CLOSE_MS，则干净退出并重置进度与开场协调器防卡死。
            long lastActivityMs = Math.max(resultStartedAt, MapLoadProgressClient.lastUpdateMs());
            if (!MapLoadProgressClient.isActivelyLoading()
                    && System.currentTimeMillis() - lastActivityMs > STALE_SAFETY_CLOSE_MS
                    && minecraft != null) {
                MapLoadProgressClient.clear();
                OpeningPresentationCoordinator.clear();
                minecraft.setScreen(null);
            }
        }
        if (!isShowingResult() && hasMissingIntros() && !MapIntroClientCache.getCandidateIds().isEmpty()
                && System.currentTimeMillis() - lastIntroRequestAt > INTRO_REQUEST_RETRY_MS) {
            requestMapIntrosIfEmpty();
        }
    }

    private void moveFocus(int dir) {
        if (cards.isEmpty()) {
            return;
        }
        int next = Mth.clamp(focusIndex + dir, 0, cards.size() - 1);
        if (next != focusIndex) {
            focusIndex = next;
            int cap = visibleCardCapacity();
            if (next < deckScrollTarget) {
                deckScrollTarget = next;
            } else if (next >= deckScrollTarget + cap) {
                deckScrollTarget = next - cap + 1;
            }
            playClick(1.12F);
        }
    }

    private void submitCard(int index) {
        if (index < 0 || index >= cards.size()) {
            return;
        }
        MapCard card = cards.get(index);
        var voting = votingComponent();
        if (voting == null || !voting.isVotingActive() || voting.isVotingPaused()
                || voting.isVotingSystemPaused() || !card.info.canSelect()) {
            return;
        }
        if (card.id().equals(votedMapId)) {
            return;
        }
        // 改票飞抛筹码：从旧票划出优雅抛物线飞进新票！
        int prevIdx = indexOf(votedMapId);
        if (prevIdx >= 0 && prevIdx < cards.size() && cards.get(prevIdx).visible) {
            MapCard oldCard = cards.get(prevIdx);
            spawnFlyingChip(oldCard.cx, oldCard.cy, card.cx, card.cy, SRETheme.GILT);
        } else {
            spawnFlyingChip(width * 0.5F, height - 18.0F, card.cx, card.cy, SRETheme.GILT);
        }
        ClientPlayNetworking.send(new VoteForMapPayload(card.id()));
        votedMapId = card.id();
        stampSlamAt = System.currentTimeMillis();
        playClick(0.90F);
    }

    // ==================== 辅助查询与几何计算 ====================

    private int frozenWedgeIndex(String id) {
        if (id == null) {
            return -1;
        }
        for (int i = 0; i < frozenLotteryWedges.size(); i++) {
            if (id.equals(frozenLotteryWedges.get(i).id)) {
                return i;
            }
        }
        return -1;
    }

    private float frozenWedgeMidAngleDeg(int targetIdx) {
        if (frozenLotteryWedges.isEmpty() || targetIdx < 0 || targetIdx >= frozenLotteryWedges.size()) {
            return 0.0F;
        }
        float total = 0.0F;
        for (FrozenWedge w : frozenLotteryWedges) {
            total += Math.max(0.015F, w.share);
        }
        float acc = 0.0F;
        for (int i = 0; i < frozenLotteryWedges.size(); i++) {
            float sweep = (Math.max(0.015F, frozenLotteryWedges.get(i).share) / Math.max(0.01F, total)) * 360.0F;
            if (i == targetIdx) {
                return acc + sweep * 0.5F;
            }
            acc += sweep;
        }
        return 0.0F;
    }

    private float frozenWedgeSpanDeg(int targetIdx) {
        if (frozenLotteryWedges.isEmpty() || targetIdx < 0 || targetIdx >= frozenLotteryWedges.size()) {
            return 30.0F;
        }
        float total = 0.0F;
        for (FrozenWedge w : frozenLotteryWedges) {
            total += Math.max(0.015F, w.share);
        }
        return (Math.max(0.015F, frozenLotteryWedges.get(targetIdx).share) / Math.max(0.01F, total)) * 360.0F;
    }

    private float lotteryShare(String id) {
        var voting = votingComponent();
        return voting == null ? ("random".equals(id) ? 1.0F : 0.0F) : voting.getLotteryShare(id);
    }

    private int rawVoteCount(String id) {
        var voting = votingComponent();
        if (voting == null) {
            return 0;
        }
        int base = voting.getVoteCount(id);
        return "random".equals(id) ? (base + voting.getUncastVoteCount()) : base;
    }

    private String displayVoteText(String id) {
        var voting = votingComponent();
        if (voting == null) {
            return "0 票";
        }
        if ("random".equals(id)) {
            int cast = voting.getVoteCount(id);
            int uncast = voting.getUncastVoteCount();
            return cast + " 票 + " + uncast + " 弃票";
        }
        return voting.getVoteCount(id) + " 票";
    }

    private static int pickWedgeColor(String id, int index) {
        if ("random".equalsIgnoreCase(id)) {
            return 0xFFB08D42;
        }
        return WEDGE_PALETTE[Math.floorMod(index, WEDGE_PALETTE.length)];
    }

    private static String shortCapacity(MapDisplayInfo info) {
        int min = info.minCount();
        int max = info.maxCount();
        if (min > 0 && max > 0) return min + "-" + max + " 人";
        if (max > 0) return "上限 " + max + " 人";
        return "人数不限";
    }

    private static String joinRoleNames(List<SRERole> roles) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.min(4, roles.size()); i++) {
            if (i > 0) sb.append(" / ");
            sb.append(roles.get(i).getName().getString());
        }
        if (roles.size() > 4) sb.append(" 等");
        return sb.toString();
    }

    private void playClick(float pitch) {
        if (minecraft != null) {
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), pitch, 0.42F));
        }
    }

    private void playPageFlip() {
        if (minecraft != null) {
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 1.08F, 0.55F));
        }
    }

    private void playTrainHorn() {
        if (minecraft != null) {
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(TMMSounds.AMBIENT_TRAIN_HORN, 1.0F, 0.34F));
        }
    }

    @Nullable
    private MapCard focused() {
        return cards.isEmpty() ? null : cards.get(Mth.clamp(focusIndex, 0, cards.size() - 1));
    }

    private String targetMapId() {
        if (resultMapId != null) {
            return resultMapId;
        }
        if (focused() != null) {
            return focused().id();
        }
        var cands = MapIntroClientCache.getCandidateIds();
        return cands.isEmpty() ? null : cands.getFirst();
    }

    private MapDisplayInfo targetInfo() {
        String id = targetMapId();
        if (id == null) {
            return null;
        }
        int idx = indexOf(id);
        return idx >= 0 ? cards.get(idx).info : MapIntroClientCache.get(id);
    }

    private int indexOf(@Nullable String id) {
        if (id == null) {
            return -1;
        }
        for (int i = 0; i < cards.size(); i++) {
            if (cards.get(i).id().equals(id)) {
                return i;
            }
        }
        return -1;
    }

    private String resultName() {
        int idx = indexOf(resultMapId);
        if (idx >= 0) {
            return cards.get(idx).name();
        }
        MapDisplayInfo info = MapIntroClientCache.get(resultMapId);
        String val = info == null ? resultMapId : info.displayName();
        return val == null || val.isBlank() ? String.valueOf(resultMapId)
                : Component.translatableWithFallback(val, val).getString();
    }

    private MapVotingComponent votingComponent() {
        return minecraft == null || minecraft.level == null ? null : MapVotingComponent.KEY.get(minecraft.level);
    }

    private int remainingSeconds() {
        var voting = votingComponent();
        return voting == null || !voting.isVotingActive() ? -1 : Math.max(0, (voting.getVotingTimeLeft() + 19) / 20);
    }

    private String rawPresetMode() {
        var voting = votingComponent();
        return voting == null ? "" : voting.getPresetGameMode();
    }

    private String modeName() {
        String mode = rawPresetMode();
        if (mode == null || mode.isBlank()) {
            return "";
        }
        String path = VoteModePresentation.path(mode);
        Component fallback = Component.translatableWithFallback("game_mode.noellesroles." + path,
                Component.translatableWithFallback("game_mode.starrailexpress." + path, path).getString());
        return VoteModePresentation.name(mode, fallback).getString();
    }

    private static final class MapCard {
        final MapDisplayInfo info;
        final int wedgeColor;
        final List<SRERole> specialRoles;
        final Spring hoverSpring = new Spring(0.0F, 280.0F, 19.0F);
        final Spring flipSpring = new Spring(0.0F, 260.0F, 20.0F);
        boolean flipped;
        float flipProgress;
        int backScrollLine;
        int backVisibleLines = 8;
        float smoothShare = 0.20F;
        int lastKnownVotes = -1;
        boolean visible;
        float cx, cy, w, h;
        List<FormattedCharSequence> backLines = List.of();
        int cachedBackWidth = -1;

        MapCard(MapDisplayInfo info, int wedgeColor) {
            this.info = info;
            this.wedgeColor = wedgeColor;
            this.specialRoles = MapSpecialRoleLines.gatherRoles(info);
        }

        String id() {
            return info.id();
        }

        String name() {
            String value = info.displayName();
            return value == null || value.isBlank() ? id()
                    : Component.translatableWithFallback(value, value).getString();
        }

        void ensureBackLines(net.minecraft.client.gui.Font font, int wrapW) {
            if (cachedBackWidth == wrapW) {
                return;
            }
            cachedBackWidth = wrapW;
            if ("random".equals(id())) {
                backLines = font.split(Component.translatable("gui.sre.map_vote.random_rules"), wrapW);
            } else {
                backLines = MapIntroDetail.build(font, wrapW, info, false);
            }
        }
    }

    private record FrozenWedge(String id, int color, float share) {
    }

    private static final class FlyingChip {
        final float sx, sy, ex, ey;
        final int color;
        float t;

        FlyingChip(float sx, float sy, float ex, float ey, int color) {
            this.sx = sx;
            this.sy = sy;
            this.ex = ex;
            this.ey = ey;
            this.color = color;
        }
    }
}
