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

package io.wifi.starrailexpress.client.network;

import io.wifi.starrailexpress.custommodifier.CustomModifierConfig;
import io.wifi.starrailexpress.custommodifier.CustomModifierData;
import io.wifi.starrailexpress.custommodifier.CustomModifierLoader;
import io.wifi.starrailexpress.synccontent.ContentChannel;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

import java.util.ArrayList;
import java.util.List;

/**
 * 自定义修饰符客户端处理。
 *
 * <p>
 * 传输由 {@link ContentSyncClient} 统一负责，这里只做「内容到手之后」的解析与重载。
 */
@Environment(EnvType.CLIENT)
public class CustomModifierClientNetwork {

    private static String syncedJson = null;
    private static List<CustomModifierData> syncedModifiers = new ArrayList<>();

    public static void register() {
        ContentSyncClient.registerChannel(ContentChannel.CUSTOM_MODIFIER, CustomModifierClientNetwork::prepare);
    }

    /** 应用服务端下发的完整配置内容。 */
    private static Runnable prepare(String json) {
        var config = ContentSyncClient.parseConfig(json, "modifiers", CustomModifierConfig.class, CustomModifierConfig::new);
        var ids = new java.util.HashSet<String>();
        for (var data : config.modifiers) {
            String id = data.englishId;
            if (id == null || id.isBlank() || !ids.add(id)) {
                throw new IllegalArgumentException("Invalid or duplicate modifier id: " + id);
            }
        }
        return () -> {
            if (!ContentSyncClient.usesLocalServer()) CustomModifierLoader.reloadClient(config);
            var level = net.minecraft.client.Minecraft.getInstance().level;
            if (level != null) {
                org.agmas.harpymodloader.component.WorldModifierComponent.KEY.get(level).refreshCustomModifiers();
            }
            syncedModifiers = List.copyOf(config.modifiers);
            syncedJson = json;
        };
    }

    public static String getSyncedJson() {
        return syncedJson;
    }

    public static List<CustomModifierData> getSyncedModifiers() {
        return new ArrayList<>(syncedModifiers);
    }

    public static CustomModifierData getSyncedModifier(String englishId) {
        for (CustomModifierData data : syncedModifiers) {
            if (data.englishId.equals(englishId)) {
                return data;
            }
        }
        return null;
    }

    public static boolean hasSyncedData() {
        return syncedJson != null;
    }

    /** 清理本次连接的内存状态，保留编辑文件和同步缓存。 */
    public static void clearCache() {
        syncedJson = null;
        syncedModifiers = List.of();
        if (!ContentSyncClient.usesLocalServer()) {
            CustomModifierLoader.removeClientCache();
        }
    }
}
