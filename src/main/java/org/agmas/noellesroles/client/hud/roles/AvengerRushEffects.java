package org.agmas.noellesroles.client.hud.roles;

import com.mojang.blaze3d.vertex.VertexConsumer;
import io.wifi.starrailexpress.client.SREClient;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.particles.DustColorTransitionOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.game.roles.innocence.avenger.AvengerPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import static org.agmas.noellesroles.game.roles.innocence.avenger.AvengerPlayerComponent.RUSH_DURATION_TICKS;

/** 复仇心切的火环、拖尾与屏幕边焰。仅在复仇者本机生成，避免暴露行踪。 */
final class AvengerRushEffects {
    private static final DustColorTransitionOptions EMBER = new DustColorTransitionOptions(
            new Vector3f(1, .54F, .07F), new Vector3f(.65F, .015F, .01F), .85F);

    private AvengerRushEffects() {}

    static void register() {
        ClientTickEvents.END_WORLD_TICK.register(level -> {
            Minecraft client = Minecraft.getInstance();
            int ticks = remaining(client);
            if (ticks > 0 && level == client.level) {
                particles(client.player, RUSH_DURATION_TICKS - ticks);
            }
        });
        // 职业文字 HUD 按 tick 缓存，边焰单独按帧插值，避免速度线跳动。
        HudRenderCallback.EVENT.register((graphics, delta) -> {
            Minecraft client = Minecraft.getInstance();
            if (client.options.hideGui || client.screen != null) return;
            int ticks = remaining(client);
            if (ticks <= 0) return;
            float scale = client.options.screenEffectScale().get().floatValue();
            if (scale <= 0) return;
            float age = RUSH_DURATION_TICKS - ticks + delta.getGameTimeDeltaPartialTick(false);
            render(graphics, age, scale, moving(client.player));
        });
    }

    private static int remaining(Minecraft client) {
        LocalPlayer player = client.player;
        if (player == null || !SREClient.isRole(ModRoles.AVENGER) || SREClient.gameComponent == null
                || !SREClient.gameComponent.isRunning() || !player.isAlive() || player.isSpectator()) return 0;
        return AvengerPlayerComponent.KEY.get(player).getRushDisplayTicks();
    }

    private static boolean moving(LocalPlayer player) {
        double dx = player.getX() - player.xo, dz = player.getZ() - player.zo;
        return dx * dx + dz * dz > .0025;
    }

    private static void particles(LocalPlayer player, int age) {
        var level = player.level();
        double x = player.getX(), y = player.getY() + .08, z = player.getZ();
        if (age == 1) {
            for (int i = 0; i < 32; i++) {
                float angle = i * Mth.TWO_PI / 32;
                double dx = Mth.cos(angle), dz = Mth.sin(angle);
                level.addParticle(ParticleTypes.FLAME, x + dx * .5, y, z + dz * .5,
                        dx * .13, i % 4 == 0 ? .12 : .035, dz * .13);
                level.addParticle(EMBER, x + dx * .85, y, z + dz * .85, 0, .08, 0);
            }
        }

        // 跑动时沿上一步留下两股余火，静止时收成脚边的双螺旋。
        boolean running = moving(player);
        if (!running && age % 2 != 0) return;
        double dx = player.getZ() - player.zo, dz = player.xo - player.getX();
        if (running) {
            double k = .3 / Math.sqrt(dx * dx + dz * dz);
            dx *= k;
            dz *= k;
        } else {
            dx = Mth.cos(age * .28F) * .34;
            dz = Mth.sin(age * .28F) * .34;
        }
        for (int side = -1; side <= 1; side += 2) {
            level.addParticle(ParticleTypes.SMALL_FLAME, player.xo + side * dx, y, player.zo + side * dz,
                    0, .025, 0);
            if (age % 2 == 0) {
                level.addParticle(EMBER, x + side * dx, y + .22, z + side * dz, 0, .045, 0);
            }
        }
    }

    private static void render(GuiGraphics g, float age, float scale, boolean running) {
        float burst = Math.max(0, 1 - age / 14);
        float urgent = Mth.clamp((age - (RUSH_DURATION_TICKS - 60)) / 60, 0, 1);
        // 最后三秒从每秒一拍连续加速至每秒两拍。
        float beat = .5F + .5F * Mth.cos(Mth.TWO_PI * (age / 20 + 1.5F * urgent * urgent));
        float heat = .34F + .54F * burst + .12F * beat + urgent * (.12F + .24F * beat);
        int w = g.guiWidth(), h = g.guiHeight();
        int glow = color(0xCB1806, heat * scale * .54F);
        g.fillGradient(0, 0, w, h / 8, glow, 0xB00808);
        g.fillGradient(0, h - h / 8, w, h, 0xB00808, glow);

        var pen = new Strokes(g.bufferSource().getBuffer(RenderType.gui()), g.pose().last().pose());
        for (int side = -1; side <= 1; side += 2) {
            float edge = side == 1 ? 0 : w;
            float reach = Math.min(w * .14F, h * .22F);
            pen.draw(edge, h * .5F, edge + side * reach, h * .5F, h, h,
                    color(0xF32505, heat * scale), 0x880010);
            for (int i = 0; i < 24; i++) {
                float seed = i * 4.71F + i * i * .37F + side;
                // 每组八束等距上升，三组速度错开，避免火舌同时堆在一个角落。
                float phase = (i / 24F + age * (.014F + i % 3 * .004F) + side * .05F + 1) % 1;
                float y = h * (1.14F - phase * 1.16F);
                float flicker = .76F + .32F * Mth.sin(seed + age * .32F);
                float size = reach * flicker * heat;
                float alpha = scale * heat * Mth.sin(phase * Mth.PI);
                float tip = edge + side * size;
                float rise = size * (1.2F + .6F * Mth.cos(seed));
                pen.draw(edge, y, tip, y - rise, size * .65F, 0,
                        color(0xFF4807, alpha * .78F), 0xFF1704);
                pen.draw(edge, y, tip - side * size * .45F, y - rise * .7F, size * .25F, 0,
                        color(0xFFAA28, alpha * .8F), 0xFF5407);
                float spark = tip + side * reach * (.3F + .23F * Mth.sin(seed + age * .13F));
                pen.draw(spark, y, spark + side * 1.5F, y - 2 - i % 5, 2.5F, .8F,
                        0xFF4706, color(0xFFDD76, alpha * 2));
            }
        }

        // 放射线从外围向外掠过，起手最强，移动时保留较短的线条。
        float intensity = Math.max(burst, running ? .24F + urgent * .18F : 0);
        if (intensity <= 0) return;
        for (int i = 0; i < 52; i++) {
            float angle = i * 2.4F;
            float dx = Mth.cos(angle), dy = Mth.sin(angle);
            float radius = .5F / Math.max(Math.abs(dx), Math.abs(dy));
            float phase = (i * .37F + age * (.12F + .02F * (i % 3))) % 1;
            float end = .81F + phase * .32F;
            float start = end - (.06F + intensity * (.1F + .03F * (i % 5)));
            float x = w * dx * radius, y = h * dy * radius;
            float alpha = scale * intensity * Mth.sin(phase * Mth.PI);
            pen.draw(w * .5F + x * start, h * .5F + y * start, w * .5F + x * end, h * .5F + y * end,
                    0, 1 + intensity * 2, 0xFF3805, color(i % 3 == 0 ? 0xFFF2AB : 0xFF7722, alpha));
        }
    }

    private static int color(int rgb, float opacity) {
        return rgb | (Math.round(255 * Math.min(1, opacity)) << 24);
    }

    /** 首尾宽度和颜色独立的渐变笔画，左右两侧共用一个 GUI 批次。 */
    private record Strokes(VertexConsumer buffer, Matrix4f matrix) {
        void draw(float x, float y, float u, float v, float from, float to, int a, int b) {
            float dx = u - x, dy = v - y;
            float k = .5F / Mth.sqrt(dx * dx + dy * dy);
            float nx = dy * k, ny = -dx * k;
            buffer.addVertex(matrix, x + nx * from, y + ny * from, 0).setColor(a);
            buffer.addVertex(matrix, x - nx * from, y - ny * from, 0).setColor(a);
            buffer.addVertex(matrix, u - nx * to, v - ny * to, 0).setColor(b);
            buffer.addVertex(matrix, u + nx * to, v + ny * to, 0).setColor(b);
        }
    }
}
