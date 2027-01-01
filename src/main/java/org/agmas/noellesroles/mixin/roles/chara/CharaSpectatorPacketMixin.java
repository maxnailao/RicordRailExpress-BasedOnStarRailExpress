package org.agmas.noellesroles.mixin.roles.chara;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaSpectators;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
abstract class CharaSpectatorPacketMixin {
    @Shadow public ServerPlayer player;

    @Inject(method = {"handleTeleportToEntityPacket", "sendPlayerChatMessage"}, at = @At("HEAD"), cancellable = true)
    private void chara$blockSpectatorInfo(CallbackInfo ci) {
        if (CharaSpectators.restricted(player.getUUID())) ci.cancel();
    }
}
