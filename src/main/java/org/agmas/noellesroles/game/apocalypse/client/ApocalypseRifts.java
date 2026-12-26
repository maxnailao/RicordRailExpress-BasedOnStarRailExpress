package org.agmas.noellesroles.game.apocalypse.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

final class ApocalypseRifts {
    private static final int TEAR = 10;
    private static final int CLOSE = 24;
    private static final int AWAKEN_DURATION = 160;
    private static final int MAX_AMBIENT = 6;
    private static final int MAX_AWAKEN_RIFTS = 24;
    private static final List<Rift> rifts = new ArrayList<>();
    private static long nextAmbient;

    private record Piece(Vec3 start, Vec3 end, float progress) {}
    private record Rift(List<Piece> pieces, long start, int duration, int knight, boolean ambient, boolean preview) {
        float opening(float age, Piece piece) {
            return smooth((age - piece.progress * 8) / 2) * smooth((duration - age) / CLOSE);
        }
    }
    private record Palette(int seam, int flare, int tip) {}

    private ApocalypseRifts() {}

    static boolean visible() {
        if (SeventhSealVoteHud.mode() != 0) return false;
        if (DualityHud.previewing()) return DualityHud.riftPreview() || rifts.stream().anyMatch(r -> r.preview && !r.ambient);
        return DualityHud.active() || rifts.stream().anyMatch(r -> !r.ambient && !r.preview);
    }

    static boolean hasRifts() { return !rifts.isEmpty(); }

    static void clear() {
        rifts.clear();
        nextAmbient = 0;
    }

    static void clearPreview() {
        rifts.removeIf(Rift::preview);
        nextAmbient = 0;
    }

    static void awaken(ClientLevel level, Vec3 feet, int knight, float yaw) {
        if (knight != 4 && knight != 5) return;
        double heading = Math.toRadians(yaw);
        for (int i = 0; i < 6; i++) {
            double angle = heading + i * Math.PI / 3 + (level.random.nextDouble() - .5) * .24;
            create(level, feet, angle, 6 + level.random.nextDouble() * 2, AWAKEN_DURATION, knight, false);
        }
    }

    static void tick(ClientLevel level) {
        long time = level.getGameTime();
        boolean visible = visible();
        rifts.removeIf(rift -> time - rift.start >= rift.duration || rift.ambient && (!visible || !DualityHud.active() && !DualityHud.riftPreview()));
        if (!visible) {
            nextAmbient = 0;
            return;
        }
        var player = Minecraft.getInstance().player;
        if (player == null) return;
        long ambientCount = rifts.stream().filter(Rift::ambient).count();
        if ((DualityHud.previewing() ? DualityHud.riftPreview() : DualityHud.active()) && time >= nextAmbient && ambientCount < MAX_AMBIENT) {
            var rng = level.random;
            double forward = Math.toRadians(player.getYRot() + 90);
            for (int attempt = 0; attempt < 6; attempt++) {
                double side = rng.nextBoolean() ? 1 : -1;
                double angle = forward + side * (.64 + rng.nextDouble() * 1.5);
                double length = 2.7 + rng.nextDouble() * 3.2;
                double minDistance = 5.5;
                double maxDistance = 20 - length;
                double distance = minDistance + rng.nextDouble() * (maxDistance - minDistance);
                Vec3 offset = new Vec3(Math.cos(angle) * distance, 0, Math.sin(angle) * distance);
                Vec3 start = player.position().add(offset);
                double tangent = angle + side * (.2 + rng.nextDouble() * .57);
                int duration = TEAR + 220 + rng.nextInt(81) + CLOSE;
                if (create(level, start, tangent, length, duration, -1, true)) break;
            }
            nextAmbient = time + (ambientCount == 0 ? 12 : 36) + level.random.nextInt(12);
        }

        for (Rift rift : rifts) {
            if (rift.preview != DualityHud.previewing() || (time - rift.start) % 3 != 0) continue;
            Piece piece = rift.pieces.get(level.random.nextInt(rift.pieces.size()));
            float age = time - rift.start;
            if (rift.opening(age, piece) < .25f) continue;
            Vec3 point = piece.start.lerp(piece.end, level.random.nextDouble());
            emit(level, point, palette(rift), rift.knight);
        }
    }

    private static boolean create(ClientLevel level, Vec3 origin, double angle, double length, int duration,
                                  int knight, boolean ambient) {
        var rng = level.random;
        var root = ground(level, origin);
        if (root == null) return false;
        Vec3 along = new Vec3(Math.cos(angle), 0, Math.sin(angle));
        Vec3 side = new Vec3(-along.z, 0, along.x);
        int segments = 6 + rng.nextInt(4);
        int branches = 1 + rng.nextInt(3);
        int branchAt = 1 + rng.nextInt(2);
        List<Piece> pieces = new ArrayList<>();
        Vec3 previous = root;
        for (int i = 1; i <= segments; i++) {
            float progress = (float) i / segments;
            double offset = (i % 2 == 0 ? -1 : 1) * (.05 + rng.nextDouble() * .36);
            Vec3 target = root.add(along.scale(length * progress)).add(side.scale(offset));
            previous = trace(level, pieces, previous, target, progress);
            if (previous == null) break;
            if (i == branchAt && branches > 0) {
                double sign = i % 2 == 0 ? -1 : 1;
                Vec3 fork = previous.add(along.scale(.35 + rng.nextDouble() * .3)).add(side.scale(sign * .35));
                Vec3 elbow = trace(level, pieces, previous, fork, progress);
                if (elbow != null) {
                    Vec3 tip = elbow.add(along.scale(.25 + rng.nextDouble() * .5))
                            .add(side.scale(sign * (.24 + rng.nextDouble() * .4)));
                    trace(level, pieces, elbow, tip, progress);
                }
                branchAt += 2;
                branches--;
            }
        }
        if (pieces.isEmpty()) return false;
        if (!ambient && rifts.stream().filter(rift -> !rift.ambient).count() >= MAX_AWAKEN_RIFTS) {
            rifts.remove(rifts.stream().filter(rift -> !rift.ambient).findFirst().orElseThrow());
        }
        rifts.add(new Rift(List.copyOf(pieces), level.getGameTime(), duration, knight, ambient, DualityHud.previewing()));
        return true;
    }

    private static Vec3 trace(ClientLevel level, List<Piece> pieces, Vec3 start, Vec3 end, float progress) {
        int samples = Math.max(1, Mth.ceil(end.subtract(start).horizontalDistance() / .16));
        Vec3 previous = start;
        for (int i = 1; i <= samples; i++) {
            Vec3 point = start.lerp(end, (double) i / samples);
            Vec3 next = ground(level, new Vec3(point.x, previous.y, point.z));
            if (next == null) return null;
            if (Math.abs(next.y - previous.y) < .045) {
                pieces.add(new Piece(previous, next, progress + (float) i / samples * .1f));
            }
            previous = next;
        }
        return previous;
    }

    private static Vec3 ground(ClientLevel level, Vec3 point) {
        var pos = new BlockPos.MutableBlockPos();
        double closest = 2.001;
        Vec3 surface = null;
        int blockX = Mth.floor(point.x), blockZ = Mth.floor(point.z);
        for (int y = Mth.floor(point.y + 2); y >= Mth.floor(point.y - 2) - 1; y--) {
            pos.set(blockX, y, blockZ);
            if (!level.hasChunkAt(pos)) return null;
            var block = level.getBlockState(pos);
            if (!block.getFluidState().isEmpty()) continue;
            for (var box : block.getCollisionShape(level, pos).toAabbs()) {
                if (point.x < blockX + box.minX || point.x > blockX + box.maxX
                        || point.z < blockZ + box.minZ || point.z > blockZ + box.maxZ) continue;
                double top = y + box.maxY + .035;
                double delta = Math.abs(top - point.y);
                if (delta >= closest || delta > 2) continue;
                var clearance = new net.minecraft.world.phys.AABB(point.x - .012, top, point.z - .012,
                        point.x + .012, top + .10, point.z + .012);
                if (!level.noCollision(clearance) || level.containsAnyLiquid(clearance)) continue;
                closest = delta;
                surface = new Vec3(point.x, top, point.z);
            }
        }
        return surface;
    }

    static void render(ApocalypseWorldRenderer.Mesh mesh, Vec3 camera, long tick, float partial, boolean light) {
        if (!visible()) return;
        for (Rift rift : rifts) {
            if (rift.preview != DualityHud.previewing()) continue;
            float age = tick - rift.start + partial;
            Palette colors = palette(rift);
            boolean tide = DualityHud.tidePulse();
            for (int i = 0; i < rift.pieces.size(); i++) {
                Piece piece = rift.pieces.get(i);
                float fade = rift.opening(age, piece);
                if (fade <= .001f) continue;
                Vec3 a = piece.start.subtract(camera), b = piece.end.subtract(camera);
                Vec3 along = b.subtract(a);
                if (along.horizontalDistanceSqr() < 1e-6) continue;
                Vec3 side = new Vec3(along.z, 0, -along.x).normalize();
                double width = (.044 + .027 * Math.sin(i * 2.8)) * fade;
                if (!light) {
                    strip(mesh, a, b, side.scale(width * 2.5), 0x100A10, .88f * fade);
                    continue;
                }
                float pulse = (float) (.54 + .46 * Math.sin(age * (tide ? .46 : .19) - i * .28));
                if (tide) pulse = 1;
                Vec3 seam = side.scale(width * (tide ? 1.35 : .64));
                strip(mesh, a.add(0, .003, 0), b.add(0, .003, 0), seam, colors.seam, fade);
                Vec3 crownA = a.add(side.scale(width * Math.sin(i * 1.9)))
                        .add(0, (tide ? .88 : .13 + .17 * pulse) * fade, 0);
                Vec3 crownB = b.add(side.scale(width * Math.sin((i + 1) * 1.9)))
                        .add(0, (.10 + .22 * (1 - pulse)) * fade, 0);
                mesh.quad(a, b, crownB, crownA, colors.flare, colors.tip, (tide ? .95f : .22f + .33f * pulse) * fade, 0);
                if ((DualityHud.number() == 4 || DualityHud.number() == 0 && !warm(rift))
                        && Math.cos(i * .45 - age * .65) > .45) {
                    Vec3 sparkA = a.add(0, .035 + .024 * Math.sin(i * 7), 0);
                    Vec3 sparkB = b.add(0, .035 + .024 * Math.sin((i + 1) * 7), 0);
                    strip(mesh, sparkA, sparkB, side.scale(.018 * fade), 0x569FFF, fade);
                }
                if (tide && i % 3 == 0) {
                    double lift = ((age * .085 + i * .31) % 1 + 1) % 1;
                    Vec3 spray = a.lerp(b, .5).add(side.scale(.16 * lift)).add(0, lift * .8, 0);
                    mesh.quad(spray.subtract(seam), spray.add(seam), spray.add(seam).add(0, .085, 0),
                            spray.subtract(seam).add(0, .085, 0), colors.tip, colors.seam,
                            (float) (fade * pulse * (1 - lift)), 0);
                }
            }
        }
    }

    private static void strip(ApocalypseWorldRenderer.Mesh mesh, Vec3 a, Vec3 b, Vec3 side, int color, float alpha) {
        mesh.quad(a.add(side), b.add(side), b.subtract(side), a.subtract(side), color, color, alpha, alpha);
    }

    private static Palette palette(Rift rift) {
        return switch (DualityHud.number()) {
            case 1 -> new Palette(0xFFAE57, 0xF04D1E, 0xFFD3A1);
            case 2 -> new Palette(0xFF575D, 0x990D2D, 0xFFB4AA);
            case 3 -> new Palette(0xB6E977, 0x438A54, 0x54FFD4);
            case 4 -> new Palette(0xA795FF, 0x4948B6, 0xEC4161);
            default -> warm(rift)
                    ? new Palette(0xFFF6D4, 0xFFC669, 0xFFFDF0)
                    : new Palette(0xD83A54, 0x6F162B, 0x5A9FFF);
        };
    }

    private static boolean warm(Rift rift) {
        if (DualityHud.sanctuary()) return true;
        if (rift.knight != -1) return rift.knight == 4;
        return DualityHud.balance() > 0 || DualityHud.balance() == 0 && (DualityHud.mask() & 32) == 0;
    }

    private static void emit(ClientLevel level, Vec3 point, Palette colors, int knight) {
        int horn = DualityHud.number();
        double x = level.random.nextGaussian() * .045, z = level.random.nextGaussian() * .045;
        double up = .08 + level.random.nextDouble() * .11;
        var type = switch (horn) {
            case 1 -> ParticleTypes.SMALL_FLAME;
            case 2 -> ParticleTypes.FALLING_LAVA;
            case 3 -> ParticleTypes.SPORE_BLOSSOM_AIR;
            case 4 -> ParticleTypes.WITCH;
            default -> colors.seam == 0xFFF6D4 ? ParticleTypes.END_ROD
                    : level.random.nextBoolean() ? ParticleTypes.SMOKE : ParticleTypes.SOUL_FIRE_FLAME;
        };
        ApocalypseParticles.spawn(level, type, point.add(0, .04, 0), x, up, z);
        if (horn != 0 || knight == 5 || colors.seam != 0xFFF6D4)
            ApocalypseParticles.spawn(level, ApocalypseParticles.dust(colors.tip), point.add(0, .12, 0), -x, up, -z);
    }

    private static float smooth(float value) {
        float t = Mth.clamp(value, 0, 1);
        return t * t * (3 - 2 * t);
    }
}
