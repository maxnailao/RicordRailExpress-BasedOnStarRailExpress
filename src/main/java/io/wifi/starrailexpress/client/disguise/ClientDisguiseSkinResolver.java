package io.wifi.starrailexpress.client.disguise;

import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.data.ClientEquippedCosmeticsCache;
import io.wifi.starrailexpress.morph.MorphApiClient;
import io.wifi.starrailexpress.util.ItemSkinManager;
import io.wifi.starrailexpress.util.PlayerBackSync;
import io.wifi.starrailexpress.util.PlayerHatSync;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.player.Player;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.ConfigWorldComponent;
import org.agmas.noellesroles.client.ClientAmonState;
import org.agmas.noellesroles.client.ClientEmbalmerState;
import org.agmas.noellesroles.client.ClientSkincrawlerState;
import org.agmas.noellesroles.client.NoellesrolesClient;
import org.agmas.noellesroles.game.roles.killer.morphling.MorphlingPlayerComponent;
import org.jetbrains.annotations.Nullable;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;
import pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SkinSplitPersonalityComponent;
import pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SplitPersonalityComponent;

import java.util.UUID;

/**
 * 客户端统一「伪装外观归属」解析器：
 * 汇总全部会改变玩家外形为另一名玩家的职业/系统（MorphApi、阿蒙夺舍、入殓师/嬉命人变装、
 * 窃皮者、千面人、宿命的罪人、变形者、双重人格、JEB_ 词条、疯狂幻觉），
 * 用于把刀皮、枪皮、球棒皮、手雷皮、弓弩皮及头顶帽子统一同步成被伪装目标玩家的已装备皮肤。
 */
@Environment(EnvType.CLIENT)
public final class ClientDisguiseSkinResolver {

    private ClientDisguiseSkinResolver() {
    }

    /**
     * 解析该玩家当前「外观上看起来是谁」的 UUID。
     * 未伪装为其他玩家时返回 {@code player.getUUID()}。
     */
    @Nullable
    public static UUID resolveDisplayedOwnerUuid(@Nullable Player player) {
        if (player == null) {
            return null;
        }
        UUID selfId = player.getUUID();

        // 1. 统一变形 API（/sre:morph 或任意通过 MorphApi 变形为玩家的机制）
        if (player instanceof AbstractClientPlayer acp) {
            UUID morphOwner = MorphApiClient.resolveDisplayedOwnerUuid(acp);
            if (morphOwner != null && !morphOwner.equals(selfId)) {
                return morphOwner;
            }
        }

        // 2. 阿蒙夺舍
        UUID amonTarget = ClientAmonState.disguiseTargetFor(selfId);
        if (amonTarget != null && !amonTarget.equals(selfId)) {
            return amonTarget;
        }

        // 3. 入殓师 / 嬉命人 变装派对
        UUID embalmerTarget = ClientEmbalmerState.replacement(selfId);
        if (embalmerTarget != null && !embalmerTarget.equals(selfId)) {
            return embalmerTarget;
        }

        // 4. 窃皮者 / 千面人 / 宿命的罪人（共用 SkincrawlerSkinS2CPacket）
        UUID stolenTarget = ClientSkincrawlerState.stolenSkinFor(selfId);
        if (stolenTarget != null && !stolenTarget.equals(selfId)) {
            return stolenTarget;
        }

        // 5. 变形者 Morphling
        try {
            MorphlingPlayerComponent morphling = MorphlingPlayerComponent.KEY.get(player);
            if (morphling != null && morphling.getMorphTicks() > 0
                    && morphling.disguise != null && !morphling.disguise.equals(selfId)) {
                return morphling.disguise;
            }
        } catch (Throwable ignored) {
        }

        // 6. 双重人格
        try {
            SkinSplitPersonalityComponent skinSplit = SkinSplitPersonalityComponent.KEY.get(player);
            if (skinSplit != null && skinSplit.getSkinToAppearAs() != null
                    && !skinSplit.getSkinToAppearAs().equals(selfId)) {
                return skinSplit.getSkinToAppearAs();
            }
            SplitPersonalityComponent split = SplitPersonalityComponent.KEY.get(player);
            if (split != null && !split.isCurrentlyActive()
                    && split.getMainPersonality() != null && !split.getMainPersonality().equals(selfId)) {
                return split.getMainPersonality();
            }
        } catch (Throwable ignored) {
        }

        // 7. JEB_ 彩蛋词条 & 疯狂幻觉变幻
        if (player.level() != null) {
            try {
                var worldModifiers = WorldModifierComponent.KEY.get(player.level());
                if (worldModifiers != null && worldModifiers.isModifier(player, SEModifiers.JEB_)) {
                    UUID jebTarget = NoellesrolesClient.JEB_SHUFFLED_PLAYER_ENTRIES_CACHE.get(selfId);
                    if (jebTarget != null && !jebTarget.equals(selfId)) {
                        return jebTarget;
                    }
                }
                if (SREClient.moodComponent != null
                        && NoellesrolesClient.SHUFFLED_PLAYER_ENTRIES_CACHE.containsKey(selfId)
                        && ConfigWorldComponent.KEY.get(player.level()).insaneSeesMorphs
                        && SREClient.moodComponent.isLowerThanDepressed()) {
                    UUID insaneTarget = NoellesrolesClient.SHUFFLED_PLAYER_ENTRIES_CACHE.get(selfId);
                    if (insaneTarget != null && !insaneTarget.equals(selfId)) {
                        return insaneTarget;
                    }
                }
            } catch (Throwable ignored) {
            }
        }

        return selfId;
    }

    /**
     * 若 {@code holder} 当前伪装成了另一名玩家，返回目标玩家在该武器皮肤类型（knife / revolver / bat / grenade / bow / crossbow）
     * 上装备的皮肤名（含 {@code "default"}）；否则返回 {@code null} 表示不做伪装覆盖。
     */
    @Nullable
    public static String resolveDisguiseWeaponSkin(@Nullable Player holder, @Nullable String itemType) {
        if (holder == null || itemType == null || itemType.isBlank()) {
            return null;
        }
        // 在仓库/商城/图鉴等界面预览自己或物品时，不因局内伪装状态劫持预览结果
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.screen != null && holder == mc.player) {
            return null;
        }
        UUID ownerId = resolveDisplayedOwnerUuid(holder);
        if (ownerId == null || ownerId.equals(holder.getUUID())) {
            return null;
        }
        if (!ClientEquippedCosmeticsCache.hasPlayer(ownerId)) {
            return null;
        }
        return ClientEquippedCosmeticsCache.getEquippedSkin(ownerId, itemType);
    }

    /**
     * 若 {@code player} 当前伪装成了另一名玩家，返回目标玩家当前装备的帽子皮肤名（含 {@code "default"} 表示不戴帽）；
     * 若未伪装为其他玩家，返回 {@code null} 交由原有逻辑读取本人帽子。
     */
    @Nullable
    public static String resolveDisguiseHat(@Nullable AbstractClientPlayer player) {
        if (player == null) {
            return null;
        }
        // 贴图变形没有真实玩家可复制，隐藏帽子
        if (MorphApiClient.isTextureMorph(player)) {
            return PlayerHatSync.DEFAULT;
        }
        UUID ownerId = resolveDisplayedOwnerUuid(player);
        if (ownerId == null || ownerId.equals(player.getUUID())) {
            return null;
        }
        if (ClientEquippedCosmeticsCache.hasPlayer(ownerId)) {
            return ClientEquippedCosmeticsCache.getEquippedSkin(ownerId, ItemSkinManager.SkinTypes.HAT);
        }
        if (player.level() != null) {
            Player target = player.level().getPlayerByUUID(ownerId);
            if (target != null) {
                return PlayerHatSync.getHat(target);
            }
        }
        return PlayerHatSync.DEFAULT;
    }

    /**
     * 若 {@code player} 当前伪装成了另一名玩家，返回目标玩家当前装备的背饰皮肤名（含 {@code "default"} 表示未装备背饰）；
     * 若未伪装为其他玩家，返回 {@code null} 交由原有逻辑读取本人背饰。
     */
    @Nullable
    public static String resolveDisguiseBack(@Nullable AbstractClientPlayer player) {
        if (player == null) {
            return null;
        }
        if (MorphApiClient.isTextureMorph(player)) {
            return PlayerBackSync.DEFAULT;
        }
        UUID ownerId = resolveDisplayedOwnerUuid(player);
        if (ownerId == null || ownerId.equals(player.getUUID())) {
            return null;
        }
        if (ClientEquippedCosmeticsCache.hasPlayer(ownerId)) {
            return ClientEquippedCosmeticsCache.getEquippedSkin(ownerId, ItemSkinManager.SkinTypes.BACK);
        }
        if (player.level() != null) {
            Player target = player.level().getPlayerByUUID(ownerId);
            if (target != null) {
                return PlayerBackSync.getBack(target);
            }
        }
        return PlayerBackSync.DEFAULT;
    }
}
