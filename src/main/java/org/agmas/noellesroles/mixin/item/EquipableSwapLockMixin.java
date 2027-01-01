package org.agmas.noellesroles.mixin.item;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Equipable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.content.item.TestKidnapRopeItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 防止非创造模式玩家通过手持其他胸甲右键替换，将胸甲栏里的「测试绳子」顶下来。
 */
@Mixin(Equipable.class)
public interface EquipableSwapLockMixin {

    @Shadow
    EquipmentSlot getEquipmentSlot();

    @Inject(method = "swapWithEquipmentSlot", at = @At("HEAD"), cancellable = true)
    private void noellesroles$lockTestRopeChestSwap(
            Item item, Level level, Player player, InteractionHand hand,
            CallbackInfoReturnable<InteractionResultHolder<ItemStack>> cir) {
        if (!player.isCreative()
                && this.getEquipmentSlot() == EquipmentSlot.CHEST
                && TestKidnapRopeItem.isWearing(player)) {
            cir.setReturnValue(InteractionResultHolder.fail(player.getItemInHand(hand)));
        }
    }
}
