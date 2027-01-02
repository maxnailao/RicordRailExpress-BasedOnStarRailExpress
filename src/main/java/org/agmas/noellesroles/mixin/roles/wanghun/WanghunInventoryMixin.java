package org.agmas.noellesroles.mixin.roles.wanghun;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.game.roles.neutral.wanghun.BloodScytheItem;
import org.agmas.noellesroles.game.roles.neutral.wanghun.WanghunRole;
import org.agmas.noellesroles.game.roles.neutral.wanghun.WanghunRules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 保护绑定镰刃不被原版丢弃和职业的背包抽取接口取走。 */
@Mixin(Inventory.class)
public abstract class WanghunInventoryMixin {
    @Shadow @Final public Player player;
    private boolean wanghun$bound(int slot) {
        var inventory=(Inventory)(Object)this;
        if(slot<0||slot>=inventory.getContainerSize())return false;
        var data=WanghunRole.data(player);
        return data!=null&&data.phase==WanghunRules.Phase.TRIAL&&data.shieldBroken
                &&BloodScytheItem.isScythe(inventory.getItem(slot));
    }
    @Inject(method="removeItem",at=@At("HEAD"),cancellable=true)
    private void wanghun$remove(int slot,int count,CallbackInfoReturnable<ItemStack> ci){if(wanghun$bound(slot))ci.setReturnValue(ItemStack.EMPTY);}
    @Inject(method="removeItemNoUpdate",at=@At("HEAD"),cancellable=true)
    private void wanghun$removeAll(int slot,CallbackInfoReturnable<ItemStack> ci){if(wanghun$bound(slot))ci.setReturnValue(ItemStack.EMPTY);}
}
