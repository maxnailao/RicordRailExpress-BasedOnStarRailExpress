package org.agmas.noellesroles.mixin.roles.chara;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaMeta;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SREPlayerPsychoComponent.class)
abstract class CharaPsychoSlotMixin {
    // 客户端自动选武器和服务端判断能否换槽必须跳过同一格。
    @WrapOperation(method = {"clientTick", "findPsychoWeaponSlot"}, remap = false,
            at = @At(value = "INVOKE", remap = true,
                    target = "Lnet/minecraft/world/entity/player/Inventory;getItem(I)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack chara$skipBrokenSlot(Inventory inventory, int slot, Operation<ItemStack> original) {
        return CharaMeta.isSlotBroken(inventory.player, slot) ? ItemStack.EMPTY : original.call(inventory, slot);
    }
}
