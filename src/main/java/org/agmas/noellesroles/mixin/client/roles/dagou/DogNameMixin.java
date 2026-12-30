package org.agmas.noellesroles.mixin.client.roles.dagou;

import org.agmas.noellesroles.game.roles.innocence.dagou.DogRole;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import io.wifi.starrailexpress.client.SREClientEvents;
import net.minecraft.client.Minecraft;

@Mixin(value = SREClientEvents.class, remap = false)
public abstract class DogNameMixin {
    @ModifyExpressionValue(method = "lambda$registerRoleNameRendererEvents$5", at = @At(value = "INVOKE",
            target = "Lio/wifi/starrailexpress/cca/SREPlayerMoodComponent;getMood()F"))
    private static float dog$showNames(float mood) {
        return DogRole.isDog(Minecraft.getInstance().player) ? 1f : mood;
    }
}
