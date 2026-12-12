package org.agmas.noellesroles.mixin.client.roles.cowboy;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.game.roles.vigilante.cowboy.CowboyPlayerComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = Entity.class, priority = 1100)
public abstract class CowboyVisibilityMixin {
    @Inject(method = "isInvisible", at = @At("HEAD"), cancellable = true)
    private void noellesroles$showOpponent(CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof Player target && target.level().isClientSide()) {
            Player viewer = Minecraft.getInstance().player;
            if (viewer != null && CowboyPlayerComponent.KEY.get(viewer).isOpponent(target.getUUID())) {
                cir.setReturnValue(false);
            }
        }
    }

    @Inject(method = "isInvisibleTo", at = @At("HEAD"), cancellable = true)
    private void noellesroles$showOpponentTo(Player viewer, CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof Player target && target.level().isClientSide()
                && viewer != null && CowboyPlayerComponent.KEY.get(viewer).isOpponent(target.getUUID())) {
            cir.setReturnValue(false);
        }
    }
}
