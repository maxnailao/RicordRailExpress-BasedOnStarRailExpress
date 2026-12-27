package org.agmas.noellesroles.client.data;

import org.agmas.noellesroles.cs2.crate.CrateRegistry;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * 客户端箱子配置名称缓存（与 {@link CrateRegistry} 保持一致，避免客户端直接访问服务端管理器）。
 */
public class CS2ClientBoxCache {

    /** boxId → boxName */
    private static final Map<String, String> boxNames = new HashMap<>();

    /** boxId → keyId */
    private static final Map<String, String> keyNames = new HashMap<>();

    public static void set(Map<String, String> names, Map<String, String> keys) {
        boxNames.clear();
        if (names != null) boxNames.putAll(names);
        keyNames.clear();
        if (keys != null) keyNames.putAll(keys);
    }

    public static void clear() {
        boxNames.clear();
        keyNames.clear();
    }

    public static String getBoxName(String boxId) {
        String cached = boxNames.get(boxId);
        if (cached != null && !cached.isEmpty()) return cached;
        return CrateRegistry.isValidBoxId(boxId) ? CrateRegistry.boxDisplayName(boxId) : "";
    }

    public static String getKeyName(String boxId) {
        String cached = keyNames.get(boxId);
        if (cached != null && !cached.isEmpty()) return cached;
        return CrateRegistry.keyIdForBox(boxId);
    }

    public static String getKeyDisplayName(String keyId) {
        if (keyId == null || keyId.isEmpty()) return "";
        if (CrateRegistry.isValidKeyId(keyId)) {
            return CrateRegistry.keyDisplayName(keyId);
        }
        for (Map.Entry<String, String> e : keyNames.entrySet()) {
            if (keyId.equals(e.getValue())) {
                String bName = getBoxName(e.getKey());
                if (!bName.isEmpty()) return bName + "钥匙";
            }
        }
        return keyId.replace('_', ' ');
    }

    public static boolean has(String boxId) {
        return boxNames.containsKey(boxId) || CrateRegistry.isValidBoxId(boxId);
    }

    public static Map<String, String> getAllBoxNames() {
        return Collections.unmodifiableMap(boxNames);
    }
}
