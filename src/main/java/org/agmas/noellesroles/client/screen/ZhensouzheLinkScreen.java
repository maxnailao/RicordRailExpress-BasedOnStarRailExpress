package org.agmas.noellesroles.client.screen;

import com.mojang.math.Axis;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import org.agmas.noellesroles.client.ZhensouzheClient;
import org.agmas.noellesroles.game.roles.innocence.zhensouzhe.ZhensouzheHandler;
import org.agmas.noellesroles.packet.ZhensouzheLinkPacket;

/** 四路信号配对。颜色和字母双重标记，支持拖拽或依次点选两端。 */
public final class ZhensouzheLinkScreen extends Screen {
    private static final int[] COLORS = {0xFF72D5F5, 0xFFFFBF58, 0xFF88E296, 0xFFF88CA3};
    private final ZhensouzheLinkPacket puzzle;
    private final char[] connections = {'-', '-', '-', '-'};
    private int selected = -1, complete, errorTicks;
    private int ticks = ZhensouzheHandler.LINK_TICKS;

    public ZhensouzheLinkScreen(ZhensouzheLinkPacket puzzle) {
        super(Component.translatable("screen.zhensouzhe.link", ZhensouzheHandler.QUERY_COST));
        this.puzzle = puzzle;
    }

    private int x(boolean right) { return width / 2 + (right ? 97 : -97); }
    private int y(int row) { return height / 2 - 37 + row * 30; }

    private int hit(double mx, double my, boolean right) {
        if (Math.abs(mx - x(right)) <= 19) {
            for (int i = 0; i < 4; i++) if (Math.abs(my - y(i)) <= 12) return i;
        }
        return -1;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float delta) {
        int cx = width / 2, cy = height / 2;
        UiSurface.backdrop(g, width, height);
        var info = minecraft.player.connection.getPlayerInfo(puzzle.target());
        UiSurface.modalFrame(g, font, cx - 136, cy - 98, 272, 196, title,
                Component.literal((info == null ? "..." : info.getProfile().getName()) + "   /   " + complete + " / 4"),
                SRETheme.GOLD);
        for (int i = 0; i < 4; i++) {
            if (connections[i] != '-') wire(g, i, x(true), y(connections[i] - '0'));
        }
        if (selected >= 0) wire(g, selected, mx, my);
        for (int i = 0; i < 4; i++) {
            terminal(g, false, i, i, hit(mx, my, false) == i || selected == i);
            terminal(g, true, i, puzzle.wires().charAt(i) - 'A', hit(mx, my, true) == i);
        }
        g.drawCenteredString(font, Component.translatable(errorTicks > 0
                ? "screen.zhensouzhe.mismatch" : "screen.zhensouzhe.connect"), cx, cy + 72,
                errorTicks > 0 ? 0xFFFF8B80 : SRETheme.TEXT);
        g.fill(cx - 114, cy + 89, cx - 114 + 228 * ticks / ZhensouzheHandler.LINK_TICKS, cy + 90, SRETheme.GOLD);
    }

    private void terminal(GuiGraphics g, boolean right, int row, int label, boolean hover) {
        int x = x(right), y = y(row);
        int color = COLORS[label];
        boolean done = connections[label] != '-';
        UiSurface.controlCard(g, x - 18, y - 11, 36, 22, hover ? 1 : 0, done, !done, color, 1);
        g.drawCenteredString(font, String.valueOf((char) ('A' + label)), x, y - 4, color);
        int pin = x + (right ? -16 : 16);
        g.fill(pin - 3, y - 3, pin + 3, y + 3, color);
        if (!done) g.fill(pin - 1, y - 1, pin + 1, y + 1, 0xFF211B16);
    }

    private void wire(GuiGraphics g, int row, int endX, int endY) {
        int dx = endX - x(false), dy = endY - y(row);
        int length = (int) Math.hypot(dx, dy);
        var pose = g.pose();
        pose.pushPose();
        pose.translate(x(false), y(row), 0);
        pose.mulPose(Axis.ZP.rotation((float) Math.atan2(dy, dx)));
        g.fill(0, -3, length, 3, 0xFF15110F);
        g.fill(0, -1, length, 1, COLORS[row]);
        pose.popPose();
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button != 0) return false;
        int left = hit(mx, my, false);
        if (left >= 0 && connections[left] == '-') {
            selected = left;
            return true;
        }
        return connect(hit(mx, my, true));
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        return button == 0 && connect(hit(mx, my, true));
    }

    private boolean connect(int row) {
        if (selected < 0 || row < 0) return false;
        int from = selected;
        selected = -1;
        if (puzzle.wires().charAt(row) != 'A' + from) {
            errorTicks = 20;
            return true;
        }
        connections[from] = (char) ('0' + row);
        errorTicks = 0;
        complete++;
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 0.7F + complete * 0.15F));
        if (complete == 4) {
            ClientPlayNetworking.send(new ZhensouzheLinkPacket(puzzle.target(), puzzle.session(), new String(connections)));
            onClose();
        }
        return true;
    }

    @Override
    public void tick() {
        if (errorTicks > 0) errorTicks--;
        if (!ZhensouzheClient.active(minecraft) || minecraft.player.connection.getPlayerInfo(puzzle.target()) == null) {
            onClose();
        } else if (--ticks <= 0) {
            minecraft.player.displayClientMessage(Component.translatable("message.noellesroles.zhensouzhe.expired"), true);
            onClose();
        }
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
