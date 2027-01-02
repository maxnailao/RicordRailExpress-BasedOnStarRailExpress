package org.agmas.noellesroles.mixin.roles.wanghun;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.wifi.starrailexpress.network.original.RoundSettlementSnapshotPayload;
import io.wifi.starrailexpress.stats.RoundSettlementSnapshotBuilder;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.game.roles.neutral.wanghun.WanghunStatistics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 扩充既有结算奖励卡，不改动原结算网络格式。 */
@Mixin(RoundSettlementSnapshotBuilder.class)
public abstract class WanghunSettlementMixin {
    @WrapOperation(method="broadcast(Lnet/minecraft/server/level/ServerLevel;Lio/wifi/starrailexpress/cca/SREGameRoundEndComponent;Lio/wifi/starrailexpress/cca/SREGameWorldComponent;Ljava/util/Optional;)V",
            at=@At(value="INVOKE",target="Lnet/fabricmc/fabric/api/networking/v1/ServerPlayNetworking;send(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/network/protocol/common/custom/CustomPacketPayload;)V"),remap=false)
    private static void wanghun$summary(ServerPlayer player,CustomPacketPayload packet,Operation<Void> original){
        original.call(player,packet instanceof RoundSettlementSnapshotPayload p?WanghunStatistics.decorate(player,p):packet);
    }
}
