package org.agmas.noellesroles.mixin.client.roles.chara;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.Minecraft;
import org.agmas.noellesroles.game.roles.neutral.chara.client.CharaAfterlife;
import org.agmas.noellesroles.game.roles.neutral.chara.client.CharaHud;
import org.agmas.noellesroles.game.roles.neutral.chara.client.CharaWindowMeta;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
public abstract class CharaMinecraftMetaMixin {
    @Inject(method = "openChatScreen", at = @At("HEAD"), cancellable = true)
    private void chara$lostVoice(String initial, CallbackInfo ci) {
        if (CharaAfterlife.active()) {
            CharaAfterlife.attempt(true);
            ci.cancel();
        }
    }

    @Inject(method = "startAttack()Z", at = @At("HEAD"), cancellable = true)
    private void chara$toggleErase(CallbackInfoReturnable<Boolean> cir) {
        if (CharaHud.tryToggleEraseBlade()) cir.setReturnValue(false);
    }

    @Inject(method = "continueAttack(Z)V", at = @At("HEAD"), cancellable = true)
    private void chara$holdErase(boolean leftClick, CallbackInfo ci) {
        if (leftClick && CharaHud.holdingErase()) ci.cancel();
    }

    @ModifyReturnValue(method = "createTitle()Ljava/lang/String;", at = @At("RETURN"))
    private String chara$resolveTitle(String original) { return CharaWindowMeta.resolveTitle(original); }

    @Inject(method = "setWindowActive(Z)V", at = @At("TAIL"))
    private void chara$focusChanged(boolean focused, CallbackInfo ci) { CharaWindowMeta.onWindowFocusChanged(focused); }
}
