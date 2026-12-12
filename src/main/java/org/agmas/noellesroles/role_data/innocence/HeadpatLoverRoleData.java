package org.agmas.noellesroles.role_data.innocence;

import io.wifi.starrailexpress.api.data.RoleDataContext;
import io.wifi.starrailexpress.api.impl.SimpleRoleData;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 摸头爱好者：开关状态与每个被摸目标的连续次数/上次被摸时间。
 *
 * <p>被连续摸三次的判定有 90 秒“没被摸过”冷却：目标只要在 90 秒内再次被摸，
 * 本次连续计数就继续累计；一旦 90 秒内没有被摸过，连续次数与 10% 奖励标记一起清空。
 * 数据只在服务端使用，客户端不需要同步这些计数，因此只用 NBT 同步开关状态。
 */
public final class HeadpatLoverRoleData extends SimpleRoleData {
    public static final int STREAK_REQUIRED = 3;
    public static final int PAT_INTERVAL_TICKS = 4; // 0.2s
    public static final long REWARD_COOLDOWN_TICKS = 90L * 20L;
    public static final float SELF_MOOD_GAIN = 0.02f;
    public static final float TARGET_MOOD_GAIN = 0.10f;

    /** 技能键切换的摸头模式。 */
    public boolean patMode;
    /** 下一次允许摸头的服务端 tick（0.2s 间隔）。 */
    public int nextPatTick;
    /** 每个目标当前的连续被摸次数。 */
    public final Map<UUID, Integer> streak = new HashMap<>();
    /** 每个目标上一次被摸时的 gameTime。 */
    public final Map<UUID, Long> lastPat = new HashMap<>();
    /** 本轮 90 秒窗口内是否已经给过这名目标 10% 理智。 */
    public final Map<UUID, Boolean> rewarded = new HashMap<>();

    public HeadpatLoverRoleData(RoleDataContext context) {
        super(context);
    }

    public void resetTarget(UUID target) {
        if (target == null) {
            return;
        }
        streak.remove(target);
        lastPat.remove(target);
        rewarded.remove(target);
    }

    public boolean canReward(UUID target) {
        return !rewarded.getOrDefault(target, false);
    }

    public void markRewarded(UUID target) {
        rewarded.put(target, true);
    }

    public void syncToggle() {
        this.sync();
    }

    @Override
    public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putBoolean("PatMode", this.patMode);
        tag.putInt("NextPat", this.nextPatTick);
    }

    @Override
    public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.patMode = tag.getBoolean("PatMode");
        this.nextPatTick = tag.getInt("NextPat");
    }

    @Override
    public void init() {
        this.patMode = false;
        this.nextPatTick = 0;
        this.streak.clear();
        this.lastPat.clear();
        this.rewarded.clear();
    }

    @Override
    public void serverTick() {
        // 计时靠 gameTime 惰性计算，无需每 tick 遍历。
    }

    @Override
    public boolean shouldSyncWith(ServerPlayer player) {
        return this.getPlayer() == player;
    }
}
