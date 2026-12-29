package org.agmas.noellesroles.mixin.client.roles.dagou;

import org.agmas.noellesroles.game.roles.innocence.dagou.DogRole;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import io.wifi.starrailexpress.client.render.entity.PlayerBodyEntityRenderer;
import net.minecraft.client.Minecraft;

@Mixin(PlayerBodyEntityRenderer.class)
public abstract class DogBodyMixin {
    @ModifyExpressionValue(method = "render(Lio/wifi/starrailexpress/content/entity/PlayerBodyEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(value = "INVOKE", target = "Lio/wifi/starrailexpress/cca/SREPlayerMoodComponent;isLowerThanDepressed()Z", remap = false))
    private boolean dog$showBodies(boolean low) {
        return low && !DogRole.isDog(Minecraft.getInstance().player);
    }
}
