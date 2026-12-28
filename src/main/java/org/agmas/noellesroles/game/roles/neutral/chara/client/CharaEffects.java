package org.agmas.noellesroles.game.roles.neutral.chara.client;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaPackets.Scene;

public final class CharaEffects {
    public static int topOccupiedBottom() { return active ? CharaGenocideHud.bottom() : 0; }
    private static long worldFrame;
    static void beginFrame() {
        worldFrame++;
        CharaIdentityClient.beginFrame();
        CharaGenocideHud.frame(active);
    }

    public static boolean isGenocideActive() { return active; }
    public static long renderedWorldFrame() { return worldFrame; }
    public static boolean wantsPostShader() { return CharaGenocideHud.shaderStrength() > .001F || CharaGenocideHud.shaderInvert() > .005F; }
    private static final long SHADER_CLOCK_START = System.nanoTime();
    public static float shaderTime() { return (float) (((System.nanoTime() - SHADER_CLOCK_START) * 1.0e-9) % 86400.0); }
    public static float fadeStep() { return CharaGenocideHud.fadeStep; }

    public static void configure(net.minecraft.client.renderer.PostPass pass, float visibility) {
        var effect = pass.getEffect();
        if (effect == null) return;
        effect.safeGetUniform("Strength").set(CharaGenocideHud.shaderStrength() * visibility);
        effect.safeGetUniform("Tier").set(CharaGenocideHud.shaderTier());
        effect.safeGetUniform("Proximity").set(CharaGenocideHud.shaderProximity());
        effect.safeGetUniform("InvertPulse").set(CharaGenocideHud.shaderInvert() * visibility);
        effect.safeGetUniform("Motion").set(CharaGenocideHud.shaderMotion());
        effect.safeGetUniform("Elapsed").set(shaderTime());
    }

    private static int cut;
    static boolean shopSealed() { return cut > 0; }
    private static boolean active, blue;
    private static boolean missReady;

    public static boolean isGenocideOwner(java.util.UUID id) {
        return active && id != null && id.equals(CharaGenocideHud.owner());
    }

    static void tick() {
        CharaCombatOverlay.tick();
        CharaWorldEffectsRenderer.tick();
        if (active) {
            CharaGenocideHud.tick();
            CharaWorldCorruptionRenderer.tick();
        }
        if (cut > 0) cut--;
    }

    static void judgement(CompoundTag tag) {
        active = tag.getBoolean("running");
        blue = tag.getBoolean("blue");
        missReady = tag.getBoolean("miss");
        CharaGenocideHud.update(tag);

    }

    static void play(Scene scene) {
        if (scene == Scene.END_JUDGE || scene == Scene.CLEAR) {
            CharaGenocideHud.clear(scene == Scene.CLEAR);
            CharaWorldCorruptionRenderer.clear();
            CharaHud.vision.clear();
            io.wifi.starrailexpress.util.ClientHighlightCache.clearOnClient(Minecraft.getInstance().player);
            active = blue = false;
            missReady = false;
            if (scene == Scene.CLEAR) {
                CharaMusicClient.reset(false);
                CharaIdentityClient.clear(false);
                CharaUiMeta.reset();
                CharaWorldSlashRenderer.clear();
                CharaWorldEffectsRenderer.clear();
                cut = 0;
                if (!CharaCombatOverlay.erasing()) CharaCombatOverlay.reset();
            }
            return;
        }
        if (scene == Scene.CUT) { cut = 120; return; }
        if (scene == Scene.FALL) { CharaHud.shatter(); CharaGenocideHud.triggerInvert(.55F); }
        CharaCombatOverlay.start(scene);
    }

    static void render(GuiGraphics g) {
        if (active) {
            int w = g.guiWidth(), h = g.guiHeight();
            int depth = Math.max(12, Math.min(w, h) / 10);
            int alpha = Math.round(CharaGenocideHud.alpha() * .35F);
            int edge = alpha << 24 | 0x690715;
            int clear = 0x00690715;
            g.fillGradient(0, 0, w, depth, edge, clear);
            g.fillGradient(0, h - depth, w, h, clear, edge);
            // 左右暗角用分段低 drawcall 渐变，避免每帧 400 次 1px fill。
            for (int step = 0; step < 6; step++) {
                int x0 = step * depth / 6;
                int x1 = (step + 1) * depth / 6;
                int a = (6 - step) * alpha / 6;
                int col = (a << 24) | 0x690715;
                g.fill(x0, depth, x1, h - depth, col);
                g.fill(w - x1, depth, w - x0, h - depth, col);
            }
            // 蓝魂放在快捷栏左侧空白处，避开 ActionBar 与主手冷却百分比。
            CharaGenocideHud.render(g);
            if (blue || missReady) {
                int x = Math.max(12, w / 2 - 104);
                com.mojang.blaze3d.systems.RenderSystem.enableBlend();
                g.setColor(1, 1, 1, blue ? 1 : .55F);
                CharaSprite.HEART_BLUE.draw(g, 0, x, h - 12, .9F);
                g.setColor(1, 1, 1, 1);
                if (missReady) {
                    float pulse = (float) (.5 + .5 * Math.sin(Util.getMillis() * .004));
                    int color = net.minecraft.util.FastColor.ARGB32.lerp(pulse * .5F, 0xFF8CE9F4, 0xFFE7FFFF);
                    g.drawCenteredString(Minecraft.getInstance().font, CharaFont.text("MISS"), x, h - 31, color);
                }
            }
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
        return Math.max(CharaGenocideHud.shake(), Math.max(CharaCombatOverlay.shake(), CharaWorldSlashRenderer.shake()));
    }

    public static void slash(GuiGraphics graphics, float progress) {
        graphics.pose().pushPose();
        graphics.pose().translate(graphics.guiWidth() / 2F, graphics.guiHeight() / 2F, 0);
        float scale = Math.min(graphics.guiWidth(), graphics.guiHeight()) / 128F;
        graphics.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(-32));
        int frame = Math.clamp((int) (progress * CharaSprite.SLICE.frames), 0, CharaSprite.SLICE.frames - 1);
        graphics.setColor(1, .06F, .10F, 1);
        CharaSprite.SLICE.draw(graphics, frame, 0, 0, scale * 1.15F);
        graphics.setColor(1, 1, 1, Math.max(0, 1 - progress * 1.2F));
        CharaSprite.SLICE.draw(graphics, frame, 0, 0, scale * .82F);
        graphics.setColor(1, 1, 1, 1);
        graphics.pose().popPose();
    }
}
