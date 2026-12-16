package org.agmas.noellesroles.client;

import io.wifi.starrailexpress.client.particle.CustomParticleHandlers;
import io.wifi.starrailexpress.event.client.OnGameFinishedClient;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.roles.neutral.corruptcop.CorruptionTracker;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

public final class CorruptCopParticles {
    private static final DustParticleOptions BLUE = dust(.14F, .52F, 1F, .65F);
    private static final DustParticleOptions GOLD = dust(.92F, .54F, .14F, .54F);
    private static final DustParticleOptions WHITE = dust(1, .94F, .75F, .5F);
    private static final DustParticleOptions RED = dust(.96F, .035F, .09F, .82F);
    private static final DustParticleOptions ASH = dust(.085F, .055F, .095F, 1.15F);
    private static final List<Scene> scenes = new ArrayList<>();

    private static DustParticleOptions dust(float r, float g, float b, float size) {
        return new DustParticleOptions(new Vector3f(r, g, b), size);
    }

    private CorruptCopParticles() {}

    public static void register() {
        CustomParticleHandlers.register(CorruptionTracker.CHARGE, (world, pos, duration, params) -> {
            Vec3 chest = chest(pos, params);
            for (int i = 0; i < 10; i++) {
                Vec3 offset = Vec3.directionFromRotation(world.random.nextFloat() * 160 - 80,
                        world.random.nextFloat() * 360).scale(.36);
                emit(i % 2 == 0 ? BLUE : GOLD, chest.add(offset), offset.scale(-.24), 5);
            }
        });
        CustomParticleHandlers.register(CorruptionTracker.ASCEND, (world, pos, duration, params) ->
                scenes.add(new Scene(world, pos, params, false)));
        CustomParticleHandlers.register(CorruptionTracker.PULSE, (world, pos, duration, params) ->
                scenes.add(new Scene(world, pos, params, true)));
        ClientTickEvents.END_CLIENT_TICK.register(client ->
                scenes.removeIf(scene -> scene.world != client.level || !client.isPaused() && scene.tickAndFinished()));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(scenes::clear));
        OnGameFinishedClient.EVENT.register(scenes::clear);
    }

    private static Vec3 chest(Vec3 pos, float[] params) {
        return pos.add(0, 1.25, 0).add(Vec3.directionFromRotation(0, params.length > 0 ? params[0] : 0).scale(.56));
    }

    private static void emit(DustParticleOptions color, Vec3 pos, Vec3 velocity, int lifetime) {
        var p = Minecraft.getInstance().particleEngine.createParticle(color, pos.x, pos.y, pos.z, 0, 0, 0);
        if (p != null) {
            p.setParticleSpeed(velocity.x, velocity.y, velocity.z);
            p.setLifetime(lifetime);
        }
    }

    private static final class Scene {
        final ClientLevel world;
        final Vec3 origin, chest, side;
        final boolean pulse;
        int age;

        Scene(ClientLevel world, Vec3 origin, float[] params, boolean pulse) {
            this.world = world;
            this.origin = origin;
            this.pulse = pulse;
            chest = chest(origin, params);
            side = chest.subtract(origin).cross(new Vec3(0, 1, 0)).normalize();
        }

        boolean tickAndFinished() {
            int t = age++;
            if (pulse) {
                ring(t / 15.0);
                ash(true);
                return age >= 16;
            }
            if (t < 5) badge(t);
            if (t >= 4 && t < 30) {
                if (t <= 20) ring((t - 4) / 16.0);
                for (int i = 0; i < 12; i++) {
                    double h = (t - 4 + (i / 2) * .18) / 26;
                    double angle = h * 12 + (i % 2) * Math.PI;
                    double radius = .38 + .38 * Math.sin(h * Math.PI);
                    Vec3 pos = origin.add(radius * Math.cos(angle), .14 + h * 2.45, radius * Math.sin(angle));
                    emit(i % 2 == 0 ? RED : t < 11 ? BLUE : ASH, pos, new Vec3(0, .048, 0), 9);
                }
            }
            if (t >= 30) ash(false);
            return age >= 48;
        }

        void badge(int t) {
            for (int i = 0; i < 40; i++) {
                double angle = Math.PI * 2 * i / 40 + .18;
                double radius = .31 - .14 * Math.abs(Math.sin(i * Math.PI / 10));
                double x = radius * Math.cos(angle), y = radius * Math.sin(angle);
                double split = Math.signum(y - .7 * x) * Math.max(0, t - 1) * .045;
                Vec3 pos = chest.add(side.scale(x - .57 * split)).add(0, y + .82 * split, 0);
                emit(i % 4 == 0 ? WHITE : GOLD, pos, Vec3.ZERO, 2);
                if (t == 4) emit(i % 2 == 0 ? BLUE : WHITE, pos, pos.subtract(chest).scale(.36), 8);
            }
        }

        void ring(double progress) {
            double radius = .22 + 3.58 * (1 - Math.pow(1 - progress, 2));
            int count = (int) (16 + 13 * radius);
            for (int i = 0; i < count; i++) {
                if (pulse && i % 9 < 2) continue;
                double angle = 2 * Math.PI * i / count;
                Vec3 dir = new Vec3(Math.cos(angle), 0, Math.sin(angle));
                Vec3 pos = origin.add(dir.scale(radius)).add(0, .13 + (pulse ? .11 * Math.sin(6 * angle) : 0), 0);
                emit(pulse && i / 9 % 2 == 0 ? BLUE : RED, pos, Vec3.ZERO, 3);
                if (!pulse && i % 2 == 0) emit(GOLD, pos.add(dir.scale(.08)), Vec3.ZERO, 3);
            }
        }

        void ash(boolean rising) {
            for (int i = 0; i < 7; i++) {
                double angle = world.random.nextDouble() * 2 * Math.PI;
                double radius = .35 + world.random.nextDouble() * .66;
                Vec3 pos = origin.add(Math.cos(angle) * radius, rising ? .08 : world.random.nextDouble() * 2.1,
                        Math.sin(angle) * radius);
                emit(i % 3 == 0 ? RED : ASH, pos, new Vec3(.012, rising ? .12 : -.035, .008), 14);
            }
        }
    }
}
