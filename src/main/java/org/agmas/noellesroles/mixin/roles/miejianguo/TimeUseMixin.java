package org.agmas.noellesroles.mixin.roles.miejianguo;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.init.ModEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
public abstract class TimeUseMixin {
    @Inject(method = "updateUsingItem", at = @At("HEAD"), cancellable = true)
    private void mie$slowUse(CallbackInfo ci) {
        if ((Object) this instanceof Player p && p.hasEffect(ModEffects.TIME_STONE) && p.tickCount % 6 != 0)
            ci.cancel();
    }
}
