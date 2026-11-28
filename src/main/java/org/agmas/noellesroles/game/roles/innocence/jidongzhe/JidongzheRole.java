package org.agmas.noellesroles.game.roles.innocence.jidongzhe;

import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.api.data.RoleData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.Noellesroles;
import org.jetbrains.annotations.Nullable;

/**
 * 机动者：靠疾跑与滑铲吃饭的平民。
 *
 * <p>职业规则全部集中在本类与 {@link JidongzheRoleData}，物品 / 网络包 / 界面只做薄转发。
 * 滑铲的「冷却 → 距离」换算放在本类里做成静态方法，服务端结算与客户端本地预测共用同一份公式，
 * 否则玩家自己看到的动作长度会和实际位移对不上。</p>
 */
public class JidongzheRole extends NormalRole {

    /** 超载技能 id（注册与冷却都以此为准） */
    public static final ResourceLocation SKILL_ID = Noellesroles.id("jidongzhe_overload");

    /** 基础上限取自平民基准（10 秒），也是滑铲扣体力的计算基准 */
    public static final int BASE_STAMINA_TICKS = TMMRoles.CIVILIAN.getMaxSprintTime();

    // ---- 被动·滑铲 ----
    /** 内置冷却 2.5 秒 */
    public static final int SLIDE_COOLDOWN_TICKS = 50;
    /** 距离单位是「格」（方块边长），不是刻、不是米 */
    public static final double SLIDE_MIN_DISTANCE = 0.7D;
    /** 第二段与第三段的衔接距离 */
    public static final double SLIDE_MID_DISTANCE = 2.1D;
    public static final double SLIDE_MAX_DISTANCE = 4.5D;
    /**
     * 剩余冷却分档边界（刻）：
     * 剩余 50~30（2.5~1.5 秒）为禁滑窗口，按蹲不触发滑铲；30~14（1.5~0.7 秒）0.7→2.1 格；14~0（0.7~0 秒）2.1→4.5 格。
     */
    public static final int SLIDE_TIER1_TICKS = 30;
    public static final int SLIDE_TIER2_TICKS = 14;
    /**
     * 每刻水平速度基准，单位「格/刻」——就是实际前进的格数，不是药水倍率。
     * 疾跑本身约 0.28 格/刻；实际每刻速度按进度从 1.6 倍基准衰减到 0.4 倍，所以滑行是先冲后收的。
     */
    public static final double SLIDE_SPEED_PER_TICK = 0.715D;
    public static final double SLIDE_START_SPEED_RATIO = 1.6D;
    public static final double SLIDE_END_SPEED_RATIO = 0.4D;
    /** 跃进距离 = 本次滑铲距离 × 该系数 */
    public static final double SLIDE_JUMP_DISTANCE_SCALE = 0.7D;
    /**
     * 滑行期间临时叠加的踏步高度加成（玩家基准 0.6 + 0.4 = 1.0）。
     * 不加的话滑过一格台阶的棱边会被原版拦下，看起来像卡进方块里；抬高后就能贴地滑过去。
     */
    public static final double SLIDE_STEP_HEIGHT_BONUS = 0.4D;
    /** 踏步高度修饰符 id，滑铲结束时按它移除 */
    public static final ResourceLocation SLIDE_STEP_MODIFIER_ID = Noellesroles.id("jidongzhe_slide_step");
    /**
     * 姿态时长估算的刻数上下限。真正的收尾靠量测实际走过的格数，
     * 这里只负责给出「这次滑铲大概持续多久」的估算，上限防止撞墙时姿态一直挂着。
     */
    public static final int SLIDE_MIN_TICKS = 3;
    public static final int SLIDE_MAX_TICKS = 20;
    /**
     * 滑铲以「实际走过的格数」收尾，所以真实刻数可能比按距离估算的多几刻。
     * 服务端用它当上限、姿态包把它算进时长、客户端本地保持同一口径，
     * 三处一致才能保证姿态覆盖整个位移阶段、又在结束包到达时立刻取消。
     */
    public static final int SLIDE_TICK_TOLERANCE = 6;
    // 滑铲与滑铲跳本身不耗体力，体力的唯一消耗途径仍是持续疾跑（由 PlayerEntityMixin 结算）
    /** 滑铲跳在空中的近似刻数，用于把跃距换算成水平速度 */
    public static final int SLIDE_JUMP_AIR_TICKS = 8;
    /** 与原版起跳相当的上抛初速 */
    public static final double SLIDE_JUMP_VERTICAL_MOTION = 0.42D;
    /**
     * 滑铲跳的宽限刻数：滑铲动作结束后 8 刻（0.4 秒）内按下的跳仍算衔接跃进。
     * 客户端要跳得准，靠的既是本地预测状态也是这段宽限，否则网络抖动一次机制就整段失效。
     */
    public static final int SLIDE_JUMP_GRACE_TICKS = 8;
    /**
     * 「刚刚在疾跑」的记忆窗口（刻）。原版在按下蹲键的同刻就关掉疾跑，
     * 服务端处理滑铲包时 {@code isSprinting()} 早已是 false，直接判它会让滑铲永远触发不了。
     */
    public static final int SPRINT_MEMORY_TICKS = 3;

    // ---- 主动·超载 ----
    public static final int OVERLOAD_COOLDOWN_SECONDS = 100;
    public static final int OVERLOAD_DURATION_TICKS = 500;
    public static final int OVERLOAD_KILL_EXTENSION_TICKS = 200;
    /** 击杀延长的总量封顶，防止连续击杀把超载无限续下去 */
    public static final int OVERLOAD_MAX_TICKS = 1500;
    public static final int OVERLOAD_STAMINA_MULTIPLIER = 2;
    /** 开启超载时回复「翻倍后体力上限」的 65% */
    public static final int OVERLOAD_RECOVERY_PERCENT = 65;
    /** 速度 I（amplifier 0）：本仓库玩家移速最终按 1+(amplifier+1)×0.25 结算，即 +25% */
    public static final int SPEED_AMPLIFIER = 0;

    public JidongzheRole(ResourceLocation identifier, int color, boolean isInnocent, boolean canUseKiller,
            SRERole.MoodType moodType, int maxSprintTime, boolean canSeeTime) {
        super(identifier, color, isInnocent, canUseKiller, moodType, maxSprintTime, canSeeTime);
    }

    /**
     * 本次滑铲能滑多远（格）：剩余冷却超过 1 秒固定最短档，0~1 秒随冷却减少线性提升到满档。
     * 服务端与客户端共用，保证预测和实际一致。
     *
     * @param remainingCooldownTicks 距冷却回满还剩下的刻数（0 表示已满）
     */
    public static double slideDistanceForCooldown(long remainingCooldownTicks) {
        if (remainingCooldownTicks > SLIDE_TIER1_TICKS) {
            // 2.5~1.5 秒：只有最短一档
            return SLIDE_MIN_DISTANCE;
        }
        if (remainingCooldownTicks > SLIDE_TIER2_TICKS) {
            // 1.5~0.7 秒：0.7 → 2.1 格
            double t = (SLIDE_TIER1_TICKS - remainingCooldownTicks)
                    / (double) (SLIDE_TIER1_TICKS - SLIDE_TIER2_TICKS);
            return SLIDE_MIN_DISTANCE + (SLIDE_MID_DISTANCE - SLIDE_MIN_DISTANCE) * t;
        }
        // 0.7~0 秒：2.1 → 4.5 格
        double t = (SLIDE_TIER2_TICKS - Math.max(0L, remainingCooldownTicks)) / (double) SLIDE_TIER2_TICKS;
        return SLIDE_MID_DISTANCE + (SLIDE_MAX_DISTANCE - SLIDE_MID_DISTANCE) * t;
    }

    /**
     * 本次滑铲预计持续多少刻，用于姿态包的时长与客户端本地预测。
     */
    public static int estimateSlideTicks(double distance) {
        int ticks = (int) Math.round(distance / SLIDE_SPEED_PER_TICK);
        return Math.max(SLIDE_MIN_TICKS, Math.min(SLIDE_MAX_TICKS, ticks));
    }

    /**
     * 体力上限：超载期间翻倍。同时被服务端结算与客户端 HUD 读取，因此两端都会走到这里。
     */
    public static int staminaCap(Player player) {
        return BASE_STAMINA_TICKS * (isOverloaded(player) ? OVERLOAD_STAMINA_MULTIPLIER : 1);
    }

    public static boolean isOverloaded(@Nullable Player player) {
        if (player == null) {
            return false;
        }
        JidongzheRoleData data = RoleData.getNullable(JidongzheRoleData.class, player);
        return data != null && data.isOverloaded();
    }

    /**
     * 超载期间击杀玩家 -> 延长超载并体力回满。
     */
    @Override
    public void onKill(Player victim, boolean spawnBody, @Nullable Player killer, ResourceLocation deathReason) {
        if (!(killer instanceof ServerPlayer serverKiller)) {
            return;
        }
        JidongzheRoleData data = RoleData.getNullable(JidongzheRoleData.class, serverKiller);
        if (data != null) {
            data.extendOverloadOnKill(serverKiller);
        }
    }

    // ---- 供网络包接收器调用的入口（注册清单字段类型是 SRERole，故一律走静态方法） ----

    public static boolean trySlide(ServerPlayer player) {
        JidongzheRoleData data = RoleData.getNullable(JidongzheRoleData.class, player);
        return data != null && data.beginSlide(player);
    }

    public static boolean trySlideJump(ServerPlayer player) {
        JidongzheRoleData data = RoleData.getNullable(JidongzheRoleData.class, player);
        return data != null && data.beginSlideJump(player);
    }

    public static boolean startOverload(ServerPlayer player) {
        JidongzheRoleData data = RoleData.getNullable(JidongzheRoleData.class, player);
        return data != null && data.startOverload(player);
    }
}
