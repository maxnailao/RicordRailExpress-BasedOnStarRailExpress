package org.agmas.noellesroles.game.roles.neutral.raven;

import io.wifi.starrailexpress.api.NormalRole;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.component.ModComponents;

/**
 * 渡鸦职业定义：狩猎期间禁止拾取地面物品（移植自 StarRailExpress 的 RavenRole）。
 */
public class RavenRole extends NormalRole {

    public RavenRole(ResourceLocation identifier, int color, boolean isInnocent, boolean canUseKiller,
            MoodType moodType, int maxSprintTime, boolean canSeeTime) {
        super(identifier, color, isInnocent, canUseKiller, moodType, maxSprintTime, canSeeTime);
    }

    @Override
    public InteractionResult onPickUpItem(Player player, ItemStack item) {
        RavenPlayerComponent raven = ModComponents.RAVEN.get(player);
        if (raven != null && raven.isHunting()) {
            // 狩猎期间禁止拾取物品
            return InteractionResult.FAIL;
        }
        return InteractionResult.PASS;
    }
}
