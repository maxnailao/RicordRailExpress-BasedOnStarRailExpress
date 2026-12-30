package org.agmas.noellesroles.game.roles.neutral.chara.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaItems;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** 在物品变换后采样刀尖，第三人称轨迹按世界坐标保存，避免随相机漂移。 */
public final class CharaBladeTrace {
    private record Point(long time, Vec3 tip, Vec3 inside) {
        Point toward(Point other, double amount) {
            return new Point(time + Math.round((other.time - time) * amount),
                    tip.lerp(other.tip, amount), inside.lerp(other.inside, amount));
        }
    }
    private static final Map<UUID, CharaBladeTrace> traces = new HashMap<>();
    private final ArrayDeque<Point> path = new ArrayDeque<>();
    private long start;
    private int life;
    private boolean first;
    private static final int[] START = {22,19,16,14,12,11,10,9,9,9,8,8,8,9,10,10,11};
    private static final int[] END = {30,31,31,31,31,30,29,28,27,26,25,24,23,22,21,20,19};
    private static final int[] HEART_BITS = {0x36,0x7f,0x7f,0x3e,0x1c,0x08};
    private static final int[] NINES = {7,5,7,1,7};
    private static float tipX, tipY;
    private static long sampledAt, harvestAt;
    static void clear() {
        traces.clear();
        sampledAt = harvestAt = 0;
    }

    static float originX, originY;
    static void harvest() {
        harvestAt = Util.getMillis();
        harvestFrom(.5F, .64F);
    }
    static void harvestFrom(float x, float y) {
        originX = Math.clamp(x, .04F, .96F);
        originY = Math.clamp(y, .04F, .96F);
    }
    static boolean hasTip(long now) {
        var mc = Minecraft.getInstance();
        return mc.options.getCameraType().isFirstPerson() && mc.player != null
                && mc.player.getMainHandItem().is(CharaItems.KNIFE) && sampledAt > 0 && now - sampledAt < 100;
    }
    static long harvestAge(long now) { return harvestAt == 0 ? Long.MAX_VALUE : now - harvestAt; }

    static int tipX(int w, long now) { return Math.round(w * (sampledAt > 0 && now - sampledAt < 160 ? tipX : .77F)); }
    static int tipY(int h, long now) { return Math.round(h * (sampledAt > 0 && now - sampledAt < 160 ? tipY : .58F)); }
    static void expire(long now) {
        traces.values().removeIf(trace -> now - trace.start > 220 + trace.life);
    }

    public static void draw(Player p, ItemStack stack, ItemDisplayContext context, boolean left,
                            PoseStack poses, MultiBufferSource buffer) {
        Minecraft mc = Minecraft.getInstance();
        if (!CharaClientConfig.enabled() || mc.level == null || mc.screen instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen) return;
        boolean hand = context.firstPerson() || CharaKnifeAnim.bodyView(p);
        if (!hand && context != ItemDisplayContext.THIRD_PERSON_RIGHT_HAND && context != ItemDisplayContext.THIRD_PERSON_LEFT_HAND) return;
        if (p == mc.player && mc.options.getCameraType().isFirstPerson() != hand) return;
        long now = Util.getMillis();
        var sweep = CharaKnifeAnim.sweep(p, now);
        int duration = CharaKnifeAnim.trailDuration(p, now);
        var trail = traces.get(p.getUUID());
        boolean using = p.getUseItem().is(CharaItems.KNIFE);
        float inspect = hand ? CharaKnifeAnim.inspectAge(now) : -1;
        int tint = CharaKnifeAnim.bladeTint(p, now);
        long harvest = hand ? harvestAge(now) : Long.MAX_VALUE;
        float fill = CharaKnifeAnim.fillBlade(p, now);
        if (harvest > 950 && sweep == null && duration == 0 && tint == 0 && fill == 0 && (trail == null || trail.first != hand) && !using && inspect < 0
                && !(hand && CharaKnifeAnim.awakening(p))) return;
        poses.pushPose();
        try {
            var model = mc.getItemRenderer().getModel(stack, mc.level, p, p.getId() + context.ordinal());
            model.getTransforms().getTransform(context).apply(left, poses);
            var matrix = poses.last().pose();
            if (hand) {
                var clip = matrix.transform(new org.joml.Vector4f(.41F, .40F, 0, 1));
                // FirstPerson 的物品矩阵仍在世界坐标系，渲染时还要经过相机旋转。
                if (!context.firstPerson()) com.mojang.blaze3d.systems.RenderSystem.getModelViewMatrix().transform(clip);
                com.mojang.blaze3d.systems.RenderSystem.getProjectionMatrix().transform(clip);
                if (clip.w > .04F) {
                    tipX = Math.clamp(.5F + .5F * clip.x / clip.w, .02F, .98F);
                    tipY = Math.clamp(.5F - .5F * clip.y / clip.w, .04F, .94F);
                    sampledAt = now;
                }
            }
            if (harvest >= 300 && harvest < 820) {
                float u = (harvest - 300) / 520F;
                for (int side = -1; side <= 1; side += 2)
                    edge(buffer.getBuffer(RenderType.debugQuads()), matrix, Math.max(0, u * 1.45F - .45F),
                            Math.min(1, u * 1.45F), side * .034F, 0xFFFFEEE1);
            }
            if (tint != 0 || fill > 0)
                silhouette(buffer.getBuffer(RenderType.debugQuads()), matrix, tint == 0 ? -1 : tint, fill > 0 ? fill : 1);
            if (using || inspect > 0) shine(p, stack, buffer, matrix, hand, inspect, now);
            if (sweep != null) {
                traces.remove(p.getUUID());
                var b = buffer.getBuffer(RenderType.debugQuads());
                float t = sweep.age() / 145F;
                if (t < 1) {
                    for (int side = -1; side <= 1; side += 2)
                        edge(b, matrix, Math.max(0, 2 * t - 1), Math.min(1, 2 * t), side * .034F,
                                sweep.riposte() ? 0xFFFFDF94 : 0xFFF2FCFF);
                }
                if (!hand) arc(b, p, point(matrix, .41F, .40F), sweep);
                return;
            }
            if (duration > 0 && trail == null) {
                trail = new CharaBladeTrace();
                traces.put(p.getUUID(), trail);
            }
            if (trail == null) return;
            Vec3 camera = hand ? Vec3.ZERO : mc.gameRenderer.getMainCamera().getPosition();
            if (duration > 0) {
                long time = CharaKnifeAnim.trailStart(p);
                if (time != trail.start || hand != trail.first) trail.path.clear();
                trail.first = hand;
                trail.life = duration;
                trail.start = time;
                if (trail.path.isEmpty() || now - trail.path.getLast().time >= 5) {
                    Vec3 tip = point(matrix, .41F, .40F).add(camera);
                    if (!trail.path.isEmpty() && trail.path.getLast().tip.distanceToSqr(tip) > 9) trail.path.clear();
                    trail.path.addLast(new Point(now, tip, point(matrix, duration <= 100 ? .37F : .32F, duration <= 100 ? .36F : .30F).add(camera)));
                }
            }
            if (trail.first == hand) trail.render(buffer, camera, now);
        } finally {
            poses.popPose();
        }
    }

    static void glint(GuiGraphics g, Player player, long now) {
        if (!CharaClientConfig.enabled() || !Minecraft.getInstance().options.getCameraType().isFirstPerson()
                || !player.getMainHandItem().is(CharaItems.KNIFE)) return;
        var sweep = CharaKnifeAnim.sweep(player, now);
        if (sweep == null || sweep.age() < 48 || sweep.age() >= 172) return;
        float age = sweep.age();
        float light = Math.min(1, (age - 48) / 26) * Math.min(1, (172 - age) / 60);
        light *= sweep.hit() ? 1 : .64F;
        float span = Math.min(g.guiWidth() * .32F, g.guiHeight() * .55F);
        float head = Math.min(1, (age - 48) / 48);
        float tail = Math.max(0, (age - 104) / 68);
        int hand = player.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT ? 1 : -1;
        int tilt = (sweep.rising() ? 1 : -1) * hand;
        float x0 = hand * span * (1 - 2 * head), x1 = hand * span * (1 - 2 * tail);
        var poses = g.pose();
        poses.pushPose();
        poses.translate(g.guiWidth() * .5F, g.guiHeight() * .5F, 0);
        poses.mulPose(Axis.ZP.rotationDegrees(tilt * (sweep.rising() ? 48 : 42)));
        var b = g.bufferSource().getBuffer(RenderType.gui());
        var m = poses.last().pose();
        float left = Math.min(x0, x1), right = Math.max(x0, x1);
        streak(b, m, left, right, 2.8F, 0, Math.round(155 * light) << 24 | 0xFF1034);
        streak(b, m, left, right, .88F, 0, Math.round(255 * light) << 24 | 0xF4FCFF);
        streak(b, m, left, right, .67F, -.063F * tilt,
                Math.round(213 * light) << 24 | (sweep.riposte() ? 0xFFD474 : 0xFF4959));
        poses.popPose();
    }

    private static void streak(VertexConsumer b, Matrix4f m, float left, float right, float width, float slope, int color) {
        float mid = (left + right) * .5F;
        int clear = color & 0xFFFFFF;
        b.addVertex(m, mid, mid * slope - width, 0).setColor(color);
        b.addVertex(m, left, left * slope, 0).setColor(clear);
        b.addVertex(m, mid, mid * slope + width, 0).setColor(color);
        b.addVertex(m, right, right * slope, 0).setColor(clear);
    }

    private static void arc(VertexConsumer b, Player player, Vec3 tip, CharaKnifeAnim.Sweep sweep) {
        float t = sweep.age() / 220F;
        if (t >= 1) return;
        var mc = Minecraft.getInstance();
        float partial = mc.getTimer().getGameTimeDeltaPartialTick(false);
        Vec3 look = player.getViewVector(partial);
        Vec3 right = Vec3.directionFromRotation(0, player.getViewYRot(partial) + 90);
        Vec3 up = right.cross(look);
        boolean left = player.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT;
        Vec3 axis = right.scale(left ? .848 : -.848).add(up.scale(sweep.rising() ? .53 : -.53));
        Vec3 center = player.getEyePosition(partial).subtract(mc.gameRenderer.getMainCamera().getPosition())
                .add(look.scale(.64)).add(0, -.29, 0);
        float head = Math.min(1, t * 2.5F), tail = Math.max(0, (t - .22F) / .78F);
        int rim = sweep.riposte() ? 0xFFD8A6 : 0xF1FBFF;
        Vec3 inner = null, ridge = null, outer = null;
        for (int i = 0; i <= 36; i++) {
            float u = i / 36F;
            double angle = Math.toRadians(135 * (tail + (head - tail) * u - .5));
            Vec3 ray = look.scale(Math.cos(angle)).add(axis.scale(Math.sin(angle)));
            float width = (float)Math.sin(u * Math.PI) * (1 - t * t);
            Vec3 edge = center.add(ray.scale(1.28));
            Vec3 offset = tip.subtract(edge);
            edge = edge.add(offset.scale(.32 * u * u / Math.max(1, offset.length())));
            Vec3 normal = ray.add(axis.cross(look).scale(left ? .36 : -.36));
            Vec3 line = edge.subtract(normal.scale(.044 * width));
            Vec3 base = edge.subtract(normal.scale(.26 * width));
            int alpha = Math.round(250 * width * (.22F + .78F * u)) << 24;
            if (i > 0) {
                strip(b, inner, base, line, ridge, 0xFF1434, alpha | 0xFF1434);
                strip(b, ridge, line, edge, outer, alpha | rim, alpha | rim);
            }
            inner = base;
            ridge = line;
            outer = edge;
        }
    }

    private static Vec3 point(Matrix4f m, float x, float y) {
        Vector3f v = m.transformPosition(x, y, 0, new Vector3f());
        return new Vec3(v.x, v.y, v.z);
    }

    // 帧率偏低时一刀只有几个采样点，在相邻点间切角，首尾仍贴住实际刀尖。
    private java.util.List<Point> ribbon() {
        var points = new java.util.ArrayList<Point>(path.size() * 2);
        Point last = null;
        for (var point : path) {
            if (last != null) {
                points.add(last == path.getFirst() ? last : last.toward(point, .25));
                points.add(point == path.getLast() ? point : last.toward(point, .75));
            }
            last = point;
        }
        return points;
    }

    private void render(MultiBufferSource buffer, Vec3 camera, long now) {
        while (!path.isEmpty() && now - path.getFirst().time > life) path.removeFirst();
        if (path.size() < 2) return;
        VertexConsumer b = buffer.getBuffer(RenderType.debugQuads());
        Vec3 oldTip = null, oldEdge = null, oldBase = null;
        int i = 0;
        var points = ribbon();
        for (Point point : points) {
            float t = (now - point.time) / (float)life;
            float taper = (float)Math.sin(Math.PI * (++i) / (points.size() + 1));
            float w = taper * (1 - t);
            if (first && w > .1F) w = Math.round(w * 14) / 14F;
            Vec3 tip = point.tip.subtract(camera);
            Vec3 edge = tip.lerp(point.inside.subtract(camera), w * .15);
            Vec3 base = tip.lerp(point.inside.subtract(camera), w);
            if (oldTip != null) {
                int alpha = (int)((first ? 122 : 148) * Math.min(1, w * 1.8F)) << 24;
                strip(b, oldBase, base, edge, oldEdge, 0x400512, alpha | 0xBF0826);
                strip(b, oldEdge, edge, tip, oldTip, alpha | 0xFD1734, alpha | (t < .50F ? 0xF5FAFF : 0xEE1235));
                if (i % 3 == 0 && life > 100 && t > .32F) {
                    var delta = tip.subtract(base);
                    var across = oldTip.subtract(tip);
                    Vec3 corner = base.subtract(delta.scale(.23 + .3 * t));
                    Vec3 u = across.scale(.32), v = delta.scale(.16);
                    strip(b, corner, corner.add(u), corner.add(u).add(v), corner.add(v), alpha | 0xFA0839, alpha | 0xA50028);
                }
            }
            oldTip = tip;
            oldEdge = edge;
            oldBase = base;
        }
    }

    private static void strip(VertexConsumer b, Vec3 a, Vec3 c, Vec3 d, Vec3 e, int color, int edge) {
        b.addVertex((float)a.x, (float)a.y, (float)a.z).setColor(color);
        b.addVertex((float)c.x, (float)c.y, (float)c.z).setColor(color);
        b.addVertex((float)d.x, (float)d.y, (float)d.z).setColor(edge);
        b.addVertex((float)e.x, (float)e.y, (float)e.z).setColor(edge);
    }

    private static void shine(Player p, ItemStack stack, MultiBufferSource buffer, Matrix4f m,
                              boolean hand, float inspect, long now) {
        float ticks = p.getTicksUsingItem() + Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
        boolean worn = !CharaItems.awakened(stack);
        if (hand && worn) ticks += CharaHud.state().getInt("awakenBase");
        float length = worn ? Math.clamp((ticks - 23) / 14F, 0F, 1F) : 0;
        float sweep = inspect >= 0 ? (inspect - 510) / 920F : worn ? (ticks - 5) / 8F
                : (CharaItems.knifeCursorPos(ticks) - 9.5F) / 5;
        boolean green = !worn && inspect < 0 && CharaItems.isPerfectWindow(ticks, false);
        if (!green && inspect < 0 && length == 0 && (sweep < 0 || sweep > 1)) return;
        VertexConsumer b = buffer.getBuffer(RenderType.debugQuads());
        for (float z : new float[]{-.034F, .034F}) {
            if (green && sweep < .22F) edge(b, m, .03F, .99F, z, 0xFFFFFBEB);
            if (length > 0) edge(b, m, 0, length, z, 0xFFE91632);
            if (sweep >= 0 && sweep <= 1)
                edge(b, m, Math.max(0, sweep - .21F), sweep, z, worn ? 0xAAB7B8BF : 0xFFFFF4EF);
            if (inspect > 650 && inspect < 1620) engraving(b, m, z, inspect);
        }
    }

    // 在已有 32 像素刀面正反两侧贴合轮廓，绝不向矩形透明区填白。
    private static void silhouette(VertexConsumer b, Matrix4f m, int color, float fraction) {
        for (int row = 0; row < START.length && row < fraction * START.length; row++) {
            float x = START[row] / 32F - .5F, u = END[row] / 32F - .5F;
            float y = .5F - (row + 2) / 32F;
            for (int side = -1; side <= 1; side += 2) {
                float z = side * .034F;
                b.addVertex(m, x, y, z).setColor(color);
                b.addVertex(m, u, y, z).setColor(color);
                b.addVertex(m, u, y - .03125F, z).setColor(color);
                b.addVertex(m, x, y - .03125F, z).setColor(color);
            }
        }
    }

    private static void engraving(VertexConsumer b, Matrix4f m, float z, float age) {
        int mode = CharaKnifeAnim.inspection();
        if (mode == 0 || mode == 4) return;
        if (mode == 6) {
            float lag = Math.clamp((age - 1290) / 260F, 0, 1);
            var reflection = new Matrix4f(m).translate(.12F,.17F,0)
                    .rotateZ((1 - lag) * Math.clamp((age - 920) / 360F, 0, 1) * .67F)
                    .translate(-.12F,-.17F,0);
            edge(b, reflection, .24F, .75F, z, 0xFFFDDBD8);
            return;
        }
        if (mode == 5) {
            for (int i = 0; i < 5; i++) {
                pixel(b, m, .051F, .19F + i * .011F, z, 0xFFFF1734);
                pixel(b, m, .085F, .19F + i * .011F, z, 0xFFFF1734);
                pixel(b, m, .105F + .025F * (float)Math.sin(i * Math.PI / 4), .173F + i * .023F, z, 0xFF12030C);
            }
            return;
        }
        if (mode == 2) {
            for (int digit = 0; digit < 3; digit++) for (int y = 0; y < 5; y++)
                for (int x = 0; x < 3; x++) if ((NINES[y] & 4 >> x) != 0)
                    pixel(b, m, .02F + .015F * x + .06F * digit, .125F + .04F * digit - y * .015F
                            + .05F * ((age % 280) / 280F), z, 0xFFFFCBC1);
            return;
        }
        var state = CharaHud.state();
        float hp = state.getInt("hp") / (float)Math.max(1, state.getInt("maxHp"));
        float pulse = .017F + .002F * (float)Math.sin(age * (hp < .4F ? .021 : .012));
        for (int y = 0; y < 6; y++) for (int x = 0; x < 7; x++) {
            if ((HEART_BITS[y] & 1 << x) == 0) continue;
            if (mode == 3 && x == 3 - y % 2 && age < 1220) continue;
            pixel(b, m, .076F + (x - 3) * pulse, .188F - y * pulse, z,
                    mode == 3 && age < 1220 ? 0xFFFFFFFF : 0xFFFF183A);
        }
    }

    private static void pixel(VertexConsumer b, Matrix4f m, float x, float y, float z, int color) {
        b.addVertex(m, x, y, z).setColor(color);
        b.addVertex(m, x + .013F, y, z).setColor(color);
        b.addVertex(m, x + .013F, y + .013F, z).setColor(color);
        b.addVertex(m, x, y + .013F, z).setColor(color);
    }

    private static void edge(VertexConsumer b, Matrix4f m, float from, float to, float z, int color) {
        for (int i = 0; i < 10; i++) {
            float a = Math.max(from, i / 10F), c = Math.min(to, (i + 1) / 10F);
            if (a >= c) continue;
            float x = .063F + a * .48F - .13F * a * a * a * a, y = -.069F + .48F * a;
            float u = .063F + c * .48F - .13F * c * c * c * c, v = -.069F + .48F * c;
            b.addVertex(m, x, y, z).setColor(color);
            b.addVertex(m, u, v, z).setColor(color);
            b.addVertex(m, u - .019F, v + .014F, z).setColor(color);
            b.addVertex(m, x - .019F, y + .014F, z).setColor(color);
        }
    }
}
