package org.agmas.noellesroles.game.roles.innocence.coward;

import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.api.data.RoleDataContext;
import io.wifi.starrailexpress.api.impl.SimpleRoleData;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.item.KnifeItem;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.NotNull;

/**
 * 胆小鬼职业数据（无主动技能，纯被动）。
 *
 * <ul>
 * <li>独处（5 格内没有其他存活玩家）时：基础移动速度 +{@value #ALONE_SPEED_BONUS}（绝对值，不是百分比），
 * 理智消耗速度变为 {@value #ALONE_MOOD_DRAIN_MULTIPLIER} 倍。</li>
 * <li>理智值过低时不会像其他职业那样被减速（见 {@code PlayerEntityMixin}）。</li>
 * <li>20 格内有人用手枪开火、或 5 格内有人举刀时，每 5 秒最多判定一次
 * {@value #SCARE_DEATH_CHANCE} 概率的"被吓死"（彩蛋）。</li>
 * </ul>
 *
 * <p>
 * 「独处」状态会同步给本人客户端：{@code getSpeed()} 与理智消耗都在客户端本地计算，
 * 不同步的话会出现本地移动回弹、HUD 理智与服务器不一致。
 * </p>
 */
public class CowardRoleData extends SimpleRoleData {

    /** 「独处」判定半径（格）。 */
    public static final double DETECTION_RADIUS = 5.0D;

    /** 独处时的基础移动速度加成。绝对值 +0.01，而不是 +1%。 */
    public static final float ALONE_SPEED_BONUS = 0.01F;

    /** 独处时的理智消耗倍率。 */
    public static final float ALONE_MOOD_DRAIN_MULTIPLIER = 2.5F;

    /** 手枪开火恐惧判定半径（格）。 */
    public static final double GUN_SCARE_RADIUS = 20.0D;

    /** 举刀恐惧判定半径（格）。 */
    public static final double KNIFE_SCARE_RADIUS = 5.0D;

    /** 恐惧判定冷却（5 秒）。 */
    public static final int SCARE_COOLDOWN_TICKS = 5 * 20;

    /** 每次恐惧判定触发「被吓死」的概率（0.5%，纯彩蛋）。 */
    public static final float SCARE_DEATH_CHANCE = 0.005F;

    /** 是否处于「5 格内没有其他存活玩家」状态。需要同步给本人客户端。 */
    private boolean alone;

    /** 下一次可以判定「被枪声吓死」的游戏刻。 */
    private long nextGunScareTick;

    /** 下一次可以判定「被举刀吓死」的游戏刻。 */
    private long nextKnifeScareTick;

    public CowardRoleData(RoleDataContext context) {
        super(context);
    }

    @Override
    public void serverTick() {
        if (!(this.player instanceof ServerPlayer self)) {
            return;
        }
        if (!SREGameWorldComponent.KEY.get(self.level()).isRunning()) {
            return;
        }

        boolean nowAlone = computeAlone(self);
        if (nowAlone != this.alone) {
            this.alone = nowAlone;
            this.sync();
        }

        // 只有附近确实有玩家时才可能有人举刀。
        if (!nowAlone) {
            this.tryKnifeScare(self);
        }
    }

    /** 5 格内是否有其他存活的玩家。 */
    private static boolean computeAlone(ServerPlayer self) {
        double radiusSqr = DETECTION_RADIUS * DETECTION_RADIUS;
        for (ServerPlayer other : self.serverLevel().players()) {
            if (other == self) {
                continue;
            }
            if (!GameUtils.isPlayerAliveAndSurvival(other)) {
                continue;
            }
            if (other.distanceToSqr(self) <= radiusSqr) {
                return false;
            }
        }
        return true;
    }

    /** 5 格内有玩家正在举刀时，每 5 秒判定一次「被吓死」。 */
    private void tryKnifeScare(ServerPlayer self) {
        double radiusSqr = KNIFE_SCARE_RADIUS * KNIFE_SCARE_RADIUS;
        for (ServerPlayer other : self.serverLevel().players()) {
            if (other == self) {
                continue;
            }
            if (!GameUtils.isPlayerAliveAndSurvival(other)) {
                continue;
            }
            if (other.distanceToSqr(self) > radiusSqr) {
                continue;
            }
            if (!isRaisingKnife(other)) {
                continue;
            }
            this.tryScare(false);
            return;
        }
    }

    /** 是否正在举刀（按住右键蓄力中，且手里的物品是刀类）。 */
    private static boolean isRaisingKnife(Player player) {
        return player.isUsingItem() && player.getUseItem().getItem() instanceof KnifeItem;
    }

    /**
     * 恐惧判定：先看冷却，再按 {@link #SCARE_DEATH_CHANCE} 掷骰。
     *
     * @param gun true = 枪声判定，false = 举刀判定；两类判定各自独立冷却
     */
    private void tryScare(boolean gun) {
        long now = GameUtils.getTicksFromGameStart(this.player.level());
        long readyAt = gun ? this.nextGunScareTick : this.nextKnifeScareTick;
        if (now < readyAt) {
            return;
        }
        if (gun) {
            this.nextGunScareTick = now + SCARE_COOLDOWN_TICKS;
        } else {
            this.nextKnifeScareTick = now + SCARE_COOLDOWN_TICKS;
        }

        if (this.player.getRandom().nextFloat() >= SCARE_DEATH_CHANCE) {
            return;
        }
        if (!GameUtils.isPlayerAliveAndSurvival(this.player)) {
            return;
        }
        GameUtils.killPlayer(this.player, true, null, GameConstants.DeathReasons.SCARED_TO_DEATH);
    }

    /** 20 格内有人用手枪开火：由 {@link CowardScareHandler} 调用。 */
    public void tryGunScare() {
        this.tryScare(true);
    }

    /** 本人客户端读取的「独处」状态；不是胆小鬼时返回 false。 */
    public static boolean isAlone(Player player) {
        CowardRoleData data = RoleData.getNullable(CowardRoleData.class, player);
        return data != null && data.alone;
    }

    @Override
    public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putBoolean("alone", this.alone);
    }

    @Override
    public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.alone = tag.getBoolean("alone");
    }
}
