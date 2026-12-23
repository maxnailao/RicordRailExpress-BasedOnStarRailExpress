package org.agmas.noellesroles.client.screen;

import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.packet.SculptorCarveC2SPacket;
import org.agmas.noellesroles.role_data.innocence.SculptorRoleData;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 雕刻家的「选择要雕刻的长相」界面。
 *
 * <p>
 * 列表来自已同步到客户端的 {@link SculptorRoleData}；点击某个头像后向服务端发送
 * {@link SculptorCarveC2SPacket}，由服务端重新校验并完成雕刻。
 * </p>
 */
public class SculptorCarveScreen extends Screen {

    private static final int COLUMNS = 5;
    private static final int CELL_W = 60;
    private static final int CELL_H = 44;
    private static final int FACE = 24;

    private final int stoneEntityId;
    private final Map<UUID, ResourceLocation> skinCache = new HashMap<>();
    private List<SculptorRoleData.Appearance> entries = List.of();

    public SculptorCarveScreen(int stoneEntityId) {
        super(Component.translatable("screen.noellesroles.sculptor_carve.title"));
        this.stoneEntityId = stoneEntityId;
    }

    @Override
    protected void init() {
        super.init();
        Minecraft client = Minecraft.getInstance();
        SculptorRoleData data = client.player == null ? null
                : RoleData.getNullable(SculptorRoleData.class, client.player);
        entries = data == null ? List.of() : data.recordedAppearances();
        skinCache.clear();
    }

    private int rows() {
        return Math.max(1, (entries.size() + COLUMNS - 1) / COLUMNS);
    }

    private int gridLeft() {
        return (width - COLUMNS * CELL_W) / 2;
    }

    private static int gridTop() {
        return 46;
    }

    private int indexAt(double mouseX, double mouseY) {
        int left = gridLeft();
        int top = gridTop();
        for (int i = 0; i < entries.size(); i++) {
            int col = i % COLUMNS;
            int row = i / COLUMNS;
            int x = left + col * CELL_W;
            int y = top + row * CELL_H;
            if (mouseX >= x && mouseX <= x + CELL_W && mouseY >= y && mouseY <= y + CELL_H) {
                return i;
            }
        }
        return -1;
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        UiSurface.backdrop(graphics, width, height);

        int gridW = COLUMNS * CELL_W;
        int left = gridLeft();
        int top = gridTop();
        int panelH = rows() * CELL_H + 66;
        int panelX = left - 18;
        int panelY = 14;
        UiSurface.modalFrame(graphics, font, panelX, panelY, gridW + 36, panelH,
                title, Component.translatable("screen.noellesroles.sculptor_carve.hint"), SRETheme.GOLD);

        if (entries.isEmpty()) {
            drawEmpty(graphics);
            super.render(graphics, mouseX, mouseY, partialTick);
            return;
        }

        int hovered = indexAt(mouseX, mouseY);
        for (int i = 0; i < entries.size(); i++) {
            SculptorRoleData.Appearance appearance = entries.get(i);
            int col = i % COLUMNS;
            int row = i / COLUMNS;
            int x = left + col * CELL_W;
            int y = top + row * CELL_H;
            boolean hover = i == hovered;

            UiSurface.controlCard(graphics, x + 2, y + 2, CELL_W - 4, CELL_H - 4,
                    hover ? 0.9F : 0.0F, false, true, SRETheme.GOLD, 1.0F);

            ResourceLocation skin = skinFor(appearance);
            int faceX = x + (CELL_W - FACE) / 2;
            UiSurface.safeBlit(graphics, skin, faceX, y + 4, FACE, FACE, 8.0F, 8.0F, 8, 8, 64, 64);
            UiSurface.safeBlit(graphics, skin, faceX, y + 4, FACE, FACE, 40.0F, 8.0F, 8, 8, 64, 64);

            String name = font.plainSubstrByWidth(appearance.name(), CELL_W - 8);
            graphics.drawCenteredString(font, Component.literal(name), x + CELL_W / 2,
                    y + 4 + FACE + 2, hover ? SRETheme.TITLE : SRETheme.IVORY);
        }

        if (hovered >= 0) {
            graphics.renderTooltip(font,
                    Component.translatable("screen.noellesroles.sculptor_carve.tooltip",
                            entries.get(hovered).name()),
                    mouseX, mouseY);
        }
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    private void drawEmpty(GuiGraphics graphics) {
        List<net.minecraft.util.FormattedCharSequence> lines = font.split(
                Component.translatable("screen.noellesroles.sculptor_carve.empty"), 180);
        int y = 86;
        for (net.minecraft.util.FormattedCharSequence line : lines) {
            graphics.drawString(font, line, (width - font.width(line)) / 2, y, 0xFFB8A98C);
            y += 12;
        }
    }

    private ResourceLocation skinFor(SculptorRoleData.Appearance appearance) {
        return skinCache.computeIfAbsent(appearance.uuid(), uuid -> {
            Minecraft client = Minecraft.getInstance();
            if (client.getConnection() != null) {
                PlayerInfo info = client.getConnection().getPlayerInfo(uuid);
                if (info != null && info.getSkin() != null) {
                    return info.getSkin().texture();
                }
            }
            try {
                PlayerSkin loaded = io.wifi.starrailexpress.client.gui.RoundTextRenderer
                        .getSkinTextures(appearance.name());
                if (loaded != null) {
                    return loaded.texture();
                }
            } catch (Exception ignored) {
            }
            return DefaultPlayerSkin.get(uuid).texture();
        });
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int index = indexAt(mouseX, mouseY);
        if (index >= 0) {
            ClientPlayNetworking.send(new SculptorCarveC2SPacket(stoneEntityId, index));
            onClose();
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
