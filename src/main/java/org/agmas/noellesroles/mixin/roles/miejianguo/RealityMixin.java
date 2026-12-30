package org.agmas.noellesroles.mixin.roles.miejianguo;

import io.wifi.starrailexpress.api.GameMode;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.game.roles.killer.miejianguo.MieRole;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = GameMode.class, remap = false)
public abstract class RealityMixin {
    // 强制判杀绕过职业的 allowDeath，额外覆盖这条路径。
    @Inject(method = "killPlayer", at = @At("HEAD"), cancellable = true)
    private void mie$reality(Player victim, boolean body, Player killer, ResourceLocation reason,
                             boolean forced, CallbackInfo ci) {
        if (forced && MieRole.immune(victim, killer, reason)) ci.cancel();
    }
}
