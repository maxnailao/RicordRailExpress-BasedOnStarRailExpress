/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package io.wifi.starrailexpress.custommodifier;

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
 * 自定义修饰符配置文件包装类（独立文件：{@code sre_custom_modifiers.json}）。
 *
 * <p>
 * 结构与 {@link io.wifi.starrailexpress.customrole.CustomRoleConfig} 完全对齐：
 * 权威数据在服务端世界存档，客户端 config 目录仅用于本地编辑。
 */
public class CustomModifierConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    public static final String FILE_NAME = "sre_custom_modifiers.json";

    @SerializedName("modifiers")
    public List<CustomModifierData> modifiers = new ArrayList<>();

    private static CustomModifierConfig instance;

    public static CustomModifierConfig getInstance() {
        if (instance == null) {
            instance = new CustomModifierConfig();
            instance.modifiers = new ArrayList<>();
        }
        return instance;
    }

    public static Path getSaveDir() {
        return FabricLoader.getInstance().getConfigDir();
    }

    public static Path getConfigPath() {
        return getSaveDir().resolve(FILE_NAME);
    }

    public static CustomModifierConfig loadFromFile(Path worldPath) {
        return loadFromPath(worldPath.resolve(FILE_NAME));
    }

    private static CustomModifierConfig loadFromPath(Path configPath) {
        if (Files.exists(configPath)) {
            try (BufferedReader reader = Files.newBufferedReader(configPath, StandardCharsets.UTF_8)) {
                CustomModifierConfig loaded = GSON.fromJson(reader, CustomModifierConfig.class);
                if (loaded != null && loaded.modifiers != null) {
                    instance = loaded;
                    return instance;
                }
            } catch (Exception e) {
                System.err.println("[CustomModifier] Failed to load: " + e.getMessage());
            }
        }
        instance = new CustomModifierConfig();
        instance.modifiers = new ArrayList<>();
        return instance;
    }

    public void saveToFile(Path worldPath) {
        saveToPath(worldPath.resolve(FILE_NAME));
    }

    private boolean saveToPath(Path configPath) {
        return io.wifi.starrailexpress.synccontent.CustomConfigWriter.save(configPath, GSON, this);
    }

    public void saveToDefaultPath() {
        saveToPath(getConfigPath());
    }

    public static CustomModifierConfig loadFromDefaultPath() {
        return loadFromPath(getConfigPath());
    }

    /** 读取当前存档或本地编辑文件（与自定义职业保持一致）。 */
    public static CustomModifierConfig loadPreferWorldPath(MinecraftServer server) {
        return server == null ? loadFromDefaultPath() : loadFromFile(server.getWorldPath(LevelResource.ROOT));
    }

    public void addModifier(CustomModifierData data) {
        modifiers.add(data);
    }

    public void removeModifier(String englishId) {
        modifiers.removeIf(m -> m.englishId.equals(englishId));
    }

    public CustomModifierData findModifier(String englishId) {
        return modifiers.stream().filter(m -> m.englishId.equals(englishId)).findFirst().orElse(null);
    }

    /** 保存到 world 存档目录（无本地服务端时仅保存到本地编辑文件）。 */
    public boolean savePreferWorldPath(MinecraftServer server) {
        return saveToPath(server == null ? getConfigPath() : server.getWorldPath(LevelResource.ROOT).resolve(FILE_NAME));
    }
}
