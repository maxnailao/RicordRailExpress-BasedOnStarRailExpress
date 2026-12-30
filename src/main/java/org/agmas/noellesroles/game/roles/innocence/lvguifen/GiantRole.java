package org.agmas.noellesroles.game.roles.innocence.lvguifen;

import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.event.AllowPlayerPunching;
import io.wifi.starrailexpress.event.OnGameEnd;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

public final class GiantRole extends NormalRole {
    public GiantRole(ResourceLocation id) {
        super(id, 0x69CB36, true, false, MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false);
        setRoleData(GiantRoleData::new);
    }

    public static void registerEvents() {
        AllowPlayerPunching.EVENT.register(player -> GiantRoleData.remaining(player) > 0);
        OnGameEnd.EVENT.register((level, game) -> {
            for (var player : level.players()) {
                var data = RoleData.getNullable(GiantRoleData.class, player);
                if (data != null) data.clear();
            }
        });
    }

    @Override
    public InteractionResult leftClickEntity(Player player, Entity victim) {
        if (!(victim instanceof Player) || GiantRoleData.remaining(player) <= 0) return InteractionResult.PASS;
        if (player instanceof ServerPlayer sp && victim instanceof ServerPlayer target) {
            GiantRoleData.punch(sp, target);
        }
        return InteractionResult.CONSUME;
    }
}
