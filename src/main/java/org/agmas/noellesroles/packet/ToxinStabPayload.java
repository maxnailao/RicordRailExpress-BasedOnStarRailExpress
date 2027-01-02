package org.agmas.noellesroles.packet;

import io.wifi.starrailexpress.anticheat.ClickAntiCheat;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.content.item.ToxinDurability;
import org.agmas.noellesroles.content.item.ToxinItem;
import org.agmas.noellesroles.game.roles.neutral.cipher.CipherDroneEntity;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.jetbrains.annotations.NotNull;

/**
 * 毒针命中包：结构照搬刀（{@code KnifeStabPayload}）——客户端用本地射线选出目标，只上报实体 id；
 * 服务端不重算蓄力、不重算射线，只复检「手持物品 / 耐久 / 冷却 / 状态 / 距离」，然后结算中毒。
 *
 * <p>这样做的原因（旧实现的坑）：毒针原本在服务端 {@code releaseUsing} 里自己做 15 格射线，
 * 但服务端看到的用物状态与蓄力刻数和客户端并不一致（使用包可能被反作弊/封印吞掉、服务端计时比客户端晚），
 * 一旦失配就完全静默（无音效、不扣耐久、不进冷却），表现为「贴脸也扎不中」。改成客户端选目标后，
 * 判定与玩家看到的准星一致，服务端仍然掌握最终结算权（距离/耐久/冷却都不能被客户端绕过）。
 */
public record ToxinStabPayload(int target, boolean offHand) implements CustomPacketPayload {
    public static final Type<ToxinStabPayload> ID = new Type<>(Noellesroles.id("toxin_stab"));
    public static final StreamCodec<FriendlyByteBuf, ToxinStabPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.INT, ToxinStabPayload::target,
            ByteBufCodecs.BOOL, ToxinStabPayload::offHand,
            ToxinStabPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }

    /** 服务端入口：切回服务端线程后再动世界状态。 */
    public static void handle(@NotNull ToxinStabPayload payload, ServerPlayNetworking.@NotNull Context context) {
        ServerPlayer player = context.player();
        context.server().execute(() -> apply(payload, player));
    }

    private static void apply(@NotNull ToxinStabPayload payload, @NotNull ServerPlayer player) {
        // 与刀一致：被点击反作弊锁键、或处于「禁止使用物品」（点穴/封印）期间不结算。
        if (ClickAntiCheat.isLocked(player)) {
            return;
        }
        if (player.hasEffect(ModEffects.USED_BANED)) {
            return;
        }

        InteractionHand hand = payload.offHand() ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        ItemStack stack = player.getItemInHand(hand);
        // 客户端只能声称「我用手里的毒针扎了谁」，物品本身必须真的是毒针。
        if (!stack.is(ModItems.TOXIN)) {
            return;
        }
        if (ToxinDurability.isDepleted(stack)) {
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.toxin.depleted")
                            .withStyle(ChatFormatting.DARK_RED),
                    true);
            return;
        }
        if (player.getCooldowns().isOnCooldown(ModItems.TOXIN)) {
            return;
        }

        Entity entity = player.serverLevel().getEntity(payload.target());
        if (entity == null) {
            return;
        }
        double maxDistanceSqr = ToxinItem.SERVER_RANGE * ToxinItem.SERVER_RANGE;

        // 密客无人机：一击击落（非玩家目标，不触发中毒）
        if (entity instanceof CipherDroneEntity drone) {
            if (drone.distanceToSqr(player) <= maxDistanceSqr) {
                ToxinItem.applyDroneHit(player, drone, stack, hand);
            }
            return;
        }

        // 雪原猎手无线电雷达：一击摧毁
        if (entity instanceof org.agmas.noellesroles.game.roles.killer.snow_hunter.RadioRadarEntity radar) {
            if (radar.distanceToSqr(player) <= maxDistanceSqr && radar.destroyByAttack(player)) {
                player.swing(hand);
                if (!player.isCreative()) {
                    player.getCooldowns().addCooldown(ModItems.TOXIN, ModItems.ITEM_COOLDOWNS.get(ModItems.TOXIN));
                }
            }
            return;
        }

        if (!(entity instanceof ServerPlayer target) || target == player) {
            return;
        }
        if (!GameUtils.isPlayerAliveAndSurvival(target)) {
            return;
        }
        if (target.distanceToSqr(player) > maxDistanceSqr) {
            return;
        }
        ToxinItem.applyPlayerHit(player, target, stack, hand);
    }
}
