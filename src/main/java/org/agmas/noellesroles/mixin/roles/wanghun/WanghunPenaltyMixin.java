package org.agmas.noellesroles.mixin.roles.wanghun;

import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.component.DeathPenaltyComponent;
import org.agmas.noellesroles.game.roles.neutral.wanghun.WraithStashManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 暂存属于存活，不让死亡惩罚的自动存活清理提前解开摄像机。 */
@Mixin(DeathPenaltyComponent.class)
public abstract class WanghunPenaltyMixin {
    @Shadow @Final private Player player;
    @Inject(method = "check", at = @At("HEAD"), cancellable = true, remap = false)
    private void wanghun$keepCamera(CallbackInfo ci) { if (WraithStashManager.isStashed(player)) ci.cancel(); }
}
