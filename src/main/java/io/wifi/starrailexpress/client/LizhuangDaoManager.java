package io.wifi.starrailexpress.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.wifi.starrailexpress.client.XingguangPoseManager.Pose;
import io.wifi.starrailexpress.content.item.KnifeItem;
import io.wifi.starrailexpress.index.TMMSounds;
import io.wifi.starrailexpress.util.ItemSkinManager;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.ItemStack;

/**
 * 礼装·碧玺（knife_lizhuangdao，传承）第一人称动作状态机。
 *
 * 参考《无畏契约》超时空卫队「三棱军刺」的动作语言：
 *  - 反手握刀站姿；
 *  - H 检视：在手里转两圈看刀身，再向后转一圈收回；
 *  - 左键四段轻击：前戳 / 左下滑 / 前戳 / 上挑，每段配不同收刀；
 *  - 右键长按举刀，松开后命中则复用重击（前戳 → 剜转 → 拔出），
 *    没命中则用第二段轻击的收刀动作；
 *  - 重击命中后的「剜转 → 拔出」同时作为刀人后的收刀动作。
 *
 * 通道与星光/爪子一致：
 *  - applyCam  (renderArmWithItem HEAD)：手臂 + 刀整体走位；
 *  - applyItem (renderItem HEAD)：只转刀（含反手基础姿态）；
 *  - curl()/thumbSpread()：自定义手部开合。
 */
public final class LizhuangDaoManager {

    private LizhuangDaoManager() {
    }

    /** 与 SRESkinRegistry 注册的皮肤 ID 一致；编译期常量，服务端引用不会加载本客户端类。 */
    public static final String LIZHUANG_SKIN_ID = "knife_lizhuangdao";

    private static final float CAM_PIVOT_X = 0.32F;
    private static final float CAM_PIVOT_Y = -0.25F;

    // ===== 基础反手握刀 =====
    // 手持模型本身用 _in_hand.json 的 [0,0,180] 完成“刀尖朝下”的反手翻转；
    // 这里负责把手臂/刀带到镜头右下方并留出展示角度（参考第一人称刀皮的下右持位）。
    // 若进游戏后刀太靠中/太横，优先微调 BASE_CAM 的 tx/ty/rz。
    // 沿用星光已验证的横持手臂位与手部锚点，物品层再绕握把转 -90°：
    // 手臂/手保持可见，刀尖朝下，形成三棱军刺的反手握。
    // tz=-0.15：把整条手臂往屏幕里推远一点，避免手/刀贴脸。
    private static final Pose BASE_CAM = new Pose(0f, 0f, -90f, 0.40f, 0.15f, -0.15f);
    // rz=-110：刀身平面朝向镜头，同时把竖直的刀往左偏 20°（绕握把在屏幕平面内转）。
    private static final Pose BASE_ITEM = new Pose(0f, 0f, -110f, 0f, 0f, 0f);

    // 旧版动画关键帧是按旧 BASE 写的；Track 构造时自动把相机/物品关键帧重基到新 BASE。
    private static final Pose OLD_BASE_CAM = new Pose(0f, 0f, -4f, 0.0f, -0.04f, 0.0f);
    private static final Pose OLD_BASE_ITEM = new Pose(0f, 0f, 180f, 0f, 0f, 0f);

    // ===== 举刀（右键长按）=====
    private static final Pose CHARGE_CAM = new Pose(0f, 0f, -75f, 0.38f, 0.30f, -0.13f);
    private static final Pose CHARGE_ITEM = new Pose(-20f, 0f, -110f, 0f, 0.05f, 0.02f);

    private static final float BASE_CURL = 0.80f;
    private static final float CHARGE_CURL = 0.92f;

    private static final float CHARGE_HALF_LIFE = 0.055f;

    // ===== 时间轴 =====
    private enum Kind {
        NONE, DRAW, INSPECT, ATTACK, HEAVY_HIT, HEAVY_MISS
    }

    private static final class Track {
        final long[] times;
        final Pose[] cam;
        final Pose[] item;
        final float[] curl;
        final float[] thumb;
        final float[][] camY;
        final float[][] camD;
        final float[][] itemY;
        final float[][] itemD;
        final float[] curlD;
        final float[] thumbD;

        Track(long[] times, Pose[] cam, Pose[] item, float[] curl, float[] thumb, boolean rebase) {
            if (times.length != cam.length || times.length != item.length
                    || times.length != curl.length || times.length != thumb.length) {
                throw new IllegalArgumentException("keyframe length mismatch");
            }
            this.times = times;
            this.cam = rebase ? rebasePoses(cam, OLD_BASE_CAM, BASE_CAM) : cam;
            this.item = rebase ? rebasePoses(item, OLD_BASE_ITEM, BASE_ITEM) : item;
            this.curl = curl;
            this.thumb = thumb;
            this.camY = compsOf(this.cam);
            this.camD = tangentsOf(camY, times);
            this.itemY = compsOf(this.item);
            this.itemD = tangentsOf(itemY, times);
            this.curlD = tangents(curl, times);
            this.thumbD = tangents(thumb, times);
        }

        long end() {
            return times[times.length - 1];
        }
    }

    private static long ms(double millis) {
        return (long) (millis * 1_000_000.0);
    }

    private static Pose p(float rx, float ry, float rz, float tx, float ty, float tz) {
        return new Pose(rx, ry, rz, tx, ty, tz);
    }

    private static Pose[] rebasePoses(Pose[] src, Pose from, Pose to) {
        Pose[] out = new Pose[src.length];
        for (int i = 0; i < src.length; i++) {
            Pose s = src[i];
            out[i] = p(s.rx - from.rx + to.rx,
                    s.ry - from.ry + to.ry,
                    s.rz - from.rz + to.rz,
                    s.tx - from.tx + to.tx,
                    s.ty - from.ty + to.ty,
                    s.tz - from.tz + to.tz);
        }
        return out;
    }

    // ===== 检视：转两圈 → 展示刀身 → 向后转一圈收回 =====
    private static final Track INSPECT = new Track(
            new long[] { 0L, ms(400), ms(900), ms(1400), ms(2000), ms(2600), ms(3200), ms(3800), ms(4200) },
            new Pose[] {
                    BASE_CAM,
                    p(0f, 0f, -6f, -0.02f, -0.02f, 0.02f),
                    p(0f, 0f, -8f, -0.03f, 0.00f, 0.02f),
                    p(0f, 0f, -8f, -0.03f, 0.00f, 0.02f),
                    p(-2f, 0f, -6f, -0.04f, 0.03f, 0.04f),
                    p(-2f, 0f, -6f, -0.04f, 0.03f, 0.04f),
                    p(0f, 0f, -4f, -0.02f, -0.01f, 0.01f),
                    BASE_CAM,
                    BASE_CAM
            },
            new Pose[] {
                    BASE_ITEM,
                    p(0f, 0f, 540f, 0f, 0f, 0f),
                    p(0f, 0f, 900f, 0f, 0f, 0f),
                    p(0f, 0f, 900f, 0f, 0f, 0f),
                    p(25f, 0f, 900f, 0f, 0f, 0f),
                    p(25f, 20f, 900f, 0f, 0f, 0f),
                    p(0f, 0f, 540f, 0f, 0f, 0f),
                    p(0f, 0f, 540f, 0f, 0f, 0f),
                    p(0f, 0f, 540f, 0f, 0f, 0f)
            },
            new float[] { BASE_CURL, 0.50f, 0.35f, 0.35f, 0.55f, 0.40f, 0.60f, BASE_CURL, BASE_CURL },
            new float[] { 0f, 0.80f, 1.00f, 1.00f, 0.70f, 0.90f, 0.50f, 0f, 0f },
            true);

    // ===== 四段轻击（每段自带收刀） =====
    // 1：前戳，收刀掂两下刀柄
    private static final Track LIGHT_1 = new Track(
            new long[] { 0L, ms(90), ms(170), ms(300), ms(430), ms(550) },
            new Pose[] {
                    BASE_CAM,
                    p(0f, 0f, -8f, 0f, -0.02f, 0.08f),
                    p(0f, 0f, 4f, 0f, -0.04f, -0.22f),
                    p(0f, 0f, 6f, 0f, -0.05f, -0.18f),
                    p(0f, 0f, -2f, 0f, -0.03f, -0.05f),
                    BASE_CAM
            },
            new Pose[] {
                    BASE_ITEM,
                    p(18f, 0f, 180f, 0f, 0f, 0.04f),
                    p(-18f, 0f, 180f, 0f, 0f, -0.12f),
                    p(-8f, 0f, 180f, 0f, 0f, -0.08f),
                    p(-2f, 0f, 180f, 0f, 0.03f, 0f),
                    BASE_ITEM
            },
            new float[] { BASE_CURL, 0.90f, 1.00f, 0.95f, 0.85f, BASE_CURL },
            new float[] { 0f, 0.10f, 0.20f, 0.20f, 0.10f, 0f },
            true);

    // 2：左下滑，收刀在手下快速转一圈
    private static final Track LIGHT_2 = new Track(
            new long[] { 0L, ms(90), ms(180), ms(300), ms(430), ms(550) },
            new Pose[] {
                    BASE_CAM,
                    p(0f, 0f, 8f, -0.08f, 0f, 0.04f),
                    p(0f, 0f, -18f, 0.10f, -0.03f, -0.10f),
                    p(0f, 0f, -10f, 0.06f, -0.02f, -0.05f),
                    p(0f, 0f, 4f, -0.02f, 0f, 0f),
                    BASE_CAM
            },
            new Pose[] {
                    BASE_ITEM,
                    p(0f, -35f, 160f, 0f, 0f, 0.03f),
                    p(0f, 35f, 220f, 0f, 0f, -0.10f),
                    p(0f, 0f, 540f, 0f, 0f, 0f),
                    p(0f, 0f, 540f, 0f, 0f, 0f),
                    p(0f, 0f, 540f, 0f, 0f, 0f)
            },
            new float[] { BASE_CURL, 0.90f, 1.00f, 0.70f, 0.80f, BASE_CURL },
            new float[] { 0f, 0.10f, 0.20f, 0.50f, 0.10f, 0f },
            true);

    // 3：前戳，收刀由上往下翻半圈（连续两个半圈回到基准）
    private static final Track LIGHT_3 = new Track(
            new long[] { 0L, ms(90), ms(180), ms(300), ms(430), ms(550) },
            new Pose[] {
                    BASE_CAM,
                    p(0f, 0f, -6f, 0f, 0f, 0.06f),
                    p(0f, 0f, 2f, 0f, -0.02f, -0.20f),
                    p(0f, 0f, 4f, 0f, -0.03f, -0.16f),
                    p(0f, 0f, -2f, 0f, 0f, -0.04f),
                    BASE_CAM
            },
            new Pose[] {
                    BASE_ITEM,
                    p(20f, 0f, 180f, 0f, 0f, 0.03f),
                    p(-20f, 0f, 180f, 0f, 0f, -0.12f),
                    p(160f, 0f, 180f, 0f, 0f, -0.06f),
                    p(360f, 0f, 180f, 0f, 0f, 0f),
                    p(360f, 0f, 180f, 0f, 0f, 0f)
            },
            new float[] { BASE_CURL, 0.90f, 1.00f, 0.80f, 0.85f, BASE_CURL },
            new float[] { 0f, 0.10f, 0.20f, 0.40f, 0.10f, 0f },
            true);

    // 4：上挑，收刀由下往上转一圈
    private static final Track LIGHT_4 = new Track(
            new long[] { 0L, ms(90), ms(180), ms(300), ms(430), ms(550) },
            new Pose[] {
                    BASE_CAM,
                    p(0f, 0f, 6f, 0f, -0.03f, 0.04f),
                    p(0f, 0f, -6f, 0f, 0.04f, -0.16f),
                    p(0f, 0f, -4f, 0f, 0.02f, -0.10f),
                    p(0f, 0f, 2f, 0f, 0f, -0.02f),
                    BASE_CAM
            },
            new Pose[] {
                    BASE_ITEM,
                    p(-30f, 0f, 180f, 0f, 0f, 0.03f),
                    p(-70f, 0f, 180f, 0f, 0.05f, -0.08f),
                    p(-20f, 0f, 540f, 0f, 0.02f, 0f),
                    p(0f, 0f, 540f, 0f, 0f, 0f),
                    p(0f, 0f, 540f, 0f, 0f, 0f)
            },
            new float[] { BASE_CURL, 0.90f, 1.00f, 0.75f, 0.85f, BASE_CURL },
            new float[] { 0f, 0.10f, 0.20f, 0.50f, 0.10f, 0f },
            true);

    private static final Track[] LIGHTS = { LIGHT_1, LIGHT_2, LIGHT_3, LIGHT_4 };

    // ===== 重击命中：前戳 → 剜转 → 拔出 =====
    private static final Track HEAVY_HIT = new Track(
            new long[] { 0L, ms(120), ms(260), ms(450), ms(650), ms(850) },
            new Pose[] {
                    CHARGE_CAM,
                    p(0f, 0f, -82f, 0.38f, 0.28f, -0.25f),
                    p(0f, 0f, -78f, 0.38f, 0.26f, -0.37f),
                    p(0f, 0f, -76f, 0.38f, 0.27f, -0.33f),
                    p(0f, 0f, -80f, 0.39f, 0.25f, -0.20f),
                    BASE_CAM
            },
            new Pose[] {
                    CHARGE_ITEM,
                    p(-30f, 0f, -110f, 0f, 0.02f, -0.15f),
                    p(-10f, 0f, 10f, 0f, 0.04f, -0.20f),
                    p(-6f, 0f, 10f, 0f, 0.02f, -0.18f),
                    p(20f, 0f, 10f, 0f, 0f, -0.02f),
                    BASE_ITEM
            },
            new float[] { CHARGE_CURL, 1.00f, 1.00f, 1.00f, 0.90f, BASE_CURL },
            new float[] { 0f, 0.10f, 0.20f, 0.20f, 0.10f, 0f },
            false);

    // ===== 重击未命中：前戳 → 第二段轻击的收刀（手下转一圈）→ 回位 =====
    private static final Track HEAVY_MISS = new Track(
            new long[] { 0L, ms(120), ms(250), ms(400), ms(550), ms(700) },
            new Pose[] {
                    CHARGE_CAM,
                    p(0f, 0f, -82f, 0.38f, 0.28f, -0.25f),
                    p(0f, 0f, -88f, 0.40f, 0.20f, -0.17f),
                    p(0f, 0f, -92f, 0.40f, 0.15f, -0.15f),
                    BASE_CAM,
                    BASE_CAM
            },
            new Pose[] {
                    CHARGE_ITEM,
                    p(-30f, 0f, -110f, 0f, 0.02f, -0.15f),
                    p(0f, 0f, -110f, 0f, 0f, 0f),
                    p(0f, 0f, 250f, 0f, 0f, 0f),
                    p(0f, 0f, 250f, 0f, 0f, 0f),
                    p(0f, 0f, 250f, 0f, 0f, 0f)
            },
            new float[] { CHARGE_CURL, 1.00f, 0.80f, 0.70f, 0.80f, BASE_CURL },
            new float[] { 0f, 0.10f, 0.20f, 0.50f, 0.10f, 0f },
            false);

    // ===== 切刀：正手握刀 → 上划 → 下划 → 刀滑下来 → 反手握刀 =====
    private static final Track DRAW = new Track(
            new long[] { 0L, ms(120), ms(240), ms(400), ms(550), ms(650) },
            new Pose[] {
                    BASE_CAM,
                    p(0f, 0f, -80f, 0.40f, 0.30f, -0.10f),
                    p(0f, 0f, -100f, 0.40f, 0.05f, -0.18f),
                    p(0f, 0f, -95f, 0.40f, 0.12f, -0.15f),
                    p(0f, 0f, -90f, 0.40f, 0.15f, -0.15f),
                    BASE_CAM
            },
            new Pose[] {
                    p(0f, 0f, 70f, 0f, 0f, 0f),      // 正手握刀：刀尖朝上
                    p(0f, 0f, 100f, 0f, 0f, 0.02f),   // 上划
                    p(0f, 0f, 40f, 0f, -0.02f, -0.02f), // 下划
                    p(0f, 0f, -40f, 0f, -0.08f, -0.04f), // 刀往下滑
                    p(0f, 0f, -110f, 0f, -0.02f, 0f),  // 反手握刀
                    BASE_ITEM
            },
            new float[] { 0.90f, 0.95f, 1.00f, 0.95f, 0.90f, BASE_CURL },
            new float[] { 0.10f, 0.20f, 0.20f, 0.30f, 0.10f, 0f },
            false);

    // ===== 运行状态 =====
    private static Kind activeKind = Kind.NONE;
    private static Track activeTrack = null;
    private static long activeStartNanos = 0L;

    private static boolean charging = false;
    private static float chargeBlend = 0f;

    private static int attackIndex = 0;
    private static boolean queuedAttack = false;

    private static boolean inspectRunning = false;

    private static boolean gougeSoundPlayed = false;
    private static boolean pullSoundPlayed = false;

    private static long lastNanos = 0L;
    private static int missTicks = 0;

    private static final Pose scratchCam = new Pose(0, 0, 0, 0, 0, 0);
    private static final Pose scratchItem = new Pose(0, 0, 0, 0, 0, 0);

    // ===== 皮肤判定 =====
    public static boolean isLizhuangDao(ItemStack stack) {
        return isLizhuangDao(Minecraft.getInstance().player, stack);
    }

    /** 第三人称等场景要按“该玩家自己的 stack”判定，不能用本地玩家。 */
    public static boolean isLizhuangDao(net.minecraft.world.entity.player.Player player, ItemStack stack) {
        if (player == null || !(stack.getItem() instanceof KnifeItem)) {
            return false;
        }
        return LIZHUANG_SKIN_ID.equals(ItemSkinManager.getEquippedSkin(player, stack));
    }

    // ===== 外部事件 =====
    /** 刚切到该皮肤：正手 → 上划 → 下划 → 刀滑落 → 反手握刀。 */
    public static void onEquip() {
        cancelAnimation();
        charging = false;
        chargeBlend = 0f;
        activeKind = Kind.DRAW;
        activeTrack = DRAW;
        activeStartNanos = System.nanoTime();
        playSound(TMMSounds.ITEM_KNIFE_PREPARE, 0.8f, 1.05f);
    }

    /** H 键检视：再按一次退出。 */
    public static void notifyInspectStarted() {
        if (charging) {
            return;
        }
        cancelAnimation();
        activeKind = Kind.INSPECT;
        activeTrack = INSPECT;
        activeStartNanos = System.nanoTime();
        inspectRunning = true;
        playSound(TMMSounds.ITEM_KNIFE_XINGGUANG_RAISE, 0.65f, 1.20f);
    }

    public static void notifyInspectEnded() {
        if (activeKind == Kind.INSPECT) {
            cancelAnimation();
        }
        inspectRunning = false;
    }

    public static boolean isInspecting() {
        return activeKind == Kind.INSPECT;
    }

    /** 右键按住：举刀。优先级最高，打断检视/轻击。 */
    public static void notifyChargeStarted() {
        charging = true;
        cancelAnimation();
        playSound(TMMSounds.ITEM_KNIFE_XINGGUANG_RAISE, 0.9f, 1.0f);
    }

    /** 右键松开的 tick 边沿（releaseUsing 已处理过时不会重复起动作）。 */
    public static void notifyChargeEnded() {
        charging = false;
        // 若没有 notifyChargeReleased 接管，让 chargeBlend 自然回落到基础姿态。
        if (activeKind == Kind.NONE) {
            chargeBlend = 0f;
        }
    }

    /**
     * 右键释放（由 KnifeItem.releaseUsing 客户端调用）：
     * hit=true  → 重击：前戳 → 剜转 → 拔出；
     * hit=false → 前戳 → 第二段轻击的收刀 → 回位。
     */
    public static void notifyChargeReleased(boolean hit) {
        if (!charging) {
            return;
        }
        // 快速点右键（没真正举起来）不播重击，避免误触；够蓄力时 hit=false 才走"未命中收刀"。
        if (!hit && chargeBlend < 0.15f) {
            charging = false;
            chargeBlend = 0f;
            cancelAnimation();
            return;
        }
        charging = false;
        chargeBlend = 0f;
        cancelAnimation();
        activeKind = hit ? Kind.HEAVY_HIT : Kind.HEAVY_MISS;
        activeTrack = hit ? HEAVY_HIT : HEAVY_MISS;
        activeStartNanos = System.nanoTime();
        gougeSoundPlayed = false;
        pullSoundPlayed = false;
        playSound(TMMSounds.ITEM_KNIFE_STAB, hit ? 1.0f : 0.75f, hit ? 0.78f : 0.95f);
    }

    /** 左键轻击：按 1→2→3→4→1 循环，连点会排队衔接下一段。 */
    public static void tryStartSwing() {
        if (charging) {
            return;
        }
        if (activeKind == Kind.ATTACK) {
            queuedAttack = true;
            return;
        }
        if (activeKind == Kind.INSPECT || activeKind == Kind.HEAVY_HIT || activeKind == Kind.HEAVY_MISS) {
            cancelAnimation();
        }
        startAttack(attackIndex);
    }

    private static void startAttack(int index) {
        activeKind = Kind.ATTACK;
        activeTrack = LIGHTS[index & 3];
        activeStartNanos = System.nanoTime();
        queuedAttack = false;
        inspectRunning = false;
        float pitch = switch (index & 3) {
            case 0 -> 1.12f;
            case 1 -> 0.94f;
            case 2 -> 1.20f;
            default -> 0.86f;
        };
        playSound(TMMSounds.ITEM_KNIFE_PREPARE, 0.72f, pitch);
        attackIndex = (index + 1) & 3;
    }

    private static void cancelAnimation() {
        activeKind = Kind.NONE;
        activeTrack = null;
        queuedAttack = false;
        gougeSoundPlayed = false;
        pullSoundPlayed = false;
    }

    /** 每 tick 由 XingguangClientEffects 调用：推进状态/分阶段播放声音。 */
    public static void tick() {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null) {
            reset();
            return;
        }
        long now = System.nanoTime();
        if (activeKind != Kind.NONE && activeTrack != null) {
            long e = now - activeStartNanos;
            if (e >= activeTrack.end()) {
                boolean chain = activeKind == Kind.ATTACK && queuedAttack;
                int next = attackIndex;
                cancelAnimation();
                if (chain) {
                    startAttack(next);
                }
            } else if (activeKind == Kind.HEAVY_HIT) {
                if (!gougeSoundPlayed && e >= ms(240)) {
                    gougeSoundPlayed = true;
                    playSound(TMMSounds.ITEM_KNIFE_STAB, 0.72f, 1.28f);
                }
                if (!pullSoundPlayed && e >= ms(600)) {
                    pullSoundPlayed = true;
                    playSound(TMMSounds.ITEM_KNIFE_PREPARE, 0.82f, 0.82f);
                }
            }
        } else {
            inspectRunning = false;
        }
    }

    /** 切槽/离开第一人称/主手不是该皮肤时清理状态。 */
    public static void validateAgainstHand() {
        Minecraft client = Minecraft.getInstance();
        boolean ok = client.player != null && client.options != null
                && client.options.getCameraType().isFirstPerson()
                && isLizhuangDao(client.player.getMainHandItem());
        if (ok) {
            missTicks = 0;
            return;
        }
        if (++missTicks < 4) {
            return;
        }
        reset();
    }

    private static void reset() {
        charging = false;
        chargeBlend = 0f;
        inspectRunning = false;
        missTicks = 0;
        attackIndex = 0;
        cancelAnimation();
    }

    // ===== 渲染入口 =====
    /** renderArmWithItem HEAD：手臂 + 刀整体走位（基础反手 + 当前动画）。 */
    public static void applyCam(PoseStack g) {
        update(0f);
        Pose pose = currentCam();
        g.translate(pose.tx, pose.ty, pose.tz);
        g.translate(CAM_PIVOT_X, CAM_PIVOT_Y, 0f);
        g.mulPose(Axis.XP.rotationDegrees(pose.rx));
        g.mulPose(Axis.YP.rotationDegrees(pose.ry));
        g.mulPose(Axis.ZP.rotationDegrees(pose.rz));
        g.translate(-CAM_PIVOT_X, -CAM_PIVOT_Y, 0f);
    }

    /** renderItem HEAD：只转刀（含反手基础姿态）。 */
    public static void applyItem(PoseStack g) {
        update(0f);
        Pose pose = currentItem();
        g.translate(pose.tx, pose.ty, pose.tz);
        g.mulPose(Axis.XP.rotationDegrees(pose.rx));
        g.mulPose(Axis.YP.rotationDegrees(pose.ry));
        g.mulPose(Axis.ZP.rotationDegrees(pose.rz));
    }

    /** 手指弯曲度 0~1。 */
    public static float curl() {
        update(0f);
        if (activeTrack != null && activeKind != Kind.NONE) {
            long e = System.nanoTime() - activeStartNanos;
            return evalAt(activeTrack.curl, activeTrack.curlD, e, activeTrack.times);
        }
        return charging ? lerp(BASE_CURL, CHARGE_CURL, chargeBlend) : BASE_CURL;
    }

    public static float thumbSpread() {
        update(0f);
        if (activeTrack != null && activeKind != Kind.NONE) {
            long e = System.nanoTime() - activeStartNanos;
            return evalAt(activeTrack.thumb, activeTrack.thumbD, e, activeTrack.times);
        }
        return 0f;
    }

    // ===== 姿态采样 =====
    private static Pose currentCam() {
        if (activeTrack != null && activeKind != Kind.NONE) {
            long e = System.nanoTime() - activeStartNanos;
            return evalPose(activeTrack.camY, activeTrack.camD, e, activeTrack.times, scratchCam);
        }
        if (chargeBlend > 0.0001f) {
            scratchCam.rx = lerp(BASE_CAM.rx, CHARGE_CAM.rx, chargeBlend);
            scratchCam.ry = lerp(BASE_CAM.ry, CHARGE_CAM.ry, chargeBlend);
            scratchCam.rz = lerp(BASE_CAM.rz, CHARGE_CAM.rz, chargeBlend);
            scratchCam.tx = lerp(BASE_CAM.tx, CHARGE_CAM.tx, chargeBlend);
            scratchCam.ty = lerp(BASE_CAM.ty, CHARGE_CAM.ty, chargeBlend);
            scratchCam.tz = lerp(BASE_CAM.tz, CHARGE_CAM.tz, chargeBlend);
            return scratchCam;
        }
        return BASE_CAM;
    }

    private static Pose currentItem() {
        if (activeTrack != null && activeKind != Kind.NONE) {
            long e = System.nanoTime() - activeStartNanos;
            return evalPose(activeTrack.itemY, activeTrack.itemD, e, activeTrack.times, scratchItem);
        }
        if (chargeBlend > 0.0001f) {
            scratchItem.rx = lerp(BASE_ITEM.rx, CHARGE_ITEM.rx, chargeBlend);
            scratchItem.ry = lerp(BASE_ITEM.ry, CHARGE_ITEM.ry, chargeBlend);
            scratchItem.rz = lerp(BASE_ITEM.rz, CHARGE_ITEM.rz, chargeBlend);
            scratchItem.tx = lerp(BASE_ITEM.tx, CHARGE_ITEM.tx, chargeBlend);
            scratchItem.ty = lerp(BASE_ITEM.ty, CHARGE_ITEM.ty, chargeBlend);
            scratchItem.tz = lerp(BASE_ITEM.tz, CHARGE_ITEM.tz, chargeBlend);
            return scratchItem;
        }
        return BASE_ITEM;
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    /** 帧率无关的 chargeBlend 收敛；applyCam/applyItem 每帧都会调用。 */
    private static void update(float dtUnused) {
        long now = System.nanoTime();
        if (lastNanos == 0L) {
            lastNanos = now;
            return;
        }
        float dt = (now - lastNanos) * 1.0E-9f;
        lastNanos = now;
        if (dt <= 0f) {
            return;
        }
        if (dt > 0.1f) {
            dt = 0.1f;
        }
        float target = charging ? 1f : 0f;
        float f = 1f - (float) Math.pow(0.5, dt / CHARGE_HALF_LIFE);
        chargeBlend += (target - chargeBlend) * f;
        if (Math.abs(target - chargeBlend) < 0.002f) {
            chargeBlend = target;
        }
    }

    private static void playSound(SoundEvent event, float volume, float pitch) {
        Minecraft client = Minecraft.getInstance();
        if (client.player != null) {
            client.player.playSound(event, volume, pitch);
        }
    }

    // ===== 关键帧插值（与 ClawFlipManager 同款 Fritsch-Carlson 单调三次） =====
    private static float[][] compsOf(Pose[] kfs) {
        int n = kfs.length;
        float[][] y = new float[6][n];
        for (int i = 0; i < n; i++) {
            Pose p = kfs[i];
            y[0][i] = p.rx;
            y[1][i] = p.ry;
            y[2][i] = p.rz;
            y[3][i] = p.tx;
            y[4][i] = p.ty;
            y[5][i] = p.tz;
        }
        return y;
    }

    private static float[][] tangentsOf(float[][] comps, long[] ts) {
        float[][] d = new float[comps.length][];
        for (int c = 0; c < comps.length; c++) {
            d[c] = tangents(comps[c], ts);
        }
        return d;
    }

    private static float[] tangents(float[] ys, long[] ts) {
        int n = ys.length;
        float[] m = new float[n - 1];
        for (int i = 0; i < n - 1; i++) {
            m[i] = (ys[i + 1] - ys[i]) / (float) (ts[i + 1] - ts[i]);
        }
        float[] d = new float[n];
        d[0] = m[0];
        d[n - 1] = 0f;
        for (int i = 1; i < n - 1; i++) {
            if (m[i - 1] * m[i] <= 0f) {
                d[i] = 0f;
            } else {
                float avg = 0.5f * (m[i - 1] + m[i]);
                float lim = 3f * Math.min(Math.abs(m[i - 1]), Math.abs(m[i]));
                d[i] = Math.copySign(Math.min(Math.abs(avg), lim), avg);
            }
        }
        return d;
    }

    private static float evalAt(float[] ys, float[] ds, long e, long[] ts) {
        int n = ys.length;
        int i = 0;
        while (i < n - 1 && e >= ts[i + 1]) {
            i++;
        }
        if (i >= n - 1) {
            return ys[n - 1];
        }
        float span = (float) (ts[i + 1] - ts[i]);
        float u = span > 0f ? (float) (e - ts[i]) / span : 1f;
        float u2 = u * u;
        float u3 = u2 * u;
        return (2f * u3 - 3f * u2 + 1f) * ys[i]
                + (u3 - 2f * u2 + u) * span * ds[i]
                + (-2f * u3 + 3f * u2) * ys[i + 1]
                + (u3 - u2) * span * ds[i + 1];
    }

    private static Pose evalPose(float[][] ys, float[][] ds, long e, long[] ts, Pose out) {
        out.rx = evalAt(ys[0], ds[0], e, ts);
        out.ry = evalAt(ys[1], ds[1], e, ts);
        out.rz = evalAt(ys[2], ds[2], e, ts);
        out.tx = evalAt(ys[3], ds[3], e, ts);
        out.ty = evalAt(ys[4], ds[4], e, ts);
        out.tz = evalAt(ys[5], ds[5], e, ts);
        return out;
    }
}
