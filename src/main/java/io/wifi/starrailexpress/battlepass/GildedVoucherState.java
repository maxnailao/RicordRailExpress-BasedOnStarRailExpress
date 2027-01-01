package io.wifi.starrailexpress.battlepass;

/**
 * 独立高阶货币「曜金券」玩家账户模型（跨赛季永久保留）。
 */
public final class GildedVoucherState {
    /** 当前余额 */
    public int balance = 0;
    /** 历史累计获得 */
    public int totalEarned = 0;
    /** 历史累计消费 */
    public int totalSpent = 0;
    /** 乐观版本号（用于同步覆盖判定） */
    public long version = 0L;
    // 官网回执和余额一起存档，换赛季不清除。
    public String webWallet = "";
    public int webCheckInDay = 0;

    public boolean creditCheckIn(int day, int amount) {
        if (day <= webCheckInDay || day <= 0 || amount < 5 || amount > 10
                || balance > Integer.MAX_VALUE - amount) return false;
        balance += amount;
        totalEarned = (int) Math.min(Integer.MAX_VALUE, (long) totalEarned + amount);
        webCheckInDay = day;
        return true;
    }

    public static GildedVoucherState createDefault() {
        return new GildedVoucherState();
    }

    public GildedVoucherState normalized() {
        if (balance < 0) balance = 0;
        if (totalEarned < 0) totalEarned = 0;
        if (totalSpent < 0) totalSpent = 0;
        if (version < 0L) version = 0L;
        if (webWallet == null) webWallet = "";
        return this;
    }

    public GildedVoucherState copy() {
        GildedVoucherState c = new GildedVoucherState();
        c.balance = this.balance;
        c.totalEarned = this.totalEarned;
        c.totalSpent = this.totalSpent;
        c.version = this.version;
        c.webWallet = webWallet;
        c.webCheckInDay = webCheckInDay;
        return c.normalized();
    }
}
