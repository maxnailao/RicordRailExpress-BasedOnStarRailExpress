package io.wifi.starrailexpress.mixin.compat.tacz;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.tacz.guns.client.model.BedrockAttachmentModel;
import com.tacz.guns.client.model.bedrock.BedrockPart;
import com.tacz.guns.client.util.FirstPersonRenderMath;
import io.wifi.starrailexpress.compat.tacz.TaczScopeAimTracker;
import io.wifi.starrailexpress.compat.tacz.TaczXm20Compat;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * 在 TaCZ 第一人称倍镜渲染瞬间采集 {@code division} 分划中心的实时屏幕 NDC 坐标，
 * 使激光红点与子弹落点精确跟踪瞄准镜晃动位置。
 * 仅在安装 TaCZ 时由 {@code SREMixinPlugin} 加载。
 */
@Environment(EnvType.CLIENT)
@Mixin(BedrockAttachmentModel.class)
public abstract class TaczScopeReticleMixin {

    @Shadow(remap = false)
    protected List<List<BedrockPart>> divisionNodePaths;

    @Shadow(remap = false)
    private boolean isScope;

    @Inject(
            method = "render(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/world/item/ItemDisplayContext;Lnet/minecraft/client/renderer/RenderType;IIFLnet/minecraft/client/renderer/MultiBufferSource;)V",
            at = @At("HEAD")
    )
    private void rre$captureXm20ScopeReticleNdc(
            ItemStack attachmentItem,
            ItemStack gunItem,
            PoseStack poseStack,
            ItemDisplayContext transformType,
            RenderType renderType,
            int light,
            int overlay,
            float partialTick,
            MultiBufferSource bufferSource,
            CallbackInfo ci) {
        if (!this.isScope || transformType == null || !transformType.firstPerson()) {
            return;
        }
        if (this.divisionNodePaths == null || this.divisionNodePaths.isEmpty()) {
            return;
        }
        if (!TaczXm20Compat.isTaczXm20(gunItem)) {
            return;
        }
        List<BedrockPart> path = this.divisionNodePaths.getFirst();
        if (path == null || path.isEmpty()) {
            return;
        }

        poseStack.pushPose();
        for (BedrockPart part : path) {
            part.translateAndRotateAndScale(poseStack);
        }
        Vector3f viewPos = FirstPersonRenderMath.viewPosition(
                RenderSystem.getModelViewMatrix(),
                poseStack.last().pose());
        poseStack.popPose();

        Vector4f clip = new Vector4f(viewPos.x(), viewPos.y(), viewPos.z(), 1.0f);
        RenderSystem.getProjectionMatrix().transform(clip);
        if (clip.w > 1.0E-4f) {
            TaczScopeAimTracker.recordScopeReticleNdc(clip.x / clip.w, clip.y / clip.w);
        }
    }
}
