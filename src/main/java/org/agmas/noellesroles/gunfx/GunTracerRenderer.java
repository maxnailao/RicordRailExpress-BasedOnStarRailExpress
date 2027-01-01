package org.agmas.noellesroles.gunfx;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.util.JianshouzheSkinHandler;
import io.wifi.starrailexpress.util.ShengxuanSkinHandler;
import io.wifi.starrailexpress.util.XueyujihaiSkinHandler;
import net.fabricmc.fabric.api.client.model.loading.v1.FabricBakedModelManager;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.client.SnowHunterCamouflageManager;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.OptionalDouble;

/**
 * 枪械射击轨迹渲染：
 * <ul>
 *   <li>普通枪械：默认黄色或按枪皮切换（圣宣黑白交替 / 坚守者咆哮青线 / 血狱棘骸 3D 荆棘）；</li>
 *   <li>狙击枪：专属高能超音速弹道（炙白核心弹头拉丝 + 渐散音爆雾气尾流 + 枪口双环冲击波 + 命中墙面焦黑弹孔/余烬与玻璃蛛网裂纹）。</li>
 * </ul>
 */
public final class GunTracerRenderer {
    private static final int LIFE_TICKS = 8;
    private static final int SNIPER_LIFE_TICKS = 24;
    private static final int IMPACT_LIFE_TICKS = 140;
    private static final int MAX_IMPACT_DECALS = 48;

    private static final List<Tracer> TRACERS = new ArrayList<>();
    private static final List<ImpactDecal> IMPACT_DECALS = new ArrayList<>();

    private static final int STYLE_NORMAL = 0;
    private static final int STYLE_BLACK_WHITE = 1;
    private static final int STYLE_ROAR = 2;
    /** 血狱棘骸（传承枪皮）：三段荆棘模型沿弹道排列，全红。 */
    private static final int STYLE_THORN = 3;
    /** 狙击枪专属超音速光学弹道。 */
    private static final int STYLE_SNIPER = 4;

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

    private record Tracer(Vec3 from, Vec3 to, long startGameTime, long expireGameTime, int style,
            boolean taczPhysical, long seed) {
    }

    private record ImpactDecal(Vec3 pos, Direction face, boolean glass, boolean snow, long startGameTime, long expireGameTime, long seed) {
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
        Vec3 upRef = Math.abs(view.y) > 0.98D ? new Vec3(1.0D, 0.0D, 0.0D) : new Vec3(0.0D, 1.0D, 0.0D);
        Vec3 side = view.cross(upRef).normalize();

        Vec3 up = side.cross(view).normalize();
        boolean proneSniper = shooter instanceof Player p && SnowHunterCamouflageManager.isInSniperStance(p);
        boolean isFirstPersonSelf = shooter == client.player && client.options.getCameraType().isFirstPerson();
        boolean scopedFirstPerson = isFirstPersonSelf && shooter instanceof Player p
                && (io.wifi.starrailexpress.client.gui.ScopeOverlayRenderer.isInScopeView()
                        || io.wifi.starrailexpress.compat.tacz.TaczXm20Compat.isAimingTaczXm20(p));

        Vec3 from;
        if (scopedFirstPerson) {
            // 第一人称开镜：从镜下正中膛线略前方射出，确保镜内能看到金白弹头顺准星笔直贯入远方目标
            from = eye.add(view.scale(1.18D)).add(up.scale(-0.075D));
        } else if (proneSniper) {
            from = eye.add(view.scale(0.88D)).add(side.scale(0.14D)).add(0.0D, -0.02D, 0.0D);
        } else {
            from = eye.add(view.scale(0.68D)).add(side.scale(0.13D)).add(0.0D, -0.15D, 0.0D);
        }
        if (shooter instanceof Player p && p.getMainHandItem().is(TMMItems.XM_20) && !isFirstPersonSelf) {
            Vec3 exactMuzzle = io.wifi.starrailexpress.client.render.SniperLaserDotRenderer.getXm20MuzzlePos(p);
            if (exactMuzzle != null) {
                from = exactMuzzle;
            }
        }

        if (packet.smoke()) {
            io.wifi.starrailexpress.content.item.SniperRifleItem.spawnSmokeTrail(client.level, from, to);
        }

        int style = STYLE_NORMAL;
        boolean taczPhysical = false;
        if (shooter instanceof Player p) {
            ItemStack held = p.getMainHandItem();
            if (ShengxuanSkinHandler.hasShengxuanSkinEquipped(p, held)) {
                style = STYLE_BLACK_WHITE;
            } else if (JianshouzheSkinHandler.hasJianshouzheSkinEquipped(p, held)) {
                style = STYLE_ROAR;
            } else if (XueyujihaiSkinHandler.hasSkinEquipped(p, held)) {
                style = STYLE_THORN;
            } else if (io.wifi.starrailexpress.content.item.SniperRifleItem.isSniperRifle(held)
                    || io.wifi.starrailexpress.compat.tacz.TaczXm20Compat.isTaczXm20(held)) {
                style = STYLE_SNIPER;
                taczPhysical = io.wifi.starrailexpress.compat.tacz.TaczXm20Compat.isTaczXm20(held);
            }
        }

        long now = client.level.getGameTime();
        int life = style == STYLE_SNIPER ? SNIPER_LIFE_TICKS : LIFE_TICKS;
        long seed = Double.doubleToLongBits(to.x) * 31L
                ^ Double.doubleToLongBits(to.y) * 131L
                ^ Double.doubleToLongBits(to.z) * 1009L
                ^ now * 17L;
        TRACERS.add(new Tracer(from, to, now, now + life, style, taczPhysical, seed));
        // 材质专属 3D 表面弹痕与碎片特效由 SniperImpactFxRenderer 统一接管，此处不再重复叠加通用弹孔
    }

    private static void trySpawnImpactDecal(Level level, Entity shooter, Vec3 to, Vec3 viewDir, long now) {
        Vec3 probeStart = to.subtract(viewDir.scale(0.35D));
        Vec3 probeEnd = to.add(viewDir.scale(0.35D));
        BlockHitResult hit = level.clip(new ClipContext(
                probeStart, probeEnd, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, shooter));
        if (hit.getType() != HitResult.Type.BLOCK) {
            return;
        }
        if (GunTracers.isBarrierBlock(level, hit.getBlockPos())) {
            return;
        }
        BlockState state = level.getBlockState(hit.getBlockPos());
        if (state.isAir()) {
            return;
        }
        Direction face = hit.getDirection();
        Vec3 normal = new Vec3(face.getStepX(), face.getStepY(), face.getStepZ());
        Vec3 decalPos = hit.getLocation().add(normal.scale(0.009D));
        boolean glass = GunTracers.isGlassLike(state);
        boolean snow = !glass && GunTracers.isSnowLike(state);
        long seed = Double.doubleToLongBits(decalPos.x) * 31L
                ^ Double.doubleToLongBits(decalPos.y) * 131L
                ^ Double.doubleToLongBits(decalPos.z) * 1009L;

        if (IMPACT_DECALS.size() >= MAX_IMPACT_DECALS) {
            IMPACT_DECALS.removeFirst();
        }
        IMPACT_DECALS.add(new ImpactDecal(decalPos, face, glass, snow, now, now + IMPACT_LIFE_TICKS, seed));
    }

    public static void render(WorldRenderContext context) {
        if (TRACERS.isEmpty() && IMPACT_DECALS.isEmpty()) {
            return;
        }
        Minecraft client = Minecraft.getInstance();
        if (client.level == null) {
            TRACERS.clear();
            IMPACT_DECALS.clear();
            return;
        }
        long now = client.level.getGameTime();
        float partialTick = client.getTimer().getGameTimeDeltaPartialTick(true);
        Vec3 cameraPos = context.camera().getPosition();
        PoseStack matrices = context.matrixStack();

        List<Tracer> sniperTracers = null;
        VertexConsumer lineConsumer = null;

        for (Iterator<Tracer> it = TRACERS.iterator(); it.hasNext();) {
            Tracer tracer = it.next();
            long left = tracer.expireGameTime() - now;
            if (left <= 0) {
                it.remove();
                continue;
            }
            if (tracer.style() == STYLE_SNIPER) {
                if (sniperTracers == null) {
                    sniperTracers = new ArrayList<>();
                }
                sniperTracers.add(tracer);
                continue;
            }
            if (lineConsumer == null) {
                lineConsumer = context.consumers().getBuffer(THICK_LINES);
            }
            float alpha = 0.15F + 0.55F * left / LIFE_TICKS;
            matrices.pushPose();
            matrices.translate(tracer.from().x - cameraPos.x, tracer.from().y - cameraPos.y,
                    tracer.from().z - cameraPos.z);
            PoseStack.Pose pose = matrices.last();
            Vec3 delta = tracer.to().subtract(tracer.from());
            switch (tracer.style()) {
                case STYLE_BLACK_WHITE -> segmentedLine(pose, lineConsumer, delta, alpha, false);
                case STYLE_ROAR -> segmentedLine(pose, lineConsumer, delta, alpha, true);
                case STYLE_THORN -> {
                    thornModelTracer(matrices, context.consumers(), delta, alpha);
                    thornLine(pose, lineConsumer, delta, alpha);
                }
                default -> line(pose, lineConsumer, delta, 1.0F, 0.85F, 0.4F, alpha);
            }
            matrices.popPose();
        }

        // 渲染狙击枪体积感超音速弹道 & 命中墙面/玻璃弹痕
        if (sniperTracers != null && !sniperTracers.isEmpty()) {
            renderSniperVolumetricTracers(matrices, cameraPos, sniperTracers, now, partialTick);
        }
        if (!IMPACT_DECALS.isEmpty()) {
            renderImpactDecals(matrices, cameraPos, now, partialTick);
        }
    }

    /**
     * 狙击枪专属 3D 体积超音速弹道（零原版粒子，纯自定义 3D 几何特效，XM-20 与内置狙击枪共用）：
     * <ol>
     *   <li><b>正交 3D 炽白金矛头弹芯 + 熔金尾焰</b>：双正交立体光片 + 朝向相机辉光带，任意视角（含开镜直视）均锐利立体；</li>
     *   <li><b>双螺旋极地音爆尾涡</b>：两条反向缠绕的 3D 螺旋银金凝结尾涡随弹丸掠过展开并缓缓消散；</li>
     *   <li><b>沿程扩散马赫音爆环</b>：弹头穿过瞬间依次弹开的 3D 空心音爆环（枪口 2 环 + 沿程节点环）；</li>
     *   <li><b>狙击枪口制退器侧向焰流</b>：开火瞬间主焰锥 + 左右 65° 侧向制退器金橘喷焰；</li>
     *   <li><b>着弹瞬间 3D 星爆 + 14 道自定义立体流光火星</b>：着弹后沿反射锥飞散的炽热长条金火星。</li>
     * </ol>
     */
    private static void renderSniperVolumetricTracers(PoseStack poseStack, Vec3 cameraPos,
            List<Tracer> tracers, long now, float partialTick) {
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(
                GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        BufferBuilder builder = Tesselator.getInstance()
                .begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        boolean hasGeometry = false;
        Matrix4f worldMat = poseStack.last().pose();

        for (Tracer tracer : tracers) {
            float life = Math.max(1.0F, (float) (tracer.expireGameTime() - tracer.startGameTime()));
            float age = Mth.clamp((now - tracer.startGameTime()) + partialTick, 0.0F, life);
            float t = age / life; // 0 -> 1

            Vec3 p0 = tracer.from().subtract(cameraPos);
            Vec3 p1 = tracer.to().subtract(cameraPos);
            Vec3 seg = p1.subtract(p0);
            double len = seg.length();
            if (len < 0.12D) {
                continue;
            }
            Vec3 dir = seg.scale(1.0D / len);
            Vec3 upRef = Math.abs(dir.y) > 0.96D ? new Vec3(1.0D, 0.0D, 0.0D) : new Vec3(0.0D, 1.0D, 0.0D);
            Vec3 u = dir.cross(upRef).normalize();
            Vec3 v = dir.cross(u).normalize();

            // 物理 XM-20 (16 格/tick) 严格按弹速推进；内置即时狙击在 0.85 tick 内疾速贯通全段
            float travelTicks = tracer.taczPhysical()
                    ? Mth.clamp((float) (len / 16.0D), 0.70F, 7.5F)
                    : 0.85F;
            float headFrac = Mth.clamp(age / travelTicks, 0.06F, 1.0F);
            Vec3 currentHead = p0.add(seg.scale(headFrac));

            // ===== 1. 极地冰银-暖金电离气痕主通道（24 tick 平滑渐散） =====
            float wakeFade = (1.0F - t) * (1.0F - t);
            float wakeWidth = Mth.lerp(t, 0.018F, 0.070F);
            addTracerRibbon(builder, worldMat, p0, currentHead, wakeWidth,
                    0.82F, 0.92F, 1.00F, 0.08F * wakeFade, 0.22F * wakeFade);
            addTracerRibbon(builder, worldMat, p0, currentHead, wakeWidth * 0.42F,
                    1.00F, 0.86F, 0.56F, 0.12F * wakeFade, 0.30F * wakeFade);

            // ===== 2. 高能 3D 炽白金矛头弹芯 + 熔金拖尾 =====
            float boltDuration = travelTicks + 5.2F;
            if (age < boltDuration) {
                float boltAge = age / boltDuration;
                float boltFade = (1.0F - boltAge) * (1.0F - boltAge);
                float tailFrac = Mth.clamp((age - 0.30F) / (travelTicks + 3.2F), 0.0F, 0.95F);
                if (headFrac > tailFrac + 0.008F) {
                    Vec3 cStart = p0.add(seg.scale(tailFrac));
                    Vec3 cEnd = currentHead;

                    // 相机朝向炽橘外光晕
                    addTracerRibbon(builder, worldMat, cStart, cEnd, 0.056F * (0.55F + 0.45F * boltFade),
                            1.00F, 0.52F, 0.08F, 0.06F * boltFade, 0.62F * boltFade);
                    // 双正交 3D 熔金弹体（即使在瞄准镜内沿弹道轴线直视也能看到立体光柱）
                    addCrossedBeam(builder, worldMat, cStart, cEnd, u, v, 0.026F * (0.65F + 0.35F * boltFade),
                            1.00F, 0.80F, 0.22F, 0.14F * boltFade, 0.92F * boltFade);
                    // 内核炽白穿甲弹芯
                    addCrossedBeam(builder, worldMat, cStart, cEnd, u, v, 0.011F,
                            1.00F, 0.98F, 0.88F, 0.28F * boltFade, 1.00F * boltFade);

                    // 弹头尖端立体亮星矛尖
                    if (headFrac < 0.995F) {
                        double tipLen = Math.min(1.6D, len * 0.25D);
                        Vec3 tipBack = cEnd.subtract(dir.scale(tipLen));
                        addCrossedBeam(builder, worldMat, tipBack, cEnd, u, v, 0.042F,
                                1.00F, 0.95F, 0.72F, 0.0F, 0.98F);
                    }
                }
            }

            // ===== 3. 双螺旋 3D 超音速空气凝结尾涡 =====
            if (len > 1.8D && t < 0.92F) {
                float helixFade = (1.0F - t / 0.92F);
                helixFade = helixFade * helixFade;
                double helixEndDist = headFrac * len;
                double helixStartDist = Math.min(0.65D, helixEndDist);
                double helixLen = helixEndDist - helixStartDist;
                if (helixLen > 0.6D) {
                    int steps = Mth.clamp((int) (helixLen * 1.45D), 14, 72);
                    double ds = helixLen / steps;
                    float baseRadius = Mth.lerp(t, 0.032F, 0.175F);
                    float spinOffset = age * 0.42F;
                    float ribbonHalfW = Mth.lerp(t, 0.013F, 0.026F);

                    for (int strand = 0; strand < 2; strand++) {
                        float phaseBase = strand * Mth.PI + spinOffset;
                        Vec3 prevPt = null;
                        float prevAlpha = 0.0F;
                        for (int s = 0; s <= steps; s++) {
                            double dist = helixStartDist + s * ds;
                            float frac = (float) (s / (double) steps);
                            // 首尾渐细收敛，中段饱满螺旋
                            float envelope = Mth.sin(frac * Mth.PI);
                            float rLocal = baseRadius * (0.35F + 0.65F * envelope);
                            float theta = (float) (dist * 0.68D) + phaseBase;
                            Vec3 pt = p0.add(dir.scale(dist))
                                    .add(u.scale(Mth.cos(theta) * rLocal))
                                    .add(v.scale(Mth.sin(theta) * rLocal));
                            float ptAlpha = helixFade * envelope * (strand == 0 ? 0.56F : 0.42F);
                            if (prevPt != null && (prevAlpha > 0.01F || ptAlpha > 0.01F)) {
                                // 第一股暖金白，第二股冷极地冰青白，形成超帅的雪原狙击冷暖双螺旋
                                float cr = strand == 0 ? 1.00F : 0.72F;
                                float cg = strand == 0 ? 0.88F : 0.94F;
                                float cb = strand == 0 ? 0.52F : 1.00F;
                                addTracerRibbon(builder, worldMat, prevPt, pt, ribbonHalfW,
                                        cr, cg, cb, prevAlpha, ptAlpha);
                            }
                            prevPt = pt;
                            prevAlpha = ptAlpha;
                        }
                    }
                }
            }

            // ===== 4. 沿程扩散 3D 马赫音爆环 =====
            double[] ringDists = computeMachRingDistances(len);
            for (int ri = 0; ri < ringDists.length; ri++) {
                double rDist = ringDists[ri];
                if (rDist <= 0.0D || rDist >= len - 0.3D) {
                    continue;
                }
                float passTick = (float) (rDist / len) * travelTicks;
                float ringAge = age - passTick;
                float ringLife = (ri == 0) ? 7.5F : 10.5F;
                if (ringAge > 0.0F && ringAge < ringLife) {
                    float rt = ringAge / ringLife;
                    float ease = 1.0F - (1.0F - rt) * (1.0F - rt);
                    float ringRadius = (ri == 0)
                            ? Mth.lerp(ease, 0.045F, 0.34F)
                            : Mth.lerp(ease, 0.040F, 0.42F);
                    float ringThick = Mth.lerp(rt, 0.036F, 0.014F);
                    float ringAlpha = (1.0F - rt) * (1.0F - rt) * (ri == 0 ? 0.85F : 0.68F);
                    Vec3 ringCenter = p0.add(dir.scale(rDist));
                    // 内圈金白音爆锋面 + 外圈淡冰蓝凝结雾环
                    addSonicRing(builder, worldMat, ringCenter, dir, ringRadius, ringThick,
                            1.00F, 0.90F, 0.58F, ringAlpha);
                    addSonicRing(builder, worldMat, ringCenter, dir, ringRadius * 1.18F, ringThick * 0.65F,
                            0.68F, 0.92F, 1.00F, ringAlpha * 0.45F);
                }
            }

            // ===== 5. 枪口制退器高能焰流（主向前焰锥 + 左右 65° 侧向泄压焰喷口） =====
            if (age < 2.8F && len > 0.9D) {
                float ft = age / 2.8F;
                float fAlpha = (1.0F - ft) * (1.0F - ft);
                Vec3 muzzle = p0.add(dir.scale(0.06D));
                double fwdLen = Math.min(0.95D, len * 0.35D);
                addCrossedBeam(builder, worldMat, muzzle, muzzle.add(dir.scale(fwdLen)), u, v,
                        0.085F * (1.0F - 0.30F * ft), 1.00F, 0.68F, 0.16F, 0.85F * fAlpha, 0.04F);
                addCrossedBeam(builder, worldMat, muzzle, muzzle.add(dir.scale(fwdLen * 0.55D)), u, v,
                        0.042F, 1.00F, 0.97F, 0.82F, 1.00F * fAlpha, 0.12F * fAlpha);

                // 左右双侧制退器泄压火舌（高口径反器材狙击步枪标志性侧焰）
                Vec3 jetLeft = dir.scale(0.42D).add(u.scale(0.91D)).normalize();
                Vec3 jetRight = dir.scale(0.42D).add(u.scale(-0.91D)).normalize();
                double jetLen = 0.48D * (0.65D + 0.35D * (1.0F - ft));
                addTracerRibbon(builder, worldMat, muzzle, muzzle.add(jetLeft.scale(jetLen)),
                        0.052F * (1.0F - 0.25F * ft), 1.00F, 0.74F, 0.22F, 0.86F * fAlpha, 0.02F);
                addTracerRibbon(builder, worldMat, muzzle, muzzle.add(jetRight.scale(jetLen)),
                        0.052F * (1.0F - 0.25F * ft), 1.00F, 0.74F, 0.22F, 0.86F * fAlpha, 0.02F);
            }

            // ===== 6. 弹头到达终点的紧凑 3D 动能交汇闪光（具体材质碎片/雪雾/金属跳弹由 SniperImpactFxRenderer 独立渲染） =====
            float impactAge = age - travelTicks;
            if (impactAge >= 0.0F && impactAge < 3.5F) {
                float st = impactAge / 3.5F;
                float sAlpha = (1.0F - st) * (1.0F - st) * 0.72F;
                float starLen = Mth.lerp(st, 0.16F, 0.40F);
                float starW = 0.024F * (1.0F - 0.4F * st);
                addTracerRibbon(builder, worldMat, p1, p1.add(u.scale(starLen)), starW, 1.00F, 0.94F, 0.72F, sAlpha, 0.0F);
                addTracerRibbon(builder, worldMat, p1, p1.subtract(u.scale(starLen)), starW, 1.00F, 0.94F, 0.72F, sAlpha, 0.0F);
                addTracerRibbon(builder, worldMat, p1, p1.add(v.scale(starLen)), starW, 1.00F, 0.94F, 0.72F, sAlpha, 0.0F);
                addTracerRibbon(builder, worldMat, p1, p1.subtract(v.scale(starLen)), starW, 1.00F, 0.94F, 0.72F, sAlpha, 0.0F);
            }

            hasGeometry = true;
        }

        if (hasGeometry) {
            BufferUploader.drawWithShader(builder.buildOrThrow());
        } else {
            var mesh = builder.build();
            if (mesh != null) {
                mesh.close();
            }
        }

        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    /** 计算沿弹道放置的马赫音爆环距离列表（枪口近端 + 沿程节点，最多 6 环）。 */
    private static double[] computeMachRingDistances(double len) {
        if (len < 1.8D) {
            return new double[0];
        }
        int count = Math.min(6, Math.max(1, (int) (len / 13.0D) + 2));
        double[] res = new double[count];
        res[0] = Math.min(1.35D, len * 0.22D);
        if (count >= 2) {
            res[1] = Math.min(3.6D, len * 0.42D);
        }
        for (int i = 2; i < count; i++) {
            float frac = (float) i / (float) count;
            res[i] = Mth.lerp(frac, 5.5D, len - 2.2D);
        }
        return res;
    }

    /** 双正交平面构成的 3D 立体光束（从任意角度包括直视枪口/开镜轴线都能看清体积感）。 */
    private static void addCrossedBeam(BufferBuilder builder, Matrix4f mat, Vec3 p0, Vec3 p1,
            Vec3 u, Vec3 v, float halfWidth, float r, float g, float b, float alphaStart, float alphaEnd) {
        addOrientedQuad(builder, mat, p0, p1, u.scale(halfWidth), r, g, b, alphaStart, alphaEnd);
        addOrientedQuad(builder, mat, p0, p1, v.scale(halfWidth), r, g, b, alphaStart, alphaEnd);
    }

    private static void addOrientedQuad(BufferBuilder builder, Matrix4f mat, Vec3 p0, Vec3 p1,
            Vec3 side, float r, float g, float b, float alphaStart, float alphaEnd) {
        Vec3 a0 = p0.subtract(side);
        Vec3 a1 = p0.add(side);
        Vec3 b0 = p1.subtract(side);
        Vec3 b1 = p1.add(side);

        builder.addVertex(mat, (float) a0.x, (float) a0.y, (float) a0.z).setColor(r, g, b, alphaStart);
        builder.addVertex(mat, (float) a1.x, (float) a1.y, (float) a1.z).setColor(r, g, b, alphaStart);
        builder.addVertex(mat, (float) b1.x, (float) b1.y, (float) b1.z).setColor(r, g, b, alphaEnd);

        builder.addVertex(mat, (float) a0.x, (float) a0.y, (float) a0.z).setColor(r, g, b, alphaStart);
        builder.addVertex(mat, (float) b1.x, (float) b1.y, (float) b1.z).setColor(r, g, b, alphaEnd);
        builder.addVertex(mat, (float) b0.x, (float) b0.y, (float) b0.z).setColor(r, g, b, alphaEnd);
    }

    /**
     * 渲染狙击枪命中墙面（焦黑弹孔 + 渐冷红热余烬）与玻璃（蛛网辐射裂纹 + 撞击白霜中心）的 3D 表面贴花。
     */
    private static void renderImpactDecals(PoseStack poseStack, Vec3 cameraPos, long now, float partialTick) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        BufferBuilder builder = Tesselator.getInstance()
                .begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        boolean hasGeometry = false;
        Matrix4f worldMat = poseStack.last().pose();

        for (Iterator<ImpactDecal> it = IMPACT_DECALS.iterator(); it.hasNext();) {
            ImpactDecal decal = it.next();
            if (decal.expireGameTime() <= now) {
                it.remove();
                continue;
            }
            float age = Math.max(0.0F, (now - decal.startGameTime()) + partialTick);
            float remaining = Math.max(0.0F, (decal.expireGameTime() - now) - partialTick);
            float fade = remaining < 30.0F ? Mth.clamp(remaining / 30.0F, 0.0F, 1.0F) : 1.0F;

            Vec3 center = decal.pos().subtract(cameraPos);
            Vec3 normal = new Vec3(decal.face().getStepX(), decal.face().getStepY(), decal.face().getStepZ());
            Vec3 tangent = Math.abs(normal.y) > 0.9D
                    ? new Vec3(1.0D, 0.0D, 0.0D)
                    : new Vec3(0.0D, 1.0D, 0.0D).cross(normal).normalize();
            Vec3 bitangent = normal.cross(tangent).normalize();

            if (decal.glass()) {
                // 玻璃蛛网裂纹：中心磨砂碎点 + 8 条锯齿放射裂纹 + 2 圈同心应力裂环
                addSurfaceDisc(builder, worldMat, center, tangent, bitangent, 0.048F, 10,
                        0.92F, 0.98F, 1.0F, 0.88F * fade, 0.20F * fade);

                int rays = 8;
                long hash = decal.seed();
                for (int i = 0; i < rays; i++) {
                    hash = hash * 6364136223846793005L + 1442695040888963407L;
                    float jitter = (((hash >>> 16) & 0xFF) / 255.0F - 0.5F) * 0.36F;
                    float lenRand = 0.14F + (((hash >>> 24) & 0xFF) / 255.0F) * 0.14F;
                    float angle = (float) (i * (Math.PI * 2.0D / rays)) + jitter;
                    float midAngle = angle + jitter * 0.45F;

                    Vec3 mid = offsetOnPlane(center, tangent, bitangent,
                            Mth.cos(midAngle) * lenRand * 0.52F, Mth.sin(midAngle) * lenRand * 0.52F);
                    Vec3 tip = offsetOnPlane(center, tangent, bitangent,
                            Mth.cos(angle) * lenRand, Mth.sin(angle) * lenRand);

                    addSurfaceCrackSegment(builder, worldMat, center, mid, normal, 0.0085F,
                            0.94F, 0.99F, 1.0F, 0.82F * fade, 0.58F * fade);
                    addSurfaceCrackSegment(builder, worldMat, mid, tip, normal, 0.0055F,
                            0.85F, 0.96F, 1.0F, 0.56F * fade, 0.05F * fade);
                }
                // 两道不完整同心裂环
                addSurfaceCrackRing(builder, worldMat, center, tangent, bitangent, normal,
                        0.085F, 0.0055F, 10, 0.88F, 0.97F, 1.0F, 0.58F * fade);
                addSurfaceCrackRing(builder, worldMat, center, tangent, bitangent, normal,
                        0.150F, 0.0040F, 12, 0.82F, 0.95F, 1.0F, 0.36F * fade);

                // 命中瞬间前 5 tick 冰白星闪
                if (age < 5.0F) {
                    float flash = 1.0F - age / 5.0F;
                    addSurfaceDisc(builder, worldMat, center.add(normal.scale(0.004D)), tangent, bitangent,
                            0.18F * (0.4F + 0.6F * flash), 12,
                            0.88F, 0.98F, 1.0F, 0.85F * flash, 0.0F);
                }
            } else if (decal.snow()) {
                // 雪地弹坑：柔和淡冰蓝凹坑阴影 + 外圈翻起白雪环
                addSurfaceDisc(builder, worldMat, center, tangent, bitangent, 0.135F, 12,
                        0.72F, 0.82F, 0.92F, 0.45F * fade, 0.0F);
                addSurfaceDisc(builder, worldMat, center.add(normal.scale(0.002D)), tangent, bitangent, 0.055F, 10,
                        0.48F, 0.60F, 0.74F, 0.65F * fade, 0.18F * fade);
            } else {
                // 墙面弹孔：外层烟熏焦晕 + 内层深黑弹坑
                addSurfaceDisc(builder, worldMat, center, tangent, bitangent, 0.115F, 12,
                        0.06F, 0.06F, 0.07F, 0.58F * fade, 0.0F);
                addSurfaceDisc(builder, worldMat, center.add(normal.scale(0.002D)), tangent, bitangent, 0.042F, 10,
                        0.02F, 0.02F, 0.02F, 0.92F * fade, 0.55F * fade);

                // 命中后前 10 tick 炽热橙白余烬冷却与冲击闪光
                if (age < 10.0F) {
                    float ember = 1.0F - age / 10.0F;
                    addSurfaceDisc(builder, worldMat, center.add(normal.scale(0.004D)), tangent, bitangent,
                            0.036F + 0.045F * ember, 10,
                            1.0F, 0.58F + 0.35F * ember, 0.18F * ember, 0.92F * ember, 0.0F);
                }
            }
            hasGeometry = true;
        }

        if (hasGeometry) {
            BufferUploader.drawWithShader(builder.buildOrThrow());
        } else {
            var mesh = builder.build();
            if (mesh != null) {
                mesh.close();
            }
        }

        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    private static Vec3 offsetOnPlane(Vec3 origin, Vec3 u, Vec3 v, float du, float dv) {
        return origin.add(u.scale(du)).add(v.scale(dv));
    }

    private static void addSurfaceDisc(BufferBuilder builder, Matrix4f mat, Vec3 center, Vec3 u, Vec3 v,
            float radius, int segments, float r, float g, float b, float centerAlpha, float edgeAlpha) {
        float step = (float) (Math.PI * 2.0D / segments);
        for (int i = 0; i < segments; i++) {
            float a0 = i * step;
            float a1 = (i + 1) * step;
            Vec3 p0 = offsetOnPlane(center, u, v, Mth.cos(a0) * radius, Mth.sin(a0) * radius);
            Vec3 p1 = offsetOnPlane(center, u, v, Mth.cos(a1) * radius, Mth.sin(a1) * radius);
            builder.addVertex(mat, (float) center.x, (float) center.y, (float) center.z).setColor(r, g, b, centerAlpha);
            builder.addVertex(mat, (float) p0.x, (float) p0.y, (float) p0.z).setColor(r, g, b, edgeAlpha);
            builder.addVertex(mat, (float) p1.x, (float) p1.y, (float) p1.z).setColor(r, g, b, edgeAlpha);
        }
    }

    private static void addSurfaceCrackSegment(BufferBuilder builder, Matrix4f mat, Vec3 a, Vec3 b, Vec3 normal,
            float halfWidth, float r, float g, float bl, float alphaA, float alphaB) {
        Vec3 seg = b.subtract(a);
        if (seg.lengthSqr() < 1.0E-7D) {
            return;
        }
        Vec3 perp = seg.cross(normal);
        if (perp.lengthSqr() < 1.0E-7D) {
            return;
        }
        perp = perp.normalize().scale(halfWidth);

        Vec3 a0 = a.subtract(perp);
        Vec3 a1 = a.add(perp);
        Vec3 b0 = b.subtract(perp);
        Vec3 b1 = b.add(perp);

        builder.addVertex(mat, (float) a0.x, (float) a0.y, (float) a0.z).setColor(r, g, bl, alphaA);
        builder.addVertex(mat, (float) a1.x, (float) a1.y, (float) a1.z).setColor(r, g, bl, alphaA);
        builder.addVertex(mat, (float) b1.x, (float) b1.y, (float) b1.z).setColor(r, g, bl, alphaB);

        builder.addVertex(mat, (float) a0.x, (float) a0.y, (float) a0.z).setColor(r, g, bl, alphaA);
        builder.addVertex(mat, (float) b1.x, (float) b1.y, (float) b1.z).setColor(r, g, bl, alphaB);
        builder.addVertex(mat, (float) b0.x, (float) b0.y, (float) b0.z).setColor(r, g, bl, alphaB);
    }

    private static void addSurfaceCrackRing(BufferBuilder builder, Matrix4f mat, Vec3 center, Vec3 u, Vec3 v,
            Vec3 normal, float radius, float halfWidth, int segments, float r, float g, float b, float alpha) {
        float step = (float) (Math.PI * 2.0D / segments);
        for (int i = 0; i < segments; i++) {
            if (i % 3 == 2) {
                continue; // 留出自然断裂缺口
            }
            float a0 = i * step;
            float a1 = (i + 1) * step;
            Vec3 p0 = offsetOnPlane(center, u, v, Mth.cos(a0) * radius, Mth.sin(a0) * radius);
            Vec3 p1 = offsetOnPlane(center, u, v, Mth.cos(a1) * radius, Mth.sin(a1) * radius);
            addSurfaceCrackSegment(builder, mat, p0, p1, normal, halfWidth, r, g, b, alpha, alpha);
        }
    }

    private static void addTracerRibbon(BufferBuilder builder, Matrix4f mat, Vec3 p0, Vec3 p1,
            float halfWidth, float r, float g, float b, float alphaStart, float alphaEnd) {
        Vec3 seg = p1.subtract(p0);
        if (seg.lengthSqr() < 1.0E-6D) {
            return;
        }
        Vec3 mid = p0.add(p1).scale(0.5D);
        Vec3 side = seg.cross(mid);
        if (side.lengthSqr() < 1.0E-8D) {
            side = seg.cross(new Vec3(0.0D, 1.0D, 0.0D));
            if (side.lengthSqr() < 1.0E-8D) {
                side = seg.cross(new Vec3(1.0D, 0.0D, 0.0D));
            }
        }
        side = side.normalize().scale(halfWidth);

        Vec3 a0 = p0.subtract(side);
        Vec3 a1 = p0.add(side);
        Vec3 b0 = p1.subtract(side);
        Vec3 b1 = p1.add(side);

        builder.addVertex(mat, (float) a0.x, (float) a0.y, (float) a0.z).setColor(r, g, b, alphaStart);
        builder.addVertex(mat, (float) a1.x, (float) a1.y, (float) a1.z).setColor(r, g, b, alphaStart);
        builder.addVertex(mat, (float) b1.x, (float) b1.y, (float) b1.z).setColor(r, g, b, alphaEnd);

        builder.addVertex(mat, (float) a0.x, (float) a0.y, (float) a0.z).setColor(r, g, b, alphaStart);
        builder.addVertex(mat, (float) b1.x, (float) b1.y, (float) b1.z).setColor(r, g, b, alphaEnd);
        builder.addVertex(mat, (float) b0.x, (float) b0.y, (float) b0.z).setColor(r, g, b, alphaEnd);
    }

    /** 垂直于弹道轴向的空心音爆扩散环。 */
    private static void addSonicRing(BufferBuilder builder, Matrix4f mat, Vec3 center, Vec3 axis,
            float radius, float thickness, float r, float g, float b, float alpha) {
        Vec3 upRef = Math.abs(axis.y) > 0.95D ? new Vec3(1.0D, 0.0D, 0.0D) : new Vec3(0.0D, 1.0D, 0.0D);
        Vec3 u = axis.cross(upRef).normalize();
        Vec3 v = axis.cross(u).normalize();
        int segments = 16;
        float innerR = Math.max(0.005F, radius - thickness);
        float outerR = radius + thickness;
        float step = (float) (Math.PI * 2.0D / segments);

        for (int i = 0; i < segments; i++) {
            float a0 = i * step;
            float a1 = (i + 1) * step;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);

            Vec3 in0 = offsetOnPlane(center, u, v, c0 * innerR, s0 * innerR);
            Vec3 out0 = offsetOnPlane(center, u, v, c0 * outerR, s0 * outerR);
            Vec3 in1 = offsetOnPlane(center, u, v, c1 * innerR, s1 * innerR);
            Vec3 out1 = offsetOnPlane(center, u, v, c1 * outerR, s1 * outerR);

            builder.addVertex(mat, (float) in0.x, (float) in0.y, (float) in0.z).setColor(r, g, b, 0.0F);
            builder.addVertex(mat, (float) out0.x, (float) out0.y, (float) out0.z).setColor(r, g, b, alpha);
            builder.addVertex(mat, (float) out1.x, (float) out1.y, (float) out1.z).setColor(r, g, b, alpha);

            builder.addVertex(mat, (float) in0.x, (float) in0.y, (float) in0.z).setColor(r, g, b, 0.0F);
            builder.addVertex(mat, (float) out1.x, (float) out1.y, (float) out1.z).setColor(r, g, b, alpha);
            builder.addVertex(mat, (float) in1.x, (float) in1.y, (float) in1.z).setColor(r, g, b, 0.0F);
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
     */
    private static void thornLine(PoseStack.Pose pose, VertexConsumer vertexConsumer, Vec3 delta, float alpha) {
        Vec3 dir = delta.normalize();
        Vec3 up = Math.abs(dir.y) > 0.99D ? new Vec3(1.0D, 0.0D, 0.0D) : new Vec3(0.0D, 1.0D, 0.0D);
        Vec3 side = dir.cross(up).normalize();
        Vec3 up2 = side.cross(dir).normalize();

        final int segments = 16;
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
