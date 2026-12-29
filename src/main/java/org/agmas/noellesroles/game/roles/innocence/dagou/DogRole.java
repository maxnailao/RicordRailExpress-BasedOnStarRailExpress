package org.agmas.noellesroles.game.roles.innocence.dagou;

import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerTaskComponent;
import io.wifi.starrailexpress.index.tag.TMMItemTags;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.role.ModRoles;

public final class DogRole extends NormalRole {
    public DogRole(ResourceLocation id) {
        super(id, 0xCE9467, true, false, MoodType.REAL,
                TMMRoles.CIVILIAN.getMaxSprintTime() * 3 / 2, false);
        setCanPickUpRevolver(false);
        addOnlyRefreshableTasks(SREPlayerTaskComponent.Task.EAT);
    }

    public static boolean isDog(Player p) {
        if (p == null) return false;
        var game = SREGameWorldComponent.getInstance(p);
        return game.isRunning() && game.isRole(p, ModRoles.DAGOU);
    }

    @Override
    public InteractionResult onPickUpItem(Player player, ItemStack item) {
        boolean gun = item.is(TMMItemTags.GUNS) || (FabricLoader.getInstance().isModLoaded("tacz")
                && com.tacz.guns.api.item.IGun.getIGunOrNull(item) != null);
        return gun ? InteractionResult.FAIL : InteractionResult.PASS;
    }
}
