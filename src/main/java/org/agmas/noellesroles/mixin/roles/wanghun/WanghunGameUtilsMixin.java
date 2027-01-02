package org.agmas.noellesroles.mixin.roles.wanghun;

import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.game.roles.neutral.wanghun.WanghunRole;
import org.agmas.noellesroles.game.roles.neutral.wanghun.WraithStashManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 通用淘汰查询识别暂存存活，审判超时的亡魂无法通过普通复活入口恢复。 */
@Mixin(GameUtils.class)
public abstract class WanghunGameUtilsMixin {
    @Inject(method = "recordPlayerKill", at = @At("HEAD"), cancellable = true, remap = false)
    private static void wanghun$notOrdinaryKill(Player killer, Player victim, net.minecraft.resources.ResourceLocation reason,
                                               boolean died, CallbackInfo ci) {
        if (WraithStashManager.isStashed(victim)) ci.cancel();
    }
    @Inject(method = {"isPlayerEliminated", "isPlayerEliminatedIgnoreShitSplit"}, at = @At("HEAD"), cancellable = true, remap = false)
    private static void wanghun$alive(Player player, CallbackInfoReturnable<Boolean> ci) {
        if (WraithStashManager.isStashed(player)) ci.setReturnValue(false);
    }

    @Inject(method = "revivePlayer(Lnet/minecraft/server/level/ServerPlayer;DDD)V", at = @At("HEAD"), cancellable = true, remap = false)
    private static void wanghun$noRevive(ServerPlayer player, double x, double y, double z, CallbackInfo ci) {
        var data = WanghunRole.data(player);
        if (data != null && data.timeoutDefeated) ci.cancel();
    }
}
