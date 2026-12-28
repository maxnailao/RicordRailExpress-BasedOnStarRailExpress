package io.wifi.starrailexpress.event;

/** 单玩家单任务包进度：counts[i] 对应 EventPack.conditions()[i]，全部达标才 claimed 发奖。 */
public final class PackProgress {
    public boolean claimed;
    public boolean claimable;
    public int[] counts;
    /** 已成功发放的奖励条数，支持中途失败后从下一条继续。 */
    public int grantedRewards;

    public PackProgress snapshot() {
        PackProgress copy = new PackProgress(claimed, claimable, counts.clone());
        copy.grantedRewards = grantedRewards;
        return copy;
    }

    public PackProgress(boolean claimed, boolean claimable, int[] counts) {
        this.claimed = claimed;
        this.claimable = claimable;
        this.counts = counts == null ? new int[0] : counts;
    }

    public static PackProgress ofSize(int n) {
        return new PackProgress(false, false, new int[Math.max(0, n)]);
    }
}