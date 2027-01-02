package org.agmas.noellesroles.mixin.roles.wanghun;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.game.modes.funny.rotation.LightningDraftState;
import org.agmas.noellesroles.game.roles.neutral.wanghun.WanghunRole;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import java.util.function.Predicate;

/** 亡魂保留普通中立池资格，但不进入职业轮抽候选。 */
@Mixin(LightningDraftState.class)
public abstract class WanghunDraftMixin {
    @ModifyArg(method = "initializeRolePool", at = @At(value = "INVOKE",
            target = "Lorg/agmas/harpymodloader/modded_murder/RoleAssignmentPool;create(Ljava/lang/String;Ljava/util/function/Predicate;)Lorg/agmas/harpymodloader/modded_murder/RoleAssignmentPool;"), index = 1, remap = false)
    private Predicate<SRERole> wanghun$exclude(Predicate<SRERole> original) {
        return original.and(role -> !(role instanceof WanghunRole));
    }
}
