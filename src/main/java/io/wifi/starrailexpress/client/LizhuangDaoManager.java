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
 * 礼装·碧玺（knife_lizhuangdao，传承）第一人称动作状态机（v2，按逐帧报告定稿）。
 *
 * 参考《无畏契约》超时空卫队「三棱军刺」（Phaseguard Splitter）实测逐帧时间轴：
 *  - 持刀：反手握刀、刀尖朝下（BASE_ITEM.rz=-110 ↔ 屏幕 θ≈195°），附待机呼吸浮动；
 *  - 切刀（0.7s）：抽刀露柄 → 右上顶点 θ45 → 逆时针甩 265°（逐拍减速）→ 过冲 62.5° 顿 0.2s → 0.1s 脆回弹；
 *  - H 检视：转笔式正转两圈端详刀身，再向后旋一圈收回（末帧与基础姿态 mod-360 等价，零跳变）；
 *  - 左键四段轻击（各 550ms，摆幅 135/150/180/200° 逐段递增）：
 *      1 前戳（扎）＋收刀掂两下刀柄（±10°，不整圈）；
 *      2 左下滑＋收刀在手下快转一圈（360°/0.25s）；
 *      3 前戳＋收刀由上往下翻半圈（刀面绕长轴 rx 翻转 180°）；
 *      4 上挑＋收刀由下往上旋一圈（360°/0.2s，大圆环）；
 *  - 举刀（右键长按）：刀转到近水平 θ300、手贴右缘（像端矛后拉，不是举高）；
 *  - 重击命中（0.9s）：前刺（θ300→270）→ 命中顿 2 tick → 扭腕剜转（+50°）→ 旋转拔出（+75°，手后撤下沉）→ 收手；
 *  - 重击未命中（0.6s）：前刺 → 立起 θ345 → 收右下 → 回位。
 *
 * 角度换算（来自逐帧报告）：rz = 85 − θ（连续值）；θ 增大＝屏幕顺时针。
 * 轨道末帧允许与基础姿态 mod-360 等价（视觉一致，插值不会多转一圈）。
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
    private static final Pose BASE_CAM = new Pose(0f, 0f, -90f, 0.40f, 0.15f, -0.15f);
    // rz=-110：刀尖朝下（屏幕 θ≈195°），与逐帧报告实测待机角 192–202.5° 相符。
    private static final Pose BASE_ITEM = new Pose(0f, 0f, -110f, 0f, 0f, 0f);

    // ===== 举刀（右键长按）=====
    // 参考蓄力：手贴右缘 (0.93,0.42)、横持后拉（像端矛）。按 1:1 屏幕映射换算：
    // tx = 0.40 + (0.93-0.72) = 0.61，ty = 0.15 + (0.72-0.42) = 0.45 —— 手臂大幅抬到屏幕右侧中部。
    private static final Pose CHARGE_CAM = new Pose(0f, 0f, -78f, 0.61f, 0.45f, -0.18f);
    // rz=-215 ↔ θ300：刀尖朝左上 30°，刀身近水平；rx=-15 让刀面略侧向镜头。
    private static final Pose CHARGE_ITEM = new Pose(-15f, 0f, -215f, 0f, 0.05f, 0.02f);

    private static final float BASE_CURL = 0.80f;
    private static final float CHARGE_CURL = 0.92f;

    private static final float CHARGE_HALF_LIFE = 0.055f;

    // ===== 物品通道全局旋钮 =====
    // EDGE_RX：绕刀长轴（物品空间 X＝竖直轴）自转 90°，把“刀面朝镜头”改成“刀刃朝镜头”
    //（三棱军刺的细线刀身观感）。旋转枢轴钉在握把/手心上（HAND_*），所以刀原地翻刃、不会飞出手。
    // 手模在 XingguangHandRenderer.renderLizhuangInItemSpace 里用相反的枢轴旋转精确抵消，掌心仍朝镜头。
    // 若进游戏发现刀刃朝向反了/想看刀面：90 → -90 或 0（全局生效）。
    static final float EDGE_RX = 90f;
    // 握把/手心在物品空间的落点（与 XingguangHandRenderer 的 LIZHUANG_X/Y/Z 保持一致）。
    static final float HAND_X = 0.0f;
    static final float HAND_Y = -0.21f;
    static final float HAND_Z = 0.1f;
    // ITEM_SCALE：整刀放大倍数（作用于物品通道，手模在同一变换链上同步放大）。
    // 当前 1.28 ≈ 比原大 28%；再大容易出屏，按需微调。
    private static final float ITEM_SCALE = 1.28f;

    // ===== 待机呼吸浮动（基础姿态上的极小幅正弦摆动，模拟持刀微动）=====
    // 幅度极小：平移 ±0.006、旋转 ±0.6°，参考视频待机呼吸仅 1–3px。
    private static final float SWAY_ROT_AMP = 0.6f;
    private static final float SWAY_TRANS_AMP = 0.006f;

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

        Track(long[] times, Pose[] cam, Pose[] item, float[] curl, float[] thumb) {
            // 容错：关键帧长度不一致时不再抛异常（否则类初始化失败会让客户端进服即崩），
            // 改为按时间轴长度补齐/截断并打日志告警。
            int n = times.length;
            if (n == 0 || cam.length != n || item.length != n || curl.length != n || thumb.length != n) {
                io.wifi.starrailexpress.SRE.LOGGER.warn(
                        "[LizhuangDao] track keyframe length mismatch: times={} cam={} item={} curl={} thumb={}（已自动补齐/截断）",
                        n, cam.length, item.length, curl.length, thumb.length);
            }
            this.times = times;
            this.cam = fitPoses(cam, n);
            this.item = fitPoses(item, n);
            this.curl = fitFloats(curl, n);
            this.thumb = fitFloats(thumb, n);
            this.camY = compsOf(this.cam);
            this.camD = tangentsOf(camY, times);
            this.itemY = compsOf(this.item);
            this.itemD = tangentsOf(itemY, times);
            this.curlD = tangents(this.curl, times);
            this.thumbD = tangents(this.thumb, times);
        }

        long end() {
            return times[times.length - 1];
        }
    }

    private static long ms(double millis) {
        return (long) (millis * 1_000_000.0);
    }

    /** 关键帧数组按时间轴长度补齐（重复末项）或截断。 */
    private static Pose[] fitPoses(Pose[] src, int n) {
        if (src.length == n) {
            return src;
        }
        Pose[] out = new Pose[n];
        for (int i = 0; i < n; i++) {
            out[i] = i < src.length ? src[i] : src[src.length - 1];
        }
        return out;
    }

    private static float[] fitFloats(float[] src, int n) {
        if (src.length == n) {
            return src;
        }
        float[] out = new float[n];
        for (int i = 0; i < n; i++) {
            out[i] = i < src.length ? src[i] : src[src.length - 1];
        }
        return out;
    }

    private static Pose p(float rx, float ry, float rz, float tx, float ty, float tz) {
        return new Pose(rx, ry, rz, tx, ty, tz);
    }

    // ===== 检视：正转两圈 → 端详刀身 → 向后旋一圈收回 =====
    // rz 相对基础 -110° 正向累积两整圈（+720 → 610），展示段用 rx/ry 侧倾出刀身厚度；
    // 收尾向后整圈 610→250；250 ≡ -110 (mod 360)，末帧与基础姿态视觉完全一致，零跳变。
    private static final Track INSPECT = new Track(
            new long[] { 0L, ms(350), ms(750), ms(1150), ms(1550), ms(2100), ms(2700), ms(3200), ms(3750), ms(4250) },
            new Pose[] {
                    BASE_CAM,
                    p(0f, 0f, -6f, -0.02f, -0.02f, 0.02f),
                    p(0f, 0f, -8f, -0.03f, 0.00f, 0.02f),
                    p(0f, 0f, -8f, -0.03f, 0.00f, 0.02f),
                    p(-3f, 0f, -6f, -0.04f, 0.03f, 0.05f),
                    p(-3f, 0f, -6f, -0.04f, 0.03f, 0.05f),
                    p(0f, 0f, -4f, -0.02f, 0.00f, 0.02f),
                    BASE_CAM,
                    BASE_CAM,
                    BASE_CAM
            },
            new Pose[] {
                    BASE_ITEM,
                    p(0f, 0f, 130f, 0f, 0f, 0f),    // 正转第一圈（-110+240）
                    p(0f, 0f, 370f, 0f, 0f, 0f),    // 正转第二圈（+240）
                    p(0f, 0f, 610f, 0f, 0f, 0f),    // 两圈落位 = 基础 +720°
                    p(0f, 0f, 610f, 0f, 0f, 0f),    // 起手端详
                    p(26f, 18f, 610f, 0f, 0f, 0f),   // 侧倾展示刀身厚度
                    p(0f, 0f, 250f, 0f, 0f, 0f),    // 向后旋一整圈（-360），250 ≡ 基础 -110
                    p(0f, 0f, 250f, 0f, 0f, 0f),    // 旋完短暂停留
                    p(0f, 0f, 250f, 0f, 0f, 0f),    // 稳住
                    p(0f, 0f, 250f, 0f, 0f, 0f)     // 末帧 ≡ 基础姿态（mod 360）
            },
            new float[] { BASE_CURL, 0.50f, 0.35f, 0.35f, 0.55f, 0.40f, 0.60f, 0.75f, BASE_CURL, BASE_CURL },
            new float[] { 0f, 0.80f, 1.00f, 1.00f, 0.70f, 0.90f, 0.50f, 0.20f, 0f, 0f });

    // ===== 四段轻击（各 550ms；命中在段首后 50–100ms；末帧 ≡ 基础姿态） =====
    // 1：前戳（扎）＋收刀掂两下刀柄（±10° 小幅，不整圈）
    private static final Track LIGHT_1 = new Track(
            new long[] { 0L, ms(100), ms(150), ms(200), ms(300), ms(400), ms(450), ms(500), ms(550) },
            new Pose[] {
                    BASE_CAM,
                    p(0f, 0f, -94f, 0.46f, 0.17f, 0.05f),    // 引刀微收（手 0.78,0.70）
                    p(0f, 0f, -88f, 0.10f, 0.21f, -0.24f),  // 突刺命中：手横移 0.35 屏宽到 (0.42,0.66)
                    p(0f, 0f, -90f, -0.02f, 0.02f, -0.20f),  // 过冲：手甩到左下 (0.30,0.85)
                    p(0f, 0f, -90f, 0.23f, 0.17f, -0.06f),   // 回弹（手 0.55,0.70）
                    p(0f, 0f, -91f, 0.32f, 0.15f, -0.04f),   // 掂第一下
                    p(0f, 0f, -90f, 0.36f, 0.16f, -0.06f),   // 回
                    p(0f, 0f, -91f, 0.32f, 0.15f, -0.04f),   // 掂第二下
                    BASE_CAM
            },
            new Pose[] {
                    BASE_ITEM,
                    p(0f, 0f, -185f, 0f, 0f, 0.03f),  // 起手：θ225→270
                    p(0f, 0f, 40f, 0f, 0f, -0.12f),   // 突刺：rz -185→40（θ45，135°）
                    p(0f, 0f, -260f, 0f, 0f, -0.08f), // 过冲：θ45→345（反向 60°）
                    p(0f, 0f, -110f, 0f, 0f, -0.02f), // 回弹：θ345→195（回基础角）
                    p(0f, 0f, -120f, 0f, 0.02f, 0f),  // 掂 1（刀柄微沉 ±10°）
                    p(0f, 0f, -110f, 0f, 0f, 0f),     // 回
                    p(0f, 0f, -120f, 0f, 0.02f, 0f),  // 掂 2
                    BASE_ITEM
            },
            new float[] { BASE_CURL, 0.90f, 1.00f, 1.00f, 0.95f, 0.85f, 0.85f, 0.85f, BASE_CURL },
            new float[] { 0f, 0.10f, 0.25f, 0.20f, 0.10f, 0.10f, 0.10f, 0.10f, 0f });

    // 2：左下滑＋收刀在手下快转一圈（360°/0.25s）
    private static final Track LIGHT_2 = new Track(
            new long[] { 0L, ms(100), ms(200), ms(250), ms(500), ms(550) },
            new Pose[] {
                    BASE_CAM,
                    p(0f, 0f, -92f, 0.30f, 0.47f, 0.02f),   // 蓄力：手抬到右上 (0.62,0.40)
                    p(0f, 0f, -90f, -0.02f, 0.07f, -0.12f), // 左下滑劈落：手到左下 (0.30,0.80)
                    p(0f, 0f, -90f, 0.13f, 0.22f, -0.05f),  // 回弹（手 0.45,0.65）
                    p(0f, 0f, -90f, 0.13f, 0.22f, -0.05f),  // 手底转圈：cam 保持不动
                    BASE_CAM
            },
            new Pose[] {
                    BASE_ITEM,
                    p(0f, -35f, 25f, 0f, 0f, 0.03f),   // 蓄力：θ225→60（ry 侧倾）
                    p(0f, 0f, -200f, 0f, 0f, -0.10f),  // 左下滑：θ60→285（150°）
                    p(0f, 0f, -110f, 0f, 0f, -0.02f),  // 回弹：θ285→195（回基础角）
                    p(0f, 0f, -470f, 0f, 0f, 0f),      // 手底快转一整圈（-360）
                    p(0f, 0f, -470f, 0f, 0f, 0f)       // 末帧 -470 ≡ 基础 -110
            },
            new float[] { BASE_CURL, 0.90f, 1.00f, 0.70f, 0.75f, BASE_CURL },
            new float[] { 0f, 0.10f, 0.20f, 0.50f, 0.30f, 0f });

    // 3：前戳＋收刀由上往下翻半圈（刀面绕长轴 rx 翻转 180°，不是平面转）
    private static final Track LIGHT_3 = new Track(
            new long[] { 0L, ms(100), ms(200), ms(300), ms(400), ms(550) },
            new Pose[] {
                    BASE_CAM,
                    p(0f, 0f, -92f, 0.38f, 0.72f, -0.05f),  // 举过肩：手抬到画面顶部 (0.70,0.15)
                    p(0f, 0f, -88f, 0.10f, 0.27f, -0.24f), // 前戳命中：手前推到 (0.42,0.60)
                    p(0f, 0f, -88f, 0.18f, 0.25f, -0.20f),  // 下翻（手 0.50,0.62）
                    p(0f, 0f, -88f, 0.18f, 0.25f, -0.20f),  // 停顿 2 tick（呼吸点）
                    BASE_CAM
            },
            new Pose[] {
                    BASE_ITEM,
                    p(0f, 0f, -185f, 0f, 0f, 0.03f),   // 举过肩：θ225→270
                    p(0f, 0f, -200f, 0f, 0f, -0.10f),  // 前戳：θ270→285
                    p(-180f, 0f, -140f, 0f, 0f, -0.08f), // 下翻半圈：刀面 rx 0→-180，θ285→225
                    p(-180f, 0f, -140f, 0f, 0f, -0.08f), // 停顿保持
                    p(-360f, 0f, -110f, 0f, 0f, 0f)     // 半翻收刀：rx 再翻 180° 回面（-360 ≡ 0）
            },
            new float[] { BASE_CURL, 0.90f, 1.00f, 0.80f, 0.80f, BASE_CURL },
            new float[] { 0f, 0.10f, 0.25f, 0.30f, 0.30f, 0f });

    // 4：上挑＋收刀由下往上旋一圈（360°/0.2s，大圆环）
    private static final Track LIGHT_4 = new Track(
            new long[] { 0L, ms(100), ms(200), ms(250), ms(300), ms(500), ms(550) },
            new Pose[] {
                    BASE_CAM,
                    p(0f, 0f, -90f, 0.46f, 0.45f, -0.02f),  // 右后拉（手 0.78,0.42）
                    p(0f, 0f, -88f, -0.22f, 0.02f, -0.14f), // 上挑横扫到左下（手 0.10,0.85）
                    p(0f, 0f, -90f, -0.12f, 0.12f, -0.10f), // 过冲（手 0.20,0.75）
                    p(0f, 0f, -90f, 0.23f, 0.27f, -0.04f),  // 回弹（手 0.55,0.60）
                    p(0f, 0f, -90f, 0.23f, 0.27f, -0.04f),  // 整圈：cam 保持不动
                    BASE_CAM
            },
            new Pose[] {
                    BASE_ITEM,
                    p(0f, 0f, -200f, 0f, 0f, 0.03f),   // 右后拉：θ225→285
                    p(0f, 0f, -245f, 0f, 0.05f, -0.10f), // 上挑：θ285→330（≈200° 扫掠）
                    p(0f, 0f, 85f, 0f, 0f, -0.06f),    // 过冲：θ330→0（刀尖正上）
                    p(0f, 0f, -110f, 0f, 0f, -0.02f),  // 回弹：θ0→195（回基础角）
                    p(0f, 0f, -470f, 0f, 0f, 0f),      // 由下往上抡一整圈（-360）
                    p(0f, 0f, -470f, 0f, 0f, 0f)       // 末帧 ≡ 基础姿态
            },
            new float[] { BASE_CURL, 0.90f, 1.00f, 1.00f, 0.75f, 0.80f, BASE_CURL },
            new float[] { 0f, 0.10f, 0.20f, 0.20f, 0.50f, 0.30f, 0f });

    private static final Track[] LIGHTS = { LIGHT_1, LIGHT_2, LIGHT_3, LIGHT_4 };

    // ===== 重击命中：前刺 → 命中顿 → 扭腕剜转 → 旋转拔出 → 收手（0.9s） =====
    private static final Track HEAVY_HIT = new Track(
            new long[] { 0L, ms(100), ms(200), ms(300), ms(500), ms(800), ms(900) },
            new Pose[] {
                    CHARGE_CAM,
                    p(0f, 0f, -76f, 0.48f, 0.45f, -0.10f),   // 前推起手（手 0.80,0.42）
                    p(0f, 0f, -78f, 0.39f, 0.43f, -0.30f),   // 前刺命中（手 0.71,0.44）
                    p(0f, 0f, -78f, 0.39f, 0.43f, -0.30f),   // 命中顿（hitstop 2 tick）
                    p(0f, 0f, -76f, 0.23f, 0.22f, -0.30f),   // 剜转（手 0.55,0.65）
                    p(0f, 0f, -80f, 0.26f, 0.19f, -0.15f),   // 旋转拔出（手 0.58,0.68）
                    BASE_CAM
            },
            new Pose[] {
                    CHARGE_ITEM,
                    p(-15f, 0f, -215f, 0f, 0.03f, -0.06f),   // 前推（刀仍平持 θ300）
                    p(-10f, 0f, -185f, 0f, 0.02f, -0.24f),   // 前刺刺入：θ300→270
                    p(-10f, 0f, -185f, 0f, 0.02f, -0.24f),   // 命中顿：刀留在体内
                    p(-20f, 0f, -235f, 0f, 0.01f, -0.18f),   // 扭腕剜转：θ270→320（+50°）
                    p(-8f, 0f, -260f, 0f, -0.06f, -0.08f),   // 旋转拔出：θ320→345（+25°）
                    BASE_ITEM
            },
            new float[] { CHARGE_CURL, 0.92f, 1.00f, 1.00f, 1.00f, 0.90f, BASE_CURL },
            new float[] { 0f, 0.20f, 0.30f, 0.30f, 0.20f, 0.10f, 0f });

    // ===== 重击未命中：前刺 → 立起 → 收右下 → 回位（0.6s） =====
    private static final Track HEAVY_MISS = new Track(
            new long[] { 0L, ms(100), ms(200), ms(300), ms(450), ms(600) },
            new Pose[] {
                    CHARGE_CAM,
                    p(0f, 0f, -76f, 0.53f, 0.44f, -0.10f),  // 平持微后拉（手 0.85,0.43）
                    p(0f, 0f, -78f, 0.28f, 0.43f, -0.30f),  // 前刺（手 0.60,0.44）
                    p(0f, 0f, -80f, 0.23f, 0.32f, -0.20f),  // 立起刀身（手 0.55,0.55）
                    p(0f, 0f, -85f, 0.30f, 0.12f, -0.06f),  // 收右下（手 0.62,0.75）
                    BASE_CAM
            },
            new Pose[] {
                    CHARGE_ITEM,
                    p(-15f, 0f, -185f, 0f, 0.02f, -0.06f),  // 平持：θ270
                    p(-10f, 0f, -185f, 0f, 0f, -0.20f),     // 前刺
                    p(-5f, 0f, -260f, 0f, -0.02f, -0.14f),  // 立起：θ270→345
                    p(0f, 0f, -230f, 0f, -0.05f, -0.06f),   // 收右下：θ345→315
                    BASE_ITEM
            },
            new float[] { CHARGE_CURL, 0.95f, 1.00f, 0.90f, 0.85f, BASE_CURL },
            new float[] { 0f, 0.20f, 0.30f, 0.20f, 0.10f, 0f });

    // ===== 切刀：抽刀 → 右上顶点 → 逆时针甩 265° → 过冲顿 0.2s → 脆回弹（0.7s） =====
    // cam 按参考手位换算（1:1 屏幕）：右缘(0.96,0.50)→顶点(0.80,0.39)→(0.79,0.64)→(0.72,0.47)
    // →过冲(0.63,0.72)→顿(0.65,0.86)→回基础。手臂全程大幅移动，不再是“手不动、刀自己转”。
    private static final Track DRAW = new Track(
            new long[] { 0L, ms(100), ms(200), ms(300), ms(400), ms(600), ms(700) },
            new Pose[] {
                    BASE_CAM,                                      // 0ms 起手（自基础姿态抽出）
                    p(0f, 0f, -100f, 0.48f, 0.48f, -0.12f), // 100ms 右上顶点（手 0.80,0.39）
                    p(0f, 0f, -96f, 0.47f, 0.23f, -0.14f),  // 200ms 甩下（手 0.79,0.64）
                    p(0f, 0f, -100f, 0.40f, 0.40f, -0.14f), // 300ms 刀身竖直（手 0.72,0.47）
                    p(0f, 0f, -92f, 0.31f, 0.15f, -0.15f),  // 400ms 过冲（手 0.63,0.72）
                    p(0f, 0f, -90f, 0.33f, 0.01f, -0.15f),  // 600ms 顿 0.2s：手沉到底边（0.65,0.86）
                    BASE_CAM                                       // 700ms 脆回弹：0.1s 回基础
            },
            new Pose[] {
                    p(0f, 0f, 40f, 0f, 0f, 0f),        // 起手：刀尖朝上右（θ45），刀在画面内
                    p(0f, 0f, 40f, 0f, 0f, 0f),        // 顶点保持（手指半张）
                    p(0f, 0f, 185f, 0f, 0f, 0f),      // 最快一拍：θ45→260（-147°/0.1s）
                    p(0f, 0f, 262.5f, 0f, 0f, 0f),    // 甩到底：θ260→182.5（-77.5°，减速）
                    p(0f, 0f, 305f, 0f, 0f, 0f),      // 过冲：θ182.5→140（-42.5°，越基础 62.5°）
                    p(0f, 0f, 305f, 0f, 0f, 0f),      // 顿 0.2s 保持
                    p(0f, 0f, 250f, 0f, 0f, 0f)       // 脆回弹：θ140→195；250 ≡ 基础 -110
            },
            new float[] { 0.60f, 0.55f, 0.70f, 0.85f, 1.00f, 1.00f, BASE_CURL },
            new float[] { 0.30f, 0.30f, 0.20f, 0.10f, 0f, 0f, 0f });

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
    /** 刚切到该皮肤：抽刀 → 甩半圈 → 过冲顿挫 → 脆回弹 → 反手握刀。 */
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

    /** 右键按住：举刀（横持后拉，像端矛）。优先级最高，打断检视/轻击。 */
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
     * hit=true  → 重击：前刺 → 命中顿 → 扭腕剜转 → 旋转拔出；
     * hit=false → 前刺 → 立起 → 收右下 → 回位。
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
                // 剜转音效：扭腕开始那一拍（参考：刺入 200ms → 剜转 350ms → 拔出 620ms）
                if (!gougeSoundPlayed && e >= ms(350)) {
                    gougeSoundPlayed = true;
                    playSound(TMMSounds.ITEM_KNIFE_STAB, 0.72f, 1.28f);
                }
                // 拔出音效：旋转抽出那一拍
                if (!pullSoundPlayed && e >= ms(620)) {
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
        applyCamPose(g, pose);
    }

    private static void applyCamPose(PoseStack g, Pose pose) {
        g.translate(pose.tx, pose.ty, pose.tz);
        g.translate(CAM_PIVOT_X, CAM_PIVOT_Y, 0f);
        g.mulPose(Axis.XP.rotationDegrees(pose.rx));
        g.mulPose(Axis.YP.rotationDegrees(pose.ry));
        g.mulPose(Axis.ZP.rotationDegrees(pose.rz));
        g.translate(-CAM_PIVOT_X, -CAM_PIVOT_Y, 0f);
    }

    /** renderItem HEAD：只转刀（含反手基础姿态、刀刃朝镜头、整体放大）。 */
    public static void applyItem(PoseStack g) {
        update(0f);
        Pose pose = currentItem();
        g.translate(pose.tx, pose.ty, pose.tz);
        g.scale(ITEM_SCALE, ITEM_SCALE, ITEM_SCALE);
        g.mulPose(Axis.XP.rotationDegrees(pose.rx));
        g.mulPose(Axis.YP.rotationDegrees(pose.ry));
        g.mulPose(Axis.ZP.rotationDegrees(pose.rz));
        // 刀刃朝镜头：绕刀长轴（竖直轴 X）自转，枢轴钉在握把/手心上 → 刀原地翻刃。
        // 手模在 renderLizhuangInItemSpace 用相反的枢轴旋转抵消（RY/RX 均为同轴常量，精确可逆）。
        g.translate(HAND_X, HAND_Y, HAND_Z);
        g.mulPose(Axis.XP.rotationDegrees(EDGE_RX));
        g.translate(-HAND_X, -HAND_Y, -HAND_Z);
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
        return idleCam();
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
        return idleItem();
    }

    /** 待机呼吸浮动：基础姿态 + 极小幅正弦摆动（相位错开，观感自然）。 */
    private static Pose idleCam() {
        double t = System.nanoTime() * 1.0E-9;
        scratchCam.rx = BASE_CAM.rx;
        scratchCam.ry = BASE_CAM.ry;
        scratchCam.rz = (float) (BASE_CAM.rz + SWAY_ROT_AMP * Math.sin(t * 0.9));
        scratchCam.tx = BASE_CAM.tx;
        scratchCam.ty = (float) (BASE_CAM.ty + SWAY_TRANS_AMP * Math.sin(t * 0.7 + 1.3));
        scratchCam.tz = BASE_CAM.tz;
        return scratchCam;
    }

    private static Pose idleItem() {
        double t = System.nanoTime() * 1.0E-9;
        scratchItem.rx = BASE_ITEM.rx;
        scratchItem.ry = BASE_ITEM.ry;
        scratchItem.rz = (float) (BASE_ITEM.rz + SWAY_ROT_AMP * Math.sin(t * 0.9 + 0.6));
        scratchItem.tx = BASE_ITEM.tx;
        scratchItem.ty = BASE_ITEM.ty;
        scratchItem.tz = BASE_ITEM.tz;
        return scratchItem;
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
