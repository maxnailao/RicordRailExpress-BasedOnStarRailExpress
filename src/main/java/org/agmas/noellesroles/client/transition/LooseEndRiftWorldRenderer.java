package org.agmas.noellesroles.client.transition;

import io.wifi.starrailexpress.client.ui.SRETheme;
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
import static org.agmas.noellesroles.client.transition.RoleTransitionAnimation.easeOut;
import static org.agmas.noellesroles.client.transition.RoleTransitionAnimation.smooth;

final class LooseEndRiftWorldRenderer {
    private static final int LIFETIME_MS = 3500;
    private static final int DEBRIS_MS = 1400;
    private static final int SHOCK_MS = 520;
    private static final int MAX_RIFTS = 24;
    private static final int GRID = 24;
    private static final float PIXEL = 0.125F;
    private static final int CHAR = 0x160609;
    private static final int BLOOD = 0x8C1420;
    private static final int CORE = 0xFF4A4A;
    private static final float GRAVITY = 9.8F;
    private static final float BOUNCE = 0.27F;
    private static final float DEBRIS_FLOOR = 0.01F;
    private static final int BATCH_BYTES = 1_048_576;

    private static final RenderType PIXELS = RenderType.create("loose_end_rift", DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS, BATCH_BYTES, false, false, RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.POSITION_COLOR_SHADER)
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setOutputState(RenderStateShard.WEATHER_TARGET)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .setCullState(RenderStateShard.NO_CULL)
                    .createCompositeState(false));
    private static final MultiBufferSource.BufferSource BUFFER =
            MultiBufferSource.immediate(new ByteBufferBuilder(BATCH_BYTES));
    private static final Matrix4f RIFT_POSE = new Matrix4f();
    private static final Vector3f VERTEX_POSITION = new Vector3f();
    private static final ArrayList<Rift> activeRifts = new ArrayList<>(MAX_RIFTS);
    private static final Rift[] pool = new Rift[MAX_RIFTS];
    private static final int[] SPINE = { 9, 9, 10, 10, 8, 9, 9, 11, 11, 12, 12, 10,
            10, 13, 13, 14, 14, 12, 11, 11, 13, 13, 12, 12 };
    private static final float[] RETREAT = new float[GRID * GRID];
    private static final byte[] LAYERS = new byte[GRID * GRID];
    private static final int[] FLAMES = { 2, 5, 8, 10, 13, 16, 18, 21 };
    private static final int[] FLAME_STEPS = { 5, 7, 9, 11, 10, 9, 7, 5 };
    private static final float[] DEBRIS_VX = new float[16];
    private static final float[] DEBRIS_VY = new float[16];
    private static final float[] DEBRIS_VZ = new float[16];
    private static final float[] DEBRIS_SIZE = new float[16];
    private static final float[] DEBRIS_ROT = new float[16];
    private static final int[] DEBRIS_TINT = new int[16];
    private static final float[] SHOCK_X = new float[24];
    private static final float[] SHOCK_Z = new float[24];
    private static final float[] SHOCK_JITTER = new float[24];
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
        for (int i = 0; i < DEBRIS_VX.length; i++) {
            float angle = (i + ((i * 7 + 3) % 11) / 16F) * Mth.TWO_PI / DEBRIS_VX.length;
            float speed = 0.85F + (i * 13 % 17) * 0.105F;
            DEBRIS_VX[i] = Mth.cos(angle) * speed;
            DEBRIS_VY[i] = 1.85F + (i * 11 % 17) * 0.105F;
            DEBRIS_VZ[i] = Mth.sin(angle) * speed;
            DEBRIS_SIZE[i] = 0.08F + (i * 5 % 9) * 0.01F;
            DEBRIS_ROT[i] = ((i & 1) == 0 ? -1F : 1F) * (3.4F + (i * 7 % 9) * 0.4F);
            DEBRIS_TINT[i] = switch (i & 3) {
                case 0 -> 0x1A0A14;
                case 1 -> CHAR;
                case 2 -> 0x7A121C;
                default -> 0xD9303E;
            };
        }
        for (int i = 0; i < SHOCK_X.length; i++) {
            float angle = (i + ((i * 13 % 7) - 3) * 0.075F) * Mth.TWO_PI / SHOCK_X.length;
            SHOCK_X[i] = Mth.cos(angle);
            SHOCK_Z[i] = Mth.sin(angle);
            SHOCK_JITTER[i] = ((i * 7 % 5) - 2) * 0.065F + (i & 1) * 0.10F;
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
        Matrix4f view = matrices.last().pose();
        long now = Util.getMillis();
        VertexConsumer vertices = null;
        for (int i = 0; i < activeRifts.size(); i++) {
            Rift rift = activeRifts.get(i);
            float age = now - rift.start;
            if (age < 0F || age >= LIFETIME_MS || !rift.near(camera.x, camera.y, camera.z, 80)) {
                continue;
            }
            if (vertices == null) {
                vertices = BUFFER.getBuffer(PIXELS);
            }
            RIFT_POSE.set(view).translate((float) (rift.x - camera.x), (float) (rift.y + 0.03 - camera.y),
                    (float) (rift.z - camera.z));
            draw(vertices, RIFT_POSE, age);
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
        if (age < SHOCK_MS) {
            drawShock(out, pose, age / SHOCK_MS);
        }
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
            float flicker = 0.89F + 0.11F * Mth.sin(age * (0.012F + i * 0.0007F) + i * 2.4F);
            float rise = smooth(age / 220F) * flicker * (1F - close);
            int steps = Math.round(FLAME_STEPS[i] * rise);
            for (int step = 0; step < steps; step++) {
                float y = step * 0.15F;
                float halfWidth = step == 0 ? 0.1875F : steps - step > 2 ? 0.125F : 0.0625F;
                float drift = (step / 2) * (i % 2 == 0 ? -0.0625F : 0.0625F);
                float height = step / (float) steps;
                int tint = step == 0 ? 0xFFD3A6 : height < 0.68F ? 0xFF3A44 : 0x5A0B14;
                int ink = color(tint, alpha * (1F - close) * flicker * (0.91F - 0.51F * height));
                quad(out, pose, x + drift - halfWidth, y, z, x + drift + halfWidth, y + 0.15F, z, ink);
                quad(out, pose, x + drift, y, z - halfWidth, x + drift, y + 0.15F, z + halfWidth, ink);
            }
        }
        if (age < DEBRIS_MS) {
            drawDebris(out, pose, age / 1000F);
        }
    }

    private static void drawShock(VertexConsumer out, Matrix4f pose, float progress) {
        float travel = easeOut(progress);
        float radius = 0.6F + 2F * travel;
        float alpha = 1F - smooth(progress);
        int front = color(0xE03040, alpha);
        int wake = color(0x26070C, 0.94F * alpha);
        for (int i = 0; i < SHOCK_X.length; i++) {
            float outer = radius + SHOCK_JITTER[i];
            float inner = outer - 0.15F - 0.18F * travel;
            float size = 0.09F + (i % 3) * 0.025F;
            floor(out, pose, SHOCK_X[i] * inner - size, SHOCK_Z[i] * inner - size, -0.005F, 2F * size, wake);
            floor(out, pose, SHOCK_X[i] * outer - size / 2F, SHOCK_Z[i] * outer - size / 2F,
                    -0.004F, size, front);
        }
    }

    private static void drawDebris(VertexConsumer out, Matrix4f pose, float seconds) {
        float settle = smooth((seconds - 0.72F) / 0.53F);
        float alpha = 1F - smooth((seconds - 0.88F) / 0.52F);
        for (int i = 0; i < DEBRIS_VX.length; i++) {
            float vy = DEBRIS_VY[i];
            float landing = 2F * vy / GRAVITY;
            float flight = Math.min(seconds, landing);
            float bounceVY = vy * BOUNCE;
            float bounce = Math.clamp(seconds - landing, 0F, landing * BOUNCE);
            float height = flight * (vy - 0.5F * GRAVITY * flight)
                    + bounce * (bounceVY - 0.5F * GRAVITY * bounce);
            float reach = flight + bounce * 0.46F;
            float spin = i * 1.43F + DEBRIS_ROT[i] * reach;
            int tint = SRETheme.blendColors(DEBRIS_TINT[i], CHAR, settle);
            cube(out, pose, DEBRIS_VX[i] * reach, DEBRIS_FLOOR + Math.max(0F, height), DEBRIS_VZ[i] * reach,
                    DEBRIS_SIZE[i], spin, tint, alpha);
        }
    }

    private static void cube(VertexConsumer out, Matrix4f pose, float x, float y, float z, float size,
            float angle, int tint, float alpha) {
        float sin = Mth.sin(angle) * size / 2F;
        float cos = Mth.cos(angle) * size / 2F;
        float a = cos - sin;
        float b = cos + sin;
        float top = y + size;
        int light = color(tint, alpha);
        int shade = color(SRETheme.blendColors(tint, 0x10050A, 0.36F), alpha);
        quad(out, pose, x - a, y, z - b, x + b, top, z - a, shade);
        quad(out, pose, x + b, y, z - a, x + a, top, z + b, light);
        quad(out, pose, x + a, y, z + b, x - b, top, z + a, shade);
        quad(out, pose, x - b, y, z + a, x - a, top, z - b, light);
        vertex(out, pose, x - a, top, z - b, light);
        vertex(out, pose, x - b, top, z + a, light);
        vertex(out, pose, x + a, top, z + b, light);
        vertex(out, pose, x + b, top, z - a, light);
    }

    private static void floor(VertexConsumer out, Matrix4f pose, float x, float z, float y, float size, int ink) {
        vertex(out, pose, x, y, z, ink);
        vertex(out, pose, x, y, z + size, ink);
        vertex(out, pose, x + size, y, z + size, ink);
        vertex(out, pose, x + size, y, z, ink);
    }

    private static void quad(VertexConsumer out, Matrix4f pose, float x1, float y1, float z1,
            float x2, float y2, float z2, int ink) {
        vertex(out, pose, x1, y1, z1, ink);
        vertex(out, pose, x2, y1, z2, ink);
        vertex(out, pose, x2, y2, z2, ink);
        vertex(out, pose, x1, y2, z1, ink);
    }

    private static void vertex(VertexConsumer out, Matrix4f pose, float x, float y, float z, int ink) {
        // The matrix overload in VertexConsumer creates a temporary vector for each vertex.
        pose.transformPosition(x, y, z, VERTEX_POSITION);
        out.addVertex(VERTEX_POSITION.x, VERTEX_POSITION.y, VERTEX_POSITION.z).setColor(ink);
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
