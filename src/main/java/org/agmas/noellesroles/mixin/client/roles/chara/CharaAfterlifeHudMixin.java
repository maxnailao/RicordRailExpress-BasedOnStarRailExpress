package org.agmas.noellesroles.mixin.client.roles.chara;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.GameplayTipHud;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import io.wifi.starrailexpress.client.gui.OpeningPresentationCoordinator;
import org.agmas.noellesroles.game.roles.neutral.chara.client.CharaAfterlife;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = OpeningPresentationCoordinator.class, remap = false)
abstract class CharaAfterlifeHudMixin {
    @ModifyReturnValue(method = "shouldSuppressGameplayHud", at = @At("RETURN"))
    private static boolean chara$hideSpectatorHelp(boolean hidden) {
        return hidden || CharaAfterlife.active();
    }
}

@Mixin(value = SREClient.class, remap = false)
abstract class CharaAnonymousViewMixin {
    @ModifyReturnValue(method = "getLooseEndPenalty", at = @At("RETURN"))
    private static boolean chara$anonymousBodies(boolean anonymous) {
        return anonymous || CharaAfterlife.active();
    }
}

@Mixin(value = GameplayTipHud.class, remap = false)
abstract class CharaAfterlifeTipMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private static void chara$hideTips(CallbackInfo ci) {
        if (CharaAfterlife.active()) ci.cancel();
    }
}

/** 抉择与案卷使用全屏黑幕，配方等原版提示留到返回大厅后显示。 */
@Mixin(net.minecraft.client.gui.components.toasts.ToastComponent.class)
abstract class CharaEndingToastMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void chara$holdNotifications(net.minecraft.client.gui.GuiGraphics graphics, CallbackInfo ci) {
        var screen = net.minecraft.client.Minecraft.getInstance().screen;
        if (screen instanceof org.agmas.noellesroles.game.roles.neutral.chara.client.CharaEraseChoiceScreen
                || screen instanceof io.wifi.starrailexpress.client.gui.settlement.RoundSettlementScreen desk && desk.erased())
            ci.cancel();
    }
}
