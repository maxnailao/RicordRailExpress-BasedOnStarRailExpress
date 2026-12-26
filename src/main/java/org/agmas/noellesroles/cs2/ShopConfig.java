package org.agmas.noellesroles.cs2;

import com.google.gson.*;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.cs2.crate.CrateDefinition;
import org.agmas.noellesroles.cs2.crate.CrateRegistry;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * CS2 商店配置和解析器
 * <p>
 * 默认商城仅上架「音乐盒箱子」与「音乐盒钥匙」（售价各 100），
 * 其余箱子与钥匙暂不放入商城；同时自动清理旧配置中已废弃的箱子/钥匙条目。
 * </p>
 */
public class ShopConfig {

    private static final Gson PRETTY_GSON = new GsonBuilder().setPrettyPrinting().create();

    /** 商品项 */
    public static class ShopItem {
        public final String name;
        public final String type; // "box", "key", "skin", "musicbox"
        public final String id;
        public final int price;

        public ShopItem(String name, String type, String id, int price) {
            this.name = name;
            this.type = type;
            this.id = id;
            this.price = price;
        }
    }

    /** 出售价格表（按品质定价） */
    public static class SellPriceConfig {
        public int commonSkinPrice = 5;
        public int uncommonSkinPrice = 15;
        public int rareSkinPrice = 50;
        public int epicSkinPrice = 150;
        public int legendarySkinPrice = 500;
        public int unbelievableSkinPrice = 2000;
        /** 传承(LEGACY, 品质索引 6)皮肤出售价 */
        public int legacySkinPrice = 10000;
        /** 箱子出售价格 {boxId: price} */
        public Map<String, Integer> boxPrices = new LinkedHashMap<>();
        /** 音乐盒出售价格 */
        public int musicBoxSellPrice = 30;

        public int getSkinPriceByQuality(int quality) {
            return switch (quality) {
                case 0 -> commonSkinPrice;
                case 1 -> uncommonSkinPrice;
                case 2 -> rareSkinPrice;
                case 3 -> epicSkinPrice;
                case 4 -> legendarySkinPrice;
                case 5 -> unbelievableSkinPrice;
                case 6 -> legacySkinPrice;
                default -> commonSkinPrice;
            };
        }
    }

    private static ShopConfig instance;

    private final List<ShopItem> shopItems = new ArrayList<>();
    private final SellPriceConfig sellPriceConfig = new SellPriceConfig();

    private ShopConfig() {}

    public static ShopConfig getInstance() {
        if (instance == null) {
            instance = new ShopConfig();
        }
        return instance;
    }

    public List<ShopItem> getShopItems() {
        return Collections.unmodifiableList(shopItems);
    }

    public SellPriceConfig getSellPriceConfig() {
        return sellPriceConfig;
    }

    /**
     * 加载商店配置；若包含旧版已废弃的箱子/钥匙条目，自动迁移为新版默认配置并落盘。
     */
    public void load(Path configFile) {
        shopItems.clear();
        resetDefaultSellPrices();

        if (!Files.exists(configFile)) {
            applyDefaultInMemory();
            writeCurrentToFile(configFile);
            return;
        }

        try {
            String json = Files.readString(configFile);
            boolean hadLegacyEntries = parseIntoMemory(json);
            if (hadLegacyEntries || shopItems.isEmpty()) {
                Noellesroles.LOGGER.info("[CS2Shop] Detected legacy or empty shop config, migrating to canonical music_crate/music_key defaults");
                applyDefaultShopItemsOnly();
                writeCurrentToFile(configFile);
            }
            Noellesroles.LOGGER.info("[CS2Shop] Loaded {} shop items", shopItems.size());
        } catch (Exception e) {
            Noellesroles.LOGGER.error("[CS2Shop] Failed to load shop config, applying defaults", e);
            applyDefaultInMemory();
        }
    }

    /**
     * 从 JSON 字符串加载商店配置（客户端网络接收用）
     */
    public void loadFromJson(String json) {
        shopItems.clear();
        resetDefaultSellPrices();
        try {
            parseIntoMemory(json);
        } catch (Exception e) {
            Noellesroles.LOGGER.error("[CS2Shop] Failed to parse shop config from JSON", e);
        }
    }

    /**
     * 将当前内存中的有效配置序列化为 JSON（供服务端登录同步给客户端）。
     */
    public String toJsonString() {
        JsonObject root = new JsonObject();

        JsonObject shopprice = new JsonObject();
        int idx = 1;
        for (ShopItem it : shopItems) {
            JsonObject obj = new JsonObject();
            obj.addProperty("name", it.name);
            obj.addProperty("type", it.type);
            obj.addProperty("id", it.id);
            obj.addProperty("price", it.price);
            shopprice.add(String.valueOf(idx++), obj);
        }
        root.add("shopprice", shopprice);

        JsonObject sellprice = new JsonObject();
        sellprice.addProperty("common_skinsprice", sellPriceConfig.commonSkinPrice);
        sellprice.addProperty("uncommon_skinsprice", sellPriceConfig.uncommonSkinPrice);
        sellprice.addProperty("rare_skinsprice", sellPriceConfig.rareSkinPrice);
        sellprice.addProperty("epic_skinsprice", sellPriceConfig.epicSkinPrice);
        sellprice.addProperty("legendary_skinsprice", sellPriceConfig.legendarySkinPrice);
        sellprice.addProperty("unbelievable_skinsprice", sellPriceConfig.unbelievableSkinPrice);
        sellprice.addProperty("legacy_skinsprice", sellPriceConfig.legacySkinPrice);
        JsonObject boxPrice = new JsonObject();
        for (Map.Entry<String, Integer> e : sellPriceConfig.boxPrices.entrySet()) {
            boxPrice.addProperty(e.getKey(), e.getValue());
        }
        sellprice.add("box_price", boxPrice);
        sellprice.addProperty("musicbox_price", sellPriceConfig.musicBoxSellPrice);
        root.add("sellprice", sellprice);

        return PRETTY_GSON.toJson(root);
    }

    private boolean parseIntoMemory(String json) {
        boolean hadLegacy = false;
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();

        if (root.has("shopprice") && root.get("shopprice").isJsonObject()) {
            JsonObject shopObj = root.getAsJsonObject("shopprice");
            for (String key : shopObj.keySet()) {
                JsonObject item = shopObj.getAsJsonObject(key);
                String name = item.has("name") ? item.get("name").getAsString() : "";
                String type = item.has("type") ? item.get("type").getAsString() : "";
                String id = item.has("id") ? item.get("id").getAsString() : "";
                int price = item.has("price") ? item.get("price").getAsInt() : 0;
                if (type.isEmpty() || id.isEmpty()) continue;
                if ("box".equals(type) && !CrateRegistry.isValidBoxId(id)) {
                    hadLegacy = true;
                    continue;
                }
                if ("key".equals(type) && !CrateRegistry.isValidKeyId(id)) {
                    hadLegacy = true;
                    continue;
                }
                shopItems.add(new ShopItem(name, type, id, price));
            }
        }

        if (root.has("sellprice") && root.get("sellprice").isJsonObject()) {
            JsonObject sellObj = root.getAsJsonObject("sellprice");
            if (sellObj.has("common_skinsprice"))
                sellPriceConfig.commonSkinPrice = sellObj.get("common_skinsprice").getAsInt();
            if (sellObj.has("uncommon_skinsprice"))
                sellPriceConfig.uncommonSkinPrice = sellObj.get("uncommon_skinsprice").getAsInt();
            if (sellObj.has("rare_skinsprice"))
                sellPriceConfig.rareSkinPrice = sellObj.get("rare_skinsprice").getAsInt();
            if (sellObj.has("epic_skinsprice"))
                sellPriceConfig.epicSkinPrice = sellObj.get("epic_skinsprice").getAsInt();
            if (sellObj.has("legendary_skinsprice"))
                sellPriceConfig.legendarySkinPrice = sellObj.get("legendary_skinsprice").getAsInt();
            if (sellObj.has("unbelievable_skinsprice"))
                sellPriceConfig.unbelievableSkinPrice = sellObj.get("unbelievable_skinsprice").getAsInt();
            if (sellObj.has("legacy_skinsprice"))
                sellPriceConfig.legacySkinPrice = sellObj.get("legacy_skinsprice").getAsInt();
            if (sellObj.has("box_price") && sellObj.get("box_price").isJsonObject()) {
                JsonObject boxPrices = sellObj.getAsJsonObject("box_price");
                for (String boxId : boxPrices.keySet()) {
                    if (CrateRegistry.isValidBoxId(boxId)) {
                        sellPriceConfig.boxPrices.put(boxId, boxPrices.get(boxId).getAsInt());
                    } else {
                        hadLegacy = true;
                    }
                }
            }
            if (sellObj.has("musicbox_price"))
                sellPriceConfig.musicBoxSellPrice = sellObj.get("musicbox_price").getAsInt();
        }
        return hadLegacy;
    }

    private void resetDefaultSellPrices() {
        sellPriceConfig.boxPrices.clear();
        for (CrateDefinition def : CrateRegistry.all()) {
            sellPriceConfig.boxPrices.put(def.id(), def.defaultSellPrice());
        }
    }

    private void applyDefaultShopItemsOnly() {
        shopItems.clear();
        for (CrateDefinition def : CrateRegistry.all()) {
            if (!def.defaultShopPurchasable()) continue;
            shopItems.add(new ShopItem(def.displayName(), "box", def.id(), def.defaultBoxShopPrice()));
            shopItems.add(new ShopItem(def.keyDisplayName(), "key", def.keyId(), def.defaultKeyShopPrice()));
        }
    }

    private void applyDefaultInMemory() {
        resetDefaultSellPrices();
        applyDefaultShopItemsOnly();
    }

    private void writeCurrentToFile(Path configFile) {
        try {
            if (configFile.getParent() != null) {
                Files.createDirectories(configFile.getParent());
            }
            Files.writeString(configFile, toJsonString());
            Noellesroles.LOGGER.info("[CS2Shop] Wrote shop config: {}", configFile);
        } catch (IOException e) {
            Noellesroles.LOGGER.error("[CS2Shop] Failed to write shop config: {}", configFile, e);
        }
    }
}
