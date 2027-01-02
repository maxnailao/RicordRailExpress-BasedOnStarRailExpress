package org.agmas.noellesroles.game.roles.neutral.wanghun.client;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/** 审判装饰血雨：在所有观察者附近绘制，不查询天空、屋顶或碰撞，不修改天气与玩法。 */
public final class WanghunBloodRain {
    private static final int LIMIT = 768;
    private static final double CELL = 1.25, RADIUS = 12.5;
    private static final RenderType LAYER = RenderType.create("wanghun_blood_rain", DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS, 65536, false, false, RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.POSITION_COLOR_SHADER)
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setOutputState(RenderStateShard.WEATHER_TARGET)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                    .setCullState(RenderStateShard.NO_CULL)
                    .createCompositeState(false));
    private static final MultiBufferSource.BufferSource BUFFER =
            MultiBufferSource.immediate(new ByteBufferBuilder(65536));
    private static float fade, previousFade;
    private static int lastStreaks;
    private static long frames;
    private WanghunBloodRain() {}

    public static void clear() { fade = previousFade = 0; lastStreaks = 0; frames = 0; }
    public static int lastStreaks() { return lastStreaks; }
    public static long frames() { return frames; }
    static void tick(Minecraft client, boolean trial) {
        if (client.level == null) { clear(); return; }
        previousFade = fade;
        fade = Math.clamp(fade + (trial ? .1F : -.17F), 0, 1);
    }

    static void render(WorldRenderContext context) {
        lastStreaks = 0;
        if (context.world() == null || context.matrixStack() == null) return;
        float partial = context.tickCounter().getGameTimeDeltaPartialTick(false);
        float visibility = Mth.lerp(partial, previousFade, fade);
        if (visibility <= .001F) return;
        var camera = context.camera().getPosition();
        var matrix = context.matrixStack().last().pose();
        var vertices = BUFFER.getBuffer(LAYER);
        double time = (double)context.world().getGameTime() + partial;
        int cx = Mth.floor(camera.x / CELL), cz = Mth.floor(camera.z / CELL);
        int cy = Mth.floor(camera.y / 8);
        int density = switch (Minecraft.getInstance().options.particles().get()) {
            case ALL -> 0;
            case DECREASED -> 1;
            case MINIMAL -> 2;
        };
        // 世界坐标固定的稀疏格点与循环高度，移动镜头不会拖着整片雨幕一起走。
        for (int dx = -10; dx <= 10; dx++) for (int dz = -10; dz <= 10; dz++) {
            if (dx * dx + dz * dz > 100) continue;
            int seed = hash(cx + dx, cz + dz);
            if (density == 0 ? (seed & 3) == 0 : density == 1 ? (seed & 1) != 0 : (seed & 3) != 0) continue;
            double x = (cx + dx) * CELL + .1 + unit(seed) * (CELL - .2);
            double z = (cz + dz) * CELL + .1 + unit(hash(seed, 19)) * (CELL - .2);
            double rx = x - camera.x, rz = z - camera.z;
            double distance = Math.sqrt(rx * rx + rz * rz);
            if (distance < .65 || distance > RADIUS) continue;
            float width = .012F + (float)unit(hash(seed, 37)) * .012F;
            float sx = (float)(rz / distance) * width, sz = (float)(-rx / distance) * width;
            float length = .35F + (float)unit(hash(seed, 59)) * .5F;
            double speed = .29 + unit(hash(seed, 71)) * .13;
            double fall = unit(seed) - time * speed / 8;
            fall -= Math.floor(fall);
            float alpha = visibility * (float)Math.clamp((RADIUS - distance) / 3, 0, 1);
            for (int slice = -1; slice <= 1 && lastStreaks < LIMIT; slice++) {
                float y = (float)((cy + slice) * 8 + fall * 8 - camera.y);
                if (y < -6 || y > 10) continue;
                // 雨丝继续穿过建筑表面；普通深度测试只遮挡不在当前房间里的部分。
                streak(vertices, matrix, (float)rx, y, (float)rz, sx, sz, length, alpha);
                lastStreaks++;
            }
        }
        BUFFER.endBatch();
        if (lastStreaks > 0) frames++;
    }

    private static int hash(int x, int z) {
        int value = x * 0x1f123bb5 ^ z * 0x5f356495;
        value ^= value >>> 16; value *= 0x7feb352d; value ^= value >>> 15;
        return value;
    }
    private static double unit(int value) { return (value & 0xFFFFFF) / 16777216D; }
    private static void streak(VertexConsumer v, Matrix4f m, float x, float y, float z,
                               float sx, float sz, float length, float alpha) {
        v.addVertex(m, x - sx, y + length, z - sz).setColor(151, 10, 32, (int)(alpha * 32));
        v.addVertex(m, x - sx, y, z - sz).setColor(193, 18, 43, (int)(alpha * 170));
        v.addVertex(m, x + sx, y, z + sz).setColor(193, 18, 43, (int)(alpha * 170));
        v.addVertex(m, x + sx, y + length, z + sz).setColor(151, 10, 32, (int)(alpha * 32));
    }
}
