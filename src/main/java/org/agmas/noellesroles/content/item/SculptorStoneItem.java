package org.agmas.noellesroles.content.item;

import io.wifi.starrailexpress.util.AdventureUsable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.content.entity.SculptorStoneEntity;
import org.agmas.noellesroles.init.ModEntities;
import org.agmas.noellesroles.role.SculptorRole;

import java.util.List;

/**
 * 雕刻石料（雕刻家专属）。
 *
 * <p>
 * 对地面右键，在点击面上放置一块两格高的「未雕刻石料」实体；
 * 随后手持雕刻工具右键石料，从已记录的长相中挑一个雕成雕像假人。
 * </p>
 */
public class SculptorStoneItem extends Item implements AdventureUsable {

    public SculptorStoneItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        Player player = context.getPlayer();
        if (player == null) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide) {
            if (!SculptorRole.isSculptor(player)) {
                player.displayClientMessage(
                        Component.translatable("message.noellesroles.sculptor.not_sculptor")
                                .withStyle(ChatFormatting.RED),
                        true);
                return InteractionResult.FAIL;
            }
            BlockPos placePos = context.getClickedPos().relative(context.getClickedFace());
            // 石料是两格高，必须上下两格都能放，且脚下有实体方块支撑（避免凭空浮空）
            if (!level.getBlockState(placePos).canBeReplaced()
                    || !level.getBlockState(placePos.above()).canBeReplaced()
                    || !level.getBlockState(placePos.below()).isFaceSturdy(level, placePos.below(),
                            net.minecraft.core.Direction.UP)) {
                player.displayClientMessage(
                        Component.translatable("message.noellesroles.sculptor.no_space")
                                .withStyle(ChatFormatting.RED),
                        true);
                return InteractionResult.FAIL;
            }

            SculptorStoneEntity stone = ModEntities.SCULPTOR_STONE.create(level);
            if (stone == null) {
                return InteractionResult.FAIL;
            }
            stone.moveTo(placePos.getX() + 0.5D, placePos.getY(), placePos.getZ() + 0.5D, 0.0F, 0.0F);
            level.addFreshEntity(stone);

            if (!player.isCreative()) {
                context.getItemInHand().shrink(1);
            }
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.sculptor.stone_placed")
                            .withStyle(ChatFormatting.GOLD),
                    true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip,
            TooltipFlag flag) {
        tooltip.add(Component.translatable("item.noellesroles.sculptor_stone.tooltip")
                .withStyle(ChatFormatting.GRAY));
        super.appendHoverText(stack, context, tooltip, flag);
    }
}
