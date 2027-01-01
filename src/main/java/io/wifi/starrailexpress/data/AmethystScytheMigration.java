package io.wifi.starrailexpress.data;

import io.wifi.starrailexpress.content.item.BatItem;

import java.util.HashMap;
import java.util.Map;

/** 仅在读取旧存档时兼容误注册的刀类 ID，不再把它作为可发放的皮肤。 */
public final class AmethystScytheMigration {
    private static final String OLD = "knife_amethyst_scythe";
    private static final String CURRENT = BatItem.AMETHYST_SCYTHE;
    private static final String OLD_KEY = "knife/" + OLD;
    private static final String KEY = "bat/" + CURRENT;

    private AmethystScytheMigration() {}

    public static String inventoryKey(String key) {
        return OLD_KEY.equals(key) ? KEY : key;
    }

    public static void migrateLayouts(Map<String, String> layouts) {
        String old = layouts.remove(OLD_KEY);
        if (old != null) layouts.putIfAbsent(KEY, old);
    }

    public static void migrate(Map<String, String> equipped, Map<String, Map<String, Boolean>> unlocked) {
        if (equipped.remove("knife", OLD)) {
            // 保留玩家在修正前已经选好的其他球棒皮肤。
            String bat = equipped.get("bat");
            if (bat == null || bat.isBlank() || "default".equals(bat)) equipped.put("bat", CURRENT);
        }
        var knives = unlocked.get("knife");
        if (knives == null) return;
        Boolean owned = knives.remove(OLD);
        if (owned == null) return;
        if (knives.isEmpty()) unlocked.remove("knife");
        if (owned) unlocked.computeIfAbsent("bat", ignored -> new HashMap<>()).put(CURRENT, true);
    }
}
