package org.agmas.noellesroles.gunfx;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.fabricmc.fabric.api.client.model.loading.v1.FabricBakedModelManager;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.util.ShengxuanSkinHandler;
import io.wifi.starrailexpress.util.JianshouzheSkinHandler;
import io.wifi.starrailexpress.util.XueyujihaiSkinHandler;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.OptionalDouble;

/**
 * 枪械射击轨迹渲染。除默认黄色外，按射手皮肤切换特殊弹道：
 * 圣宣＝黑白交替；坚守者之怒＝监守者咆哮射线（青/暗青交替）。
 */
public final class GunTracerRenderer {
    private static final int LIFE_TICKS = 8;
    private static final List<Tracer> TRACERS = new ArrayList<>();

    private static final int STYLE_NORMAL = 0;
    private static final int STYLE_BLACK_WHITE = 1;
    private static final int STYLE_ROAR = 2;
    /** 血狱棘骸（传承枪皮）：三段荆棘模型沿弹道排列，全红。 */
    private static final int STYLE_THORN = 3;

    private static final ResourceLocation THORN_MODEL_ID = SRE.id("item/xueyu_tracer_thorn");
    private static final RandomSource THORN_RANDOM = RandomSource.create(42L);
    private static BakedModel thornModel;
    private static List<BakedQuad> thornQuads = List.of();
    private static boolean thornModelResolved;

    private static final RenderType THICK_LINES = RenderType.create("noellesroles_gun_tracer",
            DefaultVertexFormat.POSITION_COLOR_NORMAL,
            VertexFormat.Mode.LINES, 256, false, false,
            RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.RENDERTYPE_LINES_SHADER)
                    .setLineState(new RenderStateShard.LineStateShard(OptionalDouble.of(3.0)))
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .setCullState(RenderStateShard.NO_CULL)
                    .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                    .createCompositeState(false));

    private record Tracer(Vec3 from, Vec3 to, long expireGameTime, int style) {
    }

    private GunTracerRenderer() {
    }

    public static void onPacket(GunTracerS2CPacket packet) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null) {
            return;
        }
        Entity shooter = client.level.getEntity(packet.shooterId());
        if (shooter == null) {
            return;
        }
        Vec3 eye = shooter.getEyePosition();
        Vec3 to = new Vec3(packet.toX(), packet.toY(), packet.toZ());
        Vec3 view = to.subtract(eye);
        if (view.lengthSqr() < 0.01) {
            return;
        }
        view = view.normalize();
        Vec3 side = view.cross(new Vec3(0, 1, 0)).normalize();
        Vec3 from = eye.add(view.scale(0.6D)).add(side.scale(0.12D)).add(0, -0.18D, 0);

        if (packet.smoke()) {
            io.wifi.starrailexpress.content.item.SniperRifleItem.spawnSmokeTrail(client.level, from, to);
        }

        int style = STYLE_NORMAL;
        if (shooter instanceof Player p) {
            ItemStack held = p.getMainHandItem();
            if (ShengxuanSkinHandler.hasShengxuanSkinEquipped(p, held)) {
                style = STYLE_BLACK_WHITE;
            } else if (JianshouzheSkinHandler.hasJianshouzheSkinEquipped(p, held)) {
                style = STYLE_ROAR;
            } else if (XueyujihaiSkinHandler.hasSkinEquipped(p, held)) {
                style = STYLE_THORN;
            }
        }
        TRACERS.add(new Tracer(from, to, client.level.getGameTime() + LIFE_TICKS, style));
    }

    public static void render(WorldRenderContext context) {
        if (TRACERS.isEmpty()) {
            return;
        }
        Minecraft client = Minecraft.getInstance();
        if (client.level == null) {
            TRACERS.clear();
            return;
        }
        long now = client.level.getGameTime();
        Vec3 cameraPos = context.camera().getPosition();
        VertexConsumer vertexConsumer = context.consumers().getBuffer(THICK_LINES);
        PoseStack matrices = context.matrixStack();
        for (Iterator<Tracer> it = TRACERS.iterator(); it.hasNext();) {
            Tracer tracer = it.next();
            long left = tracer.expireGameTime() - now;
            if (left <= 0) {
                it.remove();
                continue;
            }
            float alpha = 0.15F + 0.55F * left / LIFE_TICKS;
            matrices.pushPose();
            matrices.translate(tracer.from().x - cameraPos.x, tracer.from().y - cameraPos.y,
                    tracer.from().z - cameraPos.z);
            PoseStack.Pose pose = matrices.last();
            Vec3 delta = tracer.to().subtract(tracer.from());
            switch (tracer.style()) {
                case STYLE_BLACK_WHITE -> segmentedLine(pose, vertexConsumer, delta, alpha, false);
                case STYLE_ROAR -> segmentedLine(pose, vertexConsumer, delta, alpha, true);
                case STYLE_THORN -> {
                    // 模型化荆棘沿弹道铺开；同时始终画一条红色荆棘主线，
                    // 即使模型/贴图未加载，弹道也不会消失。
                    thornModelTracer(matrices, context.consumers(), delta, alpha);
                    thornLine(pose, vertexConsumer, delta, alpha);
                }
                default -> line(pose, vertexConsumer, delta, 1.0F, 0.85F, 0.4F, alpha);
            }
            matrices.popPose();
        }
    }

    /**
     * 用荆棘段模型沿弹道铺一条 3D 荆棘轨迹。
     *
     * @return 模型不可用时返回 false，调用方退回红线。
     */
    private static boolean thornModelTracer(PoseStack matrices, MultiBufferSource consumers, Vec3 delta, float alpha) {
        resolveThornModel();
        if (thornModel == null || thornQuads.isEmpty()) {
            return false;
        }
        double length = delta.length();
        if (length < 0.05D) {
            return false;
        }
        Vec3 dir = delta.scale(1.0D / length);
        Quaternionf rotation = new Quaternionf().rotationTo(
                new Vector3f(0.0F, 1.0F, 0.0F),
                new Vector3f((float) dir.x, (float) dir.y, (float) dir.z));
        VertexConsumer consumer = consumers.getBuffer(Sheets.translucentCullBlockSheet());

        // 每 0.42 格摆一段 0.5 格长的荆棘段，重叠形成连续荆棘藤。
        for (double d = 0.0D; d < length; d += 0.42D) {
            Vec3 p = dir.scale(d);
            matrices.pushPose();
            matrices.translate(p.x, p.y, p.z);
            matrices.mulPose(rotation);
            matrices.scale(1.0F / 16.0F, 1.0F / 16.0F, 1.0F / 16.0F);
            matrices.translate(-8.0F, 0.0F, -8.0F);
            PoseStack.Pose pose = matrices.last();
            for (BakedQuad quad : thornQuads) {
                consumer.putBulkData(pose, quad, 1.0F, 1.0F, 1.0F, alpha * 0.92F,
                        LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
            }
            matrices.popPose();
        }
        return true;
    }

    private static void resolveThornModel() {
        if (thornModelResolved) {
            return;
        }
        thornModelResolved = true;
        var modelManager = Minecraft.getInstance().getModelManager();
        BakedModel model = ((FabricBakedModelManager) (Object) modelManager).getModel(THORN_MODEL_ID);
        if (model != null && model != modelManager.getMissingModel()) {
            thornModel = model;
            thornQuads = model.getQuads(null, null, THORN_RANDOM);
        }
        SRE.LOGGER.info("[XueyuTracer] thorn model resolved={} quads={}",
                thornModel != null, thornQuads.size());
    }

    /**
     * 分段交替着色线。roar=false 为圣宣黑/白交替；roar=true 为坚守者咆哮射线（亮青/暗青交替）。
     */
    private static void segmentedLine(PoseStack.Pose pose, VertexConsumer vertexConsumer, Vec3 delta, float alpha,
            boolean roar) {
        Vec3 normal = delta.normalize();
        float nx = (float) normal.x, ny = (float) normal.y, nz = (float) normal.z;
        final int segments = 12;
        float[] even = roar ? new float[] { 0.25F, 0.95F, 1.0F } : new float[] { 1.0F, 1.0F, 1.0F };
        float[] odd = roar ? new float[] { 0.03F, 0.30F, 0.42F } : new float[] { 0.0F, 0.0F, 0.0F };
        for (int i = 0; i < segments; i++) {
            float t0 = (float) i / segments;
            float t1 = (float) (i + 1) / segments;
            float[] c = (i % 2 == 0) ? even : odd;
            float x0 = (float) (delta.x * t0), y0 = (float) (delta.y * t0), z0 = (float) (delta.z * t0);
            float x1 = (float) (delta.x * t1), y1 = (float) (delta.y * t1), z1 = (float) (delta.z * t1);
            vertexConsumer.addVertex(pose, x0, y0, z0)
                    .setColor(c[0], c[1], c[2], alpha)
                    .setNormal(pose, nx, ny, nz);
            vertexConsumer.addVertex(pose, x1, y1, z1)
                    .setColor(c[0], c[1], c[2], alpha)
                    .setNormal(pose, nx, ny, nz);
        }
    }

    /**
     * 血狱棘骸弹道：一条由暗红渐变到骨白的细主轨，两侧周期性横向生出血刺。
     * 形状在主线程按线段摆出，不额外发包。
     */
    private static void thornLine(PoseStack.Pose pose, VertexConsumer vertexConsumer, Vec3 delta, float alpha) {
        Vec3 dir = delta.normalize();
        Vec3 up = Math.abs(dir.y) > 0.99D ? new Vec3(1.0D, 0.0D, 0.0D) : new Vec3(0.0D, 1.0D, 0.0D);
        Vec3 side = dir.cross(up).normalize();
        Vec3 up2 = side.cross(dir).normalize();

        final int segments = 16;
        // 主轨：全红（血狱棘骸专属）
        for (int i = 0; i < segments; i++) {
            float t0 = i / (float) segments;
            float t1 = (i + 1) / (float) segments;
            float k = (t0 + t1) * 0.5F;
            float r = 0.92F + 0.08F * k;
            float g = 0.02F;
            float b = 0.04F;
            tracerSegment(pose, vertexConsumer, delta.scale(t0), delta.scale(t1),
                    r, g, b, alpha * 0.95F, dir);
        }
        // 血刺：全红，沿主轨交替向侧/上方向斜后方伸出
        for (int i = 2; i < segments - 1; i += 2) {
            float t = i / (float) segments;
            Vec3 base = delta.scale(t);
            boolean useSide = (i & 2) == 0;
            Vec3 axis = useSide ? side : up2;
            float sign = (i & 4) == 0 ? 1.0F : -1.0F;
            float len = (0.11F + 0.07F * ((i * 7) % 5) / 4.0F) * (1.0F - t * 0.55F);
            Vec3 tip = base.add(axis.scale(sign * len)).add(dir.scale(-len * 0.65D));
            tracerSegment(pose, vertexConsumer, base, tip, 0.98F, 0.05F, 0.08F, alpha, dir);
        }
    }

    private static void tracerSegment(PoseStack.Pose pose, VertexConsumer vertexConsumer,
            Vec3 from, Vec3 to, float r, float g, float b, float alpha, Vec3 normal) {
        float nx = (float) normal.x;
        float ny = (float) normal.y;
        float nz = (float) normal.z;
        vertexConsumer.addVertex(pose, (float) from.x, (float) from.y, (float) from.z)
                .setColor(r, g, b, alpha)
                .setNormal(pose, nx, ny, nz);
        vertexConsumer.addVertex(pose, (float) to.x, (float) to.y, (float) to.z)
                .setColor(r, g, b, alpha)
                .setNormal(pose, nx, ny, nz);
    }

    private static void line(PoseStack.Pose pose, VertexConsumer vertexConsumer, Vec3 delta,
            float r, float g, float b, float alpha) {
        Vec3 normal = delta.normalize();
        vertexConsumer.addVertex(pose, 0F, 0F, 0F)
                .setColor(r, g, b, alpha)
                .setNormal(pose, (float) normal.x, (float) normal.y, (float) normal.z);
        vertexConsumer.addVertex(pose, (float) delta.x, (float) delta.y, (float) delta.z)
                .setColor(r, g, b, alpha)
                .setNormal(pose, (float) normal.x, (float) normal.y, (float) normal.z);
    }
}
