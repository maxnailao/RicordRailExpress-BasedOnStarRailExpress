package org.agmas.noellesroles.cs2.crate;

import java.util.List;
import java.util.Optional;

/**
 * 神话商店商品目录服务接口（支持管理员通过 GUI 手动上架/下架及自定义神话碎片定价）。
 */
public interface MythicShopService {

    /** 当前上架的全部商品（按上架顺序排列） */
    List<MythicShopEntry> entries();

    /** 根据 skinId 查询当前是否已上架及对应价格 */
    Optional<MythicShopEntry> findBySkinId(String skinId);

    /** 替换全部上架列表并立即持久化 */
    void replaceEntries(List<MythicShopEntry> newEntries);

    /** 从磁盘重新加载配置 */
    void reload();
}
