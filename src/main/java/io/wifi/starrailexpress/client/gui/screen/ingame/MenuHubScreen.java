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
import org.lwjgl.glfw.GLFW;

/**
 * <b>午夜陀飞轮 · 瑞士镂空黄铜大怀表大厅主菜单</b>。
 *
 * <p>
 * 彻底抛弃传统表格方框与混乱堆砌，采用高奢杂志级「左表右弧」黄金非对称构图，保留 55% 以上纯净留白：
 * <ul>
 *     <li><b>左侧主角 · 镂空黄铜陀飞轮怀表</b>：中央透出背后实时 3D 大厅，内置 5 枚严格按齿比正反咬合的
 *     Skija 3× 黄铜/玫瑰金/烤蓝钢齿轮与 4Hz 步进擒纵轮 + 宝玑三臂陀飞轮旋转笼；</li>
 *     <li><b>表圈交互</b>：按住表圈拖转、滚动滚轮或点击 4 枚罗马刻度弧（I 旅途 / II 邮电 / III 档案 / IV 调度），
 *     带动整套机芯联动旋转并优雅弧形切页；</li>
 *     <li><b>表冠上弦与时间戏法</b>：单击 12 点钟滚花表冠原地切换「参加本局 / 退出本局」（不关菜单）；
 *     双击表冠或按 {@code T} 触发 Chronostasis 时间静止凝固全部齿轮；长按表芯中央陀飞轮触发 14× 时间超频电弧！</li>
 *     <li><b>右侧无框弧形目录</b>：顺着怀表右侧圆弧优雅排列当前档位的 4~6 项功能，自带未读邮件红漆标、
 *     当期 UP 职业真实 14×17 风动旗帜与原位游戏提示黄铜拨片开关，完整直达全部 20 项大厅入口。</li>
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

    private final TourbillonWatchEngine watch = new TourbillonWatchEngine();
    private final FrameClock clock = new FrameClock();
    private final float[] rowHoverAnim = new float[6];

    private SalonLiveDataSnapshot snapshot;
    private long openedAtMs;
    private long lastSnapshotMs;
    private float timeSec;
    private float introAlpha;

    // 黄金非对称几何布局
    private float watchCx, watchCy, watchR;
    private float crownCx, crownCy, crownW, crownH;
    private final int[] tabHitX = new int[4];
    private final int[] tabHitY = new int[4];
    private final int[] tabHitW = new int[4];
    private final int[] tabHitH = new int[4];

    private int listBaseX, listTopY, listW, rowH, rowGap;
    private int profileX, profileY, profileW, profileH;
    private int resumeX, resumeY, resumeW, resumeH;
    private int leaveX, leaveY, leaveW, leaveH;

    // 交互态
    private int hoveredTabBtn = -1;
    private int hoveredRow = -1;
    private int focusedRow = -1;
    private boolean hoveredCrown;
    private boolean hoveredCenterCage;
    private boolean hoveredBezelRing;
    private boolean hoveredProfile;
    private boolean hoveredResume;
    private boolean hoveredLeave;
    private float tipsKnob = 1.0F;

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
        watch.resetInteraction();
        requestShowcaseMap();
        refreshSnapshot();
        tipsKnob = snapshot.gameplayTipsEnabled() ? 1.0F : 0.0F;
        computeLayout();
    }

    private void computeLayout() {
        // 左侧瑞士大怀表黄金位置（保证 640×360 与 1920×1080 同等疏朗高雅，上下留足呼吸空间）
        watchR = Mth.clamp(Math.min(width * 0.205F, height * 0.315F), 68.0F, 148.0F);
        watchCx = Mth.clamp(width * 0.265F, watchR + 20.0F, width * 0.32F);
        watchCy = height * 0.495F;

        // 12 点钟表冠与吊环热区
        crownW = Mth.clamp(watchR * 0.42F, 30.0F, 54.0F);
        crownH = crownW * (92.0F / 108.0F);
        crownCx = watchCx;
        crownCy = watchCy - watchR - crownH * 0.28F;

        // 4 枚外圈弧形罗马档位热区（顺怀表右侧外沿自然展开，与右侧列表保持充裕留白）
        float labelDist = watchR + Mth.clamp(watchR * 0.24F, 22.0F, 34.0F);
        for (int i = 0; i < TourbillonWatchEngine.TAB_COUNT; i++) {
            float rad = TourbillonWatchEngine.TAB_ANGLES_DEG[i] * Mth.DEG_TO_RAD;
            int w = 44;
            int h = 16;
            tabHitX[i] = Math.round(watchCx + Mth.cos(rad) * labelDist) - w / 2;
            tabHitY[i] = Math.round(watchCy + Mth.sin(rad) * labelDist) - h / 2;
            tabHitW[i] = w;
            tabHitH[i] = h;
        }

        // 右侧无框杂志级弧形目录区（避开外圈罗马标及红宝石未读提示点）
        int gap = Mth.clamp(Math.round(width * 0.105F), 66, 118);
        listBaseX = Math.round(watchCx + watchR + gap);
        int rightMargin = Mth.clamp(Math.round(width * 0.045F), 16, 60);
        listW = Math.max(150, Math.min(340, width - listBaseX - rightMargin));
        int headerY = Math.max(38, Math.round(height * 0.16F));
        listTopY = headerY + 26;
        int listBottomLimit = height - 48;
        int availH = Math.max(150, listBottomLimit - listTopY);
        rowGap = Mth.clamp(Math.round(availH * 0.025F), 4, 8);
        rowH = Mth.clamp((availH - rowGap * 5) / 6, 26, 44);

        // 左下角极简旅客铭牌（点击直达详细战绩）
        profileX = Math.max(14, Math.round(width * 0.032F));
        profileH = 26;
        profileY = height - profileH - 10;
        profileW = Mth.clamp(Math.round(width * 0.30F), 150, 240);

        // 右下角常驻极简返回 / 离开底轨
        resumeH = 22;
        resumeY = height - resumeH - 12;
        leaveW = Mth.clamp(Math.round(listW * 0.28F), 54, 78);
        resumeW = Mth.clamp(listW - leaveW - 8, 96, 220);
        resumeX = listBaseX;
        leaveX = resumeX + resumeW + 8;
        leaveY = resumeY;
        leaveH = resumeH;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** 严格覆写空实现：绝不触发原版糊屏，让镂空怀表与大片留白清晰透出实时 3D 大厅。 */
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
    }

    @Override
    public void tick() {
        super.tick();
        if (System.currentTimeMillis() - lastSnapshotMs >= SNAPSHOT_INTERVAL_MS) {
            refreshSnapshot();
        }
    }

    // ══════════════════════════════════════════════════════════════════
    // 主渲染管线（极简留白 + 瑞士镂空陀飞轮 + 无框弧形编辑式目录）
    // ══════════════════════════════════════════════════════════════════

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        float dt = clock.tick();
        timeSec += dt;
        boolean motion = CinemaUiBridge.motionEnabled();
        introAlpha = motion
                ? SRETheme.easeOutCubic(Mth.clamp((System.currentTimeMillis() - openedAtMs) / 280.0F, 0.0F, 1.0F))
                : 1.0F;

        updateHoverState(mouseX, mouseY);
        watch.update(dt, effectiveParticipating(), watchCx, watchCy, watchR, motion, soundSink);

        int count = currentTabItems().length;
        for (int i = 0; i < 6; i++) {
            float target = (i < count && (i == hoveredRow || i == focusedRow)) ? 1.0F : 0.0F;
            rowHoverAnim[i] = motion ? SRETheme.approach(rowHoverAnim[i], target, dt, 16.0F) : target;
        }
        tipsKnob = motion ? SRETheme.approach(tipsKnob, snapshot.gameplayTipsEnabled() ? 1.0F : 0.0F, dt, 18.0F)
                : (snapshot.gameplayTipsEnabled() ? 1.0F : 0.0F);

        // 1. 高级月夜柔暗角底幕（微透实时 3D 大厅，保留干净呼吸感）
        renderAtmosphere(g);

        // 2. 顶部极简无框抬头（左铭牌 + 右实时候车播报）
        renderTopEditorialWhisper(g);

        // 3. 左侧主角：瑞士镂空黄铜大怀表机芯（7 枚真齿比齿轮 + 表冠 + 4 档表圈 + 陀飞轮）
        renderGrandTourbillonWatch(g);

        // 4. 右侧无框弧形目录（4~6 项舒展排布 + 怀表游丝连线）
        renderArcEditorialList(g);

        // 5. 底部极简双角锚点（左下旅客头像战绩牌 + 右下常驻返回/离开）
        renderBottomAnchors(g);

        // 6. 时间超频电弧微粒与 Chronostasis 时停光波
        renderTemporalFx(g);
    }

    // ══════════════════════════════════════════════════════════════════
    // 1. 高级月夜柔暗角底幕（55%+ 呼吸感留白）
    // ══════════════════════════════════════════════════════════════════

    private void renderAtmosphere(GuiGraphics g) {
        // 左侧更通透以透过镂空怀表看见实时 3D 大厅，右侧微暗以保证无框文字如刀刻般锐利
        BufferBuilder bg = CinemaUiBridge.beginQuads(g);
        Matrix4f m = g.pose().last().pose();
        int leftTint = SRETheme.withAlpha(0xFF090B14, 0.44F * introAlpha);
        int rightTint = SRETheme.withAlpha(0xFF0A0912, 0.72F * introAlpha);
        CinemaUiBridge.putHGradient(bg, m, 0, 0, width, height, leftTint, rightTint);
        CinemaUiBridge.finishBatch(bg, false);
        CinemaUiBridge.drawCinemaVignette(g, width, height, 0.68F * introAlpha);

        // 时停时的极克制冷蓝星幕微染
        if (watch.freezeBlend() > 0.01F) {
            g.fill(0, 0, width, height, SRETheme.withAlpha(0xFF1A355C, 0.16F * watch.freezeBlend() * introAlpha));
        }
    }

    // ══════════════════════════════════════════════════════════════════
    // 2. 顶部极简无框抬头（无矩形顶栏！）
    // ══════════════════════════════════════════════════════════════════

    private void renderTopEditorialWhisper(GuiGraphics g) {
        int y = 11;
        int leftX = profileX;
        CinemaUiBridge.drawDiamond(g, leftX + 4, y + 4, 3, SRETheme.withAlpha(SRETheme.GILT, introAlpha));
        drawText(g, "午夜特快 · 陀飞轮总枢", leftX + 12, y, SRETheme.withAlpha(SRETheme.GILT, 0.94F * introAlpha));

        String status = "候车 " + snapshot.readyCount() + "/" + snapshot.participatingCount()
                + "  |  " + snapshot.lobbyStatusSummary()
                + (width >= 720 ? ("  |  路线: " + snapshot.showcaseMapName()) : "")
                + "  |  " + snapshot.connectionText();
        int maxStatusW = Math.max(80, width - (leftX + 140) - 18);
        String clipped = clipText(status, maxStatusW);
        drawText(g, clipped, width - font.width(clipped) - 16, y,
                SRETheme.withAlpha(SRETheme.IVORY, 0.80F * introAlpha));

        // 顶部单条极细渐隐黄铜丝线
        BufferBuilder line = CinemaUiBridge.beginQuads(g);
        Matrix4f m = g.pose().last().pose();
        int goldMid = SRETheme.withAlpha(SRETheme.GOLD_DIM, 0.48F * introAlpha);
        int goldZero = SRETheme.withAlpha(SRETheme.GOLD_DIM, 0.0F);
        CinemaUiBridge.putHGradient(line, m, leftX, y + 12, width * 0.50F, y + 13, goldZero, goldMid);
        CinemaUiBridge.putHGradient(line, m, width * 0.50F, y + 12, width - 16, y + 13, goldMid, goldZero);
        CinemaUiBridge.finishBatch(line, false);
    }

    // ══════════════════════════════════════════════════════════════════
    // 3. 左侧主角：瑞士镂空黄铜大怀表机芯
    // ══════════════════════════════════════════════════════════════════

    private void renderGrandTourbillonWatch(GuiGraphics g) {
        float trem = watch.watchTremor() * 1.8F;
        float tx = trem > 0.05F ? Mth.sin(timeSec * 84.0F) * trem : 0.0F;
        float ty = trem > 0.05F ? Mth.cos(timeSec * 96.0F) * trem * 0.7F : 0.0F;
        float cx = watchCx + tx;
        float cy = watchCy + ty;
        float r = watchR;
        boolean participating = effectiveParticipating();
        int stateColor = watch.isTimeFrozen() ? 0xFF8EC8FF : (participating ? SRETheme.GREEN : SRETheme.AMBER);
        int white = SRETheme.withAlpha(0xFFFFFFFF, introAlpha);

        // 怀表背后极柔和的暖金 / 参战态光晕
        CinemaUiBridge.fillRadialGlow(g, cx, cy, r * 1.32F, r * 1.32F,
                SRETheme.withAlpha(stateColor, (0.14F + watch.overclockBlend() * 0.18F) * introAlpha),
                SRETheme.withAlpha(stateColor, 0.0F), true);

        // 12 点钟顶部实体发条表冠（按压下沉物理 + 参战上弦微光）
        float crownY = crownCy + watch.crownPress() * 4.5F + ty;
        if (hoveredCrown || watch.crownGlow() > 0.3F) {
            CinemaUiBridge.fillRadialGlow(g, cx, crownY, crownW * 0.82F, crownH * 0.75F,
                    SRETheme.withAlpha(stateColor, (hoveredCrown ? 0.45F : 0.24F) * introAlpha),
                    SRETheme.withAlpha(stateColor, 0.0F), true);
        }
        SalonSculptAssets.draw(g, Art.WATCH_CROWN,
                Math.round(cx - crownW * 0.5F), Math.round(crownY - crownH * 0.5F),
                Math.round(crownW), Math.round(crownH), white);

        // 表冠旁极简无框参战状态铭牌（点击表冠即可上弦切换！）
        String crownTag = watch.isTimeFrozen() ? "时间静止 [T]"
                : (participating ? "满弦 · 准点登车" : "卸弦 · 暂留站台");
        int tagX = Math.round(cx + crownW * 0.58F);
        int tagY = Math.round(crownY - 4.0F);
        CinemaUiBridge.drawDiamond(g, tagX, tagY + 4, 3, SRETheme.withAlpha(stateColor, introAlpha));
        drawText(g, crownTag, tagX + 8, tagY,
                SRETheme.withAlpha(hoveredCrown ? SRETheme.GILT : stateColor, 0.94F * introAlpha));

        // === 内部 5 枚真齿比正反咬合镂空齿轮（背景直接镂空透出 3D 大厅！） ===
        float gearAlpha = (0.94F - watch.freezeBlend() * 0.12F) * introAlpha;
        int gearTint = watch.freezeBlend() > 0.05F
                ? SRETheme.withAlpha(SRETheme.blendColors(0xFFFFFFFF, 0xFFB8DCFF, watch.freezeBlend() * 0.65F), gearAlpha)
                : SRETheme.withAlpha(0xFFFFFFFF, gearAlpha);

        // 1) 主发条大轮 (24齿, 左下)
        SalonSculptAssets.drawRotated(g, Art.GEAR_MAIN_24,
                cx - r * 0.29F, cy + r * 0.19F, r * 0.78F, r * 0.78F, watch.gearMainDeg(), gearTint);
        // 2) 二轮 (18齿, 左上，玫瑰金，与主轮精准反啮合)
        SalonSculptAssets.drawRotated(g, Art.GEAR_SECOND_18,
                cx - r * 0.22F, cy - r * 0.30F, r * 0.62F, r * 0.62F, watch.gearSecondDeg(), gearTint);
        // 3) 过轮 (12齿, 右上，与二轮正啮合)
        SalonSculptAssets.drawRotated(g, Art.GEAR_THIRD_12,
                cx + r * 0.26F, cy - r * 0.28F, r * 0.48F, r * 0.48F, watch.gearThirdDeg(), gearTint);
        // 4) 秒轮 (16齿, 右下，烤蓝钢，与过轮反啮合)
        SalonSculptAssets.drawRotated(g, Art.GEAR_FOURTH_16,
                cx + r * 0.31F, cy + r * 0.18F, r * 0.56F, r * 0.56F, watch.gearFourthDeg(), gearTint);
        // 5) 15 齿步进擒纵轮 (6 点钟独立小视窗，4Hz 精准滴答步进!)
        SalonSculptAssets.drawRotated(g, Art.GEAR_ESCAPE_15,
                cx, cy + r * 0.46F, r * 0.42F, r * 0.42F, watch.gearEscapeDeg(), gearTint);

        // === 镂空机芯主夹板弧桥（带 4 颗红宝石轴承） ===
        SalonSculptAssets.draw(g, Art.WATCH_BRIDGE,
                Math.round(cx - r * 0.90F), Math.round(cy - r * 0.90F),
                Math.round(r * 1.80F), Math.round(r * 1.80F), white);

        // === 中央宝玑三臂陀飞轮旋转笼（长按触发 14× 时间超频！） ===
        if (hoveredCenterCage || watch.overclockBlend() > 0.04F) {
            float gR = r * (0.42F + watch.overclockBlend() * 0.28F);
            int ocCol = watch.overclockBlend() > 0.1F ? 0xFF9CD4FF : SRETheme.GILT;
            CinemaUiBridge.fillRadialGlow(g, cx, cy, gR, gR,
                    SRETheme.withAlpha(ocCol, (0.28F + watch.overclockBlend() * 0.42F) * introAlpha),
                    SRETheme.withAlpha(ocCol, 0.0F), true);
        }
        SalonSculptAssets.drawRotated(g, Art.TOURBILLON_CAGE, cx, cy, r * 0.64F, r * 0.64F,
                watch.tourbillonDeg(), gearTint);

        // === 宝玑月牙指针组（实时走时 + 超频偏移 + 时停定格） ===
        float hW = r * 0.15F, hH = r * 0.78F;
        SalonSculptAssets.drawRotated(g, Art.HAND_HOUR, cx, cy, hW, hH, watch.hourHandDeg(), white);
        SalonSculptAssets.drawRotated(g, Art.HAND_MINUTE, cx, cy, r * 0.13F, r * 1.00F, watch.minuteHandDeg(), white);
        SalonSculptAssets.drawRotated(g, Art.HAND_SECOND, cx, cy, r * 0.10F, r * 1.06F, watch.secondHandDeg(), white);

        // === 精雕外圈表壳 ===
        SalonSculptAssets.draw(g, Art.WATCH_BEZEL,
                Math.round(cx - r), Math.round(cy - r),
                Math.round(r * 2.0F), Math.round(r * 2.0F), white);

        // === 外圈发光表圈游标弧与 4 档罗马刻度铭标 ===
        BufferBuilder arcBuf = CinemaUiBridge.beginQuads(g);
        Matrix4f m = g.pose().last().pose();
        // 参战状态微光内轨（表圈内缘一圈柔和翠绿/琥珀能量弧）
        CinemaUiBridge.putArc(arcBuf, m, cx, cy, r * 0.77F, r * 0.79F, -90.0F,
                participating ? 360.0F : 140.0F,
                SRETheme.withAlpha(stateColor, 0.34F * introAlpha), 48);
        // 当前选中档位的炽烈黄铜旋转游标弧（随表圈拖动/切档丝滑滑动！）
        float selDeg = watch.selectorDeg();
        CinemaUiBridge.putArc(arcBuf, m, cx, cy, r * 0.99F, r * 1.04F, selDeg - 14.0F, 28.0F,
                SRETheme.withAlpha(SRETheme.GILT, (hoveredBezelRing || watch.isBezelDragging() ? 0.98F : 0.84F) * introAlpha), 20);
        // 游标外尖菱形指针
        float selRad = selDeg * Mth.DEG_TO_RAD;
        CinemaUiBridge.putDiamond(arcBuf, m,
                cx + Mth.cos(selRad) * (r * 1.05F), cy + Mth.sin(selRad) * (r * 1.05F),
                3.6F, SRETheme.withAlpha(0xFFFFF6D6, introAlpha));
        CinemaUiBridge.finishBatch(arcBuf, true);

        // 4 枚外圈罗马刻度档位标（含跨页未读邮件红宝石灯 & 旅途 UP 金点！）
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

            // 跨档位红宝石未读邮件提示 / 旅途金点提示
            if (i == 1 && mailAlert) {
                float p = 0.72F + 0.28F * Mth.sin(timeSec * 6.0F);
                CinemaUiBridge.drawDiamond(g, bx + bw + 4, by + bh / 2, 3, SRETheme.withAlpha(SRETheme.SIGNAL, p * introAlpha));
            } else if (i == 0 && voyageAlert && !active) {
                CinemaUiBridge.drawDiamond(g, bx + bw + 4, by + bh / 2, 2, SRETheme.withAlpha(SRETheme.GILT, 0.85F * introAlpha));
            }
        }

        // 悬停中央陀飞轮时的克制小提示
        if (hoveredCenterCage && !watch.isOverclockHolding()) {
            drawCentered(g, "按住超频", Math.round(cx), Math.round(cy + r * 0.24F),
                    SRETheme.withAlpha(SRETheme.GILT, 0.88F * introAlpha));
        } else if (watch.isOverclockHolding()) {
            drawCentered(g, "时间超频 14x", Math.round(cx), Math.round(cy + r * 0.24F),
                    SRETheme.withAlpha(0xFFB4E2FF, introAlpha));
        }
    }

    // ══════════════════════════════════════════════════════════════════
    // 4. 右侧无框杂志级弧形目录（仅 4~6 项，优雅贴合怀表圆弧！）
    // ══════════════════════════════════════════════════════════════════

    private void renderArcEditorialList(GuiGraphics g) {
        int tab = watch.activeTab();
        String[] items = TAB_ITEMS[tab];
        int headerY = listTopY - 24;

        // 档位标题与极简 4 点页码指示
        drawText(g, TAB_HEADLINES[tab], listBaseX, headerY, SRETheme.withAlpha(SRETheme.GILT, introAlpha));
        String sub = TAB_SUBTITLES[tab];
        if (listW >= 220) {
            drawText(g, sub, listBaseX + listW - font.width(sub), headerY + 1,
                    SRETheme.withAlpha(SRETheme.MUTED, 0.65F * introAlpha));
        }
        // 极细渐隐黄铜分隔丝线
        BufferBuilder rule = CinemaUiBridge.beginQuads(g);
        Matrix4f m = g.pose().last().pose();
        CinemaUiBridge.putHGradient(rule, m, listBaseX, headerY + 13, listBaseX + listW, headerY + 14,
                SRETheme.withAlpha(SRETheme.GOLD, 0.72F * introAlpha), SRETheme.withAlpha(SRETheme.GOLD, 0.0F));
        CinemaUiBridge.finishBatch(rule, false);

        // 垂直居中当前档位的 4~6 条条目，保持极高呼吸感
        int totalH = items.length * rowH + Math.max(0, items.length - 1) * rowGap;
        int availH = (height - 48) - listTopY;
        int startY = listTopY + Math.max(0, (availH - totalH) / 3);
        float swap = watch.listSwapProgress();

        for (int i = 0; i < items.length; i++) {
            String id = items[i];
            float itemT = Mth.clamp((swap - i * 0.085F) / 0.52F, 0.0F, 1.0F);
            float ease = SRETheme.easeOutCubic(itemT);
            float rowAlpha = introAlpha * ease;
            if (rowAlpha <= 0.02F) continue;

            int ry = startY + i * (rowH + rowGap);
            int rx = rowLeftX(ry + rowH / 2) + Math.round((1.0F - ease) * 16.0F + rowHoverAnim[i] * 10.0F);
            int rw = Math.max(120, listBaseX + listW - rx + Math.round(rowHoverAnim[i] * 6.0F));
            float hov = rowHoverAnim[i];
            boolean locked = isLockedAdmin(id);
            int accent = itemAccent(id);

            // 若悬停该行：从怀表外圈游标引出一条极细腻的鎏金游丝连线直指本行钻石灯！
            if (hov > 0.06F) {
                float selRad = watch.selectorDeg() * Mth.DEG_TO_RAD;
                float sx = watchCx + Mth.cos(selRad) * (watchR * 1.05F);
                float sy = watchCy + Mth.sin(selRad) * (watchR * 1.05F);
                BufferBuilder tether = CinemaUiBridge.beginQuads(g);
                CinemaUiBridge.putStrokeSegment(tether, m, sx, sy, rx - 4.0F, ry + rowH * 0.5F, 1.15F,
                        SRETheme.withAlpha(accent, 0.45F * hov * rowAlpha));
                CinemaUiBridge.finishBatch(tether, true);
            }

            // 无框渐变丝绒底带（左实右渐隐透明，零笨重方框！）
            BufferBuilder strip = CinemaUiBridge.beginQuads(g);
            int leftBg = hov > 0.05F
                    ? SRETheme.withAlpha(SRETheme.blendColors(0xFF201A26, accent, 0.22F * hov), (0.68F + hov * 0.20F) * rowAlpha)
                    : SRETheme.withAlpha(0xFF15121D, 0.52F * rowAlpha);
            int rightBg = SRETheme.withAlpha(0xFF121018, 0.06F * rowAlpha);
            CinemaUiBridge.putHGradient(strip, m, rx, ry, rx + rw, ry + rowH, leftBg, rightBg);
            // 底部极细渐隐金属下划线
            int lineCol = SRETheme.withAlpha(hov > 0.25F ? accent : SRETheme.BORDER, (0.36F + hov * 0.56F) * rowAlpha);
            CinemaUiBridge.putHGradient(strip, m, rx, ry + rowH - 1, rx + rw, ry + rowH, lineCol, SRETheme.withAlpha(lineCol, 0.0F));
            CinemaUiBridge.finishBatch(strip, false);

            // 左侧呼吸钻石标记
            CinemaUiBridge.drawDiamond(g, rx + 8, ry + rowH / 2, hov > 0.35F ? 4 : 3,
                    SRETheme.withAlpha(locked ? SRETheme.BRONZE : (hov > 0.25F ? SRETheme.GILT : accent), rowAlpha));

            // 右侧专属微件预留宽度
            int rightReserve = renderItemRightWidget(g, id, rx, ry, rw, rowH, hov, rowAlpha);

            // 主标题与简洁副标（防重叠自动裁切）
            int titleX = rx + 18;
            int maxTitleW = Math.max(40, rw - 24 - rightReserve);
            String title = clipText(itemTitle(id), maxTitleW);
            int titleCol = locked ? SRETheme.MUTED : (hov > 0.25F ? 0xFFFFF7DC : SRETheme.IVORY);
            int titleY = rowH >= 34 ? (ry + 6) : (ry + (rowH - font.lineHeight) / 2 + 1);
            drawText(g, title, titleX, titleY, SRETheme.withAlpha(titleCol, rowAlpha));

            if (rowH >= 34) {
                String desc = itemSubtitle(id);
                if (!desc.isEmpty()) {
                    drawText(g, clipText(desc, maxTitleW), titleX, titleY + 12,
                            SRETheme.withAlpha(hov > 0.3F ? SRETheme.GILT : SRETheme.MUTED, 0.86F * rowAlpha));
                }
            }
        }
    }

    /** 渲染每行右侧专属动态徽件，并返回预留像素宽度。 */
    private int renderItemRightWidget(GuiGraphics g, String id, int rx, int ry, int rw, int rh,
                                      float hov, float alpha) {
        if ("role_rate_up".equals(id)) {
            ResourceLocation sprite = snapshot.rateUpRoleId() != null
                    ? RoleFlagRenderer.resolveRoleSpriteById(snapshot.rateUpRoleId())
                    : RoleFlagRenderer.resolveRoleSprite(null);
            RoleFlagRenderer.drawMiniCrestFlag(g, sprite, rx + rw - 16, ry + rh * 0.5F,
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
                String txt = badge > 99 ? "99+" : (badge + " 未读");
                int bw = font.width(txt) + 10;
                int bx = rx + rw - bw - 6;
                int by = ry + (rh - 13) / 2;
                UiSurface.roundRect(g, bx, by, bx + bw, by + 13, 6, SRETheme.withAlpha(SRETheme.SIGNAL, alpha));
                drawText(g, txt, bx + 5, by + 3, SRETheme.withAlpha(0xFFFFFFFF, alpha));
                return bw + 12;
            }
            return 8;
        }
        if ("events".equals(id) && snapshot.activeEventCount() > 0) {
            String txt = snapshot.activeEventCount() + " 进行中";
            int bw = font.width(txt) + 10;
            int bx = rx + rw - bw - 6;
            int by = ry + (rh - 13) / 2;
            UiSurface.roundRect(g, bx, by, bx + bw, by + 13, 6, SRETheme.withAlpha(SRETheme.GOLD, 0.88F * alpha));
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
            String txt = p ? "已参加" : "已休整";
            int col = p ? SRETheme.GREEN : SRETheme.AMBER;
            int bw = font.width(txt) + 10;
            int bx = rx + rw - bw - 6;
            int by = ry + (rh - 13) / 2;
            UiSurface.roundBorder(g, bx, by, bx + bw, by + 13, 4, 1, SRETheme.withAlpha(col, 0.85F * alpha));
            drawText(g, txt, bx + 5, by + 3, SRETheme.withAlpha(col, alpha));
            return bw + 12;
        }
        if (isLockedAdmin(id)) {
            String txt = "需权限";
            int bw = font.width(txt) + 8;
            drawText(g, txt, rx + rw - bw - 4, ry + (rh - font.lineHeight) / 2 + 1,
                    SRETheme.withAlpha(SRETheme.MUTED, 0.70F * alpha));
            return bw + 10;
        }
        if (hov > 0.15F) {
            drawText(g, ">", rx + rw - 12, ry + (rh - font.lineHeight) / 2 + 1,
                    SRETheme.withAlpha(SRETheme.GILT, hov * alpha));
        }
        return 18;
    }

    /** 计算右侧条目左端沿怀表右侧圆弧的优雅内切 X 坐标。 */
    private int rowLeftX(int rowCenterY) {
        float dy = (rowCenterY - watchCy) / Math.max(40.0F, watchR * 1.45F);
        float curve = Mth.clamp(dy * dy, 0.0F, 1.0F) * Math.min(22.0F, width * 0.025F);
        return listBaseX - Math.round(curve);
    }

    // ══════════════════════════════════════════════════════════════════
    // 5. 底部极简双角锚点（左下头像战绩铭牌 + 右下常驻返回/离开）
    // ══════════════════════════════════════════════════════════════════

    private void renderBottomAnchors(GuiGraphics g) {
        // 左下极简旅客铭牌（点击直达详细战绩）
        int av = 22;
        UiSurface.roundBorder(g, profileX - 1, profileY + 1, profileX + av + 1, profileY + av + 3, 3, 1,
                SRETheme.withAlpha(hoveredProfile ? SRETheme.GILT : SRETheme.GOLD, 0.85F * introAlpha));
        UiSurface.drawPlayerAvatar(g, snapshot.playerUuid(), profileX, profileY + 2, av, introAlpha, false);
        int tx = profileX + av + 7;
        drawText(g, clipText(snapshot.playerName(), profileW - av - 10), tx, profileY + 2,
                SRETheme.withAlpha(hoveredProfile ? SRETheme.GILT : SRETheme.IVORY, introAlpha));
        drawText(g, clipText("累计 " + snapshot.daysPlayed() + " 天 · 胜 " + snapshot.totalWins() + "/" + snapshot.totalGames() + " 局",
                profileW - av - 10), tx, profileY + 13,
                SRETheme.withAlpha(SRETheme.MUTED, 0.88F * introAlpha));

        // 怀表正下方一句极克制的把玩提示
        String watchTip = width >= 720
                ? "拖转表圈/滚轮切档 · 点表冠参战 · 按住表芯超频 · [T]时停"
                : "滚轮切档 · 点表冠参战 · [T]时停";
        drawCentered(g, watchTip, Math.round(watchCx), Math.min(profileY - 12, Math.round(watchCy + watchR + 10)),
                SRETheme.withAlpha(SRETheme.MUTED, 0.68F * introAlpha));

        // 右下常驻返回游戏主按条
        int rTop = hoveredResume ? 0xEE46311E : 0xD4231B1B;
        int rBot = hoveredResume ? 0xF2251912 : 0xE0141118;
        g.fillGradient(resumeX, resumeY, resumeX + resumeW, resumeY + resumeH,
                SRETheme.scaleAlpha(rTop, introAlpha), SRETheme.scaleAlpha(rBot, introAlpha));
        UiSurface.roundBorder(g, resumeX, resumeY, resumeX + resumeW, resumeY + resumeH, 4, 1,
                SRETheme.withAlpha(hoveredResume ? SRETheme.GILT : SRETheme.GOLD, introAlpha));
        drawCentered(g, "返回游戏  [E]", resumeX + resumeW / 2, resumeY + (resumeH - font.lineHeight) / 2 + 1,
                SRETheme.withAlpha(hoveredResume ? 0xFFFFF6D6 : SRETheme.GILT, introAlpha));

        // 旁侧极简离开大厅键
        int lTop = hoveredLeave ? 0xEE4A1C24 : 0xCC1E1319;
        g.fillGradient(leaveX, leaveY, leaveX + leaveW, leaveY + leaveH,
                SRETheme.scaleAlpha(lTop, introAlpha), SRETheme.scaleAlpha(0xD8110C12, introAlpha));
        UiSurface.roundBorder(g, leaveX, leaveY, leaveX + leaveW, leaveY + leaveH, 4, 1,
                SRETheme.withAlpha(hoveredLeave ? SRETheme.EMBER : SRETheme.WAX, introAlpha));
        drawCentered(g, "离开", leaveX + leaveW / 2, leaveY + (leaveH - font.lineHeight) / 2 + 1,
                SRETheme.withAlpha(hoveredLeave ? SRETheme.IVORY : SRETheme.MUTED, introAlpha));
    }

    // ══════════════════════════════════════════════════════════════════
    // 6. 时间超频电弧微粒与 Chronostasis 时停光波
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
    // 命中测试与键鼠交互（拨表圈 / 滚轮 / 表冠上弦 / 超频 / 时停）
    // ══════════════════════════════════════════════════════════════════

    private void updateHoverState(int mouseX, int mouseY) {
        hoveredTabBtn = -1;
        hoveredRow = -1;
        hoveredCrown = Math.abs(mouseX - crownCx) <= crownW * 0.56F + 48.0F
                && Math.abs(mouseY - crownCy) <= crownH * 0.58F
                && mouseX >= crownCx - crownW * 0.58F;
        float dist = Mth.sqrt((mouseX - watchCx) * (mouseX - watchCx) + (mouseY - watchCy) * (mouseY - watchCy));
        hoveredCenterCage = !hoveredCrown && dist <= watchR * 0.34F;
        hoveredBezelRing = !hoveredCrown && dist >= watchR * 0.72F && dist <= watchR * 1.12F;
        hoveredProfile = mouseX >= profileX && mouseX <= profileX + profileW
                && mouseY >= profileY && mouseY <= profileY + profileH;
        hoveredResume = mouseX >= resumeX && mouseX <= resumeX + resumeW
                && mouseY >= resumeY && mouseY <= resumeY + resumeH;
        hoveredLeave = mouseX >= leaveX && mouseX <= leaveX + leaveW
                && mouseY >= leaveY && mouseY <= leaveY + leaveH;

        for (int i = 0; i < TourbillonWatchEngine.TAB_COUNT; i++) {
            if (mouseX >= tabHitX[i] && mouseX <= tabHitX[i] + tabHitW[i]
                    && mouseY >= tabHitY[i] && mouseY <= tabHitY[i] + tabHitH[i]) {
                hoveredTabBtn = i;
                break;
            }
        }

        String[] items = currentTabItems();
        int totalH = items.length * rowH + Math.max(0, items.length - 1) * rowGap;
        int availH = (height - 48) - listTopY;
        int startY = listTopY + Math.max(0, (availH - totalH) / 3);
        for (int i = 0; i < items.length; i++) {
            int ry = startY + i * (rowH + rowGap);
            int rx = rowLeftX(ry + rowH / 2);
            if (mouseX >= rx - 4 && mouseX <= listBaseX + listW + 14 && mouseY >= ry && mouseY <= ry + rowH) {
                hoveredRow = i;
                break;
            }
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) {
            return false;
        }
        // 1. 外圈 4 档罗马刻度直接点击切档
        if (hoveredTabBtn >= 0) {
            focusedRow = -1;
            watch.selectTab(hoveredTabBtn, soundSink);
            return true;
        }
        // 2. 顶部 12 点钟表冠：单按上弦切参战，连按双击触发 Chronostasis 时停！
        if (hoveredCrown) {
            boolean triggeredFreeze = watch.pressCrown(watchCx, watchCy, soundSink);
            if (!triggeredFreeze) {
                activate("participation");
            }
            return true;
        }
        // 3. 长按中央陀飞轮触发 14× 时间超频！
        if (hoveredCenterCage) {
            watch.setOverclockHolding(true);
            playSound(TMMSounds.UI_RISER, 1.45F, 0.28F);
            return true;
        }
        // 4. 抓着外圈表盘开始物理拖转（像旋机械表圈/老式拨号盘！）
        if (hoveredBezelRing) {
            watch.beginBezelDrag(watchCx, watchCy, mouseX, mouseY);
            return true;
        }
        // 5. 右侧弧形目录项 0 延迟秒进
        if (hoveredRow >= 0 && hoveredRow < currentTabItems().length) {
            activate(currentTabItems()[hoveredRow]);
            return true;
        }
        // 6. 底部锚点
        if (hoveredProfile) {
            activate("player_stats");
            return true;
        }
        if (hoveredResume) {
            activate("resume");
            return true;
        }
        if (hoveredLeave) {
            activate("disconnect");
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (button == 0 && watch.isBezelDragging()) {
            watch.dragBezel(watchCx, watchCy, mouseX, mouseY, soundSink);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0) {
            if (watch.isBezelDragging()) {
                watch.endBezelDrag();
                return true;
            }
            if (watch.isOverclockHolding()) {
                watch.setOverclockHolding(false);
                return true;
            }
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (Math.abs(scrollY) > 0.01) {
            focusedRow = -1;
            watch.cycleTab(scrollY < 0 ? 1 : -1, soundSink);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (minecraft.options.keyInventory.matches(keyCode, scanCode)) {
            onClose();
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_T) {
            watch.toggleChronostasis(watchCx, watchCy, soundSink);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_TAB || keyCode == GLFW.GLFW_KEY_RIGHT || keyCode == GLFW.GLFW_KEY_D) {
            focusedRow = 0;
            watch.cycleTab(1, soundSink);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_LEFT || keyCode == GLFW.GLFW_KEY_A) {
            focusedRow = 0;
            watch.cycleTab(-1, soundSink);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_DOWN || keyCode == GLFW.GLFW_KEY_S) {
            int n = currentTabItems().length;
            focusedRow = (focusedRow + 1 + n) % n;
            playSound(SoundEvents.UI_BUTTON_CLICK.value(), 1.38F, 0.14F);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_UP || keyCode == GLFW.GLFW_KEY_W) {
            int n = currentTabItems().length;
            focusedRow = (focusedRow <= 0 ? n - 1 : focusedRow - 1);
            playSound(SoundEvents.UI_BUTTON_CLICK.value(), 1.38F, 0.14F);
            return true;
        }
        if ((keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER || keyCode == GLFW.GLFW_KEY_SPACE)
                && focusedRow >= 0 && focusedRow < currentTabItems().length) {
            activate(currentTabItems()[focusedRow]);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(null);
    }

    @Override
    public void removed() {
        watch.resetInteraction();
        super.removed();
    }

    // ══════════════════════════════════════════════════════════════════
    // 全部 20 项大厅功能直达路由
    // ══════════════════════════════════════════════════════════════════

    private String[] currentTabItems() {
        return TAB_ITEMS[watch.activeTab()];
    }

    private void activate(String id) {
        if (id == null) return;
        switch (id) {
            case "resume", "disconnect" -> {
                playClick();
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
                    watch.triggerLockedJolt(watchCx, watchCy);
                    playSound(TMMSounds.ITEM_REVOLVER_CLICK, 0.80F, 0.55F);
                    tellPermission();
                }
            }
            case "role_rotation" -> {
                if (snapshot.operator()) {
                    playClick();
                    minecraft.setScreen(new RoleRosterEditScreen());
                } else {
                    watch.triggerLockedJolt(watchCx, watchCy);
                    playSound(TMMSounds.ITEM_REVOLVER_CLICK, 0.80F, 0.55F);
                    tellPermission();
                }
            }
            default -> {
            }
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
            case "participation" -> effectiveParticipating() ? "当前已加入发车队列（可点表冠切换）" : "当前处于站台休整态（可点表冠加入）";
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
