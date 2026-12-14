package org.agmas.noellesroles.client.widget;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import org.agmas.noellesroles.client.screen.GuessRoleScreen;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.awt.*;

/**
 * 猜测身份玩家选择 Widget
 *
 * 显示玩家头像、佩戴的彩色称号和猜测的职业
 */
public class GuessPlayerWidget extends Button {

    public final GuessRoleScreen screen;
    public final PlayerInfo player;
    private final int size;
    private final String guessedRole;
    @Nullable
    private final Component titleComponent;
    private final Component tooltipDisplayName;

    public GuessPlayerWidget(GuessRoleScreen screen, int x, int y, int size,
                             @NotNull PlayerInfo player, String guessedRole) {
        this(screen, x, y, size, player, guessedRole, null,
                Component.nullToEmpty(player.getProfile().getName()));
    }

    public GuessPlayerWidget(GuessRoleScreen screen, int x, int y, int size,
                             @NotNull PlayerInfo player, String guessedRole,
                             @Nullable Component titleComponent,
                             @Nullable Component tooltipDisplayName) {
        super(x, y, size, size + 24, Component.nullToEmpty(player.getProfile().getName()),
                (button) -> screen.onPlayerSelected(player.getProfile().getId(), player.getProfile().getName()),
                DEFAULT_NARRATION);
        this.screen = screen;
        this.player = player;
        this.size = size;
        this.guessedRole = guessedRole != null ? guessedRole : "???";
        this.titleComponent = titleComponent;
        this.tooltipDisplayName = tooltipDisplayName != null
                ? tooltipDisplayName
                : Component.nullToEmpty(player.getProfile().getName());
    }

    @Override
    protected void renderWidget(GuiGraphics context, int mouseX, int mouseY, float delta) {
        // 绘制背景框
        int bgColor = this.isHovered() ? new Color(100, 50, 150, 200).getRGB() : new Color(50, 25, 75, 150).getRGB();
        context.fill(getX() - 2, getY() - 2, getX() + size + 2, getY() + size + 24, bgColor);

        // 绘制边框
        int borderColor = this.isHovered() ? new Color(150, 100, 200).getRGB() : new Color(75, 50, 100).getRGB();
        context.renderOutline(getX() - 2, getY() - 2, size + 4, size + 26, borderColor);

        // 绘制玩家皮肤头像
        PlayerFaceRenderer.draw(context, player.getSkin(), getX(), getY(), size);

        Font font = Minecraft.getInstance().font;
        int centerX = getX() + size / 2;
        int maxCardTextWidth = size + 12;

        // 绘制玩家称号（带真实 RGB 颜色；过长时缩小并截断，避免与相邻卡片重叠）
        if (titleComponent != null && !titleComponent.getString().isBlank()) {
            Style style = titleComponent.getStyle();
            int titleColor = style.getColor() != null
                    ? ((style.getColor().getValue() & 0xFFFFFF) | 0xFF000000)
                    : 0xFFFFFFFF;
            String rawTitle = titleComponent.getString().trim();
            float scale = 0.72f;
            int maxUnscaled = Math.round(maxCardTextWidth / scale);
            String fitted = fitText(font, rawTitle, maxUnscaled);
            Component drawTitle = Component.literal(fitted).withStyle(style);
            int titleW = font.width(drawTitle);

            context.pose().pushPose();
            context.pose().translate(centerX, getY() + size + 3, 0);
            context.pose().scale(scale, scale, 1.0f);
            context.drawString(font, drawTitle, -titleW / 2, 0, titleColor, true);
            context.pose().popPose();
        }

        // 绘制猜测的职业名称
        int roleY = (titleComponent != null && !titleComponent.getString().isBlank())
                ? getY() + size + 13
                : getY() + size + 8;
        String fittedRole = fitText(font, guessedRole, maxCardTextWidth);
        Component roleText = Component.literal(fittedRole);
        int textWidth = font.width(roleText);
        context.drawString(font, roleText, centerX - textWidth / 2, roleY, 0xFFFFFF, true);

        // 高亮效果 + 悬浮完整名称（含带颜色完整称号）
        if (this.isHovered()) {
            drawShopSlotHighlight(context, getX(), getY(), 0);

            int tipWidth = font.width(tooltipDisplayName);
            context.renderTooltip(font, tooltipDisplayName,
                    getX() - 12 + (size - tipWidth) / 2, getY() - 2);
        }
    }

    private static String fitText(Font font, String text, int maxWidth) {
        if (text == null || text.isEmpty() || font.width(text) <= maxWidth) {
            return text == null ? "" : text;
        }
        String ellipsis = "…";
        int ellipsisW = font.width(ellipsis);
        String trimmed = font.plainSubstrByWidth(text, Math.max(0, maxWidth - ellipsisW));
        return trimmed + ellipsis;
    }

    private void drawShopSlotHighlight(GuiGraphics context, int x, int y, int z) {
        int color = new Color(150, 100, 200, 100).getRGB();
        context.fillGradient(RenderType.guiOverlay(), x, y, x + size, y + size, color, color, z);
    }

    @Override
    public void renderString(GuiGraphics context, Font textRenderer, int color) {
        // 不绘制默认消息
    }
}
