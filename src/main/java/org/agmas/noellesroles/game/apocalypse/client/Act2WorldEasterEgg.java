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
import net.minecraft.network.chat.Component;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import org.joml.Vector3f;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.client.StormClient;
import org.agmas.noellesroles.game.apocalypse.ApocalypseChronicleSavedData.Act;
import org.agmas.noellesroles.init.ModEffects;

import static java.lang.Math.*;

@Environment(EnvType.CLIENT)
public final class Act2WorldEasterEgg {
    private static final int GOLD = 0xffca65, RED = 0xff244c, BLUE = 0x589cff, PEARL = 0xfff2c2;
    private static final Vec3 X = new Vec3(1,0,0), Y = new Vec3(0,1,0), Z = new Vec3(0,0,1);
    private static final RenderType INK = layer(false), LIGHT = layer(true);
    private static final MultiBufferSource.BufferSource BUFFER = MultiBufferSource.immediate(new ByteBufferBuilder(131072));
    private static ClientLevel world;
    private static boolean preview, running, outside;
    private static float intensity, alignment;
    private static int ticks, roundTicks, cooldown, nextTrail;
    private static Vec3 anchor;
    private static final DustParticleOptions GOLD_DUST = new DustParticleOptions(new Vector3f(1, .62f, .19f), .55f);
    private static final DustParticleOptions RED_DUST = new DustParticleOptions(new Vector3f(.46f, .035f, .09f), .52f);
    private static final Trail[] WINDOWS = new Trail[4];
    private static Trail meteor, thunder;
    private static Vec3 floor;
    private static boolean altarOutside;
    private static int seals;
    private static double skyTime;
    private static float balance;

    private record Trail(Vec3 origin, Vec3 direction, int start, boolean electric, boolean glint) {}

    private static RenderType layer(boolean light) {
        return RenderType.create(light ? "act2_light" : "act2_ink", DefaultVertexFormat.POSITION_COLOR,
                VertexFormat.Mode.QUADS, 16384, false, false, RenderType.CompositeState.builder()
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
        return .36f * intensity;
    }

    public static float fogTintStrength() {
        var camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        return outside && camera.getFluidInCamera() == FogType.NONE && skyTintStrength() > 0 ? .22f * intensity : 0;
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
        balance = Mth.lerp(.08f, balance, dueling ? Mth.clamp(DualityHud.balance() / 100f, -1, 1) : 0);
        intensity = Mth.lerp(.09f, intensity, dueling ? 1 : seals == 0 ? .65f : seals == 1 ? .85f : 1);
        alignment = Mth.lerp(dueling ? .1f : .045f, alignment, seals / 2f);
        skyTime += dueling ? 2.3 : 1;
        if (cooldown > 0) cooldown--;
        if (running && !preview) anchor = floor = null;

        outside = world.canSeeSky(BlockPos.containing(mc.gameRenderer.getMainCamera().getPosition()));
        var random = world.random;
        if (outside && ticks % (dueling ? 18 : 68) == 0)
            meteor = new Trail(player.position().add(-24, 41, random.nextInt(41) - 20),
                    new Vec3(1, -.42, .25), ticks, dueling, true);
        if (dueling && ticks % 35 == 0) {
            double angle = random.nextDouble() * TAU;
            Vec3 at = player.position().add(cos(angle) * 66, 8, sin(angle) * 66);
            thunder = new Trail(at, Y, ticks, true, false);
            player.playSound(SoundEvents.LIGHTNING_BOLT_THUNDER, .19f, balance > 0 ? 1.14f : .78f);
        }
        if (!running || preview) {
            if (floor == null || !preview && ticks % 20 == 0) {
                Vec3 spawn = preview ? player.position() : AreasWorldComponent.KEY.maybeGet(world)
                        .map(area -> area.getSpawnPos()).map(pos -> pos.pos)
                        .orElseGet(() -> world.getSharedSpawnPos().getBottomCenter());
                placeAltar(spawn);
            }
            double distance = floor == null ? Double.POSITIVE_INFINITY
                    : floor.subtract(player.position()).horizontalDistance();
            if (floor != null && cooldown == 0 && distance <= 9 && abs(floor.y - player.getY()) <= 5
                    && (player.getXRot() < -15 || distance <= 4.5)) {
                cooldown = 900;
                player.playSound(SoundEvents.BELL_RESONATE, .32f, .78f);
                player.playSound(TMMSounds.UI_PIANO, .25f, .95f);
                player.displayClientMessage(Component.translatable("message.noellesroles.apocalypse.act2_whisper."
                        + random.nextInt(4)), true);
            }
            if (anchor != null && distance < 24 && ticks % 3 == 0) {
                double angle = random.nextDouble() * TAU;
                Vec3 spark = anchor.add(cos(angle) * 1.6, (random.nextDouble() - .5) * 1.2 * instrumentScale, sin(angle) * 1.6);
                particle(ParticleTypes.END_ROD, spark, 0, .012, 0);
                particle(RED_DUST, spark.add(0, -.5 * instrumentScale, 0), 0, .012, 0);
            }
        }
        if (running) roundParticles(player);
    }

    private static void clearScene() {
        anchor = floor = null;
        meteor = thunder = null;
        java.util.Arrays.fill(WINDOWS, null);
    }

    private static double instrumentScale;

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
        double clearance = 10;
        BlockPos low = BlockPos.containing(floor.add(-2.1, 0, -2.1));
        BlockPos high = BlockPos.containing(floor.add(2.1, 0, 2.1));
        for (int x = low.getX(); x <= high.getX(); x++) {
            for (int z = low.getZ(); z <= high.getZ(); z++) {
                for (int dy = 0; dy <= 9; dy++) {
                    BlockPos ceiling = new BlockPos(x, low.getY() + dy, z);
                    if (ceiling.getY() <= base.getY()) continue;
                    var collision = world.getBlockState(ceiling).getCollisionShape(world, ceiling);
                    if (collision.isEmpty()) continue;
                    clearance = min(clearance, ceiling.getY() + collision.min(net.minecraft.core.Direction.Axis.Y) - floor.y);
                    break;
                }
            }
        }
        double height = min(clamp((clearance + .04) * .56, 2.5, 4.6) - .04, clearance * .56);
        instrumentScale = min(1, min(height, clearance - height) / 1.85);
        anchor = instrumentScale > .25 ? floor.add(0, height, 0) : null;
        altarOutside = world.canSeeSky(BlockPos.containing(floor));
    }

    private static void roundParticles(net.minecraft.client.player.LocalPlayer player) {
        var random = world.random;
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        boolean bell = roundTicks == 1200 || roundTicks == 3000;
        if (bell) player.playSound(SoundEvents.BELL_RESONATE, .18f, .58f);
        if (bell || ticks >= nextTrail) {
            nextTrail = ticks + 9 + random.nextInt(6);
            for (int i = 0; i < WINDOWS.length; i++) {
                double angle = toRadians(player.getYRot()) + (i % 2 == 0 ? 1 : -1) * (.52 + i * .37);
                Vec3 side = new Vec3(-sin(angle), 0, cos(angle));
                Vec3 at = eye.add(side.scale(13 + random.nextDouble() * 12)).add(0, 1 + random.nextDouble() * 4, 0);
                WINDOWS[i] = new Trail(at, side.cross(Y).add(0, -.21, 0), ticks + i * 2, i % 2 == 1, true);
            }
        }
        for (int i = 0; i < 3; i++) {
            double angle = random.nextDouble() * TAU;
            double distance = 5.5 + random.nextDouble() * 8.5;
            Vec3 delta = new Vec3(cos(angle) * distance, random.nextDouble() * 4.8 - 2.4, sin(angle) * distance);
            if (delta.lengthSqr() > 196 || delta.lengthSqr() < 36 && delta.normalize().dot(look) > .65) continue;
            Vec3 at = eye.add(delta);
            if (world.getBlockState(BlockPos.containing(at)).isAir())
                particle(delta.y > 0 ? GOLD_DUST : RED_DUST, at, .01 * sin(angle), delta.y > 0 ? -.014 : .009, .01 * cos(angle));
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
        double celestialTime = skyTime + (t - ticks) * (DualityHud.active() ? 2.3 : 1);
        double offset = 39 * (1 - alignment);
        Vec3 moon = new Vec3(-offset, 62, -offset);
        Vec3 sun = new Vec3(offset + 5.1 * alignment * alignment, 64 + 3 * alignment, offset);
        Vec3 u = new Vec3(.70710678, 0, -.70710678);
        Vec3 moonVertical = moon.normalize().cross(u).normalize();
        Vec3 sunHorizontal = sun.normalize().cross(moonVertical).normalize();
        if (sunHorizontal.dot(u) < 0) sunHorizontal = sunHorizontal.scale(-1);
        Vec3 sunVertical = sun.normalize().cross(sunHorizontal);
        var pose = context.matrixStack().last();
        var light = new Brush(pose, BUFFER.getBuffer(LIGHT));
        light.sun(sun, sunHorizontal, sunVertical, celestialTime);
        BUFFER.endBatch(LIGHT);

        var ink = new Brush(pose, BUFFER.getBuffer(INK));
        ink.disc(moon, u, moonVertical, 10.4, 0x160b23, seals >= 2 ? 1 / intensity : 1.31);
        BUFFER.endBatch(INK);

        light = new Brush(pose, BUFFER.getBuffer(LIGHT));
        light.sky(moon, sun, u, moonVertical, celestialTime);
        if (outside) {
            light.trail(meteor, camera, t, 33);
        }
        light.thunder(thunder, camera, t);
        if (running) for (Trail trail : WINDOWS) light.trail(trail, camera, t, 17);
        if (floor != null && (!running || preview) && floor.distanceToSqr(camera) < 96 * 96) {
            light.altarFloor(floor.subtract(camera), t);
            if (anchor != null) light.altar(anchor.subtract(camera), t);
            if (altarOutside) light.landmarks(floor.subtract(camera), t);
        }
        BUFFER.endBatch(LIGHT);
    }

    // 所有顶点均为相机相对坐标。只读深度，屋顶和车厢自然遮挡星体。
    private record Brush(PoseStack.Pose pose, VertexConsumer vertices) {
        void point(Vec3 p, int color, double opacity) {
            vertices.addVertex(pose,(float)p.x,(float)p.y,(float)p.z)
                    .setColor(color >> 16 & 255,color >> 8 & 255,color & 255,(int)(255*clamp(opacity*intensity,0,1)));
        }

        void line(Vec3 a, Vec3 b, double width, int c, double alpha) {
            Vec3 n = a.cross(b);
            if (n.lengthSqr() < 1e-8) {
                Vec3 dir = b.subtract(a);
                n = dir.cross(abs(dir.y) > .9 ? X : Y);
            }
            if (n.lengthSqr() < 1e-8) return;
            n = n.normalize().scale(width*.5);
            point(a.add(n),c,alpha);
            point(a.subtract(n),c,alpha);
            point(b.subtract(n),c,alpha);
            point(b.add(n),c,alpha);
        }

        Vec3 radial(Vec3 center, Vec3 u, Vec3 v, double r, double a) {
            return center.add(u.scale(r*cos(a))).add(v.scale(r*sin(a)));
        }

        void disc(Vec3 o, Vec3 u, Vec3 v, double r, int c, double alpha) {
            Vec3 p = o.add(u.scale(r));
            for (int i=1;i<=48;i++) {
                Vec3 q = radial(o,u,v,r,i*PI/24);
                point(o,c,alpha);
                point(p,c,alpha);
                point(q,c,alpha);
                point(o,c,alpha);
                p = q;
            }
        }

        void arc(Vec3 o, Vec3 u, Vec3 v, double r, double angle, double sweep, double w, int c, double alpha) {
            int steps = max(8,(int)ceil(sweep*r*.65 + sweep*5));
            Vec3 p = radial(o,u,v,r,angle);
            for (int i=1;i<=steps;i++) {
                Vec3 q = radial(o,u,v,r,angle+sweep*i/steps);
                line(p,q,w,c,alpha);
                p = q;
            }
        }

        void sun(Vec3 sun, Vec3 u, Vec3 v, double t) {
            disc(sun, u, v, 8.65, 0xfffff4, 1);
            double breath = .5 + .5 * sin(t * .051);
            arc(sun, u, v, 8.7, 0, TAU, 2.9 + breath, GOLD, .28 + .12 * breath);
            arc(sun, u, v, 9.8, 0, TAU, 4 + breath, GOLD, .12);
            arc(sun, u, v, 9, 0, TAU, .35, PEARL, .95);
            arc(sun, u, v, 11.1, 0, TAU, .11, GOLD, .78);
            for (int i = 0; i < 48; i++) {
                double angle = t * .005 + i * TAU / 48;
                double radius = i % 3 == 0 ? 11.7 + (i % 6 == 0 ? 4 : 2) : 10.6;
                line(radial(sun, u, v, i % 3 == 0 ? 9.2 : 11.1, angle),
                        radial(sun, u, v, radius, angle), i % 3 == 0 ? .22 : .075, GOLD, .8);
            }
        }

        void sky(Vec3 moon, Vec3 sun, Vec3 u, Vec3 v, double t) {
            double pulse = .55 + .17 * sin(t * .065);
            arc(moon, u, v, 10.53, 0, TAU, 1.8, RED, pulse * .48);
            arc(moon, u, v, 10.53, 0, TAU, .23, RED, 1);
            arc(moon, u, v, 11.05, 0, TAU, .19, 0xff6479, .73);
            Vec3 tilt = v.scale(.47).add(moon.normalize().scale(.88));
            arc(moon, u, tilt, 12.4, .18, PI * .92, .18, BLUE, .87);
            arc(moon, u, tilt, 12.4, PI + .20, PI * .89, .09, BLUE, .43);

            aurora(t, false);
            aurora(t, true);
            Vec3 top = Y.scale(63);
            if (seals > 0) {
                arc(top, X, Z, 26, t * .005, TAU, .12, GOLD, .58);
                arc(top, u, new Vec3(.66, .36, .66), 24, -t * .006, 4.9, .12, PEARL, .65);
                arc(top, u, Y, 14, 0, PI, .14, GOLD, .61);
                for (int i = 0; i < 48; i++) {
                    double angle = t * .005 + i * TAU / 48;
                    line(radial(top, X, Z, 26, angle),
                            radial(top, X, Z, i % 6 == 0 ? 23.6 : 25.28, angle), .11, GOLD, .64);
                }
            }
            if (seals >= 2 && alignment > .84) eclipse(moon, sun, u, v, t);
            if (outside || running) showers(top, t);
            for (int i = 0; i < 112; i++) {
                double a = i * TAU / 112 + t * .0007;
                double h = 18 + 7 * sin(a * 2) + 3 * sin(i * 17.4);
                Vec3 star = radial(Y.scale(h), X, Z, 63 + 5 * cos(i * 9.1), a);
                line(star, star.add(0, .18 + .16 * sin(i * 31), 0), .11,
                        i % 2 == 0 ? GOLD : RED, .36 + .28 * sin(t * .045 + i));
            }
        }

        void aurora(double t, boolean red) {
            int color = red ? RED : GOLD;
            double strength = (red ? 1 - balance * .55 : 1 + balance * .55) * .32;
            for (int i = 0; i < 64; i++) {
                double a = i / 64.0, b = (i + 1) / 64.0;
                Vec3 p = auroraPoint(a, t, red);
                Vec3 q = auroraPoint(b, t, red);
                double pa = pow(sin(PI * a), 1.4) * strength;
                double qa = pow(sin(PI * b), 1.4) * strength;
                point(p, color, pa);
                point(q, color, qa);
                point(q.add(0, 14 + 4 * cos(b * 20 + t * .025), 0), red ? 0x6729aa : PEARL, 0);
                point(p.add(0, 14 + 4 * cos(a * 20 + t * .025), 0), red ? 0x6729aa : PEARL, 0);
                point(p.add(0, -3, 0), color, 0);
                point(q.add(0, -3, 0), color, 0);
                point(q, color, qa);
                point(p, color, pa);
            }
        }

        Vec3 auroraPoint(double f, double t, boolean red) {
            double x = 145 * (f - .5);
            double wave = 5.4 * sin(f * 16 - t * .019) + 2.1 * sin(f * 40 + t * .035);
            return new Vec3(x, (red ? 36 : 47) + wave, (red ? -55 : 55) + 30 * sin(PI * f));
        }

        void eclipse(Vec3 moon, Vec3 sun, Vec3 u, Vec3 v, double t) {
            double alpha = clamp((alignment - .84) / .16, 0, 1);
            double turn = t * .003;
            for (int i = 0; i < 7; i++) {
                double angle = turn + i * TAU / 7;
                Vec3 p = radial(moon, u, v, 17, angle);
                line(p, radial(moon, u, v, 17, angle + 3 * TAU / 7), .15,
                        i % 2 == 0 ? GOLD : RED, alpha * .51);
                line(p, radial(moon, u, v, 18.2, angle), .16, PEARL, alpha * .85);
            }
            Vec3 diamond = radial(sun, u, v, 8.6, .96);
            line(diamond.add(v.scale(-2.6)), diamond.add(v.scale(2.6)), .32, PEARL, alpha);
            line(diamond.add(u.scale(-1.55)), diamond.add(u.scale(1.55)), .25, GOLD, alpha);
            arc(diamond, u, v, 1.1, 0, TAU, .21, GOLD, alpha * .85);
            for (int i = 0; i < 7; i++) {
                double angle = .3 + i * TAU / 7;
                Vec3 rim = radial(moon, u, v, 10.6, angle);
                Vec3 breakPoint = radial(moon, u, v, 12.2, angle + .11);
                line(rim, breakPoint, .14, 0x77388d, alpha);
                line(breakPoint, radial(moon, u, v, 13.3, angle + .045), .09, RED, alpha * .8);
            }
        }

        void showers(Vec3 top, double t) {
            boolean dueling = DualityHud.active();
            int count = dueling ? 28 : seals == 0 ? 7 : 14;
            for (int i = 0; i < count; i++) {
                double life = (t + i * 47) % 174 / 174;
                Vec3 p = radial(top, X, Z, 11 + i % 12 * 3.6, i * 2.4)
                        .add(-13 * life, -21 * life, -4.6 * life);
                double glint = pow(sin(PI * life), .8) * .85;
                Vec3 tip = p.add(1.8, 2.85, .63);
                line(p, tip, .10, i % 2 == 0 ? GOLD : RED, glint);
                line(p, p.lerp(tip, .41), .072, i % 2 == 0 ? PEARL : BLUE, glint);
                line(p.add(-.16, 0, 0), p.add(.16, 0, 0), .066, PEARL, glint);
            }
        }

        void thunder(Trail strike, Vec3 camera, double t) {
            if (strike == null) return;
            double f = (t - strike.start) / 14;
            if (f < 0 || f >= 1) return;
            Vec3 base = strike.origin.subtract(camera);
            double flash = (1 - f) * (.64 + .36 * cos(f * 31));
            Vec3 p = base;
            for (int i = 1; i <= 8; i++) {
                Vec3 q = base.add(1.8 * sin(i * 7.2), i * 4.8, 1.2 * cos(i * 5.4));
                line(p, q, 1.25, RED, flash * (.54 - .22 * balance));
                line(p, q, .22, BLUE, flash * (.79 + .19 * balance));
                p = q;
            }
        }

        void trail(Trail trail, Vec3 camera, double t, int duration) {
            if (trail == null) return;
            double f = (t-trail.start)/duration;
            if (f < 0 || f >= 1) return;
            Vec3 p = trail.origin.subtract(camera).add(trail.direction.scale((f-.5)*duration*.65));
            for (int i = 0; i < 14; i++) {
                Vec3 q = p.add(trail.direction.scale(.55))
                        .add(0, trail.electric ? .14 * sin(i * 3.6) : .045 * cos(i * .55), 0);
                double alpha = sin(PI * f) * i / 14;
                int color = trail.electric ? RED : GOLD;
                line(p, q, .21, color, alpha * .46);
                line(p, q, .052, trail.electric ? 0xff9784 : PEARL, alpha);
                if (trail.glint && i % 2 == 0) {
                    Vec3 spark = p.add(.21 * cos(i * 9.0), .24 * sin(i * 7.0), .17 * sin(i * 3.0));
                    line(spark, spark.add(.06, .14, 0), .043, i % 4 == 0 ? GOLD : RED, alpha);
                }
                p = q;
            }
        }

        void altarFloor(Vec3 center, double t) {
            double turn = t * .009;
            arc(center, X, Z, 3.45, 0, TAU, .076, GOLD, .87);
            arc(center, X, Z, 3.13, 0, TAU, .058, RED, .71);
            for (int i = 0; i < 8; i++) {
                double angle = turn + i * TAU / 8;
                Vec3 tip = radial(center, X, Z, 2.96, angle);
                Vec3 left = radial(center, X, Z, 1.95, angle - .31);
                Vec3 right = radial(center, X, Z, 1.95, angle + .31);
                int color = i % 2 == 0 ? GOLD : RED;
                line(center, left, .04, color, .82);
                line(left, tip, .04, color, .82);
                line(tip, right, .04, color, .82);
                line(right, center, .04, color, .82);
                if (i % 2 == 0) {
                    int seal = ApocalypseClient.SEAL_COLORS[i / 2];
                    arc(tip, X, Z, .29, angle, TAU, .045, seal, .91);
                    Vec3 point = radial(tip, X, Z, .23, angle);
                    for (int j = 1; j <= 4; j++) {
                        Vec3 next = radial(tip, X, Z, .23, angle + j * TAU / 4);
                        line(point, next, .045, seal, .92);
                        point = next;
                    }
                }
            }
            if (cooldown > 850) {
                double f = clamp((900 - cooldown + t - ticks) / 50, 0, 1);
                arc(center, X, Z, .3 + f * 7, 0, TAU, .13, GOLD, (1 - f) * .88);
                arc(center, X, Z, .18 + f * 5.6, 0, TAU, .08, RED, (1 - f) * .68);
            }
        }

        void landmarks(Vec3 center, double t) {
            for (int i = 0; i < 3; i++) {
                double angle = (i + .3) * TAU / 3;
                Vec3 base = radial(center, X, Z, 28 + 13 * i, angle);
                int color = i % 2 == 0 ? GOLD : RED;
                for (int j = 0; j < 11; j++) {
                    double f = j / 11.0;
                    line(base.add(0, j * 2.2, 0), base.add(0, (j + 1) * 2.2, 0),
                            .34 * (1 - f) + .06, color, (1 - f) * .46);
                }
                Vec3 star = base.add(0, 13 + sin(t * .035 + i) * .55, 0);
                line(star.add(0, -.65, 0), star.add(0, .65, 0), .13, color, .86);
                line(star.add(X.scale(-.49)), star.add(X.scale(.49)), .11, color, .81);
            }
        }

        void altar(Vec3 o, double t) {
            double turn = t*.007;
            arc(o,X,Z,1.93,turn,TAU,.045,GOLD,.85);
            arc(o,X,Z,1.93,turn,TAU,.18,GOLD,.12);
            arc(o,X,new Vec3(0,.24,.97),1.77,-turn,5.85,.035,0xbbdaff,.78);
            for (int i=0;i<48;i++) {
                double a = turn+i*PI/24;
                Vec3 p = radial(o,X,Z,1.93,a);
                line(p,radial(o,X,Z,i%4==0?1.71:1.83,a),.032,GOLD,.8);
                Vec3 foot = radial(o,X,Z,1.34,a);
                line(foot,foot.add(0,(-1.2-.22*sin(i+t*.04))*instrumentScale,0),.17,GOLD,.038);
                if (i%12 != 0) continue;
                int color = ApocalypseClient.SEAL_COLORS[i/12];
                Vec3 axis = new Vec3(-sin(a),0,cos(a));
                for (int j=0;j<4;j++) {
                    Vec3 corner = radial(p,X,Z,.17,j*PI/2+turn);
                    line(corner,p.add(0,.55,0),.04,color,.94);
                    line(corner,p.add(0,-.55,0),.04,color,.94);
                }
                arc(p,axis,Y,.48,0,TAU,.024,color,.64);
                line(p.add(0,-.32,0),p.add(0,.32,0),.17,color,.4);
            }
            Vec3 core = o.add(0,.22*instrumentScale*sin(t*.044),0);
            Vec3 axis = new Vec3(cos(turn),0,sin(turn));
            arc(core,axis,Y.scale(instrumentScale),1.4,0,TAU,.055,RED,.9);
            arc(core,axis,Y.scale(instrumentScale),1.29,turn,4.2,.024,BLUE,.88);
            for (int i=0;i<8;i++) {
                double a = i*PI/4-turn;
                line(radial(core,X,Z,1.4,a),radial(core,X,Z,1.4,a+3*PI/4),.045,GOLD,.94);
                for (int j=0;j<2;j++) {
                    double b = i*PI/4+j*PI/8+turn;
                    arc(core,axis,Y.scale(instrumentScale),1.51,b,.19,.12,RED,.85);
                }
            }
            if (cooldown > 828) for (int i=0;i<36;i++) {
                double f = (900-cooldown+t-ticks-i*.56)/52;
                if (f <= 0 || f >= 1) continue;
                Vec3 p = radial(o,X,Z,1+i%7*.38,i*2.4+f*.4).add(0,-1.35*f,0);
                line(p,p.add(.02,.12,0),.045,i%3==0?RED:GOLD,sin(PI*f));
            }
        }
    }
}
