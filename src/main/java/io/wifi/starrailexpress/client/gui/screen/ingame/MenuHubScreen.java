package io.wifi.starrailexpress.client.gui.screen.ingame;

import com.mojang.blaze3d.vertex.BufferBuilder;
import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.client.gui.lobby.MirrorShardEngine;
import io.wifi.starrailexpress.client.gui.lobby.MirrorShardEngine.RightReleaseOutcome;
import io.wifi.starrailexpress.client.gui.lobby.MirrorShardEngine.Shard;
import io.wifi.starrailexpress.client.gui.lobby.MirrorShardEngine.Tier;
import io.wifi.starrailexpress.client.gui.lobby.SalonLiveDataSnapshot;
import io.wifi.starrailexpress.client.gui.lobby.SalonSculptAssets;
import io.wifi.starrailexpress.client.gui.lobby.SalonSculptAssets.Art;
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

/**
 * <b>击碎午夜之镜 · 左轮碎镜引力宇宙（大厅主菜单）</b>。
 *
 * <p>
 * 彻底砸碎传统方框面板与卡片网格：按 {@code E} 的瞬间一声左轮枪响将视野击碎为 20 块形态各异的
 * 不规则黑曜石鎏金碎镜，无框悬浮于实时 3D 大厅之前，全部 20 个大厅入口一眼直达、零二级隐藏。
 * 与对局背包 {@link LimitedInventoryScreen} 完全独立。
 * </p>
 *
 * <ul>
 *     <li><b>左键轻点（0 延迟直达） / 左键拖拽乱砸</b>：轻点任意碎镜秒进对应页面；按住拖出即可当保龄球狠砸全场碎镜连锁弹跳；
 *     将「头等护照」碎镜直接扔进中心弹孔裂隙即可切换参战状态！</li>
 *     <li><b>右键点射（6 发左轮 + 甩巢抛壳）</b>：对着任意碎镜开枪轰飞引发台球刚体碰撞与玻璃碎晶；打空 6 发或按 {@code R} 触发甩巢换弹，
 *     6 枚真实物理黄铜弹壳落地叮当弹跳！</li>
 *     <li><b>右键长按（手搓引力黑洞）</b>：光标坍缩为黑金吸积盘奇点，将全屏 20 块碎镜卷成高速旋转星漩，松手爆发超新星冲击波炸飞全场！</li>
 *     <li><b>{@code G} 键重力场翻转</b>：一键在失重星图与 1G 砸落屏底玻璃堆间自由切换！</li>
 *     <li><b>关菜单时间倒流</b>：按 {@code E} / {@code ESC} 触发《信条》式 0.22s 逆碎裂复原动画无缝回归大厅。</li>
 * </ul>
 */
public final class MenuHubScreen extends Screen {

    private static final long SNAPSHOT_INTERVAL_MS = 500L;
    private static final float DRAG_START_PX = 7.0F;

    private final MirrorShardEngine engine = new MirrorShardEngine();
    private final FrameClock clock = new FrameClock();

    private SalonLiveDataSnapshot snapshot;
    private long lastSnapshotMs;
    private boolean openedOnce;
    private float timeSec;

    // 左键短按/长拖判定
    @Nullable
    private Shard pressedShard;
    private double pressDownX, pressDownY;
    private boolean draggingShardActive;

    // 悬停与键盘焦点
    @Nullable
    private Shard hoveredShard;
    private int focusedIndex = -1;

    // 参战乐观态（1.8s 防网络回弹）
    @Nullable
    private Boolean optimisticParticipating;
    private long optimisticUntilMs;

    // 左下角浮空左轮弹巢与重力按钮坐标
    private float cylCx, cylCy, cylSize;
    private int gravBtnX, gravBtnY, gravBtnW, gravBtnH;
    private boolean hoveredCylinder, hoveredGravityBtn;
    private float crosshairKick;
    private float wheelSpinDeg;

    private final MirrorShardEngine.SoundSink soundSink = new MirrorShardEngine.SoundSink() {
        @Override
        public void onShardCollision(float intensity) {
            playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 0.95F + intensity * 0.55F, 0.24F + intensity * 0.34F);
        }

        @Override
        public void onShellBounce(float intensity) {
            playSound(SoundEvents.CHAIN_HIT, 1.55F + intensity * 0.45F, 0.20F + intensity * 0.25F);
        }

        @Override
        public void onAutoReloadStart() {
            playSound(TMMSounds.ITEM_DERRINGER_RELOAD, 1.05F, 0.55F);
        }
    };

    public MenuHubScreen() {
        super(Component.literal("Ricord Rail Express"));
    }

    @Override
    protected void init() {
        super.init();
        pressedShard = null;
        draggingShardActive = false;
        engine.cancelPointers();
        requestShowcaseMap();
        refreshSnapshot();
        computeHudAnchors();
        boolean firstOpen = !openedOnce;
        openedOnce = true;
        engine.layout(width, height, firstOpen);
        if (firstOpen) {
            boolean motion = CinemaUiBridge.motionEnabled();
            engine.triggerOpeningShatter(motion);
            if (motion) {
                playSound(TMMSounds.ITEM_REVOLVER_SHOOT, 1.12F, 0.34F);
                playSound(SoundEvents.GLASS_BREAK, 1.24F, 0.36F);
            }
        }
    }

    private void computeHudAnchors() {
        float ref = Math.min(width / 640.0F, height / 360.0F);
        cylSize = Mth.clamp(42.0F * ref, 32.0F, 64.0F);
        cylCx = Math.max(26.0F, width * 0.058F);
        cylCy = height - Math.max(28.0F, height * 0.115F);
        gravBtnW = Mth.clamp(Math.round(52.0F * ref), 44, 72);
        gravBtnH = 15;
        gravBtnX = Math.round(cylCx + cylSize * 0.56F);
        gravBtnY = Math.round(cylCy + cylSize * 0.14F);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** 严格覆写空实现：让碎镜裂隙背后清晰通透地透出实时 3D 大厅，绝不触发原版糊屏。 */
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
        if (engine.isCloseFinished()) {
            minecraft.setScreen(null);
        }
    }

    // ══════════════════════════════════════════════════════════════════
    // 主渲染管线（纯 2D 多边形碎镜 + 实时 3D 透视裂隙 + 左轮弹巢 + 黑洞）
    // ══════════════════════════════════════════════════════════════════

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        float dt = clock.tick();
        timeSec += dt;
        boolean motion = CinemaUiBridge.motionEnabled();

        // 更新悬停命中
        hoveredCylinder = distSq(mouseX, mouseY, cylCx, cylCy) <= (cylSize * 0.56F) * (cylSize * 0.56F);
        hoveredGravityBtn = mouseX >= gravBtnX && mouseX <= gravBtnX + gravBtnW
                && mouseY >= gravBtnY && mouseY <= gravBtnY + gravBtnH;
        hoveredShard = (hoveredCylinder || hoveredGravityBtn || engine.isClosing())
                ? null : engine.pickShard(mouseX, mouseY);

        boolean wasBlackHole = engine.isBlackHoleActive();
        engine.update(dt, mouseX, mouseY, hoveredShard, motion, soundSink);
        if (engine.isBlackHoleActive() && !wasBlackHole) {
            playSound(TMMSounds.UI_RISER, 1.35F, 0.34F);
        }

        if (engine.isCloseFinished()) {
            minecraft.setScreen(null);
            return;
        }

        if (crosshairKick > 0.0F) {
            crosshairKick = Math.max(0.0F, crosshairKick - dt * 6.5F);
        }
        if (motion) {
            wheelSpinDeg = (wheelSpinDeg + dt * 42.0F) % 360.0F;
        }

        float visAlpha = engine.isClosing()
                ? Math.max(0.0F, 1.0F - SRETheme.easeInOutCubic(engine.closeProgress()))
                : SRETheme.easeOutCubic(Mth.clamp(engine.openElapsed() / 0.18F, 0.0F, 1.0F));
        if (visAlpha <= 0.01F) {
            return;
        }

        float sx = motion ? engine.shakeX(timeSec) : 0.0F;
        float sy = motion ? engine.shakeY(timeSec) : 0.0F;

        g.pose().pushPose();
        g.pose().translate(sx, sy, 0.0F);

        // 1. 电影聚光暗角（微透实时 3D 大厅，高对比度突出鎏金碎镜与裂隙电弧）
        renderAtmosphereBackdrop(g, visAlpha);

        // 2. 全屏放射蛛网裂纹与星轨引力回归细丝
        renderShatterCrackWeb(g, visAlpha);

        // 3. 20 块不规则多边形黑曜石碎镜（普通层优先绘制，悬停/拖拽碎镜置顶！）
        renderAllShards(g, mouseX, mouseY, visAlpha);

        // 4. 顶部无框全息候车播报（零死板顶栏！）
        renderFloatingDepartureWhisper(g, visAlpha);

        // 5. 左下角浮空 6 发左轮弹巢 + 重力开关 + 右下极简玩法提示
        g.flush();
        g.pose().pushPose();
        g.pose().translate(0.0F, 0.0F, 120.0F);
        renderRevolverAndGravityHud(g, visAlpha);
        g.pose().popPose();

        // 6. 子弹曳光、枪口星芒、物理抛飞黄铜弹壳、棱镜玻璃碎晶、冲击波与黑洞奇点
        g.flush();
        g.pose().pushPose();
        g.pose().translate(0.0F, 0.0F, 180.0F);
        renderCombatAndSingularityFx(g, mouseX, mouseY, visAlpha);
        g.pose().popPose();

        g.pose().popPose();
    }

    // ══════════════════════════════════════════════════════════════════
    // 1. 电影聚光暗角与裂隙氛围
    // ══════════════════════════════════════════════════════════════════

    private void renderAtmosphereBackdrop(GuiGraphics g, float alpha) {
        // 极轻的午夜暗蓝薄纱 + 电影边缘暗角：背后 3D 大厅依然清晰可见
        g.fillGradient(0, 0, width, height,
                SRETheme.withAlpha(0xFF070912, 0.44F * alpha),
                SRETheme.withAlpha(0xFF06070F, 0.52F * alpha));
        CinemaUiBridge.drawCinemaVignette(g, width, height, 0.72F * alpha);

        // 中心主弹孔放射微光（随参加/休整在翡翠绿与冷霜蓝间呼吸变换）
        int riftCol = effectiveParticipating() ? SRETheme.GREEN : SRETheme.BLUE;
        float cx = width * 0.50F;
        float cy = height * 0.485F;
        float pulse = 0.85F + 0.15F * Mth.sin(timeSec * 2.4F);
        CinemaUiBridge.fillRadialGlow(g, cx, cy, width * 0.24F, height * 0.28F,
                SRETheme.withAlpha(riftCol, 0.16F * pulse * alpha),
                SRETheme.withAlpha(riftCol, 0.0F), true);
    }

    // ══════════════════════════════════════════════════════════════════
    // 2. 放射蛛网裂纹与引力回归细丝
    // ══════════════════════════════════════════════════════════════════

    private void renderShatterCrackWeb(GuiGraphics g, float alpha) {
        float cx = width * 0.50F;
        float cy = height * 0.485F;
        float maxReach = Mth.sqrt(width * width + height * height) * 0.55F;
        float crackGrowth = engine.isClosing()
                ? (1.0F - engine.closeProgress())
                : SRETheme.easeOutQuart(Mth.clamp(engine.openElapsed() / 0.26F, 0.0F, 1.0F));
        float openingFlare = Mth.clamp(1.0F - engine.openElapsed() / 0.45F, 0.0F, 1.0F);
        int riftCol = effectiveParticipating() ? SRETheme.GREEN : SRETheme.BLUE;
        int rayCol = SRETheme.blendColors(SRETheme.GOLD, riftCol, 0.28F);

        BufferBuilder lines = CinemaUiBridge.beginQuads(g);
        Matrix4f m = g.pose().last().pose();

        // 18 道放射碎镜主裂纹（双折线，自带开屏电弧亮闪）
        for (int i = 0; i < MirrorShardEngine.CRACK_RAYS; i++) {
            float a = engine.crackAngles[i];
            float reach = maxReach * engine.crackReach[i] * crackGrowth;
            float midR = reach * 0.46F;
            float midA = a + engine.crackMidBend[i];
            float mx = cx + Mth.cos(midA) * midR;
            float my = cy + Mth.sin(midA) * midR;
            float ex = cx + Mth.cos(a) * reach;
            float ey = cy + Mth.sin(a) * reach;
            float rayAlpha = (0.14F + openingFlare * 0.48F) * alpha;
            float thick = 0.85F + openingFlare * 1.4F;
            CinemaUiBridge.putStrokeSegment(lines, m, cx, cy, mx, my, thick, SRETheme.withAlpha(rayCol, rayAlpha));
            CinemaUiBridge.putStrokeSegment(lines, m, mx, my, ex, ey, thick * 0.72F,
                    SRETheme.withAlpha(SRETheme.GILT, rayAlpha * 0.62F));
        }

        // 当有碎镜被打飞或被拖走且未处于 1G 重力态时，浮现极细的星轨引力回归丝
        if (!engine.isGravityMode()) {
            for (Shard s : engine.shards()) {
                float dx = s.x - s.anchorX;
                float dy = s.y - s.anchorY;
                float dist = Mth.sqrt(dx * dx + dy * dy);
                if (dist > 22.0F) {
                    float tAlpha = Mth.clamp((dist - 22.0F) / 140.0F, 0.0F, 0.42F) * alpha;
                    CinemaUiBridge.putStrokeSegment(lines, m, s.anchorX, s.anchorY, s.x, s.y, 0.9F,
                            SRETheme.withAlpha(SRETheme.GILT, tAlpha));
                    CinemaUiBridge.putDiamond(lines, m, s.anchorX, s.anchorY, 2.2F,
                            SRETheme.withAlpha(SRETheme.GOLD, tAlpha * 1.3F));
                }
            }
        }
        CinemaUiBridge.finishBatch(lines, true);
    }

    // ══════════════════════════════════════════════════════════════════
    // 3. 20 块不规则多边形黑曜石碎镜渲染
    // ══════════════════════════════════════════════════════════════════

    private void renderAllShards(GuiGraphics g, int mouseX, int mouseY, float alpha) {
        List<Shard> list = engine.shards();
        Shard top1 = hoveredShard;
        Shard top2 = engine.draggedShard();
        for (int i = 0; i < list.size(); i++) {
            Shard s = list.get(i);
            if (s == top1 || s == top2) continue;
            renderSingleShard(g, s, i == focusedIndex, mouseX, mouseY, alpha);
        }
        if (top1 != null && top1 != top2) {
            g.flush();
            g.pose().pushPose();
            g.pose().translate(0.0F, 0.0F, 40.0F);
            renderSingleShard(g, top1, top1.index == focusedIndex, mouseX, mouseY, alpha);
            g.pose().popPose();
        }
        if (top2 != null) {
            g.flush();
            g.pose().pushPose();
            g.pose().translate(0.0F, 0.0F, 80.0F);
            renderSingleShard(g, top2, top2.index == focusedIndex, mouseX, mouseY, alpha);
            g.pose().popPose();
        }
    }

    private void renderSingleShard(GuiGraphics g, Shard s, boolean focused, int mouseX, int mouseY, float alpha) {
        float hov = Math.max(s.hover, focused ? 0.85F : 0.0F);
        boolean locked = isLockedAdminShard(s.id);
        int accent = shardAccent(s.id);

        g.pose().pushPose();
        g.pose().translate(s.x, s.y, 0.0F);
        if (Math.abs(s.angle) > 0.001F) {
            g.pose().mulPose(new Quaternionf().rotationZ(s.angle));
        }
        if (Math.abs(s.scale - 1.0F) > 0.002F) {
            g.pose().scale(s.scale, s.scale, 1.0F);
        }

        Matrix4f m = g.pose().last().pose();
        int n = s.vx.length;

        // Layer 1: 悬空立体投射暗影（让碎镜明显漂浮在 3D 大厅上方！）
        BufferBuilder tri = CinemaUiBridge.beginTriangles(g);
        int shCol = SRETheme.withAlpha(0xFF030206, (0.48F + hov * 0.14F) * alpha);
        float shOffX = 3.5F + hov * 3.0F;
        float shOffY = 5.0F + hov * 4.0F;
        for (int i = 0; i < n; i++) {
            int next = (i + 1) % n;
            CinemaUiBridge.putTriangle(tri, m,
                    shOffX, shOffY, shCol,
                    s.vx[i] + shOffX, s.vy[i] + shOffY, shCol,
                    s.vx[next] + shOffX, s.vy[next] + shOffY, shCol);
        }

        // Layer 2: 黑曜石半透明切面镜体（内部呈宝石多面体微渐变，透而不糊！）
        int baseCenter = s.tier == Tier.CENTER_CORE
                ? SRETheme.blendColors(0xFF151924, accent, 0.28F)
                : (locked ? 0xFF17131B : SRETheme.blendColors(0xFF1B1626, accent, 0.12F + hov * 0.22F));
        int baseEdge = locked ? 0xFF0B0A10 : SRETheme.blendColors(0xFF0D0B14, accent, 0.06F + hov * 0.14F);
        if (s.hitFlash > 0.02F) {
            baseCenter = SRETheme.blendColors(baseCenter, 0xFFFFF5D4, s.hitFlash * 0.55F);
            baseEdge = SRETheme.blendColors(baseEdge, SRETheme.GILT, s.hitFlash * 0.45F);
        }
        float glassOpacity = (s.tier == Tier.CENTER_CORE ? 0.88F : (locked ? 0.72F : 0.85F)) * alpha;
        int cCenter = SRETheme.withAlpha(baseCenter, glassOpacity);
        int cEdge = SRETheme.withAlpha(baseEdge, glassOpacity * 0.96F);
        for (int i = 0; i < n; i++) {
            int next = (i + 1) % n;
            CinemaUiBridge.putTriangle(tri, m,
                    -s.halfW * 0.14F, -s.halfH * 0.18F, cCenter,
                    s.vx[i], s.vy[i], cEdge,
                    s.vx[next], s.vy[next], cEdge);
        }
        CinemaUiBridge.finishBatch(tri, false);

        // Layer 3: 动态镜面玻璃斜向折光高光（随碎镜角度与鼠标位置真实闪烁！）
        BufferBuilder glare = CinemaUiBridge.beginTriangles(g);
        float glintPhase = Mth.sin(s.angle * 2.2F + (mouseX - s.x) * 0.008F + s.index * 0.7F);
        float glintAlpha = (0.06F + Math.abs(glintPhase) * 0.08F + hov * 0.10F + s.hitFlash * 0.28F) * alpha;
        int hiCol = SRETheme.withAlpha(SRETheme.blendColors(0xFFE6F0FF, SRETheme.GILT, 0.45F), glintAlpha);
        int hiZero = SRETheme.withAlpha(0xFFFFFFFF, 0.0F);
        // 顶部两个切面呈冷暖镜面反光
        for (int i = 0; i < Math.min(2, n); i++) {
            int next = (i + 1) % n;
            CinemaUiBridge.putTriangle(glare, m,
                    0.0F, 0.0F, hiZero,
                    s.vx[i] * 0.94F, s.vy[i] * 0.94F, hiCol,
                    s.vx[next] * 0.94F, s.vy[next] * 0.94F, hiCol);
        }
        CinemaUiBridge.finishBatch(glare, true);

        // Layer 4: 内切棱镜折射细边 + 锋利熔金裂口外框
        BufferBuilder edges = CinemaUiBridge.beginQuads(g);
        int prismCol = SRETheme.withAlpha(accent, (0.28F + hov * 0.50F + s.hitFlash * 0.45F) * alpha);
        int goldEdge = s.hitFlash > 0.15F
                ? SRETheme.withAlpha(0xFFFFF8DC, alpha)
                : SRETheme.withAlpha(hov > 0.25F ? SRETheme.GILT : (locked ? SRETheme.BRONZE : SRETheme.GOLD),
                        (0.62F + hov * 0.36F) * alpha);
        float edgeW = 1.25F + hov * 0.95F + s.hitFlash * 1.1F;
        for (int i = 0; i < n; i++) {
            int next = (i + 1) % n;
            CinemaUiBridge.putStrokeSegment(edges, m,
                    s.vx[i] * 0.88F, s.vy[i] * 0.88F,
                    s.vx[next] * 0.88F, s.vy[next] * 0.88F, 0.9F, prismCol);
            CinemaUiBridge.putStrokeSegment(edges, m,
                    s.vx[i], s.vy[i], s.vx[next], s.vy[next], edgeW, goldEdge);
        }
        CinemaUiBridge.finishBatch(edges, false);

        // 悬停或击中时的外溢柔光
        if (hov > 0.05F || s.hitFlash > 0.05F) {
            float glowA = Math.max(hov * 0.22F, s.hitFlash * 0.42F) * alpha;
            CinemaUiBridge.fillRadialGlow(g, 0.0F, 0.0F, s.halfW * 1.15F, s.halfH * 1.15F,
                    SRETheme.withAlpha(accent, glowA), SRETheme.withAlpha(accent, 0.0F), true);
        }

        // Layer 5: 镜内活体符号、旗帜、头像与刀刻般清晰的标题
        renderShardInterior(g, s, hov, locked, accent, alpha);

        g.pose().popPose();
    }

    private void renderShardInterior(GuiGraphics g, Shard s, float hov, boolean locked, int accent, float alpha) {
        int white = SRETheme.withAlpha(0xFFFFFFFF, alpha);

        // === 中心主弹孔时间裂隙核心（参加本局 / 退出本局） ===
        if (s.tier == Tier.CENTER_CORE) {
            boolean participating = effectiveParticipating();
            float gearSize = s.halfW * 1.56F;
            float dir = participating ? 1.0F : -0.45F;
            SalonSculptAssets.drawRotated(g, Art.CENTER_RIFT_GEAR, 0.0F, 0.0F, gearSize, gearSize,
                    wheelSpinDeg * dir, SRETheme.withAlpha(accent, 0.82F * alpha));
            if (engine.isPassportNearRift()) {
                CinemaUiBridge.fillRadialGlow(g, 0.0F, 0.0F, s.halfW * 1.55F, s.halfH * 1.55F,
                        SRETheme.withAlpha(SRETheme.GILT, 0.62F * alpha), 0x00F3CF83, true);
            }
            String main = engine.isPassportNearRift() ? "松手切换!" : (participating ? "准点登车" : "暂留站台");
            String sub = participating ? "点击/开枪退出" : "点击/开枪参加";
            drawCentered(g, main, 0, -8, SRETheme.withAlpha(0xFFFFF8E2, alpha));
            drawCentered(g, clipText(sub, Math.round(s.halfW * 1.65F)), 0, 4,
                    SRETheme.withAlpha(accent, 0.95F * alpha));
            return;
        }

        // === 头等护照 / 详细战绩碎镜（内嵌实时高清玩家头像） ===
        if ("player_stats".equals(s.id)) {
            int av = Mth.clamp(Math.round(s.halfH * 0.92F), 16, 26);
            int ax = -Math.round(s.halfW * 0.72F);
            int ay = -av / 2 - 2;
            UiSurface.roundBorder(g, ax - 1, ay - 1, ax + av + 1, ay + av + 1, 2, 1,
                    SRETheme.withAlpha(SRETheme.GOLD, 0.85F * alpha));
            UiSurface.drawPlayerAvatar(g, snapshot.playerUuid(), ax, ay, av, alpha, false);
            int tx = ax + av + 5;
            int maxW = Math.max(24, Math.round(s.halfW * 0.78F) - tx);
            drawText(g, clipText(snapshot.playerName(), maxW), tx, ay,
                    SRETheme.withAlpha(hov > 0.3F ? SRETheme.GILT : SRETheme.IVORY, alpha));
            drawText(g, clipText(snapshot.daysPlayed() + "天 · 战绩", maxW), tx, ay + 10,
                    SRETheme.withAlpha(SRETheme.GILT, 0.90F * alpha));
            if (s.halfH >= 24.0F) {
                drawCentered(g, clipText("胜 " + snapshot.totalWins() + "/" + snapshot.totalGames() + " · 拖入核心参战",
                        Math.round(s.halfW * 1.65F)), 0, Math.round(s.halfH * 0.42F),
                        SRETheme.withAlpha(SRETheme.MUTED, 0.85F * alpha));
            }
            return;
        }

        // === 内环 6 大主碎镜 ===
        if (s.tier == Tier.INNER_MAJOR) {
            if ("role_rate_up".equals(s.id)) {
                // 概率 UP 碎镜：镜面内直接倒映当期 UP 职业的真实 14×17 风动专属旗帜！
                ResourceLocation flag = snapshot.rateUpRoleId() != null
                        ? RoleFlagRenderer.resolveRoleSpriteById(snapshot.rateUpRoleId())
                        : RoleFlagRenderer.resolveRoleSprite(null);
                RoleFlagRenderer.drawWavingVelvetPennantFlag(g, flag, -s.halfW * 0.44F, -s.halfH * 0.68F,
                        1, accent, alpha, false, 0.0F, timeSec, 0.55F + hov * 0.85F, 0.9F);
                int tx = Math.round(s.halfW * 0.14F);
                int tw = Math.round(s.halfW * 1.05F);
                drawCentered(g, clipText("概率 UP", tw), tx, -9,
                        SRETheme.withAlpha(hov > 0.3F ? SRETheme.GILT : SRETheme.IVORY, alpha));
                drawCentered(g, clipText(snapshot.rateUpLabel(), tw), tx, 4,
                        SRETheme.withAlpha(snapshot.hasRateUp() ? SRETheme.GILT : SRETheme.MUTED, 0.92F * alpha));
                return;
            }

            Art emblem = emblemFor(s.id);
            if (emblem != null) {
                float eSize = Math.min(s.halfW * 0.82F, s.halfH * 1.38F);
                float rot = "lottery".equals(s.id) ? wheelSpinDeg * (0.9F + hov * 4.2F) : 0.0F;
                SalonSculptAssets.drawRotated(g, emblem, -s.halfW * 0.42F, -1.0F, eSize, eSize, rot,
                        SRETheme.withAlpha(0xFFFFFFFF, (0.42F + hov * 0.48F) * alpha));
            }
            if ("role_cards".equals(s.id) && snapshot.activeRoleCardIndex() >= 0) {
                CinemaSculptAssets.draw(g, CinemaSculptAssets.Art.WAX_SEAL_GOLD,
                        Math.round(s.halfW * 0.38F), -Math.round(s.halfH * 0.72F), 13, 13, white);
            }

            int titleX = Math.round(s.halfW * 0.16F);
            int maxW = Math.round(s.halfW * 1.12F);
            drawCentered(g, clipText(shardTitle(s.id), maxW), titleX, -9,
                    SRETheme.withAlpha(hov > 0.3F ? 0xFFFFF6D6 : SRETheme.IVORY, alpha));
            drawCentered(g, clipText(shardSubtitle(s.id), maxW), titleX, 4,
                    SRETheme.withAlpha(accent, 0.88F * alpha));
            return;
        }

        // === 外环 13 块卫星碎镜 ===
        int maxW = Math.round(s.halfW * 1.56F);
        if ("mail".equals(s.id)) {
            SalonSculptAssets.draw(g, Art.SHARD_EMBLEM_MAIL, -Math.round(s.halfW * 0.62F), -10, 20, 20,
                    SRETheme.withAlpha(0xFFFFFFFF, 0.36F * alpha));
            int badge = snapshot.unreadMailCount() > 0 ? snapshot.unreadMailCount() : snapshot.claimableMailCount();
            if (badge > 0) {
                String cnt = badge > 99 ? "99+" : String.valueOf(badge);
                int bw = Math.max(13, font.width(cnt) + 6);
                int bx = Math.round(s.halfW * 0.32F);
                int by = -Math.round(s.halfH * 0.68F);
                UiSurface.roundRect(g, bx, by, bx + bw, by + 11, 5,
                        SRETheme.withAlpha(SRETheme.SIGNAL, (0.85F + 0.15F * Mth.sin(timeSec * 6.5F)) * alpha));
                drawText(g, cnt, bx + (bw - font.width(cnt)) / 2, by + 2, white);
            }
        } else if ("events".equals(s.id) && snapshot.activeEventCount() > 0) {
            String cnt = String.valueOf(snapshot.activeEventCount());
            int bw = Math.max(13, font.width(cnt) + 6);
            int bx = Math.round(s.halfW * 0.34F);
            int by = -Math.round(s.halfH * 0.66F);
            UiSurface.roundRect(g, bx, by, bx + bw, by + 11, 5, SRETheme.withAlpha(SRETheme.GOLD, 0.90F * alpha));
            drawText(g, cnt, bx + (bw - font.width(cnt)) / 2, by + 2, SRETheme.withAlpha(SRETheme.OBSIDIAN_DEEP, alpha));
        } else if ("resume".equals(s.id)) {
            SalonSculptAssets.draw(g, Art.SHARD_EMBLEM_DOOR, -Math.round(s.halfW * 0.66F), -10, 20, 20,
                    SRETheme.withAlpha(0xFFFFFFFF, (0.45F + hov * 0.45F) * alpha));
        } else if (locked) {
            SalonSculptAssets.draw(g, Art.SHARD_EMBLEM_LOCK, -Math.round(s.halfW * 0.64F), -8, 16, 16,
                    SRETheme.withAlpha(0xFFFFFFFF, 0.45F * alpha));
        } else if ("gameplay_tips".equals(s.id)) {
            int lx = -Math.round(s.halfW * 0.58F);
            int lampCol = snapshot.gameplayTipsEnabled() ? SRETheme.GREEN : SRETheme.BRONZE;
            UiSurface.roundRect(g, lx - 3, -3, lx + 3, 3, 3, SRETheme.withAlpha(lampCol, alpha));
        }

        int textCol = locked ? SRETheme.MUTED : (hov > 0.3F ? SRETheme.GILT : SRETheme.IVORY);
        drawCentered(g, clipText(shardTitle(s.id), maxW), 0, -4, SRETheme.withAlpha(textCol, alpha));
    }

    // ══════════════════════════════════════════════════════════════════
    // 4. 顶部无框全息候车播报（彻底告别顶栏方框！）
    // ══════════════════════════════════════════════════════════════════

    private void renderFloatingDepartureWhisper(GuiGraphics g, float alpha) {
        String ready = "候车 " + snapshot.readyCount() + "/" + snapshot.participatingCount();
        String state = snapshot.lobbyStatusSummary();
        String route = "路线: " + snapshot.showcaseMapName();
        String line = width >= 680
                ? (ready + "  |  " + state + "  |  " + route + "  |  " + snapshot.connectionText())
                : (ready + "  |  " + state + "  |  " + route);
        line = clipText(line, width - 36);
        int tw = font.width(line);
        int cx = width / 2;
        int y = 7;

        // 极细双翼渐隐黄铜丝线，无底板方框！
        BufferBuilder rails = CinemaUiBridge.beginQuads(g);
        Matrix4f m = g.pose().last().pose();
        int wing = Math.min(72, Math.max(14, (width - tw) / 2 - 20));
        int goldMid = SRETheme.withAlpha(SRETheme.GOLD, 0.62F * alpha);
        int goldZero = SRETheme.withAlpha(SRETheme.GOLD, 0.0F);
        CinemaUiBridge.putHGradient(rails, m, cx - tw * 0.5F - 10 - wing, y + 4, cx - tw * 0.5F - 10, y + 5, goldZero, goldMid);
        CinemaUiBridge.putHGradient(rails, m, cx + tw * 0.5F + 10, y + 4, cx + tw * 0.5F + 10 + wing, y + 5, goldMid, goldZero);
        CinemaUiBridge.finishBatch(rails, true);

        drawCentered(g, line, cx, y, SRETheme.withAlpha(SRETheme.GILT, 0.92F * alpha));
    }

    // ══════════════════════════════════════════════════════════════════
    // 5. 左下角浮空 6 发左轮弹巢 HUD + 重力开关 + 右下极简玩法提示
    // ══════════════════════════════════════════════════════════════════

    private void renderRevolverAndGravityHud(GuiGraphics g, float alpha) {
        float swingDx = engine.reloadSwingOut() * 14.0F;
        float swingDy = engine.reloadSwingOut() * 5.0F;
        float cx = cylCx + swingDx;
        float cy = cylCy + swingDy;
        float deg = engine.cylinderAngleDeg();

        // 弹巢微弱鎏金底晕
        if (hoveredCylinder || engine.isReloading()) {
            CinemaUiBridge.fillRadialGlow(g, cx, cy, cylSize * 0.85F, cylSize * 0.85F,
                    SRETheme.withAlpha(SRETheme.GILT, 0.30F * alpha), 0x00F3CF83, true);
        }

        // 6 发左轮弹巢主体 + 逐孔实弹黄铜底火
        SalonSculptAssets.drawRotated(g, Art.REVOLVER_CYLINDER, cx, cy, cylSize, cylSize, deg,
                SRETheme.withAlpha(0xFFFFFFFF, alpha));
        int loaded = engine.ammo();
        float chamberR = cylSize * (31.0F / 120.0F);
        float bulletSize = cylSize * (21.0F / 120.0F);
        for (int i = 0; i < loaded; i++) {
            float rad = (i * 60.0F - 90.0F + deg) * Mth.DEG_TO_RAD;
            float bx = cx + Mth.cos(rad) * chamberR;
            float by = cy + Mth.sin(rad) * chamberR;
            SalonSculptAssets.draw(g, Art.BRASS_CARTRIDGE_BASE,
                    Math.round(bx - bulletSize * 0.5F), Math.round(by - bulletSize * 0.5F),
                    Math.max(4, Math.round(bulletSize)), Math.max(4, Math.round(bulletSize)),
                    SRETheme.withAlpha(0xFFFFFFFF, alpha));
        }

        String ammoTxt = engine.isReloading() ? "换弹中" : (loaded + "/6 [R]");
        drawCentered(g, ammoTxt, Math.round(cylCx), Math.round(cylCy + cylSize * 0.54F),
                SRETheme.withAlpha(hoveredCylinder ? SRETheme.GILT : SRETheme.MUTED, 0.90F * alpha));

        // 极简悬浮重力场翻转徽标（无笨重按钮框）
        boolean gravOn = engine.isGravityMode();
        int gCol = gravOn ? SRETheme.EMBER : (hoveredGravityBtn ? SRETheme.GILT : SRETheme.BLUE);
        UiSurface.roundRect(g, gravBtnX, gravBtnY, gravBtnX + gravBtnW, gravBtnY + gravBtnH, 4,
                SRETheme.withAlpha(gravOn ? 0xCC2C1318 : 0xAA12101A, alpha));
        UiSurface.roundBorder(g, gravBtnX, gravBtnY, gravBtnX + gravBtnW, gravBtnY + gravBtnH, 4, 1,
                SRETheme.withAlpha(gCol, (hoveredGravityBtn || gravOn ? 0.95F : 0.65F) * alpha));
        String gLabel = gravOn ? "[G] 1G重力" : "[G] 失重";
        drawCentered(g, clipText(gLabel, gravBtnW - 6), gravBtnX + gravBtnW / 2, gravBtnY + 3,
                SRETheme.withAlpha(gCol, alpha));

        // 右下角一行极克制无框玩法引导
        String guide = width >= 720
                ? "左键直达/拖砸  ·  右键开枪/长按黑洞  ·  R换弹  ·  G重力"
                : "左拖砸 · 右射/长按黑洞 · R/G";
        int gw = font.width(guide);
        drawText(g, guide, width - gw - 10, height - 13, SRETheme.withAlpha(SRETheme.MUTED, 0.72F * alpha));
    }

    // ══════════════════════════════════════════════════════════════════
    // 6. 战斗弹道、物理抛飞弹壳、碎晶、冲击波、黑洞奇点与准星
    // ══════════════════════════════════════════════════════════════════

    private void renderCombatAndSingularityFx(GuiGraphics g, int mouseX, int mouseY, float alpha) {
        // 物理抛飞并落地弹跳的黄铜弹壳！
        for (int i = 0; i < MirrorShardEngine.MAX_SHELLS; i++) {
            float life = engine.shellLife[i];
            if (life <= 0.0F) continue;
            float t = Mth.clamp(engine.shellAge[i] / life, 0.0F, 1.0F);
            float a = (t > 0.72F ? (1.0F - (t - 0.72F) / 0.28F) : 1.0F) * alpha;
            SalonSculptAssets.drawRotated(g, Art.BRASS_SHELL_CASING,
                    engine.shellX[i], engine.shellY[i], 13.0F, 6.0F,
                    engine.shellAngle[i] * Mth.RAD_TO_DEG, SRETheme.withAlpha(0xFFFFFFFF, a));
        }

        // 枪口焰
        if (engine.muzzleFlash() > 0.02F) {
            float s = 26.0F + engine.muzzleFlash() * 34.0F;
            SalonSculptAssets.drawRotated(g, Art.MUZZLE_STAR, engine.muzzleX(), engine.muzzleY(), s, s,
                    timeSec * 240.0F, SRETheme.withAlpha(0xFFFFFFFF, engine.muzzleFlash() * alpha));
        }

        // 曳光弹道 + 冲击波 + 棱镜玻璃碎晶（单批次 OpenGL Additive）
        BufferBuilder fx = CinemaUiBridge.beginQuads(g);
        Matrix4f m = g.pose().last().pose();
        for (int i = 0; i < MirrorShardEngine.MAX_TRACES; i++) {
            float life = engine.traceLife[i];
            if (life <= 0.0F) continue;
            float t = Mth.clamp(engine.traceAge[i] / life, 0.0F, 1.0F);
            float a = (1.0F - t) * alpha;
            CinemaUiBridge.putStrokeSegment(fx, m,
                    engine.traceX0[i], engine.traceY0[i], engine.traceX1[i], engine.traceY1[i],
                    3.6F * (1.0F - t * 0.6F), SRETheme.withAlpha(SRETheme.GILT, a * 0.85F));
            CinemaUiBridge.putStrokeSegment(fx, m,
                    engine.traceX0[i], engine.traceY0[i], engine.traceX1[i], engine.traceY1[i],
                    1.3F, SRETheme.withAlpha(0xFFFFFFFF, a));
        }
        for (int i = 0; i < MirrorShardEngine.MAX_WAVES; i++) {
            float life = engine.waveLife[i];
            if (life <= 0.0F) continue;
            float t = Mth.clamp(engine.waveAge[i] / life, 0.0F, 1.0F);
            float r = Mth.lerp(SRETheme.easeOutCubic(t), 6.0F, engine.waveMaxR[i]);
            float a = (1.0F - t) * (1.0F - t) * 0.80F * alpha;
            CinemaUiBridge.putRing(fx, m, engine.waveX[i], engine.waveY[i],
                    Math.max(0.5F, r - 2.6F), r, SRETheme.withAlpha(engine.waveColor[i], a), 36);
        }
        for (int i = 0; i < MirrorShardEngine.MAX_SPLINTERS; i++) {
            float life = engine.spLife[i];
            if (life <= 0.0F) continue;
            float t = Mth.clamp(engine.spAge[i] / life, 0.0F, 1.0F);
            float a = (1.0F - t) * 0.92F * alpha;
            float r = engine.spSize[i] * (1.0F - t * 0.45F);
            CinemaUiBridge.putDiamond(fx, m, engine.spX[i], engine.spY[i], r,
                    SRETheme.withAlpha(engine.spColor[i], a));
        }
        CinemaUiBridge.finishBatch(fx, true);

        // 午夜引力黑洞奇点（右键长按召唤！）
        if (engine.blackHoleStrength() > 0.02F) {
            float st = engine.blackHoleStrength();
            float bx = engine.blackHoleX();
            float by = engine.blackHoleY();
            float bhSize = 48.0F + st * 58.0F;
            CinemaUiBridge.fillRadialGlow(g, bx, by, bhSize * 1.15F, bhSize * 1.15F,
                    SRETheme.withAlpha(0xFF9F7CE8, 0.36F * st * alpha), 0x009F7CE8, true);
            SalonSculptAssets.drawRotated(g, Art.BLACK_HOLE_RING, bx, by, bhSize, bhSize,
                    engine.blackHoleSpinDeg(), SRETheme.withAlpha(0xFFFFFFFF, st * alpha));
            drawCentered(g, "松开右键爆发!", Math.round(bx), Math.round(by + bhSize * 0.56F),
                    SRETheme.withAlpha(SRETheme.GILT, st * alpha));
        } else if (!engine.isClosing()) {
            // 午夜左轮黄铜准星跟随光标
            float retSize = (hoveredShard != null ? 22.0F : 26.0F) + crosshairKick * 12.0F;
            SalonSculptAssets.drawRotated(g, Art.CROSSHAIR_RETICLE, mouseX, mouseY, retSize, retSize,
                    wheelSpinDeg * 0.45F, SRETheme.withAlpha(hoveredShard != null ? SRETheme.GILT : SRETheme.GOLD, 0.72F * alpha));
        }
    }

    // ══════════════════════════════════════════════════════════════════
    // 鼠标 & 键盘交互路由（左键直达/拖砸，右键点射/长按黑洞，R 换弹，G 重力）
    // ══════════════════════════════════════════════════════════════════

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (engine.isClosing()) {
            return true;
        }
        if (button == 1) {
            engine.beginRightAction(mouseX, mouseY);
            return true;
        }
        if (button != 0) {
            return false;
        }
        // 左下角左轮弹巢：点击手动甩巢换弹！
        if (hoveredCylinder) {
            if (!engine.triggerManualReload(cylCx, cylCy, soundSink)) {
                playSound(TMMSounds.ITEM_REVOLVER_CLICK, 1.15F, 0.48F);
            }
            return true;
        }
        // 重力场翻转按钮
        if (hoveredGravityBtn) {
            boolean nowGrav = engine.toggleGravityMode();
            playSound(nowGrav ? SoundEvents.ANVIL_LAND : SoundEvents.BEACON_ACTIVATE,
                    nowGrav ? 1.35F : 1.18F, 0.35F);
            return true;
        }
        Shard hit = engine.pickShard(mouseX, mouseY);
        if (hit != null) {
            pressedShard = hit;
            pressDownX = mouseX;
            pressDownY = mouseY;
            draggingShardActive = false;
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (button == 0 && pressedShard != null) {
            if (!draggingShardActive) {
                double dist = Math.hypot(mouseX - pressDownX, mouseY - pressDownY);
                if (dist >= DRAG_START_PX && pressedShard.tier != Tier.CENTER_CORE) {
                    draggingShardActive = true;
                    engine.beginDrag(pressedShard, mouseX, mouseY);
                    playSound(SoundEvents.AMETHYST_BLOCK_STEP, 1.30F, 0.38F);
                }
            }
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 1) {
            RightReleaseOutcome out = engine.releaseRightAction(mouseX, mouseY, cylCx, cylCy, soundSink);
            switch (out) {
                case FIRED_SHOT -> {
                    crosshairKick = 1.0F;
                    playSound(TMMSounds.ITEM_REVOLVER_SHOOT, 0.96F + (engine.ammo() % 3) * 0.05F, 0.46F);
                    playSound(SoundEvents.GLASS_BREAK, 1.35F, 0.25F);
                }
                case FIRED_CENTER_RIFT -> {
                    crosshairKick = 1.0F;
                    playSound(TMMSounds.ITEM_REVOLVER_SHOOT, 1.08F, 0.46F);
                    activate("participation");
                }
                case DRY_CLICK_RELOADING -> playSound(TMMSounds.ITEM_REVOLVER_CLICK, 1.10F, 0.55F);
                case BLACK_HOLE_SUPERNOVA -> {
                    crosshairKick = 1.0F;
                    playSound(SoundEvents.GENERIC_EXPLODE.value(), 1.35F, 0.34F);
                    playSound(SoundEvents.AMETHYST_CLUSTER_BREAK, 0.85F, 0.55F);
                }
                case NONE -> {
                }
            }
            return true;
        }
        if (button == 0 && pressedShard != null) {
            Shard target = pressedShard;
            pressedShard = null;
            if (draggingShardActive) {
                draggingShardActive = false;
                if (engine.releaseDrag()) {
                    // 把头等护照碎镜扔进中心弹孔：原地切换参战状态！
                    activate("participation");
                }
            } else if (target.contains(mouseX, mouseY)) {
                activate(target.id);
            }
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (minecraft.options.keyInventory.matches(keyCode, scanCode)) {
            onClose();
            return true;
        }
        if (engine.isClosing()) {
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_R) {
            if (!engine.triggerManualReload(cylCx, cylCy, soundSink)) {
                playSound(TMMSounds.ITEM_REVOLVER_CLICK, 1.15F, 0.48F);
            }
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_G) {
            boolean nowGrav = engine.toggleGravityMode();
            playSound(nowGrav ? SoundEvents.ANVIL_LAND : SoundEvents.BEACON_ACTIVATE,
                    nowGrav ? 1.35F : 1.18F, 0.35F);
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
        if ((keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER || keyCode == GLFW.GLFW_KEY_SPACE)
                && focusedIndex >= 0 && focusedIndex < engine.shards().size()) {
            activate(engine.shards().get(focusedIndex).id);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void moveFocus(boolean backwards) {
        int n = engine.shards().size();
        if (n == 0) return;
        focusedIndex = (focusedIndex + (backwards ? -1 : 1) + n) % n;
        playSound(SoundEvents.UI_BUTTON_CLICK.value(), 1.38F, 0.16F);
    }

    @Override
    public void onClose() {
        if (engine.isClosing()) {
            minecraft.setScreen(null);
            return;
        }
        boolean motion = CinemaUiBridge.motionEnabled();
        engine.beginReverseClose(motion);
        if (motion) {
            playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.55F, 0.42F);
        } else {
            minecraft.setScreen(null);
        }
    }

    @Override
    public void removed() {
        pressedShard = null;
        draggingShardActive = false;
        engine.cancelPointers();
        super.removed();
    }

    // ══════════════════════════════════════════════════════════════════
    // 全部 20 项大厅功能直达调度
    // ══════════════════════════════════════════════════════════════════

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
                engine.pulseRiftShockwave(next ? SRETheme.GREEN : SRETheme.BLUE);
                playSound(SoundEvents.BEACON_ACTIVATE, next ? 1.25F : 0.85F, 0.42F);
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
                    engine.shockLockedShard(id);
                    playSound(TMMSounds.ITEM_REVOLVER_CLICK, 0.78F, 0.60F);
                    tellPermission();
                }
            }
            case "role_rotation" -> {
                if (snapshot.operator()) {
                    playClick();
                    minecraft.setScreen(new RoleRosterEditScreen());
                } else {
                    engine.shockLockedShard(id);
                    playSound(TMMSounds.ITEM_REVOLVER_CLICK, 0.78F, 0.60F);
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
    // 碎镜元数据与安全绘图工具
    // ══════════════════════════════════════════════════════════════════

    private boolean isLockedAdminShard(String id) {
        return ("game_management".equals(id) || "role_rotation".equals(id)) && !snapshot.operator();
    }

    private int shardAccent(String id) {
        return switch (id) {
            case "participation" -> effectiveParticipating() ? SRETheme.GREEN : SRETheme.BLUE;
            case "role_cards" -> snapshot.activeRoleCardIndex() >= 0 ? SRETheme.GREEN : SRETheme.GOLD;
            case "warehouse", "role_rate_up", "resume" -> SRETheme.GILT;
            case "shop", "events" -> SRETheme.AMBER;
            case "lottery", "disconnect" -> SRETheme.EMBER;
            case "accessories", "map_rotation", "player_stats" -> SRETheme.BLUE;
            case "mail" -> snapshot.unreadMailCount() > 0 ? SRETheme.SIGNAL : SRETheme.GOLD;
            case "gameplay_tips" -> snapshot.gameplayTipsEnabled() ? SRETheme.GREEN : SRETheme.MUTED;
            case "game_management", "role_rotation" -> snapshot.operator() ? SRETheme.EMBER : SRETheme.BRONZE;
            default -> SRETheme.GOLD;
        };
    }

    private String shardTitle(String id) {
        return switch (id) {
            case "role_cards" -> "职业卡";
            case "warehouse" -> "仓库";
            case "shop" -> "商城";
            case "lottery" -> "抽奖";
            case "accessories" -> "皮肤图鉴";
            case "role_rate_up" -> "概率 UP";
            case "role_introduce" -> "职业图鉴";
            case "resume" -> "返回游戏";
            case "disconnect" -> "离开大厅";
            case "map_rotation" -> "地图轮换";
            case "announcements" -> "公告";
            case "mail" -> "邮箱";
            case "events" -> "活动";
            case "yuren_tutorial" -> "鱼仁の教程";
            case "client_options" -> "客户端选项";
            case "gameplay_tips" -> snapshot.gameplayTipsEnabled() ? "提示: 开" : "提示: 关";
            case "game_management" -> "游戏管理";
            case "role_rotation" -> "职业轮换";
            default -> id;
        };
    }

    private String shardSubtitle(String id) {
        return switch (id) {
            case "role_cards" -> snapshot.activeRoleCardLabel();
            case "warehouse" -> "箱库收藏";
            case "shop" -> "头等商行";
            case "lottery" -> "命运轮盘";
            case "accessories" -> "外观画册";
            case "role_rate_up" -> snapshot.rateUpLabel();
            default -> "";
        };
    }

    @Nullable
    private static Art emblemFor(String id) {
        return switch (id) {
            case "role_cards" -> Art.SHARD_EMBLEM_CARDS;
            case "warehouse" -> Art.SHARD_EMBLEM_TRUNK;
            case "shop" -> Art.SHARD_EMBLEM_SHOP;
            case "lottery" -> Art.SHARD_EMBLEM_LOTTERY;
            case "accessories" -> Art.SHARD_EMBLEM_SKIN;
            default -> null;
        };
    }

    private void playClick() {
        playSound(SoundEvents.UI_BUTTON_CLICK.value(), 1.05F, 0.50F);
    }

    private void playSound(SoundEvent event, float pitch, float volume) {
        if (minecraft != null && event != null) {
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(event, pitch, volume));
        }
    }

    /** 防 Minecraft 1.21.1 Font 低透明度闪白（alpha < 4 时原版视为 255）。 */
    private void drawText(GuiGraphics g, String text, int x, int y, int argb) {
        if (text == null || text.isEmpty() || (argb >>> 24) < 6) {
            return;
        }
        g.drawString(font, text, x, y, argb, false);
    }

    private void drawCentered(GuiGraphics g, String text, int cx, int y, int argb) {
        if (text == null || text.isEmpty() || (argb >>> 24) < 6) {
            return;
        }
        g.drawString(font, text, cx - font.width(text) / 2, y, argb, false);
    }

    private String clipText(String text, int maxWidth) {
        if (text == null || text.isEmpty() || maxWidth <= 4) return "";
        if (font.width(text) <= maxWidth) return text;
        int dotsW = font.width("..");
        if (maxWidth <= dotsW + 4) return font.plainSubstrByWidth(text, maxWidth);
        return font.plainSubstrByWidth(text, maxWidth - dotsW) + "..";
    }

    private static float distSq(double x0, double y0, double x1, double y1) {
        float dx = (float) (x0 - x1);
        float dy = (float) (y0 - y1);
        return dx * dx + dy * dy;
    }
}
