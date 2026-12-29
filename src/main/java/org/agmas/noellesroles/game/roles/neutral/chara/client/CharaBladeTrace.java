package org.agmas.noellesroles.game.roles.neutral.chara.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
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

    static void clear() { traces.clear(); }
    static void expire(long now) {
        traces.values().removeIf(trace -> now - trace.start > 220 + trace.life);
    }

    public static void draw(Player p, ItemStack stack, ItemDisplayContext context, boolean left,
                            PoseStack poses, MultiBufferSource buffer) {
        Minecraft mc = Minecraft.getInstance();
        if (!CharaClientConfig.enabled() || mc.level == null || mc.screen instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen) return;
        boolean hand = context.firstPerson();
        if (!hand && context != ItemDisplayContext.THIRD_PERSON_RIGHT_HAND && context != ItemDisplayContext.THIRD_PERSON_LEFT_HAND) return;
        if (p == mc.player && mc.options.getCameraType().isFirstPerson() != hand) return;
        long now = Util.getMillis();
        int duration = CharaKnifeAnim.trailDuration(p, now);
        var trail = traces.get(p.getUUID());
        boolean using = p.getUseItem().is(CharaItems.KNIFE);
        float inspect = hand ? CharaKnifeAnim.inspectAge(now) : -1;
        if (duration == 0 && (trail == null || trail.first != hand) && !using && inspect < 0) return;
        poses.pushPose();
        try {
            var model = mc.getItemRenderer().getModel(stack, mc.level, p, p.getId() + context.ordinal());
            model.getTransforms().getTransform(context).apply(left, poses);
            var matrix = poses.last().pose();
            if (using || inspect > 0) shine(p, stack, buffer, matrix, hand, inspect, now);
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
                    trail.path.addLast(new Point(now, tip, point(matrix, hand ? .34F : .28F, hand ? .33F : .27F).add(camera)));
                }
            }
            if (trail.first == hand) trail.render(buffer, camera, now);
        } finally {
            poses.popPose();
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
            Vec3 tip = point.tip.subtract(camera);
            Vec3 edge = tip.lerp(point.inside.subtract(camera), w * .20);
            Vec3 base = tip.lerp(point.inside.subtract(camera), w);
            if (oldTip != null) {
                int alpha = (int)((first ? 145 : 238) * w) << 24;
                strip(b, oldBase, base, edge, oldEdge, 0x560711, alpha | 0xE91632);
                strip(b, oldEdge, edge, tip, oldTip, alpha | 0xE91632, alpha | 0xFFF4EF);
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
        if (length == 0 && (sweep < 0 || sweep > 1)) return;
        VertexConsumer b = buffer.getBuffer(RenderType.debugQuads());
        for (float z : new float[]{-.034F, .034F}) {
            if (length > 0) edge(b, m, 0, length, z, 0xFFE91632);
            if (sweep >= 0 && sweep <= 1)
                edge(b, m, Math.max(0, sweep - .21F), sweep, z, worn ? 0xAAB7B8BF : 0xFFFFF4EF);
            if (inspect > 850 && inspect < 1180 && CharaClientArchive.isSoulless()) {
                for (int i = 0; i < 5; i++) {
                    pixel(b, m, .051F, .19F + i * .011F, z);
                    pixel(b, m, .085F, .19F + i * .011F, z);
                    pixel(b, m, .105F + .025F * (float)Math.sin(i * Math.PI / 4), .173F + i * .023F, z);
                }
            }
        }
    }

    private static void pixel(VertexConsumer b, Matrix4f m, float x, float y, float z) {
        b.addVertex(m, x, y, z).setColor(0xFFFF1734);
        b.addVertex(m, x + .013F, y, z).setColor(0xFFFF1734);
        b.addVertex(m, x + .013F, y + .013F, z).setColor(0xFFFF1734);
        b.addVertex(m, x, y + .013F, z).setColor(0xFFFF1734);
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
