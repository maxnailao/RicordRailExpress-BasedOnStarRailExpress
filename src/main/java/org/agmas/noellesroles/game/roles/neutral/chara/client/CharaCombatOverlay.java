package org.agmas.noellesroles.game.roles.neutral.chara.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.Util;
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

    static void start(Scene next) {
        if (next != null && (scene == Scene.ERASE && age() < 5000
                || scene == Scene.REFUSE && age() < 2550 && next != Scene.ERASE)) return;
        scene = next;
        started = Util.getMillis();
        cue = 0;
        if (next == Scene.REFUSE) CharaClientArchive.sound(CharaSounds.HEART_CRACK);
        if (next == Scene.LOAD) CharaClientArchive.sound(CharaSounds.TIME_TEAR);
    }

    private static int age() { return (int) (Util.getMillis() - started); }

    static float shake() {
        if (scene == null) return 0;
        int elapsed = age();
        return switch (scene) {
            case ERASE -> impulse(elapsed - 700, 650);
            case REFUSE -> impulse(elapsed - 1650, 320);
            case BLOCK, MISS, SLASH -> impulse(elapsed, 240);
            default -> 0;
        };
    }

    private static float impulse(int elapsed, int duration) {
        return elapsed < 0 ? 0 : Math.max(0, 1 - (float) elapsed / duration);
    }

    static void tick() {
        if (scene == null) return;
        int elapsed = age();
        if (scene == Scene.REFUSE) {
            if (cue == 0 && elapsed >= 900) { cue++; CharaClientArchive.sound(CharaSounds.REVIVE_CHARGE); }
            if (cue == 1 && elapsed >= 1650) { cue++; CharaClientArchive.sound(CharaSounds.REVIVE_BURST); }
            if (cue == 2 && elapsed >= 2200) { cue++; CharaClientArchive.sound(CharaSounds.TIME_TEAR); }
        }
        if (elapsed >= switch (scene) {
            case ERASE -> 5000;
            case REFUSE -> 2550;
            case PEACE -> 3400;
            case LOAD -> 700;
            case BLOCK, MISS -> 850;
            default -> 1200;
        }) scene = null;
    }

    static void render(GuiGraphics graphics, Font font) {
        if (scene == null) return;
        int elapsed = age(), centerX = graphics.guiWidth() / 2, centerY = graphics.guiHeight() / 2;
        if (!CharaClientConfig.enabled()) {
            if (scene == Scene.BLOCK || scene == Scene.MISS || scene == Scene.ERASE)
                graphics.drawCenteredString(font, scene.name(), centerX, centerY + 22, 0xFFFF2838);
            else if (scene == Scene.REFUSE || scene == Scene.PEACE || scene == Scene.FALL)
                graphics.drawCenteredString(font, CharaClientArchive.text(scene.name().toLowerCase(java.util.Locale.ROOT)),
                        centerX, centerY + 24, -1);
            return;
        }
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        switch (scene) {
            case REFUSE -> refuse(graphics, font, elapsed, centerX, centerY);
            case LOAD -> impact(graphics, centerX, centerY, elapsed / 700F);
            case SLASH -> execute(graphics, elapsed, centerX, centerY);
            case MISS, BLOCK -> defend(graphics, elapsed, centerX, centerY);
            case MERCY, CUT -> mercy(graphics, elapsed, centerX, centerY);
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

    private static void refuse(GuiGraphics graphics, Font font, int elapsed, int centerX, int centerY) {
        int darkness = (int) (255 * Math.clamp((2550 - elapsed) / 350F, 0, 1));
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
                shard(graphics, index, centerX + radius * Math.cos(angle), centerY + radius * Math.sin(angle), angle);
            }
            String line = CharaClientArchive.text("refuse").getString();
            int count = Math.min(line.length(), (elapsed - 300) * line.length() / 580);
            graphics.drawString(font, line.substring(0, count), centerX - font.width(line) / 2,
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

    private static void shard(GuiGraphics graphics, int index, double posX, double posY, double angle) {
        graphics.pose().pushPose();
        graphics.pose().translate(posX, posY, 0);
        graphics.pose().mulPose(Axis.ZP.rotation((float) angle));
        HEART_SHARDS.draw(graphics, index, 0, 0, 1.6F);
        graphics.pose().popPose();
    }

    private static void execute(GuiGraphics graphics, int elapsed, int centerX, int centerY) {
        if (elapsed < 330) SLICE.draw(graphics, elapsed / 55, centerX, centerY, 1.6F);
        if (elapsed < 130) return;
        float time = (elapsed - 130) / 1000F;
        if (time < .18) HEART_BREAK.draw(graphics, 0, centerX, centerY + 14, 1.7F);
        else for (int index = 0; index < 4; index++) {
            float flight = time - .18F;
            shard(graphics, index, centerX + (index - 1.5) * flight * 122,
                    centerY + 14 + 420 * flight * flight - (index % 2 == 0 ? 230 : 145) * flight, flight * 16 + index);
        }
        graphics.setColor(1, .035F, .08F, Math.clamp((1200 - elapsed) / 230F, 0, 1));
        float scale = Math.min(.88F, graphics.guiWidth() / 340F);
        for (int index = 0; index < 9; index++) {
            float phase = Math.max(0, time - index * .018F);
            float jump = (float) (Math.abs(Math.sin(phase * 13)) * Math.exp(-phase * 4) * 37);
            DMG_NUM.draw(graphics, 9, centerX + (index - 4) * 32 * scale, centerY - 25 - jump, scale);
        }
    }

    private static void defend(GuiGraphics graphics, int elapsed, int centerX, int centerY) {
        flash(graphics, impulse(elapsed - 55, 130) + (elapsed < 55 ? 1 : 0));
        float time = Math.max(0, elapsed - 65) / 1000F;
        float scale = 1 + (float) (Math.sin(time * 28) * Math.exp(-time * 8) * .45);
        graphics.setColor(1, 1, 1, Math.clamp((850 - elapsed) / 210F, 0, 1));
        if (scene == Scene.BLOCK) {
            if (elapsed < 360) CharaEffects.slash(graphics, elapsed / 360F);
            BLOCK.draw(graphics, 0, centerX, centerY, scale);
        } else {
            HEART_BLUE.draw(graphics, 0, centerX - 89, centerY, 1.35F);
            SANS_BLUEEYE.draw(graphics, elapsed / 75 % 2, centerX + 84, centerY - 23, 1.45F);
            DMG_MISS.draw(graphics, 0, centerX, centerY, scale);
        }
    }

    private static void mercy(GuiGraphics graphics, int elapsed, int centerX, int centerY) {
        int frame = Math.clamp((elapsed - 340) / 65, 0, 10);
        float fall = Math.max(0, elapsed - 540) / 660F;
        graphics.setColor(1, 1, 1, 1 - Math.min(1, fall));
        (elapsed < 340 ? BTN_MERCY : BTN_MERCY_SHATTER).draw(graphics, frame, centerX, centerY + fall * fall * 80, 1.25F);
        if (elapsed >= 150 && elapsed < 450) CharaEffects.slash(graphics, (elapsed - 150) / 300F);
    }

    private static void erase(GuiGraphics graphics, int elapsed) {
        int width = graphics.guiWidth(), height = graphics.guiHeight();
        float length = (float) Math.hypot(width, height);
        float angle = (float) Math.atan2(height, width);
        float burst = impulse(elapsed - 700, 430);
        int size = elapsed < 700 ? 1 : (int) (burst * 27);
        for (int sign : new int[]{-1, 1}) {
            graphics.pose().pushPose();
            graphics.pose().translate(width / 2F, height / 2F, 0);
            graphics.pose().mulPose(Axis.ZP.rotation(angle * sign));
            int extent = (int) (length * .51 * Math.min(1, elapsed / 380F));
            graphics.fill(-extent, -size, extent, size, 0xFFFF001C);
            if (size > 1) graphics.fill(-extent, -size / 2, extent, size / 2, -1);
            graphics.pose().popPose();
        }
        if (elapsed < 700) return;
        flash(graphics, burst * burst);
        if (elapsed < 1100) CharaEffects.slash(graphics, (elapsed - 700) / 400F);
        flood(graphics, elapsed - 700);
    }

    static void flood(GuiGraphics graphics, int elapsed) {
        int width = graphics.guiWidth(), height = graphics.guiHeight();
        int step = Math.max(18, width / 26);
        int limit = Math.min(width + step, elapsed * width / 330);
        graphics.flush();
        RenderSystem.enableBlend();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, DMG_NUM.texture);
        var matrix = graphics.pose().last().pose();
        var buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        for (int top = -step; top < height; top += step) {
            int shift = Math.floorMod(elapsed / 5 + top * 7 / 11, step);
            for (int left = -step + shift; left < limit; left += step) {
                int color = 0xFFFF0010;
                buffer.addVertex(matrix, left, top, 0).setUv(.9F, 0).setColor(color);
                buffer.addVertex(matrix, left, top + step, 0).setUv(.9F, 1).setColor(color);
                buffer.addVertex(matrix, left + step, top + step, 0).setUv(1, 1).setColor(color);
                buffer.addVertex(matrix, left + step, top, 0).setUv(1, 0).setColor(color);
            }
        }
        BufferUploader.drawWithShader(buffer.buildOrThrow());
        RenderSystem.disableBlend();
    }
}
