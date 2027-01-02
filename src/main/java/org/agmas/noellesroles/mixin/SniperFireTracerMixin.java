package org.agmas.noellesroles.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.network.original.SniperShootPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.role.ModRoles;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 狙击枪保枪扩展（行刑者免除掉枪）；弹道广播已直接并入 {@link SniperShootPayload.Receiver} 的 SHOOT 分支。
 */
@Mixin(SniperShootPayload.Receiver.class)
public abstract class SniperFireTracerMixin {

    // 狙击枪有独立的保枪分支，不触发 AllowShootRevolverDrop。
    @ModifyExpressionValue(method = "receive(Lio/wifi/starrailexpress/network/original/SniperShootPayload;"
            + "Lnet/fabricmc/fabric/api/networking/v1/ServerPlayNetworking$Context;)V",
            at = @At(value = "INVOKE", target = "Lorg/agmas/noellesroles/role/ModRoles;"
                    + "isLooseEndVariant(Lio/wifi/starrailexpress/api/SRERole;)Z"))
    private boolean noellesroles$keepExecutionerRifle(boolean exempt, SniperShootPayload payload,
            ServerPlayNetworking.Context context) {
        ServerPlayer player = context.player();
        return exempt || SREGameWorldComponent.KEY.get(player.level()).isRole(player, ModRoles.EXECUTIONER);
    }
}
