package io.wifi.starrailexpress.client.network;

import io.wifi.starrailexpress.customrole.CustomRoleConfig;
import io.wifi.starrailexpress.customrole.CustomRoleLoader;
import io.wifi.starrailexpress.customrole.CustomRoleData;
import io.wifi.starrailexpress.synccontent.ContentChannel;

import java.util.ArrayList;
import java.util.List;

/**
 * 自定义职业客户端网络处理
 * 通过共享内容通道接收自定义职业配置，保留本地职业注册与展示流程
 */
public class CustomRoleClientNetwork {

    /** 客户端内存中缓存的原始 JSON 字符串 */
    private static String syncedJson = null;

    /** 客户端内存中缓存的已解析角色数据列表 */
    private static List<CustomRoleData> syncedRoles = new ArrayList<>();

    /** 是否已收到过有效的自定义职业数据 */
    private static boolean hasSyncedData = false;

    public static void register() {
        ContentSyncClient.registerChannel(ContentChannel.CUSTOM_ROLE, CustomRoleClientNetwork::prepare);
    }

    private static Runnable prepare(String json) {
        var config = ContentSyncClient.parseConfig(json, "roles", CustomRoleConfig.class, CustomRoleConfig::new);
        var ids = new java.util.HashSet<String>();
        for (var data : config.roles) {
            String id = data.englishId;
            if (id == null || id.isBlank() || !ids.add(id) || net.minecraft.resources.ResourceLocation.tryBuild("customrole", id) == null) {
                throw new IllegalArgumentException("Invalid or duplicate role id: " + id);
            }
        }
        return () -> {
            if (ContentSyncClient.usesLocalServer()) {
                for (CustomRoleData data : config.roles) {
                    var id = net.minecraft.resources.ResourceLocation.tryBuild("customrole", data.englishId);
                    var role = id == null ? null : io.wifi.starrailexpress.api.TMMRoles.ROLES.get(id);
                    if (role != null) {
                        io.wifi.starrailexpress.client.gui.RoleAnnouncementTexts.registerRoleAnnouncementText(id,
                                new io.wifi.starrailexpress.client.gui.RoleAnnouncementTexts.RoleAnnouncementText(
                                        id, role.getColor()));
                    }
                }
            } else {
                CustomRoleLoader.reloadClient(config);
            }
            syncedRoles = List.copyOf(config.roles);
            syncedJson = json;
            hasSyncedData = true;
        };
    }

    public static String getSyncedJson() {
        return syncedJson;
    }

    /** 获取同步过来的已解析角色数据 */
    public static List<CustomRoleData> getSyncedRoles() {
        return new ArrayList<>(syncedRoles);
    }

    /** 根据 englishId 查找角色数据 */
    public static CustomRoleData getSyncedRole(String englishId) {
        for (CustomRoleData data : syncedRoles) {
            if (data.englishId.equals(englishId)) {
                return data;
            }
        }
        return null;
    }

    /** 是否已有同步数据 */
    public static boolean hasSyncedData() {
        return hasSyncedData;
    }

    /** 清理本次连接的内存状态，保留编辑文件和同步缓存。 */
    public static void clearCache() {
        syncedJson = null;
        syncedRoles = List.of();
        hasSyncedData = false;
        if (!ContentSyncClient.usesLocalServer()) CustomRoleLoader.removeClientCache();
    }
}
