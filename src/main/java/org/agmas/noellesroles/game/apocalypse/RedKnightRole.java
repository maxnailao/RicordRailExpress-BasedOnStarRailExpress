package org.agmas.noellesroles.game.apocalypse;

import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.index.tag.TMMItemTags;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.utils.RoleUtils;

import java.util.UUID;

public final class RedKnightRole extends ApocalypseKnightRole {
    public RedKnightRole() {
        super("red_knight_strife", 0xF45656, true, false, MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime());
        setVigilanteTeam(true);
    }

    @Override
    void awaken(ServerPlayer player) {
        RoleUtils.dropAndClearAllSatisfiedItems(player, TMMItemTags.GUNS);
        ApocalypseItems.giveWeapon(player, new ItemStack(ApocalypseItems.STRIFE_GREATSWORD));
    }

    public static void markBounty(ServerPlayer player, UUID target) {
        ApocalypseManager.markBounty(player, target);
    }

    static boolean rage(ServerPlayer player) {
        return ApocalypseManager.rage(player);
    }
}
