package org.agmas.noellesroles.game.apocalypse.client;

import com.mojang.blaze3d.vertex.*;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.index.TMMSounds;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.client.StormClient;
import org.agmas.noellesroles.game.apocalypse.ApocalypseChronicleSavedData.Act;
import org.agmas.noellesroles.init.ModEffects;
import org.joml.Vector3f;

import static java.lang.Math.*;

/**
 * 第二幕世界级天象奇观、列车窗外末日铁道掠影、四段号角天灾奇观与大厅立体浑天仪。
 */
@Environment(EnvType.CLIENT)
public final class Act2WorldEasterEgg {
    private static final int GOLD = 0xffca65, RED = 0xff244c, BLUE = 0x589cff, PEARL = 0xfff2c2,
            EMBER = 0xff6e2b, WORMWOOD = 0x76ff9e, ECLIPSE_PURPLE = 0x7e37cc;
    private static final Vec3 X = new Vec3(1, 0, 0), Y = new Vec3(0, 1, 0), Z = new Vec3(0, 0, 1);
    private static final RenderType INK = layer(false), LIGHT = layer(true);
    private static final MultiBufferSource.BufferSource BUFFER = MultiBufferSource.immediate(new ByteBufferBuilder(262144));
    private static ClientLevel world;
    private static boolean preview, running, outside;
    private static float intensity, alignment, indoorFade;
    private static int ticks, roundTicks, cooldown, nextTrail;
    private static Vec3 anchor, floor;
    private static boolean altarOutside;
    private static double instrumentScale;
    private static int seals;
    private static double skyTime;
    private static float balance;

    private static final DustParticleOptions GOLD_DUST = new DustParticleOptions(new Vector3f(1f, .68f, .24f), .68f);
    private static final DustParticleOptions RED_DUST = new DustParticleOptions(new Vector3f(.72f, .07f, .16f), .64f);
    private static final DustParticleOptions BLUE_DUST = new DustParticleOptions(new Vector3f(.24f, .56f, 1f), .58f);
    private static final Trail[] WINDOWS = new Trail[6];
    private static final Obelisk[] OBELISKS = new Obelisk[4];
    private static final Trail[] METEORS = new Trail[4];
    private static Trail thunder, thunder2;

    private record Trail(Vec3 origin, Vec3 direction, int start, boolean electric, boolean glint, int color) {}
    private record Obelisk(Vec3 base, Vec3 velocity, int start, int duration, double height, boolean crimson, float tilt) {}

    private static RenderType layer(boolean light) {
        return RenderType.create(light ? "act2_light" : "act2_ink", DefaultVertexFormat.POSITION_COLOR,
                VertexFormat.Mode.QUADS, 32768, false, false, RenderType.CompositeState.builder()
                        .setShaderState(light ? RenderStateShard.RENDERTYPE_LIGHTNING_SHADER : RenderStateShard.POSITION_COLOR_SHADER)
                        .setTransparencyState(light ? RenderStateShard.LIGHTNING_TRANSPARENCY : RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                        .setOutputState(RenderStateShard.WEATHER_TARGET)
                        .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                        .setCullState(RenderStateShard.NO_CULL).createCompositeState(false));
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(Act2WorldEasterEgg::tick);
        WorldRenderEvents.AFTER_TRANSLUCENT.register(Act2WorldEasterEgg::render);
    }

    private static boolean suppressed() {
        return SeventhSealVoteHud.sunrise() > .05f || ChronicleClient.isShaderActive();
    }

    public static float skyTintStrength() {
        var player = Minecraft.getInstance().player;
        if (!enabled() || intensity <= 0 || player == null || player.level() != world || suppressed()
                || StormClient.inStorm() || player.hasEffect(ModEffects.BLINDNESS_SICKNESS)) return 0;
        return .42f * intensity;
    }

    public static float fogTintStrength() {
        var camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        return outside && camera.getFluidInCamera() == FogType.NONE && skyTintStrength() > 0 ? .26f * intensity : 0;
    }

    private static boolean enabled() {
        var data = ChronicleClient.snapshot;
        return DualityHud.isAct2ScenePreview() || data != null
                && data.currentAct() == Act.ACT_2_DUALITY && SeventhSealVoteHud.mode() == 0;
    }

    private static void tick(Minecraft mc) {
        var player = mc.player;
        if (world != mc.level || player == null) {
            world = mc.level;
            intensity = alignment = 0;
            roundTicks = cooldown = ticks = nextTrail = 0;
            clearScene();
            skyTime = 0;
        }
        if (world == null || player == null || mc.isPaused()) return;
        ticks++;
        running = SREClient.gameComponent != null && SREClient.gameComponent.isRunning();
        roundTicks = running ? roundTicks + 1 : 0;
        boolean requested = DualityHud.isAct2ScenePreview();
        if (preview != requested) {
            preview = requested;
            clearScene();
            cooldown = 0;
        }
        if (!enabled() || suppressed()) {
            intensity = alignment = 0;
            balance = 0;
            clearScene();
            return;
        }
        var data = ChronicleClient.snapshot;
        seals = preview ? 2 : data == null ? 0 : min(2, data.count(Act.ACT_2_DUALITY));
        boolean dueling = DualityHud.active();
        int horn = DualityHud.number();
        balance = Mth.lerp(.08f, balance, dueling ? Mth.clamp(DualityHud.balance() / 100f, -1, 1) : 0);
        intensity = Mth.lerp(.09f, intensity, dueling ? 1 : seals == 0 ? .72f : seals == 1 ? .88f : 1);
        alignment = Mth.lerp(dueling ? .1f : .045f, alignment, seals / 2f);
        skyTime += dueling ? 2.4 : 1.05;
        if (cooldown > 0) cooldown--;
        if (running && !preview) anchor = floor = null;

        outside = world.canSeeSky(BlockPos.containing(player.getEyePosition()));
        indoorFade = Mth.clamp(indoorFade + (outside ? -.125f : .1f), 0, 1);
        if (outside && indoorFade == 0) java.util.Arrays.fill(OBELISKS, null);
        var random = world.random;

        // 苍穹流星雨（第一号角火流星频率剧增）
        int meteorCadence = horn == 1 ? 8 : dueling ? 16 : 48;
        if (outside && ticks % meteorCadence == 0) {
            int slot = (ticks / meteorCadence) % METEORS.length;
            int col = horn == 1 ? EMBER : horn == 3 ? WORMWOOD : (slot % 2 == 0 ? GOLD : RED);
            METEORS[slot] = new Trail(
                    player.position().add(-36 + random.nextInt(24), 48 + random.nextInt(14), random.nextInt(64) - 32),
                    new Vec3(1.15, -.46, .28), ticks, dueling || horn == 1, true, col);
        }

        // 远方双叉巨雷（双极对峙或血月占优时轰鸣炸裂苍穹）
        int thunderCadence = balance < -0.2f ? 22 : 34;
        if ((dueling || preview) && ticks % thunderCadence == 0) {
            double angle = random.nextDouble() * TAU;
            Vec3 at = player.position().add(cos(angle) * 64, 4, sin(angle) * 64);
            thunder = new Trail(at, Y, ticks, true, false, RED);
            if (balance < -0.15f || horn == 2 || horn == 4) {
                double a2 = angle + 0.55 + random.nextDouble() * 0.8;
                thunder2 = new Trail(player.position().add(cos(a2) * 58, 6, sin(a2) * 58), Y, ticks + 3, true, false, BLUE);
            }
            player.playSound(SoundEvents.LIGHTNING_BOLT_THUNDER, .21f, balance > 0 ? 1.15f : .74f);
        }

        // 大厅浑天仪祭坛
        if (!running || preview) {
            if (floor == null || !preview && ticks % 20 == 0) {
                Vec3 spawn = preview ? player.position() : AreasWorldComponent.KEY.maybeGet(world)
                        .map(area -> area.getSpawnPos()).map(pos -> pos.pos)
                        .orElseGet(() -> world.getSharedSpawnPos().getBottomCenter());
                placeAltar(spawn);
            }
            double distance = floor == null ? Double.POSITIVE_INFINITY
                    : floor.subtract(player.position()).horizontalDistance();
            if (floor != null && cooldown == 0 && distance <= 9.5 && abs(floor.y - player.getY()) <= 5
                    && (player.getXRot() < -15 || distance <= 4.8)) {
                cooldown = 900;
                player.playSound(SoundEvents.BELL_RESONATE, .36f, .76f);
                player.playSound(TMMSounds.UI_PIANO, .28f, .92f);
                player.displayClientMessage(Component.translatable("message.noellesroles.apocalypse.act2_whisper."
                        + random.nextInt(4)), true);
            }
            if (anchor != null && distance < 28 && ticks % 2 == 0) {
                double angle = random.nextDouble() * TAU;
                double rad = 1.6 + random.nextDouble() * 1.4;
                Vec3 spark = anchor.add(cos(angle) * rad, (random.nextDouble() - .5) * 1.6 * instrumentScale, sin(angle) * rad);
                particle(ticks % 4 == 0 ? ParticleTypes.END_ROD : GOLD_DUST, spark, 0, .016, 0);
                particle(ticks % 6 == 0 ? BLUE_DUST : RED_DUST, spark.add(0, -.5 * instrumentScale, 0), 0, .012, 0);
            }
        }
        if (running) roundAtmosphere(player);
    }

    private static void clearScene() {
        indoorFade = 0;
        anchor = floor = null;
        thunder = thunder2 = null;
        java.util.Arrays.fill(WINDOWS, null);
        java.util.Arrays.fill(OBELISKS, null);
        java.util.Arrays.fill(METEORS, null);
    }

    private static void placeAltar(Vec3 spawn) {
        BlockPos base = BlockPos.containing(spawn);
        for (int i = 0; i < 16 && world.getBlockState(base).getCollisionShape(world, base).isEmpty(); i++)
            base = base.below();
        var shape = world.getBlockState(base).getCollisionShape(world, base);
        if (shape.isEmpty()) {
            floor = anchor = null;
            return;
        }
        double top = base.getY() + shape.max(net.minecraft.core.Direction.Axis.Y);
        floor = new Vec3(spawn.x, top + .04, spawn.z);
        double clearance = 11;
        BlockPos low = BlockPos.containing(floor.add(-2.4, 0, -2.4));
        BlockPos high = BlockPos.containing(floor.add(2.4, 0, 2.4));
        for (int x = low.getX(); x <= high.getX(); x++) {
            for (int z = low.getZ(); z <= high.getZ(); z++) {
                for (int dy = 0; dy <= 10; dy++) {
                    BlockPos ceiling = new BlockPos(x, low.getY() + dy, z);
                    if (ceiling.getY() <= base.getY()) continue;
                    var collision = world.getBlockState(ceiling).getCollisionShape(world, ceiling);
                    if (collision.isEmpty()) continue;
                    clearance = min(clearance, ceiling.getY() + collision.min(net.minecraft.core.Direction.Axis.Y) - floor.y);
                    break;
                }
            }
        }
        double height = min(clamp((clearance + .04) * .56, 2.7, 5.1) - .04, clearance * .56);
        instrumentScale = min(1.18, min(height, clearance - height) / 1.85);
        anchor = instrumentScale > .25 ? floor.add(0, height, 0) : null;
        altarOutside = world.canSeeSky(BlockPos.containing(floor));
    }

    private static void roundAtmosphere(net.minecraft.client.player.LocalPlayer player) {
        var random = world.random;
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        boolean bell = roundTicks == 1200 || roundTicks == 3000;
        if (bell) player.playSound(SoundEvents.BELL_RESONATE, .20f, .56f);

        // 列车窗外呼啸掠过的灵魂流光与绯红电弧
        if (bell || ticks >= nextTrail) {
            nextTrail = ticks + 3;
            for (int i = 0; i < WINDOWS.length; i++) {
                if (WINDOWS[i] != null && ticks - WINDOWS[i].start < 18) continue;
                double angle = toRadians(player.getYRot()) + (i % 2 == 0 ? 1 : -1) * (.48 + (i / 2) * .42);
                Vec3 side = new Vec3(-sin(angle), 0, cos(angle));
                Vec3 at = eye.add(side.scale(12 + random.nextDouble() * 14)).add(0, outside ? .5 + random.nextDouble() * 5 : .25 + random.nextDouble() * 1.65, 0);
                int col = i % 3 == 0 ? GOLD : i % 3 == 1 ? RED : BLUE;
                WINDOWS[i] = new Trail(at, side.cross(Y).add(0, -.18, 0), WINDOWS[i] == null ? ticks + i * 3 : ticks, i % 2 == 1, true, col);
            }
        }

        // 窗外高速视差掠过的巨型末日圣殿尖碑剪影（即使身处车厢室内也能从窗外感受到列车飞驰于末日荒原！）
        if (!outside && ticks % 28 == 0) {
            int slot = (ticks / 28) % OBELISKS.length;
            double yaw = toRadians(player.getYRot());
            Vec3 forward = new Vec3(-sin(yaw), 0, cos(yaw));
            Vec3 right = new Vec3(cos(yaw), 0, sin(yaw));
            int side = (slot % 2 == 0) ? 1 : -1;
            double lateral = 20 + random.nextDouble() * 18;
            Vec3 spawnPos = player.position().add(forward.scale(34)).add(right.scale(side * lateral)).add(0, -6, 0);
            OBELISKS[slot] = new Obelisk(spawnPos, forward.scale(-1.55), ticks, 44,
                    22 + random.nextDouble() * 14, side < 0 || balance < -0.1f, (random.nextFloat() - .5f) * 0.24f);
        }

        // 室内微尘星光粒子（柔和绕开视野中心）
        for (int i = 0; i < 4; i++) {
            double angle = random.nextDouble() * TAU;
            double distance = 5.2 + random.nextDouble() * 9.5;
            Vec3 delta = new Vec3(cos(angle) * distance, random.nextDouble() * 5.0 - 2.4, sin(angle) * distance);
            if (delta.lengthSqr() > 210 || delta.lengthSqr() < 36 && delta.normalize().dot(look) > .65) continue;
            Vec3 at = eye.add(delta);
            if (world.getBlockState(BlockPos.containing(at)).isAir()) {
                var pOpt = delta.y > 0.4 ? GOLD_DUST : (i % 3 == 0 ? BLUE_DUST : RED_DUST);
                particle(pOpt, at, .012 * sin(angle), delta.y > 0 ? -.014 : .010, .012 * cos(angle));
            }
        }
    }

    private static void particle(net.minecraft.core.particles.ParticleOptions type, Vec3 at, double x, double y, double z) {
        world.addParticle(type, at.x, at.y, at.z, x, y, z);
    }

    private static void render(WorldRenderContext context) {
        if (!enabled() || intensity <= 0 || world == null || world != context.world()
                || context.matrixStack() == null || suppressed()) return;
        Vec3 camera = context.camera().getPosition();
        double t = ticks + context.tickCounter().getGameTimeDeltaPartialTick(false);
        double celestialTime = skyTime + (t - ticks) * (DualityHud.active() ? 2.4 : 1.05);
        int horn = DualityHud.number();

        double offset = 40 * (1 - alignment);
        Vec3 moon = new Vec3(-offset, 60, -offset);
        Vec3 sun = new Vec3(offset + 7.2 * alignment * alignment, 63 + 3.5 * alignment, offset);
        Vec3 u = new Vec3(.70710678, 0, -.70710678);
        Vec3 moonVertical = moon.normalize().cross(u).normalize();
        Vec3 sunHorizontal = sun.normalize().cross(moonVertical);
        sunHorizontal = sunHorizontal.lengthSqr() < 1e-8 ? u : sunHorizontal.normalize();
        if (sunHorizontal.dot(u) < 0) sunHorizontal = sunHorizontal.scale(-1);
        Vec3 sunVertical = sun.normalize().cross(sunHorizontal);

        var pose = context.matrixStack().last();

        // Pass 1: 圣日（位于血月之前/之后形成交蚀层次）
        var light = new Brush(pose, BUFFER.getBuffer(LIGHT));
        light.sun(sun, sunHorizontal, sunVertical, celestialTime, horn);
        BUFFER.endBatch(LIGHT);

        // Pass 2: 血月暗核（遮挡太阳边缘形成震撼日蚀！）+ 窗外尖碑暗影轮廓
        var ink = new Brush(pose, BUFFER.getBuffer(INK));
        ink.disc(moon, u, moonVertical, 17.2, 0x13081F, seals >= 2 ? 1.05 / max(0.25, intensity) : 1.25);
        ink.disc(moon, u, moonVertical, 14.8, 0x1E091A, 0.72);
        if (horn == 4) {
            // 第四号角日月三分晦暗：暗紫虚空噬咬片
            ink.disc(sun.add(sunHorizontal.scale(-5.5)), sunHorizontal, sunVertical, 11.2, 0x12061D, 0.95);
        }
        if (running && indoorFade > 0) {
            for (Obelisk ob : OBELISKS) ink.obeliskShadow(ob, camera, t);
        }
        BUFFER.endBatch(INK);

        // Pass 3: 血月光冕与行星星环、3 层极光天幕、苍穹星盘、四号角奇观、流星、巨雷、窗外尖碑与大厅立体浑天仪
        light = new Brush(pose, BUFFER.getBuffer(LIGHT));
        light.sky(moon, sun, u, moonVertical, celestialTime, horn);
        if (outside) {
            for (Trail m : METEORS) light.trail(m, camera, t, horn == 1 ? 26 : 36);
        }
        light.thunder(thunder, camera, t);
        light.thunder(thunder2, camera, t);
        if (running) {
            for (Trail trail : WINDOWS) light.trail(trail, camera, t, 18);
            if (indoorFade > 0) for (Obelisk ob : OBELISKS) light.obeliskGlow(ob, camera, t);
        }
        if (floor != null && (!running || preview) && floor.distanceToSqr(camera) < 110 * 110) {
            light.altarFloor(floor.subtract(camera), t);
            if (anchor != null) light.armillaryAltar(anchor.subtract(camera), t);
            if (altarOutside) light.landmarks(floor.subtract(camera), t);
        }
        BUFFER.endBatch(LIGHT);
    }

    // 所有顶点均为相机相对坐标。只读深度，屋顶和车厢自然遮挡星体，透过车窗可一览苍穹巨象。
    private record Brush(PoseStack.Pose pose, VertexConsumer vertices) {
        void point(Vec3 p, int color, double opacity) {
            vertices.addVertex(pose, (float) p.x, (float) p.y, (float) p.z)
                    .setColor(color >> 16 & 255, color >> 8 & 255, color & 255,
                            (int) (255 * clamp(opacity * intensity, 0, 1)));
        }

        void quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int colA, int colB, double alphaA, double alphaB) {
            point(a, colA, alphaA);
            point(b, colA, alphaA);
            point(c, colB, alphaB);
            point(d, colB, alphaB);
        }

        void line(Vec3 a, Vec3 b, double width, int c, double alpha) {
            Vec3 n = a.cross(b);
            if (n.lengthSqr() < 1e-8) {
                Vec3 dir = b.subtract(a);
                n = dir.cross(abs(dir.y) > .9 ? X : Y);
            }
            if (n.lengthSqr() < 1e-8) return;
            n = n.normalize().scale(width * .5);
            point(a.add(n), c, alpha);
            point(a.subtract(n), c, alpha);
            point(b.subtract(n), c, alpha);
            point(b.add(n), c, alpha);
        }

        Vec3 radial(Vec3 center, Vec3 u, Vec3 v, double r, double a) {
            return center.add(u.scale(r * cos(a))).add(v.scale(r * sin(a)));
        }

        void disc(Vec3 o, Vec3 u, Vec3 v, double r, int c, double alpha) {
            Vec3 p = o.add(u.scale(r));
            for (int i = 1; i <= 56; i++) {
                Vec3 q = radial(o, u, v, r, i * TAU / 56);
                point(o, c, alpha);
                point(p, c, alpha);
                point(q, c, alpha);
                point(o, c, alpha);
                p = q;
            }
        }

        void arc(Vec3 o, Vec3 u, Vec3 v, double r, double angle, double sweep, double w, int c, double alpha) {
            int steps = max(10, (int) ceil(sweep * r * .55 + sweep * 6));
            Vec3 p = radial(o, u, v, r, angle);
            for (int i = 1; i <= steps; i++) {
                Vec3 q = radial(o, u, v, r, angle + sweep * i / steps);
                line(p, q, w, c, alpha);
                p = q;
            }
        }

        /** 尺度翻倍的巨型圣日：核心光盘 + 三层呼吸体积日冕 + 64 束圣典长光芒 + 旋转金星仪外环 */
        void sun(Vec3 sun, Vec3 u, Vec3 v, double t, int horn) {
            double r = 14.8;
            double dim = horn == 4 ? 0.55 : 1.0;
            disc(sun, u, v, r, 0xfffff6, 1.0 * dim);
            double breath = .5 + .5 * sin(t * .048);
            // 三层渐变日冕光晕
            arc(sun, u, v, r + 0.6, 0, TAU, 4.2 + breath * 1.6, GOLD, (.34 + .12 * breath) * dim);
            arc(sun, u, v, r + 2.8, 0, TAU, 6.4 + breath * 2.0, GOLD, .14 * dim);
            arc(sun, u, v, r + 0.25, 0, TAU, .48, PEARL, .96 * dim);
            arc(sun, u, v, r + 4.4, 0, TAU, .16, GOLD, .82 * dim);
            // 倾斜金星仪轨道环绕太阳
            Vec3 tiltV = v.scale(.52).add(sun.normalize().scale(.85)).normalize();
            arc(sun, u, tiltV, r + 5.6, t * .004, TAU, .22, PEARL, .68 * dim);
            // 64 束长短交错体积太阳神射线
            for (int i = 0; i < 64; i++) {
                double angle = t * .0042 + i * TAU / 64;
                boolean major = i % 8 == 0;
                boolean mid = i % 4 == 0;
                double outerR = major ? r + 13.5 + 2.6 * sin(t * .06 + i) : mid ? r + 8.4 : r + 4.6;
                Vec3 a = radial(sun, u, v, r + 0.5, angle);
                Vec3 b = radial(sun, u, v, outerR, angle);
                if (major) {
                    Vec3 wing = radial(Vec3.ZERO, u, v, 0.95, angle + PI * 0.5);
                    quad(a.subtract(wing), a.add(wing), b, b, PEARL, GOLD, .42 * dim, 0);
                }
                line(a, b, major ? .34 : mid ? .18 : .09, major ? PEARL : GOLD, (major ? .88 : .66) * dim);
            }
        }

        void sky(Vec3 moon, Vec3 sun, Vec3 u, Vec3 v, double t, int horn) {
            double r = 17.2;
            double pulse = .58 + .20 * sin(t * .062);
            // 巨型血月燃环与双层倾斜律法/血月行星环
            arc(moon, u, v, r + 0.25, 0, TAU, 3.2, RED, pulse * .52);
            arc(moon, u, v, r + 0.15, 0, TAU, .38, RED, 1.0);
            arc(moon, u, v, r + 1.15, 0, TAU, .26, 0xff6e84, .78);
            Vec3 tiltA = v.scale(.44).add(moon.normalize().scale(.898)).normalize();
            Vec3 tiltB = v.scale(-.36).add(moon.normalize().scale(.93)).normalize();
            arc(moon, u, tiltA, r + 4.2, .12 + t * .003, PI * .94, .34, BLUE, .92);
            arc(moon, u, tiltA, r + 4.2, PI + .18 + t * .003, PI * .88, .16, BLUE, .48);
            arc(moon, u, tiltB, r + 6.4, -t * .0025, TAU, .19, RED, .62);

            // 三层纵深双极极光穹幕
            aurora(t, false, 0);
            aurora(t, true, 0);
            aurora(t, balance < 0, 1);

            Vec3 top = Y.scale(62);
            // 天顶立体机械星穹仪（一印初现，二印全面宏大展开！）
            if (seals > 0) {
                double domeR = seals >= 2 ? 34 : 26;
                arc(top, X, Z, domeR, t * .0045, TAU, .22, GOLD, .64);
                arc(top, X, Z, domeR - 3.6, -t * .0035, TAU, .16, RED, .48);
                arc(top, u, new Vec3(.62, .44, .62).normalize(), domeR - 1.5, -t * .0055, TAU, .20, PEARL, .68);
                arc(top, u, new Vec3(-.58, .50, -.58).normalize(), domeR - 5.2, t * .004, PI * 1.65, .18, BLUE, .56);
                for (int i = 0; i < 72; i++) {
                    double angle = t * .0045 + i * TAU / 72;
                    boolean major = i % 6 == 0;
                    line(radial(top, X, Z, domeR, angle),
                            radial(top, X, Z, major ? domeR - 3.8 : domeR - 1.4, angle),
                            major ? .22 : .10, major ? PEARL : GOLD, major ? .82 : .50);
                }
            }

            // 2 印全交蚀：遮天蔽日的钻石戒巨耀 + 苍穹七芒星穹顶 + 7 瓣天际巨翼光弧
            if (seals >= 2 && alignment > .80) {
                eclipse(moon, sun, u, v, top, t);
            }

            // 四段号角专属世界级苍穹奇观
            if (horn == 2) bloodTideSky(t);
            else if (horn == 3) wormwoodComet(t);
            else if (horn == 4) eclipseFracture(moon, sun, u, v, t);

            if (outside || running) showers(top, t, horn);

            // 环绕苍穹的双色银河星带（160 颗高低交错微光星芒）
            for (int i = 0; i < 160; i++) {
                double a = i * TAU / 160 + t * .0006;
                double h = 16 + 11 * sin(a * 2 + 0.4) + 5 * sin(i * 17.4);
                Vec3 star = radial(Y.scale(h), X, Z, 65 + 6 * cos(i * 9.1), a);
                int col = i % 5 == 0 ? BLUE : (i % 2 == 0 ? GOLD : RED);
                double tw = .36 + .44 * pow(.5 + .5 * sin(t * .05 + i * 1.7), 2);
                double sz = .22 + .24 * abs(sin(i * 31));
                line(star.add(0, -sz, 0), star.add(0, sz, 0), .13, col, tw);
                if (i % 7 == 0) {
                    Vec3 side = new Vec3(-sin(a), 0, cos(a)).scale(sz * 0.85);
                    line(star.subtract(side), star.add(side), .10, PEARL, tw * 0.85);
                }
            }
        }

        void aurora(double t, boolean red, int layerIdx) {
            int color = layerIdx == 1 ? (red ? BLUE : PEARL) : (red ? RED : GOLD);
            int topColor = red ? 0x6729aa : PEARL;
            double strength = (red ? 1 - balance * .55 : 1 + balance * .55) * (layerIdx == 1 ? .22 : .36);
            double height = layerIdx == 1 ? 20 : 16;
            for (int i = 0; i < 72; i++) {
                double a = i / 72.0, b = (i + 1) / 72.0;
                Vec3 p = auroraPoint(a, t, red, layerIdx);
                Vec3 q = auroraPoint(b, t, red, layerIdx);
                double pa = pow(sin(PI * a), 1.3) * strength;
                double qa = pow(sin(PI * b), 1.3) * strength;
                point(p, color, pa);
                point(q, color, qa);
                point(q.add(0, height + 5 * cos(b * 22 + t * .026 + layerIdx), 0), topColor, 0);
                point(p.add(0, height + 5 * cos(a * 22 + t * .026 + layerIdx), 0), topColor, 0);
                point(p.add(0, -4.5, 0), color, 0);
                point(q.add(0, -4.5, 0), color, 0);
                point(q, color, qa);
                point(p, color, pa);
            }
        }

        Vec3 auroraPoint(double f, double t, boolean red, int layerIdx) {
            double x = 165 * (f - .5);
            double baseY = layerIdx == 1 ? 42 : (red ? 33 : 46);
            double wave = 6.2 * sin(f * 15 - t * (.018 + layerIdx * .005) + layerIdx * 2.1)
                    + 2.6 * sin(f * 36 + t * .034);
            double zOff = layerIdx == 1 ? (red ? -36 : 36) : (red ? -54 : 54);
            return new Vec3(x, baseY + wave, zOff + 34 * sin(PI * f));
        }

        /** 第二号角：苍穹倒悬血潮波幕 */
        void bloodTideSky(double t) {
            double surge = DualityHud.tidePulse() ? 1.0 : 0.45;
            for (int i = 0; i < 64; i++) {
                double a = i * TAU / 64, b = (i + 1) * TAU / 64;
                double r = 56;
                double waveA = 18 + 6 * sin(a * 6 - t * .08);
                double waveB = 18 + 6 * sin(b * 6 - t * .08);
                Vec3 p0 = radial(Y.scale(waveA), X, Z, r, a);
                Vec3 q0 = radial(Y.scale(waveB), X, Z, r, b);
                quad(p0, q0, q0.add(0, 14, 0), p0.add(0, 14, 0), RED, 0x3b0410, .42 * surge, 0);
            }
        }

        /** 第三号角：天际横跨 48 格的巨型苦艾彗星 */
        void wormwoodComet(double t) {
            double phase = (t * .0038) % 1.0;
            Vec3 head = new Vec3(-72 + 144 * phase, 56 - 20 * phase, -38 + 26 * sin(phase * PI));
            Vec3 tailDir = new Vec3(-1.0, .28, -.16).normalize();
            Vec3 perp = tailDir.cross(Y).normalize();
            // 核心翡翠慧头
            disc(head, perp, Y, 3.2, 0xe8ffd8, .96);
            arc(head, perp, Y, 4.4, 0, TAU, 1.4, WORMWOOD, .65);
            // 48 格渐变双彗尾
            Vec3 prev = head;
            for (int i = 1; i <= 24; i++) {
                double f = i / 24.0;
                Vec3 cur = head.add(tailDir.scale(f * 48)).add(0, 2.2 * sin(f * 10 - t * .15), 0);
                double w = (1.0 - f) * 3.4 + 0.25;
                quad(prev.add(perp.scale(-w)), prev.add(perp.scale(w)),
                        cur.add(perp.scale(w * .85)), cur.add(perp.scale(-w * .85)),
                        WORMWOOD, GOLD, (1 - f) * .68, (1 - f) * .20);
                line(prev, cur, (1 - f) * 1.1, 0xdcffc8, (1 - f) * .85);
                prev = cur;
            }
        }

        /** 第四号角：日月三分晦暗——双星边缘暗紫空间崩裂纹 */
        void eclipseFracture(Vec3 moon, Vec3 sun, Vec3 u, Vec3 v, double t) {
            for (int i = 0; i < 9; i++) {
                double a = i * TAU / 9 + t * .004;
                Vec3 start = radial(sun, u, v, 8.5, a);
                Vec3 mid = radial(sun, u, v, 17.5, a + 0.14 * sin(t * .09 + i));
                Vec3 end = radial(sun, u, v, 24.5, a - 0.08 * cos(t * .08 + i));
                line(start, mid, .42, ECLIPSE_PURPLE, .85);
                line(mid, end, .22, RED, .65);
            }
        }

        void eclipse(Vec3 moon, Vec3 sun, Vec3 u, Vec3 v, Vec3 top, double t) {
            double alpha = clamp((alignment - .80) / .20, 0, 1);
            double turn = t * .0032;
            // 环绕交蚀双星的巨型七芒圣阵（R=27）
            for (int i = 0; i < 7; i++) {
                double angle = turn + i * TAU / 7;
                Vec3 p = radial(moon, u, v, 27, angle);
                line(p, radial(moon, u, v, 27, angle + 3 * TAU / 7), .24,
                        i % 2 == 0 ? GOLD : RED, alpha * .58);
                line(p, radial(moon, u, v, 29.5, angle), .28, PEARL, alpha * .88);
            }
            // 钻石戒爆裂十字巨耀
            Vec3 diamond = radial(sun, u, v, 14.5, .96);
            line(diamond.add(v.scale(-7.5)), diamond.add(v.scale(7.5)), .65, PEARL, alpha);
            line(diamond.add(u.scale(-5.8)), diamond.add(u.scale(5.8)), .48, GOLD, alpha);
            arc(diamond, u, v, 2.6, 0, TAU, .42, GOLD, alpha * .90);
            // 垂落天际的 14 道淡金/绯红极光星柱幕
            for (int i = 0; i < 14; i++) {
                double a = i * TAU / 14 - turn * 0.6;
                Vec3 base = radial(top, X, Z, 34, a);
                int col = i % 2 == 0 ? GOLD : RED;
                quad(base.add(X.scale(-0.6)), base.add(X.scale(0.6)),
                        base.add(0, -18, 0).add(X.scale(1.4)), base.add(0, -18, 0).add(X.scale(-1.4)),
                        col, col, alpha * .24, 0);
            }
            // 血月边缘 9 道裂空星纹
            for (int i = 0; i < 9; i++) {
                double angle = .25 + i * TAU / 9;
                Vec3 rim = radial(moon, u, v, 17.5, angle);
                Vec3 breakPoint = radial(moon, u, v, 20.6, angle + .11);
                line(rim, breakPoint, .26, ECLIPSE_PURPLE, alpha);
                line(breakPoint, radial(moon, u, v, 22.8, angle + .04), .16, RED, alpha * .85);
            }
        }

        void showers(Vec3 top, double t, int horn) {
            boolean dueling = DualityHud.active();
            int count = horn == 1 ? 42 : dueling ? 32 : seals == 0 ? 10 : 18;
            for (int i = 0; i < count; i++) {
                double life = (t + i * 43) % 160 / 160;
                Vec3 p = radial(top, X, Z, 12 + i % 14 * 3.8, i * 2.4)
                        .add(-16 * life, -25 * life, -5.4 * life);
                double glint = pow(sin(PI * life), .8) * .88;
                Vec3 tip = p.add(2.3, 3.6, .8);
                int c = horn == 1 ? EMBER : horn == 3 ? WORMWOOD : (i % 2 == 0 ? GOLD : RED);
                line(p, tip, .14, c, glint);
                line(p, p.lerp(tip, .42), .09, i % 2 == 0 ? PEARL : BLUE, glint);
            }
        }

        void thunder(Trail strike, Vec3 camera, double t) {
            if (strike == null) return;
            double f = (t - strike.start) / 16;
            if (f < 0 || f >= 1) return;
            Vec3 base = strike.origin.subtract(camera);
            double flash = (1 - f) * (.66 + .34 * cos(f * 31));
            Vec3 p = base;
            for (int i = 1; i <= 10; i++) {
                Vec3 q = base.add(2.6 * sin(i * 7.2 + strike.start), i * 5.2, 1.8 * cos(i * 5.4 + strike.start));
                line(p, q, 1.85, strike.color, flash * .65);
                line(p, q, .42, strike.color == BLUE ? PEARL : BLUE, flash * .92);
                if (i == 4 || i == 7) {
                    Vec3 fork = q.add(4.2 * cos(i * 3.1), -3.8, 3.6 * sin(i * 2.7));
                    line(q, fork, .75, strike.color, flash * .55);
                }
                p = q;
            }
        }

        void trail(Trail trail, Vec3 camera, double t, int duration) {
            if (trail == null) return;
            double f = (t - trail.start) / duration;
            if (f < 0 || f >= 1) return;
            Vec3 p = trail.origin.subtract(camera).add(trail.direction.scale((f - .5) * duration * .75));
            for (int i = 0; i < 16; i++) {
                Vec3 q = p.add(trail.direction.scale(.68))
                        .add(0, trail.electric ? .18 * sin(i * 3.6) : .05 * cos(i * .55), 0);
                double alpha = sin(PI * f) * i / 16;
                line(p, q, .32, trail.color, alpha * .52);
                line(p, q, .08, PEARL, alpha);
                if (trail.glint && i % 2 == 0) {
                    Vec3 spark = p.add(.25 * cos(i * 9.0), .28 * sin(i * 7.0), .20 * sin(i * 3.0));
                    line(spark, spark.add(.08, .18, 0), .055, trail.color, alpha);
                }
                p = q;
            }
        }

        /** 窗外高速掠过的巨型末日圣殿尖碑暗影轮廓 */
        void obeliskShadow(Obelisk ob, Vec3 camera, double t) {
            if (ob == null) return;
            double f = (t - ob.start) / ob.duration;
            if (f < 0 || f >= 1) return;
            double alpha = sin(PI * f) * 0.56 * indoorFade;
            Vec3 base = ob.base.add(ob.velocity.scale(t - ob.start)).subtract(camera);
            Vec3 top = base.add(ob.tilt * ob.height, ob.height, 0);
            Vec3 side = base.cross(Y);
            if (side.lengthSqr() < 1e-4) side = X;
            side = side.normalize();
            quad(base.subtract(side.scale(1.6)), base.add(side.scale(1.6)),
                    top.add(side.scale(0.18)), top.subtract(side.scale(0.18)),
                    0x0c0713, 0x1a0b1d, alpha, alpha * 0.72);
        }

        /** 窗外巨型圣殿尖碑的符文燃边与顶端圣星 */
        void obeliskGlow(Obelisk ob, Vec3 camera, double t) {
            if (ob == null) return;
            double f = (t - ob.start) / ob.duration;
            if (f < 0 || f >= 1) return;
            double alpha = sin(PI * f) * 0.78 * indoorFade;
            Vec3 base = ob.base.add(ob.velocity.scale(t - ob.start)).subtract(camera);
            Vec3 top = base.add(ob.tilt * ob.height, ob.height, 0);
            Vec3 side = base.cross(Y);
            if (side.lengthSqr() < 1e-4) side = X;
            side = side.normalize();
            int c = ob.crimson ? RED : GOLD;
            line(base.subtract(side.scale(1.6)), top.subtract(side.scale(0.18)), .16, c, alpha);
            line(base.add(side.scale(1.6)), top.add(side.scale(0.18)), .16, c, alpha);
            // 尖碑中段悬浮光环
            Vec3 mid = base.lerp(top, 0.62);
            arc(mid, side, base.lengthSqr() < 1e-8 ? Y : base.cross(side).normalize(), 2.2, t * .04, TAU, .16, ob.crimson ? BLUE : PEARL, alpha * .8);
            // 尖顶闪耀十字星
            line(top.add(0, -1.6, 0), top.add(0, 2.2, 0), .24, PEARL, alpha);
            line(top.subtract(side.scale(1.4)), top.add(side.scale(1.4)), .18, c, alpha);
        }

        /** 扩大的大厅启示录地面玫瑰星阵（半径 4.8 格） */
        void altarFloor(Vec3 center, double t) {
            double turn = t * .009;
            arc(center, X, Z, 4.85, 0, TAU, .095, GOLD, .90);
            arc(center, X, Z, 4.42, 0, TAU, .072, RED, .76);
            arc(center, X, Z, 3.25, -turn, TAU, .055, PEARL, .58);
            for (int i = 0; i < 12; i++) {
                double a = turn + i * TAU / 12;
                line(radial(center, X, Z, 4.42, a), radial(center, X, Z, 4.85, a), .05, GOLD, .82);
            }
            for (int i = 0; i < 8; i++) {
                double angle = turn + i * TAU / 8;
                Vec3 tip = radial(center, X, Z, 4.22, angle);
                Vec3 left = radial(center, X, Z, 2.55, angle - .28);
                Vec3 right = radial(center, X, Z, 2.55, angle + .28);
                int color = i % 2 == 0 ? GOLD : RED;
                line(center, left, .048, color, .84);
                line(left, tip, .048, color, .84);
                line(tip, right, .048, color, .84);
                line(right, center, .048, color, .84);
                if (i % 2 == 0) {
                    int seal = ApocalypseClient.SEAL_COLORS[i / 2];
                    arc(tip, X, Z, .42, angle, TAU, .055, seal, .95);
                    Vec3 point = radial(tip, X, Z, .34, angle);
                    for (int j = 1; j <= 4; j++) {
                        Vec3 next = radial(tip, X, Z, .34, angle + j * TAU / 4);
                        line(point, next, .055, seal, .94);
                        point = next;
                    }
                }
            }
            if (cooldown > 840) {
                double f = clamp((900 - cooldown + t - ticks) / 60, 0, 1);
                arc(center, X, Z, .4 + f * 9.5, 0, TAU, .18, GOLD, (1 - f) * .92);
                arc(center, X, Z, .2 + f * 7.6, 0, TAU, .12, RED, (1 - f) * .76);
                arc(center, X, Z, .1 + f * 5.8, 0, TAU, .09, BLUE, (1 - f) * .64);
            }
        }

        /** 大厅室外远景：6 座 34 格通天圣殿星碑柱 */
        void landmarks(Vec3 center, double t) {
            for (int i = 0; i < 6; i++) {
                double angle = (i + .25) * TAU / 6;
                Vec3 base = radial(center, X, Z, 26 + 10 * (i % 3), angle);
                int color = i % 3 == 0 ? GOLD : i % 3 == 1 ? RED : BLUE;
                for (int j = 0; j < 14; j++) {
                    double f = j / 14.0;
                    line(base.add(0, j * 2.4, 0), base.add(0, (j + 1) * 2.4, 0),
                            .46 * (1 - f) + .08, color, (1 - f) * .54);
                }
                Vec3 star = base.add(0, 18 + sin(t * .038 + i) * .8, 0);
                arc(star, X, Z, 1.35, t * .02 + i, TAU, .09, color, .72);
                line(star.add(0, -1.1, 0), star.add(0, 1.1, 0), .18, PEARL, .92);
                line(star.add(X.scale(-.85)), star.add(X.scale(.85)), .14, color, .86);
            }
        }

        /** 大厅三轴立体浑天仪（Armillary Sphere）+ 动态演化中心棱晶 + 四骑士八面体圣石 */
        void armillaryAltar(Vec3 o, double t) {
            double boost = cooldown > 820 ? 2.6 : 1.0;
            double turn = t * .009 * boost;
            double s = instrumentScale;
            // 三轴正交大浑天环
            Vec3 ax1 = new Vec3(cos(turn), 0, sin(turn));
            Vec3 ax2 = new Vec3(-sin(turn), 0, cos(turn));
            Vec3 tiltA = ax2.scale(.56).add(Y.scale(.83 * s)).normalize();
            Vec3 tiltB = ax1.scale(.62).add(Y.scale(-.78 * s)).normalize();
            arc(o, X, Z, 2.25, turn, TAU, .058, GOLD, .92);
            arc(o, X, Z, 2.25, turn, TAU, .22, GOLD, .14);
            arc(o, ax1, tiltA, 1.98, -turn * 1.2, TAU, .048, RED, .88);
            arc(o, ax2, tiltB, 1.72, turn * 1.5, TAU, .042, BLUE, .88);
            // 外环 48 刻度与垂落光帘
            for (int i = 0; i < 48; i++) {
                double a = turn + i * PI / 24;
                Vec3 p = radial(o, X, Z, 2.25, a);
                line(p, radial(o, X, Z, i % 4 == 0 ? 1.96 : 2.12, a), .038, GOLD, .84);
                Vec3 foot = radial(o, X, Z, 1.56, a);
                line(foot, foot.add(0, (-1.45 - .28 * sin(i + t * .045)) * s, 0), .19, GOLD, .045);
                if (i % 12 != 0) continue;
                int color = ApocalypseClient.SEAL_COLORS[i / 12];
                Vec3 axis = new Vec3(-sin(a), 0, cos(a));
                // 四骑士绕轨八面体圣石 + 向中心投射星光束
                for (int j = 0; j < 4; j++) {
                    Vec3 corner = radial(p, X, Z, .22, j * PI / 2 + turn * 2);
                    line(corner, p.add(0, .66 * s, 0), .048, color, .96);
                    line(corner, p.add(0, -.66 * s, 0), .048, color, .96);
                }
                arc(p, axis, Y.scale(s), .56, 0, TAU, .030, color, .72);
                line(p, o, .022, color, .48);
            }
            // 中心悬浮旋转双核日蚀棱晶
            Vec3 core = o.add(0, .24 * s * sin(t * .048), 0);
            for (int j = 0; j < 6; j++) {
                double a = turn * 2.2 + j * TAU / 6;
                Vec3 v1 = radial(core, X, Z, .42, a);
                Vec3 v2 = radial(core, X, Z, .42, a + TAU / 6);
                int col = j % 2 == 0 ? GOLD : RED;
                line(v1, core.add(0, .78 * s, 0), .046, col, .95);
                line(v1, core.add(0, -.78 * s, 0), .046, col, .95);
                line(v1, v2, .040, PEARL, .88);
            }
            arc(core, ax1, Y.scale(s), 1.38, 0, TAU, .052, PEARL, .82);
            // 触发耳语时的共振星屑瀑布
            if (cooldown > 820) {
                for (int i = 0; i < 48; i++) {
                    double f = (900 - cooldown + t - ticks - i * .45) / 56;
                    if (f <= 0 || f >= 1) continue;
                    Vec3 p = radial(o, X, Z, 1.1 + i % 8 * .44, i * 2.4 + f * .8).add(0, -1.65 * f, 0);
                    line(p, p.add(.03, .16, 0), .055, i % 3 == 0 ? RED : i % 3 == 1 ? GOLD : BLUE, sin(PI * f));
                }
            }
        }
    }
}
