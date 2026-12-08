package io.wifi.starrailexpress.mixin.server;

import io.wifi.starrailexpress.server.ServerSoftCap;
import net.minecraft.network.protocol.status.ServerStatus;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 服务器列表 ping 返回的 max 改成软上限。
 * 客户端和网站看到的 x/x 会自动变成 x/软上限。
 */
@Mixin(MinecraftServer.class)
public abstract class MinecraftServerSoftCapMixin {
    @Inject(method = "buildPlayerStatus", at = @At("RETURN"), cancellable = true)
    private void sre$softCapStatus(CallbackInfoReturnable<ServerStatus.Players> callbackInfo) {
        ServerStatus.Players players = callbackInfo.getReturnValue();
        if (players == null) {
            return;
        }
        int effective = ServerSoftCap.effectiveCap((MinecraftServer) (Object) this);
        if (effective < players.max()) {
            callbackInfo.setReturnValue(new ServerStatus.Players(effective, players.online(), players.sample()));
        }
    }
}
