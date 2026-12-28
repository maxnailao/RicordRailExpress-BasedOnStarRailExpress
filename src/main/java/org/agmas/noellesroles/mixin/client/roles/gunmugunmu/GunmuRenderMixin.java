package org.agmas.noellesroles.mixin.client.roles.gunmugunmu;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import org.agmas.noellesroles.init.ModEffects;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import org.agmas.noellesroles.client.GunmuRenderer;
import org.agmas.noellesroles.game.roles.innocence.gunmugunmu.GunmuRoleData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerRenderer.class)
public abstract class GunmuRenderMixin {
    @Inject(method = "render(Lnet/minecraft/client/player/AbstractClientPlayer;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD"), cancellable = true)
    private void noellesroles$replacePlayer(AbstractClientPlayer player, float yaw, float delta,
            PoseStack poses, MultiBufferSource buffers, int light, CallbackInfo ci) {
        int form = GunmuRoleData.form(player);
        if (form == GunmuRoleData.FACE) {
            var self = Minecraft.getInstance().player;
            if (self == player || (self != null && !self.hasEffect(ModEffects.PLAYER_ISOLATION))) {
                GunmuRenderer.largeFace(poses, buffers);
            }
        }
        if (form == GunmuRoleData.HIDDEN || form == GunmuRoleData.FACE) ci.cancel();
    }
}
