package org.agmas.noellesroles.mixin.roles.cowboy;

import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.agmas.noellesroles.game.roles.vigilante.cowboy.CowboyDuelManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
public abstract class CowboyDuelInventoryMixin {
    @Inject(method = "handleContainerClick", at = @At("HEAD"), cancellable = true)
    private void noellesroles$keepDuelLoadout(ServerboundContainerClickPacket packet, CallbackInfo ci) {
        noellesroles$lockDuelItems(ci);
    }

    @Inject(method = "handlePlayerAction", at = @At("HEAD"), cancellable = true)
    private void noellesroles$keepDuelItem(ServerboundPlayerActionPacket packet, CallbackInfo ci) {
        switch (packet.getAction()) {
            case DROP_ITEM, DROP_ALL_ITEMS, SWAP_ITEM_WITH_OFFHAND -> noellesroles$lockDuelItems(ci);
        }
    }

    private void noellesroles$lockDuelItems(CallbackInfo ci) {
        var player = ((ServerGamePacketListenerImpl) (Object) this).player;
        if (player.server.isSameThread() && CowboyDuelManager.isInDuel(player.getUUID())) {
            player.containerMenu.sendAllDataToRemote();
            ci.cancel();
        }
    }
}
