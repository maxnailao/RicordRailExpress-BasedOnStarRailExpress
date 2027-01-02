package org.agmas.noellesroles.game.roles.neutral.chara.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaPackets.Scene;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaSounds;

import static org.agmas.noellesroles.game.roles.neutral.chara.client.CharaSprite.*;

public final class CharaCombatOverlay {
    private static Scene scene;
    private static long started;
    private static int cue;
    private static CharaEraseTheater preview;

    static void previewErase() {
        start(Scene.ERASE);
        preview = new CharaEraseTheater();
    }

    static void reset() {
        start(null);
    }

    static void start(Scene next) {
        if (next != null && (scene == Scene.ERASE
                || scene == Scene.REFUSE && age() < 1550 && next != Scene.ERASE)) return;
        if (preview != null) preview.close();
        preview = null;
        scene = next;
        started = Util.getMillis();
        cue = 0;
        if (next == Scene.REFUSE) CharaClientArchive.sound(CharaSounds.HEART_CRACK);
        if (next == Scene.LOAD) CharaClientArchive.sound(CharaSounds.LOAD);
    }

    private static int age() { return (int) (Util.getMillis() - started); }

    static boolean refusing() { return scene == Scene.REFUSE && CharaClientConfig.enabled(); }

    static boolean erasing() { return scene == Scene.ERASE; }

    static float shake() {
        if (scene == null) return 0;
        int elapsed = age();
        return switch (scene) {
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
        if (preview != null) preview.advance(Math.max(0, elapsed/1000F - preview.time()));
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
            case ERASE -> 2400;
            case FALL -> 750;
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
            case ERASE -> { if (preview != null) preview.erase(graphics); }
            case FALL -> fall(graphics, elapsed);
            case PEACE -> {
                HEART.draw(graphics, 0, centerX, centerY, 2);
                graphics.drawCenteredString(font, CharaClientArchive.text("peace"), centerX, centerY + 26, 0xFFFFE45C);
            }
        }
        graphics.setColor(1, 1, 1, 1);
        RenderSystem.disableBlend();
    }

    static void line(GuiGraphics g, float x, float y, float endX, float endY, int width, int color) {
        float dx = endX - x, dy = endY - y;
        int length = (int)Math.hypot(dx, dy);
        if (length == 0) return;
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().mulPose(Axis.ZP.rotation((float)Math.atan2(dy, dx)));
        g.fill(0, -width / 2, length, width - width / 2, color);
        g.pose().popPose();
    }

    private static void fall(GuiGraphics g, int age) {
        int w = g.guiWidth(), h = g.guiHeight();
        float scale = Math.min(io.wifi.starrailexpress.client.hud.TrainBottomHudLayout.visibleBarCount() > 0 ? .85F : 1F,
                (w - 8) / 244F);
        int x = w / 2 + Math.round(94.5F * scale), y = h - Math.round(13.5F * scale);
        if (age < 175) {
            int a = (int)(255 * (1 - age / 175F));
            line(g, x + 38, y - 44, x - 21, y + 24, 7, a << 24 | 0xEB002A);
            line(g, x + 38, y - 44, x - 21, y + 24, 3, a << 24 | 0xFFFFFF);
            HEART_BREAK.draw(g, 0, x, y - 6, .85F);
            return;
        }
        float t = Math.min(1, (age - 175) / 530F);
        long now = Util.getMillis();
        float tx = CharaBladeTrace.tipX(w, now), ty = CharaBladeTrace.tipY(h, now);
        float bend = 4 * t * (1 - t);
        for (int i = 0; i < 4; i++) {
            float u = t * t;
            shard(g, i, x + (tx - x) * u + (i - 1.5) * 22 * bend,
                    y - 6 + (ty - y) * u - (22 + i * 12) * bend,
                    (i + 3) * Math.PI * t, .83F * (1 - t * t));
        }
    }

    static void accents(GuiGraphics g) {
        if (!CharaClientConfig.enabled()) return;
        long now = Util.getMillis();
        long block = CharaKnifeAnim.blockAge(now), ascend = CharaKnifeAnim.ascendAge(now);
        int w = g.guiWidth(), h = g.guiHeight();
        if (block < 180 && CharaClientConfig.full()) {
            int shade = CharaEffects.isGenocideActive() ? 123 : 51;
            g.fill(0, 0, w, h, (int)(shade * (1 - block / 180F)) << 24);
        }
        long harvest = CharaBladeTrace.harvestAge(now);
        if (harvest >= 130 && harvest < 945 && CharaHud.visible()) {
            float scale = CharaHud.hotbarScale(w);
            float tx = w * .5F - 84 * scale, ty = h - 53 * scale;
            float sx = CharaBladeTrace.originX * w, sy = CharaBladeTrace.originY * h;
            boolean knife = CharaBladeTrace.hasTip(now);
            for (int i = 0; i < 4; i++) {
                float t = Math.clamp((harvest - 130 - 24 * i) / 735F, 0F, 1F);
                float u = t * t * (3 - 2 * t);
                float arc = (float)Math.sin(Math.PI * u);
                float x = sx + (tx - sx) * u, y = sy + (ty - sy) * u;
                if (knife) {
                    float pull = arc * arc;
                    x += (CharaBladeTrace.tipX(w, now) - x) * pull;
                    y += (CharaBladeTrace.tipY(h, now) - y) * pull;
                }
                float bend = knife ? (float)Math.sin(u * Math.PI * 2) : arc;
                shard(g, i, x + (i - 1.5F) * 12 * bend, y - (9 + i * 6) * Math.abs(bend),
                        u * 5, .76F * (1 - u * u));
            }
        }
        if (ascend >= 890 || !CharaClientConfig.full()) return;
        float t = ascend / 890F;
        int r = Math.round((1 - Math.min(1, t * 1.7F)) * Math.max(w, h) * .52F + 30);
        int a = Math.min(255, Math.round(880 * (1 - t)));
        int x = w / 2, y = h / 2;
        if (t < .58F) {
            g.renderOutline(x - r, y - r, r * 2, r * 2, 0xEEFFFFFF);
            g.renderOutline(x - r - 1, y - r - 1, r * 2 + 2, r * 2 + 2, 0xD7000000);
        } else CharaWorldSlashRenderer.brackets(g, x, y, r + (int)((t - .58F) * 85), 9, a << 24 | 0xFFFFFF);
        if (t > .24F && t < .71F) HEART.draw(g, 0, x, y, .8F + .21F * (float)Math.sin(t * 19));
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
            double progress = Math.max(0, elapsed - 1030) / 620.0;
            double speed = Math.expm1(4 * progress) / Math.expm1(4);
            double spread = 1 - Math.pow(Math.max(0, 1 - (elapsed - 300) / 435.0), 3);
            double radius = Math.min(58, centerY * .46) * spread * (1 - speed);
            for (int index = 0; index < 4; index++) {
                double angle = index * Math.PI / 2 + spread * .79 - speed * .79;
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
            float scale = CharaHud.hotbarScale(graphics.guiWidth());
            HEART.draw(graphics, 0, centerX - 22.5F * scale * ease,
                    centerY + (graphics.guiHeight() - 54 * scale - centerY) * ease, 2 - ease);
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
}
