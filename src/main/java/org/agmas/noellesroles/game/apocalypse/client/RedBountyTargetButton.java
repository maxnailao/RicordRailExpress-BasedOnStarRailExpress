package org.agmas.noellesroles.game.apocalypse.client;

import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.util.ShopEntry;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.game.apocalypse.RedBountyPayload;

public final class RedBountyTargetButton extends Button {
    private final PlayerInfo target;
    private Component tooltipText;

    public RedBountyTargetButton(int x, int y, PlayerInfo target) {
        super(x, y, 16, 16, targetLabel(target), button -> {
            if (canSendBounty() && ClientPlayNetworking.canSend(RedBountyPayload.ID)) {
                ClientPlayNetworking.send(new RedBountyPayload(target.getProfile().getId()));
            }
        }, DEFAULT_NARRATION);
        this.target = target;
    }

    private static net.minecraft.network.chat.MutableComponent targetLabel(PlayerInfo target) {
        return Component.translatable("apocalypse.bounty.target", target.getProfile().getName());
    }

    private static int cost() {
        return NoellesRolesConfig.instance().apocalypse.redBountyCost;
    }

    public static boolean hasFunds() {
        var player = Minecraft.getInstance().player;
        return player != null && SREPlayerShopComponent.KEY.get(player).balance >= cost();
    }

    private static boolean canSendBounty() {
        return ApocalypseClient.hasBountyState() && !ApocalypseClient.bountyPaused()
                && ApocalypseClient.bountyCooldown() <= 0 && hasFunds();
    }

    private static Component insufficientFunds() {
        return Component.translatable("apocalypse.bounty.insufficient_funds", cost());
    }

    public static Component statusText() {
        int cooldown = ApocalypseClient.bountyCooldown();
        if (cooldown > 0) {
            return Component.translatable("apocalypse.bounty.cooldown", ApocalypseClient.secondsLeft(cooldown));
        }
        if (!hasFunds()) return insufficientFunds();
        return Component.translatable("apocalypse.bounty.select", cost());
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int x = getX();
        int y = getY();
        int cooldown = ApocalypseClient.bountyCooldown();
        boolean selected = target.getProfile().getId().equals(ApocalypseClient.bountyTarget());
        boolean funds = hasFunds();
        active = canSendBounty();

        if (!active) graphics.setColor(0.25F, 0.25F, 0.25F, 0.5F);
        graphics.blitSprite(ShopEntry.Type.POISON.getTexture(), x - 7, y - 7, 30, 30);
        PlayerFaceRenderer.draw(graphics, target.getSkin().texture(), x, y, 16);
        if (!active) graphics.setColor(1F, 1F, 1F, 1F);

        var font = Minecraft.getInstance().font;
        if (selected) {
            float pulse = 0.5F + 0.5F * Mth.sin((Util.getMillis() % 1400L) * Mth.TWO_PI / 1400F);
            int color = SRETheme.blendColors(0xFFFF414F, 0xFFFFCE75, pulse);
            graphics.renderOutline(x - 3, y - 3, 22, 22, color);
            graphics.renderOutline(x - 4, y - 4, 24, 24, SRETheme.withAlpha(color, 80));
            graphics.drawCenteredString(font, Component.translatable("apocalypse.bounty.active"), x + 8, y + 25, color);
        } else if (isHoveredOrFocused() && active) {
            graphics.renderOutline(x - 1, y - 1, 18, 18, 0xFFF7B56E);
        }
        if (cooldown > 0) {
            graphics.drawCenteredString(font, Integer.toString(ApocalypseClient.secondsLeft(cooldown)),
                    x + 8, y + 4, 0xFFFF5B59);
        }

        var tooltip = targetLabel(target);
        if (selected) tooltip.append("\n").append(Component.translatable("apocalypse.bounty.active_remaining", ApocalypseClient.bountySeconds()));
        if (!funds) tooltip.append("\n").append(insufficientFunds());
        else if (cooldown > 0 && !selected) tooltip.append("\n").append(statusText());
        if (!tooltip.equals(tooltipText)) {
            tooltipText = tooltip;
            setTooltip(Tooltip.create(tooltip));
        }
    }
}
