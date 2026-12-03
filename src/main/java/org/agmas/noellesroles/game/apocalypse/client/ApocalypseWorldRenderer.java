package org.agmas.noellesroles.game.apocalypse.client;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import io.wifi.starrailexpress.client.SREClient;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class ApocalypseWorldRenderer {
    enum Kind { AWAKENING, SLASH, PULSE, DEVOUR, DIGEST, REAP, RAGE }

    private static final int WHITE = 0xFFF7FDFF;
    private static final int GOLD = 0xFFFFCC68;
    private static final int VOID = 0xFF482078;
    private static final int SEGMENTS = 40;

    // Reuse lightning's additive blend and keep depth testing without writing depth into other translucent effects.
    private static final RenderType GLOW = RenderType.create("apocalypse_glow", DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS, 16_384, false, false, RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.RENDERTYPE_LIGHTNING_SHADER)
                    .setTransparencyState(RenderStateShard.LIGHTNING_TRANSPARENCY)
                    .setOutputState(RenderStateShard.WEATHER_TARGET)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .setCullState(RenderStateShard.NO_CULL)
                    .createCompositeState(false));

    // AFTER_TRANSLUCENT runs after the shared world consumers have been flushed.
    private static final MultiBufferSource.BufferSource BUFFER = MultiBufferSource.immediate(new ByteBufferBuilder(16_384));

    private static final List<Effect> effects = new ArrayList<>();
    private static final Map<Vec3, Zone> mists = new HashMap<>();
    private static final Map<Integer, Zone> famineAuras = new HashMap<>();
    private static ClientLevel world;

    private ApocalypseWorldRenderer() { }

    static void register() {
        WorldRenderEvents.AFTER_TRANSLUCENT.register(ApocalypseWorldRenderer::render);
    }

    static void useLevel(ClientLevel level) {
        if (world == level) return;
        effects.clear();
        mists.clear();
        famineAuras.clear();
        world = level;
    }

    static void tick(ClientLevel level) {
        long time = level.getGameTime();
        effects.removeIf(effect -> time >= effect.start() + effect.duration());
        mists.values().removeIf(zone -> time >= zone.until());
        famineAuras.values().removeIf(zone -> time >= zone.until());
    }

    static void add(ClientLevel level, Kind kind, Vec3 origin, int duration,
                    int knight, float angleOrRadius, int entityId, Vec3 target) {
        useLevel(level);
        effects.add(new Effect(kind, origin, level.getGameTime(), Math.max(1, duration),
                knight, angleOrRadius, entityId, target));
    }

    static void mist(ClientLevel level, Vec3 origin, int duration, float radius) {
        useLevel(level);
        if (duration > 0) mists.put(origin, new Zone(level.getGameTime() + duration, radius));
        else mists.remove(origin);
    }

    static void famineAura(ClientLevel level, int entityId, int duration, float radius) {
        useLevel(level);
        if (duration > 0) famineAuras.put(entityId, new Zone(level.getGameTime() + duration, radius));
        else famineAuras.remove(entityId);
    }

    private static void render(WorldRenderContext context) {
        if (world == null || world != context.world() || context.matrixStack() == null
                || SREClient.gameComponent == null || !SREClient.gameComponent.isRunning()
                || effects.isEmpty() && mists.isEmpty() && famineAuras.isEmpty()) return;
        Vec3 camera = context.camera().getPosition();
        PoseStack matrices = context.matrixStack();
        float partial = context.tickCounter().getGameTimeDeltaPartialTick(false);
        long ticks = world.getGameTime();
        float rotation = (ticks % 4800 + partial) * (Mth.TWO_PI / 120F);
        var vertices = BUFFER.getBuffer(GLOW);
        var mesh = new Mesh(matrices.last(), vertices);
        for (Effect effect : effects) {
            float age = ticks - effect.start() + partial;
            if (age < 0 || age >= effect.duration()) continue;
            Vec3 origin = effect.kind() == Kind.RAGE ? follow(effect.entityId(), partial, effect.origin()) : effect.origin();
            if (origin.distanceToSqr(camera) > 88 * 88) continue;
            matrices.pushPose();
            try {
                moveToCamera(matrices, origin, camera);
                mesh.pose = matrices.last();
                float life = age / effect.duration();
                int color = theme(effect.knight());
                switch (effect.kind()) {
                    case AWAKENING -> awakening(mesh, effect.knight(), color, age, life);
                    case SLASH -> slash(mesh, effect, color, life);
                    case PULSE -> pulse(mesh, effect.angleOrRadius(), color, life);
                    case DEVOUR -> devour(mesh, effect.angleOrRadius(), color, age, life);
                    case DIGEST -> digest(mesh, color, life);
                    case REAP -> reap(mesh, follow(effect.entityId(), partial, effect.target()).subtract(origin),
                            camera.subtract(origin), color, life);
                    case RAGE -> rage(mesh, color, age, life);
                }
            } finally {
                matrices.popPose();
            }
        }
        for (var entry : mists.entrySet()) {
            Vec3 origin = entry.getKey();
            Zone zone = entry.getValue();
            if (origin.distanceToSqr(camera) > 80 * 80 || zone.until() <= ticks) continue;
            matrices.pushPose();
            moveToCamera(matrices, origin, camera);
            mesh.pose = matrices.last();
            mist(mesh, zone.radius(), rotation, Mth.clamp((zone.until() - ticks - partial) / 4F, 0F, 1F));
            matrices.popPose();
        }
        for (var entry : famineAuras.entrySet()) {
            Vec3 origin = follow(entry.getKey(), partial, null);
            Zone zone = entry.getValue();
            if (origin == null || origin.distanceToSqr(camera) > 80 * 80 || zone.until() <= ticks) continue;
            matrices.pushPose();
            moveToCamera(matrices, origin, camera);
            mesh.pose = matrices.last();
            float radius = zone.radius();
            float fade = Mth.clamp((zone.until() - ticks - partial) / 9F, 0F, 1F);
            mesh.ring(Vec3.ZERO, radius, 0.075, 0.055, 0F, SEGMENTS, theme(2), 0.26F * fade);
            orbitMarks(mesh, radius - 0.12F, 0.08, -rotation, 16, theme(2), 0.50F * fade);
            matrices.popPose();
        }
        BUFFER.endBatch(GLOW);
    }

    private static Vec3 follow(int id, float partial, Vec3 fallback) {
        Entity entity = id < 0 ? null : world.getEntity(id);
        return entity != null && entity.isAlive() && !entity.isSpectator() ? entity.getPosition(partial) : fallback;
    }

    private static void moveToCamera(PoseStack matrices, Vec3 origin, Vec3 camera) {
        matrices.translate(origin.x - camera.x, origin.y - camera.y, origin.z - camera.z);
    }

    private static void awakening(Mesh mesh, int knight, int color, float age, float life) {
        float expand = 1F - (float) Math.exp(-age * 0.48F);
        float fade = 1F - life;
        double radius = 0.08 + expand * 1.22 * fade;
        double height = 14F * (0.23F + 0.77F * expand);
        mesh.wall(Vec3.ZERO, radius, radius * 0.55, 0.14, height, age * 0.075F, 8, color, 0.28F * fade, 0F);
        mesh.wall(Vec3.ZERO, radius * 0.37, radius * 0.09, 0.12, height, -age * 0.13F, 6,
                WHITE, 0.58F * fade, 0.05F * fade);

        float turn = age * 0.057F;
        double sealRadius = 1.25 + 1.35 * expand;
        mesh.ring(Vec3.ZERO, sealRadius, 0.09, 0.09, turn, SEGMENTS, color, 0.85F * fade);
        mesh.ring(Vec3.ZERO, sealRadius * 0.83, 0.045, 0.12, -turn, 24, color, 0.56F * fade);
        orbitMarks(mesh, sealRadius * 0.90, 0.14, turn, 12, WHITE, 0.62F * fade);
        float runeAlpha = 0.77F * fade;
        switch (knight) {
            case 0 -> {
                mesh.ring(Vec3.ZERO, sealRadius * 0.80, 0.05, 0.15, turn, 3, color, runeAlpha);
                mesh.ring(Vec3.ZERO, sealRadius * 0.80, 0.05, 0.15, turn + Mth.PI, 3, color, runeAlpha);
            }
            case 1 -> {
                mesh.ring(Vec3.ZERO, sealRadius * 0.78, 0.065, 0.15, turn, 8, GOLD, runeAlpha);
                for (int i = 0; i < 8; i++) {
                    float a = turn + i * Mth.TWO_PI / 8;
                    mesh.flatLine(polar(sealRadius * 0.34, 0.16, a), polar(sealRadius * 0.78, 0.16, a),
                            0.035, color, runeAlpha * 0.70F);
                }
            }
            case 2 -> {
                for (int i = 0; i < 3; i++) {
                    mesh.ring(Vec3.ZERO, sealRadius * (0.30 + i * 0.17), 0.06, 0.15 + i * 0.03,
                            turn * (i + 1), 9 + i * 3, color, runeAlpha);
                }
            }
            case 3 -> {
                mesh.ring(Vec3.ZERO, sealRadius * 0.8, 0.065, 0.15, -turn, 4, WHITE, runeAlpha);
                mesh.ring(Vec3.ZERO, sealRadius * 0.55, 0.045, 0.19, turn, 4, color, runeAlpha);
            }
        }
        if (age < 24F) {
            float wave = age / 24F;
            double reach = 0.35 + 8.2 * (1.0 - (1.0 - wave) * (1.0 - wave));
            mesh.ring(Vec3.ZERO, reach, 0.18, 0.11, 0F, SEGMENTS, WHITE, 0.66F * (1F - wave));
            mesh.wall(Vec3.ZERO, reach, reach + 0.24, 0.12, 0.7 * (1F - wave), 0F, SEGMENTS,
                    color, 0.45F * (1F - wave), 0F);
        }
    }

    private static void slash(Mesh mesh, Effect effect, int color, float life) {
        boolean red = effect.knight() == 1;
        float facing = (effect.angleOrRadius() + 90F) * Mth.DEG_TO_RAD;
        float fade = (1F - life) * (1F - life);
        float halfArc = 80F * Mth.DEG_TO_RAD;
        double reach = 1.95 + life * 1.65;
        double slope = red ? -0.73 : 0.12;
        for (int i = 0; i < 24; i++) {
            float a = i / 24F;
            float b = (i + 1) / 24F;
            slashSegment(mesh, facing, halfArc, slope, reach, life, a, b, color, fade, 0.62, 0);
            slashSegment(mesh, facing, halfArc, slope, reach - 0.10, life, a, b,
                    red ? GOLD : WHITE, fade * 0.78F, 0.19, 0.03);
            if (!red) {
                slashSegment(mesh, facing - 0.16F, halfArc, slope, reach - 0.29, life, a, b, color,
                        fade * 0.47F, 0.18, 0.22 + life * 0.72);
            }
        }
        if (effect.target() != null) {
            Vec3 hit = effect.target().add(0, 0.82, 0);
            for (int i = 0; i < 10; i++) {
                float angle = i * Mth.TWO_PI / 10 + life * 0.7F;
                double radius = 0.35 + life * 1.5;
                Vec3 inner = hit.add(polar(radius, (i % 3 - 1) * life * 0.40, angle));
                Vec3 outer = hit.add(polar(radius + 0.28, 0.06, angle + 0.16F));
                mesh.flatLine(inner, outer, 0.07, GOLD, fade);
            }
        }
    }

    private static void slashSegment(Mesh mesh, float facing, float arc, double slope, double radius, float life,
            float a, float b, int color, float opacity, double width, double lift) {
        float angleA = facing + (2F * a - 1F) * arc;
        float angleB = facing + (2F * b - 1F) * arc;
        double ca = Math.max(0F, Mth.sin(a * Mth.PI));
        double cb = Math.max(0F, Mth.sin(b * Mth.PI));
        double yA = 1.04 + slope * (2F * a - 1F) + life * 0.18 + lift;
        double yB = 1.04 + slope * (2F * b - 1F) + life * 0.18 + lift;
        double ra = radius + ca * 0.32;
        double rb = radius + cb * 0.32;
        mesh.quad(polar(ra - ca * width, yA, angleA), polar(rb - cb * width, yB, angleB),
                polar(rb, yB + cb * width * 0.7, angleB), polar(ra, yA + ca * width * 0.7, angleA),
                WHITE, color, opacity * 0.82F, opacity * 0.14F);
    }

    private static void pulse(Mesh mesh, float radius, int color, float life) {
        double reach = Mth.lerp(1F - (1F - life) * (1F - life), Math.min(0.25F, radius), radius);
        float fade = 1F - life;
        mesh.wall(Vec3.ZERO, reach, reach, 0.08, 1.4, 0F, SEGMENTS, color, 0.69F * fade, 0F);
        mesh.ring(Vec3.ZERO, reach, 0.09, 0.09, 0F, SEGMENTS, color, 0.91F * fade);
        mesh.ring(Vec3.ZERO, reach * 0.87, 0.05, 0.12, 0F, SEGMENTS, WHITE, 0.4F * fade);
    }

    private static void mist(Mesh mesh, float radius, float turn, float opacity) {
        int color = theme(0);
        mesh.ring(Vec3.ZERO, radius, 0.10, 0.055, 0F, SEGMENTS, color, opacity * 0.48F);
        mesh.ring(Vec3.ZERO, radius * 0.96, 0.045, 0.075, turn * 0.6F, 18, color, opacity * 0.38F);
        orbitMarks(mesh, radius * 0.91F, 0.10, turn, 12, color, opacity * 0.57F);
        for (int i = 0; i < 8; i++) {
            float angle = i * Mth.TWO_PI / 8 + turn;
            float peak = 0.64F + 0.25F * Mth.sin(angle * 2F - turn);
            mesh.quad(polar(radius, 0.08, angle), polar(radius, 0.08, angle + 0.27F),
                    polar(radius * 0.95, peak, angle + 0.57F), polar(radius * 0.95, peak, angle + 0.35F),
                    color, color, opacity * 0.23F, 0F);
        }
    }

    private static void devour(Mesh mesh, float radius, int color, float age, float life) {
        float fade = 1F - life;
        double reach = Math.max(0.11, radius * fade * fade);
        for (int arm = 0; arm < 3; arm++) {
            for (int i = 0; i < 18; i++) {
                float a = i / 18F;
                float b = (i + 1) / 18F;
                float angle = arm * Mth.TWO_PI / 3 + age * 0.56F;
                Vec3 start = polar(reach * a, 0.77 + a * 0.42, angle + a * 5.5F);
                Vec3 end = polar(reach * b, 0.77 + b * 0.42, angle + b * 5.5F);
                mesh.quad(start, end, end.add(0, 0.17 + b * 0.25, 0), start.add(0, 0.17 + a * 0.25, 0),
                        color, VOID, 0.72F * fade, 0.18F * fade);
            }
        }
        mesh.wall(Vec3.ZERO, reach * 0.27, reach * 0.16, 0.06, 0.83, age * 0.50F, 10,
                VOID, 0.65F * fade, 0F);
    }

    private static void digest(Mesh mesh, int color, float life) {
        float fade = 1F - life;
        double radius = 0.36 + 4.05 * (1F - fade * fade);
        mesh.wall(Vec3.ZERO, radius * 0.92, radius, 0.13, 0.95 * fade, 0F, SEGMENTS, color, fade * 0.79F, 0F);
        mesh.ring(Vec3.ZERO, radius, 0.12, 0.10, 0F, SEGMENTS, GOLD, 0.86F * fade);
        orbitMarks(mesh, radius * 0.86, 0.26, life * -1.5F, 12, color, fade);
    }

    private static void reap(Mesh mesh, Vec3 to, Vec3 camera, int color, float life) {
        Vec3 start = new Vec3(0, 0.32, 0);
        Vec3 end = to.add(0, 1.02, 0);
        Vec3 control = start.lerp(end, 0.5).add(0, 1.55, 0);
        float head = Math.min(1F, life * 1.52F + 0.12F);
        float tail = Math.max(0F, (life - 0.28F) / 0.72F);
        Vec3 previous = bezier(start, control, end, tail);
        for (int i = 1; i <= 18; i++) {
            float along = i / 18F;
            float amount = Mth.lerp(along, tail, head);
            Vec3 next = bezier(start, control, end, amount);
            Vec3 side = next.subtract(previous).cross(camera.subtract(previous)).normalize();
            double width = (0.05 + 0.16 * Mth.sin(along * Mth.PI)) * (0.8 + 0.2 * Mth.sin(amount * 30F - life * 15F));
            Vec3 offset = side.scale(width);
            float opacity = (1F - life * 0.66F) * Mth.sin(along * Mth.PI);
            mesh.quad(previous.subtract(offset), next.subtract(offset), next, previous, color, WHITE, 0.11F * opacity, 0.93F * opacity);
            mesh.quad(previous, next, next.add(offset), previous.add(offset), WHITE, color, 0.93F * opacity, 0.11F * opacity);
            previous = next;
        }
        if (life > 0.46F) {
            mesh.ring(to, 0.34 + life, 0.11, 0.15 + life * 0.48, 0F, 28, color,
                    Mth.sin((life - 0.46F) / 0.54F * Mth.PI) * 0.95F);
        }
    }

    private static void rage(Mesh mesh, int color, float age, float life) {
        float fade = 1F - life;
        for (int arm = 0; arm < 2; arm++) {
            for (int i = 0; i < 24; i++) {
                float a = i / 24F;
                float b = (i + 1) / 24F;
                float phase = age * 0.30F + arm * Mth.PI;
                double radius = 0.79 + life * 0.35;
                Vec3 start = polar(radius - a * 0.3, 0.11 + a * 1.8, phase + a * 8F);
                Vec3 end = polar(radius - b * 0.3, 0.11 + b * 1.8, phase + b * 8F);
                float tip = Math.max(0F, Mth.sin(b * Mth.PI));
                double height = 0.08 + 0.27 * tip;
                mesh.quad(start, end, end.add(0, height, 0), start.add(0, height, 0), GOLD, color,
                        fade * tip * 0.87F, fade * tip * 0.17F);
            }
        }
        mesh.ring(Vec3.ZERO, 0.82 + life * 0.55, 0.10, 0.11, 0F, 32, color, fade * 0.69F);
    }

    private static void orbitMarks(Mesh mesh, double radius, double height, float turn, int count, int color, float alpha) {
        for (int i = 0; i < count; i++) {
            float angle = turn + i * Mth.TWO_PI / count;
            mesh.flatLine(polar(radius, height, angle), polar(radius + 0.13, height, angle + 0.065F), 0.032, color, alpha);
        }
    }

    private static Vec3 polar(double radius, double y, float angle) {
        return new Vec3(Mth.cos(angle) * radius, y, Mth.sin(angle) * radius);
    }

    private static Vec3 bezier(Vec3 a, Vec3 b, Vec3 c, float t) {
        return a.lerp(b, t).lerp(b.lerp(c, t), t);
    }

    private static int theme(int knight) {
        return ApocalypseClient.SEAL_COLORS[knight];
    }

    private static final class Mesh {
        private PoseStack.Pose pose;
        private final VertexConsumer vertices;

        Mesh(PoseStack.Pose pose, VertexConsumer vertices) {
            this.pose = pose;
            this.vertices = vertices;
        }

        void ring(Vec3 center, double radius, double width, double y, float angle, int sides, int color, float alpha) {
            double innerRadius = Math.max(0, radius - width);
            for (int i = 0; i < sides; i++) {
                float a = angle + i * Mth.TWO_PI / sides;
                float b = angle + (i + 1) * Mth.TWO_PI / sides;
                quad(center.add(polar(innerRadius, y, a)), center.add(polar(innerRadius, y, b)),
                        center.add(polar(radius, y, b)), center.add(polar(radius, y, a)), color, color, alpha * 0.35F, alpha);
            }
        }

        void wall(Vec3 center, double bottom, double top, double y, double height, float angle, int sides,
                  int color, float lowerAlpha, float upperAlpha) {
            for (int i = 0; i < sides; i++) {
                float a = angle + i * Mth.TWO_PI / sides;
                float b = angle + (i + 1) * Mth.TWO_PI / sides;
                quad(center.add(polar(bottom, y, a)), center.add(polar(bottom, y, b)),
                        center.add(polar(top, y + height, b)), center.add(polar(top, y + height, a)),
                        color, color, lowerAlpha, upperAlpha);
            }
        }

        void flatLine(Vec3 from, Vec3 to, double width, int color, float alpha) {
            Vec3 offset = to.subtract(from).cross(new Vec3(0, 1, 0)).normalize().scale(width);
            quad(from.subtract(offset), to.subtract(offset), to.add(offset), from.add(offset), color, color, alpha, alpha);
        }

        void quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int lower, int upper, float lowerAlpha, float upperAlpha) {
            vertex(a, lower, lowerAlpha);
            vertex(b, lower, lowerAlpha);
            vertex(c, upper, upperAlpha);
            vertex(d, upper, upperAlpha);
        }

        void vertex(Vec3 v, int color, float alpha) {
            vertices.addVertex(pose, (float) v.x, (float) v.y, (float) v.z)
                    .setColor(color >> 16 & 255, color >> 8 & 255, color & 255,
                            Mth.clamp(Math.round(255F * alpha), 0, 255));
        }
    }

    private record Effect(Kind kind, Vec3 origin, long start, int duration, int knight, float angleOrRadius,
                          int entityId, Vec3 target) { }

    private record Zone(long until, float radius) { }
}
