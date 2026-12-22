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
import io.wifi.starrailexpress.client.gui.screen.maprotation.MapIntroDetail;
import io.wifi.starrailexpress.client.gui.screen.mapui.MapCapabilitySummary;
import io.wifi.starrailexpress.client.gui.screen.mapui.MapIntroClientCache;
import io.wifi.starrailexpress.client.gui.screen.mapui.MapUiGraphics;
import io.wifi.starrailexpress.client.gui.screen.mapui.MapVoteLayout;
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
import net.exmo.sre.loading.CinemaUiBridge.SpriteId;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * <b>第二～三幕 V4 · 全景午夜观星车厢（零底图活态气象）× 弧形高架星珠灯塔 × 一镜到底实景发车</b>。
 *
 * <ul>
 * <li><b>第二幕（地图投票）</b>：全屏活态观星车厢玻璃气象（零地图背景图）+ 75% 超大呼吸视野 +
 * 按 {@code Tab} 丝滑拉出的铁道卷宗抽屉 + 右上方<b>随气象风速实时飘动的 2× 地图专属职业丝绒旗阵</b>（悬停自动弹簧分开看简介）
 * + 下半屏<b>抛物线鎏金高架桥与环绕票数星珠灯塔</b> + 左下角常驻 {@link OpeningRolePassDrawer} 职业卡暗匣；</li>
 * <li><b>第三幕（锁站发车，全程零黑屏）</b>：彗星沿抛物线铁道追站急刹火星 → 实体硬卡车票弹起（若插了职业卡实时加盖联名副印）
 * → 双颚 Skija 黄铜检票钳切入“咔嚓”咬出真月牙缺口与飘落纸屑 → 火漆震印鸣笛 + 底部白金蒸汽气浪掀幕 →
 * 5 节 Art-Deco 午夜特快驶过胜出地图的实景活态气候，同时左下角职业卡暗匣保持「终检窗口」直至发车封箱！</li>
 * </ul>
 */
public class MapVoteScreen extends Screen {
    private static final long LOTTERY_SPIN_MS = 1_120L;
    private static final long DOUBLE_CLICK_MS = 400L;
    private static final long RESULT_SAFETY_CLOSE_MS = 10_000L;
    private static final int DETAIL_PAGE_LINES = 8;
    private static final int INTRO_REQUEST_MAX_ATTEMPTS = 8;
    private static final long INTRO_REQUEST_RETRY_MS = 2_000L;

    private final ProceduralMapStage stage = new ProceduralMapStage();
    private final FrameClock clock = new FrameClock();
    private final Spring ticketSpring = new Spring(0.0F, 250.0F, 18.0F);
    private final Spring sealSpring = new Spring(0.0F, 340.0F, 17.0F);
    private final Spring dossierSpring = new Spring(0.0F, 260.0F, 20.0F);
    private final List<MapRow> rows = new ArrayList<>();

    private int focusIndex;
    private String votedMapId;
    private String resultMapId;
    private long resultStartedAt;
    private long selectionChangedAt;
    private long voteStampedAt;
    private long brakeSparkAt;
    private float routePosition;
    private int maxSecondsSeen = 30;

    private boolean dossierOpen;
    private int hoveredFlagIndex = -1;
    private int dossierBtnX, dossierBtnY, dossierBtnW, dossierBtnH;
    private int voteStampBtnX, voteStampBtnY, voteStampBtnW, voteStampBtnH;

    private int lotteryStartIndex;
    private int lotterySteps;
    private int lotteryLastStep;
    private boolean lotteryAnimated;
    private boolean punchSoundPlayed;
    private boolean hornSoundPlayed;

    private MapCapabilitySummary summary;
    private List<FormattedCharSequence> detailLines = List.of();
    private List<SRERole> specialRoles = List.of();
    private String detailCacheKey = "";
    private int detailScroll;
    private long lastMapClickAt;
    private int lastMapClickIndex = -1;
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
        String focusedId = focused() == null ? null : focused().id();
        rebuildRows();
        int restored = indexOf(resultMapId != null ? resultMapId : focusedId);
        focusIndex = Mth.clamp(restored >= 0 ? restored : focusIndex, 0, Math.max(0, rows.size() - 1));
        routePosition = focusIndex;
        if (selectionChangedAt == 0L) {
            selectionChangedAt = System.currentTimeMillis();
        }
        refreshFocusedMetadata();
        stage.setTarget(targetMapId(), targetInfo(), true);
        introRequestAttempts = 0;
        requestMapIntrosIfEmpty();
    }

    private boolean hasMissingIntros() {
        return rows.isEmpty() || MapIntroClientCache.getCandidateIds().stream()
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
        rebuildRows();
        refreshFocusedMetadata();
    }

    private void rebuildRows() {
        String focusedId = focused() == null ? null : focused().id();
        rows.clear();
        for (MapDisplayInfo info : MapIntroClientCache.candidates()) {
            rows.add(new MapRow(info));
        }
        int restored = indexOf(focusedId);
        focusIndex = Mth.clamp(restored >= 0 ? restored : focusIndex, 0, Math.max(0, rows.size() - 1));
    }

    public void showResult(String mapId) {
        boolean normalPage = !isShowingResult();
        resultMapId = mapId;
        resultStartedAt = System.currentTimeMillis();
        dossierOpen = false;
        punchSoundPlayed = false;
        hornSoundPlayed = false;
        brakeSparkAt = 0L;
        ticketSpring.snap(0.0F);
        sealSpring.snap(0.0F);
        int index = indexOf(mapId);
        lotteryAnimated = normalPage && rows.size() >= 2 && index >= 0;
        lotteryStartIndex = focusIndex;
        lotteryLastStep = 0;
        lotterySteps = rows.size() * 3 + Math.floorMod(index - focusIndex, Math.max(1, rows.size()));
        if (!lotteryAnimated) {
            brakeSparkAt = resultStartedAt;
            if (index >= 0 && index != focusIndex) {
                setFocus(index);
            }
        }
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
        return !isShowingResult() && !dossierOpen && !OpeningRolePassDrawer.SHARED.isExpanded();
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // 全屏程序化活态观星车厢舞台：由 render() 同步更新绘制，禁止原版模糊遮罩与黑底
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        float dt = clock.tick();
        advanceLottery();

        String targetId = targetMapId();
        MapDisplayInfo targetInfo = targetInfo();
        stage.setTarget(targetId, targetInfo, false);

        float normMx = width > 0 ? ((mouseX / (float) width) * 2.0F - 1.0F) : 0.0F;
        float normMy = height > 0 ? ((mouseY / (float) height) * 2.0F - 1.0F) : 0.0F;
        float speedMul = isShowingResult() && !isLotterySpinning() ? 2.55F : 0.90F;
        stage.update(dt, normMx, normMy, speedMul);

        // 第三幕急刹 / 盖印物理微震
        float postLotterySec = postLotterySeconds();
        float recoilX = 0.0F, recoilY = 0.0F;
        if (CinemaUiBridge.motionEnabled()) {
            float brakeT = brakeSparkAt > 0L ? (System.currentTimeMillis() - brakeSparkAt) / 1000.0F : 9.0F;
            if (brakeT >= 0.0F && brakeT < 0.24F) {
                float mag = (1.0F - brakeT / 0.24F) * 3.8F;
                recoilX += Mth.sin(brakeT * 95.0F) * mag;
                recoilY += Mth.cos(brakeT * 82.0F) * mag * 0.6F;
            }
            if (isShowingResult() && !isLotterySpinning() && postLotterySec >= 0.82F && postLotterySec < 1.08F) {
                float st = (postLotterySec - 0.82F) / 0.26F;
                float mag = (1.0F - st) * 3.0F;
                recoilY += Mth.sin(st * 36.0F) * mag;
            }
        }

        g.pose().pushPose();
        g.pose().translate(recoilX, recoilY, 0.0F);

        // 1. 全屏零贴图活态气象舞台 + 全景观星车厢黄铜拱肋边框
        float horizonRatio = isShowingResult() && !isLotterySpinning() ? 0.64F : 0.70F;
        stage.renderStage(g, width, height, horizonRatio, 1.0F);
        stage.renderObservationFrame(g, width, height, 1.0F);

        routePosition = SRETheme.approach(routePosition, focusIndex, dt, 13.0F);
        MapVoteLayout l = MapVoteLayout.of(width, height);
        super.render(g, mouseX, mouseY, partialTick);

        int rem = remainingSeconds();
        if (rem > maxSecondsSeen) {
            maxSecondsSeen = rem;
        }

        // 2. 顶部进度与怀表（发车巡航阶段自然淡出让位给目的地铭牌）
        float headerFade = isShowingResult()
                ? (1.0F - SRETheme.easeOutCubic(Mth.clamp((postLotterySec - 1.25F) / 0.45F, 0.0F, 1.0F)))
                : 1.0F;
        if (headerFade > 0.04F) {
            VoteFlowFrame.renderProgress(g, font, l.board(), isShowingResult() ? 2 : 1, modeName(),
                    isShowingResult() ? -1 : rem, maxSecondsSeen);
        }

        // 3. 第二幕：75% 超大呼吸视野观星简报 + 风动专属职业丝绒旗阵 + 抛物线高架星珠灯塔 + 可滑出卷宗抽屉
        float resultOverlay = resultOverlayProgress();
        if (resultOverlay < 0.99F) {
            float browseAlpha = 1.0F - resultOverlay;
            renderMinimalObservationBriefing(g, mouseX, mouseY, l, browseAlpha);
            renderWindDrivenRoleFlagsAndCrest(g, mouseX, mouseY, l, browseAlpha);
            renderParabolicViaductRoute(g, mouseX, mouseY, l, dt, browseAlpha);
            renderDossierDrawer(g, l, dt, browseAlpha);
        }

        // 4. 第三幕：一镜到底（急刹火花 → 联名硬卡出票 → 双颚检票钳咬口 → 蒸汽气浪 → 5 节穿云特快）
        if (isShowingResult() && !isLotterySpinning()) {
            renderOneTakeDeparture(g, l, dt, postLotterySec);
        }

        g.pose().popPose();

        // 5. 贯通第一至三幕的左下角黄铜检票职业卡暗匣（第三幕进入「终检窗口」，开局自动封箱！）
        boolean modeCardsOk = OpeningRolePassDrawer.doesModeSupportCards(rawPresetMode());
        OpeningRolePassDrawer.SHARED.render(g, font, width, height, mouseX, mouseY, dt,
                modeCardsOk, isShowingResult(), specialRoles);

        VoteFlowTransition.render(g, width, height);
    }

    // ══════════════════════════════════════════════════════════════════
    // 第二幕左侧：极度克制的无框观星简报（把 75% 视野让给活态气象与旗阵！）
    // ══════════════════════════════════════════════════════════════════

    private void renderMinimalObservationBriefing(GuiGraphics g, int mouseX, int mouseY, MapVoteLayout l, float visibility) {
        MapRow row = focused();
        if (row == null) {
            VoteFlowFrame.scaledCentered(g, font, Component.translatable("gui.sre.map_vote.empty"),
                    width * 0.5F, height * 0.45F, 1.0F, SRETheme.withAlpha(SRETheme.MUTED, visibility));
            return;
        }
        float enter = SRETheme.easeOutCubic((System.currentTimeMillis() - selectionChangedAt) / 280.0F);
        float alpha = enter * visibility;
        if (alpha <= 0.02F) {
            return;
        }

        ProceduralMapStage.StageTheme th = stage.activeTheme();
        int x = l.contentX() + 6;
        int y = l.contentY() + 8;
        int maxW = Math.min(320, Math.round(l.contentWidth() * 0.46F));
        int shiftX = Math.round((1.0F - enter) * 14.0F);

        // 极轻柔阅读暗雾（零方框、不遮天空）
        CinemaUiBridge.fillRadialGlow(g, x + maxW * 0.35F, y + 52.0F, maxW * 0.85F, 92.0F,
                SRETheme.withAlpha(0xFF07080E, 0.56F * visibility), 0x0007080E, false);

        // 站台编号眉标 + 实时票率
        Component eyebrow = Component.translatable("gui.sre.map_vote.destination", String.format("%02d", focusIndex + 1));
        g.drawString(font, eyebrow, x + shiftX, y, SRETheme.withAlpha(th.accentColor(), alpha), false);

        // Skija 烫金大字站名
        int titleSize = l.compact() ? 18 : 26;
        int titleY = y + 13;
        CinemaUiBridge.drawLeftText(g, row.name(), x + shiftX, titleY, titleSize, maxW,
                SRETheme.withAlpha(SRETheme.IVORY, alpha), true);
        // 细黄铜下划光轨
        int lineY = titleY + titleSize + 5;
        g.fillGradient(x + shiftX, lineY, x + shiftX + Math.round(Math.min(186, maxW) * enter), lineY + 1,
                SRETheme.withAlpha(th.accentColor(), 0.90F * alpha), SRETheme.withAlpha(th.accentColor(), 0.05F));

        // 简明人数与票数
        int curY = lineY + 7;
        Component meta = "random".equals(row.id())
                ? voteLabel(row.id(), true)
                : Component.empty().append(capacity(row)).append("  ·  ").append(voteLabel(row.id(), false));
        g.drawString(font, MapUiGraphics.clip(font, meta.getString(), maxW), x + shiftX, curY,
                SRETheme.withAlpha(SRETheme.GILT, alpha), false);
        curY += 14;

        // 精致黄铜珐琅机制徽章（最多 4 枚）
        curY = renderEnamelPins(g, row.info, x + shiftX, curY, maxW, th.accentColor(), alpha);

        // 仅展示 2 行精炼看点，保留超大画幅呼吸感
        var descLines = font.split(row.description(), Math.max(80, maxW));
        for (int i = 0; i < Math.min(2, descLines.size()); i++) {
            g.drawString(font, descLines.get(i), x + shiftX, curY, SRETheme.withAlpha(SRETheme.BODY, alpha * 0.95F), false);
            curY += 13;
        }
        curY += 6;

        // 双动作铜牌：「投票锁定站台」 + 「展开铁道卷宗 [Tab]」
        boolean drawerBlocked = OpeningRolePassDrawer.SHARED.isExpanded();
        boolean votedThis = row.id().equals(votedMapId);
        voteStampBtnX = x;
        voteStampBtnY = curY;
        voteStampBtnW = 104;
        voteStampBtnH = 21;
        boolean hovVote = !drawerBlocked && !isShowingResult() && canVote()
                && inside(mouseX, mouseY, voteStampBtnX, voteStampBtnY, voteStampBtnW, voteStampBtnH);
        UiSurface.controlCard(g, voteStampBtnX, voteStampBtnY, voteStampBtnW, voteStampBtnH,
                hovVote ? 1.0F : 0.0F, votedThis, canVote() || votedThis,
                votedThis ? SRETheme.GILT : th.accentColor(), alpha);
        String voteText = votedThis ? "✦ 已投此站" : "盖印投票 [Enter]";
        g.drawCenteredString(font, voteText, voteStampBtnX + voteStampBtnW / 2, voteStampBtnY + 6,
                SRETheme.withAlpha(votedThis ? SRETheme.GILT : (hovVote ? SRETheme.IVORY : SRETheme.BODY), alpha));

        dossierBtnX = voteStampBtnX + voteStampBtnW + 8;
        dossierBtnY = curY;
        dossierBtnW = 96;
        dossierBtnH = 21;
        boolean hovDossier = !drawerBlocked && !isShowingResult()
                && inside(mouseX, mouseY, dossierBtnX, dossierBtnY, dossierBtnW, dossierBtnH);
        UiSurface.controlCard(g, dossierBtnX, dossierBtnY, dossierBtnW, dossierBtnH,
                hovDossier ? 1.0F : 0.0F, dossierOpen, true, SRETheme.GOLD, alpha);
        g.drawCenteredString(font, dossierOpen ? "收起卷宗 [Tab]" : "铁道卷宗 [Tab]",
                dossierBtnX + dossierBtnW / 2, dossierBtnY + 6,
                SRETheme.withAlpha(dossierOpen ? SRETheme.GILT : SRETheme.BODY, alpha));
    }

    private int renderEnamelPins(GuiGraphics g, MapDisplayInfo info, int x, int y, int maxW, int accent, float alpha) {
        if (info == null || "random".equals(info.id())) {
            return y;
        }
        List<String> pins = new ArrayList<>();
        if (info.blizzardEnabled()) pins.add("❄ 暴风雪");
        else if (info.snowEnabled()) pins.add("❄ 降雪");
        if (info.sandstormEnabled()) pins.add("☀ 沙尘暴");
        else if (info.sandEnabled()) pins.add("☀ 荒漠");
        if (info.enableOxygenDrowning() || info.canUnderWater()) pins.add("≈ 深海潜行");
        if (info.planeCrashEventEnabled()) pins.add("✦ 坠机危局");
        if (info.displayGravityLow()) pins.add("◈ 低重力");
        else if (info.displayGravityChanged()) pins.add("◈ 异变重力");
        if (info.bellMeetingEnabled()) pins.add("❖ 摇铃会议");
        if (info.minigameQuestEnabled()) pins.add("◆ 小游戏");
        if (pins.isEmpty()) {
            return y;
        }
        int cx = x;
        int shown = 0;
        for (String pin : pins) {
            int pw = font.width(pin) + 12;
            if (cx + pw > x + maxW || shown >= 4) {
                break;
            }
            UiSurface.roundRect(g, cx, y, cx + pw, y + 15, 2, SRETheme.withAlpha(0xFF100E18, 0.84F * alpha));
            UiSurface.roundBorder(g, cx, y, cx + pw, y + 15, 2, 1, SRETheme.withAlpha(accent, 0.78F * alpha));
            g.drawString(font, pin, cx + 6, y + 4, SRETheme.withAlpha(SRETheme.IVORY, alpha), false);
            cx += pw + 5;
            shown++;
        }
        return y + 20;
    }

    // ══════════════════════════════════════════════════════════════════
    // 第二幕右上方：随气象风速实时飘动的 2× 地图专属职业丝绒旗阵 + 车站纹章
    // ══════════════════════════════════════════════════════════════════

    private void renderWindDrivenRoleFlagsAndCrest(GuiGraphics g, int mouseX, int mouseY, MapVoteLayout l, float visibility) {
        MapRow row = focused();
        if (row == null || visibility <= 0.02F) {
            return;
        }
        int rightStart = l.contentX() + Math.round(l.contentWidth() * 0.50F);
        int rightW = l.contentX() + l.contentWidth() - rightStart;
        if (rightW < 120) {
            return;
        }
        float enter = SRETheme.easeOutCubic((System.currentTimeMillis() - selectionChangedAt) / 300.0F);
        float alpha = visibility * enter;
        float t = CinemaUiBridge.motionEnabled() ? CinemaUiBridge.continuousSeconds() : 0.0F;
        ProceduralMapStage.StageTheme th = stage.activeTheme();
        boolean hasSpecial = !specialRoles.isEmpty() && !l.compact();

        float cx = rightStart + rightW * 0.52F;
        int crestSize = Mth.clamp(Math.min(rightW - 36, hasSpecial ? 84 : 112), 62, 112);
        float crestCy = l.contentY() + (hasSpecial ? crestSize * 0.50F + 6.0F : l.contentHeight() * 0.44F);

        // 背后旋转双星环与 3× 车站地貌纹章
        CinemaUiBridge.fillRadialGlow(g, cx, crestCy, crestSize * 1.15F, crestSize * 1.0F,
                SRETheme.withAlpha(th.glowColor(), 0.26F * alpha), th.glowColor() & 0x00FFFFFF, true);
        CinemaUiBridge.drawSpinningSprite(g, SpriteId.OUTER_DIAL, Math.round(cx), Math.round(crestCy),
                Math.round(crestSize * 1.44F), t * 9.5F, SRETheme.withAlpha(th.accentColor(), 0.28F * alpha));
        CinemaUiBridge.drawSpinningSprite(g, SpriteId.INNER_DIAL, Math.round(cx), Math.round(crestCy),
                Math.round(crestSize * 1.12F), -t * 14.0F, SRETheme.withAlpha(SRETheme.GILT, 0.22F * alpha));

        int drawS = Math.round(crestSize * (0.88F + 0.12F * enter));
        CinemaSculptAssets.draw(g, th.kind().crest,
                Math.round(cx - drawS * 0.5F), Math.round(crestCy - drawS * 0.5F),
                drawS, drawS, SRETheme.withAlpha(0xFFFFFFFF, alpha));

        if (row.id().equals(votedMapId)) {
            float sa = SRETheme.easeOutBack(Mth.clamp((System.currentTimeMillis() - voteStampedAt) / 360.0F, 0.0F, 1.0F));
            UiSurface.drawWaxSeal(g, font, cx + drawS * 0.44F, crestCy + drawS * 0.30F, 46.0F,
                    Component.translatable("gui.sre.vote_flow.voted").getString(),
                    UiSurface.SealStyle.CRIMSON, 0.72F + 0.28F * sa, visibility);
        }

        // 随当前地图气候风力飘动的 2× 专属职业丝绒旗阵（悬停单面旗时相邻旗帜自动弹簧让位！）
        hoveredFlagIndex = -1;
        if (!hasSpecial) {
            return;
        }
        int maxShow = Math.min(specialRoles.size(), Math.max(2, rightW / 58));
        float rodY = crestCy + crestSize * 0.58F + 14.0F;
        if (rodY + 86.0F > l.routeY()) {
            return;
        }
        float spacing = Math.min(62.0F, (rightW - 24.0F) / Math.max(1, maxShow));
        float rodLeft = cx - ((maxShow - 1) * spacing) * 0.5F - 24.0F;
        float rodRight = cx + ((maxShow - 1) * spacing) * 0.5F + 24.0F;

        // 悬挂在车厢右上拱肋的弧形黄铜挂旗横杆
        BufferBuilder rod = CinemaUiBridge.beginQuads(g);
        Matrix4f m = g.pose().last().pose();
        CinemaUiBridge.putStrokeSegment(rod, m, rodLeft, rodY, rodRight, rodY, 2.0F, SRETheme.withAlpha(SRETheme.GOLD, 0.85F * alpha));
        CinemaUiBridge.putDiamond(rod, m, rodLeft, rodY, 3.2F, SRETheme.withAlpha(SRETheme.GILT, alpha));
        CinemaUiBridge.putDiamond(rod, m, rodRight, rodY, 3.2F, SRETheme.withAlpha(SRETheme.GILT, alpha));
        CinemaUiBridge.finishBatch(rod, false);

        // 先检测鼠标悬停哪一面旗帜
        boolean drawerBlocked = OpeningRolePassDrawer.SHARED.isExpanded();
        for (int i = 0; i < maxShow; i++) {
            float baseFx = cx + (i - (maxShow - 1) * 0.5F) * spacing;
            if (!drawerBlocked && Math.abs(mouseX - baseFx) <= 24 && mouseY >= rodY && mouseY <= rodY + 76) {
                hoveredFlagIndex = i;
            }
        }

        float wind = stage.windIntensity();
        for (int i = 0; i < maxShow; i++) {
            SRERole role = specialRoles.get(i);
            float push = 0.0F;
            if (hoveredFlagIndex >= 0 && hoveredFlagIndex != i) {
                push = (i < hoveredFlagIndex ? -10.0F : 10.0F);
            }
            boolean isHov = (i == hoveredFlagIndex);
            float fx = cx + (i - (maxShow - 1) * 0.5F) * spacing + push;
            float archDrop = Math.abs(i - (maxShow - 1) * 0.5F) * 2.5F;
            int roleCol = role.getColor() != 0 ? (0xFF000000 | role.getColor()) : SRETheme.GOLD;

            if (isHov) {
                CinemaUiBridge.fillRadialGlow(g, fx, rodY + 34.0F, 42.0F, 48.0F,
                        SRETheme.withAlpha(roleCol, 0.36F * alpha), roleCol & 0x00FFFFFF, true);
            }
            RoleFlagRenderer.drawWavingVelvetPennantFlag(g, RoleFlagRenderer.resolveRoleSprite(role),
                    fx, rodY + archDrop, 2, roleCol, alpha, false, isHov ? 0.0F : (i - (maxShow - 1) * 0.5F) * 1.4F,
                    t, isHov ? wind * 0.35F : wind, i * 1.37F);

            String rName = MapUiGraphics.clip(font, role.getName().getString(), Math.round(spacing) + 4);
            g.drawCenteredString(font, rName, Math.round(fx), Math.round(rodY + archDrop + 74),
                    SRETheme.withAlpha(isHov ? SRETheme.GILT : SRETheme.IVORY, alpha));
        }

        // 悬停单面旗帜时浮出玻璃黄铜精简技能提示卡
        if (hoveredFlagIndex >= 0 && hoveredFlagIndex < maxShow) {
            SRERole r = specialRoles.get(hoveredFlagIndex);
            String tipTitle = "★ 本站专属职业 · " + r.getName().getString();
            String tipDesc = "装填「自选职业卡」时将自动置顶标金，可在左下角暗匣一键锁定";
            int tw = Math.min(rightW, Math.max(font.width(tipTitle), font.width(tipDesc)) + 20);
            int tx = Mth.clamp(Math.round(cx - tw * 0.5F), rightStart, width - tw - 12);
            int ty = Math.max(l.contentY(), Math.round(rodY - 38));
            UiSurface.obsidianPanel(g, tx, ty, tw, 32, SRETheme.GILT, 0.94F * alpha);
            g.drawString(font, MapUiGraphics.clip(font, tipTitle, tw - 14), tx + 8, ty + 6, SRETheme.GILT, false);
            g.drawString(font, MapUiGraphics.clip(font, tipDesc, tw - 14), tx + 8, ty + 18, SRETheme.BODY, false);
        }
    }

    // ══════════════════════════════════════════════════════════════════
    // 第二幕下半屏：抛物线鎏金高架铁路干线 × 环绕票数星珠灯塔节点
    // ══════════════════════════════════════════════════════════════════

    private void renderParabolicViaductRoute(GuiGraphics g, int mouseX, int mouseY, MapVoteLayout l,
                                             float dt, float visibility) {
        if (rows.isEmpty()) {
            return;
        }
        int y = l.routeY();
        int h = l.routeHeight();
        // 为左下角黄铜职业卡槽留出从容空间
        int left = Math.max(l.routeLeft(), width < 540 ? 152 : 186);
        int right = l.routeRight();
        if (right - left < 140) {
            left = l.routeLeft();
        }
        float center = (left + right) * 0.5F;
        float span = Math.max(120.0F, right - left);
        float archBaseY = y + h - 8.0F;
        float archRise = Math.min(20.0F, h * 0.30F);
        float t = CinemaUiBridge.motionEnabled() ? CinemaUiBridge.continuousSeconds() : 0.0F;

        // 1. 绘制抛物线双黄铜高架星轨
        BufferBuilder track = CinemaUiBridge.beginQuads(g);
        Matrix4f m = g.pose().last().pose();
        int segs = 28;
        int railGold = SRETheme.withAlpha(SRETheme.GOLD, 0.65F * visibility);
        int railDim = SRETheme.withAlpha(SRETheme.BRONZE, 0.38F * visibility);
        for (int s = 0; s < segs; s++) {
            float u0 = (s / (float) segs) * 2.0F - 1.0F;
            float u1 = ((s + 1) / (float) segs) * 2.0F - 1.0F;
            float x0 = center + u0 * (span * 0.52F);
            float x1 = center + u1 * (span * 0.52F);
            float y0 = archBaseY - (1.0F - u0 * u0) * archRise;
            float y1 = archBaseY - (1.0F - u1 * u1) * archRise;
            CinemaUiBridge.putStrokeSegment(track, m, x0, y0, x1, y1, 1.8F, railGold);
            CinemaUiBridge.putStrokeSegment(track, m, x0, y0 + 3.5F, x1, y1 + 3.5F, 1.0F, railDim);
            // 细石拱桥墩剪影
            if (s % 4 == 2) {
                CinemaUiBridge.putRect(track, m, x0 - 1.0F, y0 + 4.0F, x0 + 1.0F, height,
                        SRETheme.withAlpha(0xFF28201A, 0.35F * visibility));
            }
        }
        // 抽签彗星追站光焰！
        if (isLotterySpinning()) {
            float cometX = center;
            float cometY = archBaseY - archRise;
            CinemaUiBridge.putStrokeSegment(track, m, cometX - 48.0F, cometY + 3.0F, cometX, cometY, 4.5F,
                    SRETheme.withAlpha(0xFFFFE59E, 0.85F * visibility));
            CinemaUiBridge.finishBatch(track, true);
            CinemaUiBridge.fillRadialGlow(g, cometX, cometY - 8.0F, 56.0F, 36.0F,
                    SRETheme.withAlpha(0xFFFFE59E, 0.65F * visibility), 0x00FFE59E, true);
        } else {
            CinemaUiBridge.finishBatch(track, false);
        }

        // 2. 沿抛物线排布的发光站台灯塔 + 环绕票数星珠
        int stride = Mth.clamp(Math.round(span / Math.min(rows.size(), 5)), 76, 134);
        int hovered = (isShowingResult() || OpeningRolePassDrawer.SHARED.isExpanded()) ? -1 : stationAt(mouseX, mouseY, l);

        g.enableScissor(left - 18, y - 24, right + 18, y + h + 16);
        for (int i = 0; i < rows.size(); i++) {
            float sx = center + (i - routePosition) * stride;
            if (sx < left - 36 || sx > right + 36) {
                continue;
            }
            float norm = Mth.clamp((sx - center) / (span * 0.52F), -1.1F, 1.1F);
            float sy = archBaseY - Math.max(0.0F, 1.0F - norm * norm) * archRise;

            MapRow row = rows.get(i);
            boolean focused = (focusIndex == i);
            boolean voted = row.id().equals(votedMapId);
            row.hover = SRETheme.approach(row.hover, (hovered == i || focused) ? 1.0F : 0.0F, dt, 14.0F);
            ProceduralMapStage.StageTheme rowTheme = ProceduralMapStage.themeFor(row.id(), row.info);

            float towerR = (focused ? 16.0F : 11.5F) + row.hover * 2.5F;
            float nodeCy = sy - towerR - 5.0F - row.hover * 3.0F;
            float share = lotteryShare(row.id());
            int vCount = "random".equals(row.id())
                    ? (voteCount(row.id()) + (votingComponent() == null ? 0 : votingComponent().getUncastVoteCount()))
                    : voteCount(row.id());

            // 站台灯塔光晕
            CinemaUiBridge.fillRadialGlow(g, sx, nodeCy, towerR * 2.2F, towerR * 1.9F,
                    SRETheme.withAlpha(voted ? SRETheme.GILT : rowTheme.accentColor(),
                            (focused ? 0.36F : 0.14F + share * 0.20F) * visibility),
                    rowTheme.accentColor() & 0x00FFFFFF, true);

            // 灯塔基底、占比发光弧环与真实环绕票数星珠！
            BufferBuilder beacon = CinemaUiBridge.beginQuads(g);
            CinemaUiBridge.putStrokeSegment(beacon, m, sx, nodeCy + towerR, sx, sy, 1.6F,
                    SRETheme.withAlpha(focused ? SRETheme.GILT : SRETheme.BRONZE, visibility));
            CinemaUiBridge.putRing(beacon, m, sx, nodeCy, 0.0F, towerR,
                    SRETheme.withAlpha(0xFF0E0C15, 0.90F * visibility), 24);
            CinemaUiBridge.putRing(beacon, m, sx, nodeCy, towerR - 1.5F, towerR,
                    SRETheme.withAlpha(voted ? SRETheme.GILT : (focused ? rowTheme.accentColor() : SRETheme.BORDER), visibility), 24);
            if (share > 0.01F) {
                CinemaUiBridge.putArc(beacon, m, sx, nodeCy, towerR + 1.5F, towerR + 3.4F,
                        -90.0F, share * 360.0F,
                        SRETheme.withAlpha(voted ? SRETheme.GILT : rowTheme.glowColor(), 0.96F * visibility), 28);
            }
            // 每票一颗环绕灯塔公转的鎏金星珠（最多 10 颗）
            int beads = Math.min(10, Math.max(0, vCount));
            for (int b = 0; b < beads; b++) {
                float ba = t * (1.2F + share * 1.1F) + b * (Mth.TWO_PI / Math.max(1, beads));
                float bx = sx + Mth.cos(ba) * (towerR + 6.5F);
                float by = nodeCy + Mth.sin(ba) * (towerR + 5.2F);
                CinemaUiBridge.putDiamond(beacon, m, bx, by, 1.9F, SRETheme.withAlpha(SRETheme.GILT, visibility));
            }
            CinemaUiBridge.finishBatch(beacon, false);

            // 迷你车站地貌纹章嵌在灯塔核心
            int miniSize = Math.round(towerR * 1.38F);
            CinemaSculptAssets.draw(g, rowTheme.kind().crest,
                    Math.round(sx - miniSize * 0.5F), Math.round(nodeCy - miniSize * 0.5F),
                    miniSize, miniSize, SRETheme.withAlpha(0xFFFFFFFF, (focused ? 1.0F : 0.78F) * visibility));

            // 站名与得票百分比（简洁排布于高架线下缘）
            String label = MapUiGraphics.clip(font, row.name(), stride - 8);
            int nameCol = !row.info.canSelect() ? SRETheme.MUTED : (focused ? SRETheme.IVORY : SRETheme.BODY);
            g.drawCenteredString(font, label, Math.round(sx), Math.round(sy + 4.0F), SRETheme.withAlpha(nameCol, visibility));
            String pct = Math.round(share * 100) + "%";
            g.drawCenteredString(font, voted ? ("★ " + pct) : pct, Math.round(sx), Math.round(sy + 14.0F),
                    SRETheme.withAlpha(voted ? SRETheme.GILT : SRETheme.MUTED, visibility * 0.90F));
        }
        g.disableScissor();

        drawArrow(g, left - 14, Math.round(archBaseY - 22), "‹", focusIndex > 0, visibility);
        drawArrow(g, right + 2, Math.round(archBaseY - 22), "›", focusIndex < rows.size() - 1, visibility);
    }

    /** 按 Tab 或按钮丝滑滑出的左侧「铁道档案卷宗」抽屉（不遮视野，按需查看完整规则）。 */
    private void renderDossierDrawer(GuiGraphics g, MapVoteLayout l, float dt, float visibility) {
        float open = CinemaUiBridge.motionEnabled()
                ? dossierSpring.step(dossierOpen ? 1.0F : 0.0F, dt)
                : (dossierOpen ? 1.0F : 0.0F);
        if (open <= 0.02F || focused() == null) {
            return;
        }
        float alpha = Mth.clamp(open, 0.0F, 1.0F) * visibility;
        int dw = Mth.clamp(Math.round(width * 0.36F), 210, 340);
        int dh = Math.max(120, height - 110);
        int dx = Math.round(Mth.lerp(alpha, -dw - 16.0F, l.contentX() + 4.0F));
        int dy = l.contentY() + 4;

        UiSurface.obsidianPanel(g, dx, dy, dw, dh, SRETheme.GILT, 0.96F * alpha);
        g.drawString(font, "铁道规则卷宗 · " + MapUiGraphics.clip(font, focused().name(), dw - 110),
                dx + 12, dy + 10, SRETheme.withAlpha(SRETheme.GILT, alpha), false);
        g.drawString(font, "[Tab 关闭]", dx + dw - 62, dy + 10, SRETheme.withAlpha(SRETheme.MUTED, alpha), false);
        g.fill(dx + 10, dy + 23, dx + dw - 10, dy + 24, SRETheme.withAlpha(SRETheme.GOLD, 0.45F * alpha));

        ensureDetail(focused(), dw - 28);
        int viewTop = dy + 30;
        int viewH = Math.max(40, dh - 40);
        int lineH = 13;
        int visible = Math.max(1, viewH / lineH);
        int maxScroll = Math.max(0, detailLines.size() - visible);
        detailScroll = Mth.clamp(detailScroll, 0, maxScroll);

        g.enableScissor(dx + 8, viewTop, dx + dw - 8, viewTop + viewH);
        int end = Math.min(detailLines.size(), detailScroll + visible);
        for (int i = detailScroll; i < end; i++) {
            g.drawString(font, detailLines.get(i), dx + 12, viewTop + (i - detailScroll) * lineH,
                    SRETheme.withAlpha(SRETheme.BODY, alpha), false);
        }
        g.disableScissor();

        if (maxScroll > 0) {
            int thumbH = Math.max(16, viewH * visible / detailLines.size());
            int thumbY = viewTop + (viewH - thumbH) * detailScroll / maxScroll;
            UiSurface.scrollbar(g, dx + dw - 9, viewTop, viewH, thumbY, thumbH, false);
        }
    }

    // ══════════════════════════════════════════════════════════════════
    // 第三幕：一镜到底（急刹火星 → 联名硬卡出票 → 双颚检票钳咬口 → 蒸汽气浪 → 5 节穿云特快）
    // ══════════════════════════════════════════════════════════════════

    private void renderOneTakeDeparture(GuiGraphics g, MapVoteLayout l, float dt, float sec) {
        String winName = resultName();
        ProceduralMapStage.StageTheme winTheme = stage.activeTheme();
        float cruiseBlend = SRETheme.easeInOutCubic(Mth.clamp((sec - 1.48F) / 0.62F, 0.0F, 1.0F));

        // 0. 急刹落定迸发的白炽重力火星弧（0.0s ~ 0.65s）
        if (sec < 0.65F && CinemaUiBridge.motionEnabled()) {
            float bt = sec / 0.65F;
            float ox = width * 0.5F;
            float oy = height * 0.72F;
            BufferBuilder sp = CinemaUiBridge.beginQuads(g);
            Matrix4f m = g.pose().last().pose();
            for (int i = 0; i < 20; i++) {
                float dir = (i % 2 == 0 ? 1.0F : -1.0F) * (0.25F + (i % 7) * 0.16F);
                float vx = dir * 165.0F;
                float vy = -78.0F - (i % 5) * 28.0F;
                float px = ox + vx * bt;
                float py = oy + vy * bt + 195.0F * bt * bt;
                CinemaUiBridge.putStrokeSegment(sp, m, px, py, px - vx * 0.055F, py - (vy + 390.0F * bt) * 0.055F,
                        1.45F, SRETheme.withAlpha(i % 3 == 0 ? 0xFFFFF4D6 : SRETheme.GILT, (1.0F - bt) * 0.95F));
            }
            CinemaUiBridge.finishBatch(sp, true);
        }

        // 1. 底部 5 节 Art-Deco 午夜特快驶过胜出地图的实景活态气候（零黑屏！）
        if (sec > 0.78F) {
            float trainAlpha = SRETheme.easeOutCubic(Mth.clamp((sec - 0.78F) / 0.52F, 0.0F, 1.0F));
            float travelSec = Math.max(0.0F, sec - 0.90F);
            int railY = Math.round(height * 0.78F);
            float carH = Mth.clamp(height * 0.22F, 56.0F, 110.0F);
            float totalTrainW = carH * (240.0F / 100.0F) * 5.14F;

            float startX = -totalTrainW * 0.54F;
            float speed = 0.78F + Math.min(2.3F, travelSec * 0.70F);
            float rawShift = travelSec * (width * 0.25F) + 0.5F * Math.min(travelSec, 4.0F) * Math.min(travelSec, 4.0F) * (width * 0.088F);
            float loopSpan = totalTrainW + width + 240.0F;
            float trainOffsetX = travelSec < 3.6F
                    ? (startX + rawShift)
                    : (-totalTrainW + ((startX + rawShift + totalTrainW) % loopSpan));

            float headlightSurge = Mth.clamp((sec - 2.65F) / 2.1F, 0.0F, 0.68F);
            stage.renderExpressDeparture(g, width, height, railY, trainOffsetX, speed, headlightSurge, trainAlpha);
        }

        // 2. 实体头等硬卡车票（含职业卡暗匣联名签发副印！）
        float ticketVal = CinemaUiBridge.motionEnabled() ? ticketSpring.step(1.0F, dt) : 1.0F;
        boolean punched = sec >= 0.48F;
        boolean sealed = sec >= 0.82F;
        if (punched && !punchSoundPlayed) {
            punchSoundPlayed = true;
            playClick(1.46F);
        }
        if (sealed && !hornSoundPlayed) {
            hornSoundPlayed = true;
            playTrainHorn();
        }

        float baseW = Mth.clamp(width * 0.52F, 304.0F, 434.0F);
        float baseH = baseW * (136.0F / 360.0F);
        float targetScale = Mth.lerp(cruiseBlend, 1.0F, 0.66F);
        float drawW = baseW * targetScale;
        float drawH = baseH * targetScale;
        float cx = width * 0.5F;
        float centerY = Mth.lerp(cruiseBlend,
                height * 0.46F + (1.0F - ticketVal) * 76.0F,
                Math.max(drawH * 0.5F + 12.0F, height * 0.155F));
        int tx = Math.round(cx - drawW * 0.5F);
        int ty = Math.round(centerY - drawH * 0.5F);
        int tw = Math.round(drawW);
        int th = Math.round(drawH);

        CinemaUiBridge.fillRadialGlow(g, cx, centerY, drawW * 0.66F, drawH * 0.92F,
                SRETheme.withAlpha(winTheme.glowColor(), 0.25F), 0x00D9A441, true);

        CinemaSculptAssets.Art ticketArt = punched
                ? CinemaSculptAssets.Art.TICKET_CARD_PUNCHED
                : CinemaSculptAssets.Art.TICKET_CARD;
        if (!CinemaSculptAssets.draw(g, ticketArt, tx, ty, tw, th, -1)) {
            UiSurface.obsidianPanel(g, tx, ty, tw, th, winTheme.accentColor(), 0.96F);
        }

        // 左侧存根：车站地貌纹章
        int stubW = Math.round(tw * (96.0F / 360.0F));
        int crestSize = Math.round(Math.min(stubW * 0.66F, th * 0.60F));
        CinemaSculptAssets.draw(g, winTheme.kind().crest,
                tx + (stubW - crestSize) / 2, ty + (th - crestSize) / 2,
                crestSize, crestSize, -1);

        // 右侧票面：眉标 + 目的地大字 + 模式状态 + 职业卡联名副印章！
        int bodyX = tx + stubW + Math.round(14 * targetScale);
        int bodyW = Math.max(60, tw - stubW - Math.round(34 * targetScale));
        Component eyebrow = Component.translatable("gui.sre.map_vote.result_title");
        g.drawString(font, MapUiGraphics.clip(font, eyebrow.getString(), bodyW),
                bodyX, ty + Math.round(18 * targetScale), SRETheme.GOLD_DIM, false);

        int headlinePx = Math.max(13, Math.round(22 * targetScale));
        CinemaUiBridge.drawLeftText(g, winName, bodyX, ty + Math.round(36 * targetScale),
                headlinePx, bodyW, SRETheme.IVORY, true);

        String mode = modeName();
        Component status = sec < 1.38F
                ? Component.translatable("gui.sre.map_vote.result_countdown",
                String.format(java.util.Locale.ROOT, "%.1f", Math.max(0.0F, 1.4F - sec)))
                : Component.translatable("gui.sre.map_vote.result_departing");
        String subLine = (mode != null && !mode.isBlank()) ? (mode + "  ·  " + status.getString()) : status.getString();
        g.drawString(font, MapUiGraphics.clip(font, subLine, bodyW),
                bodyX, ty + th - Math.round(26 * targetScale), SRETheme.GILT, false);

        // 职业卡暗匣联名烫金副印章（只要装填了职业卡，立刻压印在登车票右上角，严格避开左侧眉标！）
        if (OpeningRolePassDrawer.SHARED.hasEquippedPass()) {
            String passStr = "✦ " + OpeningRolePassDrawer.SHARED.equippedPassLabel();
            int eyebrowW = font.width(MapUiGraphics.clip(font, eyebrow.getString(), bodyW));
            int availForBadge = Math.max(48, bodyW - eyebrowW - 14);
            int badgeW = Math.min(availForBadge, font.width(passStr) + 12);
            int bx = tx + tw - Math.round(22 * targetScale) - badgeW;
            int by = ty + Math.round(14 * targetScale);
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

        // 3. Articulated Skija 3× 双颚黄铜检票钳切入咬口动画（0.18s ~ 0.96s）！
        if (sec >= 0.16F && sec <= 1.02F && CinemaUiBridge.motionEnabled()) {
            float puncherW = 86.0F * targetScale;
            float puncherH = 61.0F * targetScale;
            float slideIn;
            float biteDeg = 0.0F;
            if (sec < 0.44F) {
                slideIn = SRETheme.easeOutCubic((sec - 0.16F) / 0.28F);
            } else if (sec < 0.62F) {
                slideIn = 1.0F;
                float biteT = (sec - 0.44F) / 0.18F;
                biteDeg = -Mth.sin(biteT * Mth.PI) * 9.0F;
            } else {
                slideIn = 1.0F - SRETheme.easeInOutCubic((sec - 0.62F) / 0.40F);
            }
            float px = Mth.lerp(slideIn, tx + tw + 90.0F, tx + tw + 16.0F);
            float py = ty + th * 0.50F;
            CinemaSculptAssets.drawRotated(g, CinemaSculptAssets.Art.TICKET_PUNCHER_JAW,
                    px, py, puncherW, puncherH, biteDeg, SRETheme.withAlpha(0xFFFFFFFF, Mth.clamp(slideIn * 1.3F, 0.0F, 1.0F)));
        }

        // 咬口瞬间闪光 + 空气阻力飘落纸屑（0.48s ~ 1.15s）
        if (punched && sec < 1.15F && CinemaUiBridge.motionEnabled()) {
            float pt = (sec - 0.48F) / 0.67F;
            float punchX = tx + tw - 4.0F;
            float punchY = ty + th * 0.50F;
            if (pt < 0.30F) {
                float flash = 1.0F - pt / 0.30F;
                CinemaUiBridge.fillRadialGlow(g, punchX, punchY, 28.0F, 28.0F,
                        SRETheme.withAlpha(0xFFFFF3CC, flash * 0.90F), 0x00FFF3CC, true);
            }
            BufferBuilder chips = CinemaUiBridge.beginQuads(g);
            Matrix4f m = g.pose().last().pose();
            for (int i = 0; i < 10; i++) {
                float sway = Mth.sin(pt * 9.0F + i * 1.4F) * 6.0F;
                float dx = (14.0F + i * 7.0F) * pt + sway;
                float dy = (i - 4.0F) * 6.0F * pt + 46.0F * pt * pt;
                CinemaUiBridge.putDiamond(chips, m, punchX + dx, punchY + dy, 2.3F * (1.0F - pt * 0.45F),
                        SRETheme.withAlpha(i % 2 == 0 ? SRETheme.IVORY : SRETheme.GILT, 1.0F - pt));
            }
            CinemaUiBridge.finishBatch(chips, true);
        }

        // 4. 绯红滴蜡火漆印章砸落（0.82s）
        if (sealed) {
            float sealVal = CinemaUiBridge.motionEnabled() ? sealSpring.step(1.0F, dt) : 1.0F;
            float sx = tx + stubW;
            float sy = ty + th * 0.72F;
            float stampSize = 54.0F * targetScale;
            float impactScale = (1.0F + Math.max(0.0F, 1.0F - sealVal) * 0.44F) * Mth.clamp(sealVal, 0.0F, 1.06F);
            UiSurface.drawWaxSeal(g, font, sx, sy, stampSize,
                    Component.translatable("gui.sre.map_vote.seal_depart").getString(),
                    UiSurface.SealStyle.CRIMSON, impactScale, Mth.clamp(sealVal, 0.0F, 1.0F));
        }

        // 5. 鸣笛后白金蒸汽气浪横涌掀幕（0.82s ~ 1.88s，全程零黑屏！）
        if (sec >= 0.82F && sec <= 1.88F && CinemaUiBridge.motionEnabled()) {
            float steamProgress = (sec - 0.82F) / 1.06F;
            stage.renderVolumetricSteamSweep(g, width, height, steamProgress, 0.95F);
        }

        if (cruiseBlend > 0.02F) {
            CinemaUiBridge.drawLetterbox(g, cruiseBlend * 0.36F);
        }
    }

    private void drawArrow(GuiGraphics g, int x, int y, String label, boolean enabled, float alpha) {
        drawScaled(g, Component.literal(label), x + 2, y + 2, 1.6F,
                SRETheme.withAlpha(enabled ? SRETheme.GILT : SRETheme.MUTED, (enabled ? 0.95F : 0.30F) * alpha));
    }

    private float postLotterySeconds() {
        if (!isShowingResult()) {
            return 0.0F;
        }
        long spin = lotteryAnimated ? LOTTERY_SPIN_MS : 0L;
        return Math.max(0.0F, (System.currentTimeMillis() - resultStartedAt - spin) / 1000.0F);
    }

    private float resultOverlayProgress() {
        if (!isShowingResult() || isLotterySpinning()) {
            return 0.0F;
        }
        return SRETheme.easeOutCubic(Mth.clamp(postLotterySeconds() / 0.35F, 0.0F, 1.0F));
    }

    private boolean isLotterySpinning() {
        return isShowingResult() && lotteryAnimated && (System.currentTimeMillis() - resultStartedAt) < LOTTERY_SPIN_MS;
    }

    private void advanceLottery() {
        if (!isShowingResult() || !lotteryAnimated || rows.isEmpty()) {
            return;
        }
        float t = Mth.clamp((System.currentTimeMillis() - resultStartedAt) / (float) LOTTERY_SPIN_MS, 0.0F, 1.0F);
        if (t >= 0.99F && brakeSparkAt == 0L) {
            brakeSparkAt = System.currentTimeMillis();
        }
        float eased = 1.0F - (float) Math.pow(1.0F - t, 3.0F);
        int step = Math.min(lotterySteps, (int) Math.floor(lotterySteps * eased));
        if (step != lotteryLastStep) {
            lotteryLastStep = step;
            int target = t >= 0.99F ? indexOf(resultMapId) : (lotteryStartIndex + step) % rows.size();
            if (target >= 0) {
                setFocus(target);
            }
            routePosition = focusIndex;
            playClick(1.34F - 0.45F * t);
        }
    }

    private float lotteryShare(String id) {
        var voting = votingComponent();
        return voting == null ? ("random".equals(id) ? 1.0F : 0.0F) : voting.getLotteryShare(id);
    }

    private Component voteLabel(String id, boolean detailed) {
        var voting = votingComponent();
        int percent = Math.round(lotteryShare(id) * 100);
        if ("random".equals(id)) {
            int uncast = voting == null ? 0 : voting.getUncastVoteCount();
            return detailed
                    ? Component.translatable("gui.sre.map_vote.random_breakdown", voteCount(id), uncast, percent)
                    : Component.translatable("gui.sre.map_vote.random_percent", voteCount(id) + uncast, percent);
        }
        return Component.translatable("gui.sre.map_vote.votes_percent", voteCount(id), percent);
    }

    private int stationAt(double mouseX, double mouseY, MapVoteLayout l) {
        if (rows.isEmpty()) {
            return -1;
        }
        int left = Math.max(l.routeLeft(), width < 540 ? 152 : 186);
        int right = l.routeRight();
        if (right - left < 140) {
            left = l.routeLeft();
        }
        if (mouseX < left - 18 || mouseX >= right + 18
                || mouseY < l.routeY() - 26 || mouseY >= l.routeY() + l.routeHeight() + 18) {
            return -1;
        }
        float center = (left + right) * 0.5F;
        float span = Math.max(120.0F, right - left);
        int stride = Mth.clamp(Math.round(span / Math.min(rows.size(), 5)), 76, 134);
        int index = Math.round((float) ((mouseX - center) / stride + routePosition));
        if (index < 0 || index >= rows.size()) {
            return -1;
        }
        float sx = center + (index - routePosition) * stride;
        return Math.abs(mouseX - sx) <= Math.max(28.0F, stride * 0.46F) ? index : -1;
    }

    // ==================== 交互输入（全程保持职业卡暗匣优先！） ====================

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        // 无论第二幕还是第三幕发车等待期，黄铜职业卡暗匣始终可交互！
        if (OpeningRolePassDrawer.SHARED.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        if (isShowingResult()) {
            return true;
        }
        if (button == 0) {
            if (inside(mouseX, mouseY, dossierBtnX, dossierBtnY, dossierBtnW, dossierBtnH)) {
                dossierOpen = !dossierOpen;
                playClick(dossierOpen ? 1.18F : 0.96F);
                return true;
            }
            if (inside(mouseX, mouseY, voteStampBtnX, voteStampBtnY, voteStampBtnW, voteStampBtnH)) {
                submitFocused();
                return true;
            }
            if (dossierOpen) {
                int dw = Mth.clamp(Math.round(width * 0.36F), 210, 340);
                if (mouseX > MapVoteLayout.of(width, height).contentX() + dw + 8) {
                    dossierOpen = false;
                    playClick(0.95F);
                    return true;
                }
                return true;
            }
            MapVoteLayout l = MapVoteLayout.of(width, height);
            int index = stationAt(mouseX, mouseY, l);
            if (index >= 0) {
                handleMapClick(index);
                return true;
            }
            int left = Math.max(l.routeLeft(), width < 540 ? 152 : 186);
            int right = l.routeRight();
            if (mouseY >= l.routeY() - 16 && mouseY < l.routeY() + l.routeHeight() + 12) {
                if (mouseX >= left - 24 && mouseX < left) {
                    moveFocus(-1);
                    return true;
                }
                if (mouseX >= right && mouseX < right + 24) {
                    moveFocus(1);
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (OpeningRolePassDrawer.SHARED.mouseScrolled(mouseX, mouseY, verticalAmount)) {
            return true;
        }
        if (isShowingResult()) {
            return true;
        }
        if (dossierOpen && !detailLines.isEmpty() && verticalAmount != 0) {
            detailScroll = Mth.clamp(detailScroll + (verticalAmount < 0 ? 2 : -2), 0, Math.max(0, detailLines.size() - 1));
            return true;
        }
        double amount = verticalAmount != 0 ? verticalAmount : -horizontalAmount;
        if (amount != 0) {
            moveFocus(amount < 0 ? 1 : -1);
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
        if (keyCode == GLFW.GLFW_KEY_TAB) {
            dossierOpen = !dossierOpen;
            playClick(dossierOpen ? 1.18F : 0.96F);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE && dossierOpen) {
            dossierOpen = false;
            playClick(0.95F);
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
            case GLFW.GLFW_KEY_HOME -> {
                moveFocus(-focusIndex);
                return true;
            }
            case GLFW.GLFW_KEY_END -> {
                moveFocus(rows.size() - 1 - focusIndex);
                return true;
            }
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER, GLFW.GLFW_KEY_SPACE -> {
                submitFocused();
                return true;
            }
            case GLFW.GLFW_KEY_PAGE_UP -> {
                detailScroll = Math.max(0, detailScroll - DETAIL_PAGE_LINES);
                return true;
            }
            case GLFW.GLFW_KEY_PAGE_DOWN -> {
                detailScroll = Math.min(Math.max(0, detailLines.size()), detailScroll + DETAIL_PAGE_LINES);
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
        if (isShowingResult() && System.currentTimeMillis() - resultStartedAt > RESULT_SAFETY_CLOSE_MS
                && minecraft != null) {
            minecraft.setScreen(null);
        }
        if (!isShowingResult() && hasMissingIntros() && !MapIntroClientCache.getCandidateIds().isEmpty()
                && System.currentTimeMillis() - lastIntroRequestAt > INTRO_REQUEST_RETRY_MS) {
            requestMapIntrosIfEmpty();
        }
    }

    private void handleMapClick(int index) {
        long now = System.currentTimeMillis();
        boolean doubleClick = index == lastMapClickIndex && now - lastMapClickAt <= DOUBLE_CLICK_MS;
        lastMapClickIndex = index;
        lastMapClickAt = now;
        if (index != focusIndex) {
            moveFocus(index - focusIndex);
        }
        if (doubleClick) {
            submitFocused();
        }
    }

    private void moveFocus(int direction) {
        if (rows.isEmpty()) {
            return;
        }
        int next = Mth.clamp(focusIndex + direction, 0, rows.size() - 1);
        if (next == focusIndex) {
            return;
        }
        setFocus(next);
        playClick(1.15F);
    }

    private void setFocus(int index) {
        if (rows.isEmpty()) {
            return;
        }
        focusIndex = Mth.clamp(index, 0, rows.size() - 1);
        selectionChangedAt = System.currentTimeMillis();
        refreshFocusedMetadata();
    }

    private void refreshFocusedMetadata() {
        summary = MapCapabilitySummary.forMap(targetMapId());
        detailCacheKey = "";
        detailScroll = 0;
        MapDisplayInfo info = targetInfo();
        specialRoles = info == null ? List.of() : MapSpecialRoleLines.gatherRoles(info);
    }

    private void ensureDetail(MapRow row, int wrapW) {
        if (row == null) {
            detailLines = List.of();
            detailCacheKey = "";
            return;
        }
        String key = row.id() + "|" + wrapW;
        if (key.equals(detailCacheKey)) {
            return;
        }
        boolean sameRow = detailCacheKey.startsWith(row.id() + "|");
        detailCacheKey = key;
        detailLines = MapIntroDetail.build(font, Math.max(60, wrapW), row.info, false);
        if (!sameRow) {
            detailScroll = 0;
        }
    }

    private boolean canVote() {
        MapRow row = focused();
        var voting = votingComponent();
        return row != null && voting != null && voting.isVotingActive()
                && !voting.isVotingPaused() && !voting.isVotingSystemPaused() && row.info.canSelect();
    }

    private void submitFocused() {
        if (!canVote() || focused().id().equals(votedMapId)) {
            return;
        }
        ClientPlayNetworking.send(new VoteForMapPayload(focused().id()));
        votedMapId = focused().id();
        voteStampedAt = System.currentTimeMillis();
        playClick(0.95F);
    }

    private void playClick(float pitch) {
        if (minecraft != null) {
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), pitch, 0.42F));
        }
    }

    private void playTrainHorn() {
        if (minecraft != null) {
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(TMMSounds.AMBIENT_TRAIN_HORN, 1.0F, 0.34F));
        }
    }

    private MapRow focused() {
        return rows.isEmpty() ? null : rows.get(Mth.clamp(focusIndex, 0, rows.size() - 1));
    }

    private String targetMapId() {
        if (resultMapId != null && !isLotterySpinning()) {
            return resultMapId;
        }
        if (focused() != null) {
            return focused().id();
        }
        var candidates = MapIntroClientCache.getCandidateIds();
        return candidates.isEmpty() ? null : candidates.getFirst();
    }

    private MapDisplayInfo targetInfo() {
        String id = targetMapId();
        if (id == null) {
            return null;
        }
        int idx = indexOf(id);
        if (idx >= 0) {
            return rows.get(idx).info;
        }
        return MapIntroClientCache.get(id);
    }

    private int indexOf(String id) {
        if (id == null) {
            return -1;
        }
        for (int i = 0; i < rows.size(); i++) {
            if (rows.get(i).id().equals(id)) {
                return i;
            }
        }
        return -1;
    }

    private String resultName() {
        int index = indexOf(resultMapId);
        if (index >= 0) {
            return rows.get(index).name();
        }
        MapDisplayInfo map = MapIntroClientCache.get(resultMapId);
        String value = map == null ? resultMapId : map.displayName();
        return value == null || value.isBlank() ? String.valueOf(resultMapId)
                : Component.translatableWithFallback(value, value).getString();
    }

    private MapVotingComponent votingComponent() {
        return minecraft == null || minecraft.level == null ? null : MapVotingComponent.KEY.get(minecraft.level);
    }

    private int remainingSeconds() {
        var voting = votingComponent();
        return voting == null || !voting.isVotingActive() ? -1 : Math.max(0, (voting.getVotingTimeLeft() + 19) / 20);
    }

    private int voteCount(String id) {
        var voting = votingComponent();
        return voting == null ? 0 : voting.getVoteCount(id);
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

    private static Component capacity(MapRow row) {
        int min = row.info.minCount();
        int max = row.info.maxCount();
        if (min > 0 && max > 0) return Component.translatable("gui.sre.map_vote.capacity", min, max);
        if (max > 0) return Component.translatable("gui.sre.map_vote.capacity_max", max);
        return Component.translatable("gui.sre.map_vote.capacity_unlimited");
    }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private void drawScaled(GuiGraphics g, Component text, float x, float y, float scale, int color) {
        if ((color >>> 24) <= 3) {
            return;
        }
        g.pose().pushPose();
        g.pose().translate(x, y, 0.0F);
        g.pose().scale(scale, scale, 1.0F);
        g.drawString(font, text, 0, 0, color, false);
        g.pose().popPose();
    }

    private static final class MapRow {
        private final MapDisplayInfo info;
        private float hover;

        private MapRow(MapDisplayInfo info) {
            this.info = info;
        }

        private String id() {
            return info.id();
        }

        private String name() {
            String value = info.displayName();
            return value == null || value.isBlank() ? id()
                    : Component.translatableWithFallback(value, value).getString();
        }

        private Component description() {
            String value = info.description();
            return value == null || value.isBlank()
                    ? Component.translatable("gui.sre.map_vote.no_description")
                    : Component.translatableWithFallback(value, value);
        }
    }
}
