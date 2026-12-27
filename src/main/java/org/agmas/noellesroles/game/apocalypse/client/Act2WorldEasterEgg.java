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
import org.agmas.noellesroles.game.apocalypse.ApocalypseManager.Knight;
import org.agmas.noellesroles.init.ModEffects;

import static org.agmas.noellesroles.game.apocalypse.client.ApocalypseWorldRenderer.DARK_SOLID;
import static org.agmas.noellesroles.game.apocalypse.client.ApocalypseWorldRenderer.GLOW;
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
    private static final Knight[] SEALS = Knight.values();
    private static final MultiBufferSource.BufferSource BUFFER = MultiBufferSource.immediate(new ByteBufferBuilder(262144));
    private static ClientLevel world;
    private static boolean preview, running, outside;
    private static float intensity, alignment, indoorFade;
    private static int ticks, roundTicks, cooldown, nextTrail;
    private static Vec3 anchor, floor;
    private static boolean altarOutside;
    private static double instrumentScale;
    private static int seals, sealMask;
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
        sealMask = 0;
        for (Knight knight : SEALS) {
            if (preview || data != null && data.inscription(knight) != null) sealMask |= 1 << knight.ordinal();
        }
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
        var light = new Brush(pose, BUFFER.getBuffer(GLOW));
        light.sun(sun, sunHorizontal, sunVertical, celestialTime, horn);
        BUFFER.endBatch(GLOW);

        // Pass 2: 血月暗核（遮挡太阳边缘形成震撼日蚀！）+ 窗外尖碑暗影轮廓
        var ink = new Brush(pose, BUFFER.getBuffer(DARK_SOLID));
        ink.disc(moon, u, moonVertical, 17.2, 0x13081F, seals >= 2 ? 1.05 / max(0.25, intensity) : 1.25);
        ink.disc(moon, u, moonVertical, 14.8, 0x1E091A, 0.72);
        if (horn == 4) {
            // 第四号角日月三分晦暗：暗紫虚空噬咬片
            ink.disc(sun.add(sunHorizontal.scale(-5.5)), sunHorizontal, sunVertical, 11.2, 0x12061D, 0.95);
        }
        boolean altar = floor != null && (!running || preview) && floor.distanceToSqr(camera) < 110 * 110;
        if (altar && anchor != null) ink.armillaryAltar(anchor.subtract(camera), t, false);
        if (horn == 2) ink.bloodTideSky(celestialTime, false);
        if (horn == 3) ink.wormwoodComet(celestialTime, false);
        if (horn == 4) ink.eclipseFracture(moon, sun, u, moonVertical, celestialTime, false);
        if (indoorFade < 1) for (Trail meteor : METEORS) ink.trail(meteor, camera, t, horn == 1 ? 26 : 36, false);
        if (running && indoorFade > 0) {
            for (Obelisk ob : OBELISKS) ink.obeliskShadow(ob, camera, t);
        }
        BUFFER.endBatch(DARK_SOLID);

        // Pass 3: 血月光冕与行星星环、3 层极光天幕、苍穹星盘、四号角奇观、流星、巨雷、窗外尖碑与大厅立体浑天仪
        light = new Brush(pose, BUFFER.getBuffer(GLOW));
        light.sky(moon, sun, u, moonVertical, celestialTime, horn);
        if (indoorFade < 1) {
            for (Trail m : METEORS) light.trail(m, camera, t, horn == 1 ? 26 : 36, true);
        }
        light.thunder(thunder, camera, t);
        light.thunder(thunder2, camera, t);
        if (running) {
            for (Trail trail : WINDOWS) light.trail(trail, camera, t, 18, true);
            if (indoorFade > 0) for (Obelisk ob : OBELISKS) light.obeliskGlow(ob, camera, t);
        }
        if (altar) {
            light.altarFloor(floor.subtract(camera), t);
            if (anchor != null) light.armillaryAltar(anchor.subtract(camera), t, true);
            if (altarOutside) light.landmarks(floor.subtract(camera), t);
        }
        BUFFER.endBatch(GLOW);
    }

    // 所有顶点均为相机相对坐标。只读深度，屋顶和车厢自然遮挡星体，透过车窗可一览苍穹巨象。
    private record Brush(ApocalypseWorldRenderer.Mesh mesh) {
        Brush(PoseStack.Pose pose, VertexConsumer vertices) {
            this(new ApocalypseWorldRenderer.Mesh(pose, vertices));
        }

        void point(Vec3 point, int color, double opacity) {
            mesh.vertex(point, color, (float) (opacity * intensity));
        }

        void quad(Vec3 first, Vec3 second, Vec3 third, Vec3 fourth, int low, int high, double bottom, double top) {
            mesh.quad(first, second, third, fourth, low, high, (float) (bottom * intensity), (float) (top * intensity));
        }

        void glow(Vec3 start, Vec3 end, double width, int color, double alpha) {
            mesh.flare(start, end, Vec3.ZERO, width, color, color, (float) (alpha * intensity));
        }

        void crystal(Vec3 center, double radius, double height, double turn, int color, double alpha, boolean light) {
            Vec3 top = center.add(0, height, 0), bottom = center.add(0, -height, 0);
            Vec3 last = radial(center, X, Z, radius, turn);
            for (int face = 1; face <= 4; face++) {
                Vec3 next = radial(center, X, Z, radius, turn + face * PI / 2);
                boolean lit = face % 2 == 0;
                int base = light ? color : lit ? 0x4C3541 : 0x140D20;
                double shade = alpha * (light ? lit ? .52 : .19 : 1);
                quad(last, next, top, top, base, light ? PEARL : 0x785632, shade, light ? alpha * .12 : alpha);
                quad(last, next, bottom, bottom, base, light ? color : 0x070410, shade * .78, light ? 0 : alpha);
                last = next;
            }
            if (light) mesh.halo(center, Vec3.ZERO, radius * 2.8, color, (float) (alpha * intensity * .46));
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

        void arc(Vec3 center, Vec3 axis, Vec3 vertical, double radius, double angle, double sweep,
                 double width, int color, double alpha) {
            int steps = clamp((int) ceil(sweep * (radius * .38 + 4)), 10, 64);
            double span = max(width, min(1.12, radius * .052));
            Vec3 last = radial(Vec3.ZERO, axis, vertical, 1, angle);
            for (int step = 1; step <= steps; step++) {
                Vec3 next = radial(Vec3.ZERO, axis, vertical, 1, angle + sweep * step / steps);
                mesh.ribbon(center.add(last.scale(radius)), center.add(next.scale(radius)),
                        last.scale(span), next.scale(span), color, color, (float) (alpha * intensity));
                last = next;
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
                glow(a, b, major ? .94 : mid ? .61 : .34, major ? PEARL : GOLD, (major ? .88 : .66) * dim);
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
                    glow(radial(top, X, Z, domeR, angle),
                            radial(top, X, Z, major ? domeR - 3.8 : domeR - 1.4, angle),
                            major ? .66 : .35, major ? PEARL : GOLD, major ? .82 : .50);
                }
            }

            // 2 印全交蚀：遮天蔽日的钻石戒巨耀 + 苍穹七芒星穹顶 + 7 瓣天际巨翼光弧
            if (seals >= 2 && alignment > .80) {
                eclipse(moon, sun, u, v, top, t);
            }

            // 四段号角专属世界级苍穹奇观
            if (horn == 2) bloodTideSky(t, true);
            else if (horn == 3) wormwoodComet(t, true);
            else if (horn == 4) eclipseFracture(moon, sun, u, v, t, true);

            if (outside || running) showers(top, t, horn);

            // 环绕苍穹的双色银河星带（160 颗高低交错微光星芒）
            for (int i = 0; i < 160; i++) {
                double a = i * TAU / 160 + t * .0006;
                double h = 16 + 11 * sin(a * 2 + 0.4) + 5 * sin(i * 17.4);
                Vec3 star = radial(Y.scale(h), X, Z, 65 + 6 * cos(i * 9.1), a);
                int col = i % 5 == 0 ? BLUE : (i % 2 == 0 ? GOLD : RED);
                double tw = .36 + .44 * pow(.5 + .5 * sin(t * .05 + i * 1.7), 2);
                double sz = .22 + .24 * abs(sin(i * 31));
                glow(star.add(0, -sz, 0), star.add(0, sz, 0), .13, col, tw);
                if (i % 7 == 0) {
                    Vec3 side = new Vec3(-sin(a), 0, cos(a)).scale(sz * 0.85);
                    glow(star.subtract(side), star.add(side), .10, PEARL, tw * 0.85);
                }
            }
        }

        void aurora(double t, boolean red, int layerIdx) {
            int color = layerIdx == 1 ? (red ? BLUE : PEARL) : (red ? RED : GOLD);
            int topColor = red ? 0x6729aa : PEARL;
            double strength = (red ? 1 - balance * .55 : 1 + balance * .55) * (layerIdx == 1 ? .22 : .36);
            double height = layerIdx == 1 ? 24 : 19;
            for (int i = 0; i < 72; i++) {
                double a = i / 72.0, b = (i + 1) / 72.0;
                Vec3 p = auroraPoint(a, t, red, layerIdx);
                Vec3 q = auroraPoint(b, t, red, layerIdx);
                double pa = pow(sin(PI * a), 1.3) * strength;
                double qa = pow(sin(PI * b), 1.3) * strength;
                Vec3 fold = new Vec3(0, 5.6, red ? 4.2 : -4.2);
                quad(p, q, q.add(fold), p.add(fold), layerIdx == 1 ? BLUE : PEARL, color, (pa + qa) * .29, 0);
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

        void bloodTideSky(double time, boolean light) {
            double surge = DualityHud.tidePulse() ? 1 : .52;
            Vec3 last = null, lastCurl = null;
            for (int step = 0; step <= 64; step++) {
                double angle = step * TAU / 64;
                double wave = 18 + 6 * sin(angle * 6 - time * .08);
                Vec3 foot = radial(Y.scale(wave), X, Z, 56, angle);
                Vec3 curl = radial(Y.scale(wave + 6), X, Z, 51 + 3 * sin(angle * 8 + time * .04), angle);
                if (last != null) {
                    if (light) {
                        quad(last, foot, curl, lastCurl, 0xFF5360, RED, .45 * surge, .19 * surge);
                        quad(lastCurl, curl, foot.add(0, 24, 0), last.add(0, 24, 0), RED, 0x690C30, .19 * surge, 0);
                        quad(last, foot, foot.add(0, -5, 0), last.add(0, -5, 0), RED, 0x830529, .28 * surge, 0);
                    } else {
                        quad(last, foot, curl, lastCurl, 0x18041A, 0x5D102A, .56 * surge, .32 * surge);
                        quad(lastCurl, curl, foot.add(0, 19, 0), last.add(0, 19, 0), 0x430E24, 0x170916, .32 * surge, 0);
                    }
                }
                last = foot;
                lastCurl = curl;
            }
        }

        void wormwoodComet(double time, boolean light) {
            double phase = time * .0038 % 1;
            double fade = min(1, min(phase, 1 - phase) * 12);
            Vec3 head = new Vec3(-72 + 144 * phase, 56 - 20 * phase, -38 + 26 * sin(phase * PI));
            Vec3 axis = new Vec3(-1, .28, -.16).normalize();
            Vec3 side = axis.cross(head).normalize();
            crystal(head, 3.45, 4.2, time * .032, WORMWOOD, fade, light);
            if (!light) return;
            arc(head, side, head.normalize().cross(side), 4.4, 0, TAU, 1.65, WORMWOOD, .65 * fade);
            Vec3 last = head, wing = side.scale(4.2);
            for (int step = 1; step <= 24; step++) {
                double fraction = step / 24.0;
                Vec3 point = head.add(axis.scale(fraction * 48)).add(0, 2.2 * sin(fraction * 10 - time * .08) * fraction, 0);
                Vec3 width = side.scale((1 - fraction) * 4.2);
                float opacity = (float) (fade * intensity * (1 - fraction));
                mesh.ribbon(last, point, wing, width, WORMWOOD, GOLD, opacity * .78f);
                mesh.ribbon(last, point, wing.scale(.44), width.scale(.44), 0xDCFFC8, WORMWOOD, opacity);
                last = point;
                wing = width;
            }
        }

        void eclipseFracture(Vec3 moon, Vec3 sun, Vec3 axis, Vec3 vertical, double time, boolean light) {
            for (int index = 0; index < 9; index++) {
                double angle = index * TAU / 9 + time * .004;
                Vec3 center = index % 2 == 0 ? sun : moon;
                Vec3 start = radial(center, axis, vertical, 8.5, angle);
                Vec3 mid = radial(center, axis, vertical, 17.5, angle + .14 * sin(time * .09 + index));
                Vec3 end = radial(center, axis, vertical, 26, angle - .08 * cos(time * .08 + index));
                Vec3 span = radial(Vec3.ZERO, axis, vertical, 1.18, angle + PI / 2);
                for (int sign = -1; sign <= 1; sign += 2) {
                    Vec3 edge = mid.add(span.scale(sign));
                    if (light) {
                        glow(start, edge, .73, ECLIPSE_PURPLE, .74);
                        glow(edge, end, .88, sign > 0 ? RED : BLUE, .72);
                    } else quad(start, mid, end, edge, 0x03010B, 0x271030, .95, .94);
                }
            }
        }

        void eclipse(Vec3 moon, Vec3 sun, Vec3 u, Vec3 v, Vec3 top, double t) {
            double alpha = clamp((alignment - .80) / .20, 0, 1);
            double turn = t * .0032;
            // 环绕交蚀双星的巨型七芒圣阵（R=27）
            for (int i = 0; i < 7; i++) {
                double angle = turn + i * TAU / 7;
                Vec3 p = radial(moon, u, v, 27, angle);
                glow(p, radial(moon, u, v, 27, angle + 3 * TAU / 7), .98,
                        i % 2 == 0 ? GOLD : RED, alpha * .58);
                glow(p, radial(moon, u, v, 29.5, angle), .86, PEARL, alpha * .88);
            }
            // 钻石戒爆裂十字巨耀
            Vec3 diamond = radial(sun, u, v, 14.5, .96);
            glow(diamond.add(v.scale(-7.5)), diamond.add(v.scale(7.5)), .65, PEARL, alpha);
            glow(diamond.add(u.scale(-5.8)), diamond.add(u.scale(5.8)), .48, GOLD, alpha);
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
                glow(rim, breakPoint, .86, ECLIPSE_PURPLE, alpha);
                glow(breakPoint, radial(moon, u, v, 22.8, angle + .04), .64, RED, alpha * .85);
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
                glow(p, tip, horn == 1 ? .88 : .48, c, glint);
                glow(p, p.lerp(tip, .42), .28, i % 2 == 0 ? PEARL : BLUE, glint);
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
                glow(p, q, 1.85, strike.color, flash * .65);
                glow(p, q, .42, strike.color == BLUE ? PEARL : BLUE, flash * .92);
                if (i == 4 || i == 7) {
                    Vec3 fork = q.add(4.2 * cos(i * 3.1), -3.8, 3.6 * sin(i * 2.7));
                    glow(q, fork, .75, strike.color, flash * .55);
                }
                p = q;
            }
        }

        void trail(Trail trail, Vec3 camera, double time, int duration, boolean light) {
            if (trail == null) return;
            double phase = (time - trail.start) / duration;
            if (phase < 0 || phase >= 1) return;
            boolean meteor = duration > 18;
            double size = meteor ? .82 : .23;
            double alpha = sin(PI * phase) * (meteor ? 1 - indoorFade : .72);
            Vec3 head = trail.origin.subtract(camera).add(trail.direction.scale((phase - .5) * duration * .75 + 10));
            if (meteor) crystal(head, size, size * 1.24, time * .12, trail.color, alpha, light);
            if (!light) return;
            Vec3 side = head.cross(trail.direction).normalize();
            Vec3 last = head, wing = side.scale(size * 1.58);
            for (int step = 1; step <= 10; step++) {
                double fraction = step / 10.0;
                Vec3 point = head.subtract(trail.direction.scale(fraction * 11))
                        .add(0, trail.electric ? .32 * sin(fraction * 8 + time * .24) * fraction : 0, 0);
                Vec3 width = side.scale(size * 1.58 * (1 - fraction));
                float glow = (float) (alpha * intensity * (1 - fraction));
                mesh.ribbon(last, point, wing, width, trail.color, RED, glow);
                if (trail.glint) mesh.ribbon(last, point, wing.scale(.42), width.scale(.42), PEARL, trail.color, glow * .84f);
                last = point;
                wing = width;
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
            Vec3 ridge = base.subtract(base.normalize().scale(.95));
            for (int sign = -1; sign <= 1; sign += 2) {
                quad(base.add(side.scale(sign * 1.6)), ridge, top, top.add(side.scale(sign * .18)),
                        sign < 0 ? 0x0C0713 : 0x32213C, 0x1A0B1D, alpha, alpha * .82);
            }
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
            glow(base.subtract(side.scale(1.6)), top.subtract(side.scale(0.18)), .76, c, alpha);
            glow(base.add(side.scale(1.6)), top.add(side.scale(0.18)), .76, c, alpha);
            // 尖碑中段悬浮光环
            Vec3 mid = base.lerp(top, 0.62);
            arc(mid, side, base.lengthSqr() < 1e-8 ? Y : base.cross(side).normalize(), 2.2, t * .04, TAU, .16, ob.crimson ? BLUE : PEARL, alpha * .8);
            // 尖顶闪耀十字星
            glow(top.add(0, -1.6, 0), top.add(0, 2.2, 0), .24, PEARL, alpha);
            glow(top.subtract(side.scale(1.4)), top.add(side.scale(1.4)), .18, c, alpha);
        }

        /** 扩大的大厅启示录地面玫瑰星阵（半径 4.8 格） */
        void altarFloor(Vec3 center, double t) {
            double turn = t * .009;
            arc(center, X, Z, 4.85, 0, TAU, .095, GOLD, .90);
            arc(center, X, Z, 4.42, 0, TAU, .072, RED, .76);
            arc(center, X, Z, 3.25, -turn, TAU, .055, PEARL, .58);
            for (int i = 0; i < 12; i++) {
                double a = turn + i * TAU / 12;
                glow(radial(center, X, Z, 4.42, a), radial(center, X, Z, 4.85, a), .05, GOLD, .82);
            }
            for (int i = 0; i < 8; i++) {
                double angle = turn + i * TAU / 8;
                Vec3 tip = radial(center, X, Z, 4.22, angle);
                Vec3 left = radial(center, X, Z, 2.55, angle - .28);
                Vec3 right = radial(center, X, Z, 2.55, angle + .28);
                int color = i % 2 == 0 ? GOLD : RED;
                glow(center, left, .16, color, .72);
                glow(left, tip, .16, color, .72);
                glow(tip, right, .16, color, .72);
                glow(right, center, .16, color, .72);
                if (i % 2 == 0) {
                    int seal = ApocalypseClient.SEAL_COLORS[i / 2];
                    arc(tip, X, Z, .42, angle, TAU, .055, seal, .95);
                    Vec3 point = radial(tip, X, Z, .34, angle);
                    for (int j = 1; j <= 4; j++) {
                        Vec3 next = radial(tip, X, Z, .34, angle + j * TAU / 4);
                        glow(point, next, .055, seal, .94);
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
                    glow(base.add(0, j * 2.4, 0), base.add(0, (j + 1) * 2.4, 0),
                            .46 * (1 - f) + .08, color, (1 - f) * .54);
                }
                Vec3 star = base.add(0, 18 + sin(t * .038 + i) * .8, 0);
                arc(star, X, Z, 1.35, t * .02 + i, TAU, .09, color, .72);
                glow(star.add(0, -1.1, 0), star.add(0, 1.1, 0), .18, PEARL, .92);
                glow(star.add(X.scale(-.85)), star.add(X.scale(.85)), .14, color, .86);
            }
        }

        void orbit(Vec3 center, Vec3 axis, Vec3 vertical, double radius, int tint, double alpha, boolean light) {
            Vec3 last = axis;
            Vec3 normal = axis.cross(vertical).normalize().scale(.046 * instrumentScale);
            for (int step = 1; step <= 48; step++) {
                Vec3 next = radial(Vec3.ZERO, axis, vertical, 1, step * TAU / 48);
                Vec3 start = center.add(last.scale(radius)), end = center.add(next.scale(radius));
                if (light) {
                    mesh.ribbon(start, end, last.scale(.19), next.scale(.19), GOLD, tint, (float) (.65 * alpha * intensity));
                    quad(start, end, end.add(normal.scale(3)), start.add(normal.scale(3)), PEARL, tint, .45 * alpha, 0);
                } else {
                    Vec3 inside = center.add(last.scale(radius - .14)), innerEnd = center.add(next.scale(radius - .14));
                    quad(start, end, innerEnd, inside, 0x694329, 0x0D0917, alpha, alpha);
                    quad(inside, innerEnd, innerEnd.subtract(normal), inside.subtract(normal), 0x2D2131, 0x080411, alpha, alpha);
                }
                last = next;
            }
        }

        void armillaryAltar(Vec3 center, double time, boolean light) {
            double alpha = clamp((center.length() - .92) / 1.6, 0, 1);
            if (alpha <= 0) return;
            double turn = time * .009;
            double scale = instrumentScale;
            Vec3 axis = new Vec3(cos(turn), 0, sin(turn));
            Vec3 side = new Vec3(-sin(turn), 0, cos(turn));
            orbit(center, axis, side.scale(.98).add(Y.scale(.19 * scale)), 2.25, GOLD, alpha, light);
            orbit(center, axis, side.scale(.56).add(Y.scale(.81 * scale)), 1.98, RED, alpha, light);
            orbit(center, side, axis.scale(.62).add(Y.scale(-.78 * scale)), 1.72, BLUE, alpha, light);
            for (int index = 0; index < SEALS.length; index++) {
                double angle = turn + index * TAU / SEALS.length;
                Vec3 stone = radial(center, axis, side, 2.27, angle).add(0, scale * (.42 * sin(angle)
                        + .13 * cos(index * 2 + time * .043)), 0);
                boolean opened = (sealMask & (1 << index)) != 0;
                int tint = ApocalypseClient.SEAL_COLORS[index];
                double strength = light ? opened ? .85 + .15 * sin(time * .062 + index) : .045 : .94;
                crystal(stone, .27, .56 * scale, angle + time * .035, tint, strength * alpha, light);
                if (light && opened) arc(stone, X, Z, .39, 0, TAU, .12, tint, .66 * alpha);
            }
            double breath = .5 + .5 * sin(time * .048);
            Vec3 core = center.add(0, (.24 * breath - .12) * scale, 0);
            crystal(core, .58 + breath * .065, .95 * scale, turn * 2, GOLD, alpha * (light ? .46 : .93), light);
            crystal(core, .32, .64 * scale, -turn * 3, PEARL, alpha * (light ? .63 + breath * .3 : .8), light);
            if (!light || cooldown <= 820) return;
            for (int index = 0; index < 36; index++) {
                double phase = (900 - cooldown + time - ticks - index * .58) / 56;
                if (phase <= 0 || phase >= 1) continue;
                Vec3 point = radial(center, X, Z, 1.1 + index % 8 * .44, index * 2.4 + phase * .8).add(0, -1.65 * phase, 0);
                glow(point, point.add(.09, .28, 0), .12, ApocalypseClient.SEAL_COLORS[index % 6], alpha * sin(PI * phase));
            }
        }
    }
}
