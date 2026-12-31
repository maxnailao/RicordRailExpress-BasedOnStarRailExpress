package io.wifi.starrailexpress.client.render.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.wifi.starrailexpress.cca.SREPlayerSkinsComponent;
import io.wifi.starrailexpress.client.data.ClientEquippedCosmeticsCache;
import io.wifi.starrailexpress.client.disguise.ClientDisguiseSkinResolver;
import io.wifi.starrailexpress.client.disguise.PlayerModelOverride;
import io.wifi.starrailexpress.client.util.SkinAssetIndex;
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
import net.minecraft.client.resources.PlayerSkin;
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
    /** 猫猫女仆装神话背饰 ID（新版雾霾蓝蝴蝶结 + 白猫纽扣 + 蓝眼小黑猫徽章） */
    public static final String BACK_NEKO_MAID = "back_neko_maid";
    /** 甘城新衣神话背饰 ID（逻辑别名 /cheeseoutfit/back/nachoneko_newoutfit） */
    public static final String BACK_NACHONEKO_NEWOUTFIT = "nachoneko_newoutfit";
    private static final String PENGUIN_BODY = "penguin_body";

    /** 仓库/图鉴预览覆盖（仅作用于本地玩家）：null=不干预；空串=强制隐藏；其他=强制显示指定背饰 */
    @Nullable
    private static String previewBackOverride = null;

    public static void setPreviewBack(@Nullable String backSkin) {
        previewBackOverride = backSkin;
    }

    public BackFeatureRenderer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> renderer) {
        super(renderer);
    }

    @Nullable
    private static String resolveBack(AbstractClientPlayer player) {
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
        return back == null || back.isEmpty() || PlayerBackSync.DEFAULT.equals(back)
                ? null : normalizeBackKey(back);
    }

    /** 在一次玩家绘制中复用伪装与预览判定，避免为本体、披风和背饰分别查找穿戴者。 */
    public enum Outfit { NONE, PENGUIN, OTHER }

    public static Outfit outfit(AbstractClientPlayer player) {
        if (player.isInvisible() || player.isSpectator()) return Outfit.NONE;
        boolean hasPreview = previewBackOverride != null && CosmeticVisibility.isLocalPlayer(player);
        if (!CosmeticVisibility.shouldRenderCosmetic(player, hasPreview)) {
            return Outfit.NONE;
        }
        String back = resolveBack(player);
        if (back == null) return Outfit.NONE;
        if (!PENGUIN_BODY.equalsIgnoreCase(back)) return Outfit.OTHER;
        return SkinAssetIndex.hasSkin(ItemSkinManager.SkinTypes.BACK, PENGUIN_BODY)
                && PlayerModelOverride.resolve(player) == null ? Outfit.PENGUIN : Outfit.NONE;
    }

    public void renderPenguin(PoseStack poses, MultiBufferSource buffers, int light, float age, float speed) {
        PenguinBodyModel.render(poses, buffers.getBuffer(RenderType.entityCutoutNoCull(PenguinBodyModel.TEXTURE)),
                light, getParentModel(), age, speed);
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource bufferSource, int light,
            AbstractClientPlayer player, float limbSwing, float limbSwingAmount, float partialTick,
            float ageInTicks, float netHeadYaw, float headPitch) {
        if (player.isInvisible()) {
            return;
        }
        boolean hasPreview = previewBackOverride != null && CosmeticVisibility.isLocalPlayer(player);
        if (!CosmeticVisibility.shouldRenderCosmetic(player, hasPreview)) {
            return;
        }
        String normalized = resolveBack(player);
        if (normalized == null) {
            return;
        }

        // 剥离轮廓缓冲：直觉/被动高亮时只显示玩家轮廓，不显示背饰轮廓
        MultiBufferSource effectiveBuffer = CosmeticVisibility.unwrapOutlineBuffer(bufferSource);

        if (BACK_CAT_MAID.equalsIgnoreCase(normalized)) {
            renderCatMaidOutfit(poseStack, effectiveBuffer, light, player, limbSwing, limbSwingAmount, ageInTicks);
        } else if (BACK_NEKO_MAID.equalsIgnoreCase(normalized)) {
            renderNekoMaidOutfit(poseStack, effectiveBuffer, light, player, limbSwing, limbSwingAmount, ageInTicks);
        } else if (BACK_NACHONEKO_NEWOUTFIT.equalsIgnoreCase(normalized)) {
            renderNachonekoNewOutfit(poseStack, effectiveBuffer, light, player, limbSwing, limbSwingAmount, ageInTicks);
        }
    }

    private static String normalizeBackKey(String raw) {
        String s = raw.trim();
        if (s.startsWith("/cheeseoutfit/")) {
            s = s.substring("/cheeseoutfit/".length());
        } else if (s.startsWith("cheeseoutfit/")) {
            s = s.substring("cheeseoutfit/".length());
        }
        if (s.startsWith("back/")) {
            s = s.substring("back/".length());
        }
        return s;
    }

    private void renderCatMaidOutfit(
            PoseStack poseStack,
            MultiBufferSource bufferSource,
            int light,
            AbstractClientPlayer player,
            float limbSwing,
            float limbSwingAmount,
            float ageInTicks
    ) {
        PlayerModel<AbstractClientPlayer> parent = this.getParentModel();
        VertexConsumer vc = bufferSource.getBuffer(RenderType.entityCutoutNoCull(CatMaidOutfitModel.TEXTURE));
        boolean slimArms = player.getSkin().model() == PlayerSkin.Model.SLIM;

        CatMaidOutfitModel.renderAnimated(
                poseStack,
                vc,
                light,
                OverlayTexture.NO_OVERLAY,
                parent,
                limbSwing,
                limbSwingAmount,
                ageInTicks,
                player.getId() * 1.37f,
                slimArms
        );
    }

    private void renderNekoMaidOutfit(
            PoseStack poseStack,
            MultiBufferSource bufferSource,
            int light,
            AbstractClientPlayer player,
            float limbSwing,
            float limbSwingAmount,
            float ageInTicks
    ) {
        PlayerModel<AbstractClientPlayer> parent = this.getParentModel();
        VertexConsumer vc = bufferSource.getBuffer(RenderType.entityCutoutNoCull(NekoMaidOutfitModel.TEXTURE));
        boolean slimArms = player.getSkin().model() == PlayerSkin.Model.SLIM;

        NekoMaidOutfitModel.renderAnimated(
                poseStack,
                vc,
                light,
                OverlayTexture.NO_OVERLAY,
                parent,
                limbSwing,
                limbSwingAmount,
                ageInTicks,
                player.getId() * 1.37f,
                slimArms
        );
    }

    private void renderNachonekoNewOutfit(
            PoseStack poseStack,
            MultiBufferSource bufferSource,
            int light,
            AbstractClientPlayer player,
            float limbSwing,
            float limbSwingAmount,
            float ageInTicks
    ) {
        PlayerModel<AbstractClientPlayer> parent = this.getParentModel();
        VertexConsumer vc = bufferSource.getBuffer(RenderType.entityCutoutNoCull(NachonekoNewOutfitModel.TEXTURE));
        boolean slimArms = player.getSkin().model() == PlayerSkin.Model.SLIM;

        NachonekoNewOutfitModel.renderAnimated(
                poseStack,
                vc,
                light,
                OverlayTexture.NO_OVERLAY,
                parent,
                limbSwing,
                limbSwingAmount,
                ageInTicks,
                player.getId() * 1.73f,
                slimArms
        );
    }

    @Nullable
    @Override
    protected ResourceLocation getTextureLocation(AbstractClientPlayer entity) {
        return null;
    }
}
