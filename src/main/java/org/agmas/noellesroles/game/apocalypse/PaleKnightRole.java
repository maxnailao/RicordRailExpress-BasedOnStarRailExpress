package org.agmas.noellesroles.game.apocalypse;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

public final class PaleKnightRole extends ApocalypseKnightRole {
    public PaleKnightRole() {
        super("pale_knight_death", 0xB5E1C5, false, true, MoodType.FAKE, Integer.MAX_VALUE);
    }

    @Override
    void awaken(ServerPlayer player) {
        ApocalypseItems.giveWeapon(player, new ItemStack(ApocalypseItems.PALE_SCYTHE));
    }

    static boolean reap(ServerPlayer player) {
        return ApocalypseManager.reap(player);
    }
}
