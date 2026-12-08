package org.agmas.noellesroles.content.item;

import io.wifi.starrailexpress.util.AdventureUsable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.agmas.noellesroles.content.entity.BearTrapEntity;
import org.agmas.noellesroles.init.ModEntities;

import java.util.List;

/**
 * 捕兽夹物品
 * - 盗猎者商店以 75 金币购买
 * - 右键点击方块顶面：在地面放置一个捕兽夹实体（对所有玩家可见）
 * - 其他玩家踩中后会被夹住：无法移动 / 转向变慢 / 物品进入 5 秒冷却
 * - 被困者持续按住潜行键可挣脱
 */
public class BearTrapItem extends Item implements AdventureUsable {

    public BearTrapItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        Player player = context.getPlayer();
        if (player == null) {
            return InteractionResult.PASS;
        }
        // 只在点击方块顶面时放置
        if (context.getClickedFace() != Direction.UP) {
            return InteractionResult.PASS;
        }

        BlockPos groundPos = context.getClickedPos();
        BlockState groundState = level.getBlockState(groundPos);
        if (!groundState.isFaceSturdy(level, groundPos, Direction.UP)) {
            return InteractionResult.PASS;
        }
        BlockPos placePos = groundPos.above();
        if (!level.getBlockState(placePos).canBeReplaced()) {
            return InteractionResult.FAIL;
        }

        if (!level.isClientSide) {
            // 避免两个捕兽夹重叠
            AABB overlap = new AABB(placePos).inflate(1.0D);
            if (!level.getEntitiesOfClass(BearTrapEntity.class, overlap).isEmpty()) {
                player.displayClientMessage(
                        Component.translatable("message.noellesroles.poacher.bear_trap_too_close")
                                .withStyle(ChatFormatting.RED),
                        true);
                return InteractionResult.FAIL;
            }

            BearTrapEntity trap = new BearTrapEntity(ModEntities.BEAR_TRAP, level);
            trap.setOwner(player);
            trap.moveTo(placePos.getX() + 0.5D, placePos.getY() + 0.01D, placePos.getZ() + 0.5D,
                    Math.round(player.getYRot() / 45.0F) * 45.0F, 0.0F);
            if (!level.addFreshEntity(trap)) {
                return InteractionResult.FAIL;
            }

            level.playSound(null, placePos, SoundEvents.ANVIL_PLACE, SoundSource.BLOCKS, 0.7F, 1.2F);
            if (!player.getAbilities().instabuild) {
                context.getItemInHand().shrink(1);
            }
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.poacher.bear_trap_placed")
                            .withStyle(ChatFormatting.GREEN),
                    true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag type) {
        tooltip.add(Component.translatable("item.noellesroles.bear_trap.tooltip")
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.noellesroles.bear_trap.tooltip2")
                .withStyle(ChatFormatting.DARK_GRAY));
        super.appendHoverText(stack, context, tooltip, type);
    }
}
