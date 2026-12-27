package org.agmas.noellesroles.client.data;

import org.agmas.noellesroles.cs2.crate.MythicShopEntry;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

/**
 * 客户端神话商店商品缓存（登录及管理员修改时由服务端热同步，断线时清空）。
 */
public final class MythicShopClientCache {

    private static final List<MythicShopEntry> ENTRIES = new ArrayList<>();

    private MythicShopClientCache() {}

    public static synchronized void set(List<MythicShopEntry> list) {
        ENTRIES.clear();
        if (list != null) {
            ENTRIES.addAll(list);
        }
    }

    public static synchronized void clear() {
        ENTRIES.clear();
    }

    public static synchronized List<MythicShopEntry> entries() {
        return Collections.unmodifiableList(new ArrayList<>(ENTRIES));
    }

    public static synchronized Optional<MythicShopEntry> findBySkinId(String skinId) {
        if (skinId == null) return Optional.empty();
        for (MythicShopEntry e : ENTRIES) {
            if (skinId.equals(e.skinId())) return Optional.of(e);
        }
        return Optional.empty();
    }
}
