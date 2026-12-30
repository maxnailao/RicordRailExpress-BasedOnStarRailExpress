package org.agmas.noellesroles.mixin.client.roles.dagou;

import org.agmas.noellesroles.game.roles.innocence.dagou.DogRole;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;

@Mixin(value = SREPlayerMoodComponent.class, remap = false)
public abstract class DogMoodMixin {
    @Inject(method = "isLowerThanMid", at = @At("HEAD"), cancellable = true)
    private void dog$keepHeldItems(CallbackInfoReturnable<Boolean> cir) {
        var player = ((SREPlayerMoodComponent) (Object) this).getPlayer();
        if (player.level().isClientSide && DogRole.isDog(player)) cir.setReturnValue(false);
    }
}
