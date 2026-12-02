package io.wifi.starrailexpress.client.network;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import io.wifi.starrailexpress.customrole.CustomNormalRole;
import io.wifi.starrailexpress.customrole.CustomRoleData;
import io.wifi.starrailexpress.synccontent.ContentChannel;
import net.fabricmc.loader.api.FabricLoader;

import java.io.BufferedWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * 自定义职业客户端网络处理
 * 通过共享内容通道接收自定义职业配置，保留本地职业注册与展示流程
 */
public class CustomRoleClientNetwork {

    private static final Gson GSON = new GsonBuilder().create();

    /** 客户端内存中缓存的原始 JSON 字符串 */
    private static String syncedJson = null;

    /** 客户端内存中缓存的已解析角色数据列表 */
    private static final List<CustomRoleData> syncedRoles = new ArrayList<>();

    /** 是否已收到过有效的自定义职业数据 */
    private static boolean hasSyncedData = false;

    public static void register() {
        ContentSyncClient.registerChannel(ContentChannel.CUSTOM_ROLE, CustomRoleClientNetwork::applyJson);
    }

    private static void applyJson(String json) {
        var root = GSON.fromJson(json, com.google.gson.JsonObject.class);
        List<CustomRoleData> roles = new ArrayList<>();
        if (root != null && root.has("roles")) {
            for (var element : root.getAsJsonArray("roles")) {
                var data = GSON.fromJson(element, CustomRoleData.class);
                if (data != null && data.englishId != null) {
                    roles.add(data);
                }
            }
        }
        writeToLocalConfig(json);
        if (ContentSyncClient.usesLocalServer()) {
            for (CustomRoleData data : roles) {
                var id = net.minecraft.resources.ResourceLocation.tryBuild("customrole", data.englishId);
                var role = id == null ? null : io.wifi.starrailexpress.api.TMMRoles.ROLES.get(id);
                if (role != null) {
                    io.wifi.starrailexpress.client.gui.RoleAnnouncementTexts.registerRoleAnnouncementText(id,
                            new io.wifi.starrailexpress.client.gui.RoleAnnouncementTexts.RoleAnnouncementText(
                                    id, role.getColor()));
                }
            }
        } else {
            io.wifi.starrailexpress.customrole.CustomRoleLoader.reloadClient();
        }
        syncedRoles.clear();
        syncedRoles.addAll(roles);
        syncedJson = json;
        hasSyncedData = true;
    }

    /**
     * 将同步的 JSON 写入客户端本地 config 目录
     */
    private static void writeToLocalConfig(String json) {
        try {
            Path configDir = FabricLoader.getInstance().getConfigDir();
            Path configPath = configDir.resolve("sre_custom_roles.json");
            Files.createDirectories(configDir);
            try (BufferedWriter writer = Files.newBufferedWriter(configPath, StandardCharsets.UTF_8)) {
                writer.write(json);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    /** 获取同步过来的原始 JSON 字符串 */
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

    /** 清理缓存（离开服务器时），同时从 TMMRoles.ROLES 和 INITIAL_ITEMS_MAP 移除旧角色并删除本地文件 */
    public static void clearCache() {
        syncedJson = null;
        syncedRoles.clear();
        hasSyncedData = false;

        deleteLocalConfig();
        if (ContentSyncClient.usesLocalServer()) {
            return;
        }

        // 从 TMMRoles.ROLES 中移除所有旧的自定义角色
        var roles = io.wifi.starrailexpress.api.TMMRoles.ROLES;
        var toRemove = new ArrayList<net.minecraft.resources.ResourceLocation>();
        for (var entry : roles.entrySet()) {
            if (entry.getValue() instanceof CustomNormalRole || "customrole".equals(entry.getKey().getNamespace())) {
                toRemove.add(entry.getKey());
            }
        }
        toRemove.forEach(roles::remove);

        // 从 INITIAL_ITEMS_MAP 中移除旧的自定义角色条目
        var itemsMap = org.agmas.noellesroles.init.RoleInitialItems.INITIAL_ITEMS_MAP;
        var toRemoveItems = new ArrayList<io.wifi.starrailexpress.api.SRERole>();
        for (var entry : itemsMap.entrySet()) {
            if (entry.getKey() instanceof CustomNormalRole
                    || "customrole".equals(entry.getKey().identifier().getNamespace())) {
                toRemoveItems.add(entry.getKey());
            }
        }
        toRemoveItems.forEach(itemsMap::remove);
    }

    /** 删除本地 config 目录中的 sre_custom_roles.json */
    private static void deleteLocalConfig() {
        try {
            Path configPath = FabricLoader.getInstance().getConfigDir().resolve("sre_custom_roles.json");
            Files.deleteIfExists(configPath);
        } catch (Exception e) {
            // 删除失败也不影响功能
        }
    }
}
