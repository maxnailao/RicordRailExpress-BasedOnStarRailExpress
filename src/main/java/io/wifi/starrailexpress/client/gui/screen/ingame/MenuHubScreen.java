package io.wifi.starrailexpress.client.gui.screen.ingame;

import com.mojang.blaze3d.vertex.BufferBuilder;
import io.wifi.starrailexpress.SREClientConfig;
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
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.lwjgl.glfw.GLFW;

import java.util.Locale;

/**
 * <b>午夜大复杂怀表 · Calibre RRE-1924 大厅主菜单</b>。
 *
 * <p>
 * 保持高奢杂志级「左表右弧」与 55%+ 呼吸感留白（清晰透出实时 3D 大厅），将整套菜单升级为
 * <b>100% 纯鼠标手搓把玩</b>的瑞士大复杂功能猎人怀表（键盘仅保留 {@code E} / {@code ESC} 关闭菜单）：
 * <ul>
 *     <li><b>3 点钟猎人怀表合页 × 双段曲柄连杆（2-Bone IK）</b>：开屏弹簧掀盖展开，右侧弧槽滑块铭牌通过实时弯折的
 *     双段黄铜折臂连杆与怀表齿圈真正咬合联动；无权限管理项自带可弹震回锁的黄铜安全锁盖；</li>
 *     <li><b>9 点钟三问报时滑栓与双音锤</b>：下拉或单击滑栓驱动高/低音双锤敲击烤蓝钢音簧报时并激起驻波星尘；</li>
 *     <li><b>手抓宝玑指针调时</b>：直接按住分针/时针拖转可正逆拨动时间与轮系，拨至 12:00 触发威斯敏斯特午夜出发钟声彩蛋，松手飞返归位；</li>
 *     <li><b>12 点表冠双重物理</b>：单击原位切换参战，按住上下搓动给发条上弦拉满动储并激起暖金满弦共鸣波；</li>
 *     <li><b>8 点烤蓝钢止秒拨片 & 手指按停齿轮刹车 & 中央陀飞轮 14× 超频</b>：全实体化纯鼠标机械手感；</li>
 *     <li><b>右键制表师黄铜寸镜</b>：平时零干扰隐身，按住右键浮现带微米准星的黄铜寸镜，检视任意表件铭文与玩法。</li>
 * </ul>
 * 与对局背包 {@link LimitedInventoryScreen} 严格分离。
 * </p>
 */
public final class MenuHubScreen extends Screen {

    private static final long SNAPSHOT_INTERVAL_MS = 500L;
    private static final String[] TAB_ROMANS = {"I", "II", "III", "IV"};
    private static final String[] TAB_SHORT = {"旅途", "邮电", "档案", "调度"};
    private static final String[] TAB_HEADLINES = {"I  ·  旅途核心", "II  ·  邮电与图鉴", "III  ·  档案与偏好", "IV  ·  列车长专线"};
    private static final String[] TAB_SUBTITLES = {"VOYAGE SALON", "DISPATCH & ATLAS", "DOSSIER & PREFS", "CONDUCTOR DECK"};

    private static final String[][] TAB_ITEMS = {
            {"role_cards", "warehouse", "shop", "lottery", "accessories", "role_rate_up"},
            {"mail", "events", "announcements", "role_introduce", "map_rotation"},
            {"player_stats", "yuren_tutorial", "client_options", "gameplay_tips"},
            {"game_management", "role_rotation", "participation", "disconnect"}
    };

    private static final String[] GEAR_NAMES = {
            "主发条大轮 · 24T 黄铜",
            "中心二轮 · 18T 玫瑰金",
            "传动过轮 · 12T 黄铜",
            "瞬跳秒轮 · 16T 烤蓝钢",
            "棘爪擒纵轮 · 15T 玫瑰金"
    };

    private final TourbillonWatchEngine watch = new TourbillonWatchEngine();
    private final FrameClock clock = new FrameClock();
    private final float[] rowHoverAnim = new float[6];

    private SalonLiveDataSnapshot snapshot;
    private long openedAtMs;
    private long lastSnapshotMs;
    private float timeSec;
    private float introAlpha;
    private boolean firstOpenDone;
    private boolean autoReminderDone;

    // 怀表与复杂机构几何
    private float watchCx, watchCy, watchR;
    private float crownCx, crownCy, crownW, crownH;
    private float hingeCx, hingeCy, hingeW, hingeH;
    private float slideCx, slideCy, slideW, slideH;
    private float leverCx, leverCy, leverW, leverH, leverHandleX, leverHandleY;
    private float moonCx, moonCy, moonW, moonH;
    private final int[] tabHitX = new int[4];
    private final int[] tabHitY = new int[4];
    private final int[] tabHitW = new int[4];
    private final int[] tabHitH = new int[4];

    // 右侧机械弧槽目录与底部锚点
    private int listBaseX, listTopY, listW, rowH, rowGap;
    private int profileX, profileY, profileW, profileH;
    private int resumeX, resumeY, resumeW, resumeH;
    private int leaveX, leaveY, leaveW, leaveH;

    // 纯鼠标悬停态
    private int hoveredTabBtn = -1;
    private int hoveredRow = -1;
    private int hoveredGearIndex = -1;
    private int hoveredHand = 0; // 0=无, 1=分针, 2=时针
    private boolean hoveredCrown;
    private boolean hoveredRepeaterSlide;
    private boolean hoveredHackingLever;
    private boolean hoveredMoonWindow;
    private boolean hoveredPowerGauge;
    private boolean hoveredHinge;
    private boolean hoveredCenterCage;
    private boolean hoveredBezelRing;
    private boolean hoveredProfile;
    private boolean prevHoveredProfile;
    private boolean hoveredResume;
    private boolean hoveredLeave;
    private float tipsKnob = 1.0F;

    // 右键「制表师黄铜寸镜」状态
    private boolean loupeHolding;
    private float loupeAlpha;
    private float lastMouseX, lastMouseY;

    @Nullable
    private Boolean optimisticParticipating;
    private long optimisticUntilMs;

    private final TourbillonWatchEngine.HorologySoundSink soundSink = new TourbillonWatchEngine.HorologySoundSink() {
        @Override
        public void onDetentClick(int tabIndex) {
            playSound(SoundEvents.UI_BUTTON_CLICK.value(), 1.32F + tabIndex * 0.08F, 0.34F);
        }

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
            playSound(bell, Mth.clamp(pitch, 0.5F, 2.0F), highHammer ? 0.42F : 0.48F);
        }

        @Override
        public void onHandRatchet(boolean forward) {
            playSound(SoundEvents.NOTE_BLOCK_IRON_XYLOPHONE.value(), forward ? 1.72F : 1.44F, 0.14F);
        }

        @Override
        public void onGearBrakeTick(float tension) {
            playSound(SoundEvents.UI_BUTTON_CLICK.value(), 0.72F + tension * 0.35F, 0.15F);
        }

        @Override
        public void onGearBrakeRelease(float tension) {
            playSound(SoundEvents.CHAIN_HIT, 1.38F + tension * 0.35F, 0.34F);
        }

        @Override
        public void onRowHoverTick() {
            playSound(SoundEvents.NOTE_BLOCK_IRON_XYLOPHONE.value(), 1.62F, 0.10F);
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
        if (openedAtMs == 0L) {
            openedAtMs = System.currentTimeMillis();
        }
        requestShowcaseMap();
        refreshSnapshot();
        tipsKnob = snapshot.gameplayTipsEnabled() ? 1.0F : 0.0F;
        computeLayout();
        if (!firstOpenDone) {
            firstOpenDone = true;
            watch.onOpen(CinemaUiBridge.motionEnabled(), soundSink);
        } else {
            watch.resetInteraction();
        }
    }

    private void computeLayout() {
        // 左侧瑞士大复杂怀表黄金定位（为 9 点三问滑栓、8 点止秒拨片与 3 点合页留出充足呼吸空间）
        watchR = Mth.clamp(Math.min(width * 0.190F, height * 0.295F), 64.0F, 138.0F);
        watchCx = Mth.clamp(width * 0.268F, watchR + 30.0F, width * 0.315F);
        watchCy = height * 0.50F;

        // 12 点钟表冠
        crownW = Mth.clamp(watchR * 0.42F, 30.0F, 52.0F);
        crownH = crownW * (92.0F / 108.0F);
        crownCx = watchCx;
        crownCy = watchCy - watchR - crownH * 0.27F;

        // 3 点钟猎人怀表合页铰链
        hingeW = Mth.clamp(watchR * 0.24F, 18.0F, 30.0F);
        hingeH = hingeW * (74.0F / 42.0F);
        hingeCx = watchCx + watchR * 0.99F;
        hingeCy = watchCy;

        // 9 点钟三问报时推杆滑栓
        slideW = Mth.clamp(watchR * 0.21F, 15.0F, 26.0F);
        slideH = slideW * (84.0F / 34.0F);
        slideCx = watchCx - watchR - slideW * 0.26F;
        slideCy = watchCy - watchR * 0.06F;

        // 8 点钟烤蓝钢止秒拨片（枢轴位于 146° 表壳外沿，外柄伸向 8 点外下方）
        leverW = Mth.clamp(watchR * 0.45F, 32.0F, 54.0F);
        leverH = leverW * (34.0F / 64.0F);
        float leverRad = 146.0F * Mth.DEG_TO_RAD;
        leverCx = watchCx + Mth.cos(leverRad) * (watchR * 0.94F);
        leverCy = watchCy + Mth.sin(leverRad) * (watchR * 0.94F);
        leverHandleX = leverCx + Mth.cos(leverRad) * (leverW * 0.34F);
        leverHandleY = leverCy + Mth.sin(leverRad) * (leverW * 0.34F);

        // 12 点下方内弧 · 午夜月相星象窗
        moonW = watchR * 0.62F;
        moonH = moonW * (58.0F / 104.0F);
        moonCx = watchCx;
        moonCy = watchCy - watchR * 0.44F;

        // 4 枚外圈弧形罗马档位标（顺怀表右侧外沿排开，避开 3 点合页中心）
        float labelDist = watchR + Mth.clamp(watchR * 0.24F, 22.0F, 32.0F);
        for (int i = 0; i < TourbillonWatchEngine.TAB_COUNT; i++) {
            float rad = TourbillonWatchEngine.TAB_ANGLES_DEG[i] * Mth.DEG_TO_RAD;
            int w = 44;
            int h = 16;
            tabHitX[i] = Math.round(watchCx + Mth.cos(rad) * labelDist) - w / 2;
            tabHitY[i] = Math.round(watchCy + Mth.sin(rad) * labelDist) - h / 2;
            tabHitW[i] = w;
            tabHitH[i] = h;
        }

        // 右侧表盖内侧 · 机械弧槽目录（确保不压住外圈罗马标和红宝石未读点）
        int preferredGap = Mth.clamp(Math.round(width * 0.115F), 68, 126);
        int safeLeft = Math.round(watchCx + labelDist + 34.0F);
        listBaseX = Math.max(Math.round(watchCx + watchR + preferredGap), safeLeft);
        int rightMargin = Mth.clamp(Math.round(width * 0.042F), 14, 56);
        listW = Math.max(148, Math.min(340, width - listBaseX - rightMargin));
        int headerY = Math.max(36, Math.round(height * 0.155F));
        listTopY = headerY + 26;
        int listBottomLimit = height - 48;
        int availH = Math.max(148, listBottomLimit - listTopY);
        rowGap = Mth.clamp(Math.round(availH * 0.025F), 4, 8);
        rowH = Mth.clamp((availH - rowGap * 5) / 6, 26, 44);

        // 左下角黄铜表链吊坠旅客铭牌（点击直达战绩）
        profileX = Math.max(14, Math.round(width * 0.032F));
        profileH = 26;
        profileY = height - profileH - 10;
        profileW = Mth.clamp(Math.round(width * 0.29F), 146, 236);

        // 右下角月牙合盖弹扣 + 红漆离开拨栓
        resumeH = 24;
        resumeY = height - resumeH - 10;
        leaveW = Mth.clamp(Math.round(listW * 0.26F), 52, 74);
        resumeW = Mth.clamp(listW - leaveW - 8, 102, 224);
        resumeX = listBaseX;
        leaveX = resumeX + resumeW + 8;
        leaveY = resumeY;
        leaveH = resumeH;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** 严格覆写空实现：绝不触发原版糊屏，让镂空怀表与留白清晰透出实时 3D 大厅。 */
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

        // 活体三问轻敲提醒：有未读邮件，或发车/投票进入最后 10 秒倒计时时自动轻敲一声
        if (!autoReminderDone && timeSec > 0.45F) {
            boolean urgentCountdown = (snapshot.mapVotingActive() && snapshot.mapVotingSeconds() <= 10)
                    || (snapshot.autoStartActive() && snapshot.autoStartSeconds() > 0 && snapshot.autoStartSeconds() <= 10);
            if (snapshot.unreadMailCount() > 0 || urgentCountdown) {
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

    // ══════════════════════════════════════════════════════════════════
    // 主渲染管线
    // ══════════════════════════════════════════════════════════════════

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        float dt = clock.tick();
        timeSec += dt;
        lastMouseX = mouseX;
        lastMouseY = mouseY;

        boolean motion = CinemaUiBridge.motionEnabled();
        introAlpha = motion
                ? SRETheme.easeOutCubic(Mth.clamp((System.currentTimeMillis() - openedAtMs) / 260.0F, 0.0F, 1.0F))
                : 1.0F;

        updateHoverState(mouseX, mouseY);
        watch.notifyRowHover(hoveredRow, soundSink);

        if (hoveredProfile && !prevHoveredProfile) {
            watch.impulseFob(26.0F);
        }
        prevHoveredProfile = hoveredProfile;

        float readyRatio = snapshot.minPlayerCount() <= 0
                ? 1.0F
                : Mth.clamp(snapshot.readyCount() / (float) Math.max(1, snapshot.minPlayerCount()), 0.0F, 1.0F);
        watch.update(dt, effectiveParticipating(), readyRatio, watchCx, watchCy, watchR, motion, soundSink);

        int count = currentTabItems().length;
        for (int i = 0; i < 6; i++) {
            float target = (i < count && i == hoveredRow) ? 1.0F : 0.0F;
            rowHoverAnim[i] = motion ? SRETheme.approach(rowHoverAnim[i], target, dt, 16.0F) : target;
        }
        tipsKnob = motion ? SRETheme.approach(tipsKnob, snapshot.gameplayTipsEnabled() ? 1.0F : 0.0F, dt, 18.0F)
                : (snapshot.gameplayTipsEnabled() ? 1.0F : 0.0F);
        loupeAlpha = motion ? SRETheme.approach(loupeAlpha, loupeHolding ? 1.0F : 0.0F, dt, 18.0F)
                : (loupeHolding ? 1.0F : 0.0F);

        // 计算双段黄铜曲柄连杆端点追踪目标
        updateLinkageTarget(dt, motion);

        // 1. 月夜柔暗角底幕（清晰透出实时 3D 大厅）
        renderAtmosphere(g);

        // 2. 顶部极简车站铭丝
        renderTopStationWhisper(g);

        // 3. 左侧主角：瑞士大复杂镂空黄铜大怀表（齿轮、月相窗、动储表、三问滑栓与双音锤、止秒拨片、可手拨指针、合页）
        renderGrandComplicationWatch(g);

        // 4. 右侧表盖内侧 · 机械弧槽铭牌架 & 顶层咬合双段黄铜曲柄连杆（2-Bone IK）
        renderMechanicalRackList(g);
        renderArticulatedLinkage(g);

        // 5. 底部表链吊坠与月牙合盖弹扣
        renderBottomHardware(g);

        // 6. 时间超频电弧、满弦共鸣波、时停光波与音簧星尘
        renderTemporalFx(g);

        // 7. 右键「制表师黄铜寸镜」检视层（平时 0 干扰隐藏）
        if (loupeAlpha > 0.02F) {
            renderWatchmakerLoupe(g);
        }
    }

    private void updateLinkageTarget(float dt, boolean motion) {
        String[] items = currentTabItems();
        int startY = listStartY(items.length);
        float restX = hingeCx + hingeW * 0.56F;
        float restY = hingeCy;
        if (hoveredRow >= 0 && hoveredRow < items.length) {
            int ry = startY + hoveredRow * (rowH + rowGap);
            float openShift = (1.0F - Mth.clamp(watch.lidOpen(), 0.0F, 1.0F)) * 32.0F;
            float rx = rowLeftX(ry + rowH / 2) + rowHoverAnim[hoveredRow] * 10.0F - openShift;
            watch.updateLinkage(dt, true, rx - 2.0F, ry + rowH * 0.5F, restX, restY, motion);
        } else {
            watch.updateLinkage(dt, false, restX, restY, restX, restY, motion);
        }
    }

    // ══════════════════════════════════════════════════════════════════
    // 1. 高级月夜柔暗角底幕
    // ══════════════════════════════════════════════════════════════════

    private void renderAtmosphere(GuiGraphics g) {
        BufferBuilder bg = CinemaUiBridge.beginQuads(g);
        Matrix4f m = g.pose().last().pose();
        int leftTint = SRETheme.withAlpha(0xFF090B14, 0.42F * introAlpha);
        int rightTint = SRETheme.withAlpha(0xFF0A0912, 0.70F * introAlpha);
        CinemaUiBridge.putHGradient(bg, m, 0, 0, width, height, leftTint, rightTint);
        CinemaUiBridge.finishBatch(bg, false);
        CinemaUiBridge.drawCinemaVignette(g, width, height, 0.66F * introAlpha);

        if (watch.freezeBlend() > 0.01F) {
            g.fill(0, 0, width, height, SRETheme.withAlpha(0xFF1A355C, 0.16F * watch.freezeBlend() * introAlpha));
        }
    }

    // ══════════════════════════════════════════════════════════════════
    // 2. 顶部极简车站铭丝（状态核心已融入表盘月相与动储窗）
    // ══════════════════════════════════════════════════════════════════

    private void renderTopStationWhisper(GuiGraphics g) {
        int y = 10;
        int leftX = profileX;
        CinemaUiBridge.drawDiamond(g, leftX + 4, y + 4, 3, SRETheme.withAlpha(SRETheme.GILT, introAlpha));
        drawText(g, "CALIBRE RRE-1924", leftX + 12, y, SRETheme.withAlpha(SRETheme.GILT, 0.90F * introAlpha));

        String route = "路线: " + snapshot.showcaseMapName()
                + "  |  候车 " + snapshot.readyCount() + "/" + snapshot.participatingCount()
                + "  |  " + snapshot.connectionText();
        int maxW = Math.max(80, width - (leftX + 135) - 16);
        String clipped = clipText(route, maxW);
        drawText(g, clipped, width - font.width(clipped) - 16, y,
                SRETheme.withAlpha(SRETheme.IVORY, 0.78F * introAlpha));

        BufferBuilder line = CinemaUiBridge.beginQuads(g);
        Matrix4f m = g.pose().last().pose();
        int goldMid = SRETheme.withAlpha(SRETheme.GOLD_DIM, 0.44F * introAlpha);
        int goldZero = SRETheme.withAlpha(SRETheme.GOLD_DIM, 0.0F);
        CinemaUiBridge.putHGradient(line, m, leftX, y + 12, width * 0.50F, y + 13, goldZero, goldMid);
        CinemaUiBridge.putHGradient(line, m, width * 0.50F, y + 12, width - 16, y + 13, goldMid, goldZero);
        CinemaUiBridge.finishBatch(line, false);
    }

    // ══════════════════════════════════════════════════════════════════
    // 3. 双段黄铜曲柄连杆（2-Bone Analytic IK）& 表盖机械弧槽目录
    // ══════════════════════════════════════════════════════════════════

    /** 绘制实时弯折的双段黄铜折臂连杆，真正将怀表游标与右侧滑块铭牌机械铰接。 */
    private void renderArticulatedLinkage(GuiGraphics g) {
        float open = Mth.clamp(watch.lidOpen(), 0.0F, 1.0F);
        if (open < 0.15F) return;

        float selRad = watch.selectorDeg() * Mth.DEG_TO_RAD;
        float ax = watchCx + Mth.cos(selRad) * (watchR * 1.03F);
        float ay = watchCy + Mth.sin(selRad) * (watchR * 1.03F);
        float bx = watch.linkTargetX();
        float by = watch.linkTargetY();
        float dx = bx - ax;
        float dy = by - ay;
        float dist = Math.max(8.0F, Mth.sqrt(dx * dx + dy * dy));

        // 2-Bone IK：两臂等长略大于半距，保证肘关节始终优雅折曲且随距离自然张合
        float armLen = Math.max(dist * 0.56F, 22.0F);
        float halfDist = dist * 0.5F;
        float elbowOffset = Mth.sqrt(Math.max(12.0F, armLen * armLen - halfDist * halfDist));
        float nx = -dy / dist;
        float ny = dx / dist;
        // 统一朝向画上方轻微拱起，避免跨过水平中线时肘部突变翻转
        if (ny > 0.0F) {
            nx = -nx;
            ny = -ny;
        }
        float ex = (ax + bx) * 0.5F + nx * elbowOffset;
        float ey = (ay + by) * 0.5F + ny * elbowOffset;

        float engage = watch.linkEngageBlend();
        float alpha = (0.34F + engage * 0.62F) * introAlpha * open;
        int accent = (hoveredRow >= 0 && hoveredRow < currentTabItems().length)
                ? itemAccent(currentTabItems()[hoveredRow])
                : SRETheme.GOLD;

        BufferBuilder buf = CinemaUiBridge.beginQuads(g);
        Matrix4f m = g.pose().last().pose();
        int darkCore = SRETheme.withAlpha(0xFF1A141E, alpha * 0.85F);
        int brassOuter = SRETheme.withAlpha(SRETheme.blendColors(SRETheme.GOLD, accent, engage * 0.35F), alpha);
        int specHi = SRETheme.withAlpha(0xFFFFF4CE, alpha * (0.55F + engage * 0.45F));

        // 臂 1 (A -> E) 与臂 2 (E -> B)：双层镂空金属杆质感
        CinemaUiBridge.putStrokeSegment(buf, m, ax, ay, ex, ey, 3.8F, brassOuter);
        CinemaUiBridge.putStrokeSegment(buf, m, ax, ay, ex, ey, 1.5F, darkCore);
        CinemaUiBridge.putStrokeSegment(buf, m, ex, ey, bx, by, 3.4F, brassOuter);
        CinemaUiBridge.putStrokeSegment(buf, m, ex, ey, bx, by, 1.3F, darkCore);

        // 三枚铰接关节（表圈端 A、肘关节 E、铭牌端 B）
        CinemaUiBridge.putDiamond(buf, m, ax, ay, 4.2F, brassOuter);
        CinemaUiBridge.putDiamond(buf, m, ex, ey, 4.6F, brassOuter);
        CinemaUiBridge.putDiamond(buf, m, ex, ey, 2.2F, specHi);
        CinemaUiBridge.putDiamond(buf, m, bx, by, 3.8F + engage * 1.2F, specHi);
        CinemaUiBridge.finishBatch(buf, false);

        // 悬停咬合时的微弱鎏金光泽（Additive）
        if (engage > 0.08F) {
            BufferBuilder glow = CinemaUiBridge.beginQuads(g);
            CinemaUiBridge.putStrokeSegment(glow, m, ax, ay, ex, ey, 1.4F,
                    SRETheme.withAlpha(accent, 0.36F * engage * introAlpha));
            CinemaUiBridge.putStrokeSegment(glow, m, ex, ey, bx, by, 1.4F,
                    SRETheme.withAlpha(accent, 0.42F * engage * introAlpha));
            CinemaUiBridge.finishBatch(glow, true);
        }
    }

    /** 绘制从 3 点钟合页展开的「表盖内侧 · 机械弧槽铭牌架」。 */
    private void renderMechanicalRackList(GuiGraphics g) {
        int tab = watch.activeTab();
        String[] items = TAB_ITEMS[tab];
        float lidOpen = Mth.clamp(watch.lidOpen(), 0.0F, 1.05F);
        float lidSlide = (1.0F - Mth.clamp(lidOpen, 0.0F, 1.0F)) * 42.0F;
        float rackAlpha = introAlpha * Mth.clamp(lidOpen * 1.25F, 0.0F, 1.0F);
        if (rackAlpha <= 0.02F) return;

        int headerY = listTopY - 24;
        int headerX = listBaseX - Math.round(lidSlide * 0.7F);

        // 表盖内侧左侧一道纤细的弧形黄铜滑槽脊梁（呼应怀表圆弧，右边开放留白）
        int startY = listStartY(items.length);
        int endY = startY + items.length * rowH + Math.max(0, items.length - 1) * rowGap;
        BufferBuilder rail = CinemaUiBridge.beginQuads(g);
        Matrix4f m = g.pose().last().pose();
        int segs = 16;
        float prevX = 0, prevY = 0;
        for (int s = 0; s <= segs; s++) {
            float t = s / (float) segs;
            float py = Mth.lerp(t, startY - 8.0F, endY + 8.0F);
            float px = rowLeftX(Math.round(py)) - 7.0F - lidSlide;
            if (s > 0) {
                float edgeFade = Mth.sin(t * Mth.PI);
                CinemaUiBridge.putStrokeSegment(rail, m, prevX, prevY, px, py, 1.6F,
                        SRETheme.withAlpha(SRETheme.GOLD, (0.20F + edgeFade * 0.48F) * rackAlpha));
            }
            prevX = px;
            prevY = py;
        }
        // 顶部档位标题渐隐分隔丝线
        CinemaUiBridge.putHGradient(rail, m, headerX, headerY + 13, headerX + listW, headerY + 14,
                SRETheme.withAlpha(SRETheme.GOLD, 0.72F * rackAlpha), SRETheme.withAlpha(SRETheme.GOLD, 0.0F));
        CinemaUiBridge.finishBatch(rail, false);

        // 档位主标与英文副标
        drawText(g, TAB_HEADLINES[tab], headerX, headerY, SRETheme.withAlpha(SRETheme.GILT, rackAlpha));
        String sub = TAB_SUBTITLES[tab];
        if (listW >= 220) {
            drawText(g, sub, headerX + listW - font.width(sub), headerY + 1,
                    SRETheme.withAlpha(SRETheme.MUTED, 0.64F * rackAlpha));
        }

        float swap = watch.listSwapProgress();
        for (int i = 0; i < items.length; i++) {
            String id = items[i];
            float itemT = Mth.clamp((swap - i * 0.08F) / 0.50F, 0.0F, 1.0F);
            float ease = SRETheme.easeOutBack(itemT);
            float alpha = rackAlpha * Mth.clamp(itemT * 1.4F, 0.0F, 1.0F);
            if (alpha <= 0.02F) continue;

            int ry = startY + i * (rowH + rowGap);
            float hov = rowHoverAnim[i];
            float jolt = watch.rowLockJolt(i);
            float joltX = jolt > 0.01F ? Mth.sin(timeSec * 92.0F) * jolt * 4.5F : 0.0F;
            int rx = rowLeftX(ry + rowH / 2)
                    + Math.round((1.0F - ease) * 20.0F + hov * 10.0F - lidSlide + joltX);
            int rw = Math.max(120, listBaseX + listW - rx + Math.round(hov * 6.0F));
            boolean locked = isLockedAdmin(id);
            int accent = itemAccent(id);

            // 铭牌滑块主体（左端铜槽铆钉头 + 右侧通透丝绒渐隐底带）
            BufferBuilder strip = CinemaUiBridge.beginQuads(g);
            int leftBg = hov > 0.05F
                    ? SRETheme.withAlpha(SRETheme.blendColors(0xFF211A27, accent, 0.24F * hov), (0.72F + hov * 0.18F) * alpha)
                    : SRETheme.withAlpha(0xFF15121D, 0.56F * alpha);
            int rightBg = SRETheme.withAlpha(0xFF121018, 0.06F * alpha);
            CinemaUiBridge.putHGradient(strip, m, rx, ry, rx + rw, ry + rowH, leftBg, rightBg);

            // 左端机械黄铜滑块榫头（连杆咬合位）
            int tabCol = SRETheme.withAlpha(locked ? SRETheme.BRONZE : (hov > 0.2F ? SRETheme.GILT : accent), alpha);
            CinemaUiBridge.putRect(strip, m, rx - 3, ry + 3, rx + 2, ry + rowH - 3, tabCol);

            // 上下极细渐隐金属轨道丝线
            int topLine = SRETheme.withAlpha(SRETheme.GOLD_DIM, (0.18F + hov * 0.35F) * alpha);
            int botLine = SRETheme.withAlpha(hov > 0.25F ? accent : SRETheme.BORDER, (0.38F + hov * 0.54F) * alpha);
            CinemaUiBridge.putHGradient(strip, m, rx, ry, rx + rw * 0.72F, ry + 1, topLine, SRETheme.withAlpha(topLine, 0.0F));
            CinemaUiBridge.putHGradient(strip, m, rx, ry + rowH - 1, rx + rw, ry + rowH, botLine, SRETheme.withAlpha(botLine, 0.0F));
            CinemaUiBridge.finishBatch(strip, false);

            // 左侧铆钉钻石孔
            CinemaUiBridge.drawDiamond(g, rx + 9, ry + rowH / 2, hov > 0.35F ? 4 : 3,
                    SRETheme.withAlpha(locked ? SRETheme.BRONZE : (hov > 0.25F ? 0xFFFFF5D0 : accent), alpha));

            // 右侧专属机械微件
            int rightReserve = renderItemRightWidget(g, id, rx, ry, rw, rowH, hov, alpha);

            // 主副标题
            int titleX = rx + 20;
            int maxTitleW = Math.max(40, rw - 26 - rightReserve);
            String title = clipText(itemTitle(id), maxTitleW);
            int titleCol = locked ? SRETheme.MUTED : (hov > 0.25F ? 0xFFFFF7DC : SRETheme.IVORY);
            int titleY = rowH >= 34 ? (ry + 6) : (ry + (rowH - font.lineHeight) / 2 + 1);
            drawText(g, title, titleX, titleY, SRETheme.withAlpha(titleCol, alpha));

            if (rowH >= 34) {
                String desc = itemSubtitle(id);
                if (!desc.isEmpty()) {
                    drawText(g, clipText(desc, maxTitleW), titleX, titleY + 12,
                            SRETheme.withAlpha(hov > 0.3F ? SRETheme.GILT : SRETheme.MUTED, 0.86F * alpha));
                }
            }

            // 无管理权限时：在铭牌上覆绘精雕黄铜镂空安全锁盖（点击时剧烈弹震回锁！）
            if (locked) {
                int grilleW = Math.min(rw - 4, 152);
                int grilleX = rx + rw - grilleW - 2;
                int tint = jolt > 0.05F
                        ? SRETheme.withAlpha(SRETheme.blendColors(0xFFFFFFFF, 0xFFFF9898, jolt), 0.92F * alpha)
                        : SRETheme.withAlpha(0xFFFFFFFF, (0.72F + hov * 0.20F) * alpha);
                SalonSculptAssets.draw(g, Art.SAFETY_GRILLE, grilleX, ry + 2, grilleW, rowH - 4, tint);
            }
        }
    }

    private int renderItemRightWidget(GuiGraphics g, String id, int rx, int ry, int rw, int rh,
                                      float hov, float alpha) {
        if ("role_rate_up".equals(id)) {
            ResourceLocation sprite = snapshot.rateUpRoleId() != null
                    ? RoleFlagRenderer.resolveRoleSpriteById(snapshot.rateUpRoleId())
                    : RoleFlagRenderer.resolveRoleSprite(null);
            float sway = hov * Mth.sin(timeSec * 9.0F) * 2.2F;
            RoleFlagRenderer.drawMiniCrestFlag(g, sprite, rx + rw - 16 + sway, ry + rh * 0.5F,
                    snapshot.hasRateUp() ? SRETheme.GILT : SRETheme.GOLD, alpha);
            return 34;
        }
        if ("role_cards".equals(id) && snapshot.activeRoleCardIndex() >= 0) {
            CinemaSculptAssets.draw(g, CinemaSculptAssets.Art.WAX_SEAL_GOLD,
                    rx + rw - 22, ry + (rh - 16) / 2, 16, 16, SRETheme.withAlpha(0xFFFFFFFF, alpha));
            return 28;
        }
        if ("mail".equals(id)) {
            int badge = snapshot.unreadMailCount() > 0 ? snapshot.unreadMailCount() : snapshot.claimableMailCount();
            if (badge > 0) {
                // 瑞士跳字日历式红漆计数窗
                String txt = badge > 99 ? "99+" : (badge + " 未读");
                int bw = font.width(txt) + 12;
                int bx = rx + rw - bw - 6;
                int by = ry + (rh - 14) / 2;
                UiSurface.roundRect(g, bx, by, bx + bw, by + 14, 3, SRETheme.withAlpha(SRETheme.SIGNAL, alpha));
                UiSurface.roundBorder(g, bx, by, bx + bw, by + 14, 3, 1, SRETheme.withAlpha(SRETheme.GILT, 0.85F * alpha));
                drawText(g, txt, bx + 6, by + 3, SRETheme.withAlpha(0xFFFFFFFF, alpha));
                return bw + 14;
            }
            return 8;
        }
        if ("events".equals(id) && snapshot.activeEventCount() > 0) {
            String txt = snapshot.activeEventCount() + " 进行中";
            int bw = font.width(txt) + 10;
            int bx = rx + rw - bw - 6;
            int by = ry + (rh - 13) / 2;
            UiSurface.roundRect(g, bx, by, bx + bw, by + 13, 3, SRETheme.withAlpha(SRETheme.GOLD, 0.88F * alpha));
            drawText(g, txt, bx + 5, by + 3, SRETheme.withAlpha(SRETheme.OBSIDIAN_DEEP, alpha));
            return bw + 12;
        }
        if ("gameplay_tips".equals(id)) {
            int sw = 26, sh = 12;
            UiSurface.switchTrack(g, rx + rw - sw - 8, ry + (rh - sh) / 2, sw, sh,
                    snapshot.gameplayTipsEnabled(), tipsKnob, hov > 0.3F);
            return sw + 16;
        }
        if ("participation".equals(id)) {
            boolean p = effectiveParticipating();
            String txt = p ? "满弦" : "卸弦";
            int col = p ? SRETheme.GREEN : SRETheme.AMBER;
            int bw = font.width(txt) + 10;
            int bx = rx + rw - bw - 6;
            int by = ry + (rh - 13) / 2;
            UiSurface.roundBorder(g, bx, by, bx + bw, by + 13, 3, 1, SRETheme.withAlpha(col, 0.88F * alpha));
            drawText(g, txt, bx + 5, by + 3, SRETheme.withAlpha(col, alpha));
            return bw + 12;
        }
        if (isLockedAdmin(id)) {
            return 34;
        }
        if (hov > 0.15F) {
            drawText(g, ">", rx + rw - 12, ry + (rh - font.lineHeight) / 2 + 1,
                    SRETheme.withAlpha(SRETheme.GILT, hov * alpha));
        }
        return 18;
    }

    private int listStartY(int itemCount) {
        int totalH = itemCount * rowH + Math.max(0, itemCount - 1) * rowGap;
        int availH = (height - 48) - listTopY;
        return listTopY + Math.max(0, (availH - totalH) / 3);
    }

    private int rowLeftX(int rowCenterY) {
        float dy = (rowCenterY - watchCy) / Math.max(40.0F, watchR * 1.45F);
        float curve = Mth.clamp(dy * dy, 0.0F, 1.0F) * Math.min(20.0F, width * 0.022F);
        return listBaseX - Math.round(curve);
    }

    // ══════════════════════════════════════════════════════════════════
    // 4. 左侧主角：瑞士大复杂功能镂空黄铜大怀表
    // ══════════════════════════════════════════════════════════════════

    private void renderGrandComplicationWatch(GuiGraphics g) {
        float trem = watch.watchTremor() * 1.7F;
        float tx = trem > 0.04F ? Mth.sin(timeSec * 86.0F) * trem : 0.0F;
        float ty = trem > 0.04F ? Mth.cos(timeSec * 98.0F) * trem * 0.7F : 0.0F;
        float cx = watchCx + tx;
        float cy = watchCy + ty;
        float r = watchR;
        boolean participating = effectiveParticipating();
        int stateColor = watch.isTimeFrozen() ? 0xFF8EC8FF : (participating ? SRETheme.GREEN : SRETheme.AMBER);
        int white = SRETheme.withAlpha(0xFFFFFFFF, introAlpha);

        // 背后柔和氛围光晕
        CinemaUiBridge.fillRadialGlow(g, cx, cy, r * 1.32F, r * 1.32F,
                SRETheme.withAlpha(stateColor, (0.14F + watch.overclockBlend() * 0.18F + watch.windingReserve() * 0.08F) * introAlpha),
                SRETheme.withAlpha(stateColor, 0.0F), true);

        // === 外壳附着机构：12点表冠 / 9点三问滑栓 / 8点止秒拨片 / 3点合页 ===

        // 12 点钟滚花表冠（单击切参战 / 按住上下搓动上发条）
        float crownY = crownCy + watch.crownPress() * 4.2F + ty;
        if (hoveredCrown || watch.isCrownHolding() || watch.crownGlow() > 0.35F) {
            CinemaUiBridge.fillRadialGlow(g, cx, crownY, crownW * 0.84F, crownH * 0.76F,
                    SRETheme.withAlpha(stateColor, (hoveredCrown || watch.isCrownHolding() ? 0.48F : 0.22F) * introAlpha),
                    SRETheme.withAlpha(stateColor, 0.0F), true);
        }
        SalonSculptAssets.draw(g, Art.WATCH_CROWN,
                Math.round(cx - crownW * 0.5F), Math.round(crownY - crownH * 0.5F),
                Math.round(crownW), Math.round(crownH), white);

        // 表冠旁极简无框参战状态标
        String crownTag = watch.isTimeFrozen() ? "止秒定格"
                : (watch.isCrownHolding() && watch.windingReserve() > 0.05F
                ? ("上弦 " + Math.round(watch.windingReserve() * 100.0F) + "%")
                : (participating ? "满弦 · 准点登车" : "卸弦 · 暂留站台"));
        int tagX = Math.round(cx + crownW * 0.58F);
        int tagY = Math.round(crownY - 4.0F);
        CinemaUiBridge.drawDiamond(g, tagX, tagY + 4, 3, SRETheme.withAlpha(stateColor, introAlpha));
        drawText(g, crownTag, tagX + 8, tagY,
                SRETheme.withAlpha(hoveredCrown ? SRETheme.GILT : stateColor, 0.94F * introAlpha));

        // 9 点钟三问报时推杆滑栓（下拉松手驱动双音锤敲击大教堂音簧）
        float slideOffsetY = watch.repeaterSlide() * (slideH * 0.26F);
        if (hoveredRepeaterSlide || watch.isRepeaterDragging()) {
            CinemaUiBridge.fillRadialGlow(g, slideCx + tx, slideCy + slideOffsetY + ty,
                    slideW * 1.1F, slideH * 0.62F,
                    SRETheme.withAlpha(SRETheme.GILT, 0.42F * introAlpha),
                    SRETheme.withAlpha(SRETheme.GILT, 0.0F), true);
        }
        SalonSculptAssets.draw(g, Art.REPEATER_SLIDE,
                Math.round(slideCx + tx - slideW * 0.5F),
                Math.round(slideCy + ty + slideOffsetY - slideH * 0.5F),
                Math.round(slideW), Math.round(slideH), white);

        // 8 点钟烤蓝钢止秒拨片（单击旋入表芯顶住中央摆轮，纯鼠标触发时停！）
        float leverDeg = -34.0F - (1.0F - watch.hackingLeverAnim()) * 16.0F;
        if (hoveredHackingLever || watch.isTimeFrozen()) {
            CinemaUiBridge.fillRadialGlow(g, leverHandleX + tx, leverHandleY + ty,
                    leverW * 0.48F, leverW * 0.48F,
                    SRETheme.withAlpha(0xFF9CD4FF, (watch.isTimeFrozen() ? 0.52F : 0.34F) * introAlpha),
                    SRETheme.withAlpha(0xFF9CD4FF, 0.0F), true);
        }
        SalonSculptAssets.drawRotated(g, Art.HACKING_LEVER,
                leverCx + tx, leverCy + ty, leverW, leverH, leverDeg, white);

        // 3 点钟猎人怀表三段式黄铜合页铰链
        float hingeGlow = watch.hingePulse();
        if (hoveredHinge || hingeGlow > 0.1F) {
            CinemaUiBridge.fillRadialGlow(g, hingeCx + tx, hingeCy + ty, hingeW * 0.9F, hingeH * 0.7F,
                    SRETheme.withAlpha(SRETheme.GILT, (0.24F + hingeGlow * 0.32F) * introAlpha),
                    SRETheme.withAlpha(SRETheme.GILT, 0.0F), true);
        }
        SalonSculptAssets.draw(g, Art.WATCH_HINGE,
                Math.round(hingeCx + tx - hingeW * 0.5F),
                Math.round(hingeCy + ty - hingeH * 0.5F),
                Math.round(hingeW), Math.round(hingeH), white);

        // === 内部 5 枚真齿比正反咬合镂空齿轮（背景直接镂空透出实时 3D 大厅） ===
        float gearAlpha = (0.94F - watch.freezeBlend() * 0.12F) * introAlpha;
        int baseGearTint = watch.freezeBlend() > 0.05F
                ? SRETheme.withAlpha(SRETheme.blendColors(0xFFFFFFFF, 0xFFB8DCFF, watch.freezeBlend() * 0.65F), gearAlpha)
                : SRETheme.withAlpha(0xFFFFFFFF, gearAlpha);

        Art[] gearArts = {Art.GEAR_MAIN_24, Art.GEAR_SECOND_18, Art.GEAR_THIRD_12, Art.GEAR_FOURTH_16, Art.GEAR_ESCAPE_15};
        float[] gearDegs = {watch.gearMainDeg(), watch.gearSecondDeg(), watch.gearThirdDeg(),
                watch.gearFourthDeg(), watch.gearEscapeDeg()};
        for (int i = 0; i < gearArts.length; i++) {
            float gx = cx + TourbillonWatchEngine.GEAR_LAYOUT[i][0] * r;
            float gy = cy + TourbillonWatchEngine.GEAR_LAYOUT[i][1] * r;
            float gd = TourbillonWatchEngine.GEAR_LAYOUT[i][2] * r * 2.0F;
            boolean braked = (watch.brakedGearIndex() == i);
            boolean hov = (hoveredGearIndex == i);
            int tint = braked
                    ? SRETheme.withAlpha(SRETheme.blendColors(0xFFFFFFFF, 0xFFFFC880, 0.5F + watch.brakeTension() * 0.5F), gearAlpha)
                    : (hov ? SRETheme.withAlpha(0xFFFFF7DE, Math.min(1.0F, gearAlpha + 0.06F)) : baseGearTint);
            if (braked) {
                CinemaUiBridge.fillRadialGlow(g, gx, gy, gd * 0.62F, gd * 0.62F,
                        SRETheme.withAlpha(SRETheme.AMBER, (0.28F + watch.brakeTension() * 0.35F) * introAlpha),
                        SRETheme.withAlpha(SRETheme.AMBER, 0.0F), true);
            }
            SalonSculptAssets.drawRotated(g, gearArts[i], gx, gy, gd, gd, gearDegs[i], tint);
        }

        // === 内侧 10 点半 & 7 点半微缩三问报时双音锤（敲击时向外精准撞击烤蓝钢大教堂音簧） ===
        float hSizeW = r * 0.32F, hSizeH = hSizeW * (36.0F / 56.0F);
        float highAng = -142.0F * Mth.DEG_TO_RAD;
        float lowAng = 142.0F * Mth.DEG_TO_RAD;
        SalonSculptAssets.drawRotated(g, Art.REPEATER_HAMMER,
                cx + Mth.cos(highAng) * r * 0.60F, cy + Mth.sin(highAng) * r * 0.60F,
                hSizeW, hSizeH, -118.0F - watch.hammerHighSwing() * 24.0F, white);
        SalonSculptAssets.drawRotated(g, Art.REPEATER_HAMMER,
                cx + Mth.cos(lowAng) * r * 0.60F, cy + Mth.sin(lowAng) * r * 0.60F,
                hSizeW, hSizeH, 118.0F + watch.hammerLowSwing() * 24.0F, white);

        // === 12 点下内弧：午夜珐琅月相 & 发车星象窗（精确 Scissor 裁切在双云下缘） ===
        renderMoonphaseComplication(g, cx, cy, r, white);

        // === 10 点内弧：发条动力储存扇形指针表（Power Reserve Indicator） ===
        renderPowerReserveGauge(g, cx, cy, r, participating);

        // === 镂空机芯主夹板弧桥 ===
        SalonSculptAssets.draw(g, Art.WATCH_BRIDGE,
                Math.round(cx - r * 0.90F), Math.round(cy - r * 0.90F),
                Math.round(r * 1.80F), Math.round(r * 1.80F), white);

        // === 中央宝玑三臂陀飞轮旋转笼 ===
        if (hoveredCenterCage || watch.overclockBlend() > 0.04F) {
            float gR = r * (0.42F + watch.overclockBlend() * 0.28F);
            int ocCol = watch.overclockBlend() > 0.1F ? 0xFF9CD4FF : SRETheme.GILT;
            CinemaUiBridge.fillRadialGlow(g, cx, cy, gR, gR,
                    SRETheme.withAlpha(ocCol, (0.28F + watch.overclockBlend() * 0.42F) * introAlpha),
                    SRETheme.withAlpha(ocCol, 0.0F), true);
        }
        SalonSculptAssets.drawRotated(g, Art.TOURBILLON_CAGE, cx, cy, r * 0.64F, r * 0.64F,
                watch.tourbillonDeg(), baseGearTint);

        // === 可直接抓取拨动的宝玑月牙指针组 ===
        int hourTint = (hoveredHand == 2 || (watch.isHandDragging() && watch.isHandDraggingHour()))
                ? SRETheme.withAlpha(0xFFFFF6CC, introAlpha) : white;
        int minTint = (hoveredHand == 1 || (watch.isHandDragging() && !watch.isHandDraggingHour()))
                ? SRETheme.withAlpha(0xFFFFF6CC, introAlpha) : white;
        if (hoveredHand > 0 || watch.isHandDragging()) {
            CinemaUiBridge.fillRadialGlow(g, cx, cy, r * 0.30F, r * 0.30F,
                    SRETheme.withAlpha(SRETheme.GILT, 0.26F * introAlpha),
                    SRETheme.withAlpha(SRETheme.GILT, 0.0F), true);
        }
        SalonSculptAssets.drawRotated(g, Art.HAND_HOUR, cx, cy, r * 0.15F, r * 0.78F, watch.hourHandDeg(), hourTint);
        SalonSculptAssets.drawRotated(g, Art.HAND_MINUTE, cx, cy, r * 0.13F, r * 1.00F, watch.minuteHandDeg(), minTint);
        SalonSculptAssets.drawRotated(g, Art.HAND_SECOND, cx, cy, r * 0.10F, r * 1.06F, watch.secondHandDeg(), white);

        // === 精雕外圈表壳 ===
        SalonSculptAssets.draw(g, Art.WATCH_BEZEL,
                Math.round(cx - r), Math.round(cy - r),
                Math.round(r * 2.0F), Math.round(r * 2.0F), white);

        // === 烤蓝钢大教堂音簧驻波微震环（三问敲击时点亮） ===
        BufferBuilder arcBuf = CinemaUiBridge.beginQuads(g);
        Matrix4f m = g.pose().last().pose();
        if (watch.gongRingAlpha() > 0.01F) {
            float vib = Mth.sin(watch.gongRingPhase()) * 1.2F * watch.gongRingAlpha();
            CinemaUiBridge.putArc(arcBuf, m, cx, cy,
                    r * 0.74F + vib, r * 0.775F + vib, 155.0F, 305.0F,
                    SRETheme.withAlpha(0xFFB8E2FF, watch.gongRingAlpha() * 0.78F * introAlpha), 48);
        }
        // 参战态能量内弧
        CinemaUiBridge.putArc(arcBuf, m, cx, cy, r * 0.77F, r * 0.79F, -90.0F,
                participating ? 360.0F : 140.0F,
                SRETheme.withAlpha(stateColor, 0.32F * introAlpha), 48);
        // 当前选中档位的炽烈黄铜旋转游标弧
        float selDeg = watch.selectorDeg();
        CinemaUiBridge.putArc(arcBuf, m, cx, cy, r * 0.99F, r * 1.04F, selDeg - 14.0F, 28.0F,
                SRETheme.withAlpha(SRETheme.GILT, (hoveredBezelRing || watch.isBezelDragging() ? 0.98F : 0.84F) * introAlpha), 20);
        float selRad = selDeg * Mth.DEG_TO_RAD;
        CinemaUiBridge.putDiamond(arcBuf, m,
                cx + Mth.cos(selRad) * (r * 1.04F), cy + Mth.sin(selRad) * (r * 1.04F),
                3.6F, SRETheme.withAlpha(0xFFFFF6D6, introAlpha));
        CinemaUiBridge.finishBatch(arcBuf, true);

        // === 4 枚外圈罗马刻度档位标（含跨页红宝石未读邮件点 & 旅途金点） ===
        boolean mailAlert = snapshot.unreadMailCount() > 0 || snapshot.claimableMailCount() > 0;
        boolean voyageAlert = snapshot.hasRateUp() || snapshot.activeRoleCardIndex() >= 0;
        for (int i = 0; i < TourbillonWatchEngine.TAB_COUNT; i++) {
            boolean active = (i == watch.activeTab());
            boolean hov = (i == hoveredTabBtn);
            int bx = tabHitX[i];
            int by = tabHitY[i];
            int bw = tabHitW[i];
            int bh = tabHitH[i];
            if (active || hov) {
                UiSurface.roundRect(g, bx, by, bx + bw, by + bh, 3,
                        SRETheme.withAlpha(active ? 0xCC2A201A : 0x991C1722, introAlpha));
                UiSurface.roundBorder(g, bx, by, bx + bw, by + bh, 3, 1,
                        SRETheme.withAlpha(active ? SRETheme.GILT : SRETheme.GOLD_DIM, introAlpha));
            }
            String txt = TAB_ROMANS[i] + " " + TAB_SHORT[i];
            int col = active ? SRETheme.GILT : (hov ? SRETheme.IVORY : SRETheme.MUTED);
            drawCentered(g, txt, bx + bw / 2, by + 4, SRETheme.withAlpha(col, introAlpha));

            if (i == 1 && mailAlert) {
                float p = 0.72F + 0.28F * Mth.sin(timeSec * 6.0F);
                CinemaUiBridge.drawDiamond(g, bx + bw + 4, by + bh / 2, 3, SRETheme.withAlpha(SRETheme.SIGNAL, p * introAlpha));
            } else if (i == 0 && voyageAlert && !active) {
                CinemaUiBridge.drawDiamond(g, bx + bw + 4, by + bh / 2, 2, SRETheme.withAlpha(SRETheme.GILT, 0.85F * introAlpha));
            }
        }

        // 中央超频或齿轮刹车时的极克制动态读数
        if (watch.isOverclockHolding()) {
            drawCentered(g, "时间超频 14x", Math.round(cx), Math.round(cy + r * 0.24F),
                    SRETheme.withAlpha(0xFFB4E2FF, introAlpha));
        } else if (watch.brakedGearIndex() >= 0) {
            drawCentered(g, "扭矩蓄力 " + Math.round(watch.brakeTension() * 100.0F) + "%",
                    Math.round(cx), Math.round(cy + r * 0.24F),
                    SRETheme.withAlpha(SRETheme.AMBER, introAlpha));
        }
    }

    /** 12 点下内弧 · 午夜珐琅月相 & 发车/投票读秒星象窗。 */
    private void renderMoonphaseComplication(GuiGraphics g, float cx, float cy, float r, int white) {
        float mx = cx;
        float my = cy - r * 0.44F;
        int x0 = Math.round(mx - moonW * 0.5F);
        int y0 = Math.round(my - moonH * 0.5F);
        int w = Math.max(16, Math.round(moonW));
        int h = Math.max(10, Math.round(moonH));

        // 精准裁切在双云拱底边以内，旋转绘制午夜珐琅星盘（绝不溢出遮挡陀飞轮）
        g.flush();
        int scX0 = x0 + Math.round(w * (8.0F / 104.0F));
        int scY0 = y0 + Math.round(h * (4.0F / 58.0F));
        int scX1 = x0 + Math.round(w * (96.0F / 104.0F));
        int scY1 = y0 + Math.round(h * (51.0F / 58.0F));
        g.enableScissor(scX0, scY0, Math.max(scX0 + 1, scX1), Math.max(scY0 + 1, scY1));
        float discSize = moonW * 0.86F;
        SalonSculptAssets.drawRotated(g, Art.MOONPHASE_DISC,
                mx, y0 + h * 0.90F, discSize, discSize, watch.moonphaseDeg(), white);
        g.flush();
        g.disableScissor();

        // 覆绘瑞士双云金框遮罩
        SalonSculptAssets.draw(g, Art.MOONPHASE_MASK, x0, y0, w, h, white);

        // 若正在地图投票或自动发车倒计时，点亮月相窗顶弧读秒光环 + 精巧秒数
        int countdown = -1;
        float ratio = 0.0F;
        if (snapshot.mapVotingActive()) {
            countdown = snapshot.mapVotingSeconds();
            ratio = Mth.clamp(countdown / 30.0F, 0.05F, 1.0F);
        } else if (snapshot.autoStartActive() && snapshot.readyCount() >= Math.max(1, snapshot.minPlayerCount())) {
            countdown = snapshot.autoStartSeconds();
            ratio = Mth.clamp(countdown / 20.0F, 0.05F, 1.0F);
        }
        if (countdown >= 0) {
            BufferBuilder cd = CinemaUiBridge.beginQuads(g);
            Matrix4f m = g.pose().last().pose();
            CinemaUiBridge.putArc(cd, m, mx, y0 + h * 0.88F, moonW * 0.46F, moonW * 0.50F,
                    -162.0F, 144.0F * ratio, SRETheme.withAlpha(SRETheme.AMBER, 0.92F * introAlpha), 20);
            CinemaUiBridge.finishBatch(cd, true);
            String secText = countdown <= 0 ? "发车" : (countdown + "s");
            drawCentered(g, secText, Math.round(mx), y0 + h - 9, SRETheme.withAlpha(0xFFFFF4C8, introAlpha));
        }
    }

    /** 10 点内弧 · 发条动力储存扇形指针表（映射大厅就绪人数 + 搓表冠蓄力 + 超频）。 */
    private void renderPowerReserveGauge(GuiGraphics g, float cx, float cy, float r, boolean participating) {
        float startDeg = -172.0F;
        float sweepDeg = 46.0F;
        float rIn = r * 0.62F;
        float rOut = r * 0.70F;
        float val = watch.powerReserveNeedle();

        BufferBuilder gb = CinemaUiBridge.beginQuads(g);
        Matrix4f m = g.pose().last().pose();
        // 扇形暗铜底轨
        CinemaUiBridge.putArc(gb, m, cx, cy, rIn, rOut, startDeg, sweepDeg,
                SRETheme.withAlpha(0xCC16121E, introAlpha), 14);
        // 动储有效填充弧（就绪达标转翠绿，超频转亮蓝金）
        int fillCol = watch.overclockBlend() > 0.2F ? 0xFF9CD4FF
                : (val >= 0.84F && participating ? SRETheme.GREEN : SRETheme.GILT);
        if (val > 0.02F) {
            CinemaUiBridge.putArc(gb, m, cx, cy, rIn + 1.0F, rOut - 1.0F, startDeg, sweepDeg * val,
                    SRETheme.withAlpha(fillCol, 0.85F * introAlpha), 14);
        }
        // 5 枚微型刻度细线
        for (int k = 0; k <= 4; k++) {
            float a = (startDeg + sweepDeg * (k / 4.0F)) * Mth.DEG_TO_RAD;
            CinemaUiBridge.putStrokeSegment(gb, m,
                    cx + Mth.cos(a) * (rIn - 1.5F), cy + Mth.sin(a) * (rIn - 1.5F),
                    cx + Mth.cos(a) * (rOut + 1.8F), cy + Mth.sin(a) * (rOut + 1.8F),
                    1.0F, SRETheme.withAlpha(SRETheme.GOLD, 0.75F * introAlpha));
        }
        // 烤蓝/鎏金微型动储指针
        float pRad = (startDeg + sweepDeg * val) * Mth.DEG_TO_RAD;
        CinemaUiBridge.putStrokeSegment(gb, m,
                cx + Mth.cos(pRad) * (rIn - 5.0F), cy + Mth.sin(pRad) * (rIn - 5.0F),
                cx + Mth.cos(pRad) * (rOut + 3.5F), cy + Mth.sin(pRad) * (rOut + 3.5F),
                1.8F, SRETheme.withAlpha(0xFFFFF5CE, introAlpha));
        CinemaUiBridge.finishBatch(gb, false);
    }

    // ══════════════════════════════════════════════════════════════════
    // 5. 底部金属外件：7 点钟垂坠黄铜表链吊坠 & 右下月牙合盖弹扣
    // ══════════════════════════════════════════════════════════════════

    private void renderBottomHardware(GuiGraphics g) {
        // 1) 从怀表 7 点表耳自然垂落至左下头像铭牌的黄铜珠链（悬链线）
        float lugX = watchCx - watchR * 0.48F;
        float lugY = watchCy + watchR * 0.88F;
        float fobHookX = profileX + 11.0F;
        float fobHookY = profileY + 2.0F;
        BufferBuilder chain = CinemaUiBridge.beginQuads(g);
        Matrix4f m = g.pose().last().pose();
        int links = 14;
        for (int i = 1; i < links; i++) {
            float t = i / (float) links;
            float sag = Mth.sin(t * Mth.PI) * Math.min(20.0F, height * 0.036F);
            float sway = Mth.sin(t * Mth.PI) * watch.fobAngleDeg() * 0.25F;
            float px = Mth.lerp(t, lugX, fobHookX) + sway;
            float py = Mth.lerp(t, lugY, fobHookY) + sag;
            CinemaUiBridge.putDiamond(chain, m, px, py, (i % 2 == 0) ? 2.1F : 1.5F,
                    SRETheme.withAlpha(i % 2 == 0 ? SRETheme.GILT : SRETheme.GOLD_DIM, 0.72F * introAlpha));
        }
        CinemaUiBridge.finishBatch(chain, false);

        // 左下角表链吊坠旅客铭牌（悬停触发真实单摆微倾，点击直达战绩统计）
        int av = 22;
        var pose = g.pose();
        pose.pushPose();
        pose.translate(profileX + av * 0.5F, profileY + 2.0F, 0.0F);
        if (Math.abs(watch.fobAngleDeg()) > 0.05F) {
            pose.mulPose(new Quaternionf().rotationZ(watch.fobAngleDeg() * 0.35F * Mth.DEG_TO_RAD));
        }
        pose.translate(-(profileX + av * 0.5F), -(profileY + 2.0F), 0.0F);
        UiSurface.roundBorder(g, profileX - 1, profileY + 1, profileX + av + 1, profileY + av + 3, 4, 1,
                SRETheme.withAlpha(hoveredProfile ? SRETheme.GILT : SRETheme.GOLD, 0.88F * introAlpha));
        UiSurface.drawPlayerAvatar(g, snapshot.playerUuid(), profileX, profileY + 2, av, introAlpha, false);
        pose.popPose();

        int tx = profileX + av + 7;
        drawText(g, clipText(snapshot.playerName(), profileW - av - 10), tx, profileY + 2,
                SRETheme.withAlpha(hoveredProfile ? SRETheme.GILT : SRETheme.IVORY, introAlpha));
        drawText(g, clipText("累计 " + snapshot.daysPlayed() + " 天 · 胜 " + snapshot.totalWins() + "/" + snapshot.totalGames() + " 局",
                profileW - av - 10), tx, profileY + 13,
                SRETheme.withAlpha(SRETheme.MUTED, 0.88F * introAlpha));

        // 怀表下方一句极简克制的探索暗语（引导右键寸镜）
        String whisper = width >= 720
                ? "右键寸镜检视零件 · 拖转表圈/指针 · 拉 9 点滑栓报时"
                : "右键寸镜检视 · 拖表圈/滚轮切档";
        drawCentered(g, whisper, Math.round(watchCx), Math.min(profileY - 12, Math.round(watchCy + watchR + 10)),
                SRETheme.withAlpha(SRETheme.MUTED, 0.64F * introAlpha));

        // 2) 右下角「月牙合盖弹扣」（替代普通长方形返回按钮）
        int claspTint = hoveredResume
                ? SRETheme.withAlpha(0xFFFFF8E0, introAlpha)
                : SRETheme.withAlpha(0xFFEAE2D4, 0.92F * introAlpha);
        if (hoveredResume) {
            CinemaUiBridge.fillRadialGlow(g, resumeX + resumeW * 0.5F, resumeY + resumeH * 0.5F,
                    resumeW * 0.58F, resumeH * 0.95F,
                    SRETheme.withAlpha(SRETheme.GILT, 0.28F * introAlpha),
                    SRETheme.withAlpha(SRETheme.GILT, 0.0F), true);
        }
        SalonSculptAssets.draw(g, Art.CLASP_BUTTON, resumeX, resumeY, resumeW, resumeH, claspTint);
        drawCentered(g, "合盖返回  [E]", resumeX + resumeW / 2 + 4, resumeY + (resumeH - font.lineHeight) / 2 + 1,
                SRETheme.withAlpha(hoveredResume ? 0xFFFFF6D6 : SRETheme.GILT, introAlpha));

        // 旁侧精巧红漆离开微栓
        int lTop = hoveredLeave ? 0xEE521D27 : 0xCC1E1319;
        g.fillGradient(leaveX, leaveY + 1, leaveX + leaveW, leaveY + leaveH - 1,
                SRETheme.scaleAlpha(lTop, introAlpha), SRETheme.scaleAlpha(0xD8110C12, introAlpha));
        UiSurface.roundBorder(g, leaveX, leaveY + 1, leaveX + leaveW, leaveY + leaveH - 1, 8, 1,
                SRETheme.withAlpha(hoveredLeave ? SRETheme.EMBER : SRETheme.WAX, introAlpha));
        drawCentered(g, "离开", leaveX + leaveW / 2, leaveY + (leaveH - font.lineHeight) / 2 + 1,
                SRETheme.withAlpha(hoveredLeave ? SRETheme.IVORY : SRETheme.MUTED, introAlpha));
    }

    // ══════════════════════════════════════════════════════════════════
    // 6. 时间电弧、满弦共鸣波与时停涟漪
    // ══════════════════════════════════════════════════════════════════

    private void renderTemporalFx(GuiGraphics g) {
        BufferBuilder fx = CinemaUiBridge.beginQuads(g);
        Matrix4f m = g.pose().last().pose();
        if (watch.freezeWaveAlpha() > 0.02F) {
            float rad = Mth.lerp(SRETheme.easeOutCubic(watch.freezeWaveProgress()), watchR * 0.25F,
                    Math.max(width, height) * 0.82F);
            int wCol = watch.isTimeFrozen() ? 0xFF9CD4FF : SRETheme.GILT;
            CinemaUiBridge.putRing(fx, m, watchCx, watchCy, Math.max(1.0F, rad - 3.2F), rad,
                    SRETheme.withAlpha(wCol, watch.freezeWaveAlpha() * 0.72F * introAlpha), 48);
        }
        if (watch.windingWaveAlpha() > 0.02F) {
            float rad = Mth.lerp(SRETheme.easeOutCubic(watch.windingWaveProgress()), watchR * 0.35F, watchR * 1.95F);
            CinemaUiBridge.putRing(fx, m, watchCx, watchCy, Math.max(1.0F, rad - 2.8F), rad,
                    SRETheme.withAlpha(0xFFFFF2B8, watch.windingWaveAlpha() * 0.78F * introAlpha), 44);
        }
        for (int i = 0; i < TourbillonWatchEngine.MAX_SPARKS; i++) {
            float life = watch.sparkLife[i];
            if (life <= 0.0F) continue;
            float t = Mth.clamp(watch.sparkAge[i] / life, 0.0F, 1.0F);
            float a = (1.0F - t) * 0.90F * introAlpha;
            float s = 1.4F + (1.0F - t) * 1.6F;
            CinemaUiBridge.putDiamond(fx, m, watch.sparkX[i], watch.sparkY[i], s,
                    SRETheme.withAlpha(watch.sparkColor[i], a));
        }
        CinemaUiBridge.finishBatch(fx, true);
    }

    // ══════════════════════════════════════════════════════════════════
    // 7. 右键「制表师黄铜寸镜」（零视觉负担的探索铭文检视器）
    // ══════════════════════════════════════════════════════════════════

    private void renderWatchmakerLoupe(GuiGraphics g) {
        float lx = lastMouseX;
        float ly = lastMouseY;
        float size = 78.0F;
        float a = loupeAlpha * introAlpha;

        // 镜片内柔和暖金聚光
        CinemaUiBridge.fillRadialGlow(g, lx, ly, size * 0.44F, size * 0.44F,
                SRETheme.withAlpha(0xFFFFF0C4, 0.22F * a),
                SRETheme.withAlpha(0xFFFFF0C4, 0.0F), true);
        SalonSculptAssets.draw(g, Art.LOUPE_RING,
                Math.round(lx - size * 0.5F), Math.round(ly - size * 0.5F),
                Math.round(size), Math.round(size), SRETheme.withAlpha(0xFFFFFFFF, a));

        // 制表师蚀刻铭文签（按鼠标下方真实命中零件动态切换）
        String[] inspect = currentLoupeInscription();
        String title = inspect[0];
        String detail = inspect[1];
        int cardW = Math.min(230, Math.max(font.width(title), font.width(detail)) + 18);
        int cardH = 30;
        int cx0 = (lx + size * 0.55F + cardW < width - 10)
                ? Math.round(lx + size * 0.55F)
                : Math.max(8, Math.round(lx - size * 0.55F - cardW));
        int cy0 = Mth.clamp(Math.round(ly - cardH * 0.5F), 8, height - cardH - 8);

        UiSurface.roundRect(g, cx0, cy0, cx0 + cardW, cy0 + cardH, 4, SRETheme.withAlpha(0xEB13101B, a));
        UiSurface.roundBorder(g, cx0, cy0, cx0 + cardW, cy0 + cardH, 4, 1, SRETheme.withAlpha(SRETheme.GOLD, a));
        drawText(g, clipText(title, cardW - 12), cx0 + 7, cy0 + 5, SRETheme.withAlpha(SRETheme.GILT, a));
        drawText(g, clipText(detail, cardW - 12), cx0 + 7, cy0 + 17, SRETheme.withAlpha(SRETheme.IVORY, 0.90F * a));
    }

    private String[] currentLoupeInscription() {
        if (hoveredCrown) {
            return new String[]{"12点 · 滚花洋葱头表冠", "单击切参战 · 按住上下搓动上发条"};
        }
        if (hoveredRepeaterSlide) {
            return new String[]{"9点 · 三问报时推杆滑栓", "下拉或单击驱动双音锤敲击烤蓝音簧"};
        }
        if (hoveredHackingLever) {
            return new String[]{"8点 · 烤蓝钢止秒拨片", watch.isTimeFrozen() ? "已顶住摆轮 · 单击释放时间" : "单击旋入止秒杆凝固全场时间"};
        }
        if (hoveredHinge) {
            return new String[]{"3点 · 猎人怀表黄铜合页", "曲柄连杆咬合驱动右侧弧槽目录"};
        }
        if (hoveredMoonWindow) {
            return new String[]{"12点 · 午夜珐琅月相星象窗", "随昼夜流转 · 投票/发车自动燃起读秒弧"};
        }
        if (hoveredPowerGauge) {
            return new String[]{"10点 · 动力储存扇形表", "就绪 " + snapshot.readyCount() + "/" + snapshot.minPlayerCount() + " · 搓表冠可满弦"};
        }
        if (hoveredHand > 0) {
            return new String[]{hoveredHand == 1 ? "宝玑镂空分针" : "宝玑镂空时针", "按住拖转可拨时间 · 拨至 12:00 敲午夜钟声"};
        }
        if (hoveredCenterCage) {
            return new String[]{"宝玑三臂陀飞轮 · 4.0 Hz", String.format(Locale.ROOT, "当前 %.1f RPM · 长按飙升 14x 超频", watch.currentRpm())};
        }
        if (hoveredGearIndex >= 0 && hoveredGearIndex < GEAR_NAMES.length) {
            return new String[]{GEAR_NAMES[hoveredGearIndex], "按住手指刹车积蓄扭矩 · 松手弹射回转"};
        }
        if (hoveredBezelRing) {
            return new String[]{"外圈火车轨刻度表圈", "按住旋转拖动或滚轮切换 I~IV 档"};
        }
        return new String[]{"CALIBRE RRE-1924 镂空机芯", "移镜扫视表壳零件或指针查看铭文"};
    }

    // ══════════════════════════════════════════════════════════════════
    // 命中测试与 100% 纯鼠标机械交互（彻底移除键盘选单与点击）
    // ══════════════════════════════════════════════════════════════════

    private void updateHoverState(int mouseX, int mouseY) {
        hoveredTabBtn = -1;
        hoveredRow = -1;
        hoveredGearIndex = -1;
        hoveredHand = 0;

        // 1. 外壳附件热区
        hoveredCrown = Math.abs(mouseX - crownCx) <= crownW * 0.56F + 64.0F
                && Math.abs(mouseY - crownCy) <= crownH * 0.58F
                && mouseX >= crownCx - crownW * 0.58F;
        hoveredRepeaterSlide = Math.abs(mouseX - slideCx) <= slideW * 0.85F
                && Math.abs(mouseY - slideCy) <= slideH * 0.65F;
        float distLever = Mth.sqrt((mouseX - leverHandleX) * (mouseX - leverHandleX)
                + (mouseY - leverHandleY) * (mouseY - leverHandleY));
        hoveredHackingLever = !hoveredRepeaterSlide && distLever <= Math.max(16.0F, leverW * 0.44F);
        hoveredHinge = Math.abs(mouseX - hingeCx) <= hingeW * 0.65F
                && Math.abs(mouseY - hingeCy) <= hingeH * 0.58F;

        // 2. 4 档外圈罗马刻度标
        for (int i = 0; i < TourbillonWatchEngine.TAB_COUNT; i++) {
            if (mouseX >= tabHitX[i] && mouseX <= tabHitX[i] + tabHitW[i]
                    && mouseY >= tabHitY[i] && mouseY <= tabHitY[i] + tabHitH[i]) {
                hoveredTabBtn = i;
                break;
            }
        }

        // 3. 怀表内部零件热区
        float dx = mouseX - watchCx;
        float dy = mouseY - watchCy;
        float dist = Mth.sqrt(dx * dx + dy * dy);
        boolean outsideAccessory = !hoveredCrown && !hoveredRepeaterSlide && !hoveredHackingLever && hoveredTabBtn < 0;

        hoveredCenterCage = outsideAccessory && dist <= watchR * 0.30F;
        hoveredMoonWindow = outsideAccessory && !hoveredCenterCage
                && Math.abs(mouseX - moonCx) <= moonW * 0.46F
                && Math.abs(mouseY - moonCy) <= moonH * 0.48F;

        float angleDeg = (float) Math.toDegrees(Math.atan2(dy, dx));
        hoveredPowerGauge = outsideAccessory && !hoveredCenterCage && !hoveredMoonWindow
                && dist >= watchR * 0.54F && dist <= watchR * 0.76F
                && angleDeg >= -176.0F && angleDeg <= -120.0F;

        // 可抓取宝玑指针命中（点到指针线段距离 <= 8.5px，避开中央陀飞轮核）
        if (outsideAccessory && !hoveredCenterCage && dist <= watchR * 0.82F) {
            if (hitHandSegment(mouseX, mouseY, watch.minuteHandDeg(), watchR * 0.28F, watchR * 0.78F, 8.5F)) {
                hoveredHand = 1;
            } else if (hitHandSegment(mouseX, mouseY, watch.hourHandDeg(), watchR * 0.28F, watchR * 0.56F, 8.5F)) {
                hoveredHand = 2;
            }
        }

        // 5 枚外围镂空齿轮手指刹车命中
        if (outsideAccessory && !hoveredCenterCage && hoveredHand == 0 && !hoveredMoonWindow && dist <= watchR * 0.84F) {
            float bestD = Float.MAX_VALUE;
            for (int i = 0; i < TourbillonWatchEngine.GEAR_LAYOUT.length; i++) {
                float gx = watchCx + TourbillonWatchEngine.GEAR_LAYOUT[i][0] * watchR;
                float gy = watchCy + TourbillonWatchEngine.GEAR_LAYOUT[i][1] * watchR;
                float gr = TourbillonWatchEngine.GEAR_LAYOUT[i][2] * watchR;
                float gd = Mth.sqrt((mouseX - gx) * (mouseX - gx) + (mouseY - gy) * (mouseY - gy));
                if (gd <= gr && gd < bestD) {
                    bestD = gd;
                    hoveredGearIndex = i;
                }
            }
        }

        hoveredBezelRing = outsideAccessory && !hoveredHinge && dist >= watchR * 0.76F && dist <= watchR * 1.12F;

        // 4. 底部锚点
        hoveredProfile = mouseX >= profileX && mouseX <= profileX + profileW
                && mouseY >= profileY && mouseY <= profileY + profileH;
        hoveredResume = mouseX >= resumeX && mouseX <= resumeX + resumeW
                && mouseY >= resumeY && mouseY <= resumeY + resumeH;
        hoveredLeave = mouseX >= leaveX && mouseX <= leaveX + leaveW
                && mouseY >= leaveY && mouseY <= leaveY + leaveH;

        // 5. 右侧机械弧槽目录
        String[] items = currentTabItems();
        int startY = listStartY(items.length);
        for (int i = 0; i < items.length; i++) {
            int ry = startY + i * (rowH + rowGap);
            int rx = rowLeftX(ry + rowH / 2);
            if (mouseX >= rx - 6 && mouseX <= listBaseX + listW + 14 && mouseY >= ry && mouseY <= ry + rowH) {
                hoveredRow = i;
                break;
            }
        }
    }

    /** 判断鼠标点是否落在从表心沿钟表角 (0°=12点顺时针) 伸出的指针线段上。 */
    private boolean hitHandSegment(float mx, float my, float clockDeg, float minR, float maxR, float tolerance) {
        float rad = (clockDeg - 90.0F) * Mth.DEG_TO_RAD;
        float vx = Mth.cos(rad);
        float vy = Mth.sin(rad);
        float px = mx - watchCx;
        float py = my - watchCy;
        float proj = px * vx + py * vy;
        if (proj < minR || proj > maxR) return false;
        float perp = Math.abs(px * (-vy) + py * vx);
        return perp <= tolerance;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        // 右键：激活「制表师黄铜寸镜」检视怀表零件铭文
        if (button == 1) {
            loupeHolding = true;
            playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.65F, 0.22F);
            return true;
        }
        if (button != 0) {
            return false;
        }
        // 1. 外圈 4 档罗马刻度直接点击切档
        if (hoveredTabBtn >= 0) {
            watch.selectTab(hoveredTabBtn, soundSink);
            return true;
        }
        // 2. 12 点钟表冠（短按切换参战 / 按住上下搓动给发条上弦）
        if (hoveredCrown) {
            watch.beginCrownHold(mouseY);
            return true;
        }
        // 3. 9 点钟三问报时推杆滑栓（按住下拉或轻点驱动双音锤报时）
        if (hoveredRepeaterSlide) {
            watch.beginRepeaterSlide(mouseY);
            playSound(SoundEvents.UI_BUTTON_CLICK.value(), 1.18F, 0.25F);
            return true;
        }
        // 4. 8 点钟烤蓝钢止秒拨片（纯鼠标触发 Chronostasis 时间静止）
        if (hoveredHackingLever) {
            watch.toggleChronostasis(watchCx, watchCy, soundSink);
            return true;
        }
        // 5. 直接抓取宝玑分针/时针手动拨动时间
        if (hoveredHand > 0) {
            watch.beginHandDrag(hoveredHand == 2, watchCx, watchCy, mouseX, mouseY);
            playSound(SoundEvents.UI_BUTTON_CLICK.value(), 1.55F, 0.20F);
            return true;
        }
        // 6. 长按中央陀飞轮触发 14× 时间超频
        if (hoveredCenterCage) {
            watch.setOverclockHolding(true);
            playSound(TMMSounds.UI_RISER, 1.45F, 0.28F);
            return true;
        }
        // 7. 按住 5 枚外围镂空齿轮任意一枚：手指刹车蓄力，松手弹射
        if (hoveredGearIndex >= 0) {
            watch.beginGearBrake(hoveredGearIndex);
            playSound(SoundEvents.CHAIN_HIT, 0.92F, 0.24F);
            return true;
        }
        // 8. 抓着外圈表壳旋转拖转切档
        if (hoveredBezelRing) {
            watch.beginBezelDrag(watchCx, watchCy, mouseX, mouseY);
            return true;
        }
        // 9. 右侧机械弧槽目录 0 延迟直达
        if (hoveredRow >= 0 && hoveredRow < currentTabItems().length) {
            activate(currentTabItems()[hoveredRow], hoveredRow);
            return true;
        }
        // 10. 底部锚点
        if (hoveredProfile) {
            activate("player_stats", -1);
            return true;
        }
        if (hoveredResume) {
            activate("resume", -1);
            return true;
        }
        if (hoveredLeave) {
            activate("disconnect", -1);
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        lastMouseX = (float) mouseX;
        lastMouseY = (float) mouseY;
        if (button == 1 && loupeHolding) {
            return true;
        }
        if (button == 0) {
            if (watch.isCrownHolding()) {
                watch.dragCrown(mouseY, crownCx, crownCy, soundSink);
                return true;
            }
            if (watch.isRepeaterDragging()) {
                watch.dragRepeaterSlide(mouseY, Math.max(20.0F, slideH * 0.42F));
                return true;
            }
            if (watch.isHandDragging()) {
                watch.dragHand(watchCx, watchCy, mouseX, mouseY, soundSink);
                return true;
            }
            if (watch.isBezelDragging()) {
                watch.dragBezel(watchCx, watchCy, mouseX, mouseY, soundSink);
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
                boolean wasClick = watch.endCrownHold();
                if (wasClick) {
                    activate("participation", -1);
                }
                return true;
            }
            if (watch.isRepeaterDragging()) {
                watch.endRepeaterSlide(snapshot.readyCount(), snapshot.minPlayerCount(), soundSink);
                return true;
            }
            if (watch.isHandDragging()) {
                watch.endHandDrag();
                return true;
            }
            if (watch.brakedGearIndex() >= 0) {
                watch.endGearBrake(watchCx, watchCy, watchR, soundSink);
                return true;
            }
            if (watch.isBezelDragging()) {
                watch.endBezelDrag();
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
        if (Math.abs(scrollY) > 0.01) {
            watch.cycleTab(scrollY < 0 ? 1 : -1, soundSink);
            return true;
        }
        return false;
    }

    /**
     * 彻底移除键盘选择与点击菜单按钮的功能：仅保留 {@code ESC} 与背包键（默认 {@code E}）关闭菜单，
     * 其余任何按键（方向键 / WASD / Tab / 回车 / 空格 / 快捷键等）一律不操作菜单。
     */
    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE || minecraft.options.keyInventory.matches(keyCode, scanCode)) {
            soundSink.onLidSnap(false);
            onClose();
            return true;
        }
        return false;
    }

    @Override
    public void onClose() {
        minecraft.setScreen(null);
    }

    @Override
    public void removed() {
        loupeHolding = false;
        watch.resetInteraction();
        super.removed();
    }

    // ══════════════════════════════════════════════════════════════════
    // 全部 20 项大厅功能直达路由
    // ══════════════════════════════════════════════════════════════════

    private String[] currentTabItems() {
        return TAB_ITEMS[watch.activeTab()];
    }

    private void activate(String id, int rowIndex) {
        if (id == null) return;
        switch (id) {
            case "resume", "disconnect" -> {
                soundSink.onLidSnap(false);
                onClose();
            }
            case "participation" -> {
                boolean next = !effectiveParticipating();
                optimisticParticipating = next;
                optimisticUntilMs = System.currentTimeMillis() + 1800L;
                playSound(SoundEvents.LEVER_CLICK, next ? 1.18F : 0.78F, 0.65F);
                watch.burstSparks(crownCx, crownCy, 12, next ? SRETheme.GREEN : SRETheme.AMBER);
                if (minecraft.player != null) {
                    minecraft.player.connection.sendCommand("tmm:participate");
                }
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
            case "yuren_tutorial" -> {
                playClick();
                openYurenYaTutorial();
            }
            case "client_options" -> {
                playClick();
                minecraft.setScreen(SREClientConfig.HANDLER.generateGui().generateScreen(this));
            }
            case "gameplay_tips" -> toggleGameplayTips();
            case "game_management" -> {
                if (snapshot.operator()) {
                    playClick();
                    minecraft.setScreen(new GameManagementScreen(this));
                } else {
                    triggerLockedFeedback(rowIndex);
                }
            }
            case "role_rotation" -> {
                if (snapshot.operator()) {
                    playClick();
                    minecraft.setScreen(new RoleRosterEditScreen());
                } else {
                    triggerLockedFeedback(rowIndex);
                }
            }
            default -> {
            }
        }
    }

    private void triggerLockedFeedback(int rowIndex) {
        float fx = listBaseX + listW * 0.72F;
        float fy = rowIndex >= 0
                ? listStartY(currentTabItems().length) + rowIndex * (rowH + rowGap) + rowH * 0.5F
                : watchCy;
        watch.triggerLockedJolt(rowIndex, fx, fy);
        playSound(TMMSounds.ITEM_REVOLVER_CLICK, 0.80F, 0.55F);
        tellPermission();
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

    /** 打开「鱼仁吖」教程对话界面：直接读取 jar 内置对话，无需 NPC 实体。 */
    private void openYurenYaTutorial() {
        String raw = DialogDataManager.readBuiltinRaw(YurenYaDialogNpcItem.DIALOG_ID);
        if (raw == null) return;
        String name = "鱼仁吖";
        String skin = "";
        try {
            com.google.gson.JsonElement element = com.google.gson.JsonParser.parseString(raw);
            if (element.isJsonObject()) {
                com.google.gson.JsonObject obj = element.getAsJsonObject();
                if (obj.has("name")) name = obj.get("name").getAsString();
                if (obj.has("skin")) skin = obj.get("skin").getAsString();
            }
        } catch (Exception ignored) {
        }
        minecraft.setScreen(new DialogNpcScreen(new OpenDialogNpcScreenS2CPacket(-1, name, skin, raw)));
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

    // ══════════════════════════════════════════════════════════════════
    // 目录元数据与低透明防闪白绘图工具
    // ══════════════════════════════════════════════════════════════════

    private boolean isLockedAdmin(String id) {
        return ("game_management".equals(id) || "role_rotation".equals(id)) && !snapshot.operator();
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

    private String itemTitle(String id) {
        return switch (id) {
            case "role_cards" -> "职业卡";
            case "warehouse" -> "仓库";
            case "shop" -> "商城";
            case "lottery" -> "抽奖";
            case "accessories" -> "皮肤图鉴";
            case "role_rate_up" -> "概率 UP";
            case "mail" -> "邮箱";
            case "events" -> "活动";
            case "announcements" -> "公告";
            case "role_introduce" -> "职业图鉴";
            case "map_rotation" -> "地图轮换";
            case "player_stats" -> "战绩统计";
            case "yuren_tutorial" -> "鱼仁の教程！";
            case "client_options" -> "客户端选项";
            case "gameplay_tips" -> "游戏提示";
            case "game_management" -> "游戏管理";
            case "role_rotation" -> "职业轮换管理";
            case "participation" -> effectiveParticipating() ? "退出本局" : "参加本局";
            case "disconnect" -> "离开大厅";
            default -> id;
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
            case "yuren_tutorial" -> "新手乘车互动指南";
            case "client_options" -> "调整界面动效与偏好设置";
            case "gameplay_tips" -> snapshot.gameplayTipsEnabled() ? "已开启局内操作提示" : "已关闭局内操作提示";
            case "game_management" -> "服务端房间与局势控制";
            case "role_rotation" -> "配置职业轮换名单";
            case "participation" -> effectiveParticipating() ? "当前已加入发车队列（也可点表冠切换）" : "当前处于站台休整态（也可点表冠加入）";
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

    private void drawCentered(GuiGraphics g, String text, int cx, int y, int argb) {
        if (text == null || text.isEmpty() || (argb >>> 24) < 6) return;
        g.drawString(font, text, cx - font.width(text) / 2, y, argb, false);
    }

    private String clipText(String text, int maxWidth) {
        if (text == null || text.isEmpty() || maxWidth <= 4) return "";
        if (font.width(text) <= maxWidth) return text;
        int dotsW = font.width("..");
        if (maxWidth <= dotsW + 4) return font.plainSubstrByWidth(text, maxWidth);
        return font.plainSubstrByWidth(text, maxWidth - dotsW) + "..";
    }
}
