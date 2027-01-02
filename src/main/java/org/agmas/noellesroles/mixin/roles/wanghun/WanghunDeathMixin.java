package org.agmas.noellesroles.mixin.roles.wanghun;

import io.wifi.starrailexpress.api.GameMode;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.game.roles.neutral.wanghun.WanghunRole;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.wifi.starrailexpress.event.OnPlayerKilledPlayer;
import io.wifi.starrailexpress.event.OnPlayerKilledPlayerIdentifier;
import net.minecraft.server.level.ServerPlayer;

/** 救援先于伤害、护盾和死亡统计，暂存目标不再接受普通死亡请求。 */
@Mixin(GameMode.class)
public abstract class WanghunDeathMixin {
    @Inject(method = "killPlayer", at = @At("HEAD"), cancellable = true, remap = false)
    private void wanghun$guard(Player victim, boolean body, Player killer, ResourceLocation reason, boolean forced, CallbackInfo ci) {
        if (WanghunRole.interceptDeath(victim, killer, reason, forced)) ci.cancel();
    }

    @WrapOperation(method = "killPlayer", at = @At(value = "INVOKE", target = "Lio/wifi/starrailexpress/event/OnPlayerKilledPlayer;playerKilled(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/server/level/ServerPlayer;Lio/wifi/starrailexpress/event/OnPlayerKilledPlayer$DeathReason;)V"), remap = false)
    private void wanghun$noEarlyKill(OnPlayerKilledPlayer event, ServerPlayer victim, ServerPlayer killer,
                                   OnPlayerKilledPlayer.DeathReason reason, Operation<Void> original) {
        var data = WanghunRole.data(killer);
        if (data == null || !data.secondPhase()) original.call(event, victim, killer, reason);
    }

    @WrapOperation(method = "killPlayer", at = @At(value = "INVOKE", target = "Lio/wifi/starrailexpress/event/OnPlayerKilledPlayerIdentifier;playerKilled(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/resources/ResourceLocation;)V"), remap = false)
    private void wanghun$noEarlyIdentifier(OnPlayerKilledPlayerIdentifier event, ServerPlayer victim, ServerPlayer killer,
                                         ResourceLocation reason, Operation<Void> original) {
        var data = WanghunRole.data(killer);
        if (data == null || !data.secondPhase()) original.call(event, victim, killer, reason);
    }
}
