package org.agmas.noellesroles.mixin.game;

import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.game.apocalypse.ApocalypseItems;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerPlayer.class)
abstract class ApocalypseSealDropMixin {
    @Inject(method = "drop(Z)Z", at = @At("HEAD"), cancellable = true)
    private void noellesroles$keepPersonalSeal(boolean all, CallbackInfoReturnable<Boolean> cir) {
        var stack = ((ServerPlayer) (Object) this).getMainHandItem();
        if (ApocalypseItems.isSeal(stack) || stack.is(ApocalypseItems.SOUL_LANTERN) || stack.is(org.agmas.noellesroles.init.ModItems.CORRUPT_BADGE)) cir.setReturnValue(false);
    }
}
