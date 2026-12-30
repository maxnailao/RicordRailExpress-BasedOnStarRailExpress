package org.agmas.noellesroles.cs2;

import io.wifi.starrailexpress.cca.CS2InventoryComponent;
import io.wifi.starrailexpress.cca.SREPlayerSkinsComponent;
import io.wifi.starrailexpress.content.musicbox.MusicBoxPlayerComponent;
import io.wifi.starrailexpress.data.PlayerEconomyManager;
import io.wifi.starrailexpress.util.ItemSkinManager;
import io.wifi.starrailexpress.util.ItemSkinManager.QualityColor;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.cs2.crate.CrateDefinition;
import org.agmas.noellesroles.cs2.crate.CrateRegistry;
import org.agmas.noellesroles.cs2.crate.MythicQuotaService;
import org.agmas.noellesroles.cs2.crate.WeeklyMythicQuotaManager;
import org.agmas.noellesroles.cs2.network.MythicDropAnnounceS2CPayload;
import org.agmas.noellesroles.utils.Pair;

import java.util.*;

/**
 * CS2 箱子管理器（基于 {@link CrateRegistry} 动态构建 8 类标准箱子，按当期概率和每周配额抽取神话饰品）。
 */
public class CS2BoxManager {

    private static CS2BoxManager instance;

    /** 所有已加载的标准箱子配置 {boxId: config} */
    private final Map<String, CS2BoxConfig> boxConfigs = new LinkedHashMap<>();

    private CS2BoxManager() {
        reload();
    }

    public static CS2BoxManager getInstance() {
        if (instance == null) {
            instance = new CS2BoxManager();
        }
        return instance;
    }

    /**
     * 重新从 {@link CrateRegistry} 动态构建全部标准箱子奖池。
     */
    public void reload() {
        boxConfigs.clear();
        for (CrateDefinition def : CrateRegistry.all()) {
            CS2BoxConfig config = def.toBoxConfig();
            boxConfigs.put(def.id(), config);
            int totalEntries = config.getCommonSkins().size()
                    + config.getUncommonSkins().size()
                    + config.getRareSkins().size()
                    + config.getEpicSkins().size()
                    + config.getLegendarySkins().size()
                    + config.getUnbelievableSkins().size();
            Noellesroles.LOGGER.info("[CS2Box] Registered crate '{}' ({}) -> key '{}', {} pool items",
                    def.id(), def.displayName(), def.keyId(), totalEntries);
        }
    }

    public Collection<CS2BoxConfig> getAllBoxes() {
        return Collections.unmodifiableCollection(boxConfigs.values());
    }

    public CS2BoxConfig getBox(String boxId) {
        return boxConfigs.get(boxId);
    }

    public Set<String> getBoxIds() {
        return Collections.unmodifiableSet(boxConfigs.keySet());
    }

    /**
     * 开箱结果
     */
    public static class BoxRollResult {
        /** 结果品质等级（0=common, 1=uncommon, ..., 5=unbelievable） */
        public final int quality;
        /** 奖励 ID（格式：itemType/skinName、musicbox/id、sticker/id） */
        public final String skinId;
        /** 是否为重复物品 */
        public final boolean isDuplicate;
        /** 是否命中当期神话池并消耗本箱配额 */
        public final boolean mythicBonus;
        /** 本次开箱是否发放了神话碎片（音乐盒箱子不发放） */
        public final boolean shardGranted;

        public BoxRollResult(int quality, String skinId, boolean isDuplicate) {
            this(quality, skinId, isDuplicate, false, false);
        }

        public BoxRollResult(int quality, String skinId, boolean isDuplicate, boolean mythicBonus, boolean shardGranted) {
            this.quality = quality;
            this.skinId = skinId;
            this.isDuplicate = isDuplicate;
            this.mythicBonus = mythicBonus;
            this.shardGranted = shardGranted;
        }
    }

    /**
     * 执行开箱（失败时返回 null 且不扣任何材料）。
     */
    public BoxRollResult openBox(String boxId, ServerPlayer player) {
        if (!CrateRegistry.isValidBoxId(boxId)) {
            Noellesroles.LOGGER.warn("[CS2Box] Rejected legacy/unknown box id '{}' for {}",
                    boxId, player.getName().getString());
            return null;
        }
        CS2BoxConfig config = boxConfigs.get(boxId);
        if (config == null) {
            reload();
            config = boxConfigs.get(boxId);
        }
        if (config == null) {
            Noellesroles.LOGGER.warn("[CS2Box] Box not found: {}", boxId);
            return null;
        }

        CS2InventoryComponent inv = CS2InventoryComponent.KEY.get(player);

        if (inv.getBoxCount(boxId) <= 0) {
            Noellesroles.LOGGER.warn("[CS2Box] Player {} has no box: {}", player.getName().getString(), boxId);
            return null;
        }
        String keyName = config.getKeyName();
        if (keyName != null && !keyName.isEmpty() && inv.getKeyCount(keyName) <= 0) {
            Noellesroles.LOGGER.warn("[CS2Box] Player {} has no key: {}", player.getName().getString(), keyName);
            return null;
        }

        List<Pair<Double, List<String>>> qualityGroups = config.getQualityListGroup();
        if (qualityGroups.isEmpty()) {
            Noellesroles.LOGGER.error("[CS2Box] Box '{}' has no valid quality groups, aborting", boxId);
            return null;
        }

        // 消耗箱子和严格对应的钥匙
        inv.removeBox(boxId, 1);
        if (keyName != null && !keyName.isEmpty()) {
            inv.removeKey(keyName, 1);
        }

        try {
            return rollAndGrant(config, boxId, player, inv);
        } catch (Exception e) {
            inv.addBox(boxId, 1);
            if (keyName != null && !keyName.isEmpty()) {
                inv.addKey(keyName, 1);
            }
            Noellesroles.LOGGER.error("[CS2Box] Error opening box '{}' for player {}, refunded box and key",
                    boxId, player.getName().getString(), e);
            return null;
        }
    }

    private BoxRollResult rollAndGrant(CS2BoxConfig config, String boxId, ServerPlayer player,
                                       CS2InventoryComponent inv) {
        RandomSource random = player.getRandom();
        int mythicQuality = QualityColor.UNBELIEVABLE.ordinal();

        // ── 1) 支持当期池的箱子按配置概率触发神话饰品（按箱子独立每周配额限制） ──
        MythicQuotaService quotaService = WeeklyMythicQuotaManager.getInstance();
        Optional<String> bonusMythic = quotaService.tryRollMythicBonus(boxId, player, random);

        int trueQuality;
        String rewardId;
        boolean mythicBonus = false;

        if (bonusMythic.isPresent()) {
            rewardId = bonusMythic.get();
            trueQuality = mythicQuality;
            mythicBonus = true;
        } else {
            // ── 2) 常规奖池抽取（对非空品质桶做严格权重归一化） ──
            List<Pair<Double, List<String>>> qualityGroups = config.getQualityListGroup();
            double totalProb = 0.0;
            for (Pair<Double, List<String>> g : qualityGroups) {
                totalProb += g.first;
            }
            double roll = random.nextDouble() * totalProb;
            double acc = 0.0;
            int qualityIdx = 0;
            String picked = null;
            for (int i = 0; i < qualityGroups.size(); i++) {
                acc += qualityGroups.get(i).first;
                if (roll < acc) {
                    qualityIdx = i;
                    List<String> skins = qualityGroups.get(i).second;
                    picked = skins.get(random.nextInt(skins.size()));
                    break;
                }
            }
            if (picked == null) {
                qualityIdx = qualityGroups.size() - 1;
                List<String> skins = qualityGroups.get(qualityIdx).second;
                picked = skins.get(random.nextInt(skins.size()));
            }
            rewardId = picked;
            trueQuality = mapToTrueQuality(config, qualityIdx);
        }

        // ── 3) 解锁并入库 ──
        boolean isDuplicate = false;
        String[] parts = rewardId.split("/", 2);
        boolean sticker = parts.length == 2 && "sticker".equals(parts[0]);
        if (sticker) {
            isDuplicate = !inv.unlockSticker(parts[1]);
        } else if (parts.length >= 2 && "musicbox".equals(parts[0])) {
            String musicBoxId = parts[1];
            if (inv.hasMusicBox(musicBoxId)) {
                isDuplicate = true;
            }
            inv.addMusicBox(musicBoxId, 1);
            MusicBoxPlayerComponent.KEY.get(player).addMusicBox(musicBoxId);
        } else if (parts.length >= 2) {
            String itemType = parts[0];
            String skinName = parts[1];
            boolean legacyQuality = (trueQuality == QualityColor.LEGACY.ordinal());
            if (PlayerEconomyManager.isSkinUnlockedForItemType(player, itemType, skinName)) {
                if (!legacyQuality) {
                    isDuplicate = true;
                }
                inv.addSkin(rewardId, 1);
            } else {
                ItemSkinManager.unlockSkinForItemType(player, itemType, skinName);
                SREPlayerSkinsComponent.KEY.get(player).syncSkinsToClient();
                inv.addSkin(rewardId, 1);
            }
        }

        // 重复折算返还（皮肤 / 贴纸）
        if (isDuplicate && parts.length >= 2 && !"musicbox".equals(parts[0])) {
            int refundQuality = sticker ? trueQuality : findSkinQuality(rewardId);
            int refund = ShopConfig.getInstance().getSellPriceConfig().getSkinPriceByQuality(refundQuality);
            PlayerEconomyManager.addCoinNum(player, refund);
            player.displayClientMessage(Component.literal((sticker ? "§e已拥有该贴纸，返还 " : "§e已拥有该皮肤，返还 ")
                    + refund + " 货币"), true);
        }

        // ── 4) 抽出神话饰品或红石箱子出货时全服顶部彩带横幅通报（持续 3 秒，播报 xx 从 xx 开出了 xx） ──
        if (mythicBonus || trueQuality == mythicQuality || "redstone_crate".equals(boxId)) {
            broadcastMythicAnnouncement(player, rewardId, config.getBoxName());
        }

        Noellesroles.LOGGER.info("[CS2Box] Player {} opened crate '{}', got: quality={}, reward={}, dup={}, mythicBonus={}",
                player.getName().getString(), boxId, trueQuality, rewardId, isDuplicate, mythicBonus);

        // ── 5) 开箱发放 1 枚神话碎片（音乐盒箱子不计入、不发放） ──
        boolean grantShard = CrateRegistry.grantsMythicShardOnOpen(boxId);
        if (grantShard) {
            inv.addMythicShards(1);
        }
        inv.sync();

        return new BoxRollResult(trueQuality, rewardId, isDuplicate, mythicBonus, grantShard);
    }

    private void broadcastMythicAnnouncement(ServerPlayer winner, String rewardId, String crateName) {
        if (winner.getServer() == null) return;
        String playerName = winner.getName().getString();
        String rewardName = CS2SkinInfo.getName(rewardId);
        String safeCrate = (crateName != null && !crateName.isEmpty()) ? crateName : "补给箱";
        MythicDropAnnounceS2CPayload payload = new MythicDropAnnounceS2CPayload(
                playerName, rewardId, rewardName, safeCrate);
        Component chatMsg = Component.literal(
                "§6[全服公告] §e恭喜 §f" + playerName + " §e从 §c" + safeCrate + " §e开出了 §c【" + rewardName + "】§e！");
        for (ServerPlayer online : winner.getServer().getPlayerList().getPlayers()) {
            ServerPlayNetworking.send(online, payload);
            online.sendSystemMessage(chatMsg);
        }
    }

    private int mapToTrueQuality(CS2BoxConfig config, int filteredIdx) {
        List<Pair<Double, List<String>>> allGroups = config.getAllQualityGroups();
        int filtered = 0;
        for (int i = 0; i < allGroups.size(); i++) {
            Pair<Double, List<String>> group = allGroups.get(i);
            if (group.second != null && !group.second.isEmpty() && group.first > 0) {
                if (filtered == filteredIdx) {
                    return i;
                }
                filtered++;
            }
        }
        return filteredIdx;
    }

    /**
     * 按本次开箱的有效概率生成展示卡片，只有停靠位置使用实际奖励。
     */
    public List<Pair<Integer, String>> generateRollCards(String boxId, BoxRollResult result,
                                                         int cardCount, int endCardIdx, RandomSource random) {
        CS2BoxConfig config = boxConfigs.get(boxId);
        if (config == null) return new ArrayList<>();

        List<Pair<Double, List<String>>> qualityGroups = config.getQualityListGroup();
        var quota = WeeklyMythicQuotaManager.getInstance();
        // 真正的奖励已扣过配额，最后一个名额仍属于本次开箱。
        double previewChance = result.mythicBonus || quota.remainingThisWeek(boxId) > 0 ? quota.dropChance() : 0.0;
        List<String> mythicPreviewPool = previewChance > 0 ? quota.currentPool() : List.of();
        List<Pair<Integer, String>> cards = new ArrayList<>();

        for (int i = 0; i < cardCount; i++) {
            if (i == endCardIdx) {
                cards.add(new Pair<>(result.quality, result.skinId));
            } else if (!mythicPreviewPool.isEmpty() && random.nextDouble() < previewChance) {
                String m = mythicPreviewPool.get(random.nextInt(mythicPreviewPool.size()));
                cards.add(new Pair<>(QualityColor.UNBELIEVABLE.ordinal(), m));
            } else {
                cards.add(rollRandomCard(config, qualityGroups, random));
            }
        }
        return cards;
    }

    private Pair<Integer, String> rollRandomCard(CS2BoxConfig config,
                                                 List<Pair<Double, List<String>>> qualityGroups,
                                                 RandomSource random) {
        double totalProb = 0.0;
        for (Pair<Double, List<String>> g : qualityGroups) {
            totalProb += g.first;
        }
        double roll = random.nextDouble() * totalProb;
        double acc = 0.0;
        for (int i = 0; i < qualityGroups.size(); i++) {
            acc += qualityGroups.get(i).first;
            if (roll < acc) {
                List<String> skins = qualityGroups.get(i).second;
                if (!skins.isEmpty()) {
                    int trueQuality = mapToTrueQuality(config, i);
                    return new Pair<>(trueQuality, skins.get(random.nextInt(skins.size())));
                }
            }
        }
        int trueQuality = mapToTrueQuality(config, 0);
        List<String> firstSkins = qualityGroups.get(0).second;
        return new Pair<>(trueQuality, firstSkins.get(random.nextInt(firstSkins.size())));
    }

    public int findSkinQuality(String skinId) {
        String[] parts = skinId.split("/", 2);
        if (parts.length == 2) {
            ItemSkinManager.Skin skin = ItemSkinManager.getSkinFromName(parts[0], parts[1]);
            if (skin != null) {
                int q = ItemSkinManager.qualityFromColor(skin.getColor());
                if (q >= 0) {
                    return q;
                }
            }
        }
        for (CS2BoxConfig config : boxConfigs.values()) {
            List<Pair<Double, List<String>>> allGroups = config.getAllQualityGroups();
            for (int i = 0; i < allGroups.size(); i++) {
                Pair<Double, List<String>> group = allGroups.get(i);
                if (group.second != null && group.second.contains(skinId)) {
                    return i;
                }
            }
        }
        return 0;
    }
}
