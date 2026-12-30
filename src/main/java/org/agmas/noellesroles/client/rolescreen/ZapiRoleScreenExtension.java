package org.agmas.noellesroles.client.rolescreen;

import io.wifi.starrailexpress.client.gui.screen.ingame.RoleScreenHelper;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.level.GameType;
import org.agmas.noellesroles.client.widget.ZapiPlayerWidget;
import org.agmas.noellesroles.role.ModRoles;

public final class ZapiRoleScreenExtension extends PlayerListRoleScreenExtension<PlayerInfo> {
    @Override
    protected RoleScreenHelper<PlayerInfo> createHelper(LocalPlayer player) {
        var list = new RoleScreenHelper<PlayerInfo>(player, ModRoles.ZAPI,
                (screen, x, y, info, index) -> screen.addRoleWidget(new ZapiPlayerWidget(x, y, info)),
                TEXT_PROVIDER, ZapiPlayerWidget::drawHint,
                () -> player.connection.getOnlinePlayers().stream()
                        .filter(info -> !info.getProfile().getId().equals(player.getUUID()))
                        .filter(info -> info.getGameMode() == GameType.ADVENTURE || info.getGameMode() == GameType.SURVIVAL)
                        .toList());
        list.setNameExtractor(info -> info.getProfile().getName());
        return list;
    }
}
