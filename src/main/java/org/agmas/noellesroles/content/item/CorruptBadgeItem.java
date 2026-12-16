package org.agmas.noellesroles.content.item;

import io.wifi.starrailexpress.cca.DynamicShopComponent;
import io.wifi.starrailexpress.util.ParticleFx;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.game.roles.neutral.corruptcop.CorruptionTracker;

import java.util.List;

public final class CorruptBadgeItem extends Item {
    public CorruptBadgeItem() {
        super(new Properties().stacksTo(1));
    }

    @Override
    public boolean canFitInsideContainerItems() {
        return false;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.noellesroles.corrupt_badge.flavor").withStyle(ChatFormatting.DARK_GRAY));
        lines.add(Component.translatable("item.noellesroles.corrupt_badge.use").withStyle(ChatFormatting.RED));
    }

    public static void appendPrice(Player player, List<Component> lines) {
        var shop = DynamicShopComponent.KEY.get(player);
        int sources = shop.reductionSources(CorruptionTracker.BADGE);
        lines.add(Component.translatable("item.noellesroles.corrupt_badge.price",
                shop.effectivePrice(CorruptionTracker.BADGE, CorruptionTracker.PRICE)).withStyle(ChatFormatting.GOLD));
        if ((sources & 3) > 0) lines.add(Component.translatable("item.noellesroles.corrupt_badge.injustice",
                (sources & 3) * 75).withStyle(ChatFormatting.GRAY));
        if ((sources & CorruptionTracker.ENFORCEMENT) != 0)
            lines.add(Component.translatable("item.noellesroles.corrupt_badge.blood").withStyle(ChatFormatting.GRAY));
        if ((sources & CorruptionTracker.PATIENCE) != 0)
            lines.add(Component.translatable("item.noellesroles.corrupt_badge.patience").withStyle(ChatFormatting.GRAY));
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity user) {
        return 20;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.BOW;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer sp && !CorruptionTracker.canCharge(sp))
            return InteractionResultHolder.fail(stack);
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void onUseTick(Level level, LivingEntity user, ItemStack stack, int remaining) {
        if (!(user instanceof ServerPlayer player)) return;
        if (!CorruptionTracker.canCharge(player) || player.getItemInHand(player.getUsedItemHand()) != stack) {
            player.stopUsingItem();
            return;
        }
        if (remaining % 4 == 0) {
            ParticleFx.sendCustom(player.serverLevel(), CorruptionTracker.CHARGE, player.position(), 4, player.getYRot());
            level.playSound(null, player.blockPosition(), SoundEvents.CHAIN_HIT, SoundSource.PLAYERS,
                    .28F, .5F + (20 - remaining) * .025F);
        }
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity user) {
        if (user instanceof ServerPlayer player && player.getUseItem() == stack) {
            var hand = player.getUsedItemHand();
            CorruptionTracker.ascend(player);
            // 撬棍可能刚好发到腐化令腾出的手持槽。
            return player.getItemInHand(hand);
        }
        return stack;
    }
}
