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
        if (ApocalypseItems.isSeal(((ServerPlayer) (Object) this).getMainHandItem())) cir.setReturnValue(false);
    }
}
