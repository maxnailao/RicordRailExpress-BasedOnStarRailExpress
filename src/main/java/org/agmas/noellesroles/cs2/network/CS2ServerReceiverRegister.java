package org.agmas.noellesroles.cs2.network;

import io.wifi.starrailexpress.cca.CS2InventoryComponent;
import io.wifi.starrailexpress.cca.SREPlayerSkinsComponent;
import io.wifi.starrailexpress.content.musicbox.MusicBoxPlayerComponent;
import io.wifi.starrailexpress.data.PlayerEconomyManager;
import io.wifi.starrailexpress.util.ItemSkinManager;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.cs2.*;
import org.agmas.noellesroles.utils.Pair;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * CS2 系统所有 C2S 网络包的服务端接收器注册
 */
public class CS2ServerReceiverRegister {

    /** 正在开箱的玩家集合，防止同一玩家并发开箱导致箱子被吞 */
    private static final Set<UUID> openingBoxPlayers = new HashSet<>();

    /**
     * 换肤冷却（毫秒）。
     *
     * <p>仓库里是右键装备/卸下，连点两下就会"装备→卸下"来回翻转；叠加每次请求都会同步落库
     * （{@code ItemSkinManager.sync()} 最长 4s），短时间连点既影响体验也会卡主线程。
     * 切换成功后必须等待该冷却才能再次切换。</p>
     */
    private static final long EQUIP_COOLDOWN_MS = 3_000L;

    /** 上次成功切换皮肤的时间（毫秒），退服时移除。 */
    private static final Map<UUID, Long> lastEquipAt = new ConcurrentHashMap<>();

    public static void registerAll() {
        registerOpenBox();
        registerShopBuy();
        registerShopSell();
        registerBlackMarketList();
        registerBlackMarketBuy();
        registerBlackMarketCancel();
        registerBlackMarketSyncRequest();
        registerBlackMarketClaim();
        registerEquipSkin();
        registerEquipMusicBox();
        registerBoxPreviewRequest();
        registerDailyShopSyncRequest();
        registerDailyShopBuy();
        registerDestroyItem();
        registerToggleFavorite();
        registerMythicShopBuy();

        // 退服时清掉换肤冷却记录，避免 UUID 常驻
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
                lastEquipAt.remove(handler.player.getUUID()));
    }

    // ── 开箱 ──

    /** 开箱失败时按请求类型回包：单开回单结果包，批量回聚合包，确保客户端释放开箱锁 */
    private static void sendOpenFailure(ServerPlayer player, int rawCount) {
        if (rawCount > 1) {
            ServerPlayNetworking.send(player, new OpenBoxBatchResultS2CPayload(
                    false, List.of(), List.of(), List.of()));
        } else {
            ServerPlayNetworking.send(player, new OpenBoxResultS2CPayload(
                    false, 0, "", false, 0, List.of(), List.of()));
        }
    }

    private static void registerOpenBox() {
        ServerPlayNetworking.registerGlobalReceiver(OpenBoxC2SPayload.ID, (payload, context) -> {
            ServerPlayer player = context.player();
            context.server().execute(() -> {
                // 防止同一玩家并发开箱
                if (openingBoxPlayers.contains(player.getUUID())) {
                    sendOpenFailure(player, payload.count());
                    return;
                }
                openingBoxPlayers.add(player.getUUID());
                int count = Math.max(1, Math.min(100, payload.count()));
                try {
                    String boxId = payload.boxId();
                    CS2BoxManager boxManager = CS2BoxManager.getInstance();

                    // ── 批量分支：循环单开逻辑，材料耗尽即停，聚合返回 ──
                    if (count > 1) {
                        List<Integer> qualities = new ArrayList<>();
                        List<String> skinIds = new ArrayList<>();
                        List<Boolean> dups = new ArrayList<>();
                        for (int i = 0; i < count; i++) {
                            CS2BoxManager.BoxRollResult r = boxManager.openBox(boxId, player);
                            if (r == null) break;
                            qualities.add(r.quality);
                            skinIds.add(r.skinId);
                            dups.add(r.isDuplicate);
                        }
                        if (qualities.isEmpty()) {
                            ServerPlayNetworking.send(player, new OpenBoxBatchResultS2CPayload(
                                    false, List.of(), List.of(), List.of()));
                            return;
                        }
                        ServerPlayNetworking.send(player,
                                new OpenBoxBatchResultS2CPayload(true, qualities, skinIds, dups));
                        Noellesroles.LOGGER.info("[CS2Box] {} batch-opened {} boxes of '{}' (got {})",
                                player.getName().getString(), count, boxId, qualities.size());
                        return;
                    }

                    // ── 单开分支：保持原横向滚动动画流程 ──
                    CS2BoxManager.BoxRollResult result = boxManager.openBox(boxId, player);

                    if (result == null) {
                        sendOpenFailure(player, 1);
                        return;
                    }

                    // 生成滚动卡片数据
                    int cardCount = 60;
                    int endCardIdx = 45 + player.getRandom().nextInt(5);
                    List<Pair<Integer, String>> cards = boxManager.generateRollCards(
                            boxId, result, cardCount, endCardIdx, player.getRandom());

                    List<Integer> cardQualities = new ArrayList<>(cards.size());
                    List<String> cardSkinIds = new ArrayList<>(cards.size());
                    for (Pair<Integer, String> card : cards) {
                        cardQualities.add(card.first);
                        cardSkinIds.add(card.second);
                    }

                    ServerPlayNetworking.send(player, new OpenBoxResultS2CPayload(
                            true, result.quality, result.skinId, result.isDuplicate,
                            endCardIdx, cardQualities, cardSkinIds));

                    Noellesroles.LOGGER.info("[CS2Box] Sent result to {}: quality={}, skin={}",
                            player.getName().getString(), result.quality, result.skinId);
                } catch (Exception e) {
                    // 异常兜底：通知客户端开箱失败，避免客户端 isBoxOpening 锁死
                    Noellesroles.LOGGER.error("[CS2Box] Unexpected error opening box for {}",
                            player.getName().getString(), e);
                    sendOpenFailure(player, count);
                } finally {
                    openingBoxPlayers.remove(player.getUUID());
                }
            });
        });
    }

    // ── 商店购买 ──

    private static void registerShopBuy() {
        ServerPlayNetworking.registerGlobalReceiver(ShopBuyC2SPayload.ID, (payload, context) -> {
            ServerPlayer player = context.player();
            context.server().execute(() -> {
                String itemType = payload.itemType();
                String itemId = payload.itemId();

                ShopConfig shopConfig = ShopConfig.getInstance();
                ShopConfig.ShopItem shopItem = null;
                for (ShopConfig.ShopItem item : shopConfig.getShopItems()) {
                    if (item.type.equals(itemType) && item.id.equals(itemId)) {
                        shopItem = item;
                        break;
                    }
                }

                if (shopItem == null) {
                    player.displayClientMessage(
                            Component.literal("§c商品不存在").withStyle(ChatFormatting.RED), true);
                    return;
                }

                int coins = PlayerEconomyManager.getCoinNum(player);
                if (coins < shopItem.price) {
                    player.displayClientMessage(
                            Component.literal("§c货币不足，需要 " + shopItem.price + " 货币"), true);
                    return;
                }

                // 扣款
                PlayerEconomyManager.addCoinNum(player, -shopItem.price);

                // 发放物品
                CS2InventoryComponent inv = CS2InventoryComponent.KEY.get(player);
                if ("box".equals(itemType)) {
                    inv.addBox(itemId, 1);
                } else if ("key".equals(itemType)) {
                    inv.addKey(itemId, 1);
                } else if ("musicbox".equals(itemType)) {
                    inv.addMusicBox(itemId, 1);
                }
                inv.sync();

                player.displayClientMessage(
                        Component.literal("§a购买成功: " + shopItem.name + " (-" + shopItem.price + " 货币)"), true);
                Noellesroles.LOGGER.info("[CS2Shop] {} bought {} {} for {} coins",
                        player.getName().getString(), itemType, itemId, shopItem.price);
            });
        });
    }

    // ── 商店出售 ──

    private static void registerShopSell() {
        ServerPlayNetworking.registerGlobalReceiver(ShopSellC2SPayload.ID, (payload, context) -> {
            ServerPlayer player = context.player();
            context.server().execute(() -> {
                String itemType = payload.itemType();
                String itemId = payload.itemId();

                CS2InventoryComponent inv = CS2InventoryComponent.KEY.get(player);
                int sellPrice = 0;

                if ("box".equals(itemType)) {
                    if (inv.getBoxCount(itemId) <= 0) {
                        player.displayClientMessage(Component.literal("§c你没有该箱子"), true);
                        return;
                    }
                    inv.removeBox(itemId, 1);
                    sellPrice = ShopConfig.getInstance().getSellPriceConfig()
                            .boxPrices.getOrDefault(itemId, 10);
                } else if ("skin".equals(itemType)) {
                    // 皮肤出售：itemId 格式为 "type/skinName"
                    if (inv.getSkinCount(itemId) <= 0) {
                        player.displayClientMessage(Component.literal("§c你没有该皮肤"), true);
                        return;
                    }
                    inv.removeSkin(itemId, 1);
                    // 根据品质定价
                    int quality = CS2BoxManager.getInstance().findSkinQuality(itemId);
                    // 神话(不可思议)品质：以神话碎片结算，不发现金货币
                    if (quality == 5) {
                        int shards = CS2InventoryComponent.MYTHIC_SHARD_SELL_AMOUNT;
                        inv.addMythicShards(shards);
                        inv.sync();
                        player.displayClientMessage(
                                Component.literal("§d神话品质出售成功：+" + shards + " 神话碎片"), true);
                        Noellesroles.LOGGER.info("[CS2Shop] {} sold mythic skin {} for {} shards",
                                player.getName().getString(), itemId, shards);
                        return;
                    }
                    sellPrice = ShopConfig.getInstance().getSellPriceConfig()
                            .getSkinPriceByQuality(quality);
                } else if ("musicbox".equals(itemType)) {
                    if (!inv.hasMusicBox(itemId)) {
                        player.displayClientMessage(Component.literal("§c你没有该音乐盒"), true);
                        return;
                    }
                    inv.removeMusicBox(itemId, 1);
                    // 如果出售的音乐盒正在装备中，自动卸下
                    io.wifi.starrailexpress.content.musicbox.MusicBoxPlayerComponent musicComp =
                            io.wifi.starrailexpress.content.musicbox.MusicBoxPlayerComponent.KEY.get(player);
                    if (itemId.equals(musicComp.getEquippedBox())) {
                        musicComp.setEquippedBox(null);
                    }
                    sellPrice = ShopConfig.getInstance().getSellPriceConfig().musicBoxSellPrice;
                } else {
                    player.displayClientMessage(Component.literal("§c暂不支持出售该类型物品"), true);
                    return;
                }

                PlayerEconomyManager.addCoinNum(player, sellPrice);
                inv.sync();

                player.displayClientMessage(
                        Component.literal("§a出售成功 (+" + sellPrice + " 货币)"), true);
                Noellesroles.LOGGER.info("[CS2Shop] {} sold {} {} for {} coins",
                        player.getName().getString(), itemType, itemId, sellPrice);
            });
        });
    }

    // ── 黑市上架 ──

    private static void registerBlackMarketList() {
        ServerPlayNetworking.registerGlobalReceiver(BlackMarketListC2SPayload.ID, (payload, context) -> {
            ServerPlayer player = context.player();
            context.server().execute(() -> {
                try {
                    boolean success = CS2BlackMarketManager.getInstance().list(
                            player, payload.itemType(), payload.itemId(), payload.price(), payload.currency());
                    if (success) {
                        boolean shard = "shard".equalsIgnoreCase(payload.currency());
                        player.displayClientMessage(
                                Component.literal("§a上架成功，价格: " + payload.price()
                                        + (shard ? " 神话碎片" : " 金币")),
                                true);
                    } else {
                        player.displayClientMessage(
                                Component.literal("§c上架失败（物品不足或参数无效）"), true);
                    }
                } catch (Exception e) {
                    Noellesroles.LOGGER.error("[CS2Market] Error in list operation", e);
                    player.displayClientMessage(Component.literal("§c黑市上架出错: " + e.getMessage()), true);
                }
            });
        });
    }

    // ── 黑市购买 ──

    private static void registerBlackMarketBuy() {
        ServerPlayNetworking.registerGlobalReceiver(BlackMarketBuyC2SPayload.ID, (payload, context) -> {
            ServerPlayer player = context.player();
            context.server().execute(() -> {
                try {
                    boolean success = CS2BlackMarketManager.getInstance().buy(player, payload.listingId());
                    if (success) {
                        player.displayClientMessage(
                                Component.literal("§a购买成功"), true);
                    } else {
                        player.displayClientMessage(
                                Component.literal("§c购买失败（物品已售出、货币不足或仓库已满）"), true);
                    }
                } catch (Exception e) {
                    Noellesroles.LOGGER.error("[CS2Market] Error in buy operation", e);
                    player.displayClientMessage(Component.literal("§c黑市购买出错: " + e.getMessage()), true);
                }
            });
        });
    }

    // ── 黑市取消 ──

    private static void registerBlackMarketCancel() {
        ServerPlayNetworking.registerGlobalReceiver(BlackMarketCancelC2SPayload.ID, (payload, context) -> {
            ServerPlayer player = context.player();
            context.server().execute(() -> {
                boolean success = CS2BlackMarketManager.getInstance().cancelListing(player, payload.listingId());
                if (success) {
                    player.displayClientMessage(
                            Component.literal("§a已取消上架"), true);
                } else {
                    player.displayClientMessage(
                            Component.literal("§c取消失败（仓库已满或挂单不存在）"), true);
                }
            });
        });
    }

    // ── 黑市同步请求 ──

    private static void registerBlackMarketSyncRequest() {
        ServerPlayNetworking.registerGlobalReceiver(BlackMarketSyncRequestC2SPayload.ID, (payload, context) -> {
            ServerPlayer player = context.player();
            context.server().execute(() -> {
                try {
                    CS2BlackMarketManager.getInstance().syncToPlayer(player);
                } catch (Exception e) {
                    Noellesroles.LOGGER.error("[CS2Market] Error in sync request", e);
                }
            });
        });
    }

    // ── 黑市领取货币 ──

    private static void registerBlackMarketClaim() {
        ServerPlayNetworking.registerGlobalReceiver(BlackMarketClaimC2SPayload.ID, (payload, context) -> {
            ServerPlayer player = context.player();
            context.server().execute(() -> {
                CS2BlackMarketManager.getInstance().claimPendingCoins(player);
            });
        });
    }

    // ── 装备皮肤 ──

    private static void registerEquipSkin() {
        ServerPlayNetworking.registerGlobalReceiver(EquipSkinC2SPayload.ID, (payload, context) -> {
            ServerPlayer player = context.player();
            context.server().execute(() -> {
                String itemType = payload.itemType();
                String skinName = payload.skinName();

                // 换肤冷却：切换成功后 3 秒内不允许再次切换（含"同一皮肤右键卸下"）
                long now = System.currentTimeMillis();
                Long last = lastEquipAt.get(player.getUUID());
                if (last != null) {
                    long remainMs = last + EQUIP_COOLDOWN_MS - now;
                    if (remainMs > 0) {
                        player.displayClientMessage(Component
                                .translatable("message.noellesroles.cs2.equip_cooldown",
                                        (int) ((remainMs + 999L) / 1000L))
                                .withStyle(ChatFormatting.RED), true);
                        return;
                    }
                }

                CS2InventoryComponent inv = CS2InventoryComponent.KEY.get(player);
                String skinId = itemType + "/" + skinName;

                // 检查仓库中是否拥有该皮肤
                if (!inv.hasSkin(skinId)) {
                    player.displayClientMessage(
                            Component.literal("§c你没有该皮肤"), true);
                    return;
                }

                // 使用 ItemSkinManager 统一接口（同时更新 PlayerEconomyManager + CCA 组件）
                String currentEquipped = SREPlayerSkinsComponent.KEY.get(player).getEquippedSkin(itemType);

                if (skinName.equals(currentEquipped)) {
                    // 卸下皮肤
                    ItemSkinManager.setEquippedSkinForItemType(player, itemType, "default");
                    player.displayClientMessage(
                            Component.literal("§c已卸下皮肤: §e" + skinName.replace('_', ' ')), true);
                } else {
                    // 装备皮肤
                    ItemSkinManager.setEquippedSkinForItemType(player, itemType, skinName);
                    player.displayClientMessage(
                            Component.literal("§a已装备皮肤: §e" + skinName.replace('_', ' ')), true);
                }
                lastEquipAt.put(player.getUUID(), now);
                Noellesroles.LOGGER.info("[CS2Warehouse] {} equip request: {}/{} -> applied",
                        player.getName().getString(), itemType, skinName);
                ItemSkinManager.sync(player);

                Noellesroles.LOGGER.info("[CS2Warehouse] {} equipped skin: {}/{}",
                        player.getName().getString(), itemType, skinName);
            });
        });
    }

    // ── 装备音乐盒 ──

    private static void registerEquipMusicBox() {
        ServerPlayNetworking.registerGlobalReceiver(EquipMusicBoxC2SPayload.ID, (payload, context) -> {
            ServerPlayer player = context.player();
            context.server().execute(() -> {
                String musicBoxId = payload.musicBoxId();

                CS2InventoryComponent inv = CS2InventoryComponent.KEY.get(player);

                MusicBoxPlayerComponent musicComp = MusicBoxPlayerComponent.KEY.get(player);

                if (musicBoxId.isEmpty()) {
                    // 卸下音乐盒
                    musicComp.setEquippedBox(null);
                    player.displayClientMessage(
                            Component.literal("§c已卸下音乐盒"), true);
                } else {
                    // 检查仓库中是否拥有该音乐盒
                    if (!inv.hasMusicBox(musicBoxId)) {
                        player.displayClientMessage(
                                Component.literal("§c你没有该音乐盒"), true);
                        return;
                    }

                    if (musicBoxId.equals(musicComp.getEquippedBox())) {
                        // 卸下
                        musicComp.setEquippedBox(null);
                        player.displayClientMessage(
                                Component.literal("§c已卸下音乐盒: §e" + musicBoxId.replace('_', ' ')), true);
                    } else {
                        // 装备
                        musicComp.setEquippedBox(musicBoxId);
                        player.displayClientMessage(
                                Component.literal("§a已装备音乐盒: §e" + musicBoxId.replace('_', ' ')), true);
                    }
                }

                Noellesroles.LOGGER.info("[CS2Warehouse] {} equipped musicbox: {}",
                        player.getName().getString(), musicBoxId);
            });
        });
    }

    // ── 箱子预览请求 ──

    private static void registerBoxPreviewRequest() {
        ServerPlayNetworking.registerGlobalReceiver(BoxPreviewRequestC2SPayload.ID, (payload, context) -> {
            ServerPlayer player = context.player();
            context.server().execute(() -> {
                String boxId = payload.boxId();
                // 读取原始 JSON 文件发送给客户端（使用游戏目录绝对路径）
                java.nio.file.Path configFile = net.fabricmc.loader.api.FabricLoader.getInstance()
                        .getGameDir().resolve("CS2_box").resolve(boxId + ".json");
                if (!java.nio.file.Files.exists(configFile)) {
                    Noellesroles.LOGGER.warn("[CS2Box] Box config file not found: {}", configFile);
                    return;
                }
                try {
                    String json = java.nio.file.Files.readString(configFile);
                    ServerPlayNetworking.send(player, new BoxPreviewS2CPayload(json));
                } catch (java.io.IOException e) {
                    Noellesroles.LOGGER.error("[CS2Box] Failed to read box config: {}", configFile, e);
                }
            });
        });
    }

    // ── 每日商店：同步请求 ──

    private static void registerDailyShopSyncRequest() {
        ServerPlayNetworking.registerGlobalReceiver(DailyShopSyncRequestC2SPayload.ID, (payload, context) -> {
            ServerPlayer player = context.player();
            context.server().execute(() -> {
                try {
                    org.agmas.noellesroles.cs2.DailyShopManager.getInstance().syncToPlayer(player);
                } catch (Exception e) {
                    Noellesroles.LOGGER.error("[DailyShop] Error in sync request", e);
                }
            });
        });
    }

    // ── 每日商店：购买 ──

    private static void registerDailyShopBuy() {
        ServerPlayNetworking.registerGlobalReceiver(DailyShopBuyC2SPayload.ID, (payload, context) -> {
            ServerPlayer player = context.player();
            context.server().execute(() -> {
                try {
                    org.agmas.noellesroles.cs2.DailyShopManager.getInstance().buy(player, payload.slot());
                } catch (Exception e) {
                    Noellesroles.LOGGER.error("[DailyShop] Error in buy operation", e);
                }
            });
        });
    }

    // ── 神话商店：购买（消耗神话碎片） ──

    /** 神话商店服务端禁止兑换清单（内部形态 / 测试皮肤 / 指令限定皮肤） */
    private static final java.util.Set<String> MYTH_SHOP_EXCLUDED = java.util.Set.of(
            "knife/knife_anxing_1", "knife/knife_anxing_2", "knife/knife_emozhidao_2",
            "revolver/revolver_shengxuan_1", "revolver/revolver_shengxuan_2",
            "revolver/revolver_jianshouzhe_1", "revolver/revolver_jianshouzhe_2",
            "revolver/revolver_rsh12", "revolver/revolver_desert_eagle",
            "knife/testofknifeskin");

    private static void registerMythicShopBuy() {
        ServerPlayNetworking.registerGlobalReceiver(MythicShopBuyC2SPayload.ID, (payload, context) -> {
            ServerPlayer player = context.player();
            context.server().execute(() -> {
                try {
                    String skinId = payload.skinId();
                    if (skinId == null || MYTH_SHOP_EXCLUDED.contains(skinId)) {
                        player.displayClientMessage(Component.literal("§c该皮肤暂未开放神话商店兑换"), true);
                        return;
                    }
                    String[] parts = skinId.split("/", 2);
                    if (parts.length < 2) return;
                    String itemType = parts[0];
                    String skinName = parts[1];

                    // 校验：必须是神话(不可思议)品质皮肤
                    int color = ItemSkinManager.getColorFromName(itemType, skinName);
                    if (ItemSkinManager.qualityFromColor(color) != 5) {
                        player.displayClientMessage(Component.literal("§c非法的神话商店商品"), true);
                        return;
                    }

                    CS2InventoryComponent inv = CS2InventoryComponent.KEY.get(player);
                    // 仅当仓库中实际持有该神话皮肤（数量 > 0）才视为已拥有；
                    // 不能用永久解锁集合判断——出售只扣数量、不撤销永久解锁，
                    // 否则卖光后再次兑换会被误判为"已拥有"而永久无法再买。
                    if (inv.getSkinCount(skinId) > 0) {
                        player.displayClientMessage(Component.literal("§c你已拥有该神话皮肤"), true);
                        return;
                    }

                    int price = CS2InventoryComponent.MYTHIC_SKIN_SHARD_PRICE;
                    if (inv.getMythicShards() < price) {
                        player.displayClientMessage(
                                Component.literal("§c神话碎片不足，需要 " + price + " 神话碎片"), true);
                        return;
                    }
                    if (!inv.spendMythicShards(price)) {
                        player.displayClientMessage(Component.literal("§c扣除神话碎片失败"), true);
                        return;
                    }

                    ItemSkinManager.unlockSkinForItemType(player, itemType, skinName);
                    inv.addSkin(skinId, 1);
                    SREPlayerSkinsComponent.KEY.get(player).syncSkinsToClient();
                    inv.sync();

                    player.displayClientMessage(
                            Component.literal("§a神话商店兑换成功: " + skinName.replace('_', ' ')
                                    + " (-" + price + " 神话碎片)"), true);
                    Noellesroles.LOGGER.info("[CS2MythicShop] {} bought {} for {} shards",
                            player.getName().getString(), skinId, price);
                } catch (Exception e) {
                    Noellesroles.LOGGER.error("[CS2MythicShop] Error in buy operation", e);
                }
            });
        });
    }

    // ── 仓库：收藏 / 取消收藏 ──

    private static void registerToggleFavorite() {
        ServerPlayNetworking.registerGlobalReceiver(ToggleFavoriteC2SPayload.ID,
                (payload, context) -> {
                    ServerPlayer player = context.player();
                    context.server().execute(() -> {
                        CS2InventoryComponent inv = CS2InventoryComponent.KEY.get(player);
                        boolean now = inv.toggleFavorite(payload.itemType(), payload.itemId());
                        player.displayClientMessage(Component
                                .literal(now ? "§a已收藏: " + payload.itemId()
                                        + "（收藏中无法销毁）"
                                        : "§e已取消收藏: " + payload.itemId())
                                .withStyle(now ? ChatFormatting.GREEN : ChatFormatting.YELLOW), true);
                    });
                });
    }

    // ── 仓库：销毁物品（永久删除，用于清理幽灵物品）──

    private static void registerDestroyItem() {
        ServerPlayNetworking.registerGlobalReceiver(DestroyWarehouseItemC2SPayload.ID,
                (payload, context) -> {
                    ServerPlayer player = context.player();
                    context.server().execute(() -> {
                        String type = payload.itemType();
                        String id = payload.itemId();
                        CS2InventoryComponent inv = CS2InventoryComponent.KEY.get(player);
                        // 收藏中的物品不可销毁（服务端强制，客户端也做了提示）
                        if (inv.isFavorite(type, id)) {
                            player.displayClientMessage(Component
                                    .literal("§c该物品已收藏，请先取消收藏再销毁")
                                    .withStyle(ChatFormatting.RED), true);
                            return;
                        }
                        boolean ok;
                        switch (type) {
                            case "box" -> ok = inv.removeBox(id, 1);
                            case "key" -> ok = inv.removeKey(id, 1);
                            case "skin" -> ok = inv.removeSkin(id, 1);
                            case "musicbox" -> {
                                ok = inv.removeMusicBox(id, 1);
                                // 如果销毁的正是当前装备中的音乐盒，顺手卸下，
                                // 否则会出现"装备着一个已经不在仓库里的音乐盒"
                                if (ok) {
                                    io.wifi.starrailexpress.content.musicbox.MusicBoxPlayerComponent musicComp =
                                            io.wifi.starrailexpress.content.musicbox.MusicBoxPlayerComponent.KEY
                                                    .get(player);
                                    if (id.equals(musicComp.getEquippedBox())) {
                                        musicComp.setEquippedBox(null);
                                    }
                                }
                            }
                            default -> ok = false;
                        }
                        if (ok) {
                            inv.sync();
                            player.displayClientMessage(Component
                                    .literal("§a已销毁: " + type + " " + id)
                                    .withStyle(ChatFormatting.GREEN), true);
                            Noellesroles.LOGGER.info("[CS2Warehouse] {} destroyed {} {}",
                                    player.getName().getString(), type, id);
                        } else {
                            player.displayClientMessage(Component
                                    .literal("§c销毁失败：仓库里没有这件物品（可能已被销毁）")
                                    .withStyle(ChatFormatting.RED), true);
                        }
                    });
                });
    }
}
