package org.agmas.noellesroles.mixin.client.roles.penguin;

import com.mojang.blaze3d.vertex.PoseStack;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import org.agmas.noellesroles.client.renderer.penguin.PenguinRenderer;
import org.agmas.noellesroles.role.ModRoles;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerRenderer.class)
public abstract class PenguinRenderMixin {
    @Unique
    private static boolean noellesroles$isPenguin(AbstractClientPlayer player) {
        var game = SREGameWorldComponent.getInstance(player);
        return game.isRunning() && !player.isSpectator() && !player.isInvisible()
                && game.isRole(player, ModRoles.STINKY_PENGUIN);
    }

    @Inject(method = "renderRightHand", at = @At("HEAD"), cancellable = true)
    private void noellesroles$rightFlipper(PoseStack stack, MultiBufferSource buffers, int light,
                                          AbstractClientPlayer player, CallbackInfo ci) {
        if (!noellesroles$isPenguin(player)) return;
        PenguinRenderer.renderFlipper(true, stack, buffers, light);
        ci.cancel();
    }

    @Inject(method = "renderLeftHand", at = @At("HEAD"), cancellable = true)
    private void noellesroles$leftFlipper(PoseStack stack, MultiBufferSource buffers, int light,
                                         AbstractClientPlayer player, CallbackInfo ci) {
        if (!noellesroles$isPenguin(player)) return;
        PenguinRenderer.renderFlipper(false, stack, buffers, light);
        ci.cancel();
    }

    @Inject(method = "render(Lnet/minecraft/client/player/AbstractClientPlayer;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD"), cancellable = true)
    private void noellesroles$renderPenguin(AbstractClientPlayer player, float yaw, float delta, PoseStack stack,
                                          MultiBufferSource buffers, int light, CallbackInfo ci) {
        if (!noellesroles$isPenguin(player)) return;
        PenguinRenderer.render(player, delta, stack, buffers, light);
        ci.cancel();
    }
}
