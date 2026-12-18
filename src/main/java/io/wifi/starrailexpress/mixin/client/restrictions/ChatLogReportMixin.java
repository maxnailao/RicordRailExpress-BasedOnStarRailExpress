package io.wifi.starrailexpress.mixin.client.restrictions;

import java.time.Instant;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import io.wifi.starrailexpress.client.SREClient;
import net.minecraft.client.multiplayer.chat.ChatLog;
import net.minecraft.client.multiplayer.chat.LoggedChatEvent;
import net.minecraft.client.multiplayer.chat.LoggedChatMessage;
import net.minecraft.network.chat.Component;

@Mixin(ChatLog.class)
public class ChatLogReportMixin {
    @Inject(method = "lookup", at = @At("RETURN"), cancellable = true)
    private void sre$hideReportMessage(int i, CallbackInfoReturnable<LoggedChatEvent> cir) {
        if (cir.getReturnValue() != null && SREClient.cached_player != null && !SREClient.isInLobby
                && SREClient.gameComponent != null && SREClient.gameComponent.isRunning()) {
            cir.setReturnValue(
                    LoggedChatMessage.system(Component.translatable("sre.chat_report.message.blocked"), Instant.now()));
        }
    }
}
