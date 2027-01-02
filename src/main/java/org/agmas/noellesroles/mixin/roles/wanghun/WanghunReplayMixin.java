package org.agmas.noellesroles.mixin.roles.wanghun;

import io.wifi.starrailexpress.api.replay.GameReplayManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.game.roles.neutral.wanghun.WraithStashManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 暂存拥有独立回放事件，不能同时被记为普通未遂击杀。 */
@Mixin(GameReplayManager.class)
public abstract class WanghunReplayMixin {
    @Inject(method = "recordPlayerNotKilled", at = @At("HEAD"), cancellable = true, remap = false)
    private void wanghun$stashReplay(Player killer, Player victim, ResourceLocation reason, CallbackInfoReturnable<Component> ci) {
        if (WraithStashManager.isStashed(victim)) ci.setReturnValue(Component.empty());
    }
}
