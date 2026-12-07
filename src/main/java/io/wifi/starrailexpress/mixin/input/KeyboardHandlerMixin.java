package io.wifi.starrailexpress.mixin.input;

import io.wifi.starrailexpress.client.SecurityCameraClientState;
import net.minecraft.client.KeyboardHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
public abstract class KeyboardHandlerMixin {


    //we need here so we can cancel normal press. cant use event
    @Inject(method = "keyPress",
            at = @At(target = "Lcom/mojang/blaze3d/platform/InputConstants;getKey(II)Lcom/mojang/blaze3d/platform/InputConstants$Key;", value = "INVOKE",
                    shift = At.Shift.BEFORE),
            cancellable = true)
    protected void supp$onKeyPressCancellable(long windowPointer, int key, int scanCode, int action, int modifiers, CallbackInfo ci) {
        if (io.wifi.starrailexpress.client.ReporterTerminalClient.onKeyPress(key, action)) {
            ci.cancel();
            return;
        }
        if (SecurityCameraClientState.onEarlyKeyPress(key, scanCode, action, modifiers)) {
            ci.cancel();
        }
    }
}
