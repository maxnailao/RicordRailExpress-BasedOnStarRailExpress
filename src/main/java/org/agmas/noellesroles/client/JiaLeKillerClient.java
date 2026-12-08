package org.agmas.noellesroles.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import org.agmas.noellesroles.client.screen.JiaLeSelectScreen;
import org.agmas.noellesroles.packet.JiaLeOpenSelectS2CPacket;

/**
 * JiaLe 杀手客户端入口：服务端通知开选择界面。
 */
public final class JiaLeKillerClient {

    private JiaLeKillerClient() {
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(JiaLeOpenSelectS2CPacket.ID, (payload, context) -> {
            var connection = context.client().getConnection();
            context.client().execute(() -> {
                if (connection != null && context.client().getConnection() == connection) {
                    context.client().setScreen(new JiaLeSelectScreen());
                }
            });
        });
    }
}
