package io.wifi.starrailexpress.client.gui.lobby;

import io.wifi.starrailexpress.client.ui.SRETheme;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.util.Mth;

import java.time.LocalTime;

/**
 * <b>午夜大复杂怀表 · Calibre RRE-1924 纯鼠标机械物理引擎</b>。
 *
 * <p>完整驱动全套瑞士大复杂功能钟表机关：</p>
 * <ul>
 *     <li><b>5 枚真齿比镂空齿轮 + 4Hz 擒纵轮 + 宝玑陀飞轮</b>：主轮 24T → 二轮 18T (-4/3×) → 过轮 12T (+2×) → 秒轮 16T (-3/2×)；</li>
 *     <li><b>3 点钟猎人怀表开合掀盖 + 4 档机械表圈拨盘</b>：开屏弹簧掀盖、拖转表圈/滚轮/点罗马刻度驱动齿轮急转与右侧滑槽翻牌；</li>
 *     <li><b>12 点钟滚花表冠双重物理</b>：单击下压切参战；按住上下搓动给发条上弦蓄满动储并迸发满弦共鸣波；</li>
 *     <li><b>9 点钟三问报时滑栓与双音锤</b>：下拉或单击滑栓驱动高/低音双锤敲击烤蓝钢音簧，支持自动提醒与午夜 12:00 威斯敏斯特钟声彩蛋；</li>
 *     <li><b>8 点钟烤蓝钢止秒拨片</b>：纯鼠标伸入止秒杆触发 Chronostasis 时间静止；</li>
 *     <li><b>手抓宝玑指针调时 & 手指按停单枚齿轮刹车</b>：拖转指针可倒转时光、松手飞返归位；按住任意齿轮蓄积扭矩、松手弹射释放。</li>
 * </ul>
 */
@Environment(EnvType.CLIENT)
public final class TourbillonWatchEngine {

    public static final int TAB_COUNT = 4;
    /** 4 大档位在怀表右侧外圈上的对称角度（度，0° = 3点钟顺时针）。 */
    public static final float[] TAB_ANGLES_DEG = {-52.0F, -18.0F, 18.0F, 52.0F};

    /** 5 枚外围镂空齿轮在怀表内的相对偏移 (dx/R, dy/R, radius/R)，供渲染与手指刹车命中共用。 */
    public static final float[][] GEAR_LAYOUT = {
            {-0.29F, 0.19F, 0.39F},  // 0: 主发条大轮 24T 黄铜
            {-0.22F, -0.30F, 0.31F}, // 1: 二轮 18T 玫瑰金
            {0.26F, -0.28F, 0.24F},  // 2: 过轮 12T 黄铜
            {0.31F, 0.18F, 0.28F},   // 3: 秒轮 16T 烤蓝钢
            {0.00F, 0.46F, 0.21F}    // 4: 棘爪擒纵轮 15T 玫瑰金
    };

    /** 机芯声学回调，由 Screen 播放精准瑞士钟表声效。 */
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
        void onRowHoverTick();
        void onLidSnap(boolean opening);
    }

    // ==================== 开合掀盖 & 4 档位拨盘 ====================

    private float lidOpen = 1.0F;
    private float lidVel;
    private int activeTab = 0;
    private float selectorDeg = TAB_ANGLES_DEG[0];
    private float selectorVel;
    private boolean bezelDragging;
    private float bezelDragLastAngleDeg;
    private float bezelAccumDeg;
    private float listSwapProgress = 1.0F;
    private float hingePulse;

    // ==================== 真实齿比传动状态 ====================

    private float gearDriveDeg;
    private float gearExtraVel;
    private float escapeStepAccum;
    private float escapeAngleDeg;
    private float tourbillonDeg;

    // ==================== 表冠上弦 & 动力储存 ====================

    private float crownPress;
    private float crownGlow;
    private boolean crownHolding;
    private double crownLastY;
    private float crownDragTravel;
    private float crownRubAccum;
    private float windingReserve;        // 0..1 手动搓表冠蓄力额外动储
    private float powerReserveNeedle;    // 0..1 平滑指针值（融合就绪人数 + 搓弦 + 超频）
    private float windingWaveProgress = 1.0F;
    private float windingWaveAlpha;

    // ==================== 9 点钟三问报时滑栓 & 双音锤 ====================

    private boolean repeaterDragging;
    private double repeaterStartY;
    private float repeaterSlide;         // 0..1 下拉进度
    private float hammerHighSwing;       // 0..1 高音锤敲击回弹
    private float hammerLowSwing;        // 0..1 低音锤敲击回弹
    private float gongRingAlpha;         // 0..1 烤蓝钢音簧驻波发光
    private float gongRingPhase;
    private final float[] strikePitchQ = new float[12];
    private final boolean[] strikeHighQ = new boolean[12];
    private final float[] strikeDelayQ = new float[12];
    private int strikeHead;
    private int strikeTail;
    private float strikeCountdown;
    private long lastMidnightChimeMs;
    private long lastAutoChimeMs;

    // ==================== 8 点钟烤蓝钢止秒拨片 & 超频 ====================

    private boolean overclockHolding;
    private float overclockBlend;
    private boolean timeFrozen;
    private float freezeBlend;
    private float hackingLeverAnim;      // 0..1 烤蓝钢止秒杆旋入表芯进度
    private float freezeWaveProgress = 1.0F;
    private float freezeWaveAlpha;
    private float watchTremor;

    // ==================== 手抓指针调时 & 手指按停单齿轮 ====================

    private boolean handDragging;
    private boolean handDragHour;
    private float handDragLastAngleDeg;
    private float handRatchetAccum;
    private float handManualOffsetMin;   // 手动拨动时间偏移（分钟）
    private float handReturnVel;

    private int brakedGearIndex = -1;
    private float brakeTension;          // 0..1 手指按停齿轮积蓄的发条扭矩
    private float brakeSparkAccum;

    // ==================== 右侧连杆 IK & 表链吊坠单摆 & 锁盖弹震 ====================

    private float linkTargetX;
    private float linkTargetY;
    private boolean linkInitialized;
    private float linkEngageBlend;
    private int lastHoveredRow = -1;

    private float fobAngleDeg;
    private float fobVel;
    private final float[] rowLockJolt = new float[6];

    // ==================== 零 GC 星尘与电弧火花池 ====================

    public static final int MAX_SPARKS = 56;
    public final float[] sparkX = new float[MAX_SPARKS];
    public final float[] sparkY = new float[MAX_SPARKS];
    public final float[] sparkVx = new float[MAX_SPARKS];
    public final float[] sparkVy = new float[MAX_SPARKS];
    public final float[] sparkAge = new float[MAX_SPARKS];
    public final float[] sparkLife = new float[MAX_SPARKS];
    public final int[] sparkColor = new int[MAX_SPARKS];
    private int sparkCursor;

    private int rng = 0x19240815;

    /** 每次打开菜单触发弹簧掀盖仪式。 */
    public void onOpen(boolean motion, HorologySoundSink sounds) {
        resetInteraction();
        if (motion) {
            lidOpen = 0.0F;
            lidVel = 0.0F;
            listSwapProgress = 0.0F;
            hingePulse = 1.0F;
            gearExtraVel += 120.0F;
            if (sounds != null) {
                sounds.onLidSnap(true);
            }
        } else {
            lidOpen = 1.0F;
            lidVel = 0.0F;
            listSwapProgress = 1.0F;
        }
    }

    public void resetInteraction() {
        bezelDragging = false;
        overclockHolding = false;
        crownHolding = false;
        repeaterDragging = false;
        handDragging = false;
        brakedGearIndex = -1;
        brakeTension = 0.0F;
        lastHoveredRow = -1;
        linkInitialized = false;
    }

    public void update(float dt, boolean participating, float readyRatio,
                       float watchCx, float watchCy, float watchR,
                       boolean motion, HorologySoundSink sounds) {
        float safeDt = Mth.clamp(dt, 0.001F, 0.05F);

        // 1. 猎人怀表开盖二阶微过冲弹簧 & 滑槽展开
        if (motion) {
            float lidAcc = 260.0F * (1.0F - lidOpen) - 21.0F * lidVel;
            lidVel += lidAcc * safeDt;
            lidOpen = Mth.clamp(lidOpen + lidVel * safeDt, 0.0F, 1.08F);
        } else {
            lidOpen = 1.0F;
            lidVel = 0.0F;
        }
        if (listSwapProgress < 1.0F) {
            listSwapProgress = motion ? Math.min(1.0F, listSwapProgress + safeDt / 0.25F) : 1.0F;
        }
        hingePulse = motion ? SRETheme.approach(hingePulse, 0.0F, safeDt, 9.0F) : 0.0F;

        // 2. 表冠按压回弹、手动上弦衰减与动储表指针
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

        // 3. 震颤、安全锁盖弹震、表链吊坠单摆
        if (watchTremor > 0.0F) {
            watchTremor = Math.max(0.0F, watchTremor - safeDt * 4.5F);
        }
        for (int i = 0; i < rowLockJolt.length; i++) {
            if (rowLockJolt[i] > 0.0F) {
                rowLockJolt[i] = Math.max(0.0F, rowLockJolt[i] - safeDt * 3.8F);
            }
        }
        if (motion) {
            float fobAcc = -95.0F * fobAngleDeg - 4.4F * fobVel;
            fobVel += fobAcc * safeDt;
            fobAngleDeg += fobVel * safeDt;
        } else {
            fobAngleDeg = 0.0F;
            fobVel = 0.0F;
        }

        // 4. 9 点钟三问报时滑栓回弹、音锤摆动与音簧驻波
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

        // 5. 超频与 8 点钟烤蓝钢止秒拨片平滑过渡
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

        // 6. 外圈拨盘游标二阶弹簧磁吸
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

        // 7. 手拨指针松手后的飞返归零弹簧（时停状态下定格在手拨时间！）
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

        // 8. 手指按停齿轮刹车扭矩蓄力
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

        // 9. 真实齿比走时 + 超频 + 飞轮阻尼（时停时彻底凝固）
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

            // 超频时在中央陀飞轮四周迸射蓝金时间电弧微粒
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

        // 10. 推进微粒池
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

    /** 平滑更新右侧曲柄连杆端点追踪（避免鼠标在条目间移动时折臂瞬移）。 */
    public void updateLinkage(float dt, boolean hasTarget, float targetX, float targetY,
                              float restX, float restY, boolean motion) {
        float safeDt = Mth.clamp(dt, 0.001F, 0.05F);
        float tx = hasTarget ? targetX : restX;
        float ty = hasTarget ? targetY : restY;
        if (!linkInitialized || !motion) {
            linkTargetX = tx;
            linkTargetY = ty;
            linkEngageBlend = hasTarget ? 1.0F : 0.0F;
            linkInitialized = true;
            return;
        }
        linkTargetX = SRETheme.approach(linkTargetX, tx, safeDt, 18.0F);
        linkTargetY = SRETheme.approach(linkTargetY, ty, safeDt, 18.0F);
        linkEngageBlend = SRETheme.approach(linkEngageBlend, hasTarget ? 1.0F : 0.0F, safeDt, 14.0F);
    }

    /** 鼠标在右侧铭牌间切换悬停时，反哺怀表齿圈一个极轻的机械棘轮脉冲。 */
    public void notifyRowHover(int hoveredRow, HorologySoundSink sounds) {
        if (hoveredRow != lastHoveredRow) {
            lastHoveredRow = hoveredRow;
            if (hoveredRow >= 0) {
                gearExtraVel += 26.0F;
                hingePulse = Math.max(hingePulse, 0.45F);
                if (sounds != null) {
                    sounds.onRowHoverTick();
                }
            }
        }
    }

    // ==================== 档位与表圈控制 ====================

    public void selectTab(int index, HorologySoundSink sounds) {
        int clamped = Mth.clamp(index, 0, TAB_COUNT - 1);
        if (clamped == activeTab) return;
        int delta = clamped - activeTab;
        activeTab = clamped;
        listSwapProgress = 0.0F;
        hingePulse = 1.0F;
        gearExtraVel += delta * 155.0F;
        if (sounds != null) {
            sounds.onDetentClick(activeTab);
        }
    }

    public void cycleTab(int step, HorologySoundSink sounds) {
        int next = Math.floorMod(activeTab + step, TAB_COUNT);
        int dir = step >= 0 ? 1 : -1;
        activeTab = next;
        listSwapProgress = 0.0F;
        hingePulse = 1.0F;
        gearExtraVel += dir * 165.0F;
        if (sounds != null) {
            sounds.onDetentClick(activeTab);
        }
    }

    public void beginBezelDrag(float watchCx, float watchCy, double mouseX, double mouseY) {
        bezelDragging = true;
        bezelDragLastAngleDeg = (float) Math.toDegrees(Math.atan2(mouseY - watchCy, mouseX - watchCx));
        bezelAccumDeg = 0.0F;
    }

    public void dragBezel(float watchCx, float watchCy, double mouseX, double mouseY, HorologySoundSink sounds) {
        if (!bezelDragging) return;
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

    // ==================== 12 点钟表冠：单击参战 / 按住上下搓上发条 ====================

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

    /** 松开表冠：返回 true 表示是一次干脆单击（应切换参战）；返回 false 表示刚才是在搓动上发条。 */
    public boolean endCrownHold() {
        boolean wasClick = crownHolding && crownDragTravel < 10.0F;
        crownHolding = false;
        crownDragTravel = 0.0F;
        return wasClick;
    }

    // ==================== 9 点钟三问报时滑栓 & 双音锤 ====================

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
        // 无论是下拉超过阈值还是轻轻单击，都顺滑触发三问报时！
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

    /** 按瑞士三问报时节奏排队敲击烤蓝钢音簧：低音报时段 + 双锤和鸣报候车进度。 */
    public void triggerMinuteRepeater(int readyCount, int minPlayers) {
        clearStrikes();
        int hour = LocalTime.now().getHour() % 12;
        if (hour == 0) hour = 12;
        int lowCount = Mth.clamp((hour - 1) / 4 + 1, 1, 3);
        int highCount = Mth.clamp(Math.max(1, readyCount), 1, 3);
        for (int i = 0; i < lowCount; i++) {
            enqueueStrike(false, 0.78F, i == 0 ? 0.04F : 0.28F);
        }
        // 中间略作停顿，高音锤敲报候车/发车状态
        float highBase = readyCount >= Math.max(1, minPlayers) ? 1.48F : 1.24F;
        for (int i = 0; i < highCount; i++) {
            enqueueStrike(true, highBase + i * 0.07F, i == 0 ? 0.36F : 0.22F);
        }
    }

    /** 彩蛋：手拨指针到达 12:00 午夜重合，奏响 4 音符《午夜特快 · 威斯敏斯特发车钟声》！ */
    public void triggerMidnightChime(float watchCx, float watchCy) {
        long now = System.currentTimeMillis();
        if (now - lastMidnightChimeMs < 4000L) return;
        lastMidnightChimeMs = now;
        clearStrikes();
        enqueueStrike(true, 1.335F, 0.04F);  // E5
        enqueueStrike(true, 1.059F, 0.30F);  // C5
        enqueueStrike(false, 1.189F, 0.30F); // D5
        enqueueStrike(false, 0.794F, 0.32F); // G4
        enqueueStrike(true, 1.587F, 0.42F);  // G5 尾音共鸣
        windingWaveProgress = 0.0F;
        windingWaveAlpha = 1.0F;
        burstSparks(watchCx, watchCy, 24, 0xFFFFF4C2);
    }

    /** 活体自动提醒轻敲（未读邮件或发车倒计时最后阶段，带 8 秒防扰冷却）。 */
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

        if (high) {
            hammerHighSwing = 1.0F;
        } else {
            hammerLowSwing = 1.0F;
        }
        gongRingAlpha = 1.0F;
        gongRingPhase = 0.0F;
        watchTremor = Math.max(watchTremor, 0.30F);
        float strikeAng = (high ? -145.0F : 145.0F) * Mth.DEG_TO_RAD;
        burstSparks(watchCx + Mth.cos(strikeAng) * watchR * 0.78F,
                watchCy + Mth.sin(strikeAng) * watchR * 0.78F,
                8, high ? 0xFFFFF2B8 : 0xFF9CD4FF);
        if (sounds != null) {
            sounds.onRepeaterStrike(high, pitch);
        }
    }

    // ==================== 8 点钟烤蓝钢止秒拨片 ====================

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

    // ==================== 手抓宝玑指针调时 ====================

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
        gearDriveDeg = (gearDriveDeg + d * 1.45F) % 36000.0F;
        tourbillonDeg = (tourbillonDeg + d * 0.65F) % 360.0F;

        handRatchetAccum += d;
        if (Math.abs(handRatchetAccum) >= 18.0F) {
            boolean forward = handRatchetAccum > 0.0F;
            handRatchetAccum = 0.0F;
            if (sounds != null) {
                sounds.onHandRatchet(forward);
            }
        }

        // 检查是否拨至 12:00 午夜重合，触发威斯敏斯特出发钟声彩蛋！
        float hMod = Math.abs(wrapDeg180(hourHandDeg()));
        float mMod = Math.abs(wrapDeg180(minuteHandDeg()));
        if (hMod <= 8.0F && mMod <= 8.0F) {
            triggerMidnightChime(watchCx, watchCy);
        }
    }

    public void endHandDrag() {
        handDragging = false;
    }

    // ==================== 手指按停单枚齿轮刹车 ====================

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

    // ==================== 其余小物理触发器 ====================

    public void setOverclockHolding(boolean holding) {
        this.overclockHolding = holding;
    }

    public void impulseFob(float angularVel) {
        if (Math.abs(fobVel) < 42.0F) {
            fobVel += angularVel;
        }
    }

    public void triggerLockedJolt(int rowIndex, float x, float y) {
        watchTremor = 0.85F;
        if (rowIndex >= 0 && rowIndex < rowLockJolt.length) {
            rowLockJolt[rowIndex] = 1.0F;
        }
        burstSparks(x, y, 10, SRETheme.SIGNAL);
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

    public float gearMainDeg() { return gearDriveDeg; }
    public float gearSecondDeg() { return -gearDriveDeg * (24.0F / 18.0F) + 10.0F; }
    public float gearThirdDeg() { return gearDriveDeg * (24.0F / 12.0F) + 15.0F; }
    public float gearFourthDeg() { return -gearDriveDeg * (24.0F / 16.0F) + 7.0F; }
    public float gearEscapeDeg() { return escapeAngleDeg; }
    public float tourbillonDeg() { return tourbillonDeg; }

    /** 真实系统时间 + 手拨调时偏移 + 超频微推（0° = 12 点正上方）。 */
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

    /** 午夜珐琅月相盘旋转角（随现实小时 + 手拨时间平缓流转）。 */
    public float moonphaseDeg() {
        LocalTime now = LocalTime.now();
        float dayFrac = (now.getHour() * 60.0F + now.getMinute() + handManualOffsetMin) / 1440.0F;
        return (dayFrac * 180.0F) % 360.0F;
    }

    /** 当前实际转动速度估算（RPM），供制表师寸镜展示。 */
    public float currentRpm() {
        if (timeFrozen) return 0.0F;
        float slow = brakedGearIndex >= 0 ? Math.max(0.03F, 1.0F - brakeTension * 0.97F) : 1.0F;
        return (3.0F + overclockBlend * 42.0F + Math.abs(gearExtraVel) * 0.16F) * slow;
    }

    public float lidOpen() { return lidOpen; }
    public float hingePulse() { return hingePulse; }
    public int activeTab() { return activeTab; }
    public float selectorDeg() { return selectorDeg; }
    public boolean isBezelDragging() { return bezelDragging; }
    public float listSwapProgress() { return listSwapProgress; }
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
    public float linkTargetX() { return linkTargetX; }
    public float linkTargetY() { return linkTargetY; }
    public float linkEngageBlend() { return linkEngageBlend; }
    public float fobAngleDeg() { return fobAngleDeg; }
    public float rowLockJolt(int i) { return (i >= 0 && i < rowLockJolt.length) ? rowLockJolt[i] : 0.0F; }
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
