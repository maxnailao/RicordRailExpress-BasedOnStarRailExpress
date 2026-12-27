package org.agmas.noellesroles.mixin.client.roles.apocalypse;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import io.wifi.starrailexpress.cca.PlayerBodyEntityComponent;
import io.wifi.starrailexpress.client.render.entity.PlayerBodyEntityRenderer;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerBodyEntityRenderer.class)
public abstract class AshenBodyRenderMixin {
    @Inject(method = "setupRotations(Lio/wifi/starrailexpress/content/entity/PlayerBodyEntity;Lcom/mojang/blaze3d/vertex/PoseStack;FFFF)V",
            at = @At("HEAD"))
    private void apocalypse$settle(PlayerBodyEntity body, PoseStack poses, float age, float yaw,
                                   float partial, float scale, CallbackInfo callback) {
        if (PlayerBodyEntityComponent.KEY.get(body).isAshen()) poses.translate(0, -.04, 0);
    }

    @ModifyExpressionValue(method = "render(Lio/wifi/starrailexpress/content/entity/PlayerBodyEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/model/HumanoidModel;Lnet/minecraft/client/renderer/RenderType;FF)V",
            at = @At(value = "INVOKE", target = "Lorg/agmas/noellesroles/client/ClientEmbalmerPaletteState;blend(Ljava/util/UUID;I)I", remap = false))
    private int apocalypse$charcoal(int tint, @Local(argsOnly = true) PlayerBodyEntity body) {
        if (!PlayerBodyEntityComponent.KEY.get(body).isAshen()) return tint;
        int red = (tint >> 16 & 255) / 5 + 12;
        int green = (tint >> 8 & 255) / 6 + 7;
        int blue = (tint & 255) / 6 + 6;
        return (tint & 0xFF000000) | red << 16 | green << 8 | blue;
    }
}
