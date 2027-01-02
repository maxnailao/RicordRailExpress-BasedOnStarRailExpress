package io.wifi.starrailexpress.cca;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.content.sticker.StickerCatalog;
import io.wifi.starrailexpress.content.sticker.StickerPlacement;
import io.wifi.starrailexpress.data.AmethystScytheMigration;
import org.agmas.noellesroles.cs2.crate.CrateRegistry;
import net.minecraft.nbt.StringTag;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.NotNull;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * CCA 组件：CS2 风格仓库系统
 * <p>
 * 存储玩家的箱子、钥匙、货币和箱子掉落累积概率。
 * </p>
 * <p>回退策略：整个文件删除即可，不影响其他模块。</p>
 */
public class CS2InventoryComponent implements AutoSyncedComponent, ServerTickingComponent {

    public static final ComponentKey<CS2InventoryComponent> KEY = ComponentRegistry.getOrCreate(
            SRE.id("cs2_inventory"), CS2InventoryComponent.class);

    private final Player player;
    private boolean syncPending;

    /** 玩家拥有的箱子 {boxId: count} */
    private final Map<String, Integer> boxes = new ConcurrentHashMap<>();

    /** 玩家拥有的钥匙 {keyId: count} */
    private final Map<String, Integer> keys = new ConcurrentHashMap<>();

    /** 玩家拥有的皮肤 {skinId(itemType/skinName): count} */
    private final Map<String, Integer> skins = new ConcurrentHashMap<>();

    // 永久解锁，不计入可交易、可出售的皮肤数量。
    private final Set<String> stickers = ConcurrentHashMap.newKeySet();

    public boolean hasSticker(String id) {
        return id != null && stickers.contains(id);
    }

    public boolean ownsStickers(List<StickerPlacement> placements) {
        for (int i = 0; i < placements.size(); i++) {
            if (!hasSticker(placements.get(i).id())) return false;
        }
        return true;
    }

    public boolean unlockSticker(String id) {
        if (!StickerCatalog.isValid(id)) throw new IllegalArgumentException("Unknown sticker " + id);
        if (!stickers.add(id)) return false;
        sync();
        return true;
    }

    /** 批量解锁只同步一次，返回本次新增的贴纸数量。 */
    public int unlockAllStickers() {
        int added = 0;
        for (var sticker : StickerCatalog.all()) {
            if (stickers.add(sticker.id())) added++;
        }
        if (added > 0) sync();
        return added;
    }

    /** 玩家拥有的音乐盒 {musicBoxId: count} */
    private final Map<String, Integer> musicBoxes = new ConcurrentHashMap<>();

    /** 箱子掉落累积概率（百分比，初始10，每次未掉落+5） */
    private int boxDropChance = 10;

    /** 神话碎片数量（每开 1 个箱子获得 1 枚，用于神话商店兑换） */
    private int mythicShards = 0;

    /**
     * 收藏的物品键（{@code type/id}，如 {@code hat/hat_ricord_t7}、{@code box/hat_box}）。
     * <p>收藏的物品在仓库里排在前面，且在取消收藏前**无法销毁**。
     */
    private final Set<String> favorites = ConcurrentHashMap.newKeySet();

    /** 收藏键的构造规则：type + "/" + id（皮肤本身就是 itemType/skinName，直接拼） */
    public static String favoriteKey(String type, String id) {
        return type + "/" + id;
    }

    public Set<String> getFavorites() {
        return java.util.Collections.unmodifiableSet(favorites);
    }

    public boolean isFavorite(String type, String id) {
        return favorites.contains(favoriteKey(type, id));
    }

    /**
     * 切换收藏状态。
     *
     * @return 切换后是否处于收藏状态
     */
    public boolean toggleFavorite(String type, String id) {
        String key = favoriteKey(type, id);
        boolean nowFavorited;
        if (favorites.contains(key)) {
            favorites.remove(key);
            nowFavorited = false;
        } else {
            favorites.add(key);
            nowFavorited = true;
        }
        sync();
        return nowFavorited;
    }

    public CS2InventoryComponent(Player player) {
        this.player = player;
    }

    // ── 箱子操作 ──

    public Map<String, Integer> getBoxes() {
        return Collections.unmodifiableMap(boxes);
    }

    public int getBoxCount(String boxId) {
        return boxes.getOrDefault(boxId, 0);
    }

    public void addBox(String boxId, int count) {
        if (count <= 0 || !CrateRegistry.isValidBoxId(boxId)) return;
        boxes.merge(boxId, count, Integer::sum);
        sync();
    }

    public boolean removeBox(String boxId, int count) {
        int current = boxes.getOrDefault(boxId, 0);
        if (current < count) return false;
        int remaining = current - count;
        if (remaining <= 0) {
            boxes.remove(boxId);
        } else {
            boxes.put(boxId, remaining);
        }
        sync();
        return true;
    }

    // ── 钥匙操作 ──

    public Map<String, Integer> getKeys() {
        return Collections.unmodifiableMap(keys);
    }

    public int getKeyCount(String keyId) {
        return keys.getOrDefault(keyId, 0);
    }

    public void addKey(String keyId, int count) {
        if (count <= 0 || !CrateRegistry.isValidKeyId(keyId)) return;
        keys.merge(keyId, count, Integer::sum);
        sync();
    }

    /**
     * 销毁所有已废弃的旧箱子、旧钥匙及其收藏记录。
     *
     * @return 被清理的旧条目总数
     */
    public int purgeLegacyCratesAndKeys() {
        int removed = 0;
        var boxIt = boxes.entrySet().iterator();
        while (boxIt.hasNext()) {
            var e = boxIt.next();
            if (!CrateRegistry.isValidBoxId(e.getKey()) || e.getValue() == null || e.getValue() <= 0) {
                boxIt.remove();
                removed++;
            }
        }
        var keyIt = keys.entrySet().iterator();
        while (keyIt.hasNext()) {
            var e = keyIt.next();
            if (!CrateRegistry.isValidKeyId(e.getKey()) || e.getValue() == null || e.getValue() <= 0) {
                keyIt.remove();
                removed++;
            }
        }
        var favIt = favorites.iterator();
        while (favIt.hasNext()) {
            String fav = favIt.next();
            if (fav.startsWith("box/") && !CrateRegistry.isValidBoxId(fav.substring(4))) {
                favIt.remove();
                removed++;
            } else if (fav.startsWith("key/") && !CrateRegistry.isValidKeyId(fav.substring(4))) {
                favIt.remove();
                removed++;
            }
        }
        if (removed > 0) {
            sync();
        }
        return removed;
    }

    public boolean removeKey(String keyId, int count) {
        int current = keys.getOrDefault(keyId, 0);
        if (current < count) return false;
        int remaining = current - count;
        if (remaining <= 0) {
            keys.remove(keyId);
        } else {
            keys.put(keyId, remaining);
        }
        sync();
        return true;
    }

    // ── 皮肤操作 ──

    public Map<String, Integer> getSkins() {
        return Collections.unmodifiableMap(skins);
    }

    public int getSkinCount(String skinId) {
        return skins.getOrDefault(skinId, 0);
    }

    public void addSkin(String skinId, int count) {
        if (count <= 0) return;
        skins.merge(skinId, count, Integer::sum);
        sync();
    }

    /**
     * 批量添加皮肤（各 1 个，仅同步一次，用于指令批量发放等场景）
     */
    public void addSkins(java.util.Collection<String> skinIds) {
        boolean changed = false;
        for (String skinId : skinIds) {
            skins.merge(skinId, 1, Integer::sum);
            changed = true;
        }
        if (changed) {
            sync();
        }
    }

    public boolean removeSkin(String skinId, int count) {
        int current = skins.getOrDefault(skinId, 0);
        if (current < count) return false;
        int remaining = current - count;
        if (remaining <= 0) {
            skins.remove(skinId);
        } else {
            skins.put(skinId, remaining);
        }
        sync();
        return true;
    }

    public boolean hasSkin(String skinId) {
        return skins.getOrDefault(skinId, 0) > 0;
    }

    // ── 音乐盒操作 ──

    public Map<String, Integer> getMusicBoxes() {
        return Collections.unmodifiableMap(musicBoxes);
    }

    public int getMusicBoxCount(String boxId) {
        return musicBoxes.getOrDefault(boxId, 0);
    }

    public void addMusicBox(String boxId, int count) {
        if (count <= 0) return;
        musicBoxes.merge(boxId, count, Integer::sum);
        sync();
    }

    public boolean removeMusicBox(String boxId, int count) {
        int current = musicBoxes.getOrDefault(boxId, 0);
        if (current < count) return false;
        int remaining = current - count;
        if (remaining <= 0) {
            musicBoxes.remove(boxId);
        } else {
            musicBoxes.put(boxId, remaining);
        }
        sync();
        return true;
    }

    public boolean hasMusicBox(String boxId) {
        return musicBoxes.getOrDefault(boxId, 0) > 0;
    }

    // ── 箱子掉落概率 ──

    public int getBoxDropChance() {
        return boxDropChance;
    }

    public void setBoxDropChance(int chance) {
        this.boxDropChance = Math.max(0, chance);
    }

    /**
     * 增加掉落概率（未掉落时累加）
     */
    public void addBoxDropChance(int delta) {
        this.boxDropChance = Math.max(0, this.boxDropChance + delta);
    }

    /**
     * 重置掉落概率为初始值
     */
    public void resetBoxDropChance() {
        this.boxDropChance = 10;
    }

    // ── 神话碎片 ──

    /** 神话商店默认参考售价（具体商品与价格由管理员 GUI 动态配置） */
    public static final int MYTHIC_SKIN_SHARD_PRICE = 150;

    /** 出售一款神话品质皮肤获得的神话碎片 */
    public static final int MYTHIC_SHARD_SELL_AMOUNT = 125;

    public int getMythicShards() {
        return mythicShards;
    }

    public void addMythicShards(int count) {
        if (count <= 0) return;
        this.mythicShards += count;
    }

    /**
     * 消费神话碎片（供后续兑换所使用）。余额不足时返回 false 且不扣减。
     */
    public boolean spendMythicShards(int count) {
        if (count <= 0) return false;
        if (this.mythicShards < count) return false;
        this.mythicShards -= count;
        return true;
    }

    // ── 同步 ──

    @Override
    public boolean shouldSyncWith(ServerPlayer recipient) {
        return recipient == player;
    }

    // 一次开箱会连续扣箱子、钥匙、发放奖励并更新保底，只向本人发送本刻最终的仓库。
    public void sync() {
        syncPending = true;
    }

    @Override
    public void serverTick() {
        if (syncPending) {
            syncPending = false;
            KEY.sync(player);
        }
    }

    // ── NBT 持久化 ──

    @Override
    public void writeToNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        // 箱子
        CompoundTag boxesTag = new CompoundTag();
        for (Map.Entry<String, Integer> entry : boxes.entrySet()) {
            boxesTag.putInt(entry.getKey(), entry.getValue());
        }
        tag.put("Boxes", boxesTag);

        // 钥匙
        CompoundTag keysTag = new CompoundTag();
        for (Map.Entry<String, Integer> entry : keys.entrySet()) {
            keysTag.putInt(entry.getKey(), entry.getValue());
        }
        tag.put("Keys", keysTag);

        // 皮肤
        CompoundTag skinsTag = new CompoundTag();
        for (Map.Entry<String, Integer> entry : skins.entrySet()) {
            skinsTag.putInt(entry.getKey(), entry.getValue());
        }
        tag.put("Skins", skinsTag);

        // 音乐盒
        CompoundTag musicTag = new CompoundTag();
        for (Map.Entry<String, Integer> entry : musicBoxes.entrySet()) {
            musicTag.putInt(entry.getKey(), entry.getValue());
        }
        tag.put("MusicBoxes", musicTag);
        ListTag stickerTag = new ListTag();
        stickers.forEach(id -> stickerTag.add(StringTag.valueOf(id)));
        tag.put("UnlockedStickers", stickerTag);

        tag.putInt("BoxDropChance", boxDropChance);
        tag.putInt("MythicShards", mythicShards);

        // 收藏（用字符串列表，顺序无关）
        net.minecraft.nbt.ListTag favTag = new net.minecraft.nbt.ListTag();
        for (String key : favorites) {
            favTag.add(net.minecraft.nbt.StringTag.valueOf(key));
        }
        tag.put("Favorites", favTag);
    }

    @Override
    public void readFromNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        boxes.clear();
        if (tag.contains("Boxes", Tag.TAG_COMPOUND)) {
            CompoundTag boxesTag = tag.getCompound("Boxes");
            for (String key : boxesTag.getAllKeys()) {
                int count = boxesTag.getInt(key);
                if (count > 0 && CrateRegistry.isValidBoxId(key)) {
                    boxes.put(key, count);
                }
            }
        }

        keys.clear();
        if (tag.contains("Keys", Tag.TAG_COMPOUND)) {
            CompoundTag keysTag = tag.getCompound("Keys");
            for (String key : keysTag.getAllKeys()) {
                int count = keysTag.getInt(key);
                if (count > 0 && CrateRegistry.isValidKeyId(key)) {
                    keys.put(key, count);
                }
            }
        }

        skins.clear();
        if (tag.contains("Skins", Tag.TAG_COMPOUND)) {
            CompoundTag skinsTag = tag.getCompound("Skins");
            for (String key : skinsTag.getAllKeys()) {
                skins.merge(AmethystScytheMigration.inventoryKey(key), skinsTag.getInt(key), Integer::sum);
            }
        }

        stickers.clear();
        for (Tag entry : tag.getList("UnlockedStickers", Tag.TAG_STRING)) {
            String id = entry.getAsString();
            if (StickerCatalog.isValid(id)) stickers.add(id);
        }
        musicBoxes.clear();
        if (tag.contains("MusicBoxes", Tag.TAG_COMPOUND)) {
            CompoundTag musicTag = tag.getCompound("MusicBoxes");
            for (String key : musicTag.getAllKeys()) {
                musicBoxes.put(key, musicTag.getInt(key));
            }
        }

        boxDropChance = tag.contains("BoxDropChance") ? tag.getInt("BoxDropChance") : 10;
        mythicShards = tag.contains("MythicShards") ? tag.getInt("MythicShards") : 0;

        favorites.clear();
        if (tag.contains("Favorites", Tag.TAG_LIST)) {
            net.minecraft.nbt.ListTag favTag = tag.getList("Favorites", Tag.TAG_STRING);
            for (int i = 0; i < favTag.size(); i++) {
                String key = favTag.getString(i);
                if (key.isEmpty()) continue;
                if (key.startsWith("box/") && !CrateRegistry.isValidBoxId(key.substring(4))) continue;
                if (key.startsWith("key/") && !CrateRegistry.isValidKeyId(key.substring(4))) continue;
                favorites.add(AmethystScytheMigration.inventoryKey(key));
            }
        }
    }

    // AutoSyncedComponent 默认使用 writeToNbt/readFromNbt 进行同步
}
