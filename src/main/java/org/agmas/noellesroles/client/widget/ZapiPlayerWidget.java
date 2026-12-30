package org.agmas.noellesroles.client.widget;

import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.game.roles.innocence.zapi.ZapiRole;
import org.agmas.noellesroles.packet.UnifiedSkillInputC2SPacket;

import java.awt.Point;

public final class ZapiPlayerWidget extends Button {
    private final PlayerInfo target;

    public ZapiPlayerWidget(int x, int y, PlayerInfo target) {
        super(x - 3, y - 3, 22, 22, Component.literal("@" + target.getProfile().getName()), button -> {
            ClientPlayNetworking.send(new UnifiedSkillInputC2SPacket(0, RoleSkill.Phase.PRESS,
                    target.getProfile().getId()));
            Minecraft.getInstance().player.closeContainer();
        }, DEFAULT_NARRATION);
        this.target = target;
        setTooltip(Tooltip.create(getMessage()));
    }

    public static void drawHint(GuiGraphics graphics, Point point) {
        var client = Minecraft.getInstance();
        int balance = SREPlayerShopComponent.KEY.get(client.player).balance;
        graphics.drawCenteredString(client.font, Component.translatable("hud.noellesroles.zapi.mention",
                ZapiRole.COST, balance), point.x, point.y + 40, balance >= ZapiRole.COST ? 0xFFD66A : 0xFF7777);
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int x = getX(), y = getY();
        graphics.fill(x, y, x + 22, y + 22, 0xEF352135);
        graphics.renderOutline(x, y, 22, 22, isHoveredOrFocused() ? 0xFFFFFFFF : 0xFFF3AA39);
        PlayerFaceRenderer.draw(graphics, target.getSkin().texture(), x + 3, y + 3, 16);
    }
}
