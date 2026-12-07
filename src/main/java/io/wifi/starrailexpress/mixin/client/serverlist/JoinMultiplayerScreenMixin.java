package io.wifi.starrailexpress.mixin.client.serverlist;

import io.wifi.starrailexpress.client.serverlist.DynamicServerEntry;
import io.wifi.starrailexpress.client.serverlist.ServerDirectoryService;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.multiplayer.ServerSelectionList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 多人游戏界面的生命周期与动态服务器加入逻辑。
 */
@Mixin(JoinMultiplayerScreen.class)
public abstract class JoinMultiplayerScreenMixin {
    @Shadow
    protected ServerSelectionList serverSelectionList;

    @Inject(method = "init", at = @At("TAIL"))
    private void sre$serverDirectoryOpened(CallbackInfo callbackInfo) {
        ServerDirectoryService.onScreenOpened();
    }

    @Inject(method = "removed", at = @At("TAIL"))
    private void sre$serverDirectoryRemoved(CallbackInfo callbackInfo) {
        ServerDirectoryService.onScreenClosed();
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void sre$serverDirectoryTick(CallbackInfo callbackInfo) {
        if (!ServerDirectoryService.consumeDirty() || serverSelectionList == null) {
            return;
        }
        JoinMultiplayerScreen self = (JoinMultiplayerScreen) (Object) this;
        if (self.getServers() != null) {
            serverSelectionList.updateOnlineServers(self.getServers());
        }
    }

    @Inject(method = "joinSelectedServer", at = @At("HEAD"), cancellable = true)
    private void sre$joinDynamicServer(CallbackInfo callbackInfo) {
        if (serverSelectionList == null) {
            return;
        }
        ServerSelectionList.Entry selected = serverSelectionList.getSelected();
        if (selected instanceof DynamicServerEntry entry) {
            entry.join();
            callbackInfo.cancel();
        }
    }
}
