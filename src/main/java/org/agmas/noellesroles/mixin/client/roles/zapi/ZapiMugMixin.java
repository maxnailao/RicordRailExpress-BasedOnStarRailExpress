package org.agmas.noellesroles.mixin.client.roles.zapi;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import org.agmas.noellesroles.client.ZapiMugRenderer;
import org.agmas.noellesroles.init.ModEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = PlayerRenderer.class, priority = 1100)
public abstract class ZapiMugMixin {
    @Inject(method = "render(Lnet/minecraft/client/player/AbstractClientPlayer;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD"), cancellable = true)
    private void noellesroles$renderMug(AbstractClientPlayer player, float yaw, float delta,
            PoseStack poses, MultiBufferSource buffers, int light, CallbackInfo ci) {
        if (!player.hasEffect(ModEffects.ZAPI_MUG) || player.isSpectator() || player.isInvisible()) return;
        var self = Minecraft.getInstance().player;
        if (self != null && (self == player || !self.hasEffect(ModEffects.PLAYER_ISOLATION))) {
            ZapiMugRenderer.render(player, delta, poses, buffers, light);
        }
        ci.cancel();
    }
}
