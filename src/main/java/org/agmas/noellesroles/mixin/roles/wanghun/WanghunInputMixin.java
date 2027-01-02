package org.agmas.noellesroles.mixin.roles.wanghun;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.agmas.noellesroles.game.roles.neutral.wanghun.WanghunRole;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 服务端拒绝束缚期间的移动和交互，不能通过伪造原版操作包自救。 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class WanghunInputMixin {
    @Shadow public ServerPlayer player;
    @Inject(method = {"handleMovePlayer", "handleUseItem", "handleUseItemOn", "handleInteract", "handlePlayerAction", "handleTeleportToEntityPacket"},
            at = @At("HEAD"), cancellable = true)
    private void wanghun$block(CallbackInfo ci) {
        if (WanghunRole.locked(player)) ci.cancel();
    }
}
