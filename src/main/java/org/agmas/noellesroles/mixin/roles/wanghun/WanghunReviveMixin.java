package org.agmas.noellesroles.mixin.roles.wanghun;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import org.agmas.noellesroles.game.roles.neutral.wanghun.WanghunRole;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 超时失败是本局终态，拦截绕过通用复活助手的直接改模式。 */
@Mixin(ServerPlayer.class)
public abstract class WanghunReviveMixin {
    @Inject(method = "setGameMode", at = @At("HEAD"), cancellable = true)
    private void wanghun$finalDeath(GameType mode, CallbackInfoReturnable<Boolean> ci) {
        var player = (ServerPlayer) (Object) this;
        var data = WanghunRole.data(player);
        if (mode != GameType.SPECTATOR && data != null && data.timeoutDefeated
                && SREGameWorldComponent.KEY.get(player.level()).isRunning()) ci.setReturnValue(false);
    }
}
