package io.wifi.starrailexpress.mixin.client.restrictions;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import io.wifi.starrailexpress.client.SREClient;
import org.agmas.noellesroles.component.DeathPenaltyComponent;
import net.minecraft.client.GuiMessage;
import net.minecraft.client.gui.components.ChatComponent;

@Mixin(ChatComponent.class)
public class ChatLogMixin {
    @Inject(method = "logChatMessage", at = @At("HEAD"), cancellable = true)
    private void sre$hideChatLog(GuiMessage guiMessage, CallbackInfo ci) {
        if (SREClient.cached_player != null && !SREClient.isInLobby
                && SREClient.gameComponent != null && SREClient.gameComponent.isRunning()
                && !SREClient.cached_player.hasPermissions(1)
                && (DeathPenaltyComponent.hasPenalty(SREClient.cached_player) || SREClient.isPlayerAliveAndInSurvival())) {
            ci.cancel();
        }
    }
}
