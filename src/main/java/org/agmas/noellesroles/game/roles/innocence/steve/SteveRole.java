package org.agmas.noellesroles.game.roles.innocence.steve;

import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.event.OnGameEnd;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.util.ShopEntry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.enchantment.Enchantments;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;

import java.util.List;

public final class SteveRole extends NormalRole {
    public SteveRole(ResourceLocation id) {
        super(id, 0x30B9B3, true, false, MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false);
        setRoleData(SteveBoat.Data::new);
    }

    public static void registerEvents() {
        SteveMining.register();
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> removeBoat(handler.player));
        OnGameEnd.EVENT.register((level, game) -> level.players().forEach(SteveRole::removeBoat));
    }

    private static void removeBoat(Player player) {
        RoleData.ifPresent(SteveBoat.Data.class, player, SteveBoat.Data::clear);
    }

    public static boolean canUse(Player p) {
        var game = SREGameWorldComponent.getInstance(p);
        return game.isRunning() && game.isRole(p, ModRoles.STEVE) && p.isAlive()
                && GameUtils.isPlayerAliveAndSurvival(p) && !p.hasEffect(ModEffects.USED_BANED)
                && !p.hasEffect(ModEffects.SAFE_TIME);
    }

    @Override
    public List<ShopEntry> getShopEntries() {
        return getShopEntries(null);
    }

    @Override
    public List<ShopEntry> getShopEntries(Player player) {
        var stick = ModItems.STEVE_STICK.getDefaultInstance();
        if (player != null) {
            var enchantments = player.registryAccess().registryOrThrow(Registries.ENCHANTMENT);
            stick.enchant(enchantments.getHolderOrThrow(Enchantments.KNOCKBACK), KnockbackStick.LEVEL);
        }
        return List.of(
                new ShopEntry(ModItems.STEVE_PICKAXE.getDefaultInstance(), 100, ShopEntry.Type.TOOL),
                new ShopEntry(ModItems.STEVE_BOAT.getDefaultInstance(), 150, ShopEntry.Type.TOOL),
                new ShopEntry(stick, 150, ShopEntry.Type.WEAPON));
    }
}
