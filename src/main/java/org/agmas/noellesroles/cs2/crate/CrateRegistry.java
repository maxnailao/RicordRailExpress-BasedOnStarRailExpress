package org.agmas.noellesroles.cs2.crate;

import io.wifi.starrailexpress.content.musicbox.MusicBox;
import io.wifi.starrailexpress.content.musicbox.MusicBoxRegistry;
import io.wifi.starrailexpress.content.sticker.StickerCatalog;
import io.wifi.starrailexpress.util.ItemSkinManager;
import io.wifi.starrailexpress.util.ItemSkinManager.QualityColor;
import io.wifi.starrailexpress.util.ItemSkinManager.SkinTypes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.*;
import java.util.function.Supplier;

/**
 * 新版补给箱与钥匙唯一权威注册表（客户端与服务端共用）。
 *
 * <p>固定 8 类标准箱子及严格 1:1 配套钥匙：</p>
 * <ul>
 *     <li>{@code wooden_crate} / {@code wooden_key}：木质箱子（普通）</li>
 *     <li>{@code emerald_crate} / {@code emerald_key}：绿宝石箱子（罕见）</li>
 *     <li>{@code lapis_crate} / {@code lapis_key}：青金石箱子（稀有）</li>
 *     <li>{@code amethyst_crate} / {@code amethyst_key}：紫金箱子（史诗）</li>
 *     <li>{@code gold_crate} / {@code gold_key}：黄金箱子（传说，不含玩偶帽，含女仆装及降级后的非玩偶神话帽）</li>
 *     <li>{@code redstone_crate} / {@code redstone_key}：红石箱子（神话，不含传承4款、RSH12/沙鹰与猫猫饰品）</li>
 *     <li>{@code music_crate} / {@code music_key}：音乐盒箱子（全部音乐盒，默认商城各售 100）</li>
 *     <li>{@code sticker_crate} / {@code sticker_key}：贴纸箱子（全部贴纸）</li>
 * </ul>
 */
public final class CrateRegistry {

    /** 绝对禁止进入任何箱子的皮肤清单（测试皮 / TaCZ 动画枪皮 / 猫猫饰品） */
    private static final Set<String> HARD_EXCLUDED_SKINS = Set.of(
            "knife/testofknifeskin",
            "revolver/revolver_rsh12",
            "revolver/revolver_desert_eagle",
            "back/nachoneko_newoutfit",
            "back/penguin_body"
    );

    /** 默认实现类 */
    private record StandardCrate(
            String id,
            String displayName,
            String keyId,
            String keyDisplayName,
            int primaryQuality,
            int accentColor,
            Supplier<Item> boxIconSupplier,
            Supplier<Item> keyIconSupplier,
            boolean defaultShopPurchasable,
            int defaultBoxShopPrice,
            int defaultKeyShopPrice,
            int defaultSellPrice,
            boolean grantsMythicShardOnOpen,
            boolean supportsMythicBonusPool,
            CratePoolProvider poolProvider
    ) implements CrateDefinition {
        @Override
        public Item boxIcon() {
            return boxIconSupplier.get();
        }

        @Override
        public Item keyIcon() {
            return keyIconSupplier.get();
        }
    }

    private static final Map<String, CrateDefinition> BY_BOX_ID = new LinkedHashMap<>();
    private static final Map<String, CrateDefinition> BY_KEY_ID = new LinkedHashMap<>();

    static {
        register(new StandardCrate(
                "wooden_crate", "木质箱子", "wooden_key", "木质钥匙",
                QualityColor.COMMON.ordinal(), 0xFFB8926A,
                () -> Items.CHEST, () -> Items.STICK,
                false, 0, 0, 15, true, true,
                () -> collectSkinsForQuality(QualityColor.COMMON.ordinal())));

        register(new StandardCrate(
                "emerald_crate", "绿宝石箱子", "emerald_key", "绿宝石钥匙",
                QualityColor.UNCOMMON.ordinal(), 0xFF34C769,
                () -> Items.EMERALD_BLOCK, () -> Items.EMERALD,
                false, 0, 0, 25, true, true,
                () -> collectSkinsForQuality(QualityColor.UNCOMMON.ordinal())));

        register(new StandardCrate(
                "lapis_crate", "青金石箱子", "lapis_key", "青金石钥匙",
                QualityColor.RARE.ordinal(), 0xFF4B84F0,
                () -> Items.LAPIS_BLOCK, () -> Items.LAPIS_LAZULI,
                false, 0, 0, 40, true, true,
                () -> collectSkinsForQuality(QualityColor.RARE.ordinal())));

        register(new StandardCrate(
                "amethyst_crate", "紫金箱子", "amethyst_key", "紫金钥匙",
                QualityColor.EPIC.ordinal(), 0xFFA95CFF,
                () -> Items.AMETHYST_BLOCK, () -> Items.AMETHYST_SHARD,
                false, 0, 0, 80, true, true,
                () -> collectSkinsForQuality(QualityColor.EPIC.ordinal())));

        register(new StandardCrate(
                "gold_crate", "黄金箱子", "gold_key", "黄金钥匙",
                QualityColor.LEGENDARY.ordinal(), 0xFFFFB833,
                () -> Items.GOLD_BLOCK, () -> Items.GOLD_INGOT,
                false, 0, 0, 150, true, true,
                CrateRegistry::collectGoldCrateEntries));

        register(new StandardCrate(
                "redstone_crate", "红石箱子", "redstone_key", "红石钥匙",
                QualityColor.UNBELIEVABLE.ordinal(), 0xFFE83E3E,
                () -> Items.REDSTONE_BLOCK, () -> Items.REDSTONE,
                false, 0, 0, 300, true, false,
                CrateRegistry::collectRedstoneCrateEntries));

        register(new StandardCrate(
                "music_crate", "音乐盒箱子", "music_key", "音乐盒钥匙",
                QualityColor.RARE.ordinal(), 0xFF46B8B0,
                () -> Items.JUKEBOX, () -> Items.MUSIC_DISC_CAT,
                true, 100, 100, 25, false, true,
                CrateRegistry::collectMusicCrateEntries));

        register(new StandardCrate(
                "sticker_crate", "贴纸箱子", "sticker_key", "贴纸钥匙",
                QualityColor.RARE.ordinal(), 0xFFD68C45,
                () -> Items.ITEM_FRAME, () -> Items.NAME_TAG,
                false, 0, 0, 25, false, true,
                CrateRegistry::collectStickerCrateEntries));
    }

    private CrateRegistry() {}

    private static void register(CrateDefinition def) {
        BY_BOX_ID.put(def.id(), def);
        BY_KEY_ID.put(def.keyId(), def);
    }

    // ── 查询与校验 API ──

    public static Collection<CrateDefinition> all() {
        return Collections.unmodifiableCollection(BY_BOX_ID.values());
    }

    public static Set<String> allBoxIds() {
        return Collections.unmodifiableSet(BY_BOX_ID.keySet());
    }

    public static Set<String> allKeyIds() {
        return Collections.unmodifiableSet(BY_KEY_ID.keySet());
    }

    public static CrateDefinition byBoxId(String boxId) {
        return boxId == null ? null : BY_BOX_ID.get(boxId);
    }

    public static CrateDefinition byKeyId(String keyId) {
        return keyId == null ? null : BY_KEY_ID.get(keyId);
    }

    public static boolean isValidBoxId(String boxId) {
        return boxId != null && BY_BOX_ID.containsKey(boxId);
    }

    public static boolean isValidKeyId(String keyId) {
        return keyId != null && BY_KEY_ID.containsKey(keyId);
    }

    public static String keyIdForBox(String boxId) {
        CrateDefinition def = byBoxId(boxId);
        return def != null ? def.keyId() : "";
    }

    public static String boxIdForKey(String keyId) {
        CrateDefinition def = byKeyId(keyId);
        return def != null ? def.id() : "";
    }

    public static String boxDisplayName(String boxId) {
        CrateDefinition def = byBoxId(boxId);
        return def != null ? def.displayName() : (boxId == null ? "" : boxId);
    }

    public static String keyDisplayName(String keyId) {
        CrateDefinition def = byKeyId(keyId);
        return def != null ? def.keyDisplayName() : (keyId == null ? "" : keyId);
    }

    public static int accentColorForBox(String boxId) {
        CrateDefinition def = byBoxId(boxId);
        return def != null ? def.accentColor() : 0xFFB8926A;
    }

    public static int accentColorForKey(String keyId) {
        CrateDefinition def = byKeyId(keyId);
        return def != null ? def.accentColor() : 0xFFD4A857;
    }

    public static int primaryQualityForBox(String boxId) {
        CrateDefinition def = byBoxId(boxId);
        return def != null ? def.primaryQuality() : 0;
    }

    public static ItemStack boxIconStack(String boxId) {
        CrateDefinition def = byBoxId(boxId);
        return new ItemStack(def != null ? def.boxIcon() : Items.CHEST);
    }

    public static ItemStack keyIconStack(String keyId) {
        CrateDefinition def = byKeyId(keyId);
        return new ItemStack(def != null ? def.keyIcon() : Items.TRIPWIRE_HOOK);
    }

    public static boolean grantsMythicShardOnOpen(String boxId) {
        CrateDefinition def = byBoxId(boxId);
        return def != null && def.grantsMythicShardOnOpen();
    }

    public static boolean supportsMythicBonusPool(String boxId) {
        CrateDefinition def = byBoxId(boxId);
        return def != null && def.supportsMythicBonusPool();
    }

    public static List<CrateDefinition> mythicBonusCrates() {
        List<CrateDefinition> out = new ArrayList<>();
        for (CrateDefinition def : BY_BOX_ID.values()) {
            if (def.supportsMythicBonusPool()) {
                out.add(def);
            }
        }
        return Collections.unmodifiableList(out);
    }

    // ── 物品筛选规则 ──

    /**
     * 判断帽子皮肤是否为玩偶帽系列（所有非 {@code hat_ricord_} 前缀的传说帽子均为玩偶帽）。
     */
    public static boolean isPlushHat(String skinName) {
        if (skinName == null || skinName.isEmpty()) return false;
        if ("default".equalsIgnoreCase(skinName)) return false;
        return !skinName.startsWith("hat_ricord_");
    }

    /**
     * 判断是否为双形态皮肤的内部渲染变体（如 {@code knife_anxing_1/2}、{@code knife_emozhidao_2}、
     * {@code revolver_shengxuan_1/2}、{@code revolver_jianshouzhe_1/2}）。
     */
    public static boolean isDualFormVariant(String itemType, String skinName) {
        if (skinName == null) return false;
        if ("knife".equals(itemType) && "knife_emozhidao_2".equals(skinName)) {
            return true;
        }
        if ((skinName.endsWith("_1") || skinName.endsWith("_2"))) {
            String base = skinName.substring(0, skinName.length() - 2);
            Map<String, ItemSkinManager.Skin> typeMap = ItemSkinManager.getSkins(itemType);
            return typeMap != null && typeMap.containsKey(base);
        }
        return false;
    }

    /**
     * 判断皮肤是否被全局禁止进入任何常规品质箱子。
     */
    public static boolean isExcludedFromCrates(String itemType, String skinName) {
        if (itemType == null || skinName == null || "default".equalsIgnoreCase(skinName)) {
            return true;
        }
        String fullId = itemType + "/" + skinName;
        if (HARD_EXCLUDED_SKINS.contains(fullId)) {
            return true;
        }
        if (isDualFormVariant(itemType, skinName)) {
            return true;
        }
        if (SkinTypes.HAT.equals(itemType) && isPlushHat(skinName)) {
            return true;
        }
        return false;
    }

    /**
     * 常规单品质箱子（普通 / 罕见 / 稀有 / 史诗）的奖池构建器。
     */
    private static List<CrateRewardEntry> collectSkinsForQuality(int targetQuality) {
        List<CrateRewardEntry> out = new ArrayList<>();
        for (Map.Entry<String, HashMap<String, ItemSkinManager.Skin>> typeEntry : ItemSkinManager.getSkins().entrySet()) {
            String itemType = typeEntry.getKey();
            List<String> skinNames = new ArrayList<>(typeEntry.getValue().keySet());
            Collections.sort(skinNames);
            for (String skinName : skinNames) {
                if (isExcludedFromCrates(itemType, skinName)) continue;
                ItemSkinManager.Skin skin = typeEntry.getValue().get(skinName);
                if (skin == null) continue;
                int quality = ItemSkinManager.qualityFromColor(skin.getColor());
                if (quality == targetQuality) {
                    out.add(new CrateRewardEntry(itemType + "/" + skinName, targetQuality));
                }
            }
        }
        return out;
    }

    /**
     * 黄金箱子（传说）：
     * - 包含所有非玩偶传说皮肤；
     * - 任何非玩偶神话帽子一并归为传说品质放入黄金箱子。
     */
    private static List<CrateRewardEntry> collectGoldCrateEntries() {
        List<CrateRewardEntry> out = new ArrayList<>();
        int legendary = QualityColor.LEGENDARY.ordinal();
        int mythic = QualityColor.UNBELIEVABLE.ordinal();

        for (Map.Entry<String, HashMap<String, ItemSkinManager.Skin>> typeEntry : ItemSkinManager.getSkins().entrySet()) {
            String itemType = typeEntry.getKey();
            List<String> skinNames = new ArrayList<>(typeEntry.getValue().keySet());
            Collections.sort(skinNames);
            for (String skinName : skinNames) {
                if (isExcludedFromCrates(itemType, skinName)) continue;
                ItemSkinManager.Skin skin = typeEntry.getValue().get(skinName);
                if (skin == null) continue;
                int quality = ItemSkinManager.qualityFromColor(skin.getColor());
                boolean isMythicHatDowngraded = SkinTypes.HAT.equals(itemType) && quality == mythic;
                if (quality == legendary || isMythicHatDowngraded) {
                    out.add(new CrateRewardEntry(itemType + "/" + skinName, legendary));
                }
            }
        }
        return out;
    }

    /**
     * 红石箱子（神话）默认皮肤列表：
     * - 仅收录神话（{@code UNBELIEVABLE}）品质；
     * - 排除传承 4 款（{@code LEGACY}）、RSH12 / 沙鹰、猫猫饰品、所有帽子与内部双形态变体。
     */
    public static List<String> defaultRedstonePool() {
        List<String> out = new ArrayList<>();
        int mythic = QualityColor.UNBELIEVABLE.ordinal();

        for (Map.Entry<String, HashMap<String, ItemSkinManager.Skin>> typeEntry : ItemSkinManager.getSkins().entrySet()) {
            String itemType = typeEntry.getKey();
            if (SkinTypes.HAT.equals(itemType)) continue; // 神话帽子降级进黄金箱子
            List<String> skinNames = new ArrayList<>(typeEntry.getValue().keySet());
            Collections.sort(skinNames);
            for (String skinName : skinNames) {
                if (isExcludedFromCrates(itemType, skinName)) continue;
                ItemSkinManager.Skin skin = typeEntry.getValue().get(skinName);
                if (skin == null) continue;
                int quality = ItemSkinManager.qualityFromColor(skin.getColor());
                if (quality == mythic) {
                    out.add(itemType + "/" + skinName);
                }
            }
        }
        return out;
    }

    /**
     * 红石箱子（神话）：优先从 {@link RedstoneCratePoolManager} 读取管理员 GUI 自定义奖池，
     * 首次未配置时自动使用 {@link #defaultRedstonePool()}。
     */
    private static List<CrateRewardEntry> collectRedstoneCrateEntries() {
        List<CrateRewardEntry> out = new ArrayList<>();
        int mythic = QualityColor.UNBELIEVABLE.ordinal();
        List<String> configured = RedstoneCratePoolManager.getInstance().currentPool();
        for (String id : configured) {
            if (id != null && !id.isBlank()) {
                out.add(new CrateRewardEntry(id, mythic));
            }
        }
        return out;
    }

    /**
     * 音乐盒箱子：全部已注册音乐盒。
     */
    private static List<CrateRewardEntry> collectMusicCrateEntries() {
        List<CrateRewardEntry> out = new ArrayList<>();
        int quality = QualityColor.RARE.ordinal();
        for (MusicBox box : MusicBoxRegistry.getAll()) {
            out.add(new CrateRewardEntry("musicbox/" + box.id(), quality));
        }
        return out;
    }

    /**
     * 贴纸箱子：全部已注册贴纸。
     */
    private static List<CrateRewardEntry> collectStickerCrateEntries() {
        List<CrateRewardEntry> out = new ArrayList<>();
        int quality = QualityColor.RARE.ordinal();
        for (StickerCatalog.Sticker sticker : StickerCatalog.all()) {
            out.add(new CrateRewardEntry("sticker/" + sticker.id(), quality));
        }
        return out;
    }

    /**
     * 默认的当期 1% 神话饰品候选池（管理员可在后台 GUI 自由增删任何饰品/皮肤）。
     */
    public static List<String> defaultFeaturedMythicPool() {
        return defaultRedstonePool();
    }

    /**
     * 返回管理员 GUI 可勾选的全部合法皮肤/饰品 ID（跳过 default、测试皮肤和内部双形态变体）。
     */
    public static List<String> allAdminSelectableSkins() {
        List<String> list = new ArrayList<>();
        for (Map.Entry<String, HashMap<String, ItemSkinManager.Skin>> typeEntry : ItemSkinManager.getSkins().entrySet()) {
            String itemType = typeEntry.getKey();
            for (String skinName : typeEntry.getValue().keySet()) {
                if ("default".equalsIgnoreCase(skinName)) continue;
                String fullId = itemType + "/" + skinName;
                if ("knife/testofknifeskin".equals(fullId)) continue;
                if (isDualFormVariant(itemType, skinName)) continue;
                list.add(fullId);
            }
        }
        list.sort((a, b) -> {
            int qa = qualityOf(a);
            int qb = qualityOf(b);
            if (qa != qb) return Integer.compare(qb, qa);
            return a.compareTo(b);
        });
        return list;
    }

    private static int qualityOf(String fullId) {
        int slash = fullId.indexOf('/');
        if (slash <= 0) return 0;
        int color = ItemSkinManager.getColorFromName(fullId.substring(0, slash), fullId.substring(slash + 1));
        int q = ItemSkinManager.qualityFromColor(color);
        return Math.max(0, q);
    }
}
