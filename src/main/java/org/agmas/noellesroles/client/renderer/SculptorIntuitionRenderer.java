package org.agmas.noellesroles.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.client.TaskBlockOverlayRenderer;
import org.agmas.noellesroles.content.entity.SculptorStatueEntity;
import org.agmas.noellesroles.content.entity.SculptorStoneEntity;
import org.agmas.noellesroles.role.ModRoles;

import java.awt.Color;

/**
 * 雕刻家直觉：本机玩家是雕刻家时，用穿墙轮廓标出场上所有石料与雕像假人的位置。
 *
 * <p>
 * 纯客户端渲染，不发任何网络包；轮廓复用 {@link TaskBlockOverlayRenderer} 的
 * 无深度测试粗线材质，因此在墙后也能看到。
 * </p>
 */
public final class SculptorIntuitionRenderer {

    private static final Color STATUE_COLOR = new Color(255, 208, 92);
    private static final Color STONE_COLOR = new Color(206, 206, 218);
    private static final double MAX_DISTANCE_SQR = 128.0D * 128.0D;

    private SculptorIntuitionRenderer() {
    }

    public static void render(WorldRenderContext context) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null || client.level == null) {
            return;
        }
        if (SREClient.gameComponent == null || !SREClient.gameComponent.isRunning()) {
            return;
        }
        if (!SREClient.isRole(ModRoles.SCULPTOR) || !GameUtils.isPlayerAliveAndSurvival(client.player)) {
            return;
        }
        MultiBufferSource consumers = context.consumers();
        if (consumers == null) {
            return;
        }

        VertexConsumer lines = consumers.getBuffer(TaskBlockOverlayRenderer.ALWAYS_VISIBLE_THICK_LINES);
        PoseStack pose = context.matrixStack();
        Vec3 camera = context.camera().getPosition();

        for (Entity entity : client.level.entitiesForRendering()) {
            boolean statue = entity instanceof SculptorStatueEntity;
            boolean stone = entity instanceof SculptorStoneEntity;
            if (!statue && !stone) {
                continue;
            }
            if (entity.distanceToSqr(camera) > MAX_DISTANCE_SQR) {
                continue;
            }
            Color color = statue ? STATUE_COLOR : STONE_COLOR;

            // 实体的碰撞箱是世界坐标，平移到实体原点后画相对坐标
            AABB box = entity.getBoundingBox().move(-entity.getX(), -entity.getY(), -entity.getZ());
            pose.pushPose();
            pose.translate(entity.getX() - camera.x, entity.getY() - camera.y, entity.getZ() - camera.z);
            LevelRenderer.renderLineBox(pose, lines, box,
                    color.getRed() / 255.0F, color.getGreen() / 255.0F, color.getBlue() / 255.0F, 1.0F);
            pose.popPose();
        }
    }
}
