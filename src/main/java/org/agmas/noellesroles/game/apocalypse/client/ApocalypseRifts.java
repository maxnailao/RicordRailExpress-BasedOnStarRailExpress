package org.agmas.noellesroles.game.apocalypse.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.AABB;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * 第二幕地面深渊与半空次元裂口。
 * 暗曜石深渊底层 + 翻卷熔光/圣光幕墙 + 悬浮自转立体碎岩八面体 + 阶梯暗壁 + 四号角专属异象联动。
 */
final class ApocalypseRifts {
    private static final int TEAR = 12;
    private static final int CLOSE = 26;
    private static final int AWAKEN_DURATION = 190;
    private static final int MAX_AWAKEN_RIFTS = 32;
    private static final List<Rift> rifts = new ArrayList<>();
    private static final List<AerialTear> tears = new ArrayList<>();
    private static long nextAmbient, nextTear, nextHum;
    private static int groundSerial, airSerial;
    private static boolean touching;

    private static final class Stitch {
        float amount;

        void update(Vec3 point) {
            amount = ApocalypseWorldRenderer.isInsideSanctuary(point) ? Math.min(1, amount + .125f) : 0;
        }
    }

    private record AerialTear(Vec3 center, Vec3 axis, Vec3 side, double span, long start,
                              int knight, boolean preview, Stitch stitch, AABB bounds) {}

    private record Piece(Vec3 start, Vec3 end, float progress, float widthSeed, Stitch stitch, Vec3 side) {}
    private record Rift(List<Piece> pieces, long start, int duration, int knight, boolean ambient, boolean preview,
                        AABB bounds, double[] widths, Vec3[] joins) {
        float opening(float age, Piece piece) {
            // 逐段由内向外高速撕裂蔓延，形成震波裂地感
            return smooth((age - piece.progress * 11f) / 2.6f) * smooth((duration - age) / CLOSE);
        }
    }
    private record Palette(int seam, int flare, int tip, int spark) {}

    private ApocalypseRifts() {}

    static boolean visible() {
        if (SeventhSealVoteHud.mode() != 0) return false;
        if (DualityHud.previewing()) return DualityHud.riftPreview() || rifts.stream().anyMatch(r -> r.preview && !r.ambient);
        return DualityHud.active() || rifts.stream().anyMatch(r -> !r.ambient && !r.preview);
    }

    static boolean hasRifts() { return !rifts.isEmpty() || !tears.isEmpty(); }

    static void clear() {
        rifts.clear();
        tears.clear();
        nextHum = nextTear = 0;
        touching = false;
        nextAmbient = 0;
    }

    static void clearPreview() {
        rifts.removeIf(Rift::preview);
        tears.removeIf(AerialTear::preview);
        nextTear = 0;
        nextAmbient = 0;
    }

    /** 觉醒 8 向 9~13 格大地震裂爆发 */
    static void awaken(ClientLevel level, Vec3 feet, int knight, float yaw) {
        if (knight != 4 && knight != 5) return;
        double heading = Math.toRadians(yaw);
        for (int i = 0; i < 8; i++) {
            double angle = heading + i * Math.PI / 4 + (level.random.nextDouble() - .5) * .22;
            create(level, feet, angle, 9 + level.random.nextDouble() * 4, AWAKEN_DURATION, duel() && i % 2 == 1 ? 9 - knight : knight, false);
        }
    }

    static void tick(ClientLevel level) {
        long time = level.getGameTime();
        boolean visible = visible();
        var player = Minecraft.getInstance().player;
        if (player == null) return;
        boolean preview = DualityHud.previewing();
        boolean ambient = visible && (preview ? DualityHud.riftPreview() : DualityHud.active());
        boolean duel = duel();
        int fps = Minecraft.getInstance().getFps();
        boolean reduced = net.exmo.sre.loading.CinemaUiBridge.fast() || fps > 0 && fps < 45;
        int groundLimit = duel ? 14 : 8, airLimit = duel ? 6 : 3;
        if (reduced) {
            groundLimit /= 2;
            airLimit = (airLimit + 1) / 2;
        }
        rifts.removeIf(r -> time - r.start >= r.duration || r.ambient && (!ambient || r.preview != preview
                || r.pieces.getFirst().start.distanceToSqr(player.position()) > 26 * 26));
        tears.removeIf(t -> !ambient || t.preview != preview || time - t.start >= 320
                || t.center.distanceToSqr(player.position()) > 22 * 22);
        if (!visible) {
            touching = false;
            nextAmbient = nextTear = 0;
            return;
        }
        int ambientCount = 0;
        for (int i = rifts.size() - 1; i >= 0; --i) {
            if (!rifts.get(i).ambient) continue;
            if (ambientCount >= groundLimit) rifts.remove(i);
            else ambientCount++;
        }
        while (tears.size() > airLimit) tears.removeFirst();
        if (ambient && time >= nextTear && tears.size() < airLimit) {
            nextTear = time + (spawnTear(level, player, time) ? 10 : 4);
        }
        if (ambient && time >= nextAmbient && ambientCount < groundLimit) {
            var rng = level.random;
            double forward = Math.toRadians(player.getYRot() + 90);
            for (int attempt = 0; attempt < (reduced ? 3 : 10); attempt++) {
                double side = rng.nextBoolean() ? 1 : -1;
                double angle = forward + side * (.52 + rng.nextDouble() * 1.6);
                double length = 4.2 + rng.nextDouble() * 4.4;
                double minDistance = 4.8;
                double maxDistance = 22 - length;
                double distance = minDistance + rng.nextDouble() * Math.max(1.0, maxDistance - minDistance);
                Vec3 offset = new Vec3(Math.cos(angle) * distance, 0, Math.sin(angle) * distance);
                Vec3 start = player.position().add(offset);
                double tangent = angle + side * (.22 + rng.nextDouble() * .62);
                int duration = TEAR + 240 + rng.nextInt(90) + CLOSE;
                if (create(level, start, tangent, length, duration, groundSerial % 2 + 4, true)) {
                    groundSerial++;
                    break;
                }
            }
            nextAmbient = time + (duel ? 5 : 9) + level.random.nextInt(4);
        }

        updateContact(level, player, time);
        for (Rift rift : rifts) {
            if (rift.preview != DualityHud.previewing() || (time - rift.start) % 2 != 0) continue;
            Piece piece = rift.pieces.get(level.random.nextInt(rift.pieces.size()));
            float age = time - rift.start;
            if (rift.opening(age, piece) < .22f) continue;
            Vec3 point = piece.start.lerp(piece.end, level.random.nextDouble());
            if (piece.stitch.amount == 0) emit(level, point, palette(rift.knight, rift.ambient), rift.knight);
        }
    }

    private static boolean duel() {
        return (DualityHud.mask() & 48) == 48;
    }

    private static boolean spawnTear(ClientLevel level, LocalPlayer player, long time) {
        var random = level.random;
        Vec3 eye = player.getEyePosition();
        double heading = Math.toRadians(player.getYRot() + 90);
        for (int i = 0; i < 12; i++) {
            // 狭长车厢优先尝试后方与近侧，避免所有候选都落在墙后。
            double angle = heading + (random.nextBoolean() ? 1 : -1)
                    * (i < 3 ? Math.PI - random.nextDouble() * .34 : .42 + random.nextDouble() * 2.7);
            double distance = 4.5 + random.nextDouble() * (i < 4 ? 4 : 13.5);
            Vec3 radial = new Vec3(Math.cos(angle), 0, Math.sin(angle));
            Vec3 center = player.position().add(radial.scale(distance)).add(0, 1.7 + (i < 4 ? .55 : 2.1) * random.nextDouble(), 0);
            if (player.getLookAngle().dot(center.subtract(eye).normalize()) > .915
                    || !level.hasChunkAt(BlockPos.containing(center)) ||
                    crowdedTear(center, DualityHud.previewing())) continue;
            double tilt = Math.toRadians(random.nextDouble() * 64 - 32);
            Vec3 tangent = new Vec3(-radial.z, 0, radial.x);
            Vec3 axis = tangent.scale(Math.sin(tilt)).add(0, Math.cos(tilt), 0);
            Vec3 side = tangent.scale(Math.cos(tilt)).add(0, -Math.sin(tilt), 0);
            double span = (1.2 + random.nextDouble() * 1.4) / axis.y;
            if (!level.getBlockState(BlockPos.containing(center)).isAir()
                    || !level.getBlockState(BlockPos.containing(center.add(0, .7, 0))).isAir()
                    || !level.getBlockState(BlockPos.containing(center.add(0, -.7, 0))).isAir()) continue;
            boolean clear = true;
            for (int j = -4; j <= 4; j++) {
                Vec3 p = center.add(axis.scale(j * span / 8));
                if (!level.getBlockState(BlockPos.containing(p)).isAir()) {
                    clear = false;
                    break;
                }
            }
            if (!clear || level.clip(new ClipContext(eye, center, ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, player)).getType() != HitResult.Type.MISS) continue;
            tears.add(new AerialTear(center, axis, side, span, time, 4 + airSerial++ % 2,
                    DualityHud.previewing(), new Stitch(), new AABB(center, center).inflate(span * .5 + 2)));
            return true;
        }
        return false;
    }

    private static void updateContact(ClientLevel level, LocalPlayer player, long time) {
        Vec3 feet = player.position();
        boolean near = false, gold = false;
        for (AerialTear tear : tears) {
            tear.stitch.update(tear.center);
            Vec3 delta = tear.center.subtract(feet);
            if (tear.span >= 1.8 && delta.horizontalDistanceSqr() < 3.2 * 3.2 && Math.abs(delta.y) < 4.5) {
                near = true;
                gold = tear.stitch.amount > 0 || warm(tear.knight, true);
            }
        }
        for (Rift r : rifts) {
            if (r.preview != DualityHud.previewing()) continue;
            for (Piece p : r.pieces) {
                p.stitch.update(p.start);
                if (!near && feet.distanceToSqr(p.start) < .26 * .26 && r.opening(time - r.start, p) > .4f) {
                    near = true;
                    gold = p.stitch.amount > 0 || warm(r.knight, r.ambient);
                }
            }
        }
        if (near && !touching && time >= nextHum) {
            nextHum = time + 70;
            if (gold || DualityHud.sanctuary()) player.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, .14f, .56f);
            else player.playSound(SoundEvents.BEACON_AMBIENT, .12f, .64f);
            for (int j = 0; j < 4; j++) {
                double a = j * Math.PI / 2;
                ApocalypseParticles.spawn(level, ParticleTypes.END_ROD, feet.add(0, .08, 0),
                        Math.cos(a) * .045, .04 + j * .009, Math.sin(a) * .045);
            }
        }
        touching = near;
    }

    private static AABB bounds(List<Piece> pieces) {
        Vec3 first = pieces.getFirst().start;
        double minX = first.x, minY = first.y, minZ = first.z;
        double maxX = minX, maxY = minY, maxZ = minZ;
        for (Piece piece : pieces) {
            minX = Math.min(minX, Math.min(piece.start.x, piece.end.x));
            minY = Math.min(minY, Math.min(piece.start.y, piece.end.y));
            minZ = Math.min(minZ, Math.min(piece.start.z, piece.end.z));
            maxX = Math.max(maxX, Math.max(piece.start.x, piece.end.x));
            maxY = Math.max(maxY, Math.max(piece.start.y, piece.end.y));
            maxZ = Math.max(maxZ, Math.max(piece.start.z, piece.end.z));
        }
        return new AABB(minX, minY, minZ, maxX, maxY, maxZ).inflate(2.8);
    }

    private static boolean nearPath(Vec3 point, List<Piece> path, double minHoriz, boolean aerial) {
        Vec3 previous = null;
        for (Piece piece : path) {
            if (piece.start != previous && tooClose(point, piece.start, minHoriz, aerial)
                    || tooClose(point, piece.end, minHoriz, aerial)) return true;
            previous = piece.end;
        }
        return false;
    }

    private static boolean tooClose(Vec3 point, Vec3 sample, double minHoriz, boolean aerial) {
        double dy = Math.abs(point.y - sample.y);
        if (dy >= 2.6) return false;
        double dx = point.x - sample.x, dz = point.z - sample.z;
        double horizontal = dx * dx + dz * dz;
        if (aerial) return horizontal < 2.4 * 2.4;
        return dy < 2 && horizontal < minHoriz * minHoriz || horizontal + dy * dy < 2.6 * 2.6;
    }

    private static boolean crowdedTear(Vec3 center, boolean preview) {
        for (AerialTear tear : tears)
            if (tear.preview == preview && tear.center.distanceToSqr(center) < 20.25) return true;
        for (Rift rift : rifts)
            if (rift.preview == preview && rift.bounds.contains(center) && nearPath(center, rift.pieces, 2.4, true)) return true;
        return false;
    }

    private static boolean tooCloseToExisting(Vec3 point, boolean preview, double minHoriz) {
        for (AerialTear tear : tears)
            if (tear.preview == preview && tooClose(point, tear.center, 2.4, true)) return true;
        for (Rift rift : rifts)
            if (rift.preview == preview && rift.bounds.contains(point) && nearPath(point, rift.pieces, minHoriz, false)) return true;
        return false;
    }

    private static boolean overlapsExistingRift(List<Piece> candidatePieces, boolean preview) {
        Vec3 previous = null;
        for (Piece piece : candidatePieces) {
            if (piece.start != previous && tooCloseToExisting(piece.start, preview, 2.8)
                    || tooCloseToExisting(piece.end, preview, 2.8)) return true;
            previous = piece.end;
        }
        return false;
    }

    private static boolean create(ClientLevel level, Vec3 origin, double angle, double length, int duration,
                                  int knight, boolean ambient) {
        var rng = level.random;
        boolean preview = DualityHud.previewing();
        if (ambient && tooCloseToExisting(origin, preview, 2.8)) return false;
        var root = ground(level, origin);
        if (root == null) return false;
        Vec3 along = new Vec3(Math.cos(angle), 0, Math.sin(angle));
        if (ambient && (tooCloseToExisting(root.add(along.scale(length * .5)), preview, 2.8)
                || tooCloseToExisting(root.add(along.scale(length)), preview, 2.8))) return false;
        Vec3 side = new Vec3(-along.z, 0, along.x);
        int segments = 8 + rng.nextInt(5);
        int branches = 2 + rng.nextInt(3);
        int branchAt = 1 + rng.nextInt(2);
        List<Piece> pieces = new ArrayList<>();
        Vec3 previous = root;
        List<Piece> forks = new ArrayList<>();
        for (int i = 1; i <= segments; i++) {
            float progress = (float) i / segments;
            double offset = (i % 2 == 0 ? -1 : 1) * (.08 + rng.nextDouble() * .48);
            Vec3 target = root.add(along.scale(length * progress)).add(side.scale(offset));
            previous = trace(level, pieces, previous, target, progress, 1.0f);
            if (previous == null) break;
            if (i == branchAt && branches > 0) {
                double sign = i % 2 == 0 ? -1 : 1;
                Vec3 fork = previous.add(along.scale(.45 + rng.nextDouble() * .45)).add(side.scale(sign * (.45 + rng.nextDouble() * .35)));
                Vec3 elbow = trace(level, forks, previous, fork, progress, 0.72f);
                if (elbow != null) {
                    Vec3 tip = elbow.add(along.scale(.35 + rng.nextDouble() * .65))
                            .add(side.scale(sign * (.35 + rng.nextDouble() * .55)));
                    trace(level, forks, elbow, tip, progress + 0.08f, 0.52f);
                }
                branchAt += 2;
                branches--;
            }
        }
        pieces.addAll(forks);
        if (pieces.isEmpty() || ambient && overlapsExistingRift(pieces, preview)) return false;
        if (!ambient) {
            tears.removeIf(tear -> tear.preview == preview && nearPath(tear.center, pieces, 2.4, true));
            rifts.removeIf(rift -> rift.ambient && rift.preview == preview && rift.pieces.stream().anyMatch(piece ->
                    nearPath(piece.start, pieces, 2.8, false) || nearPath(piece.end, pieces, 2.8, false)));
        }
        if (!ambient && rifts.stream().filter(rift -> !rift.ambient).count() >= MAX_AWAKEN_RIFTS) {
            rifts.remove(rifts.stream().filter(rift -> !rift.ambient).findFirst().orElseThrow());
        }
        // 裂隙路径固定，暗部和发光层共用宽度系数与接缝方向。开合和修复仍逐帧计算。
        double[] widths = new double[pieces.size()];
        Vec3[] joins = new Vec3[pieces.size()];
        for (int i = 0; i < pieces.size(); i++) {
            Piece piece = pieces.get(i);
            double taper = Math.sin(Math.min(1.0, piece.progress) * Math.PI * .85 + .15);
            widths[i] = (.16 + .038 * Math.sin(i * .86)) * piece.widthSeed * (.45 + .55 * taper);
            if (i + 1 == pieces.size()) break;
            Piece next = pieces.get(i + 1);
            if (piece.end.distanceToSqr(next.start) > 1e-8) continue;
            Vec3 bisector = piece.side.add(next.side).normalize();
            joins[i] = bisector.scale(.5 / Math.max(1 / 1.6, bisector.dot(piece.side)));
        }
        rifts.add(new Rift(List.copyOf(pieces), level.getGameTime(), duration, knight, ambient, preview,
                bounds(pieces), widths, joins));
        return true;
    }

    private static Vec3 trace(ClientLevel level, List<Piece> pieces, Vec3 start, Vec3 end, float progress, float widthScale) {
        int samples = Math.max(1, Mth.ceil(end.subtract(start).horizontalDistance() / .22));
        Vec3 previous = start;
        for (int i = 1; i <= samples; i++) {
            Vec3 point = start.lerp(end, (double) i / samples);
            Vec3 next = ground(level, new Vec3(point.x, previous.y, point.z));
            if (next == null) return null;
            if (Math.abs(next.y - previous.y) < .055) {
                Vec3 delta = next.subtract(previous);
                if (delta.horizontalDistanceSqr() >= 1e-6) {
                    Vec3 side = new Vec3(delta.z, 0, -delta.x).normalize();
                    pieces.add(new Piece(previous, next, progress + (float) i / samples * .09f, widthScale, new Stitch(), side));
                }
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
        if (!level.hasChunkAt(pos.set(blockX, Mth.floor(point.y), blockZ))) return null;
        for (int y = Mth.floor(point.y + 2); y >= Mth.floor(point.y - 2) - 1; y--) {
            pos.set(blockX, y, blockZ);
            var block = level.getBlockState(pos);
            if (block.isAir() || !block.getFluidState().isEmpty()) continue;
            var shape = block.getCollisionShape(level, pos);
            if (shape.isEmpty()) continue;
            for (var box : shape.toAabbs()) {
                if (point.x < blockX + box.minX || point.x > blockX + box.maxX
                        || point.z < blockZ + box.minZ || point.z > blockZ + box.maxZ) continue;
                double top = y + box.maxY + .032;
                double delta = Math.abs(top - point.y);
                if (delta >= closest || delta > 2) continue;
                var clearance = new AABB(point.x - .012, top, point.z - .012,
                        point.x + .012, top + .10, point.z + .012);
                if (!level.noCollision(clearance) || level.containsAnyLiquid(clearance)) continue;
                closest = delta;
                surface = new Vec3(point.x, top, point.z);
            }
        }
        return surface;
    }

    static void render(ApocalypseWorldRenderer.Mesh mesh, Vec3 camera, Frustum frustum, long tick, float partial, boolean light) {
        if (!hasRifts() || !visible()) return;
        boolean fast = net.exmo.sre.loading.CinemaUiBridge.fast();
        int fps = Minecraft.getInstance().getFps();
        int detailRange = fast ? 0 : fps > 0 && fps < 45 ? 10 : 18;
        int horn = DualityHud.number();
        boolean tide = DualityHud.tidePulse();
        Vec3 view = Vec3.directionFromRotation(Minecraft.getInstance().gameRenderer.getMainCamera().getXRot(),
                Minecraft.getInstance().gameRenderer.getMainCamera().getYRot());
        for (AerialTear tear : tears)
            if (tear.preview == DualityHud.previewing() && (frustum == null || frustum.isVisible(tear.bounds)))
                renderTear(mesh, tear, camera, view, tick - tear.start + partial, light);
        for (Rift rift : rifts) {
            if (rift.preview != DualityHud.previewing() || frustum != null && !frustum.isVisible(rift.bounds)) continue;
            float age = tick - rift.start + partial;
            Palette base = palette(rift.knight, rift.ambient);
            int ember = warm(rift.knight, rift.ambient) ? 0xE89B46 : 0xA3311D;
            Vec3 joint = null;
            for (int i = 0; i < rift.pieces.size(); i++) {
                Piece piece = rift.pieces.get(i);
                Vec3 previousEdge = joint;
                joint = null;
                float fade = rift.opening(age, piece);
                if (fade <= .001f) continue;
                float repair = piece.stitch.amount;
                Palette colors = mend(base, repair);
                double distanceSqr = piece.start.distanceToSqr(camera);
                if (distanceSqr > 48 * 48) continue;
                boolean detailed = distanceSqr < detailRange * detailRange;
                Vec3 a = piece.start.subtract(camera);
                // 远处只合并已展开、同高同向的相邻采样段，保留地形断点和逐段接触检测。
                if (distanceSqr > 36 && age >= 18 && repair == 0 && rift.joins[i] != null) {
                    Piece next = rift.pieces.get(i + 1);
                    if (next.stitch.amount == 0 && piece.start.y == piece.end.y && piece.end.y == next.end.y
                            && piece.side.dot(next.side) > .99999 && piece.widthSeed == next.widthSeed) {
                        piece = next;
                        i++;
                    }
                }
                Vec3 b = piece.end.subtract(camera);
                Vec3 side = piece.side;
                double width = rift.widths[i] * fade * (1 - .65 * repair);
                if (rift.joins[i] != null) {
                    Piece next = rift.pieces.get(i + 1);
                    double nextWidth = rift.widths[i + 1] * rift.opening(age, next) * (1 - .65 * next.stitch.amount);
                    joint = rift.joins[i].scale(width + nextWidth);
                }
                Vec3 startEdge = previousEdge == null ? side.scale(width) : previousEdge;
                Vec3 endEdge = joint == null ? side.scale(width) : joint;

                if (!light) {
                    chasm(mesh, a, b, startEdge.scale(2), endEdge.scale(2), new Vec3(0, .052, 0), fade, ember);
                    if (detailed && repair == 0 && i % 5 == 2 && piece.widthSeed > 0.65f) {
                        double lift = .24 + .72 * ((age * .025 + i * .37) % 1.0);
                        double rockFade = Math.sin(((age * .025 + i * .37) % 1.0) * Math.PI) * fade;
                        Vec3 mid = a.lerp(b, .5).add(side.scale(Math.sin(i * 4.1) * width * 1.1)).add(0, lift, 0);
                        double sz = (.089 + .047 * (i % 3)) * fade;
                        float rot = age * .09f + i;
                        Vec3 rx = new Vec3(Math.cos(rot) * sz, 0, Math.sin(rot) * sz);
                        Vec3 rz = new Vec3(-Math.sin(rot) * sz, 0, Math.cos(rot) * sz);
                        Vec3 top = mid.add(0, sz * 1.3, 0), bottom = mid.add(0, -sz * 1.1, 0);
                        Vec3[] rim = { mid.add(rx), mid.add(rz), mid.subtract(rx), mid.subtract(rz) };
                        float opacity = (float) (.92 * rockFade);
                        for (int face = 0; face < 4; face++) {
                            Vec3 from = rim[face], to = rim[(face + 1) % 4];
                            int shade = face % 2 == 0 ? 0x1B181C : 0x0F0D11;
                            mesh.quad(from, to, top, top, shade, 0x2A2322, opacity, opacity);
                            mesh.quad(to, from, bottom, bottom, shade, 0x0F0D11, opacity, opacity);
                            mesh.flare(from, to, Vec3.ZERO, sz * .065, ember, ember, opacity * .52f);
                        }
                    }
                    continue;
                }

                // 发光层：内芯熔流 + 双侧翻卷热浪光幕 + 血潮 2.2 格间歇泉 + 跃动电弧 + 悬浮碎岩灼边
                float pulse = tide ? 1f : (float) (.56 + .44 * Math.sin(age * .22 - i * .30));
                if (horn == 4 && repair == 0) pulse = .5f + .5f * Mth.sin(age * 1.4f + i);
                if (repair > 0) pulse = .35f;
                // 开裂前锋瞬时爆闪
                float frontFlash = Mth.clamp(1.0f - Math.abs(age - piece.progress * 11f - 1.5f) / 3.5f, 0f, 1f);

                double seamScale = tide ? 1.25 : .74;
                double curtainH = (1 - .88 * repair) * (tide ? 2.2 : (.38 + .42 * pulse + .55 * frontFlash)) * piece.widthSeed * fade;
                float strength = fade * (1 - .7f * repair);
                double rollStart = detailed ? .65 + .42 * Math.sin(age * .13 - i * .34) : 0;
                double rollEnd = detailed ? .65 + .42 * Math.sin(age * .13 - (i + 1) * .34) : 0;
                for (int sign = -1; sign <= 1; sign += 2) {
                    Vec3 lip = startEdge.scale(1.28 * sign), lipEnd = endEdge.scale(1.28 * sign);
                    Vec3 footA = a.add(lip).add(0, .036, 0), footB = b.add(lipEnd).add(0, .036, 0);
                    mesh.ribbon(footA, footB, startEdge.scale(seamScale), endEdge.scale(seamScale),
                            colors.seam, colors.flare, fade * (.48f + .4f * frontFlash));
                    if (!detailed) {
                        Vec3 rise = lip.scale(.32).add(0, curtainH, 0);
                        mesh.quad(footA, footB, footB.add(lipEnd.scale(.32)).add(0, curtainH, 0), footA.add(rise), colors.flare, colors.tip, .36f * strength, 0);
                        continue;
                    }
                    Vec3 roll = lip.scale(rollStart);
                    Vec3 midA = footA.add(roll).add(0, curtainH * .34, 0);
                    Vec3 midB = footB.add(lipEnd.scale(rollEnd)).add(0, curtainH * .34, 0);
                    Vec3 crest = lip.scale(-.45).add(0, curtainH, 0);
                    float glow = (.14f + .14f * pulse) * strength;
                    mesh.quad(footA, footB, midB, midA, colors.tip, colors.flare, .42f * strength, glow);
                    mesh.quad(midA, midB, footB.add(lipEnd.scale(-.45)).add(0, curtainH, 0), footA.add(crest), colors.flare, colors.spark, glow, 0);
                }
                if (repair > 0 && i % 4 == 0) star(mesh, a.add(0, .09, 0), side, .135, fade * repair);

                if (detailed && repair == 0 && i % 5 == 2 && piece.widthSeed > 0.65f) {
                    double frac = (age * .025 + i * .37) % 1.0;
                    double lift = .24 + .72 * frac;
                    float rockFade = (float) (Math.sin(frac * Math.PI) * fade);
                    Vec3 mid = a.lerp(b, .5).add(side.scale(Math.sin(i * 4.1) * width * 1.1)).add(0, lift, 0);
                    mesh.halo(mid.add(0, .07, 0), Vec3.ZERO, .24, ember, rockFade * .36f);
                }

                if (repair == 0 && horn == 3 && i % 5 == 0) {
                    Vec3 bank = side.scale(.42);
                    Vec3 mist = a.add(0, .16 + .12 * pulse, 0);
                    mesh.quad(mist.subtract(bank), mist.add(bank), mist.add(bank).add(0, .64, 0),
                            mist.subtract(bank).add(0, .64, 0), colors.flare, colors.tip, .26f * fade, 0);
                }

                // 血潮喷溅光泉柱
                if (repair == 0 && (tide || horn == 1) && i % 4 == 0) {
                    double lift = ((age * .09 + i * .31) % 1 + 1) % 1;
                    Vec3 spray = a.lerp(b, .5).add(side.scale(.24 * lift * (i % 8 == 0 ? 1 : -1))).add(0, lift * (tide ? 1.9 : 1.05), 0);
                    Vec3 seam = side.scale(width * seamScale);
                    mesh.quad(spray.subtract(seam.scale(.7)), spray.add(seam.scale(.7)),
                            spray.add(seam.scale(.7)).add(0, .18, 0), spray.subtract(seam.scale(.7)).add(0, .18, 0),
                            colors.tip, colors.flare, (float) (fade * pulse * (1 - lift)), 0);
                }
            }
        }
    }

    private static final Palette GOLD = new Palette(0xFFF6D4, 0xFFCA66, 0xFFFDF2, 0xFFE699);

    private static Palette mend(Palette p, float f) {
        if (f <= 0) return p;
        if (f >= 1) return GOLD;
        return new Palette(mix(p.seam, GOLD.seam, f), mix(p.flare, GOLD.flare, f),
                mix(p.tip, GOLD.tip, f), mix(p.spark, GOLD.spark, f));
    }

    private static int mix(int a, int b, float f) {
        return Mth.lerpInt(f, a >> 16, b >> 16) << 16
                | Mth.lerpInt(f, a >> 8 & 255, b >> 8 & 255) << 8 | Mth.lerpInt(f, a & 255, b & 255);
    }

    private static void star(ApocalypseWorldRenderer.Mesh m, Vec3 p, Vec3 side, double r, float alpha) {
        Vec3 wing = side.scale(r * .72), axis = new Vec3(0, r, 0);
        m.ribbon(p.subtract(axis), p, Vec3.ZERO, wing.scale(.42), GOLD.tip, GOLD.flare, alpha);
        m.ribbon(p, p.add(axis), wing.scale(.42), Vec3.ZERO, GOLD.tip, GOLD.flare, alpha);
        m.ribbon(p.subtract(wing), p, Vec3.ZERO, axis.scale(.22), GOLD.seam, GOLD.flare, alpha);
        m.ribbon(p, p.add(wing), axis.scale(.22), Vec3.ZERO, GOLD.seam, GOLD.flare, alpha);
    }

    private static void renderTear(ApocalypseWorldRenderer.Mesh m, AerialTear tear, Vec3 camera,
                                   Vec3 view, float age, boolean light) {
        Vec3 center = tear.center.subtract(camera);
        double distance = center.length();
        if (distance < 1.5) return;
        float fade = smooth(age / TEAR) * smooth((320 - age) / CLOSE)
                * smooth((float) ((distance - 1.5) / 2))
                * smooth((float) ((.976 - view.dot(center) / distance) / .065));
        if (fade <= .001f) return;
        float repair = tear.stitch.amount;
        int horn = repair > 0 ? 0 : DualityHud.number();
        Palette p = mend(palette(tear.knight, true), repair);
        int ember = warm(tear.knight, true) ? 0xE89B46 : 0xA3311D;
        double t = age * .09 + tear.start % 113;
        double width = (.155 + .025 * Math.sin(t)) * fade * (1 - .65 * repair);
        double shake = (horn == 4 ? .085 : .021) * (1 - repair);
        Vec3 bottom = center.subtract(tear.axis.scale(tear.span * .5));
        Vec3 last = bottom, lastEdge = Vec3.ZERO;
        Vec3 depth = tear.axis.cross(tear.side).scale(.13 * fade);
        if (depth.dot(center) > 0) depth = depth.scale(-1);
        for (int i = 1; i <= 16; i++) {
            double h = i / 16.0, taper = Math.sin(Math.PI * h);
            double jitter = .09 * Math.sin(i * 1.1 + tear.start % 31) + shake * Math.sin(i * .7 + t * 2);
            Vec3 spine = bottom.add(tear.axis.scale(h * tear.span)).add(tear.side.scale(jitter * taper));
            Vec3 edge = tear.side.scale(width * 1.62 * taper * (1 + .18 * Math.sin(i * 1.4)));
            if (!light) {
                chasm(m, last, spine, lastEdge, edge, depth, fade, ember);
            } else {
                for (int sign = -1; sign <= 1; sign += 2) {
                    Vec3 from = last.add(lastEdge.scale(sign)).add(depth);
                    Vec3 to = spine.add(edge.scale(sign)).add(depth);
                    double roll = 1.4 + .46 * Math.sin(i * .56 - t * 1.5);
                    m.ribbon(from, to, lastEdge.scale(.54), edge.scale(.54), p.seam, p.flare, fade * .85f);
                    m.quad(from, to, to.add(edge.scale(sign * roll)).add(depth),
                            from.add(lastEdge.scale(sign * roll)).add(depth), sign > 0 ? p.spark : p.flare, p.tip, fade * .42f, 0);
                }
                if (repair > 0 && i % 4 == 0 && i < 16) star(m, spine, tear.side, .12, fade * repair);
            }
            last = spine;
            lastEdge = edge;
        }
        if (!light || repair > 0 || net.exmo.sre.loading.CinemaUiBridge.fast()) return;
        for (int i = 0; i < 14; i++) {
            double f = (age * (horn == 1 ? .042 : .012) + i * .381) % 1;
            double s = (i % 2 == 0 ? 1 : -1) * (.14 + f * .58);
            Vec3 c = center.add(tear.axis.scale(.38 * tear.span * Math.sin(i * 7.1)))
                    .add(tear.side.scale(s)).add(0, f * (horn == 1 ? .95 : .38), 0);
            float alpha = (float) Math.sin(f * Math.PI) * fade;
            if (horn == 2 || horn == 3) {
                double radius = (.12 + .22 * f) * (DualityHud.tidePulse() ? 1.45 : 1);
                Vec3 across = tear.side.scale(radius);
                m.quad(c.subtract(across), c.add(across), c.add(across).add(0, radius, 0),
                        c.subtract(across).add(0, radius, 0), p.flare, p.seam, .23f * alpha, 0);
            }
            double size = horn == 3 ? .024 : .045;
            Vec3 axis = tear.axis.scale(size * (horn == 1 ? 2 : 1));
            Vec3 side = tear.side.scale(size * Math.cos(t + i) * .65);
            m.quad(c.subtract(axis), c.add(side), c.add(axis), c.subtract(side),
                    p.flare, p.tip, alpha * (horn == 2 ? .24f : .84f), 0);
            if (horn == 3) m.halo(c, Vec3.ZERO, .095, p.spark, alpha * .6f);
        }
    }

    private static void chasm(ApocalypseWorldRenderer.Mesh mesh, Vec3 start, Vec3 end, Vec3 startEdge,
                              Vec3 endEdge, Vec3 depth, float fade, int ember) {
        int rimTint = mix(0x291F1A, ember, .17f);
        Vec3 innerA = startEdge.scale(.32), innerB = endEdge.scale(.32);
        mesh.quad(start.subtract(innerA), end.subtract(innerB), end.add(innerB), start.add(innerA),
                0x050406, 0x050406, fade, fade);
        for (int sign = -1; sign <= 1; sign += 2) {
            Vec3 ledgeA = start.add(startEdge.scale(sign * .68)).add(depth.scale(.52));
            Vec3 ledgeB = end.add(endEdge.scale(sign * .68)).add(depth.scale(.52));
            mesh.quad(start.add(startEdge.scale(sign)).add(depth), end.add(endEdge.scale(sign)).add(depth),
                    ledgeB, ledgeA, rimTint, 0x1E1818, 0.0f, fade);
            mesh.quad(ledgeA, ledgeB, end.add(innerB.scale(sign)), start.add(innerA.scale(sign)),
                    0x1E1818, 0x141114, fade, fade);
        }
    }

    private static Palette palette(int knight, boolean ambient) {
        return switch (DualityHud.number()) {
            case 1 -> new Palette(0xFFB45E, 0xF24A1B, 0xFFE2AE, 0xFF7B28);
            case 2 -> new Palette(0xFF6247, 0x9C2114, 0xFFC0A4, 0xFF4324);
            case 3 -> new Palette(0xB8F07A, 0x3D8F54, 0x62FFD8, 0xA8FF72);
            case 4 -> new Palette(0xFFCF86, 0xA53119, 0xFFE5CE, 0xFF9D57);
            default -> warm(knight, ambient)
                    ? GOLD
                    : new Palette(0xE04426, 0x7A2214, 0xFFB17D, 0xE96732);
        };
    }

    private static boolean warm(int knight, boolean ambient) {
        if (!ambient || duel()) return knight == 4;
        return (DualityHud.mask() & 48) == 0 ? DualityHud.balance() >= 0 : (DualityHud.mask() & 16) != 0;
    }

    private static void emit(ClientLevel level, Vec3 point, Palette colors, int knight) {
        int horn = DualityHud.number();
        double x = level.random.nextGaussian() * .055, z = level.random.nextGaussian() * .055;
        double up = .10 + level.random.nextDouble() * .14;
        var type = switch (horn) {
            case 1 -> ParticleTypes.FLAME;
            case 2 -> ParticleTypes.FALLING_LAVA;
            case 3 -> ParticleTypes.SPORE_BLOSSOM_AIR;
            case 4 -> ParticleTypes.ELECTRIC_SPARK;
            default -> colors.seam == 0xFFF6D4 ? ParticleTypes.END_ROD
                    : level.random.nextBoolean() ? ParticleTypes.LARGE_SMOKE : ParticleTypes.SMALL_FLAME;
        };
        ApocalypseParticles.spawn(level, type, point.add(0, .06, 0), x, up, z);
        if (horn != 0 || knight == 5 || colors.seam != 0xFFF6D4)
            ApocalypseParticles.spawn(level, ApocalypseParticles.dust(colors.tip), point.add(0, .16, 0), -x, up, -z);
    }

    private static float smooth(float value) {
        float t = Mth.clamp(value, 0, 1);
        return t * t * (3 - 2 * t);
    }
}
