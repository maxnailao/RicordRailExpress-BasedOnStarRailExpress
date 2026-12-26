package org.agmas.noellesroles.cs2.crate;

import java.util.List;

/**
 * 红石箱子（{@code redstone_crate}）奖池配置服务接口。
 * <p>
 * 支持管理员通过 GUI 自由往红石箱子内塞入或移出皮肤/饰品，并实时热生效。
 * </p>
 */
public interface RedstonePoolService {

    /** 当前红石箱子内部的奖励 ID 列表（如 {@code knife/knife_anxing}） */
    List<String> currentPool();

    /** 替换红石箱子奖池并持久化 */
    void replacePool(List<String> skinIds);

    /** 重置为默认神话皮肤池 */
    void resetToDefault();

    /** 从磁盘重新加载配置 */
    void reload();
}
