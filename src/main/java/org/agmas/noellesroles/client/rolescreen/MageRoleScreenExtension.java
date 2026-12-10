package org.agmas.noellesroles.client.rolescreen;

import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedInventoryScreen;
import io.wifi.starrailexpress.client.gui.screen.ingame.RoleScreenHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.GameType;
import org.agmas.noellesroles.client.widget.MagePlayerWidget;
import org.agmas.noellesroles.game.roles.innocence.mage.MageRole;
import org.agmas.noellesroles.role.ModRoles;

import java.awt.Color;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 魔法师「变形术」背包界面扩展：打开背包时在下方显示可变形玩家的头像列表，
 * 点击头像即请求把对方变成随机动物（花费与冷却校验在服务端）。
 *
 * <p>
 * 与巫师「盔甲护身」的选人列表同构：列表/分页/搜索由
 * {@link io.wifi.starrailexpress.client.gui.screen.ingame.RoleScreenHelper} 负责，
 * 本类只提供条目、控件与提示。
 * </p>
 */
public final class MageRoleScreenExtension extends PlayerListRoleScreenExtension<PlayerInfo> {

    public MageRoleScreenExtension() {
    }

    /** 列表在 init 开头填充即可（选人列表是最底层内容，不会被其它控件盖住）。 */
    @Override
    protected RoleScreenHelper<PlayerInfo> createHelper(LocalPlayer player) {
        RoleScreenHelper<PlayerInfo> helper = new RoleScreenHelper<>(
                player,
                ModRoles.MAGE,
                this::createMageWidget,
                TEXT_PROVIDER,
                this::drawMageHint,
                this::getEligiblePlayers);
        helper.setNameExtractor(info -> info.getProfile().getName());
        return helper;
    }

    private Button createMageWidget(LimitedInventoryScreen screen, int x, int y, PlayerInfo playerInfo, int index) {
        MagePlayerWidget widget = new MagePlayerWidget(screen, x, y, playerInfo);
        screen.addRoleWidget(widget);
        return widget;
    }

    /** 列表上方的提示：花费 + 冷却状态。 */
    private void drawMageHint(GuiGraphics context, java.awt.Point point) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) {
            return;
        }
        Component text = Component.translatable("hud.noellesroles.mage.pick_target",
                String.valueOf(MageRole.skillCost()));
        int cooldown = MageRole.cooldownRemaining(client.player);
        if (cooldown > 0) {
            text = Component.translatable("hud.noellesroles.mage.on_cooldown",
                    String.valueOf((cooldown + 19) / 20));
        } else if (!MageRole.hasEnoughMoney(client.player)) {
            text = Component.translatable("hud.noellesroles.mage.not_enough_money",
                    String.valueOf(MageRole.skillCost()));
        }
        int color = cooldown > 0 || !MageRole.hasEnoughMoney(client.player)
                ? Color.RED.getRGB() : Color.CYAN.getRGB();
        context.drawString(client.font, text, point.x - client.font.width(text) / 2, point.y + 40, color);
    }

    /** 可选目标：其它存活玩家（对局中存活 = 冒险模式）。 */
    private List<PlayerInfo> getEligiblePlayers() {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || client.player == null || client.getConnection() == null) {
            return List.of();
        }
        return client.getConnection().getOnlinePlayers().stream()
                .filter(info -> !info.getProfile().getId().equals(client.player.getUUID())
                        && info.getGameMode() == GameType.ADVENTURE)
                .collect(Collectors.toList());
    }
}
