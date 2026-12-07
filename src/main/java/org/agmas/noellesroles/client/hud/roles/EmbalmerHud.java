package org.agmas.noellesroles.client.hud.roles;

import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.client.SREClient;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role_data.killer.EmbalmerRoleData;

public class EmbalmerHud {
    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.EMBALMER_ID, (context, deltaTracker) -> {
            Minecraft client = Minecraft.getInstance();
            if (SREClient.isPlayerSpectator() || client.player == null) return;
            var comp = RoleData.getNullable(EmbalmerRoleData.class, client.player);
            if (comp == null || comp.masqueradeTicksLeft <= 0) return;
            Font font = client.font;
            int sw = client.getWindow().getGuiScaledWidth();
            int sy = client.getWindow().getGuiScaledHeight();
            int sec = (comp.masqueradeTicksLeft + 19) / 20;
            Component text = Component.translatable("hud.noellesroles.embalmer.active", sec)
                    .withStyle(ChatFormatting.LIGHT_PURPLE);
            context.drawString(font, text, sw - font.width(text) - 8, sy - 24, 0xFFFFFF);
        });
    }
}
