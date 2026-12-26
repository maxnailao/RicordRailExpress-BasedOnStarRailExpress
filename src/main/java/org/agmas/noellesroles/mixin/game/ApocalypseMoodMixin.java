package org.agmas.noellesroles.mixin.game;

import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import org.agmas.noellesroles.init.ModEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SREPlayerMoodComponent.class)
abstract class ApocalypseMoodMixin {
    @Inject(method = {"eatFood", "drinkCocktail"}, at = @At("HEAD"), cancellable = true, remap = false)
    private void noellesroles$blockFamineFoodRestoration(CallbackInfo ci) {
        var mood = (SREPlayerMoodComponent) (Object) this;
        if (mood.getPlayer().hasEffect(ModEffects.APOCALYPSE_HUNGER)) ci.cancel();
        else org.agmas.noellesroles.game.apocalypse.TrumpetOmenManager.consumed(mood.getPlayer());
    }
}
