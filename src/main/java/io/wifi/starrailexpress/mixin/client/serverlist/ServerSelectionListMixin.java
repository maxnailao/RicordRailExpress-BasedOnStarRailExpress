package io.wifi.starrailexpress.mixin.client.serverlist;

import io.wifi.starrailexpress.client.serverlist.DynamicServerEntry;
import io.wifi.starrailexpress.client.serverlist.ServerDirectoryEntry;
import io.wifi.starrailexpress.client.serverlist.ServerDirectoryService;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.multiplayer.ServerSelectionList;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 在每次 refreshEntries（初始化、刷新、删除/排序后）把远端服务器行追加到列表末尾。
 * 动态行不是 OnlineServerEntry，原版编辑/删除/Shift 排序不会作用于它们。
 */
@Mixin(ServerSelectionList.class)
public abstract class ServerSelectionListMixin {
    @Shadow
    @Final
    private JoinMultiplayerScreen screen;

    @Inject(method = "refreshEntries", at = @At("TAIL"))
    private void sre$appendServerDirectory(CallbackInfo callbackInfo) {
        ServerDirectoryService.Snapshot snapshot = ServerDirectoryService.snapshot();
        if (snapshot == null || snapshot.entries().isEmpty()) {
            return;
        }
        ServerSelectionList self = (ServerSelectionList) (Object) this;
        @SuppressWarnings({"rawtypes", "unchecked"})
        java.util.List children = ((net.minecraft.client.gui.components.AbstractSelectionList) (Object) this).children();
        for (ServerDirectoryEntry entry : snapshot.entries()) {
            children.add(new DynamicServerEntry(self, screen, entry));
        }
    }
}
