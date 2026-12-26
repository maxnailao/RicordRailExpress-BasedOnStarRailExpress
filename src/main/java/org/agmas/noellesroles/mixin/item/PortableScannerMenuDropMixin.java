package org.agmas.noellesroles.mixin.item;

import io.wifi.starrailexpress.api.RoleMethodDispatcher;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.content.item.PortableIdentityScannerItem;
import org.agmas.noellesroles.game.apocalypse.ApocalypseItems;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 背包丢单件/整组和鼠标移出界面丢弃，均在物品被移走前执行同一丢弃规则。 */
@Mixin(AbstractContainerMenu.class)
public abstract class PortableScannerMenuDropMixin {
    private static boolean noellesroles$isBound(ItemStack stack) {
        return ApocalypseItems.isSeal(stack) || stack.is(ApocalypseItems.SOUL_LANTERN) || stack.is(org.agmas.noellesroles.init.ModItems.CORRUPT_BADGE);
    }

    @Inject(method = "clicked", at = @At("HEAD"), cancellable = true)
    private void noellesroles$guardScannerMenuDrop(int slot, int button, ClickType action, Player player, CallbackInfo ci) {
        if (player.isCreative()) return;
        AbstractContainerMenu menu = (AbstractContainerMenu) (Object) this;
        var clickedSlot = slot >= 0 && slot < menu.slots.size() ? menu.getSlot(slot) : null;
        ItemStack clicked = clickedSlot == null ? ItemStack.EMPTY : clickedSlot.getItem();
        boolean hotbarSeal = action == ClickType.SWAP && (button >= 0 && button < 9 || button == 40)
                && noellesroles$isBound(player.getInventory().getItem(button));
        boolean touchesSeal = noellesroles$isBound(menu.getCarried()) || noellesroles$isBound(clicked) || hotbarSeal;
        if (touchesSeal && (!(menu instanceof net.minecraft.world.inventory.InventoryMenu)
                || clickedSlot == null || clickedSlot.container != player.getInventory()
                || action == ClickType.THROW || action == ClickType.QUICK_MOVE)) {
            if (player instanceof ServerPlayer) menu.sendAllDataToRemote();
            ci.cancel();
            return;
        }
        ItemStack stack;
        if (action == ClickType.THROW && slot >= 0 && slot < menu.slots.size()) {
            stack = menu.getSlot(slot).getItem();
        } else if (action == ClickType.PICKUP && slot == -999) {
            stack = menu.getCarried();
        } else return;
        if (!(stack.getItem() instanceof PortableIdentityScannerItem)) return;
        // 复用普通丢弃入口，也保留验尸官原有的首次150秒限制。
        InteractionResult result = RoleMethodDispatcher.callOnDropItem(player, stack);
        if (result == InteractionResult.FAIL || result == InteractionResult.CONSUME
                || result == InteractionResult.CONSUME_PARTIAL) {
            if (player instanceof ServerPlayer) menu.sendAllDataToRemote();
            ci.cancel();
        }
    }
}
