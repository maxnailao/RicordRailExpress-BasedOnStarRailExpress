package org.agmas.noellesroles.mixin.roles.miejianguo;

import org.spongepowered.asm.mixin.injection.ModifyVariable;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import org.agmas.noellesroles.init.ModEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = SREAbilityPlayerComponent.class, remap = false)
public abstract class TimeSkillMixin {
    @ModifyVariable(method = "serverTick", at = @At("STORE"), ordinal = 0)
    private int mie$slowSkills(int step) {
        var p = ((SREAbilityPlayerComponent) (Object) this).getPlayer();
        return p.hasEffect(ModEffects.TIME_STONE) && p.tickCount % 6 != 0 ? 0 : step;
    }
}
