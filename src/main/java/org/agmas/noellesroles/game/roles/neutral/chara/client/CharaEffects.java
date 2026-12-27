package org.agmas.noellesroles.game.roles.neutral.chara.client;

import io.wifi.starrailexpress.client.StatusBarHUD;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaPackets.Scene;

public final class CharaEffects {
    private static final String BAR = "chara_judgement";
    private static int cut;
    private static boolean active, blue;

    static void tick() {
        CharaCombatOverlay.tick();
        if (cut > 0) cut--;
    }

    static void judgement(CompoundTag tag) {
        active = true;
        blue = tag.getBoolean("blue");
        float progress = tag.getFloat("judgement");
        StatusBarHUD.getInstance().addStatusBar(BAR,
                Component.translatable("hud.noellesroles.chara.judgement").getString(), () -> progress, 3000, true);

    }

    static void play(Scene scene) {
        if (scene == Scene.END_JUDGE || scene == Scene.CLEAR) {
            StatusBarHUD.getInstance().removeStatusBar(BAR);
            active = blue = false;
            if (scene == Scene.CLEAR) {
                CharaUiMeta.reset();
                CharaWorldSlashRenderer.clear();
                CharaWorldEffectsRenderer.clear();
                cut = 0;
                CharaCombatOverlay.start(null);
            }
            return;
        }
        if (scene == Scene.CUT) { cut = 120; return; }
        if (scene == Scene.FALL) { CharaHud.shatter(); return; }
        CharaCombatOverlay.start(scene);
    }

    static void render(GuiGraphics g) {
        if (active) {
            int w = g.guiWidth(), h = g.guiHeight();
            int depth = Math.max(1, Math.min(w, h) / 10);
            for (int i = 0; i < depth; i++) {
                int color = ((depth - i) * 112 / depth << 24) | 0x690715;
                g.fill(i, i, w - i, i + 1, color);
                g.fill(i, h - i - 1, w - i, h - i, color);
                g.fill(i, i, i + 1, h - i, color);
                g.fill(w - i - 1, i, w - i, h - i, color);
            }
            if (blue) CharaSprite.HEART_BLUE.draw(g, 0, w / 2, h - 62, 1);
        }
        var player = Minecraft.getInstance().player;
        if (cut > 0 && player != null && !CharaHud.visible()) {
            for (int slot = 0; slot < 9; slot++) renderSealedSlots(g, player.getInventory().getItem(slot),
                    g.guiWidth() / 2 - 88 + slot * 20, g.guiHeight() - 19, false);
        }
    }

    public static void renderSealedSlots(GuiGraphics graphics, net.minecraft.world.item.ItemStack stack,
                                         int left, int top, boolean shop) {
        if (cut <= 0 || !shop && !org.agmas.noellesroles.game.roles.neutral.chara.CharaMeta.defensive(stack)) return;
        graphics.pose().pushPose();
        graphics.pose().translate(left, top, 450);
        crack(graphics);
        graphics.drawString(Minecraft.getInstance().font, CharaFont.text(Integer.toString((cut + 19) / 20)), 10, 8, 0xFFFFCCCA);
        graphics.pose().popPose();
    }

    static void crack(GuiGraphics graphics) {
        for (int step = 0; step < 16; step++) {
            int offset = 15 - step + (step % 5 == 0 ? 2 : 0);
            graphics.fill(step, offset - 1, step + 1, offset + 2, 0xFF8C0011);
            graphics.fill(step, offset, step + 1, offset + 1, 0xFFFF3541);
        }
    }

    public static float shake() {
        if (!CharaClientConfig.full() || io.wifi.starrailexpress.SREClientConfig.instance().disableScreenShake) return 0;
        return Math.max(CharaCombatOverlay.shake(), CharaWorldSlashRenderer.shake());
    }

    public static void slash(GuiGraphics graphics, float progress) {
        graphics.pose().pushPose();
        graphics.pose().translate(graphics.guiWidth() / 2F, graphics.guiHeight() / 2F, 0);
        float diagonal = (float) Math.hypot(graphics.guiWidth(), graphics.guiHeight());
        float angle = (float) Math.atan2(graphics.guiHeight(), graphics.guiWidth());
        graphics.pose().mulPose(com.mojang.math.Axis.ZP.rotation(-angle));
        int extent = Math.round(diagonal * .55F);
        int edge = -extent + Math.round(2 * extent * Math.clamp((progress - .22F) / .48F, 0, 1));
        int radius = Math.max(1, Math.round(9 * (1 - progress)));
        graphics.fill(-extent, -radius, edge, radius, 0xFFFF0017);
        graphics.fill(-extent, -1, edge, 1, -1);
        graphics.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(90));
        graphics.setColor(1, .04F, .08F, 1);
        CharaSprite.SLICE.draw(graphics, (int) (progress * 6), 0, 0, diagonal / 90F);
        graphics.setColor(1, 1, 1, 1);
        graphics.pose().popPose();
    }
}
