package io.wifi.starrailexpress.client.gui.lobby;

import io.wifi.starrailexpress.client.ui.SRETheme;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.util.Mth;

import java.time.LocalTime;
import java.util.Arrays;

/**
 * <b>午夜大复杂怀表 · 无限行星齿轮环纯鼠标物理引擎</b>。
 *
 * <p>
 * 驱动整台主怀表与右侧任意数量「行星功能齿轮」的统一机械传动：
 * <ul>
 *     <li><b>统一主轴驱动</b>：无论是正常走时、14× 超频、手抓指针正逆拨时、拖转表圈，还是 8 点烤蓝钢止秒凝固，
 *     全部实时按物理转向（内圈反啮合、外圈正啮合）同步传导至右侧每一颗功能齿轮；</li>
 *     <li><b>行星变速箱换挡</b>：支持任意数量分类组，换挡时旧齿轮群顺圆弧旋退、新齿轮群沿主表外齿圈咬合旋入；</li>
 *     <li><b>无限链轮滚动</b>：当任意分类按钮数超过单屏 6 颗时，平滑支持滚轮与拖拽沿弧轨卷入/卷出并联动主轮；</li>
 *     <li><b>烤蓝钢双追针（Rattrapante）</b>：二阶弹簧实时瞄准当前悬停的功能齿轮，离焦优雅合拢回主分针；</li>
 *     <li><b>单齿轮离合刹停 & 物理销钉锁死</b>：悬停单颗齿轮触发离合刹车待发，无权限齿轮被销钉彻底卡死不转。</li>
 * </ul>
 * </p>
 */
@Environment(EnvType.CLIENT)
public final class TourbillonWatchEngine {

    /** 单屏同时舒展展示的行星功能齿轮上限，超出自动启用链轮滚动。 */
    public static final int MAX_VISIBLE_GEARS = 6;

    /** 5 枚表芯内部镂空齿轮的相对偏移 (dx/R, dy/R, radius/R)。 */
    public static final float[][] GEAR_LAYOUT = {
            {-0.29F, 0.19F, 0.39F},  // 0: 主发条大轮 24T 黄铜
            {-0.22F, -0.30F, 0.31F}, // 1: 二轮 18T 玫瑰金
            {0.26F, -0.28F, 0.24F},  // 2: 过轮 12T 黄铜
            {0.31F, 0.18F, 0.28F},   // 3: 秒轮 16T 烤蓝钢
            {0.00F, 0.46F, 0.21F}    // 4: 棘爪擒纵轮 15T 玫瑰金
    };

    /** 机芯声学回调。 */
    public interface HorologySoundSink {
        void onDetentClick(int tabIndex);
        void onEscapementTick(float pitchScale);
        void onChronostasisToggle(boolean frozen);
        void onWindingClick(float reserveRatio);
        void onFullWindChime();
        void onRepeaterStrike(boolean highHammer, float pitch);
        void onHandRatchet(boolean forward);
        void onGearBrakeTick(float tension);
        void onGearBrakeRelease(float tension);
        void onSatelliteClutchTick();
        void onRingScrollClick();
        void onLidSnap(boolean opening);
    }

    // ==================== 开屏展开 & 动态变速箱换挡 ====================

    private float lidOpen = 1.0F;
    private float lidVel;
    private int activeTab = 0;
    private int previousTab = -1;
    private int carrierSwapDir = 1;
    private float carrierSwapProgress = 1.0F;
    private float tabSliderPos = 0.0F;
    private boolean bezelDragging;
    private float bezelDragLastAngleDeg;
    private float bezelAccumDeg;

    // ==================== 无限行星齿环滚动 ====================

    private float ringScroll;
    private float ringScrollTarget;
    private float ringScrollLastSoundSlot;
    private boolean ringDragging;
    private double ringDragLastY;

    // ==================== 主表轴系与每帧传导增量 ====================

    private float gearDriveDeg;
    private float gearExtraVel;
    private float externalDriveDeltaDeg; // 拖表圈/手拨指针/滚轮滚动带来的当帧角增量，同步驱动右侧功能齿轮！
    private float escapeStepAccum;
    private float escapeAngleDeg;
    private float tourbillonDeg;

    // ==================== 烤蓝钢双追针（Rattrapante） ====================

    private float rattrapanteDeg;
    private float rattrapanteVel;
    private boolean rattrapanteInit;
    private float rattrapanteFocusBlend;

    // ==================== 右侧行星功能齿轮独立物理态（动态扩容，无数量上限） ====================

    private float[] satSpinDeg = new float[16];
    private float[] satHover = new float[16];
    private float[] satLockJolt = new float[16];
    private int lastHoveredSat = -1;

    private void ensureSatCapacity(int needed) {
        if (needed <= satSpinDeg.length) return;
        int next = Math.max(needed, satSpinDeg.length * 2);
        satSpinDeg = Arrays.copyOf(satSpinDeg, next);
        satHover = Arrays.copyOf(satHover, next);
        satLockJolt = Arrays.copyOf(satLockJolt, next);
    }

    // ==================== 12 点表冠、9 点三问、8 点止秒、手拨指针与刹车 ====================

    private float crownPress;
    private float crownGlow;
    private boolean crownHolding;
    private double crownLastY;
    private float crownDragTravel;
    private float crownRubAccum;
    private float windingReserve;
    private float powerReserveNeedle;
    private float windingWaveProgress = 1.0F;
    private float windingWaveAlpha;

    private boolean repeaterDragging;
    private double repeaterStartY;
    private float repeaterSlide;
    private float hammerHighSwing;
    private float hammerLowSwing;
    private float gongRingAlpha;
    private float gongRingPhase;
    private final float[] strikePitchQ = new float[12];
    private final boolean[] strikeHighQ = new boolean[12];
    private final float[] strikeDelayQ = new float[12];
    private int strikeHead;
    private int strikeTail;
    private float strikeCountdown;
    private long lastMidnightChimeMs;
    private long lastAutoChimeMs;

    private boolean overclockHolding;
    private float overclockBlend;
    private boolean timeFrozen;
    private float freezeBlend;
    private float hackingLeverAnim;
    private float freezeWaveProgress = 1.0F;
    private float freezeWaveAlpha;
    private float watchTremor;

    private boolean handDragging;
    private boolean handDragHour;
    private float handDragLastAngleDeg;
    private float handRatchetAccum;
    private float handManualOffsetMin;
    private float handReturnVel;

    private int brakedGearIndex = -1;
    private float brakeTension;
    private float brakeSparkAccum;

    private float fobAngleDeg;
    private float fobVel;

    // ==================== 零 GC 星尘与电弧微粒池 ====================

    public static final int MAX_SPARKS = 64;
    public final float[] sparkX = new float[MAX_SPARKS];
    public final float[] sparkY = new float[MAX_SPARKS];
    public final float[] sparkVx = new float[MAX_SPARKS];
    public final float[] sparkVy = new float[MAX_SPARKS];
    public final float[] sparkAge = new float[MAX_SPARKS];
    public final float[] sparkLife = new float[MAX_SPARKS];
    public final int[] sparkColor = new int[MAX_SPARKS];
    private int sparkCursor;

    private int rng = 0x19241223;

    public void onOpen(boolean motion, HorologySoundSink sounds) {
        resetInteraction();
        if (motion) {
            lidOpen = 0.0F;
            lidVel = 0.0F;
            previousTab = -1;
            carrierSwapProgress = 0.0F;
            carrierSwapDir = 1;
            gearExtraVel += 130.0F;
            if (sounds != null) {
                sounds.onLidSnap(true);
            }
        } else {
            lidOpen = 1.0F;
            lidVel = 0.0F;
            carrierSwapProgress = 1.0F;
        }
    }

    public void resetInteraction() {
        bezelDragging = false;
        overclockHolding = false;
        crownHolding = false;
        repeaterDragging = false;
        handDragging = false;
        ringDragging = false;
        brakedGearIndex = -1;
        brakeTension = 0.0F;
        lastHoveredSat = -1;
    }

    public void update(float dt, boolean participating, float readyRatio,
                       int currentItemCount, int hoveredSat, boolean[] lockedFlags,
                       boolean hasAimTarget, float aimClockDeg,
                       float watchCx, float watchCy, float watchR,
                       boolean motion, HorologySoundSink sounds) {
        float safeDt = Mth.clamp(dt, 0.001F, 0.05F);

        // 1. 开屏弹簧掀盖 & 行星支架换挡进度 & 变速拨叉滑位
        if (motion) {
            float lidAcc = 260.0F * (1.0F - lidOpen) - 21.0F * lidVel;
            lidVel += lidAcc * safeDt;
            lidOpen = Mth.clamp(lidOpen + lidVel * safeDt, 0.0F, 1.06F);
        } else {
            lidOpen = 1.0F;
            lidVel = 0.0F;
        }
        if (carrierSwapProgress < 1.0F) {
            carrierSwapProgress = motion ? Math.min(1.0F, carrierSwapProgress + safeDt / 0.34F) : 1.0F;
            if (carrierSwapProgress >= 1.0F) {
                previousTab = -1;
            }
        }
        tabSliderPos = motion ? SRETheme.approach(tabSliderPos, activeTab, safeDt, 16.0F) : activeTab;

        // 2. 无限行星齿环平滑滚动
        float maxScroll = Math.max(0.0F, currentItemCount - MAX_VISIBLE_GEARS);
        ringScrollTarget = Mth.clamp(ringScrollTarget, 0.0F, maxScroll);
        float prevScroll = ringScroll;
        ringScroll = motion ? SRETheme.approach(ringScroll, ringScrollTarget, safeDt, 14.0F) : ringScrollTarget;
        float scrollDelta = ringScroll - prevScroll;
        if (Math.abs(scrollDelta) > 0.0005F) {
            externalDriveDeltaDeg += scrollDelta * 36.0F;
        }

        // 3. 表冠回弹、动储指针、表链单摆、震颤
        if (!crownHolding) {
            crownPress = motion ? SRETheme.approach(crownPress, 0.0F, safeDt, 14.0F) : 0.0F;
        }
        windingReserve = Math.max(0.0F, windingReserve - safeDt * 0.035F);
        float targetCrownGlow = participating ? (0.85F + windingReserve * 0.15F) : (0.20F + windingReserve * 0.45F);
        crownGlow = motion ? SRETheme.approach(crownGlow, targetCrownGlow, safeDt, 7.0F) : targetCrownGlow;
        float targetReserve = Mth.clamp(readyRatio * 0.85F + windingReserve * 0.35F + overclockBlend * 0.35F, 0.0F, 1.0F);
        powerReserveNeedle = motion ? SRETheme.approach(powerReserveNeedle, targetReserve, safeDt, 8.5F) : targetReserve;
        if (windingWaveProgress < 1.0F) {
            windingWaveProgress = Math.min(1.0F, windingWaveProgress + safeDt / 0.62F);
            windingWaveAlpha = (1.0F - windingWaveProgress) * (1.0F - windingWaveProgress);
        } else {
            windingWaveAlpha = 0.0F;
        }
        if (watchTremor > 0.0F) {
            watchTremor = Math.max(0.0F, watchTremor - safeDt * 4.5F);
        }
        if (motion) {
            float fobAcc = -95.0F * fobAngleDeg - 4.4F * fobVel;
            fobVel += fobAcc * safeDt;
            fobAngleDeg += fobVel * safeDt;
        } else {
            fobAngleDeg = 0.0F;
            fobVel = 0.0F;
        }

        // 4. 三问滑栓、音锤与音簧驻波
        if (!repeaterDragging) {
            float returnSpeed = hasQueuedStrikes() ? 1.8F : 8.5F;
            repeaterSlide = motion ? SRETheme.approach(repeaterSlide, 0.0F, safeDt, returnSpeed) : 0.0F;
        }
        hammerHighSwing = motion ? SRETheme.approach(hammerHighSwing, 0.0F, safeDt, 16.0F) : 0.0F;
        hammerLowSwing = motion ? SRETheme.approach(hammerLowSwing, 0.0F, safeDt, 16.0F) : 0.0F;
        if (gongRingAlpha > 0.005F) {
            gongRingAlpha = Math.max(0.0F, gongRingAlpha - safeDt * 1.45F);
            gongRingPhase += safeDt * 24.0F;
        } else {
            gongRingAlpha = 0.0F;
        }
        stepStrikeQueue(safeDt, watchCx, watchCy, watchR, sounds);

        // 5. 超频与 8 点止秒拨片
        overclockBlend = motion
                ? SRETheme.approach(overclockBlend, overclockHolding && !timeFrozen ? 1.0F : 0.0F, safeDt, 9.0F)
                : (overclockHolding && !timeFrozen ? 1.0F : 0.0F);
        freezeBlend = motion ? SRETheme.approach(freezeBlend, timeFrozen ? 1.0F : 0.0F, safeDt, 11.0F)
                : (timeFrozen ? 1.0F : 0.0F);
        hackingLeverAnim = motion ? SRETheme.approach(hackingLeverAnim, timeFrozen ? 1.0F : 0.0F, safeDt, 15.0F)
                : (timeFrozen ? 1.0F : 0.0F);
        if (freezeWaveProgress < 1.0F) {
            freezeWaveProgress = Math.min(1.0F, freezeWaveProgress + safeDt / 0.55F);
            freezeWaveAlpha = (1.0F - freezeWaveProgress) * (1.0F - freezeWaveProgress);
        } else {
            freezeWaveAlpha = 0.0F;
        }

        // 6. 手拨指针松手后的飞返归零弹簧（时停时保持停在手拨时刻）
        float frameDriveDelta = externalDriveDeltaDeg;
        externalDriveDeltaDeg = 0.0F;
        if (!handDragging && !timeFrozen && Math.abs(handManualOffsetMin) > 0.02F) {
            if (motion) {
                float acc = -62.0F * handManualOffsetMin - 11.0F * handReturnVel;
                handReturnVel += acc * safeDt;
                float prev = handManualOffsetMin;
                handManualOffsetMin += handReturnVel * safeDt;
                float returnDrive = (handManualOffsetMin - prev) * 4.5F;
                gearDriveDeg = (gearDriveDeg + returnDrive) % 36000.0F;
                frameDriveDelta += returnDrive;
                if (Math.abs(handManualOffsetMin) < 0.05F && Math.abs(handReturnVel) < 0.5F) {
                    handManualOffsetMin = 0.0F;
                    handReturnVel = 0.0F;
                }
            } else {
                handManualOffsetMin = 0.0F;
                handReturnVel = 0.0F;
            }
        }

        // 7. 手指按停表芯齿轮刹车
        float brakeSlowFactor = 1.0F;
        if (brakedGearIndex >= 0 && !timeFrozen) {
            brakeTension = Math.min(1.0F, brakeTension + safeDt * 0.92F);
            brakeSlowFactor = Math.max(0.03F, 1.0F - brakeTension * 0.97F);
            watchTremor = Math.max(watchTremor, 0.14F + brakeTension * 0.42F);
            brakeSparkAccum += safeDt * (5.5F + brakeTension * 10.0F);
            if (brakeSparkAccum >= 1.0F) {
                brakeSparkAccum -= 1.0F;
                float[] gPos = GEAR_LAYOUT[brakedGearIndex];
                float gx = watchCx + gPos[0] * watchR;
                float gy = watchCy + gPos[1] * watchR;
                float a = nextFloat() * Mth.TWO_PI;
                float edgeR = gPos[2] * watchR * 0.92F;
                spawnSpark(gx + Mth.cos(a) * edgeR, gy + Mth.sin(a) * edgeR,
                        -Mth.sin(a) * (40.0F + brakeTension * 65.0F),
                        Mth.cos(a) * (40.0F + brakeTension * 65.0F),
                        0.24F + nextFloat() * 0.22F, brakeTension > 0.65F ? 0xFFFFB266 : SRETheme.GILT);
                if (sounds != null && nextFloat() < 0.45F) {
                    sounds.onGearBrakeTick(brakeTension);
                }
            }
        }

        // 8. 主轮系走时与超频
        float runFactor = (1.0F - freezeBlend) * brakeSlowFactor;
        if (motion && runFactor > 0.01F && !handDragging) {
            float windBoost = 1.0F + windingReserve * 0.75F;
            float baseDegPerSec = (participating ? 18.0F : 7.5F) * windBoost * (1.0F + overclockBlend * 13.5F);
            if (overclockHolding && !timeFrozen) {
                gearExtraVel = SRETheme.approach(gearExtraVel, 260.0F, safeDt, 6.0F);
            } else {
                gearExtraVel *= (1.0F - Math.min(0.92F, safeDt * 3.8F));
            }
            float stepDeg = (baseDegPerSec + gearExtraVel) * safeDt * runFactor;
            gearDriveDeg = (gearDriveDeg + stepDeg) % 36000.0F;
            frameDriveDelta += stepDeg;
            tourbillonDeg = (tourbillonDeg + (14.0F + overclockBlend * 220.0F + Math.abs(gearExtraVel) * 0.45F)
                    * safeDt * runFactor) % 360.0F;

            float tickHz = (participating ? 4.0F : 2.0F) * windBoost * (1.0F + overclockBlend * 3.2F);
            escapeStepAccum += safeDt * tickHz * runFactor;
            if (escapeStepAccum >= 1.0F) {
                int jumps = (int) escapeStepAccum;
                escapeStepAccum -= jumps;
                escapeAngleDeg = (escapeAngleDeg + jumps * 6.0F) % 360.0F;
                if (overclockBlend > 0.25F && sounds != null) {
                    sounds.onEscapementTick(1.15F + overclockBlend * 0.55F);
                }
            }

            if (overclockBlend > 0.15F && nextFloat() < 0.80F) {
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

        // 9. 右侧所有行星功能齿轮统一咬合传动（悬停离合刹停 / 无权限销钉物理锁死 / 止秒同步凝固！）
        if (hoveredSat != lastHoveredSat) {
            lastHoveredSat = hoveredSat;
            if (hoveredSat >= 0) {
                gearExtraVel += 28.0F;
                if (sounds != null) {
                    sounds.onSatelliteClutchTick();
                }
            }
        }
        int tracked = Math.max(currentItemCount, 8);
        ensureSatCapacity(tracked);
        for (int i = 0; i < tracked; i++) {
            float targetHov = (i == hoveredSat) ? 1.0F : 0.0F;
            satHover[i] = motion ? SRETheme.approach(satHover[i], targetHov, safeDt, 15.0F) : targetHov;
            if (satLockJolt[i] > 0.0F) {
                satLockJolt[i] = Math.max(0.0F, satLockJolt[i] - safeDt * 3.6F);
            }
            boolean locked = lockedFlags != null && i < lockedFlags.length && lockedFlags[i];
            if (!locked && Math.abs(frameDriveDelta) > 0.0001F) {
                // 偶数内圈齿轮与主表反向啮合，奇数外圈齿轮与内圈反向（即与主表同向）啮合！
                float dir = (i % 2 == 0) ? -1.38F : 1.54F;
                // 悬停该齿轮时，离合棘爪将其优雅刹停（保留 4% 微动防死板）
                float clutch = 1.0F - satHover[i] * 0.96F;
                satSpinDeg[i] = (satSpinDeg[i] + frameDriveDelta * dir * clutch) % 36000.0F;
            }
        }

        // 10. 烤蓝钢双追针（Rattrapante）：二阶弹簧实时瞄准当前悬停的行星齿轮，离焦优雅合拢回主分针
        float targetRatDeg = hasAimTarget ? aimClockDeg : minuteHandDeg();
        rattrapanteFocusBlend = motion
                ? SRETheme.approach(rattrapanteFocusBlend, hasAimTarget ? 1.0F : 0.0F, safeDt, 12.0F)
                : (hasAimTarget ? 1.0F : 0.0F);
        if (!rattrapanteInit || !motion) {
            rattrapanteDeg = targetRatDeg;
            rattrapanteVel = 0.0F;
            rattrapanteInit = true;
        } else {
            float diff = wrapDeg180(targetRatDeg - rattrapanteDeg);
            float acc = 310.0F * diff - 23.0F * rattrapanteVel;
            rattrapanteVel += acc * safeDt;
            rattrapanteDeg = (rattrapanteDeg + rattrapanteVel * safeDt) % 360.0F;
        }

        // 11. 推进星尘火花池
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

    // ==================== 动态分类变速箱换挡 & 无限齿环滚动 ====================

    public void selectTab(int index, int groupCount, HorologySoundSink sounds) {
        int clamped = Mth.clamp(index, 0, Math.max(0, groupCount - 1));
        if (clamped == activeTab) return;
        previousTab = activeTab;
        carrierSwapDir = clamped > activeTab ? 1 : -1;
        activeTab = clamped;
        carrierSwapProgress = 0.0F;
        ringScroll = 0.0F;
        ringScrollTarget = 0.0F;
        ringScrollLastSoundSlot = 0.0F;
        Arrays.fill(satHover, 0.0F);
        gearExtraVel += carrierSwapDir * 175.0F;
        if (sounds != null) {
            sounds.onDetentClick(activeTab);
        }
    }

    public void cycleTab(int step, int groupCount, HorologySoundSink sounds) {
        if (groupCount <= 1) return;
        int next = Math.floorMod(activeTab + step, groupCount);
        previousTab = activeTab;
        carrierSwapDir = step >= 0 ? 1 : -1;
        activeTab = next;
        carrierSwapProgress = 0.0F;
        ringScroll = 0.0F;
        ringScrollTarget = 0.0F;
        ringScrollLastSoundSlot = 0.0F;
        Arrays.fill(satHover, 0.0F);
        gearExtraVel += carrierSwapDir * 175.0F;
        if (sounds != null) {
            sounds.onDetentClick(activeTab);
        }
    }

    /** 在右侧行星齿轨滚轮或点击箭扣步进滚动；若当前档位无需滚动返回 false 供外层回退切档。 */
    public boolean scrollRing(float deltaSlots, int itemCount, HorologySoundSink sounds) {
        float maxScroll = Math.max(0.0F, itemCount - MAX_VISIBLE_GEARS);
        if (maxScroll <= 0.01F) {
            return false;
        }
        float next = Mth.clamp(ringScrollTarget + deltaSlots, 0.0F, maxScroll);
        if (Math.abs(next - ringScrollTarget) < 0.001F) {
            return true;
        }
        ringScrollTarget = next;
        if (Math.abs(ringScrollTarget - ringScrollLastSoundSlot) >= 0.45F) {
            ringScrollLastSoundSlot = ringScrollTarget;
            if (sounds != null) {
                sounds.onRingScrollClick();
            }
        }
        return true;
    }

    public void beginRingDrag(double mouseY) {
        ringDragging = true;
        ringDragLastY = mouseY;
    }

    public void dragRing(double mouseY, float pixelsPerSlot, int itemCount, HorologySoundSink sounds) {
        if (!ringDragging) return;
        float dy = (float) (ringDragLastY - mouseY);
        ringDragLastY = mouseY;
        scrollRing(dy / Math.max(24.0F, pixelsPerSlot), itemCount, sounds);
    }

    public void endRingDrag() {
        ringDragging = false;
    }

    public void beginBezelDrag(float watchCx, float watchCy, double mouseX, double mouseY) {
        bezelDragging = true;
        bezelDragLastAngleDeg = (float) Math.toDegrees(Math.atan2(mouseY - watchCy, mouseX - watchCx));
        bezelAccumDeg = 0.0F;
    }

    public void dragBezel(float watchCx, float watchCy, double mouseX, double mouseY,
                          int groupCount, HorologySoundSink sounds) {
        if (!bezelDragging) return;
        float cur = (float) Math.toDegrees(Math.atan2(mouseY - watchCy, mouseX - watchCx));
        float d = wrapDeg180(cur - bezelDragLastAngleDeg);
        bezelDragLastAngleDeg = cur;
        gearDriveDeg = (gearDriveDeg + d * 2.4F) % 36000.0F;
        externalDriveDeltaDeg += d * 2.4F;
        tourbillonDeg = (tourbillonDeg + d * 1.1F) % 360.0F;
        bezelAccumDeg += d;
        if (Math.abs(bezelAccumDeg) >= 26.0F) {
            int step = bezelAccumDeg > 0.0F ? 1 : -1;
            bezelAccumDeg = 0.0F;
            cycleTab(step, groupCount, sounds);
        }
    }

    public void endBezelDrag() {
        bezelDragging = false;
    }

    // ==================== 12 点表冠、9 点三问、8 点止秒、手拨指针与刹车 ====================

    public void beginCrownHold(double mouseY) {
        crownHolding = true;
        crownLastY = mouseY;
        crownDragTravel = 0.0F;
        crownRubAccum = 0.0F;
        crownPress = 1.0F;
    }

    public void dragCrown(double mouseY, float crownCx, float crownCy, HorologySoundSink sounds) {
        if (!crownHolding) return;
        float dy = (float) Math.abs(mouseY - crownLastY);
        crownLastY = mouseY;
        crownDragTravel += dy;
        crownRubAccum += dy;
        crownPress = 0.55F + 0.45F * Mth.sin(crownDragTravel * 0.45F);
        if (crownRubAccum >= 8.0F) {
            crownRubAccum -= 8.0F;
            boolean wasFull = windingReserve >= 0.99F;
            windingReserve = Math.min(1.0F, windingReserve + 0.14F);
            gearExtraVel += 55.0F;
            watchTremor = Math.max(watchTremor, 0.35F);
            burstSparks(crownCx, crownCy, 4, SRETheme.GILT);
            if (sounds != null) {
                sounds.onWindingClick(windingReserve);
            }
            if (!wasFull && windingReserve >= 0.99F) {
                windingWaveProgress = 0.0F;
                windingWaveAlpha = 1.0F;
                burstSparks(crownCx, crownCy, 18, 0xFFFFF2B8);
                if (sounds != null) {
                    sounds.onFullWindChime();
                }
            }
        }
    }

    public boolean endCrownHold() {
        boolean wasClick = crownHolding && crownDragTravel < 10.0F;
        crownHolding = false;
        crownDragTravel = 0.0F;
        return wasClick;
    }

    public void beginRepeaterSlide(double mouseY) {
        repeaterDragging = true;
        repeaterStartY = mouseY;
        repeaterSlide = Math.max(repeaterSlide, 0.16F);
    }

    public void dragRepeaterSlide(double mouseY, float maxTravelPx) {
        if (!repeaterDragging) return;
        float dist = (float) (mouseY - repeaterStartY);
        repeaterSlide = Mth.clamp(0.16F + dist / Math.max(16.0F, maxTravelPx), 0.0F, 1.0F);
    }

    public void endRepeaterSlide(int readyCount, int minPlayers, HorologySoundSink sounds) {
        if (!repeaterDragging) return;
        repeaterDragging = false;
        if (repeaterSlide < 0.25F) {
            repeaterSlide = 0.92F;
        }
        if (repeaterSlide >= 0.45F) {
            triggerMinuteRepeater(readyCount, minPlayers);
            if (sounds != null) {
                sounds.onDetentClick(0);
            }
        }
    }

    public void triggerMinuteRepeater(int readyCount, int minPlayers) {
        clearStrikes();
        int hour = LocalTime.now().getHour() % 12;
        if (hour == 0) hour = 12;
        int lowCount = Mth.clamp((hour - 1) / 4 + 1, 1, 3);
        int highCount = Mth.clamp(Math.max(1, readyCount), 1, 3);
        for (int i = 0; i < lowCount; i++) {
            enqueueStrike(false, 0.78F, i == 0 ? 0.04F : 0.28F);
        }
        float highBase = readyCount >= Math.max(1, minPlayers) ? 1.48F : 1.24F;
        for (int i = 0; i < highCount; i++) {
            enqueueStrike(true, highBase + i * 0.07F, i == 0 ? 0.36F : 0.22F);
        }
    }

    public void triggerMidnightChime(float watchCx, float watchCy) {
        long now = System.currentTimeMillis();
        if (now - lastMidnightChimeMs < 4000L) return;
        lastMidnightChimeMs = now;
        clearStrikes();
        enqueueStrike(true, 1.335F, 0.04F);
        enqueueStrike(true, 1.059F, 0.30F);
        enqueueStrike(false, 1.189F, 0.30F);
        enqueueStrike(false, 0.794F, 0.32F);
        enqueueStrike(true, 1.587F, 0.42F);
        windingWaveProgress = 0.0F;
        windingWaveAlpha = 1.0F;
        burstSparks(watchCx, watchCy, 24, 0xFFFFF4C2);
    }

    public void triggerSoftReminderChime() {
        long now = System.currentTimeMillis();
        if (hasQueuedStrikes() || now - lastAutoChimeMs < 8000L) return;
        lastAutoChimeMs = now;
        enqueueStrike(true, 1.414F, 0.08F);
    }

    private void clearStrikes() {
        strikeHead = 0;
        strikeTail = 0;
        strikeCountdown = 0.0F;
    }

    private void enqueueStrike(boolean highHammer, float pitch, float delaySec) {
        int nextTail = (strikeTail + 1) % strikePitchQ.length;
        if (nextTail == strikeHead) return;
        strikeHighQ[strikeTail] = highHammer;
        strikePitchQ[strikeTail] = pitch;
        strikeDelayQ[strikeTail] = delaySec;
        if (strikeHead == strikeTail) {
            strikeCountdown = delaySec;
        }
        strikeTail = nextTail;
    }

    private boolean hasQueuedStrikes() {
        return strikeHead != strikeTail;
    }

    private void stepStrikeQueue(float dt, float watchCx, float watchCy, float watchR, HorologySoundSink sounds) {
        if (!hasQueuedStrikes()) return;
        strikeCountdown -= dt;
        if (strikeCountdown > 0.0F) return;

        boolean high = strikeHighQ[strikeHead];
        float pitch = strikePitchQ[strikeHead];
        strikeHead = (strikeHead + 1) % strikePitchQ.length;
        if (hasQueuedStrikes()) {
            strikeCountdown = strikeDelayQ[strikeHead];
        }
        if (high) hammerHighSwing = 1.0F;
        else hammerLowSwing = 1.0F;
        gongRingAlpha = 1.0F;
        gongRingPhase = 0.0F;
        watchTremor = Math.max(watchTremor, 0.30F);
        float strikeAng = (high ? -142.0F : 142.0F) * Mth.DEG_TO_RAD;
        burstSparks(watchCx + Mth.cos(strikeAng) * watchR * 0.78F,
                watchCy + Mth.sin(strikeAng) * watchR * 0.78F,
                8, high ? 0xFFFFF2B8 : 0xFF9CD4FF);
        if (sounds != null) {
            sounds.onRepeaterStrike(high, pitch);
        }
    }

    public void toggleChronostasis(float watchCx, float watchCy, HorologySoundSink sounds) {
        timeFrozen = !timeFrozen;
        freezeWaveProgress = 0.0F;
        freezeWaveAlpha = 1.0F;
        watchTremor = 0.92F;
        if (!timeFrozen) {
            gearExtraVel += 125.0F;
        }
        burstSparks(watchCx, watchCy, 22, timeFrozen ? 0xFF9CD4FF : SRETheme.GILT);
        if (sounds != null) {
            sounds.onChronostasisToggle(timeFrozen);
        }
    }

    public void beginHandDrag(boolean isHourHand, float watchCx, float watchCy, double mouseX, double mouseY) {
        handDragging = true;
        handDragHour = isHourHand;
        handDragLastAngleDeg = (float) Math.toDegrees(Math.atan2(mouseY - watchCy, mouseX - watchCx));
        handRatchetAccum = 0.0F;
        handReturnVel = 0.0F;
    }

    public void dragHand(float watchCx, float watchCy, double mouseX, double mouseY, HorologySoundSink sounds) {
        if (!handDragging) return;
        float cur = (float) Math.toDegrees(Math.atan2(mouseY - watchCy, mouseX - watchCx));
        float d = wrapDeg180(cur - handDragLastAngleDeg);
        handDragLastAngleDeg = cur;

        float deltaMin = handDragHour ? (d * 2.0F) : (d / 6.0F);
        handManualOffsetMin = Mth.clamp(handManualOffsetMin + deltaMin, -720.0F, 720.0F);
        float drive = d * 1.45F;
        gearDriveDeg = (gearDriveDeg + drive) % 36000.0F;
        externalDriveDeltaDeg += drive;
        tourbillonDeg = (tourbillonDeg + d * 0.65F) % 360.0F;

        handRatchetAccum += d;
        if (Math.abs(handRatchetAccum) >= 18.0F) {
            boolean forward = handRatchetAccum > 0.0F;
            handRatchetAccum = 0.0F;
            if (sounds != null) {
                sounds.onHandRatchet(forward);
            }
        }

        float hMod = Math.abs(wrapDeg180(hourHandDeg()));
        float mMod = Math.abs(wrapDeg180(minuteHandDeg()));
        if (hMod <= 8.0F && mMod <= 8.0F) {
            triggerMidnightChime(watchCx, watchCy);
        }
    }

    public void endHandDrag() {
        handDragging = false;
    }

    public void beginGearBrake(int gearIndex) {
        brakedGearIndex = Mth.clamp(gearIndex, 0, GEAR_LAYOUT.length - 1);
        brakeTension = Math.max(brakeTension, 0.10F);
        brakeSparkAccum = 0.0F;
    }

    public void endGearBrake(float watchCx, float watchCy, float watchR, HorologySoundSink sounds) {
        if (brakedGearIndex < 0) return;
        int idx = brakedGearIndex;
        float tension = brakeTension;
        brakedGearIndex = -1;
        brakeTension = 0.0F;
        if (tension > 0.14F && !timeFrozen) {
            gearExtraVel += tension * 430.0F;
            watchTremor = Math.max(watchTremor, 0.65F * tension);
            float[] gPos = GEAR_LAYOUT[idx];
            burstSparks(watchCx + gPos[0] * watchR, watchCy + gPos[1] * watchR,
                    Math.round(8 + tension * 12), SRETheme.GILT);
            if (sounds != null) {
                sounds.onGearBrakeRelease(tension);
            }
        }
    }

    public void setOverclockHolding(boolean holding) {
        this.overclockHolding = holding;
    }

    public void impulseFob(float angularVel) {
        if (Math.abs(fobVel) < 42.0F) {
            fobVel += angularVel;
        }
    }

    public void triggerLockedSatelliteJolt(int satIndex, float x, float y) {
        watchTremor = 0.85F;
        if (satIndex >= 0) {
            ensureSatCapacity(satIndex + 1);
            satLockJolt[satIndex] = 1.0F;
        }
        burstSparks(x, y, 12, SRETheme.SIGNAL);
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

    // ==================== 角度与状态访问器 ====================

    public float gearMainDeg() { return gearDriveDeg; }
    public float gearSecondDeg() { return -gearDriveDeg * (24.0F / 18.0F) + 10.0F; }
    public float gearThirdDeg() { return gearDriveDeg * (24.0F / 12.0F) + 15.0F; }
    public float gearFourthDeg() { return -gearDriveDeg * (24.0F / 16.0F) + 7.0F; }
    public float gearEscapeDeg() { return escapeAngleDeg; }
    public float tourbillonDeg() { return tourbillonDeg; }

    public float hourHandDeg() {
        LocalTime now = LocalTime.now();
        float totalMin = (now.getHour() % 12) * 60.0F + now.getMinute() + now.getSecond() / 60.0F + handManualOffsetMin;
        return totalMin * 0.5F + (overclockBlend > 0.01F ? gearDriveDeg * 0.02F : 0.0F);
    }

    public float minuteHandDeg() {
        LocalTime now = LocalTime.now();
        float totalMin = now.getMinute() + now.getSecond() / 60.0F + handManualOffsetMin;
        return totalMin * 6.0F + (overclockBlend > 0.01F ? gearDriveDeg * 0.24F : 0.0F);
    }

    public float secondHandDeg() {
        return (escapeAngleDeg + gearDriveDeg * 0.45F) % 360.0F;
    }

    public float rattrapanteDeg() { return rattrapanteDeg; }
    public float rattrapanteFocusBlend() { return rattrapanteFocusBlend; }

    public float moonphaseDeg() {
        LocalTime now = LocalTime.now();
        float dayFrac = (now.getHour() * 60.0F + now.getMinute() + handManualOffsetMin) / 1440.0F;
        return (dayFrac * 180.0F) % 360.0F;
    }

    public float currentRpm() {
        if (timeFrozen) return 0.0F;
        float slow = brakedGearIndex >= 0 ? Math.max(0.03F, 1.0F - brakeTension * 0.97F) : 1.0F;
        return (3.0F + overclockBlend * 42.0F + Math.abs(gearExtraVel) * 0.16F) * slow;
    }

    public float satSpinDeg(int i) { return (i >= 0 && i < satSpinDeg.length) ? satSpinDeg[i] : 0.0F; }
    public float satHover(int i) { return (i >= 0 && i < satHover.length) ? satHover[i] : 0.0F; }
    public float satLockJolt(int i) { return (i >= 0 && i < satLockJolt.length) ? satLockJolt[i] : 0.0F; }

    public float lidOpen() { return lidOpen; }
    public int activeTab() { return activeTab; }
    public int previousTab() { return previousTab; }
    public int carrierSwapDir() { return carrierSwapDir; }
    public float carrierSwapProgress() { return carrierSwapProgress; }
    public float tabSliderPos() { return tabSliderPos; }
    public float ringScroll() { return ringScroll; }
    public boolean isRingDragging() { return ringDragging; }
    public boolean isBezelDragging() { return bezelDragging; }
    public float crownPress() { return crownPress; }
    public float crownGlow() { return crownGlow; }
    public boolean isCrownHolding() { return crownHolding; }
    public float windingReserve() { return windingReserve; }
    public float powerReserveNeedle() { return powerReserveNeedle; }
    public float windingWaveProgress() { return windingWaveProgress; }
    public float windingWaveAlpha() { return windingWaveAlpha; }
    public boolean isRepeaterDragging() { return repeaterDragging; }
    public float repeaterSlide() { return repeaterSlide; }
    public float hammerHighSwing() { return hammerHighSwing; }
    public float hammerLowSwing() { return hammerLowSwing; }
    public float gongRingAlpha() { return gongRingAlpha; }
    public float gongRingPhase() { return gongRingPhase; }
    public boolean isOverclockHolding() { return overclockHolding; }
    public float overclockBlend() { return overclockBlend; }
    public boolean isTimeFrozen() { return timeFrozen; }
    public float freezeBlend() { return freezeBlend; }
    public float hackingLeverAnim() { return hackingLeverAnim; }
    public float freezeWaveProgress() { return freezeWaveProgress; }
    public float freezeWaveAlpha() { return freezeWaveAlpha; }
    public boolean isHandDragging() { return handDragging; }
    public boolean isHandDraggingHour() { return handDragHour; }
    public int brakedGearIndex() { return brakedGearIndex; }
    public float brakeTension() { return brakeTension; }
    public float fobAngleDeg() { return fobAngleDeg; }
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
