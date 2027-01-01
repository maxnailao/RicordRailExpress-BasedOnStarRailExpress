package io.wifi.starrailexpress.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.client.disguise.ClientDisguiseSkinResolver;
import io.wifi.starrailexpress.client.model.BloodletterModel;
import io.wifi.starrailexpress.content.item.KnifeItem;
import io.wifi.starrailexpress.util.ItemSkinManager;
import net.fabricmc.fabric.api.client.model.loading.v1.FabricBakedModelManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;

import java.util.EnumSet;

public final class BloodletterRenderer {
    private static final ModelPart.Cube RIGHT_ARM = arm(40, 16, 0);
    private static final ModelPart.Cube RIGHT_SLEEVE = arm(40, 32, .15f);
    private static int slot = -1, missingTicks;
    private static long start, inspect;
    private static boolean interrupted;
    private static final RandomSource RANDOM = RandomSource.create(42);

    private BloodletterRenderer() {}

    private static ModelPart.Cube arm(int u, int v, float extra) {
        return new ModelPart.Cube(u, v, -2, -12, -2, 4, 12, 4, extra, extra, extra,
                false, 64, 64, EnumSet.allOf(Direction.class));
    }

    // 手臂和手指与刀共用深度测试，让护圈在指节前后正确遮挡。
    private static void renderHand(PoseStack pose, MultiBufferSource buffers, int light,
                                   AbstractClientPlayer player, BloodletterPose.Frame frame) {
        if (player.isInvisible() || !XingguangHandRenderer.ENABLED) return;
        var vertices = buffers.getBuffer(RenderType.entityCutoutNoCull(player.getSkin().texture()));
        pose.pushPose();
        try {
            pose.mulPose(frame.arm());
            pose.scale(16, 16, 16);
            RIGHT_ARM.compile(pose.last(), vertices, light, OverlayTexture.NO_OVERLAY, -1);
            if (player.isModelPartShown(PlayerModelPart.RIGHT_SLEEVE)) {
                RIGHT_SLEEVE.compile(pose.last(), vertices, light, OverlayTexture.NO_OVERLAY, -1);
            }
        } finally {
            pose.popPose();
        }
        pose.pushPose();
        try {
            pose.mulPose(frame.hand());
            pose.scale(16, 16, 16);
            XingguangHandRenderer.clawGrip(player, frame.curl(), frame.spread())
                    .render(pose, vertices, light, OverlayTexture.NO_OVERLAY, -1);
        } finally {
            pose.popPose();
        }
    }

    private static boolean matches(AbstractClientPlayer player, ItemStack stack) {
        if (!(stack.getItem() instanceof KnifeItem)) return false;
        var disguise = ClientDisguiseSkinResolver.resolveDisguiseWeaponSkin(player, ItemSkinManager.SkinTypes.KNIFE);
        return BloodletterModel.SKIN.equals(disguise != null ? disguise : ItemSkinManager.getEquippedSkin(player, stack));
    }

    private static boolean eligible(Minecraft mc) {
        return !SRE.isLobby && mc.level != null && mc.player != null && mc.player.isAlive()
                && mc.player.getMainArm() == HumanoidArm.RIGHT && mc.options.getCameraType().isFirstPerson()
                && mc.getCameraEntity() == mc.player && !mc.player.isSpectator();
    }

    private static void clear() {
        slot = -1;
        missingTicks = 0;
        start = inspect = 0;
        interrupted = false;
    }

    public static void tick(Minecraft mc) {
        if (!eligible(mc) || slot != mc.player.getInventory().selected
                || !(mc.player.getMainHandItem().getItem() instanceof KnifeItem)) {
            clear();
            return;
        }
        // 同槽位短暂丢失皮肤同步时保留原时钟，不为旧刀重复起手。
        if (matches(mc.player, mc.player.getMainHandItem())) missingTicks = 0;
        else if (++missingTicks > 2) clear();
        if (mc.player.swinging || mc.player.isUsingItem() || mc.options.keyAttack.isDown()) interrupt();
    }

    private static void interrupt() {
        interrupted = true;
        inspect = 0;
    }

    public static void toggleInspect() {
        var mc = Minecraft.getInstance();
        if (!eligible(mc) || mc.player.isUsingItem() || mc.player.swinging) return;
        slot = mc.player.getInventory().selected;
        interrupted = true;
        inspect = inspect == 0 ? System.nanoTime() : 0;
    }

    // 直接接管 renderArmWithItem 一次，任何不匹配的视角、物品、资源或攻击动作均走原管线。
    public static boolean render(AbstractClientPlayer player, ItemStack stack, float swing,
                                 PoseStack pose, MultiBufferSource buffers, int light) {
        if (!(stack.getItem() instanceof KnifeItem)) return false;
        Minecraft mc = Minecraft.getInstance();
        if (!eligible(mc) || !matches(player, player.getMainHandItem()) || !matches(player, stack)) return false;
        var manager = mc.getModelManager();
        var model = ((FabricBakedModelManager) (Object) manager).getModel(BloodletterModel.ID);
        if (model == null || model == manager.getMissingModel()
                || !model.getParticleIcon().contents().name().equals(SRE.id("item/skins/3d/bloodletter_knife"))) return false;
        long now = System.nanoTime();
        if (slot != player.getInventory().selected) {
            clear();
            slot = player.getInventory().selected;
        }
        if (swing > 0 || player.swinging || player.isUsingItem() || mc.options.keyAttack.isDown()) {
            interrupt();
            return false;
        }
        if (start == 0) start = now;
        float t = interrupted ? BloodletterPose.END : Math.min(BloodletterPose.END, (now - start) * 1e-9f);
        var display = new PoseStack();
        model.getTransforms().getTransform(ItemDisplayContext.FIRST_PERSON_RIGHT_HAND).apply(false, display);
        display.translate(-.5f, -.5f, -.5f);
        var frame = BloodletterPose.sample(t, display.last().pose());

        pose.pushPose();
        try {
            float depth = 1.15f;
            Matrix4f projection = RenderSystem.getProjectionMatrix();
            // 荆棘朝前后刀背更靠近镜头，宽视野下限制放大，保留下方的回弹空间。
            float height = 2 * depth / Math.max(projection.m11(), 1.35f);
            // 4:3 等较窄窗口保持纵横比，给接刀时向右绕行的手留出空间。
            height *= Math.min(1f, projection.m11() / projection.m00() / (16f / 9f));
            pose.translate(0, 0, -depth);
            pose.scale(height, height, height);
            // 星光的 H 检视仅认星光刀。血刀检视将整只握刀手移近、侧转展示后归位。
            if (inspect != 0) {
                float phase = (now - inspect) * 1e-9f / 1.6f;
                if (phase >= 1) inspect = 0;
                else {
                    float k = (float) Math.pow(Math.sin(Math.PI * phase), 2);
                    var grip = frame.palm();
                    pose.mulPose(new Matrix4f().translation(grip.m30() - .17f * k, grip.m31() + .12f * k, .08f * k)
                            .rotateY(-.78f * k).rotateZ(-.22f * k).translate(-grip.m30(), -grip.m31(), 0));
                }
            }
            pose.pushPose();
            try {
                pose.mulPose(frame.blade());
                var vertices = buffers.getBuffer(Sheets.cutoutBlockSheet());
                for (var quad : model.getQuads(null, null, RANDOM)) {
                    vertices.putBulkData(pose.last(), quad, 1, 1, 1, 1, light, OverlayTexture.NO_OVERLAY);
                }
            } finally {
                pose.popPose();
            }
            renderHand(pose, buffers, light, player, frame);
        } finally {
            pose.popPose();
        }
        return true;
    }
}
