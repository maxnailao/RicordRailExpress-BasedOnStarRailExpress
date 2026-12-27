package io.wifi.starrailexpress.mixin.client.ui;

import net.exmo.sre.loading.CinemaLayer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiGraphics.class)
abstract class CinemaBoundaryMixin {
    @Shadow public abstract MultiBufferSource.BufferSource bufferSource();

    // Vanilla only flushes managed draws when changing the clip or shader color.
    @Inject(method = {"applyScissor", "setColor", "innerBlit"}, at = @At("HEAD"))
    private void sre$finishCinemaLayer(CallbackInfo ci) {
        var source = bufferSource();
        if (((BufferAccess) source).sre$lastSharedType() instanceof CinemaLayer) {
            source.endLastBatch();
        }
    }

    @Mixin(MultiBufferSource.BufferSource.class)
    public interface BufferAccess {
        @Accessor("lastSharedType")
        RenderType sre$lastSharedType();
    }
}
