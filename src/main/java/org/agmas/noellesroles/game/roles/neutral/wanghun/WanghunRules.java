package org.agmas.noellesroles.game.roles.neutral.wanghun;

/** 亡魂的玩法数值，所有时间均为服务端游戏刻。 */
public final class WanghunRules {
    public static final int MIN_PLAYERS = 18, SACRIFICES = 8;
    public static final int MARK_CD = 300, CHAIN_CD = 100, SUMMON_TICKS = 600, TRIAL_TICKS = 1800;
    public static final int CHAIN_BIND = 4, CHAIN_MERGE = 28, CHAIN_PULL = 52, CHAIN_END = 62;
    public static final int SPIT_DELAY = 30, THRUST_CD = 40, THRUST_PULL = 10, HOLES = 6;
    public static final double MARK_RANGE = 20, CHAIN_RANGE = 4, THRUST_RANGE = 20;
    public static final double SPEED_BONUS = .01, BROKEN_SPEED_BONUS = .02;
    public static final float SCYTHE_REACH_STEP = .2F;
    public static final int SCYTHE_STACKS = 5;
    public static final int SCYTHE_CHARGE = 13, SCYTHE_COOLDOWN = 60, SCYTHE_RETURN = 21;
    public static final float SCYTHE_BASE_REACH = 3F;
    public static final int ARM_LIMIT = 6, ARM_INTERVAL_MIN = 10, ARM_INTERVAL_MAX = 30;
    public static final int ARM_EXTEND = 4, ARM_HOLD = 40, ARM_RETRACT = 4;
    public static final int CORPSE_FALL = 10, CORPSE_HOLD = 6, CORPSE_SINK = 16;
    public static final int MUSIC_RETRY_TICKS = 40;

    public enum Phase { PHASE_ONE, SUMMONING, TRIAL, FINISHED }
    public enum Cause { CHAIN, THRUST, SCYTHE, DIRECT }
    public enum Outcome { CONTINUE, WIN, TIMEOUT }

    private WanghunRules() {}

    /** 清场结算先于同一时刻的超时检查，调用者须在已完成的死亡处理之后调用。 */
    public static Outcome outcome(Phase phase, boolean cleared, long now, long deadline, boolean finished) {
        if (phase != Phase.TRIAL || finished) return Outcome.CONTINUE;
        if (cleared) return Outcome.WIN;
        return now >= deadline ? Outcome.TIMEOUT : Outcome.CONTINUE;
    }

    public static boolean canInterrupt(long elapsed) { return elapsed >= CHAIN_BIND && elapsed < CHAIN_PULL; }

    /** 双端共用观察者显隐边界，亡魂本人及旁观者豁免由调用处处理。 */
    public static boolean hiddenFrom(Phase phase, boolean killer, int timeRemaining, float mood, double distanceSquared) {
        if (phase != Phase.PHASE_ONE) return false;
        return killer ? timeRemaining >= 8 * 60 * 20 : mood >= .8F && distanceSquared > 9;
    }
}
