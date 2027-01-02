package org.agmas.noellesroles.mixin.client.roles.wanghun;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.agmas.noellesroles.game.roles.neutral.wanghun.client.WanghunClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 队伍发光与本能轮廓不能泄露不可见亡魂的位置。 */
@Mixin(Minecraft.class)
public abstract class WanghunGlowMixin {
    @Inject(method = "shouldEntityAppearGlowing", at = @At("HEAD"), cancellable = true)
    private void wanghun$glow(Entity entity, CallbackInfoReturnable<Boolean> ci) {
        if (WanghunClient.hidden(entity)) ci.setReturnValue(false);
    }
}
