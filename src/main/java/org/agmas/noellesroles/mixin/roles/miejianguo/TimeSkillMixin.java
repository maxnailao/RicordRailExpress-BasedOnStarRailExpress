package org.agmas.noellesroles.mixin.roles.miejianguo;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import org.agmas.noellesroles.game.apocalypse.SeventhSealManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = SREAbilityPlayerComponent.class, remap = false)
public abstract class TimeSkillMixin {
    @ModifyReturnValue(method = "cooldownStep", at = @At("RETURN"))
    private int mie$battleStep(int step) {
        if (step == 0) return 0;
        return SeventhSealManager.playerCooldownStep(((SREAbilityPlayerComponent) (Object) this).getPlayer());
    }
}
