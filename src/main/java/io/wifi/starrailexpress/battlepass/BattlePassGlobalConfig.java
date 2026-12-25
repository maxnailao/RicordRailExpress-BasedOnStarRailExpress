package io.wifi.starrailexpress.battlepass;

/**
 * 赛季通行证全局配置（落盘于 {@code config/sre_pass/global.json}）。
 * 所有防刷阈值设为 {@code 0} 即关闭该项约束，方便亲友小服或测试环境灵活放宽。
 */
public final class BattlePassGlobalConfig {
    /** 通行证系统总开关 */
    public boolean enabled = true;
    /** 当前生效赛季 ID */
    public String activeSeasonId = "s1_midnight_express";
    /** 是否按赛季 JSON 的起止时间自动切期 */
    public boolean autoSeasonSwitch = true;

    // ── 防刷与有效对局门槛（设为 0 即不限制） ──
    /** 最低开局参战人数 */
    public int minPlayers = 4;
    /** 最低对局有效时长（秒） */
    public int minDurationSeconds = 60;
    /** 每日纯对局自然产出经验软上限（不影响任务经验） */
    public int dailyMatchXpCap = 1200;
    /** 每周通过有效对局 MVP 获取曜金券上限 */
    public int weeklyMvpVoucherCap = 30;
    /** 单场有效对局获评 MVP 额外奖励的曜金券数 */
    public int mvpVoucherPerMatch = 3;

    // ── 对局自然产出经验基准 ──
    public int xpMatchFinish = 100;
    public int xpMatchWin = 60;
    public int xpMatchSurvive = 25;
    public int xpValidKill = 20;
    public int xpValidKillCapPerMatch = 80;
    public int xpTrainTask = 15;
    public int xpTrainTaskCapPerMatch = 60;
    public int xpMvpBonus = 50;

    // ── 每日/每周随机抽取任务数 ──
    public int dailyQuestCount = 3;
    public int weeklyQuestCount = 5;

    public static BattlePassGlobalConfig createDefault() {
        return new BattlePassGlobalConfig().normalized();
    }

    public BattlePassGlobalConfig normalized() {
        if (activeSeasonId == null || activeSeasonId.isBlank()) {
            activeSeasonId = "s1_midnight_express";
        } else {
            activeSeasonId = activeSeasonId.trim();
        }
        minPlayers = Math.max(0, minPlayers);
        minDurationSeconds = Math.max(0, minDurationSeconds);
        dailyMatchXpCap = Math.max(0, dailyMatchXpCap);
        weeklyMvpVoucherCap = Math.max(0, weeklyMvpVoucherCap);
        mvpVoucherPerMatch = Math.max(0, mvpVoucherPerMatch);

        xpMatchFinish = Math.max(0, xpMatchFinish);
        xpMatchWin = Math.max(0, xpMatchWin);
        xpMatchSurvive = Math.max(0, xpMatchSurvive);
        xpValidKill = Math.max(0, xpValidKill);
        xpValidKillCapPerMatch = Math.max(0, xpValidKillCapPerMatch);
        xpTrainTask = Math.max(0, xpTrainTask);
        xpTrainTaskCapPerMatch = Math.max(0, xpTrainTaskCapPerMatch);
        xpMvpBonus = Math.max(0, xpMvpBonus);

        dailyQuestCount = Math.max(1, Math.min(10, dailyQuestCount));
        weeklyQuestCount = Math.max(1, Math.min(12, weeklyQuestCount));
        return this;
    }

    public BattlePassGlobalConfig copy() {
        BattlePassGlobalConfig c = new BattlePassGlobalConfig();
        c.enabled = this.enabled;
        c.activeSeasonId = this.activeSeasonId;
        c.autoSeasonSwitch = this.autoSeasonSwitch;
        c.minPlayers = this.minPlayers;
        c.minDurationSeconds = this.minDurationSeconds;
        c.dailyMatchXpCap = this.dailyMatchXpCap;
        c.weeklyMvpVoucherCap = this.weeklyMvpVoucherCap;
        c.mvpVoucherPerMatch = this.mvpVoucherPerMatch;
        c.xpMatchFinish = this.xpMatchFinish;
        c.xpMatchWin = this.xpMatchWin;
        c.xpMatchSurvive = this.xpMatchSurvive;
        c.xpValidKill = this.xpValidKill;
        c.xpValidKillCapPerMatch = this.xpValidKillCapPerMatch;
        c.xpTrainTask = this.xpTrainTask;
        c.xpTrainTaskCapPerMatch = this.xpTrainTaskCapPerMatch;
        c.xpMvpBonus = this.xpMvpBonus;
        c.dailyQuestCount = this.dailyQuestCount;
        c.weeklyQuestCount = this.weeklyQuestCount;
        return c.normalized();
    }
}
