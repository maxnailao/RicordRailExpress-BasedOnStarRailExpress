package io.wifi.starrailexpress.content.title;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 客户端称号定义缓存。
 *
 * <p>称号定义存在服务端存档（{@link TitleSavedData}），客户端访问不到，
 * 所以服务端在玩家登录、以及发放/删除称号时把定义表推过来，这里存一份。
 *
 * <p>同时维护一份 {@code playerUuid -> equippedTitleId} 缓存，供 I 键标记书等仅持有
 * {@code PlayerInfo}（或玩家超出实体同步距离）的界面查询玩家当前称号。
 */
public final class TitleClientCache {

    /** titleId -> 定义 */
    private static final Map<String, Title> CACHE = new LinkedHashMap<>();

    /** playerUuid -> 最近同步到的已装备称号 id（用于远距玩家 / 对局中队伍被顶掉后的界面展示与搜索） */
    private static final Map<UUID, String> EQUIPPED_BY_PLAYER = new ConcurrentHashMap<>();

    private TitleClientCache() {
    }

    /** 整体替换（服务器全量推送时用） */
    public static synchronized void setAll(List<Title> titles) {
        CACHE.clear();
        for (Title t : titles) {
            CACHE.put(t.id(), t);
        }
    }

    public static synchronized void put(Title title) {
        if (title != null) {
            CACHE.put(title.id(), title);
        }
    }

    public static synchronized void remove(String id) {
        CACHE.remove(id);
    }

    @Nullable
    public static synchronized Title get(String id) {
        return CACHE.get(id);
    }

    public static synchronized List<Title> all() {
        return new ArrayList<>(CACHE.values());
    }

    public static synchronized void clear() {
        CACHE.clear();
        EQUIPPED_BY_PLAYER.clear();
    }

    public static void rememberEquipped(@Nullable UUID playerUuid, @Nullable String titleId) {
        if (playerUuid == null) {
            return;
        }
        if (titleId == null || titleId.isEmpty()) {
            EQUIPPED_BY_PLAYER.remove(playerUuid);
        } else {
            EQUIPPED_BY_PLAYER.put(playerUuid, titleId);
        }
    }

    @Nullable
    public static String getRememberedEquipped(@Nullable UUID playerUuid) {
        return playerUuid == null ? null : EQUIPPED_BY_PLAYER.get(playerUuid);
    }

    /** 不可变视图，便于外部遍历 */
    public static synchronized Map<String, Title> view() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(CACHE));
    }
}
