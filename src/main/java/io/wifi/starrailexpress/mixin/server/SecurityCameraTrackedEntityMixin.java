package io.wifi.starrailexpress.mixin.server;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import io.wifi.starrailexpress.game.SecurityCameraChunkTickets;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "net.minecraft.server.level.ChunkMap$TrackedEntity")
public abstract class SecurityCameraTrackedEntityMixin {
    @Shadow
    @Final
    private Entity entity;

    @ModifyExpressionValue(method = "updatePlayer", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayer;position()Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 sre$trackEntitiesFromCameras(Vec3 playerPos, ServerPlayer player) {
        var view = SecurityCameraChunkTickets.getView(player);
        if (view == null || entity.level() != view.level() || !view.chunks().contains(entity.chunkPosition())) {
            return playerPos;
        }
        // 保留原版实体距离、区块已发出和 broadcastToPlayer 的检查。
        Vec3 cameraPos = view.cameraPos().getCenter();
        Vec3 monitorPos = view.monitorPos().getCenter();
        Vec3 closest = sre$horizontalDistanceSquared(cameraPos) < sre$horizontalDistanceSquared(monitorPos)
                ? cameraPos : monitorPos;
        return sre$horizontalDistanceSquared(closest) < sre$horizontalDistanceSquared(playerPos)
                ? closest : playerPos;
    }

    @Unique
    private double sre$horizontalDistanceSquared(Vec3 pos) {
        double dx = entity.getX() - pos.x;
        double dz = entity.getZ() - pos.z;
        return dx * dx + dz * dz;
    }
}
