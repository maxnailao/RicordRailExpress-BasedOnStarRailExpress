package org.agmas.noellesroles.game.roles.neutral.chara.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.platform.GlStateManager;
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
import org.joml.Matrix4f;

final class CharaWorldSlashRenderer {
    private record Blade(Slash line, long started) {
        float warnMs() { return Math.max(50F, (line.warnTicks() > 0 ? line.warnTicks() : 15) * 50F); }
    }
    private static final List<Blade> blades = new ArrayList<>();
    private static long shakeUntil;

    static void register() {
        ClientPlayNetworking.registerGlobalReceiver(Slash.ID, (line, context) -> {
            long now = Util.getMillis();
            if (line.burst()) {
                blades.removeIf(blade -> blade.line.impact() == line.impact() && blade.line.start().equals(line.start()));
                if (context.player().position().distanceToSqr(line.start()) < 18 * 18) shakeUntil = now + 310;
            }
            blades.add(new Blade(line, now));
        });
        WorldRenderEvents.AFTER_TRANSLUCENT.register(CharaWorldSlashRenderer::render);
    }

    static void clear() {
        blades.clear();
        shakeUntil = 0;
    }

    static float shake() { return Math.max(0, (shakeUntil - Util.getMillis()) / 360F); }

    private static void render(WorldRenderContext context) {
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
                if (burst) RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
                else RenderSystem.defaultBlendFunc();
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
                if (burst) {
                    float phase = Math.clamp(age / 360F, 0F, 1F);
                    double size = Math.pow(1 - phase, 2);
                    ribbon(output, matrix, start, end, side.scale(.56 * size), 0x68FF001C);
                    ribbon(output, matrix, start, end, side.scale(.28 * size), 0xE8FF0822);
                    ribbon(output, matrix, start, end, side.scale(.11 * size), 0xFFFFFFFF);
                    double radius = (.32 + .65 * Math.sin(Math.PI * phase)) * (1 - phase);
                    star(output, matrix, end, up, left, radius, 0xFFFFE2CE);
                    if (crossing) star(output, matrix, mid, up.add(left).normalize(), up.subtract(left).normalize(),
                            radius * .78, 0xFFFFFFFF);
                } else {
                    var edge = delta.cross(new Vec3(0, 1, 0));
                    if (edge.lengthSqr() < 1.0E-4) edge = side;
                    edge = edge.normalize();
                    float warnMs = blade.warnMs();
                    float t = Math.clamp(age / warnMs, 0F, 1F);
                    double gap = Math.pow(1 - t, 2);
                    int alpha = Math.round(0x40 + 0x78 * t);
                    int boundary = alpha << 24 | (age >= warnMs - 150F && (int) (age / 50) % 2 == 0 ? 0xFFD8DF : 0xBC001C);
                    for (int sign = -1; sign <= 1; sign += 2) {
                        var offset = edge.scale(sign * .62);
                        ribbon(output, matrix, start.add(offset), end.add(offset), side.scale(.011), boundary);
                        for (int strand = 0; strand < 4; strand++) {
                            var shift = side.scale(sign * (.18 + strand * .065) * gap);
                            int light = Math.round((1 - strand * .25F) * (72 + 144 * t));
                            int color = 0xA0FF0000 | light << 8 | (light + 24);
                            ribbon(output, matrix, start.add(shift), end.add(shift), side.scale(.007), color);
                        }
                    }
                    ribbon(output, matrix, start, end, side.scale(.048 + .022 * t), 0x70B00019);
                    int core = age >= warnMs - 140F ? 0xFFFFD8DF : 0xFFFF1830;
                    ribbon(output, matrix, start, end, side.scale(.016 + .010 * t), core);
                    double radius = .14 - .065 * t;
                    int glint = 0xFFFF0000 | Math.round(96 + 144 * t) * 0x101;
                    star(output, matrix, start, up, left, radius * .7, glint);
                    star(output, matrix, end, up, left, radius, glint);
                    if (crossing) star(output, matrix, mid, up, left, radius * 1.2, glint);
                }
            }
        }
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
