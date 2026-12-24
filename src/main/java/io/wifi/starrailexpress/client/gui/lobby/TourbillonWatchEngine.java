package io.wifi.starrailexpress.client.gui.lobby;

import io.wifi.starrailexpress.client.ui.SRETheme;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.util.Mth;

import java.time.LocalTime;
import java.util.Arrays;

/**
 * <b>午夜天文深井巨轮（Grand Horologium 2.5D）纯鼠标多景深机械物理引擎</b>。
 *
 * <p>
 * 驱动 6 层景深透视机芯、双轴悬浮陀飞轮、烤蓝钢双追针、2.5D 鼠标视差（含时停子弹时间增强视差）、
 * 右弧无限滚动齿条反向咬合、12 点表冠搓弦/参战、10:30 烤蓝钢止秒拨杆、1:30 报时推栓、
 * 手拨宝玑指针倒流与 12:00 午夜钟声彩蛋。
 * </p>
 */
@Environment(EnvType.CLIENT)
public final class TourbillonWatchEngine {

    /** 5 枚深井超大尺寸真齿比镂空齿轮的相对偏移 (dx/INNER_R, dy/INNER_R, diameter/INNER_R)。 */
    public static final float[][] DEEP_GEAR_LAYOUT = {
            {-0.34F, 0.20F, 0.84F},  // 0: 主发条大轮 36T 黄铜
            {-0.30F, -0.32F, 0.66F}, // 1: 二轮 24T 玫瑰金
            {0.31F, -0.30F, 0.52F},  // 2: 过轮 18T 黄铜
            {0.34F, 0.20F, 0.60F},   // 3: 秒轮 16T 烤蓝钢
            {0.00F, 0.48F, 0.48F}    // 4: 棘爪擒纵轮 15T 玫瑰金
    };

    /** 机芯音频回调。 */
    public interface HorologySoundSink {
        void onEscapementTick(float pitchScale);
        void onChronostasisToggle(boolean frozen);
        void onWindingClick(float reserveRatio);
        void onFullWindChime();
        void onRepeaterStrike(boolean highHammer, float pitch);
        void onHandRatchet(boolean forward);
        void onScrollRatchet();
        void onHoverDetent();
        void onLidSnap(boolean opening);
    }

    // ==================== 2.5D 鼠标视差弹簧（时停时切换子弹时间环视倍率） ====================

    private float yawDeg;
    private float pitchDeg;
    private float yawVel;
    private float pitchVel;

    // ==================== 右弧无限滚轮滚动（反向咬合驱动深井齿轮！） ====================

    private float rightScroll;
    private float rightScrollTarget;
    private float scrollSoundAccum;

    // ==================== 主轮系 & 双轴悬浮陀飞轮 ====================

    private float gearDriveDeg;
    private float gearExtraVel;
    private float escapeStepAccum;
    private float escapeAngleDeg;
    private float tourbillonOuterDeg;
    private float balanceOscPhase;
    private float balanceOscDeg;

    // ==================== 烤蓝钢双追针（Rattrapante） ====================

    private float rattrapanteDeg;
    private float rattrapanteVel;
    private boolean rattrapanteInit;
    private float rattrapanteFocusBlend;

    // ==================== 铭牌景深浮起 & OP 锁扣震颤（动态扩容无上限） ====================

    private float[] primaryHover = new float[8];
    private float[] secondaryHover = new float[24];
    private float[] secondaryLockJolt = new float[24];
    private String lastHoveredId = "";
    private float emblemReveal = 1.0F;

    private void ensureSecondaryCapacity(int needed) {
        if (needed <= secondaryHover.length) return;
        int next = Math.max(needed, secondaryHover.length * 2);
        secondaryHover = Arrays.copyOf(secondaryHover, next);
        secondaryLockJolt = Arrays.copyOf(secondaryLockJolt, next);
    }

    // ==================== 12 点表冠 / 10:30 止秒 / 1:30 报时 / 手拨指针 / 超频 ====================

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

    private float pusherPress;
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

    // ==================== 零 GC 屏幕星尘微粒池 ====================

    public static final int MAX_SPARKS = 72;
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
        rightScroll = 0.0F;
        rightScrollTarget = 0.0F;
        scrollSoundAccum = 0.0F;
        yawDeg = 0.0F;
        pitchDeg = 0.0F;
        yawVel = 0.0F;
        pitchVel = 0.0F;
        if (motion) {
            gearExtraVel = 220.0F;
            if (sounds != null) {
                sounds.onLidSnap(true);
            }
        }
    }

    public void resetInteraction() {
        overclockHolding = false;
        crownHolding = false;
        handDragging = false;
        lastHoveredId = "";
    }

    /** 进入子页推镜时注入机芯聚能狂旋速度！ */
    public void surgeForDetailEnter() {
        gearExtraVel += 720.0F;
    }

    /** 从子页返回主轮时注入归位回响脉冲（若子页发生实质变更则追加鎏金星环与钟鸣火花）。 */
    public void triggerReturnEcho(boolean stateChanged, float centerX, float centerY,
                                  int accentColor, boolean motion, HorologySoundSink sounds) {
        resetInteraction();
        if (!motion) {
            return;
        }
        gearExtraVel = stateChanged ? -260.0F : -120.0F;
        if (stateChanged) {
            windingWaveProgress = 0.0F;
            windingWaveAlpha = 0.92F;
            watchTremor = Math.max(watchTremor, 0.24F);
            burstSparks(centerX, centerY, 18, accentColor == 0 ? SRETheme.GILT : accentColor);
            if (sounds != null) {
                sounds.onWindingClick(0.95F);
            }
        } else if (sounds != null) {
            sounds.onHoverDetent();
        }
    }

    public void update(float dt, boolean participating, float readyRatio,
                       float mouseNormX, float mouseNormY,
                       float maxRightScroll,
                       int primaryCount, int hoveredPrimary,
                       int secondaryCount, int hoveredSecondary, String hoveredId,
                       boolean hasAimTarget, float aimClockDeg,
                       float centerScreenX, float centerScreenY, float wheelScreenR,
                       boolean detailSurging, boolean motion, HorologySoundSink sounds) {
        float safeDt = Mth.clamp(dt, 0.001F, 0.05F);

        // 1. 2.5D 鼠标视差二阶弹簧（开启 Chronostasis 时停时自动增强至子弹时间环视幅度！）
        float parallaxMult = 1.0F + freezeBlend * 0.52F;
        float targetYaw = motion ? Mth.clamp(mouseNormX, -1.0F, 1.0F) * 7.2F * parallaxMult : 0.0F;
        float targetPitch = motion ? -Mth.clamp(mouseNormY, -1.0F, 1.0F) * 5.8F * parallaxMult : 0.0F;
        if (motion) {
            float ay = 95.0F * (targetYaw - yawDeg) - 16.5F * yawVel;
            float ap = 95.0F * (targetPitch - pitchDeg) - 16.5F * pitchVel;
            yawVel += ay * safeDt;
            pitchVel += ap * safeDt;
            yawDeg += yawVel * safeDt;
            pitchDeg += pitchVel * safeDt;
        } else {
            yawDeg = 0.0F;
            pitchDeg = 0.0F;
        }

        // 2. 右弧无限滚动弹簧（滚轮每动一格同步反推中央 5 枚深井齿轮转动！）
        rightScrollTarget = Mth.clamp(rightScrollTarget, 0.0F, Math.max(0.0F, maxRightScroll));
        float prevScroll = rightScroll;
        rightScroll = motion ? SRETheme.approach(rightScroll, rightScrollTarget, safeDt, 15.0F) : rightScrollTarget;
        float scrollDelta = rightScroll - prevScroll;
        if (Math.abs(scrollDelta) > 0.05F) {
            float drive = scrollDelta * 0.24F;
            gearDriveDeg = (gearDriveDeg + drive) % 36000.0F;
            tourbillonOuterDeg = (tourbillonOuterDeg + drive * 0.55F) % 360.0F;
            scrollSoundAccum += Math.abs(scrollDelta);
            if (scrollSoundAccum >= 68.0F) {
                scrollSoundAccum = 0.0F;
                if (sounds != null) {
                    sounds.onScrollRatchet();
                }
            }
        }

        // 3. 悬停切换棘轮反馈 + 4 点活体子盘显化动画
        String safeId = hoveredId == null ? "" : hoveredId;
        if (!safeId.equals(lastHoveredId)) {
            lastHoveredId = safeId;
            emblemReveal = 0.0F;
            if (!safeId.isEmpty()) {
                gearExtraVel += 26.0F;
                if (sounds != null) {
                    sounds.onHoverDetent();
                }
            }
        }
        emblemReveal = motion ? Math.min(1.0F, emblemReveal + safeDt * 6.5F) : 1.0F;

        if (primaryCount > primaryHover.length) {
            primaryHover = Arrays.copyOf(primaryHover, primaryCount);
        }
        for (int i = 0; i < primaryCount; i++) {
            float t = (i == hoveredPrimary) ? 1.0F : 0.0F;
            primaryHover[i] = motion ? SRETheme.approach(primaryHover[i], t, safeDt, 16.0F) : t;
        }
        ensureSecondaryCapacity(Math.max(secondaryCount, 16));
        for (int i = 0; i < secondaryCount; i++) {
            float t = (i == hoveredSecondary) ? 1.0F : 0.0F;
            secondaryHover[i] = motion ? SRETheme.approach(secondaryHover[i], t, safeDt, 16.0F) : t;
            if (secondaryLockJolt[i] > 0.0F) {
                secondaryLockJolt[i] = Math.max(0.0F, secondaryLockJolt[i] - safeDt * 3.8F);
            }
        }

        // 4. 表冠、推栓、动储表、音簧与共鸣波
        if (!crownHolding) {
            crownPress = motion ? SRETheme.approach(crownPress, 0.0F, safeDt, 14.0F) : 0.0F;
        }
        pusherPress = motion ? SRETheme.approach(pusherPress, 0.0F, safeDt, 12.0F) : 0.0F;
        windingReserve = Math.max(0.0F, windingReserve - safeDt * 0.032F);
        float targetCrownGlow = participating ? (0.85F + windingReserve * 0.15F) : (0.22F + windingReserve * 0.45F);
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
        if (gongRingAlpha > 0.005F) {
            gongRingAlpha = Math.max(0.0F, gongRingAlpha - safeDt * 1.4F);
            gongRingPhase += safeDt * 24.0F;
        } else {
            gongRingAlpha = 0.0F;
        }
        stepStrikeQueue(safeDt, centerScreenX, centerScreenY, wheelScreenR, sounds);

        // 5. 超频与 10:30 止秒拨杆
        overclockBlend = motion
                ? SRETheme.approach(overclockBlend, (overclockHolding || detailSurging) && !timeFrozen ? 1.0F : 0.0F, safeDt, 9.5F)
                : ((overclockHolding || detailSurging) && !timeFrozen ? 1.0F : 0.0F);
        freezeBlend = motion ? SRETheme.approach(freezeBlend, timeFrozen ? 1.0F : 0.0F, safeDt, 11.0F)
                : (timeFrozen ? 1.0F : 0.0F);
        hackingLeverAnim = motion ? SRETheme.approach(hackingLeverAnim, timeFrozen ? 1.0F : 0.0F, safeDt, 15.0F)
                : (timeFrozen ? 1.0F : 0.0F);
        if (freezeWaveProgress < 1.0F) {
            freezeWaveProgress = Math.min(1.0F, freezeWaveProgress + safeDt / 0.56F);
            freezeWaveAlpha = (1.0F - freezeWaveProgress) * (1.0F - freezeWaveProgress);
        } else {
            freezeWaveAlpha = 0.0F;
        }

        // 6. 手拨指针松手后的飞返归零弹簧（时停时停留在手拨时刻）
        if (!handDragging && !timeFrozen && Math.abs(handManualOffsetMin) > 0.02F) {
            if (motion) {
                float acc = -62.0F * handManualOffsetMin - 11.0F * handReturnVel;
                handReturnVel += acc * safeDt;
                float prev = handManualOffsetMin;
                handManualOffsetMin += handReturnVel * safeDt;
                gearDriveDeg = (gearDriveDeg + (handManualOffsetMin - prev) * 4.5F) % 36000.0F;
                if (Math.abs(handManualOffsetMin) < 0.05F && Math.abs(handReturnVel) < 0.5F) {
                    handManualOffsetMin = 0.0F;
                    handReturnVel = 0.0F;
                }
            } else {
                handManualOffsetMin = 0.0F;
                handReturnVel = 0.0F;
            }
        }

        // 7. 深井 5 枚巨轮走时 & 双轴悬浮陀飞轮 4Hz 振荡
        float runFactor = 1.0F - freezeBlend;
        if (motion && runFactor > 0.01F && !handDragging) {
            float windBoost = 1.0F + windingReserve * 0.75F;
            float baseDegPerSec = (participating ? 16.0F : 6.5F) * windBoost * (1.0F + overclockBlend * 13.0F);
            if (overclockHolding && !timeFrozen) {
                gearExtraVel = SRETheme.approach(gearExtraVel, 260.0F, safeDt, 6.0F);
            } else {
                gearExtraVel *= (1.0F - Math.min(0.92F, safeDt * 3.6F));
            }
            float stepDeg = (baseDegPerSec + gearExtraVel) * safeDt * runFactor;
            gearDriveDeg = (gearDriveDeg + stepDeg) % 36000.0F;
            tourbillonOuterDeg = (tourbillonOuterDeg + (15.0F + overclockBlend * 240.0F + Math.abs(gearExtraVel) * 0.45F)
                    * safeDt * runFactor) % 360.0F;

            // 4Hz 真实摆轮正弦往复振荡（28,800 vph 瑞士高频机芯节奏！）
            float oscHz = (participating ? 4.0F : 2.2F) * (1.0F + overclockBlend * 2.5F);
            balanceOscPhase = (balanceOscPhase + safeDt * oscHz * Mth.TWO_PI * runFactor) % (Mth.TWO_PI * 100.0F);
            balanceOscDeg = Mth.sin(balanceOscPhase) * (132.0F + overclockBlend * 38.0F);

            escapeStepAccum += safeDt * oscHz * runFactor;
            if (escapeStepAccum >= 1.0F) {
                int jumps = (int) escapeStepAccum;
                escapeStepAccum -= jumps;
                escapeAngleDeg = (escapeAngleDeg + jumps * 6.0F) % 360.0F;
                if (overclockBlend > 0.25F && !detailSurging && sounds != null) {
                    sounds.onEscapementTick(1.15F + overclockBlend * 0.55F);
                }
            }

            if ((overclockBlend > 0.18F || detailSurging) && nextFloat() < 0.75F) {
                float a = nextFloat() * Mth.TWO_PI;
                float r = wheelScreenR * (0.18F + nextFloat() * 0.22F);
                float spd = 45.0F + nextFloat() * 110.0F;
                int col = nextFloat() < 0.45F ? 0xFF9CD4FF : SRETheme.GILT;
                spawnSpark(centerScreenX + Mth.cos(a) * r, centerScreenY + Mth.sin(a) * r,
                        Mth.cos(a) * spd - Mth.sin(a) * 55.0F,
                        Mth.sin(a) * spd + Mth.cos(a) * 55.0F,
                        0.32F + nextFloat() * 0.28F, col);
            }
        }

        // 8. 烤蓝钢双追针瞄准当前悬停铭牌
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
            float acc = 320.0F * diff - 23.0F * rattrapanteVel;
            rattrapanteVel += acc * safeDt;
            rattrapanteDeg = (rattrapanteDeg + rattrapanteVel * safeDt) % 360.0F;
        }

        // 9. 星尘火花池（时停时一并凝固在半空！）
        if (runFactor > 0.02F) {
            for (int i = 0; i < MAX_SPARKS; i++) {
                if (sparkLife[i] <= 0.0F) continue;
                sparkAge[i] += safeDt * runFactor;
                if (sparkAge[i] >= sparkLife[i]) {
                    sparkLife[i] = 0.0F;
                    continue;
                }
                sparkX[i] += sparkVx[i] * safeDt * runFactor;
                sparkY[i] += sparkVy[i] * safeDt * runFactor;
                sparkVx[i] *= (1.0F - Math.min(0.9F, safeDt * 2.5F));
                sparkVy[i] *= (1.0F - Math.min(0.9F, safeDt * 2.5F));
            }
        }
    }

    // ==================== 滚动 & 交互输入接口 ====================

    public void scrollRightMatrix(float deltaDesignPx, float maxScroll) {
        if (maxScroll <= 0.5F) return;
        rightScrollTarget = Mth.clamp(rightScrollTarget + deltaDesignPx, 0.0F, maxScroll);
    }

    public void beginCrownHold(double mouseY) {
        crownHolding = true;
        crownLastY = mouseY;
        crownDragTravel = 0.0F;
        crownRubAccum = 0.0F;
        crownPress = 1.0F;
    }

    public void dragCrown(double mouseY, float screenX, float screenY, HorologySoundSink sounds) {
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
            watchTremor = Math.max(watchTremor, 0.32F);
            burstSparks(screenX, screenY, 4, SRETheme.GILT);
            if (sounds != null) {
                sounds.onWindingClick(windingReserve);
            }
            if (!wasFull && windingReserve >= 0.99F) {
                windingWaveProgress = 0.0F;
                windingWaveAlpha = 1.0F;
                burstSparks(screenX, screenY, 18, 0xFFFFF2B8);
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

    /** 按下 1:30 报时推栓，奏响双音三问报时与音簧驻波。 */
    public void pressRepeaterPusher(int readyCount, int minPlayers, HorologySoundSink sounds) {
        pusherPress = 1.0F;
        clearStrikes();
        int hours = LocalTime.now().getHour() % 12;
        int lowCount = Mth.clamp(hours == 0 ? 4 : Math.min(4, hours), 1, 4);
        int highCount = Mth.clamp(Math.max(1, readyCount), 1, Math.min(4, Math.max(2, minPlayers)));
        for (int i = 0; i < lowCount; i++) {
            queueStrike(false, 0.84F, i == 0 ? 0.04F : 0.24F);
        }
        for (int i = 0; i < highCount; i++) {
            queueStrike(true, 1.32F + i * 0.07F, i == 0 ? 0.30F : 0.17F);
        }
        if (sounds != null) {
            sounds.onWindingClick(0.65F);
        }
    }

    public void triggerSoftReminderChime() {
        long now = System.currentTimeMillis();
        if (now - lastAutoChimeMs < 15000L || strikeHead != strikeTail) return;
        lastAutoChimeMs = now;
        queueStrike(true, 1.38F, 0.28F);
        queueStrike(false, 1.04F, 0.22F);
    }

    public void toggleChronostasis(float screenCx, float screenCy, HorologySoundSink sounds) {
        timeFrozen = !timeFrozen;
        freezeWaveProgress = 0.0F;
        freezeWaveAlpha = 1.0F;
        watchTremor = 0.45F;
        burstSparks(screenCx, screenCy, 22, timeFrozen ? 0xFF9CD4FF : SRETheme.GILT);
        if (sounds != null) {
            sounds.onChronostasisToggle(timeFrozen);
        }
    }

    public void beginHandDrag(boolean hourHand, float cx, float cy, double mx, double my) {
        handDragging = true;
        handDragHour = hourHand;
        handDragLastAngleDeg = (float) Math.toDegrees(Math.atan2(my - cy, mx - cx));
        handRatchetAccum = 0.0F;
        handReturnVel = 0.0F;
    }

    public void dragHand(float cx, float cy, double mx, double my, HorologySoundSink sounds) {
        if (!handDragging) return;
        float cur = (float) Math.toDegrees(Math.atan2(my - cy, mx - cx));
        float d = wrapDeg180(cur - handDragLastAngleDeg);
        handDragLastAngleDeg = cur;
        float deltaMin = handDragHour ? (d * 2.0F) : (d / 6.0F);
        handManualOffsetMin = Mth.clamp(handManualOffsetMin + deltaMin, -720.0F, 720.0F);
        gearDriveDeg = (gearDriveDeg + d * (handDragHour ? 5.2F : 1.6F)) % 36000.0F;
        tourbillonOuterDeg = (tourbillonOuterDeg + d * 0.9F) % 360.0F;
        handRatchetAccum += d;
        if (Math.abs(handRatchetAccum) >= 14.0F) {
            boolean forward = handRatchetAccum > 0.0F;
            handRatchetAccum = 0.0F;
            if (sounds != null) {
                sounds.onHandRatchet(forward);
            }
        }
        float hMod = Math.abs(wrapDeg180(hourHandDeg()));
        float mMod = Math.abs(wrapDeg180(minuteHandDeg()));
        long now = System.currentTimeMillis();
        if (hMod < 10.0F && mMod < 12.0F && now - lastMidnightChimeMs > 3200L) {
            lastMidnightChimeMs = now;
            triggerWestminsterMidnightChime();
            burstSparks(cx, cy, 26, 0xFFFFF2B8);
            windingWaveProgress = 0.0F;
            windingWaveAlpha = 1.0F;
        }
    }

    public void endHandDrag() {
        handDragging = false;
    }

    public void setOverclockHolding(boolean holding) {
        overclockHolding = holding;
    }

    public void triggerLockedJolt(int secIndex, float screenX, float screenY) {
        if (secIndex >= 0) {
            ensureSecondaryCapacity(secIndex + 1);
            secondaryLockJolt[secIndex] = 1.0F;
        }
        watchTremor = 0.32F;
        burstSparks(screenX, screenY, 12, SRETheme.EMBER);
    }

    public void burstSparks(float x, float y, int count, int color) {
        for (int i = 0; i < count; i++) {
            float a = nextFloat() * Mth.TWO_PI;
            float spd = 30.0F + nextFloat() * 115.0F;
            spawnSpark(x, y, Mth.cos(a) * spd, Mth.sin(a) * spd, 0.30F + nextFloat() * 0.36F, color);
        }
    }

    private void triggerWestminsterMidnightChime() {
        clearStrikes();
        queueStrike(true, 1.498F, 0.02F);
        queueStrike(true, 1.335F, 0.25F);
        queueStrike(true, 1.189F, 0.25F);
        queueStrike(false, 0.891F, 0.28F);
        queueStrike(false, 0.749F, 0.34F);
    }

    private void clearStrikes() {
        strikeHead = 0;
        strikeTail = 0;
        strikeCountdown = 0.0F;
    }

    private void queueStrike(boolean high, float pitch, float delay) {
        int nextTail = (strikeTail + 1) % strikePitchQ.length;
        if (nextTail == strikeHead) return;
        strikeHighQ[strikeTail] = high;
        strikePitchQ[strikeTail] = pitch;
        strikeDelayQ[strikeTail] = delay;
        if (strikeHead == strikeTail) {
            strikeCountdown = delay;
        }
        strikeTail = nextTail;
    }

    private void stepStrikeQueue(float dt, float cx, float cy, float r, HorologySoundSink sounds) {
        if (strikeHead == strikeTail) return;
        strikeCountdown -= dt;
        if (strikeCountdown <= 0.0F) {
            boolean high = strikeHighQ[strikeHead];
            float pitch = strikePitchQ[strikeHead];
            strikeHead = (strikeHead + 1) % strikePitchQ.length;
            if (strikeHead != strikeTail) {
                strikeCountdown = strikeDelayQ[strikeHead];
            }
            gongRingAlpha = 1.0F;
            gongRingPhase = 0.0F;
            watchTremor = Math.max(watchTremor, 0.22F);
            float ang = (high ? -45.0F : 45.0F) * Mth.DEG_TO_RAD;
            burstSparks(cx + Mth.cos(ang) * r * 0.72F, cy + Mth.sin(ang) * r * 0.72F,
                    7, high ? 0xFFB8E2FF : 0xFFFFEAB0);
            if (sounds != null) {
                sounds.onRepeaterStrike(high, pitch);
            }
        }
    }

    private void spawnSpark(float x, float y, float vx, float vy, float life, int color) {
        int i = sparkCursor;
        sparkCursor = (sparkCursor + 1) % MAX_SPARKS;
        sparkX[i] = x;
        sparkY[i] = y;
        sparkVx[i] = vx;
        sparkVy[i] = vy;
        sparkAge[i] = 0.0F;
        sparkLife[i] = life;
        sparkColor[i] = color;
    }

    // ==================== 角度与状态查询 ====================

    public float yawDeg() { return yawDeg; }
    public float pitchDeg() { return pitchDeg; }
    public float rightScroll() { return rightScroll; }
    public float rightScrollTarget() { return rightScrollTarget; }
    public float emblemReveal() { return emblemReveal; }

    public float primaryHover(int i) {
        return (i >= 0 && i < primaryHover.length) ? primaryHover[i] : 0.0F;
    }

    public float secondaryHover(int i) {
        return (i >= 0 && i < secondaryHover.length) ? secondaryHover[i] : 0.0F;
    }

    public float secondaryLockJolt(int i) {
        return (i >= 0 && i < secondaryLockJolt.length) ? secondaryLockJolt[i] : 0.0F;
    }

    public float gearMainDeg() { return gearDriveDeg; }
    public float gearSecondDeg() { return -gearDriveDeg * (36.0F / 24.0F) + 12.0F; }
    public float gearThirdDeg() { return gearDriveDeg * (36.0F / 18.0F) + 21.0F; }
    public float gearFourthDeg() { return -gearDriveDeg * (36.0F / 16.0F) + 7.0F; }
    public float gearEscapeDeg() { return escapeAngleDeg; }
    public float tourbillonOuterDeg() { return tourbillonOuterDeg; }
    public float tourbillonBalanceDeg() { return balanceOscDeg; }

    public float hourHandDeg() {
        LocalTime now = LocalTime.now();
        float totalMin = (now.getHour() % 12) * 60.0F + now.getMinute() + handManualOffsetMin;
        return ((totalMin / 60.0F) * 30.0F + overclockBlend * gearDriveDeg * 0.04F) % 360.0F;
    }

    public float minuteHandDeg() {
        LocalTime now = LocalTime.now();
        float totalMin = now.getMinute() + now.getSecond() / 60.0F + handManualOffsetMin;
        return (totalMin * 6.0F + overclockBlend * gearDriveDeg * 0.25F) % 360.0F;
    }

    public float secondHandDeg() {
        return (escapeAngleDeg + gearDriveDeg * 0.45F) % 360.0F;
    }

    public float rattrapanteDeg() { return rattrapanteDeg; }
    public float rattrapanteFocusBlend() { return rattrapanteFocusBlend; }

    public float moonphaseDeg() {
        LocalTime now = LocalTime.now();
        float dayFrac = (now.getHour() * 3600 + now.getMinute() * 60 + now.getSecond()) / 86400.0F;
        return (dayFrac * 360.0F + handManualOffsetMin * 0.25F) % 360.0F;
    }

    public float currentRpm() {
        if (timeFrozen) return 0.0F;
        return 1.2F + overclockBlend * 16.5F + windingReserve * 1.4F + Math.abs(gearExtraVel) * 0.04F;
    }

    public float crownPress() { return crownPress; }
    public float crownGlow() { return crownGlow; }
    public boolean isCrownHolding() { return crownHolding; }
    public float windingReserve() { return windingReserve; }
    public float powerReserveNeedle() { return powerReserveNeedle; }
    public float windingWaveProgress() { return windingWaveProgress; }
    public float windingWaveAlpha() { return windingWaveAlpha; }
    public float pusherPress() { return pusherPress; }
    public float gongRingAlpha() { return gongRingAlpha; }
    public float gongRingPhase() { return gongRingPhase; }
    public boolean isOverclockHolding() { return overclockHolding; }
    public float overclockBlend() { return overclockBlend; }
    public boolean isTimeFrozen() { return timeFrozen; }
    public float freezeBlend() { return freezeBlend; }
    public float hackingLeverAnim() { return hackingLeverAnim; }
    public float freezeWaveProgress() { return freezeWaveProgress; }
    public float freezeWaveAlpha() { return freezeWaveAlpha; }
    public float watchTremor() { return watchTremor; }
    public boolean isHandDragging() { return handDragging; }
    public boolean isHandDraggingHour() { return handDragHour; }

    private float nextFloat() {
        int x = rng;
        x ^= x << 13;
        x ^= x >>> 17;
        x ^= x << 5;
        rng = x;
        return (x & 0x00FFFFFF) / (float) 0x01000000;
    }

    private static float wrapDeg180(float deg) {
        float d = deg % 360.0F;
        if (d > 180.0F) d -= 360.0F;
        if (d < -180.0F) d += 360.0F;
        return d;
    }
}
