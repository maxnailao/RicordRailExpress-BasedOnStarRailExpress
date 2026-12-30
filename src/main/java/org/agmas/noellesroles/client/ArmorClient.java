package org.agmas.noellesroles.client;

import io.wifi.starrailexpress.event.OnGettingPlayerSkin;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.client.event.CommonHudRenderCallback;
import org.agmas.noellesroles.game.roles.innocence.gangtiedan.ArmorRoleData;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.packet.PalmChargePacket;

/** 战甲外观和本地蓄力提示，实际发射由服务端计时。 */
public final class ArmorClient {
    private static final OnGettingPlayerSkin.PlayerSkinResult SKIN = OnGettingPlayerSkin.PlayerSkinResult.playerSkin(
            Noellesroles.id("textures/entity/gangtiedan.png"), PlayerSkin.Model.WIDE);
    private static int heldTicks;

    public static boolean canCharge(Minecraft client) {
        var p = client.player;
        return p != null && client.screen == null && p.isAlive() && !p.isSpectator()
                && p.hasEffect(ModEffects.POWER_ARMOR) && p.getMainHandItem().isEmpty()
                && !p.isUsingItem() && !p.hasEffect(ModEffects.SKILL_BANED)
                && !p.hasEffect(ModEffects.USED_BANED) && !p.hasEffect(ModEffects.SAFE_TIME);
    }

    public static void register() {
        OnGettingPlayerSkin.EVENT.register(player -> player.hasEffect(ModEffects.POWER_ARMOR) ? SKIN : null);
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (canCharge(client) && client.options.keyUse.isDown()) {
                if (heldTicks++ % 5 == 0) ClientPlayNetworking.send(new PalmChargePacket(true));
            } else if (heldTicks > 0) {
                heldTicks = 0;
                if (client.player != null && client.getConnection() != null)
                    ClientPlayNetworking.send(new PalmChargePacket(false));
            }
        });
        CommonHudRenderCallback.EVENT.register((graphics, delta) -> {
            var mc = Minecraft.getInstance();
            if (mc.player == null || mc.options.hideGui) return;
            var armor = mc.player.getEffect(ModEffects.POWER_ARMOR);
            if (armor == null) return;
            int x = graphics.guiWidth() / 2, y = graphics.guiHeight() / 2 + 19;
            graphics.drawCenteredString(mc.font, Component.translatable("hud.noellesroles.gangtiedan",
                    (armor.getDuration() + 19) / 20), x, y, 0xFFFFD46B);
            if (heldTicks == 0) return;
            int width = (heldTicks - 1) % ArmorRoleData.CHARGE + 1;
            graphics.fill(x - 41, y + 11, x + 41, y + 16, 0xC0202936);
            graphics.fill(x - 40, y + 12, x - 40 + width, y + 15, 0xFF80F5FF);
        });
    }
}
