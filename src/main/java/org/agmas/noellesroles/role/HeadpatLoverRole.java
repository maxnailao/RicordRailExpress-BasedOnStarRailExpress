package org.agmas.noellesroles.role;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.index.TMMSounds;
import io.wifi.starrailexpress.network.PatS2CPayload;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundAnimatePacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.role_data.innocence.HeadpatLoverRoleData;

import java.awt.*;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * 摸头爱好者 —— 平民阵营。
 *
 * <p>技能键开关“摸头模式”，开启后用右键摸附近的玩家。两次摸头至少间隔 0.2 秒。
 * 被摸者连续被摸三次时回复 10% 理智；这个三次判定带有“90 秒没被摸过”的冷却：
 * 目标在 90 秒内再次被摸，计数继续；90 秒内完全没被摸过，计数与奖励标记一起重置。
 * 摸头者自己每次摸头回复 2% 理智。
 */
public final class HeadpatLoverRole extends NormalRole {

    private static final double MAX_PAT_DISTANCE_SQR = 9.0D;

    public HeadpatLoverRole(ResourceLocation identifier) {
        super(
                identifier,
                new Color(255, 170, 200).getRGB(),
                true,  // isInnocent
                false, // canUseKiller
                SRERole.MoodType.REAL,
                TMMRoles.CIVILIAN.getMaxSprintTime(),
                false);
    }

    @Override
    public InteractionResult rightClickEntity(Player player, Entity victim) {
        if (!(player instanceof ServerPlayer patter)
                || !(victim instanceof ServerPlayer target)
                || patter.level() != target.level()
                || patter.isSpectator()
                || target.isSpectator()
                || target.isInvisible()
                || !patter.isAlive()
                || !target.isAlive()
                || patter == target
                || patter.distanceToSqr(target) > MAX_PAT_DISTANCE_SQR) {
            return InteractionResult.PASS;
        }

        HeadpatLoverRoleData data = RoleData.getNullable(HeadpatLoverRoleData.class, patter);
        if (data == null || !data.patMode) {
            return InteractionResult.PASS;
        }

        // 0.2 秒间隔；冷却内也吃掉这次右键，避免触发物品/方块交互。
        if (patter.tickCount < data.nextPatTick) {
            return InteractionResult.SUCCESS;
        }
        data.nextPatTick = patter.tickCount + HeadpatLoverRoleData.PAT_INTERVAL_TICKS;

        // 摸头者自己 +2% 理智。
        SREPlayerMoodComponent.KEY.get(patter).addMood(HeadpatLoverRoleData.SELF_MOOD_GAIN);

        UUID targetId = target.getUUID();
        long now = patter.level().getGameTime();
        Long last = data.lastPat.get(targetId);

        // 90 秒没被摸过：连续次数和奖励标记一起重置。
        if (last != null && now - last >= HeadpatLoverRoleData.REWARD_COOLDOWN_TICKS) {
            data.resetTarget(targetId);
        }

        int streak = data.streak.merge(targetId, 1, Integer::sum);
        data.lastPat.put(targetId, now);

        // 连续三次：给目标 +10% 理智；同一个 90 秒窗口只给一次。
        if (streak >= HeadpatLoverRoleData.STREAK_REQUIRED && !data.rewarded.getOrDefault(targetId, false)) {
            SREPlayerMoodComponent.KEY.get(target).addMood(HeadpatLoverRoleData.TARGET_MOOD_GAIN);
            data.markRewarded(targetId);
            target.displayClientMessage(
                    Component.translatable("message.noellesroles.headpat_lover.reward"), true);
        }

        broadcastPat(patter, target);
        return InteractionResult.SUCCESS;
    }

    /**
     * 把这次摸头同步给摸头者、被摸者以及两人附近的所有玩家：
     * 客户端据此播放 PatPat 风格的手部贴图、目标压缩与音效。
     */
    private static void broadcastPat(ServerPlayer patter, ServerPlayer target) {
        PatS2CPayload payload = new PatS2CPayload(patter.getId(), target.getId());

        Set<ServerPlayer> receivers = new HashSet<>();
        receivers.add(patter);
        receivers.add(target);
        receivers.addAll(PlayerLookup.tracking(target));
        receivers.addAll(PlayerLookup.tracking(patter));

        for (ServerPlayer receiver : receivers) {
            ServerPlayNetworking.send(receiver, payload);
            // 让附近玩家看到摸头者抬手。
            receiver.connection.send(new ClientboundAnimatePacket(patter, 0));
        }

        // 服务端广播一次声音（只发一个包给附近玩家）。
        patter.serverLevel().playSound(
                null,
                target.getX(),
                target.getY(),
                target.getZ(),
                TMMSounds.PAT,
                SoundSource.PLAYERS,
                1.0F,
                1.0F);
    }

    /** 仅用于日志/调试：角色 ID。 */
    public static ResourceLocation id() {
        return SRE.id("headpat_lover");
    }
}
