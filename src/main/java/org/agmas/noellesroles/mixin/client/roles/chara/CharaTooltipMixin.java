package org.agmas.noellesroles.mixin.client.roles.chara;

import io.wifi.starrailexpress.client.hud.HeldItemTooltipHud;
import org.agmas.noellesroles.game.roles.neutral.chara.client.CharaHud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = HeldItemTooltipHud.class, remap = false)
public abstract class CharaTooltipMixin {
    // 刀的名称在觉醒时改变，通用提示会重新弹出并覆盖攻击条与碎心动画。
    @Inject(method = "isVisible", at = @At("HEAD"), cancellable = true)
    private static void chara$clearBladeView(CallbackInfoReturnable<Boolean> cir) {
        if (CharaHud.hideKnifeTooltip()) cir.setReturnValue(false);
    }
}
