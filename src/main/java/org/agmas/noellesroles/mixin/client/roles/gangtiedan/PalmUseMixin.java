package org.agmas.noellesroles.mixin.client.roles.gangtiedan;

import net.minecraft.client.Minecraft;
import org.agmas.noellesroles.client.ArmorClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class PalmUseMixin {
    /** 蓄力时避免同时开启容器、触发方块或使用副手。 */
    @Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
    private void armor$chargeInstead(CallbackInfo ci) {
        if (ArmorClient.canCharge((Minecraft) (Object) this)) ci.cancel();
    }
}
