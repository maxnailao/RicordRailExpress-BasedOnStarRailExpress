package io.wifi.starrailexpress.api;

import io.wifi.ConfigCompact.annotation.Category;
import io.wifi.ConfigCompact.annotation.ConfigSync;
import io.wifi.starrailexpress.api.AreasSettingUtils.StoreableAABB;
import io.wifi.starrailexpress.api.AreasSettingUtils.StoreableVec3;
import io.wifi.starrailexpress.game.data.MapStatusBarType;
import io.wifi.starrailexpress.util.TrueFalseResult;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/**
 * <b>AreasWorldComponent 其他地图设置</b><br/>
 * 写里面自动保存/读取，也可通过命令直接快捷修改<br/>
 * 本类使用 {@link com.google.gson.Gson} 序列化与反序列化。<br/>
 * 故支持 Gson 的序列化注解。<br/>
 * 仅支持：Collection (List/Set)，其他常见类 (如String, int, boolean 等)<br/>
 * <b> 请不要用原版的类！因为混淆的缘故，他们会显示为乱码！</b><br/>
 * 关于同步，默认会同步全部field。
 * 如果不想同步或者不需要同步的，可以使用
 * 
 * <pre>
 *  &#64;ConfigSync(shouldSync = false)
 * </pre>
 * 
 * 在field前标记<br/>
 * 关于分类，可以使用
 * 
 * <pre>
 *  &#64;Category(value = "分类id")
 * </pre>
 * 
 */

public class AreasSettings {

    public static class StoreableBlockPos {
        int x = 0, y = 0, z = 0;

        public StoreableBlockPos(int x, int y, int z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }

        public StoreableBlockPos(BlockPos blockPos) {
            this.x = blockPos.getX();
            this.y = blockPos.getY();
            this.z = blockPos.getZ();
        }

        public BlockPos toBlockPos() {
            return new BlockPos(x, y, z);
        }
    }

    public AreasSettings() {
        // 不要在这里初始化，请在各值处直接初始化。Gson反序列化不走此处。
    }

    /*
     * 正文开始
     * 关于同步，默认会同步全部field。
     * 如果不想同步或者不需要同步的，可以使用
     * <pre> @ConfigSync(shouldSync = false) </pre>
     * 在field前标记
     */

    // 示例：不需要同步，也不需要保存的类
    // @Expose(serialize = false, deserialize = false)
    // @ConfigSync(shouldSync = false)
    // public boolean __isTest__ = true;

    // ==================== map ====================
    /** 跳过地图重置：启用后开局跳过地图重置阶段。 */
    @Category("map")
    public boolean noReset = false;
    /** 地图重置必须完整复制地图：启用后地图重置走完整覆盖复制（而非常规的点位重置）。 */
    @Category("map")
    public boolean mustCopy = false;

    /** 是否可跳跃 */
    @Category("action")
    // 默认为 true，此处只是为了占位
    @ConfigSync(shouldSync = true)
    public boolean canJump = false;
    /** 是否允许触碰岩浆（isInLava) */
    @Category("action")
    public boolean canInLava = true;
    /** 在禁用跳跃时，是否允许在水下时使用空格键 */
    @Category("action")
    public boolean canSwim = false;
    /**
     * 水下检测，设置为false则需要玩家位置：
     * <li>水</li>
     * <li>水（头）</li>
     * <li>水（脚）</li>
     * 才会去世。允许玩家简单地游泳
     */
    @Category("action")
    public boolean canSimpleSwim = true;
    /**
     * 标准的水下检测，设置为false则只要玩家眼睛在水下就去世。
     */
    @Category("action")
    public boolean canUnderWater = true;
    /**
     * 严格的水下检测，设置为false则需要玩家位置：
     * <li>水（脚）</li>
     * <li>水</li>
     * 才会去世。不允许玩家简单地游泳。
     * 禁用此选项也会禁用 canUnderWater
     */
    @Category("action")
    public boolean allowInDeepWater = true;
    /**
     * 若玩家氧气值耗尽后5s，则去世
     */
    @Category("action")
    public boolean enableOxygenDrowning = false;

    // 雪花效果配置（默认关闭）
    @Category("visual")
    public boolean snowEnabled = false;

    // 沙尘暴效果配置（默认关闭）
    @Category("visual")
    public boolean sandEnabled = false;

    // 暴风雪机制配置（默认关闭）
    @Category("visual")
    public boolean bigsnowsnow = false;

    @Category("visual")
    public boolean sandstormEnabled = false;

    // 雾气效果配置（默认启用）
    @Category("visual")
    public boolean fogEnabled = true;

    // 雾气可见范围（fogEnd，默认200），仅在 fogEnabled 启用时生效
    @Category("visual")
    public float fogEnd = 200.0f;

    public static enum FogShape {
        SPHERE, CYLINDER
    }

    // 雾气形状（SPHERE 或 CYLINDER），默认 SPHERE，仅在 fogEnabled 启用时生效
    @Category("visual")
    public FogShape fogShape = FogShape.SPHERE;

    public static enum MinecraftWeather {
        clear, rain, thunder
    }

    // 天气配置（默认晴天）
    @Category("visual")
    public MinecraftWeather weather = MinecraftWeather.clear; // clear, rain, thunder

    // 重力modifier（默认0）
    @Category("action")
    public double gravityModifier = 0;
    // 时间配置（默认午夜 18000）
    @Category("visual")
    public long time = 18000;

    // 昼夜循环配置（默认关闭）
    @Category("visual")
    public boolean daylightCycle = false;

    // 天气循环配置（默认关闭）
    @Category("visual")
    public boolean weatherCycle = false;
    // 死亡高度。0禁用
    @Category("action")
    public int fallToDeathHeight = 0;
    @Category("action")
    public MapStatusBarType mapStatusBar = MapStatusBarType.NONE;

    @Category("sound")
    public boolean haveOutsideSound = false;

    /** 背景音效类型：train/wind/sand_storm/snow_storm/circus。空字符串或未设置时默认 train。 */
    public static enum BackgroundAmbienceSound {
        train, wind, sand_storm, snow_storm, circus
    }

    @Category("sound")
    public BackgroundAmbienceSound sceneOutsideSound = BackgroundAmbienceSound.train;

    // ==================== meeting ====================
    // ==================== 紧急会议系统 / Emergency Meeting ====================
    // 见 net.exmo.sre.meeting.MeetingManager；地图配置 GUI 的「会议」标签页可视化编辑。

    /** 是否启用会议系统（右键尸体召开紧急会议）。 */
    @Category("meeting")
    public boolean meetingEnabled = false;
    @Category("meeting")
    public boolean bodyMeetingEnabled = true;
    /** 尸体会议不显示上报人 */
    @Category("meeting")
    public boolean meetingNoReporter = false;
    @Category("meeting")
    public TrueFalseResult emergencyMeetingNoReporter = TrueFalseResult.PASS;

    @Category("meeting")
    public boolean meetingVoteEnabled = false;
    @Category("meeting")
    public boolean meetingVoteShowResult = true;
    @Category("meeting")
    public int meetingVoteTimeSeconds = 30;
    @Category("meeting")
    public boolean meetingVoteAllowRevote = true;
    @Category("meeting")
    public int meetingVoteSelectionLimit = 1;
    @Category("meeting")
    public boolean meetingVoteAutoStop = false;
    @Category("meeting")
    public TrueFalseResult emergencyMeetingVoteEnabled = TrueFalseResult.PASS;

    public enum VoteResultProcessor {
        KILL, FORCE_KILL, GLOWING, FUNCTION, DEFAULT
    }

    @Category("meeting")
    public VoteResultProcessor meetingVoteProcessor = VoteResultProcessor.GLOWING;

    @Category("meeting")
    public int meetingVoteProcessorGlowingTime = 60;

    @Category("meeting")
    public String meetingVoteProcessorFunction = "sre:meeting_vote_result";

    // 紧急会议和摇铃会议的处理方法。
    @Category("meeting")
    public VoteResultProcessor emergencyMeetingVoteProcessor = VoteResultProcessor.DEFAULT;

    @Category("meeting")
    public int emergencyMeetingVoteProcessorGlowingTime = 60;

    @Category("meeting")
    public String emergencyMeetingVoteProcessorFunction = "";

    /** 会议地点。使用 AreasSettingUtils 中可存储的 Vec3，跨包可读。 */
    @Category("meeting")
    public StoreableVec3 meetingPosition = new StoreableVec3(0, 0, 0);
    /** 以会议地点为中心自动搜寻椅子（MountableBlock）的半径。 */
    @Category("meeting")
    public StoreableAABB meetingChairScanBox = new StoreableAABB(-12, -3, -12, 12, 3, 12);
    /** 讨论阶段时长（秒）。 */
    @Category("meeting")
    public int meetingDiscussSeconds = 60;
    /** 两次会议之间的冷却（秒）。 */
    @Category("meeting")
    public int meetingCooldownSeconds = 90;
    /** 开局冷却（秒）：游戏开始后多少秒内不能召开会议（右键尸体 / API）。0 表示无开局冷却。 */
    @Category("meeting")
    public int meetingStartCooldown = 30;
    /** 会议中「举手发言」冷却（秒）：每次开始发言后需间隔多少秒才能再次举手。0 表示无冷却。 */
    @Category("meeting")
    public int meetingSpeakCooldownSeconds = 5;

    // ==================== 摇铃会议系统 / Bell Meeting ====================

    /** 是否启用摇铃会议（右键原版钟方块召开紧急会议）。前提是 meetingEnabled 为 true。 */
    @Category("meeting")
    public boolean bellMeetingEnabled = false;
    /** 摇铃开局冷却（秒）。开局后多少秒才能摇铃。 */
    @Category("meeting")
    public int bellMeetingStartCooldown = 120;
    /** 摇铃冷却（秒）。摇铃后间隔多少秒才能再次摇铃。 */
    @Category("meeting")
    public int bellMeetingCooldown = 120;

    // ==================== 地图事件 / Map Events ====================

    /** 是否启用飞机坠落事件：开局刷新一架撞向地图中心的飞机，周期性震颤，建筑内会在客户端生成虚假火焰。 */
    @Category("event")
    public boolean planeCrashEventEnabled = false;

    /**
     * 震颤时玩家统一倾泻的水平朝向（度）。
     * Minecraft：0=南（+Z），90=西（-X）。飞机也沿此方向撞向中心。
     */
    @Category("event")
    public float planeCrashTiltYaw = 0f;

    /** 飞机刷新的水平距离（相对地图中心）。小于等于 0 时按游戏区自动估算。 */
    @Category("event")
    public float planeCrashSpawnDistance = 0f;

    /** 飞机刷新高度（相对游戏区顶）。 */
    @Category("event")
    public float planeCrashSpawnHeight = 36f;
}
