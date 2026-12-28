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

import io.wifi.starrailexpress.client.StaminaRenderer;
import io.wifi.starrailexpress.customitem.CustomItem;
import io.wifi.starrailexpress.customitem.CustomItemConfig;
import io.wifi.starrailexpress.customitem.CustomItemData;
import io.wifi.starrailexpress.customitem.CustomItemLoader;
import io.wifi.starrailexpress.synccontent.ContentChannel;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

import java.util.ArrayList;
import java.util.List;

/**
 * 自定义列车物品客户端处理。
 *
 * <p>
 * 传输（握手 / 压缩 / 磁盘缓存命中判断）由 {@link ContentSyncClient} 统一负责，
 * 这里只做「内容到手之后」的事：后台解析列表，主线程发布索引。
 */
@Environment(EnvType.CLIENT)
public class CustomItemClientNetwork {

    private static String syncedJson = null;
    private static List<CustomItemData> syncedItems = new ArrayList<>();

    public static void register() {
        CustomItem.setChargeFlash(() -> StaminaRenderer.triggerScreenEdgeEffect(java.awt.Color.pink.getRGB(), 300L, 0.5f));
        ContentSyncClient.registerChannel(ContentChannel.CUSTOM_ITEM, CustomItemClientNetwork::prepare);
    }

    /** 应用服务端下发的完整配置内容。 */
    private static Runnable prepare(String json) {
        var config = ContentSyncClient.parseConfig(json, "items", CustomItemConfig.class, CustomItemConfig::new);
        var ids = new java.util.HashSet<String>();
        for (var data : config.items) {
            data.sanitize();
            String id = data.id;
            if (id == null || id.isBlank() || !ids.add(id)) {
                throw new IllegalArgumentException("Invalid or duplicate item id: " + id);
            }
        }
        return () -> {
            if (!ContentSyncClient.usesLocalServer()) CustomItemLoader.reloadClient(config);
            io.wifi.starrailexpress.client.render.item.CustomItemRenderer.clearCache();
            io.wifi.starrailexpress.client.model.CustomItemModelPlugin.rebakeIfNeeded();
            syncedItems = List.copyOf(config.items);
            syncedJson = json;
        };
    }

    public static String getSyncedJson() {
        return syncedJson;
    }

    public static List<CustomItemData> getSyncedItems() {
        return new ArrayList<>(syncedItems);
    }

    public static CustomItemData getSyncedItem(String id) {
        for (CustomItemData data : syncedItems) {
            if (data.id != null && data.id.equals(id)) {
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
        syncedItems = List.of();
        if (!ContentSyncClient.usesLocalServer()) {
            CustomItemLoader.removeClientCache();
        }
        io.wifi.starrailexpress.client.render.item.CustomItemRenderer.clearCache();
    }
}
