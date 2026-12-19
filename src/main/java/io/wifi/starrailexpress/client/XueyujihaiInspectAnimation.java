package io.wifi.starrailexpress.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.wifi.starrailexpress.index.TMMSounds;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;

/**
 * 血狱棘骸检视动作（H 键触发，纯本地第一人称演出）。
 *
 * <p>剧本时间轴：
 * <ol>
 *     <li>0.00–0.40s：举枪瞄准正前方；</li>
 *     <li>0.45 / 0.75 / 1.05s：朝前连打三枪（后坐力回弹，1.33s 结束）；</li>
 *     <li>1.33–1.85s：凑近枪上的棘龙，枪身转到展示角度；</li>
 *     <li>1.85–3.35s：枪身剧烈抖动 1.5s；</li>
 *     <li>3.35–8.95s：参考 CODM 冰龙检视——整把枪从手中缓慢浮起，悬停在身前缓慢自转展示，
 *         沉浮/前冲节奏与翅膀拍打同步（跟随 idle 主翼相位），最后缓慢落回手中收枪。</li>
 * </ol>
 *
 * <p>生效通道：
 * <ul>
 *     <li>{@link #applyCam}：相机空间（手 + 枪整体）——举枪/凑近/回落；</li>
 *     <li>{@link #applyItem}：物品空间（仅枪）——三枪后坐力、枪身抖动、整枪浮空展示。</li>
 * </ul>
 */
@Environment(EnvType.CLIENT)
public final class XueyujihaiInspectAnimation {

    private XueyujihaiInspectAnimation() {
    }

    // ===== 镜头/物品层枢轴（沿用切枪实测参数）=====
    private static final float CAM_PIVOT_X = 0.32F;
    private static final float CAM_PIVOT_Y = -0.25F;
    private static final float GRIP_PIVOT_Y = 0.06975F;
    private static final float GRIP_PIVOT_Z = 0.085586F;

    // ===== 时间轴（秒）=====
    private static final float T_RAISE = 0.40F;
    private static final float[] SHOT_TIMES = { 0.45F, 0.75F, 1.05F };
    private static final float SHOT_DURATION = 0.28F;
    private static final float T_CLOSE_START = 1.33F;
    private static final float T_CLOSE_END = 1.85F;
    private static final float T_SHAKE_START = 1.85F;
    private static final float T_SHAKE_DURATION = 1.50F;
    private static final float T_FLY_START = T_SHAKE_START + T_SHAKE_DURATION; // 3.35s
    private static final float GUN_FLY_OUT = 1.80F;
    private static final float GUN_FLY_HOVER = 2.20F;
    private static final float GUN_FLY_BACK = 1.60F;
    private static final float GUN_FLY_TOTAL = GUN_FLY_OUT + GUN_FLY_HOVER + GUN_FLY_BACK; // 5.60s
    private static final float GUN_FLY_HOVER_START = GUN_FLY_OUT;
    private static final float GUN_FLY_BACK_START = GUN_FLY_OUT + GUN_FLY_HOVER;
    private static final float TOTAL_TIME = T_FLY_START + GUN_FLY_TOTAL; // 8.95s

    // ===== 相机层姿态：举枪瞄准 / 凑近展示 =====
    // (dx, dy, dz, rx, ry, rz)
    private static final float[] CAM_AIM = { -0.20F, 0.10F, -0.02F, 0.0F, 8.0F, -6.0F };
    private static final float[] CAM_CLOSE = { -0.24F, 0.14F, 0.10F, 10.0F, 16.0F, -14.0F };

    // ===== 整枪浮空展示（物品空间，方块单位；参考 CODM 冰龙检视）=====
    /** 浮空悬停位（相对常驻持枪位，底空间）：向上抬起、略向左、略前移，停在身前中央偏右。 */
    private static final float HOVER_X = -0.20F;
    private static final float HOVER_Y = 0.27F;
    private static final float HOVER_Z = -0.22F;
    private static final float HOVER_PITCH_DEG = 20.0F;
    private static final float HOVER_ROLL_DEG = -8.0F;
    private static final float HOVER_SPIN_DEG = 360.0F;
    /** 枪体视觉中心（底空间），自转绕此点进行。 */
    private static final float BODY_CENTER_X = 0.04F;
    private static final float BODY_CENTER_Y = 0.12F;
    private static final float BODY_CENTER_Z = -0.10F;
    // 与翅膀拍打同步的浮沉/前冲起伏（频率/相位来自 idle 主翼角度）
    private static final float WING_BOB_UP = 0.080F;
    private static final float WING_BOB_FORWARD = 0.060F;
    private static final float WING_BOB_PITCH_DEG = 5.0F;
    /** 相机在抖动结束后回落常驻位所用时长。 */
    private static final float CAM_RELEASE_TIME = 1.00F;

    private static boolean active = false;
    private static long startNanos = 0L;
    private static int nextShot = 0;

    public static boolean isActive() {
        return active;
    }

    /** 开始检视；重复调用不会重播。 */
    public static void start() {
        active = true;
        startNanos = System.nanoTime();
        nextShot = 0;
    }

    /** 再按 H / 切手 / 切视角：立即结束并恢复常驻姿态。 */
    public static void stop() {
        active = false;
        nextShot = 0;
    }

    /** 每客户端 tick 调用：按时间轴触发三声枪响，到点自动结束。 */
    public static void tick(boolean holdingGun) {
        if (!active) {
            return;
        }
        if (!holdingGun) {
            stop();
            return;
        }
        float t = elapsedSeconds();
        if (t >= TOTAL_TIME) {
            active = false;
            return;
        }
        while (nextShot < SHOT_TIMES.length && t >= SHOT_TIMES[nextShot]) {
            playShotSound(nextShot);
            nextShot++;
        }
    }

    private static void playShotSound(int shotIndex) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getSoundManager() == null) {
            return;
        }
        float pitch = 0.97F + shotIndex * 0.03F;
        mc.getSoundManager().play(SimpleSoundInstance.forUI(
                TMMSounds.ITEM_REVOLVER_XUEYU_SHOOT, pitch, 0.85F));
    }

    private static float elapsedSeconds() {
        return (System.nanoTime() - startNanos) * 1.0E-9F;
    }

    // ===== 相机层：手 + 枪整体 =====

    public static void applyCam(PoseStack poseStack) {
        if (!active) {
            return;
        }
        float[] pose = sampleCamPose(elapsedSeconds());
        if (pose == null) {
            return;
        }
        poseStack.translate(pose[0], pose[1], pose[2]);
        poseStack.translate(CAM_PIVOT_X, CAM_PIVOT_Y, 0.0F);
        poseStack.mulPose(Axis.XP.rotationDegrees(pose[3]));
        poseStack.mulPose(Axis.YP.rotationDegrees(pose[4]));
        poseStack.mulPose(Axis.ZP.rotationDegrees(pose[5]));
        poseStack.translate(-CAM_PIVOT_X, -CAM_PIVOT_Y, 0.0F);
    }

    private static float[] sampleCamPose(float t) {
        if (t < T_RAISE) {
            float s = easeInOutCubic(t / T_RAISE);
            return lerpPose(new float[6], CAM_AIM, s);
        }
        if (t < T_CLOSE_START) {
            return CAM_AIM;
        }
        if (t < T_CLOSE_END) {
            float s = easeInOutCubic((t - T_CLOSE_START) / (T_CLOSE_END - T_CLOSE_START));
            return lerpPose(CAM_AIM, CAM_CLOSE, s);
        }
        // 抖动结束、整枪飞出期间，镜头从凑近位回到常驻持枪位（末帧精确归零）。
        if (t >= T_FLY_START) {
            float u = Math.min(1.0F, (t - T_FLY_START) / CAM_RELEASE_TIME);
            float s = 1.0F - easeInOutCubic(u);
            return lerpPose(new float[6], CAM_CLOSE, s);
        }
        return CAM_CLOSE;
    }

    private static float[] lerpPose(float[] a, float[] b, float s) {
        float[] out = new float[6];
        for (int i = 0; i < 6; i++) {
            out[i] = a[i] + (b[i] - a[i]) * s;
        }
        return out;
    }

    // ===== 物品层：仅枪（后坐力 / 剧烈抖动）=====

    public static void applyItem(PoseStack poseStack) {
        if (!active) {
            return;
        }
        float t = elapsedSeconds();

        // 三枪后坐力：快速上跳 + 向后顶，随后回落。
        float recoil = 0.0F;
        for (float shotTime : SHOT_TIMES) {
            float tau = t - shotTime;
            if (tau <= 0.0F || tau >= SHOT_DURATION) {
                continue;
            }
            float p;
            if (tau < 0.035F) {
                p = tau / 0.035F;
            } else {
                p = 1.0F - easeOutCubic((tau - 0.035F) / (SHOT_DURATION - 0.035F));
            }
            recoil += p;
        }
        if (recoil > 0.0F) {
            poseStack.translate(0.0F, 0.040F * recoil, 0.070F * recoil);
            poseStack.translate(0.0F, GRIP_PIVOT_Y, GRIP_PIVOT_Z);
            poseStack.mulPose(Axis.XP.rotationDegrees(11.0F * recoil));
            poseStack.translate(0.0F, -GRIP_PIVOT_Y, -GRIP_PIVOT_Z);
        }

        // 枪身轻微抖动：1.5s，高频多轴抖动，首尾包络淡入淡出。
        if (t >= T_SHAKE_START && t < T_FLY_START) {
            float st = (t - T_SHAKE_START) / T_SHAKE_DURATION;
            float env = smoothStep(0.0F, 0.16F, st) * (1.0F - smoothStep(0.90F, 1.0F, st));
            if (env > 0.0F) {
                float sx = 0.007F * env * (float) (Math.sin(t * 97.3) + 0.55 * Math.sin(t * 61.7 + 1.1));
                float sy = 0.006F * env * (float) (Math.sin(t * 113.1 + 0.5) + 0.55 * Math.sin(t * 53.3));
                float sz = 0.004F * env * (float) Math.sin(t * 83.7 + 2.0);
                float rx = 1.0F * env * (float) (Math.sin(t * 71.3) + 0.5 * Math.sin(t * 44.1 + 0.8));
                float ry = 0.8F * env * (float) (Math.sin(t * 89.2 + 1.4) + 0.5 * Math.sin(t * 47.9));
                float rz = 0.9F * env * (float) Math.sin(t * 59.6 + 0.2);
                poseStack.translate(sx, sy, sz);
                poseStack.translate(0.0F, GRIP_PIVOT_Y, GRIP_PIVOT_Z);
                poseStack.mulPose(Axis.XP.rotationDegrees(rx));
                poseStack.mulPose(Axis.YP.rotationDegrees(ry));
                poseStack.mulPose(Axis.ZP.rotationDegrees(rz));
                poseStack.translate(0.0F, -GRIP_PIVOT_Y, -GRIP_PIVOT_Z);
            }
        }

        // 整枪缓慢浮起 → 悬停缓慢自转展示 → 缓慢落回手中（末帧精确归零）。
        // 参考 CODM 冰龙检视：枪脱离手掌浮在身前展示；浮沉/前冲起伏严格跟随翅膀拍打相位。
        if (t >= T_FLY_START) {
            float ft = t - T_FLY_START;
            float s;
            if (ft < GUN_FLY_HOVER_START) {
                // 缓慢浮起（缓入缓出）
                s = easeInOutCubic(ft / GUN_FLY_OUT);
            } else if (ft < GUN_FLY_BACK_START) {
                s = 1.0F;
            } else {
                float u = Math.min(1.0F, (ft - GUN_FLY_BACK_START) / GUN_FLY_BACK);
                s = 1.0F - easeInOutCubic(u);
            }
            if (s > 0.0F) {
                // 悬停期间缓慢自转一整圈（展示两侧），在浮起+悬停段内完成；落回时保持 360°≡0°。
                float spinTime = Math.min(ft, GUN_FLY_HOVER_START + GUN_FLY_HOVER);
                float spin = HOVER_SPIN_DEG * easeInOutCubic(spinTime / (GUN_FLY_OUT + GUN_FLY_HOVER));
                float beat = XueyujihaiGunOverlayRenderer.currentWingBeat();
                poseStack.translate(
                        HOVER_X * s,
                        HOVER_Y * s + WING_BOB_UP * beat * s,
                        HOVER_Z * s - WING_BOB_FORWARD * beat * s);
                poseStack.translate(BODY_CENTER_X, BODY_CENTER_Y, BODY_CENTER_Z);
                poseStack.mulPose(Axis.YP.rotationDegrees(spin));
                poseStack.mulPose(Axis.XP.rotationDegrees(
                        HOVER_PITCH_DEG * s + WING_BOB_PITCH_DEG * beat * s));
                poseStack.mulPose(Axis.ZP.rotationDegrees(HOVER_ROLL_DEG * s));
                poseStack.translate(-BODY_CENTER_X, -BODY_CENTER_Y, -BODY_CENTER_Z);
            }
        }
    }

    // ===== 检视红光特效采样（供渲染器绘制发光模型/光斑）=====

    /** 当前是否处于 1.5s 枪身抖动阶段（此阶段枪身红光闪耀）。 */
    public static boolean isShaking() {
        if (!active) {
            return false;
        }
        float t = elapsedSeconds();
        return t >= T_SHAKE_START && t < T_FLY_START;
    }

    /** 抖动阶段红光的闪耀强度（0..1）：平滑缓慢的呼吸式明暗起伏，首尾淡入淡出。 */
    public static float shakeGlowIntensity() {
        if (!isShaking()) {
            return 0.0F;
        }
        float t = elapsedSeconds();
        float st = (t - T_SHAKE_START) / T_SHAKE_DURATION;
        float env = smoothStep(0.0F, 0.18F, st) * (1.0F - smoothStep(0.82F, 1.0F, st));
        // 低频正弦呼吸：约 0.9s 一次明暗，无尖锐脉冲
        float breathe = 0.5F - 0.5F * (float) Math.cos((t - T_SHAKE_START) * 7.2D);
        breathe = breathe * breathe * (3.0F - 2.0F * breathe);
        return env * (0.35F + 0.50F * breathe);
    }

    /**
     * 宝石处红光强度（0..1），共 4 颗宝石：0=枪口凸面红晶，1=尾心血晶，2/3=左右侧心血晶。
     * 抖动阶段全部宝石按呼吸强度发光；浮空阶段改为间歇性闪烁，每次随机点亮 1~2 颗宝石。
     */
    public static float gemGlowIntensity(int gemIndex) {
        if (!active || gemIndex < 0 || gemIndex > 3) {
            return 0.0F;
        }
        float t = elapsedSeconds();
        // 抖动阶段：宝石随枪身红光呼吸式闪耀（各宝石亮度略有差异）
        if (t >= T_SHAKE_START && t < T_FLY_START) {
            float factor = gemIndex == 0 ? 0.85F : (gemIndex == 1 ? 1.0F : 0.55F);
            return shakeGlowIntensity() * factor;
        }
        // 浮空阶段：宝石间歇性闪烁
        float ft = t - T_FLY_START;
        if (ft <= 0.0F || ft >= GUN_FLY_TOTAL) {
            return 0.0F;
        }
        float s = flightOffsetProgress(ft);
        if (s <= 0.02F) {
            return 0.0F;
        }
        final float firstFlash = 0.35F;
        final float interval = 0.80F;
        final float flashDur = 0.36F;
        float best = 0.0F;
        for (int k = 0; k < 16; k++) {
            float t0 = firstFlash + k * interval;
            float u = (ft - t0) / flashDur;
            if (u <= 0.0F || u >= 1.0F) {
                continue;
            }
            // 每次事件点亮 (k%4) 号宝石；偶数次再额外点亮相邻一颗
            boolean lit = (gemIndex == k % 4) || ((k & 1) == 0 && gemIndex == (k + 1) % 4);
            if (!lit) {
                continue;
            }
            float sin = (float) Math.sin(Math.PI * u);
            float val = sin * sin * s * 0.75F;
            if (val > best) {
                best = val;
            }
        }
        return best;
    }

    /** 整枪浮空段进度（0 在手中 → 1 悬停位），不包含最后一圈返回段的起伏相位差异。 */
    private static float flightOffsetProgress(float ft) {
        if (ft < GUN_FLY_HOVER_START) {
            return easeInOutCubic(ft / GUN_FLY_OUT);
        }
        if (ft < GUN_FLY_BACK_START) {
            return 1.0F;
        }
        float u = Math.min(1.0F, (ft - GUN_FLY_BACK_START) / GUN_FLY_BACK);
        return 1.0F - easeInOutCubic(u);
    }

    // ===== 缓动 =====

    private static float easeOutCubic(float t) {
        float x = clamp01(t);
        float inv = 1.0F - x;
        return 1.0F - inv * inv * inv;
    }

    private static float easeInOutCubic(float t) {
        float x = clamp01(t);
        if (x < 0.5F) {
            return 4.0F * x * x * x;
        }
        return 1.0F - (float) Math.pow(-2.0F * x + 2.0F, 3.0F) * 0.5F;
    }

    private static float smoothStep(float edge0, float edge1, float x) {
        if (edge1 <= edge0) {
            return x >= edge1 ? 1.0F : 0.0F;
        }
        float u = clamp01((x - edge0) / (edge1 - edge0));
        return u * u * (3.0F - 2.0F * u);
    }

    private static float clamp01(float v) {
        return v < 0.0F ? 0.0F : Math.min(v, 1.0F);
    }
}
