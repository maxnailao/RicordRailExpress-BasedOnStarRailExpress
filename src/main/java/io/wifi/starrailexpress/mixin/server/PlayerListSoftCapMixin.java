package io.wifi.starrailexpress.mixin.server;

import com.mojang.authlib.GameProfile;
import io.wifi.starrailexpress.server.ServerSoftCap;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.net.SocketAddress;

/**
 * 在原生“服务器已满”检查之后，再按软上限拦截新登录。
 * 这样封禁/白名单/IP 封禁的原有提示优先，不会被软上限覆盖。
 */
@Mixin(PlayerList.class)
public abstract class PlayerListSoftCapMixin {
    @Shadow
    @Final
    private MinecraftServer server;

    @Inject(method = "canPlayerLogin", at = @At("RETURN"), cancellable = true)
    private void sre$softCapLogin(SocketAddress address, GameProfile profile,
                                  CallbackInfoReturnable<Component> callbackInfo) {
        if (callbackInfo.getReturnValue() != null) {
            return;
        }
        int actual = server.getMaxPlayers();
        int effective = ServerSoftCap.effectiveCap(server);
        if (effective >= actual) {
            return;
        }
        if (server.getPlayerList().getPlayers().size() < effective) {
            return;
        }
        if (((PlayerList) (Object) this).canBypassPlayerLimit(profile)) {
            return;
        }
        callbackInfo.setReturnValue(Component.translatable("multiplayer.disconnect.server_full"));
    }
}
