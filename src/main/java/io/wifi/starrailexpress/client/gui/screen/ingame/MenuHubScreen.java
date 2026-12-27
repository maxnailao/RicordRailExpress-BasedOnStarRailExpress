package io.wifi.starrailexpress.client.gui.screen.ingame;

import com.mojang.blaze3d.vertex.BufferBuilder;
import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.client.gui.lobby.HorologiumProjection;
import io.wifi.starrailexpress.client.gui.lobby.HorologiumProjection.Plane;
import io.wifi.starrailexpress.client.gui.lobby.HorologiumTimeline;
import io.wifi.starrailexpress.client.gui.lobby.HorologiumTransition;
import io.wifi.starrailexpress.client.gui.lobby.LobbyLiveSyncBus;
import io.wifi.starrailexpress.client.gui.lobby.LobbyMenuRegistry;
import io.wifi.starrailexpress.client.gui.lobby.LobbyMenuRegistry.EntryWidgetKind;
import io.wifi.starrailexpress.client.gui.lobby.LobbyMenuRegistry.MenuEntrySpec;
import io.wifi.starrailexpress.client.gui.lobby.SalonLiveDataSnapshot;
import io.wifi.starrailexpress.client.gui.lobby.SalonSculptAssets;
import io.wifi.starrailexpress.client.gui.lobby.SalonSculptAssets.Art;
import io.wifi.starrailexpress.client.gui.lobby.TourbillonWatchEngine;
import io.wifi.starrailexpress.client.gui.screen.PlayerStatsScreen;
import io.wifi.starrailexpress.client.gui.screen.maprotation.MapRotationScreen;
import io.wifi.starrailexpress.client.gui.screen.mapui.MapIntroClientCache;
import io.wifi.starrailexpress.client.gui.screen.rateup.RoleRateUpEditScreen;
import io.wifi.starrailexpress.client.gui.screen.rateup.RoleRateUpViewScreen;
import io.wifi.starrailexpress.client.gui.screen.roster.RoleRosterEditScreen;
import io.wifi.starrailexpress.client.ui.CinemaSculptAssets;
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
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.client.screen.CS2WarehouseScreen;
import org.agmas.noellesroles.client.screen.GameManagementScreen;
import org.agmas.noellesroles.client.screen.LootInfoScreen;
import org.agmas.noellesroles.client.screen.RoleIntroduceScreen;
import org.agmas.noellesroles.client.screen.SkinPreviewScreen;
import org.agmas.noellesroles.packet.Loot.LootPoolsInfoCheckC2SPacket;
import org.agmas.noellesroles.utils.lottery.LotteryManager;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.Locale;

/**
 * <b>午夜天文深井巨轮（Grand Horologium 2.5D）大厅主菜单</b>。
 *
 * <p>
 * 集大成式纯 2D 多景深斜置瑞士大复杂机械仪：
 * <ul>
 *     <li><b>居中 90% 屏高深邃凹陷表井（6 层 2.5D 透视景深 + 64 段圆柱黄铜内影壁）</b>：
 *     井底为午夜大明火珐琅星穹与日内瓦太阳纹（零静态地图背景），上方层层悬置 5 枚超大尺寸真齿比深井巨轮、
 *     12 点月相读秒窗 / 8 点动力储存扇形表 / 4 点悬停联动活体子盘、雕塑十字弧桥与 4Hz 双轴悬浮陀飞轮、
 *     精雕表圈、可手拨宝玑指针与烤蓝钢双追针；</li>
 *     <li><b>零顶部页签、一屏通览、无限拓展</b>：左弧 4 枚高频主铭翼（0 翻页直达），右弧 2 列无限滚动弧形铭砖矩阵
 *     （滚轮顺弧滑动同步反向咬合驱动深井齿轮旋转，在 {@link LobbyMenuRegistry} 追加条目零布局改动）；</li>
 *     <li><b>四幕电影级时间轴演出</b>：开屏 40° 倾角翻正展翼 → 2.5D 多景深视差与 Chronostasis 子弹时间环视 →
 *     点击 340ms 深井巨轮聚能迎面穿屏推镜进子页 → 320ms 倾仰收翼退场；</li>
 *     <li><b>100% 纯鼠标把玩</b>：彻底移除键盘选单与按键点击，键盘仅留 {@code E}/{@code ESC} 优雅收翼关屏。</li>
 * </ul>
 * 与对局背包 {@link LimitedInventoryScreen} 严格分离。
 * </p>
 */
public final class MenuHubScreen extends Screen {

    private static final long SNAPSHOT_INTERVAL_MS = 500L;

    // 1920×1080 逻辑设计坐标（零重叠精确解算）
    private static final float CX = HorologiumProjection.CENTER_X;
    private static final float CY = HorologiumProjection.CENTER_Y;
    private static final float OUTER_R = HorologiumProjection.OUTER_RADIUS;
    private static final float INNER_R = HorologiumProjection.INNER_RADIUS;
    private static final float WING_HUG_R = OUTER_R + 42.0F;

    // 左弧 4 枚主铭翼
    private static final float PRIMARY_W = 344.0F;
    private static final float PRIMARY_H = 134.0F;
    private static final float[] PRIMARY_CENTER_Y = {248.0F, 404.0F, 560.0F, 716.0F};

    // 右弧 2 列无限滚动铭砖矩阵
    private static final float TILE_W = 204.0F;
    private static final float TILE_H = 124.0F;
    private static final float TILE_COL_GAP = 18.0F;
    private static final float TILE_ROW_STEP = 142.0F;
    private static final float RIGHT_VIEW_TOP = 208.0F;
    private static final float RIGHT_VIEW_BOTTOM = 944.0F;

    // 左下离开键 & 乘客铭牌
    private static final float LEAVE_X = 88.0F, LEAVE_Y = 886.0F, LEAVE_SIZE = 100.0F;
    private static final float PROFILE_X = 204.0F, PROFILE_Y = 876.0F, PROFILE_W = 368.0F, PROFILE_H = 114.0F;

    // 表壳肩部与内沿功能组件（12 点表冠 / 10:30 烤蓝钢止秒 / 1:30 报时推栓 / 6 点月牙返回弧）
    private static final float CROWN_W = 148.0F, CROWN_H = 112.0F, CROWN_X = CX, CROWN_Y = CY - OUTER_R - 26.0F;
    private static final float LEVER_ANG_DEG = -134.0F;
    private static final float PUSHER_ANG_DEG = -46.0F;
    private static final float RESUME_W = 348.0F, RESUME_H = 92.0F, RESUME_X = CX, RESUME_Y = CY + INNER_R - 54.0F;

    // 深井三座复杂子表盘
    private static final float MOON_CX = CX, MOON_CY = CY - 196.0F, MOON_W = 248.0F, MOON_H = 138.0F;
    private static final float POWER_CX = CX - 186.0F, POWER_CY = CY + 82.0F, POWER_D = 198.0F;
    private static final float EMBLEM_CX = CX + 186.0F, EMBLEM_CY = CY + 82.0F, EMBLEM_D = 198.0F;

    private static final Art[] DEEP_GEAR_ARTS = {
            Art.GEAR_MAIN_36, Art.GEAR_SECOND_24, Art.GEAR_THIRD_18, Art.GEAR_FOURTH_16, Art.GEAR_ESCAPE_15
    };

    private final TourbillonWatchEngine watch = new TourbillonWatchEngine();
    private final FrameClock clock = new FrameClock();

    // 复用投影与透视平面对象，彻底杜绝热路径每帧堆分配
    private final HorologiumProjection proj = new HorologiumProjection();
    private final Plane centerPlane = new Plane();
    private final Plane floorPlane = new Plane();
    private final Plane gearPlane = new Plane();
    private final Plane subdialPlane = new Plane();
    private final Plane bridgePlane = new Plane();
    private final Plane bezelPlane = new Plane();
    private final Plane clipPlane = new Plane();
    private final Plane workPlane = new Plane();
    private final Plane leavePlane = new Plane();
    private final float[] gearDegsBuf = new float[5];

    private HorologiumTimeline timeline;
    private SalonLiveDataSnapshot snapshot;
    private long lastSnapshotMs;
    private float timeSec;
    private boolean firstOpenDone;
    private boolean autoReminderDone;

    // 待执行的子页跳转（340ms 穿屏推镜结束后触发）
    @Nullable
    private Runnable pendingExitAction;
    private boolean closeActionExecuted;

    // 纯鼠标悬停态
    private int hoveredPrimary = -1;
    private int hoveredSecondary = -1;
    private int hoveredHand = 0; // 0=无, 1=分针, 2=时针
    private boolean hoveredCrown;
    private boolean hoveredHackingLever;
    private boolean hoveredRepeaterPusher;
    private boolean hoveredTourbillon;
    private boolean hoveredMoonWindow;
    private boolean hoveredPowerDial;
    private boolean hoveredEmblemDial;
    private boolean hoveredResumeArc;
    private boolean hoveredProfile;
    private boolean hoveredLeave;
    private float profileHover;
    private float leaveHover;
    private float tipsKnob = 1.0F;

    // 右键「制表师黄铜寸镜」
    private boolean loupeHolding;
    private float loupeAlpha;
    private float lastMouseX;
    private float lastMouseY;

    @Nullable
    private Boolean optimisticParticipating;
    private long optimisticUntilMs;

    // 从子页归位后的双向同步回响提示与双追针短暂回锁
    private String echoBannerText = "";
    private int echoBannerColor = SRETheme.GILT;
    private long echoBannerUntilMs;
    private String returnAimEntryId = "";
    private long returnAimUntilMs;

    private final TourbillonWatchEngine.HorologySoundSink soundSink = new TourbillonWatchEngine.HorologySoundSink() {
        @Override
        public void onEscapementTick(float pitchScale) {
            playSound(SoundEvents.UI_BUTTON_CLICK.value(), Mth.clamp(pitchScale, 0.8F, 2.0F), 0.08F);
        }

        @Override
        public void onChronostasisToggle(boolean frozen) {
            playSound(frozen ? SoundEvents.BEACON_DEACTIVATE : SoundEvents.BEACON_ACTIVATE,
                    frozen ? 0.72F : 1.18F, 0.45F);
            playSound(SoundEvents.LEVER_CLICK, frozen ? 0.85F : 1.32F, 0.36F);
        }

        @Override
        public void onWindingClick(float reserveRatio) {
            playSound(SoundEvents.UI_BUTTON_CLICK.value(), 1.42F + reserveRatio * 0.48F, 0.24F);
        }

        @Override
        public void onFullWindChime() {
            playSound(SoundEvents.NOTE_BLOCK_CHIME.value(), 1.498F, 0.46F);
            playSound(SoundEvents.CHAIN_PLACE, 1.65F, 0.28F);
        }

        @Override
        public void onRepeaterStrike(boolean highHammer, float pitch) {
            SoundEvent bell = highHammer ? SoundEvents.NOTE_BLOCK_CHIME.value() : SoundEvents.NOTE_BLOCK_BELL.value();
            playSound(bell, Mth.clamp(pitch, 0.5F, 2.0F), highHammer ? 0.40F : 0.46F);
        }

        @Override
        public void onHandRatchet(boolean forward) {
            playSound(SoundEvents.NOTE_BLOCK_IRON_XYLOPHONE.value(), forward ? 1.72F : 1.44F, 0.14F);
        }

        @Override
        public void onScrollRatchet() {
            playSound(SoundEvents.UI_BUTTON_CLICK.value(), 1.62F, 0.14F);
        }

        @Override
        public void onHoverDetent() {
            playSound(SoundEvents.NOTE_BLOCK_IRON_XYLOPHONE.value(), 1.68F, 0.11F);
        }

        @Override
        public void onLidSnap(boolean opening) {
            playSound(opening ? SoundEvents.IRON_TRAPDOOR_OPEN : SoundEvents.IRON_TRAPDOOR_CLOSE,
                    opening ? 1.48F : 1.24F, 0.28F);
        }
    };

    public MenuHubScreen() {
        super(Component.literal("Ricord Rail Express"));
    }

    @Override
    protected void init() {
        super.init();
        requestShowcaseMap();
        refreshSnapshot();
        tipsKnob = snapshot.gameplayTipsEnabled() ? 1.0F : 0.0F;
        boolean reduced = !CinemaUiBridge.motionEnabled();
        long nowMs = System.currentTimeMillis();
        LobbyLiveSyncBus.ReturnEcho echo = firstOpenDone ? LobbyLiveSyncBus.consumeReturnEcho(snapshot) : null;
        if (echo != null) {
            closeActionExecuted = false;
            pendingExitAction = null;
            timeline = HorologiumTimeline.forReturnFromDetail(nowMs, reduced);
            watch.triggerReturnEcho(echo.stateChanged(), width * 0.5F, height * 0.515F,
                    echo.accentColor(), !reduced, soundSink);
            returnAimEntryId = echo.entryId();
            returnAimUntilMs = nowMs + 950L;
            if (echo.stateChanged() && !echo.message().isEmpty()) {
                echoBannerText = echo.message();
                echoBannerColor = echo.accentColor();
                echoBannerUntilMs = nowMs + 2800L;
            }
        } else if (!firstOpenDone || (timeline != null && timeline.isExiting())) {
            firstOpenDone = true;
            closeActionExecuted = false;
            pendingExitAction = null;
            timeline = new HorologiumTimeline(nowMs, reduced);
            watch.onOpen(!reduced, soundSink);
        } else {
            watch.resetInteraction();
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** 严禁原版糊屏，由自绘深月夜暗角与深井珐琅底盘统一构图。 */
    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
    }

    private boolean effectiveParticipating() {
        if (optimisticParticipating != null) {
            if (System.currentTimeMillis() < optimisticUntilMs) {
                return optimisticParticipating;
            }
            optimisticParticipating = null;
        }
        return snapshot == null || snapshot.participating();
    }

    private void refreshSnapshot() {
        SalonLiveDataSnapshot next = SalonLiveDataSnapshot.capture(minecraft);
        if (optimisticParticipating != null
                && (next.participating() == optimisticParticipating || System.currentTimeMillis() >= optimisticUntilMs)) {
            optimisticParticipating = null;
        }
        snapshot = next;
        lastSnapshotMs = System.currentTimeMillis();

        if (!autoReminderDone && timeSec > 0.55F) {
            boolean urgent = (snapshot.mapVotingActive() && snapshot.mapVotingSeconds() <= 10)
                    || (snapshot.autoStartActive() && snapshot.autoStartSeconds() > 0 && snapshot.autoStartSeconds() <= 10);
            if (snapshot.unreadMailCount() > 0 || urgent) {
                autoReminderDone = true;
                watch.triggerSoftReminderChime();
            }
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (System.currentTimeMillis() - lastSnapshotMs >= SNAPSHOT_INTERVAL_MS) {
            refreshSnapshot();
        }
    }

    private float maxRightScroll(int secondaryCount) {
        int rows = (secondaryCount + 1) / 2;
        float contentH = rows * TILE_ROW_STEP + 24.0F;
        float viewH = RIGHT_VIEW_BOTTOM - RIGHT_VIEW_TOP;
        return Math.max(0.0F, contentH - viewH);
    }

    private float primaryCenterX(int index) {
        float cy = PRIMARY_CENTER_Y[index];
        float dy = cy - CY;
        float arcX = Mth.sqrt(Math.max(0.0F, WING_HUG_R * WING_HUG_R - dy * dy));
        return CX - arcX - PRIMARY_W * 0.5F;
    }

    private float secondaryRowLeftX(float rowCenterY) {
        float dy = Mth.clamp(rowCenterY - CY, -346.0F, 346.0F);
        float arcX = Mth.sqrt(Math.max(0.0F, WING_HUG_R * WING_HUG_R - dy * dy));
        return CX + arcX;
    }

    private float secondaryTileCenterY(int index) {
        int row = index / 2;
        return RIGHT_VIEW_TOP + 76.0F + row * TILE_ROW_STEP - watch.rightScroll();
    }

    // ══════════════════════════════════════════════════════════════════
    // 主渲染管线（6 层 2.5D 深井透视 + 96 段圆柱内影壁 + 四幕演出）
    // ══════════════════════════════════════════════════════════════════

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        long nowMs = System.currentTimeMillis();
        float dt = clock.tick();
        timeSec += dt;
        lastMouseX = mouseX;
        lastMouseY = mouseY;

        if (timeline == null) {
            timeline = new HorologiumTimeline(nowMs, !CinemaUiBridge.motionEnabled());
        }
        if (timeline.isExiting() && timeline.isFinished(nowMs) && !closeActionExecuted) {
            closeActionExecuted = true;
            Runnable action = pendingExitAction;
            pendingExitAction = null;
            if (action != null) {
                action.run();
            } else {
                minecraft.setScreen(null);
            }
            return;
        }

        boolean motion = CinemaUiBridge.motionEnabled();
        SREClientConfig cfg = SREClientConfig.instance();
        boolean ultraPerf = cfg != null && cfg.isUltraPerfMode();
        HorologiumTimeline.Frame frame = timeline.sample(nowMs);
        List<MenuEntrySpec> primaries = LobbyMenuRegistry.primaryEntries();
        List<MenuEntrySpec> secondaries = LobbyMenuRegistry.secondaryEntries();
        float maxScroll = maxRightScroll(secondaries.size());

        // 复用更新当帧 2.5D 透视投影（零每帧对象分配）
        proj.configure(width, height, watch.yawDeg(), watch.pitchDeg(), !motion);

        // 纯鼠标 2.5D 精准命中测试（退场期间冻结交互）
        if (!timeline.isExiting()) {
            updateHoverState(mouseX, mouseY, frame, primaries, secondaries);
        } else {
            clearHoverState();
        }

        // 计算烤蓝钢双追针实时瞄准角 & 当前悬停条目元数据
        MenuEntrySpec activeHoverSpec = null;
        boolean hasAim = false;
        float aimClockDeg = 0.0F;
        if (hoveredPrimary >= 0 && hoveredPrimary < primaries.size()) {
            activeHoverSpec = primaries.get(hoveredPrimary);
            float tx = primaryCenterX(hoveredPrimary) + PRIMARY_W * 0.5F;
            float ty = PRIMARY_CENTER_Y[hoveredPrimary];
            aimClockDeg = (float) Math.toDegrees(Math.atan2(ty - CY, tx - CX)) + 90.0F;
            hasAim = true;
        } else if (hoveredSecondary >= 0 && hoveredSecondary < secondaries.size()) {
            activeHoverSpec = secondaries.get(hoveredSecondary);
            float ty = secondaryTileCenterY(hoveredSecondary);
            float tx = secondaryRowLeftX(ty) + (hoveredSecondary % 2) * (TILE_W + TILE_COL_GAP);
            aimClockDeg = (float) Math.toDegrees(Math.atan2(ty - CY, tx - CX)) + 90.0F;
            hasAim = true;
        } else if (nowMs < returnAimUntilMs && !returnAimEntryId.isEmpty()) {
            // 归位后 950ms 内双追针短暂回锁至刚才返回的模块，形成机械记忆回响
            for (int i = 0; i < primaries.size() && i < PRIMARY_CENTER_Y.length; i++) {
                if (primaries.get(i).id().equals(returnAimEntryId)) {
                    float tx = primaryCenterX(i) + PRIMARY_W * 0.5F;
                    float ty = PRIMARY_CENTER_Y[i];
                    aimClockDeg = (float) Math.toDegrees(Math.atan2(ty - CY, tx - CX)) + 90.0F;
                    hasAim = true;
                    break;
                }
            }
            if (!hasAim) {
                for (int i = 0; i < secondaries.size(); i++) {
                    if (secondaries.get(i).id().equals(returnAimEntryId)) {
                        float ty = secondaryTileCenterY(i);
                        float tx = secondaryRowLeftX(ty) + (i % 2) * (TILE_W + TILE_COL_GAP);
                        aimClockDeg = (float) Math.toDegrees(Math.atan2(ty - CY, tx - CX)) + 90.0F;
                        hasAim = true;
                        break;
                    }
                }
            }
        }

        float normX = width > 0 ? ((mouseX / (float) width) - 0.5F) * 2.0F : 0.0F;
        float normY = height > 0 ? ((mouseY / (float) height) - 0.5F) * 2.0F : 0.0F;
        float readyRatio = snapshot.minPlayerCount() <= 0
                ? 1.0F
                : Mth.clamp(snapshot.readyCount() / (float) Math.max(1, snapshot.minPlayerCount()), 0.0F, 1.0F);
        centerPlane.setDisc(HorologiumProjection.DEPTH_BEZEL_HANDS, frame.discScale(), frame.discTiltDeg());
        float centerScreenX = proj.projectX(CX, CY, centerPlane);
        float centerScreenY = proj.projectY(CX, CY, centerPlane);
        float wheelScreenR = OUTER_R * proj.scale() * frame.discScale();

        watch.update(dt, effectiveParticipating(), readyRatio, normX, normY, maxScroll,
                primaries.size(), hoveredPrimary, secondaries.size(), hoveredSecondary,
                activeHoverSpec != null ? activeHoverSpec.id() : "",
                hasAim, aimClockDeg, centerScreenX, centerScreenY, wheelScreenR,
                timeline.isEnteringDetail(), motion, soundSink);

        tipsKnob = motion ? SRETheme.approach(tipsKnob, snapshot.gameplayTipsEnabled() ? 1.0F : 0.0F, dt, 18.0F)
                : (snapshot.gameplayTipsEnabled() ? 1.0F : 0.0F);
        profileHover = motion ? SRETheme.approach(profileHover, hoveredProfile ? 1.0F : 0.0F, dt, 16.0F)
                : (hoveredProfile ? 1.0F : 0.0F);
        leaveHover = motion ? SRETheme.approach(leaveHover, hoveredLeave ? 1.0F : 0.0F, dt, 16.0F)
                : (hoveredLeave ? 1.0F : 0.0F);
        loupeAlpha = motion ? SRETheme.approach(loupeAlpha, loupeHolding && !timeline.isExiting() ? 1.0F : 0.0F, dt, 18.0F)
                : (loupeHolding && !timeline.isExiting() ? 1.0F : 0.0F);

        // 1. 深月夜暗角氛围底幕（零静态地图图）
        renderAtmosphere(g, frame, ultraPerf);

        // 2. 居中 6 层深邃凹陷表井巨轮 + 64 段圆柱内/外壁 + 4 点悬停活体子盘（批量 GL 通道）
        renderGrandHorologium(g, frame, activeHoverSpec, ultraPerf);

        // 3. 最前沿 2.5D 透视左弧 4 枚主铭翼 & 左下战绩/离开
        renderLeftPrimaryWings(g, frame, primaries, ultraPerf);

        // 4. 最前沿 2.5D 透视右弧 2 列无限滚动铭砖矩阵 & 游标滚动轨
        renderRightCurvedMatrix(g, frame, secondaries, maxScroll, ultraPerf);

        // 5. 顶沿极简黄铜铭丝与子页同步回响横幅
        renderTopWhisper(g, frame);
        renderReturnEchoBanner(g, nowMs, frame.chromeAlpha());

        // 6. 满弦波 / 时停冰蓝涟漪 / 进子页星环穿屏转场 / 火星微粒
        renderTemporalFx(g, frame, centerScreenX, centerScreenY, wheelScreenR, ultraPerf);

        // 7. 按住右键「制表师黄铜寸镜」
        if (loupeAlpha > 0.02F) {
            renderWatchmakerLoupe(g, activeHoverSpec);
        }
    }

    // ══════════════════════════════════════════════════════════════════
    // 1. 深月夜暗角底幕（零静态地图背景，克制托起 2.5D 深井巨轮）
    // ══════════════════════════════════════════════════════════════════

    private void renderAtmosphere(GuiGraphics g, HorologiumTimeline.Frame frame, boolean ultraPerf) {
        float a = frame.backdropAlpha();
        if (a <= 0.01F) return;

        BufferBuilder bg = CinemaUiBridge.beginQuads(g);
        Matrix4f m = g.pose().last().pose();
        int top = SRETheme.withAlpha(0xFF070912, 0.72F * a);
        int bot = SRETheme.withAlpha(0xFF05060C, 0.86F * a);
        CinemaUiBridge.putVGradient(bg, m, 0, 0, width, height, top, bot);
        CinemaUiBridge.finishBatch(bg, false);

        if (!ultraPerf) {
            int auraCol = watch.isTimeFrozen() ? 0xFF3E78C4 : (effectiveParticipating() ? 0xFF2E5448 : 0xFF6B4822);
            CinemaUiBridge.fillRadialGlow(g, width * 0.5F, height * 0.52F, width * 0.44F, height * 0.46F,
                    SRETheme.withAlpha(auraCol, (0.24F + watch.overclockBlend() * 0.14F) * a),
                    SRETheme.withAlpha(auraCol, 0.0F), true);
        }
        CinemaUiBridge.drawCinemaVignette(g, width, height, 0.75F * a);

        if (watch.freezeBlend() > 0.01F) {
            g.fill(0, 0, width, height, SRETheme.withAlpha(0xFF1A3A66, 0.16F * watch.freezeBlend() * a));
        }
    }

    // ══════════════════════════════════════════════════════════════════
    // 2. 居中 6 层深井巨轮 + 64 段圆柱内/外壁 + 3 座复杂子盘（单通道批处理）
    // ══════════════════════════════════════════════════════════════════

    private void renderGrandHorologium(GuiGraphics g, HorologiumTimeline.Frame frame,
                                       @Nullable MenuEntrySpec activeHoverSpec, boolean ultraPerf) {
        float discA = frame.discAlpha();
        if (discA <= 0.01F) return;

        float dScale = frame.discScale();
        float dTilt = frame.discTiltDeg();
        float wellA = frame.wellAlpha();
        boolean participating = effectiveParticipating();

        float trem = watch.watchTremor() * 4.5F;
        float tx = trem > 0.05F ? Mth.sin(timeSec * 84.0F) * trem : 0.0F;
        float ty = trem > 0.05F ? Mth.cos(timeSec * 96.0F) * trem * 0.7F : 0.0F;
        float wCx = CX + tx;
        float wCy = CY + ty;

        int wellTint = SRETheme.withAlpha(0xFFFFFFFF, wellA);
        int discTint = SRETheme.withAlpha(0xFFFFFFFF, discA);
        int gearTint = watch.freezeBlend() > 0.05F
                ? SRETheme.withAlpha(SRETheme.blendColors(0xFFFFFFFF, 0xFFB8DCFF, watch.freezeBlend() * 0.62F), wellA)
                : wellTint;
        int stateColor = watch.isTimeFrozen() ? 0xFF8CC8FF : (participating ? SRETheme.GREEN : SRETheme.AMBER);

        floorPlane.setDisc(HorologiumProjection.DEPTH_WELL_FLOOR, dScale, dTilt);
        gearPlane.setDisc(HorologiumProjection.DEPTH_DEEP_GEARS, dScale, dTilt);
        subdialPlane.setDisc(HorologiumProjection.DEPTH_SUBDIALS, dScale, dTilt);
        bridgePlane.setDisc(HorologiumProjection.DEPTH_BRIDGE_TOURB, dScale, dTilt);
        bezelPlane.setDisc(HorologiumProjection.DEPTH_BEZEL_HANDS, dScale, dTilt);

        int discSubs = ultraPerf ? 1 : 2;
        int bridgeSubs = ultraPerf ? 1 : 2;
        int gearSubs = ultraPerf ? 1 : 2;
        int detailSubs = ultraPerf ? 1 : 2;

        float px = wCx - 186.0F;
        float py = wCy + 82.0F;
        float ex = wCx + 186.0F;
        float ey = wCy + 82.0F;
        float powerVal = watch.powerReserveNeedle();
        int powerArcCol = watch.overclockBlend() > 0.25F ? 0xFF9CD4FF
                : (powerVal >= 0.84F && participating ? SRETheme.GREEN : SRETheme.GILT);

        // ── 通道 1：外侧后壁 → 珐琅井底 → 内影后壁 → 5 枚深井巨轮 → 8 点/4 点子盘底框与刻度弧 ──
        proj.beginPass(g);
        try {
            if (!ultraPerf) {
                proj.drawCylinderWall(g, SalonSculptAssets.textureId(Art.WALL_OUTER_CASE),
                        OUTER_R, HorologiumProjection.DEPTH_BEZEL_HANDS, HorologiumProjection.DEPTH_CASE_BASE,
                        dScale, dTilt, 180.0F, false, wellTint);
            }

            float floorSize = INNER_R * 2.08F;
            proj.drawRotated(g, SalonSculptAssets.textureId(Art.WELL_FLOOR_ENAMEL),
                    wCx, wCy, floorSize, floorSize,
                    watch.gearMainDeg() * 0.04F, floorPlane, wellTint, discSubs, false);

            proj.drawCylinderWall(g, SalonSculptAssets.textureId(Art.WALL_INNER_REHAUT),
                    INNER_R, HorologiumProjection.DEPTH_BEZEL_HANDS, HorologiumProjection.DEPTH_WELL_FLOOR,
                    dScale, dTilt, 180.0F, true, wellTint);

            gearDegsBuf[0] = watch.gearMainDeg();
            gearDegsBuf[1] = watch.gearSecondDeg();
            gearDegsBuf[2] = watch.gearThirdDeg();
            gearDegsBuf[3] = watch.gearFourthDeg();
            gearDegsBuf[4] = watch.gearEscapeDeg();
            for (int i = 0; i < DEEP_GEAR_ARTS.length; i++) {
                float gx = wCx + TourbillonWatchEngine.DEEP_GEAR_LAYOUT[i][0] * INNER_R;
                float gy = wCy + TourbillonWatchEngine.DEEP_GEAR_LAYOUT[i][1] * INNER_R;
                float gd = TourbillonWatchEngine.DEEP_GEAR_LAYOUT[i][2] * INNER_R;
                proj.rotatePart(g, DEEP_GEAR_ARTS[i],
                        gx, gy, gd, gd, gearDegsBuf[i], gearPlane, gearTint, gearSubs, false);
            }

            // 8 点动储子盘底框 + 弧带 + 指针
            proj.drawPart(g, Art.SUBDIAL_FRAME,
                    px - POWER_D * 0.5F, py - POWER_D * 0.5F, POWER_D, POWER_D,
                    subdialPlane, wellTint, detailSubs, false);
            proj.drawProjectedArc(g, px, py, 56.0F, 72.0F, 138.0F, 264.0F, subdialPlane,
                    SRETheme.withAlpha(0x8814101D, wellA), 20, false);
            if (powerVal > 0.02F) {
                proj.drawProjectedArc(g, px, py, 58.0F, 70.0F, 138.0F, 264.0F * powerVal, subdialPlane,
                        SRETheme.withAlpha(powerArcCol, 0.88F * wellA), 20, true);
            }
            float needleRad = (138.0F + 264.0F * powerVal) * Mth.DEG_TO_RAD;
            proj.drawProjectedSegment(g, px, py,
                    px + Mth.cos(needleRad) * 68.0F, py + Mth.sin(needleRad) * 68.0F,
                    4.2F, subdialPlane, SRETheme.withAlpha(0xFFFFF5CE, wellA), false);

            // 4 点悬停活体子盘底框 + 揭示光环
            proj.drawPart(g, Art.SUBDIAL_FRAME,
                    ex - EMBLEM_D * 0.5F, ey - EMBLEM_D * 0.5F, EMBLEM_D, EMBLEM_D,
                    subdialPlane, wellTint, detailSubs, false);
            if (activeHoverSpec != null) {
                int accent = itemAccent(activeHoverSpec.id());
                boolean locked = isSpecLocked(activeHoverSpec);
                proj.drawProjectedArc(g, ex, ey, 72.0F, 79.0F, -90.0F, 360.0F * watch.emblemReveal(), subdialPlane,
                        SRETheme.withAlpha(locked ? 0xFF8BB8E8 : accent, 0.78F * wellA), 24, true);
            }
        } finally {
            proj.endPass();
        }

        // ── 井内非透视叠层：氛围微光 + 12 点月相裁剪盘 + 8 点就绪数字 + 4 点活体徽记 ──
        if (!ultraPerf) {
            float floorScreenX = proj.projectX(wCx, wCy, floorPlane);
            float floorScreenY = proj.projectY(wCx, wCy, floorPlane);
            float floorScreenR = INNER_R * proj.scale() * dScale;
            CinemaUiBridge.fillRadialGlow(g, floorScreenX, floorScreenY, floorScreenR * 0.90F, floorScreenR * 0.84F,
                    SRETheme.withAlpha(stateColor, (0.14F + watch.overclockBlend() * 0.20F) * wellA),
                    SRETheme.withAlpha(stateColor, 0.0F), true);
        }

        float moonX = wCx;
        float moonY = wCy - 196.0F;
        renderMoonphaseDiscScissored(g, moonX, moonY, wellTint, detailSubs);

        float pTextX = proj.projectX(px, py + 42.0F, subdialPlane);
        float pTextY = proj.projectY(px, py + 42.0F, subdialPlane) - 4.0F;
        drawCenteredF(g, snapshot.readyCount() + "/" + Math.max(1, snapshot.minPlayerCount()),
                pTextX, pTextY, SRETheme.withAlpha(powerArcCol, wellA));

        renderLiveHoverEmblemLabels(g, ex, ey, activeHoverSpec, wellA);

        int countdown = -1;
        float countdownRatio = 0.0F;
        if (snapshot.mapVotingActive()) {
            countdown = snapshot.mapVotingSeconds();
            countdownRatio = Mth.clamp(countdown / 30.0F, 0.05F, 1.0F);
        } else if (snapshot.autoStartActive() && snapshot.readyCount() >= Math.max(1, snapshot.minPlayerCount())) {
            countdown = snapshot.autoStartSeconds();
            countdownRatio = Mth.clamp(countdown / 20.0F, 0.05F, 1.0F);
        }

        float crownY = CROWN_Y + ty + watch.crownPress() * 11.0F;
        float levRad = LEVER_ANG_DEG * Mth.DEG_TO_RAD;
        float levCx = wCx + Mth.cos(levRad) * (OUTER_R + 22.0F);
        float levCy = wCy + Mth.sin(levRad) * (OUTER_R + 22.0F);
        float pushRad = PUSHER_ANG_DEG * Mth.DEG_TO_RAD;
        float pushOff = OUTER_R + 20.0F - watch.pusherPress() * 10.0F;
        float pushCx = wCx + Mth.cos(pushRad) * pushOff;
        float pushCy = wCy + Mth.sin(pushRad) * pushOff;
        float resumeA = frame.chromeAlpha() * discA;

        // ── 通道 2：4 点活体子盘透视徽记 → 月相云框 → 十字弧桥 & 双轴陀飞轮 → 圆柱前壁 → 外圈表壳 & 机件 & 四指针 ──
        proj.beginPass(g);
        try {
            renderLiveHoverEmblemProjected(g, ex, ey, activeHoverSpec, wellA);

            proj.drawBox(g, SalonSculptAssets.textureId(Art.MOONPHASE_MASK),
                    moonX - MOON_W * 0.5F, moonY - MOON_H * 0.5F, MOON_W, MOON_H,
                    subdialPlane, wellTint, detailSubs, false);
            if (countdown >= 0) {
                proj.drawProjectedArc(g, moonX, moonY + MOON_H * 0.36F, MOON_W * 0.46F, MOON_W * 0.50F,
                        -162.0F, 144.0F * countdownRatio, subdialPlane,
                        SRETheme.withAlpha(SRETheme.AMBER, 0.92F * wellA), 20, true);
            }

            float bridgeSize = INNER_R * 2.02F;
            proj.drawBox(g, SalonSculptAssets.textureId(Art.WATCH_CROSS_BRIDGE),
                    wCx - bridgeSize * 0.5F, wCy - bridgeSize * 0.5F, bridgeSize, bridgeSize,
                    bridgePlane, wellTint, bridgeSubs, false);

            proj.rotatePart(g, Art.TOURBILLON_OUTER,
                    wCx, wCy, 224.0F, 224.0F, watch.tourbillonOuterDeg(), bridgePlane, gearTint, gearSubs, false);
            proj.rotatePart(g, Art.TOURBILLON_BALANCE,
                    wCx, wCy, 166.0F, 166.0F, watch.tourbillonBalanceDeg(), bridgePlane, gearTint, gearSubs, false);

            proj.drawCylinderWall(g, SalonSculptAssets.textureId(Art.WALL_INNER_REHAUT),
                    INNER_R, HorologiumProjection.DEPTH_BEZEL_HANDS, HorologiumProjection.DEPTH_WELL_FLOOR,
                    dScale, dTilt, 0.0F, true, wellTint);
            if (!ultraPerf) {
                proj.drawCylinderWall(g, SalonSculptAssets.textureId(Art.WALL_OUTER_CASE),
                        OUTER_R, HorologiumProjection.DEPTH_BEZEL_HANDS, HorologiumProjection.DEPTH_CASE_BASE,
                        dScale, dTilt, 0.0F, false, wellTint);
            }

            proj.drawPart(g, Art.WATCH_CROWN,
                    CROWN_X + tx - CROWN_W * 0.5F, crownY - CROWN_H * 0.5F, CROWN_W, CROWN_H,
                    bezelPlane, discTint, detailSubs, false);
            proj.rotatePart(g, Art.HACKING_LEVER,
                    levCx, levCy, 108.0F, 56.0F,
                    46.0F - (1.0F - watch.hackingLeverAnim()) * 16.0F, bezelPlane, discTint, detailSubs, false);
            proj.rotatePart(g, Art.REPEATER_PUSHER,
                    pushCx, pushCy, 96.0F, 64.0F, PUSHER_ANG_DEG, bezelPlane, discTint, detailSubs, false);

            float bezelSize = OUTER_R * 2.10F;
            proj.drawBox(g, SalonSculptAssets.textureId(Art.WATCH_BEZEL_GRAND),
                    wCx - bezelSize * 0.5F, wCy - bezelSize * 0.5F, bezelSize, bezelSize,
                    bezelPlane, discTint, discSubs, false);

            if (resumeA > 0.02F) {
                int resTint = hoveredResumeArc
                        ? SRETheme.withAlpha(0xFFFFF8DF, resumeA)
                        : SRETheme.withAlpha(0xFFEAE2D4, 0.94F * resumeA);
                proj.drawBox(g, SalonSculptAssets.textureId(Art.RESUME_ARC_CLASP),
                        RESUME_X + tx - RESUME_W * 0.5F, RESUME_Y + ty - RESUME_H * 0.5F,
                        RESUME_W, RESUME_H, bezelPlane, resTint, detailSubs, false);
            }

            if (watch.gongRingAlpha() > 0.01F) {
                float vib = Mth.sin(watch.gongRingPhase()) * 3.8F * watch.gongRingAlpha();
                proj.drawProjectedArc(g, wCx, wCy, INNER_R - 8.0F + vib, INNER_R + 2.0F + vib,
                        152.0F, 306.0F, bezelPlane,
                        SRETheme.withAlpha(0xFFB8E2FF, watch.gongRingAlpha() * 0.82F * discA), 48, true);
            }
            proj.drawProjectedArc(g, wCx, wCy, INNER_R - 4.0F, INNER_R + 2.0F, -90.0F,
                    participating ? 360.0F : 145.0F, bezelPlane,
                    SRETheme.withAlpha(stateColor, 0.36F * discA), 48, true);
            if (watch.rattrapanteFocusBlend() > 0.04F) {
                float aimMathDeg = watch.rattrapanteDeg() - 90.0F;
                proj.drawProjectedArc(g, wCx, wCy, OUTER_R - 4.0F, OUTER_R + 14.0F,
                        aimMathDeg - 13.0F, 26.0F, bezelPlane,
                        SRETheme.withAlpha(0xFFB4E2FF, 0.88F * watch.rattrapanteFocusBlend() * discA), 16, true);
            }

            int hourTint = (hoveredHand == 2 || (watch.isHandDragging() && watch.isHandDraggingHour()))
                    ? SRETheme.withAlpha(0xFFFFF6CC, discA) : discTint;
            int minTint = (hoveredHand == 1 || (watch.isHandDragging() && !watch.isHandDraggingHour()))
                    ? SRETheme.withAlpha(0xFFFFF6CC, discA) : discTint;
            proj.rotatePart(g, Art.HAND_HOUR,
                    wCx, wCy, 42.0F, 272.0F, watch.hourHandDeg(), bezelPlane, hourTint, 1, false);
            proj.rotatePart(g, Art.HAND_MINUTE,
                    wCx, wCy, 36.0F, 356.0F, watch.minuteHandDeg(), bezelPlane, minTint, 1, false);
            proj.rotatePart(g, Art.HAND_SECOND,
                    wCx, wCy, 24.0F, 386.0F, watch.secondHandDeg(), bezelPlane, discTint, 1, false);
            int ratTint = SRETheme.withAlpha(0xFFFFFFFF, (0.80F + watch.rattrapanteFocusBlend() * 0.20F) * discA);
            proj.rotatePart(g, Art.HAND_RATTRAPANTE,
                    wCx, wCy, 38.0F, 418.0F, watch.rattrapanteDeg(), bezelPlane, ratTint, 1, false);
        } finally {
            proj.endPass();
        }

        // ── 通道后加法高光与精致文字（浮点亚像素定位防慢移跳字） ──
        if (countdown >= 0) {
            float sx = proj.projectX(moonX, moonY + MOON_H * 0.36F, subdialPlane);
            float sy = proj.projectY(moonX, moonY + MOON_H * 0.36F, subdialPlane) - 6.0F;
            drawCenteredF(g, countdown <= 0 ? "发车" : (countdown + "s"), sx, sy, SRETheme.withAlpha(0xFFFFF4C8, wellA));
        }

        if (!ultraPerf) {
            if (hoveredTourbillon || watch.overclockBlend() > 0.05F || frame.detailFlareAlpha() > 0.02F) {
                float tourbScreenX = proj.projectX(wCx, wCy, bridgePlane);
                float tourbScreenY = proj.projectY(wCx, wCy, bridgePlane);
                float glowR = 138.0F * proj.scale() * dScale * (1.0F + watch.overclockBlend() * 0.45F + frame.detailFlareAlpha() * 0.85F);
                int ocCol = (watch.overclockBlend() > 0.2F && !timeline.isEnteringDetail()) ? 0xFF9CD4FF : SRETheme.GILT;
                CinemaUiBridge.fillRadialGlow(g, tourbScreenX, tourbScreenY, glowR, glowR,
                        SRETheme.withAlpha(ocCol, (0.28F + watch.overclockBlend() * 0.38F + frame.detailFlareAlpha() * 0.55F) * discA),
                        SRETheme.withAlpha(ocCol, 0.0F), true);
            }
            if (hoveredCrown || watch.isCrownHolding() || watch.crownGlow() > 0.35F) {
                float csx = proj.projectX(CROWN_X + tx, crownY, bezelPlane);
                float csy = proj.projectY(CROWN_X + tx, crownY, bezelPlane);
                CinemaUiBridge.fillRadialGlow(g, csx, csy, 96.0F * proj.scale(), 72.0F * proj.scale(),
                        SRETheme.withAlpha(stateColor, (hoveredCrown || watch.isCrownHolding() ? 0.46F : 0.22F) * discA),
                        SRETheme.withAlpha(stateColor, 0.0F), true);
            }
            if (hoveredHackingLever || watch.isTimeFrozen()) {
                float lsx = proj.projectX(levCx, levCy, bezelPlane);
                float lsy = proj.projectY(levCx, levCy, bezelPlane);
                CinemaUiBridge.fillRadialGlow(g, lsx, lsy, 58.0F * proj.scale(), 58.0F * proj.scale(),
                        SRETheme.withAlpha(0xFF9CD4FF, (watch.isTimeFrozen() ? 0.52F : 0.32F) * discA),
                        SRETheme.withAlpha(0xFF9CD4FF, 0.0F), true);
            }
            if (hoveredRepeaterPusher || watch.gongRingAlpha() > 0.15F) {
                float psx = proj.projectX(pushCx, pushCy, bezelPlane);
                float psy = proj.projectY(pushCx, pushCy, bezelPlane);
                CinemaUiBridge.fillRadialGlow(g, psx, psy, 56.0F * proj.scale(), 56.0F * proj.scale(),
                        SRETheme.withAlpha(SRETheme.GILT, 0.42F * discA),
                        SRETheme.withAlpha(SRETheme.GILT, 0.0F), true);
            }
            if (hoveredResumeArc && resumeA > 0.02F) {
                float rsx = proj.projectX(RESUME_X + tx, RESUME_Y + ty, bezelPlane);
                float rsy = proj.projectY(RESUME_X + tx, RESUME_Y + ty, bezelPlane);
                CinemaUiBridge.fillRadialGlow(g, rsx, rsy, 175.0F * proj.scale(), 54.0F * proj.scale(),
                        SRETheme.withAlpha(SRETheme.GILT, 0.32F * resumeA),
                        SRETheme.withAlpha(SRETheme.GILT, 0.0F), true);
            }
        }

        if (frame.chromeAlpha() > 0.1F) {
            String crownTag = watch.isTimeFrozen() ? "子弹时间 · 止秒凝固"
                    : (watch.isCrownHolding() && watch.windingReserve() > 0.05F
                    ? ("搓动上弦 " + Math.round(watch.windingReserve() * 100.0F) + "%")
                    : (participating ? "满弦 · 准点登车" : "卸弦 · 暂留站台"));
            float csx = proj.projectX(CROWN_X + 106.0F, crownY + 4.0F, bezelPlane);
            float csy = proj.projectY(CROWN_X + 106.0F, crownY + 4.0F, bezelPlane) - 4.0F;
            BufferBuilder dia = CinemaUiBridge.beginQuads(g);
            CinemaUiBridge.putDiamond(dia, g.pose().last().pose(), csx - 8.0F, csy + 4.0F, 3.0F,
                    SRETheme.withAlpha(stateColor, frame.chromeAlpha()));
            CinemaUiBridge.finishBatch(dia, false);
            drawTextF(g, crownTag, csx, csy, SRETheme.withAlpha(hoveredCrown ? SRETheme.GILT : stateColor, frame.chromeAlpha()));
        }
    }

    /** 12 点位：裁剪绘制旋转月相盘。 */
    private void renderMoonphaseDiscScissored(GuiGraphics g, float mx, float my, int whiteTint, int subs) {
        float scX0 = proj.projectX(mx - MOON_W * 0.42F, my - MOON_H * 0.42F, subdialPlane);
        float scY0 = proj.projectY(mx - MOON_W * 0.42F, my - MOON_H * 0.42F, subdialPlane);
        float scX1 = proj.projectX(mx + MOON_W * 0.42F, my + MOON_H * 0.36F, subdialPlane);
        float scY1 = proj.projectY(mx + MOON_W * 0.42F, my + MOON_H * 0.36F, subdialPlane);
        int x0 = Mth.clamp(Math.round(Math.min(scX0, scX1)), 0, width);
        int y0 = Mth.clamp(Math.round(Math.min(scY0, scY1)), 0, height);
        int x1 = Mth.clamp(Math.round(Math.max(scX0, scX1)), x0, width);
        int y1 = Mth.clamp(Math.round(Math.max(scY0, scY1)), y0, height);
        if (x1 > x0 && y1 > y0) {
            g.flush();
            g.enableScissor(x0, y0, x1, y1);
            proj.beginPass(g);
            try {
                proj.drawRotated(g, SalonSculptAssets.textureId(Art.MOONPHASE_DISC),
                        mx, my + MOON_H * 0.38F, MOON_W * 0.84F, MOON_W * 0.84F,
                        watch.moonphaseDeg(), subdialPlane, whiteTint, subs, false);
            } finally {
                proj.endPass();
            }
            g.flush();
            g.disableScissor();
        }
    }

    /** 4 点位：在 subdialPlane 同平面内以 2.5D 透视亚像素绘制悬停联动活体徽记（消除鼠标移动抖动）。 */
    private void renderLiveHoverEmblemProjected(GuiGraphics g, float ex, float ey,
                                                @Nullable MenuEntrySpec activeSpec, float alpha) {
        if (activeSpec == null) {
            return;
        }
        float ea = alpha * watch.emblemReveal();
        if (ea <= 0.01F) {
            return;
        }
        boolean locked = isSpecLocked(activeSpec);
        if (locked) {
            proj.drawPart(g, Art.LOCK_CLASP,
                    ex - 56.0F, ey - 41.0F, 112.0F, 70.0F, subdialPlane,
                    SRETheme.withAlpha(0xFFFFFFFF, ea), 1, false);
            return;
        }
        switch (activeSpec.widgetKind()) {
            case RATE_UP_FLAG -> {
                ResourceLocation sprite = snapshot.rateUpRoleId() != null
                        ? RoleFlagRenderer.resolveRoleSpriteById(snapshot.rateUpRoleId())
                        : RoleFlagRenderer.resolveRoleSprite(null);
                float tilt = Mth.sin(timeSec * 3.8F) * 2.8F;
                drawProjectedFlagCrest(g, sprite, ex, ey - 10.0F, 52.0F, 62.0F, tilt, subdialPlane, ea);
            }
            case ROLE_CARD_SEAL -> proj.drawBox(g, CinemaSculptAssets.textureId(CinemaSculptAssets.Art.WAX_SEAL_GOLD),
                    ex - 28.0F, ey - 36.0F, 56.0F, 56.0F, subdialPlane,
                    SRETheme.withAlpha(0xFFFFFFFF, ea), 1, false);
            case TOGGLE_TIPS -> drawProjectedSwitch(g, ex - 36.0F, ey - 24.0F, 72.0F, 30.0F,
                    snapshot.gameplayTipsEnabled(), tipsKnob, 1.0F, subdialPlane, ea);
            default -> {
            }
        }
    }

    /** 4 点位：悬停联动活体子盘浮点文字与轻量矢量符。 */
    private void renderLiveHoverEmblemLabels(GuiGraphics g, float ex, float ey,
                                             @Nullable MenuEntrySpec activeSpec, float alpha) {
        float ea = alpha * watch.emblemReveal();
        float sx = proj.projectX(ex, ey, subdialPlane);
        float sy = proj.projectY(ex, ey, subdialPlane);
        float sc = proj.scale() * subdialPlane.scale();

        if (activeSpec != null) {
            if (!isSpecLocked(activeSpec)) {
                switch (activeSpec.widgetKind()) {
                    case MAIL_BADGE -> {
                        int unread = snapshot.unreadMailCount() > 0 ? snapshot.unreadMailCount() : snapshot.claimableMailCount();
                        drawCenteredF(g, unread > 0 ? (unread + " 封未读") : "收件箱清空", sx, sy - 10.0F,
                                SRETheme.withAlpha(unread > 0 ? SRETheme.SIGNAL : SRETheme.GILT, ea));
                    }
                    case PASS_BADGE -> {
                        int lv = io.wifi.starrailexpress.battlepass.client.BattlePassClientCache.currentLevel();
                        int claimable = io.wifi.starrailexpress.battlepass.client.BattlePassClientCache.claimableCount();
                        String line = claimable > 0 ? ("Lv." + lv + " · " + claimable + "项可领") : ("Lv." + lv + " · 子夜航迹");
                        drawCenteredF(g, line, sx, sy - 10.0F,
                                SRETheme.withAlpha(claimable > 0 ? SRETheme.SIGNAL : 0xFFF4C95D, ea));
                    }
                    case RATE_UP_FLAG, ROLE_CARD_SEAL, TOGGLE_TIPS -> {
                    }
                    default -> {
                        int accent = itemAccent(activeSpec.id());
                        BufferBuilder dia = CinemaUiBridge.beginQuads(g);
                        CinemaUiBridge.putDiamond(dia, g.pose().last().pose(), sx, sy - 8.0F,
                                Math.max(4.0F, 14.0F * sc), SRETheme.withAlpha(accent, ea));
                        CinemaUiBridge.finishBatch(dia, false);
                    }
                }
            }
            float labelY = proj.projectY(ex, ey + 44.0F, subdialPlane) - 4.0F;
            drawCenteredF(g, clipText(activeSpec.title(), Math.max(36, Math.round(145.0F * sc))),
                    sx, labelY, SRETheme.withAlpha(0xFFFFF5D4, ea));
        } else {
            float topY = proj.projectY(ex, ey - 16.0F, subdialPlane) - 4.0F;
            float botY = proj.projectY(ex, ey + 18.0F, subdialPlane) - 4.0F;
            drawCenteredF(g, clipText(snapshot.showcaseMapName(), Math.max(36, Math.round(148.0F * sc))),
                    sx, topY, SRETheme.withAlpha(SRETheme.GILT, alpha));
            drawCenteredF(g, "候车 " + snapshot.participatingCount() + " 人",
                    sx, botY, SRETheme.withAlpha(SRETheme.IVORY, 0.82F * alpha));
        }
    }

    /** 在当前投影通道内以 2.5D 透视亚像素绘制玩家双层头像（严丝合缝贴合黄铜头像框，零抖动）。 */
    private void drawProjectedAvatar(GuiGraphics g, float x, float y, float size, Plane plane, float alpha) {
        if (alpha <= 0.01F || size <= 0.5F) {
            return;
        }
        ResourceLocation skin = UiSurface.resolvePlayerSkin(snapshot.playerUuid());
        int tint = SRETheme.withAlpha(0xFFFFFFFF, alpha);
        proj.drawBoxUv(g, skin, x, y, size, size,
                8.0F / 64.0F, 8.0F / 64.0F, 16.0F / 64.0F, 16.0F / 64.0F,
                plane, tint, 1, false);
        proj.drawBoxUv(g, skin, x, y, size, size,
                40.0F / 64.0F, 8.0F / 64.0F, 48.0F / 64.0F, 16.0F / 64.0F,
                plane, tint, 1, false);
    }

    /** 在当前投影通道内以 2.5D 透视亚像素绘制职业旗帜微章（微框 + 图集精灵同平面贴合，零抖动）。 */
    private void drawProjectedFlagCrest(GuiGraphics g, @Nullable ResourceLocation spriteId,
                                        float cx, float cy, float frameW, float frameH,
                                        float tiltDeg, Plane plane, float alpha) {
        if (spriteId == null || alpha <= 0.01F) {
            return;
        }
        int tint = SRETheme.withAlpha(0xFFFFFFFF, alpha);
        Art frameTex = Art.FLAG_MINI_FRAME;
        if (Math.abs(tiltDeg) > 0.05F) {
            proj.rotatePart(g, frameTex, cx, cy, frameW, frameH, tiltDeg, plane, tint, 1, false);
        } else {
            proj.drawPart(g, frameTex, cx - frameW * 0.5F, cy - frameH * 0.5F, frameW, frameH, plane, tint, 1, false);
        }
        if (minecraft != null) {
            TextureAtlasSprite atlasSprite = minecraft.getGuiSprites().getSprite(spriteId);
            if (atlasSprite != null) {
                float innerW = frameW * (28.0F / 44.0F);
                float innerH = frameH * (34.0F / 52.0F);
                if (Math.abs(tiltDeg) > 0.05F) {
                    proj.drawRotatedUv(g, atlasSprite.atlasLocation(), cx, cy, innerW, innerH,
                            atlasSprite.getU0(), atlasSprite.getV0(), atlasSprite.getU1(), atlasSprite.getV1(),
                            tiltDeg, plane, tint, 1, false);
                } else {
                    proj.drawBoxUv(g, atlasSprite.atlasLocation(),
                            cx - innerW * 0.5F, cy - innerH * 0.5F, innerW, innerH,
                            atlasSprite.getU0(), atlasSprite.getV0(), atlasSprite.getU1(), atlasSprite.getV1(),
                            plane, tint, 1, false);
                }
            }
        }
    }

    /** 在当前投影通道内以 2.5D 透视亚像素绘制游戏提示机械开关滑块（零抖动、抗锯齿）。 */
    private void drawProjectedSwitch(GuiGraphics g, float x0, float y0, float w, float h,
                                     boolean on, float knobProgress, float hov, Plane plane, float alpha) {
        if (alpha <= 0.01F) {
            return;
        }
        int trackTint = SRETheme.withAlpha(SRETheme.blendColors(0xFFE6DDD0, 0xFFFFFFFF, hov), alpha);
        Art trackTex = on ? Art.SWITCH_TRACK_ON : Art.SWITCH_TRACK_OFF;
        proj.drawPart(g, trackTex, x0, y0, w, h, plane, trackTint, 1, false);
        float knobSize = h * 0.84F;
        float pad = h * 0.14F;
        float travel = Math.max(0.0F, w - pad * 2.0F - knobSize);
        float kx = x0 + pad + Mth.clamp(knobProgress, 0.0F, 1.0F) * travel;
        float ky = y0 + (h - knobSize) * 0.5F;
        proj.drawPart(g, Art.SWITCH_KNOB,
                kx, ky, knobSize, knobSize, plane, SRETheme.withAlpha(0xFFFFFFFF, alpha), 1, false);
    }

    // ══════════════════════════════════════════════════════════════════
    // 3. 左弧 4 枚高频主铭翼 & 左下战绩铭牌/红漆离开键（单通道批处理）
    // ══════════════════════════════════════════════════════════════════

    private void renderLeftPrimaryWings(GuiGraphics g, HorologiumTimeline.Frame frame,
                                        List<MenuEntrySpec> primaries, boolean ultraPerf) {
        float sheenP = frame.introSheenProgress();
        int cardSubs = ultraPerf ? 1 : 2;

        // 悬停柔光放通道外统一先绘，避免打断投影批处理
        if (!ultraPerf) {
            for (int i = 0; i < primaries.size() && i < PRIMARY_CENTER_Y.length; i++) {
                float a = frame.leftWingAlpha(i);
                float hov = watch.primaryHover(i);
                if (a <= 0.01F || hov <= 0.05F) continue;
                MenuEntrySpec spec = primaries.get(i);
                workPlane.set(HorologiumProjection.DEPTH_WINGS + hov * 24.0F, 1.0F, 0.0F,
                        frame.leftWingSlideX(i) + hov * 10.0F, -hov * 4.0F, true);
                float sx = proj.projectX(primaryCenterX(i), PRIMARY_CENTER_Y[i], workPlane);
                float sy = proj.projectY(primaryCenterX(i), PRIMARY_CENTER_Y[i], workPlane);
                int accent = itemAccent(spec.id());
                CinemaUiBridge.fillRadialGlow(g, sx, sy, 210.0F * proj.scale(), 92.0F * proj.scale(),
                        SRETheme.withAlpha(accent, 0.24F * hov * a),
                        SRETheme.withAlpha(accent, 0.0F), true);
            }
        }

        float chromeA = frame.chromeAlpha();
        String statsLine = "累计 " + snapshot.daysPlayed() + " 天 · 胜 " + snapshot.totalWins() + "/" + snapshot.totalGames() + " 局";

        proj.beginPass(g);
        try {
            for (int i = 0; i < primaries.size() && i < PRIMARY_CENTER_Y.length; i++) {
                float a = frame.leftWingAlpha(i);
                if (a <= 0.01F) continue;
                MenuEntrySpec spec = primaries.get(i);
                float hov = watch.primaryHover(i);
                workPlane.set(HorologiumProjection.DEPTH_WINGS + hov * 24.0F, 1.0F, 0.0F,
                        frame.leftWingSlideX(i) + hov * 10.0F, -hov * 4.0F, true);

                float cx = primaryCenterX(i);
                float cy = PRIMARY_CENTER_Y[i];
                float x0 = cx - PRIMARY_W * 0.5F;
                float y0 = cy - PRIMARY_H * 0.5F;

                String sub = itemSubtitle(spec.id());
                ResourceLocation tex = SalonSculptAssets.primaryWingTexture(spec);
                int tint = SRETheme.withAlpha(SRETheme.blendColors(0xFFE4DDD0, 0xFFFFFFFF, hov), a);
                proj.drawBox(g, tex, x0, y0, PRIMARY_W, PRIMARY_H, workPlane, tint, cardSubs, false);
                plaqueText(g, sub, x0 + 38, y0 + 96, 17, 270, 0xFFCFC0AC, a);

                // GPU 原生鎏金高光边（取代双份悬停纹理烘焙，丝滑零卡顿）
                if (hov > 0.02F) {
                    int rimCol = SRETheme.withAlpha(0xFFFFEAB0, hov * 0.72F * a);
                    proj.drawProjectedSegment(g, x0 + 18.0F, y0 + 6.0F, x0 + PRIMARY_W - 28.0F, y0 + 6.0F,
                            3.6F, workPlane, rimCol, true);
                    proj.drawProjectedSegment(g, x0 + 18.0F, y0 + 22.0F, x0 + 18.0F, y0 + PRIMARY_H - 22.0F,
                            5.2F, workPlane, rimCol, true);
                }

                if (sheenP >= 0.0F && sheenP <= 1.0F) {
                    float wave = 1.0F - Math.abs((sheenP * 1.4F - i * 0.14F) - 0.5F) * 3.0F;
                    if (wave > 0.02F) {
                        proj.drawProjectedSegment(g, x0 + 20.0F, y0 + 14.0F, x0 + PRIMARY_W - 20.0F, y0 + 14.0F,
                                5.0F, workPlane, SRETheme.withAlpha(0xFFFFF4C8, wave * 0.65F * a), true);
                    }
                }

                // 同平面 2.5D 透视绘制职业卡烫金火漆（零抖动）
                if (spec.widgetKind() == EntryWidgetKind.ROLE_CARD_SEAL && snapshot.activeRoleCardIndex() >= 0) {
                    proj.drawBox(g, CinemaSculptAssets.textureId(CinemaSculptAssets.Art.WAX_SEAL_GOLD),
                            x0 + PRIMARY_W - 79.0F, cy - 11.0F, 42.0F, 42.0F,
                            workPlane, SRETheme.withAlpha(0xFFFFFFFF, a), 1, false);
                }
            }

            if (chromeA > 0.01F) {
                float slide = frame.leftWingSlideX(3);
                leavePlane.set(HorologiumProjection.DEPTH_WINGS + leaveHover * 14.0F,
                        1.0F, 0.0F, slide, -leaveHover * 2.0F, true);
                workPlane.set(HorologiumProjection.DEPTH_WINGS + profileHover * 14.0F,
                        1.0F, 0.0F, slide, -profileHover * 2.0F, true);

                int leaveTint = SRETheme.withAlpha(SRETheme.blendColors(0xFFE0D2D6, 0xFFFFFFFF, leaveHover),
                        (0.92F + 0.08F * leaveHover) * chromeA);
                proj.drawBox(g, SalonSculptAssets.textureId(Art.LEAVE_BUTTON),
                        LEAVE_X, LEAVE_Y, LEAVE_SIZE, LEAVE_SIZE, leavePlane, leaveTint, 1, false);

                ResourceLocation profTex = SalonSculptAssets.profilePlaqueTexture(snapshot.playerName());
                int profTint = SRETheme.withAlpha(SRETheme.blendColors(0xFFE6DFD2, 0xFFFFFFFF, profileHover), chromeA);
                proj.drawBox(g, profTex, PROFILE_X, PROFILE_Y, PROFILE_W, PROFILE_H, workPlane, profTint, cardSubs, false);
            plaqueText(g, statsLine, PROFILE_X + 112, PROFILE_Y + 81, 16, 238, 0xFFCFC0AC, chromeA);
                if (profileHover > 0.02F) {
                    proj.drawProjectedSegment(g, PROFILE_X + 16.0F, PROFILE_Y + 6.0F,
                            PROFILE_X + PROFILE_W - 22.0F, PROFILE_Y + 6.0F,
                            3.2F, workPlane, SRETheme.withAlpha(0xFFFFEAB0, 0.72F * profileHover * chromeA), true);
                }
                // 同平面 2.5D 透视绘制玩家头像（与黄铜头像框一体运动，零抖动）
                drawProjectedAvatar(g, PROFILE_X + 21.0F, PROFILE_Y + 21.0F, 72.0F, workPlane, chromeA);
            }
        } finally {
            proj.endPass();
        }
    }

    // ══════════════════════════════════════════════════════════════════
    // 4. 右弧 2 列无限滚动铭砖矩阵（单通道批处理，滚轮咬合深井巨轮！）
    // ══════════════════════════════════════════════════════════════════

    private void renderRightCurvedMatrix(GuiGraphics g, HorologiumTimeline.Frame frame,
                                         List<MenuEntrySpec> secondaries, float maxScroll, boolean ultraPerf) {
        clipPlane.setAt(HorologiumProjection.DEPTH_WINGS);
        int scTop = Mth.clamp(Math.round(proj.projectY(1620.0F, RIGHT_VIEW_TOP - 16.0F, clipPlane)), 0, height);
        int scBot = Mth.clamp(Math.round(proj.projectY(1620.0F, RIGHT_VIEW_BOTTOM + 16.0F, clipPlane)), scTop, height);
        int cardSubs = ultraPerf ? 1 : 2;

        g.flush();
        g.enableScissor(0, scTop, width, Math.max(scTop + 1, scBot));

        // 悬停柔光在进入批量通道前先绘
        if (!ultraPerf) {
            for (int i = 0; i < secondaries.size(); i++) {
                float hov = watch.secondaryHover(i);
                if (hov <= 0.05F) continue;
                float cy = secondaryTileCenterY(i);
                if (cy < RIGHT_VIEW_TOP - TILE_H || cy > RIGHT_VIEW_BOTTOM + TILE_H) continue;
                float a = frame.rightTileAlpha(i) * rightTileEdgeFade(cy);
                if (a <= 0.02F) continue;
                MenuEntrySpec spec = secondaries.get(i);
                boolean locked = isSpecLocked(spec);
                int col = i % 2;
                float x0 = secondaryRowLeftX(cy) + col * (TILE_W + TILE_COL_GAP);
                workPlane.set(HorologiumProjection.DEPTH_WINGS + hov * 22.0F, 1.0F, 0.0F,
                        frame.rightTileSlideX(i) - hov * 8.0F, -hov * 3.0F, true);
                float sx = proj.projectX(x0 + TILE_W * 0.5F, cy, workPlane);
                float sy = proj.projectY(x0 + TILE_W * 0.5F, cy, workPlane);
                int accent = locked ? 0xFF8BB8E8 : itemAccent(spec.id());
                CinemaUiBridge.fillRadialGlow(g, sx, sy, 130.0F * proj.scale(), 78.0F * proj.scale(),
                        SRETheme.withAlpha(accent, 0.24F * hov * a),
                        SRETheme.withAlpha(accent, 0.0F), true);
            }
        }

        // 单次 GL 通道绘制全部可见铭砖 + 悬停鎏金高光 + OP 烤蓝钢锁扣
        proj.beginPass(g);
        try {
            for (int i = 0; i < secondaries.size(); i++) {
                float cy = secondaryTileCenterY(i);
                if (cy < RIGHT_VIEW_TOP - TILE_H || cy > RIGHT_VIEW_BOTTOM + TILE_H) continue;
                float a = frame.rightTileAlpha(i) * rightTileEdgeFade(cy);
                if (a <= 0.02F) continue;

                MenuEntrySpec spec = secondaries.get(i);
                boolean locked = isSpecLocked(spec);
                float hov = watch.secondaryHover(i);
                float jolt = watch.secondaryLockJolt(i);
                float shakeX = jolt > 0.01F ? Mth.sin(timeSec * 88.0F) * jolt * 14.0F : 0.0F;

                int col = i % 2;
                float x0 = secondaryRowLeftX(cy) + col * (TILE_W + TILE_COL_GAP);
                float y0 = cy - TILE_H * 0.5F;
                workPlane.set(HorologiumProjection.DEPTH_WINGS + hov * 22.0F, 1.0F, 0.0F,
                        frame.rightTileSlideX(i) - hov * 8.0F + shakeX, -hov * 3.0F, true);

                String badge = secondaryBadgeText(spec);
                ResourceLocation tex = SalonSculptAssets.secondaryTileTexture(spec, locked);
                int tint = SRETheme.withAlpha(SRETheme.blendColors(0xFFE4DDD0, 0xFFFFFFFF, hov), a);
                proj.drawBox(g, tex, x0, y0, TILE_W, TILE_H, workPlane, tint, cardSubs, false);
                if (!badge.isEmpty()) {
                    boolean red = spec.widgetKind() == EntryWidgetKind.MAIL_BADGE || badge.contains("可领");
                    int bg = red ? 0xFFD1283F : badge.equals("满弦") ? 0xFF288257 : 0xFFC69138;
                    float pw = Math.max(40, badge.length() * 15 + 20);
                    float bx = x0 + TILE_W - 14 - pw;
                    proj.drawPart(g, Art.BADGE, bx, y0 + 20, pw, 24, workPlane,
                            SRETheme.withAlpha(bg, a), 1, false);
                    plaqueText(g, badge, bx + 8, y0 + 24, 15, pw - 16, bg == 0xFFC69138 ? 0xFF140F18 : 0xFFFFFFFF, a);
                }

                if (hov > 0.02F) {
                    int rimCol = SRETheme.withAlpha(locked ? 0xFF9CD4FF : 0xFFFFEAB0, hov * 0.72F * a);
                    proj.drawProjectedSegment(g, x0 + 20.0F, y0 + 6.0F, x0 + TILE_W - 16.0F, y0 + 6.0F,
                            3.4F, workPlane, rimCol, true);
                    proj.drawProjectedSegment(g, x0 + 16.0F, y0 + TILE_H - 6.0F, x0 + TILE_W - 20.0F, y0 + TILE_H - 6.0F,
                            2.4F, workPlane, rimCol, true);
                }

                if (locked) {
                    int lockTint = jolt > 0.05F
                            ? SRETheme.withAlpha(SRETheme.blendColors(0xFFFFFFFF, 0xFFFF9898, jolt), a)
                            : SRETheme.withAlpha(0xFFFFFFFF, a);
                    proj.drawPart(g, Art.LOCK_CLASP,
                            x0 - 8.0F, y0 - 6.0F, TILE_W + 16.0F, TILE_H + 12.0F,
                            workPlane, lockTint, 1, false);
                } else if (spec.widgetKind() == EntryWidgetKind.RATE_UP_FLAG) {
                    ResourceLocation sprite = snapshot.rateUpRoleId() != null
                            ? RoleFlagRenderer.resolveRoleSpriteById(snapshot.rateUpRoleId())
                            : RoleFlagRenderer.resolveRoleSprite(null);
                    float tilt = hov > 0.02F ? (hov * Mth.sin(timeSec * 4.5F) * 3.0F) : 0.0F;
                    drawProjectedFlagCrest(g, sprite, x0 + TILE_W - 34.0F, y0 + 38.0F,
                            36.0F, 43.0F, tilt, workPlane, a);
                } else if (spec.widgetKind() == EntryWidgetKind.TOGGLE_TIPS) {
                    drawProjectedSwitch(g, x0 + TILE_W - 68.0F, y0 + 24.0F, 52.0F, 22.0F,
                            snapshot.gameplayTipsEnabled(), tipsKnob, hov, workPlane, a);
                }
            }
        } finally {
            proj.endPass();
        }

        g.flush();
        g.disableScissor();

        // 右缘极细黄铜游标滚动标尺（当存在可滚内容时自动显化，支持无限新增按钮！）
        float chromeA = frame.chromeAlpha();
        if (maxScroll > 1.0F && chromeA > 0.05F) {
            float barX = 1894.0F;
            float topY = RIGHT_VIEW_TOP + 16.0F;
            float botY = RIGHT_VIEW_BOTTOM - 16.0F;
            float barH = botY - topY;
            float viewH = RIGHT_VIEW_BOTTOM - RIGHT_VIEW_TOP;
            float thumbH = Math.max(64.0F, barH * (viewH / (viewH + maxScroll)));
            float ratio = Mth.clamp(watch.rightScroll() / maxScroll, 0.0F, 1.0F);
            float thumbTop = topY + ratio * (barH - thumbH);
            proj.beginPass(g);
            try {
                proj.drawProjectedSegment(g, barX, topY, barX, botY, 3.0F, clipPlane,
                        SRETheme.withAlpha(SRETheme.GOLD_DIM, 0.55F * chromeA), false);
                proj.drawProjectedSegment(g, barX, thumbTop, barX, thumbTop + thumbH, 7.0F, clipPlane,
                        SRETheme.withAlpha(SRETheme.GILT, 0.92F * chromeA), true);
            } finally {
                proj.endPass();
            }
        }
    }

    private static float rightTileEdgeFade(float cy) {
        if (cy < RIGHT_VIEW_TOP + 46.0F) {
            return Mth.clamp((cy - (RIGHT_VIEW_TOP - 32.0F)) / 78.0F, 0.0F, 1.0F);
        }
        if (cy > RIGHT_VIEW_BOTTOM - 46.0F) {
            return Mth.clamp(((RIGHT_VIEW_BOTTOM + 32.0F) - cy) / 78.0F, 0.0F, 1.0F);
        }
        return 1.0F;
    }

    private String secondaryBadgeText(MenuEntrySpec spec) {
        return switch (spec.widgetKind()) {
            case PASS_BADGE -> {
                int claimable = io.wifi.starrailexpress.battlepass.client.BattlePassClientCache.claimableCount();
                if (claimable > 0) {
                    yield (claimable > 99 ? "99+" : claimable) + "可领";
                }
                int lv = io.wifi.starrailexpress.battlepass.client.BattlePassClientCache.currentLevel();
                yield "Lv." + lv;
            }
            case MAIL_BADGE -> {
                int n = snapshot.unreadMailCount() > 0 ? snapshot.unreadMailCount() : snapshot.claimableMailCount();
                yield n > 0 ? (n > 99 ? "99+" : String.valueOf(n)) : "";
            }
            case EVENT_BADGE -> snapshot.activeEventCount() > 0 ? (snapshot.activeEventCount() + "项") : "";
            case PARTICIPATION_STATE -> effectiveParticipating() ? "满弦" : "卸弦";
            default -> "";
        };
    }

    // ══════════════════════════════════════════════════════════════════
    // 5. 顶沿极简铭丝 & 6. 时空特效/穿屏推镜 & 7. 右键制表师寸镜
    // ══════════════════════════════════════════════════════════════════

    private void renderTopWhisper(GuiGraphics g, HorologiumTimeline.Frame frame) {
        float a = frame.chromeAlpha();
        if (a <= 0.02F) return;
        int y = 9;
        int leftX = 18;
        CinemaUiBridge.drawDiamond(g, leftX + 4, y + 4, 3, SRETheme.withAlpha(SRETheme.GILT, a));
        drawText(g, "CALIBRE HOROLOGIUM · RRE-1924", leftX + 12, y, SRETheme.withAlpha(SRETheme.GILT, 0.90F * a));

        String route = "路线: " + snapshot.showcaseMapName()
                + "  |  候车 " + snapshot.readyCount() + "/" + snapshot.participatingCount()
                + "  |  " + snapshot.connectionText();
        int maxW = Math.max(80, width - (leftX + 185) - 18);
        String clipped = clipText(route, maxW);
        drawText(g, clipped, width - font.width(clipped) - 18, y, SRETheme.withAlpha(SRETheme.IVORY, 0.80F * a));

        BufferBuilder line = CinemaUiBridge.beginQuads(g);
        Matrix4f m = g.pose().last().pose();
        int mid = SRETheme.withAlpha(SRETheme.GOLD_DIM, 0.42F * a);
        int zero = SRETheme.withAlpha(SRETheme.GOLD_DIM, 0.0F);
        CinemaUiBridge.putHGradient(line, m, leftX, y + 11, width * 0.5F, y + 12, zero, mid);
        CinemaUiBridge.putHGradient(line, m, width * 0.5F, y + 11, width - 18, y + 12, mid, zero);
        CinemaUiBridge.finishBatch(line, false);

        if (width >= 680) {
            String hint = watch.isTimeFrozen()
                    ? "子弹时间凝固中 · 晃动鼠标环视 6 层立体深井 · 点 10:30 拨杆恢复"
                    : "滚轮联动右弧与深井齿轮 · 10:30 止秒 · 1:30 报时 · 右键寸镜";
            drawText(g, hint, width - font.width(hint) - 18, height - 15, SRETheme.withAlpha(SRETheme.MUTED, 0.62F * a));
        }
    }

    /** 子页操作归位后的底部鎏金回响横幅（自动淡出，不遮挡表盘）。 */
    private void renderReturnEchoBanner(GuiGraphics g, long nowMs, float chromeAlpha) {
        if (chromeAlpha <= 0.05F || echoBannerText.isEmpty() || nowMs >= echoBannerUntilMs) {
            return;
        }
        long remain = echoBannerUntilMs - nowMs;
        float fade = remain < 480L ? Mth.clamp(remain / 480.0F, 0.0F, 1.0F) : 1.0F;
        float alpha = chromeAlpha * fade;
        if (alpha <= 0.04F) {
            return;
        }
        int tw = font.width(echoBannerText) + 26;
        int x0 = (width - tw) / 2;
        int y0 = 26;
        UiSurface.roundRect(g, x0, y0, x0 + tw, y0 + 18, 5, SRETheme.withAlpha(0xEE13101D, alpha));
        UiSurface.roundBorder(g, x0, y0, x0 + tw, y0 + 18, 5, 1, SRETheme.withAlpha(echoBannerColor, 0.90F * alpha));
        CinemaUiBridge.drawDiamond(g, x0 + 9, y0 + 9, 2, SRETheme.withAlpha(echoBannerColor, alpha));
        drawText(g, echoBannerText, x0 + 16, y0 + 5, SRETheme.withAlpha(0xFFFFF6DC, alpha));
    }

    private void renderTemporalFx(GuiGraphics g, HorologiumTimeline.Frame frame,
                                  float centerScreenX, float centerScreenY, float wheelScreenR, boolean ultraPerf) {
        boolean hasWaves = watch.freezeWaveAlpha() > 0.02F || watch.windingWaveAlpha() > 0.02F
                || frame.detailFlareAlpha() > 0.02F;
        if (hasWaves || !ultraPerf) {
            BufferBuilder fx = CinemaUiBridge.beginQuads(g);
            Matrix4f m = g.pose().last().pose();
            float baseA = frame.discAlpha();

            if (watch.freezeWaveAlpha() > 0.02F) {
                float rad = Mth.lerp(SRETheme.easeOutCubic(watch.freezeWaveProgress()), wheelScreenR * 0.25F,
                        Math.max(width, height) * 0.86F);
                int wCol = watch.isTimeFrozen() ? 0xFF9CD4FF : SRETheme.GILT;
                CinemaUiBridge.putRing(fx, m, centerScreenX, centerScreenY, Math.max(1.0F, rad - 3.5F), rad,
                        SRETheme.withAlpha(wCol, watch.freezeWaveAlpha() * 0.78F * baseA), 44);
            }
            if (watch.windingWaveAlpha() > 0.02F) {
                float rad = Mth.lerp(SRETheme.easeOutCubic(watch.windingWaveProgress()), wheelScreenR * 0.30F, wheelScreenR * 1.45F);
                CinemaUiBridge.putRing(fx, m, centerScreenX, centerScreenY, Math.max(1.0F, rad - 3.0F), rad,
                        SRETheme.withAlpha(0xFFFFF2B8, watch.windingWaveAlpha() * 0.82F * baseA), 40);
            }
            if (frame.detailFlareAlpha() > 0.02F) {
                float rad = Mth.lerp(1.0F - frame.detailFlareAlpha(), wheelScreenR * 0.18F, Math.max(width, height) * 0.72F);
                CinemaUiBridge.putRing(fx, m, centerScreenX, centerScreenY, Math.max(1.0F, rad - 4.5F), rad,
                        SRETheme.withAlpha(0xFFFFEAB0, frame.detailFlareAlpha() * 0.85F), 44);
            }
            if (!ultraPerf) {
                for (int i = 0; i < TourbillonWatchEngine.MAX_SPARKS; i++) {
                    float life = watch.sparkLife[i];
                    if (life <= 0.0F) continue;
                    float t = Mth.clamp(watch.sparkAge[i] / life, 0.0F, 1.0F);
                    float a = (1.0F - t) * 0.90F * baseA;
                    float s = 1.4F + (1.0F - t) * 1.7F;
                    CinemaUiBridge.putDiamond(fx, m, watch.sparkX[i], watch.sparkY[i], s,
                            SRETheme.withAlpha(watch.sparkColor[i], a));
                }
            }
            CinemaUiBridge.finishBatch(fx, true);
        }

        // 进子页 340ms 穿屏收尾丝滑暗金幕帘
        float curtain = frame.detailCurtainAlpha();
        if (curtain > 0.01F) {
            g.fill(0, 0, width, height, SRETheme.withAlpha(0xFF0A0912, curtain));
        }
    }

    private void renderWatchmakerLoupe(GuiGraphics g, @Nullable MenuEntrySpec activeSpec) {
        float lx = lastMouseX;
        float ly = lastMouseY;
        float size = 82.0F;
        float a = loupeAlpha;

        CinemaUiBridge.fillRadialGlow(g, lx, ly, size * 0.44F, size * 0.44F,
                SRETheme.withAlpha(0xFFFFF0C4, 0.22F * a),
                SRETheme.withAlpha(0xFFFFF0C4, 0.0F), true);
        SalonSculptAssets.draw(g, Art.LOUPE_RING,
                Math.round(lx - size * 0.5F), Math.round(ly - size * 0.5F),
                Math.round(size), Math.round(size), SRETheme.withAlpha(0xFFFFFFFF, a));

        String[] info = currentLoupeInscription(activeSpec);
        String title = info[0];
        String detail = info[1];
        int cardW = Math.min(256, Math.max(font.width(title), font.width(detail)) + 18);
        int cardH = 30;
        int cx0 = (lx + size * 0.56F + cardW < width - 10)
                ? Math.round(lx + size * 0.56F)
                : Math.max(8, Math.round(lx - size * 0.56F - cardW));
        int cy0 = Mth.clamp(Math.round(ly - cardH * 0.5F), 8, height - cardH - 8);

        UiSurface.roundRect(g, cx0, cy0, cx0 + cardW, cy0 + cardH, 4, SRETheme.withAlpha(0xEE13101B, a));
        UiSurface.roundBorder(g, cx0, cy0, cx0 + cardW, cy0 + cardH, 4, 1, SRETheme.withAlpha(SRETheme.GOLD, a));
        drawText(g, clipText(title, cardW - 12), cx0 + 7, cy0 + 5, SRETheme.withAlpha(SRETheme.GILT, a));
        drawText(g, clipText(detail, cardW - 12), cx0 + 7, cy0 + 17, SRETheme.withAlpha(SRETheme.IVORY, 0.90F * a));
    }

    private String[] currentLoupeInscription(@Nullable MenuEntrySpec activeSpec) {
        if (activeSpec != null) {
            boolean locked = isSpecLocked(activeSpec);
            return new String[]{
                    activeSpec.code() + " · " + activeSpec.title() + " (" + activeSpec.englishTag() + ")",
                    locked ? "已由烤蓝钢锁扣锁死 · 需要管理权限" : itemSubtitle(activeSpec.id())
            };
        }
        if (hoveredCrown) return new String[]{"12点 · 滚花洋葱头表冠", "单击切参战 · 上下搓动蓄力上弦"};
        if (hoveredHackingLever) return new String[]{"10:30 · 烤蓝钢止秒拨杆", watch.isTimeFrozen() ? "子弹时间凝固中 · 单击恢复运转" : "单击凝固 6 层立体机芯畅享子弹时间环视"};
        if (hoveredRepeaterPusher) return new String[]{"1:30 · 三问报时推栓", "单击敲响烤蓝钢大教堂双音音簧"};
        if (hoveredTourbillon) return new String[]{"双轴同心悬浮陀飞轮 · 4.0 Hz", String.format(Locale.ROOT, "%.1f RPM · 长按触发 14x 超频", watch.currentRpm())};
        if (hoveredHand > 0) return new String[]{hoveredHand == 1 ? "宝玑镂空分针" : "宝玑镂空时针", "按住拖转倒流深井巨轮 · 12:00 午夜钟声"};
        if (hoveredMoonWindow) return new String[]{"12点 · 午夜珐琅月相天文窗", "流转昼夜星象 · 投票/发车燃起读秒弧"};
        if (hoveredPowerDial) return new String[]{"8点 · 动力储存扇形子盘", "就绪 " + snapshot.readyCount() + "/" + snapshot.minPlayerCount() + " · 搓表冠可拉满"};
        if (hoveredEmblemDial) return new String[]{"4点 · 悬停联动活体视窗", "扫过左右翼入口自动切换专属活体徽记"};
        if (hoveredResumeArc) return new String[]{"6点 · 月牙合盖返回弧", "点击或按 E / ESC 倾仰收翼退回大厅"};
        return new String[]{"GRAND HOROLOGIUM · RRE-1924", "6层景深凹陷表井 · 移镜检视任意机件"};
    }

    // ══════════════════════════════════════════════════════════════════
    // 2.5D 透视命中测试 & 100% 纯鼠标交互（零键盘选单！）
    // ══════════════════════════════════════════════════════════════════

    private void clearHoverState() {
        hoveredPrimary = -1;
        hoveredSecondary = -1;
        hoveredHand = 0;
        hoveredCrown = false;
        hoveredHackingLever = false;
        hoveredRepeaterPusher = false;
        hoveredTourbillon = false;
        hoveredMoonWindow = false;
        hoveredPowerDial = false;
        hoveredEmblemDial = false;
        hoveredResumeArc = false;
        hoveredProfile = false;
        hoveredLeave = false;
    }

    private void updateHoverState(int mx, int my, HorologiumTimeline.Frame frame,
                                  List<MenuEntrySpec> primaries, List<MenuEntrySpec> secondaries) {
        clearHoverState();
        float dScale = frame.discScale();
        float dTilt = frame.discTiltDeg();
        bezelPlane.setDisc(HorologiumProjection.DEPTH_BEZEL_HANDS, dScale, dTilt);
        subdialPlane.setDisc(HorologiumProjection.DEPTH_SUBDIALS, dScale, dTilt);
        bridgePlane.setDisc(HorologiumProjection.DEPTH_BRIDGE_TOURB, dScale, dTilt);

        // 1. 左弧 4 枚主铭翼
        for (int i = 0; i < primaries.size() && i < PRIMARY_CENTER_Y.length; i++) {
            float hov = watch.primaryHover(i);
            workPlane.set(HorologiumProjection.DEPTH_WINGS + hov * 24.0F, 1.0F, 0.0F,
                    frame.leftWingSlideX(i) + hov * 10.0F, -hov * 4.0F, true);
            float cx = primaryCenterX(i);
            float cy = PRIMARY_CENTER_Y[i];
            if (proj.containsBox(cx - PRIMARY_W * 0.5F, cy - PRIMARY_H * 0.5F, PRIMARY_W, PRIMARY_H, workPlane, mx, my)) {
                hoveredPrimary = i;
                return;
            }
        }

        // 2. 右弧 2 列无限滚动铭砖（仅视口内命中）
        clipPlane.setAt(HorologiumProjection.DEPTH_WINGS);
        float scTop = proj.projectY(1620.0F, RIGHT_VIEW_TOP - 8.0F, clipPlane);
        float scBot = proj.projectY(1620.0F, RIGHT_VIEW_BOTTOM + 8.0F, clipPlane);
        if (my >= scTop && my <= scBot) {
            for (int i = 0; i < secondaries.size(); i++) {
                float cy = secondaryTileCenterY(i);
                if (cy < RIGHT_VIEW_TOP - 30.0F || cy > RIGHT_VIEW_BOTTOM + 30.0F) continue;
                float hov = watch.secondaryHover(i);
                int col = i % 2;
                float x0 = secondaryRowLeftX(cy) + col * (TILE_W + TILE_COL_GAP);
                float y0 = cy - TILE_H * 0.5F;
                workPlane.set(HorologiumProjection.DEPTH_WINGS + hov * 22.0F, 1.0F, 0.0F,
                        frame.rightTileSlideX(i) - hov * 8.0F, -hov * 3.0F, true);
                if (proj.containsBox(x0, y0, TILE_W, TILE_H, workPlane, mx, my)) {
                    hoveredSecondary = i;
                    return;
                }
            }
        }

        // 3. 左下离开键 & 乘客战绩铭牌
        if (proj.containsBox(LEAVE_X, LEAVE_Y, LEAVE_SIZE, LEAVE_SIZE, clipPlane, mx, my)) {
            hoveredLeave = true;
            return;
        }
        if (proj.containsBox(PROFILE_X, PROFILE_Y, PROFILE_W, PROFILE_H, clipPlane, mx, my)) {
            hoveredProfile = true;
            return;
        }

        // 4. 6 点月牙合盖返回弧 & 12 点表冠 & 10:30 止秒拨杆 & 1:30 报时推栓
        if (proj.containsBox(RESUME_X - RESUME_W * 0.5F, RESUME_Y - RESUME_H * 0.5F, RESUME_W, RESUME_H, bezelPlane, mx, my)) {
            hoveredResumeArc = true;
            return;
        }
        if (proj.containsBox(CROWN_X - CROWN_W * 0.65F, CROWN_Y - CROWN_H * 0.65F, CROWN_W * 1.3F, CROWN_H * 1.3F, bezelPlane, mx, my)) {
            hoveredCrown = true;
            return;
        }
        float levRad = LEVER_ANG_DEG * Mth.DEG_TO_RAD;
        float levCx = CX + Mth.cos(levRad) * (OUTER_R + 22.0F);
        float levCy = CY + Mth.sin(levRad) * (OUTER_R + 22.0F);
        if (proj.containsCircle(levCx, levCy, 64.0F, bezelPlane, mx, my)) {
            hoveredHackingLever = true;
            return;
        }
        float pushRad = PUSHER_ANG_DEG * Mth.DEG_TO_RAD;
        float pushCx = CX + Mth.cos(pushRad) * (OUTER_R + 20.0F);
        float pushCy = CY + Mth.sin(pushRad) * (OUTER_R + 20.0F);
        if (proj.containsCircle(pushCx, pushCy, 62.0F, bezelPlane, mx, my)) {
            hoveredRepeaterPusher = true;
            return;
        }

        // 5. 表井内中央双轴陀飞轮 / 宝玑指针 / 三座子表盘
        if (proj.containsCircle(CX, CY, 114.0F, bridgePlane, mx, my)) {
            hoveredTourbillon = true;
            return;
        }
        if (hitProjectedHand(mx, my, bezelPlane, watch.minuteHandDeg(), 110.0F, 326.0F, 12.0F)) {
            hoveredHand = 1;
            return;
        }
        if (hitProjectedHand(mx, my, bezelPlane, watch.hourHandDeg(), 100.0F, 224.0F, 13.0F)) {
            hoveredHand = 2;
            return;
        }
        if (proj.containsBox(MOON_CX - MOON_W * 0.5F, MOON_CY - MOON_H * 0.5F, MOON_W, MOON_H, subdialPlane, mx, my)) {
            hoveredMoonWindow = true;
        } else if (proj.containsCircle(POWER_CX, POWER_CY, POWER_D * 0.5F, subdialPlane, mx, my)) {
            hoveredPowerDial = true;
        } else if (proj.containsCircle(EMBLEM_CX, EMBLEM_CY, EMBLEM_D * 0.5F, subdialPlane, mx, my)) {
            hoveredEmblemDial = true;
        }
    }

    private boolean hitProjectedHand(float mx, float my, Plane plane,
                                     float clockDeg, float minR, float maxR, float screenTol) {
        float rad = (clockDeg - 90.0F) * Mth.DEG_TO_RAD;
        float x0 = proj.projectX(CX + Mth.cos(rad) * minR, CY + Mth.sin(rad) * minR, plane);
        float y0 = proj.projectY(CX + Mth.cos(rad) * minR, CY + Mth.sin(rad) * minR, plane);
        float x1 = proj.projectX(CX + Mth.cos(rad) * maxR, CY + Mth.sin(rad) * maxR, plane);
        float y1 = proj.projectY(CX + Mth.cos(rad) * maxR, CY + Mth.sin(rad) * maxR, plane);
        float vx = x1 - x0, vy = y1 - y0;
        float lenSq = vx * vx + vy * vy;
        if (lenSq < 1.0F) return false;
        float t = Mth.clamp(((mx - x0) * vx + (my - y0) * vy) / lenSq, 0.0F, 1.0F);
        float dx = mx - (x0 + vx * t);
        float dy = my - (y0 + vy * t);
        return (dx * dx + dy * dy) <= screenTol * screenTol;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (timeline != null && timeline.isExiting()) {
            return true;
        }
        if (button == 1) {
            loupeHolding = true;
            playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.65F, 0.22F);
            return true;
        }
        if (button != 0) {
            return false;
        }

        List<MenuEntrySpec> primaries = LobbyMenuRegistry.primaryEntries();
        List<MenuEntrySpec> secondaries = LobbyMenuRegistry.secondaryEntries();
        proj.configure(width, height, watch.yawDeg(), watch.pitchDeg(), !CinemaUiBridge.motionEnabled());
        bezelPlane.setDisc(HorologiumProjection.DEPTH_BEZEL_HANDS, 1.0F, 0.0F);
        float centerSX = proj.projectX(CX, CY, bezelPlane);
        float centerSY = proj.projectY(CX, CY, bezelPlane);

        if (hoveredPrimary >= 0 && hoveredPrimary < primaries.size()) {
            MenuEntrySpec spec = primaries.get(hoveredPrimary);
            watch.burstSparks((float) mouseX, (float) mouseY, 14, itemAccent(spec.id()));
            activate(spec.id(), -1, (float) mouseX, (float) mouseY);
            return true;
        }
        if (hoveredSecondary >= 0 && hoveredSecondary < secondaries.size()) {
            MenuEntrySpec spec = secondaries.get(hoveredSecondary);
            if (!isSpecLocked(spec)) {
                watch.burstSparks((float) mouseX, (float) mouseY, 12, itemAccent(spec.id()));
            }
            activate(spec.id(), hoveredSecondary, (float) mouseX, (float) mouseY);
            return true;
        }
        if (hoveredProfile) {
            activate("player_stats", -1, (float) mouseX, (float) mouseY);
            return true;
        }
        if (hoveredResumeArc) {
            beginAnimatedClose();
            return true;
        }
        if (hoveredLeave) {
            beginAnimatedClose();
            return true;
        }
        if (hoveredCrown) {
            watch.beginCrownHold(mouseY);
            return true;
        }
        if (hoveredHackingLever) {
            watch.toggleChronostasis(centerSX, centerSY, soundSink);
            return true;
        }
        if (hoveredRepeaterPusher) {
            watch.pressRepeaterPusher(snapshot.readyCount(), snapshot.minPlayerCount(), soundSink);
            return true;
        }
        if (hoveredTourbillon) {
            watch.setOverclockHolding(true);
            playSound(TMMSounds.UI_RISER, 1.45F, 0.28F);
            return true;
        }
        if (hoveredHand > 0) {
            watch.beginHandDrag(hoveredHand == 2, centerSX, centerSY, mouseX, mouseY);
            playSound(SoundEvents.UI_BUTTON_CLICK.value(), 1.55F, 0.20F);
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        lastMouseX = (float) mouseX;
        lastMouseY = (float) mouseY;
        if (button == 1 && loupeHolding) return true;
        if (button == 0 && (timeline == null || !timeline.isExiting())) {
            if (watch.isCrownHolding()) {
                watch.dragCrown(mouseY, (float) mouseX, (float) mouseY, soundSink);
                return true;
            }
            if (watch.isHandDragging()) {
                proj.configure(width, height, watch.yawDeg(), watch.pitchDeg(), !CinemaUiBridge.motionEnabled());
                bezelPlane.setDisc(HorologiumProjection.DEPTH_BEZEL_HANDS, 1.0F, 0.0F);
                watch.dragHand(proj.projectX(CX, CY, bezelPlane), proj.projectY(CX, CY, bezelPlane),
                        mouseX, mouseY, soundSink);
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 1 && loupeHolding) {
            loupeHolding = false;
            return true;
        }
        if (button == 0) {
            if (watch.isCrownHolding()) {
                if (watch.endCrownHold()) {
                    activate("participation", -1, (float) mouseX, (float) mouseY);
                }
                return true;
            }
            if (watch.isHandDragging()) {
                watch.endHandDrag();
                return true;
            }
            if (watch.isOverclockHolding()) {
                watch.setOverclockHolding(false);
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if ((timeline == null || !timeline.isExiting()) && Math.abs(scrollY) > 0.01) {
            float maxScroll = maxRightScroll(LobbyMenuRegistry.secondaryEntries().size());
            if (maxScroll > 1.0F) {
                watch.scrollRightMatrix((float) (-scrollY * 124.0), maxScroll);
                return true;
            }
        }
        return false;
    }

    /** 100% 纯鼠标菜单：彻底移除所有键盘选择与点击，仅留 E / ESC 优雅收翼退场。 */
    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE || minecraft.options.keyInventory.matches(keyCode, scanCode)) {
            beginAnimatedClose();
            return true;
        }
        return false;
    }

    private void beginAnimatedClose() {
        if (timeline != null && timeline.isExiting()) return;
        LobbyLiveSyncBus.endSession();
        HorologiumTransition.clear();
        soundSink.onLidSnap(false);
        pendingExitAction = () -> minecraft.setScreen(null);
        if (timeline != null && CinemaUiBridge.motionEnabled()) {
            timeline.beginClose(System.currentTimeMillis());
        } else {
            minecraft.setScreen(null);
        }
    }

    private void beginAnimatedDetail(String entryId, Runnable openTarget) {
        if (timeline != null && timeline.isExiting()) return;
        LobbyLiveSyncBus.beginSession(this, entryId, snapshot);
        watch.surgeForDetailEnter();
        int accent = itemAccent(entryId);
        Runnable wrapped = () -> {
            HorologiumTransition.playIrisReveal(accent);
            openTarget.run();
        };
        pendingExitAction = wrapped;
        if (timeline != null && CinemaUiBridge.motionEnabled()) {
            timeline.beginEnterDetail(System.currentTimeMillis());
        } else {
            wrapped.run();
        }
    }

    @Override
    public void onClose() {
        beginAnimatedClose();
    }

    @Override
    public void removed() {
        loupeHolding = false;
        watch.resetInteraction();
        super.removed();
    }

    // ══════════════════════════════════════════════════════════════════
    // 全部 19 项大厅功能路由（原位开关 0 关屏 / 跳转走 340ms 穿屏推镜！）
    // ══════════════════════════════════════════════════════════════════

    private void activate(String id, int secIndex, float clickX, float clickY) {
        if (id == null) return;
        switch (id) {
            case "resume", "disconnect" -> beginAnimatedClose();
            case "participation" -> {
                boolean next = !effectiveParticipating();
                optimisticParticipating = next;
                optimisticUntilMs = System.currentTimeMillis() + 1800L;
                playSound(SoundEvents.LEVER_CLICK, next ? 1.18F : 0.78F, 0.65F);
                watch.burstSparks(clickX, clickY, 14, next ? SRETheme.GREEN : SRETheme.AMBER);
                if (minecraft.player != null) {
                    minecraft.player.connection.sendCommand("tmm:participate");
                }
            }
            case "role_cards" -> {
                playClick();
                beginAnimatedDetail("role_cards", () -> minecraft.setScreen(new RoleCardScreen(this)));
            }
            case "chronicle" -> {
                playClick();
                beginAnimatedDetail("chronicle", () -> minecraft.setScreen(
                        new org.agmas.noellesroles.game.apocalypse.client.ChronicleScreen(this)));
            }
            case "battle_pass" -> {
                playClick();
                beginAnimatedDetail("battle_pass", () -> minecraft.setScreen(
                        new io.wifi.starrailexpress.battlepass.client.BattlePassScreen(this)));
            }
            case "warehouse" -> {
                playClick();
                beginAnimatedDetail("warehouse", () -> minecraft.setScreen(new CS2WarehouseScreen(this)));
            }
            case "shop" -> {
                playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.48F, 0.35F);
                beginAnimatedDetail("shop", () -> minecraft.setScreen(new ShopScreen(this)));
            }
            case "lottery" -> {
                playClick();
                beginAnimatedDetail("lottery", this::openLottery);
            }
            case "accessories" -> {
                playClick();
                beginAnimatedDetail("accessories", () -> minecraft.setScreen(new SkinPreviewScreen(this)));
            }
            case "role_rate_up" -> {
                playClick();
                beginAnimatedDetail("role_rate_up", () -> minecraft.setScreen(
                        snapshot.operator() ? new RoleRateUpEditScreen(this) : new RoleRateUpViewScreen(this)));
            }
            case "mail" -> {
                playClick();
                beginAnimatedDetail("mail", () -> minecraft.setScreen(new MailboxScreen(this)));
            }
            case "events" -> {
                playClick();
                beginAnimatedDetail("events", () -> minecraft.setScreen(new EventScreen(this)));
            }
            case "announcements" -> {
                playClick();
                beginAnimatedDetail("announcements", () -> minecraft.setScreen(new AnnouncementScreen(this)));
            }
            case "role_introduce" -> {
                playClick();
                beginAnimatedDetail("role_introduce", () -> minecraft.setScreen(new RoleIntroduceScreen(this)));
            }
            case "map_rotation" -> {
                playClick();
                beginAnimatedDetail("map_rotation", () -> minecraft.setScreen(new MapRotationScreen(this)));
            }
            case "player_stats" -> {
                if (snapshot.playerUuid() != null) {
                    playClick();
                    beginAnimatedDetail("player_stats", () -> minecraft.setScreen(new PlayerStatsScreen(snapshot.playerUuid(), this)));
                }
            }
            case "client_options" -> {
                playClick();
                beginAnimatedDetail("client_options", () -> minecraft.setScreen(new ClientOptionsScreen(this)));
            }
            case "gameplay_tips" -> toggleGameplayTips();
            case "game_management" -> {
                if (snapshot.operator()) {
                    playClick();
                    beginAnimatedDetail("game_management", () -> minecraft.setScreen(new GameManagementScreen(this)));
                } else {
                    triggerLockedFeedback(secIndex, clickX, clickY);
                }
            }
            case "role_rotation" -> {
                if (snapshot.operator()) {
                    playClick();
                    beginAnimatedDetail("role_rotation", () -> minecraft.setScreen(new RoleRosterEditScreen(this)));
                } else {
                    triggerLockedFeedback(secIndex, clickX, clickY);
                }
            }
            default -> {
            }
        }
    }

    private void triggerLockedFeedback(int secIndex, float clickX, float clickY) {
        watch.triggerLockedJolt(secIndex, clickX, clickY);
        playSound(TMMSounds.ITEM_REVOLVER_CLICK, 0.80F, 0.55F);
        if (minecraft.player != null) {
            minecraft.player.displayClientMessage(Component.literal("需要管理权限才能打开该功能"), true);
        }
    }

    private void toggleGameplayTips() {
        SREClientConfig config = SREClientConfig.instance();
        if (config == null) return;
        config.gameplayTipsEnabled = !config.gameplayTipsEnabled;
        SREClientConfig.HANDLER.save();
        refreshSnapshot();
        playSound(SoundEvents.LEVER_CLICK, config.gameplayTipsEnabled ? 1.25F : 0.85F, 0.55F);
    }

    private void openLottery() {
        if (LotteryManager.getInstance().getLotteryPools().isEmpty()) {
            ClientPlayNetworking.send(new LootPoolsInfoCheckC2SPacket());
        }
        minecraft.setScreen(new LootInfoScreen(0, 0, 0, this));
    }

    private void requestShowcaseMap() {
        if (MapIntroClientCache.isEmpty() && !MapIntroClientCache.isRefreshPending()
                && minecraft.getConnection() != null) {
            MapIntroClientCache.beginRefresh(false);
            ClientPlayNetworking.send(new MapIntroRequestPayload(false));
        }
    }

    // ══════════════════════════════════════════════════════════════════
    // 元数据与防闪白绘图工具
    // ══════════════════════════════════════════════════════════════════

    private boolean isSpecLocked(MenuEntrySpec spec) {
        return spec.widgetKind() == EntryWidgetKind.ADMIN_LOCKED && !snapshot.operator();
    }

    private int itemAccent(String id) {
        return switch (id) {
            case "role_cards" -> snapshot.activeRoleCardIndex() >= 0 ? SRETheme.GREEN : SRETheme.GOLD;
            case "warehouse", "role_rate_up" -> SRETheme.GILT;
            case "shop", "events" -> SRETheme.AMBER;
            case "lottery", "disconnect" -> SRETheme.EMBER;
            case "accessories", "map_rotation", "player_stats" -> SRETheme.BLUE;
            case "mail" -> snapshot.unreadMailCount() > 0 ? SRETheme.SIGNAL : SRETheme.GOLD;
            case "gameplay_tips" -> snapshot.gameplayTipsEnabled() ? SRETheme.GREEN : SRETheme.MUTED;
            case "participation" -> effectiveParticipating() ? SRETheme.GREEN : SRETheme.AMBER;
            case "game_management", "role_rotation" -> snapshot.operator() ? SRETheme.EMBER : SRETheme.BRONZE;
            default -> SRETheme.GOLD;
        };
    }

    private String itemSubtitle(String id) {
        return switch (id) {
            case "role_cards" -> snapshot.activeRoleCardLabel();
            case "warehouse" -> "箱库、钥匙与典藏物品";
            case "shop" -> "头等列车票务商行";
            case "lottery" -> "午夜命运轮盘";
            case "accessories" -> "全套外观与武器图鉴";
            case "role_rate_up" -> snapshot.rateUpLabel();
            case "mail" -> snapshot.unreadMailCount() > 0 ? ("有 " + snapshot.unreadMailCount() + " 封未读来信") : "列车邮电收件箱";
            case "events" -> snapshot.activeEventCount() > 0 ? ("当前 " + snapshot.activeEventCount() + " 项活动开放中") : "查看限时巡游活动";
            case "announcements" -> "午夜特快最新号外";
            case "role_introduce" -> "查阅全阵营职业与词条说明";
            case "map_rotation" -> "热门路线 · " + snapshot.showcaseMapName();
            case "player_stats" -> "累计 " + snapshot.daysPlayed() + " 天 · 胜 " + snapshot.totalWins() + "/" + snapshot.totalGames() + " 局";
            case "client_options" -> "调整界面动效、性能与偏好设置";
            case "gameplay_tips" -> snapshot.gameplayTipsEnabled() ? "已开启局内操作提示" : "已关闭局内操作提示";
            case "game_management" -> "服务端房间与局势控制";
            case "role_rotation" -> "配置职业轮换名单";
            case "participation" -> effectiveParticipating() ? "已加入发车队列（可点表冠切换）" : "处于站台休整态（可点表冠加入）";
            case "chronicle" -> Component.translatable("message.noellesroles.apocalypse.chronicle.title").getString();
            case "disconnect" -> "收起主菜单返回大厅";
            default -> "";
        };
    }

    private void playClick() {
        playSound(SoundEvents.UI_BUTTON_CLICK.value(), 1.06F, 0.48F);
    }

    private void playSound(SoundEvent event, float pitch, float volume) {
        if (minecraft != null && event != null) {
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(event, pitch, volume));
        }
    }

    private void drawText(GuiGraphics g, String text, int x, int y, int argb) {
        if (text == null || text.isEmpty() || (argb >>> 24) < 6) return;
        g.drawString(font, text, x, y, argb, false);
    }

    private void plaqueText(GuiGraphics g, String text, float x, float y, float size, float maxWidth, int color, float alpha) {
        if (text == null || text.isEmpty() || alpha < 0.025F) return;
        float scale = proj.scale() * Math.min(size / 9F, maxWidth / Math.max(1, font.width(text)));
        var pose = g.pose();
        pose.pushPose();
        pose.translate(proj.projectX(x, y, workPlane), proj.projectY(x, y, workPlane), 0);
        pose.scale(scale, scale, 1);
        g.drawString(font, text, 0, 0, SRETheme.withAlpha(color, alpha), false);
        pose.popPose();
    }

    private void drawTextF(GuiGraphics g, String text, float x, float y, int argb) {
        if (text == null || text.isEmpty() || (argb >>> 24) < 6) return;
        g.pose().pushPose();
        g.pose().translate(x, y, 0.0F);
        g.drawString(font, text, 0, 0, argb, false);
        g.pose().popPose();
    }

    private void drawCenteredF(GuiGraphics g, String text, float cx, float y, int argb) {
        if (text == null || text.isEmpty() || (argb >>> 24) < 6) return;
        g.pose().pushPose();
        g.pose().translate(cx - font.width(text) * 0.5F, y, 0.0F);
        g.drawString(font, text, 0, 0, argb, false);
        g.pose().popPose();
    }

    private String clipText(String text, int maxWidth) {
        if (text == null || text.isEmpty() || maxWidth <= 4) return "";
        if (font.width(text) <= maxWidth) return text;
        int dotsW = font.width("..");
        if (maxWidth <= dotsW + 4) return font.plainSubstrByWidth(text, maxWidth);
        return font.plainSubstrByWidth(text, maxWidth - dotsW) + "..";
    }
}
