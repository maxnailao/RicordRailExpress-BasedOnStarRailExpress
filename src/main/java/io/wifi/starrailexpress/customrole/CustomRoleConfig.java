package io.wifi.starrailexpress.customrole;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.annotations.SerializedName;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

import java.io.BufferedReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * 自定义职业配置文件包装类
 */
public class CustomRoleConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String FILE_NAME = "sre_custom_roles.json";

    @SerializedName("roles")
    public List<CustomRoleData> roles = new ArrayList<>();

    private static CustomRoleConfig instance;

    public static CustomRoleConfig getInstance() {
        if (instance == null) {
            instance = new CustomRoleConfig();
            instance.roles = new ArrayList<>();
        }
        return instance;
    }

    /** 获取配置文件保存目录（始终使用Fabric config目录确保一致性） */
    public static Path getSaveDir() {
        return FabricLoader.getInstance().getConfigDir();
    }

    public static Path getConfigPath() {
        return getSaveDir().resolve(FILE_NAME);
    }

    /**
     * 从指定路径加载配置
     */
    public static CustomRoleConfig loadFromFile(Path worldPath) {
        Path configPath = worldPath.resolve(FILE_NAME);
        return loadFromPath(configPath);
    }

    private static CustomRoleConfig loadFromPath(Path configPath) {
        if (Files.exists(configPath)) {
            try (BufferedReader reader = Files.newBufferedReader(configPath, StandardCharsets.UTF_8)) {
                CustomRoleConfig loaded = GSON.fromJson(reader, CustomRoleConfig.class);
                if (loaded != null && loaded.roles != null) {
                    instance = loaded;
                    return instance;
                }
            } catch (Exception e) {
                System.err.println("[CustomRole] Failed to load: " + e.getMessage());
            }
        }
        instance = new CustomRoleConfig();
        instance.roles = new ArrayList<>();
        return instance;
    }

    /**
     * 保存配置到存档目录
     */
    public void saveToFile(Path worldPath) {
        Path configPath = worldPath.resolve(FILE_NAME);
        saveToPath(configPath);
    }

    private boolean saveToPath(Path configPath) {
        return io.wifi.starrailexpress.synccontent.CustomConfigWriter.save(configPath, GSON, this);
    }

    /** 保存到默认路径（存档目录或config目录） */
    public void saveToDefaultPath() {
        saveToPath(getConfigPath());
    }

    /** 从默认路径加载 */
    public static CustomRoleConfig loadFromDefaultPath() {
        Path configPath = getConfigPath();
        return loadFromPath(configPath);
    }

    /** 读取当前存档或本地编辑文件 */
    public static CustomRoleConfig loadPreferWorldPath(MinecraftServer server) {
        return server == null ? loadFromDefaultPath() : loadFromFile(server.getWorldPath(LevelResource.ROOT));
    }

    public void addRole(CustomRoleData role) {
        roles.add(role);
    }

    public void removeRole(String englishId) {
        roles.removeIf(r -> r.englishId.equals(englishId));
    }

    public CustomRoleData findRole(String englishId) {
        return roles.stream().filter(r -> r.englishId.equals(englishId)).findFirst().orElse(null);
    }

    /**
     * 保存到当前存档，无本地服务端时仅保存到本地编辑文件
     */
    public boolean savePreferWorldPath(MinecraftServer server) {
        return saveToPath(server == null ? getConfigPath() : server.getWorldPath(LevelResource.ROOT).resolve(FILE_NAME));
    }
}
