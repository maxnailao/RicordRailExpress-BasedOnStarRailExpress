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

package io.wifi.starrailexpress.customitem;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.annotations.SerializedName;
import io.wifi.starrailexpress.SRE;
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
 * 自定义列车物品配置文件包装类（独立文件：{@code sre_custom_items.json}）。
 *
 * <p>
 * 结构与 {@link io.wifi.starrailexpress.customrole.CustomRoleConfig} /
 * {@link io.wifi.starrailexpress.custommodifier.CustomModifierConfig} 完全对齐：
 * 权威数据在服务端世界存档，客户端 config 目录仅用于本地编辑。
 */
public class CustomItemConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    public static final String FILE_NAME = "sre_custom_items.json";

    @SerializedName("items")
    public List<CustomItemData> items = new ArrayList<>();

    private static CustomItemConfig instance;

    public static CustomItemConfig getInstance() {
        if (instance == null) {
            instance = new CustomItemConfig();
            instance.items = new ArrayList<>();
        }
        return instance;
    }

    public static Path getSaveDir() {
        return FabricLoader.getInstance().getConfigDir();
    }

    public static Path getConfigPath() {
        return getSaveDir().resolve(FILE_NAME);
    }

    public static CustomItemConfig loadFromFile(Path worldPath) {
        return loadFromPath(worldPath.resolve(FILE_NAME));
    }

    private static CustomItemConfig loadFromPath(Path configPath) {
        if (Files.exists(configPath)) {
            try (BufferedReader reader = Files.newBufferedReader(configPath, StandardCharsets.UTF_8)) {
                CustomItemConfig loaded = GSON.fromJson(reader, CustomItemConfig.class);
                if (loaded != null && loaded.items != null) {
                    instance = loaded;
                    for (CustomItemData data : instance.items) {
                        if (data != null) {
                            data.sanitize();
                        }
                    }
                    return instance;
                }
            } catch (Exception e) {
                SRE.LOGGER.error("[CustomItem] Failed to load {}", configPath, e);
            }
        }
        instance = new CustomItemConfig();
        instance.items = new ArrayList<>();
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

    public static CustomItemConfig loadFromDefaultPath() {
        return loadFromPath(getConfigPath());
    }

    /** 读取当前存档或本地编辑文件（与自定义职业保持一致）。 */
    public static CustomItemConfig loadPreferWorldPath(MinecraftServer server) {
        return server == null ? loadFromDefaultPath() : loadFromFile(server.getWorldPath(LevelResource.ROOT));
    }

    public void addItem(CustomItemData data) {
        if (data == null) {
            return;
        }
        data.sanitize();
        items.add(data);
    }

    public void removeItem(String id) {
        if (id == null) {
            return;
        }
        items.removeIf(item -> item != null && id.equals(item.id));
    }

    public CustomItemData findItem(String id) {
        if (id == null) {
            return null;
        }
        return items.stream().filter(item -> item != null && id.equals(item.id)).findFirst().orElse(null);
    }

    /**
     * 该 id 是否已被别的条目占用。
     *
     * @param id       待检查的 id
     * @param exceptId 正在编辑的条目原始 id（会跳过它，避免「自己和自己冲突」）
     * @param self     正在编辑的条目对象本身（按引用跳过，避免直接编辑列表内对象时误判）
     */
    public boolean isIdTaken(String id, String exceptId, CustomItemData self) {
        if (id == null || id.isBlank()) {
            return false;
        }
        String wanted = id.trim();
        for (CustomItemData item : items) {
            if (item == null || item == self || item.id == null) {
                continue;
            }
            String existing = item.id.trim();
            if (existing.equalsIgnoreCase(wanted) && !existing.equalsIgnoreCase(exceptId == null ? "" : exceptId.trim())) {
                return true;
            }
        }
        return false;
    }

    /** 该 id 是否已被别的条目占用（不含自身引用）。 */
    public boolean isIdTaken(String id, String exceptId) {
        return isIdTaken(id, exceptId, null);
    }

    /** 保存到 world 存档目录（无本地服务端时仅保存到本地编辑文件）。 */
    public boolean savePreferWorldPath(MinecraftServer server) {
        return saveToPath(server == null ? getConfigPath() : server.getWorldPath(LevelResource.ROOT).resolve(FILE_NAME));
    }
}
