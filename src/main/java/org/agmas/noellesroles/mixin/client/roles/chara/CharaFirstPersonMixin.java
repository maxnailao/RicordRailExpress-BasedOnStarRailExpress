package org.agmas.noellesroles.mixin.client.roles.chara;

import org.agmas.noellesroles.game.roles.neutral.chara.client.CharaKnifeAnim;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// FirstPerson 的原版手持名单会同时隐藏两条手臂。仅在它绘制本机身体时驱动原有骨骼。
@Pseudo
@Mixin(targets = "dev.tr7zw.firstperson.FirstPersonModelCore", remap = false)
public abstract class CharaFirstPersonMixin {
    @Inject(method = "setRenderingPlayer", at = @At("RETURN"))
    private void chara$body(boolean rendering, CallbackInfo ci) {
        CharaKnifeAnim.setRenderingBody(rendering);
    }
}
