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
        float warnMs() { return Math.max(50F, line.warnTicks() * 50F); }
    }
    private static final List<Blade> blades = new ArrayList<>();
    private static long shakeUntil;
    private static final Vector4f seam = new Vector4f();
    private static float split, warning;
    private static boolean framed, singleFrame;

    static float split() { return CharaClientConfig.full() ? split : 0; }
    static Vector4f seam() { return seam; }

    static void hud(GuiGraphics g) {
        if (!framed || !CharaClientConfig.full()) return;
        int w = g.guiWidth(), h = g.guiHeight();
        if (singleFrame) {
            int x = w / 2, y = h / 2;
            int radius = 8 + Math.round(Math.min(w, h) * .16F * (1 - warning));
            for (int sign = -1; sign <= 1; sign += 2) {
                for (int i = 0; i < 11; i++) {
                    int d = sign * (radius + i);
                    int half = i == 3 ? 2 : i == 2 || i == 4 ? 1 : 0;
                    int color = i < 3 || i == 10 ? 0xFFFFFFFF : 0xFFFFCF43;
                    if (i == 8) continue;
                    g.fill(x + d, y - half, x + d + 1, y + half + 1, color);
                    g.fill(x - half, y + d, x + half + 1, y + d + 1, color);
                }
            }
            return;
        }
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
            boolean single = line.erase() && line.count() == 1;
            Vec3 forward = new Vec3(context.camera().getLookVector());
            for (int index = 0; index < line.count(); index++) {
                var start = line.from(index).subtract(camera);
                var end = line.to(index).subtract(camera);
                var delta = end.subtract(start);
                if (delta.lengthSqr() < 1.0E-6) continue;
                boolean primary = line.erase() && index == 0;
                boolean near = start.lengthSqr() < 4;
                Vec3 aCore = start, bCore = end;
                // 沿准星看的直线会投影成一个点。仅展开近端视角的刃光，金尺仍标出真实命中边界。
                if (single && near && start.dot(forward) > .05 && end.dot(forward) > .05
                        && start.normalize().dot(end.normalize()) > .995) {
                    var diagonal = up.subtract(left).normalize();
                    aCore = start.subtract(diagonal.scale(start.length() * .20));
                    bCore = end.add(diagonal.scale(Math.min(.55, end.length() * .20)));
                }
                var side = bCore.cross(aCore);
                if (side.lengthSqr() < 1.0E-4) side = delta.cross(forward);
                if (side.lengthSqr() < 1.0E-4) side = left;
                side = side.normalize();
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
                    if (single) width *= .68F;
                    if (age < 75) width *= 1.12F;
                    cut(output, matrix, forward, aCore, bCore, side.scale(width * 1.35), 0xFA08030A);
                    cut(output, matrix, forward, aCore, bCore, side.scale(width * 1.15), 0xFFF5092D);
                    if (age < 185) cut(output, matrix, forward, aCore, bCore, side.scale(width * (single ? .72 : 1)), 0xFFFFFFFF);
                    if (CharaClientConfig.enabled() && age > 65) {
                        for (int i = 1; i < 22; i++) {
                            Vec3 pos = start.lerp(end, i / 22.0).add(side.scale((i % 2 == 0 ? 1 : -1)
                                    * (.05 + i * 7 % 9 * .05) * phase));
                            double d = size * (.025 + i % 4 * .019);
                            ribbon(output, matrix, pos.subtract(left.scale(d)), pos.add(left.scale(d)),
                                    up.scale(d), i % 4 == 0 ? 0xFFFFEFE6 : 0xFFE80831);
                        }
                    }
                    star(output, matrix, bCore, up, left, .42 * size * (single ? 1.15 : 1), -1);
                    if (primary && near && age < 110 && CharaClientConfig.full()) {
                        var view = new Matrix4f(context.projectionMatrix()).mul(matrix);
                        if (project(view, aCore, bCore, seam)) {
                            split = 1 - age / 110F;
                            if (single || !project(view, line.secondStart().subtract(camera),
                                    line.secondEnd().subtract(camera), secondSeam)) secondSeam.set(-2F);
                        }
                    }
                    continue;
                }
                float t = Math.min(1, age / blade.warnMs());
                boolean imminent = age >= blade.warnMs() - Math.min(130F, blade.warnMs() * .30F);
                if (near && primary && line.lv19()) {
                    warning = t;
                    framed = true;
                    singleFrame = single;
                }
                for (int sign = -1; sign <= 1; sign += 2) {
                    var offset = edge.scale(sign * CharaCombatTrace.SLASH_WIDTH);
                    var normal = delta.cross(start.add(offset));
                    normal = normal.lengthSqr() < 1.0E-6 ? side : normal.normalize();
                    for (int i = 0; i < 24; i++) {
                        var a = start.lerp(end, i / 24.0).add(offset);
                        var b = start.lerp(end, (i + (imminent ? .92 : .56)) / 24.0).add(offset);
                        ribbon(output, matrix, a, b, normal.scale(imminent ? .014 : .009),
                                imminent ? 0xFFFFEF39 : 0xC8FFCB29);
                    }
                    double travel = single ? (1 - t) * (1 - t) : 1 - t * t;
                    var p = aCore.lerp(bCore, .5 + sign * .47 * travel);
                    if (single) p = p.add(side.scale(sign * travel * Math.min(.42, p.length() * .12)));
                    double d = Math.min(.11, .028 * p.length());
                    if (single && imminent) d *= 1.25;
                    diamond(output, matrix, p, up.scale(d), left.scale(d), 0xFFFFE02C);
                    diamond(output, matrix, p, up.scale(d * .58), left.scale(d * .58), 0xFF18040B);
                }
                double tight = single ? .76 : 1;
                cut(output, matrix, forward, aCore, bCore, side.scale(tight * (imminent ? .048 : .029)), 0xE4090208);
                cut(output, matrix, forward, aCore, bCore, side.scale(tight * (imminent ? .025 : .013)), 0xFFFF1235);
                if (imminent) cut(output, matrix, forward, aCore, bCore, side.scale(.008), single ? -1 : 0xFFFFF5B0);
                if (primary && !single) {
                    // 裁剪后的两段长度可能不同，只在仍有交点时标记。
                    var other = line.secondEnd().subtract(line.secondStart());
                    var cross = delta.cross(other);
                    double denom = cross.lengthSqr();
                    if (denom < 1.0E-8) continue;
                    var gap = line.secondStart().subtract(line.start());
                    double u = gap.cross(other).dot(cross) / denom;
                    double v = gap.cross(delta).dot(cross) / denom;
                    if (u < 0 || u > 1 || v < 0 || v > 1) continue;
                    var mid = start.add(delta.scale(u));
                    double d = Math.min(.38, mid.length() * .048) * (1 - .56 * t);
                    diamond(output, matrix, mid, up.scale(d), left.scale(d), imminent ? -1 : 0xFFFFCC32);
                    diamond(output, matrix, mid, up.scale(d * .80), left.scale(d * .80), 0xFF560215);
                    var axis = up.add(left).scale(d * .34);
                    var across = up.subtract(left).scale(d * .34);
                    diamond(output, matrix, mid, axis, across.scale(.23), 0xFFFFDB56);
                    diamond(output, matrix, mid, across, axis.scale(.23), 0xFFFFDB56);
                }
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
