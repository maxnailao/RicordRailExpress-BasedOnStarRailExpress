package org.agmas.noellesroles.content.item;

import io.wifi.starrailexpress.cca.SREWorldBlackoutComponent;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.config.NoellesRolesConfig;

import java.util.List;

/**
 * 范围关灯物品：以使用者为中心熄灭指定半径内的灯光，并仅对该区域内的玩家触发关灯黑暗与音效。
 */
public class AreaBlackoutItem extends Item {
    public AreaBlackoutItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.getCooldowns().isOnCooldown(this)) {
            return InteractionResultHolder.fail(stack);
        }
        if (level.isClientSide) {
            return InteractionResultHolder.sidedSuccess(stack, true);
        }
        if (!(player instanceof ServerPlayer serverPlayer) || serverPlayer.isSpectator()) {
            return InteractionResultHolder.fail(stack);
        }
        int radius = Math.max(1, NoellesRolesConfig.instance().dreamBlackoutRadius);
        SREWorldBlackoutComponent.KEY.get(level).triggerBlackout(
                serverPlayer.blockPosition(), radius, true,
                SREWorldBlackoutComponent.getMaxDuration(level));
        if (!player.isCreative()) {
            stack.shrink(1);
            player.getCooldowns().addCooldown(this, 2 * 60 * 20);
        }
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void appendHoverText(ItemStack itemStack, TooltipContext tooltipContext, List<Component> list,
            TooltipFlag tooltipFlag) {
        list.add(Component.translatable("item.noellesroles.area_blackout.lore1")
                .withStyle(style -> style.withItalic(false)).withStyle(ChatFormatting.GRAY));
    }
}
