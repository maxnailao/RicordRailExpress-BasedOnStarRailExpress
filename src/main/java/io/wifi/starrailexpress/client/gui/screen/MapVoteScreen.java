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
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * <b>第二～三幕 · 零地图背景图 · 午夜铁道舆图投票与五节列车启程剧场</b>。
 *
 * <p>
 * 完全脱离静态地图背景图，利用 {@link ProceduralMapStage} 将 {@link MapDisplayInfo} 的气象/地貌/重力/水域/坠机
 * 与专属职业元数据实时转化为纯 2D 视差动态舞台、Skija 3× 车站纹章与 2× 专属角色旗帜展架；
 * 定票后依次上演「轨面光束追站抽签 → 实体硬卡车票打孔与滴蜡火漆盖印 → 五节 Art-Deco 午夜特快驶过动态气候高架桥」
 * 三段式零黑屏发车演出，随后顺滑移交给世界运镜与原版职业报幕。
 * </p>
 */
public class MapVoteScreen extends Screen {
    private static final long LOTTERY_SPIN_MS = 1_100L;
    private static final long TICKET_PHASE_MS = 1_450L;
    private static final long DOUBLE_CLICK_MS = 400L;
    /** 客户端自卫：结果页停留超过该时长仍未开局则自动关闭，防止界面顶住不消失。 */
    private static final long RESULT_SAFETY_CLOSE_MS = 10_000L;
    private static final int DETAIL_PAGE_LINES = 8;
    private static final int INTRO_REQUEST_MAX_ATTEMPTS = 8;
    private static final long INTRO_REQUEST_RETRY_MS = 2_000L;

    private final ProceduralMapStage stage = new ProceduralMapStage();
    private final FrameClock clock = new FrameClock();
    private final Spring ticketSpring = new Spring(0.0F, 260.0F, 19.0F);
    private final Spring sealSpring = new Spring(0.0F, 340.0F, 17.0F);
    private final List<MapRow> rows = new ArrayList<>();

    private int focusIndex;
    private String votedMapId;
    private String resultMapId;
    private long resultStartedAt;
    private long selectionChangedAt;
    private long voteStampedAt;
    private float routePosition;
    private int maxSecondsSeen = 30;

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
        punchSoundPlayed = false;
        hornSoundPlayed = false;
        ticketSpring.snap(0.0F);
        sealSpring.snap(0.0F);
        int index = indexOf(mapId);
        lotteryAnimated = normalPage && rows.size() >= 2 && index >= 0;
        lotteryStartIndex = focusIndex;
        lotteryLastStep = 0;
        lotterySteps = rows.size() * 3 + Math.floorMod(index - focusIndex, Math.max(1, rows.size()));
        if (!lotteryAnimated && index >= 0 && index != focusIndex) {
            setFocus(index);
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
        return !isShowingResult();
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // 全屏程序化零底图舞台：由 render() 同步更新并绘制，彻底消除原版模糊遮罩与黑底闪屏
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
        float speedMul = isShowingResult() && !isLotterySpinning() ? 2.4F : 0.85F;
        stage.update(dt, normMx, normMy, speedMul);

        // 1. 全屏零贴图动态地貌气象与铁道舆图底幕
        float horizonRatio = isShowingResult() && !isLotterySpinning() ? 0.66F : 0.72F;
        stage.renderStage(g, width, height, horizonRatio, 1.0F);

        routePosition = SRETheme.approach(routePosition, focusIndex, dt, 13.0F);
        MapVoteLayout l = MapVoteLayout.of(width, height);
        super.render(g, mouseX, mouseY, partialTick);

        int rem = remainingSeconds();
        if (rem > maxSecondsSeen) {
            maxSecondsSeen = rem;
        }

        // 2. 顶部车站进度与怀表（发车第三阶段时自然淡出让位给目的地车票横幅）
        float postLotterySec = postLotterySeconds();
        float headerFade = isShowingResult()
                ? (1.0F - SRETheme.easeOutCubic(Mth.clamp((postLotterySec - 1.25F) / 0.45F, 0.0F, 1.0F)))
                : 1.0F;
        if (headerFade > 0.04F) {
            VoteFlowFrame.renderProgress(g, font, l.board(), isShowingResult() ? 2 : 1, modeName(),
                    isShowingResult() ? -1 : rem, maxSecondsSeen);
        }

        // 3. 正常投票浏览与抽签阶段
        float resultOverlay = resultOverlayProgress();
        if (resultOverlay < 0.99F) {
            float browseAlpha = 1.0F - resultOverlay;
            renderDestinationBriefing(g, l, browseAlpha);
            renderFocalCrestAndRoleFlags(g, l, browseAlpha);
            renderRailwayRoute(g, mouseX, mouseY, l, dt, browseAlpha);
            renderFooterHint(g, l, browseAlpha);
        }

        // 4. 定票后三段式纯 2D 发车演出（零黑屏！）
        if (isShowingResult() && !isLotterySpinning()) {
            renderDepartureCinema(g, l, dt, postLotterySec);
        }

        VoteFlowTransition.render(g, width, height);
    }

    // ══════════════════════════════════════════════════════════════════
    // 投票浏览区：左侧无框简报 + 右侧车站纹章与 2× 地图专属角色旗帜
    // ══════════════════════════════════════════════════════════════════

    private void renderDestinationBriefing(GuiGraphics g, MapVoteLayout l, float visibility) {
        MapRow row = focused();
        if (row == null) {
            VoteFlowFrame.scaledCentered(g, font, Component.translatable("gui.sre.map_vote.empty"),
                    width / 2.0F, height / 2.0F, 1.0F, SRETheme.withAlpha(SRETheme.MUTED, visibility));
            return;
        }

        float enter = SRETheme.easeOutCubic((System.currentTimeMillis() - selectionChangedAt) / 280.0F);
        float alpha = enter * visibility;
        if (alpha <= 0.02F) {
            return;
        }

        int x = l.contentX() + 6;
        int y = l.contentY() + 6;
        int infoW = l.infoWidth();
        int infoH = l.contentHeight() - 6;

        // 连续柔和的边缘暗幕（无边框盒子）确保各种气象背景下文字清晰
        int washW = infoW + 44;
        for (int band = 0; band < 18; band++) {
            float k = 1.0F - band / 18.0F;
            int bx0 = x - 14 + band * washW / 18;
            int bx1 = x - 14 + (band + 1) * washW / 18;
            g.fill(bx0, y - 6, bx1, y + infoH,
                    SRETheme.withAlpha(0xFF090A10, 0.72F * k * k * visibility));
        }

        ProceduralMapStage.StageTheme th = stage.activeTheme();
        int shiftX = Math.round((1.0F - enter) * 12.0F);

        // 站点眉标
        Component eyebrow = Component.translatable("gui.sre.map_vote.destination", String.format("%02d", focusIndex + 1));
        g.drawString(font, eyebrow, x + shiftX, y, SRETheme.withAlpha(th.accentColor(), alpha), false);

        // 地图大标题
        String nameStr = row.name();
        int titleSize = l.compact() ? 18 : 24;
        int titleY = y + 14;
        CinemaUiBridge.drawLeftText(g, nameStr, x + shiftX, titleY, titleSize, infoW - 10,
                SRETheme.withAlpha(SRETheme.IVORY, alpha), true);

        int textY = titleY + titleSize + 8;
        int bottom = y + infoH - 2;

        g.enableScissor(x - 2, y, x + infoW + 2, y + infoH);

        // 容量与实时得票统计
        Component meta = "random".equals(row.id())
                ? voteLabel(row.id(), true)
                : Component.empty().append(capacity(row)).append("  ·  ").append(voteLabel(row.id(), false));
        g.drawString(font, MapUiGraphics.clip(font, meta.getString(), infoW - 8),
                x + shiftX, textY, SRETheme.withAlpha(SRETheme.GILT, alpha), false);
        textY += 14;

        // 图形化核心机制胶囊标签（雪暴/沙暴/水下/低重/坠机/摇铃/小游戏）
        textY = renderMechanicChips(g, row.info, x + shiftX, textY, infoW - 10, th.accentColor(), alpha);

        // 动态延伸的黄铜细轨
        g.fill(x, textY, x + Math.round(Math.min(200, infoW - 12) * enter), textY + 1,
                SRETheme.withAlpha(th.accentColor(), 0.70F * alpha));
        textY += 8;

        // 简明地图简介
        int maxDescLines = Math.min(2, Math.max(0, (bottom - textY - 24) / 13));
        var descLines = font.split(row.description(), Math.max(60, infoW - 12));
        for (int i = 0; i < Math.min(maxDescLines, descLines.size()); i++) {
            g.drawString(font, descLines.get(i), x + shiftX, textY, SRETheme.withAlpha(SRETheme.BODY, alpha), false);
            textY += 13;
        }
        textY += 5;

        if ("random".equals(row.id())) {
            for (var line : font.split(Component.translatable("gui.sre.map_vote.random_rules"), Math.max(60, infoW - 12))) {
                if (textY + 10 > bottom) break;
                g.drawString(font, line, x, textY, SRETheme.withAlpha(SRETheme.MUTED, alpha), false);
                textY += 13;
            }
            g.disableScissor();
            return;
        }

        if (l.compact()) {
            if (summary != null) {
                for (Component rule : summary.ruleLines(2)) {
                    if (textY + 10 > bottom) break;
                    CinemaUiBridge.drawDiamond(g, x + 3, textY + 4, 2, SRETheme.withAlpha(th.accentColor(), alpha));
                    g.drawString(font, MapUiGraphics.clip(font, rule.getString(), infoW - 18),
                            x + 11, textY, SRETheme.withAlpha(SRETheme.MUTED, alpha), false);
                    textY += 14;
                }
            }
            g.disableScissor();
            return;
        }

        // 完整属性详情（支持 PageUp/PageDown 与左侧区域滚轮）
        ensureDetail(row, infoW - 22);
        int lineH = 13;
        int viewTop = textY;
        int viewH = Math.max(0, bottom - viewTop);
        int visible = Math.max(1, viewH / lineH);
        int maxScroll = Math.max(0, detailLines.size() - visible);
        detailScroll = Mth.clamp(detailScroll, 0, maxScroll);
        int end = Math.min(detailLines.size(), detailScroll + visible);
        for (int i = detailScroll; i < end; i++) {
            g.drawString(font, detailLines.get(i), x, viewTop + (i - detailScroll) * lineH,
                    SRETheme.withAlpha(SRETheme.BODY, alpha * 0.92F), false);
        }
        if (maxScroll > 0) {
            int trackH = visible * lineH;
            int thumbH = Math.max(14, trackH * visible / detailLines.size());
            int thumbY = viewTop + (trackH - thumbH) * detailScroll / maxScroll;
            UiSurface.scrollbar(g, x + infoW - 7, viewTop, trackH, thumbY, thumbH, false);
        }
        g.disableScissor();
    }

    private int renderMechanicChips(GuiGraphics g, MapDisplayInfo info, int x, int y, int maxW, int accent, float alpha) {
        if (info == null || "random".equals(info.id())) {
            return y;
        }
        List<String> chips = new ArrayList<>();
        if (info.blizzardEnabled()) chips.add("暴风雪");
        else if (info.snowEnabled()) chips.add("降雪");
        if (info.sandstormEnabled()) chips.add("沙尘暴");
        else if (info.sandEnabled()) chips.add("荒漠");
        if (info.enableOxygenDrowning() || info.canUnderWater()) chips.add("水下潜行");
        if (info.planeCrashEventEnabled()) chips.add("坠机事件");
        if (info.displayGravityLow()) chips.add("低重力");
        else if (info.displayGravityChanged()) chips.add("异变重力");
        if (info.bellMeetingEnabled()) chips.add("摇铃会议");
        if (info.minigameQuestEnabled()) chips.add("小游戏任务");
        if (chips.isEmpty()) {
            return y;
        }
        int cx = x;
        int shown = 0;
        for (String chip : chips) {
            int cw = font.width(chip) + 12;
            if (cx + cw > x + maxW || shown >= 4) {
                break;
            }
            UiSurface.roundRect(g, cx, y, cx + cw, y + 14, 2, SRETheme.withAlpha(0xFF14111A, 0.85F * alpha));
            UiSurface.roundBorder(g, cx, y, cx + cw, y + 14, 2, 1, SRETheme.withAlpha(accent, 0.72F * alpha));
            g.drawString(font, chip, cx + 6, y + 3, SRETheme.withAlpha(SRETheme.IVORY, alpha), false);
            cx += cw + 5;
            shown++;
        }
        return y + 19;
    }

    /** 右侧零贴图主视觉：旋转星盘 + 3× Skija 车站地貌纹章 + 2× 地图专属职业旗帜展架 + 投票火漆印。 */
    private void renderFocalCrestAndRoleFlags(GuiGraphics g, MapVoteLayout l, float visibility) {
        MapRow row = focused();
        if (row == null || visibility <= 0.02F) {
            return;
        }
        int rightX = l.contentX() + l.infoWidth() + 18;
        int rightW = l.contentX() + l.contentWidth() - rightX;
        if (rightW < 110) {
            return;
        }

        float enter = SRETheme.easeOutCubic((System.currentTimeMillis() - selectionChangedAt) / 300.0F);
        float alpha = visibility * enter;
        ProceduralMapStage.StageTheme th = stage.activeTheme();

        float cx = rightX + rightW * 0.52F;
        boolean hasSpecialRoles = !specialRoles.isEmpty() && !l.compact();
        float cy = l.contentY() + (hasSpecialRoles ? l.contentHeight() * 0.34F : l.contentHeight() * 0.48F);
        int crestSize = Mth.clamp(Math.min(rightW - 30, l.contentHeight() / (hasSpecialRoles ? 2 : 1) - 18), 68, 114);

        // 背后旋转双星盘与地貌主题径向冲光
        float spin = CinemaUiBridge.motionEnabled() ? CinemaUiBridge.continuousSeconds() * 9.0F : 0.0F;
        CinemaUiBridge.fillRadialGlow(g, cx, cy, crestSize * 1.15F, crestSize * 1.05F,
                SRETheme.withAlpha(th.glowColor(), 0.28F * alpha),
                SRETheme.withAlpha(th.glowColor(), 0.0F), true);
        CinemaUiBridge.drawSpinningSprite(g, SpriteId.OUTER_DIAL, Math.round(cx), Math.round(cy),
                Math.round(crestSize * 1.48F), spin, SRETheme.withAlpha(th.accentColor(), 0.30F * alpha));
        CinemaUiBridge.drawSpinningSprite(g, SpriteId.INNER_DIAL, Math.round(cx), Math.round(cy),
                Math.round(crestSize * 1.16F), -spin * 1.4F, SRETheme.withAlpha(SRETheme.GILT, 0.22F * alpha));

        // 3× 超采样 Skija 车站地貌纹章
        float scaleIn = 0.88F + 0.12F * enter;
        int drawW = Math.round(crestSize * scaleIn);
        CinemaSculptAssets.draw(g, th.kind().crest,
                Math.round(cx - drawW * 0.5F), Math.round(cy - drawW * 0.5F),
                drawW, drawW, SRETheme.withAlpha(0xFFFFFFFF, alpha));

        // 若已投该图：在纹章右下角印上立体绯红滴蜡火漆印
        if (row.id().equals(votedMapId)) {
            float stampAnim = SRETheme.easeOutBack(Mth.clamp((System.currentTimeMillis() - voteStampedAt) / 360.0F, 0.0F, 1.0F));
            UiSurface.drawWaxSeal(g, font, cx + drawW * 0.42F, cy + drawW * 0.34F, 48.0F,
                    Component.translatable("gui.sre.vote_flow.voted").getString(),
                    UiSurface.SealStyle.CRIMSON, 0.72F + 0.28F * stampAnim, visibility);
        }

        // 地图专属特殊职业旗帜展架（2× 清晰像素专属旗帜 + 职业名）
        if (hasSpecialRoles) {
            int maxShow = Math.min(specialRoles.size(), Math.max(2, rightW / 54));
            int shelfY = Math.round(cy + crestSize * 0.62F) + 10;
            if (shelfY + 54 < l.routeY() - 6) {
                Component title = Component.translatable("gui.sre.map_vote.special_roles");
                g.drawCenteredString(font, title, Math.round(cx), shelfY,
                        SRETheme.withAlpha(SRETheme.GOLD_DIM, alpha));
                CinemaUiBridge.drawDivider(g, Math.round(cx), shelfY + 11, Math.min(rightW - 24, 150), alpha * 0.65F);

                int slotW = Math.min(54, Math.max(40, (rightW - 12) / maxShow));
                int startX = Math.round(cx - (maxShow * slotW) * 0.5F);
                int flagY = shelfY + 17;
                for (int i = 0; i < maxShow; i++) {
                    SRERole role = specialRoles.get(i);
                    int slotCx = startX + i * slotW + slotW / 2;
                    int roleCol = role.getColor() != 0 ? (0xFF000000 | role.getColor()) : SRETheme.GOLD;
                    int fw = RoleFlagRenderer.BASE_WIDTH * 2;
                    int pad = 3;
                    RoleFlagRenderer.drawFramedFlag(g, RoleFlagRenderer.resolveRoleSprite(role),
                            slotCx - (fw + pad * 2) / 2, flagY, 2, roleCol, alpha, false);
                    String rName = MapUiGraphics.clip(font, role.getName().getString(), slotW - 4);
                    g.drawCenteredString(font, rName, slotCx, flagY + RoleFlagRenderer.BASE_HEIGHT * 2 + 8,
                            SRETheme.withAlpha(SRETheme.IVORY, alpha * 0.92F));
                }
            }
        }
    }

    // ══════════════════════════════════════════════════════════════════
    // 底部发光黄铜铁路路线与站台信标节点
    // ══════════════════════════════════════════════════════════════════

    private void renderRailwayRoute(GuiGraphics g, int mouseX, int mouseY, MapVoteLayout l, float dt, float visibility) {
        int y = l.routeY();
        int h = l.routeHeight();
        int left = l.routeLeft();
        int right = l.routeRight();
        int stride = l.stationWidth() + 8;
        float center = (left + right) * 0.5F;
        float trackY = y + h - 10.0F;

        // 连续双黄铜铁轨底线
        g.fill(l.contentX(), Math.round(trackY), l.contentX() + l.contentWidth(), Math.round(trackY) + 1,
                SRETheme.withAlpha(SRETheme.GOLD, 0.42F * visibility));
        g.fill(l.contentX(), Math.round(trackY) + 2, l.contentX() + l.contentWidth(), Math.round(trackY) + 3,
                SRETheme.withAlpha(SRETheme.BORDER, 0.30F * visibility));

        // 抽签光束追站：一道暖金探照光团沿着底轨高速扫过当前高亮站台！
        if (isLotterySpinning()) {
            CinemaUiBridge.fillRadialGlow(g, center, y + h * 0.5F, l.stationWidth() * 0.85F, h * 0.72F,
                    SRETheme.withAlpha(0xFFFFDF95, 0.48F * visibility), 0x00FFDF95, true);
        }

        g.enableScissor(left, y - 6, right, y + h + 6);
        g.pose().pushPose();
        g.pose().translate(0.0F, (1.0F - visibility) * 20.0F, 0.0F);
        int hovered = isShowingResult() ? -1 : stationAt(mouseX, mouseY, l);

        for (int i = 0; i < rows.size(); i++) {
            int sw = l.stationWidth();
            int x = Math.round(center + (i - routePosition) * stride - sw * 0.5F);
            if (x + sw < left - 12 || x > right + 12) {
                continue;
            }
            MapRow row = rows.get(i);
            boolean focused = (focusIndex == i);
            boolean voted = row.id().equals(votedMapId);
            row.hover = SRETheme.approach(row.hover, (hovered == i || focused) ? 1.0F : 0.0F, dt, 14.0F);

            ProceduralMapStage.StageTheme rowTheme = ProceduralMapStage.themeFor(row.id(), row.info);
            int top = y + 3 - Math.round(row.hover * 4.0F);
            int cardH = Math.max(36, h - 16);

            // 站台卡片（曜石玻璃 + 悬停抬升 + 中心延展主题光轨）
            UiSurface.controlCard(g, x, top, sw, cardH, row.hover, focused, row.info.canSelect(),
                    rowTheme.accentColor(), visibility * 0.92F);

            // 左侧迷你得票占比发光弧环（OpenGL putArc）
            float share = lotteryShare(row.id());
            float nodeCx = x + 13.0F;
            float nodeCy = top + cardH * 0.5F;
            BufferBuilder arcBuf = CinemaUiBridge.beginQuads(g);
            Matrix4f m = g.pose().last().pose();
            CinemaUiBridge.putRing(arcBuf, m, nodeCx, nodeCy, 5.5F, 7.0F,
                    SRETheme.withAlpha(SRETheme.BORDER, 0.48F * visibility), 20);
            if (share > 0.01F) {
                CinemaUiBridge.putArc(arcBuf, m, nodeCx, nodeCy, 5.2F, 7.2F, -90.0F, share * 360.0F,
                        SRETheme.withAlpha(voted ? SRETheme.GILT : rowTheme.accentColor(), 0.95F * visibility), 24);
            }
            CinemaUiBridge.putDiamond(arcBuf, m, nodeCx, nodeCy, voted ? 2.8F : 2.0F,
                    SRETheme.withAlpha(voted ? SRETheme.GILT : (focused ? SRETheme.IVORY : SRETheme.MUTED), visibility));
            CinemaUiBridge.finishBatch(arcBuf, false);

            // 站名与得票率
            int textX = x + 25;
            int textW = Math.max(24, sw - 31);
            int nameCol = !row.info.canSelect() ? SRETheme.MUTED : (focused ? SRETheme.IVORY : SRETheme.BODY);
            g.drawString(font, MapUiGraphics.clip(font, row.name(), textW),
                    textX, top + 8, SRETheme.withAlpha(nameCol, visibility), false);
            Component votes = row.info.canSelect()
                    ? voteLabel(row.id(), false)
                    : Component.translatable("gui.sre.map_vote.unavailable");
            g.drawString(font, MapUiGraphics.clip(font, votes.getString(), textW),
                    textX, top + 21, SRETheme.withAlpha(voted ? SRETheme.GILT : SRETheme.MUTED, visibility), false);

            // 铁轨上的站台信标铆钉
            CinemaUiBridge.drawDiamond(g, x + sw / 2, Math.round(trackY) + 1, focused ? 4 : 2,
                    SRETheme.withAlpha(focused ? SRETheme.GILT : SRETheme.GOLD_DIM, visibility));
        }

        g.pose().popPose();
        g.disableScissor();

        drawArrow(g, l.contentX() + 2, y + h / 2 - 10, "‹", focusIndex > 0, visibility);
        drawArrow(g, l.contentX() + l.contentWidth() - 16, y + h / 2 - 10, "›", focusIndex < rows.size() - 1, visibility);
    }

    private void renderFooterHint(GuiGraphics g, MapVoteLayout l, float visibility) {
        if (visibility <= 0.03F) {
            return;
        }
        int y = l.footerY() + Math.round((1.0F - visibility) * 10.0F);
        boolean selected = focused() != null && focused().id().equals(votedMapId);
        Component hint = isLotterySpinning()
                ? Component.translatable("gui.sre.map_vote.lottery_spinning")
                : Component.translatable("gui.sre.map_vote.browse_hint", rows.isEmpty() ? 0 : focusIndex + 1, rows.size());
        if (selected && !isLotterySpinning()) {
            hint = Component.empty().append(hint).append("  ·  ").append(Component.translatable("gui.sre.vote_flow.voted"));
        }
        g.drawString(font, MapUiGraphics.clip(font, hint.getString(), l.contentWidth()),
                l.contentX(), y + 7, SRETheme.withAlpha(selected ? SRETheme.GILT : SRETheme.MUTED, visibility), false);
    }

    // ══════════════════════════════════════════════════════════════════
    // 第三幕 · 检票打孔 + 火漆封票 + 五节 Art-Deco 午夜特快驶过动态气候舞台（零黑屏！）
    // ══════════════════════════════════════════════════════════════════

    private void renderDepartureCinema(GuiGraphics g, MapVoteLayout l, float dt, float sec) {
        String winName = resultName();
        ProceduralMapStage.StageTheme winTheme = stage.activeTheme();

        // Phase B (0.0s ~ 1.45s): 头等硬卡车票弹入 → 0.45s 真实月牙咬口打孔 → 0.82s 绯红滴蜡火漆盖印 + 鸣笛
        // Phase C (1.45s+): 车票上浮为精致顶部目的地铭牌，下 75% 全开呈现 5 节雕塑列车驰过动态地貌高架桥！
        float cruiseBlend = SRETheme.easeInOutCubic(Mth.clamp((sec - 1.38F) / 0.65F, 0.0F, 1.0F));

        // 1. 底部 5 节 Art-Deco 午夜特快发车演出（在车票落印后随鸣笛启动驶出，全程绝不铺黑！）
        if (sec > 0.72F) {
            float trainAlpha = SRETheme.easeOutCubic(Mth.clamp((sec - 0.72F) / 0.55F, 0.0F, 1.0F));
            float travelSec = Math.max(0.0F, sec - 0.85F);
            int railY = Math.round(height * 0.78F);
            float carH = Mth.clamp(height * 0.215F, 56.0F, 108.0F);
            float totalTrainW = carH * (240.0F / 100.0F) * 5.14F;

            // 列车从左侧站台平稳起步 → 匀加速驶向远方（重置等待较久时优雅循环巡航，绝不空屏）
            float startX = -totalTrainW * 0.55F;
            float speed = 0.75F + Math.min(2.2F, travelSec * 0.68F);
            float rawShift = travelSec * (width * 0.24F) + 0.5F * Math.min(travelSec, 4.0F) * Math.min(travelSec, 4.0F) * (width * 0.085F);
            float loopSpan = totalTrainW + width + 240.0F;
            float trainOffsetX = travelSec < 3.6F
                    ? (startX + rawShift)
                    : (-totalTrainW + ((startX + rawShift + totalTrainW) % loopSpan));

            // 临近进图交接时的柔和暖金车头探照光微涨（绝不是纯黑幕布）
            float headlightSurge = Mth.clamp((sec - 2.6F) / 2.2F, 0.0F, 0.65F);
            stage.renderExpressDeparture(g, width, height, railY, trainOffsetX, speed, headlightSurge, trainAlpha);
        }

        // 2. 实体硬卡车票（Phase B 中央特写 → Phase C 优雅上收为顶栏目的地横幅）
        float ticketVal = CinemaUiBridge.motionEnabled() ? ticketSpring.step(1.0F, dt) : 1.0F;
        boolean punched = sec >= 0.45F;
        boolean sealed = sec >= 0.82F;

        if (punched && !punchSoundPlayed) {
            punchSoundPlayed = true;
            playClick(1.42F);
        }
        if (sealed && !hornSoundPlayed) {
            hornSoundPlayed = true;
            playTrainHorn();
        }

        float baseW = Mth.clamp(width * 0.52F, 300.0F, 430.0F);
        float baseH = baseW * (136.0F / 360.0F);
        float targetScale = Mth.lerp(cruiseBlend, 1.0F, 0.68F);
        float drawW = baseW * targetScale;
        float drawH = baseH * targetScale;
        float cx = width * 0.5F;
        float centerY = Mth.lerp(cruiseBlend,
                height * 0.48F + (1.0F - ticketVal) * 72.0F,
                Math.max(drawH * 0.5F + 14.0F, height * 0.16F));
        int tx = Math.round(cx - drawW * 0.5F);
        int ty = Math.round(centerY - drawH * 0.5F);
        int tw = Math.round(drawW);
        int th = Math.round(drawH);

        // 车票背后微暖金辉
        CinemaUiBridge.fillRadialGlow(g, cx, centerY, drawW * 0.66F, drawH * 0.95F,
                SRETheme.withAlpha(winTheme.glowColor(), 0.24F), 0x00D9A441, true);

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

        // 右侧票面：眉标 + 目的地高清大字 + 模式与发车状态
        int bodyX = tx + stubW + Math.round(14 * targetScale);
        int bodyW = Math.max(60, tw - stubW - Math.round(34 * targetScale));
        Component eyebrow = Component.translatable("gui.sre.map_vote.result_title");
        g.drawString(font, MapUiGraphics.clip(font, eyebrow.getString(), bodyW),
                bodyX, ty + Math.round(22 * targetScale), SRETheme.GOLD_DIM, false);

        int headlinePx = Math.max(13, Math.round(22 * targetScale));
        CinemaUiBridge.drawLeftText(g, winName, bodyX, ty + Math.round(42 * targetScale),
                headlinePx, bodyW, SRETheme.IVORY, true);

        String mode = modeName();
        Component status = sec < 1.35F
                ? Component.translatable("gui.sre.map_vote.result_countdown",
                String.format(java.util.Locale.ROOT, "%.1f", Math.max(0.0F, 1.4F - sec)))
                : Component.translatable("gui.sre.map_vote.result_departing");
        String subLine = (mode != null && !mode.isBlank()) ? (mode + "  ·  " + status.getString()) : status.getString();
        g.drawString(font, MapUiGraphics.clip(font, subLine, bodyW),
                bodyX, ty + th - Math.round(30 * targetScale), SRETheme.GILT, false);

        // 打孔瞬间闪光与飘落纸屑（0.45s ~ 1.05s）
        if (punched && sec < 1.08F && CinemaUiBridge.motionEnabled()) {
            float pt = (sec - 0.45F) / 0.63F;
            float punchX = tx + tw - 4.0F;
            float punchY = ty + th * 0.5F;
            if (pt < 0.35F) {
                float flash = 1.0F - pt / 0.35F;
                CinemaUiBridge.fillRadialGlow(g, punchX, punchY, 26.0F, 26.0F,
                        SRETheme.withAlpha(0xFFFFF3CC, flash * 0.85F), 0x00FFF3CC, true);
            }
            BufferBuilder chips = CinemaUiBridge.beginQuads(g);
            Matrix4f m = g.pose().last().pose();
            for (int i = 0; i < 8; i++) {
                float dx = (14.0F + i * 7.5F) * pt;
                float dy = (i - 3.5F) * 8.0F * pt + 36.0F * pt * pt;
                CinemaUiBridge.putDiamond(chips, m, punchX + dx, punchY + dy, 2.2F * (1.0F - pt * 0.5F),
                        SRETheme.withAlpha(i % 2 == 0 ? SRETheme.IVORY : SRETheme.GILT, 1.0F - pt));
            }
            CinemaUiBridge.finishBatch(chips, true);
        }

        // 绯红滴蜡火漆印章（0.82s 砸在撕票虚线处）
        if (sealed) {
            float sealVal = CinemaUiBridge.motionEnabled() ? sealSpring.step(1.0F, dt) : 1.0F;
            float sx = tx + stubW;
            float sy = ty + th * 0.72F;
            float stampSize = 54.0F * targetScale;
            float impactScale = (1.0F + Math.max(0.0F, 1.0F - sealVal) * 0.42F) * Mth.clamp(sealVal, 0.0F, 1.06F);
            UiSurface.drawWaxSeal(g, font, sx, sy, stampSize,
                    Component.translatable("gui.sre.map_vote.seal_depart").getString(),
                    UiSurface.SealStyle.CRIMSON, impactScale, Mth.clamp(sealVal, 0.0F, 1.0F));
        }

        // 顶部宽银幕影院细边（轻薄克制，不挡画面）
        if (cruiseBlend > 0.02F) {
            CinemaUiBridge.drawLetterbox(g, cruiseBlend * 0.42F);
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
        float eased = 1.0F - (float) Math.pow(1.0F - t, 3.0F);
        int step = Math.min(lotterySteps, (int) Math.floor(lotterySteps * eased));
        if (step != lotteryLastStep) {
            lotteryLastStep = step;
            int target = t >= 0.99F ? indexOf(resultMapId) : (lotteryStartIndex + step) % rows.size();
            if (target >= 0) {
                setFocus(target);
            }
            routePosition = focusIndex;
            playClick(1.30F - 0.42F * t);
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
        if (mouseX < l.routeLeft() || mouseX >= l.routeRight()
                || mouseY < l.routeY() - 4 || mouseY >= l.routeY() + l.routeHeight() + 4) {
            return -1;
        }
        float center = (l.routeLeft() + l.routeRight()) * 0.5F;
        int stride = l.stationWidth() + 8;
        int index = Math.round((float) ((mouseX - center) / stride + routePosition));
        if (index < 0 || index >= rows.size()) {
            return -1;
        }
        float stationCenter = center + (index - routePosition) * stride;
        return Math.abs(mouseX - stationCenter) <= l.stationWidth() * 0.5F ? index : -1;
    }

    private boolean insideDestination(double mouseX, double mouseY, MapVoteLayout l) {
        return mouseX >= l.contentX() && mouseX < l.contentX() + l.infoWidth()
                && mouseY >= l.contentY() && mouseY < l.routeY();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (isShowingResult()) {
            return true;
        }
        if (button == 0) {
            MapVoteLayout l = MapVoteLayout.of(width, height);
            int index = stationAt(mouseX, mouseY, l);
            if (index >= 0) {
                handleMapClick(index);
                return true;
            }
            if (insideDestination(mouseX, mouseY, l) && focused() != null) {
                handleMapClick(focusIndex);
                return true;
            }
            if (mouseY >= l.routeY() && mouseY < l.routeY() + l.routeHeight()) {
                if (mouseX >= l.contentX() && mouseX < l.routeLeft()) {
                    moveFocus(-1);
                    return true;
                }
                if (mouseX >= l.routeRight() && mouseX < l.contentX() + l.contentWidth()) {
                    moveFocus(1);
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (isShowingResult()) {
            return true;
        }
        MapVoteLayout l = MapVoteLayout.of(width, height);
        // 鼠标在左侧详情区且有滚动余量时优先翻阅详情，其余区域滚轮直接切换地图站台
        if (insideDestination(mouseX, mouseY, l) && !detailLines.isEmpty() && verticalAmount != 0) {
            int nextScroll = Mth.clamp(detailScroll + (verticalAmount < 0 ? 2 : -2), 0, Math.max(0, detailLines.size() - 1));
            if (nextScroll != detailScroll) {
                detailScroll = nextScroll;
                return true;
            }
        }
        double amount = verticalAmount != 0 ? verticalAmount : -horizontalAmount;
        if (amount != 0) {
            moveFocus(amount < 0 ? 1 : -1);
        }
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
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

    private String modeName() {
        var voting = votingComponent();
        if (voting == null) {
            return "";
        }
        String mode = voting.getPresetGameMode();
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
