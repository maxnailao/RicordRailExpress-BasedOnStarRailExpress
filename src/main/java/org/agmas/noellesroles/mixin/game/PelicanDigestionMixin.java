package org.agmas.noellesroles.mixin.game;

import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import org.agmas.noellesroles.game.roles.neutral.pelican.PelicanManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerPlayer.class)
public class PelicanDigestionMixin {
    @Inject(method = "setGameMode", at = @At("HEAD"), cancellable = true)
    private void keepDigestedPlayersSpectating(GameType mode, CallbackInfoReturnable<Boolean> cir) {
        ServerPlayer player = (ServerPlayer) (Object) this;
        if (mode != GameType.SPECTATOR && PelicanManager.isDigested(player) && GameUtils.isGameRunning(player)) {
            cir.setReturnValue(false);
        }
    }
}
