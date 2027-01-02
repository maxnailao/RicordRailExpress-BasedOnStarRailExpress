package org.agmas.noellesroles.mixin.roles.wanghun;

import io.wifi.starrailexpress.network.original.KnifeStabPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import org.agmas.noellesroles.game.roles.neutral.wanghun.BloodScytheItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 镰刃不接受普通刀的客户端刺杀包，防止绕过服务端蓄力和职业暂存入口。 */
@Mixin(KnifeStabPayload.Receiver.class)
public abstract class BloodScytheLegacyStabMixin {
    @Inject(method = "receive(Lio/wifi/starrailexpress/network/original/KnifeStabPayload;Lnet/fabricmc/fabric/api/networking/v1/ServerPlayNetworking$Context;)V",
            at = @At("HEAD"), cancellable = true, remap = false)
    private void wanghun$denyLegacy(KnifeStabPayload payload, ServerPlayNetworking.Context context, CallbackInfo ci) {
        if (BloodScytheItem.isScythe(context.player().getMainHandItem())
                || org.agmas.noellesroles.game.roles.neutral.wanghun.WanghunRole.locked(context.player())) ci.cancel();
    }
}
