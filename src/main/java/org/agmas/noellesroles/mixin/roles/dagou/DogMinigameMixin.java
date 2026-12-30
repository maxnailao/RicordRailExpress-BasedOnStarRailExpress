package org.agmas.noellesroles.mixin.roles.dagou;

import org.agmas.noellesroles.game.roles.innocence.dagou.DogRole;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import io.wifi.starrailexpress.cca.SREPlayerMinigameTaskComponent;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.server.level.ServerPlayer;

@Mixin(value = SREPlayerMinigameTaskComponent.class, remap = false)
public abstract class DogMinigameMixin {
    @Inject(method = "shouldReplaceNormalTask", at = @At("HEAD"), cancellable = true)
    private void dog$keepFood(ServerPlayer player, CallbackInfoReturnable<Boolean> cir) {
        if (DogRole.isDog(player)) cir.setReturnValue(false);
    }

    @Inject(method = "serverTick", at = @At("HEAD"), cancellable = true)
    private void dog$skipRotation(CallbackInfo ci) {
        var tasks = (SREPlayerMinigameTaskComponent) (Object) this;
        if (!DogRole.isDog(tasks.getPlayer())) return;
        if (tasks.pendingMinigameTasks != 0 || tasks.targetMinigameId != null || tasks.sabotageMinigameId != null) {
            tasks.pendingMinigameTasks = 0;
            tasks.targetMinigameId = tasks.sabotageMinigameId = null;
            tasks.sync();
        }
        ci.cancel();
    }
}
