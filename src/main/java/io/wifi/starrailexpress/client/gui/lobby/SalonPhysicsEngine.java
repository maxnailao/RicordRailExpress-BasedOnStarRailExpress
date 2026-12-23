package io.wifi.starrailexpress.client.gui.lobby;

import io.wifi.starrailexpress.client.ui.SRETheme;
import net.exmo.sre.loading.CinemaUiBridge;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.util.Mth;

import java.util.Arrays;

/**
 * <b>列车长午夜观景总控室 · 交互物理玩具引擎（零 GC 实时模拟）</b>。
 *
 * <p>集中驱动五大高趣味物理玩具：</p>
 * <ul>
 *     <li><b>可擦雾观景窗 ({@link FrostField})</b>：36×10 冰雾网格，鼠标划过实时擦出透明光轨并溅出冰晶微粒，静置数秒温柔回凝；</li>
 *     <li><b>物理弹簧汽笛拉绳 ({@link WhistleCord})</b>：真实单摆晃动 + 下拉伸长，拽过阈值拉响机车汽笛并从窗顶喷涌蒸汽云；</li>
 *     <li><b>酒店前台单摆铜牌墙 ({@link PendulumRack})</b>：鼠标划过整排铜牌按速度风铃式齐刷刷摆动并相邻轻碰传力；</li>
 *     <li><b>环绕桌面黄铜气动光轨 ({@link PneumaticShuttle})</b>：发光黄铜传书胶囊沿桌缘轨道加速疾驰精准停靠当前悬停站；</li>
 *     <li><b>桌角摩斯发报电键 ({@link TelegraphToy})</b> + 声波涟漪 / 蒸汽云 / 冰晶星尘定长对象池。</li>
 * </ul>
 */
@Environment(EnvType.CLIENT)
public final class SalonPhysicsEngine {

    // ==================== 1. 可擦雾观景窗网格 ====================

    public static final int FROST_COLS = 36;
    public static final int FROST_ROWS = 10;

    private final float[] frost = new float[FROST_COLS * FROST_ROWS];
    private final float[] frostBase = new float[FROST_COLS * FROST_ROWS];
    private final float[] frostWait = new float[FROST_COLS * FROST_ROWS];
    private float prevMouseX = -9999.0F;
    private float prevMouseY = -9999.0F;
    private boolean hasPrevMouse;

    // 窗帘/视野切换状态（false = 3D 大厅实景，true = 热门地图流动夜雪风景）
    private boolean scenicWindowMode;
    private float scenicBlend;
    private float curtainFlash;

    // ==================== 2. 物理汽笛拉绳 ====================

    private float cordAngle;
    private float cordAngleVel;
    private float cordPull;
    private float cordPullVel;
    private boolean cordDragging;
    private float cordDragStartY;
    private boolean cordFiredThisPull;
    private int whistlePullCount;
    private float cabinShakeTime;
    private float cabinShakeAmp;

    // ==================== 3. 重型铁路道岔扳手 ====================

    private float leverPos;     // 0 = 暂留站台（下），1 = 准点登车（上）
    private float leverVel;
    private boolean leverDragging;
    private float leverDragValue;

    // ==================== 4. 单摆铜钥匙挂牌墙（最多 10 格） ====================

    public static final int MAX_RACK_TAGS = 10;
    private final float[] tagTheta = new float[MAX_RACK_TAGS];
    private final float[] tagOmega = new float[MAX_RACK_TAGS];
    private final float[] tagHover = new float[MAX_RACK_TAGS];
    private final float[] tagCoverOpen = new float[MAX_RACK_TAGS];
    private final float[] tagShake = new float[MAX_RACK_TAGS];
    private long lastChimeMs;

    // ==================== 5. 桌面六大器物独立动态 ====================

    public static final int ARTIFACT_COUNT = 6;
    private final float[] artifactHover = new float[ARTIFACT_COUNT];
    private final float[] artifactPress = new float[ARTIFACT_COUNT];
    private float slotReelPhase;
    private float bellSwingAngle;
    private float bellSwingVel;

    // ==================== 6. 全场黄铜气动传书光轨 ====================

    public static final int TRAIL_LEN = 12;
    private float shuttlePos = 0.08F; // 归一化周长里程 [0, 1)
    private float shuttleVel;
    private float shuttleTarget = 0.08F;
    private float shuttleFlare;
    private final float[] trailX = new float[TRAIL_LEN];
    private final float[] trailY = new float[TRAIL_LEN];
    private boolean trailSeeded;

    // ==================== 7. 桌角摩斯电报发报键 ====================

    private boolean telegraphDown;
    private long telegraphPressMs;
    private float telegraphDepress;
    private float telegraphLamp;
    private final StringBuilder morseTape = new StringBuilder(20);
    private float morseTapeAlpha;
    private float sosCelebrateSec;

    // ==================== 8. 护照翻页 ====================

    private boolean passportOpen;
    private float passportFlip;

    // ==================== 9. 零 GC 视觉粒子池（蒸汽 / 声波涟漪 / 星尘冰晶） ====================

    public static final int MAX_STEAM = 28;
    public final float[] steamX = new float[MAX_STEAM];
    public final float[] steamY = new float[MAX_STEAM];
    public final float[] steamVx = new float[MAX_STEAM];
    public final float[] steamVy = new float[MAX_STEAM];
    public final float[] steamSize = new float[MAX_STEAM];
    public final float[] steamAge = new float[MAX_STEAM];
    public final float[] steamLife = new float[MAX_STEAM];
    private int steamCursor;

    public static final int MAX_RIPPLES = 12;
    public final float[] rippleX = new float[MAX_RIPPLES];
    public final float[] rippleY = new float[MAX_RIPPLES];
    public final float[] rippleMaxR = new float[MAX_RIPPLES];
    public final float[] rippleAge = new float[MAX_RIPPLES];
    public final float[] rippleLife = new float[MAX_RIPPLES];
    public final int[] rippleColor = new int[MAX_RIPPLES];
    private int rippleCursor;

    public static final int MAX_MOTES = 48;
    public final float[] moteX = new float[MAX_MOTES];
    public final float[] moteY = new float[MAX_MOTES];
    public final float[] moteVx = new float[MAX_MOTES];
    public final float[] moteVy = new float[MAX_MOTES];
    public final float[] moteAge = new float[MAX_MOTES];
    public final float[] moteLife = new float[MAX_MOTES];
    public final int[] moteColor = new int[MAX_MOTES];
    private int moteCursor;

    private int rngState = 0x5EED1927;

    public SalonPhysicsEngine() {
        resetFrost();
    }

    public void resetFrost() {
        for (int r = 0; r < FROST_ROWS; r++) {
            float ny = (r + 0.5F) / FROST_ROWS * 2.0F - 1.0F;
            for (int c = 0; c < FROST_COLS; c++) {
                float nx = (c + 0.5F) / FROST_COLS * 2.0F - 1.0F;
                float edge = Math.max(Math.abs(nx), Math.abs(ny) * 0.92F);
                float corner = Mth.sqrt(nx * nx + ny * ny) * 0.72F;
                float noise = 0.06F * Mth.sin(c * 1.37F + r * 2.13F) + 0.04F * Mth.cos(c * 2.71F - r * 1.49F);
                // 边缘与四角霜雾厚润，中央微薄以保持 3D 大厅或风景通透清晰
                float base = Mth.clamp(0.16F + edge * edge * 0.52F + Math.max(0.0F, corner - 0.55F) * 0.45F + noise,
                        0.12F, 0.86F);
                int idx = r * FROST_COLS + c;
                frostBase[idx] = base;
                frost[idx] = base;
                frostWait[idx] = 0.0F;
            }
        }
    }

    public void snapLever(boolean participating) {
        leverPos = participating ? 1.0F : 0.0F;
        leverVel = 0.0F;
    }

    public void resetPointer() {
        hasPrevMouse = false;
        cordDragging = false;
        leverDragging = false;
        telegraphDown = false;
    }

    // ==================== 帧更新 ====================

    public void update(float dt, float mouseX, float mouseY, boolean participating,
                       float winX, float winY, float winW, float winH,
                       int hoveredArtifact, int pressedArtifact,
                       int hoveredTag, boolean[] tagAllowCoverOpen,
                       float shuttleTargetNorm, boolean motion) {
        float safeDt = Mth.clamp(dt, 0.001F, 0.05F);
        float mouseVx = hasPrevMouse ? (mouseX - prevMouseX) / safeDt : 0.0F;

        // 1. 可擦雾玻璃与窗帘过渡
        updateFrost(safeDt, mouseX, mouseY, winX, winY, winW, winH, motion);
        float scenicTarget = scenicWindowMode ? 1.0F : 0.0F;
        scenicBlend = motion ? SRETheme.approach(scenicBlend, scenicTarget, safeDt, 7.5F) : scenicTarget;
        if (curtainFlash > 0.0F) {
            curtainFlash = Math.max(0.0F, curtainFlash - safeDt * 2.4F);
        }

        // 2. 汽笛拉绳物理（二阶摆 + 竖向拉簧）
        if (motion) {
            float springK = 28.0F;
            float damp = 4.2F;
            float acc = -springK * cordAngle - damp * cordAngleVel;
            cordAngleVel += acc * safeDt;
            cordAngle += cordAngleVel * safeDt;
            cordAngle = Mth.clamp(cordAngle, -0.78F, 0.78F);

            if (!cordDragging) {
                float pAcc = -180.0F * cordPull - 15.0F * cordPullVel;
                cordPullVel += pAcc * safeDt;
                cordPull += cordPullVel * safeDt;
                if (cordPull < 0.0F) {
                    cordPull = 0.0F;
                    cordPullVel = -cordPullVel * 0.25F;
                }
            }
        } else {
            cordAngle = 0.0F;
            cordAngleVel = 0.0F;
            if (!cordDragging) {
                cordPull = 0.0F;
            }
        }

        if (cabinShakeTime > 0.0F) {
            cabinShakeTime = Math.max(0.0F, cabinShakeTime - safeDt);
        }

        // 3. 铁路道岔扳手弹簧
        if (leverDragging) {
            leverPos = SRETheme.approach(leverPos, leverDragValue, safeDt, 26.0F);
            leverVel = 0.0F;
        } else {
            float target = participating ? 1.0F : 0.0F;
            if (motion) {
                float acc = 260.0F * (target - leverPos) - 18.0F * leverVel;
                leverVel += acc * safeDt;
                leverPos = Mth.clamp(leverPos + leverVel * safeDt, -0.06F, 1.06F);
            } else {
                leverPos = target;
                leverVel = 0.0F;
            }
        }

        // 4. 单摆铜钥匙挂牌墙（含风铃相邻轻碰传力）
        for (int i = 0; i < MAX_RACK_TAGS; i++) {
            boolean isHov = (i == hoveredTag);
            tagHover[i] = motion ? SRETheme.approach(tagHover[i], isHov ? 1.0F : 0.0F, safeDt, 16.0F)
                    : (isHov ? 1.0F : 0.0F);
            boolean wantCoverOpen = isHov && tagAllowCoverOpen != null && i < tagAllowCoverOpen.length && tagAllowCoverOpen[i];
            tagCoverOpen[i] = motion ? SRETheme.approach(tagCoverOpen[i], wantCoverOpen ? 1.0F : 0.0F, safeDt, 14.0F)
                    : (wantCoverOpen ? 1.0F : 0.0F);
            if (tagShake[i] > 0.0F) {
                tagShake[i] = Math.max(0.0F, tagShake[i] - safeDt * 3.8F);
            }
            if (motion) {
                float a = -36.0F * tagTheta[i] - 3.6F * tagOmega[i];
                tagOmega[i] += a * safeDt;
                tagTheta[i] = Mth.clamp(tagTheta[i] + tagOmega[i] * safeDt, -0.44F, 0.44F);
            } else {
                tagTheta[i] = 0.0F;
                tagOmega[i] = 0.0F;
            }
        }
        // 同排左右铜牌物理微碰撞传力（偶数索引与右侧奇数索引互为同排邻居）
        if (motion) {
            for (int row = 0; row < MAX_RACK_TAGS / 2; row++) {
                int left = row * 2;
                int right = left + 1;
                if (tagTheta[left] > 0.14F && tagOmega[left] > 0.35F) {
                    tagOmega[right] += tagOmega[left] * 0.24F * safeDt * 18.0F;
                } else if (tagTheta[right] < -0.14F && tagOmega[right] < -0.35F) {
                    tagOmega[left] += tagOmega[right] * 0.24F * safeDt * 18.0F;
                }
            }
        }

        // 5. 六大桌面器物活体动画
        for (int i = 0; i < ARTIFACT_COUNT; i++) {
            float targetHov = (i == hoveredArtifact) ? 1.0F : 0.0F;
            float targetPr = (i == pressedArtifact) ? 1.0F : 0.0F;
            artifactHover[i] = motion ? SRETheme.approach(artifactHover[i], targetHov, safeDt, 14.0F) : targetHov;
            artifactPress[i] = motion ? SRETheme.approach(artifactPress[i], targetPr, safeDt, 24.0F) : targetPr;
        }
        if (motion) {
            // 抽奖三轴命运机滚轮（静置缓慢微动，悬停飞转！）
            float reelSpeed = 0.55F + artifactHover[3] * 14.5F;
            slotReelPhase = (slotReelPhase + safeDt * reelSpeed) % 60.0F;
            // 商城桌铃微摆物理
            if (hoveredArtifact == 2 && Math.abs(mouseVx) > 80.0F) {
                bellSwingVel += Mth.clamp(mouseVx * 0.0022F, -1.2F, 1.2F);
            }
            float bAcc = -48.0F * bellSwingAngle - 5.2F * bellSwingVel;
            bellSwingVel += bAcc * safeDt;
            bellSwingAngle = Mth.clamp(bellSwingAngle + bellSwingVel * safeDt, -0.36F, 0.36F);
        }

        // 6. 气动传书光轨胶囊巡航（沿最短环路奔向目标站）
        if (shuttleTargetNorm >= 0.0F) {
            shuttleTarget = wrap01(shuttleTargetNorm);
        }
        float delta = shortestArcDelta(shuttlePos, shuttleTarget);
        if (motion) {
            float sAcc = 92.0F * delta - 13.5F * shuttleVel;
            shuttleVel += sAcc * safeDt;
            shuttlePos = wrap01(shuttlePos + shuttleVel * safeDt);
            if (Math.abs(delta) < 0.014F && Math.abs(shuttleVel) < 0.12F) {
                shuttleFlare = SRETheme.approach(shuttleFlare, 1.0F, safeDt, 10.0F);
            } else {
                shuttleFlare = SRETheme.approach(shuttleFlare, 0.25F, safeDt, 12.0F);
            }
        } else {
            shuttlePos = shuttleTarget;
            shuttleVel = 0.0F;
            shuttleFlare = 1.0F;
        }

        // 7. 摩斯电报键与护照翻页
        telegraphDepress = motion ? SRETheme.approach(telegraphDepress, telegraphDown ? 1.0F : 0.0F, safeDt, 28.0F)
                : (telegraphDown ? 1.0F : 0.0F);
        telegraphLamp = motion ? SRETheme.approach(telegraphLamp, telegraphDown ? 1.0F : 0.0F, safeDt, 18.0F)
                : (telegraphDown ? 1.0F : 0.0F);
        if (sosCelebrateSec > 0.0F) {
            sosCelebrateSec = Math.max(0.0F, sosCelebrateSec - safeDt);
        }
        if (!telegraphDown && sosCelebrateSec <= 0.0F && morseTapeAlpha > 0.0F) {
            morseTapeAlpha = Math.max(0.0F, morseTapeAlpha - safeDt * 0.14F);
            if (morseTapeAlpha <= 0.01F) {
                morseTape.setLength(0);
            }
        }
        passportFlip = motion ? SRETheme.approach(passportFlip, passportOpen ? 1.0F : 0.0F, safeDt, 11.0F)
                : (passportOpen ? 1.0F : 0.0F);

        // 8. 粒子池推进
        updateParticles(safeDt);

        prevMouseX = mouseX;
        prevMouseY = mouseY;
        hasPrevMouse = true;
    }

    private void updateFrost(float dt, float mouseX, float mouseY,
                             float wx, float wy, float ww, float wh, boolean motion) {
        if (ww <= 4.0F || wh <= 4.0F) {
            return;
        }
        // 鼠标擦拭轨迹（沿线段插值防快划断点）
        if (hasPrevMouse) {
            float dx = mouseX - prevMouseX;
            float dy = mouseY - prevMouseY;
            float dist = Mth.sqrt(dx * dx + dy * dy);
            if (dist >= 1.2F && (inRect(mouseX, mouseY, wx, wy, ww, wh) || inRect(prevMouseX, prevMouseY, wx, wy, ww, wh))) {
                int steps = Mth.clamp((int) Math.ceil(dist / 8.0F), 1, 10);
                boolean wipedAny = false;
                for (int s = 0; s <= steps; s++) {
                    float t = s / (float) steps;
                    float px = Mth.lerp(t, prevMouseX, mouseX);
                    float py = Mth.lerp(t, prevMouseY, mouseY);
                    if (!inRect(px, py, wx, wy, ww, wh)) {
                        continue;
                    }
                    float u = (px - wx) / ww * FROST_COLS;
                    float v = (py - wy) / wh * FROST_ROWS;
                    int c0 = Mth.clamp((int) Math.floor(u - 2.3F), 0, FROST_COLS - 1);
                    int c1 = Mth.clamp((int) Math.ceil(u + 2.3F), 0, FROST_COLS - 1);
                    int r0 = Mth.clamp((int) Math.floor(v - 1.8F), 0, FROST_ROWS - 1);
                    int r1 = Mth.clamp((int) Math.ceil(v + 1.8F), 0, FROST_ROWS - 1);
                    for (int r = r0; r <= r1; r++) {
                        for (int c = c0; c <= c1; c++) {
                            float d2 = ((c + 0.5F - u) * 0.72F) * ((c + 0.5F - u) * 0.72F)
                                    + (r + 0.5F - v) * (r + 0.5F - v);
                            if (d2 < 3.6F) {
                                int idx = r * FROST_COLS + c;
                                float strength = (1.0F - d2 / 3.6F) * 0.78F;
                                float next = Math.max(0.0F, frost[idx] - strength);
                                if (frost[idx] - next > 0.08F) {
                                    wipedAny = true;
                                }
                                frost[idx] = next;
                                frostWait[idx] = 3.8F;
                            }
                        }
                    }
                }
                if (wipedAny && motion && nextFloat() < 0.55F) {
                    spawnMote(mouseX + (nextFloat() - 0.5F) * 6.0F, mouseY + (nextFloat() - 0.5F) * 6.0F,
                            dx * 0.35F + (nextFloat() - 0.5F) * 16.0F,
                            dy * 0.35F - 6.0F + nextFloat() * 14.0F,
                            0.55F + nextFloat() * 0.35F, 0xFFD9EEFF);
                }
            }
        }
        // 静置后温柔回凝
        for (int i = 0; i < frost.length; i++) {
            if (frostWait[i] > 0.0F) {
                frostWait[i] = Math.max(0.0F, frostWait[i] - dt);
            } else if (frost[i] < frostBase[i]) {
                frost[i] = Math.min(frostBase[i], frost[i] + dt * 0.085F);
            }
        }
    }

    private void updateParticles(float dt) {
        for (int i = 0; i < MAX_STEAM; i++) {
            if (steamLife[i] <= 0.0F) continue;
            steamAge[i] += dt;
            if (steamAge[i] >= steamLife[i]) {
                steamLife[i] = 0.0F;
                continue;
            }
            steamX[i] += steamVx[i] * dt;
            steamY[i] += steamVy[i] * dt;
            steamVx[i] = SRETheme.approach(steamVx[i], 28.0F, dt, 1.4F);
            steamVy[i] = SRETheme.approach(steamVy[i], -22.0F, dt, 1.6F);
            steamSize[i] += dt * 24.0F;
        }
        for (int i = 0; i < MAX_RIPPLES; i++) {
            if (rippleLife[i] <= 0.0F) continue;
            rippleAge[i] += dt;
            if (rippleAge[i] >= rippleLife[i]) {
                rippleLife[i] = 0.0F;
            }
        }
        for (int i = 0; i < MAX_MOTES; i++) {
            if (moteLife[i] <= 0.0F) continue;
            moteAge[i] += dt;
            if (moteAge[i] >= moteLife[i]) {
                moteLife[i] = 0.0F;
                continue;
            }
            moteX[i] += moteVx[i] * dt;
            moteY[i] += moteVy[i] * dt;
            moteVx[i] *= (1.0F - Math.min(0.9F, dt * 2.2F));
            moteVy[i] += 14.0F * dt;
        }
    }

    // ==================== 互动触发器 ====================

    /** 鼠标掠过挂牌墙时施加切向物理冲量，返回是否应触发清脆铜铃音。 */
    public boolean brushRackTag(int index, float mouseX) {
        if (index < 0 || index >= MAX_RACK_TAGS || !hasPrevMouse) {
            return false;
        }
        float dx = mouseX - prevMouseX;
        if (Math.abs(dx) < 1.2F) {
            return false;
        }
        float impulse = Mth.clamp(-dx * 0.22F, -4.6F, 4.6F);
        tagOmega[index] = Mth.clamp(tagOmega[index] + impulse, -6.5F, 6.5F);
        long now = System.currentTimeMillis();
        if (Math.abs(dx) > 3.2F && now - lastChimeMs >= 75L) {
            lastChimeMs = now;
            return true;
        }
        return false;
    }

    /** 鼠标轻拂汽笛流苏时使其随风轻晃。 */
    public void brushWhistleCord(float mouseX) {
        if (!hasPrevMouse || cordDragging) {
            return;
        }
        float dx = mouseX - prevMouseX;
        if (Math.abs(dx) > 1.0F) {
            cordAngleVel = Mth.clamp(cordAngleVel - dx * 0.14F, -4.5F, 4.5F);
        }
    }

    public void beginCordDrag(float mouseY) {
        cordDragging = true;
        cordDragStartY = mouseY;
        cordFiredThisPull = false;
    }

    /** 拖拽汽笛拉绳，拉过阈值时返回 true（由 Screen 播放汽笛音效并触发蒸汽）。 */
    public boolean dragCord(float mouseY, float maxPullPx) {
        if (!cordDragging) {
            return false;
        }
        float dy = Math.max(0.0F, mouseY - cordDragStartY);
        cordPull = Mth.clamp(dy / Math.max(16.0F, maxPullPx), 0.0F, 1.25F);
        if (!cordFiredThisPull && cordPull >= 0.72F) {
            cordFiredThisPull = true;
            whistlePullCount++;
            triggerShake(0.32F, 2.8F);
            return true;
        }
        return false;
    }

    /** 松开拉绳；若是一次利落的点击（几乎没拖动）也会拉响一次短促汽笛！ */
    public boolean releaseCord(boolean clickedOnTassel) {
        if (!cordDragging) {
            return false;
        }
        cordDragging = false;
        cordAngleVel += (nextFloat() - 0.5F) * 3.8F;
        if (!cordFiredThisPull && clickedOnTassel) {
            cordPull = 0.85F;
            cordFiredThisPull = true;
            whistlePullCount++;
            triggerShake(0.26F, 2.2F);
            return true;
        }
        return false;
    }

    public void burstWhistleSteam(float originX, float originY) {
        for (int i = 0; i < 14; i++) {
            int idx = steamCursor;
            steamCursor = (steamCursor + 1) % MAX_STEAM;
            steamX[idx] = originX + (nextFloat() - 0.5F) * 26.0F;
            steamY[idx] = originY + (nextFloat() - 0.5F) * 6.0F;
            steamVx[idx] = -28.0F + nextFloat() * 88.0F;
            steamVy[idx] = -18.0F - nextFloat() * 34.0F;
            steamSize[idx] = 14.0F + nextFloat() * 14.0F;
            steamAge[idx] = 0.0F;
            steamLife[idx] = 0.85F + nextFloat() * 0.65F;
        }
    }

    public void spawnRipple(float x, float y, float maxRadius, float lifeSec, int color) {
        int idx = rippleCursor;
        rippleCursor = (rippleCursor + 1) % MAX_RIPPLES;
        rippleX[idx] = x;
        rippleY[idx] = y;
        rippleMaxR[idx] = maxRadius;
        rippleAge[idx] = 0.0F;
        rippleLife[idx] = lifeSec;
        rippleColor[idx] = color;
    }

    public void spawnMote(float x, float y, float vx, float vy, float lifeSec, int color) {
        int idx = moteCursor;
        moteCursor = (moteCursor + 1) % MAX_MOTES;
        moteX[idx] = x;
        moteY[idx] = y;
        moteVx[idx] = vx;
        moteVy[idx] = vy;
        moteAge[idx] = 0.0F;
        moteLife[idx] = lifeSec;
        moteColor[idx] = color;
    }

    public void burstGoldDust(float cx, float cy, int count, int color) {
        for (int i = 0; i < count; i++) {
            float a = nextFloat() * Mth.TWO_PI;
            float spd = 14.0F + nextFloat() * 44.0F;
            spawnMote(cx, cy, Mth.cos(a) * spd, Mth.sin(a) * spd - 12.0F,
                    0.45F + nextFloat() * 0.45F, color);
        }
    }

    public void toggleScenicWindow() {
        scenicWindowMode = !scenicWindowMode;
        curtainFlash = 1.0F;
    }

    public void togglePassport() {
        passportOpen = !passportOpen;
    }

    public void ringDeskBell(float cx, float cy) {
        bellSwingVel = 6.2F;
        spawnRipple(cx, cy, 52.0F, 0.58F, SRETheme.GILT);
        burstGoldDust(cx, cy - 8.0F, 8, SRETheme.GILT);
    }

    public void shakeLockedTag(int index) {
        if (index >= 0 && index < MAX_RACK_TAGS) {
            tagShake[index] = 1.0F;
            tagOmega[index] += (nextFloat() > 0.5F ? 3.2F : -3.2F);
        }
    }

    public void beginLeverDrag(float normalized) {
        leverDragging = true;
        leverDragValue = Mth.clamp(normalized, 0.0F, 1.0F);
    }

    public void updateLeverDrag(float normalized) {
        if (leverDragging) {
            leverDragValue = Mth.clamp(normalized, 0.0F, 1.0F);
        }
    }

    /** 结束扳手拖拽；返回是否跨过中线触发状态切换。 */
    public boolean finishLeverDrag(boolean currentParticipating, float dragDistPx) {
        if (!leverDragging) {
            return false;
        }
        leverDragging = false;
        boolean wantToggle;
        if (dragDistPx < 6.0F) {
            // 短促点击即直接扳动切换
            wantToggle = true;
        } else {
            boolean targetState = leverDragValue >= 0.5F;
            wantToggle = targetState != currentParticipating;
        }
        if (wantToggle) {
            triggerShake(0.22F, 2.2F);
        }
        return wantToggle;
    }

    public void pressTelegraph() {
        telegraphDown = true;
        telegraphPressMs = System.currentTimeMillis();
        morseTapeAlpha = 1.0F;
    }

    /** 松开电报键并记录点/划，返回 true 表示长划（-），false 表示短点（.）。 */
    public boolean releaseTelegraph() {
        if (!telegraphDown) {
            return false;
        }
        telegraphDown = false;
        long heldMs = System.currentTimeMillis() - telegraphPressMs;
        boolean dash = heldMs >= 180L;
        if (morseTape.length() >= 16) {
            morseTape.deleteCharAt(0);
        }
        morseTape.append(dash ? '-' : '.');
        morseTapeAlpha = 1.0F;
        return dash;
    }

    /** 检查刚敲出的摩斯纸带是否拼出 SOS（...---...），命中后启动庆祝横幅并清空触发尾缀。 */
    public boolean consumeSosEasterEgg() {
        int len = morseTape.length();
        if (len >= 9 && "...---...".equals(morseTape.substring(len - 9))) {
            morseTape.setLength(0);
            sosCelebrateSec = 2.6F;
            morseTapeAlpha = 1.0F;
            triggerShake(0.30F, 2.4F);
            return true;
        }
        return false;
    }

    public boolean isSosCelebrating() {
        return sosCelebrateSec > 0.01F;
    }

    public void triggerShake(float durationSec, float ampPx) {
        cabinShakeTime = Math.max(cabinShakeTime, durationSec);
        cabinShakeAmp = Math.max(cabinShakeAmp, ampPx);
    }

    /** 沿桌缘闭合矩形路径采样气动胶囊坐标，并更新尾迹环。 */
    public void sampleShuttleOnTrack(float left, float top, float right, float bottom, float[] outXY) {
        sampleRectPerimeter(left, top, right, bottom, shuttlePos, outXY);
        if (!trailSeeded) {
            Arrays.fill(trailX, outXY[0]);
            Arrays.fill(trailY, outXY[1]);
            trailSeeded = true;
        } else {
            for (int i = TRAIL_LEN - 1; i > 0; i--) {
                trailX[i] = trailX[i - 1];
                trailY[i] = trailY[i - 1];
            }
            trailX[0] = outXY[0];
            trailY[0] = outXY[1];
        }
    }

    public static void sampleRectPerimeter(float l, float t, float r, float b, float norm, float[] outXY) {
        float w = Math.max(1.0F, r - l);
        float h = Math.max(1.0F, b - t);
        float perim = 2.0F * (w + h);
        float d = wrap01(norm) * perim;
        if (d <= w) {
            outXY[0] = l + d;
            outXY[1] = t;
        } else if (d <= w + h) {
            outXY[0] = r;
            outXY[1] = t + (d - w);
        } else if (d <= 2.0F * w + h) {
            outXY[0] = r - (d - w - h);
            outXY[1] = b;
        } else {
            outXY[0] = l;
            outXY[1] = b - (d - 2.0F * w - h);
        }
    }

    /** 将屏幕任意点投影到桌缘闭合轨道上的最近归一化位置 [0, 1)。 */
    public static float projectToTrack(float l, float t, float r, float b, float px, float py) {
        float w = Math.max(1.0F, r - l);
        float h = Math.max(1.0F, b - t);
        float perim = 2.0F * (w + h);
        float cx = Mth.clamp(px, l, r);
        float cy = Mth.clamp(py, t, b);
        float dTop = Math.abs(py - t) + Math.abs(px - cx);
        float dRight = Math.abs(px - r) + Math.abs(py - cy);
        float dBottom = Math.abs(py - b) + Math.abs(px - cx);
        float dLeft = Math.abs(px - l) + Math.abs(py - cy);
        float min = Math.min(Math.min(dTop, dRight), Math.min(dBottom, dLeft));
        if (min == dTop) {
            return (cx - l) / perim;
        } else if (min == dRight) {
            return (w + (cy - t)) / perim;
        } else if (min == dBottom) {
            return (w + h + (r - cx)) / perim;
        }
        return (2.0F * w + h + (b - cy)) / perim;
    }

    // ==================== 只读状态访问器 ====================

    public float frostAt(int col, int row) {
        return frost[row * FROST_COLS + col];
    }

    public boolean isScenicWindowMode() { return scenicWindowMode; }
    public float scenicBlend() { return scenicBlend; }
    public float curtainFlash() { return curtainFlash; }
    public float cordAngle() { return cordAngle; }
    public float cordPull() { return cordPull; }
    public boolean isCordDragging() { return cordDragging; }
    public int whistlePullCount() { return whistlePullCount; }
    public float leverPos() { return leverPos; }
    public boolean isLeverDragging() { return leverDragging; }
    public float tagTheta(int i) { return tagTheta[i]; }
    public float tagHover(int i) { return tagHover[i]; }
    public float tagCoverOpen(int i) { return tagCoverOpen[i]; }
    public float tagShake(int i) { return tagShake[i]; }
    public float artifactHover(int i) { return artifactHover[i]; }
    public float artifactPress(int i) { return artifactPress[i]; }
    public float slotReelPhase() { return slotReelPhase; }
    public float bellSwingAngle() { return bellSwingAngle; }
    public float shuttleFlare() { return shuttleFlare; }
    public float trailX(int i) { return trailX[i]; }
    public float trailY(int i) { return trailY[i]; }
    public boolean isTelegraphDown() { return telegraphDown; }
    public float telegraphDepress() { return telegraphDepress; }
    public float telegraphLamp() { return telegraphLamp; }
    public String morseTapeText() { return morseTape.toString(); }
    public float morseTapeAlpha() { return morseTapeAlpha; }
    public boolean isPassportOpen() { return passportOpen; }
    public float passportFlip() { return passportFlip; }

    public float shakeOffsetX(float timeSec) {
        if (cabinShakeTime <= 0.001F || !CinemaUiBridge.motionEnabled()) {
            return 0.0F;
        }
        float env = Math.min(1.0F, cabinShakeTime / 0.25F);
        return Mth.sin(timeSec * 84.0F) * cabinShakeAmp * env;
    }

    public float shakeOffsetY(float timeSec) {
        if (cabinShakeTime <= 0.001F || !CinemaUiBridge.motionEnabled()) {
            return 0.0F;
        }
        float env = Math.min(1.0F, cabinShakeTime / 0.25F);
        return Mth.cos(timeSec * 98.0F) * cabinShakeAmp * 0.7F * env;
    }

    private float nextFloat() {
        int x = rngState;
        x ^= x << 13;
        x ^= x >>> 17;
        x ^= x << 5;
        rngState = x;
        return (x & 0x00FFFFFF) / (float) 0x01000000;
    }

    private static float wrap01(float v) {
        float m = v % 1.0F;
        return m < 0.0F ? m + 1.0F : m;
    }

    private static float shortestArcDelta(float from, float to) {
        float d = wrap01(to) - wrap01(from);
        if (d > 0.5F) d -= 1.0F;
        if (d < -0.5F) d += 1.0F;
        return d;
    }

    private static boolean inRect(float px, float py, float x, float y, float w, float h) {
        return px >= x && px <= x + w && py >= y && py <= y + h;
    }
}
