package org.agmas.noellesroles.client.widget;

import org.agmas.noellesroles.game.roles.neutral.chara.client.CharaUiMeta;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.client.ui.RoleFlagRenderer;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.client.screen.ConspiratorScreen;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.NotNull;

/**
 * 阴谋家角色选择 Widget
 * 
 * 显示角色名称和颜色，点击选择该角色进行猜测
 */
public class ConspiratorRoleWidget extends Button {

    public final ConspiratorScreen screen;
    public final SRERole role;
    private final int buttonWidth;
    private final int buttonHeight;

    public ConspiratorRoleWidget(ConspiratorScreen screen, int x, int y, int width, int height,
            @NotNull SRERole role, int index) {
        super(x, y, width, height,
                ((role == null) ? Component.translatable("announcement.star.role.null") : RoleUtils.getRoleName(role)),
                (button) -> screen.onRoleSelected(role),
                DEFAULT_NARRATION);
        this.screen = screen;
        this.role = role;
        this.buttonWidth = width;
        this.buttonHeight = height;
    }

    @Override
    protected void renderWidget(GuiGraphics context, int mouseX, int mouseY, float delta) {
        Font textRenderer = Minecraft.getInstance().font;
        int accent = (role != null && role.color() != 0) ? (0xFF000000 | (role.color() & 0x00FFFFFF)) : SRETheme.GOLD;
        UiSurface.controlCard(context, getX(), getY(), buttonWidth, buttonHeight,
                this.isHovered() ? 0.9F : 0.0F, false, this.active, accent, 1.0F);
        context.fill(getX() + 1, getY() + 1, getX() + 3, getY() + buttonHeight - 1, accent);

        Component roleName = role != null
                ? RoleUtils.getRoleName(role)
                : Component.translatable("announcement.star.role.null");
        int textLeft = getX() + 6;
        if (role != null && buttonWidth >= 74 && buttonHeight >= 22) {
            RoleFlagRenderer.drawFramedFlag(context, RoleFlagRenderer.resolveRoleSprite(role),
                    getX() + 5, getY() + (buttonHeight - 21) / 2, 1, accent, 1.0F, false);
            textLeft = getX() + 26;
        }
        int availW = Math.max(12, (getX() + buttonWidth - 5) - textLeft);
        String shown = textRenderer.plainSubstrByWidth(roleName.getString(), availW);
        int textX = role != null && buttonWidth >= 74 && buttonHeight >= 22
                ? textLeft
                : getX() + (buttonWidth - textRenderer.width(shown)) / 2;
        int textY = getY() + (buttonHeight - textRenderer.lineHeight) / 2;
        int textColor = this.isHovered() ? SRETheme.TITLE : SRETheme.blendColors(SRETheme.IVORY, accent, 0.35F);
        context.drawString(textRenderer, shown, textX, textY, textColor, true);
        CharaUiMeta.renderCharaRoleCardOverlay(context, role, isHovered(), getX(), getY(), buttonWidth, buttonHeight,
                "cross.ui_conspirator_hover");
    }

    @Override
    public void renderString(GuiGraphics context, Font textRenderer, int color) {
        // 不使用默认消息绘制
    }
}
