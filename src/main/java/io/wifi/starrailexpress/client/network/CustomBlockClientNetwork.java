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

import io.wifi.starrailexpress.customblock.CustomBlockConfig;
import io.wifi.starrailexpress.customblock.CustomBlockLoader;
import io.wifi.starrailexpress.synccontent.ContentChannel;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;


/**
 * 自定义方块客户端网络处理。
 *
 * <p>
 * 只负责「内容拿到之后怎么办」：解析并重载本地索引。
 * 传输（握手 / 压缩 / 磁盘缓存）统一由 {@link ContentSyncClient} 负责，这里不再有自己的分块协议。
 */
@Environment(EnvType.CLIENT)
public class CustomBlockClientNetwork {

    public static void register() {
        ContentSyncClient.registerChannel(ContentChannel.CUSTOM_BLOCK, CustomBlockClientNetwork::prepare);
    }

    /** 应用服务端下发的配置内容。 */
    private static Runnable prepare(String json) {
        var config = ContentSyncClient.parseConfig(json, "blocks", CustomBlockConfig.class, CustomBlockConfig::new);
        var ids = new java.util.HashSet<String>();
        for (var data : config.blocks) {
            data.sanitize();
            String id = data.id;
            if (id == null || id.isBlank() || !ids.add(id)) {
                throw new IllegalArgumentException("Invalid or duplicate block id: " + id);
            }
        }
        return () -> {
            if (!ContentSyncClient.usesLocalServer()) CustomBlockLoader.reloadClient(config);
            io.wifi.starrailexpress.client.render.block.CustomBlockAppearance.clearCache();
            io.wifi.starrailexpress.client.render.item.CustomBlockItemRenderer.clearCache();
        };
    }

    public static void clearCache() {
        if (!ContentSyncClient.usesLocalServer()) {
            CustomBlockLoader.removeClientCache();
        }
        io.wifi.starrailexpress.client.render.block.CustomBlockAppearance.clearCache();
    }
}
