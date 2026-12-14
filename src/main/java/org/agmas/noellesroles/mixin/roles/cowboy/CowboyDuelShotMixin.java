package org.agmas.noellesroles.mixin.roles.cowboy;

import io.wifi.starrailexpress.network.original.GunShootPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import org.agmas.noellesroles.game.roles.vigilante.cowboy.CowboyDuelManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = GunShootPayload.Receiver.class, priority = 1100)
public abstract class CowboyDuelShotMixin {
    @Inject(method = "receive(Lio/wifi/starrailexpress/network/original/GunShootPayload;"
            + "Lnet/fabricmc/fabric/api/networking/v1/ServerPlayNetworking$Context;)V",
            at = @At(value = "INVOKE", ordinal = 0, target = "Lnet/minecraft/server/level/ServerLevel;getEntity(I)Lnet/minecraft/world/entity/Entity;"),
            cancellable = true)
    private void noellesroles$duelShot(GunShootPayload payload, ServerPlayNetworking.Context context, CallbackInfo ci) {
        if (CowboyDuelManager.handleShot(context.player(), payload.target())) ci.cancel();
    }
}
