package org.agmas.noellesroles.client.widget;

import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.client.screen.RecorderScreen;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.game.roles.neutral.chara.client.CharaClientConfig;
import org.agmas.noellesroles.game.roles.neutral.chara.client.CharaUiMeta;
import org.agmas.noellesroles.role.ModRoles;

import java.util.UUID;

public class RecorderPlayerWidget extends Button {

    public final RecorderScreen screen;
    public final UUID playerUuid;
    public final String playerName;
    private final ResourceLocation skinTexture;
    private final int size;
    public boolean highlight = true;
    private boolean hasGuessed = false;

    public RecorderPlayerWidget(RecorderScreen screen, int x, int y, int size,
            UUID playerUuid, String playerName, ResourceLocation skinTexture, int index, boolean hasGuessed) {
        super(x, y, size, size, Component.literal(playerName),
                (button) -> screen.onPlayerSelected(playerUuid, playerName),
                DEFAULT_NARRATION);
        this.screen = screen;
        this.playerUuid = playerUuid;
        this.playerName = playerName;
        this.skinTexture = skinTexture;
        this.size = size;
        this.hasGuessed = hasGuessed;
    }

    @Override
    protected void renderWidget(GuiGraphics context, int mouseX, int mouseY, float delta) {
        UiSurface.controlCard(context, getX() - 2, getY() - 2, size + 4, size + 4,
                this.isHovered() ? 0.9F : 0.0F, hasGuessed, this.active, SRETheme.GOLD, 1.0F);

        if (skinTexture != null) {
            if (highlight || this.isHovered()) {
                UiSurface.safeBlit(context, skinTexture, getX(), getY(), size, size, 8.0F, 8.0F, 8, 8, 64, 64);
                UiSurface.safeBlit(context, skinTexture, getX(), getY(), size, size, 40.0F, 8.0F, 8, 8, 64, 64);
            } else {
                context.fill(getX(), getY(), getX() + size, getY() + size, SRETheme.OBSIDIAN_DEEP);
            }
        }
        if (hasGuessed) {
            var local = Minecraft.getInstance().player;
            if (CharaClientConfig.full() && local != null && ModRoles.CHARA.identifier().equals(
                    ModComponents.RECORDER.get(local).getGuesses().get(playerUuid))) {
                CharaUiMeta.renderRecordedBadge(context, getX() + size, getY());
            }
            Font textRenderer = Minecraft.getInstance().font;
            var msg = Component.translatable("screen.noellesroles.recorder.hasrecorded")
                    .withStyle(ChatFormatting.YELLOW);
            int textWidth = textRenderer.width(msg);
            context.drawString(textRenderer, msg, getX() + size / 2 - textWidth / 2, getY() + size + 2,
                    SRETheme.GILT, true);
        }
        if (this.isHovered()) {
            Font textRenderer = Minecraft.getInstance().font;
            int textWidth = textRenderer.width(getMessage());
            context.renderTooltip(textRenderer, getMessage(),
                    getX() + size / 2 - textWidth / 2, getY() - 12);
        }
    }

    @Override
    public void renderString(GuiGraphics context, Font textRenderer, int color) {
    }
}
