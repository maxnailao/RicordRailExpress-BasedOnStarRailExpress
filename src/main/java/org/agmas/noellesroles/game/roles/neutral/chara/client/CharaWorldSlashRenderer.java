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
    private record Blade(Slash line, long started) {}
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
        blades.removeIf(blade -> now - blade.started >= (blade.line.burst() ? 350 : 700));
        if (blades.isEmpty()) return;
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
        var matrix = context.matrixStack().last().pose();
        for (var blade : blades) {
            var line = blade.line;
            if (line.burst() != burst) continue;
            float age = now - blade.started;
            for (int index = 0; index < line.count(); index++) {
                var start = line.from(index).subtract(camera);
                var end = line.to(index).subtract(camera);
                var side = end.subtract(start).cross(start).normalize();
                if (side.lengthSqr() < .01) side = new Vec3(context.camera().getLeftVector());
                if (line.burst()) {
                    double size = Math.pow(1 - age / 350, 2);
                    ribbon(output, matrix, start, end, side.scale(.82 * size), 0x60FF001B);
                    ribbon(output, matrix, start, end, side.scale(.46 * size), 0xE0FF0013);
                    ribbon(output, matrix, start, end, side.scale(.22 * size), -1);
                    double phase = age / 350;
                    double radius = (.22 + .65 * Math.sin(Math.PI * phase)) * (1 - phase);
                    var vertical = new Vec3(context.camera().getUpVector());
                    var horizontal = new Vec3(context.camera().getLeftVector());
                    for (int ray = 0; ray < 4; ray++) {
                        double angle = ray * Math.PI / 4;
                        var axis = vertical.scale(Math.cos(angle)).add(horizontal.scale(Math.sin(angle)));
                        var span = axis.scale(radius * (ray % 2 == 0 ? 1 : .62));
                        var normal = horizontal.scale(Math.cos(angle)).subtract(vertical.scale(Math.sin(angle)));
                        ribbon(output, matrix, end.subtract(span), end.add(span), normal.scale(.065 * radius), 0xE5FF0025);
                        ribbon(output, matrix, end.subtract(span.scale(.7)), end.add(span.scale(.7)), normal.scale(.022 * radius), 0xFFFFE2CE);
                    }
                } else {
                    double pulse = .09 + .035 * Math.sin(age * .04) + age / 10000;
                    var rail = end.subtract(start).cross(new Vec3(0, 1, 0)).normalize().scale(.75);
                    ribbon(output, matrix, start, end, rail, 0x32FF0020);
                    for (int sign = -1; sign <= 1; sign += 2) {
                        var offset = rail.scale(sign);
                        ribbon(output, matrix, start.add(offset), end.add(offset), side.scale(.026), 0xEFFF2240);
                    }
                    ribbon(output, matrix, start, end, side.scale(.11), 0x6AFA0016);
                    ribbon(output, matrix, start, end, side.scale(.033), 0xFFFF333B);
                    var up = new Vec3(context.camera().getUpVector()).scale(pulse);
                    var right = new Vec3(context.camera().getLeftVector()).scale(pulse);
                    for (int i = 0; i <= 6; i++) {
                        var point = start.lerp(end, i / 6.0);
                        int color = (i + (int) (age / 100)) % 2 == 0 ? 0xFFFFD1BE : 0xFFFF1829;
                        ribbon(output, matrix, point.subtract(up), point.add(up), right.scale(.22), color);
                        ribbon(output, matrix, point.subtract(right), point.add(right), up.scale(.22), color);
                    }
                }
            }
        }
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
