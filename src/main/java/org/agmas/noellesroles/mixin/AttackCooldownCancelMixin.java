package org.agmas.noellesroles.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.content.item.DreamAxeItem;
import org.agmas.noellesroles.init.ModEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Player.class)
public class AttackCooldownCancelMixin {

    /**
     * 梦魇铁斧把满蓄力作为出手条件，保留原版蓄力才能让准星和服务端使用同一进度。
     */
    @ModifyReturnValue(method = "getAttackStrengthScale", at = @At("RETURN"))
    private float noellesroles$cancelAttackCooldown(float original) {
        Player self = (Player) (Object) this;
        if (self.hasEffect(ModEffects.GONGJIJIANGEOFF)
                && !(self.getMainHandItem().getItem() instanceof DreamAxeItem)) {
            return 1.0f;
        }
        return original;
    }
}
