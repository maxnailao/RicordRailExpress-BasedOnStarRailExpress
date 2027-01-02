package org.agmas.noellesroles.mixin.roles.wanghun;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.game.roles.neutral.pelican.PelicanManager;
import org.agmas.noellesroles.game.roles.neutral.wanghun.WraithStashManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.UUID;

/** 复用鹈鹕的通用查询集成点，亡魂记录始终保存在自己的 RoleData 中。 */
@Mixin(PelicanManager.class)
public abstract class WanghunPelicanBridgeMixin {
    @Inject(method = "isStashed(Lnet/minecraft/world/entity/player/Player;)Z", at = @At("HEAD"), cancellable = true, remap = false)
    private static void wanghun$player(Player player, CallbackInfoReturnable<Boolean> ci) {
        if (WraithStashManager.isStashed(player)) ci.setReturnValue(true);
    }
    @Inject(method = "isStashed(Ljava/util/UUID;)Z", at = @At("HEAD"), cancellable = true, remap = false)
    private static void wanghun$id(UUID id, CallbackInfoReturnable<Boolean> ci) {
        if (WraithStashManager.isStashed(id)) ci.setReturnValue(true);
    }
    @Inject(method = "isStashedAlive", at = @At("HEAD"), cancellable = true, remap = false)
    private static void wanghun$alive(ServerPlayer player, CallbackInfoReturnable<Boolean> ci) {
        var holder = player == null ? null : WraithStashManager.owner(player.getUUID());
        if (holder != null) ci.setReturnValue(!holder.stashed.get(player.getUUID()).dead && player.isAlive());
    }
    @Inject(method = "shouldCancelVoice", at = @At("HEAD"), cancellable = true, remap = false)
    private static void wanghun$voice(UUID sender, UUID receiver, CallbackInfoReturnable<Boolean> ci) {
        if (WraithStashManager.isStashed(sender)) ci.setReturnValue(true);
    }
    @Inject(method = "releasePlayer", at = @At("HEAD"), cancellable = true, remap = false)
    private static void wanghun$release(ServerPlayer player, CallbackInfo ci) {
        var holder = WraithStashManager.owner(player.getUUID());
        if (holder != null) {
            WraithStashManager.release(holder, player, holder.getPlayer().position(), false);
            ci.cancel();
        }
    }
    @Inject(method = "onStashedPlayerDeath", at = @At("HEAD"), cancellable = true, remap = false)
    private static void wanghun$dead(ServerPlayer player, CallbackInfo ci) {
        if (WraithStashManager.isStashed(player)) { WraithStashManager.trulyDied(player); ci.cancel(); }
    }
}
