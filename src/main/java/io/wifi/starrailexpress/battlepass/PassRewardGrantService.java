package io.wifi.starrailexpress.battlepass;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.backpack.BackpackManager;
import io.wifi.starrailexpress.cca.CS2InventoryComponent;
import io.wifi.starrailexpress.content.sticker.StickerCatalog;
import io.wifi.starrailexpress.content.title.TitlePlayerComponent;
import io.wifi.starrailexpress.data.PlayerEconomyManager;
import io.wifi.starrailexpress.progression.ProgressionState.FactionCardType;
import io.wifi.starrailexpress.util.ItemSkinManager;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * 通行证全品类（12 类）统一奖励发放器（严禁发放神话碎片）。
 */
public final class PassRewardGrantService {

    public record CheckResult(boolean ok, String reason) {
        public static CheckResult pass() {
            return new CheckResult(true, "");
        }

        public static CheckResult fail(String reason) {
            return new CheckResult(false, reason == null ? "无法领取" : reason);
        }
    }

    private PassRewardGrantService() {
    }

    /** 预检职业卡与自选卡仓容上限，绝不吞卡或只发一半。 */
    public static CheckResult canGrantAll(ServerPlayer player, List<PassReward> rewards) {
        if (player == null) return CheckResult.fail("玩家不存在");
        if (rewards == null || rewards.isEmpty()) return CheckResult.pass();

        int cap = BackpackManager.getMaxCardsPerType();
        if (cap > 0) {
            Map<FactionCardType, Integer> cardNeed = new EnumMap<>(FactionCardType.class);
            int selfSelectNeed = 0;
            for (PassReward raw : rewards) {
                if (raw == null) continue;
                PassReward r = raw.copy();
                if (PassReward.TYPE_FACTION_CARD.equals(r.type)) {
                    FactionCardType ct = FactionCardType.fromString(r.cardType);
                    if (ct != FactionCardType.NONE) {
                        cardNeed.merge(ct, r.amount, Integer::sum);
                    }
                } else if (PassReward.TYPE_SELF_SELECT_CARD.equals(r.type)) {
                    selfSelectNeed += r.amount;
                }
            }
            for (Map.Entry<FactionCardType, Integer> e : cardNeed.entrySet()) {
                int have = BackpackManager.getCardCount(player, e.getKey());
                if (have + e.getValue() > cap) {
                    return CheckResult.fail("职业卡仓库已满（上限 " + cap + " 张），请先消耗部分阵营卡后再领取");
                }
            }
            if (selfSelectNeed > 0) {
                int have = BackpackManager.getSelfSelectCount(player);
                if (have + selfSelectNeed > cap) {
                    return CheckResult.fail("自选职业卡已达上限（" + cap + " 张），请先消耗后再领取");
                }
            }
        }
        return CheckResult.pass();
    }

    public static List<String> grantAll(ServerPlayer player, List<PassReward> rewards, String source) {
        List<String> granted = new ArrayList<>();
        if (player == null || rewards == null || rewards.isEmpty()) {
            return granted;
        }
        for (PassReward raw : rewards) {
            if (raw == null) continue;
            PassReward r = raw.copy();
            String msg = grantOne(player, r, source);
            if (msg != null && !msg.isEmpty()) {
                granted.add(msg);
            }
        }
        return granted;
    }

    private static String grantOne(ServerPlayer player, PassReward r, String source) {
        if ("shard".equals(r.type) || "mythic_shard".equals(r.type) || "mythic_shards".equals(r.type)) {
            SRE.LOGGER.warn("[BattlePass] Blocked forbidden shard reward for {} ({})",
                    player.getGameProfile().getName(), source);
            return null;
        }
        try {
            return switch (r.type) {
                case PassReward.TYPE_COIN -> {
                    PlayerEconomyManager.addCoinNum(player, r.amount);
                    yield r.label();
                }
                case PassReward.TYPE_VOUCHER -> {
                    GildedVoucherManager.add(player, r.amount, source);
                    yield r.label();
                }
                case PassReward.TYPE_DRAW -> {
                    PlayerEconomyManager.addLootChance(player, r.amount);
                    yield r.label();
                }
                case PassReward.TYPE_BOX -> {
                    if (r.id.isEmpty() || !org.agmas.noellesroles.cs2.crate.CrateRegistry.isValidBoxId(r.id)) {
                        SRE.LOGGER.warn("[BattlePass] Unknown or legacy box id '{}' in reward ({})", r.id, source);
                        yield null;
                    }
                    CS2InventoryComponent.KEY.get(player).addBox(r.id, r.amount);
                    yield r.label();
                }
                case PassReward.TYPE_KEY -> {
                    if (r.id.isEmpty() || !org.agmas.noellesroles.cs2.crate.CrateRegistry.isValidKeyId(r.id)) {
                        SRE.LOGGER.warn("[BattlePass] Unknown or legacy key id '{}' in reward ({})", r.id, source);
                        yield null;
                    }
                    CS2InventoryComponent.KEY.get(player).addKey(r.id, r.amount);
                    yield r.label();
                }
                case PassReward.TYPE_SKIN -> {
                    if (r.itemType.isEmpty() || r.skinName.isEmpty()) yield null;
                    String skinKey = r.itemType + "/" + r.skinName;
                    boolean already = ItemSkinManager.isSkinUnlockedForItemType(player, r.itemType, r.skinName);
                    CS2InventoryComponent.KEY.get(player).addSkin(skinKey, 1);
                    ItemSkinManager.unlockSkinForItemType(player, r.itemType, r.skinName);
                    if (already && (r.fallbackCoins > 0 || r.fallbackVouchers > 0)) {
                        yield r.label() + "（附重复折算" + grantFallback(player, r, source) + "）";
                    }
                    yield r.label();
                }
                case PassReward.TYPE_STICKER -> {
                    if (r.id.isEmpty()) yield null;
                    CS2InventoryComponent inv = CS2InventoryComponent.KEY.get(player);
                    if (!StickerCatalog.isValid(r.id)) {
                        SRE.LOGGER.warn("[BattlePass] Unknown sticker id '{}' in reward ({})", r.id, source);
                        yield grantFallbackOrDefault(player, r, source, "无效贴纸折算");
                    }
                    if (inv.hasSticker(r.id)) {
                        yield grantFallbackOrDefault(player, r, source, r.label() + "已拥有折算");
                    }
                    inv.unlockSticker(r.id);
                    yield r.label();
                }
                case PassReward.TYPE_MUSICBOX -> {
                    if (r.id.isEmpty()) yield null;
                    CS2InventoryComponent.KEY.get(player).addMusicBox(r.id, r.amount);
                    yield r.label();
                }
                case PassReward.TYPE_FACTION_CARD -> {
                    FactionCardType ct = FactionCardType.fromString(r.cardType);
                    if (ct == FactionCardType.NONE) yield null;
                    BackpackManager.addCard(player, ct, r.amount);
                    yield r.label();
                }
                case PassReward.TYPE_SELF_SELECT_CARD -> {
                    BackpackManager.addSelfSelectCard(player, r.amount);
                    yield r.label();
                }
                case PassReward.TYPE_TITLE -> {
                    if (r.id.isEmpty()) yield null;
                    TitlePlayerComponent comp = TitlePlayerComponent.KEY.get(player);
                    if (comp.owns(r.id)) {
                        yield grantFallbackOrDefault(player, r, source, r.label() + "已拥有折算");
                    }
                    comp.grant(r.id);
                    yield r.label();
                }
                case PassReward.TYPE_COMMAND -> {
                    if (r.command.isEmpty()) yield null;
                    executeServerCommand(player, r.command, source);
                    yield r.label();
                }
                default -> {
                    SRE.LOGGER.warn("[BattlePass] Unsupported reward type '{}' ({})", r.type, source);
                    yield null;
                }
            };
        } catch (Exception e) {
            SRE.LOGGER.warn("[BattlePass] Failed to grant reward {} to {} ({})",
                    r.label(), player.getGameProfile().getName(), source, e);
            return null;
        }
    }

    private static String grantFallbackOrDefault(ServerPlayer player, PassReward r, String source, String prefix) {
        if (r.fallbackCoins > 0 || r.fallbackVouchers > 0) {
            return prefix + "：" + grantFallback(player, r, source);
        }
        int defCoins = 100;
        PlayerEconomyManager.addCoinNum(player, defCoins);
        return prefix + "：金币 x" + defCoins;
    }

    private static String grantFallback(ServerPlayer player, PassReward r, String source) {
        List<String> parts = new ArrayList<>();
        if (r.fallbackCoins > 0) {
            PlayerEconomyManager.addCoinNum(player, r.fallbackCoins);
            parts.add("金币 x" + r.fallbackCoins);
        }
        if (r.fallbackVouchers > 0) {
            GildedVoucherManager.add(player, r.fallbackVouchers, source + ":fallback");
            parts.add("曜金券 x" + r.fallbackVouchers);
        }
        return String.join("+", parts);
    }

    private static void executeServerCommand(ServerPlayer player, String rawCmd, String source) {
        MinecraftServer server = player.getServer();
        if (server == null) return;
        String resolved = rawCmd.trim();
        if (resolved.startsWith("/")) {
            resolved = resolved.substring(1);
        }
        resolved = resolved
                .replace("{player}", player.getGameProfile().getName())
                .replace("{uuid}", player.getUUID().toString());
        CommandSourceStack stack = server.createCommandSourceStack()
                .withPermission(2)
                .withSuppressedOutput();
        SRE.LOGGER.info("[BattlePass] Executing reward command for {} ({}): /{}",
                player.getGameProfile().getName(), source, resolved);
        server.getCommands().performPrefixedCommand(stack, resolved);
    }
}
