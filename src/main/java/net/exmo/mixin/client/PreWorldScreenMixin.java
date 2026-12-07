package net.exmo.mixin.client;

import net.exmo.sre.loading.PreWorldUiTheme;
import net.exmo.sre.loading.TrainVoxelScene;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Screen.class)
abstract class PreWorldScreenMixin {
    @Unique private GuiGraphics sre$preWorldFrame;

    @Inject(method = "renderWithTooltip(Lnet/minecraft/client/gui/GuiGraphics;IIF)V", at = @At("HEAD"))
    private void sre$renderPreWorldFrame(GuiGraphics graphics, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (PreWorldUiTheme.shouldRenderTrainBackdrop((Screen) (Object) this)) {
            sre$preWorldFrame = graphics;
            TrainVoxelScene.shared().renderSubScreenBackdrop(graphics);
        }
    }

    @Inject(method = "renderPanorama(Lnet/minecraft/client/gui/GuiGraphics;F)V", at = @At("HEAD"), cancellable = true)
    private void sre$replacePanorama(GuiGraphics graphics, float delta, CallbackInfo ci) {
        if (!PreWorldUiTheme.shouldRenderTrainBackdrop((Screen) (Object) this)) return;
        if (sre$preWorldFrame != graphics) TrainVoxelScene.shared().renderSubScreenBackdrop(graphics);
        ci.cancel();
    }

    @Inject(method = "renderBlurredBackground(F)V", at = @At("HEAD"), cancellable = true)
    private void sre$skipPanoramaBlur(float delta, CallbackInfo ci) {
        if (PreWorldUiTheme.shouldRenderTrainBackdrop((Screen) (Object) this)) ci.cancel();
    }

    @Inject(method = "renderMenuBackground(Lnet/minecraft/client/gui/GuiGraphics;IIII)V", at = @At("HEAD"), cancellable = true)
    private void sre$skipVanillaBackground(GuiGraphics graphics, int left, int top, int right, int bottom, CallbackInfo ci) {
        if (PreWorldUiTheme.shouldRenderTrainBackdrop((Screen) (Object) this)) ci.cancel();
    }

    @Inject(method = "render(Lnet/minecraft/client/gui/GuiGraphics;IIF)V", at = @At("TAIL"))
    private void sre$directTransition(GuiGraphics graphics, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (sre$preWorldFrame != graphics) PreWorldUiTheme.renderTransition((Screen) (Object) this, graphics);
    }

    @Inject(method = "renderWithTooltip(Lnet/minecraft/client/gui/GuiGraphics;IIF)V", at = @At("TAIL"))
    private void sre$finalTransition(GuiGraphics graphics, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        sre$preWorldFrame = null;
        PreWorldUiTheme.renderTransition((Screen) (Object) this, graphics);
    }
}
