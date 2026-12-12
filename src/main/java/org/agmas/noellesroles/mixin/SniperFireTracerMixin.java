package org.agmas.noellesroles.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.network.original.SniperShootPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.agmas.noellesroles.gunfx.GunTracers;
import org.agmas.noellesroles.role.ModRoles;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 狙击枪开火（{@code SniperShootPayload} 的 SHOOT 分支）广播弹道轨迹
 * （注入 SHOOT 分支的枪声播放点 ordinal 0；装填/装卸倍镜声不受影响）。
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

    @Inject(method = "receive(Lio/wifi/starrailexpress/network/original/SniperShootPayload;"
            + "Lnet/fabricmc/fabric/api/networking/v1/ServerPlayNetworking$Context;)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/level/Level;playSound(Lnet/minecraft/world/entity/player/Player;"
                            + "DDDLnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FF)V",
                    ordinal = 0))
    private void noellesroles$sniperTracer(SniperShootPayload payload, ServerPlayNetworking.Context context,
            CallbackInfo ci) {
        ServerPlayer player = context.player();
        Entity hit = payload.targetOrShooterId() >= 0
                ? player.serverLevel().getEntity(payload.targetOrShooterId()) : null;
        GunTracers.broadcast(player, hit, player.getMainHandItem());
    }
}
