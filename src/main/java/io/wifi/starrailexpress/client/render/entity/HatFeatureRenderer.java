package io.wifi.starrailexpress.client.render.entity;

import io.wifi.starrailexpress.cca.SREPlayerSkinsComponent;
import io.wifi.starrailexpress.client.data.ClientEquippedCosmeticsCache;
import io.wifi.starrailexpress.client.disguise.ClientDisguiseSkinResolver;
import io.wifi.starrailexpress.util.ItemSkinManager;
import io.wifi.starrailexpress.util.PlayerHatSync;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import com.mojang.blaze3d.vertex.PoseStack;
import org.jetbrains.annotations.Nullable;

/**
 * 帽子皮肤渲染层
 * <p>
 * 通过 PlayerRendererHatLayerMixin 在 PlayerRenderer 构造时 addLayer 注册
 * （与 ratatouille 的 PlushOnHeadFeatureRenderer 相同的注册模式）。
 * 独立于原版 CustomHeadLayer，避免其渲染链路被其他机制干扰。
 * </p>
 */
public class HatFeatureRenderer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {

    /** 诊断用：每个玩家每种帽子只记录一次渲染 */
    private static final java.util.Set<String> RENDER_LOGGED = new java.util.HashSet<>();

    /** 饰品预览覆盖（仅作用于本地玩家）：null=不干预；空串=强制不戴帽（去掉玩偶自带帽）；其他=强制显示该帽子皮肤名 */
    @Nullable
    private static String previewHatOverride = null;

    /** 供饰品界面调用：覆盖本地玩家头顶帽子渲染，实现"帽子戴在头上"的本地预览 */
    public static void setPreviewHat(@Nullable String hatSkin) {
        previewHatOverride = hatSkin;
    }

    public HatFeatureRenderer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> renderer) {
        super(renderer);
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource bufferSource, int light,
            AbstractClientPlayer player, float limbSwing, float limbSwingAmount, float partialTick,
            float ageInTicks, float netHeadYaw, float headPitch) {
        if (player.isInvisible()) {
            return;
        }
        boolean hasPreview = previewHatOverride != null && CosmeticVisibility.isLocalPlayer(player);
        if (!CosmeticVisibility.shouldRenderCosmetic(player, hasPreview)) {
            return;
        }
        String hat;
        if (hasPreview) {
            // 饰品预览：强制覆盖本地玩家头顶帽子（空串=不戴帽，去除玩偶自带帽）
            hat = previewHatOverride;
        } else {
            // 优先统一解析全部伪装/变形职业的外观归属（目标不戴帽时返回 "default"，不会回退到本人帽子）
            String disguiseHat = ClientDisguiseSkinResolver.resolveDisguiseHat(player);
            if (disguiseHat != null) {
                hat = disguiseHat;
            } else {
                hat = PlayerHatSync.getHat(player);
                if (PlayerHatSync.DEFAULT.equals(hat)) {
                    hat = ClientEquippedCosmeticsCache.getEquippedSkin(
                            player.getUUID(), ItemSkinManager.SkinTypes.HAT);
                }
                if (PlayerHatSync.DEFAULT.equals(hat) && player == Minecraft.getInstance().player) {
                    // 回退：实体数据与公开缓存均未到位时，本地玩家改读 CCA 组件
                    hat = SREPlayerSkinsComponent.KEY.get(player)
                            .getEquippedSkin(ItemSkinManager.SkinTypes.HAT);
                }
            }
        }
        if (hat == null || hat.isEmpty() || PlayerHatSync.DEFAULT.equals(hat)) {
            return;
        }

        // 诊断：每个玩家每种帽子只记录一次实际渲染
        String logKey = player.getUUID() + ":" + hat;
        if (RENDER_LOGGED.size() < 256 && RENDER_LOGGED.add(logKey)) {
            io.wifi.starrailexpress.SRE.LOGGER.info("[HatSync] HatFeatureRenderer rendering '{}' for {}",
                    hat, player.getName().getString());
        }

        // 剥离轮廓缓冲：直觉/被动高亮时只显示玩家轮廓，不显示饰品轮廓
        MultiBufferSource effectiveBuffer = CosmeticVisibility.unwrapOutlineBuffer(bufferSource);

        if (io.wifi.starrailexpress.event.LaowuScarfEvents.HAT_SKIN.equals(hat)) {
            float phaseSeed = (player.getUUID().hashCode() & 0xFFFF) * 0.001f;
            float hissProgress = LaowuScarfAnimClient.getHissProgress(player.getId());
            LaowuScarfModel.renderAnimated(
                    poseStack,
                    effectiveBuffer.getBuffer(net.minecraft.client.renderer.RenderType.entityCutoutNoCull(LaowuScarfModel.TEXTURE)),
                    light,
                    net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY,
                    this.getParentModel(),
                    limbSwing,
                    limbSwingAmount,
                    ageInTicks,
                    phaseSeed,
                    hissProgress
            );
            return;
        }

        poseStack.pushPose();
        this.getParentModel().getHead().translateAndRotate(poseStack);
        HatSkinRenderer.renderOnHead(hat, poseStack, effectiveBuffer, light);
        poseStack.popPose();
    }

    @Nullable
    @Override
    protected ResourceLocation getTextureLocation(AbstractClientPlayer entity) {
        // 不使用固定贴图（模型自带贴图），返回 null 即可
        return null;
    }
}
