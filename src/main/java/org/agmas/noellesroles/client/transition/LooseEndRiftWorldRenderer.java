package org.agmas.noellesroles.client.transition;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.Util;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;

import static org.agmas.noellesroles.client.transition.RoleTransitionAnimation.color;
import static org.agmas.noellesroles.client.transition.RoleTransitionAnimation.smooth;

final class LooseEndRiftWorldRenderer {
    private static final int LIFETIME_MS = 3500;
    private static final int MAX_RIFTS = 24;
    private static final int GRID = 24;
    private static final float PIXEL = 0.125F;
    private static final int CHAR = 0x160609;
    private static final int BLOOD = 0x8C1420;
    private static final int CORE = 0xFF4A4A;

    private static final RenderType PIXELS = RenderType.create("loose_end_rift", DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS, 32_768, false, false, RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.POSITION_COLOR_SHADER)
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setOutputState(RenderStateShard.WEATHER_TARGET)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .setCullState(RenderStateShard.NO_CULL)
                    .createCompositeState(false));
    private static final MultiBufferSource.BufferSource BUFFER =
            MultiBufferSource.immediate(new ByteBufferBuilder(32_768));
    private static final ArrayList<Rift> activeRifts = new ArrayList<>(MAX_RIFTS);
    private static final Rift[] pool = new Rift[MAX_RIFTS];
    private static final int[] SPINE = { 9, 9, 10, 10, 8, 9, 9, 11, 11, 12, 12, 10,
            10, 13, 13, 14, 14, 12, 11, 11, 13, 13, 12, 12 };
    private static final float[] RETREAT = new float[GRID * GRID];
    private static final byte[] LAYERS = new byte[GRID * GRID];
    private static final int[] FLAMES = { 2, 5, 8, 10, 13, 16, 18, 21 };
    private static final ParticleOptions[] PARTICLES = {
            new DustParticleOptions(new Vector3f(0.85F, 0.06F, 0.10F), 1.3F),
            ParticleTypes.CRIMSON_SPORE, ParticleTypes.LAVA, ParticleTypes.LARGE_SMOKE, ParticleTypes.ASH
    };
    private static ClientLevel world;
    private static int nextSlot;

    static {
        for (int i = 0; i < pool.length; i++) {
            pool[i] = new Rift();
        }
        for (int x = 0; x < GRID; x++) {
            for (int z = 0; z < GRID; z++) {
                int index = x * GRID + z;
                int edge = Math.abs(z - SPINE[x]);
                int thickness = Math.min(4 + (x * 7 % 3), 1 + Math.min(x, GRID - 1 - x));
                boolean branch = x >= 5 && x <= 10 && Math.abs(z - (x + 4)) <= 1
                        || x >= 15 && x <= 20 && Math.abs(z - (32 - x)) <= 1;
                if (edge < thickness || branch) {
                    LAYERS[index] = (byte) (edge == 0 ? 3 : edge <= 2 ? 2 : 1);
                    RETREAT[index] = 0.20F + 0.75F * ((x * 37 + z * 17 + x * z * 3) % 31) / 30F;
                }
            }
        }
    }

    private LooseEndRiftWorldRenderer() {
    }

    static void register() {
        WorldRenderEvents.AFTER_TRANSLUCENT.register(LooseEndRiftWorldRenderer::render);
    }

    static void add(ClientLevel level, double x, double y, double z, long now) {
        if (world != level) {
            clear();
            world = level;
        }
        Rift rift = pool[nextSlot];
        nextSlot = (nextSlot + 1) % pool.length;
        activeRifts.remove(rift);
        rift.x = x;
        rift.y = y;
        rift.z = z;
        rift.start = now;
        rift.emission = 0;
        activeRifts.add(rift);
    }

    static void clear() {
        activeRifts.clear();
        world = null;
        nextSlot = 0;
    }

    static void tick(ClientLevel level, double viewerX, double viewerY, double viewerZ, long now) {
        if (activeRifts.isEmpty() || world != level) {
            return;
        }
        for (int i = activeRifts.size() - 1; i >= 0; i--) {
            Rift rift = activeRifts.get(i);
            long age = now - rift.start;
            if (age >= LIFETIME_MS) {
                activeRifts.remove(i);
            } else if (age < 1600 && rift.near(viewerX, viewerY, viewerZ, 48)) {
                emit(level, rift);
            }
        }
    }

    private static void emit(ClientLevel level, Rift rift) {
        int step = rift.emission++;
        for (int i = 0; i < PARTICLES.length; i++) {
            int cell = 1 + (step * 7 + i * 13) % (GRID - 2);
            double x = rift.x + (cell - GRID / 2F) * PIXEL;
            double z = rift.z + (SPINE[cell] - GRID / 2F) * PIXEL;
            double drift = ((step + i * 3) % 7 - 3) * 0.018;
            level.addParticle(PARTICLES[i], x, rift.y + 0.12 + i * 0.05, z, drift, 0.05 + i * 0.02, -drift);
        }
    }

    private static void render(WorldRenderContext context) {
        if (activeRifts.isEmpty()) {
            return;
        }
        var matrices = context.matrixStack();
        if (context.world() != world || matrices == null) {
            return;
        }
        Vec3 camera = context.camera().getPosition();
        long now = Util.getMillis();
        VertexConsumer vertices = null;
        for (int i = 0; i < activeRifts.size(); i++) {
            Rift rift = activeRifts.get(i);
            float age = now - rift.start;
            if (age >= LIFETIME_MS || !rift.near(camera.x, camera.y, camera.z, 80)) {
                continue;
            }
            if (vertices == null) {
                vertices = BUFFER.getBuffer(PIXELS);
            }
            matrices.pushPose();
            try {
                matrices.translate(rift.x - camera.x, rift.y + 0.03 - camera.y, rift.z - camera.z);
                draw(vertices, matrices.last().pose(), age);
            } finally {
                matrices.popPose();
            }
        }
        if (vertices != null) {
            BUFFER.endBatch(PIXELS);
        }
    }

    private static void draw(VertexConsumer out, Matrix4f pose, float age) {
        float close = smooth((age - 2800) / 700F);
        float alpha = smooth(age / 90F);
        float pulse = 0.66F + 0.34F * Mth.sin(age * 0.009F);
        int charColor = color(CHAR, alpha * 0.95F);
        int blood = color(BLOOD, (0.70F + pulse * 0.3F) * alpha);
        int core = color(CORE, alpha);
        int white = color(0xFFE1D3, pulse * alpha);
        for (int x = 0; x < GRID; x++) {
            for (int z = 0; z < GRID; z++) {
                int index = x * GRID + z;
                int layer = LAYERS[index];
                if (layer == 0 || close >= RETREAT[index]) {
                    continue;
                }
                float px = (x - GRID / 2F) * PIXEL;
                float pz = (z - GRID / 2F) * PIXEL;
                floor(out, pose, px, pz, 0, PIXEL, charColor);
                if (close + 0.24F >= RETREAT[index]) {
                    continue;
                }
                if (layer > 1) {
                    floor(out, pose, px, pz, 0.003F, PIXEL, blood);
                }
                if (layer == 3) {
                    floor(out, pose, px, pz, 0.006F, PIXEL, core);
                    if ((x & 3) < 2) {
                        floor(out, pose, px + PIXEL / 4, pz + PIXEL / 4, 0.008F, PIXEL / 2, white);
                    }
                }
            }
        }
        for (int i = 0; i < FLAMES.length; i++) {
            int cell = FLAMES[i];
            float x = (cell - GRID / 2F) * PIXEL;
            float z = (SPINE[cell] - GRID / 2F + (i % 2 == 0 ? -2 : 3)) * PIXEL;
            float flicker = 0.76F + 0.24F * Mth.sin(age * (0.012F + i * 0.0007F) + i * 2.4F);
            float rise = smooth(age / 220F) * flicker * (1F - close);
            int steps = Math.round((5 + i % 5) * rise);
            for (int step = 0; step < steps; step++) {
                float y = step * 0.15F;
                float width = (steps - step > 2 ? 0.25F : 0.125F);
                float drift = (step / 2) * (i % 2 == 0 ? -0.05F : 0.05F);
                int ink = color(step == 0 ? 0xFFAA72 : step < steps / 2 ? CORE : BLOOD,
                        alpha * (1F - close) * (0.73F - 0.38F * step / steps));
                quad(out, pose, x + drift, y, z, x + drift + width, y + 0.15F, z, ink);
                quad(out, pose, x, y, z + drift, x, y + 0.15F, z + drift + width, ink);
            }
        }
    }

    private static void floor(VertexConsumer out, Matrix4f pose, float x, float z, float y, float size, int ink) {
        out.addVertex(pose, x, y, z).setColor(ink);
        out.addVertex(pose, x, y, z + size).setColor(ink);
        out.addVertex(pose, x + size, y, z + size).setColor(ink);
        out.addVertex(pose, x + size, y, z).setColor(ink);
    }

    private static void quad(VertexConsumer out, Matrix4f pose, float x1, float y1, float z1,
            float x2, float y2, float z2, int ink) {
        out.addVertex(pose, x1, y1, z1).setColor(ink);
        out.addVertex(pose, x2, y1, z2).setColor(ink);
        out.addVertex(pose, x2, y2, z2).setColor(ink);
        out.addVertex(pose, x1, y2, z1).setColor(ink);
    }

    private static final class Rift {
        private double x;
        private double y;
        private double z;
        private long start;
        private int emission;

        private boolean near(double x, double y, double z, int distance) {
            return Mth.lengthSquared(this.x - x, this.y - y, this.z - z) <= distance * distance;
        }
    }
}
