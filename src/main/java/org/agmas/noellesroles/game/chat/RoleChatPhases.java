package org.agmas.noellesroles.game.chat;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.minecraft.resources.ResourceLocation;

public final class RoleChatPhases {
    public static final ResourceLocation CHAT_BAN_PHASE = phase("chat_ban");
    public static final ResourceLocation PRIVATE_CHANNEL_PHASE = phase("private_channel");
    public static final ResourceLocation MUDDLED_PHASE = phase("muddled");
    public static final ResourceLocation CHANNEL_BRIDGE_PHASE = phase("channel_bridge");

    // 首次引用阶段时只初始化一次。附近聊天模组可能在默认阶段广播并短路。
    static {
        var chat = ServerMessageEvents.ALLOW_CHAT_MESSAGE;
        chat.addPhaseOrdering(CHAT_BAN_PHASE, PRIVATE_CHANNEL_PHASE);
        chat.addPhaseOrdering(PRIVATE_CHANNEL_PHASE, MUDDLED_PHASE);
        chat.addPhaseOrdering(MUDDLED_PHASE, CHANNEL_BRIDGE_PHASE);
        chat.addPhaseOrdering(CHANNEL_BRIDGE_PHASE, Event.DEFAULT_PHASE);
    }

    private RoleChatPhases() {
    }

    private static ResourceLocation phase(String path) {
        return ResourceLocation.fromNamespaceAndPath("noellesroles", path);
    }
}
