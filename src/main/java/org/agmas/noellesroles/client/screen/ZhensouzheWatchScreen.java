package org.agmas.noellesroles.client.screen;

import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.client.ZhensouzheClient;
import org.agmas.noellesroles.game.roles.innocence.zhensouzhe.ZhensouzheHandler;

import java.util.Comparator;
import java.util.List;

/** 按名字排列所有在线候选，不在选人列表提前公布生死。 */
public final class ZhensouzheWatchScreen extends Screen {
    private List<PlayerInfo> players = List.of();
    private int left, top, rows, offset;

    public ZhensouzheWatchScreen() {
        super(Component.translatable("screen.zhensouzhe.watch", ZhensouzheHandler.WATCH_COST,
                ZhensouzheHandler.WATCH_TICKS / 20));
    }

    @Override
    protected void init() {
        players = minecraft.player.connection.getOnlinePlayers().stream()
                .filter(p -> !p.getProfile().getId().equals(minecraft.player.getUUID()))
                .sorted(Comparator.comparing(p -> p.getProfile().getName(), String.CASE_INSENSITIVE_ORDER))
                .toList();
        rows = Math.clamp((height - 92) / 26, 1, Math.max(1, Math.min(8, (players.size() + 1) / 2)));
        left = (width - 288) / 2;
        top = (height - rows * 26 - 72) / 2;
        offset = Math.min(offset, lastRow());
    }

    private int lastRow() {
        return Math.max(0, (players.size() + 1) / 2 - rows);
    }

    private int indexAt(double mx, double my) {
        int x = (int) (mx - left - 10);
        int y = (int) (my - top - 44);
        if (x < 0 || x >= 268 || y < 0 || y >= rows * 26 || x % 136 >= 132 || y % 26 >= 23) return -1;
        return (offset + y / 26) * 2 + x / 136;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float delta) {
        UiSurface.backdrop(g, width, height);
        int h = rows * 26 + 72;
        UiSurface.modalFrame(g, font, left, top, 288, h, title,
                Component.translatable("screen.zhensouzhe.select"), SRETheme.GOLD);
        int hover = indexAt(mx, my);
        for (int i = 0; i < rows * 2 && offset * 2 + i < players.size(); i++) {
            int index = offset * 2 + i;
            var profile = players.get(index).getProfile();
            int x = left + 10 + i % 2 * 136;
            int y = top + 44 + i / 2 * 26;
            UiSurface.controlCard(g, x, y, 132, 23, hover == index ? 1 : 0, false, true, SRETheme.GOLD, 1);
            UiSurface.drawPlayerAvatar(g, profile.getId(), x + 4, y + 4, 15, 1, false);
            g.drawString(font, font.plainSubstrByWidth(profile.getName(), 104), x + 24, y + 7,
                    hover == index ? SRETheme.GOLD : SRETheme.TEXT);
        }
        if (players.isEmpty()) g.drawCenteredString(font, Component.translatable("screen.zhensouzhe.empty"),
                width / 2, top + 51, SRETheme.MUTED);
        if (lastRow() > 0) {
            int y = top + 44 + offset * (rows * 26 - 16) / lastRow();
            g.fill(left + 281, y, left + 283, y + 13, SRETheme.GOLD);
        }
        g.drawCenteredString(font, Component.translatable("screen.zhensouzhe.cancel"), width / 2,
                top + h - 19, SRETheme.MUTED);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        offset = Math.clamp(offset - (int) Math.signum(dy), 0, lastRow());
        return true;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int index = indexAt(mx, my);
        if (button != 0 || index < 0 || index >= players.size()) return false;
        if (ZhensouzheClient.active(minecraft)) ZhensouzheClient.select(players.get(index).getProfile().getId());
        onClose();
        return true;
    }

    @Override
    public void tick() {
        if (!ZhensouzheClient.active(minecraft)) onClose();
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
