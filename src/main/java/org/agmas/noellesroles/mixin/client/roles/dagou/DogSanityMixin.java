package org.agmas.noellesroles.mixin.client.roles.dagou;

import org.agmas.noellesroles.game.roles.innocence.dagou.DogRole;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import io.wifi.starrailexpress.client.SansRenderer;
import net.minecraft.client.Minecraft;

@Mixin(value = SansRenderer.class, remap = false)
public abstract class DogSanityMixin {
    @ModifyExpressionValue(method = {"renderHint", "renderBloodTendrilsOverlay", "tick", "updateCinematicEffect",
            "updateBlurEffect", "tickHint", "lambda$initSanityPostProcess$2"}, at = @At(value = "INVOKE",
            target = "Lio/wifi/starrailexpress/cca/SREPlayerMoodComponent;getMood()F"))
    private float dog$clearVision(float mood) {
        return DogRole.isDog(Minecraft.getInstance().player) ? 1f : mood;
    }

    @ModifyExpressionValue(method = "lambda$initSanityPostProcess$0", at = @At(value = "INVOKE",
            target = "Lio/wifi/starrailexpress/cca/SREPlayerMoodComponent;getMood()F"))
    private static float dog$clearShader(float mood) {
        return DogRole.isDog(Minecraft.getInstance().player) ? 1f : mood;
    }
}
