package org.agmas.noellesroles.mixin.roles.wanghun;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.game.roles.neutral.wanghun.BloodScytheItem;
import org.agmas.noellesroles.game.roles.neutral.wanghun.WanghunRole;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 绑定镰刃只能留在本人背包，暂存者不能操作任何容器。 */
@Mixin(AbstractContainerMenu.class)
public abstract class WanghunContainerMixin {
    @Inject(method = "clicked", at = @At("HEAD"), cancellable = true)
    private void wanghun$bind(int slot, int button, ClickType type, Player player, CallbackInfo ci) {
        if (player.level().isClientSide) return;
        var menu = (AbstractContainerMenu) (Object) this;
        ItemStack clicked = slot >= 0 && slot < menu.slots.size() ? menu.getSlot(slot).getItem() : ItemStack.EMPTY;
        var swapped = type == ClickType.SWAP && button >= 0 && button < player.getInventory().getContainerSize()
                ? player.getInventory().getItem(button) : ItemStack.EMPTY;
        boolean scythe = BloodScytheItem.isScythe(clicked) || BloodScytheItem.isScythe(menu.getCarried()) || BloodScytheItem.isScythe(swapped);
        if (WanghunRole.locked(player) || WanghunRole.data(player) != null && scythe
                && (menu != player.inventoryMenu || type == ClickType.THROW || type == ClickType.CLONE)) ci.cancel();
    }
}
