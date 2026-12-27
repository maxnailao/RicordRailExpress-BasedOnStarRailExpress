package org.agmas.noellesroles.role.killer;

import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.util.ShopEntry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role_data.killer.AssassinRoleData;

import java.util.List;

/** 刺客只携带和购买飞刀，沿用杀手的本能、收入与胜利条件。 */
public final class AssassinRole extends NormalRole {
    public AssassinRole(ResourceLocation id) {
        super(id, 0xA83C59, false, true, MoodType.FAKE, Integer.MAX_VALUE, true);
    }

    @Override
    public List<ItemStack> getDefaultItems() {
        return List.of(ModItems.THROWING_KNIFE.getDefaultInstance());
    }

    @Override
    public List<ShopEntry> getShopEntries() {
        return List.of(new ShopEntry(ModItems.THROWING_KNIFE.getDefaultInstance(), 100, ShopEntry.Type.WEAPON));
    }

    @Override
    public boolean onUseKnifeHit(Player player, Player target) {
        if (!player.getMainHandItem().is(ModItems.THROWING_KNIFE)) return true;
        return !player.getCooldowns().isOnCooldown(ModItems.THROWING_KNIFE)
                && !RoleData.test(AssassinRoleData.class, player, AssassinRoleData::isKnifeLocked);
    }
}
