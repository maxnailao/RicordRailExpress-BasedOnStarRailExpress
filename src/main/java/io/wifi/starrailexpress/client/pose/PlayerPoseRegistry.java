package io.wifi.starrailexpress.client.pose;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 轻量化玩家骨骼姿态统一注册表。
 * <p>
 * 全模组仅通过 {@code PlayerPoseMixin} 在 {@link PlayerModel#setupAnim} 末尾保留一处底层分发入口；
 * 所有职业动作、表情、束缚（绑匪/手铐）、持械与伏地等姿态均以普通 Java 类注册于此，
 * 按 {@code priority} 从小到大依次执行（数值越大越晚执行、覆盖优先级越高），
 * 任意处理器返回 {@code true} 后由注册表统一同步外层模型（帽子/外套/袖子/裤腿），避免分散 Mixin 强入侵与冲突。
 */
@Environment(EnvType.CLIENT)
public final class PlayerPoseRegistry {

    /** 基础姿态（分身坐姿、木乃伊前举等） */
    public static final int PRIORITY_BASE = 100;
    /** 物品/武器第三人称姿态（星光蓄力、Chara 匕首、欧拉连打等） */
    public static final int PRIORITY_ITEM = 200;
    /** 表情与展示姿态（挥手/鼓掌、开箱捧箱等） */
    public static final int PRIORITY_EMOTE = 300;
    /** 主动技能与位移姿态（压路机压制、机动者滑铲等） */
    public static final int PRIORITY_ACTION = 400;
    /** 束缚控制姿态（自定义手铐、手铐前后铐、绑匪绳索捆绑等） */
    public static final int PRIORITY_RESTRAINT = 500;
    /** 全身覆写姿态（雪原猎手伏地狙击等） */
    public static final int PRIORITY_FULL_BODY = 600;

    @FunctionalInterface
    public interface PoseHandler {
        /**
         * 尝试对玩家模型施加姿态。
         *
         * @return 若修改了骨骼旋转或位移则返回 {@code true}，注册表将统一同步外层模型
         */
        boolean apply(Player player, PlayerModel<?> model,
                      float limbSwing, float limbSwingAmount,
                      float ageInTicks, float netHeadYaw, float headPitch);
    }

    private record Entry(String id, int priority, PoseHandler handler) {
    }

    private static final List<Entry> ENTRIES = new ArrayList<>();
    private static volatile Entry[] SNAPSHOT = new Entry[0];

    private PlayerPoseRegistry() {
    }

    /**
     * 注册一个玩家骨骼姿态处理器（按 {@code id} 幂等去重，按 {@code priority} 升序执行）。
     */
    public static synchronized void register(String id, int priority, PoseHandler handler) {
        ENTRIES.removeIf(e -> e.id.equals(id));
        ENTRIES.add(new Entry(id, priority, handler));
        ENTRIES.sort(Comparator.comparingInt(Entry::priority));
        SNAPSHOT = ENTRIES.toArray(new Entry[0]);
    }

    /**
     * 由唯一底层分发入口 {@code PlayerPoseMixin} 在 {@link PlayerModel#setupAnim} 末尾调用。
     */
    public static void dispatch(LivingEntity entity, PlayerModel<?> model,
                                float limbSwing, float limbSwingAmount,
                                float ageInTicks, float netHeadYaw, float headPitch) {
        // 共享 PlayerModel 实例：每帧复位可能被全姿态改动过的头部偏移，防止残留到其他玩家
        boolean headOffsetDirty = model.head.x != 0.0F || model.head.z != 0.0F;
        if (headOffsetDirty) {
            model.head.x = 0.0F;
            model.head.z = 0.0F;
        }

        if (!(entity instanceof Player player)) {
            if (headOffsetDirty) {
                model.hat.copyFrom(model.head);
            }
            return;
        }

        Entry[] handlers = SNAPSHOT;
        boolean modified = false;
        for (int i = 0; i < handlers.length; i++) {
            if (handlers[i].handler.apply(player, model, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch)) {
                modified = true;
            }
        }

        if (modified) {
            copyAllOverlays(model);
        } else if (headOffsetDirty) {
            model.hat.copyFrom(model.head);
        }
    }

    /** 将基础骨骼的旋转/位置统一复制到外层模型（帽子 / 外套 / 左右袖 / 左右裤腿）。 */
    public static void copyAllOverlays(PlayerModel<?> model) {
        model.hat.copyFrom(model.head);
        model.jacket.copyFrom(model.body);
        model.leftSleeve.copyFrom(model.leftArm);
        model.rightSleeve.copyFrom(model.rightArm);
        model.leftPants.copyFrom(model.leftLeg);
        model.rightPants.copyFrom(model.rightLeg);
    }
}
