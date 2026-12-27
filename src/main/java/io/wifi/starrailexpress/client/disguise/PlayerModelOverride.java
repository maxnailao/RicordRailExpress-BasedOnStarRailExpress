package io.wifi.starrailexpress.client.disguise;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import net.minecraft.client.renderer.entity.layers.Deadmau5EarsLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 人形玩家模型替换接口：在保留原版 {@code PlayerRenderer} 完整渲染链路的前提下，
 * 仅替换玩家本体的 {@link PlayerModel}、实体贴图与第一人称手臂。
 * <p>
 * 因为渲染实体仍然是 {@link AbstractClientPlayer} 且继续走 {@code PlayerRenderer}，
 * 所有持枪/双手步枪/球棒/蓄力动画、帽子、背饰、手铐、C4、武器皮肤、枪口特效、
 * 表情、坐姿与潜行均无需任何额外 Mixin 即可原生生效。
 */
@Environment(EnvType.CLIENT)
public interface PlayerModelOverride {

    List<PlayerModelOverride> REGISTRY = new CopyOnWriteArrayList<>();

    /**
     * 判断该玩家当前是否启用此人形模型替换。
     */
    boolean matches(AbstractClientPlayer player);

    /**
     * 返回替换玩家本体所用的 {@link PlayerModel}（建议缓存复用）。
     */
    PlayerModel<AbstractClientPlayer> getModel(AbstractClientPlayer player);

    /**
     * 返回该外观对应的实体贴图（替代玩家皮肤贴图）。
     */
    ResourceLocation getTexture(AbstractClientPlayer player);

    /**
     * 是否隐藏玩家皮肤的第二层外层部位（hat / jacket / sleeves / pants）及第三方 3D 皮肤外层。
     * <p>
     * 骷髅等 64×32 模型没有玩家皮肤外层；若不禁用，3D Skin Layers 等客户端模组在近处 LOD 距离内
     * 会继续按玩家皮肤网格渲染 4×12×4 的立体袖套/裤腿/外套并套用骷髅贴图，导致近处四肢变粗、胸口发实。
     */
    default boolean hideOuterPlayerLayers() {
        return true;
    }

    /**
     * 判断该 {@link RenderLayer} 在当前模型替换下是否应当跳过渲染。
     * 仅跳过玩家皮肤外层/披风/耳朵类图层，保留帽子、背饰、手持物品、手铐、C4 等全部功能与饰品层。
     */
    default boolean shouldSkipRenderLayer(AbstractClientPlayer player, @Nullable RenderLayer<?, ?> layer) {
        if (!hideOuterPlayerLayers() || layer == null) {
            return false;
        }
        if (layer instanceof CapeLayer || layer instanceof Deadmau5EarsLayer) {
            return true;
        }
        String className = layer.getClass().getName().toLowerCase(Locale.ROOT);
        return className.contains("skinlayer")
                || className.contains("bodylayerfeaturerenderer")
                || className.contains("headlayerfeaturerenderer");
    }

    /**
     * 渲染第一人称手臂；默认直接绘制对应模型的手臂骨骼，实现类可按需覆写以微调对齐偏移。
     */
    default void renderFirstPersonHand(AbstractClientPlayer player, boolean rightHand, PoseStack poseStack,
            MultiBufferSource bufferSource, int packedLight) {
        PlayerModel<AbstractClientPlayer> model = getModel(player);
        ModelPart arm = rightHand ? model.rightArm : model.leftArm;
        model.attackTime = 0.0F;
        model.crouching = false;
        model.riding = false;
        model.swimAmount = 0.0F;
        model.rightArmPose = HumanoidModel.ArmPose.EMPTY;
        model.leftArmPose = HumanoidModel.ArmPose.EMPTY;
        model.setupAnim(player, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
        arm.xRot = 0.0F;
        arm.yRot = 0.0F;
        arm.zRot = 0.0F;
        arm.render(poseStack, bufferSource.getBuffer(RenderType.entityCutoutNoCull(getTexture(player))),
                packedLight, OverlayTexture.NO_OVERLAY);
    }

    /** 注册一个玩家人形模型替换实现（幂等，重复注册自动忽略）。 */
    static void register(PlayerModelOverride override) {
        if (override != null && !REGISTRY.contains(override)) {
            REGISTRY.add(override);
        }
    }

    /** 解析该玩家当前命中的第一个人形模型替换；未命中返回 {@code null}。 */
    @Nullable
    static PlayerModelOverride resolve(AbstractClientPlayer player) {
        if (player == null || REGISTRY.isEmpty()) {
            return null;
        }
        for (PlayerModelOverride override : REGISTRY) {
            if (override.matches(player)) {
                return override;
            }
        }
        return null;
    }
}
