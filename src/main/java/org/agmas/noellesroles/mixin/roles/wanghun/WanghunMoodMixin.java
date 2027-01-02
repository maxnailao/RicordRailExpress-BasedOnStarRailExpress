package org.agmas.noellesroles.mixin.roles.wanghun;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.game.roles.neutral.wanghun.WanghunRole;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** 只乘原有理智消耗速率，不放大回血、食物或一次性理智修改。 */
@Mixin(SREPlayerMoodComponent.class)
public abstract class WanghunMoodMixin {
    @Shadow @Final private Player player;
    @ModifyExpressionValue(method = {"serverTick", "clientTick"}, at = @At(value = "INVOKE",
            target = "Lorg/agmas/noellesroles/init/ModEffects;getMoodDrainMultiplier(Lnet/minecraft/world/entity/LivingEntity;)F"), remap = false)
    private float wanghun$drain(float multiplier) {
        var role = SREGameWorldComponent.KEY.get(player.level()).getRole(player);
        return role != null && role.isInnocent() && WanghunRole.marked(player) ? multiplier * 1.2F : multiplier;
    }
}
