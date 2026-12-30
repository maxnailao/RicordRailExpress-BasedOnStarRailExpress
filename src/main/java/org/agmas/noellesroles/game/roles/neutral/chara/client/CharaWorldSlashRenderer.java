package org.agmas.noellesroles.game.roles.neutral.chara.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import org.joml.Vector4f;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.Util;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaPackets.Slash;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaCombatTrace;
import org.joml.Matrix4f;

final class CharaWorldSlashRenderer {
    private record Blade(Slash line, long started) {
        float warnMs() { return Math.max(50F, (line.warnTicks() > 0 ? line.warnTicks() : 15) * 50F); }
    }
    private static final List<Blade> blades = new ArrayList<>();
    private static long shakeUntil;
    private static final Vector4f seam = new Vector4f();
    private static float split, warning;
    private static boolean framed;

    static float split() { return CharaClientConfig.full() ? split : 0; }
    static Vector4f seam() { return seam; }

    static void hud(GuiGraphics g) {
        if (!framed || !CharaClientConfig.full()) return;
        int w = g.guiWidth(), h = g.guiHeight();
        int r = Math.round(Math.min(w, h) * (.32F - .09F * warning));
        brackets(g, w / 2, h / 2, r, Math.max(5, r / 4),
                warning >= .8F ? 0xFFFFE54B : 0xC0FFFFFF);
    }

    static void brackets(GuiGraphics g, int x, int y, int r, int size, int color) {
        for (int i = 0; i < 4; i++) {
            int dx = (i & 1) == 0 ? -1 : 1, dy = (i & 2) == 0 ? -1 : 1;
            int u = x + r * dx, v = y + r * dy;
            g.fill(u, v, u - dx * size, v - dy * 2, color);
            g.fill(u, v, u - dx * 2, v - dy * size, color);
        }
    }

    static void register() {
        ClientPlayNetworking.registerGlobalReceiver(Slash.ID, (line, context) -> add(line, context.player().position()));
        WorldRenderEvents.AFTER_TRANSLUCENT.register(CharaWorldSlashRenderer::render);
    }

    static void add(Slash line, Vec3 viewer) {
        long now = Util.getMillis();
        if (line.burst()) {
            blades.removeIf(blade -> blade.line.impact() == line.impact() && blade.line.start().equals(line.start()));
            if (CharaClientConfig.full() && viewer.distanceToSqr(line.start()) < 18 * 18) shakeUntil = now + 145;
        }
        blades.add(new Blade(line, now));
    }

    static void clear() {
        blades.clear();
        shakeUntil = 0;
        split = warning = 0;
        framed = false;
    }

    static float shake() { return Math.max(0, (shakeUntil - Util.getMillis()) / 360F); }

    private static void render(WorldRenderContext context) {
        split = warning = 0;
        framed = false;
        if (blades.isEmpty() || context.matrixStack() == null) return;
        long now = Util.getMillis();
        blades.removeIf(blade -> now - blade.started >= (blade.line.burst() ? 360 : blade.warnMs()));
        if (blades.isEmpty()) return;
        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        RenderSystem.enableDepthTest();
        try {
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            for (boolean burst : new boolean[]{false, true}) {
                var output = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
                emit(context, output, now, burst);
                var mesh = output.build();
                if (mesh != null) BufferUploader.drawWithShader(mesh);
            }
        } finally {
            RenderSystem.defaultBlendFunc();
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
        }
    }

    private static void emit(WorldRenderContext context, VertexConsumer output, long now, boolean burst) {
        var camera = context.camera().getPosition();
        var up = new Vec3(context.camera().getUpVector());
        var left = new Vec3(context.camera().getLeftVector());
        var matrix = context.matrixStack().last().pose();
        for (var blade : blades) {
            var line = blade.line;
            if (line.burst() != burst) continue;
            float age = now - blade.started;
            Vec3 forward = new Vec3(context.camera().getLookVector());
            for (int index = 0; index < line.count(); index++) {
                var start = line.from(index).subtract(camera);
                var end = line.to(index).subtract(camera);
                var delta = end.subtract(start);
                if (delta.lengthSqr() < 1.0E-6) continue;
                var mid = start.lerp(end, .5);
                var side = delta.cross(mid);
                if (side.lengthSqr() < 1.0E-4) side = delta.cross(new Vec3(context.camera().getLookVector()));
                if (side.lengthSqr() < 1.0E-4) side = left;
                side = side.normalize();
                boolean crossing = line.count() > 1 && index == 0;
                boolean near = start.lengthSqr() < 4;
                Vec3 edge = delta.cross(new Vec3(0, 1, 0));
                edge = edge.lengthSqr() < 1.0E-4 ? side : edge.normalize();
                if (burst) {
                    if (age < 90) {
                        var edgeOffset = edge.scale(CharaCombatTrace.SLASH_WIDTH);
                        var stroke = side.scale(.018 * (1 - age / 90F));
                        ribbon(output, matrix, start.add(edgeOffset), end.add(edgeOffset), stroke, 0xB0FF3944);
                        ribbon(output, matrix, start.subtract(edgeOffset), end.subtract(edgeOffset), stroke, 0xB0FF3944);
                    }
                    float phase = Math.min(1, age / 360F);
                    float size = (1 - phase) * (1 - phase);
                    float width = (CharaClientConfig.enabled() ? .235F : .08F) * size;
                    if (age < 75) width *= 1.12F;
                    cut(output, matrix, forward, start, end, side.scale(width * 1.35), 0xFA08030A);
                    cut(output, matrix, forward, start, end, side.scale(width * 1.15), 0xFFF5092D);
                    if (age < 185) cut(output, matrix, forward, start, end, side.scale(width), 0xFFFFFFFF);
                    if (CharaClientConfig.enabled() && age > 65) {
                        for (int i = 1; i < 22; i++) {
                            Vec3 pos = start.lerp(end, i / 22.0).add(side.scale((i % 2 == 0 ? 1 : -1)
                                    * (.05 + i * 7 % 9 * .05) * phase));
                            double d = size * (.025 + i % 4 * .019);
                            ribbon(output, matrix, pos.subtract(left.scale(d)), pos.add(left.scale(d)),
                                    up.scale(d), i % 4 == 0 ? 0xFFFFEFE6 : 0xFFE80831);
                        }
                    }
                    star(output, matrix, end, up, left, .42 * size, -1);
                    if (crossing && near && age < 110 && CharaClientConfig.full()) {
                        // 只扭曲施法者眼前的图像。两条缝均使用经过墙面裁剪的真实端点。
                        var view = new Matrix4f(context.projectionMatrix()).mul(matrix);
                        if (project(view, start, end, seam)) {
                            split = 1 - age / 110F;
                            var other = new Vector4f();
                            if (project(view, line.secondStart().subtract(camera), line.secondEnd().subtract(camera), other))
                                secondSeam.set(other);
                            else secondSeam.set(seam);
                        }
                    }
                    continue;
                }
                float t = Math.min(1, age / blade.warnMs());
                boolean imminent = age >= blade.warnMs() - 150;
                if (near && crossing && line.warnTicks() == 13) {
                    warning = t;
                    framed = true;
                }
                for (int sign = -1; sign <= 1; sign += 2) {
                    var offset = edge.scale(sign * CharaCombatTrace.SLASH_WIDTH);
                    for (int i = 0; i < 24; i++) {
                        var a = start.lerp(end, i / 24.0).add(offset);
                        var b = start.lerp(end, (i + (imminent ? .92 : .56)) / 24.0).add(offset);
                        ribbon(output, matrix, a, b, side.scale(imminent ? .014 : .009),
                                imminent ? 0xFFFFEF39 : 0xC8FFCB29);
                    }
                    var p = start.lerp(end, .5 + sign * .47 * (1 - t * t));
                    double d = Math.min(.11, .028 * p.length());
                    diamond(output, matrix, p, up.scale(d), left.scale(d), 0xFFFFE02C);
                    diamond(output, matrix, p, up.scale(d * .58), left.scale(d * .58), 0xFF18040B);
                }
                cut(output, matrix, forward, start, end, side.scale(imminent ? .048 : .029), 0xE4090208);
                cut(output, matrix, forward, start, end, side.scale(imminent ? .025 : .013), 0xFFFF1235);
                if (imminent) cut(output, matrix, forward, start, end, side.scale(.008), 0xFFFFF5B0);
            }
        }
    }

    private static final Vector4f secondSeam = new Vector4f();
    static Vector4f secondSeam() { return secondSeam; }

    private static boolean project(Matrix4f view, Vec3 a, Vec3 b, Vector4f out) {
        var p = view.transform(new Vector4f((float)a.x, (float)a.y, (float)a.z, 1));
        var q = view.transform(new Vector4f((float)b.x, (float)b.y, (float)b.z, 1));
        if (p.w < .05F || q.w < .05F) return false;
        out.set(p.x / p.w, p.y / p.w, q.x / q.w, q.y / q.w).mul(.5F).add(.5F, .5F, .5F, .5F);
        return true;
    }

    private static void star(VertexConsumer output, Matrix4f matrix, Vec3 center, Vec3 up, Vec3 left,
                             double radius, int color) {
        diamond(output, matrix, center, up.scale(radius), left.scale(radius * .12), color);
        diamond(output, matrix, center, left.scale(radius * .8), up.scale(radius * .12), color);
    }

    private static void diamond(VertexConsumer output, Matrix4f matrix, Vec3 center, Vec3 axis, Vec3 width, int color) {
        vertex(output, matrix, center.subtract(axis), color);
        vertex(output, matrix, center.add(width), color);
        vertex(output, matrix, center.add(axis), color);
        vertex(output, matrix, center.subtract(width), color);
    }

    // 近端距相机不到一格，固定世界宽度会让白线在屏幕两侧展开成三角形。
    private static void cut(VertexConsumer output, Matrix4f matrix, Vec3 forward, Vec3 a, Vec3 b, Vec3 normal, int color) {
        var na = normal.scale(Math.clamp(a.dot(forward) / 5, .025, 1.45));
        var nb = normal.scale(Math.clamp(b.dot(forward) / 5, .025, 1.45));
        vertex(output, matrix, a.subtract(na), color);
        vertex(output, matrix, a.add(na), color);
        vertex(output, matrix, b.add(nb), color);
        vertex(output, matrix, b.subtract(nb), color);
    }

    private static void ribbon(VertexConsumer output, Matrix4f matrix, Vec3 start, Vec3 end, Vec3 normal, int color) {
        vertex(output, matrix, start.subtract(normal), color);
        vertex(output, matrix, end.subtract(normal), color);
        vertex(output, matrix, end.add(normal), color);
        vertex(output, matrix, start.add(normal), color);
    }

    private static void vertex(VertexConsumer output, Matrix4f matrix, Vec3 pos, int color) {
        output.addVertex(matrix, (float) pos.x, (float) pos.y, (float) pos.z).setColor(color);
    }
}
