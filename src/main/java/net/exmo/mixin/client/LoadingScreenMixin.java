package net.exmo.mixin.client;

import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.client.gui.screen.WithParentScreenPauseScreen;
import net.exmo.sre.loading.PreWorldUiTheme;
import net.exmo.sre.loading.SREReceivingLevelScreen;
import net.exmo.sre.loading.StarRailExpressTitleScreen;
import net.exmo.sre.loading.StarRailLoadingOverlay;
import net.exmo.sre.loading.TrainLoadingScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public class LoadingScreenMixin {
    @Shadow private boolean clientLevelTeardownInProgress;

    @ModifyVariable(method = "setScreen(Lnet/minecraft/client/gui/screens/Screen;)V", at = @At("HEAD"), ordinal = 0, argsOnly = true)
    private Screen setScreen(Screen screen) {
        if (!SREClientConfig.instance().disableCustomLoadingScreen) {
            if (screen instanceof LevelLoadingScreen levelLoadingScreen) {
                return new TrainLoadingScreen(levelLoadingScreen.progressListener, () -> false);
            }
            if (screen instanceof ReceivingLevelScreen receivingLevelScreen && !(screen instanceof SREReceivingLevelScreen)) {
                return new SREReceivingLevelScreen(receivingLevelScreen.levelReceived, receivingLevelScreen.reason);
            }
        }
        if (SREClientConfig.instance().disableCustomTitleScreen) {
            if (screen instanceof StarRailExpressTitleScreen) return new TitleScreen(false);
        } else {
            Minecraft minecraft = (Minecraft) (Object) this;
            if (minecraft.level == null && ((screen == null && !clientLevelTeardownInProgress)
                    || (screen != null && screen.getClass() == TitleScreen.class && !PreWorldUiTheme.isVanillaTitleRequested(screen)))) {
                return new StarRailExpressTitleScreen();
            } else if (screen instanceof PauseScreen ps && !(screen instanceof WithParentScreenPauseScreen)) {
                return new WithParentScreenPauseScreen(ps.showPauseMenu);
            }
        }
        return screen;
    }

    @Inject(method = "setScreen(Lnet/minecraft/client/gui/screens/Screen;)V", at = @At("TAIL"))
    private void sre$trackPreWorldPage(Screen screen, CallbackInfo ci) {
        Minecraft minecraft = (Minecraft) (Object) this;
        PreWorldUiTheme.screenChanged(minecraft.level == null ? minecraft.screen : null);
    }

    @ModifyVariable(method = "setOverlay(Lnet/minecraft/client/gui/screens/Overlay;)V", at = @At("HEAD"), ordinal = 0, argsOnly = true)
    private Overlay setOverlay(Overlay overlay) {
        Minecraft minecraft = (Minecraft) (Object) this;
        if (minecraft.getOverlay() instanceof StarRailLoadingOverlay previous && previous != overlay) previous.releaseCapture();
        if (SREClientConfig.instance().disableCustomLoadingScreen) {
            return overlay;
        }
        if (overlay instanceof LoadingOverlay loadingOverlay) {
            return new StarRailLoadingOverlay(loadingOverlay.minecraft, loadingOverlay.reload, loadingOverlay.onFinish,
                    loadingOverlay.fadeIn);
        }
        return overlay;
    }

}
