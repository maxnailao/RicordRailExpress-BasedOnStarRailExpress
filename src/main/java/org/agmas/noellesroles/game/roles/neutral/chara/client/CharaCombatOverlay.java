package org.agmas.noellesroles.game.roles.neutral.chara.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaPackets.Scene;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaSounds;

import static org.agmas.noellesroles.game.roles.neutral.chara.client.CharaSprite.*;

final class CharaCombatOverlay {
    private static Scene scene;
    private static long started;
    private static int cue;
    private static SimpleSoundInstance eraseSound;

    private static void eraseCue(net.minecraft.sounds.SoundEvent event) {
        var sounds = Minecraft.getInstance().getSoundManager();
        if (eraseSound != null) sounds.stop(eraseSound);
        eraseSound = event == null ? null : SimpleSoundInstance.forUI(event, 1F);
        if (eraseSound != null) sounds.play(eraseSound);
    }

    static void start(Scene next) {
        if (next != null && (scene == Scene.ERASE && age() < 3200
                || scene == Scene.REFUSE && age() < 1550 && next != Scene.ERASE)) return;
        if (next == Scene.ERASE) eraseCue(CharaSounds.ERASE_SLASH);
        else if (eraseSound != null) eraseCue(null);
        scene = next;
        started = Util.getMillis();
        cue = 0;
        if (next == Scene.REFUSE) CharaClientArchive.sound(CharaSounds.HEART_CRACK);
        if (next == Scene.LOAD) CharaClientArchive.sound(CharaSounds.LOAD);
    }

    private static int age() { return (int) (Util.getMillis() - started); }

    static boolean erasing() { return scene == Scene.ERASE; }

    static float shake() {
        if (scene == null) return 0;
        int elapsed = age();
        return switch (scene) {
            case ERASE -> elapsed >= 650 && elapsed < 2450 ? .85F + ThreadLocalRandom.current().nextFloat() * .45F : 0;
            case REFUSE -> impulse(elapsed - 1000, 220);
            case REFUSE_LITE -> impulse(elapsed - 540, 160) * .45F;
            default -> 0;
        };
    }

    private static float impulse(int elapsed, int duration) {
        return elapsed < 0 ? 0 : Math.max(0, 1 - (float) elapsed / duration);
    }

    static void tick() {
        if (scene == null) return;
        int elapsed = age();
        if (scene == Scene.ERASE) {
            if (cue == 0 && elapsed >= 650) { cue++; eraseCue(CharaSounds.ERASE_BURST); }
            if (cue == 1 && elapsed >= 2450) { cue++; eraseCue(null); }
        }
        if (scene == Scene.REFUSE) {
            if (cue == 0 && elapsed >= 545) { cue++; CharaClientArchive.sound(CharaSounds.REVIVE_CHARGE); }
            else if (cue == 1 && elapsed >= 1000) { cue++; CharaClientArchive.sound(CharaSounds.REVIVE_BURST); }
            else if (cue == 2 && elapsed >= 1340) { cue++; CharaClientArchive.sound(CharaSounds.TIME_TEAR); }
        }
        if (scene == Scene.REFUSE_LITE) {
            if (cue == 0 && elapsed >= 540) {
                cue++;
                Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(CharaSounds.REVIVE_BURST, 1.15F, .38F));
            }
        }
        if (elapsed >= switch (scene) {
            case ERASE -> 3200;
            case REFUSE -> 1550;
            case REFUSE_LITE -> 850;
            case PEACE -> 3400;
            case LOAD -> 700;
            default -> 1200;
        }) scene = null;
    }

    static void render(GuiGraphics graphics, Font font) {
        if (scene == null) return;
        int elapsed = age(), centerX = graphics.guiWidth() / 2, centerY = graphics.guiHeight() / 2;
        if (!CharaClientConfig.enabled() && scene != Scene.ERASE) {
            if (scene == Scene.REFUSE || scene == Scene.PEACE || scene == Scene.FALL)
                graphics.drawCenteredString(font, CharaClientArchive.text(scene.name().toLowerCase(java.util.Locale.ROOT)),
                        centerX, centerY + 24, -1);
            return;
        }
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        switch (scene) {
            case REFUSE -> refuse(graphics, font, elapsed, centerX, centerY);
            case REFUSE_LITE -> refuseLite(graphics, elapsed, centerX, centerY);
            case LOAD -> impact(graphics, centerX, centerY, elapsed / 700F);
            case ERASE -> erase(graphics, elapsed);
            case FALL, PEACE -> {
                boolean peace = scene == Scene.PEACE;
                (peace ? HEART : HEART_BREAK).draw(graphics, 0, centerX, centerY, 2);
                graphics.drawCenteredString(font, CharaClientArchive.text(peace ? "peace" : "fall"), centerX,
                        centerY + 26, peace ? 0xFFFFE45C : 0xFFFF2030);
            }
        }
        graphics.setColor(1, 1, 1, 1);
        RenderSystem.disableBlend();
    }

    private static void flash(GuiGraphics graphics, float strength) {
        if (strength <= 0) return;
        int alpha = (int) ((CharaClientConfig.full() ? 255 : 58) * Math.min(1, strength));
        graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(), alpha << 24 | 0xFFFFFF);
    }

    /** 轻量高速版 NMD 碎心重组：居中半透明不铺黑底、不挡操作，用于实战残血保命与 PROTECT 挡死。 */
    private static void refuseLite(GuiGraphics graphics, int elapsed, int centerX, int centerY) {
        int anchorY = centerY - 12;
        if (elapsed < 140) {
            float jitter = CharaClientConfig.full() ? (float) Math.sin(elapsed * .24) * 3 : 0;
            graphics.setColor(1, 1, 1, .86F);
            (elapsed < 60 ? HEART : HEART_BREAK).draw(graphics, 0, centerX + jitter, anchorY, 1.5F);
        } else if (elapsed < 560) {
            float phase = (elapsed - 140) / 420F;
            double speed = Math.expm1(3.6 * phase) / Math.expm1(3.6);
            double radius = 34 * (1 - speed);
            graphics.setColor(1, 1, 1, .88F);
            for (int index = 0; index < 4; index++) {
                double angle = index * Math.PI / 2 + phase * Math.PI * 3.5;
                shard(graphics, index, centerX + radius * Math.cos(angle), anchorY + radius * Math.sin(angle), angle, 1.15F);
            }
        } else {
            float phase = Math.min(1, (elapsed - 560) / 290F);
            float fade = 1 - phase;
            graphics.setColor(1, 1, 1, fade * .55F);
            HEART.draw(graphics, 0, centerX, anchorY, 1.5F + 4.5F * phase);
            graphics.setColor(1, 1, 1, fade * .92F);
            HEART.draw(graphics, 0, centerX, anchorY, 1.5F);
        }
    }

    private static void refuse(GuiGraphics graphics, Font font, int elapsed, int centerX, int centerY) {
        elapsed = elapsed * 255 / 155;
        int darkness = (int) (0xB8 * Math.clamp((2550 - elapsed) / 350F, 0, 1));
        graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(), darkness << 24);
        if (elapsed < 300) {
            float jitter = CharaClientConfig.full() ? (float) Math.sin(elapsed * .16) * 4 : 0;
            (elapsed < 145 ? HEART : HEART_BREAK).draw(graphics, 0, centerX + jitter, centerY, 2);
        } else if (elapsed < 1650) {
            flash(graphics, impulse(elapsed - 300, 95));
            double progress = Math.max(0, elapsed - 900) / 750.0;
            double speed = Math.expm1(4 * progress) / Math.expm1(4);
            double radius = Math.min(58, centerY * .46) * (1 - speed);
            for (int index = 0; index < 4; index++) {
                double angle = index * Math.PI / 2 + (elapsed - 300) * .00054 + speed * Math.PI * 4;
                shard(graphics, index, centerX + radius * Math.cos(angle), centerY + radius * Math.sin(angle), angle, 1.6F);
            }
            String line = CharaClientArchive.text("refuse").getString();
            int count = Math.min(line.length(), (elapsed - 300) * line.length() / 580);
            graphics.drawString(font, CharaFont.text(line.substring(0, count)), centerX - font.width(CharaFont.text(line)) / 2,
                    centerY + Math.min(77, centerY - 14), -1, false);
        } else if (elapsed < 2200) {
            impact(graphics, centerX, centerY, (elapsed - 1650) / 550F);
        } else {
            float progress = Math.min(1, (elapsed - 2200) / 350F);
            float ease = progress * progress * (3 - 2 * progress);
            graphics.setColor(1, 1, 1, 1 - progress);
            HEART.draw(graphics, 0, centerX + (20 - centerX) * ease, centerY + (centerY - 24) * ease, 2 - ease);
        }
    }

    private static void impact(GuiGraphics graphics, int centerX, int centerY, float progress) {
        float fade = Math.max(0, 1 - progress);
        flash(graphics, fade * fade);
        graphics.setColor(1, 1, 1, fade);
        HEART.draw(graphics, 0, centerX, centerY, 2 + 10 * (1 - fade * fade));
        graphics.setColor(1, 1, 1, scene == Scene.LOAD ? Math.min(1, fade * 4) : 1);
        HEART.draw(graphics, 0, centerX, centerY, 2);
    }

    private static void shard(GuiGraphics graphics, int index, double posX, double posY, double angle, float scale) {
        graphics.pose().pushPose();
        graphics.pose().translate(posX, posY, 0);
        graphics.pose().mulPose(Axis.ZP.rotation((float) angle));
        HEART_SHARDS.draw(graphics, index, 0, 0, scale);
        graphics.pose().popPose();
    }

    /** 还原 UT 原版抹除：居中弧形红斩 -> 整屏整齐纯红 9 矩阵整体高频剧震 -> 纯黑静默。 */
    private static void erase(GuiGraphics graphics, int elapsed) {
        int width = graphics.guiWidth(), height = graphics.guiHeight();
        graphics.fill(0, 0, width, height, 0xFF000000);
        if (elapsed >= 2450) return;
        if (elapsed < 650) {
            float swing = Math.clamp(elapsed / 560F, 0, 1);
            CharaEffects.slash(graphics, swing);
            if (elapsed > 535 && CharaClientConfig.full()) flash(graphics, (elapsed - 535) / 115F);
            return;
        }
        boolean shake = CharaClientConfig.full() && !io.wifi.starrailexpress.SREClientConfig.instance().disableScreenShake;
        var random = ThreadLocalRandom.current();
        int cellW = Math.max(18, width / 18);
        int cellH = Math.max(20, Math.round(cellW * ((float) DMG_NUM.height / DMG_NUM.width)));
        int jitterX = shake ? random.nextInt(-cellW / 2, cellW / 2 + 1) : 0;
        int jitterY = shake ? random.nextInt(-cellH / 2, cellH / 2 + 1) : 0;
        int cols = width / cellW + 4;
        int rows = height / cellH + 4;
        int originX = -cellW * 2 + jitterX;
        int originY = -cellH * 2 + jitterY;
        graphics.flush();
        RenderSystem.enableBlend();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, DMG_NUM.texture);
        var matrix = graphics.pose().last().pose();
        var buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        int color = 0xFFFF0019;
        for (int row = 0; row < rows; row++) {
            int top = originY + row * cellH;
            int bottom = top + cellH - 2;
            for (int col = 0; col < cols; col++) {
                int left = originX + col * cellW;
                int right = left + cellW - 2;
                buffer.addVertex(matrix, left, top, 0).setUv(.9F, 0).setColor(color);
                buffer.addVertex(matrix, left, bottom, 0).setUv(.9F, 1).setColor(color);
                buffer.addVertex(matrix, right, bottom, 0).setUv(1, 1).setColor(color);
                buffer.addVertex(matrix, right, top, 0).setUv(1, 0).setColor(color);
            }
        }
        BufferUploader.drawWithShader(buffer.buildOrThrow());
    }
}
