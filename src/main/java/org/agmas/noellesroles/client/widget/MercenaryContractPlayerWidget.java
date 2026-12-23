package org.agmas.noellesroles.client.widget;

import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.client.screen.MercenaryContractScreen;

import java.util.UUID;

public class MercenaryContractPlayerWidget extends Button {
    private final MercenaryContractScreen screen;
    private final UUID playerUuid;
    private final String playerName;
    private final ResourceLocation skinTexture;
    private final int size;

    public MercenaryContractPlayerWidget(
            MercenaryContractScreen screen,
            int x,
            int y,
            int size,
            UUID playerUuid,
            String playerName,
            ResourceLocation skinTexture
    ) {
        super(x, y, size, size, Component.literal(playerName), b -> screen.onPlayerSelected(playerUuid, playerName), DEFAULT_NARRATION);
        this.screen = screen;
        this.playerUuid = playerUuid;
        this.playerName = playerName;
        this.skinTexture = skinTexture;
        this.size = size;
    }

    @Override
    protected void renderWidget(GuiGraphics context, int mouseX, int mouseY, float delta) {
        UiSurface.controlCard(context, getX() - 3, getY() - 3, size + 6, size + 6,
                this.isHovered() ? 0.9F : 0.0F, false, this.active, SRETheme.GOLD, 1.0F);

        if (skinTexture != null) {
            UiSurface.safeBlit(context, skinTexture, getX(), getY(), size, size, 8.0F, 8.0F, 8, 8, 64, 64);
            UiSurface.safeBlit(context, skinTexture, getX(), getY(), size, size, 40.0F, 8.0F, 8, 8, 64, 64);
        }

        if (this.isHovered()) {
            Font font = Minecraft.getInstance().font;
            context.renderTooltip(font, Component.literal(playerName), getX(), getY() - 12);
        }
    }

    @Override
    public void renderString(GuiGraphics context, Font textRenderer, int color) {
    }
}
