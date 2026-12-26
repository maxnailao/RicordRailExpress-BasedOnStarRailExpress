package org.agmas.noellesroles.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import org.agmas.noellesroles.game.apocalypse.client.SeventhSealVoteHud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
public abstract class SeventhSealHandMixin {
    @Inject(method = "renderHandsWithItems", at = @At("HEAD"), cancellable = true)
    private void seventh$hide(float partial, PoseStack pose, MultiBufferSource.BufferSource buffers,
                              LocalPlayer player, int light, CallbackInfo ci) {
        if (SeventhSealVoteHud.isCameraDetached()) ci.cancel();
    }
}
