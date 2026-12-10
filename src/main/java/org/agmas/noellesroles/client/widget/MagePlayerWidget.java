package org.agmas.noellesroles.client.widget;

import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedInventoryScreen;
import io.wifi.starrailexpress.util.ShopEntry;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.game.roles.innocence.mage.MageRole;
import org.agmas.noellesroles.packet.MagePolymorphC2SPacket;
import org.jetbrains.annotations.NotNull;

/**
 * 魔法师「变形术」玩家选择组件：点击头像请求把该玩家变成随机动物。
 * <p>
 * 冷却中 / 金币不足时头像变暗，悬停显示原因。这里的判定只是<b>体验优化</b>，
 * 真正的校验（职业 / 存活 / 冷却 / 金币 / 目标状态）在服务端 {@code MageRole#castPolymorph}。
 * </p>
 */
public class MagePlayerWidget extends Button {

    private final LimitedInventoryScreen screen;
    private final PlayerInfo targetPlayer;

    public MagePlayerWidget(LimitedInventoryScreen screen, int x, int y, @NotNull PlayerInfo targetPlayer) {
        super(x, y, 16, 16, Component.literal(targetPlayer.getProfile().getName()), (button) -> {
            Minecraft client = Minecraft.getInstance();
            if (client.player == null) {
                return;
            }
            if (!isCastable()) {
                return;
            }
            ClientPlayNetworking.send(new MagePolymorphC2SPacket(targetPlayer.getProfile().getId()));
        }, DEFAULT_NARRATION);
        this.screen = screen;
        this.targetPlayer = targetPlayer;
    }

    /** 客户端可点击判定：技能就绪（冷却好且不在安全期）+ 金币足够。 */
    private static boolean isCastable() {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) {
            return false;
        }
        return MageRole.isSkillReady(client.player) && MageRole.hasEnoughMoney(client.player);
    }

    private static Component unavailableReason() {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) {
            return null;
        }
        int cooldown = MageRole.cooldownRemaining(client.player);
        if (cooldown > 0) {
            return Component.translatable("hud.noellesroles.mage.on_cooldown",
                    String.valueOf((cooldown + 19) / 20));
        }
        if (!MageRole.hasEnoughMoney(client.player)) {
            return Component.translatable("hud.noellesroles.mage.not_enough_money",
                    String.valueOf(MageRole.skillCost()));
        }
        return null;
    }

    @Override
    protected void renderWidget(GuiGraphics context, int mouseX, int mouseY, float delta) {
        super.renderWidget(context, mouseX, mouseY, delta);
        context.blitSprite(ShopEntry.Type.TOOL.getTexture(), this.getX() - 7, this.getY() - 7, 30, 30);
        PlayerFaceRenderer.draw(context, targetPlayer.getSkin().texture(), this.getX(), this.getY(), 16);

        boolean castable = isCastable();
        Component reason = castable ? null : unavailableReason();

        // 不可用时压一层暗色，和巫师护盾选人的视觉保持一致。
        if (!castable) {
            context.fillGradient(RenderType.guiOverlay(), this.getX(), this.getY(),
                    this.getX() + 16, this.getY() + 16, 0xAA000000, 0xAA000000, 0);
        }

        if (this.isHovered()) {
            int hoverColor = castable ? 0x8F00FFFF : 0x44FFFFFF;
            context.fillGradient(RenderType.guiOverlay(), this.getX(), this.getY(),
                    this.getX() + 16, this.getY() + 16, hoverColor, hoverColor, 0);
            Component tip = reason != null ? reason
                    : Component.literal(targetPlayer.getProfile().getName()).withStyle(ChatFormatting.WHITE);
            context.renderTooltip(Minecraft.getInstance().font, tip,
                    this.getX() - 4 - Minecraft.getInstance().font.width(tip) / 2,
                    this.getY() - 9);
        }
    }

    @Override
    public void renderString(GuiGraphics context, Font textRenderer, int color) {
        // 自绘头像，不需要默认文字
    }
}
