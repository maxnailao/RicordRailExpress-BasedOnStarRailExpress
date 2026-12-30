package org.agmas.noellesroles.game.roles.killer.miejianguo;

import org.agmas.noellesroles.game.roles.neutral.chara.CharaMeta;
import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameConstants.DeathReasons;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.util.ShopEntry;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.packet.PortalDestinationPacket;
import org.agmas.noellesroles.role.ModRoles;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class MieRole extends NormalRole {
    enum Stone {
        TIME, POWER, SPACE, MIND, REALITY, SOUL, SNAP;

        final String key = name().toLowerCase(Locale.ROOT);
        final ResourceLocation id = Noellesroles.id("mie_" + key);
        int bit() { return 1 << ordinal(); }
    }

    // 现实宝石是被动，不占切换槽位。
    private static final List<Stone> SLOTS = List.of(Stone.TIME, Stone.POWER, Stone.SPACE, Stone.MIND,
            Stone.SOUL, Stone.SNAP);

    public MieRole(ResourceLocation id) {
        super(id, 0x9A56BD, false, true, MoodType.FAKE, Integer.MAX_VALUE, true);
        setRoleData(GloveData::new);
    }

    public static void registerEvents() {
        StoneRound.register();
    }

    public static void registerSkills() {
        RoleSkill.register(ModRoles.MIEJIANGUO, SLOTS.stream().map(stone ->
                RoleSkill.skill(stone.id, "skill.noellesroles.miejianguo." + stone.key,
                        ctx -> RoleData.test(GloveData.class, ctx.player(), data -> data.cast(stone, ctx.player())))
                        .cooldownSeconds(stone == Stone.SNAP ? 0 : 60).showOnHud(true).build())
                .toArray(RoleSkill.Definition[]::new));
    }

    static Component message(String key) {
        return Component.translatable("message.noellesroles.miejianguo." + key);
    }

    public static Component status(Player player, int slot) {
        var data = RoleData.getNullable(GloveData.class, player);
        if (data == null || slot < 0 || slot >= SLOTS.size()) return null;
        var stone = SLOTS.get(slot);
        if (data.used(stone)) return message("spent");
        if (!data.has(stone)) return message(stone == Stone.TIME && data.reserved ? "corpse" : "locked");
        return null;
    }

    public static boolean canOpenMap(Player player, int slot) {
        return slot == SLOTS.indexOf(Stone.SPACE) && status(player, slot) == null
                && player.getMainHandItem().is(ModItems.INFINITY_GLOVE)
                && SREAbilityPlayerComponent.KEY.get(player).canUseSkill(Stone.SPACE.id);
    }

    public static void select(ServerPlayer sp, PortalDestinationPacket point) {
        var data = RoleData.getNullable(GloveData.class, sp);
        int slot = SLOTS.indexOf(Stone.SPACE);
        if (data == null || !canOpenMap(sp, slot)) return;
        data.destination = point;
        try {
            RoleSkill.beginUse(sp, null, slot, RoleSkill.Phase.PRESS, false);
        } finally {
            data.destination = null;
        }
    }

    @Override
    public List<ItemStack> getDefaultItems() {
        return List.of(ModItems.INFINITY_GLOVE.getDefaultInstance());
    }

    @Override
    public List<ShopEntry> getShopEntries() {
        List<ShopEntry> entries = new ArrayList<>();
        entries.add(new ShopEntry(TMMItems.LOCKPICK.getDefaultInstance(), 50, ShopEntry.Type.TOOL));
        for (Stone stone : Stone.values()) {
            if (stone == Stone.SNAP) continue;
            entries.add(new ShopEntry(ModItems.MIE_STONES[stone.ordinal()].getDefaultInstance(), 130, ShopEntry.Type.TOOL) {
                @Override
                public boolean canBuy(Player player) {
                    var data = RoleData.getNullable(GloveData.class, player);
                    if (data == null || data.has(stone) || !SREGameWorldComponent.getInstance(player)
                            .isRole(player, ModRoles.MIEJIANGUO)) return false;
                    if (stone == Stone.TIME && (player instanceof ServerPlayer sp ? StoneRound.reserved(sp) : data.reserved)) {
                        setFailedMessage(message("recover"));
                        return false;
                    }
                    return super.canBuy(player);
                }

                @Override
                public boolean onBuy(Player player) {
                    if (!(player instanceof ServerPlayer sp) || !canBuy(sp)) return false;
                    return RoleData.test(GloveData.class, sp, data -> data.unlock(stone));
                }
            });
        }
        return entries;
    }

    public static boolean immune(Player victim, Player killer, ResourceLocation cause) {
        return !CharaMeta.isGenocideOverwrite(killer, victim, cause) && immune(victim, cause);
    }

    public static boolean immune(Player victim, ResourceLocation cause) {
        if (DeathReasons.REVOLVER.equals(cause) || DeathReasons.DERRINGER.equals(cause)
                || DeathReasons.EXECUTE.equals(cause) || DeathReasons.ZERO_ONE_FIVE.equals(cause)
                || DeathReasons.PIRATE_FLINTLOCK.equals(cause) || DeathReasons.DESERT_EAGLE.equals(cause)
                || cause != null && cause.getPath().equals("silenced_pistol_shot")) return false;
        var game = SREGameWorldComponent.getInstance(victim);
        return game.isRunning() && game.isRole(victim, ModRoles.MIEJIANGUO)
                && RoleData.test(GloveData.class, victim, data -> data.has(Stone.REALITY));
    }

    @Override
    public boolean allowDeath(Player victim, Player killer, ResourceLocation cause, boolean body) {
        return !immune(victim, killer, cause);
    }
}
