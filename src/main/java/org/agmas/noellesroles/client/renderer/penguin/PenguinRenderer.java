package org.agmas.noellesroles.client.renderer.penguin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.event.AllowItemShowInHand;
import io.wifi.starrailexpress.index.TMMItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.client.ClientEmbalmerPaletteState;
import org.agmas.noellesroles.game.roles.innocence.penguin.PenguinRole;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

public final class PenguinRenderer {
    private static final ResourceLocation WHITE = SRE.id("textures/block/white.png");
    private static final ResourceLocation PORTRAIT = Noellesroles.id("textures/entity/stinky_penguin.png");
    private static final RenderType TYPE = RenderType.entityCutoutNoCull(WHITE);
    private static final RenderType FACE = RenderType.entityCutoutNoCull(PORTRAIT);
    private static final PenguinPose POSE = new PenguinPose();
    private static final PenguinPose CORPSE = PenguinPose.resting();
    private static final float HEIGHT = 1.8f;
    private static final PenguinPose.Part RIGHT = firstPerson("Wing.R", -1);
    private static final PenguinPose.Part LEFT = firstPerson("Wing.L", 1);
    private static final Vector3f GRIP = new Vector3f();
    private static final MeshBuffer BUFFER = new MeshBuffer();

    private static PenguinPose.Part firstPerson(String name, int side) {
        var wing = new PenguinPose.Part(name, false);
        wing.matrix.translate(side * .36f, .10f, 0).rotateZ(-side * .11f)
                .scale(2.05f, -1.58f, -1.72f).translate(-side * .13f, -.59f, 0);
        return wing;
    }

    public static void renderFlipper(boolean right, PoseStack stack, MultiBufferSource buffers, int light) {
        BUFFER.draw(stack.last(), buffers.getBuffer(TYPE), light, right ? RIGHT : LEFT);
    }

    public static void renderCorpse(PlayerBodyEntity body, float delta, PoseStack stack,
                                    MultiBufferSource buffers, int light, float alpha, boolean visible) {
        if (alpha <= 0) return;
        Minecraft client = Minecraft.getInstance();
        boolean outline = !visible && body.isInvisibleTo(client.player);
        if (outline && !client.shouldEntityAppearGlowing(body)) return;
        if (!visible && !outline) alpha *= .15f;
        int tint = ClientEmbalmerPaletteState.blend(body.getUUID(), Math.round(alpha * 255) << 24 | 0xffffff);
        boolean ashen = body.getComponent().isAshen();
        if (ashen) tint = FastColor.ARGB32.multiply(tint, 0xff403b38);
        RenderType skin = outline ? RenderType.outline(WHITE) : alpha < 1 ? RenderType.entityTranslucent(WHITE) : TYPE;
        RenderType face = outline ? RenderType.outline(PORTRAIT) : alpha < 1 ? RenderType.entityTranslucent(PORTRAIT) : FACE;
        stack.pushPose();
        try {
            if (ashen) stack.translate(0, -.04, 0);
            stack.mulPose(Axis.YP.rotationDegrees(180 - Mth.rotLerp(delta, body.yBodyRotO, body.yBodyRot)));
            // 生成尸体时已经复制了玩家的缩放值，不再额外乘一次侏儒倍率。
            float height = HEIGHT * body.getScale();
            stack.scale(height, height, height);
            drawParts(CORPSE, stack.last(), buffers, light, tint, skin, face);
        } finally {
            stack.popPose();
        }
    }

    private static void drawParts(PenguinPose model, PoseStack.Pose pose, MultiBufferSource buffers,
                                  int light, int tint, RenderType skin, RenderType face) {
        VertexConsumer colored = buffers.getBuffer(skin);
        for (var part : model.parts) {
            if (part != model.face) BUFFER.draw(pose, colored, light, part, tint);
        }
        BUFFER.draw(pose, buffers.getBuffer(face), light, model.face, tint);
    }

    private static ItemStack visibleItem(AbstractClientPlayer player, boolean main) {
        var item = main ? player.getMainHandItem() : player.getOffhandItem();
        for (var hidden : TMMItems.INVISIBLE_ITEMS) {
            if (hidden != null && item.is(hidden)) return ItemStack.EMPTY;
        }
        if (player instanceof LocalPlayer && (main ? SREClient.hideLocalMainHandItemInLayer
                : SREClient.hideLocalOffHandItemInLayer)) return ItemStack.EMPTY;
        var override = AllowItemShowInHand.EVENT.invoker().allowShowInHand(player, item, main);
        if (override != null) return override;
        if (main && SREClient.moodComponent != null && SREClient.moodComponent.isLowerThanMid()) {
            return SREClient.moodComponent.getPsychosisItems().getOrDefault(player.getUUID(), item);
        }
        return item;
    }

    public static void render(AbstractClientPlayer player, float delta, PoseStack stack,
                              MultiBufferSource buffers, int light) {
        PenguinRole.Data data = RoleData.getNullable(PenguinRole.Data.class, player);
        long now = player.level().getGameTime();
        float dance = data == null || data.danceStart() < 0 ? -1 : (now - data.danceStart() + delta) / 20;
        float kick = 0;
        if (data != null && data.kickStart() >= 0) {
            float age = now - data.kickStart() + delta;
            kick = Mth.clamp(Math.min(age / 2, (PenguinRole.KICK_TICKS - age) / 4), 0, 1);
        }
        float yaw = Mth.rotLerp(delta, player.yBodyRotO, player.yBodyRot);
        float look = Mth.wrapDegrees(Mth.rotLerp(delta, player.yHeadRotO, player.yHeadRot) - yaw);
        float stride = dance >= 0 || kick > 0 ? 0 : Math.min(1, player.walkAnimation.speed(delta));
        POSE.animate((player.tickCount + delta) / 20, player.walkAnimation.position(delta) * .9f, stride,
                -Mth.clamp(look, -65, 65), Mth.clamp(player.getViewXRot(delta), -38, 38), dance, kick);
        stack.pushPose();
        stack.mulPose(Axis.YP.rotationDegrees(-yaw - look * kick));
        float scale = player.getScale();
        stack.scale(scale, player.isCrouching() ? .84f * scale : scale, scale);
        stack.pushPose();
        stack.scale(HEIGHT, HEIGHT, HEIGHT);
        drawParts(POSE, stack.last(), buffers, light, -1, TYPE, FACE);
        stack.popPose();
        for (int i = 0; i < 2; i++) {
            boolean left = i == 0;
            boolean main = left == (player.getMainArm() == HumanoidArm.LEFT);
            var item = visibleItem(player, main);
            if (item.isEmpty()) continue;
            stack.pushPose();
            POSE.grip(i, GRIP);
            stack.translate(GRIP.x * HEIGHT, GRIP.y * HEIGHT, GRIP.z * HEIGHT);
            stack.mulPose(Axis.YP.rotationDegrees(180));
            Minecraft.getInstance().getItemRenderer().renderStatic(player, item,
                    left ? ItemDisplayContext.THIRD_PERSON_LEFT_HAND : ItemDisplayContext.THIRD_PERSON_RIGHT_HAND,
                    left, stack, buffers, player.level(), light, OverlayTexture.NO_OVERLAY, player.getId());
            stack.popPose();
        }
        stack.popPose();
    }

    // 渲染线程复用。每个共享顶点只变换一次，再按四边面索引提交给 MC。
    static final class MeshBuffer {
        private final Matrix4f positions = new Matrix4f();
        private final Matrix3f normals = new Matrix3f();
        private final Vector3f temp = new Vector3f();
        private float[] data = new float[0];

        void draw(PoseStack.Pose pose, VertexConsumer out, int light, PenguinPose.Part part) {
            draw(pose, out, light, part, -1);
        }

        void draw(PoseStack.Pose pose, VertexConsumer out, int light, PenguinPose.Part part, int tint) {
            var mesh = part.mesh;
            if (data.length < part.positions.length * 2) data = new float[part.positions.length * 2];
            positions.set(pose.pose()).mul(part.matrix);
            part.matrix.normal(normals);
            for (int i = 0; i < part.positions.length; i += 3) {
                int p = i * 2;
                positions.transformPosition(part.positions[i], part.positions[i + 1], part.positions[i + 2], temp);
                data[p] = temp.x;
                data[p + 1] = temp.y;
                data[p + 2] = temp.z;
                normals.transform(part.normals[i], part.normals[i + 1], part.normals[i + 2], temp).normalize();
                part.shade(temp);
                pose.transformNormal(temp, temp);
                data[p + 3] = temp.x;
                data[p + 4] = temp.y;
                data[p + 5] = temp.z;
            }
            for (int index : mesh.quads) {
                int p = index * 6;
                int color = mesh.colors[index];
                if (tint != -1) color = FastColor.ARGB32.multiply(color, tint);
                out.addVertex(data[p], data[p + 1], data[p + 2], color,
                        mesh.uv[index * 2], mesh.uv[index * 2 + 1], OverlayTexture.NO_OVERLAY,
                        light, data[p + 3], data[p + 4], data[p + 5]);
            }
        }
    }
}
