package org.agmas.noellesroles.game.roles.killer.ma_chen_xu;

import io.wifi.starrailexpress.api.NormalRole;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.content.item.GhostArtItem;

/** 布袋鬼专属物品及死亡清理，不修改通用SRERole。 */
public final class SackGhostRole extends NormalRole {
    public SackGhostRole() {
        super(Noellesroles.id("ma_chen_xu"), 0x4B0082, false, true, MoodType.FAKE, Integer.MAX_VALUE, true);
    }

    @Override public InteractionResult onDropItem(Player player, ItemStack stack) {
        if (stack.getItem() instanceof GhostArtItem) {
            return InteractionResult.SUCCESS;
        }
        return super.onDropItem(player, stack);
    }

    @Override public boolean onUseKnifeHit(Player player, Player target) {
        var data = SackGhostItems.data(player);
        if (data == null || !data.otherworldActive) return true;
        data.markPlayer(target);
        return false;
    }

    @Override public void onDeath(Player victim, boolean spawnBody, Player killer,
            net.minecraft.resources.ResourceLocation reason) {
        var data = SackGhostItems.data(victim);
        if (data != null) data.clear();
    }
}
