package io.wifi.starrailexpress.mixin.server;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.wifi.starrailexpress.game.SecurityCameraChunkTrackingView;
import net.minecraft.network.protocol.game.ClientboundSetChunkCacheCenterPacket;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.Consumer;

@Mixin(ChunkMap.class)
public abstract class SecurityCameraChunkMapMixin {
    @Shadow
    abstract int getPlayerViewDistance(ServerPlayer player);

    @WrapOperation(method = "applyChunkTrackingView", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ChunkTrackingView;difference(Lnet/minecraft/server/level/ChunkTrackingView;Lnet/minecraft/server/level/ChunkTrackingView;Ljava/util/function/Consumer;Ljava/util/function/Consumer;)V"))
    private void sre$diffCameraChunks(ChunkTrackingView previous, ChunkTrackingView next,
            Consumer<ChunkPos> add, Consumer<ChunkPos> remove, Operation<Void> original) {
        if (!SecurityCameraChunkTrackingView.applyCameraDifference(previous, next, add, remove)) {
            original.call(previous, next, add, remove);
        }
    }

    @Inject(method = "updateChunkTracking", at = @At("HEAD"), cancellable = true)
    private void sre$preserveCameraChunks(ServerPlayer player, CallbackInfo ci) {
        if (!(player.getChunkTrackingView() instanceof SecurityCameraChunkTrackingView view)) {
            return;
        }
        ci.cancel();
        ChunkPos center = player.chunkPosition();
        ChunkTrackingView.Positioned base = new ChunkTrackingView.Positioned(center, getPlayerViewDistance(player));
        if (base.equals(view.delegate())) {
            return;
        }
        // 原版仅在新视图为 Positioned 时同步客户端原版缓存的中心。
        if (!(view.delegate() instanceof ChunkTrackingView.Positioned previous) || !center.equals(previous.center())) {
            player.connection.send(new ClientboundSetChunkCacheCenterPacket(center.x, center.z));
        }
        ((ChunkMapInvoker) this).sre$applyChunkTrackingView(player, view.withDelegate(base));
    }
}
