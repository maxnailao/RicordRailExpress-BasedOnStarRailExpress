package org.agmas.noellesroles.client.screen;

import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import net.exmo.sre.loading.CinemaUiBridge;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.game.roles.neutral.doomedsinner.DoomedSinnerPlayerComponent;
import org.agmas.noellesroles.packet.DoomedSinnerFateRevealS2CPacket;

import java.util.List;

/**
 * 宿命的罪人「命运的启示」结果界面：展示目标最近的杀人方式。
 */
public class DoomedSinnerFateScreen extends Screen {

    private static final int PANEL_WIDTH = 280;
    private static final int PANEL_HEIGHT = 180;
    private static final int ROW_HEIGHT = 24;

    private final String targetName;
    private final List<String> killMethods;

    public DoomedSinnerFateScreen(DoomedSinnerFateRevealS2CPacket payload) {
        super(Component.translatable("screen.noellesroles.doomed_sinner.title"));
        this.targetName = payload.targetName();
        this.killMethods = payload.killMethods();
    }

    private int panelX() {
        return (width - PANEL_WIDTH) / 2;
    }

    private int panelY() {
        return (height - PANEL_HEIGHT) / 2;
    }

    @Override
    protected void init() {
        int left = panelX();
        int top = panelY();
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose())
                .bounds(left + PANEL_WIDTH / 2 - 50, top + PANEL_HEIGHT - 28, 100, 20)
                .build());
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int left = panelX();
        int top = panelY();
        int cx = left + PANEL_WIDTH / 2;
        int accent = 0xFFB87AF2;

        UiSurface.midnightBackdrop(g, width, height, accent);
        UiSurface.modalFrame(g, font, left, top, PANEL_WIDTH, PANEL_HEIGHT,
                title, Component.translatable("screen.noellesroles.doomed_sinner.target", targetName), accent);

        int y = top + 52;
        if (killMethods.isEmpty()) {
            g.drawCenteredString(font,
                    Component.translatable("screen.noellesroles.doomed_sinner.no_kills"),
                    cx, y + 14, SRETheme.MUTED);
        } else {
            for (int i = 0; i < killMethods.size(); i++) {
                ResourceLocation reason = ResourceLocation.tryParse(killMethods.get(i));
                Component reasonText = reason == null
                        ? Component.literal(killMethods.get(i))
                        : Component.translatable(DoomedSinnerPlayerComponent.deathReasonKey(reason));
                UiSurface.card(g, left + 16, y - 4, PANEL_WIDTH - 32, ROW_HEIGHT - 4,
                        SRETheme.CARD_BG, SRETheme.CARD_BORDER, UiSurface.RADIUS_ROW);
                CinemaUiBridge.drawDiamond(g, left + 24, y + 5, 2, accent);
                g.drawString(font,
                        Component.translatable("screen.noellesroles.doomed_sinner.kill_entry", i + 1, reasonText),
                        left + 32, y + 1, SRETheme.IVORY, false);
                y += ROW_HEIGHT;
            }
        }

        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
