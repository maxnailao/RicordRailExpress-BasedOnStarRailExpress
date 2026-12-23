package io.wifi.starrailexpress.client.gui.lobby;

import io.wifi.starrailexpress.client.ui.SRETheme;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * <b>午夜碎镜 · 2D 刚体碎镜 × 6 发左轮弹巢抛壳 × 引力黑洞物理引擎</b>。
 *
 * <p>
 * 彻底打破矩形网格菜单：将 20 个大厅入口塑造成围绕主弹孔呈星爆放射状分布的 20 块不规则多边形黑曜石碎镜，
 * 支持：
 * <ul>
 *     <li><b>开屏破镜</b>：一发左轮实弹洞穿屏幕中心，炸出放射金裂纹与飞溅碎晶；</li>
 *     <li><b>右键点射</b>：6 发左轮对任意碎镜开枪，产生真实 2D 刚体台球连锁碰撞与旋转飞溅，打空或按 R 自动甩巢抛飞 6 枚物理弹跳弹壳；</li>
 *     <li><b>右键长按手搓黑洞</b>：光标坍缩为旋转吸积盘奇点，把全屏碎镜卷成高速龙卷风星漩，松手爆发超新星冲击波炸飞全场；</li>
 *     <li><b>左键拖拽乱砸</b>：短按 0 延迟秒进界面；按住拖出即可抓起任意碎镜当保龄球狠砸全场（将护照碎镜扔进中心弹孔直接切换参战！）；</li>
 *     <li><b>G 键重力翻转</b>：一键在失重星图与 1G 砸落屏底玻璃积木堆间自由切换；</li>
 *     <li><b>关屏逆碎裂</b>：按 E / ESC 触发《信条》式时间倒流，满屏碎镜瞬间飞合复原！</li>
 * </ul>
 * </p>
 */
@Environment(EnvType.CLIENT)
public final class MirrorShardEngine {

    public enum Tier {
        CENTER_CORE,
        INNER_MAJOR,
        OUTER_SATELLITE
    }

    /** 单块不规则多边形黑曜石鎏金碎镜（含完整 2D 刚体动力学状态）。 */
    public static final class Shard {
        public final int index;
        public final String id;
        public final Tier tier;
        public final float normX, normY;
        public final float baseTiltRad;
        public final float mass;
        // 本地坐标系多边形顶点（按基准尺寸缩放）
        public final float[] shapeUx;
        public final float[] shapeUy;
        public final float[] vx;
        public final float[] vy;

        // 星图锚点与动态尺寸
        public float anchorX, anchorY;
        public float halfW, halfH, collisionRadius;

        // 实时 2D 刚体位置、速度、旋转与角速度
        public float x, y;
        public float velX, velY;
        public float angle, omega;
        public float scale = 1.0F;
        public float hover;
        public float hitFlash;
        public float freeFlightTimer; // > 0 时脱离归位弹簧自由弹跳碰撞
        public float sheenOffset;

        public Shard(int index, String id, Tier tier, float normX, float normY,
                     float baseTiltDeg, float mass, float[] shapeUx, float[] shapeUy) {
            this.index = index;
            this.id = id;
            this.tier = tier;
            this.normX = normX;
            this.normY = normY;
            this.baseTiltRad = baseTiltDeg * Mth.DEG_TO_RAD;
            this.mass = mass;
            this.shapeUx = shapeUx;
            this.shapeUy = shapeUy;
            this.vx = new float[shapeUx.length];
            this.vy = new float[shapeUy.length];
            this.angle = this.baseTiltRad;
        }

        /** 精确的多边形内点命中测试（考虑实时平移、旋转与缩放）。 */
        public boolean contains(double px, double py) {
            float dx = (float) px - x;
            float dy = (float) py - y;
            float maxR = collisionRadius * scale * 1.25F;
            if (dx * dx + dy * dy > maxR * maxR) {
                return false;
            }
            float cos = Mth.cos(-angle);
            float sin = Mth.sin(-angle);
            float invS = 1.0F / Math.max(0.25F, scale);
            float lx = (dx * cos - dy * sin) * invS;
            float ly = (dx * sin + dy * cos) * invS;

            int n = vx.length;
            boolean inside = false;
            for (int i = 0, j = n - 1; i < n; j = i++) {
                float xi = vx[i], yi = vy[i];
                float xj = vx[j], yj = vy[j];
                boolean intersect = ((yi > ly) != (yj > ly))
                        && (lx < (xj - xi) * (ly - yi) / ((yj - yi) == 0.0F ? 0.0001F : (yj - yi)) + xi);
                if (intersect) {
                    inside = !inside;
                }
            }
            return inside;
        }
    }

    /** 物理回调，用于触发精准音效（避免物理引擎直接耦合 Minecraft SoundManager）。 */
    public interface SoundSink {
        void onShardCollision(float intensity);
        void onShellBounce(float intensity);
        void onAutoReloadStart();
    }

    // ==================== 全屏碎镜列表与开合演出 ====================

    private final List<Shard> shards = new ArrayList<>(20);
    private int screenW = 640, screenH = 360;
    private float openElapsed;
    private boolean introShotFired;
    private boolean closing;
    private float closeProgress; // 0 -> 1 逆碎裂拼合
    private float shakeTime, shakeAmp;

    // ==================== 左轮 6 发弹巢 & 物理抛飞弹壳 ====================

    public static final int MAX_AMMO = 6;
    private int ammo = MAX_AMMO;
    private float cylinderAngleDeg;
    private float cylinderTargetDeg;
    private float reloadTimer;       // > 0 表示正在甩巢换弹
    private float reloadSwingOut;    // 0 = 合拢，1 = 侧甩开巢
    private float muzzleFlash;
    private float muzzleX, muzzleY;

    public static final int MAX_TRACES = 6;
    public final float[] traceX0 = new float[MAX_TRACES];
    public final float[] traceY0 = new float[MAX_TRACES];
    public final float[] traceX1 = new float[MAX_TRACES];
    public final float[] traceY1 = new float[MAX_TRACES];
    public final float[] traceAge = new float[MAX_TRACES];
    public final float[] traceLife = new float[MAX_TRACES];
    private int traceCursor;

    public static final int MAX_SHELLS = 18;
    public final float[] shellX = new float[MAX_SHELLS];
    public final float[] shellY = new float[MAX_SHELLS];
    public final float[] shellVx = new float[MAX_SHELLS];
    public final float[] shellVy = new float[MAX_SHELLS];
    public final float[] shellAngle = new float[MAX_SHELLS];
    public final float[] shellOmega = new float[MAX_SHELLS];
    public final float[] shellAge = new float[MAX_SHELLS];
    public final float[] shellLife = new float[MAX_SHELLS];
    private int shellCursor;

    // ==================== 午夜引力黑洞 & 1G 重力场开关 ====================

    private boolean rightButtonDown;
    private long rightPressMs;
    private boolean blackHoleActive;
    private float blackHoleX, blackHoleY;
    private float blackHoleStrength; // 0 -> 1 平滑蓄力
    private float blackHoleSpinDeg;
    private boolean gravityMode;     // true = 1G 真实重力砸落屏底

    // ==================== 拖拽保龄球抓举状态 ====================

    private Shard draggedShard;
    private float dragOffsetX, dragOffsetY;
    private float smoothDragVx, smoothDragVy;
    private boolean passportNearRift;

    // ==================== 零 GC 碎玻璃晶碴 & 冲击波池 ====================

    public static final int MAX_SPLINTERS = 96;
    public final float[] spX = new float[MAX_SPLINTERS];
    public final float[] spY = new float[MAX_SPLINTERS];
    public final float[] spVx = new float[MAX_SPLINTERS];
    public final float[] spVy = new float[MAX_SPLINTERS];
    public final float[] spAngle = new float[MAX_SPLINTERS];
    public final float[] spOmega = new float[MAX_SPLINTERS];
    public final float[] spSize = new float[MAX_SPLINTERS];
    public final float[] spAge = new float[MAX_SPLINTERS];
    public final float[] spLife = new float[MAX_SPLINTERS];
    public final int[] spColor = new int[MAX_SPLINTERS];
    private int spCursor;

    public static final int MAX_WAVES = 14;
    public final float[] waveX = new float[MAX_WAVES];
    public final float[] waveY = new float[MAX_WAVES];
    public final float[] waveMaxR = new float[MAX_WAVES];
    public final float[] waveAge = new float[MAX_WAVES];
    public final float[] waveLife = new float[MAX_WAVES];
    public final int[] waveColor = new int[MAX_WAVES];
    private int waveCursor;

    // 18 条主放射裂纹终点归一化角度与弯折
    public static final int CRACK_RAYS = 18;
    public final float[] crackAngles = new float[CRACK_RAYS];
    public final float[] crackMidBend = new float[CRACK_RAYS];
    public final float[] crackReach = new float[CRACK_RAYS];

    private long lastCollisionSoundMs;
    private long lastBounceSoundMs;
    private int rng = 0x7A41C93D;

    public MirrorShardEngine() {
        buildShardTopology();
        for (int i = 0; i < CRACK_RAYS; i++) {
            crackAngles[i] = (float) (i * Math.PI * 2.0 / CRACK_RAYS + (nextFloat() - 0.5F) * 0.16F);
            crackMidBend[i] = (nextFloat() - 0.5F) * 0.24F;
            crackReach[i] = 0.42F + nextFloat() * 0.36F;
        }
    }

    /** 构造 20 块形态独一无二的锐利多边形碎镜（彻底零矩形、星爆放射拓扑）。 */
    private void buildShardTopology() {
        shards.clear();
        // 0. 中心主弹孔时间裂隙核（参加本局 / 退出本局）
        addShard("participation", Tier.CENTER_CORE, 0.50F, 0.485F, 0.0F, 2.8F,
                new float[]{0.00F, 0.92F, 0.78F, 0.18F, -0.76F, -0.96F},
                new float[]{-0.96F, -0.44F, 0.52F, 0.98F, 0.60F, -0.36F});

        // 1~6. 内环 6 块巨幅不规则黑曜石主碎镜（6 大核心入口）
        addShard("role_cards", Tier.INNER_MAJOR, 0.305F, 0.305F, -4.2F, 1.85F,
                new float[]{-0.96F, 0.22F, 0.98F, 0.84F, -0.35F, -1.02F},
                new float[]{-0.76F, -0.96F, -0.52F, 0.78F, 0.96F, 0.48F});
        addShard("warehouse", Tier.INNER_MAJOR, 0.50F, 0.245F, 1.8F, 1.85F,
                new float[]{-0.88F, -0.10F, 0.96F, 0.90F, 0.12F, -0.98F},
                new float[]{-0.86F, -0.98F, -0.70F, 0.66F, 0.96F, 0.58F});
        addShard("shop", Tier.INNER_MAJOR, 0.695F, 0.305F, 4.4F, 1.85F,
                new float[]{-0.94F, 0.36F, 1.02F, 0.82F, -0.24F, -0.92F},
                new float[]{-0.56F, -0.96F, -0.40F, 0.78F, 0.94F, 0.66F});
        addShard("lottery", Tier.INNER_MAJOR, 0.695F, 0.645F, -3.8F, 1.85F,
                new float[]{-0.92F, 0.20F, 1.00F, 0.88F, -0.38F, -0.98F},
                new float[]{-0.78F, -0.94F, -0.46F, 0.74F, 0.96F, 0.44F});
        addShard("accessories", Tier.INNER_MAJOR, 0.50F, 0.715F, -1.6F, 1.85F,
                new float[]{-0.96F, 0.08F, 0.94F, 0.86F, -0.16F, -0.90F},
                new float[]{-0.68F, -0.96F, -0.74F, 0.76F, 0.94F, 0.68F});
        addShard("role_rate_up", Tier.INNER_MAJOR, 0.305F, 0.645F, 3.6F, 1.85F,
                new float[]{-0.98F, 0.34F, 0.96F, 0.80F, -0.28F, -0.94F},
                new float[]{-0.52F, -0.94F, -0.68F, 0.72F, 0.96F, 0.64F});

        // 7~19. 外环 13 块锐利放射卫星碎镜（全覆盖其余 13 项大厅功能）
        addShard("player_stats", Tier.OUTER_SATELLITE, 0.125F, 0.245F, -5.0F, 1.35F,
                new float[]{-0.98F, 0.28F, 1.04F, 0.86F, -0.44F, -0.96F},
                new float[]{-0.82F, -0.98F, -0.44F, 0.82F, 0.96F, 0.52F});
        addShard("role_introduce", Tier.OUTER_SATELLITE, 0.115F, 0.475F, 3.2F, 1.0F,
                new float[]{-0.94F, 0.42F, 1.00F, 0.74F, -0.82F},
                new float[]{-0.74F, -0.94F, 0.12F, 0.92F, 0.76F});
        addShard("resume", Tier.OUTER_SATELLITE, 0.135F, 0.695F, -3.4F, 1.25F,
                new float[]{-0.98F, 0.32F, 1.02F, 0.84F, -0.34F, -0.94F},
                new float[]{-0.64F, -0.96F, -0.34F, 0.86F, 0.92F, 0.56F});
        addShard("map_rotation", Tier.OUTER_SATELLITE, 0.315F, 0.105F, -2.5F, 1.0F,
                new float[]{-0.98F, 0.14F, 0.98F, 0.82F, -0.78F},
                new float[]{-0.62F, -0.96F, -0.58F, 0.88F, 0.86F});
        addShard("announcements", Tier.OUTER_SATELLITE, 0.685F, 0.105F, 2.6F, 1.0F,
                new float[]{-0.92F, 0.24F, 1.00F, 0.86F, -0.78F},
                new float[]{-0.78F, -0.94F, -0.44F, 0.86F, 0.82F});
        addShard("mail", Tier.OUTER_SATELLITE, 0.875F, 0.215F, 4.6F, 1.15F,
                new float[]{-0.94F, 0.36F, 1.00F, 0.86F, -0.36F, -0.96F},
                new float[]{-0.74F, -0.96F, -0.38F, 0.82F, 0.94F, 0.46F});
        addShard("events", Tier.OUTER_SATELLITE, 0.888F, 0.385F, -3.0F, 1.0F,
                new float[]{-0.96F, 0.28F, 0.98F, 0.80F, -0.84F},
                new float[]{-0.82F, -0.92F, 0.04F, 0.94F, 0.72F});
        addShard("yuren_tutorial", Tier.OUTER_SATELLITE, 0.885F, 0.555F, 3.8F, 1.0F,
                new float[]{-0.92F, 0.34F, 1.00F, 0.76F, -0.88F},
                new float[]{-0.66F, -0.94F, -0.22F, 0.92F, 0.80F});
        addShard("client_options", Tier.OUTER_SATELLITE, 0.875F, 0.725F, -4.0F, 1.0F,
                new float[]{-0.96F, 0.16F, 0.98F, 0.86F, -0.74F},
                new float[]{-0.78F, -0.96F, -0.36F, 0.86F, 0.84F});
        addShard("disconnect", Tier.OUTER_SATELLITE, 0.225F, 0.900F, 2.4F, 0.95F,
                new float[]{-0.94F, 0.22F, 0.98F, 0.78F, -0.82F},
                new float[]{-0.72F, -0.94F, -0.46F, 0.88F, 0.82F});
        addShard("role_rotation", Tier.OUTER_SATELLITE, 0.390F, 0.905F, -2.0F, 0.95F,
                new float[]{-0.96F, 0.08F, 0.96F, 0.84F, -0.80F},
                new float[]{-0.68F, -0.94F, -0.56F, 0.88F, 0.82F});
        addShard("game_management", Tier.OUTER_SATELLITE, 0.555F, 0.905F, 2.2F, 0.95F,
                new float[]{-0.94F, 0.24F, 0.98F, 0.80F, -0.84F},
                new float[]{-0.74F, -0.94F, -0.50F, 0.86F, 0.84F});
        addShard("gameplay_tips", Tier.OUTER_SATELLITE, 0.725F, 0.900F, -2.8F, 1.0F,
                new float[]{-0.96F, 0.18F, 0.98F, 0.84F, -0.78F},
                new float[]{-0.66F, -0.96F, -0.48F, 0.88F, 0.82F});
    }

    private void addShard(String id, Tier tier, float nx, float ny, float tiltDeg, float mass,
                          float[] ux, float[] uy) {
        shards.add(new Shard(shards.size(), id, tier, nx, ny, tiltDeg, mass, ux, uy));
    }

    /** 适配任意窗口尺寸并更新多边形实际像素顶点。 */
    public void layout(int width, int height, boolean snapPositions) {
        this.screenW = Math.max(320, width);
        this.screenH = Math.max(200, height);
        float scaleRef = Math.min(screenW / 640.0F, screenH / 360.0F);
        float innerW = Mth.clamp(50.0F * scaleRef, 36.0F, 88.0F);
        float innerH = Mth.clamp(29.0F * scaleRef, 22.0F, 52.0F);
        float outerW = Mth.clamp(43.0F * scaleRef, 30.0F, 74.0F);
        float outerH = Mth.clamp(19.5F * scaleRef, 14.0F, 34.0F);
        float coreR = Mth.clamp(38.0F * scaleRef, 26.0F, 64.0F);

        for (Shard s : shards) {
            s.anchorX = screenW * s.normX;
            s.anchorY = screenH * s.normY;
            if (s.tier == Tier.CENTER_CORE) {
                s.halfW = coreR;
                s.halfH = coreR * 0.94F;
            } else if (s.tier == Tier.INNER_MAJOR) {
                s.halfW = innerW;
                s.halfH = innerH;
            } else if ("player_stats".equals(s.id)) {
                s.halfW = outerW * 1.24F;
                s.halfH = outerH * 1.42F;
            } else if ("resume".equals(s.id)) {
                s.halfW = outerW * 1.12F;
                s.halfH = outerH * 1.18F;
            } else {
                s.halfW = outerW;
                s.halfH = outerH;
            }
            float maxDist = 10.0F;
            for (int i = 0; i < s.shapeUx.length; i++) {
                s.vx[i] = s.shapeUx[i] * s.halfW;
                s.vy[i] = s.shapeUy[i] * s.halfH;
                maxDist = Math.max(maxDist, Mth.sqrt(s.vx[i] * s.vx[i] + s.vy[i] * s.vy[i]));
            }
            s.collisionRadius = maxDist * 0.84F;
            if (snapPositions) {
                s.x = s.anchorX;
                s.y = s.anchorY;
                s.velX = 0.0F;
                s.velY = 0.0F;
                s.angle = s.baseTiltRad;
                s.omega = 0.0F;
            }
        }
    }

    /** 触发开场“左轮一枪击碎午夜之镜”破屏动效！ */
    public void triggerOpeningShatter(boolean motionEnabled) {
        openElapsed = 0.0F;
        closing = false;
        closeProgress = 0.0F;
        introShotFired = true;
        float cx = screenW * 0.50F;
        float cy = screenH * 0.485F;
        if (!motionEnabled) {
            openElapsed = 1.0F;
            return;
        }
        // 子弹从左下左轮弹巢射向屏幕中心
        spawnBulletTrace(screenW * 0.07F, screenH * 0.88F, cx, cy);
        spawnWave(cx, cy, Math.max(screenW, screenH) * 0.62F, 0.52F, SRETheme.GILT);
        spawnSplinters(cx, cy, 34, 340.0F, SRETheme.GILT);
        triggerShake(0.28F, 4.2F);

        // 给所有碎镜注入极有冲击力的径向微爆初速度（0.35s 内自动稳稳收停在星图锚点！）
        for (Shard s : shards) {
            if (s.tier == Tier.CENTER_CORE) {
                s.hitFlash = 1.0F;
                continue;
            }
            float dx = s.anchorX - cx;
            float dy = s.anchorY - cy;
            float dist = Math.max(1.0F, Mth.sqrt(dx * dx + dy * dy));
            float push = s.tier == Tier.INNER_MAJOR ? 185.0F : 140.0F;
            s.x = Mth.lerp(0.68F, cx, s.anchorX);
            s.y = Mth.lerp(0.68F, cy, s.anchorY);
            s.velX = (dx / dist) * push;
            s.velY = (dy / dist) * push;
            s.omega = (nextFloat() - 0.5F) * 2.8F;
            s.hitFlash = 0.72F;
            s.freeFlightTimer = 0.0F; // 立刻被柔和锚点弹簧稳稳接住，0.35s 即可精准点击！
        }
    }

    /** 触发《信条》式时间倒流逆碎裂关屏，0.22s 内飞合拼圆！ */
    public void beginReverseClose(boolean motionEnabled) {
        if (closing) {
            return;
        }
        closing = true;
        closeProgress = motionEnabled ? 0.0F : 1.0F;
        blackHoleActive = false;
        rightButtonDown = false;
        draggedShard = null;
        if (motionEnabled) {
            spawnWave(screenW * 0.50F, screenH * 0.485F, Math.max(screenW, screenH) * 0.45F, 0.24F, 0xFF9CD8FF);
        }
    }

    public boolean isClosing() { return closing; }
    public boolean isCloseFinished() { return closing && closeProgress >= 1.0F; }
    public float closeProgress() { return closeProgress; }
    public float openElapsed() { return openElapsed; }

    // ==================== 主物理步进（2D 刚体 + 碰撞 + 黑洞 + 重力 + 弹壳） ====================

    public void update(float dt, float mouseX, float mouseY, @Nullable Shard hoveredShard,
                       boolean motion, SoundSink sounds) {
        float safeDt = Mth.clamp(dt, 0.001F, 0.045F);
        openElapsed += safeDt;

        if (closing) {
            closeProgress = Math.min(1.0F, closeProgress + safeDt / 0.22F);
            float cx = screenW * 0.50F;
            float cy = screenH * 0.485F;
            float pull = SRETheme.easeInOutCubic(closeProgress);
            for (Shard s : shards) {
                s.x = Mth.lerp(pull * 0.45F, s.x, Mth.lerp(0.55F, s.anchorX, cx));
                s.y = Mth.lerp(pull * 0.45F, s.y, Mth.lerp(0.55F, s.anchorY, cy));
                s.angle = SRETheme.approach(s.angle, 0.0F, safeDt, 18.0F);
                s.scale = Mth.lerp(pull, s.scale, 0.88F);
            }
            updateEffects(safeDt, sounds);
            return;
        }

        // 右键长按 ≥ 0.20s 自动坍缩为午夜引力黑洞奇点！
        if (rightButtonDown && !blackHoleActive && System.currentTimeMillis() - rightPressMs >= 200L) {
            blackHoleActive = true;
            blackHoleX = mouseX;
            blackHoleY = mouseY;
        }
        if (blackHoleActive) {
            blackHoleX = SRETheme.approach(blackHoleX, mouseX, safeDt, 20.0F);
            blackHoleY = SRETheme.approach(blackHoleY, mouseY, safeDt, 20.0F);
            blackHoleStrength = SRETheme.approach(blackHoleStrength, 1.0F, safeDt, 9.0F);
            blackHoleSpinDeg = (blackHoleSpinDeg + safeDt * 340.0F) % 360.0F;
            // 吸入鎏金星尘
            if (motion && nextFloat() < 0.85F) {
                float a = nextFloat() * Mth.TWO_PI;
                float dist = 75.0F + nextFloat() * 145.0F;
                float sx = blackHoleX + Mth.cos(a) * dist;
                float sy = blackHoleY + Mth.sin(a) * dist;
                spawnSplinter(sx, sy, (blackHoleX - sx) * 2.6F - Mth.sin(a) * 140.0F,
                        (blackHoleY - sy) * 2.6F + Mth.cos(a) * 140.0F,
                        1.8F + nextFloat() * 2.2F, 0.45F, SRETheme.GILT);
            }
        } else {
            blackHoleStrength = SRETheme.approach(blackHoleStrength, 0.0F, safeDt, 12.0F);
        }

        // 左轮弹巢旋转与甩巢换弹推进
        cylinderAngleDeg = SRETheme.approach(cylinderAngleDeg, cylinderTargetDeg, safeDt, 18.0F);
        if (reloadTimer > 0.0F) {
            reloadTimer = Math.max(0.0F, reloadTimer - safeDt);
            reloadSwingOut = SRETheme.approach(reloadSwingOut, reloadTimer > 0.22F ? 1.0F : 0.0F, safeDt, 16.0F);
            if (reloadTimer <= 0.0F) {
                ammo = MAX_AMMO;
            }
        } else {
            reloadSwingOut = SRETheme.approach(reloadSwingOut, 0.0F, safeDt, 16.0F);
        }
        if (muzzleFlash > 0.0F) {
            muzzleFlash = Math.max(0.0F, muzzleFlash - safeDt * 7.5F);
        }
        if (shakeTime > 0.0F) {
            shakeTime = Math.max(0.0F, shakeTime - safeDt);
        }

        // 检查是否把护照碎镜拖到了中心弹孔附近
        passportNearRift = false;
        Shard centerCore = shards.get(0);
        if (draggedShard != null && "player_stats".equals(draggedShard.id)) {
            float dx = draggedShard.x - centerCore.x;
            float dy = draggedShard.y - centerCore.y;
            passportNearRift = (dx * dx + dy * dy) <= Math.pow(centerCore.collisionRadius + draggedShard.collisionRadius * 0.7F, 2);
        }

        // === 推进全部 20 块碎镜刚体受力 ===
        for (int i = 0; i < shards.size(); i++) {
            Shard s = shards.get(i);
            boolean isHovered = (s == hoveredShard) && !blackHoleActive && draggedShard == null;
            boolean isDragged = (s == draggedShard);

            s.hover = motion ? SRETheme.approach(s.hover, isHovered ? 1.0F : 0.0F, safeDt, 15.0F)
                    : (isHovered ? 1.0F : 0.0F);
            if (s.hitFlash > 0.0F) {
                s.hitFlash = Math.max(0.0F, s.hitFlash - safeDt * 3.2F);
            }
            if (s.freeFlightTimer > 0.0F) {
                s.freeFlightTimer = Math.max(0.0F, s.freeFlightTimer - safeDt);
            }

            float targetScale = isDragged ? 1.12F : (1.0F + s.hover * 0.12F);
            s.scale = motion ? SRETheme.approach(s.scale, targetScale, safeDt, 16.0F) : targetScale;

            if (!motion) {
                s.x = s.anchorX;
                s.y = s.anchorY;
                s.angle = isHovered ? 0.0F : s.baseTiltRad;
                s.velX = 0; s.velY = 0; s.omega = 0;
                continue;
            }

            if (isDragged) {
                float targetX = mouseX + dragOffsetX;
                float targetY = mouseY + dragOffsetY;
                float instVx = (targetX - s.x) / safeDt;
                float instVy = (targetY - s.y) / safeDt;
                smoothDragVx = Mth.lerp(0.35F, smoothDragVx, Mth.clamp(instVx, -1400.0F, 1400.0F));
                smoothDragVy = Mth.lerp(0.35F, smoothDragVy, Mth.clamp(instVy, -1400.0F, 1400.0F));
                s.x = targetX;
                s.y = targetY;
                s.velX = smoothDragVx;
                s.velY = smoothDragVy;
                s.angle = SRETheme.approach(s.angle, Mth.clamp(smoothDragVx * 0.00045F, -0.45F, 0.45F), safeDt, 14.0F);
                s.omega = 0.0F;
                continue;
            }

            if (blackHoleActive) {
                // 午夜黑洞向心引力 + 高速星漩切向角动量！
                float dx = blackHoleX - s.x;
                float dy = blackHoleY - s.y;
                float dist = Mth.sqrt(dx * dx + dy * dy);
                float safeD = Math.max(26.0F, dist);
                float nx = dx / safeD;
                float ny = dy / safeD;
                float tx = -ny;
                float ty = nx;
                float pullF = (1450.0F + safeD * 3.8F) / s.mass;
                float swirlF = (980.0F + Math.min(260.0F, safeD) * 2.2F) / s.mass;
                if (dist < 42.0F) {
                    pullF = -420.0F; // 防止重叠坍缩成单点，形成环绕吸积盘！
                }
                s.velX += (nx * pullF + tx * swirlF) * safeDt;
                s.velY += (ny * pullF + ty * swirlF) * safeDt;
                s.velX *= (1.0F - Math.min(0.9F, safeDt * 1.85F));
                s.velY *= (1.0F - Math.min(0.9F, safeDt * 1.85F));
                s.omega += (6.2F / s.mass) * safeDt;
                s.omega = Mth.clamp(s.omega, -9.0F, 9.0F);
                s.freeFlightTimer = 0.6F;
            } else if (gravityMode && s.tier != Tier.CENTER_CORE) {
                // 1G 重力积木堆模式！
                s.velY += 1380.0F * safeDt;
                s.velX *= (1.0F - Math.min(0.9F, safeDt * 0.45F));
                s.velY *= (1.0F - Math.min(0.9F, safeDt * 0.25F));
                s.omega *= (1.0F - Math.min(0.9F, safeDt * 0.85F));
            } else if (s.freeFlightTimer > 0.0F) {
                // 刚被枪击/砸飞/黑洞炸飞：纯太空惯性飞行碰撞期！
                s.velX *= (1.0F - Math.min(0.9F, safeDt * 0.95F));
                s.velY *= (1.0F - Math.min(0.9F, safeDt * 0.95F));
                s.omega *= (1.0F - Math.min(0.9F, safeDt * 0.80F));
            } else {
                // 温柔的星图引力丝回归 + 微弱呼吸漂浮 + 邻镜轻让位
                float floatY = Mth.sin(openElapsed * 1.45F + s.index * 0.87F) * 2.2F;
                float floatX = Mth.cos(openElapsed * 1.05F + s.index * 1.23F) * 1.4F;
                float targetX = s.anchorX + floatX;
                float targetY = s.anchorY + floatY;
                if (hoveredShard != null && hoveredShard != s && hoveredShard.hover > 0.1F) {
                    float rx = s.anchorX - hoveredShard.anchorX;
                    float ry = s.anchorY - hoveredShard.anchorY;
                    float d = Mth.sqrt(rx * rx + ry * ry);
                    if (d > 1.0F && d < 175.0F) {
                        float repel = (1.0F - d / 175.0F) * 7.5F * hoveredShard.hover;
                        targetX += (rx / d) * repel;
                        targetY += (ry / d) * repel;
                    }
                }
                float springK = s.tier == Tier.CENTER_CORE ? 42.0F : 28.0F;
                float damp = 7.4F;
                s.velX += ((targetX - s.x) * springK - s.velX * damp) * safeDt;
                s.velY += ((targetY - s.y) * springK - s.velY * damp) * safeDt;

                float targetAng = isHovered ? 0.0F : s.baseTiltRad;
                float angDiff = wrapAngle(targetAng - s.angle);
                s.omega += (angDiff * 30.0F - s.omega * 6.8F) * safeDt;
            }

            s.x += s.velX * safeDt;
            s.y += s.velY * safeDt;
            s.angle = wrapAngle(s.angle + s.omega * safeDt);

            // 屏幕四壁弹性反弹（砸墙会旋转+冒玻璃碴！）
            float padX = s.collisionRadius * 0.72F + 4.0F;
            float padY = s.collisionRadius * 0.72F + 4.0F;
            float restitution = gravityMode ? 0.42F : 0.72F;
            if (s.x < padX) {
                s.x = padX;
                s.velX = Math.abs(s.velX) * restitution;
                s.omega += s.velY * 0.004F;
            } else if (s.x > screenW - padX) {
                s.x = screenW - padX;
                s.velX = -Math.abs(s.velX) * restitution;
                s.omega -= s.velY * 0.004F;
            }
            if (s.y < padY) {
                s.y = padY;
                s.velY = Math.abs(s.velY) * restitution;
            } else if (s.y > screenH - padY) {
                s.y = screenH - padY;
                float impact = Math.abs(s.velY);
                s.velY = -impact * restitution;
                if (gravityMode) {
                    s.velX *= 0.86F;
                    s.omega *= 0.78F;
                }
                if (impact > 180.0F) {
                    onImpactJuice(s.x, screenH - 4.0F, impact, sounds);
                }
            }
        }

        // === 全部碎镜 2D 刚体两两台球弹性碰撞 ===
        resolveShardCollisions(sounds);

        // === 推进弹壳、曳光、碎晶与冲击波 ===
        updateEffects(safeDt, sounds);
    }

    private void resolveShardCollisions(SoundSink sounds) {
        int n = shards.size();
        for (int i = 0; i < n; i++) {
            Shard a = shards.get(i);
            for (int j = i + 1; j < n; j++) {
                Shard b = shards.get(j);
                boolean aDynamic = a.freeFlightTimer > 0.0F || gravityMode || blackHoleActive || a == draggedShard;
                boolean bDynamic = b.freeFlightTimer > 0.0F || gravityMode || blackHoleActive || b == draggedShard;
                if (!aDynamic && !bDynamic) {
                    continue;
                }
                float dx = b.x - a.x;
                float dy = b.y - a.y;
                float minDist = (a.collisionRadius + b.collisionRadius) * 0.78F;
                float distSq = dx * dx + dy * dy;
                if (distSq >= minDist * minDist || distSq < 0.0001F) {
                    continue;
                }
                float dist = Mth.sqrt(distSq);
                float nx = dx / dist;
                float ny = dy / dist;
                float overlap = minDist - dist;

                float invMa = (a == draggedShard || (gravityMode && a.tier == Tier.CENTER_CORE)) ? 0.0F : 1.0F / a.mass;
                float invMb = (b == draggedShard || (gravityMode && b.tier == Tier.CENTER_CORE)) ? 0.0F : 1.0F / b.mass;
                float invSum = invMa + invMb;
                if (invSum <= 0.0001F) {
                    continue;
                }

                // 位置分离防粘连
                a.x -= nx * overlap * (invMa / invSum);
                a.y -= ny * overlap * (invMa / invSum);
                b.x += nx * overlap * (invMb / invSum);
                b.y += ny * overlap * (invMb / invSum);

                // 法向相对速度与冲量求解
                float rvx = b.velX - a.velX;
                float rvy = b.velY - a.velY;
                float velAlongNormal = rvx * nx + rvy * ny;
                if (velAlongNormal > 0.0F) {
                    continue;
                }
                float e = gravityMode ? 0.45F : 0.84F;
                float impulse = -(1.0F + e) * velAlongNormal / invSum;
                float ix = impulse * nx;
                float iy = impulse * ny;

                a.velX -= ix * invMa;
                a.velY -= iy * invMa;
                b.velX += ix * invMb;
                b.velY += iy * invMb;

                // 注入碰撞自转与连锁自由飞行期（一枪轰飞一块，撞到别人别人也被撞飞！）
                float impactSpeed = -velAlongNormal;
                if (impactSpeed > 65.0F) {
                    float spinKick = Mth.clamp(impactSpeed * 0.012F, 0.8F, 6.5F);
                    a.omega += (nextFloat() > 0.5F ? spinKick : -spinKick) * invMa;
                    b.omega += (nextFloat() > 0.5F ? spinKick : -spinKick) * invMb;
                    if (!gravityMode && impactSpeed > 110.0F) {
                        if (a.tier != Tier.CENTER_CORE) a.freeFlightTimer = Math.max(a.freeFlightTimer, 1.45F);
                        if (b.tier != Tier.CENTER_CORE) b.freeFlightTimer = Math.max(b.freeFlightTimer, 1.45F);
                    }
                    a.hitFlash = Math.max(a.hitFlash, Math.min(1.0F, impactSpeed / 360.0F));
                    b.hitFlash = Math.max(b.hitFlash, Math.min(1.0F, impactSpeed / 360.0F));
                    onImpactJuice(a.x + nx * a.collisionRadius * 0.7F,
                            a.y + ny * a.collisionRadius * 0.7F, impactSpeed, sounds);
                }
            }
        }
    }

    private void onImpactJuice(float cx, float cy, float impactSpeed, SoundSink sounds) {
        int count = impactSpeed > 300.0F ? 8 : 4;
        spawnSplinters(cx, cy, count, Math.min(280.0F, impactSpeed * 0.55F),
                impactSpeed > 260.0F ? SRETheme.GILT : 0xFFCFE8FF);
        long now = System.currentTimeMillis();
        if (sounds != null && impactSpeed > 115.0F && now - lastCollisionSoundMs >= 55L) {
            lastCollisionSoundMs = now;
            sounds.onShardCollision(Mth.clamp(impactSpeed / 520.0F, 0.20F, 1.0F));
        }
    }

    private void updateEffects(float dt, SoundSink sounds) {
        // 物理黄铜弹壳抛飞与落地弹性弹跳！
        for (int i = 0; i < MAX_SHELLS; i++) {
            if (shellLife[i] <= 0.0F) continue;
            shellAge[i] += dt;
            if (shellAge[i] >= shellLife[i]) {
                shellLife[i] = 0.0F;
                continue;
            }
            shellVy[i] += 1180.0F * dt;
            shellX[i] += shellVx[i] * dt;
            shellY[i] += shellVy[i] * dt;
            shellAngle[i] += shellOmega[i] * dt;
            float floorY = screenH - 7.0F;
            if (shellY[i] > floorY) {
                shellY[i] = floorY;
                float bounce = Math.abs(shellVy[i]);
                shellVy[i] = -bounce * 0.46F;
                shellVx[i] *= 0.76F;
                shellOmega[i] *= 0.65F;
                long now = System.currentTimeMillis();
                if (sounds != null && bounce > 95.0F && now - lastBounceSoundMs >= 50L) {
                    lastBounceSoundMs = now;
                    sounds.onShellBounce(Mth.clamp(bounce / 420.0F, 0.25F, 1.0F));
                }
            }
        }
        // 子弹曳光
        for (int i = 0; i < MAX_TRACES; i++) {
            if (traceLife[i] <= 0.0F) continue;
            traceAge[i] += dt;
            if (traceAge[i] >= traceLife[i]) traceLife[i] = 0.0F;
        }
        // 碎玻璃晶碴与火星
        for (int i = 0; i < MAX_SPLINTERS; i++) {
            if (spLife[i] <= 0.0F) continue;
            spAge[i] += dt;
            if (spAge[i] >= spLife[i]) {
                spLife[i] = 0.0F;
                continue;
            }
            spX[i] += spVx[i] * dt;
            spY[i] += spVy[i] * dt;
            spVy[i] += (blackHoleActive ? 0.0F : 220.0F) * dt;
            spVx[i] *= (1.0F - Math.min(0.9F, dt * 1.4F));
            spAngle[i] += spOmega[i] * dt;
        }
        // 冲击波光环
        for (int i = 0; i < MAX_WAVES; i++) {
            if (waveLife[i] <= 0.0F) continue;
            waveAge[i] += dt;
            if (waveAge[i] >= waveLife[i]) waveLife[i] = 0.0F;
        }
    }

    // ==================== 玩家物理交互动作 ====================

    @Nullable
    public Shard pickShard(double mouseX, double mouseY) {
        // 倒序遍历使视觉最上层（或刚悬停/拖拽的）优先命中
        if (draggedShard != null && draggedShard.contains(mouseX, mouseY)) {
            return draggedShard;
        }
        for (int i = shards.size() - 1; i >= 0; i--) {
            Shard s = shards.get(i);
            if (s.contains(mouseX, mouseY)) {
                return s;
            }
        }
        return null;
    }

    public void beginDrag(Shard shard, double mouseX, double mouseY) {
        draggedShard = shard;
        dragOffsetX = shard.x - (float) mouseX;
        dragOffsetY = shard.y - (float) mouseY;
        smoothDragVx = 0.0F;
        smoothDragVy = 0.0F;
    }

    /** 松开抓举碎镜：返回 true 表示刚把「头等护照」扔进了中心弹孔触发参战切换！ */
    public boolean releaseDrag() {
        if (draggedShard == null) {
            return false;
        }
        Shard s = draggedShard;
        draggedShard = null;
        boolean droppedPassportIntoRift = passportNearRift && "player_stats".equals(s.id);
        passportNearRift = false;

        if (droppedPassportIntoRift) {
            Shard core = shards.get(0);
            s.velX = (s.anchorX - core.x) * 2.4F;
            s.velY = (s.anchorY - core.y) * 2.4F;
            s.freeFlightTimer = 0.35F;
            pulseRiftShockwave(SRETheme.GILT);
            return true;
        }

        // 把鼠标甩动速度全额注入 2D 刚体，当保龄球狠砸全场！
        float speed = Mth.sqrt(smoothDragVx * smoothDragVx + smoothDragVy * smoothDragVy);
        s.velX = smoothDragVx * 1.15F;
        s.velY = smoothDragVy * 1.15F;
        s.omega = Mth.clamp(smoothDragVx * 0.008F, -8.5F, 8.5F);
        if (speed > 110.0F && s.tier != Tier.CENTER_CORE) {
            s.freeFlightTimer = 2.0F;
        }
        return false;
    }

    public void beginRightAction(double mouseX, double mouseY) {
        rightButtonDown = true;
        rightPressMs = System.currentTimeMillis();
        blackHoleX = (float) mouseX;
        blackHoleY = (float) mouseY;
    }

    public enum RightReleaseOutcome {
        NONE,
        FIRED_SHOT,
        FIRED_CENTER_RIFT,
        DRY_CLICK_RELOADING,
        BLACK_HOLE_SUPERNOVA
    }

    /** 松开鼠标右键：短按 = 6 发左轮实弹射击，长按 = 引力黑洞超新星大爆发！ */
    public RightReleaseOutcome releaseRightAction(double mouseX, double mouseY, float cylinderX, float cylinderY,
                                                  SoundSink sounds) {
        if (!rightButtonDown) {
            return RightReleaseOutcome.NONE;
        }
        rightButtonDown = false;
        if (blackHoleActive) {
            blackHoleActive = false;
            detonateBlackHoleSupernova();
            return RightReleaseOutcome.BLACK_HOLE_SUPERNOVA;
        }
        return fireRevolverShot((float) mouseX, (float) mouseY, cylinderX, cylinderY, sounds);
    }

    private RightReleaseOutcome fireRevolverShot(float targetX, float targetY,
                                                 float originX, float originY, SoundSink sounds) {
        if (reloadTimer > 0.0F || ammo <= 0) {
            return RightReleaseOutcome.DRY_CLICK_RELOADING;
        }
        ammo--;
        cylinderTargetDeg += 60.0F;
        muzzleFlash = 1.0F;
        muzzleX = originX;
        muzzleY = originY;
        spawnBulletTrace(originX, originY, targetX, targetY);
        spawnWave(targetX, targetY, 64.0F, 0.34F, SRETheme.GILT);
        spawnSplinters(targetX, targetY, 18, 360.0F, SRETheme.GILT);
        triggerShake(0.18F, 3.6F);

        Shard hit = pickShard(targetX, targetY);
        boolean hitCenter = false;
        if (hit != null) {
            hit.hitFlash = 1.0F;
            if (hit.tier == Tier.CENTER_CORE) {
                hitCenter = true;
                pulseRiftShockwave(SRETheme.GILT);
            } else {
                // 猛烈实弹冲击：把命中碎镜按弹道方向轰飞自转！
                float dx = targetX - originX;
                float dy = targetY - originY;
                float d = Math.max(1.0F, Mth.sqrt(dx * dx + dy * dy));
                float offX = targetX - hit.x;
                float offY = targetY - hit.y;
                float kick = 760.0F / hit.mass;
                hit.velX += (dx / d) * kick - offX * 2.4F;
                hit.velY += (dy / d) * kick - offY * 2.4F;
                hit.omega += Mth.clamp((offX * (dy / d) - offY * (dx / d)) * 0.25F, -11.0F, 11.0F);
                hit.freeFlightTimer = 2.15F;
            }
        } else {
            // 击中空气裂隙：对周围碎镜施加局部气浪冲击波！
            for (Shard s : shards) {
                if (s.tier == Tier.CENTER_CORE) continue;
                float dx = s.x - targetX;
                float dy = s.y - targetY;
                float d = Mth.sqrt(dx * dx + dy * dy);
                if (d > 1.0F && d < 165.0F) {
                    float f = (1.0F - d / 165.0F) * 440.0F / s.mass;
                    s.velX += (dx / d) * f;
                    s.velY += (dy / d) * f;
                    s.omega += (nextFloat() - 0.5F) * 6.5F;
                    s.freeFlightTimer = Math.max(s.freeFlightTimer, 1.55F);
                }
            }
        }

        // 打空第 6 发自动触发甩巢抛壳换弹！
        if (ammo <= 0) {
            triggerManualReload(originX, originY, sounds);
        }
        return hitCenter ? RightReleaseOutcome.FIRED_CENTER_RIFT : RightReleaseOutcome.FIRED_SHOT;
    }

    /** 手动或打空后触发甩巢抛壳换弹：把已打出的空弹壳全部物理抛出落地弹跳！ */
    public boolean triggerManualReload(float originX, float originY, @Nullable SoundSink sounds) {
        if (reloadTimer > 0.0F || ammo >= MAX_AMMO) {
            return false;
        }
        int spent = MAX_AMMO - ammo;
        reloadTimer = 0.78F;
        cylinderTargetDeg += 180.0F;
        for (int i = 0; i < spent; i++) {
            int idx = shellCursor;
            shellCursor = (shellCursor + 1) % MAX_SHELLS;
            shellX[idx] = originX + (nextFloat() - 0.5F) * 14.0F;
            shellY[idx] = originY + (nextFloat() - 0.5F) * 10.0F;
            shellVx[idx] = 85.0F + nextFloat() * 195.0F;
            shellVy[idx] = -210.0F - nextFloat() * 175.0F;
            shellAngle[idx] = nextFloat() * Mth.TWO_PI;
            shellOmega[idx] = 6.0F + nextFloat() * 12.0F;
            shellAge[idx] = 0.0F;
            shellLife[idx] = 2.4F + nextFloat() * 0.8F;
        }
        if (sounds != null) {
            sounds.onAutoReloadStart();
        }
        return true;
    }

    private void detonateBlackHoleSupernova() {
        spawnWave(blackHoleX, blackHoleY, Math.max(screenW, screenH) * 0.72F, 0.56F, 0xFFFFF4CC);
        spawnWave(blackHoleX, blackHoleY, Math.max(screenW, screenH) * 0.45F, 0.42F, 0xFFA580F5);
        spawnSplinters(blackHoleX, blackHoleY, 44, 520.0F, SRETheme.GILT);
        triggerShake(0.32F, 5.0F);
        for (Shard s : shards) {
            if (s.tier == Tier.CENTER_CORE) {
                s.hitFlash = 1.0F;
                continue;
            }
            float dx = s.x - blackHoleX;
            float dy = s.y - blackHoleY;
            float d = Mth.sqrt(dx * dx + dy * dy);
            float nx, ny;
            if (d < 4.0F) {
                float a = nextFloat() * Mth.TWO_PI;
                nx = Mth.cos(a);
                ny = Mth.sin(a);
            } else {
                nx = dx / d;
                ny = dy / d;
            }
            float blast = (520.0F + nextFloat() * 340.0F) / s.mass;
            s.velX = nx * blast;
            s.velY = ny * blast;
            s.omega = (nextFloat() - 0.5F) * 14.0F;
            s.freeFlightTimer = 2.15F;
            s.hitFlash = 0.85F;
        }
    }

    public void pulseRiftShockwave(int color) {
        Shard core = shards.get(0);
        spawnWave(core.x, core.y, Math.max(screenW, screenH) * 0.55F, 0.52F, color);
        spawnSplinters(core.x, core.y, 24, 300.0F, color);
        triggerShake(0.24F, 3.2F);
        for (Shard s : shards) {
            if (s == core) {
                s.hitFlash = 1.0F;
                continue;
            }
            float dx = s.x - core.x;
            float dy = s.y - core.y;
            float d = Math.max(1.0F, Mth.sqrt(dx * dx + dy * dy));
            s.velX += (dx / d) * 165.0F;
            s.velY += (dy / d) * 165.0F;
            s.hitFlash = 0.65F;
        }
    }

    public void shockLockedShard(String id) {
        for (Shard s : shards) {
            if (s.id.equals(id)) {
                s.omega += (nextFloat() > 0.5F ? 6.5F : -6.5F);
                s.velY -= 110.0F;
                s.hitFlash = 1.0F;
                spawnSplinters(s.x, s.y, 10, 180.0F, SRETheme.SIGNAL);
                break;
            }
        }
    }

    public boolean toggleGravityMode() {
        gravityMode = !gravityMode;
        if (gravityMode) {
            for (Shard s : shards) {
                if (s.tier != Tier.CENTER_CORE) {
                    s.velX += (nextFloat() - 0.5F) * 110.0F;
                    s.velY += -60.0F - nextFloat() * 80.0F;
                    s.omega += (nextFloat() - 0.5F) * 3.8F;
                }
            }
        } else {
            // 关闭重力：清除自由飞行计时，全屏碎镜优雅抗重力飘回星图列阵！
            for (Shard s : shards) {
                s.freeFlightTimer = 0.0F;
            }
            pulseRiftShockwave(0xFF9CD8FF);
        }
        return gravityMode;
    }

    public void cancelPointers() {
        rightButtonDown = false;
        blackHoleActive = false;
        draggedShard = null;
        passportNearRift = false;
    }

    // ==================== 特效生成器 ====================

    public void spawnBulletTrace(float x0, float y0, float x1, float y1) {
        int idx = traceCursor;
        traceCursor = (traceCursor + 1) % MAX_TRACES;
        traceX0[idx] = x0; traceY0[idx] = y0;
        traceX1[idx] = x1; traceY1[idx] = y1;
        traceAge[idx] = 0.0F;
        traceLife[idx] = 0.20F;
    }

    public void spawnWave(float x, float y, float maxR, float life, int color) {
        int idx = waveCursor;
        waveCursor = (waveCursor + 1) % MAX_WAVES;
        waveX[idx] = x; waveY[idx] = y;
        waveMaxR[idx] = maxR;
        waveAge[idx] = 0.0F;
        waveLife[idx] = life;
        waveColor[idx] = color;
    }

    public void spawnSplinters(float x, float y, int count, float maxSpeed, int color) {
        for (int i = 0; i < count; i++) {
            float a = nextFloat() * Mth.TWO_PI;
            float spd = 40.0F + nextFloat() * maxSpeed;
            int col = (i % 3 == 0) ? 0xFFEAF4FF : color;
            spawnSplinter(x, y, Mth.cos(a) * spd, Mth.sin(a) * spd,
                    2.2F + nextFloat() * 4.4F, 0.38F + nextFloat() * 0.45F, col);
        }
    }

    private void spawnSplinter(float x, float y, float vx, float vy, float size, float life, int color) {
        int idx = spCursor;
        spCursor = (spCursor + 1) % MAX_SPLINTERS;
        spX[idx] = x; spY[idx] = y;
        spVx[idx] = vx; spVy[idx] = vy;
        spAngle[idx] = nextFloat() * Mth.TWO_PI;
        spOmega[idx] = (nextFloat() - 0.5F) * 18.0F;
        spSize[idx] = size;
        spAge[idx] = 0.0F;
        spLife[idx] = life;
        spColor[idx] = color;
    }

    public void triggerShake(float duration, float amp) {
        shakeTime = Math.max(shakeTime, duration);
        shakeAmp = Math.max(shakeAmp, amp);
    }

    // ==================== 访问器 ====================

    public List<Shard> shards() { return shards; }
    public int ammo() { return ammo; }
    public float cylinderAngleDeg() { return cylinderAngleDeg; }
    public boolean isReloading() { return reloadTimer > 0.0F; }
    public float reloadSwingOut() { return reloadSwingOut; }
    public float muzzleFlash() { return muzzleFlash; }
    public float muzzleX() { return muzzleX; }
    public float muzzleY() { return muzzleY; }
    public boolean isBlackHoleActive() { return blackHoleActive; }
    public float blackHoleX() { return blackHoleX; }
    public float blackHoleY() { return blackHoleY; }
    public float blackHoleStrength() { return blackHoleStrength; }
    public float blackHoleSpinDeg() { return blackHoleSpinDeg; }
    public boolean isGravityMode() { return gravityMode; }
    @Nullable public Shard draggedShard() { return draggedShard; }
    public boolean isPassportNearRift() { return passportNearRift; }

    public float shakeX(float t) {
        if (shakeTime <= 0.001F) return 0.0F;
        float env = Math.min(1.0F, shakeTime / 0.22F);
        return Mth.sin(t * 92.0F) * shakeAmp * env;
    }

    public float shakeY(float t) {
        if (shakeTime <= 0.001F) return 0.0F;
        float env = Math.min(1.0F, shakeTime / 0.22F);
        return Mth.cos(t * 108.0F) * shakeAmp * 0.72F * env;
    }

    private float nextFloat() {
        int x = rng;
        x ^= x << 13;
        x ^= x >>> 17;
        x ^= x << 5;
        rng = x;
        return (x & 0x00FFFFFF) / (float) 0x01000000;
    }

    private static float wrapAngle(float a) {
        while (a > Mth.PI) a -= Mth.TWO_PI;
        while (a < -Mth.PI) a += Mth.TWO_PI;
        return a;
    }
}
