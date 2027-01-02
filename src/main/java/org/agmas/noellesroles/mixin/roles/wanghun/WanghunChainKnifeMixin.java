package org.agmas.noellesroles.mixin.roles.wanghun;

import io.wifi.starrailexpress.content.item.KnifeItem;
import io.wifi.starrailexpress.network.original.KnifeStabPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.world.InteractionHand;
import org.agmas.noellesroles.game.roles.neutral.wanghun.WanghunChainTarget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 复用原刀刺包，链环命中不进入普通玩家伤害、误伤或击杀奖励流程。 */
@Mixin(KnifeStabPayload.Receiver.class)
public abstract class WanghunChainKnifeMixin {
    @Inject(method="receive(Lio/wifi/starrailexpress/network/original/KnifeStabPayload;Lnet/fabricmc/fabric/api/networking/v1/ServerPlayNetworking$Context;)V",
            at=@At(value="INVOKE",target="Lnet/minecraft/server/level/ServerLevel;getEntity(I)Lnet/minecraft/world/entity/Entity;",remap=true),cancellable=true,remap=false)
    private void wanghun$chain(KnifeStabPayload payload,ServerPlayNetworking.Context context,CallbackInfo ci){
        var player=context.player();
        if(!(player.serverLevel().getEntity(payload.target()) instanceof WanghunChainTarget chain))return;
        if(chain.hit(player,false)){
            player.swing(InteractionHand.MAIN_HAND);
            if(!player.isCreative())player.getCooldowns().addCooldown(player.getMainHandItem().getItem(),
                    io.wifi.starrailexpress.game.GameConstants.ITEM_COOLDOWNS.getOrDefault(player.getMainHandItem().getItem(),60));
        }
        ci.cancel();
    }
}
