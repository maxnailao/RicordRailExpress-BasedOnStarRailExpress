package org.agmas.noellesroles.game.roles.killer.poacher;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.OnGiveKillerBalance;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.util.SREItemUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import org.agmas.noellesroles.role.ModRoles;

/**
 * 盗猎者的技能与击杀收入。
 *
 * <ul>
 *   <li>击杀收入：固定 50 金币（通过 {@link OnGiveKillerBalance} 抵消掉通用击杀奖励后补足）。</li>
 *   <li>主动技能「毒箭补给」：立即获得 1 支毒箭，冷却 40 秒，毒箭最多持有 2 支。</li>
 * </ul>
 */
public final class PoacherPlayerHandler {

    /** 毒箭最多持有数量（商店与技能共用） */
    public static final int MAX_POISON_ARROWS = 2;

    /** 盗猎者击杀收入（金币） */
    public static final int KILL_INCOME = 50;

    /** 「毒箭补给」冷却（秒） */
    public static final int POISON_ARROW_SKILL_COOLDOWN_SECONDS = 40;

    /** 「毒箭补给」技能 ID */
    public static final ResourceLocation POISON_ARROW_SKILL_ID = SRE.id("poacher_poison_arrow");

    private PoacherPlayerHandler() {
    }

    public static void register() {
        // 主动技能：获得 1 支毒箭
        RoleSkill.register(ModRoles.POACHER, RoleSkill.skill(
                POISON_ARROW_SKILL_ID,
                "skill.noellesroles.poacher.poison_arrow",
                context -> givePoisonArrow(context.player()))
                .cooldownSeconds(POISON_ARROW_SKILL_COOLDOWN_SECONDS)
                .showOnHud(true)
                .announceToSelf(false)
                .build());

        // 击杀收入固定为 50：先减去通用击杀奖励，最终由 GameMode 补回基础值
        OnGiveKillerBalance.EVENT.register((victim, killer, deathReason) -> {
            if (!isPoacher(killer)) {
                return 0;
            }
            return KILL_INCOME - GameConstants.getMoneyPerKill();
        });
    }

    /**
     * 尝试给予玩家 1 支毒箭。
     *
     * @return 是否成功给予（失败时不消耗技能冷却）
     */
    public static boolean givePoisonArrow(ServerPlayer player) {
        if (countPoisonArrows(player) >= MAX_POISON_ARROWS) {
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.poacher.poison_arrow_limit")
                            .withStyle(ChatFormatting.RED),
                    true);
            return false;
        }

        if (!player.getInventory().add(createPoisonArrow())) {
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.poacher.inventory_full")
                            .withStyle(ChatFormatting.RED),
                    true);
            return false;
        }

        player.displayClientMessage(
                Component.translatable("message.noellesroles.poacher.poison_arrow_gained")
                        .withStyle(ChatFormatting.GREEN),
                true);
        return true;
    }

    /** 统计背包（含副手）内的毒箭数量。 */
    public static int countPoisonArrows(Player player) {
        return SREItemUtils.countItem(player, PoacherPlayerHandler::isPoisonArrow);
    }

    /** 创建盗猎者的毒箭（药水箭，单堆叠 1，命中即死）。 */
    public static ItemStack createPoisonArrow() {
        ItemStack poisonArrow = Items.TIPPED_ARROW.getDefaultInstance();
        poisonArrow.set(DataComponents.ITEM_NAME, Component.translatable("item.poacher_poison_arrow.name"));
        poisonArrow.set(DataComponents.POTION_CONTENTS, new PotionContents(Potions.POISON));
        poisonArrow.set(DataComponents.MAX_STACK_SIZE, 1);
        return poisonArrow;
    }

    private static boolean isPoisonArrow(ItemStack stack) {
        if (!stack.is(Items.TIPPED_ARROW)) {
            return false;
        }
        var potionContents = stack.get(DataComponents.POTION_CONTENTS);
        if (potionContents == null || potionContents.potion().isEmpty()) {
            return false;
        }
        return potionContents.potion().get().value().getEffects().stream()
                .anyMatch(effect -> effect.getEffect().value() == MobEffects.POISON);
    }

    private static boolean isPoacher(Player player) {
        if (player == null) {
            return false;
        }
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(player.level());
        return game.isRunning() && game.isRole(player, ModRoles.POACHER);
    }
}
