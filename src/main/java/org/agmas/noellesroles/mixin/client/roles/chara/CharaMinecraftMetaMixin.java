package org.agmas.noellesroles.mixin.client.roles.chara;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.Minecraft;
import org.agmas.noellesroles.game.roles.neutral.chara.client.CharaWindowMeta;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class CharaMinecraftMetaMixin {
    @ModifyReturnValue(method = "createTitle()Ljava/lang/String;", at = @At("RETURN"))
    private String chara$resolveTitle(String original) { return CharaWindowMeta.resolveTitle(original); }

    @Inject(method = "setWindowActive(Z)V", at = @At("TAIL"))
    private void chara$focusChanged(boolean focused, CallbackInfo ci) { CharaWindowMeta.onWindowFocusChanged(focused); }
}
