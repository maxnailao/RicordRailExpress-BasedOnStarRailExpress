package io.wifi.starrailexpress.compat;

import de.maxhenkel.voicechat.api.Group;
import de.maxhenkel.voicechat.api.VoicechatConnection;
import de.maxhenkel.voicechat.api.VoicechatServerApi;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.network.AdminVoiceGroupC2SPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 管理员后台「快捷语音群聊」的服务端实现。
 *
 * <p>把选中的在线玩家从当前语音群组移出，强制拉入一个隐藏的（不会出现在
 * 语音群组列表里的）新语音群组。群组名称每次由管理员输入，因此修改名称后
 * 再次拉入就会创建使用新名称的群组。</p>
 *
 * <p>本类只在服务端执行，不引用任何客户端类。</p>
 */
public final class AdminVoiceGroupManager {

    /** 管理员创建并仍在追踪的语音群组，用于在群组空掉后清理，避免隐藏群组堆积。 */
    private static final Set<UUID> ADMIN_GROUPS = ConcurrentHashMap.newKeySet();

    private AdminVoiceGroupManager() {
    }

    /**
     * 执行一次“拉入语音群聊”。
     *
     * @param server    服务端实例
     * @param admin     发起操作的管理员（会收到结果反馈）
     * @param rawName   语音群组名称
     * @param targetIds 要拉入的玩家 UUID 列表
     */
    public static void pull(MinecraftServer server, ServerPlayer admin, String rawName, List<UUID> targetIds) {
        if (admin == null || !admin.hasPermissions(2)) {
            return;
        }
        if (TrainVoicePlugin.isVoiceChatMissing()) {
            admin.displayClientMessage(Component.translatable("command.sre.voice_group.no_voicechat")
                    .withStyle(ChatFormatting.RED), false);
            return;
        }
        String name = rawName == null ? "" : rawName.trim();
        if (name.isEmpty()) {
            admin.displayClientMessage(Component.translatable("command.sre.voice_group.empty_name")
                    .withStyle(ChatFormatting.RED), false);
            return;
        }
        if (name.length() > AdminVoiceGroupC2SPayload.MAX_NAME_LENGTH) {
            name = name.substring(0, AdminVoiceGroupC2SPayload.MAX_NAME_LENGTH);
        }

        VoicechatServerApi api = TrainVoicePlugin.SERVER_API;
        if (api == null) {
            admin.displayClientMessage(Component.translatable("command.sre.voice_group.no_voicechat")
                    .withStyle(ChatFormatting.RED), false);
            return;
        }

        LinkedHashSet<UUID> unique = new LinkedHashSet<>();
        if (targetIds != null) {
            for (UUID id : targetIds) {
                if (id == null) continue;
                unique.add(id);
                if (unique.size() >= AdminVoiceGroupC2SPayload.MAX_PLAYERS) break;
            }
        }
        if (unique.isEmpty()) {
            admin.displayClientMessage(Component.translatable("command.sre.voice_group.no_targets")
                    .withStyle(ChatFormatting.RED), false);
            return;
        }

        Group group;
        try {
            group = api.groupBuilder()
                    .setId(UUID.randomUUID())
                    // 隐藏群组：不会出现在玩家的语音群组列表里
                    .setHidden(true)
                    // 非持久化：所有成员离开后由 SVC 清理
                    .setPersistent(false)
                    .setName(name)
                    .setType(Group.Type.OPEN)
                    .build();
        } catch (RuntimeException e) {
            SRE.LOGGER.warn("[AdminVoiceGroup] 创建语音群组失败: {}", e.getMessage());
            admin.displayClientMessage(Component.translatable("command.sre.voice_group.create_failed")
                    .withStyle(ChatFormatting.RED), false);
            return;
        }

        int moved = 0;
        for (UUID id : unique) {
            ServerPlayer target = server.getPlayerList().getPlayer(id);
            if (target == null) continue;
            VoicechatConnection connection = api.getConnectionOf(id);
            if (connection == null || !connection.isInstalled()) continue;
            try {
                // setGroup 会把玩家从当前语音群组中移出并加入新群组
                connection.setGroup(group);
                moved++;
                target.displayClientMessage(Component.translatable("command.sre.voice_group.pulled", name)
                        .withStyle(ChatFormatting.GOLD), false);
            } catch (RuntimeException e) {
                SRE.LOGGER.warn("[AdminVoiceGroup] 拉入玩家 {} 失败: {}", target.getName().getString(), e.getMessage());
            }
        }

        if (moved == 0) {
            admin.displayClientMessage(Component.translatable("command.sre.voice_group.no_online_targets")
                    .withStyle(ChatFormatting.RED), false);
            return;
        }

        ADMIN_GROUPS.add(group.getId());
        cleanupEmptyAdminGroups(server, api, group.getId());

        final String groupName = name;
        final int movedCount = moved;
        admin.displayClientMessage(
                Component.translatable("command.sre.voice_group.success", movedCount, groupName)
                        .withStyle(ChatFormatting.GREEN), false);
    }

    /** 清理之前由管理员创建、现在已没有成员的隐藏群组。 */
    private static void cleanupEmptyAdminGroups(MinecraftServer server, VoicechatServerApi api, UUID keepId) {
        for (UUID groupId : List.copyOf(ADMIN_GROUPS)) {
            if (groupId.equals(keepId)) continue;
            if (isGroupOccupied(server, api, groupId)) continue;
            try {
                api.removeGroup(groupId);
            } catch (RuntimeException e) {
                SRE.LOGGER.debug("[AdminVoiceGroup] 清理空语音群组 {} 失败: {}", groupId, e.getMessage());
            }
            ADMIN_GROUPS.remove(groupId);
        }
    }

    private static boolean isGroupOccupied(MinecraftServer server, VoicechatServerApi api, UUID groupId) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            VoicechatConnection connection = api.getConnectionOf(player.getUUID());
            if (connection == null) continue;
            try {
                Group current = connection.getGroup();
                if (current != null && groupId.equals(current.getId())) {
                    return true;
                }
            } catch (RuntimeException ignored) {
                // 单个玩家语音状态异常不应影响清理流程
            }
        }
        return false;
    }
}
