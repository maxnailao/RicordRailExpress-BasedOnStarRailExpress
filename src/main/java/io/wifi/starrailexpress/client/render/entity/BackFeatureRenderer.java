package io.wifi.starrailexpress.client.render.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.wifi.starrailexpress.cca.SREPlayerSkinsComponent;
import io.wifi.starrailexpress.client.data.ClientEquippedCosmeticsCache;
import io.wifi.starrailexpress.client.disguise.ClientDisguiseSkinResolver;
import io.wifi.starrailexpress.util.ItemSkinManager;
import io.wifi.starrailexpress.util.PlayerBackSync;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * 背饰皮肤渲染层（支持分骨骼绑定全身/背部配饰）。
 * <p>
 * 通过 {@code PlayerRendererHatLayerMixin} 在 {@code PlayerRenderer} 构造时注册，
 * 与 {@link HatFeatureRenderer} 平行工作；支持仓库/图鉴 3D 小人预览覆盖与局内伪装同步。
 * </p>
 */
public class BackFeatureRenderer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {

    /** 猫耳黑白女仆装背饰 ID（与 SRESkinRegistry 注册名一致） */
    public static final String BACK_CAT_MAID = "back_cat_maid";

    /** 诊断用：每个玩家每种背饰只记录一次渲染 */
    private static final java.util.Set<String> RENDER_LOGGED = new java.util.HashSet<>();

    /** 仓库/图鉴预览覆盖（仅作用于本地玩家）：null=不干预；空串=强制隐藏；其他=强制显示指定背饰 */
    @Nullable
    private static String previewBackOverride = null;

    public static void setPreviewBack(@Nullable String backSkin) {
        previewBackOverride = backSkin;
    }

    public BackFeatureRenderer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> renderer) {
        super(renderer);
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource bufferSource, int light,
            AbstractClientPlayer player, float limbSwing, float limbSwingAmount, float partialTick,
            float ageInTicks, float netHeadYaw, float headPitch) {
        if (player.isInvisible()) {
            return;
        }
        String back;
        if (previewBackOverride != null && player == Minecraft.getInstance().player) {
            back = previewBackOverride;
        } else {
            String disguiseBack = ClientDisguiseSkinResolver.resolveDisguiseBack(player);
            if (disguiseBack != null) {
                back = disguiseBack;
            } else {
                back = PlayerBackSync.getBack(player);
                if (PlayerBackSync.DEFAULT.equals(back)) {
                    back = ClientEquippedCosmeticsCache.getEquippedSkin(
                            player.getUUID(), ItemSkinManager.SkinTypes.BACK);
                }
                if (PlayerBackSync.DEFAULT.equals(back) && player == Minecraft.getInstance().player) {
                    back = SREPlayerSkinsComponent.KEY.get(player)
                            .getEquippedSkin(ItemSkinManager.SkinTypes.BACK);
                }
            }
        }
        if (back == null || back.isEmpty() || PlayerBackSync.DEFAULT.equals(back)) {
            return;
        }

        String logKey = player.getUUID() + ":" + back;
        if (RENDER_LOGGED.size() < 256 && RENDER_LOGGED.add(logKey)) {
            io.wifi.starrailexpress.SRE.LOGGER.info("[BackSync] BackFeatureRenderer rendering '{}' for {}",
                    back, player.getName().getString());
        }

        if (BACK_CAT_MAID.equalsIgnoreCase(back)) {
            renderCatMaidOutfit(poseStack, bufferSource, light);
        }
    }

    private void renderCatMaidOutfit(PoseStack poseStack, MultiBufferSource bufferSource, int light) {
        PlayerModel<AbstractClientPlayer> parent = this.getParentModel();
        VertexConsumer vc = bufferSource.getBuffer(RenderType.entityCutoutNoCull(CatMaidOutfitModel.TEXTURE));

        CatMaidOutfitModel.renderBone(poseStack, vc, light, OverlayTexture.NO_OVERLAY, parent.head,     CatMaidOutfitModel.HEAD);
        CatMaidOutfitModel.renderBone(poseStack, vc, light, OverlayTexture.NO_OVERLAY, parent.body,     CatMaidOutfitModel.BODY);
        CatMaidOutfitModel.renderBone(poseStack, vc, light, OverlayTexture.NO_OVERLAY, parent.leftArm,  CatMaidOutfitModel.LEFT_ARM);
        CatMaidOutfitModel.renderBone(poseStack, vc, light, OverlayTexture.NO_OVERLAY, parent.rightArm, CatMaidOutfitModel.RIGHT_ARM);
        CatMaidOutfitModel.renderBone(poseStack, vc, light, OverlayTexture.NO_OVERLAY, parent.leftLeg,  CatMaidOutfitModel.LEFT_LEG);
        CatMaidOutfitModel.renderBone(poseStack, vc, light, OverlayTexture.NO_OVERLAY, parent.rightLeg, CatMaidOutfitModel.RIGHT_LEG);
    }

    @Nullable
    @Override
    protected ResourceLocation getTextureLocation(AbstractClientPlayer entity) {
        return null;
    }
}
