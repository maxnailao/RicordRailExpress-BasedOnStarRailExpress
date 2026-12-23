package io.wifi.starrailexpress.client.gui.screen.ingame;

import com.mojang.blaze3d.vertex.BufferBuilder;
import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.client.gui.lobby.LobbyMenuRegistry;
import io.wifi.starrailexpress.client.gui.lobby.LobbyMenuRegistry.GearGroupSpec;
import io.wifi.starrailexpress.client.gui.lobby.LobbyMenuRegistry.GearWidgetKind;
import io.wifi.starrailexpress.client.gui.lobby.LobbyMenuRegistry.MenuGearSpec;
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

import java.util.List;
import java.util.Locale;

/**
 * <b>表芯即菜单 · 无限行星齿轮环（Calibre Orrery Infinite）大厅主菜单</b>。
 *
 * <p>
 * 彻底抛弃传统竖排列表与普通方框按钮，将整套大厅主菜单铸造为一台一体化运转的瑞士天文大复杂机械仪：
 * <ul>
 *     <li><b>行星功能齿轮阵（彻底取代文字列表）</b>：右侧紧贴主怀表 72 齿外圈交错外啮合着一排行星功能齿轮，
 *     外圈金属齿环与主怀表实时双向咬合旋转，中央劳斯莱斯式悬浮轴心盖水平静止展示锐利中文名与专属机械微件；
 *     悬停单颗齿轮时，主表烤蓝钢追针瞬间弹射瞄准、齿轮离合刹停放大并顺切线滑出黄铜游标详情卡；</li>
 *     <li><b>数据驱动无限拓展</b>：所有入口与分类均由 {@link LobbyMenuRegistry} 声明式注册；单一档位超过 6 颗时
 *     自动激活行星链轮滚轮/拖拽滚动与弧形进度齿条，新增分类档位自动在右上机械变速滑槽中均匀排布；</li>
 *     <li><b>全场物理一体化联动</b>：手抓主表指针倒拨时间带动所有功能齿轮逆转（12:00 触发威斯敏斯特午夜钟声）；
 *     长按中央陀飞轮 14× 超频带动所有功能齿轮飙转；8 点烤蓝钢止秒拨片连同右侧功能齿轮一并凝固；
 *     无权限管理项真实插入烤蓝钢锁死销钉卡死齿轮不转；</li>
 *     <li><b>100% 纯鼠标把玩</b>：彻底移除方向键 / WASD / Tab / 回车 / 空格 / 快捷键选单与点击，键盘仅留 {@code E}/{@code ESC} 关屏；</li>
 *     <li><b>零干扰右键制表师寸镜</b>：按住鼠标右键浮现黄铜寸镜，扫视主表零件或任意功能齿轮查看制表铭文与实时大厅数据。</li>
 * </ul>
 * 与对局背包 {@link LimitedInventoryScreen} 严格分离。
 * </p>
 */
public final class MenuHubScreen extends Screen {

    private static final long SNAPSHOT_INTERVAL_MS = 500L;
    private static final float ORBIT_ANGLE_STEP_DEG = 17.5F;

    private static final String[] CORE_GEAR_NAMES = {
            "主发条大轮 · 24T 黄铜",
            "中心二轮 · 18T 玫瑰金",
            "传动过轮 · 12T 黄铜",
            "瞬跳秒轮 · 16T 烤蓝钢",
            "棘爪擒纵轮 · 15T 玫瑰金"
    };

    private final TourbillonWatchEngine watch = new TourbillonWatchEngine();
    private final FrameClock clock = new FrameClock();

    private SalonLiveDataSnapshot snapshot;
    private long openedAtMs;
    private long lastSnapshotMs;
    private float timeSec;
    private float introAlpha;
    private boolean firstOpenDone;
    private boolean autoReminderDone;

    // 左侧主怀表与复杂附件几何
    private float watchCx, watchCy, watchR;
    private float crownCx, crownCy, crownW, crownH;
    private float slideCx, slideCy, slideW, slideH;
    private float leverCx, leverCy, leverW, leverH, leverHandleX, leverHandleY;
    private float moonCx, moonCy, moonW, moonH;

    // 右侧无限行星功能齿轮环几何
    private float satGearR;
    private float orbitInnerR;
    private float orbitOuterR;

    // 右上机械变速箱档位滑槽（支持任意数量分类动态等分）
    private int gearboxX, gearboxY, gearboxW, gearboxH;
    private int[] tabBtnX = new int[0];
    private int[] tabBtnW = new int[0];

    // 无限链轮滚动上下步进箭扣（仅超 6 颗时启用）
    private int scrollUpCx, scrollUpCy, scrollDownCx, scrollDownCy, scrollBtnR;

    // 底部金属外件：左下表链吊坠、6 点主表底沿月牙合盖弹扣与红漆释放销
    private int profileX, profileY, profileW, profileH;
    private int claspX, claspY, claspW, claspH;
    private int leaveX, leaveY, leaveW, leaveH;

    // 纯鼠标悬停态
    private int hoveredTabBtn = -1;
    private int hoveredSatIndex = -1;
    private int hoveredCoreGear = -1;
    private int hoveredHand = 0; // 0=无, 1=分针, 2=时针
    private boolean hoveredCrown;
    private boolean hoveredRepeaterSlide;
    private boolean hoveredHackingLever;
    private boolean hoveredMoonWindow;
    private boolean hoveredPowerGauge;
    private boolean hoveredCenterCage;
    private boolean hoveredBezelRing;
    private boolean hoveredScrollUp;
    private boolean hoveredScrollDown;
    private boolean hoveredProfile;
    private boolean prevHoveredProfile;
    private boolean hoveredClasp;
    private boolean hoveredLeave;
    private float tipsKnob = 1.0F;

    // 当帧可见行星齿轮缓存（动态扩容，支持任意数量按钮零上限）
    private float[] satPosX = new float[16];
    private float[] satPosY = new float[16];
    private float[] satAlphaCache = new float[16];
    private boolean[] satLockedCache = new boolean[16];

    private void ensureSatCache(int needed) {
        if (needed <= satPosX.length) return;
        int next = Math.max(needed, satPosX.length * 2);
        satPosX = new float[next];
        satPosY = new float[next];
        satAlphaCache = new float[next];
        satLockedCache = new boolean[next];
    }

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
            playSound(SoundEvents.CHAIN_HIT, 1.45F, 0.18F);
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
        public void onSatelliteClutchTick() {
            playSound(SoundEvents.NOTE_BLOCK_IRON_XYLOPHONE.value(), 1.68F, 0.12F);
        }

        @Override
        public void onRingScrollClick() {
            playSound(SoundEvents.UI_BUTTON_CLICK.value(), 1.54F, 0.18F);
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
        // 1. 左侧主大怀表黄金比例定位（640×360 ~ 2K 均留出完整 360° 机械附件呼吸空间）
        watchR = Mth.clamp(Math.min(width * 0.158F, height * 0.258F), 56.0F, 128.0F);
        watchCx = Mth.clamp(width * 0.228F, watchR + 34.0F, width * 0.28F);
        watchCy = height * 0.475F;

        // 2. 右侧双弧交错行星功能齿轮几何（中心距严格 > 2*satGearR 零重叠，且紧贴主表 72 齿外圈！）
        satGearR = Mth.clamp(watchR * 0.332F, 24.0F, 42.0F);
        orbitInnerR = watchR + satGearR + 2.0F;
        orbitOuterR = watchR + satGearR * 2.94F;

        // 3. 主表外壳附着机械件
        crownW = Mth.clamp(watchR * 0.42F, 28.0F, 50.0F);
        crownH = crownW * (92.0F / 108.0F);
        crownCx = watchCx;
        crownCy = watchCy - watchR - crownH * 0.25F;

        slideW = Mth.clamp(watchR * 0.21F, 14.0F, 25.0F);
        slideH = slideW * (84.0F / 34.0F);
        slideCx = watchCx - watchR - slideW * 0.26F;
        slideCy = watchCy - watchR * 0.06F;

        leverW = Mth.clamp(watchR * 0.45F, 30.0F, 52.0F);
        leverH = leverW * (34.0F / 64.0F);
        float leverRad = 146.0F * Mth.DEG_TO_RAD;
        leverCx = watchCx + Mth.cos(leverRad) * (watchR * 0.94F);
        leverCy = watchCy + Mth.sin(leverRad) * (watchR * 0.94F);
        leverHandleX = leverCx + Mth.cos(leverRad) * (leverW * 0.34F);
        leverHandleY = leverCy + Mth.sin(leverRad) * (leverW * 0.34F);

        moonW = watchR * 0.62F;
        moonH = moonW * (58.0F / 104.0F);
        moonCx = watchCx;
        moonCy = watchCy - watchR * 0.44F;

        // 4. 右上「机械变速箱滑槽」（自动适配任意分类数量！）
        int gCount = Math.max(1, LobbyMenuRegistry.groupCount());
        gearboxX = Math.round(watchCx + watchR * 0.68F);
        int maxGearboxW = Math.max(180, width - gearboxX - 18);
        gearboxW = Math.min(maxGearboxW, Math.max(220, gCount * 76));
        gearboxH = 20;
        gearboxY = 26;
        tabBtnX = new int[gCount];
        tabBtnW = new int[gCount];
        int segW = gearboxW / gCount;
        for (int i = 0; i < gCount; i++) {
            tabBtnX[i] = gearboxX + i * segW;
            tabBtnW[i] = (i == gCount - 1) ? (gearboxX + gearboxW - tabBtnX[i]) : segW;
        }

        // 5. 无限齿环滚动步进箭扣位置（仅当某档 > 6 颗按钮时绘制和响应）
        scrollBtnR = 11;
        float topRad = -53.0F * Mth.DEG_TO_RAD;
        float botRad = 53.0F * Mth.DEG_TO_RAD;
        float arrowOrbitR = (orbitInnerR + orbitOuterR) * 0.50F;
        scrollUpCx = Math.round(watchCx + Mth.cos(topRad) * arrowOrbitR);
        scrollUpCy = Math.max(gearboxY + gearboxH + 12, Math.round(watchCy + Mth.sin(topRad) * arrowOrbitR));
        scrollDownCx = Math.round(watchCx + Mth.cos(botRad) * arrowOrbitR);
        scrollDownCy = Math.min(height - 16, Math.round(watchCy + Mth.sin(botRad) * arrowOrbitR));

        // 6. 6 点主表底沿月牙合盖弹扣 & 旁侧微缩红漆释放销（彻底替代普通底部按钮）
        claspH = 22;
        claspW = Mth.clamp(Math.round(watchR * 1.18F), 96, 146);
        leaveW = 46;
        leaveH = claspH;
        int pairW = claspW + 6 + leaveW;
        claspX = Math.max(14, Math.round(watchCx - pairW * 0.5F));
        claspY = Math.min(height - 32, Math.round(watchCy + watchR + 10.0F));
        leaveX = claspX + claspW + 6;
        leaveY = claspY;

        // 7. 左下黄铜表链吊坠旅客铭牌（与 6 点合盖扣保持干净纵距）
        profileX = Math.max(14, Math.round(width * 0.025F));
        profileH = 24;
        profileY = height - profileH - 8;
        profileW = Mth.clamp(Math.round(width * 0.28F), 146, 224);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** 严格覆写空实现：绝不触发原版糊屏，清晰透出实时 3D 大厅。 */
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

        if (!autoReminderDone && timeSec > 0.45F) {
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

    // ══════════════════════════════════════════════════════════════════
    // 主渲染管线（纯 2D 瑞士天文机械大钟表）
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

        GearGroupSpec activeGroup = LobbyMenuRegistry.group(watch.activeTab());
        List<MenuGearSpec> items = activeGroup.items();
        int itemCount = items.size();

        // 计算当帧行星功能齿轮几何位置与锁死标记
        computeSatellitePositions(items, watch.ringScroll(), currentEnterAngleOffset(), true);
        updateHoverState(mouseX, mouseY, items);

        if (hoveredProfile && !prevHoveredProfile) {
            watch.impulseFob(26.0F);
        }
        prevHoveredProfile = hoveredProfile;

        boolean hasAim = hoveredSatIndex >= 0 && hoveredSatIndex < itemCount;
        float aimClockDeg = 0.0F;
        if (hasAim) {
            float dx = satPosX[hoveredSatIndex] - watchCx;
            float dy = satPosY[hoveredSatIndex] - watchCy;
            aimClockDeg = (float) Math.toDegrees(Math.atan2(dy, dx)) + 90.0F;
        }
        float readyRatio = snapshot.minPlayerCount() <= 0
                ? 1.0F
                : Mth.clamp(snapshot.readyCount() / (float) Math.max(1, snapshot.minPlayerCount()), 0.0F, 1.0F);
        watch.update(dt, effectiveParticipating(), readyRatio, itemCount, hoveredSatIndex, satLockedCache,
                hasAim, aimClockDeg, watchCx, watchCy, watchR, motion, soundSink);

        tipsKnob = motion ? SRETheme.approach(tipsKnob, snapshot.gameplayTipsEnabled() ? 1.0F : 0.0F, dt, 18.0F)
                : (snapshot.gameplayTipsEnabled() ? 1.0F : 0.0F);
        loupeAlpha = motion ? SRETheme.approach(loupeAlpha, loupeHolding ? 1.0F : 0.0F, dt, 18.0F)
                : (loupeHolding ? 1.0F : 0.0F);

        // 1. 极通透月夜暗角（清晰透出实时 3D 大厅）
        renderAtmosphere(g);

        // 2. 顶部极简铭丝 & 右上机械变速箱档位滑槽（支持任意分类数自动等分）
        renderTopWhisperAndGearbox(g, activeGroup);

        // 3. 背面黄铜行星支架弧桥 + 右侧无限行星功能齿轮阵（含换挡旋出/旋入动画！）
        renderPlanetaryCarrierBridge(g, itemCount);
        renderSatelliteOrrery(g, activeGroup);

        // 4. 左侧主角：瑞士大复杂镂空主怀表（含外圈 72 齿咬合环与烤蓝钢双追针）
        renderGrandComplicationWatch(g);

        // 5. 底部外件：7 点表链头像吊坠 & 6 点主表底沿月牙合盖弹扣
        renderBottomHardware(g);

        // 6. 悬停行星功能齿轮顺切线弹出的「黄铜游标详情卡」（平时隐身保持极高留白！）
        if (hoveredSatIndex >= 0 && hoveredSatIndex < itemCount && satAlphaCache[hoveredSatIndex] > 0.35F) {
            renderVernierCallout(g, items.get(hoveredSatIndex), hoveredSatIndex);
        }

        // 7. 时间电弧、满弦共鸣波、时停涟漪与星尘微粒
        renderTemporalFx(g);

        // 8. 按住右键浮现的「制表师黄铜寸镜」
        if (loupeAlpha > 0.02F) {
            renderWatchmakerLoupe(g, items);
        }
    }

    /** 计算换挡或开屏时当前组行星齿轮的旋转入场偏移角（度）。 */
    private float currentEnterAngleOffset() {
        float swap = watch.carrierSwapProgress();
        float lid = Mth.clamp(watch.lidOpen(), 0.0F, 1.0F);
        float enterT = Math.min(swap, lid);
        if (enterT >= 0.999F) return 0.0F;
        float ease = SRETheme.easeOutBack(enterT);
        return -watch.carrierSwapDir() * 44.0F * (1.0F - ease);
    }

    /** 计算某组行星功能齿轮在双交错圆弧轨道上的精确坐标与可见透明度。 */
    private void computeSatellitePositions(List<MenuGearSpec> items, float scroll, float angleOffsetDeg, boolean writeCache) {
        int n = items.size();
        if (writeCache) {
            ensureSatCache(n);
        }
        int visible = Math.min(TourbillonWatchEngine.MAX_VISIBLE_GEARS, n);
        float centerIndex = (n <= TourbillonWatchEngine.MAX_VISIBLE_GEARS)
                ? (n - 1) * 0.5F
                : ((visible - 1) * 0.5F + scroll);
        float halfSpan = (visible - 1) * 0.5F + 0.55F;

        for (int i = 0; i < n && i < satPosX.length; i++) {
            float slot = i - centerIndex;
            float angleDeg = slot * ORBIT_ANGLE_STEP_DEG + angleOffsetDeg;
            float rad = angleDeg * Mth.DEG_TO_RAD;
            float orbitR = (i % 2 == 0) ? orbitInnerR : orbitOuterR;
            float gx = watchCx + Mth.cos(rad) * orbitR;
            float gy = watchCy + Mth.sin(rad) * orbitR;

            float edgeDist = Math.abs(slot) - (halfSpan - 0.55F);
            float visAlpha = edgeDist <= 0.0F ? 1.0F : Mth.clamp(1.0F - edgeDist / 0.85F, 0.0F, 1.0F);
            if (writeCache) {
                satPosX[i] = gx;
                satPosY[i] = gy;
                satAlphaCache[i] = visAlpha;
                satLockedCache[i] = isSpecLocked(items.get(i));
            }
        }
    }

    // ══════════════════════════════════════════════════════════════════
    // 1. 极通透月夜暗角
    // ══════════════════════════════════════════════════════════════════

    private void renderAtmosphere(GuiGraphics g) {
        BufferBuilder bg = CinemaUiBridge.beginQuads(g);
        Matrix4f m = g.pose().last().pose();
        int leftTint = SRETheme.withAlpha(0xFF090B14, 0.36F * introAlpha);
        int rightTint = SRETheme.withAlpha(0xFF0A0912, 0.58F * introAlpha);
        CinemaUiBridge.putHGradient(bg, m, 0, 0, width, height, leftTint, rightTint);
        CinemaUiBridge.finishBatch(bg, false);
        CinemaUiBridge.drawCinemaVignette(g, width, height, 0.62F * introAlpha);

        if (watch.freezeBlend() > 0.01F) {
            g.fill(0, 0, width, height, SRETheme.withAlpha(0xFF1A355C, 0.16F * watch.freezeBlend() * introAlpha));
        }
    }

    // ══════════════════════════════════════════════════════════════════
    // 2. 顶部极简铭丝 & 右上「机械变速箱滑槽」（自动适配任意分类数）
    // ══════════════════════════════════════════════════════════════════

    private void renderTopWhisperAndGearbox(GuiGraphics g, GearGroupSpec activeGroup) {
        int y = 9;
        int leftX = profileX;
        CinemaUiBridge.drawDiamond(g, leftX + 4, y + 4, 3, SRETheme.withAlpha(SRETheme.GILT, introAlpha));
        drawText(g, "CALIBRE ORRERY · RRE-1924", leftX + 12, y, SRETheme.withAlpha(SRETheme.GILT, 0.90F * introAlpha));

        String route = "路线: " + snapshot.showcaseMapName()
                + "  |  候车 " + snapshot.readyCount() + "/" + snapshot.participatingCount()
                + "  |  " + snapshot.connectionText();
        int maxW = Math.max(80, width - (leftX + 165) - 16);
        String clipped = clipText(route, maxW);
        drawText(g, clipped, width - font.width(clipped) - 16, y,
                SRETheme.withAlpha(SRETheme.IVORY, 0.78F * introAlpha));

        // 顶部极细渐隐黄铜丝线
        BufferBuilder line = CinemaUiBridge.beginQuads(g);
        Matrix4f m = g.pose().last().pose();
        int goldMid = SRETheme.withAlpha(SRETheme.GOLD_DIM, 0.42F * introAlpha);
        int goldZero = SRETheme.withAlpha(SRETheme.GOLD_DIM, 0.0F);
        CinemaUiBridge.putHGradient(line, m, leftX, y + 11, width * 0.50F, y + 12, goldZero, goldMid);
        CinemaUiBridge.putHGradient(line, m, width * 0.50F, y + 11, width - 16, y + 12, goldMid, goldZero);
        CinemaUiBridge.finishBatch(line, false);

        // === 右上机械变速箱档位滑槽（Gearbox Selector Track） ===
        int gCount = LobbyMenuRegistry.groupCount();
        UiSurface.roundRect(g, gearboxX, gearboxY, gearboxX + gearboxW, gearboxY + gearboxH, 5,
                SRETheme.withAlpha(0xD612101A, introAlpha));
        UiSurface.roundBorder(g, gearboxX, gearboxY, gearboxX + gearboxW, gearboxY + gearboxH, 5, 1,
                SRETheme.withAlpha(SRETheme.GOLD_DIM, 0.85F * introAlpha));

        // 内部滑动黄铜换挡拨叉游标（随 tabSliderPos 丝滑滑动）
        float segW = gearboxW / (float) Math.max(1, gCount);
        int sliderX = Math.round(gearboxX + watch.tabSliderPos() * segW) + 2;
        int sliderW = Math.max(24, Math.round(segW) - 4);
        g.fillGradient(sliderX, gearboxY + 2, sliderX + sliderW, gearboxY + gearboxH - 2,
                SRETheme.withAlpha(0xDD3F2D1C, introAlpha), SRETheme.withAlpha(0xEE1F1718, introAlpha));
        UiSurface.roundBorder(g, sliderX, gearboxY + 2, sliderX + sliderW, gearboxY + gearboxH - 2, 3, 1,
                SRETheme.withAlpha(SRETheme.GILT, introAlpha));

        // 渲染每个注册分类档位及跨档位红宝石/鎏金提醒点
        boolean mailAlert = snapshot.unreadMailCount() > 0 || snapshot.claimableMailCount() > 0;
        boolean voyageAlert = snapshot.hasRateUp() || snapshot.activeRoleCardIndex() >= 0;
        for (int i = 0; i < gCount; i++) {
            GearGroupSpec grp = LobbyMenuRegistry.group(i);
            boolean active = (i == watch.activeTab());
            boolean hov = (i == hoveredTabBtn);
            int bx = tabBtnX[i];
            int bw = tabBtnW[i];
            if (i > 0) {
                g.fill(bx, gearboxY + 5, bx + 1, gearboxY + gearboxH - 5, SRETheme.withAlpha(SRETheme.GOLD_DIM, 0.35F * introAlpha));
            }
            String txt = grp.roman() + " " + grp.shortLabel();
            int col = active ? 0xFFFFF6D8 : (hov ? SRETheme.GILT : SRETheme.MUTED);
            drawCentered(g, txt, bx + bw / 2, gearboxY + 6, SRETheme.withAlpha(col, introAlpha));

            if (groupHasMailAlert(grp) && mailAlert) {
                float p = 0.72F + 0.28F * Mth.sin(timeSec * 6.0F);
                CinemaUiBridge.drawDiamond(g, bx + bw - 7, gearboxY + 6, 3, SRETheme.withAlpha(SRETheme.SIGNAL, p * introAlpha));
            } else if (groupHasVoyageAlert(grp) && voyageAlert && !active) {
                CinemaUiBridge.drawDiamond(g, bx + bw - 7, gearboxY + 6, 2, SRETheme.withAlpha(SRETheme.GILT, 0.85F * introAlpha));
            }
        }

        // 变速滑槽下方一句极细英文组标（空间足够时展示）
        if (width >= 760) {
            drawText(g, activeGroup.headline() + "  ·  " + activeGroup.subtitle(),
                    gearboxX + 4, gearboxY + gearboxH + 4,
                    SRETheme.withAlpha(SRETheme.MUTED, 0.62F * introAlpha));
        }
    }

    private static boolean groupHasMailAlert(GearGroupSpec grp) {
        for (MenuGearSpec s : grp.items()) {
            if (s.widgetKind() == GearWidgetKind.MAIL_BADGE) return true;
        }
        return false;
    }

    private static boolean groupHasVoyageAlert(GearGroupSpec grp) {
        for (MenuGearSpec s : grp.items()) {
            if (s.widgetKind() == GearWidgetKind.RATE_UP_FLAG || s.widgetKind() == GearWidgetKind.ROLE_CARD_SEAL) return true;
        }
        return false;
    }

    // ══════════════════════════════════════════════════════════════════
    // 3. 背面黄铜行星支架弧桥 & 右侧无限行星功能齿轮阵
    // ══════════════════════════════════════════════════════════════════

    /** 绘制连接主怀表与右侧双弧行星齿轮轴心的纤细镂空黄铜支架桥与外缘进度齿条。 */
    private void renderPlanetaryCarrierBridge(GuiGraphics g, int itemCount) {
        float open = Mth.clamp(watch.lidOpen(), 0.0F, 1.0F);
        if (open < 0.08F) return;

        BufferBuilder buf = CinemaUiBridge.beginQuads(g);
        Matrix4f m = g.pose().last().pose();
        float alpha = introAlpha * open;

        // 两条同心微光黄铜行星导轨弧（内弧 R_in 与外弧 R_out）
        int railOuter = SRETheme.withAlpha(SRETheme.GOLD, 0.34F * alpha);
        int railInner = SRETheme.withAlpha(SRETheme.GOLD_DIM, 0.44F * alpha);
        CinemaUiBridge.putArc(buf, m, watchCx, watchCy, orbitInnerR - 1.4F, orbitInnerR + 1.4F, -50.0F, 100.0F, railInner, 32);
        CinemaUiBridge.putArc(buf, m, watchCx, watchCy, orbitOuterR - 1.2F, orbitOuterR + 1.2F, -48.0F, 96.0F, railOuter, 32);

        // 从主表外缘延伸至各颗当前可见行星齿轮轴心的纤细黄铜支架辐射臂
        int n = Math.min(itemCount, satPosX.length);
        for (int i = 0; i < n; i++) {
            float va = satAlphaCache[i];
            if (va <= 0.04F) continue;
            float gx = satPosX[i];
            float gy = satPosY[i];
            float dx = gx - watchCx;
            float dy = gy - watchCy;
            float dist = Math.max(1.0F, Mth.sqrt(dx * dx + dy * dy));
            float sx = watchCx + (dx / dist) * (watchR * 0.96F);
            float sy = watchCy + (dy / dist) * (watchR * 0.96F);
            float hov = watch.satHover(i);
            int armCol = SRETheme.withAlpha(hov > 0.1F ? SRETheme.GILT : SRETheme.GOLD_DIM,
                    (0.28F + hov * 0.48F) * va * alpha);
            CinemaUiBridge.putStrokeSegment(buf, m, sx, sy, gx, gy, 1.8F + hov * 1.2F, armCol);
        }

        // 若该档位按钮数超过单屏 6 颗：在外缘绘制精致「弧形黄铜齿条进度指示轨 + 滑标微针」！
        if (itemCount > TourbillonWatchEngine.MAX_VISIBLE_GEARS) {
            float trackR = orbitOuterR + satGearR + 10.0F;
            CinemaUiBridge.putArc(buf, m, watchCx, watchCy, trackR - 1.2F, trackR + 1.2F, -42.0F, 84.0F,
                    SRETheme.withAlpha(SRETheme.GOLD_DIM, 0.55F * alpha), 24);
            float maxScroll = Math.max(1.0F, itemCount - TourbillonWatchEngine.MAX_VISIBLE_GEARS);
            float ratio = Mth.clamp(watch.ringScroll() / maxScroll, 0.0F, 1.0F);
            float thumbSpan = Math.max(16.0F, 84.0F * (TourbillonWatchEngine.MAX_VISIBLE_GEARS / (float) itemCount));
            float thumbStart = -42.0F + ratio * (84.0F - thumbSpan);
            CinemaUiBridge.putArc(buf, m, watchCx, watchCy, trackR - 2.4F, trackR + 2.4F, thumbStart, thumbSpan,
                    SRETheme.withAlpha(SRETheme.GILT, 0.92F * alpha), 14);
        }
        CinemaUiBridge.finishBatch(buf, false);

        // 若支持链轮滚动，绘制上下两端微缩黄铜棘轮步进箭扣
        if (itemCount > TourbillonWatchEngine.MAX_VISIBLE_GEARS) {
            boolean canUp = watch.ringScroll() > 0.05F;
            boolean canDown = watch.ringScroll() < (itemCount - TourbillonWatchEngine.MAX_VISIBLE_GEARS) - 0.05F;
            drawScrollRatchetBtn(g, scrollUpCx, scrollUpCy, "^", hoveredScrollUp, canUp, alpha);
            drawScrollRatchetBtn(g, scrollDownCx, scrollDownCy, "v", hoveredScrollDown, canDown, alpha);
        }
    }

    private void drawScrollRatchetBtn(GuiGraphics g, int cx, int cy, String label, boolean hovered, boolean enabled, float alpha) {
        int r = scrollBtnR;
        float a = enabled ? alpha : alpha * 0.35F;
        UiSurface.roundRect(g, cx - r, cy - r, cx + r, cy + r, r,
                SRETheme.withAlpha(hovered && enabled ? 0xDD382718 : 0xCC15121D, a));
        UiSurface.roundBorder(g, cx - r, cy - r, cx + r, cy + r, r, 1,
                SRETheme.withAlpha(hovered && enabled ? SRETheme.GILT : SRETheme.GOLD, a));
        drawCentered(g, label, cx, cy - 4, SRETheme.withAlpha(hovered && enabled ? 0xFFFFF5CE : SRETheme.GILT, a));
    }

    /** 渲染换挡旋出的旧齿轮阵 + 咬合运转的当前行星功能齿轮阵！ */
    private void renderSatelliteOrrery(GuiGraphics g, GearGroupSpec activeGroup) {
        float open = Mth.clamp(watch.lidOpen(), 0.0F, 1.0F);
        float swap = watch.carrierSwapProgress();

        // 1) 若正在变速换挡，先将上一档旧齿轮阵沿主表外齿圈优雅旋退渐隐
        int prevIdx = watch.previousTab();
        if (prevIdx >= 0 && prevIdx != watch.activeTab() && swap < 0.92F) {
            GearGroupSpec prevGrp = LobbyMenuRegistry.group(prevIdx);
            float outT = Mth.clamp(swap / 0.72F, 0.0F, 1.0F);
            float exitAlpha = (1.0F - outT) * (1.0F - outT) * introAlpha;
            if (exitAlpha > 0.02F) {
                float exitAngleOffset = watch.carrierSwapDir() * 44.0F * SRETheme.easeInOutCubic(outT);
                List<MenuGearSpec> prevItems = prevGrp.items();
                int n = prevItems.size();
                float centerIdx = (n - 1) * 0.5F;
                for (int i = 0; i < n && i < TourbillonWatchEngine.MAX_VISIBLE_GEARS; i++) {
                    float slot = i - centerIdx;
                    float rad = (slot * ORBIT_ANGLE_STEP_DEG + exitAngleOffset) * Mth.DEG_TO_RAD;
                    float orbitR = (i % 2 == 0) ? orbitInnerR : orbitOuterR;
                    float gx = watchCx + Mth.cos(rad) * orbitR;
                    float gy = watchCy + Mth.sin(rad) * orbitR;
                    renderSingleSatelliteGear(g, prevItems.get(i), i, gx, gy, 0.0F, exitAlpha, false);
                }
            }
        }

        // 2) 绘制当前档位所有可见行星功能齿轮（非悬停齿轮先画，悬停放大齿轮压顶绘制！）
        List<MenuGearSpec> items = activeGroup.items();
        float enterAlpha = introAlpha * Mth.clamp(Math.min(swap * 1.45F, open * 1.35F), 0.0F, 1.0F);
        for (int i = 0; i < items.size() && i < satPosX.length; i++) {
            if (i == hoveredSatIndex) continue;
            float a = satAlphaCache[i] * enterAlpha;
            if (a <= 0.02F) continue;
            renderSingleSatelliteGear(g, items.get(i), i, satPosX[i], satPosY[i], watch.satHover(i), a, true);
        }
        if (hoveredSatIndex >= 0 && hoveredSatIndex < items.size() && hoveredSatIndex < satPosX.length) {
            float a = satAlphaCache[hoveredSatIndex] * enterAlpha;
            if (a > 0.02F) {
                renderSingleSatelliteGear(g, items.get(hoveredSatIndex), hoveredSatIndex,
                        satPosX[hoveredSatIndex], satPosY[hoveredSatIndex], watch.satHover(hoveredSatIndex), a, true);
            }
        }
    }

    /** 渲染单颗行星功能齿轮：外圈真齿比旋转齿环 + 锁死销钉（如有） + 劳斯莱斯水平静止悬浮轴心盖 + 专属机械微件。 */
    private void renderSingleSatelliteGear(GuiGraphics g, MenuGearSpec spec, int index,
                                           float cx, float cy, float hov, float alpha, boolean liveState) {
        boolean locked = isSpecLocked(spec);
        float jolt = liveState ? watch.satLockJolt(index) : 0.0F;
        float joltDeg = jolt > 0.01F ? Mth.sin(timeSec * 85.0F) * jolt * 10.0F : 0.0F;
        float joltX = jolt > 0.01F ? Mth.cos(timeSec * 92.0F) * jolt * 2.5F : 0.0F;

        float scale = 1.0F + hov * 0.13F;
        float r = satGearR * scale;
        float gx = cx + joltX;
        float gy = cy;
        int accent = itemAccent(spec.id());

        // 1. 悬停专属金属辉光或时停冷蓝氛围光
        if (hov > 0.04F || watch.overclockBlend() > 0.18F) {
            float glowA = (hov * 0.38F + watch.overclockBlend() * 0.16F) * alpha;
            int glowCol = watch.overclockBlend() > 0.25F && hov < 0.2F ? 0xFF9CD4FF : accent;
            CinemaUiBridge.fillRadialGlow(g, gx, gy, r * 1.48F, r * 1.48F,
                    SRETheme.withAlpha(glowCol, glowA), SRETheme.withAlpha(glowCol, 0.0F), true);
        }

        // 2. 外圈旋转金属齿环（与主表 72 齿外圈按物理转向实时咬合运转；锁死时纹丝不动！）
        Art gearArt = switch (spec.metal()) {
            case BRASS -> Art.SAT_GEAR_BRASS;
            case ROSE_GOLD -> Art.SAT_GEAR_ROSE;
            case BLUED_STEEL -> Art.SAT_GEAR_BLUE;
        };
        float spinDeg = (liveState ? watch.satSpinDeg(index) : 0.0F) + joltDeg;
        int gearTint = locked
                ? SRETheme.withAlpha(jolt > 0.05F ? SRETheme.blendColors(0xFFB5A9B8, 0xFFFF9090, jolt) : 0xFFB0A6B4, 0.86F * alpha)
                : (watch.freezeBlend() > 0.05F
                ? SRETheme.withAlpha(SRETheme.blendColors(0xFFFFFFFF, 0xFFB8DCFF, watch.freezeBlend() * 0.55F), alpha)
                : SRETheme.withAlpha(hov > 0.2F ? 0xFFFFF8E2 : 0xFFFFFFFF, alpha));
        SalonSculptAssets.drawRotated(g, gearArt, gx, gy, r * 2.08F, r * 2.08F, spinDeg, gearTint);

        // 3. 若无管理员权限：一根烤蓝钢机械锁死销钉真实楔入右上齿缝，物理卡死齿轮！
        if (locked) {
            float pinW = r * 1.15F;
            float pinH = pinW * (36.0F / 74.0F);
            float pinX = gx + r * 0.72F + (jolt > 0.01F ? Mth.sin(timeSec * 96.0F) * jolt * 2.0F : 0.0F);
            float pinY = gy - r * 0.52F;
            SalonSculptAssets.drawRotated(g, Art.SAT_LOCK_PIN, pinX, pinY, pinW, pinH, -28.0F + joltDeg * 0.6F,
                    SRETheme.withAlpha(0xFFFFFFFF, alpha));
        }

        // 4. 劳斯莱斯悬浮式水平静止宝石轴心盖（绝不旋转，保障中文标题锐利易读！）
        float hubD = r * 1.46F;
        int hubTint = hov > 0.15F
                ? SRETheme.withAlpha(0xFFFFF7E0, alpha)
                : SRETheme.withAlpha(0xFFFFFFFF, alpha);
        SalonSculptAssets.draw(g, Art.SAT_HUB_CAP,
                Math.round(gx - hubD * 0.5F), Math.round(gy - hubD * 0.5F),
                Math.round(hubD), Math.round(hubD), hubTint);

        // 5. 轴心盖悬停细金高光环
        if (hov > 0.08F) {
            BufferBuilder ring = CinemaUiBridge.beginQuads(g);
            Matrix4f m = g.pose().last().pose();
            CinemaUiBridge.putRing(ring, m, gx, gy, hubD * 0.42F, hubD * 0.46F,
                    SRETheme.withAlpha(accent, 0.85F * hov * alpha), 28);
            CinemaUiBridge.finishBatch(ring, true);
        }

        // 6. 轴心盖内部居中中文功能名 & 专属即插即用机械微件
        boolean hasLowerWidget = hasInnerLowerWidget(spec);
        int titleY = Math.round(gy - font.lineHeight * 0.5F - (hasLowerWidget ? 4.5F : 0.0F));
        int titleCol = locked ? SRETheme.MUTED : (hov > 0.25F ? 0xFFFFF8DC : SRETheme.IVORY);
        String label = clipText(spec.shortTitle(), Math.round(hubD * 0.78F));
        drawCentered(g, label, Math.round(gx), titleY, SRETheme.withAlpha(titleCol, alpha));

        renderSatelliteHubWidget(g, spec, gx, gy, hubD, hov, alpha, locked);
    }

    private boolean hasInnerLowerWidget(MenuGearSpec spec) {
        return switch (spec.widgetKind()) {
            case TOGGLE_TIPS, PARTICIPATION_STATE, ADMIN_LOCKED -> true;
            case RATE_UP_FLAG -> true;
            case ROLE_CARD_SEAL -> snapshot.activeRoleCardIndex() >= 0;
            default -> false;
        };
    }

    /** 根据即插即用机械模板渲染轴心盖上的微缩机械件（拨闸 / 旗帜 / 火漆 / 红漆角标 / 锁止标）。 */
    private void renderSatelliteHubWidget(GuiGraphics g, MenuGearSpec spec, float gx, float gy,
                                          float hubD, float hov, float alpha, boolean locked) {
        switch (spec.widgetKind()) {
            case MAIL_BADGE -> {
                int badge = snapshot.unreadMailCount() > 0 ? snapshot.unreadMailCount() : snapshot.claimableMailCount();
                if (badge > 0) {
                    String txt = badge > 99 ? "99+" : String.valueOf(badge);
                    int bw = Math.max(14, font.width(txt) + 8);
                    int bx = Math.round(gx + hubD * 0.22F);
                    int by = Math.round(gy - hubD * 0.52F);
                    UiSurface.roundRect(g, bx, by, bx + bw, by + 12, 6, SRETheme.withAlpha(SRETheme.SIGNAL, alpha));
                    UiSurface.roundBorder(g, bx, by, bx + bw, by + 12, 6, 1, SRETheme.withAlpha(SRETheme.GILT, alpha));
                    drawCentered(g, txt, bx + bw / 2, by + 2, SRETheme.withAlpha(0xFFFFFFFF, alpha));
                }
            }
            case EVENT_BADGE -> {
                if (snapshot.activeEventCount() > 0) {
                    String txt = snapshot.activeEventCount() + "项";
                    int bw = font.width(txt) + 8;
                    int bx = Math.round(gx + hubD * 0.16F);
                    int by = Math.round(gy - hubD * 0.52F);
                    UiSurface.roundRect(g, bx, by, bx + bw, by + 12, 6, SRETheme.withAlpha(SRETheme.GOLD, alpha));
                    drawCentered(g, txt, bx + bw / 2, by + 2, SRETheme.withAlpha(SRETheme.OBSIDIAN_DEEP, alpha));
                }
            }
            case RATE_UP_FLAG -> {
                ResourceLocation sprite = snapshot.rateUpRoleId() != null
                        ? RoleFlagRenderer.resolveRoleSpriteById(snapshot.rateUpRoleId())
                        : RoleFlagRenderer.resolveRoleSprite(null);
                float sway = hov * Mth.sin(timeSec * 9.0F) * 1.8F;
                RoleFlagRenderer.drawMiniCrestFlag(g, sprite, gx + sway, gy + hubD * 0.20F,
                        snapshot.hasRateUp() ? SRETheme.GILT : SRETheme.GOLD, alpha);
            }
            case ROLE_CARD_SEAL -> {
                if (snapshot.activeRoleCardIndex() >= 0) {
                    int s = Math.max(11, Math.round(hubD * 0.24F));
                    CinemaSculptAssets.draw(g, CinemaSculptAssets.Art.WAX_SEAL_GOLD,
                            Math.round(gx - s * 0.5F), Math.round(gy + hubD * 0.08F), s, s,
                            SRETheme.withAlpha(0xFFFFFFFF, alpha));
                }
            }
            case TOGGLE_TIPS -> {
                int sw = 22, sh = 10;
                UiSurface.switchTrack(g, Math.round(gx - sw * 0.5F), Math.round(gy + hubD * 0.10F), sw, sh,
                        snapshot.gameplayTipsEnabled(), tipsKnob, hov > 0.3F);
            }
            case PARTICIPATION_STATE -> {
                boolean p = effectiveParticipating();
                int col = p ? SRETheme.GREEN : SRETheme.AMBER;
                drawCentered(g, p ? "满弦" : "卸弦", Math.round(gx), Math.round(gy + hubD * 0.08F),
                        SRETheme.withAlpha(col, alpha));
            }
            case ADMIN_LOCKED -> {
                if (locked) {
                    drawCentered(g, "锁止", Math.round(gx), Math.round(gy + hubD * 0.08F),
                            SRETheme.withAlpha(SRETheme.EMBER, 0.88F * alpha));
                } else {
                    CinemaUiBridge.drawDiamond(g, Math.round(gx), Math.round(gy + hubD * 0.18F), 3,
                            SRETheme.withAlpha(SRETheme.EMBER, alpha));
                }
            }
            case STANDARD -> {
                // 底部极克制金属颜色钻石微点
                CinemaUiBridge.drawDiamond(g, Math.round(gx), Math.round(gy + hubD * 0.24F), 2,
                        SRETheme.withAlpha(itemAccent(spec.id()), 0.78F * alpha));
            }
        }
    }

    /** 悬停某颗行星功能齿轮时，从其右缘顺切线滑出的纤细「黄铜游标详情卡」（平时隐身保持高留白）。 */
    private void renderVernierCallout(GuiGraphics g, MenuGearSpec spec, int index) {
        float hov = watch.satHover(index);
        if (hov <= 0.04F) return;

        float gx = satPosX[index];
        float gy = satPosY[index];
        float r = satGearR * (1.0F + hov * 0.13F);
        float a = introAlpha * Mth.clamp(hov * 1.4F, 0.0F, 1.0F);
        int accent = itemAccent(spec.id());
        boolean locked = isSpecLocked(spec);

        String title = spec.fullTitle();
        String sub = locked ? "需要管理权限（已由蓝钢销钉锁止）" : itemSubtitle(spec.id());
        String meta = spec.metal().teeth + "T · " + switch (spec.metal()) {
            case BRASS -> "黄铜";
            case ROSE_GOLD -> "玫瑰金";
            case BLUED_STEEL -> "烤蓝钢";
        } + (locked ? " · 锁止" : " · 点击直达");

        int cardW = Mth.clamp(Math.max(font.width(title) + font.width(meta) + 26, font.width(sub) + 22), 136, 232);
        int cardH = 34;
        int slidePx = Math.round((1.0F - SRETheme.easeOutCubic(hov)) * 14.0F);
        int rightRoom = width - Math.round(gx + r + 14);
        int cx0;
        boolean placeRight = rightRoom >= cardW + 8;
        if (placeRight) {
            cx0 = Math.round(gx + r + 14) - slidePx;
        } else {
            cx0 = Math.max(8, Math.round(gx - r - 14 - cardW)) + slidePx;
        }
        int cy0 = Mth.clamp(Math.round(gy - cardH * 0.5F), gearboxY + gearboxH + 6, height - cardH - 10);

        // 连接齿轮右缘与游标卡的极细黄铜引线
        BufferBuilder lead = CinemaUiBridge.beginQuads(g);
        Matrix4f m = g.pose().last().pose();
        float startX = placeRight ? (gx + r * 0.92F) : (gx - r * 0.92F);
        float endX = placeRight ? cx0 : (cx0 + cardW);
        CinemaUiBridge.putStrokeSegment(lead, m, startX, gy, endX, cy0 + cardH * 0.5F, 1.4F,
                SRETheme.withAlpha(accent, 0.82F * a));
        CinemaUiBridge.finishBatch(lead, true);

        // 游标卡本体（左实右渐隐暗曜石底 + 细黄铜顶底轨）
        UiSurface.roundRect(g, cx0, cy0, cx0 + cardW, cy0 + cardH, 4, SRETheme.withAlpha(0xEC13101B, a));
        UiSurface.roundBorder(g, cx0, cy0, cx0 + cardW, cy0 + cardH, 4, 1, SRETheme.withAlpha(accent, 0.88F * a));
        g.fill(cx0 + 2, cy0 + 4, cx0 + 4, cy0 + cardH - 4, SRETheme.withAlpha(accent, a));

        drawText(g, clipText(title, cardW - 64), cx0 + 9, cy0 + 6, SRETheme.withAlpha(0xFFFFF6DC, a));
        drawText(g, meta, cx0 + cardW - font.width(meta) - 7, cy0 + 6, SRETheme.withAlpha(SRETheme.GOLD, 0.84F * a));
        drawText(g, clipText(sub, cardW - 16), cx0 + 9, cy0 + 19, SRETheme.withAlpha(SRETheme.IVORY, 0.84F * a));
    }

    // ══════════════════════════════════════════════════════════════════
    // 4. 左侧主角：瑞士大复杂镂空主怀表（含外圈 72 齿咬合环与烤蓝钢双追针）
    // ══════════════════════════════════════════════════════════════════

    private void renderGrandComplicationWatch(GuiGraphics g) {
        float trem = watch.watchTremor() * 1.6F;
        float tx = trem > 0.04F ? Mth.sin(timeSec * 86.0F) * trem : 0.0F;
        float ty = trem > 0.04F ? Mth.cos(timeSec * 98.0F) * trem * 0.7F : 0.0F;
        float cx = watchCx + tx;
        float cy = watchCy + ty;
        float r = watchR;
        boolean participating = effectiveParticipating();
        int stateColor = watch.isTimeFrozen() ? 0xFF8EC8FF : (participating ? SRETheme.GREEN : SRETheme.AMBER);
        int white = SRETheme.withAlpha(0xFFFFFFFF, introAlpha);

        // 柔和主光晕
        CinemaUiBridge.fillRadialGlow(g, cx, cy, r * 1.32F, r * 1.32F,
                SRETheme.withAlpha(stateColor, (0.14F + watch.overclockBlend() * 0.18F + watch.windingReserve() * 0.08F) * introAlpha),
                SRETheme.withAlpha(stateColor, 0.0F), true);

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

        String crownTag = watch.isTimeFrozen() ? "止秒定格"
                : (watch.isCrownHolding() && watch.windingReserve() > 0.05F
                ? ("上弦 " + Math.round(watch.windingReserve() * 100.0F) + "%")
                : (participating ? "满弦 · 准点登车" : "卸弦 · 暂留站台"));
        int tagX = Math.round(cx - crownW * 0.58F - font.width(crownTag) - 10);
        int tagY = Math.round(crownY - 4.0F);
        if (tagX >= 10) {
            drawText(g, crownTag, tagX, tagY, SRETheme.withAlpha(hoveredCrown ? SRETheme.GILT : stateColor, 0.94F * introAlpha));
            CinemaUiBridge.drawDiamond(g, tagX + font.width(crownTag) + 6, tagY + 4, 3, SRETheme.withAlpha(stateColor, introAlpha));
        } else {
            int rTagX = Math.round(cx + crownW * 0.58F);
            CinemaUiBridge.drawDiamond(g, rTagX, tagY + 4, 3, SRETheme.withAlpha(stateColor, introAlpha));
            drawText(g, crownTag, rTagX + 8, tagY, SRETheme.withAlpha(hoveredCrown ? SRETheme.GILT : stateColor, 0.94F * introAlpha));
        }

        // 9 点钟三问报时推杆滑栓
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

        // 8 点钟烤蓝钢止秒拨片（纯鼠标凝固全场齿轮与指针）
        float leverDeg = -34.0F - (1.0F - watch.hackingLeverAnim()) * 16.0F;
        if (hoveredHackingLever || watch.isTimeFrozen()) {
            CinemaUiBridge.fillRadialGlow(g, leverHandleX + tx, leverHandleY + ty,
                    leverW * 0.48F, leverW * 0.48F,
                    SRETheme.withAlpha(0xFF9CD4FF, (watch.isTimeFrozen() ? 0.52F : 0.34F) * introAlpha),
                    SRETheme.withAlpha(0xFF9CD4FF, 0.0F), true);
        }
        SalonSculptAssets.drawRotated(g, Art.HACKING_LEVER,
                leverCx + tx, leverCy + ty, leverW, leverH, leverDeg, white);

        // === 表芯 5 枚真齿比镂空齿轮（背景镂空透出实时 3D 大厅） ===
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
            boolean hov = (hoveredCoreGear == i);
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

        // 内侧双三问音锤（向外敲击烤蓝钢大教堂音簧）
        float hSizeW = r * 0.32F, hSizeH = hSizeW * (36.0F / 56.0F);
        float highAng = -142.0F * Mth.DEG_TO_RAD;
        float lowAng = 142.0F * Mth.DEG_TO_RAD;
        SalonSculptAssets.drawRotated(g, Art.REPEATER_HAMMER,
                cx + Mth.cos(highAng) * r * 0.60F, cy + Mth.sin(highAng) * r * 0.60F,
                hSizeW, hSizeH, -118.0F - watch.hammerHighSwing() * 24.0F, white);
        SalonSculptAssets.drawRotated(g, Art.REPEATER_HAMMER,
                cx + Mth.cos(lowAng) * r * 0.60F, cy + Mth.sin(lowAng) * r * 0.60F,
                hSizeW, hSizeH, 118.0F + watch.hammerLowSwing() * 24.0F, white);

        // 12 点下内弧月相 & 投票/发车读秒窗
        renderMoonphaseComplication(g, cx, cy, r, white);

        // 10 点内弧动力储存扇形指针表
        renderPowerReserveGauge(g, cx, cy, r, participating);

        // 镂空机芯弧桥
        SalonSculptAssets.draw(g, Art.WATCH_BRIDGE,
                Math.round(cx - r * 0.90F), Math.round(cy - r * 0.90F),
                Math.round(r * 1.80F), Math.round(r * 1.80F), white);

        // 中央宝玑陀飞轮旋转笼
        if (hoveredCenterCage || watch.overclockBlend() > 0.04F) {
            float gR = r * (0.42F + watch.overclockBlend() * 0.28F);
            int ocCol = watch.overclockBlend() > 0.1F ? 0xFF9CD4FF : SRETheme.GILT;
            CinemaUiBridge.fillRadialGlow(g, cx, cy, gR, gR,
                    SRETheme.withAlpha(ocCol, (0.28F + watch.overclockBlend() * 0.42F) * introAlpha),
                    SRETheme.withAlpha(ocCol, 0.0F), true);
        }
        SalonSculptAssets.drawRotated(g, Art.TOURBILLON_CAGE, cx, cy, r * 0.64F, r * 0.64F,
                watch.tourbillonDeg(), baseGearTint);

        // === 可手抓拨动的宝玑指针 + 实时瞄准右侧行星齿轮的烤蓝钢双追针 ===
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

        // 烤蓝钢双追针（Rattrapante）：悬停任意行星齿轮时弹射瞄准并绽放蓝金高光
        int ratTint = SRETheme.withAlpha(0xFFFFFFFF, (0.76F + watch.rattrapanteFocusBlend() * 0.24F) * introAlpha);
        SalonSculptAssets.drawRotated(g, Art.HAND_RATTRAPANTE, cx, cy, r * 0.155F, r * 1.15F,
                watch.rattrapanteDeg(), ratTint);

        // === 旋转 72 齿外啮合黄铜驱动齿环（真齿咬合右侧行星功能齿轮！）+ 固定正位精雕表壳 ===
        float bezelSize = r * 2.08F;
        SalonSculptAssets.drawRotated(g, Art.WATCH_DRIVE_RING, cx, cy, bezelSize, bezelSize,
                watch.gearMainDeg() * 0.42F, baseGearTint);
        SalonSculptAssets.draw(g, Art.WATCH_BEZEL,
                Math.round(cx - bezelSize * 0.5F), Math.round(cy - bezelSize * 0.5F),
                Math.round(bezelSize), Math.round(bezelSize), white);

        // 音簧驻波微震环 & 参战态能量内弧 & 追针外圈瞄准游标弧
        BufferBuilder arcBuf = CinemaUiBridge.beginQuads(g);
        Matrix4f m = g.pose().last().pose();
        if (watch.gongRingAlpha() > 0.01F) {
            float vib = Mth.sin(watch.gongRingPhase()) * 1.2F * watch.gongRingAlpha();
            CinemaUiBridge.putArc(arcBuf, m, cx, cy,
                    r * 0.74F + vib, r * 0.775F + vib, 155.0F, 305.0F,
                    SRETheme.withAlpha(0xFFB8E2FF, watch.gongRingAlpha() * 0.78F * introAlpha), 48);
        }
        CinemaUiBridge.putArc(arcBuf, m, cx, cy, r * 0.76F, r * 0.78F, -90.0F,
                participating ? 360.0F : 140.0F,
                SRETheme.withAlpha(stateColor, 0.32F * introAlpha), 48);
        if (watch.rattrapanteFocusBlend() > 0.05F) {
            float aimMathDeg = watch.rattrapanteDeg() - 90.0F;
            CinemaUiBridge.putArc(arcBuf, m, cx, cy, r * 0.99F, r * 1.04F, aimMathDeg - 12.0F, 24.0F,
                    SRETheme.withAlpha(0xFFB4E2FF, 0.85F * watch.rattrapanteFocusBlend() * introAlpha), 16);
        }
        CinemaUiBridge.finishBatch(arcBuf, true);

        // 中央超频或齿轮刹车动态微读数
        if (watch.isOverclockHolding()) {
            drawCentered(g, "时间超频 14x", Math.round(cx), Math.round(cy + r * 0.24F),
                    SRETheme.withAlpha(0xFFB4E2FF, introAlpha));
        } else if (watch.brakedGearIndex() >= 0) {
            drawCentered(g, "扭矩蓄力 " + Math.round(watch.brakeTension() * 100.0F) + "%",
                    Math.round(cx), Math.round(cy + r * 0.24F),
                    SRETheme.withAlpha(SRETheme.AMBER, introAlpha));
        }
    }

    private void renderMoonphaseComplication(GuiGraphics g, float cx, float cy, float r, int white) {
        float mx = cx;
        float my = cy - r * 0.44F;
        int x0 = Math.round(mx - moonW * 0.5F);
        int y0 = Math.round(my - moonH * 0.5F);
        int w = Math.max(16, Math.round(moonW));
        int h = Math.max(10, Math.round(moonH));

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

        SalonSculptAssets.draw(g, Art.MOONPHASE_MASK, x0, y0, w, h, white);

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

    private void renderPowerReserveGauge(GuiGraphics g, float cx, float cy, float r, boolean participating) {
        float startDeg = -172.0F;
        float sweepDeg = 46.0F;
        float rIn = r * 0.62F;
        float rOut = r * 0.70F;
        float val = watch.powerReserveNeedle();

        BufferBuilder gb = CinemaUiBridge.beginQuads(g);
        Matrix4f m = g.pose().last().pose();
        CinemaUiBridge.putArc(gb, m, cx, cy, rIn, rOut, startDeg, sweepDeg,
                SRETheme.withAlpha(0xCC16121E, introAlpha), 14);
        int fillCol = watch.overclockBlend() > 0.2F ? 0xFF9CD4FF
                : (val >= 0.84F && participating ? SRETheme.GREEN : SRETheme.GILT);
        if (val > 0.02F) {
            CinemaUiBridge.putArc(gb, m, cx, cy, rIn + 1.0F, rOut - 1.0F, startDeg, sweepDeg * val,
                    SRETheme.withAlpha(fillCol, 0.85F * introAlpha), 14);
        }
        for (int k = 0; k <= 4; k++) {
            float a = (startDeg + sweepDeg * (k / 4.0F)) * Mth.DEG_TO_RAD;
            CinemaUiBridge.putStrokeSegment(gb, m,
                    cx + Mth.cos(a) * (rIn - 1.5F), cy + Mth.sin(a) * (rIn - 1.5F),
                    cx + Mth.cos(a) * (rOut + 1.8F), cy + Mth.sin(a) * (rOut + 1.8F),
                    1.0F, SRETheme.withAlpha(SRETheme.GOLD, 0.75F * introAlpha));
        }
        float pRad = (startDeg + sweepDeg * val) * Mth.DEG_TO_RAD;
        CinemaUiBridge.putStrokeSegment(gb, m,
                cx + Mth.cos(pRad) * (rIn - 5.0F), cy + Mth.sin(pRad) * (rIn - 5.0F),
                cx + Mth.cos(pRad) * (rOut + 3.5F), cy + Mth.sin(pRad) * (rOut + 3.5F),
                1.8F, SRETheme.withAlpha(0xFFFFF5CE, introAlpha));
        CinemaUiBridge.finishBatch(gb, false);
    }

    // ══════════════════════════════════════════════════════════════════
    // 5. 底部金属外件：7 点表链头像吊坠 & 6 点主表底沿月牙合盖弹扣
    // ══════════════════════════════════════════════════════════════════

    private void renderBottomHardware(GuiGraphics g) {
        // 1) 7 点表耳垂坠黄铜珠链
        float lugX = watchCx - watchR * 0.54F;
        float lugY = watchCy + watchR * 0.86F;
        float fobHookX = profileX + 11.0F;
        float fobHookY = profileY + 2.0F;
        BufferBuilder chain = CinemaUiBridge.beginQuads(g);
        Matrix4f m = g.pose().last().pose();
        int links = 14;
        for (int i = 1; i < links; i++) {
            float t = i / (float) links;
            float sag = Mth.sin(t * Mth.PI) * Math.min(18.0F, height * 0.032F);
            float sway = Mth.sin(t * Mth.PI) * watch.fobAngleDeg() * 0.25F;
            float px = Mth.lerp(t, lugX, fobHookX) + sway;
            float py = Mth.lerp(t, lugY, fobHookY) + sag;
            CinemaUiBridge.putDiamond(chain, m, px, py, (i % 2 == 0) ? 2.0F : 1.4F,
                    SRETheme.withAlpha(i % 2 == 0 ? SRETheme.GILT : SRETheme.GOLD_DIM, 0.72F * introAlpha));
        }
        CinemaUiBridge.finishBatch(chain, false);

        // 左下表链吊坠旅客铭牌（悬停单摆微倾，点击进战绩）
        int av = 20;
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
        drawText(g, clipText(snapshot.playerName(), profileW - av - 10), tx, profileY + 1,
                SRETheme.withAlpha(hoveredProfile ? SRETheme.GILT : SRETheme.IVORY, introAlpha));
        drawText(g, clipText("累计 " + snapshot.daysPlayed() + " 天 · 胜 " + snapshot.totalWins() + "/" + snapshot.totalGames() + " 局",
                profileW - av - 10), tx, profileY + 12,
                SRETheme.withAlpha(SRETheme.MUTED, 0.88F * introAlpha));

        // 2) 6 点主表底沿「月牙合盖弹扣」（替代普通长方形返回按钮）
        int claspTint = hoveredClasp
                ? SRETheme.withAlpha(0xFFFFF8E0, introAlpha)
                : SRETheme.withAlpha(0xFFEAE2D4, 0.92F * introAlpha);
        if (hoveredClasp) {
            CinemaUiBridge.fillRadialGlow(g, claspX + claspW * 0.5F, claspY + claspH * 0.5F,
                    claspW * 0.60F, claspH * 0.95F,
                    SRETheme.withAlpha(SRETheme.GILT, 0.28F * introAlpha),
                    SRETheme.withAlpha(SRETheme.GILT, 0.0F), true);
        }
        SalonSculptAssets.draw(g, Art.CLASP_BUTTON, claspX, claspY, claspW, claspH, claspTint);
        drawCentered(g, "合盖返回 [E]", claspX + claspW / 2 + 5, claspY + (claspH - font.lineHeight) / 2 + 1,
                SRETheme.withAlpha(hoveredClasp ? 0xFFFFF6D6 : SRETheme.GILT, introAlpha));

        // 旁侧微缩红漆释放销（离开）
        int lTop = hoveredLeave ? 0xEE521D27 : 0xCC1E1319;
        g.fillGradient(leaveX, leaveY + 1, leaveX + leaveW, leaveY + leaveH - 1,
                SRETheme.scaleAlpha(lTop, introAlpha), SRETheme.scaleAlpha(0xD8110C12, introAlpha));
        UiSurface.roundBorder(g, leaveX, leaveY + 1, leaveX + leaveW, leaveY + leaveH - 1, 8, 1,
                SRETheme.withAlpha(hoveredLeave ? SRETheme.EMBER : SRETheme.WAX, introAlpha));
        drawCentered(g, "离开", leaveX + leaveW / 2, leaveY + (leaveH - font.lineHeight) / 2 + 1,
                SRETheme.withAlpha(hoveredLeave ? SRETheme.IVORY : SRETheme.MUTED, introAlpha));

        // 右下角一句极克制的右键寸镜暗语
        if (width >= 680) {
            String whisper = "右键寸镜检视 · 滚轮换挡/转链 · 点齿轮直达";
            drawText(g, whisper, width - font.width(whisper) - 16, height - 16,
                    SRETheme.withAlpha(SRETheme.MUTED, 0.58F * introAlpha));
        }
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
    // 7. 右键「制表师黄铜寸镜」（同时检视主表机芯与任意行星功能齿轮！）
    // ══════════════════════════════════════════════════════════════════

    private void renderWatchmakerLoupe(GuiGraphics g, List<MenuGearSpec> items) {
        float lx = lastMouseX;
        float ly = lastMouseY;
        float size = 78.0F;
        float a = loupeAlpha * introAlpha;

        CinemaUiBridge.fillRadialGlow(g, lx, ly, size * 0.44F, size * 0.44F,
                SRETheme.withAlpha(0xFFFFF0C4, 0.22F * a),
                SRETheme.withAlpha(0xFFFFF0C4, 0.0F), true);
        SalonSculptAssets.draw(g, Art.LOUPE_RING,
                Math.round(lx - size * 0.5F), Math.round(ly - size * 0.5F),
                Math.round(size), Math.round(size), SRETheme.withAlpha(0xFFFFFFFF, a));

        String[] inspect = currentLoupeInscription(items);
        String title = inspect[0];
        String detail = inspect[1];
        int cardW = Math.min(242, Math.max(font.width(title), font.width(detail)) + 18);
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

    private String[] currentLoupeInscription(List<MenuGearSpec> items) {
        if (hoveredSatIndex >= 0 && hoveredSatIndex < items.size()) {
            MenuGearSpec spec = items.get(hoveredSatIndex);
            boolean locked = isSpecLocked(spec);
            String metalName = switch (spec.metal()) {
                case BRASS -> "黄铜";
                case ROSE_GOLD -> "玫瑰金";
                case BLUED_STEEL -> "烤蓝钢";
            };
            String head = spec.fullTitle() + " · " + spec.metal().teeth + "T " + metalName;
            String body = locked ? "已由烤蓝钢销钉锁止 · 需要管理权限" : itemSubtitle(spec.id());
            return new String[]{head, body};
        }
        if (hoveredCrown) {
            return new String[]{"12点 · 滚花洋葱头表冠", "单击切参战 · 按住上下搓动上发条"};
        }
        if (hoveredRepeaterSlide) {
            return new String[]{"9点 · 三问报时推杆滑栓", "下拉或单击驱动双音锤敲击烤蓝音簧"};
        }
        if (hoveredHackingLever) {
            return new String[]{"8点 · 烤蓝钢止秒拨片", watch.isTimeFrozen() ? "已凝固全表及功能齿轮 · 单击释放" : "单击凝固主表与全部功能齿轮"};
        }
        if (hoveredMoonWindow) {
            return new String[]{"12点 · 午夜珐琅月相星象窗", "随昼夜流转 · 投票/发车燃起读秒弧"};
        }
        if (hoveredPowerGauge) {
            return new String[]{"10点 · 动力储存扇形表", "就绪 " + snapshot.readyCount() + "/" + snapshot.minPlayerCount() + " · 搓表冠可满弦"};
        }
        if (hoveredHand > 0) {
            return new String[]{hoveredHand == 1 ? "宝玑镂空分针" : "宝玑镂空时针", "拖转可倒流全部功能齿轮 · 12:00 敲钟"};
        }
        if (hoveredCenterCage) {
            return new String[]{"宝玑三臂陀飞轮 · 4.0 Hz", String.format(Locale.ROOT, "当前 %.1f RPM · 长按全场 14x 超频", watch.currentRpm())};
        }
        if (hoveredCoreGear >= 0 && hoveredCoreGear < CORE_GEAR_NAMES.length) {
            return new String[]{CORE_GEAR_NAMES[hoveredCoreGear], "按住手指刹车蓄力 · 松手弹射回转"};
        }
        if (hoveredBezelRing) {
            return new String[]{"72齿外啮合主表圈", "按住旋转拖转可直接机械换挡"};
        }
        return new String[]{"CALIBRE ORRERY · RRE-1924", "移镜扫视表件或任意行星功能齿轮"};
    }

    // ══════════════════════════════════════════════════════════════════
    // 命中测试与 100% 纯鼠标交互（彻底移除键盘选单与按键点击）
    // ══════════════════════════════════════════════════════════════════

    private void updateHoverState(int mouseX, int mouseY, List<MenuGearSpec> items) {
        hoveredTabBtn = -1;
        hoveredSatIndex = -1;
        hoveredCoreGear = -1;
        hoveredHand = 0;
        hoveredScrollUp = false;
        hoveredScrollDown = false;

        // 1. 右上机械变速箱档位滑槽
        if (mouseY >= gearboxY && mouseY <= gearboxY + gearboxH) {
            for (int i = 0; i < tabBtnX.length; i++) {
                if (mouseX >= tabBtnX[i] && mouseX <= tabBtnX[i] + tabBtnW[i]) {
                    hoveredTabBtn = i;
                    break;
                }
            }
        }

        // 2. 无限滚动步进箭扣（仅超 6 颗时有效）
        if (items.size() > TourbillonWatchEngine.MAX_VISIBLE_GEARS) {
            float dUp = Mth.sqrt((mouseX - scrollUpCx) * (mouseX - scrollUpCx) + (mouseY - scrollUpCy) * (mouseY - scrollUpCy));
            float dDown = Mth.sqrt((mouseX - scrollDownCx) * (mouseX - scrollDownCx) + (mouseY - scrollDownCy) * (mouseY - scrollDownCy));
            hoveredScrollUp = dUp <= scrollBtnR + 3;
            hoveredScrollDown = dDown <= scrollBtnR + 3;
        }

        // 3. 右侧行星功能齿轮精确圆形命中（优先最靠近圆心的那颗）
        if (hoveredTabBtn < 0 && !hoveredScrollUp && !hoveredScrollDown) {
            float bestD = Float.MAX_VALUE;
            for (int i = 0; i < items.size() && i < satPosX.length; i++) {
                if (satAlphaCache[i] < 0.35F) continue;
                float hitR = satGearR * (1.02F + watch.satHover(i) * 0.12F);
                float d = Mth.sqrt((mouseX - satPosX[i]) * (mouseX - satPosX[i])
                        + (mouseY - satPosY[i]) * (mouseY - satPosY[i]));
                if (d <= hitR && d < bestD) {
                    bestD = d;
                    hoveredSatIndex = i;
                }
            }
        }

        // 4. 左侧主怀表外壳附件
        hoveredCrown = hoveredSatIndex < 0 && hoveredTabBtn < 0
                && Math.abs(mouseX - crownCx) <= crownW * 0.62F + 52.0F
                && Math.abs(mouseY - crownCy) <= crownH * 0.60F;
        hoveredRepeaterSlide = hoveredSatIndex < 0
                && Math.abs(mouseX - slideCx) <= slideW * 0.85F
                && Math.abs(mouseY - slideCy) <= slideH * 0.65F;
        float distLever = Mth.sqrt((mouseX - leverHandleX) * (mouseX - leverHandleX)
                + (mouseY - leverHandleY) * (mouseY - leverHandleY));
        hoveredHackingLever = hoveredSatIndex < 0 && !hoveredRepeaterSlide
                && distLever <= Math.max(16.0F, leverW * 0.44F);

        // 5. 主怀表内部零件
        float dx = mouseX - watchCx;
        float dy = mouseY - watchCy;
        float dist = Mth.sqrt(dx * dx + dy * dy);
        boolean inWatch = hoveredSatIndex < 0 && hoveredTabBtn < 0 && !hoveredCrown
                && !hoveredRepeaterSlide && !hoveredHackingLever;

        hoveredCenterCage = inWatch && dist <= watchR * 0.30F;
        hoveredMoonWindow = inWatch && !hoveredCenterCage
                && Math.abs(mouseX - moonCx) <= moonW * 0.46F
                && Math.abs(mouseY - moonCy) <= moonH * 0.48F;

        float angleDeg = (float) Math.toDegrees(Math.atan2(dy, dx));
        hoveredPowerGauge = inWatch && !hoveredCenterCage && !hoveredMoonWindow
                && dist >= watchR * 0.54F && dist <= watchR * 0.76F
                && angleDeg >= -176.0F && angleDeg <= -120.0F;

        if (inWatch && !hoveredCenterCage && dist <= watchR * 0.82F) {
            if (hitHandSegment(mouseX, mouseY, watch.minuteHandDeg(), watchR * 0.28F, watchR * 0.78F, 8.5F)) {
                hoveredHand = 1;
            } else if (hitHandSegment(mouseX, mouseY, watch.hourHandDeg(), watchR * 0.28F, watchR * 0.56F, 8.5F)) {
                hoveredHand = 2;
            }
        }

        if (inWatch && !hoveredCenterCage && hoveredHand == 0 && !hoveredMoonWindow && dist <= watchR * 0.84F) {
            float bestD = Float.MAX_VALUE;
            for (int i = 0; i < TourbillonWatchEngine.GEAR_LAYOUT.length; i++) {
                float gx = watchCx + TourbillonWatchEngine.GEAR_LAYOUT[i][0] * watchR;
                float gy = watchCy + TourbillonWatchEngine.GEAR_LAYOUT[i][1] * watchR;
                float gr = TourbillonWatchEngine.GEAR_LAYOUT[i][2] * watchR;
                float gd = Mth.sqrt((mouseX - gx) * (mouseX - gx) + (mouseY - gy) * (mouseY - gy));
                if (gd <= gr && gd < bestD) {
                    bestD = gd;
                    hoveredCoreGear = i;
                }
            }
        }

        hoveredBezelRing = inWatch && dist >= watchR * 0.78F && dist <= watchR * 1.08F;

        // 6. 底部外件
        hoveredClasp = hoveredSatIndex < 0 && mouseX >= claspX && mouseX <= claspX + claspW
                && mouseY >= claspY && mouseY <= claspY + claspH;
        hoveredLeave = hoveredSatIndex < 0 && mouseX >= leaveX && mouseX <= leaveX + leaveW
                && mouseY >= leaveY && mouseY <= leaveY + leaveH;
        hoveredProfile = !hoveredClasp && !hoveredLeave && hoveredSatIndex < 0
                && mouseX >= profileX && mouseX <= profileX + profileW
                && mouseY >= profileY && mouseY <= profileY + profileH;
    }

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
        if (button == 1) {
            loupeHolding = true;
            playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.65F, 0.22F);
            return true;
        }
        if (button != 0) {
            return false;
        }
        GearGroupSpec activeGroup = LobbyMenuRegistry.group(watch.activeTab());
        List<MenuGearSpec> items = activeGroup.items();

        // 1. 右上机械变速箱档位滑槽换挡
        if (hoveredTabBtn >= 0) {
            watch.selectTab(hoveredTabBtn, LobbyMenuRegistry.groupCount(), soundSink);
            return true;
        }
        // 2. 无限滚动步进箭扣
        if (hoveredScrollUp) {
            watch.scrollRing(-1.5F, items.size(), soundSink);
            return true;
        }
        if (hoveredScrollDown) {
            watch.scrollRing(1.5F, items.size(), soundSink);
            return true;
        }
        // 3. 右侧行星功能齿轮点击 0 延迟直达！
        if (hoveredSatIndex >= 0 && hoveredSatIndex < items.size()) {
            MenuGearSpec spec = items.get(hoveredSatIndex);
            watch.burstSparks(satPosX[hoveredSatIndex], satPosY[hoveredSatIndex], 10, itemAccent(spec.id()));
            activate(spec.id(), hoveredSatIndex);
            return true;
        }
        // 4. 12 点表冠
        if (hoveredCrown) {
            watch.beginCrownHold(mouseY);
            return true;
        }
        // 5. 9 点三问滑栓
        if (hoveredRepeaterSlide) {
            watch.beginRepeaterSlide(mouseY);
            playSound(SoundEvents.UI_BUTTON_CLICK.value(), 1.18F, 0.25F);
            return true;
        }
        // 6. 8 点烤蓝钢止秒拨片
        if (hoveredHackingLever) {
            watch.toggleChronostasis(watchCx, watchCy, soundSink);
            return true;
        }
        // 7. 手抓宝玑指针调时
        if (hoveredHand > 0) {
            watch.beginHandDrag(hoveredHand == 2, watchCx, watchCy, mouseX, mouseY);
            playSound(SoundEvents.UI_BUTTON_CLICK.value(), 1.55F, 0.20F);
            return true;
        }
        // 8. 中央陀飞轮 14× 超频
        if (hoveredCenterCage) {
            watch.setOverclockHolding(true);
            playSound(TMMSounds.UI_RISER, 1.45F, 0.28F);
            return true;
        }
        // 9. 表芯 5 枚齿轮手指刹车
        if (hoveredCoreGear >= 0) {
            watch.beginGearBrake(hoveredCoreGear);
            playSound(SoundEvents.CHAIN_HIT, 0.92F, 0.24F);
            return true;
        }
        // 10. 主表外圈旋转拖动换挡
        if (hoveredBezelRing) {
            watch.beginBezelDrag(watchCx, watchCy, mouseX, mouseY);
            return true;
        }
        // 11. 底部外件
        if (hoveredClasp) {
            activate("resume", -1);
            return true;
        }
        if (hoveredLeave) {
            activate("disconnect", -1);
            return true;
        }
        if (hoveredProfile) {
            activate("player_stats", -1);
            return true;
        }
        // 12. 若当前档位超过 6 颗且按在右侧轨道空白处：直接开始上下拖拽齿轮链！
        if (items.size() > TourbillonWatchEngine.MAX_VISIBLE_GEARS && mouseX > watchCx + watchR * 0.85F) {
            watch.beginRingDrag(mouseY);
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
                watch.dragBezel(watchCx, watchCy, mouseX, mouseY, LobbyMenuRegistry.groupCount(), soundSink);
                return true;
            }
            if (watch.isRingDragging()) {
                int count = LobbyMenuRegistry.group(watch.activeTab()).items().size();
                watch.dragRing(mouseY, satGearR * 1.45F, count, soundSink);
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
            if (watch.isRingDragging()) {
                watch.endRingDrag();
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
            int count = LobbyMenuRegistry.group(watch.activeTab()).items().size();
            boolean overRightOrrery = mouseX > watchCx + watchR * 0.85F;
            if (overRightOrrery && count > TourbillonWatchEngine.MAX_VISIBLE_GEARS) {
                watch.scrollRing(scrollY < 0 ? 1.0F : -1.0F, count, soundSink);
                return true;
            }
            watch.cycleTab(scrollY < 0 ? 1 : -1, LobbyMenuRegistry.groupCount(), soundSink);
            return true;
        }
        return false;
    }

    /**
     * 彻底移除键盘选择与点击菜单按钮功能：仅保留 {@code ESC} 与背包键（默认 {@code E}）关闭菜单。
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
    // 全部 20 项大厅功能路由
    // ══════════════════════════════════════════════════════════════════

    private void activate(String id, int satIndex) {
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
                    triggerLockedFeedback(satIndex);
                }
            }
            case "role_rotation" -> {
                if (snapshot.operator()) {
                    playClick();
                    minecraft.setScreen(new RoleRosterEditScreen());
                } else {
                    triggerLockedFeedback(satIndex);
                }
            }
            default -> {
            }
        }
    }

    private void triggerLockedFeedback(int satIndex) {
        float fx = (satIndex >= 0 && satIndex < satPosX.length) ? satPosX[satIndex] : watchCx;
        float fy = (satIndex >= 0 && satIndex < satPosY.length) ? satPosY[satIndex] : watchCy;
        watch.triggerLockedSatelliteJolt(satIndex, fx, fy);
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
    // 元数据与防闪白绘图工具
    // ══════════════════════════════════════════════════════════════════

    private boolean isSpecLocked(MenuGearSpec spec) {
        return spec.widgetKind() == GearWidgetKind.ADMIN_LOCKED && !snapshot.operator();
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
