package io.wifi.starrailexpress.mixin.client.items;

import io.wifi.starrailexpress.client.XueyujihaiGunManager;
import io.wifi.starrailexpress.client.XueyujihaiInspectAnimation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 血狱棘骸检视期间开枪（右键使用枪械）立即打断检视。
 * 客户端右键开火走 {@link MultiPlayerGameMode#useItem}，在 HEAD 先掐掉检视，
 * 避免检视动画残留并让本次开火按正常持枪姿态触发。
 */
@Mixin(MultiPlayerGameMode.class)
public class GunUseInterruptInspectMixin {

    @Inject(method = "useItem(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/InteractionResult;",
            at = @At("HEAD"))
    private void xueyu$interruptInspectOnUse(Player player, InteractionHand hand,
            CallbackInfoReturnable<InteractionResult> cir) {
        if (!XueyujihaiInspectAnimation.isActive()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (player != mc.player || hand != InteractionHand.MAIN_HAND) {
            return;
        }
        ItemStack stack = player.getMainHandItem();
        if (XueyujihaiGunManager.isXueyuGun(player, stack)) {
            XueyujihaiInspectAnimation.stop();
        }
    }
}
