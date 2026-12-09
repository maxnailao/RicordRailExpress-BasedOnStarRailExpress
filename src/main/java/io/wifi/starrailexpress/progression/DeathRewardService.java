package io.wifi.starrailexpress.progression;

import io.wifi.starrailexpress.backpack.BackpackManager;
import io.wifi.starrailexpress.event.OnPlayerDeath;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.progression.ProgressionState.FactionCardType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/**
 * 死亡补偿奖励。
 *
 * <h2>首个死亡</h2>
 * 每局只有「第一个有效死亡」会被计数（掉线/掉入后室、掉下列车不算，也不会占掉这个名额）。
 * 玩家累计 2 次成为本局首个死亡时，发一张杀手卡并清零。
 *
 * <h2>小脑误杀</h2>
 * 玩家作为被误杀的一方（{@code XiaoNaoHandler} 确认触发小脑惩罚）时，补偿一张平民卡。
 */
public final class DeathRewardService {

    /** 需要累计多少次「本局首个死亡」才发卡。 */
    private static final int FIRST_DEATH_REQUIRED = 2;

    /** 本局是否已经产生过「首个死亡」（每局开始时由 {@link #beginRound()} 重置）。 */
    private static boolean firstDeathCountedThisRound = false;

    private DeathRewardService() {
    }

    public static void registerEvent() {
        OnPlayerDeath.EVENT.register(DeathRewardService::onPlayerDeath);
    }

    /** 每局开始时重置「本局首个死亡」标记。 */
    public static void beginRound() {
        firstDeathCountedThisRound = false;
    }

    private static void onPlayerDeath(Player player, ResourceLocation deathReason) {
        if (!(player instanceof ServerPlayer serverPlayer) || firstDeathCountedThisRound) {
            return;
        }
        if (isExcluded(deathReason)) {
            // 掉线/后室、掉下列车：不算，也不占用本局「首个死亡」名额
            return;
        }
        if (!BackpackManager.isLoaded(serverPlayer.getUUID())) {
            // 背包数据还没加载完时先不计数，避免后续加载把计数覆盖掉
            return;
        }
        firstDeathCountedThisRound = true;

        int count = BackpackManager.getFirstDeathCount(serverPlayer) + 1;
        if (count < FIRST_DEATH_REQUIRED) {
            BackpackManager.setFirstDeathCount(serverPlayer, count);
            return;
        }
        // 仓库满时先不消耗这次累计，等腾出空间后下一次首个死亡再发，避免“提示了却没给卡”
        if (!BackpackManager.addCard(serverPlayer, FactionCardType.KILLER, 1)) {
            BackpackManager.setFirstDeathCount(serverPlayer, FIRST_DEATH_REQUIRED - 1);
            return;
        }
        BackpackManager.setFirstDeathCount(serverPlayer, 0);
        serverPlayer.sendSystemMessage(Component.translatable("message.sre.death_reward.first_death"));
    }

    /**
     * 被小脑误杀的一方：补偿一张平民卡。
     *
     * <p>只在 {@code XiaoNaoHandler} 真正触发小脑惩罚的分支调用。
     */
    public static void grantMisKilledCivilian(Player victim) {
        if (!(victim instanceof ServerPlayer serverPlayer)) {
            return;
        }
        if (!BackpackManager.isLoaded(serverPlayer.getUUID())) {
            return;
        }
        if (!BackpackManager.addCard(serverPlayer, FactionCardType.CIVILIAN, 1)) {
            serverPlayer.sendSystemMessage(Component.translatable(
                    "message.sre.pass.storage_full",
                    Component.translatable(FactionCardType.CIVILIAN.displayName),
                    BackpackManager.getMaxCardsPerType()));
            return;
        }
        serverPlayer.sendSystemMessage(Component.translatable("message.sre.death_reward.miskill"));
    }

    private static boolean isExcluded(ResourceLocation deathReason) {
        if (deathReason == null) {
            return false;
        }
        return deathReason.equals(GameConstants.DeathReasons.DISCONNECT)
                || deathReason.equals(GameConstants.DeathReasons.FELL_OUT_OF_TRAIN);
    }
}
