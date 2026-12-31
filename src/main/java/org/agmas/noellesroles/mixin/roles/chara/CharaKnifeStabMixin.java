package org.agmas.noellesroles.mixin.roles.chara;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.wifi.starrailexpress.network.original.KnifeStabPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaMeta;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(KnifeStabPayload.Receiver.class)
abstract class CharaKnifeStabMixin {
    // 在狼刀等职业接管刺击之前，先排除已被碎格打断的旧请求。
    @WrapMethod(method = "receive(Lio/wifi/starrailexpress/network/original/KnifeStabPayload;Lnet/fabricmc/fabric/api/networking/v1/ServerPlayNetworking$Context;)V", remap = false)
    private void chara$checkRelease(KnifeStabPayload payload, ServerPlayNetworking.Context context, Operation<Void> original) {
        if (CharaMeta.allowKnifeStab(context.player())) original.call(payload, context);
    }
}
