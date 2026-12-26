package org.agmas.noellesroles.mixin.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.apocalypse.client.SeventhSealVoteHud;
import org.agmas.noellesroles.game.apocalypse.client.Act2WorldEasterEgg;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClientLevel.class)
public abstract class SeventhSealSkyMixin {
    @Inject(method = "getSkyColor", at = @At("RETURN"), cancellable = true)
    private void seventh$sky(CallbackInfoReturnable<Vec3> cir) {
        float p = SeventhSealVoteHud.sunrise();
        if (p > 0) cir.setReturnValue(cir.getReturnValue().lerp(new Vec3(1, .54 + .31*p, .48 + .24*p), p));
        else {
            float twilight = Act2WorldEasterEgg.skyTintStrength();
            if (twilight > 0) cir.setReturnValue(cir.getReturnValue().lerp(new Vec3(.35, .095, .255), twilight));
        }
    }

    @Inject(method = "getSkyDarken", at = @At("RETURN"), cancellable = true)
    private void seventh$light(CallbackInfoReturnable<Float> cir) {
        float p = SeventhSealVoteHud.sunrise();
        if (p > 0) cir.setReturnValue(Mth.lerp(p, cir.getReturnValue(), 1f));
    }
}
