package org.agmas.noellesroles.client.hud;

import com.mojang.blaze3d.systems.RenderSystem;
import io.wifi.starrailexpress.cca.SREArmorPlayerComponent;
import io.wifi.starrailexpress.cca.SREWeakArmorPlayerComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.gui.OpeningPresentationCoordinator;
import io.wifi.utils.client.betterrender.OptimizedTextRenderer;
import net.exmo.sre.camera.client.AdvancedCameraDirector;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.client.roulette.RoulettePresentation;
import pro.fazeclan.river.stupid_express.client.ArsonistClient;

import java.util.Locale;

public final class UniversalShieldHud {
    private static final ResourceLocation ICON = ResourceLocation.withDefaultNamespace("hud/armor_full");
    private static final int GOLD = 0xFFF5C85B, CYAN = 0xFF7CE8FF, WARNING = 0xFFFFB25C, PURPLE = 0xFFC49BFF;
    private static final int HEIGHT = 19;
    private static long expiry = -1;
    private static int maximum;
    private static boolean frozen;

    private UniversalShieldHud() {}

    public static void register() {
        HudRenderCallback.EVENT.register((graphics, delta) ->
                render(graphics, Minecraft.getInstance(), delta.getGameTimeDeltaPartialTick(false)));
    }

    public static int topRightSafeY(Minecraft client) {
        int safeY = Math.max(54, CommonClientHudRenderer.effectStartY + 8);
        if (client.player != null) {
            boolean hasBeneficial = false;
            boolean hasHarmful = false;
            for (var inst : client.player.getActiveEffects()) {
                if (!inst.showIcon()) continue;
                if (inst.getEffect().value().isBeneficial()) hasBeneficial = true;
                else hasHarmful = true;
            }
            int effectRows = (hasBeneficial ? 1 : 0) + (hasHarmful ? 1 : 0);
            if (effectRows > 0) safeY += effectRows * 28 + 4;
        }
        return safeY;
    }

    private record Card(int normal, int timed, int remaining, int weak, int weakTicks, int y) {}

    private static Card card(GuiGraphics graphics, Minecraft client) {
        if (client.player == null || client.level == null || client.options.hideGui || client.screen != null
                || SREClient.gameComponent == null || !SREClient.gameComponent.isRunning()
                || !SREClient.isPlayerAliveAndInSurvival() || OpeningPresentationCoordinator.shouldSuppressGameplayHud()
                || AdvancedCameraDirector.shouldHideHudForCamera() || RoulettePresentation.active()) return null;

        var armor = SREArmorPlayerComponent.KEY.maybeGet(client.player).orElse(null);
        var weakArmor = SREWeakArmorPlayerComponent.KEY.maybeGet(client.player).orElse(null);
        int normal = armor == null ? 0 : armor.getPermanentArmor() + (armor.hasPotionShield() ? 1 : 0);
        int timed = armor == null ? 0 : armor.getTimedArmorCount();
        int weak = weakArmor == null ? 0 : Math.max(0, weakArmor.getWeakArmor());
        if (normal + timed + weak <= 0) return null;
        int remaining = armor == null ? 0 : armor.getSoonestTimedArmorRemainingTicks();
        int weakTicks = weakArmor == null ? 0 : Math.max(0, weakArmor.weakArmorTicks);

        int height = graphics.guiHeight();
        int occupied = Math.min(OptimizedTextRenderer.getBottomRightTopY(graphics.guiWidth(), height),
                ArsonistClient.bottomRightTopY(graphics, client));
        int bottom = Math.min(height - 20, occupied - 4);
        int y = Math.max(topRightSafeY(client), bottom - HEIGHT);
        return new Card(normal, timed, remaining, weak, weakTicks, y);
    }

    public static int reservedTopY(GuiGraphics graphics, Minecraft client, int fallbackBottomY) {
        Card card = card(graphics, client);
        return card == null ? fallbackBottomY : Math.min(fallbackBottomY, card.y - 4);
    }

    private static void append(MutableComponent row, int color, String key, Object... args) {
        if (!row.getSiblings().isEmpty()) row.append(Component.literal(" · ").withColor(0xC4CAD4));
        row.append(Component.translatable("hud.noellesroles.shield." + key, args).withColor(color & 0xFFFFFF));
    }

    private static void render(GuiGraphics graphics, Minecraft client, float partial) {
        Card card = card(graphics, client);
        if (card == null || card.remaining <= 0) {
            expiry = -1;
            maximum = 0;
            frozen = false;
        }
        if (card == null) return;
        int timedColor = card.remaining < 60 ? WARNING : CYAN;
        int accent = card.normal > 0 ? GOLD : card.timed > 0 ? timedColor : PURPLE;
        MutableComponent row = Component.empty();
        if (card.normal > 0) append(row, GOLD, "normal", card.normal);
        if (card.timed > 0) {
            append(row, timedColor, card.normal > 0 ? "temp_short" : "temp", card.timed,
                    String.format(Locale.ROOT, "%.1f", card.remaining / 20F));
        }
        if (card.weak > 0) {
            if (card.weakTicks > 0) append(row, PURPLE, "weak", card.weak, (card.weakTicks + 19) / 20);
            else append(row, PURPLE, "weak_no_time", card.weak);
        }

        int width = client.font.width(row) + 24;
        float scale = Math.min(1F, (graphics.guiWidth() - 12F) / width);
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(graphics.guiWidth() - width * scale - 6, card.y, 0);
        pose.scale(scale, scale, 1F);
        graphics.fillGradient(0, 0, width, HEIGHT, 0xE5232934, 0xDA0C101B);
        graphics.fill(0, 0, 2, HEIGHT, accent);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        graphics.blitSprite(ICON, 6, 4, 9, 9);
        RenderSystem.disableBlend();
        graphics.drawString(client.font, row, 19, 4, 0xFFFFFFFF);
        if (card.remaining > 0) {
            var armor = SREArmorPlayerComponent.KEY.get(client.player);
            long next = armor.getSoonestTimedArmorExpireTick();
            if (expiry != next && !frozen && !armor.isTimedArmorPaused()) maximum = 0;
            expiry = next;
            frozen = armor.isTimedArmorPaused();
            maximum = Math.max(maximum, card.remaining);
            float fraction = (card.remaining - (frozen || client.isPaused() ? 0 : partial)) / maximum;
            graphics.fill(4, HEIGHT - 3, width - 3, HEIGHT - 1, 0x45FFFFFF);
            pose.translate(4, HEIGHT - 3, 0);
            pose.scale(fraction, 1, 1);
            graphics.fill(0, 0, width - 7, 2, timedColor);
        }
        pose.popPose();
    }
}
