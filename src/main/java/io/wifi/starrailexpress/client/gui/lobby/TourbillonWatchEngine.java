package io.wifi.starrailexpress.client.gui.lobby;

import io.wifi.starrailexpress.client.ui.SRETheme;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.util.Mth;

import java.time.LocalTime;

/**
 * <b>午夜陀飞轮 · 真实齿比机械机芯 × 拨盘档位 × 发条表冠 × 时间超频/时停引擎</b>。
 *
 * <p>严格按真实钟表传动比驱动 5 枚咬合齿轮与中央陀飞轮旋转笼：</p>
 * <ul>
 *     <li><b>主轮 (24齿) → 二轮 (18齿, -4/3×) → 过轮 (12齿, +2×) → 秒轮 (16齿, -3/2×)</b>，外加 <b>4 Hz 步进跳动的 15 齿擒纵轮</b>；</li>
 *     <li><b>4 档机械表圈拨盘</b>：支持鼠标拖转表盘外圈、滚轮轻滚或点按罗马刻度弧，二阶阻尼弹簧精准棘轮磁吸；</li>
 *     <li><b>表冠上弦物理</b>：按压回弹 + 棘轮脉冲，驱动参战态发条满格/卸弦待机；</li>
 *     <li><b>长按中央陀飞轮 = 时间超频（14× 转速 + 蓝金电弧微粒）</b>，<b>双击表冠或按 T = Chronostasis 时间静止</b>！</li>
 * </ul>
 */
@Environment(EnvType.CLIENT)
public final class TourbillonWatchEngine {

    public static final int TAB_COUNT = 4;
    /** 4 大档位在怀表外圈上的优雅角度（度，0° = 3点钟顺时针；围绕右半圈及上下对称展开）。 */
    public static final float[] TAB_ANGLES_DEG = {-52.0F, -18.0F, 18.0F, 52.0F};

    /** 机芯音频回调，由 Screen 播放精准瑞士钟表声学反馈。 */
    public interface HorologySoundSink {
        void onDetentClick(int tabIndex);
        void onEscapementTick(float pitchScale);
        void onChronostasisToggle(boolean frozen);
    }

    // ==================== 4 档位拨盘 & 切页编排 ====================

    private int activeTab = 0;
    private float selectorDeg = TAB_ANGLES_DEG[0];
    private float selectorVel;
    private boolean bezelDragging;
    private float bezelDragLastAngleDeg;
    private float bezelAccumDeg;
    private float listSwapProgress = 1.0F; // 0 -> 1 切档弧形渐入动画

    // ==================== 真实齿比传动状态 ====================

    private float gearDriveDeg;       // 基准驱动轴累计角度（同时受正常走时 + 拨盘转动 + 超频加速驱动）
    private float gearExtraVel;       // 切档/拨盘/超频带来的额外飞轮角速度
    private float escapeStepAccum;    // 4Hz 步进擒纵累计器
    private float escapeAngleDeg;     // 擒纵轮阶梯角（每次跳 24°/4 = 6°）
    private float tourbillonDeg;      // 中央陀飞轮旋转笼角

    // ==================== 表冠上弦 & 时间超频 / 时停戏法 ====================

    private float crownPress;         // 0..1 表冠下压回弹
    private float crownGlow;          // 0..1 发条蓄力光环
    private long lastCrownClickMs;
    private boolean overclockHolding; // 长按中央陀飞轮时间超频！
    private float overclockBlend;
    private boolean timeFrozen;       // Chronostasis 时停！
    private float freezeBlend;
    private float freezeWaveProgress = 1.0F;
    private float freezeWaveAlpha;
    private float watchTremor;

    // ==================== 零 GC 时间电弧火花 & 声波池 ====================

    public static final int MAX_SPARKS = 40;
    public final float[] sparkX = new float[MAX_SPARKS];
    public final float[] sparkY = new float[MAX_SPARKS];
    public final float[] sparkVx = new float[MAX_SPARKS];
    public final float[] sparkVy = new float[MAX_SPARKS];
    public final float[] sparkAge = new float[MAX_SPARKS];
    public final float[] sparkLife = new float[MAX_SPARKS];
    public final int[] sparkColor = new int[MAX_SPARKS];
    private int sparkCursor;

    private int rng = 0x19283745;

    public void resetInteraction() {
        bezelDragging = false;
        overclockHolding = false;
    }

    public void update(float dt, boolean participating, float watchCx, float watchCy, float watchR,
                       boolean motion, HorologySoundSink sounds) {
        float safeDt = Mth.clamp(dt, 0.001F, 0.05F);

        // 1. 切档弧形展开进度
        if (listSwapProgress < 1.0F) {
            listSwapProgress = motion ? Math.min(1.0F, listSwapProgress + safeDt / 0.24F) : 1.0F;
        }

        // 2. 表冠下压回弹与发条发光
        crownPress = motion ? SRETheme.approach(crownPress, 0.0F, safeDt, 14.0F) : 0.0F;
        float targetCrownGlow = participating ? 1.0F : 0.22F;
        crownGlow = motion ? SRETheme.approach(crownGlow, targetCrownGlow, safeDt, 7.0F) : targetCrownGlow;
        if (watchTremor > 0.0F) {
            watchTremor = Math.max(0.0F, watchTremor - safeDt * 4.5F);
        }

        // 3. 超频与时停平滑过渡
        overclockBlend = motion ? SRETheme.approach(overclockBlend, overclockHolding && !timeFrozen ? 1.0F : 0.0F, safeDt, 9.0F)
                : (overclockHolding && !timeFrozen ? 1.0F : 0.0F);
        freezeBlend = motion ? SRETheme.approach(freezeBlend, timeFrozen ? 1.0F : 0.0F, safeDt, 11.0F)
                : (timeFrozen ? 1.0F : 0.0F);
        if (freezeWaveProgress < 1.0F) {
            freezeWaveProgress = Math.min(1.0F, freezeWaveProgress + safeDt / 0.55F);
            freezeWaveAlpha = (1.0F - freezeWaveProgress) * (1.0F - freezeWaveProgress);
        } else {
            freezeWaveAlpha = 0.0F;
        }

        // 4. 外圈拨盘指针二阶弹簧磁吸
        float targetDeg = TAB_ANGLES_DEG[activeTab];
        if (!bezelDragging) {
            if (motion) {
                float acc = 240.0F * (targetDeg - selectorDeg) - 18.0F * selectorVel;
                selectorVel += acc * safeDt;
                selectorDeg += selectorVel * safeDt;
            } else {
                selectorDeg = targetDeg;
                selectorVel = 0.0F;
            }
        }

        // 5. 真实钟表走时 + 超频 + 飞轮阻尼惯性（时停时彻底凝固！）
        float runFactor = (1.0F - freezeBlend);
        if (motion && runFactor > 0.01F) {
            float baseDegPerSec = (participating ? 18.0F : 7.5F) * (1.0F + overclockBlend * 13.5F);
            if (overclockHolding && !timeFrozen) {
                gearExtraVel = SRETheme.approach(gearExtraVel, 260.0F, safeDt, 6.0F);
            } else {
                gearExtraVel *= (1.0F - Math.min(0.92F, safeDt * 3.8F));
            }
            float stepDeg = (baseDegPerSec + gearExtraVel) * safeDt * runFactor;
            gearDriveDeg = (gearDriveDeg + stepDeg) % 36000.0F;
            tourbillonDeg = (tourbillonDeg + (14.0F + overclockBlend * 220.0F + Math.abs(gearExtraVel) * 0.45F)
                    * safeDt * runFactor) % 360.0F;

            // 4 Hz 精密步进擒纵轮（超频时提速至 16 Hz）
            float tickHz = (participating ? 4.0F : 2.0F) * (1.0F + overclockBlend * 3.2F);
            escapeStepAccum += safeDt * tickHz * runFactor;
            if (escapeStepAccum >= 1.0F) {
                int jumps = (int) escapeStepAccum;
                escapeStepAccum -= jumps;
                escapeAngleDeg = (escapeAngleDeg + jumps * 6.0F) % 360.0F;
                if (overclockBlend > 0.25F && sounds != null) {
                    sounds.onEscapementTick(1.15F + overclockBlend * 0.55F);
                }
            }

            // 超频时在中央陀飞轮四周迸射蓝金时间电弧微粒！
            if (overclockBlend > 0.15F && nextFloat() < 0.78F) {
                float a = nextFloat() * Mth.TWO_PI;
                float r = watchR * (0.24F + nextFloat() * 0.18F);
                float spd = 35.0F + nextFloat() * 85.0F;
                int col = nextFloat() < 0.45F ? 0xFF9CD4FF : SRETheme.GILT;
                spawnSpark(watchCx + Mth.cos(a) * r, watchCy + Mth.sin(a) * r,
                        Mth.cos(a) * spd - Mth.sin(a) * 45.0F,
                        Mth.sin(a) * spd + Mth.cos(a) * 45.0F,
                        0.32F + nextFloat() * 0.28F, col);
            }
        }

        // 6. 推进电弧微粒
        for (int i = 0; i < MAX_SPARKS; i++) {
            if (sparkLife[i] <= 0.0F) continue;
            sparkAge[i] += safeDt;
            if (sparkAge[i] >= sparkLife[i]) {
                sparkLife[i] = 0.0F;
                continue;
            }
            sparkX[i] += sparkVx[i] * safeDt;
            sparkY[i] += sparkVy[i] * safeDt;
            sparkVx[i] *= (1.0F - Math.min(0.9F, safeDt * 2.6F));
            sparkVy[i] *= (1.0F - Math.min(0.9F, safeDt * 2.6F));
        }
    }

    // ==================== 交互控制接口 ====================

    public void selectTab(int index, HorologySoundSink sounds) {
        int clamped = Mth.clamp(index, 0, TAB_COUNT - 1);
        if (clamped == activeTab) {
            return;
        }
        int delta = clamped - activeTab;
        activeTab = clamped;
        listSwapProgress = 0.0F;
        gearExtraVel += delta * 145.0F;
        if (sounds != null) {
            sounds.onDetentClick(activeTab);
        }
    }

    public void cycleTab(int step, HorologySoundSink sounds) {
        int next = Math.floorMod(activeTab + step, TAB_COUNT);
        int dir = step >= 0 ? 1 : -1;
        activeTab = next;
        listSwapProgress = 0.0F;
        gearExtraVel += dir * 155.0F;
        if (sounds != null) {
            sounds.onDetentClick(activeTab);
        }
    }

    public void beginBezelDrag(float watchCx, float watchCy, double mouseX, double mouseY) {
        bezelDragging = true;
        bezelDragLastAngleDeg = (float) Math.toDegrees(Math.atan2(mouseY - watchCy, mouseX - watchCx));
        bezelAccumDeg = 0.0F;
    }

    /** 拖动表圈外环旋转：实时反向驱动全部 7 枚咬合齿轮，每转过 22° 咔哒切入下一档！ */
    public void dragBezel(float watchCx, float watchCy, double mouseX, double mouseY, HorologySoundSink sounds) {
        if (!bezelDragging) {
            return;
        }
        float cur = (float) Math.toDegrees(Math.atan2(mouseY - watchCy, mouseX - watchCx));
        float d = wrapDeg180(cur - bezelDragLastAngleDeg);
        bezelDragLastAngleDeg = cur;
        selectorDeg = Mth.clamp(selectorDeg + d * 0.65F, -64.0F, 64.0F);
        gearDriveDeg = (gearDriveDeg + d * 2.4F) % 36000.0F;
        tourbillonDeg = (tourbillonDeg + d * 1.1F) % 360.0F;
        bezelAccumDeg += d;
        if (Math.abs(bezelAccumDeg) >= 24.0F) {
            int step = bezelAccumDeg > 0.0F ? 1 : -1;
            bezelAccumDeg = 0.0F;
            cycleTab(step, sounds);
        }
    }

    public void endBezelDrag() {
        bezelDragging = false;
    }

    /**
     * 按压顶部发条表冠：单按切换参战上弦；360ms 内连续双击触发 Chronostasis 时间静止！
     *
     * @return true 表示触发了双击时停，false 表示普通单按上弦（切换参战）。
     */
    public boolean pressCrown(float watchCx, float watchCy, HorologySoundSink sounds) {
        long now = System.currentTimeMillis();
        crownPress = 1.0F;
        watchTremor = 0.75F;
        gearExtraVel += 210.0F;
        burstSparks(watchCx, watchCy - 60.0F, 10, SRETheme.GILT);
        if (now - lastCrownClickMs <= 360L) {
            lastCrownClickMs = 0L;
            toggleChronostasis(watchCx, watchCy, sounds);
            return true;
        }
        lastCrownClickMs = now;
        return false;
    }

    public void toggleChronostasis(float watchCx, float watchCy, HorologySoundSink sounds) {
        timeFrozen = !timeFrozen;
        freezeWaveProgress = 0.0F;
        freezeWaveAlpha = 1.0F;
        watchTremor = 1.0F;
        burstSparks(watchCx, watchCy, 22, timeFrozen ? 0xFF9CD4FF : SRETheme.GILT);
        if (sounds != null) {
            sounds.onChronostasisToggle(timeFrozen);
        }
    }

    public void setOverclockHolding(boolean holding) {
        this.overclockHolding = holding;
    }

    public void triggerLockedJolt(float x, float y) {
        watchTremor = 0.85F;
        burstSparks(x, y, 8, SRETheme.SIGNAL);
    }

    public void burstSparks(float cx, float cy, int count, int color) {
        for (int i = 0; i < count; i++) {
            float a = nextFloat() * Mth.TWO_PI;
            float spd = 30.0F + nextFloat() * 110.0F;
            spawnSpark(cx, cy, Mth.cos(a) * spd, Mth.sin(a) * spd, 0.35F + nextFloat() * 0.35F, color);
        }
    }

    private void spawnSpark(float x, float y, float vx, float vy, float life, int color) {
        int idx = sparkCursor;
        sparkCursor = (sparkCursor + 1) % MAX_SPARKS;
        sparkX[idx] = x; sparkY[idx] = y;
        sparkVx[idx] = vx; sparkVy[idx] = vy;
        sparkAge[idx] = 0.0F;
        sparkLife[idx] = life;
        sparkColor[idx] = color;
    }

    // ==================== 真实钟表传动角度 & 状态访问器 ====================

    /** 主轮 (24 齿)：基准顺时针。 */
    public float gearMainDeg() { return gearDriveDeg; }
    /** 二轮 (18 齿)：与主轮外啮合，逆时针 4/3 倍速。 */
    public float gearSecondDeg() { return -gearDriveDeg * (24.0F / 18.0F) + 10.0F; }
    /** 过轮 (12 齿)：与二轮啮合，顺时针 2 倍速。 */
    public float gearThirdDeg() { return gearDriveDeg * (24.0F / 12.0F) + 15.0F; }
    /** 秒轮 (16 齿)：逆时针 1.5 倍速。 */
    public float gearFourthDeg() { return -gearDriveDeg * (24.0F / 16.0F) + 7.0F; }
    /** 15 齿步进擒纵轮（4Hz 精准步进）。 */
    public float gearEscapeDeg() { return escapeAngleDeg; }
    /** 中央陀飞轮旋转笼框角。 */
    public float tourbillonDeg() { return tourbillonDeg; }

    /** 真实系统时针/分针/秒针角度（叠加超频偏移，时停凝固）。 */
    public float hourHandDeg() {
        LocalTime now = LocalTime.now();
        return ((now.getHour() % 12) + now.getMinute() / 60.0F) * 30.0F + gearDriveDeg * 0.02F;
    }

    public float minuteHandDeg() {
        LocalTime now = LocalTime.now();
        return (now.getMinute() + now.getSecond() / 60.0F) * 6.0F + gearDriveDeg * 0.24F;
    }

    public float secondHandDeg() {
        return (escapeAngleDeg * 1.0F + gearDriveDeg * 0.5F) % 360.0F;
    }

    public int activeTab() { return activeTab; }
    public float selectorDeg() { return selectorDeg; }
    public boolean isBezelDragging() { return bezelDragging; }
    public float listSwapProgress() { return listSwapProgress; }
    public float crownPress() { return crownPress; }
    public float crownGlow() { return crownGlow; }
    public boolean isOverclockHolding() { return overclockHolding; }
    public float overclockBlend() { return overclockBlend; }
    public boolean isTimeFrozen() { return timeFrozen; }
    public float freezeBlend() { return freezeBlend; }
    public float freezeWaveProgress() { return freezeWaveProgress; }
    public float freezeWaveAlpha() { return freezeWaveAlpha; }
    public float watchTremor() { return watchTremor; }

    private float nextFloat() {
        int x = rng;
        x ^= x << 13;
        x ^= x >>> 17;
        x ^= x << 5;
        rng = x;
        return (x & 0x00FFFFFF) / (float) 0x01000000;
    }

    private static float wrapDeg180(float deg) {
        while (deg > 180.0F) deg -= 360.0F;
        while (deg < -180.0F) deg += 360.0F;
        return deg;
    }
}
