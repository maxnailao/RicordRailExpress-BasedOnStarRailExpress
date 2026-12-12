package org.agmas.noellesroles.content.item;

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
import org.agmas.noellesroles.role.SculptorRole;

import java.util.List;

/**
 * 雕刻工具（雕刻家专属，3 点耐久）。
 *
 * <p>
 * 右键空气 / 方块：用准星找地上的石料并打开雕刻选人界面；
 * 右键石料实体也会走 {@code SculptorStoneEntity#interact} 的同一条路径。
 * 每次真正雕刻消耗 1 点耐久，耗尽后工具损坏，需要重新购买。
 * </p>
 */
public class SculptorToolItem extends Item {

    public SculptorToolItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide && player instanceof ServerPlayer serverPlayer) {
            SculptorRole.tryOpenCarveScreen(serverPlayer);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip,
            TooltipFlag flag) {
        tooltip.add(Component.translatable("item.noellesroles.sculptor_tool.tooltip")
                .withStyle(ChatFormatting.GRAY));
        super.appendHoverText(stack, context, tooltip, flag);
    }
}
