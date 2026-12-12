package org.agmas.noellesroles.client.screen;

import io.wifi.starrailexpress.api.data.RoleData;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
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
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics, mouseX, mouseY, partialTick);

        int gridW = COLUMNS * CELL_W;
        int left = gridLeft();
        int top = gridTop();
        int panelH = rows() * CELL_H + 66;
        int panelX = left - 18;
        int panelY = 18;
        graphics.fill(panelX, panelY, panelX + gridW + 36, panelY + panelH, 0xEE120F0C);
        graphics.renderOutline(panelX, panelY, gridW + 36, panelH, 0xFF8B6914);
        graphics.renderOutline(panelX + 3, panelY + 3, gridW + 30, panelH - 6, 0x553A2A16);

        graphics.drawCenteredString(font, title, width / 2, 24, 0xFFE6C37A);
        graphics.drawCenteredString(font,
                Component.translatable("screen.noellesroles.sculptor_carve.hint")
                        .withStyle(net.minecraft.ChatFormatting.GRAY),
                width / 2, 36, 0xFF9A8A70);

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

            int bg = hover ? 0xCC6E4B28 : 0x99452D19;
            graphics.fill(x + 2, y + 2, x + CELL_W - 2, y + CELL_H - 2, bg);
            graphics.renderOutline(x + 2, y + 2, CELL_W - 4, CELL_H - 4, hover ? 0xFFE6C37A : 0xFF9B7346);

            ResourceLocation skin = skinFor(appearance);
            int faceX = x + (CELL_W - FACE) / 2;
            PlayerFaceRenderer.draw(graphics, skin, faceX, y + 4, FACE);

            String name = font.plainSubstrByWidth(appearance.name(), CELL_W - 8);
            graphics.drawCenteredString(font, Component.literal(name), x + CELL_W / 2,
                    y + 4 + FACE + 2, hover ? 0xFFFFF2C8 : 0xFFE0D8C0);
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
