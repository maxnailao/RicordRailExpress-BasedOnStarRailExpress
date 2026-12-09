package io.wifi.starrailexpress.disguise;

import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.data.PlayerEconomyManager;
import io.wifi.starrailexpress.index.SREDataComponentTypes;
import io.wifi.starrailexpress.morph.MorphAppearance;
import io.wifi.starrailexpress.morph.MorphManager;
import io.wifi.starrailexpress.util.ItemSkinManager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.game.roles.killer.morphling.MorphlingPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.skincrawler.SkincrawlerPlayerComponent;
import org.agmas.noellesroles.role_data.killer.EmbalmerRoleData;
import org.agmas.noellesroles.role_data.neutral.AmonRoleData;
import org.jetbrains.annotations.Nullable;
import pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SkinSplitPersonalityComponent;
import pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SplitPersonalityComponent;

import java.util.UUID;

/**
 * 服务端「伪装外观归属」解析器：
 * 用于投掷手雷等需要由服务端写入投掷物实体 {@link ItemStack} 皮肤组件的场景，
 * 保证伪装成他人后扔出的手雷实体同样显示被伪装目标的手雷皮肤。
 */
public final class ServerDisguiseSkinResolver {

    private ServerDisguiseSkinResolver() {
    }

    /**
     * 解析玩家在服务端当前伪装的目标玩家 UUID；未伪装时返回本人 UUID。
     */
    @Nullable
    public static UUID resolveDisplayedOwnerUuid(@Nullable ServerPlayer player) {
        if (player == null) {
            return null;
        }
        UUID selfId = player.getUUID();

        // 1. 统一变形 API
        MorphAppearance morph = MorphManager.get(selfId);
        if (morph.isPlayer() && morph.targetPlayer() != null && !morph.targetPlayer().equals(selfId)) {
            return morph.targetPlayer();
        }

        // 2. 阿蒙夺舍
        try {
            AmonRoleData amon = RoleData.getNullable(AmonRoleData.class, player);
            if (amon != null && amon.getDisguiseTarget() != null && !amon.getDisguiseTarget().equals(selfId)) {
                return amon.getDisguiseTarget();
            }
        } catch (Throwable ignored) {
        }

        // 3. 入殓师 / 嬉命人 变装派对（全场映射存储在入殓师的 RoleData 上）
        if (player.level() instanceof ServerLevel serverLevel) {
            try {
                for (ServerPlayer other : serverLevel.players()) {
                    EmbalmerRoleData embalmer = RoleData.getNullable(EmbalmerRoleData.class, other);
                    if (embalmer != null && embalmer.masqueradeActive && !embalmer.skinSwaps.isEmpty()) {
                        UUID swapped = embalmer.skinSwaps.get(selfId);
                        if (swapped != null && !swapped.equals(selfId)) {
                            return swapped;
                        }
                    }
                }
            } catch (Throwable ignored) {
            }
        }

        // 4. 窃皮者
        try {
            SkincrawlerPlayerComponent skincrawler = SkincrawlerPlayerComponent.KEY.get(player);
            if (skincrawler != null && skincrawler.stolenSkin != null && !skincrawler.stolenSkin.equals(selfId)) {
                return skincrawler.stolenSkin;
            }
        } catch (Throwable ignored) {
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

        return selfId;
    }

    /**
     * 为投掷出的手雷实体生成带正确皮肤组件的展示物品栈：
     * 伪装状态优先使用被伪装目标装备的手雷皮肤，非伪装状态沿用投掷者手雷皮肤。
     */
    public static ItemStack createThrownGrenadeDisplayStack(@Nullable LivingEntity thrower, ItemStack sourceStack) {
        ItemStack copy = sourceStack.copyWithCount(1);
        if (thrower instanceof ServerPlayer sp) {
            UUID ownerId = resolveDisplayedOwnerUuid(sp);
            if (ownerId != null && !ownerId.equals(sp.getUUID())) {
                String targetSkin = PlayerEconomyManager.getEquippedSkinForUuid(ownerId, ItemSkinManager.SkinTypes.GRENADE);
                copy.set(SREDataComponentTypes.SKIN, targetSkin == null || targetSkin.isBlank() ? "default" : targetSkin);
                return copy;
            }
            String ownSkin = copy.get(SREDataComponentTypes.SKIN);
            if (ownSkin == null) {
                ownSkin = ItemSkinManager.getEquippedSkin(sp, copy);
                if (ownSkin != null && !ownSkin.isBlank()) {
                    copy.set(SREDataComponentTypes.SKIN, ownSkin);
                }
            }
        } else if (thrower instanceof Player p && copy.get(SREDataComponentTypes.SKIN) == null) {
            String ownSkin = ItemSkinManager.getEquippedSkin(p, copy);
            if (ownSkin != null && !ownSkin.isBlank()) {
                copy.set(SREDataComponentTypes.SKIN, ownSkin);
            }
        }
        return copy;
    }
}
