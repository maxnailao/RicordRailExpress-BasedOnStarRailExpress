package io.wifi.starrailexpress.client.pat;

import io.wifi.starrailexpress.network.PatS2CPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import com.mojang.blaze3d.vertex.PoseStack;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 客户端摸头动画状态。收到 {@link PatS2CPayload} 后记录目标实体和开始时间，
 * 渲染与模型压缩都从这里取数据。
 *
 * <p>参数照抄 PatPat 1.3.1 的默认动画：240ms、5 帧、压缩幅度 0.425。
 */
public final class PatAnimClient {
    public static final int DURATION_MS = 240;
    public static final int FRAME_COUNT = 5;
    public static final float PAT_WEIGHT = 0.425F;

    private static final Map<Integer, Long> START_TIMES = new ConcurrentHashMap<>();

    private PatAnimClient() {
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(PatS2CPayload.ID, (payload, context) ->
                context.client().execute(() -> start(payload.targetId())));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> START_TIMES.clear());
        WorldRenderEvents.AFTER_ENTITIES.register(PatAnimRenderer::render);
    }

    public static void start(int targetEntityId) {
        START_TIMES.put(targetEntityId, Util.getMillis());
    }

    public static boolean isPatting(net.minecraft.world.entity.Entity entity) {
        if (entity == null) {
            return false;
        }
        Long start = START_TIMES.get(entity.getId());
        if (start == null) {
            return false;
        }
        if (Util.getMillis() - start >= DURATION_MS) {
            START_TIMES.remove(entity.getId());
            return false;
        }
        return true;
    }

    static Map<Integer, Long> startTimes() {
        return START_TIMES;
    }

    /** 在 LivingEntityRenderer.render 的 HEAD 处调用，纵向压一下被摸的目标。 */
    public static void applySquash(LivingEntity entity, PoseStack poseStack, float partialTick) {
        Long start = START_TIMES.get(entity.getId());
        if (start == null) {
            return;
        }
        float progress = (Util.getMillis() - start) / (float) DURATION_MS;
        if (progress >= 1.0F) {
            START_TIMES.remove(entity.getId());
            return;
        }
        progress = Math.max(0.0F, progress);
        float eased = 1.0F - (1.0F - progress) * (1.0F - progress);
        float range = PAT_WEIGHT / Math.max(0.1F, entity.getBbHeight());
        float scaleY = 1.0F - range * (float) Math.sin(eased * Math.PI);
        poseStack.scale(1.0F, scaleY, 1.0F);
    }
}
