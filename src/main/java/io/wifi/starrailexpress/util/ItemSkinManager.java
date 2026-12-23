package io.wifi.starrailexpress.util;

import io.wifi.starrailexpress.cca.ExtraSlotComponent;
import io.wifi.starrailexpress.cca.SREPlayerSkinsComponent;
import io.wifi.starrailexpress.content.item.Colors;
import io.wifi.starrailexpress.content.item.SkinableItem;
import io.wifi.starrailexpress.content.sticker.StickerHelper;
import io.wifi.starrailexpress.data.PlayerEconomyManager;
import io.wifi.starrailexpress.index.SREDataComponentTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.awt.*;
import java.util.HashMap;
import java.util.Locale;

/**
 * 皮肤管理工具类，用于处理物品皮肤相关的操作
 */
public class ItemSkinManager {
    public static class Skin {
        public final int color;
        public final String tooltipName;

        Skin(int color, String tooltipName) {
            this.color = color;
            this.tooltipName = tooltipName;
        }

        public String getName() {
            return this.tooltipName.toLowerCase(Locale.ROOT);
        }

        public int getColor() {
            return this.color;
        }

        public static Skin fromString(String itemType, String name) {
            // name 为 null 表示 stack 无皮肤组件（如护甲架/他人手持的普通武器），
            // 返回 null 让调用方回退默认模型，避免 toLowerCase 空指针崩溃
            if (name == null) {
                return null;
            }
            if (!skinMap.containsKey(itemType)) {
                return null;
            }
            var childSkinMap = skinMap.get(itemType);
            if (childSkinMap.containsKey(name.toLowerCase(Locale.ROOT))) {
                return childSkinMap.get(name.toLowerCase(Locale.ROOT));
            }
            return childSkinMap.get("default");
        }

        // public static Skin getNext(Skin skin) {
        // Skin[] values = Skin.values();
        // return values[(skin.ordinal() + 1) % values.length];
        // }
    }

    public enum QualityColor {
        COMMON(new Color(0xFFEEEEEE).getRGB()),
        UNCOMMON(new Color(0xFF33FF55).getRGB()),
        RARE(new Color(0xFFAAAAFF).getRGB()),
        EPIC(new Color(0xFFAA55FF).getRGB()),
        LEGENDARY(new Color(0xFFFFAA55).getRGB()),
        UNBELIEVABLE(new Color(0xFFFF3F3F).getRGB()),
        LEGACY(new Color(0xFF8B7A2E).getRGB());

        QualityColor(int i) {
            color = i;
        }

        private final int color;

        public int getColor() {
            return color;
        }
    }

    public static Skin getSkinFromName(String itemType, String name) {
        if (name == null) {
            return null;
        }
        if (!skinMap.containsKey(itemType)) {
            return null;
        }
        var childSkinMap = skinMap.get(itemType);
        if (childSkinMap.containsKey(name.toLowerCase(Locale.ROOT))) {
            return childSkinMap.get(name.toLowerCase(Locale.ROOT));
        }
        return childSkinMap.get("default");
    }

    public static int getColorFromName(String itemType, String skinName) {
        Skin skin = getSkinFromName(itemType, skinName);
        if (skin == null) {
            return -1;
        }
        return skin.getColor();
    }

    /**
     * 将皮肤颜色映射为品质档位（0~5），顺序与 {@link QualityColor} 一致。
     * 未匹配到任何已知品质颜色时返回 -1。
     */
    public static int qualityFromColor(int color) {
        int argb = color | 0xFF000000;
        QualityColor[] values = QualityColor.values();
        for (int i = 0; i < values.length; i++) {
            if ((values[i].getColor() | 0xFF000000) == argb) {
                return i;
            }
        }
        return -1;
    }

    public static class KnifeSkin {
        public static final Skin DEFAULT_SKIN = new Skin(Colors.LIGHT_GRAY, "default");
    }

    // Revolver skins
    public static class RevolverSkin {
        public static final Skin REVOLVER_DEFAULT_SKIN = new Skin(Colors.GRAY, "default");
    }

    // Grenade skins
    public static class GrenadeSkin {
        public static final Skin GRENADE_DEFAULT_SKIN = new Skin(Colors.GRAY, "default");
    }

    // Bat skins
    public static class BatSkin {
        public static final Skin BAT_DEFAULT_SKIN = new Skin(Colors.GRAY, "default");
    }

    // Hat skins
    public static class HatSkin {
        public static final Skin HAT_DEFAULT_SKIN = new Skin(Colors.GRAY, "default");
    }

    // Back accessory skins (背饰)
    public static class BackSkin {
        public static final Skin BACK_DEFAULT_SKIN = new Skin(Colors.GRAY, "default");
    }

    public static void registerACustomSkin(String skinType, String skinID, int color) {
        skinMap.putIfAbsent(skinType, new HashMap<>());
        skinMap.get(skinType).put(skinID, new Skin(color, skinID));
        // 分配皮肤整数ID（如未分配），用于网络包的高效同步
        skinIdByTypeMap.computeIfAbsent(skinType, k -> new HashMap<>());
        skinByIdTypeMap.computeIfAbsent(skinType, k -> new HashMap<>());
        if (!skinIdByTypeMap.get(skinType).containsKey(skinID)) {
            int id = skinIdByTypeMap.get(skinType).size();
            skinIdByTypeMap.get(skinType).put(skinID, id);
            skinByIdTypeMap.get(skinType).put(id, skinID);
        }
    }

    /**
     * 获取皮肤类型的整数ID
     */
    public static int getSkinTypeId(String typeName) {
        return skinTypeIdMap.getOrDefault(typeName, -1);
    }

    /**
     * 根据整数ID获取皮肤类型名称
     */
    public static String getSkinTypeById(int id) {
        return skinTypeByIdMap.get(id);
    }

    /**
     * 获取指定类型中皮肤的整数ID
     */
    public static int getSkinId(String typeName, String skinName) {
        HashMap<String, Integer> typeMap = skinIdByTypeMap.get(typeName);
        if (typeMap == null)
            return -1;
        return typeMap.getOrDefault(skinName, -1);
    }

    /**
     * 根据整数ID获取指定类型中皮肤的名称
     */
    public static String getSkinById(String typeName, int id) {
        HashMap<Integer, String> typeMap = skinByIdTypeMap.get(typeName);
        if (typeMap == null)
            return null;
        return typeMap.get(id);
    }

    public static class SkinTypes {
        public static final String KNIFE = "knife";
        public static final String REVOLVER = "revolver";
        public static final String BAT = "bat";
        public static final String GRENADE = "grenade";
        public static final String HAT = "hat";
        // 弓 / 弩 —— 空壳皮肤类型，后续在此类型下注册具体皮肤
        public static final String BOW = "bow";
        public static final String CROSSBOW = "crossbow";
        // 背饰（含分骨骼绑定套装等背部/全身外观配饰）
        public static final String BACK = "back";
    }

    protected static final HashMap<String, HashMap<String, Skin>> skinMap = new HashMap<>();
    // 皮肤类型ID映射（type name → int ID），用于网络包的高效同步
    private static final HashMap<String, Integer> skinTypeIdMap = new HashMap<>();
    // 皮肤类型反向映射（int ID → type name）
    private static final HashMap<Integer, String> skinTypeByIdMap = new HashMap<>();
    // 皮肤名称ID映射（type name → (skin name → int ID)）
    private static final HashMap<String, HashMap<String, Integer>> skinIdByTypeMap = new HashMap<>();
    // 皮肤名称反向映射（type name → (int ID → skin name)）
    private static final HashMap<String, HashMap<Integer, String>> skinByIdTypeMap = new HashMap<>();
    private static int registerId = 0;

    public static void registerType(String skinType) {
        skinTypeIdMap.putIfAbsent(skinType, registerId);
        skinTypeByIdMap.putIfAbsent(registerId, skinType);
        skinIdByTypeMap.putIfAbsent(skinType, new HashMap<>());
        skinByIdTypeMap.putIfAbsent(skinType, new HashMap<>());
        skinMap.putIfAbsent(skinType, new HashMap<>());
        registerId++;
    }

    static {
        // 初始化皮肤类型ID映射（顺序固定，确保服务端和客户端一致）
        // ⚠️ 新类型只能追加到末尾：整数 ID 由注册顺序决定，客户端/服务端必须一致，
        //    插入中间会导致所有皮肤的网络同步错位。
        String[] typeOrder = { SkinTypes.KNIFE, SkinTypes.REVOLVER, SkinTypes.BAT, SkinTypes.GRENADE,
                SkinTypes.HAT, SkinTypes.BOW, SkinTypes.CROSSBOW, SkinTypes.BACK };
        for (int i = 0; i < typeOrder.length; i++) {
            registerType(typeOrder[i]);
        }
        // 更新：可以不提供默认材质
    }

    public static ResourceLocation getResourceLocationOfItem(Item item) {
        return BuiltInRegistries.ITEM.getKey(item);
    }

    public static HashMap<String, Skin> getSkins(Item it) {
        var itr = getResourceLocationOfItem(it);
        String itemName = null;
        if (itr != null) {
            itemName = itr.getPath();
        }
        return skinMap.getOrDefault(itemName, new HashMap<>());
    }

    public static HashMap<String, Skin> getSkins(String itemName) {
        return skinMap.getOrDefault(itemName, new HashMap<>());
    }

    public static HashMap<String, HashMap<String, Skin>> getSkins() {
        return skinMap;
    }

    public static Integer getLootChance(Player player) {
        return PlayerEconomyManager.getLootChance(player);
    }

    public static void addLootChance(Player player, Integer chance) {
        PlayerEconomyManager.addLootChance(player, chance == null ? 0 : chance);
    }

    public static Integer getCoinNum(Player player) {
        return PlayerEconomyManager.getCoinNum(player);
    }

    public static void addCoinNum(Player player, Integer num) {
        PlayerEconomyManager.addCoinNum(player, num == null ? 0 : num);
    }

    /**
     * 获取玩家当前装备的皮肤名称
     *
     * @param player    玩家
     * @param itemStack 物品堆栈
     * @return 皮肤名称
     */
    public static String getEquippedSkin(Player player, ItemStack itemStack) {
        // ItemStack数据优先级高于玩家自身
        if (itemStack.has(SREDataComponentTypes.SKIN)) {
            return itemStack.get(SREDataComponentTypes.SKIN);
        }
        return PlayerEconomyManager.getEquippedSkin(player, itemStack);
    }

    /**
     * 设置玩家当前装备的皮肤
     *
     * @param player    玩家
     * @param itemStack 物品堆栈
     * @param skinName  皮肤名称
     */
    public static void setEquippedSkin(Player player, ItemStack itemStack, String skinName) {
        String itemTypeName = getItemTypeName(itemStack);
        PlayerEconomyManager.setEquippedSkinForItemType(player, itemTypeName, skinName);
        // 同步更新 CCA 组件
        if (player instanceof ServerPlayer serverPlayer) {
            SREPlayerSkinsComponent.KEY.get(serverPlayer).setEquippedSkinForItemType(itemTypeName, skinName);
        }
    }

    /**
     * 检查玩家是否解锁了某个皮肤
     *
     * @param player    玩家
     * @param itemStack 物品堆栈
     * @param skinName  皮肤名称
     * @return 是否解锁
     */
    public static boolean isSkinUnlocked(Player player, ItemStack itemStack, String skinName) {
        return PlayerEconomyManager.isSkinUnlocked(player, itemStack, skinName);

    }

    /** 按皮肤类型检查解锁状态；帽子等没有固定装备物品的皮肤必须使用此入口。 */
    public static boolean isSkinUnlockedForItemType(Player player, String itemTypeName, String skinName) {
        return PlayerEconomyManager.isSkinUnlockedForItemType(player, itemTypeName, skinName);
    }

    /**
     * 解锁皮肤给玩家
     *
     * @param player    玩家
     * @param itemStack 物品堆栈
     * @param skinName  皮肤名称
     */
    public static void unlockSkin(Player player, ItemStack itemStack, String skinName) {
        PlayerEconomyManager.unlockSkin(player, itemStack, skinName);
    }

    /**
     * 锁定皮肤（移除解锁状态）
     *
     * @param player    玩家
     * @param itemStack 物品堆栈
     * @param skinName  皮肤名称
     */
    public static void lockSkin(Player player, ItemStack itemStack, String skinName) {
        PlayerEconomyManager.lockSkinForItemType(player, getItemTypeName(itemStack), skinName);
    }

    /**
     * 解锁指定物品类型的皮肤
     *
     * @param player       玩家
     * @param itemTypeName 物品类型名称
     * @param skinName     皮肤名称
     */
    public static void sync(Player player) {
        PlayerEconomyManager.flushBlocking(player.getUUID());
        // 同步 CCA 组件到客户端
        if (player instanceof ServerPlayer serverPlayer) {
            SREPlayerSkinsComponent.KEY.sync(serverPlayer);
        }
    }

    public static void unlockSkinForItemTypeNoSync(Player player, String itemTypeName, String skinName) {
        PlayerEconomyManager.unlockSkinForItemType(player, itemTypeName, skinName);
        // 同步更新 CCA 组件
        if (player instanceof ServerPlayer serverPlayer) {
            SREPlayerSkinsComponent.KEY.get(serverPlayer).unlockSkinForItemType(itemTypeName, skinName);
        }
    }

    public static void unlockSkinForItemType(Player player, String itemTypeName, String skinName) {
        PlayerEconomyManager.unlockSkinForItemType(player, itemTypeName, skinName);
        // 同步更新 CCA 组件
        if (player instanceof ServerPlayer serverPlayer) {
            SREPlayerSkinsComponent.KEY.get(serverPlayer).unlockSkinForItemType(itemTypeName, skinName);
        }
    }

    /**
     * 设置指定物品类型的装备皮肤
     *
     * @param player       玩家
     * @param itemTypeName 物品类型名称
     * @param skinName     皮肤名称
     */
    public static void setEquippedSkinForItemType(Player player, String itemTypeName, String skinName) {
        PlayerEconomyManager.setEquippedSkinForItemType(player, itemTypeName, skinName);
        // 同步更新 CCA 组件
        if (player instanceof ServerPlayer serverPlayer) {
            SREPlayerSkinsComponent.KEY.get(serverPlayer).setEquippedSkinForItemType(itemTypeName, skinName);
            syncInventoryWeaponSkins(serverPlayer, itemTypeName);
        }
        // 帽子与背饰皮肤无物品载体，需通过实体数据同步给其他客户端
        PlayerHatSync.onSkinEquipped(player, itemTypeName, skinName);
        PlayerBackSync.onSkinEquipped(player, itemTypeName, skinName);
    }

    /**
     * 将玩家当前装备的皮肤与贴纸同步到指定武器物品栈（服务端权威入口）：
     * <ul>
     *   <li>{@code forceOverwrite = false}（玩家刚获得武器进入背包/额外槽时调用）：
     *       仅对无皮肤或 {@code "default"} 的新武器写入玩家当前装备的皮肤与贴纸；
     *       保留他人掉落武器上已有的非默认皮肤，不覆盖。</li>
     *   <li>{@code forceOverwrite = true}（玩家在仓库/图鉴主动切换或卸下皮肤时调用）：
     *       强制同步背包/副手/额外槽内所有同大类武器为最新皮肤；切回 {@code "default"} 时清空组件保持原版洁净。</li>
     * </ul>
     *
     * @return 物品栈上的皮肤或贴纸组件是否发生变化
     */
    public static boolean applyEquippedSkinToStack(ServerPlayer player, ItemStack stack, boolean forceOverwrite) {
        if (player == null || stack == null || stack.isEmpty() || !(stack.getItem() instanceof SkinableItem skinable)) {
            return false;
        }
        String skinType = skinable.getItemSkinType();
        if (skinType == null || skinType.isBlank()) {
            return false;
        }
        String normalizedType = skinType.toLowerCase(Locale.ROOT);
        String current = stack.get(SREDataComponentTypes.SKIN);
        boolean hasCustomSkin = current != null && !current.isBlank() && !"default".equalsIgnoreCase(current);
        if (!forceOverwrite && hasCustomSkin) {
            return false;
        }

        String equipped = PlayerEconomyManager.getEquippedSkinForItemType(player, normalizedType);
        if (equipped == null || equipped.isBlank()) {
            equipped = "default";
        }
        boolean isDefault = "default".equalsIgnoreCase(equipped);

        if (isDefault) {
            boolean changed = false;
            if (current != null) {
                stack.remove(SREDataComponentTypes.SKIN);
                changed = true;
            }
            if (forceOverwrite && stack.has(SREDataComponentTypes.STICKERS)) {
                StickerHelper.clear(stack);
                changed = true;
            }
            return changed;
        }

        boolean changed = false;
        if (!equipped.equals(current)) {
            stack.set(SREDataComponentTypes.SKIN, equipped);
            changed = true;
        }
        if (forceOverwrite || !stack.has(SREDataComponentTypes.STICKERS)) {
            var layout = SREPlayerSkinsComponent.KEY.get(player)
                    .getStickerLayout(normalizedType + "/" + equipped);
            if (!layout.isEmpty()) {
                StickerHelper.set(stack, layout);
                changed = true;
            } else if (forceOverwrite && stack.has(SREDataComponentTypes.STICKERS)) {
                StickerHelper.clear(stack);
                changed = true;
            }
        }
        return changed;
    }

    /**
     * 刷新玩家整个背包（主背包 0..35、副手以及 {@link ExtraSlotComponent} 额外槽）内所有匹配大类的武器皮肤。
     *
     * @param onlySkinType 仅刷新指定大类（如 {@code "revolver"} / {@code "knife"}）；传 {@code null} 则刷新全部大类
     */
    public static void syncInventoryWeaponSkins(ServerPlayer player, @Nullable String onlySkinType) {
        if (player == null) {
            return;
        }
        String targetType = (onlySkinType == null || onlySkinType.isBlank())
                ? null : PlayerEconomyManager.normalizeItemName(onlySkinType).toLowerCase(Locale.ROOT);

        var inv = player.getInventory();
        for (int i = 0; i < inv.items.size(); i++) {
            ItemStack stack = inv.items.get(i);
            if (matchesSkinType(stack, targetType)) {
                applyEquippedSkinToStack(player, stack, true);
            }
        }
        for (int i = 0; i < inv.offhand.size(); i++) {
            ItemStack stack = inv.offhand.get(i);
            if (matchesSkinType(stack, targetType)) {
                applyEquippedSkinToStack(player, stack, true);
            }
        }
        ExtraSlotComponent extra = ExtraSlotComponent.KEY.get(player);
        if (extra != null && !extra.SLOTS.isEmpty()) {
            boolean anyExtraChanged = false;
            for (var entry : extra.SLOTS.entrySet()) {
                ItemStack stack = entry.getValue();
                if (matchesSkinType(stack, targetType) && applyEquippedSkinToStack(player, stack, true)) {
                    extra.needSync.put(entry.getKey(), true);
                    anyExtraChanged = true;
                }
            }
            if (anyExtraChanged) {
                extra.sync();
            }
        }
    }

    private static boolean matchesSkinType(ItemStack stack, @Nullable String targetType) {
        if (stack == null || stack.isEmpty() || !(stack.getItem() instanceof SkinableItem skinable)) {
            return false;
        }
        String type = skinable.getItemSkinType();
        if (type == null || type.isBlank()) {
            return false;
        }
        return targetType == null || targetType.equalsIgnoreCase(type);
    }

    /**
     * 从物品堆栈获取物品皮肤大类名称（优先读取 {@link SkinableItem#getItemSkinType()}，
     * 确保巡警手枪/警长左轮/制式左轮/跟踪者小刀等所有变体武器统一归入对应大类）。
     *
     * @param itemStack 物品堆栈
     * @return 物品类型名称
     */
    public static String getItemTypeName(ItemStack itemStack) {
        Item item = itemStack.getItem();
        if (item instanceof SkinableItem skinable) {
            String skinType = skinable.getItemSkinType();
            if (skinType != null && !skinType.isBlank()) {
                return skinType.toLowerCase(Locale.ROOT);
            }
        }
        String itemId = BuiltInRegistries.ITEM.getKey(item).getPath();
        return itemId.toLowerCase(Locale.ROOT);
    }
}
