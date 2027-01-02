package org.agmas.noellesroles.game.roles.neutral.chara.client;

import io.wifi.starrailexpress.client.SREClient;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaMeta;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaSounds;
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
    public static boolean wantsPostShader() { return CharaAfterlife.erosion() > 0 || CharaWorldSlashRenderer.split() > 0 || CharaEraseChoiceScreen.cutPhase() > 0 || CharaGenocideHud.shaderStrength() > .001F || CharaGenocideHud.shaderInvert() > .005F; }
    private static final long SHADER_CLOCK_START = System.nanoTime();
    public static float shaderTime() { return (float) (((System.nanoTime() - SHADER_CLOCK_START) * 1.0e-9) % 86400.0); }
    public static float fadeStep() { return CharaWorldSlashRenderer.split() > 0 || CharaEraseChoiceScreen.cutPhase() > 0 ? 1 : CharaGenocideHud.fadeStep; }

    public static void configure(net.minecraft.client.renderer.PostPass pass, float visibility) {
        var effect = pass.getEffect();
        if (effect == null) return;
        effect.safeGetUniform("Erasure").set(CharaAfterlife.erosion() * visibility);
        effect.safeGetUniform("Strength").set(CharaGenocideHud.shaderStrength() * visibility);
        effect.safeGetUniform("Tier").set(CharaGenocideHud.shaderTier());
        effect.safeGetUniform("Proximity").set(CharaGenocideHud.shaderProximity());
        effect.safeGetUniform("Breath").set(CharaGenocideHud.shaderBreath());
        effect.safeGetUniform("InvertPulse").set(CharaGenocideHud.shaderInvert() * visibility);
        effect.safeGetUniform("Motion").set(CharaGenocideHud.shaderMotion());
        effect.safeGetUniform("Elapsed").set(shaderTime());
        effect.safeGetUniform("LastCut").set(CharaEraseChoiceScreen.cutPhase() * visibility);
        effect.safeGetUniform("KnifeImpact").set(CharaWorldEffectsRenderer.impact());
        effect.safeGetUniform("CutA").set(CharaWorldSlashRenderer.seam());
        effect.safeGetUniform("CutB").set(CharaWorldSlashRenderer.secondSeam());
        effect.safeGetUniform("CutPower").set(CharaWorldSlashRenderer.split() * visibility);
    }

    private static int brokenSlot = -1, brokenTicks, brokenShopTicks;
    private static long brokenAtMs, brokenHitShakeUntil, brokenRejectShakeUntil;

    static boolean shopSealed() { return brokenShopTicks > 0; }

    static boolean isLocalSlotBroken(int slot) {
        return slot >= 0 && slot == brokenSlot && brokenTicks > 0;
    }

    static void updateBroken(CompoundTag tag) {
        int slot = tag.getInt("brokenSlot");
        if (slot >= 0 && (slot != brokenSlot || brokenTicks == 0)) {
            brokenAtMs = Util.getMillis();
            brokenRejectShakeUntil = brokenAtMs + 160;
            if (tag.getBoolean("brokenShake")) brokenHitShakeUntil = brokenAtMs + 220;
        }
        brokenSlot = slot;
        brokenTicks = tag.getInt("brokenTicks");
        brokenShopTicks = tag.getInt("brokenShopTicks");
        if (slot < 0) brokenAtMs = brokenHitShakeUntil = brokenRejectShakeUntil = 0;
    }

    public static boolean rejectBrokenSlot(int slot) {
        if (!isLocalSlotBroken(slot)) return false;
        long now = Util.getMillis();
        if (now >= brokenRejectShakeUntil) CharaHud.playQuiet(CharaSounds.CUT_BUTTON);
        brokenRejectShakeUntil = now + 160;
        return true;
    }

    private static boolean active, blue;
    private static boolean missReady;

    public static boolean isGenocideOwner(java.util.UUID id) {
        return active && id != null && id.equals(CharaGenocideHud.owner());
    }

    static float localMovementSpeedMultiplier(net.minecraft.world.entity.player.Player player) {
        if (!active || player == null) return 1.0F;
        if (isGenocideOwner(player.getUUID())) return CharaMeta.GENOCIDE_SPEED_MULTIPLIER;
        if (player == Minecraft.getInstance().player && CharaGenocideHud.isLastJudgeLocal()) return 1.08F;
        return 1.0F;
    }

    static void tick() {
        CharaCombatOverlay.tick();
        CharaWorldEffectsRenderer.tick();
        if (active) {
            CharaGenocideHud.tick();
            CharaWorldCorruptionRenderer.tick();
        }
        if (!Minecraft.getInstance().isPaused()) {
            if (brokenTicks > 0 && --brokenTicks == 0) brokenSlot = -1;
            if (brokenShopTicks > 0) brokenShopTicks--;
        }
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
                brokenSlot = -1;
                brokenTicks = brokenShopTicks = 0;
                brokenAtMs = brokenHitShakeUntil = brokenRejectShakeUntil = 0;
                if (!CharaCombatOverlay.erasing()) CharaCombatOverlay.reset();
            }
            return;
        }
        if (scene == Scene.CUT) { brokenShopTicks = CharaMeta.SLOT_BREAK_SHOP_TICKS; return; }
        if (scene == Scene.FALL) { CharaHud.shatter(); }
        CharaCombatOverlay.start(scene);
    }

    static void render(GuiGraphics g, float partialTick) {
        CharaCombatOverlay.accents(g);
        CharaWorldSlashRenderer.hud(g);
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
            CharaGenocideHud.render(g, partialTick);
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
        } else if (CharaHud.inRound() && !CharaHud.isHuman() && SREClient.isInstinctEnabled()) {
            CharaGenocideHud.renderPreGenocideBeacons(g, partialTick);
        }
        if (brokenSlot >= 0 && !CharaHud.visible())
            renderBrokenSlot(g, brokenSlot, g.guiWidth() / 2 - 88 + brokenSlot * 20, g.guiHeight() - 19);
    }

    public static void renderSealedSlots(GuiGraphics graphics, net.minecraft.world.item.ItemStack stack,
                                         int left, int top, boolean shop) {
        if (!shop || !shopSealed()) return;
        graphics.pose().pushPose();
        graphics.pose().translate(left, top, 450);
        crack(graphics);
        drawSlotCountdown(graphics, brokenShopTicks, 0xFFFFCCCA);
        graphics.pose().popPose();
    }

    private static void drawSlotCountdown(GuiGraphics graphics, int ticks, int color) {
        var font = Minecraft.getInstance().font;
        var text = CharaFont.text(Integer.toString((ticks + 19) / 20));
        graphics.drawString(font, text, 16 - font.width(text), 8, color);
    }

    public static void renderBrokenSlot(GuiGraphics g, int slot, int left, int top) {
        if (!isLocalSlotBroken(slot)) return;
        long now = Util.getMillis();
        long age = now - brokenAtMs;
        int jitter = now < brokenRejectShakeUntil ? Math.round((float) Math.sin(now * .16) * 2) : 0;
        g.pose().pushPose();
        g.pose().translate(left + jitter, top, 470);
        g.fill(0, 0, 16, 16, 0xC246000A);
        g.renderOutline(-1, -1, 18, 18, (int) (185 + 70 * Math.cos(age * .014)) << 24 | 0xFF1935);
        crack(g);
        drawSlotCountdown(g, brokenTicks, -1);
        if (age < 650 && CharaClientConfig.full()) {
            float t = age / 650F;
            for (int i = 0; i < 10; i++) {
                int x = 8 + (int) (Math.cos(i * 2.4) * (6 + t * 18));
                int y = 8 + (int) (Math.sin(i * 2.4) * (6 + t * 12) - 40 * t + 28 * t * t);
                g.fill(x, y, x + 2, y + 2, (int) (255 * (1 - t)) << 24 | 0xFF3045);
            }
        }
        g.pose().popPose();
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
        float impact = Math.max(0, (brokenHitShakeUntil - Util.getMillis()) / 550F);
        return Math.max(impact, Math.max(CharaGenocideHud.shake(), Math.max(CharaCombatOverlay.shake(), CharaWorldSlashRenderer.shake())));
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
