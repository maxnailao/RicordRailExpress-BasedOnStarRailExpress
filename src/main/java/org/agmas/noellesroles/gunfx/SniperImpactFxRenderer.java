package org.agmas.noellesroles.gunfx;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * 狙击枪 6 类材质高写实自定义 3D 着弹特效渲染器（纯自定义 OpenGL 几何，零原版粒子，零 Mixin）。
 * <ul>
 *   <li><b>GLASS（玻璃/冰）</b>：26 片高折射 3D 翻滚尖锐玻璃晶渣（带镜面高光闪烁）+ 冰白破碎星闪 + 10 射线蛛网裂纹贴花；</li>
 *   <li><b>SNOW（雪地/雪块）</b>：高动能冲天锥形雪雾羽流（多层柔边径向雪粉云）+ 22 块 3D 冰蓝阴影雪团喷溅 + 表面粉雪冲击波与雪坑；</li>
 *   <li><b>METAL（金属/钢板/铁栏）</b>：沿真实反射角喷射的 28 道高速炽白/金红跳弹长弧火星 + 金属击穿炽白闪光 + 焦灼刮痕弹坑与冷却余烬；</li>
 *   <li><b>WOOD（木板/原木）</b>：24 根真实修长 3D 飞旋木刺碎片（按命中木种着色）+ 暖木屑粉尘云 + 放射状木纹撕裂弹孔；</li>
 *   <li><b>GROUND（泥土/草地/沙砾）</b>：战地风 V 形高扬尘土羽流 + 24 块翻滚土块碎石抛射 + 贴地冲击尘环 + 翻土弹坑；</li>
 *   <li><b>WALL（砖石/混凝土墙面）</b>：22 块带立体受光面的崩落碎石砖块 + 12 道硬石短火花 + 墙灰粉尘羽流 + 焦黑弹孔/裂缝与红热余烬。</li>
 * </ul>
 */
public final class SniperImpactFxRenderer {

    private static final int MAX_ACTIVE_BURSTS = 36;
    private static final int MAX_ACTIVE_DECALS = 56;
    private static final int DECAL_LIFE_TICKS = 160;

    private static final List<ImpactBurst> BURSTS = new ArrayList<>();
    private static final List<MaterialDecal> DECALS = new ArrayList<>();

    private enum ShardKind {
        GLASS_TRIANGLE,
        SNOW_CLUMP,
        WOOD_SPLINTER,
        ROCK_CHUNK
    }

    private record Shard(
            Vec3 vel,
            float sizeX, float sizeY, float sizeZ,
            float rotInit, float rotSpeed,
            float axisYaw, float axisPitch,
            float gravity, float drag,
            float r, float g, float b, float alpha,
            float lifeTicks,
            ShardKind kind,
            boolean specularGlint
    ) {
    }

    private record PlumePuff(
            Vec3 offset,
            Vec3 vel,
            float startRadius, float endRadius,
            float drag, float riseAccel,
            float r, float g, float b, float maxAlpha,
            float delayTicks, float lifeTicks
    ) {
    }

    private record SparkStreak(
            Vec3 vel,
            float gravity, float drag,
            float streakScale, float width,
            float r0, float g0, float b0,
            float r1, float g1, float b1,
            float lifeTicks
    ) {
    }

    private record ImpactBurst(
            Vec3 pos,
            Vec3 normal,
            Vec3 tangent,
            Vec3 bitangent,
            Vec3 reflectDir,
            GunTracers.ImpactMaterial material,
            long startGameTime,
            float totalLifeTicks,
            List<Shard> shards,
            List<PlumePuff> puffs,
            List<SparkStreak> sparks
    ) {
    }

    private record MaterialDecal(
            Vec3 pos,
            Direction face,
            GunTracers.ImpactMaterial material,
            float r, float g, float b,
            long startGameTime,
            long expireGameTime,
            long seed
    ) {
    }

    private SniperImpactFxRenderer() {
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(SniperImpactFxS2CPacket.ID, (payload, context) ->
                context.client().execute(() -> onPacket(payload)));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clear());
        WorldRenderEvents.AFTER_TRANSLUCENT.register(SniperImpactFxRenderer::render);
    }

    public static void clear() {
        BURSTS.clear();
        DECALS.clear();
    }

    private static void onPacket(SniperImpactFxS2CPacket packet) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        long now = mc.level.getGameTime();
        Direction[] dirs = Direction.values();
        Direction face = dirs[Mth.clamp(packet.faceOrdinal(), 0, dirs.length - 1)];
        GunTracers.ImpactMaterial[] mats = GunTracers.ImpactMaterial.values();
        GunTracers.ImpactMaterial mat = mats[Mth.clamp(packet.materialOrdinal(), 0, mats.length - 1)];

        Vec3 pos = new Vec3(packet.x(), packet.y(), packet.z());
        Vec3 normal = new Vec3(face.getStepX(), face.getStepY(), face.getStepZ());
        Vec3 tangent = Math.abs(normal.y) > 0.9D
                ? new Vec3(1.0D, 0.0D, 0.0D)
                : new Vec3(0.0D, 1.0D, 0.0D).cross(normal).normalize();
        Vec3 bitangent = normal.cross(tangent).normalize();

        Vec3 inDir = new Vec3(packet.inX(), packet.inY(), packet.inZ());
        if (inDir.lengthSqr() < 1.0E-5D) {
            inDir = normal.scale(-1.0D);
        } else {
            inDir = inDir.normalize();
        }
        Vec3 reflect = inDir.subtract(normal.scale(2.0D * inDir.dot(normal)));
        reflect = reflect.lengthSqr() < 1.0E-4D ? normal : reflect.normalize();

        float tintR = ((packet.blockTintRgb() >> 16) & 0xFF) / 255.0F;
        float tintG = ((packet.blockTintRgb() >> 8) & 0xFF) / 255.0F;
        float tintB = (packet.blockTintRgb() & 0xFF) / 255.0F;
        boolean hasValidTint = packet.blockTintRgb() != 0;

        FastRng rng = new FastRng(packet.seed() ^ (now * 0x9E3779B97F4A7C15L));

        List<Shard> shards = new ArrayList<>();
        List<PlumePuff> puffs = new ArrayList<>();
        List<SparkStreak> sparks = new ArrayList<>();
        float totalLife = 36.0F;

        switch (mat) {
            case GLASS -> {
                totalLife = 32.0F;
                float gr = hasValidTint ? Mth.lerp(0.35F, 0.88F, tintR) : 0.86F;
                float gg = hasValidTint ? Mth.lerp(0.35F, 0.97F, tintG) : 0.97F;
                float gb = hasValidTint ? Mth.lerp(0.35F, 1.00F, tintB) : 1.00F;

                // 26 片高折射 3D 翻滚尖锐玻璃碎片（带随机高光闪烁）
                for (int i = 0; i < 26; i++) {
                    Vec3 dir = sampleCone(normal, tangent, bitangent, rng, 0.25F, 1.15F);
                    // 少量玻璃渣穿透惯性微偏反射角
                    if (i % 4 == 0) {
                        dir = dir.scale(0.65D).add(reflect.scale(0.35D)).normalize();
                    }
                    float speed = 0.14F + rng.nextFloat() * 0.34F;
                    float sx = 0.025F + rng.nextFloat() * 0.055F;
                    float sy = 0.045F + rng.nextFloat() * 0.095F;
                    shards.add(new Shard(
                            dir.scale(speed),
                            sx, sy, 0.008F,
                            rng.nextFloat() * Mth.TWO_PI,
                            (rng.nextBoolean() ? 1.0F : -1.0F) * (0.35F + rng.nextFloat() * 0.65F),
                            rng.nextFloat() * Mth.TWO_PI,
                            rng.nextFloat() * Mth.PI,
                            0.026F, 0.025F,
                            gr, gg, gb, 0.78F + rng.nextFloat() * 0.18F,
                            18.0F + rng.nextFloat() * 14.0F,
                            ShardKind.GLASS_TRIANGLE,
                            true));
                }
                // 6 团细腻晶白玻璃粉尘瞬雾
                for (int i = 0; i < 6; i++) {
                    Vec3 dir = sampleCone(normal, tangent, bitangent, rng, 0.30F, 0.95F);
                    puffs.add(new PlumePuff(
                            normal.scale(0.03D),
                            dir.scale(0.04F + rng.nextFloat() * 0.07F),
                            0.06F, 0.30F + rng.nextFloat() * 0.16F,
                            0.14F, -0.002F,
                            0.90F, 0.97F, 1.00F, 0.34F,
                            0.0F, 13.0F + rng.nextFloat() * 6.0F));
                }
                // 8 道极短冰晶碎闪光针
                for (int i = 0; i < 8; i++) {
                    Vec3 dir = sampleCone(normal, tangent, bitangent, rng, 0.35F, 1.10F);
                    sparks.add(new SparkStreak(
                            dir.scale(0.20F + rng.nextFloat() * 0.25F),
                            0.015F, 0.06F, 0.95F, 0.008F,
                            1.00F, 1.00F, 1.00F,
                            0.72F, 0.94F, 1.00F,
                            6.5F + rng.nextFloat() * 4.0F));
                }
            }
            case SNOW -> {
                totalLife = 40.0F;
                // 22 块 3D 翻滚白雪团与冰粒（亮白受光面 + 极地冰蓝背阴面）
                for (int i = 0; i < 22; i++) {
                    Vec3 dir = sampleCone(normal, tangent, bitangent, rng, 0.12F, 0.88F);
                    float speed = 0.14F + rng.nextFloat() * 0.32F;
                    float s = 0.026F + rng.nextFloat() * 0.052F;
                    shards.add(new Shard(
                            dir.scale(speed).add(0.0D, 0.05D, 0.0D),
                            s, s * (0.75F + rng.nextFloat() * 0.45F), s,
                            rng.nextFloat() * Mth.TWO_PI,
                            (rng.nextBoolean() ? 1.0F : -1.0F) * (0.18F + rng.nextFloat() * 0.36F),
                            rng.nextFloat() * Mth.TWO_PI,
                            rng.nextFloat() * Mth.PI,
                            0.025F, 0.032F,
                            0.94F, 0.98F, 1.00F, 0.95F,
                            18.0F + rng.nextFloat() * 14.0F,
                            ShardKind.SNOW_CLUMP,
                            false));
                }
                // 11 团高动能冲天锥形雪雾羽流（越靠外扩散越大、缓缓下沉）
                for (int i = 0; i < 11; i++) {
                    boolean coreJet = i < 5;
                    Vec3 dir = sampleCone(normal, tangent, bitangent, rng,
                            coreJet ? 0.04F : 0.35F, coreJet ? 0.38F : 0.95F);
                    float speed = coreJet
                            ? (0.14F + rng.nextFloat() * 0.16F)
                            : (0.06F + rng.nextFloat() * 0.10F);
                    puffs.add(new PlumePuff(
                            normal.scale(0.04D + i * 0.015D),
                            dir.scale(speed),
                            coreJet ? 0.09F : 0.12F,
                            coreJet ? (0.48F + rng.nextFloat() * 0.24F) : (0.58F + rng.nextFloat() * 0.28F),
                            0.10F, -0.0045F,
                            0.93F, 0.97F, 1.00F, coreJet ? 0.56F : 0.44F,
                            i * 0.25F, 24.0F + rng.nextFloat() * 14.0F));
                }
            }
            case METAL -> {
                totalLife = 28.0F;
                // 28 道沿真实反射角 R 喷射的高速炽白-熔金-暗红跳弹长弧火星！
                for (int i = 0; i < 28; i++) {
                    boolean primaryRicochet = i < 18;
                    Vec3 baseAxis = primaryRicochet ? reflect : normal;
                    Vec3 uR = Math.abs(baseAxis.y) > 0.9D
                            ? new Vec3(1.0D, 0.0D, 0.0D)
                            : new Vec3(0.0D, 1.0D, 0.0D).cross(baseAxis).normalize();
                    Vec3 vR = baseAxis.cross(uR).normalize();
                    Vec3 dir = sampleCone(baseAxis, uR, vR, rng,
                            primaryRicochet ? 0.05F : 0.25F,
                            primaryRicochet ? 0.48F : 1.05F);
                    float speed = primaryRicochet
                            ? (0.34F + rng.nextFloat() * 0.52F)
                            : (0.16F + rng.nextFloat() * 0.28F);
                    sparks.add(new SparkStreak(
                            dir.scale(speed),
                            0.022F, 0.032F,
                            primaryRicochet ? 1.65F : 1.05F,
                            primaryRicochet ? 0.0135F : 0.0095F,
                            1.00F, 0.98F, 0.82F,
                            1.00F, 0.42F, 0.06F,
                            9.0F + rng.nextFloat() * 11.0F));
                }
                // 5 团淡蓝灰金属灼烧青烟
                for (int i = 0; i < 5; i++) {
                    Vec3 dir = sampleCone(normal, tangent, bitangent, rng, 0.15F, 0.72F);
                    puffs.add(new PlumePuff(
                            normal.scale(0.03D),
                            dir.scale(0.04F + rng.nextFloat() * 0.05F).add(0.0D, 0.02D, 0.0D),
                            0.06F, 0.34F + rng.nextFloat() * 0.16F,
                            0.11F, 0.0025F,
                            0.62F, 0.66F, 0.72F, 0.30F,
                            0.4F + i * 0.35F, 18.0F + rng.nextFloat() * 10.0F));
                }
            }
            case WOOD -> {
                totalLife = 36.0F;
                float wr = hasValidTint ? Mth.clamp(tintR * 1.15F, 0.38F, 0.86F) : 0.66F;
                float wg = hasValidTint ? Mth.clamp(tintG * 1.12F, 0.24F, 0.68F) : 0.48F;
                float wb = hasValidTint ? Mth.clamp(tintB * 1.08F, 0.12F, 0.45F) : 0.28F;

                // 24 根真实修长 3D 飞旋木刺与崩裂木屑（长细比例，交替外皮与新鲜浅色内木色）
                for (int i = 0; i < 24; i++) {
                    Vec3 dir = sampleCone(normal, tangent, bitangent, rng, 0.14F, 1.00F);
                    float speed = 0.14F + rng.nextFloat() * 0.32F;
                    boolean freshInner = (i % 3 == 0);
                    float sr = freshInner ? Mth.lerp(0.45F, wr, 0.92F) : wr;
                    float sg = freshInner ? Mth.lerp(0.45F, wg, 0.78F) : wg;
                    float sb = freshInner ? Mth.lerp(0.45F, wb, 0.54F) : wb;
                    shards.add(new Shard(
                            dir.scale(speed).add(0.0D, 0.04D, 0.0D),
                            0.014F + rng.nextFloat() * 0.014F,
                            0.085F + rng.nextFloat() * 0.145F,
                            0.012F + rng.nextFloat() * 0.012F,
                            rng.nextFloat() * Mth.TWO_PI,
                            (rng.nextBoolean() ? 1.0F : -1.0F) * (0.32F + rng.nextFloat() * 0.55F),
                            rng.nextFloat() * Mth.TWO_PI,
                            rng.nextFloat() * Mth.PI,
                            0.024F, 0.028F,
                            sr, sg, sb, 0.98F,
                            18.0F + rng.nextFloat() * 14.0F,
                            ShardKind.WOOD_SPLINTER,
                            false));
                }
                // 8 团暖棕干燥木屑粉尘云
                for (int i = 0; i < 8; i++) {
                    Vec3 dir = sampleCone(normal, tangent, bitangent, rng, 0.15F, 0.85F);
                    puffs.add(new PlumePuff(
                            normal.scale(0.03D),
                            dir.scale(0.05F + rng.nextFloat() * 0.08F),
                            0.07F, 0.36F + rng.nextFloat() * 0.20F,
                            0.12F, -0.002F,
                            Mth.lerp(0.35F, wr, 0.82F), Mth.lerp(0.35F, wg, 0.70F), Mth.lerp(0.35F, wb, 0.52F),
                            0.42F,
                            i * 0.2F, 20.0F + rng.nextFloat() * 10.0F));
                }
            }
            case GROUND -> {
                totalLife = 42.0F;
                float dr = hasValidTint ? Mth.clamp(tintR * 0.95F, 0.28F, 0.78F) : 0.48F;
                float dg = hasValidTint ? Mth.clamp(tintG * 0.92F, 0.24F, 0.72F) : 0.38F;
                float db = hasValidTint ? Mth.clamp(tintB * 0.88F, 0.16F, 0.56F) : 0.26F;

                // 24 块沉重翻滚泥土团与碎砾（高抛重落）
                for (int i = 0; i < 24; i++) {
                    Vec3 dir = sampleCone(normal, tangent, bitangent, rng, 0.08F, 0.78F);
                    float speed = 0.18F + rng.nextFloat() * 0.36F;
                    float s = 0.025F + rng.nextFloat() * 0.048F;
                    float shade = 0.78F + rng.nextFloat() * 0.32F;
                    shards.add(new Shard(
                            dir.scale(speed).add(0.0D, 0.06D, 0.0D),
                            s, s * (0.7F + rng.nextFloat() * 0.5F), s,
                            rng.nextFloat() * Mth.TWO_PI,
                            (rng.nextBoolean() ? 1.0F : -1.0F) * (0.20F + rng.nextFloat() * 0.40F),
                            rng.nextFloat() * Mth.TWO_PI,
                            rng.nextFloat() * Mth.PI,
                            0.032F, 0.024F,
                            Mth.clamp(dr * shade, 0.1F, 1.0F),
                            Mth.clamp(dg * shade, 0.1F, 1.0F),
                            Mth.clamp(db * shade, 0.1F, 1.0F),
                            0.98F,
                            20.0F + rng.nextFloat() * 14.0F,
                            ShardKind.ROCK_CHUNK,
                            false));
                }
                // 12 团战地风高耸 V 形扬尘土柱
                for (int i = 0; i < 12; i++) {
                    boolean jet = i < 6;
                    Vec3 dir = sampleCone(normal, tangent, bitangent, rng,
                            jet ? 0.04F : 0.35F, jet ? 0.34F : 0.92F);
                    float speed = jet ? (0.14F + rng.nextFloat() * 0.17F) : (0.06F + rng.nextFloat() * 0.09F);
                    puffs.add(new PlumePuff(
                            normal.scale(0.04D + i * 0.015D),
                            dir.scale(speed),
                            0.10F, jet ? (0.54F + rng.nextFloat() * 0.28F) : (0.62F + rng.nextFloat() * 0.32F),
                            0.095F, -0.0032F,
                            Mth.lerp(0.35F, dr, 0.72F), Mth.lerp(0.35F, dg, 0.65F), Mth.lerp(0.35F, db, 0.54F),
                            jet ? 0.54F : 0.42F,
                            i * 0.25F, 26.0F + rng.nextFloat() * 14.0F));
                }
            }
            case WALL -> {
                totalLife = 40.0F;
                float wr = hasValidTint ? Mth.clamp(tintR * 1.05F, 0.36F, 0.88F) : 0.62F;
                float wg = hasValidTint ? Mth.clamp(tintG * 1.05F, 0.36F, 0.88F) : 0.62F;
                float wb = hasValidTint ? Mth.clamp(tintB * 1.05F, 0.36F, 0.88F) : 0.64F;

                // 22 块带 3D 受光棱角的砖石/混凝土崩落碎块
                for (int i = 0; i < 22; i++) {
                    Vec3 dir = sampleCone(normal, tangent, bitangent, rng, 0.12F, 0.95F);
                    float speed = 0.15F + rng.nextFloat() * 0.34F;
                    float s = 0.022F + rng.nextFloat() * 0.044F;
                    float shade = 0.75F + rng.nextFloat() * 0.35F;
                    shards.add(new Shard(
                            dir.scale(speed).add(0.0D, 0.04D, 0.0D),
                            s, s * (0.65F + rng.nextFloat() * 0.55F), s * (0.75F + rng.nextFloat() * 0.4F),
                            rng.nextFloat() * Mth.TWO_PI,
                            (rng.nextBoolean() ? 1.0F : -1.0F) * (0.28F + rng.nextFloat() * 0.50F),
                            rng.nextFloat() * Mth.TWO_PI,
                            rng.nextFloat() * Mth.PI,
                            0.030F, 0.022F,
                            Mth.clamp(wr * shade, 0.15F, 1.0F),
                            Mth.clamp(wg * shade, 0.15F, 1.0F),
                            Mth.clamp(wb * shade, 0.15F, 1.0F),
                            0.98F,
                            20.0F + rng.nextFloat() * 14.0F,
                            ShardKind.ROCK_CHUNK,
                            false));
                }
                // 12 道砖石撞击短炽热火星
                for (int i = 0; i < 12; i++) {
                    Vec3 dir = sampleCone(normal, tangent, bitangent, rng, 0.18F, 0.92F);
                    sparks.add(new SparkStreak(
                            dir.scale(0.20F + rng.nextFloat() * 0.32F),
                            0.024F, 0.042F, 1.05F, 0.010F,
                            1.00F, 0.92F, 0.58F,
                            1.00F, 0.42F, 0.08F,
                            7.0F + rng.nextFloat() * 6.0F));
                }
                // 10 团混凝土墙灰粉尘羽流
                for (int i = 0; i < 10; i++) {
                    Vec3 dir = sampleCone(normal, tangent, bitangent, rng, 0.12F, 0.88F);
                    puffs.add(new PlumePuff(
                            normal.scale(0.03D),
                            dir.scale(0.05F + rng.nextFloat() * 0.10F),
                            0.08F, 0.46F + rng.nextFloat() * 0.28F,
                            0.11F, -0.0025F,
                            Mth.lerp(0.45F, wr, 0.82F), Mth.lerp(0.45F, wg, 0.82F), Mth.lerp(0.45F, wb, 0.82F),
                            0.46F,
                            i * 0.25F, 24.0F + rng.nextFloat() * 14.0F));
                }
            }
        }

        if (BURSTS.size() >= MAX_ACTIVE_BURSTS) {
            BURSTS.removeFirst();
        }
        BURSTS.add(new ImpactBurst(pos, normal, tangent, bitangent, reflect, mat, now, totalLife, shards, puffs, sparks));

        if (DECALS.size() >= MAX_ACTIVE_DECALS) {
            DECALS.removeFirst();
        }
        Vec3 decalPos = pos.add(normal.scale(0.008D));
        DECALS.add(new MaterialDecal(decalPos, face, mat,
                hasValidTint ? tintR : 0.65F,
                hasValidTint ? tintG : 0.65F,
                hasValidTint ? tintB : 0.65F,
                now, now + DECAL_LIFE_TICKS, packet.seed()));
    }

    private static void render(WorldRenderContext context) {
        if (BURSTS.isEmpty() && DECALS.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            clear();
            return;
        }
        long now = mc.level.getGameTime();
        float partialTick = mc.getTimer().getGameTimeDeltaPartialTick(true);
        Vec3 camPos = context.camera().getPosition();
        PoseStack poseStack = context.matrixStack();
        if (poseStack == null) {
            return;
        }
        Matrix4f mat = poseStack.last().pose();

        // 相机右向与上向基向量（用于柔和粉尘/雪雾体积云）
        Vec3 camLook = new Vec3(context.camera().getLookVector());
        Vec3 camUp = new Vec3(context.camera().getUpVector());
        Vec3 camRight = camLook.cross(camUp);
        if (camRight.lengthSqr() < 1.0E-5D) {
            camRight = new Vec3(1.0D, 0.0D, 0.0D);
        } else {
            camRight = camRight.normalize();
        }
        camUp = camRight.cross(camLook).normalize();

        // Pass 1: 半透明表面弹痕贴花 + 3D 翻滚碎片 + 柔和粉尘/雪雾羽流（标准 Alpha 混合）
        renderAlphaPass(mat, camPos, camRight, camUp, now, partialTick);

        // Pass 2: 发光撞击星爆 + 表面冲击波 + 炽热跳弹流光火星（叠加光效 Additive Blend）
        renderAdditivePass(mat, camPos, now, partialTick);
    }

    private static void renderAlphaPass(Matrix4f mat, Vec3 camPos, Vec3 camRight, Vec3 camUp,
            long now, float partialTick) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        BufferBuilder bb = Tesselator.getInstance()
                .begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        boolean any = false;

        // 1A. 6 类材质持久 3D 表面弹痕贴花
        for (Iterator<MaterialDecal> it = DECALS.iterator(); it.hasNext();) {
            MaterialDecal d = it.next();
            if (d.expireGameTime() <= now) {
                it.remove();
                continue;
            }
            float age = Math.max(0.0F, (now - d.startGameTime()) + partialTick);
            float rem = Math.max(0.0F, (d.expireGameTime() - now) - partialTick);
            float fade = rem < 30.0F ? Mth.clamp(rem / 30.0F, 0.0F, 1.0F) : 1.0F;
            emitDecal(bb, mat, d, camPos, age, fade);
            any = true;
        }

        // 1B. 3D 翻滚碎片 + 柔和体积粉尘/雪雾羽流
        for (Iterator<ImpactBurst> it = BURSTS.iterator(); it.hasNext();) {
            ImpactBurst burst = it.next();
            float age = (now - burst.startGameTime()) + partialTick;
            if (age > burst.totalLifeTicks()) {
                it.remove();
                continue;
            }
            Vec3 origin = burst.pos().subtract(camPos);

            // 翻滚 3D 碎片
            for (Shard s : burst.shards()) {
                if (age >= s.lifeTicks()) continue;
                float st = age / s.lifeTicks();
                float dragFactor = (1.0F - (float) Math.exp(-s.drag() * age * 2.4F)) / Math.max(0.001F, s.drag() * 2.4F);
                Vec3 p = origin.add(s.vel().scale(dragFactor)).add(0.0D, -0.5D * s.gravity() * age * age, 0.0D);
                float fade = st > 0.70F ? (1.0F - (st - 0.70F) / 0.30F) : 1.0F;
                float alpha = s.alpha() * fade;
                if (alpha <= 0.02F) continue;
                emitShard3D(bb, mat, p, s, age, alpha);
                any = true;
            }

            // 多层柔边径向粉尘/雪雾云团
            for (PlumePuff puff : burst.puffs()) {
                float pAge = age - puff.delayTicks();
                if (pAge < 0.0F || pAge >= puff.lifeTicks()) continue;
                float pt = pAge / puff.lifeTicks();
                float ease = 1.0F - (1.0F - pt) * (1.0F - pt);
                float dragFactor = (1.0F - (float) Math.exp(-puff.drag() * pAge * 2.2F)) / Math.max(0.001F, puff.drag() * 2.2F);
                Vec3 p = origin.add(puff.offset())
                        .add(puff.vel().scale(dragFactor))
                        .add(0.0D, 0.5D * puff.riseAccel() * pAge * pAge, 0.0D);
                float radius = Mth.lerp(ease, puff.startRadius(), puff.endRadius());
                float fadeIn = Mth.clamp(pt * 6.0F, 0.0F, 1.0F);
                float fadeOut = (1.0F - pt) * (1.0F - pt);
                float alpha = puff.maxAlpha() * fadeIn * fadeOut;
                if (alpha <= 0.01F) continue;
                emitSoftPuff(bb, mat, p, camRight, camUp, radius, puff.r(), puff.g(), puff.b(), alpha);
                any = true;
            }
        }

        if (any) {
            MeshData mesh = bb.build();
            if (mesh != null) {
                BufferUploader.drawWithShader(mesh);
            }
        } else {
            MeshData mesh = bb.build();
            if (mesh != null) {
                mesh.close();
            }
        }

        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    private static void renderAdditivePass(Matrix4f mat, Vec3 camPos, long now, float partialTick) {
        if (BURSTS.isEmpty()) {
            return;
        }
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(
                GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        BufferBuilder bb = Tesselator.getInstance()
                .begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        boolean any = false;

        for (ImpactBurst burst : BURSTS) {
            float age = (now - burst.startGameTime()) + partialTick;
            if (age < 0.0F || age > burst.totalLifeTicks()) {
                continue;
            }
            Vec3 origin = burst.pos().subtract(camPos);
            Vec3 n = burst.normal();
            Vec3 u = burst.tangent();
            Vec3 v = burst.bitangent();

            // 2A. 材质专属瞬态冲击波环 & 撞击闪光
            if (age < 6.5F) {
                float ft = age / 6.5F;
                float fAlpha = (1.0F - ft) * (1.0F - ft);
                float ease = 1.0F - (1.0F - ft) * (1.0F - ft);
                Vec3 surf = origin.add(n.scale(0.015D));

                switch (burst.material()) {
                    case METAL -> {
                        // 金属强烈炽白金撞击闪光 + 紧致跳弹冲击环
                        emitSurfaceRing(bb, mat, surf, u, v, Mth.lerp(ease, 0.05F, 0.52F),
                                0.032F * (1.0F - 0.5F * ft), 1.00F, 0.86F, 0.36F, 0.95F * fAlpha);
                        if (age < 3.5F) {
                            float st = age / 3.5F;
                            float sa = (1.0F - st) * (1.0F - st);
                            emitStarCross(bb, mat, origin.add(n.scale(0.04D)), u, v, n,
                                    Mth.lerp(st, 0.24F, 0.58F), 0.032F, 1.00F, 0.94F, 0.68F, sa);
                        }
                        any = true;
                    }
                    case GLASS -> {
                        // 玻璃锐利冰白星闪 + 折射碎裂环
                        emitSurfaceRing(bb, mat, surf, u, v, Mth.lerp(ease, 0.04F, 0.42F),
                                0.022F * (1.0F - 0.5F * ft), 0.86F, 0.98F, 1.00F, 0.82F * fAlpha);
                        if (age < 3.2F) {
                            float st = age / 3.2F;
                            float sa = (1.0F - st) * (1.0F - st);
                            emitStarCross(bb, mat, origin.add(n.scale(0.03D)), u, v, n,
                                    Mth.lerp(st, 0.16F, 0.42F), 0.020F, 0.90F, 0.99F, 1.00F, sa * 0.90F);
                        }
                        any = true;
                    }
                    case SNOW -> {
                        // 雪地贴面冰白粉雪冲击波环
                        emitSurfaceRing(bb, mat, surf, u, v, Mth.lerp(ease, 0.08F, 0.68F),
                                0.055F * (1.0F - 0.4F * ft), 0.88F, 0.96F, 1.00F, 0.42F * fAlpha);
                        any = true;
                    }
                    case WALL -> {
                        // 墙面紧凑撞击火星闪 + 贴墙灰浪环
                        emitSurfaceRing(bb, mat, surf, u, v, Mth.lerp(ease, 0.06F, 0.46F),
                                0.026F * (1.0F - 0.5F * ft), 1.00F, 0.82F, 0.46F, 0.62F * fAlpha);
                        if (age < 2.8F) {
                            float st = age / 2.8F;
                            emitStarCross(bb, mat, origin.add(n.scale(0.03D)), u, v, n,
                                    Mth.lerp(st, 0.14F, 0.34F), 0.022F, 1.00F, 0.86F, 0.48F, (1.0F - st) * 0.85F);
                        }
                        any = true;
                    }
                    case GROUND -> {
                        // 地面低空尘浪环
                        emitSurfaceRing(bb, mat, surf, u, v, Mth.lerp(ease, 0.08F, 0.62F),
                                0.048F * (1.0F - 0.4F * ft), 0.80F, 0.72F, 0.56F, 0.30F * fAlpha);
                        any = true;
                    }
                    case WOOD -> {
                        // 木材短促木刺冲击微环
                        emitSurfaceRing(bb, mat, surf, u, v, Mth.lerp(ease, 0.04F, 0.34F),
                                0.022F * (1.0F - 0.5F * ft), 0.95F, 0.80F, 0.52F, 0.38F * fAlpha);
                        any = true;
                    }
                }
            }

            // 2B. 高速 3D 炽热流光火花（金属跳弹长弧 / 砖石短火星 / 玻璃晶闪）
            for (SparkStreak sp : burst.sparks()) {
                if (age >= sp.lifeTicks()) continue;
                float st = age / sp.lifeTicks();
                float fade = (1.0F - st) * (1.0F - st);
                float dragFactor = (1.0F - (float) Math.exp(-sp.drag() * age * 2.5F)) / Math.max(0.001F, sp.drag() * 2.5F);
                Vec3 tip = origin.add(sp.vel().scale(dragFactor)).add(0.0D, -0.5D * sp.gravity() * age * age, 0.0D);

                // 计算当前瞬时速度方向作为火光拉丝尾迹方向
                float decayVel = (float) Math.exp(-sp.drag() * age * 2.5F);
                Vec3 curVel = sp.vel().scale(decayVel).add(0.0D, -sp.gravity() * age, 0.0D);
                double velLen = curVel.length();
                if (velLen < 0.01D) continue;
                double streakLen = Math.min(0.68D, velLen * sp.streakScale() * (1.0D - 0.35D * st));
                Vec3 tail = tip.subtract(curVel.scale(streakLen / velLen));

                float r = Mth.lerp(st, sp.r0(), sp.r1());
                float g = Mth.lerp(st, sp.g0(), sp.g1());
                float b = Mth.lerp(st, sp.b0(), sp.b1());
                float w = sp.width() * (1.0F - 0.40F * st);

                // 外层炽光晕 + 内层炽白细核
                emitCameraRibbon(bb, mat, tail, tip, w * 1.65F, r, g, b, 0.0F, 0.55F * fade);
                emitCameraRibbon(bb, mat, tail, tip, w * 0.72F, 1.00F, 0.98F, 0.88F, 0.06F * fade, 0.98F * fade);
                any = true;
            }
        }

        if (any) {
            MeshData mesh = bb.build();
            if (mesh != null) {
                BufferUploader.drawWithShader(mesh);
            }
        } else {
            MeshData mesh = bb.build();
            if (mesh != null) {
                mesh.close();
            }
        }

        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    /** 绘制单个 3D 翻滚多面体碎片（带真实方向受光面与玻璃高光闪） */
    private static void emitShard3D(BufferBuilder bb, Matrix4f mat, Vec3 center, Shard s, float age, float alpha) {
        float angle = s.rotInit() + s.rotSpeed() * age;
        float ca = Mth.cos(angle);
        float sa = Mth.sin(angle);
        float cy = Mth.cos(s.axisYaw());
        float sy = Mth.sin(s.axisYaw());
        float cp = Mth.cos(s.axisPitch());
        float sp = Mth.sin(s.axisPitch());

        // 构造翻滚局部正交三轴
        Vec3 e1 = new Vec3(cy * ca - sy * sp * sa, cp * sa, sy * ca + cy * sp * sa);
        Vec3 e2 = new Vec3(-cy * sa - sy * sp * ca, cp * ca, -sy * sa + cy * sp * ca);
        Vec3 e3 = e1.cross(e2);

        float r = s.r();
        float g = s.g();
        float b = s.b();

        if (s.kind() == ShardKind.GLASS_TRIANGLE) {
            // 玻璃尖锐三角晶渣：翻滚至高光角时产生明亮镜面反光
            float glint = s.specularGlint() ? Math.max(0.0F, Mth.sin(angle * 2.2F)) : 0.0F;
            glint = glint * glint * glint * glint;
            float cr = Mth.lerp(glint, r, 1.00F);
            float cg = Mth.lerp(glint, g, 1.00F);
            float cb = Mth.lerp(glint, b, 1.00F);
            float ca2 = Math.min(1.0F, alpha + glint * 0.25F);

            Vec3 v0 = center.add(e2.scale(s.sizeY()));
            Vec3 v1 = center.add(e1.scale(-s.sizeX())).add(e2.scale(-s.sizeY() * 0.65F));
            Vec3 v2 = center.add(e1.scale(s.sizeX())).add(e2.scale(-s.sizeY() * 0.45F)).add(e3.scale(s.sizeZ()));
            tri(bb, mat, v0, v1, v2, cr, cg, cb, ca2);
            // 侧面折射亮边
            Vec3 v3 = center.add(e3.scale(s.sizeX() * 0.6F)).add(e2.scale(-s.sizeY() * 0.35F));
            tri(bb, mat, v0, v2, v3, cr * 0.90F, cg * 0.96F, Math.min(1.0F, cb * 1.05F), ca2 * 0.85F);
            return;
        }

        // 立体四面体/菱形块（雪团 / 木刺 / 碎石土块）：受光顶面更亮，背阴底面带冷暗阴影
        Vec3 top = center.add(e2.scale(s.sizeY()));
        Vec3 bot = center.add(e2.scale(-s.sizeY()));
        Vec3 pA = center.add(e1.scale(s.sizeX()));
        Vec3 pB = center.add(e3.scale(s.sizeZ()));
        Vec3 pC = center.add(e1.scale(-s.sizeX()));
        Vec3 pD = center.add(e3.scale(-s.sizeZ()));

        float darkR = (s.kind() == ShardKind.SNOW_CLUMP) ? 0.72F : r * 0.64F;
        float darkG = (s.kind() == ShardKind.SNOW_CLUMP) ? 0.84F : g * 0.64F;
        float darkB = (s.kind() == ShardKind.SNOW_CLUMP) ? 0.95F : b * 0.66F;

        float midR = (s.kind() == ShardKind.SNOW_CLUMP) ? 0.88F : r * 0.85F;
        float midG = (s.kind() == ShardKind.SNOW_CLUMP) ? 0.94F : g * 0.85F;
        float midB = (s.kind() == ShardKind.SNOW_CLUMP) ? 0.99F : b * 0.86F;

        // 上半锥 4 面（受光面）
        tri(bb, mat, top, pA, pB, r, g, b, alpha);
        tri(bb, mat, top, pB, pC, midR, midG, midB, alpha);
        tri(bb, mat, top, pC, pD, darkR, darkG, darkB, alpha);
        tri(bb, mat, top, pD, pA, midR, midG, midB, alpha);
        // 下半锥 4 面（背阴面）
        tri(bb, mat, bot, pB, pA, midR, midG, midB, alpha);
        tri(bb, mat, bot, pC, pB, darkR, darkG, darkB, alpha);
        tri(bb, mat, bot, pD, pC, darkR, darkG, darkB, alpha);
        tri(bb, mat, bot, pA, pD, midR, midG, midB, alpha);
    }

    /** 柔边径向衰减 3D 烟尘/雪雾云团（中心浓郁，边缘完全透明羽化，无硬方块感） */
    private static void emitSoftPuff(BufferBuilder bb, Matrix4f mat, Vec3 center,
            Vec3 camRight, Vec3 camUp, float radius, float r, float g, float b, float centerAlpha) {
        int segs = 10;
        float step = Mth.TWO_PI / segs;
        for (int i = 0; i < segs; i++) {
            float a0 = i * step;
            float a1 = (i + 1) * step;
            Vec3 p0 = center.add(camRight.scale(Mth.cos(a0) * radius)).add(camUp.scale(Mth.sin(a0) * radius));
            Vec3 p1 = center.add(camRight.scale(Mth.cos(a1) * radius)).add(camUp.scale(Mth.sin(a1) * radius));
            bb.addVertex(mat, (float) center.x, (float) center.y, (float) center.z).setColor(r, g, b, centerAlpha);
            bb.addVertex(mat, (float) p0.x, (float) p0.y, (float) p0.z).setColor(r, g, b, 0.0F);
            bb.addVertex(mat, (float) p1.x, (float) p1.y, (float) p1.z).setColor(r, g, b, 0.0F);
        }
    }

    /** 6 类材质专属 3D 表面弹痕贴花 */
    private static void emitDecal(BufferBuilder bb, Matrix4f mat, MaterialDecal d, Vec3 camPos, float age, float fade) {
        Vec3 center = d.pos().subtract(camPos);
        Vec3 n = new Vec3(d.face().getStepX(), d.face().getStepY(), d.face().getStepZ());
        Vec3 u = Math.abs(n.y) > 0.9D
                ? new Vec3(1.0D, 0.0D, 0.0D)
                : new Vec3(0.0D, 1.0D, 0.0D).cross(n).normalize();
        Vec3 v = n.cross(u).normalize();
        long hash = d.seed();

        switch (d.material()) {
            case GLASS -> {
                // 玻璃 10 射线蛛网裂纹 + 双断环 + 中心碎白点
                emitSurfaceDisc(bb, mat, center, u, v, 0.052F, 10,
                        0.92F, 0.98F, 1.00F, 0.90F * fade, 0.16F * fade);
                for (int i = 0; i < 10; i++) {
                    hash = hash * 6364136223846793005L + 1442695040888963407L;
                    float jitter = (((hash >>> 16) & 0xFF) / 255.0F - 0.5F) * 0.34F;
                    float len = 0.15F + (((hash >>> 24) & 0xFF) / 255.0F) * 0.17F;
                    float a = i * (Mth.TWO_PI / 10.0F) + jitter;
                    float midA = a + jitter * 0.45F;
                    Vec3 mid = onPlane(center, u, v, Mth.cos(midA) * len * 0.50F, Mth.sin(midA) * len * 0.50F);
                    Vec3 tip = onPlane(center, u, v, Mth.cos(a) * len, Mth.sin(a) * len);
                    emitCrack(bb, mat, center, mid, n, 0.0085F, 0.94F, 0.99F, 1.00F, 0.85F * fade, 0.58F * fade);
                    emitCrack(bb, mat, mid, tip, n, 0.0052F, 0.86F, 0.96F, 1.00F, 0.58F * fade, 0.04F * fade);
                }
                emitBrokenCrackRing(bb, mat, center, u, v, n, 0.090F, 0.0052F, 12, 0.90F, 0.98F, 1.00F, 0.62F * fade);
                emitBrokenCrackRing(bb, mat, center, u, v, n, 0.165F, 0.0040F, 14, 0.84F, 0.96F, 1.00F, 0.38F * fade);
            }
            case SNOW -> {
                // 雪地弹坑：外围翻起粉雪柔白晕 + 内层深邃冰蓝凹坑
                emitSurfaceDisc(bb, mat, center, u, v, 0.19F, 14,
                        0.96F, 0.99F, 1.00F, 0.52F * fade, 0.0F);
                emitSurfaceDisc(bb, mat, center.add(n.scale(0.002D)), u, v, 0.095F, 12,
                        0.46F, 0.60F, 0.76F, 0.70F * fade, 0.12F * fade);
                emitSurfaceDisc(bb, mat, center.add(n.scale(0.003D)), u, v, 0.042F, 10,
                        0.32F, 0.45F, 0.62F, 0.82F * fade, 0.25F * fade);
            }
            case METAL -> {
                // 金属弹痕：外层高温烟熏焦晕 + 刮白裸露钢芯 + 22 tick 冷却红热余烬
                emitSurfaceDisc(bb, mat, center, u, v, 0.145F, 14,
                        0.05F, 0.06F, 0.09F, 0.68F * fade, 0.0F);
                emitSurfaceDisc(bb, mat, center.add(n.scale(0.002D)), u, v, 0.056F, 10,
                        0.76F, 0.82F, 0.88F, 0.78F * fade, 0.20F * fade);
                emitSurfaceDisc(bb, mat, center.add(n.scale(0.003D)), u, v, 0.030F, 10,
                        0.03F, 0.03F, 0.04F, 0.92F * fade, 0.55F * fade);
                if (age < 22.0F) {
                    float ember = 1.0F - age / 22.0F;
                    emitSurfaceDisc(bb, mat, center.add(n.scale(0.005D)), u, v,
                            0.042F + 0.038F * ember, 10,
                            1.00F, 0.48F + 0.42F * ember, 0.12F * ember, 0.95F * ember, 0.0F);
                }
            }
            case WOOD -> {
                // 木材弹孔：新鲜浅木裂边 + 深黑弹洞 + 6 条木纹辐射裂缝
                emitSurfaceDisc(bb, mat, center, u, v, 0.11F, 12,
                        Mth.lerp(0.5F, d.r(), 0.90F), Mth.lerp(0.5F, d.g(), 0.76F), Mth.lerp(0.5F, d.b(), 0.52F),
                        0.68F * fade, 0.0F);
                emitSurfaceDisc(bb, mat, center.add(n.scale(0.002D)), u, v, 0.046F, 10,
                        0.07F, 0.04F, 0.02F, 0.92F * fade, 0.48F * fade);
                for (int i = 0; i < 6; i++) {
                    hash = hash * 6364136223846793005L + 1442695040888963407L;
                    float a = i * (Mth.TWO_PI / 6.0F) + (((hash >>> 16) & 0xFF) / 255.0F - 0.5F) * 0.4F;
                    float len = 0.09F + (((hash >>> 24) & 0xFF) / 255.0F) * 0.10F;
                    Vec3 tip = onPlane(center.add(n.scale(0.002D)), u, v, Mth.cos(a) * len, Mth.sin(a) * len);
                    emitCrack(bb, mat, center.add(n.scale(0.002D)), tip, n, 0.0075F,
                            0.14F, 0.09F, 0.05F, 0.78F * fade, 0.05F * fade);
                }
            }
            case GROUND -> {
                // 泥土弹坑：深色翻土凹坑 + 放射土渍晕
                emitSurfaceDisc(bb, mat, center, u, v, 0.18F, 14,
                        d.r() * 0.55F, d.g() * 0.52F, d.b() * 0.48F, 0.65F * fade, 0.0F);
                emitSurfaceDisc(bb, mat, center.add(n.scale(0.002D)), u, v, 0.068F, 10,
                        0.08F, 0.06F, 0.04F, 0.88F * fade, 0.35F * fade);
            }
            case WALL -> {
                // 砖石墙面弹孔：崩碎浅灰外缘 + 深黑弹坑 + 5 条石墙裂纹 + 12 tick 余烬
                emitSurfaceDisc(bb, mat, center, u, v, 0.14F, 12,
                        0.07F, 0.07F, 0.08F, 0.64F * fade, 0.0F);
                emitSurfaceDisc(bb, mat, center.add(n.scale(0.002D)), u, v, 0.052F, 10,
                        0.02F, 0.02F, 0.03F, 0.94F * fade, 0.52F * fade);
                for (int i = 0; i < 5; i++) {
                    hash = hash * 6364136223846793005L + 1442695040888963407L;
                    float a = i * (Mth.TWO_PI / 5.0F) + (((hash >>> 16) & 0xFF) / 255.0F - 0.5F) * 0.5F;
                    float len = 0.09F + (((hash >>> 24) & 0xFF) / 255.0F) * 0.10F;
                    Vec3 tip = onPlane(center.add(n.scale(0.002D)), u, v, Mth.cos(a) * len, Mth.sin(a) * len);
                    emitCrack(bb, mat, center.add(n.scale(0.002D)), tip, n, 0.0070F,
                            0.08F, 0.08F, 0.09F, 0.78F * fade, 0.06F * fade);
                }
                if (age < 12.0F) {
                    float ember = 1.0F - age / 12.0F;
                    emitSurfaceDisc(bb, mat, center.add(n.scale(0.004D)), u, v,
                            0.035F + 0.042F * ember, 10,
                            1.00F, 0.55F + 0.35F * ember, 0.16F * ember, 0.90F * ember, 0.0F);
                }
            }
        }
    }

    private static void emitStarCross(BufferBuilder bb, Matrix4f mat, Vec3 c, Vec3 u, Vec3 v, Vec3 n,
            float len, float width, float r, float g, float b, float alpha) {
        emitCameraRibbon(bb, mat, c, c.add(u.scale(len)), width, r, g, b, alpha, 0.0F);
        emitCameraRibbon(bb, mat, c, c.subtract(u.scale(len)), width, r, g, b, alpha, 0.0F);
        emitCameraRibbon(bb, mat, c, c.add(v.scale(len)), width, r, g, b, alpha, 0.0F);
        emitCameraRibbon(bb, mat, c, c.subtract(v.scale(len)), width, r, g, b, alpha, 0.0F);
        emitCameraRibbon(bb, mat, c, c.add(n.scale(len * 0.85F)), width * 0.85F, r, g, b, alpha, 0.0F);
    }

    private static void emitCameraRibbon(BufferBuilder bb, Matrix4f mat, Vec3 p0, Vec3 p1,
            float halfWidth, float r, float g, float b, float a0, float a1) {
        Vec3 seg = p1.subtract(p0);
        if (seg.lengthSqr() < 1.0E-7D) return;
        Vec3 mid = p0.add(p1).scale(0.5D);
        Vec3 side = seg.cross(mid);
        if (side.lengthSqr() < 1.0E-8D) {
            side = seg.cross(new Vec3(0.0D, 1.0D, 0.0D));
            if (side.lengthSqr() < 1.0E-8D) {
                side = seg.cross(new Vec3(1.0D, 0.0D, 0.0D));
            }
        }
        side = side.normalize().scale(halfWidth);

        Vec3 v0 = p0.subtract(side);
        Vec3 v1 = p0.add(side);
        Vec3 v2 = p1.add(side);
        Vec3 v3 = p1.subtract(side);

        bb.addVertex(mat, (float) v0.x, (float) v0.y, (float) v0.z).setColor(r, g, b, a0);
        bb.addVertex(mat, (float) v1.x, (float) v1.y, (float) v1.z).setColor(r, g, b, a0);
        bb.addVertex(mat, (float) v2.x, (float) v2.y, (float) v2.z).setColor(r, g, b, a1);

        bb.addVertex(mat, (float) v0.x, (float) v0.y, (float) v0.z).setColor(r, g, b, a0);
        bb.addVertex(mat, (float) v2.x, (float) v2.y, (float) v2.z).setColor(r, g, b, a1);
        bb.addVertex(mat, (float) v3.x, (float) v3.y, (float) v3.z).setColor(r, g, b, a1);
    }

    private static void emitSurfaceDisc(BufferBuilder bb, Matrix4f mat, Vec3 center, Vec3 u, Vec3 v,
            float radius, int segs, float r, float g, float b, float centerA, float edgeA) {
        float step = Mth.TWO_PI / segs;
        for (int i = 0; i < segs; i++) {
            float a0 = i * step;
            float a1 = (i + 1) * step;
            Vec3 p0 = onPlane(center, u, v, Mth.cos(a0) * radius, Mth.sin(a0) * radius);
            Vec3 p1 = onPlane(center, u, v, Mth.cos(a1) * radius, Mth.sin(a1) * radius);
            bb.addVertex(mat, (float) center.x, (float) center.y, (float) center.z).setColor(r, g, b, centerA);
            bb.addVertex(mat, (float) p0.x, (float) p0.y, (float) p0.z).setColor(r, g, b, edgeA);
            bb.addVertex(mat, (float) p1.x, (float) p1.y, (float) p1.z).setColor(r, g, b, edgeA);
        }
    }

    private static void emitSurfaceRing(BufferBuilder bb, Matrix4f mat, Vec3 center, Vec3 u, Vec3 v,
            float radius, float thickness, float r, float g, float b, float alpha) {
        int segs = 18;
        float innerR = Math.max(0.005F, radius - thickness);
        float outerR = radius + thickness;
        float step = Mth.TWO_PI / segs;
        for (int i = 0; i < segs; i++) {
            float a0 = i * step;
            float a1 = (i + 1) * step;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            Vec3 in0 = onPlane(center, u, v, c0 * innerR, s0 * innerR);
            Vec3 out0 = onPlane(center, u, v, c0 * outerR, s0 * outerR);
            Vec3 in1 = onPlane(center, u, v, c1 * innerR, s1 * innerR);
            Vec3 out1 = onPlane(center, u, v, c1 * outerR, s1 * outerR);

            bb.addVertex(mat, (float) in0.x, (float) in0.y, (float) in0.z).setColor(r, g, b, 0.0F);
            bb.addVertex(mat, (float) out0.x, (float) out0.y, (float) out0.z).setColor(r, g, b, alpha);
            bb.addVertex(mat, (float) out1.x, (float) out1.y, (float) out1.z).setColor(r, g, b, alpha);

            bb.addVertex(mat, (float) in0.x, (float) in0.y, (float) in0.z).setColor(r, g, b, 0.0F);
            bb.addVertex(mat, (float) out1.x, (float) out1.y, (float) out1.z).setColor(r, g, b, alpha);
            bb.addVertex(mat, (float) in1.x, (float) in1.y, (float) in1.z).setColor(r, g, b, 0.0F);
        }
    }

    private static void emitCrack(BufferBuilder bb, Matrix4f mat, Vec3 a, Vec3 b, Vec3 normal,
            float halfW, float r, float g, float bl, float aA, float aB) {
        Vec3 seg = b.subtract(a);
        if (seg.lengthSqr() < 1.0E-7D) return;
        Vec3 perp = seg.cross(normal);
        if (perp.lengthSqr() < 1.0E-7D) return;
        perp = perp.normalize().scale(halfW);

        Vec3 v0 = a.subtract(perp);
        Vec3 v1 = a.add(perp);
        Vec3 v2 = b.add(perp);
        Vec3 v3 = b.subtract(perp);

        bb.addVertex(mat, (float) v0.x, (float) v0.y, (float) v0.z).setColor(r, g, bl, aA);
        bb.addVertex(mat, (float) v1.x, (float) v1.y, (float) v1.z).setColor(r, g, bl, aA);
        bb.addVertex(mat, (float) v2.x, (float) v2.y, (float) v2.z).setColor(r, g, bl, aB);

        bb.addVertex(mat, (float) v0.x, (float) v0.y, (float) v0.z).setColor(r, g, bl, aA);
        bb.addVertex(mat, (float) v2.x, (float) v2.y, (float) v2.z).setColor(r, g, bl, aB);
        bb.addVertex(mat, (float) v3.x, (float) v3.y, (float) v3.z).setColor(r, g, bl, aB);
    }

    private static void emitBrokenCrackRing(BufferBuilder bb, Matrix4f mat, Vec3 center, Vec3 u, Vec3 v, Vec3 n,
            float radius, float halfW, int segs, float r, float g, float b, float alpha) {
        float step = Mth.TWO_PI / segs;
        for (int i = 0; i < segs; i++) {
            if (i % 3 == 2) continue;
            float a0 = i * step;
            float a1 = (i + 1) * step;
            Vec3 p0 = onPlane(center, u, v, Mth.cos(a0) * radius, Mth.sin(a0) * radius);
            Vec3 p1 = onPlane(center, u, v, Mth.cos(a1) * radius, Mth.sin(a1) * radius);
            emitCrack(bb, mat, p0, p1, n, halfW, r, g, b, alpha, alpha);
        }
    }

    private static void tri(BufferBuilder bb, Matrix4f mat, Vec3 a, Vec3 b, Vec3 c,
            float r, float g, float bl, float alpha) {
        bb.addVertex(mat, (float) a.x, (float) a.y, (float) a.z).setColor(r, g, bl, alpha);
        bb.addVertex(mat, (float) b.x, (float) b.y, (float) b.z).setColor(r, g, bl, alpha);
        bb.addVertex(mat, (float) c.x, (float) c.y, (float) c.z).setColor(r, g, bl, alpha);
    }

    private static Vec3 onPlane(Vec3 o, Vec3 u, Vec3 v, float du, float dv) {
        return o.add(u.scale(du)).add(v.scale(dv));
    }

    private static Vec3 sampleCone(Vec3 axis, Vec3 u, Vec3 v, FastRng rng, float minSpread, float maxSpread) {
        float azimuth = rng.nextFloat() * Mth.TWO_PI;
        float spread = minSpread + rng.nextFloat() * (maxSpread - minSpread);
        return axis.add(u.scale(Mth.cos(azimuth) * spread))
                .add(v.scale(Mth.sin(azimuth) * spread))
                .normalize();
    }

    private static final class FastRng {
        private long state;

        FastRng(long seed) {
            this.state = seed == 0L ? 0x2545F4914F6CDD1DL : seed;
        }

        private long nextLong() {
            long x = this.state;
            x ^= (x >>> 12);
            x ^= (x << 25);
            x ^= (x >>> 27);
            this.state = x;
            return x * 0x2545F4914F6CDD1DL;
        }

        float nextFloat() {
            return ((nextLong() >>> 40) & 0xFFFFFFL) / (float) 0x1000000;
        }

        boolean nextBoolean() {
            return (nextLong() & 1L) != 0L;
        }
    }
}
