package org.agmas.noellesroles.client.widget;

import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.player.AbstractClientPlayer;
import org.agmas.noellesroles.client.screen.ConspiratorScreen;
import org.jetbrains.annotations.NotNull;

/**
 * 阴谋家玩家选择 Widget
 * 
 * 显示玩家头像，点击选择目标玩家
 */
public class ConspiratorPlayerWidget extends Button {

    public final ConspiratorScreen screen;
    public final AbstractClientPlayer player;
    private final int size;
    public boolean highlight = true;

    public ConspiratorPlayerWidget(ConspiratorScreen screen, int x, int y, int size,
            @NotNull AbstractClientPlayer player, int index) {
        super(x, y, size, size, player.getName(),
                (button) -> screen.onPlayerSelected(player.getUUID(), player.getName().getString()),
                DEFAULT_NARRATION);
        this.screen = screen;
        this.player = player;
        this.size = size;
    }

    @Override
    protected void renderWidget(GuiGraphics context, int mouseX, int mouseY, float delta) {
        UiSurface.controlCard(context, getX() - 2, getY() - 2, size + 4, size + 4,
                this.isHovered() ? 0.9F : 0.0F, false, this.active, SRETheme.GOLD, 1.0F);

        if (highlight || this.isHovered()) {
            UiSurface.drawPlayerAvatar(context, player.getUUID(), getX(), getY(), size, 1.0F, false);
        } else {
            context.fill(getX(), getY(), getX() + size, getY() + size, SRETheme.OBSIDIAN_DEEP);
        }

        if (this.isHovered()) {
            Font textRenderer = Minecraft.getInstance().font;
            int textWidth = textRenderer.width(player.getName());
            context.renderTooltip(textRenderer, player.getName(),
                    getX() + size / 2 - textWidth / 2, getY() - 12);
        }
    }

    @Override
    public void renderString(GuiGraphics context, Font textRenderer, int color) {
        // 不绘制默认消息
    }
}