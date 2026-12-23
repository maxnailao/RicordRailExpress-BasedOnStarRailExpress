package io.wifi.starrailexpress.client.gui.screen.ingame;

import com.mojang.blaze3d.vertex.BufferBuilder;
import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.client.gui.lobby.SalonLiveDataSnapshot;
import io.wifi.starrailexpress.client.gui.lobby.SalonPhysicsEngine;
import io.wifi.starrailexpress.client.gui.lobby.SalonSculptAssets;
import io.wifi.starrailexpress.client.gui.lobby.SalonSculptAssets.Art;
import io.wifi.starrailexpress.client.gui.lobby.SolariFlapBoard;
import io.wifi.starrailexpress.client.gui.screen.PlayerStatsScreen;
import io.wifi.starrailexpress.client.gui.screen.maprotation.MapRotationScreen;
import io.wifi.starrailexpress.client.gui.screen.mapui.MapIntroClientCache;
import io.wifi.starrailexpress.client.gui.screen.rateup.RoleRateUpEditScreen;
import io.wifi.starrailexpress.client.gui.screen.rateup.RoleRateUpViewScreen;
import io.wifi.starrailexpress.client.gui.screen.roster.RoleRosterEditScreen;
import io.wifi.starrailexpress.client.ui.CinemaSculptAssets;
import io.wifi.starrailexpress.client.ui.ProceduralMapStage;
import io.wifi.starrailexpress.client.ui.RoleFlagRenderer;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import io.wifi.starrailexpress.content.mail.MailboxScreen;
import io.wifi.starrailexpress.index.TMMSounds;
import io.wifi.starrailexpress.network.MapIntroRequestPayload;
import net.exmo.sre.loading.CinemaUiBridge;
import net.exmo.sre.loading.CinemaUiBridge.FrameClock;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.client.screen.CS2WarehouseScreen;
import org.agmas.noellesroles.client.screen.DialogNpcScreen;
import org.agmas.noellesroles.client.screen.GameManagementScreen;
import org.agmas.noellesroles.client.screen.LootInfoScreen;
import org.agmas.noellesroles.client.screen.RoleIntroduceScreen;
import org.agmas.noellesroles.client.screen.SkinPreviewScreen;
import org.agmas.noellesroles.content.item.YurenYaDialogNpcItem;
import org.agmas.noellesroles.dialog.DialogDataManager;
import org.agmas.noellesroles.packet.Loot.LootPoolsInfoCheckC2SPacket;
import org.agmas.noellesroles.packet.OpenDialogNpcScreenS2CPacket;
import org.agmas.noellesroles.utils.lottery.LotteryManager;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * <b>列车长午夜观景总控室（大厅主菜单）</b>。
 *
 * <p>
 * 彻底取代与整套月夜列车风格割裂的旧版 Endfield 倾斜圆盘，与主标题屏、开局剧场、结算晚报及全部大厅子页
 * 100% 血脉统一于「月夜列车 · Art-Deco 曜石黄铜纯 2D 实体美学」。与对局背包 {@link LimitedInventoryScreen} 保持独立。
 * </p>
 *
 * <ul>
 *     <li><b>顶部观景车窗</b>：默认通透呈现背后真实 3D 大厅实景，玻璃带可鼠标实时擦除的午夜冰雾与冰晶微粒；
 *     窗角黄铜窗帘拨钮可一键切换至热门地图流动夜雪气象风景；窗侧垂挂真实物理流苏汽笛拉绳，往下拽即可鸣笛喷蒸汽！</li>
 *     <li><b>Solari 机械翻牌总表</b>：5 格欧洲百年总站式翻牌，实时播报候车人数、发车/投票倒计时、热门路线、累计天数与连线。</li>
 *     <li><b>左翼乘车总控</b>：可翻页烫金头等乘车护照（内页直达战绩统计）+ 可单击或拖拽扳动的重型铁路道岔扳手（参加/退出本局，不关菜单）。</li>
 *     <li><b>中央桌面六大活体器物 + 气动传书光轨</b>：职业卡、仓库、商城、抽奖、皮肤图鉴、概率 UP 化作 6 件 Skija 3× 活体器物，
 *     环绕桌缘的黄铜气动管道让发光传书胶囊随视线加速疾驰精准停靠站点。</li>
 *     <li><b>右翼前台单摆铜牌墙 + 桌角摩斯电键</b>：9 块酒店前台式物理单摆铜钥匙挂牌（鼠标快扫像风铃一样齐刷刷摇摆传力，
 *     自带未读邮件红漆火印、进行中活动数、旋转双齿轮、原位黄铜拨动开关与 OP 透明防误触翻盖）+ 右下角解压摩斯发报电键！</li>
 * </ul>
 */
public final class MenuHubScreen extends Screen {

    private static final float INTRO_DURATION_SEC = 0.32F;
    private static final long SNAPSHOT_INTERVAL_MS = 500L;
    private static final String[] SLOT_SYMBOLS = {"7", "A", "K", "Q", "S", "R", "M", "X"};
    private static final float[] PENTATONIC_PITCHES = {1.06F, 1.19F, 1.33F, 1.50F, 1.68F, 1.78F};
    private static final String[] ARTIFACT_IDS = {"role_cards", "warehouse", "shop", "lottery", "accessories", "role_rate_up"};
    private static final String[] ARTIFACT_TITLES = {"职业卡", "仓库", "商城", "抽奖", "皮肤图鉴", "概率 UP"};
    private static final String[] RACK_IDS = {
            "mail", "events", "announcements", "role_introduce",
            "yuren_tutorial", "client_options", "gameplay_tips",
            "game_management", "role_rotation"
    };
    private static final String[] RACK_NAMES = {
            "邮箱", "活动", "公告", "职业图鉴",
            "鱼仁の教程", "客户端选项", "游戏提示",
            "游戏管理", "职业轮换"
    };

    private final SalonPhysicsEngine physics = new SalonPhysicsEngine();
    private final ProceduralMapStage scenicStage = new ProceduralMapStage();
    private final SolariFlapBoard flapBoard = new SolariFlapBoard(5);
    private final FrameClock clock = new FrameClock();
    private final float[] shuttleXY = new float[2];
    private final boolean[] allowCover = new boolean[SalonPhysicsEngine.MAX_RACK_TAGS];
    private final List<FocusTarget> focusOrder = new ArrayList<>();

    private SalonLiveDataSnapshot snapshot;
    private long openedAtMs;
    private long lastSnapshotMs;
    private float timeSec;
    private float introAlpha;

    // 布局几何缓存（每帧/init 统一计算，兼容 640×360 与 1920×1080+）
    private int padX, padY;
    private RectI winRect, glassRect, flapRect;
    private RectI scenicToggleBtn, mapRotBtn, closeBtn;
    private float cordAnchorX, cordAnchorY, cordBaseLen;
    private RectI leftCol, centerCol, rightCol;
    private RectI passportRect, statsStampRect, leverPanelRect, leverTrackRect, resumeBtn, disconnectBtn;
    private RectI trackRect;
    private final RectI[] artifactRects = new RectI[SalonPhysicsEngine.ARTIFACT_COUNT];
    private final RectI[] rackRects = new RectI[SalonPhysicsEngine.MAX_RACK_TAGS];
    private RectI telegraphRect;

    // 交互态
    private int hoveredArtifact = -1;
    private int pressedArtifact = -1;
    private int hoveredTag = -1;
    private int lastBrushedTag = -1;
    private String hoveredSpecialId;
    private String focusedId;
    private float leverDragOriginY;
    private boolean leverDidToggleOnClick;
    private Boolean optimisticParticipating;
    private long optimisticUntilMs;
    private boolean tipsSwitchOn = true;
    private float tipsSwitchKnob = 1.0F;
    private float gearAngleDeg;
    private long lastTrunkDustMs;
    private int curShakeX;
    private int curShakeY;
    private long pendingSecondWhistleAtMs;

    private record RectI(int x, int y, int w, int h) {
        int right() { return x + w; }
        int bottom() { return y + h; }
        float cx() { return x + w * 0.5F; }
        float cy() { return y + h * 0.5F; }
        boolean contains(double mx, double my) {
            return mx >= x && mx <= x + w && my >= y && my <= y + h;
        }
    }

    private record FocusTarget(String id, float cx, float cy) {
    }

    public MenuHubScreen() {
        super(Component.literal("Ricord Rail Express"));
    }

    @Override
    protected void init() {
        super.init();
        if (openedAtMs == 0L) {
            openedAtMs = System.currentTimeMillis();
        }
        physics.resetPointer();
        pressedArtifact = -1;
        leverDidToggleOnClick = false;
        lastBrushedTag = -1;
        requestShowcaseMap();
        refreshSnapshot(true);
        computeLayout();
        physics.snapLever(effectiveParticipating());
        tipsSwitchOn = snapshot.gameplayTipsEnabled();
        tipsSwitchKnob = tipsSwitchOn ? 1.0F : 0.0F;
        scenicStage.setTarget(snapshot.showcaseMapId(), snapshot.showcaseMapInfo(), true);
        buildFocusOrder();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** 严格覆写空实现，杜绝原版 renderBlurredBackground 糊掉 3D 观景实景与曜石黄铜雕刻细节。 */
    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
    }

    // ══════════════════════════════════════════════════════════════════
    // 自适应布局引擎（640×360 最小安全屏 ~ 4K 全兼容）
    // ══════════════════════════════════════════════════════════════════

    private void computeLayout() {
        padX = Mth.clamp(Math.round(width * 0.020F), 7, 22);
        padY = Mth.clamp(Math.round(height * 0.022F), 6, 16);
        int innerW = Math.max(300, width - padX * 2);
        int innerH = Math.max(210, height - padY * 2);

        // 顶部弧顶观景车窗（含底部 Solari 机械翻牌条）
        int flapH = Mth.clamp(Math.round(height * 0.068F), 22, 30);
        int winH = Mth.clamp(Math.round(innerH * 0.285F), 86, 152);
        int headerBand = 18;
        winRect = new RectI(padX, padY, innerW, winH);
        glassRect = new RectI(winRect.x + 4, winRect.y + headerBand, winRect.w - 8,
                Math.max(36, winRect.h - headerBand - flapH - 2));
        flapRect = new RectI(winRect.x + 4, winRect.bottom() - flapH - 1, winRect.w - 8, flapH);

        // 顶檐右侧三枚精密按钮：窗景切换 / 地图轮换 / 关闭
        int btnH = 14;
        int btnY = winRect.y + 2;
        int closeW = 18;
        closeBtn = new RectI(winRect.right() - closeW - 4, btnY, closeW, btnH);
        int mapRotW = Mth.clamp(Math.round(innerW * 0.145F), 66, 118);
        mapRotBtn = new RectI(closeBtn.x - mapRotW - 4, btnY, mapRotW, btnH);
        int scenicW = Mth.clamp(Math.round(innerW * 0.125F), 64, 96);
        scenicToggleBtn = new RectI(mapRotBtn.x - scenicW - 4, btnY, scenicW, btnH);

        // 观景窗左内侧汽笛拉绳锚点
        cordAnchorX = glassRect.x + Mth.clamp(glassRect.w * 0.045F, 20.0F, 34.0F);
        cordAnchorY = glassRect.y + 1.0F;
        cordBaseLen = Mth.clamp(glassRect.h * 0.56F, 26.0F, 56.0F);

        // 下方总控桌面三栏布局
        int deskTop = winRect.bottom() + Mth.clamp(Math.round(height * 0.018F), 5, 10);
        int deskH = Math.max(120, height - padY - deskTop);
        int colGap = Mth.clamp(Math.round(innerW * 0.012F), 5, 10);

        int leftW = Mth.clamp(Math.round(innerW * 0.235F), 126, 224);
        int rightW = Mth.clamp(Math.round(innerW * 0.325F), 166, 304);
        int centerW = Math.max(160, innerW - leftW - rightW - colGap * 2);

        leftCol = new RectI(padX, deskTop, leftW, deskH);
        centerCol = new RectI(leftCol.right() + colGap, deskTop, centerW, deskH);
        rightCol = new RectI(centerCol.right() + colGap, deskTop, innerW - leftW - centerW - colGap * 2, deskH);

        // 左翼分区：头等护照 + 铁路道岔扳手 + 底部返回/离开
        int footH = Mth.clamp(Math.round(deskH * 0.145F), 26, 36);
        int secGap = 5;
        int availLeftH = Math.max(70, deskH - footH - secGap * 2);
        int passH = Math.round(availLeftH * 0.54F);
        int leverH = availLeftH - passH;
        passportRect = new RectI(leftCol.x, leftCol.y, leftCol.w, passH);
        int stampW = Mth.clamp(passportRect.w - 18, 64, 120);
        int stampH = Mth.clamp(Math.round(passH * 0.22F), 16, 22);
        statsStampRect = new RectI(passportRect.x + (passportRect.w - stampW) / 2,
                passportRect.bottom() - stampH - 6, stampW, stampH);

        leverPanelRect = new RectI(leftCol.x, passportRect.bottom() + secGap, leftCol.w, leverH);
        int leverTrackW = Mth.clamp(Math.round(leverPanelRect.w * 0.34F), 38, 56);
        leverTrackRect = new RectI(leverPanelRect.x + 6, leverPanelRect.y + 8,
                leverTrackW, Math.max(36, leverPanelRect.h - 16));

        int footY = leverPanelRect.bottom() + secGap;
        int leaveW = Mth.clamp(Math.round(leftCol.w * 0.34F), 44, 68);
        resumeBtn = new RectI(leftCol.x, footY, leftCol.w - leaveW - 4, footH);
        disconnectBtn = new RectI(resumeBtn.right() + 4, footY, leaveW, footH);

        // 中央区：黄铜气动传书外轨 + 3 列 × 2 行六大活体器物
        trackRect = new RectI(centerCol.x + 3, centerCol.y + 3, centerCol.w - 6, centerCol.h - 6);
        int gridPad = 10;
        int gridGap = Mth.clamp(Math.round(centerCol.w * 0.022F), 5, 9);
        int headerStrip = 15;
        int gw = centerCol.w - gridPad * 2;
        int gh = centerCol.h - gridPad - headerStrip - 8;
        int cellW = Math.max(46, (gw - gridGap * 2) / 3);
        int cellH = Math.max(48, (gh - gridGap) / 2);
        int startX = centerCol.x + (centerCol.w - (cellW * 3 + gridGap * 2)) / 2;
        int startY = centerCol.y + headerStrip + (centerCol.h - headerStrip - 8 - (cellH * 2 + gridGap)) / 2;
        for (int i = 0; i < 6; i++) {
            int col = i % 3;
            int row = i / 3;
            artifactRects[i] = new RectI(startX + col * (cellW + gridGap),
                    startY + row * (cellH + gridGap), cellW, cellH);
        }

        // 右翼区：酒店前台 2 列 × 5 行（前 9 格单摆铜牌 + 第 10 格桌角摩斯电键）
        int rHeader = 16;
        int rPad = 7;
        int rGapX = 5;
        int rGapY = 4;
        int rw = rightCol.w - rPad * 2;
        int rh = rightCol.h - rHeader - rPad;
        int tagW = Math.max(54, (rw - rGapX) / 2);
        int tagH = Math.max(24, (rh - rGapY * 4) / 5);
        int rStartX = rightCol.x + (rightCol.w - (tagW * 2 + rGapX)) / 2;
        int rStartY = rightCol.y + rHeader;
        for (int i = 0; i < SalonPhysicsEngine.MAX_RACK_TAGS; i++) {
            int col = i % 2;
            int row = i / 2;
            rackRects[i] = new RectI(rStartX + col * (tagW + rGapX),
                    rStartY + row * (tagH + rGapY), tagW, tagH);
        }
        telegraphRect = rackRects[9];
    }

    private void buildFocusOrder() {
        focusOrder.clear();
        focusOrder.add(new FocusTarget("resume", resumeBtn.cx(), resumeBtn.cy()));
        focusOrder.add(new FocusTarget("participation", leverPanelRect.cx(), leverPanelRect.cy()));
        String[] artIds = {"role_cards", "warehouse", "shop", "lottery", "accessories", "role_rate_up"};
        for (int i = 0; i < artIds.length; i++) {
            focusOrder.add(new FocusTarget(artIds[i], artifactRects[i].cx(), artifactRects[i].cy()));
        }
        String[] rackIds = {
                "mail", "events", "announcements", "role_introduce",
                "yuren_tutorial", "client_options", "gameplay_tips",
                "game_management", "role_rotation"
        };
        for (int i = 0; i < rackIds.length; i++) {
            focusOrder.add(new FocusTarget(rackIds[i], rackRects[i].cx(), rackRects[i].cy()));
        }
        focusOrder.add(new FocusTarget("map_rotation", mapRotBtn.cx(), mapRotBtn.cy()));
        focusOrder.add(new FocusTarget("player_stats", passportRect.cx(), passportRect.cy()));
        focusOrder.add(new FocusTarget("disconnect", disconnectBtn.cx(), disconnectBtn.cy()));
    }

    // ══════════════════════════════════════════════════════════════════
    // 实时数据快照与 Solari 机械翻牌同步
    // ══════════════════════════════════════════════════════════════════

    private boolean effectiveParticipating() {
        if (optimisticParticipating != null) {
            if (System.currentTimeMillis() < optimisticUntilMs) {
                return optimisticParticipating;
            }
            optimisticParticipating = null;
        }
        return snapshot == null || snapshot.participating();
    }

    private void refreshSnapshot(boolean forceFlap) {
        SalonLiveDataSnapshot next = SalonLiveDataSnapshot.capture(minecraft);
        if (optimisticParticipating != null
                && (next.participating() == optimisticParticipating || System.currentTimeMillis() >= optimisticUntilMs)) {
            optimisticParticipating = null;
        }
        boolean effPart = optimisticParticipating != null ? optimisticParticipating : next.participating();
        boolean changed = forceFlap || snapshot == null
                || snapshot.participating() != next.participating()
                || snapshot.readyCount() != next.readyCount()
                || snapshot.participatingCount() != next.participatingCount()
                || snapshot.autoStartSeconds() != next.autoStartSeconds()
                || snapshot.mapVotingSeconds() != next.mapVotingSeconds()
                || !next.showcaseMapName().equals(snapshot.showcaseMapName())
                || snapshot.daysPlayed() != next.daysPlayed()
                || !next.connectionText().equals(snapshot.connectionText());
        boolean mapChanged = snapshot == null
                || !java.util.Objects.equals(snapshot.showcaseMapId(), next.showcaseMapId());
        snapshot = next;
        lastSnapshotMs = System.currentTimeMillis();
        tipsSwitchOn = snapshot.gameplayTipsEnabled();
        if (mapChanged) {
            scenicStage.setTarget(snapshot.showcaseMapId(), snapshot.showcaseMapInfo(), forceFlap);
        }
        if (changed) {
            String readyVal = snapshot.readyCount() + " / " + snapshot.participatingCount()
                    + (snapshot.optedOutCount() > 0 ? (" (-" + snapshot.optedOutCount() + ")") : "");
            int statusColor = snapshot.mapVotingActive() ? SRETheme.AMBER
                    : (snapshot.autoStartActive() && snapshot.readyCount() >= Math.max(1, snapshot.minPlayerCount())
                    ? SRETheme.GREEN : SRETheme.GOLD);
            String[] labels = {"候车人数", "发车状态", "热门路线", "累计航行", "列车连线"};
            String[] values = {
                    readyVal,
                    snapshot.lobbyStatusSummary(),
                    snapshot.showcaseMapName(),
                    snapshot.daysPlayed() + " 天",
                    snapshot.connectionText()
            };
            int[] colors = {
                    effPart ? SRETheme.GREEN : SRETheme.AMBER,
                    statusColor,
                    SRETheme.GILT,
                    SRETheme.BLUE,
                    SRETheme.IVORY
            };
            flapBoard.setCells(labels, values, colors, CinemaUiBridge.motionEnabled());
        }
    }

    @Override
    public void tick() {
        super.tick();
        long now = System.currentTimeMillis();
        if (pendingSecondWhistleAtMs > 0L && now >= pendingSecondWhistleAtMs) {
            pendingSecondWhistleAtMs = 0L;
            playSound(TMMSounds.AMBIENT_TRAIN_HORN, 1.18F, 0.34F);
            physics.burstWhistleSteam(cordAnchorX + 24.0F, glassRect.y + 12.0F);
        }
        if (now - lastSnapshotMs >= SNAPSHOT_INTERVAL_MS) {
            refreshSnapshot(false);
        }
    }

    // ══════════════════════════════════════════════════════════════════
    // 主渲染管线（严格遵循纯 2D + ModernUI 深度隔离 + 零模糊）
    // ══════════════════════════════════════════════════════════════════

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        float dt = clock.tick();
        timeSec += dt;
        boolean motion = CinemaUiBridge.motionEnabled();
        introAlpha = motion
                ? SRETheme.easeOutCubic(Mth.clamp((System.currentTimeMillis() - openedAtMs) / (INTRO_DURATION_SEC * 1000.0F), 0.0F, 1.0F))
                : 1.0F;

        updateHoverState(mouseX, mouseY);
        float shuttleTarget = computeShuttleTarget();

        allowCover[7] = snapshot.operator();
        allowCover[8] = snapshot.operator();
        physics.update(dt, mouseX, mouseY, effectiveParticipating(),
                glassRect.x, glassRect.y, glassRect.w, glassRect.h,
                hoveredArtifact, pressedArtifact, hoveredTag, allowCover, shuttleTarget, motion);

        if (flapBoard.update(dt) && motion) {
            playSound(SoundEvents.UI_BUTTON_CLICK.value(), 1.65F, 0.10F);
        }

        // 客户端选项双齿轮旋转 & 提示开关拨片动画
        if (motion) {
            float gearSpeed = (hoveredTag == 5 ? 160.0F : 22.0F);
            gearAngleDeg = (gearAngleDeg + dt * gearSpeed) % 360.0F;
            tipsSwitchKnob = SRETheme.approach(tipsSwitchKnob, tipsSwitchOn ? 1.0F : 0.0F, dt, 18.0F);
        } else {
            tipsSwitchKnob = tipsSwitchOn ? 1.0F : 0.0F;
        }

        // 悬停仓库行李箱时偶尔冒出一缕暖金星尘
        if (hoveredArtifact == 1 && motion && System.currentTimeMillis() - lastTrunkDustMs > 190L) {
            lastTrunkDustMs = System.currentTimeMillis();
            RectI r = artifactRects[1];
            physics.spawnMote(r.cx() + (Mth.sin(timeSec * 19.0F) * r.w * 0.22F),
                    r.y + r.h * 0.34F,
                    Mth.cos(timeSec * 13.0F) * 8.0F, -20.0F, 0.72F, SRETheme.GILT);
        }

        if (physics.scenicBlend() > 0.01F) {
            float nx = (mouseX / (float) Math.max(1, width)) * 2.0F - 1.0F;
            float ny = (mouseY / (float) Math.max(1, height)) * 2.0F - 1.0F;
            scenicStage.update(dt, nx, ny, 0.72F);
        }

        float shakeX = physics.shakeOffsetX(timeSec);
        float shakeY = physics.shakeOffsetY(timeSec);
        curShakeX = Math.round(shakeX);
        curShakeY = Math.round(shakeY);

        g.pose().pushPose();
        g.pose().translate(curShakeX, curShakeY, 0.0F);

        // 1. 车厢实墙围框（观景玻璃区镂空透出真实 3D 大厅，周围曜石木墙包裹全场）
        renderCabinShellBackdrop(g);

        // 2. 顶部弧顶观景车窗（3D 透视 / 流动地图夜雪 + 可擦雾玻璃 + 物理汽笛拉绳 + Solari 机械翻牌）
        renderObservationWindow(g, mouseX, mouseY);

        // 3. 左翼：可翻页头等护照 + 重型铁路道岔扳手 + 返回/离开底栏
        renderLeftWing(g, mouseX, mouseY);

        // 4. 中央：黄铜气动传书光轨 + 六大 Skija 3× 活体桌面器物
        renderCenterDesk(g, mouseX, mouseY);

        // 5. 右翼：酒店前台物理单摆铜钥匙挂牌墙 + 桌角摩斯发报电键
        renderRightRack(g, mouseX, mouseY);

        // 6. 全场飘散特效层（汽笛蒸汽云、声波涟漪、冰晶与金尘微粒）
        renderAmbientEffects(g);

        g.pose().popPose();
    }

    // ══════════════════════════════════════════════════════════════════
    // 1. 车厢实墙围框（观景窗区域完全留空透出 3D 大厅）
    // ══════════════════════════════════════════════════════════════════

    private void renderCabinShellBackdrop(GuiGraphics g) {
        int wallTop = SRETheme.withAlpha(0xFF0E0D15, 0.94F * introAlpha);
        int wallMid = SRETheme.withAlpha(0xFF13101B, 0.96F * introAlpha);
        int wallBot = SRETheme.withAlpha(0xFF09090F, 0.97F * introAlpha);

        // 观景玻璃四周围框（上、左、右、下桌面区域）——玻璃区域完全不铺底色，实现真实 3D 透窗！
        g.fillGradient(0, 0, width, glassRect.y, wallTop, wallMid);
        g.fillGradient(0, glassRect.y, glassRect.x, glassRect.bottom(), wallMid, wallMid);
        g.fillGradient(glassRect.right(), glassRect.y, width, glassRect.bottom(), wallMid, wallMid);
        g.fillGradient(0, glassRect.bottom(), width, height, wallMid, wallBot);

        // 桌面区域淡淡的午夜丝绒桌灯暖光与黄铜台沿
        CinemaUiBridge.fillRadialGlow(g, width * 0.50F, centerCol.cy(), width * 0.44F, centerCol.h * 0.62F,
                SRETheme.withAlpha(SRETheme.GOLD, 0.08F * introAlpha), 0x00D9A441, true);

        // 外屏细黄铜包边
        int trim = SRETheme.withAlpha(SRETheme.BORDER, 0.72F * introAlpha);
        g.fill(0, 0, width, 1, trim);
        g.fill(0, height - 1, width, height, trim);
    }

    // ══════════════════════════════════════════════════════════════════
    // 2. 顶部弧顶观景车窗 + 可擦雾玻璃 + 汽笛拉绳 + Solari 机械翻牌
    // ══════════════════════════════════════════════════════════════════

    private void renderObservationWindow(GuiGraphics g, int mouseX, int mouseY) {
        // 车窗外框顶檐
        g.fillGradient(winRect.x, winRect.y, winRect.right(), glassRect.y,
                SRETheme.withAlpha(0xFF1A1522, 0.96F * introAlpha),
                SRETheme.withAlpha(0xFF120F19, 0.96F * introAlpha));

        // 若开启「夜雪风景窗」或处于交叉过渡期：在玻璃裁剪区内渲染实时热门地图气象舞台
        float scenicAlpha = physics.scenicBlend() * introAlpha;
        g.enableScissor(glassRect.x + curShakeX, glassRect.y + curShakeY,
                glassRect.right() + curShakeX, glassRect.bottom() + curShakeY);
        if (scenicAlpha > 0.01F) {
            g.pose().pushPose();
            g.pose().translate(glassRect.x, glassRect.y, 0.0F);
            scenicStage.renderStage(g, glassRect.w, glassRect.h, 0.76F, scenicAlpha);
            g.pose().popPose();
        } else {
            // 3D 大厅实景窗：仅叠极轻的月夜蓝靛玻璃反光色，通透明亮不糊泥
            g.fillGradient(glassRect.x, glassRect.y, glassRect.right(), glassRect.bottom(),
                    SRETheme.withAlpha(0xFF0A1020, 0.24F * introAlpha),
                    SRETheme.withAlpha(0xFF0C0E18, 0.14F * introAlpha));
        }

        // 斜向头等玻璃微弱镜面高光带
        BufferBuilder glassFx = CinemaUiBridge.beginQuads(g);
        Matrix4f gm = g.pose().last().pose();
        int sheen = SRETheme.withAlpha(0xFFDCEBFF, 0.045F * introAlpha);
        float sx = glassRect.x + glassRect.w * 0.18F;
        CinemaUiBridge.putQuad(glassFx, gm, sx, glassRect.y, sheen,
                sx + 38.0F, glassRect.y, sheen,
                sx - 24.0F, glassRect.bottom(), 0x00DCEBFF,
                sx - 62.0F, glassRect.bottom(), 0x00DCEBFF);

        // 36×10 可擦除午夜冰霜水雾网格
        float cellW = glassRect.w / (float) SalonPhysicsEngine.FROST_COLS;
        float cellH = glassRect.h / (float) SalonPhysicsEngine.FROST_ROWS;
        for (int r = 0; r < SalonPhysicsEngine.FROST_ROWS; r++) {
            float y0 = glassRect.y + r * cellH;
            float y1 = y0 + cellH + 0.6F;
            for (int c = 0; c < SalonPhysicsEngine.FROST_COLS; c++) {
                float f = physics.frostAt(c, r);
                if (f <= 0.03F) continue;
                float x0 = glassRect.x + c * cellW;
                float x1 = x0 + cellW + 0.6F;
                int frostCol = SRETheme.withAlpha(0xFFCDE2F7, f * 0.26F * introAlpha);
                CinemaUiBridge.putRect(glassFx, gm, x0, y0, x1, y1, frostCol);
            }
        }
        CinemaUiBridge.finishBatch(glassFx, false);

        // 丝绒窗帘切换微闪过渡（两侧绯红丝绒幕轻合再弹开）
        if (physics.curtainFlash() > 0.01F) {
            float cf = Mth.sin(physics.curtainFlash() * Mth.PI);
            int curW = Math.round(glassRect.w * 0.42F * cf);
            int curL = SRETheme.withAlpha(0xFF4C111B, 0.90F * introAlpha);
            int curR = SRETheme.withAlpha(0xFF280810, 0.94F * introAlpha);
            g.fillGradient(glassRect.x, glassRect.y, glassRect.x + curW, glassRect.bottom(), curL, curR);
            g.fillGradient(glassRect.right() - curW, glassRect.y, glassRect.right(), glassRect.bottom(), curL, curR);
            g.fill(glassRect.x + curW - 2, glassRect.y, glassRect.x + curW, glassRect.bottom(),
                    SRETheme.withAlpha(SRETheme.GOLD, 0.85F));
            g.fill(glassRect.right() - curW, glassRect.y, glassRect.right() - curW + 2, glassRect.bottom(),
                    SRETheme.withAlpha(SRETheme.GOLD, 0.85F));
        }

        // 车窗左右锻造黄铜拱角雕塑
        int archW = Mth.clamp(glassRect.w / 10, 40, 74);
        int archH = Mth.clamp(Math.round(archW * 0.72F), 28, glassRect.h - 4);
        int archTint = SRETheme.withAlpha(0xFFFFFFFF, introAlpha);
        SalonSculptAssets.draw(g, Art.WINDOW_ARCH_CORNER, glassRect.x, glassRect.y, archW, archH, archTint, false);
        SalonSculptAssets.draw(g, Art.WINDOW_ARCH_CORNER, glassRect.right() - archW, glassRect.y, archW, archH, archTint, true);

        // 物理汽笛拉绳（挂在车窗左内侧）
        renderWhistleCord(g, mouseX, mouseY);

        // 若玻璃区被鼠标擦过或拉过汽笛，给一条克制的小提示浮标
        if (physics.whistlePullCount() > 0 && glassRect.h >= 44) {
            String badge = "已鸣笛 " + physics.whistlePullCount() + " 次";
            int bw = font.width(badge) + 10;
            int bx = glassRect.right() - bw - 8;
            int by = glassRect.bottom() - 15;
            UiSurface.roundRect(g, bx, by, bx + bw, by + 12, 3, SRETheme.withAlpha(0xFF12101A, 0.72F * introAlpha));
            drawText(g, badge, bx + 5, by + 2, SRETheme.withAlpha(SRETheme.GILT, 0.88F * introAlpha));
        } else if (glassRect.contains(mouseX, mouseY) && !isOverWhistleTassel(mouseX, mouseY) && glassRect.h >= 42) {
            String tip = clipText("划动玻璃擦除午夜霜雾 · 右键哈气 · 拽红绳鸣笛", glassRect.w - 30);
            int tw = font.width(tip);
            int tx = glassRect.x + (glassRect.w - tw) / 2;
            int ty = glassRect.bottom() - 14;
            UiSurface.roundRect(g, tx - 6, ty - 2, tx + tw + 6, ty + 10, 3,
                    SRETheme.withAlpha(0xFF0E0D15, 0.65F * introAlpha));
            drawText(g, tip, tx, ty, SRETheme.withAlpha(SRETheme.IVORY, 0.80F * introAlpha));
        }
        g.disableScissor();

        // 车窗外沿黄铜金属边框
        UiSurface.roundBorder(g, winRect.x, winRect.y, winRect.right(), winRect.bottom(), 4, 1,
                SRETheme.withAlpha(SRETheme.GOLD, 0.80F * introAlpha));
        g.fill(winRect.x + 2, glassRect.y, winRect.right() - 2, glassRect.y + 1,
                SRETheme.withAlpha(SRETheme.GOLD_DIM, 0.72F * introAlpha));
        g.fill(winRect.x + 2, glassRect.bottom(), winRect.right() - 2, glassRect.bottom() + 1,
                SRETheme.withAlpha(SRETheme.GOLD, 0.85F * introAlpha));

        // 顶檐左侧总控室铜铭牌（严格约束右侧安全距，防止窄屏与窗景开关相撞）
        CinemaUiBridge.drawDiamond(g, winRect.x + 11, winRect.y + 9, 4, SRETheme.withAlpha(SRETheme.GILT, introAlpha));
        int maxTitleSpace = Math.max(24, scenicToggleBtn.x - (winRect.x + 24));
        String title = clipText(width >= 720 ? "午夜特快 · 列车长观景总控室" : "列车长观景总控室", maxTitleSpace);
        drawText(g, title, winRect.x + 19, winRect.y + 5, SRETheme.withAlpha(SRETheme.GILT, introAlpha));
        int subStartX = winRect.x + 25 + font.width(title);
        int subAvail = scenicToggleBtn.x - subStartX - 6;
        if (subAvail >= 68) {
            drawText(g, clipText("MIDNIGHT EXPRESS SALON", subAvail), subStartX, winRect.y + 5,
                    SRETheme.withAlpha(SRETheme.MUTED, 0.72F * introAlpha));
        }

        // 顶檐右侧三枚精密按钮
        drawTopBrassPill(g, scenicToggleBtn, physics.isScenicWindowMode() ? "窗景:夜雪" : "窗景:实景",
                "scenic_toggle".equals(hoveredSpecialId), SRETheme.BLUE);
        drawTopBrassPill(g, mapRotBtn, "地图轮换",
                "map_rotation".equals(hoveredSpecialId) || "map_rotation".equals(focusedId), SRETheme.GOLD);
        drawTopBrassPill(g, closeBtn, "X", "close".equals(hoveredSpecialId), SRETheme.SIGNAL);

        // 底部 Solari 机械翻牌公告栏（同步传入外层震动偏移确保折页裁剪 1px 精准）
        flapBoard.render(g, font, flapRect.x, flapRect.y, flapRect.w, flapRect.h, introAlpha, curShakeX, curShakeY);
    }

    private void renderWhistleCord(GuiGraphics g, int mouseX, int mouseY) {
        float pullPx = physics.cordPull() * Math.min(26.0F, glassRect.h * 0.36F);
        float len = cordBaseLen + pullPx;
        float angle = physics.cordAngle();
        float tipX = cordAnchorX + Mth.sin(angle) * len;
        float tipY = cordAnchorY + Mth.cos(angle) * len;

        // 绳索本体（双股黄铜绞线）
        BufferBuilder cord = CinemaUiBridge.beginQuads(g);
        Matrix4f m = g.pose().last().pose();
        CinemaUiBridge.putStrokeSegment(cord, m, cordAnchorX, cordAnchorY, tipX, tipY, 2.2F,
                SRETheme.withAlpha(0xFF7A1A24, introAlpha));
        CinemaUiBridge.putStrokeSegment(cord, m, cordAnchorX + 0.8F, cordAnchorY, tipX + 0.8F, tipY, 0.9F,
                SRETheme.withAlpha(SRETheme.GILT, 0.88F * introAlpha));
        CinemaUiBridge.finishBatch(cord, false);

        // 拽拉张力发光环
        boolean hov = isOverWhistleTassel(mouseX, mouseY) || physics.isCordDragging();
        if (hov || physics.cordPull() > 0.05F) {
            float glowR = 14.0F + physics.cordPull() * 14.0F;
            CinemaUiBridge.fillRadialGlow(g, tipX, tipY + 10.0F, glowR, glowR,
                    SRETheme.withAlpha(SRETheme.GILT, (0.28F + physics.cordPull() * 0.35F) * introAlpha),
                    0x00F3CF83, true);
        }

        // Skija 3× 绯红丝绒黄铜流苏垂坠
        float tasselW = Mth.clamp(glassRect.h * 0.24F, 14.0F, 22.0F);
        float tasselH = tasselW * (84.0F / 48.0F);
        int tint = SRETheme.withAlpha(hov ? 0xFFFFFFFF : 0xFFEFE6D5, introAlpha);
        SalonSculptAssets.drawRotated(g, Art.WHISTLE_TASSEL, tipX, tipY + tasselH * 0.36F,
                tasselW, tasselH, -angle * Mth.RAD_TO_DEG, tint);

        if (hov && !physics.isCordDragging()) {
            String label = "拉汽笛";
            int lx = Math.round(tipX + tasselW * 0.65F);
            int ly = Math.round(tipY + 4.0F);
            UiSurface.roundRect(g, lx - 3, ly - 2, lx + font.width(label) + 4, ly + 10, 3,
                    SRETheme.withAlpha(0xFF14101B, 0.84F * introAlpha));
            drawText(g, label, lx, ly, SRETheme.withAlpha(SRETheme.GILT, introAlpha));
        }
    }

    private void drawTopBrassPill(GuiGraphics g, RectI r, String label, boolean hover, int accent) {
        int bgTop = hover ? SRETheme.blendColors(SRETheme.CARD_BG_HOVER, accent, 0.22F) : SRETheme.withAlpha(0xFF1D1824, 0.92F);
        int bgBot = hover ? SRETheme.CARD_BG_HOVER_BOTTOM : SRETheme.withAlpha(0xFF120F18, 0.94F);
        g.fillGradient(r.x, r.y, r.right(), r.bottom(),
                SRETheme.scaleAlpha(bgTop, introAlpha), SRETheme.scaleAlpha(bgBot, introAlpha));
        UiSurface.roundBorder(g, r.x, r.y, r.right(), r.bottom(), 3, 1,
                SRETheme.withAlpha(hover ? SRETheme.GILT : accent, (hover ? 0.95F : 0.60F) * introAlpha));
        String txt = clipText(label, r.w - 6);
        int tx = r.x + (r.w - font.width(txt)) / 2;
        int ty = r.y + (r.h - font.lineHeight) / 2 + 1;
        drawText(g, txt, tx, ty, SRETheme.withAlpha(hover ? SRETheme.GILT : SRETheme.IVORY, introAlpha));
    }

    // ══════════════════════════════════════════════════════════════════
    // 3. 左翼：可翻页头等护照 + 重型铁路道岔扳手 + 返回/离开底栏
    // ══════════════════════════════════════════════════════════════════

    private void renderLeftWing(GuiGraphics g, int mouseX, int mouseY) {
        renderPassportCard(g, mouseX, mouseY);
        renderTurnoutLever(g, mouseX, mouseY);
        renderLeftFooterButtons(g);
    }

    private void renderPassportCard(GuiGraphics g, int mouseX, int mouseY) {
        RectI r = passportRect;
        float flip = physics.passportFlip();
        boolean showBack = flip >= 0.5F;
        // 真实横向翻页缩放挤压感
        float scaleX = Math.max(0.06F, Math.abs(Mth.cos(flip * Mth.PI)));
        boolean hov = r.contains(mouseX, mouseY);
        boolean focused = "player_stats".equals(focusedId);

        g.pose().pushPose();
        g.pose().translate(r.cx(), r.cy(), 0.0F);
        g.pose().scale(scaleX, 1.0F, 1.0F);
        g.pose().translate(-r.cx(), -r.cy(), 0.0F);

        int topCol = showBack ? 0xF0251E19 : (hov ? 0xF22D1C26 : 0xEB221620);
        int botCol = showBack ? 0xF4181412 : 0xF2120E16;
        g.fillGradient(r.x + 1, r.y + 1, r.right() - 1, r.bottom() - 1,
                SRETheme.scaleAlpha(topCol, introAlpha), SRETheme.scaleAlpha(botCol, introAlpha));
        UiSurface.roundBorder(g, r.x, r.y, r.right(), r.bottom(), 5, 1,
                SRETheme.withAlpha(hov || focused ? SRETheme.GILT : SRETheme.GOLD, (hov ? 0.92F : 0.72F) * introAlpha));
        UiSurface.roundBorder(g, r.x + 3, r.y + 3, r.right() - 3, r.bottom() - 3, 3, 1,
                SRETheme.withAlpha(SRETheme.GOLD_DIM, 0.45F * introAlpha));

        if (!showBack) {
            // === 护照封面：头像 + 玩家名 + 累计游玩天数表盘 + 胜场简报 ===
            drawText(g, "头等乘车护照", r.x + 8, r.y + 6,
                    SRETheme.withAlpha(SRETheme.GILT, 0.90F * introAlpha));
            String flipHint = "翻页 >";
            drawText(g, flipHint, r.right() - font.width(flipHint) - 7, r.y + 6,
                    SRETheme.withAlpha(hov ? SRETheme.GILT : SRETheme.MUTED, 0.85F * introAlpha));

            int avatarSize = Mth.clamp(Math.min(r.w / 4, r.h / 3), 18, 32);
            int ax = r.x + 9;
            int ay = r.y + 19;
            UiSurface.roundBorder(g, ax - 1, ay - 1, ax + avatarSize + 1, ay + avatarSize + 1, 3, 1,
                    SRETheme.withAlpha(SRETheme.GOLD, 0.82F * introAlpha));
            UiSurface.drawPlayerAvatar(g, snapshot.playerUuid(), ax, ay, avatarSize, introAlpha, false);

            int infoX = ax + avatarSize + 7;
            int infoW = Math.max(24, r.right() - infoX - 7);
            drawText(g, clipText(snapshot.playerName(), infoW), infoX, ay + 1, SRETheme.withAlpha(SRETheme.IVORY, introAlpha));
            if (ay + 20 <= r.bottom() - 4) {
                drawText(g, clipText("累计 " + snapshot.daysPlayed() + " 天", infoW), infoX, ay + 11,
                        SRETheme.withAlpha(SRETheme.GILT, 0.92F * introAlpha));
            }
            if (avatarSize >= 26 && ay + 30 <= r.bottom() - 10) {
                drawText(g, clipText("胜 " + snapshot.totalWins() + " / " + snapshot.totalGames() + " 局", infoW),
                        infoX, ay + 21, SRETheme.withAlpha(SRETheme.MUTED, 0.88F * introAlpha));
            }

            // 当日航行进度细黄铜轨
            int barY = Math.min(r.bottom() - 17, ay + avatarSize + 8);
            int barX = r.x + 9;
            int barW = r.w - 18;
            if (barY >= ay + avatarSize + 3 && barY + 13 <= r.bottom()) {
                g.fill(barX, barY, barX + barW, barY + 3, SRETheme.withAlpha(0xFF0A0910, 0.90F * introAlpha));
                int fillW = Math.max(2, Math.round(barW * Mth.clamp(snapshot.dayProgress(), 0.0F, 1.0F)));
                g.fill(barX, barY, barX + fillW, barY + 3, SRETheme.withAlpha(SRETheme.GOLD, 0.92F * introAlpha));
                drawText(g, clipText(snapshot.worldName(), barW), barX, barY + 5,
                        SRETheme.withAlpha(SRETheme.MUTED, 0.82F * introAlpha));
            }
        } else {
            // === 护照内页：飞轮纹章水印 + 坐标/延迟 + 详细战绩铜印直达 ===
            int crestSize = Mth.clamp(Math.min(r.w, r.h) / 2, 28, 52);
            SalonSculptAssets.draw(g, Art.PASSPORT_CREST, r.right() - crestSize - 4, r.y + 8,
                    crestSize, crestSize, SRETheme.withAlpha(0xFFFFFFFF, 0.24F * introAlpha));

            drawText(g, "航行签证内页", r.x + 8, r.y + 6,
                    SRETheme.withAlpha(SRETheme.GILT, 0.92F * introAlpha));
            String backHint = "< 封面";
            drawText(g, backHint, r.right() - font.width(backHint) - 7, r.y + 6,
                    SRETheme.withAlpha(SRETheme.MUTED, 0.82F * introAlpha));

            int textW = r.w - 16;
            int ly = r.y + 19;
            if (ly + 10 <= statsStampRect.y) {
                drawText(g, clipText("战绩: " + snapshot.totalWins() + " 胜 / " + snapshot.totalGames() + " 局", textW),
                        r.x + 8, ly, SRETheme.withAlpha(SRETheme.IVORY, introAlpha));
            }
            if (ly + 21 <= statsStampRect.y) {
                drawText(g, clipText("坐标: " + snapshot.coordsText(), textW),
                        r.x + 8, ly + 11, SRETheme.withAlpha(SRETheme.MUTED, 0.88F * introAlpha));
            }
            if (ly + 32 <= statsStampRect.y) {
                drawText(g, clipText("连线: " + snapshot.connectionText(), textW),
                        r.x + 8, ly + 22, SRETheme.withAlpha(SRETheme.BLUE, 0.88F * introAlpha));
            }

            // 详细战绩绯红鎏金火漆直达按钮
            boolean stampHov = statsStampRect.contains(mouseX, mouseY);
            g.fillGradient(statsStampRect.x, statsStampRect.y, statsStampRect.right(), statsStampRect.bottom(),
                    SRETheme.withAlpha(stampHov ? 0xFFA42632 : 0xFF7B1B25, introAlpha),
                    SRETheme.withAlpha(0xFF471018, introAlpha));
            UiSurface.roundBorder(g, statsStampRect.x, statsStampRect.y, statsStampRect.right(), statsStampRect.bottom(),
                    3, 1, SRETheme.withAlpha(stampHov ? SRETheme.GILT : SRETheme.GOLD, introAlpha));
            String btnText = clipText("查看详细战绩", statsStampRect.w - 8);
            int tx = statsStampRect.x + (statsStampRect.w - font.width(btnText)) / 2;
            int ty = statsStampRect.y + (statsStampRect.h - font.lineHeight) / 2 + 1;
            drawText(g, btnText, tx, ty, SRETheme.withAlpha(SRETheme.GILT, introAlpha));
        }

        g.pose().popPose();
    }

    private void renderTurnoutLever(GuiGraphics g, int mouseX, int mouseY) {
        RectI r = leverPanelRect;
        boolean participating = effectiveParticipating();
        boolean hov = r.contains(mouseX, mouseY) || physics.isLeverDragging();
        boolean focused = "participation".equals(focusedId);
        int stateColor = participating ? SRETheme.GREEN : SRETheme.AMBER;

        UiSurface.obsidianPanel(g, r.x, r.y, r.w, r.h, hov || focused ? SRETheme.GILT : stateColor, introAlpha);

        // 左侧 Skija 3× 重型铸铁道岔齿板与可拖拽黄铜拉杆
        RectI tr = leverTrackRect;
        SalonSculptAssets.draw(g, Art.LEVER_BASE, tr.x, tr.y, tr.w, tr.h,
                SRETheme.withAlpha(0xFFFFFFFF, introAlpha));

        float leverT = Mth.clamp(physics.leverPos(), 0.0F, 1.0F);
        float pivotX = tr.cx();
        float pivotY = tr.cy();
        float topY = tr.y + tr.h * 0.22F;
        float botY = tr.y + tr.h * 0.78F;
        float knobY = Mth.lerp(leverT, botY, topY);
        float knobX = pivotX;

        // 金属拉杆臂
        BufferBuilder rod = CinemaUiBridge.beginQuads(g);
        Matrix4f m = g.pose().last().pose();
        CinemaUiBridge.putStrokeSegment(rod, m, pivotX, pivotY, knobX, knobY, 4.0F,
                SRETheme.withAlpha(0xFF8B5E28, introAlpha));
        CinemaUiBridge.putStrokeSegment(rod, m, pivotX - 0.8F, pivotY, knobX - 0.8F, knobY, 1.4F,
                SRETheme.withAlpha(SRETheme.GILT, introAlpha));
        CinemaUiBridge.finishBatch(rod, false);

        // 黄铜球头（带状态背光）
        int knobSize = Mth.clamp(Math.round(tr.w * 0.56F), 16, 26);
        CinemaUiBridge.fillRadialGlow(g, knobX, knobY, knobSize * 0.9F, knobSize * 0.9F,
                SRETheme.withAlpha(stateColor, (hov ? 0.42F : 0.22F) * introAlpha),
                SRETheme.withAlpha(stateColor, 0.0F), true);
        SalonSculptAssets.draw(g, Art.LEVER_KNOB,
                Math.round(knobX - knobSize * 0.5F), Math.round(knobY - knobSize * 0.5F),
                knobSize, knobSize, SRETheme.withAlpha(0xFFFFFFFF, introAlpha));

        // 右侧双色铁路信号灯与状态铭牌
        int infoX = tr.right() + 7;
        int infoW = Math.max(30, r.right() - infoX - 6);

        int lampY = r.y + (r.h >= 66 ? 10 : 7);
        drawSignalLamp(g, infoX + 5, lampY + 4, 4, SRETheme.GREEN, participating ? 1.0F : 0.16F);
        drawText(g, clipText("登车", infoW - 14), infoX + 13, lampY,
                SRETheme.withAlpha(participating ? SRETheme.GREEN : SRETheme.MUTED, introAlpha));

        int lamp2Y = lampY + (r.h >= 66 ? 13 : 11);
        drawSignalLamp(g, infoX + 5, lamp2Y + 4, 4, SRETheme.AMBER, !participating ? 1.0F : 0.16F);
        drawText(g, clipText("休整", infoW - 14), infoX + 13, lamp2Y,
                SRETheme.withAlpha(!participating ? SRETheme.AMBER : SRETheme.MUTED, introAlpha));

        int midY = Math.max(lamp2Y + 12, r.bottom() - (r.h >= 68 ? 26 : 15));
        if (midY + 9 <= r.bottom() - 3) {
            String mainState = participating ? "退出本局" : "参加本局";
            drawText(g, clipText(mainState, infoW), infoX, midY,
                    SRETheme.withAlpha(hov ? SRETheme.GILT : SRETheme.IVORY, introAlpha));
        }
        if (r.h >= 68 && midY + 20 <= r.bottom() - 3) {
            drawText(g, clipText("点击/拖拽扳闸", infoW), infoX, midY + 11,
                    SRETheme.withAlpha(SRETheme.MUTED, 0.80F * introAlpha));
        }
    }

    private void drawSignalLamp(GuiGraphics g, int cx, int cy, int r, int color, float intensity) {
        if (intensity > 0.4F) {
            CinemaUiBridge.fillRadialGlow(g, cx, cy, r * 2.6F, r * 2.6F,
                    SRETheme.withAlpha(color, 0.48F * intensity * introAlpha),
                    SRETheme.withAlpha(color, 0.0F), true);
        }
        UiSurface.roundRect(g, cx - r, cy - r, cx + r, cy + r, r,
                SRETheme.withAlpha(SRETheme.blendColors(0xFF14121B, color, intensity), introAlpha));
        UiSurface.roundBorder(g, cx - r, cy - r, cx + r, cy + r, r, 1,
                SRETheme.withAlpha(SRETheme.GOLD_DIM, 0.80F * introAlpha));
    }

    private void renderLeftFooterButtons(GuiGraphics g) {
        // 返回游戏主拉手
        boolean resHov = "resume".equals(hoveredSpecialId) || "resume".equals(focusedId);
        int rTop = resHov ? 0xF24A3420 : 0xEC2E2119;
        int rBot = resHov ? 0xF4291C14 : 0xF0171214;
        g.fillGradient(resumeBtn.x, resumeBtn.y, resumeBtn.right(), resumeBtn.bottom(),
                SRETheme.scaleAlpha(rTop, introAlpha), SRETheme.scaleAlpha(rBot, introAlpha));
        UiSurface.roundBorder(g, resumeBtn.x, resumeBtn.y, resumeBtn.right(), resumeBtn.bottom(), 4, 1,
                SRETheme.withAlpha(resHov ? SRETheme.GILT : SRETheme.GOLD, introAlpha));
        if (resHov) {
            CinemaUiBridge.fillRadialGlow(g, resumeBtn.cx(), resumeBtn.cy(), resumeBtn.w * 0.55F, resumeBtn.h * 0.9F,
                    SRETheme.withAlpha(SRETheme.GILT, 0.20F * introAlpha), 0x00F3CF83, true);
        }
        String resTxt = clipText("返回游戏", resumeBtn.w - 10);
        drawText(g, resTxt, resumeBtn.x + (resumeBtn.w - font.width(resTxt)) / 2,
                resumeBtn.y + (resumeBtn.h - font.lineHeight) / 2 + 1,
                SRETheme.withAlpha(resHov ? 0xFFFFF5D4 : SRETheme.GILT, introAlpha));

        // 离开大厅锁扣键
        boolean disHov = "disconnect".equals(hoveredSpecialId) || "disconnect".equals(focusedId);
        int dTop = disHov ? 0xF04E1D25 : 0xE824151B;
        int dBot = 0xEE130C12;
        g.fillGradient(disconnectBtn.x, disconnectBtn.y, disconnectBtn.right(), disconnectBtn.bottom(),
                SRETheme.scaleAlpha(dTop, introAlpha), SRETheme.scaleAlpha(dBot, introAlpha));
        UiSurface.roundBorder(g, disconnectBtn.x, disconnectBtn.y, disconnectBtn.right(), disconnectBtn.bottom(), 4, 1,
                SRETheme.withAlpha(disHov ? SRETheme.EMBER : SRETheme.WAX, introAlpha));
        String disTxt = clipText("离开", disconnectBtn.w - 6);
        drawText(g, disTxt, disconnectBtn.x + (disconnectBtn.w - font.width(disTxt)) / 2,
                disconnectBtn.y + (disconnectBtn.h - font.lineHeight) / 2 + 1,
                SRETheme.withAlpha(disHov ? SRETheme.IVORY : SRETheme.MUTED, introAlpha));
    }

    // ══════════════════════════════════════════════════════════════════
    // 4. 中央桌面：黄铜气动传书光轨 + 六大 Skija 3× 活体实体器物
    // ══════════════════════════════════════════════════════════════════

    private void renderCenterDesk(GuiGraphics g, int mouseX, int mouseY) {
        UiSurface.obsidianPanel(g, centerCol.x, centerCol.y, centerCol.w, centerCol.h, SRETheme.GOLD, introAlpha);

        // 中央区头标
        String heading = clipText("列车长案台 · 核心旅途器物", centerCol.w - 22);
        drawText(g, heading, centerCol.x + 12, centerCol.y + 5,
                SRETheme.withAlpha(SRETheme.GILT, 0.88F * introAlpha));

        // 环绕桌缘的黄铜气动传书光轨 + 发光传书胶囊
        renderPneumaticTrack(g);

        // 六大活体器物展位
        for (int i = 0; i < 6; i++) {
            String sub = switch (i) {
                case 0 -> snapshot.activeRoleCardLabel();
                case 1 -> "箱库与收藏";
                case 2 -> "头等票务商行";
                case 3 -> "命运三轴轮盘";
                case 4 -> "外观典藏画册";
                default -> snapshot.rateUpLabel();
            };
            int accent = switch (i) {
                case 0 -> snapshot.activeRoleCardIndex() >= 0 ? SRETheme.GREEN : SRETheme.GOLD;
                case 1 -> SRETheme.GILT;
                case 2 -> SRETheme.AMBER;
                case 3 -> SRETheme.EMBER;
                case 4 -> SRETheme.BLUE;
                default -> snapshot.hasRateUp() ? SRETheme.GILT : SRETheme.GOLD_DIM;
            };
            renderArtifactSlot(g, i, artifactRects[i], ARTIFACT_TITLES[i], sub, accent,
                    ARTIFACT_IDS[i].equals(focusedId));
        }
    }

    private void renderPneumaticTrack(GuiGraphics g) {
        RectI tr = trackRect;
        // 管道双层铜壁轮廓
        UiSurface.roundBorder(g, tr.x, tr.y, tr.right(), tr.bottom(), 5, 1,
                SRETheme.withAlpha(SRETheme.GOLD_DIM, 0.65F * introAlpha));
        UiSurface.roundBorder(g, tr.x + 2, tr.y + 2, tr.right() - 2, tr.bottom() - 2, 4, 1,
                SRETheme.withAlpha(0xFF2B2219, 0.72F * introAlpha));

        physics.sampleShuttleOnTrack(tr.x + 1, tr.y + 1, tr.right() - 1, tr.bottom() - 1, shuttleXY);

        // 发光尾迹线段（OpenGL Additive）
        BufferBuilder trail = CinemaUiBridge.beginQuads(g);
        Matrix4f m = g.pose().last().pose();
        for (int i = 0; i < SalonPhysicsEngine.TRAIL_LEN - 1; i++) {
            float t0 = 1.0F - i / (float) SalonPhysicsEngine.TRAIL_LEN;
            float x0 = physics.trailX(i), y0 = physics.trailY(i);
            float x1 = physics.trailX(i + 1), y1 = physics.trailY(i + 1);
            if (Math.abs(x0 - x1) + Math.abs(y0 - y1) > 42.0F) continue;
            CinemaUiBridge.putStrokeSegment(trail, m, x0, y0, x1, y1,
                    1.2F + t0 * 2.2F, SRETheme.withAlpha(SRETheme.GILT, t0 * 0.65F * introAlpha));
        }
        CinemaUiBridge.finishBatch(trail, true);

        // 发光黄铜传书胶囊主体
        float sx = shuttleXY[0], sy = shuttleXY[1];
        float flare = physics.shuttleFlare();
        CinemaUiBridge.fillRadialGlow(g, sx, sy, 9.0F + flare * 7.0F, 9.0F + flare * 7.0F,
                SRETheme.withAlpha(SRETheme.GILT, (0.55F + flare * 0.35F) * introAlpha), 0x00F3CF83, true);
        CinemaUiBridge.drawDiamond(g, Math.round(sx), Math.round(sy), 3,
                SRETheme.withAlpha(0xFFFFF8DF, introAlpha));
    }

    private void renderArtifactSlot(GuiGraphics g, int index, RectI r, String title, String subtitle,
                                    int accent, boolean focused) {
        float hov = Math.max(physics.artifactHover(index), focused ? 0.85F : 0.0F);
        float press = physics.artifactPress(index);
        float liftY = -hov * 3.5F + press * 2.0F;

        g.pose().pushPose();
        g.pose().translate(0.0F, liftY, 0.0F);

        // 底座绒面台板
        int bgTop = SRETheme.blendColors(0xE81C1824, 0xF2332524, hov);
        int bgBot = SRETheme.blendColors(0xEE110E17, 0xF41B141B, hov);
        g.fillGradient(r.x + 1, r.y + 1, r.right() - 1, r.bottom() - 1,
                SRETheme.scaleAlpha(bgTop, introAlpha), SRETheme.scaleAlpha(bgBot, introAlpha));

        // 悬停柔光与金属边
        if (hov > 0.03F) {
            CinemaUiBridge.fillRadialGlow(g, r.cx(), r.y + r.h * 0.42F, r.w * 0.56F, r.h * 0.44F,
                    SRETheme.withAlpha(accent, 0.24F * hov * introAlpha), SRETheme.withAlpha(accent, 0.0F), true);
        }
        UiSurface.roundBorder(g, r.x, r.y, r.right(), r.bottom(), 5, 1,
                SRETheme.withAlpha(SRETheme.blendColors(SRETheme.BORDER, accent, hov),
                        (0.65F + hov * 0.32F) * introAlpha));
        // 顶部细鎏金饰沿
        g.fill(r.x + 5, r.y + 1, r.right() - 5, r.y + 2,
                SRETheme.withAlpha(SRETheme.GILT, (0.28F + hov * 0.55F) * introAlpha));

        // 器物主雕塑舞台区域（上方 60%）
        int artH = Math.max(24, Math.round(r.h * 0.58F));
        int artW = Math.max(28, r.w - 12);
        int artCx = Math.round(r.cx());
        int artCy = r.y + 4 + artH / 2;
        int artSize = Math.min(artW, artH);
        renderLivingArtifact(g, index, artCx, artCy, artSize, hov, Math.round(liftY));

        // 下方清晰标题与实时副标
        int textTop = r.bottom() - (r.h >= 78 ? 24 : 14);
        String clippedTitle = clipText(title, r.w - 8);
        drawText(g, clippedTitle, r.x + (r.w - font.width(clippedTitle)) / 2, textTop,
                SRETheme.withAlpha(hov > 0.3F ? SRETheme.GILT : SRETheme.IVORY, introAlpha));
        if (r.h >= 78) {
            String clippedSub = clipText(subtitle, r.w - 8);
            int subColor = (index == 0 && snapshot.activeRoleCardIndex() >= 0) ? SRETheme.GREEN
                    : (index == 5 && snapshot.hasRateUp() ? SRETheme.GILT : SRETheme.MUTED);
            drawText(g, clippedSub, r.x + (r.w - font.width(clippedSub)) / 2, textTop + 11,
                    SRETheme.withAlpha(subColor, 0.88F * introAlpha));
        }

        // 职业卡已预订激活红/绿火漆微标
        if (index == 0 && snapshot.activeRoleCardIndex() >= 0) {
            CinemaSculptAssets.draw(g, CinemaSculptAssets.Art.WAX_SEAL_GOLD,
                    r.right() - 16, r.y + 3, 13, 13, SRETheme.withAlpha(0xFFFFFFFF, introAlpha));
        }

        g.pose().popPose();
    }

    /** 绘制 6 件拥有各自独立物理机械微动画的 Skija 3× 活体桌面器物。 */
    private void renderLivingArtifact(GuiGraphics g, int index, int cx, int cy, int size, float hov, int liftYInt) {
        int white = SRETheme.withAlpha(0xFFFFFFFF, introAlpha);
        switch (index) {
            case 0 -> {
                // 0. 职业卡：三张塔罗牌悬停扇形弹射 + 牌匣主体
                float cardW = size * 0.42F;
                float cardH = cardW * (62.0F / 44.0F);
                float pop = hov * size * 0.16F;
                float spread = 6.0F + hov * 14.0F;
                SalonSculptAssets.drawRotated(g, Art.ARTIFACT_TAROT_SLIP, cx - cardW * 0.34F - hov * 5.0F,
                        cy - size * 0.12F - pop * 0.8F, cardW, cardH, -spread, white);
                SalonSculptAssets.drawRotated(g, Art.ARTIFACT_TAROT_SLIP, cx + cardW * 0.34F + hov * 5.0F,
                        cy - size * 0.12F - pop * 0.8F, cardW, cardH, spread, white);
                SalonSculptAssets.drawRotated(g, Art.ARTIFACT_TAROT_SLIP, cx,
                        cy - size * 0.16F - pop * 1.15F, cardW, cardH, 0.0F, white);
                int bw = Math.round(size * 0.96F);
                int bh = Math.round(bw * (84.0F / 96.0F));
                SalonSculptAssets.draw(g, Art.ARTIFACT_CARDS_BOX, cx - bw / 2, cy - bh / 2 + Math.round(size * 0.08F),
                        bw, bh, white);
            }
            case 1 -> {
                // 1. 仓库：行李保险箱，悬停箱盖掀开透出暖金内光！
                int tw = Math.round(size * 0.96F);
                int bodyH = Math.round(tw * (62.0F / 96.0F));
                int lidH = Math.round(tw * (36.0F / 96.0F));
                int bodyY = cy - bodyH / 2 + Math.round(size * 0.10F);
                if (hov > 0.04F) {
                    CinemaUiBridge.fillRadialGlow(g, cx, bodyY + 3.0F, tw * 0.48F, bodyH * 0.38F,
                            SRETheme.withAlpha(SRETheme.GILT, 0.65F * hov * introAlpha), 0x00F3CF83, true);
                }
                SalonSculptAssets.draw(g, Art.ARTIFACT_TRUNK_BODY, cx - tw / 2, bodyY, tw, bodyH, white);
                float lift = hov * size * 0.16F;
                SalonSculptAssets.drawRotated(g, Art.ARTIFACT_TRUNK_LID, cx,
                        bodyY - lidH * 0.24F - lift, tw, lidH, -hov * 7.5F, white);
            }
            case 2 -> {
                // 2. 商城：头等车厢黄铜桌铃（可摇晃敲响声波涟漪！）
                float bw = size * 0.92F;
                float bh = bw * (82.0F / 92.0F);
                float swingDeg = physics.bellSwingAngle() * Mth.RAD_TO_DEG
                        + (hov > 0.05F && CinemaUiBridge.motionEnabled() ? Mth.sin(timeSec * 12.0F) * 2.5F * hov : 0.0F);
                SalonSculptAssets.drawRotated(g, Art.ARTIFACT_DESK_BELL, cx, cy, bw, bh, swingDeg, white);
            }
            case 3 -> {
                // 3. 抽奖：微缩三轴黄铜命运机（镂空窗底层实时飞转三联滚轮！）
                int fw = Math.round(size * 0.98F);
                int fh = Math.round(fw * (82.0F / 96.0F));
                int fx = cx - fw / 2;
                int fy = cy - fh / 2;
                // 滚轮槽深曜底板与真双符号连续滚动（裁剪在三联窗框内）
                int winL = fx + Math.round(fw * 0.17F);
                int winT = fy + Math.round(fh * 0.29F);
                int winW = Math.round(fw * 0.61F);
                int winH = Math.round(fh * 0.37F);
                g.fill(winL, winT, winL + winW, winT + winH, SRETheme.withAlpha(0xFF14111A, introAlpha));
                float reelW = winW / 3.0F;
                float stepPx = Math.max(10.0F, winH * 0.56F);
                int scX = curShakeX;
                int scY = curShakeY + liftYInt;
                g.enableScissor(winL + scX, winT + scY, winL + winW + scX, winT + winH + scY);
                for (int reel = 0; reel < 3; reel++) {
                    float phase = physics.slotReelPhase() * (1.0F + reel * 0.38F) + reel * 2.3F;
                    int baseIdx = Math.floorMod((int) Math.floor(phase), SLOT_SYMBOLS.length);
                    float frac = phase - (float) Math.floor(phase);
                    int rx = Math.round(winL + reel * reelW + reelW * 0.5F);
                    for (int k = 0; k < 2; k++) {
                        int symIdx = (baseIdx + k) % SLOT_SYMBOLS.length;
                        float offsetY = (frac - k) * stepPx;
                        int ry = Math.round(winT + winH * 0.5F - 4.0F + offsetY);
                        int symCol = (symIdx == 0) ? SRETheme.GILT : SRETheme.IVORY;
                        String sym = SLOT_SYMBOLS[symIdx];
                        drawText(g, sym, rx - font.width(sym) / 2, ry,
                                SRETheme.withAlpha(symCol, introAlpha));
                    }
                }
                g.disableScissor();
                // 外层 Skija 3× 镂空命运机黄铜外壳
                SalonSculptAssets.draw(g, Art.ARTIFACT_SLOT_FRAME, fx, fy, fw, fh, white);
            }
            case 4 -> {
                // 4. 皮肤图鉴：压花皮革画册，悬停书页翘起翻展
                float aw = size * 0.92F;
                float ah = aw * (82.0F / 92.0F);
                SalonSculptAssets.draw(g, Art.ARTIFACT_ALBUM_BASE, Math.round(cx - aw * 0.5F),
                        Math.round(cy - ah * 0.5F), Math.round(aw), Math.round(ah), white);
                if (hov > 0.02F) {
                    SalonSculptAssets.drawRotated(g, Art.ARTIFACT_ALBUM_PAGE,
                            cx + hov * 3.0F, cy - hov * 3.0F,
                            aw * 0.86F, ah * 0.86F, -hov * 10.5F,
                            SRETheme.withAlpha(0xFFFFFFFF, Math.min(1.0F, 0.25F + hov * 0.85F) * introAlpha));
                }
            }
            case 5 -> {
                // 5. 概率 UP：迷你黄铜旗架 + 当期 UP 职业真实 14×17 风动旗帜（严格防溢出遮字）
                int sw = Math.round(size * 0.92F);
                int sh = Math.round(sw * (86.0F / 88.0F));
                SalonSculptAssets.draw(g, Art.ARTIFACT_FLAG_STAND, cx - sw / 2, cy - sh / 2, sw, sh, white);
                ResourceLocation sprite = snapshot.rateUpRoleId() != null
                        ? RoleFlagRenderer.resolveRoleSpriteById(snapshot.rateUpRoleId())
                        : RoleFlagRenderer.resolveRoleSprite(null);
                float rodY = cy - sh * 0.30F;
                int flagScale = size >= 98 ? 2 : 1;
                int accentCol = snapshot.hasRateUp() ? SRETheme.GILT : SRETheme.GOLD;
                RoleFlagRenderer.drawWavingVelvetPennantFlag(g, sprite, cx, rodY, flagScale, accentCol,
                        introAlpha, false, 0.0F, timeSec, 0.42F + hov * 0.85F, 1.4F);
            }
            default -> {
            }
        }
    }

    // ══════════════════════════════════════════════════════════════════
    // 5. 右翼：酒店前台物理单摆铜钥匙挂牌墙 + 桌角摩斯发报电键
    // ══════════════════════════════════════════════════════════════════

    private void renderRightRack(GuiGraphics g, int mouseX, int mouseY) {
        UiSurface.obsidianPanel(g, rightCol.x, rightCol.y, rightCol.w, rightCol.h, SRETheme.GOLD, introAlpha);
        drawText(g, clipText("邮电与调度挂架", rightCol.w - 58), rightCol.x + 10, rightCol.y + 5,
                SRETheme.withAlpha(SRETheme.GILT, 0.88F * introAlpha));
        if (rightCol.w >= 190) {
            String hint = "扫过摇摆";
            drawText(g, hint, rightCol.right() - font.width(hint) - 9, rightCol.y + 5,
                    SRETheme.withAlpha(SRETheme.MUTED, 0.72F * introAlpha));
        }

        // 每行顶部横贯一根精致黄铜挂钩横梁
        for (int row = 0; row < 5; row++) {
            int barY = rackRects[row * 2].y + 2;
            g.fill(rightCol.x + 6, barY, rightCol.right() - 6, barY + 1,
                    SRETheme.withAlpha(SRETheme.GOLD_DIM, 0.55F * introAlpha));
        }

        for (int i = 0; i < 9; i++) {
            renderPendulumKeyTag(g, i, rackRects[i], RACK_NAMES[i], RACK_IDS[i].equals(focusedId));
        }

        // 第 10 格（右下角）：桌角复古黄铜摩斯发报电键
        renderTelegraphToy(g, mouseX, mouseY);
    }

    private void renderPendulumKeyTag(GuiGraphics g, int idx, RectI r, String name, boolean focused) {
        boolean isAdminTag = (idx == 7 || idx == 8);
        boolean locked = isAdminTag && !snapshot.operator();
        float hov = Math.max(physics.tagHover(idx), focused ? 0.85F : 0.0F);
        float thetaDeg = physics.tagTheta(idx) * Mth.RAD_TO_DEG;
        float shakeX = physics.tagShake(idx) > 0.01F ? Mth.sin(timeSec * 78.0F) * 2.4F * physics.tagShake(idx) : 0.0F;

        float hookX = r.cx();
        float hookY = r.y + 4.0F;

        // 挂钩黄铜圆钉
        CinemaUiBridge.drawDiamond(g, Math.round(hookX), Math.round(hookY - 1.0F), 2,
                SRETheme.withAlpha(SRETheme.GILT, 0.88F * introAlpha));

        // 绕挂环孔做真实单摆旋转！
        g.pose().pushPose();
        g.pose().translate(hookX + shakeX, hookY, 0.0F);
        if (Math.abs(thetaDeg) > 0.02F) {
            g.pose().mulPose(new Quaternionf().rotationZ(thetaDeg * Mth.DEG_TO_RAD));
        }
        g.pose().translate(-hookX, -hookY, 0.0F);

        float alpha = (locked ? 0.62F : 1.0F) * introAlpha;
        Art tagArt = (hov > 0.35F && !locked) ? Art.KEY_TAG_GOLD : Art.KEY_TAG_BRONZE;
        SalonSculptAssets.draw(g, tagArt, r.x, r.y, r.w, r.h, SRETheme.withAlpha(0xFFFFFFFF, alpha));

        // 铜牌文字与专属功能微件
        int textLeft = r.x + 8;
        int rightReserve = (idx == 6) ? 30 : ((idx == 5 || idx == 0 || idx == 1) ? 20 : 8);
        int textMaxW = Math.max(24, r.w - 8 - rightReserve);
        String clipped = clipText(name, textMaxW);
        int textY = r.y + Math.max(8, (r.h - font.lineHeight) / 2 + 2);
        int textCol = locked ? SRETheme.MUTED : (hov > 0.3F ? SRETheme.GILT : SRETheme.IVORY);
        drawText(g, clipped, textLeft, textY, SRETheme.withAlpha(textCol, introAlpha));

        // 专属活体角标：
        if (idx == 0) {
            // 邮箱：未读或可领邮件绯红火漆红点！
            int badge = snapshot.unreadMailCount() > 0 ? snapshot.unreadMailCount() : snapshot.claimableMailCount();
            if (badge > 0) {
                float pulse = CinemaUiBridge.motionEnabled() ? (0.85F + 0.15F * Mth.sin(timeSec * 6.0F)) : 1.0F;
                String cnt = badge > 99 ? "99+" : String.valueOf(badge);
                int bw = Math.max(13, font.width(cnt) + 6);
                int bx = r.right() - bw - 6;
                int by = r.y + Math.max(6, (r.h - 11) / 2 + 1);
                UiSurface.roundRect(g, bx, by, bx + bw, by + 11, 5, SRETheme.withAlpha(SRETheme.SIGNAL, pulse * introAlpha));
                drawText(g, cnt, bx + (bw - font.width(cnt)) / 2, by + 2,
                        SRETheme.withAlpha(0xFFFFFFFF, introAlpha));
            }
        } else if (idx == 1 && snapshot.activeEventCount() > 0) {
            // 活动：进行中活动数量鎏金微标
            String cnt = String.valueOf(snapshot.activeEventCount());
            int bw = Math.max(13, font.width(cnt) + 6);
            int bx = r.right() - bw - 6;
            int by = r.y + Math.max(6, (r.h - 11) / 2 + 1);
            UiSurface.roundRect(g, bx, by, bx + bw, by + 11, 5, SRETheme.withAlpha(SRETheme.GOLD, 0.88F * introAlpha));
            drawText(g, cnt, bx + (bw - font.width(cnt)) / 2, by + 2,
                    SRETheme.withAlpha(SRETheme.OBSIDIAN_DEEP, introAlpha));
        } else if (idx == 5) {
            // 客户端选项：双联咬合旋转小黄铜齿轮
            drawMiniGears(g, r.right() - 14, r.y + r.h / 2 + 2, hov);
        } else if (idx == 6) {
            // 游戏提示：内嵌实体黄铜拨动开关（原位切换不关屏！）
            int sw = 22, sh = 10;
            int sx = r.right() - sw - 7;
            int sy = r.y + Math.max(7, (r.h - sh) / 2 + 2);
            UiSurface.switchTrack(g, sx, sy, sw, sh, tipsSwitchOn, tipsSwitchKnob, hov > 0.3F);
        } else if (isAdminTag) {
            // OP 管理员入口：实体防误触透明保护翻盖（OP 悬停掀起亮指挥红灯！）
            if (snapshot.operator()) {
                drawSignalLamp(g, r.right() - 11, r.y + r.h / 2 + 2, 3, SRETheme.EMBER,
                        0.45F + physics.tagCoverOpen(idx) * 0.55F);
            }
            float open = physics.tagCoverOpen(idx);
            float coverScaleY = Math.max(0.14F, 1.0F - open * 0.86F);
            int covH = Math.max(4, Math.round((r.h - 8) * coverScaleY));
            SalonSculptAssets.draw(g, Art.KEY_SAFETY_COVER, r.x + 4, r.y + 6, r.w - 8, covH,
                    SRETheme.withAlpha(0xFFFFFFFF, (locked ? 0.92F : (1.0F - open * 0.55F)) * introAlpha));
        }

        g.pose().popPose();
    }

    private void drawMiniGears(GuiGraphics g, int cx, int cy, float hov) {
        BufferBuilder buf = CinemaUiBridge.beginQuads(g);
        Matrix4f m = g.pose().last().pose();
        int col = SRETheme.withAlpha(hov > 0.3F ? SRETheme.GILT : SRETheme.GOLD, introAlpha);
        float a1 = gearAngleDeg * Mth.DEG_TO_RAD;
        CinemaUiBridge.putRing(buf, m, cx, cy, 2.2F, 4.4F, col, 12);
        for (int t = 0; t < 6; t++) {
            float a = a1 + t * (Mth.TWO_PI / 6.0F);
            CinemaUiBridge.putStrokeSegment(buf, m,
                    cx + Mth.cos(a) * 3.8F, cy + Mth.sin(a) * 3.8F,
                    cx + Mth.cos(a) * 6.0F, cy + Mth.sin(a) * 6.0F, 1.3F, col);
        }
        CinemaUiBridge.finishBatch(buf, false);
    }

    private void renderTelegraphToy(GuiGraphics g, int mouseX, int mouseY) {
        RectI r = telegraphRect;
        boolean hov = r.contains(mouseX, mouseY);
        float press = physics.telegraphDepress();
        float lamp = physics.telegraphLamp();

        UiSurface.roundRect(g, r.x + 2, r.y + 4, r.right() - 2, r.bottom() - 1, 4,
                SRETheme.withAlpha(0xFF15121C, 0.86F * introAlpha));
        UiSurface.roundBorder(g, r.x + 2, r.y + 4, r.right() - 2, r.bottom() - 1, 4, 1,
                SRETheme.withAlpha(hov || lamp > 0.1F ? SRETheme.GILT : SRETheme.BORDER, 0.72F * introAlpha));

        // 底座
        int kw = Math.min(r.w - 10, 82);
        int kh = Math.min(r.h - 6, 36);
        int kx = r.x + (r.w - kw) / 2;
        int ky = r.bottom() - kh - 1;
        SalonSculptAssets.draw(g, Art.TELEGRAPH_KEY_BASE, kx, ky, kw, kh,
                SRETheme.withAlpha(0xFFFFFFFF, introAlpha));

        // 可按压的黄铜发报压臂与圆钮
        float pivotX = kx + kw * 0.54F;
        float pivotY = ky + kh * 0.44F;
        float tipX = kx + kw * 0.22F;
        float tipY = ky + kh * (0.34F + press * 0.20F);
        BufferBuilder keyArm = CinemaUiBridge.beginQuads(g);
        Matrix4f m = g.pose().last().pose();
        CinemaUiBridge.putStrokeSegment(keyArm, m, tipX, tipY, kx + kw * 0.84F,
                ky + kh * (0.50F - press * 0.10F), 2.4F, SRETheme.withAlpha(SRETheme.GILT, introAlpha));
        CinemaUiBridge.putDiamond(keyArm, m, tipX, tipY - 2.0F, 3.6F,
                SRETheme.withAlpha(press > 0.3F ? 0xFFFFF3C6 : SRETheme.GOLD, introAlpha));
        CinemaUiBridge.finishBatch(keyArm, false);

        // 琥珀发报灯泡光柱
        float lampX = kx + kw * 0.84F;
        float lampY = ky + kh * 0.36F;
        if (lamp > 0.04F) {
            CinemaUiBridge.fillRadialGlow(g, lampX, lampY, 18.0F * lamp, 18.0F * lamp,
                    SRETheme.withAlpha(SRETheme.GILT, 0.85F * lamp * introAlpha), 0x00F3CF83, true);
        }
        drawSignalLamp(g, Math.round(lampX), Math.round(lampY), 2, SRETheme.GILT, 0.25F + lamp * 0.75F);

        // 发光摩斯电报纸带（含 SOS 彩蛋横幅）或默认静置小字
        if (physics.isSosCelebrating()) {
            String sos = clipText("SOS RECEIVED!", r.w - 10);
            int tx = r.x + (r.w - font.width(sos)) / 2;
            drawText(g, sos, tx, r.y + 6, SRETheme.withAlpha(0xFFFFF2B8, introAlpha));
        } else {
            String tape = physics.morseTapeText();
            if (!tape.isEmpty() && physics.morseTapeAlpha() > 0.04F) {
                String shown = clipText(tape, r.w - 14);
                int tx = r.x + (r.w - font.width(shown)) / 2;
                drawText(g, shown, tx, r.y + 6,
                        SRETheme.withAlpha(SRETheme.GILT, physics.morseTapeAlpha() * introAlpha));
            } else {
                String label = clipText("摩斯电键", r.w - 10);
                drawText(g, label, r.x + (r.w - font.width(label)) / 2, r.y + 6,
                        SRETheme.withAlpha(hov ? SRETheme.GILT : SRETheme.MUTED, 0.82F * introAlpha));
            }
        }
    }

    // ══════════════════════════════════════════════════════════════════
    // 6. 全场物理特效层（汽笛蒸汽 / 声波涟漪 / 冰晶与金尘微粒）
    // ══════════════════════════════════════════════════════════════════

    private void renderAmbientEffects(GuiGraphics g) {
        // 蒸汽团（Skija 柔边贴图）
        for (int i = 0; i < SalonPhysicsEngine.MAX_STEAM; i++) {
            float life = physics.steamLife[i];
            if (life <= 0.0F) continue;
            float t = Mth.clamp(physics.steamAge[i] / life, 0.0F, 1.0F);
            float a = Mth.sin(t * Mth.PI) * 0.58F * introAlpha;
            float s = physics.steamSize[i];
            SalonSculptAssets.draw(g, Art.STEAM_PUFF,
                    Math.round(physics.steamX[i] - s * 0.5F),
                    Math.round(physics.steamY[i] - s * 0.5F),
                    Math.max(2, Math.round(s)), Math.max(2, Math.round(s)),
                    SRETheme.withAlpha(0xFFFFFFFF, a));
        }

        // 声波涟漪与微粒（单批次 OpenGL Additive）
        BufferBuilder fx = CinemaUiBridge.beginQuads(g);
        Matrix4f m = g.pose().last().pose();
        for (int i = 0; i < SalonPhysicsEngine.MAX_RIPPLES; i++) {
            float life = physics.rippleLife[i];
            if (life <= 0.0F) continue;
            float t = Mth.clamp(physics.rippleAge[i] / life, 0.0F, 1.0F);
            float radius = Mth.lerp(SRETheme.easeOutCubic(t), 4.0F, physics.rippleMaxR[i]);
            float a = (1.0F - t) * (1.0F - t) * 0.72F * introAlpha;
            CinemaUiBridge.putRing(fx, m, physics.rippleX[i], physics.rippleY[i],
                    Math.max(0.5F, radius - 1.8F), radius,
                    SRETheme.withAlpha(physics.rippleColor[i], a), 28);
        }
        for (int i = 0; i < SalonPhysicsEngine.MAX_MOTES; i++) {
            float life = physics.moteLife[i];
            if (life <= 0.0F) continue;
            float t = Mth.clamp(physics.moteAge[i] / life, 0.0F, 1.0F);
            float a = (1.0F - t) * 0.85F * introAlpha;
            float r = 1.2F + (1.0F - t) * 1.4F;
            CinemaUiBridge.putDiamond(fx, m, physics.moteX[i], physics.moteY[i], r,
                    SRETheme.withAlpha(physics.moteColor[i], a));
        }
        CinemaUiBridge.finishBatch(fx, true);
    }

    // ══════════════════════════════════════════════════════════════════
    // 悬停命中与气动轨道投影
    // ══════════════════════════════════════════════════════════════════

    private void updateHoverState(int mouseX, int mouseY) {
        hoveredArtifact = -1;
        hoveredTag = -1;
        hoveredSpecialId = null;

        if (isOverWhistleTassel(mouseX, mouseY)) {
            physics.brushWhistleCord(mouseX);
        }

        if (closeBtn.contains(mouseX, mouseY)) {
            hoveredSpecialId = "close";
        } else if (scenicToggleBtn.contains(mouseX, mouseY)) {
            hoveredSpecialId = "scenic_toggle";
        } else if (mapRotBtn.contains(mouseX, mouseY)) {
            hoveredSpecialId = "map_rotation";
        } else if (resumeBtn.contains(mouseX, mouseY)) {
            hoveredSpecialId = "resume";
        } else if (disconnectBtn.contains(mouseX, mouseY)) {
            hoveredSpecialId = "disconnect";
        }

        for (int i = 0; i < 6; i++) {
            if (artifactRects[i].contains(mouseX, mouseY)) {
                hoveredArtifact = i;
                break;
            }
        }
        for (int i = 0; i < 9; i++) {
            if (rackRects[i].contains(mouseX, mouseY)) {
                hoveredTag = i;
                if (physics.brushRackTag(i, mouseX) && (lastBrushedTag != i || Math.abs(physics.tagTheta(i)) > 0.06F)) {
                    float pitch = PENTATONIC_PITCHES[i % PENTATONIC_PITCHES.length];
                    playSound(SoundEvents.NOTE_BLOCK_CHIME.value(), pitch, 0.16F);
                }
                lastBrushedTag = i;
                break;
            }
        }
        if (hoveredTag < 0) {
            lastBrushedTag = -1;
        }
    }

    private float computeShuttleTarget() {
        float tx = -1.0F, ty = -1.0F;
        if (hoveredArtifact >= 0) {
            tx = artifactRects[hoveredArtifact].cx();
            ty = artifactRects[hoveredArtifact].cy();
        } else if (hoveredTag >= 0) {
            tx = rackRects[hoveredTag].cx();
            ty = rackRects[hoveredTag].cy();
        } else if ("resume".equals(hoveredSpecialId)) {
            tx = resumeBtn.cx();
            ty = resumeBtn.cy();
        } else if ("map_rotation".equals(hoveredSpecialId)) {
            tx = mapRotBtn.cx();
            ty = mapRotBtn.cy();
        } else if (focusedId != null) {
            for (FocusTarget ft : focusOrder) {
                if (ft.id.equals(focusedId)) {
                    tx = ft.cx;
                    ty = ft.cy;
                    break;
                }
            }
        }
        if (tx < 0.0F) {
            return -1.0F;
        }
        return SalonPhysicsEngine.projectToTrack(
                trackRect.x + 1, trackRect.y + 1, trackRect.right() - 1, trackRect.bottom() - 1, tx, ty);
    }

    private boolean isOverWhistleTassel(double mx, double my) {
        float pullPx = physics.cordPull() * Math.min(26.0F, glassRect.h * 0.36F);
        float len = cordBaseLen + pullPx;
        float tipX = cordAnchorX + Mth.sin(physics.cordAngle()) * len;
        float tipY = cordAnchorY + Mth.cos(physics.cordAngle()) * len;
        return Math.abs(mx - tipX) <= 18.0 && my >= cordAnchorY && my <= tipY + 28.0;
    }

    // ══════════════════════════════════════════════════════════════════
    // 鼠标与键盘交互事件
    // ══════════════════════════════════════════════════════════════════

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        // 右键彩蛋：敲响商城黄铜桌铃 / 翻转头等护照 / 观景窗重新哈气起雾
        if (button == 1) {
            if (artifactRects[2].contains(mouseX, mouseY)) {
                physics.ringDeskBell(artifactRects[2].cx(), artifactRects[2].cy());
                playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.48F, 0.35F);
                return true;
            }
            if (passportRect.contains(mouseX, mouseY)) {
                physics.togglePassport();
                playSound(SoundEvents.BOOK_PAGE_TURN, 1.05F, 0.65F);
                return true;
            }
            if (glassRect.contains(mouseX, mouseY)) {
                physics.resetFrost();
                physics.spawnRipple((float) mouseX, (float) mouseY, 48.0F, 0.55F, 0xFFCDE2F7);
                playSound(SoundEvents.POWDER_SNOW_STEP, 1.20F, 0.35F);
                return true;
            }
            return false;
        }
        if (button != 0) {
            return false;
        }

        // 1. 汽笛拉绳拖拽
        if (isOverWhistleTassel(mouseX, mouseY)) {
            physics.beginCordDrag((float) mouseY);
            return true;
        }
        // 2. 桌角摩斯电键按下
        if (telegraphRect.contains(mouseX, mouseY)) {
            physics.pressTelegraph();
            playSound(SoundEvents.NOTE_BLOCK_HARP.value(), 1.85F, 0.30F);
            physics.spawnRipple(telegraphRect.cx(), telegraphRect.cy(), 26.0F, 0.32F, SRETheme.GILT);
            return true;
        }
        // 3. 重型铁路道岔扳手开始拖拽/点击
        if (leverPanelRect.contains(mouseX, mouseY)) {
            leverDragOriginY = (float) mouseY;
            leverDidToggleOnClick = false;
            float norm = leverNormFromY(mouseY);
            physics.beginLeverDrag(norm);
            return true;
        }
        // 4. 顶檐三钮与 Solari 热门路线直达
        if (closeBtn.contains(mouseX, mouseY)) {
            playClick();
            onClose();
            return true;
        }
        if (scenicToggleBtn.contains(mouseX, mouseY)) {
            physics.toggleScenicWindow();
            playSound(SoundEvents.BOOK_PAGE_TURN, 0.85F, 0.65F);
            return true;
        }
        if (mapRotBtn.contains(mouseX, mouseY)) {
            activate("map_rotation");
            return true;
        }
        // 点击翻牌条第 3 格（热门路线）也可直达地图轮换
        if (flapRect.contains(mouseX, mouseY)) {
            int cellIdx = Mth.clamp((int) ((mouseX - flapRect.x) * 5.0 / Math.max(1, flapRect.w)), 0, 4);
            if (cellIdx == 2) {
                activate("map_rotation");
                return true;
            }
        }
        // 5. 头等乘车护照翻页与内页详细战绩铜印
        if (passportRect.contains(mouseX, mouseY)) {
            if (physics.isPassportOpen() && statsStampRect.contains(mouseX, mouseY)) {
                activate("player_stats");
                return true;
            }
            physics.togglePassport();
            playSound(SoundEvents.BOOK_PAGE_TURN, 1.05F, 0.65F);
            return true;
        }
        // 6. 左下返回与离开
        if (resumeBtn.contains(mouseX, mouseY)) {
            activate("resume");
            return true;
        }
        if (disconnectBtn.contains(mouseX, mouseY)) {
            activate("disconnect");
            return true;
        }
        // 7. 中央六大器物按压
        for (int i = 0; i < 6; i++) {
            if (artifactRects[i].contains(mouseX, mouseY)) {
                pressedArtifact = i;
                return true;
            }
        }
        // 8. 右翼 9 块单摆铜牌
        String[] rackIds = {
                "mail", "events", "announcements", "role_introduce",
                "yuren_tutorial", "client_options", "gameplay_tips",
                "game_management", "role_rotation"
        };
        for (int i = 0; i < 9; i++) {
            if (rackRects[i].contains(mouseX, mouseY)) {
                activate(rackIds[i]);
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (button != 0) {
            return false;
        }
        if (physics.isCordDragging()) {
            if (physics.dragCord((float) mouseY, Math.min(34.0F, glassRect.h * 0.48F))) {
                fireTrainWhistle();
            }
            return true;
        }
        if (physics.isLeverDragging()) {
            physics.updateLeverDrag(leverNormFromY(mouseY));
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button != 0) {
            return false;
        }
        if (physics.isCordDragging()) {
            if (physics.releaseCord(isOverWhistleTassel(mouseX, mouseY))) {
                fireTrainWhistle();
            }
            return true;
        }
        if (physics.isTelegraphDown()) {
            boolean dash = physics.releaseTelegraph();
            playSound(SoundEvents.UI_BUTTON_CLICK.value(), dash ? 0.92F : 1.42F, 0.25F);
            if (physics.consumeSosEasterEgg()) {
                // 隐藏彩蛋：敲出 ...---...（SOS）触发双短汽笛鸣响与满屏金星庆祝！
                playSound(TMMSounds.AMBIENT_TRAIN_HORN, 1.06F, 0.36F);
                pendingSecondWhistleAtMs = System.currentTimeMillis() + 260L;
                physics.burstWhistleSteam(cordAnchorX + 18.0F, glassRect.y + 12.0F);
                physics.spawnRipple(telegraphRect.cx(), telegraphRect.cy(), 84.0F, 0.72F, SRETheme.GILT);
                physics.burstGoldDust(width * 0.50F, glassRect.bottom(), 24, SRETheme.GILT);
            }
            return true;
        }
        if (physics.isLeverDragging()) {
            float dragDist = Math.abs((float) mouseY - leverDragOriginY);
            if (physics.finishLeverDrag(effectiveParticipating(), dragDist) && !leverDidToggleOnClick) {
                leverDidToggleOnClick = true;
                activate("participation");
            }
            return true;
        }
        if (pressedArtifact >= 0) {
            int idx = pressedArtifact;
            pressedArtifact = -1;
            if (artifactRects[idx].contains(mouseX, mouseY)) {
                String[] artIds = {"role_cards", "warehouse", "shop", "lottery", "accessories", "role_rate_up"};
                if (idx == 2) {
                    physics.ringDeskBell(artifactRects[2].cx(), artifactRects[2].cy());
                }
                activate(artIds[idx]);
            }
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    private float leverNormFromY(double mouseY) {
        float topY = leverTrackRect.y + leverTrackRect.h * 0.20F;
        float botY = leverTrackRect.y + leverTrackRect.h * 0.80F;
        return Mth.clamp((botY - (float) mouseY) / Math.max(1.0F, botY - topY), 0.0F, 1.0F);
    }

    private void fireTrainWhistle() {
        float pitch = 0.86F + (physics.whistlePullCount() % 3) * 0.06F;
        playSound(TMMSounds.AMBIENT_TRAIN_HORN, pitch, 0.42F);
        physics.burstWhistleSteam(cordAnchorX + 18.0F, glassRect.y + 12.0F);
        physics.spawnRipple(cordAnchorX, cordAnchorY + cordBaseLen, 44.0F, 0.55F, SRETheme.GILT);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (minecraft.options.keyInventory.matches(keyCode, scanCode)) {
            onClose();
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_TAB || keyCode == GLFW.GLFW_KEY_DOWN || keyCode == GLFW.GLFW_KEY_RIGHT) {
            moveFocus(false);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_UP || keyCode == GLFW.GLFW_KEY_LEFT) {
            moveFocus(true);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER || keyCode == GLFW.GLFW_KEY_SPACE) {
            if (focusedId != null) {
                activate(focusedId);
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void moveFocus(boolean backwards) {
        if (focusOrder.isEmpty()) {
            return;
        }
        int cur = -1;
        for (int i = 0; i < focusOrder.size(); i++) {
            if (focusOrder.get(i).id.equals(focusedId)) {
                cur = i;
                break;
            }
        }
        int next = (cur + (backwards ? -1 : 1) + focusOrder.size()) % focusOrder.size();
        focusedId = focusOrder.get(next).id;
        playSound(SoundEvents.UI_BUTTON_CLICK.value(), 1.35F, 0.14F);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(null);
    }

    @Override
    public void removed() {
        physics.resetPointer();
        super.removed();
    }

    // ══════════════════════════════════════════════════════════════════
    // 全部 20 个入口功能调度（100% 保持原业务行为 + 3 个常用直达）
    // ══════════════════════════════════════════════════════════════════

    private void activate(String id) {
        if (id == null) {
            return;
        }
        switch (id) {
            case "resume", "disconnect" -> {
                playClick();
                onClose();
            }
            case "participation" -> {
                boolean nextState = !effectiveParticipating();
                optimisticParticipating = nextState;
                optimisticUntilMs = System.currentTimeMillis() + 1800L;
                playSound(SoundEvents.LEVER_CLICK, nextState ? 1.12F : 0.72F, 0.70F);
                physics.spawnRipple(leverTrackRect.cx(), leverTrackRect.cy(), 46.0F, 0.50F,
                        nextState ? SRETheme.GREEN : SRETheme.AMBER);
                toggleParticipation();
                refreshSnapshot(true);
            }
            case "role_cards" -> {
                playClick();
                minecraft.setScreen(new RoleCardScreen(this));
            }
            case "warehouse" -> {
                playClick();
                minecraft.setScreen(new CS2WarehouseScreen());
            }
            case "shop" -> {
                playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.48F, 0.35F);
                minecraft.setScreen(new ShopScreen(this));
            }
            case "lottery" -> {
                playClick();
                openLottery();
            }
            case "accessories" -> {
                playClick();
                minecraft.setScreen(new SkinPreviewScreen(this));
            }
            case "role_rate_up" -> {
                playClick();
                minecraft.setScreen(snapshot.operator() ? new RoleRateUpEditScreen(this) : new RoleRateUpViewScreen(this));
            }
            case "mail" -> {
                playClick();
                minecraft.setScreen(new MailboxScreen());
            }
            case "events" -> {
                playClick();
                minecraft.setScreen(new EventScreen());
            }
            case "announcements" -> {
                playClick();
                minecraft.setScreen(new AnnouncementScreen(this));
            }
            case "role_introduce" -> {
                playClick();
                minecraft.setScreen(new RoleIntroduceScreen(this));
            }
            case "yuren_tutorial" -> {
                playClick();
                openYurenYaTutorial();
            }
            case "client_options" -> {
                playClick();
                minecraft.setScreen(SREClientConfig.HANDLER.generateGui().generateScreen(this));
            }
            case "gameplay_tips" -> {
                toggleGameplayTips();
                playSound(SoundEvents.LEVER_CLICK, tipsSwitchOn ? 1.25F : 0.85F, 0.55F);
            }
            case "game_management" -> {
                if (snapshot.operator()) {
                    playClick();
                    minecraft.setScreen(new GameManagementScreen(this));
                } else {
                    physics.shakeLockedTag(7);
                    playSound(SoundEvents.IRON_TRAPDOOR_CLOSE, 0.85F, 0.45F);
                    tellPermission();
                }
            }
            case "role_rotation" -> {
                if (snapshot.operator()) {
                    playClick();
                    minecraft.setScreen(new RoleRosterEditScreen());
                } else {
                    physics.shakeLockedTag(8);
                    playSound(SoundEvents.IRON_TRAPDOOR_CLOSE, 0.85F, 0.45F);
                    tellPermission();
                }
            }
            case "map_rotation" -> {
                playClick();
                minecraft.setScreen(new MapRotationScreen());
            }
            case "player_stats" -> {
                if (snapshot.playerUuid() != null) {
                    playClick();
                    minecraft.setScreen(new PlayerStatsScreen(snapshot.playerUuid()));
                }
            }
            default -> {
            }
        }
    }

    private void toggleParticipation() {
        if (minecraft.player != null) {
            minecraft.player.connection.sendCommand("tmm:participate");
        }
    }

    private void toggleGameplayTips() {
        SREClientConfig config = SREClientConfig.instance();
        if (config == null) {
            return;
        }
        config.gameplayTipsEnabled = !config.gameplayTipsEnabled;
        SREClientConfig.HANDLER.save();
        tipsSwitchOn = config.gameplayTipsEnabled;
        refreshSnapshot(false);
    }

    private void openLottery() {
        if (LotteryManager.getInstance().getLotteryPools().isEmpty()) {
            ClientPlayNetworking.send(new LootPoolsInfoCheckC2SPacket());
        }
        minecraft.setScreen(new LootInfoScreen(0, 0, 0, this));
    }

    /** 打开「鱼仁吖」教程对话界面：直接读取 jar 内置对话，无需 NPC 实体。 */
    private void openYurenYaTutorial() {
        String raw = DialogDataManager.readBuiltinRaw(YurenYaDialogNpcItem.DIALOG_ID);
        if (raw == null) {
            return;
        }
        String name = "鱼仁吖";
        String skin = "";
        try {
            com.google.gson.JsonElement element = com.google.gson.JsonParser.parseString(raw);
            if (element.isJsonObject()) {
                com.google.gson.JsonObject obj = element.getAsJsonObject();
                if (obj.has("name")) {
                    name = obj.get("name").getAsString();
                }
                if (obj.has("skin")) {
                    skin = obj.get("skin").getAsString();
                }
            }
        } catch (Exception ignored) {
        }
        minecraft.setScreen(new DialogNpcScreen(
                new OpenDialogNpcScreenS2CPacket(-1, name, skin, raw)));
    }

    private void tellPermission() {
        if (minecraft.player != null) {
            minecraft.player.displayClientMessage(Component.literal("需要管理权限才能打开该功能"), true);
        }
    }

    private void requestShowcaseMap() {
        if (MapIntroClientCache.isEmpty() && !MapIntroClientCache.isRefreshPending()
                && minecraft.getConnection() != null) {
            MapIntroClientCache.beginRefresh(false);
            ClientPlayNetworking.send(new MapIntroRequestPayload(false));
        }
    }

    private void playClick() {
        playSound(SoundEvents.UI_BUTTON_CLICK.value(), 1.0F, 0.55F);
    }

    private void playSound(SoundEvent event, float pitch, float volume) {
        if (minecraft != null && event != null) {
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(event, pitch, volume));
        }
    }

    /** 防 Minecraft 1.21.1 原版 Font 在 alpha < 4 时强制当成不透明 255 导致首帧闪白。 */
    private void drawText(GuiGraphics g, String text, int x, int y, int argb) {
        if (text == null || text.isEmpty() || (argb >>> 24) < 6) {
            return;
        }
        g.drawString(font, text, x, y, argb, false);
    }

    private String clipText(String text, int maxWidth) {
        if (text == null || text.isEmpty() || maxWidth <= 4) {
            return "";
        }
        if (font.width(text) <= maxWidth) {
            return text;
        }
        int dotsW = font.width("..");
        if (maxWidth <= dotsW + 4) {
            return font.plainSubstrByWidth(text, maxWidth);
        }
        return font.plainSubstrByWidth(text, maxWidth - dotsW) + "..";
    }
}
