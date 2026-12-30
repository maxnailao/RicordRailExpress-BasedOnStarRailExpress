package io.wifi.starrailexpress.mixin.client;

import io.wifi.starrailexpress.client.SecurityCameraClientState;
import org.agmas.noellesroles.client.ZhensouzheClient;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClientChunkCache.class)
public abstract class SecurityCameraChunkCacheMixin {
    @Shadow
    @Final
    private ClientLevel level;

    @Unique
    private final Map<Long, LevelChunk> sre$cameraChunks = new ConcurrentHashMap<>();

    // 原版环形缓存按玩家本体坐标取模，远端区块必须单独保存，才能同时保留小窗附近的区块。
    @Inject(method = "replaceWithPacketData", at = @At(value = "INVOKE", remap = false,
            target = "Lorg/slf4j/Logger;warn(Ljava/lang/String;Ljava/lang/Object;Ljava/lang/Object;)V"),
            cancellable = true)
    private void sre$loadCameraChunk(int x, int z, FriendlyByteBuf data, CompoundTag heightmaps,
            Consumer<ClientboundLevelChunkPacketData.BlockEntityTagOutput> blockEntities,
            CallbackInfoReturnable<LevelChunk> cir) {
        if (!SecurityCameraClientState.isInSecurityMode() && !ZhensouzheClient.watching()) {
            return;
        }
        ChunkPos pos = new ChunkPos(x, z);
        LevelChunk chunk = sre$cameraChunks.get(pos.toLong());
        if (chunk == null) {
            chunk = new LevelChunk(level, pos);
        }
        chunk.replaceWithPacketData(data, heightmaps, blockEntities);
        sre$cameraChunks.put(pos.toLong(), chunk);
        level.onChunkLoaded(pos);
        cir.setReturnValue(chunk);
    }

    @Inject(method = "replaceWithPacketData", at = @At("TAIL"))
    private void sre$preferVanillaChunk(int x, int z, FriendlyByteBuf data, CompoundTag heightmaps,
            Consumer<ClientboundLevelChunkPacketData.BlockEntityTagOutput> blockEntities,
            CallbackInfoReturnable<LevelChunk> cir) {
        LevelChunk previous = sre$cameraChunks.remove(ChunkPos.asLong(x, z));
        if (previous != null) {
            previous.clearAllBlockEntities();
        }
    }

    @Inject(method = "getChunk(IILnet/minecraft/world/level/chunk/status/ChunkStatus;Z)Lnet/minecraft/world/level/chunk/LevelChunk;",
            at = @At("HEAD"), cancellable = true)
    private void sre$getCameraChunk(int x, int z, ChunkStatus status, boolean load,
            CallbackInfoReturnable<LevelChunk> cir) {
        LevelChunk chunk = sre$cameraChunks.get(ChunkPos.asLong(x, z));
        if (chunk != null) {
            cir.setReturnValue(chunk);
        }
    }

    @Inject(method = "replaceBiomes", at = @At("HEAD"), cancellable = true)
    private void sre$replaceCameraBiomes(int x, int z, FriendlyByteBuf data, CallbackInfo ci) {
        LevelChunk chunk = sre$cameraChunks.get(ChunkPos.asLong(x, z));
        if (chunk != null) {
            chunk.replaceBiomes(data);
            ci.cancel();
        }
    }

    @Inject(method = "drop", at = @At("HEAD"))
    private void sre$dropCameraChunk(ChunkPos pos, CallbackInfo ci) {
        LevelChunk chunk = sre$cameraChunks.remove(pos.toLong());
        if (chunk != null) {
            level.unload(chunk);
        }
    }
}
