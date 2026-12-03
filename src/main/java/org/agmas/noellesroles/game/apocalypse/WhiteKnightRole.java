package org.agmas.noellesroles.game.apocalypse;

import io.wifi.starrailexpress.cca.SREPlayerPoisonComponent;
import io.wifi.starrailexpress.util.ShopEntry;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.init.RoleShopHandler;

import java.util.List;

public final class WhiteKnightRole extends ApocalypseKnightRole {
    public WhiteKnightRole() {
        super("white_knight_pestilence", 0xE6F5DB, false, true, MoodType.FAKE, Integer.MAX_VALUE);
        setCanBePoisoned(false);
    }

    @Override
    public List<ShopEntry> getShopEntries() {
        var entries = RoleShopHandler.createPoisonerShopEntries();
        var config = ApocalypseManager.config();
        entries.add(new ShopEntry(new ItemStack(ApocalypseItems.PESTILENCE_ARROW, config.whiteArrowPack),
                config.whiteArrowPrice, ShopEntry.Type.POISON));
        return entries;
    }

    @Override
    void awaken(ServerPlayer player) {
        ApocalypseItems.giveWeapon(player, new ItemStack(ApocalypseItems.CONQUEST_BOW));
        ApocalypseItems.giveWeapon(player, new ItemStack(ApocalypseItems.PESTILENCE_ARROW,
                ApocalypseManager.config().whiteStartingArrows));
    }

    static boolean pulse(ServerPlayer player) {
        return ApocalypseManager.pulse(player);
    }

    static boolean poisoned(ServerPlayer player) {
        var poison = SREPlayerPoisonComponent.KEY.get(player);
        return poison.getPoisonTicks() > 0 && !poison.isFakePoisoned();
    }
}
