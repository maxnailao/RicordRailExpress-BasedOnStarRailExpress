package io.wifi.starrailexpress.mixin.entity.player;

import org.agmas.noellesroles.game.roles.neutral.chara.CharaMeta;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaRole;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaItems;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.content.item.SkinableItem;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.util.ItemSkinManager;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Inventory.class)
public class PlayerInventoryMixin {
    @Shadow
    @Final
    public Player player;

    /**
     * 事件驱动 0-tick 武器上皮：当玩家获得左轮手枪/巡警手枪/警长左轮/刀/球棒等任意可换皮武器进入背包时，
     * 立即写入该玩家当前装备的皮肤与贴纸（保留他人掉落武器上已有的非默认皮肤）。
     */
    @Inject(method = "add(ILnet/minecraft/world/item/ItemStack;)Z", at = @At("HEAD"))
    private void sre$applySkinOnAdd(int slot, ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (this.player instanceof ServerPlayer serverPlayer
                && stack != null && !stack.isEmpty()
                && stack.getItem() instanceof SkinableItem) {
            ItemSkinManager.applyEquippedSkinToStack(serverPlayer, stack, false);
        }
    }

    @Inject(method = "setItem(ILnet/minecraft/world/item/ItemStack;)V", at = @At("HEAD"))
    private void sre$applySkinOnSetItem(int slot, ItemStack stack, CallbackInfo ci) {
        if (this.player instanceof ServerPlayer serverPlayer
                && stack != null && !stack.isEmpty()
                && stack.getItem() instanceof SkinableItem) {
            ItemSkinManager.applyEquippedSkinToStack(serverPlayer, stack, false);
        }
    }

    @Inject(method = "getFreeSlot", at = @At("RETURN"), cancellable = true)
    private void sre$reserveCommands(CallbackInfoReturnable<Integer> result) {
        int free = result.getReturnValue();
        if (free != 2 && free != 8 || !(player instanceof ServerPlayer owner) || !CharaRole.fallen(owner)) return;
        var items = owner.getInventory().items;
        for (int slot = free + 1; slot < items.size(); slot++) {
            if (slot != 8 && items.get(slot).isEmpty()) {
                result.setReturnValue(slot);
                return;
            }
        }
        result.setReturnValue(-1);
    }

    @Inject(method = "removeFromSelected", at = @At("HEAD"), cancellable = true)
    private void sre$keepCommands(boolean all, CallbackInfoReturnable<ItemStack> result) {
        if (CharaItems.bound(player.getMainHandItem())) result.setReturnValue(ItemStack.EMPTY);
    }

    @Inject(method = "pickSlot", at = @At("HEAD"), cancellable = true)
    private void sre$keepBrokenSlot(int slot, CallbackInfo ci) {
        if (CharaMeta.isSlotBroken(player, slot)
                || CharaMeta.isSlotBroken(player, player.getInventory().getSuitableHotbarSlot())) {
            ci.cancel();
            if (player instanceof ServerPlayer sp) sp.inventoryMenu.sendAllDataToRemote();
        }
    }

    @WrapMethod(method = "swapPaint")
    private void tmm$invalid(double scrollAmount, @NotNull Operation<Void> original) {
        if (SRE.isLobby) {
            original.call(scrollAmount);
            return;
        }
        var gameWorldComponent = SREGameWorldComponent.KEY.get(this.player.level());

        int oldSlot = this.player.getInventory().selected;
        original.call(scrollAmount);
        var inventory = this.player.getInventory();
        for (int skip = 0; skip < 2; skip++) {
            if (CharaMeta.isSlotBroken(this.player, inventory.selected)) {
                CharaMeta.rejectScroll(this.player, inventory.selected);
            } else if (inventory.selected != 8 || gameWorldComponent.getGameStatus() != SREGameWorldComponent.GameStatus.ACTIVE
                    || !(gameWorldComponent.getRole(player) instanceof CharaRole) || player.isSpectator()
                    || !inventory.getItem(0).is(CharaItems.KNIFE) || !CharaItems.awakened(inventory.getItem(0))) break;
            original.call(scrollAmount);
        }
        SREPlayerPsychoComponent component = SREPlayerPsychoComponent.KEY.get(this.player);

        if (component.getPsychoTicks() > 0) {
            Item psychoItem = TMMItems.BAT;
            SRERole role = gameWorldComponent.getRole(player);
            if (role != null) {
                psychoItem = role.getPsychoItem();
            }
            if (((this.player.getInventory().getItem(oldSlot).is(psychoItem)) &&
                    (!this.player.getInventory().getItem(this.player.getInventory().selected).is(psychoItem)))) {
                // 幽灵幻影疯魔(type=2)：允许滚轮切换到空手
                if (!(component.type == 2
                        && this.player.getInventory().getItem(this.player.getInventory().selected).isEmpty()))
                    this.player.getInventory().selected = oldSlot;
            }
        }

    }
}
