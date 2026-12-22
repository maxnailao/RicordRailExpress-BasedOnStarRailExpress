package io.wifi.starrailexpress.client.gui.screen;

import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import io.wifi.starrailexpress.content.minigame.QuestMinigame;
import io.wifi.starrailexpress.network.packet.ScoreboardDataS2CPacket;
import io.wifi.starrailexpress.network.packet.ScoreboardRequestC2SPacket;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 小游戏积分榜界面
 * <p>
 * 显示指定小游戏的排行榜数据。
 * 数据从服务端请求，通过 S2C 网络包获取，不依赖本地存储。
 * </p>
 */
public class MinigameScoreboardScreen extends Screen {

    private static final int PANEL_WIDTH = 260;
    private static final int ROW_HEIGHT = 22;
    private static final int VISIBLE_ROWS = 10;
    private static final SimpleDateFormat DATE_FORMAT = new SimpleDateFormat("MM/dd HH:mm");

    /** 客户端缓存：从服务端接收到的积分榜数据 */
    private static final Map<String, List<ScoreboardDataS2CPacket.Entry>> CLIENT_CACHE =
            new ConcurrentHashMap<>();

    private final String minigameId;
    private final Screen parent;
    private int scrollOffset = 0;
    private int maxScroll = 0;
    private boolean loading = true;

    public MinigameScoreboardScreen(String minigameId, Screen parent) {
        super(Component.translatable("screen.noellesroles.scoreboard.title"));
        this.minigameId = minigameId;
        this.parent = parent;
    }

    /**
     * 由 S2C 网络包接收器调用，缓存服务端返回的积分榜数据
     */
    public static void onScoreboardDataReceived(ScoreboardDataS2CPacket packet) {
        CLIENT_CACHE.put(packet.minigameId(), Collections.unmodifiableList(packet.entries()));
    }

    @Override
    protected void init() {
        super.init();
        loading = true;
        // 向服务端请求积分榜数据
        ClientPlayNetworking.send(new ScoreboardRequestC2SPacket(minigameId));
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        UiSurface.backdrop(g, this.width, this.height);
        super.render(g, mouseX, mouseY, partialTick);

        int centerX = this.width / 2;
        int centerY = this.height / 2;
        int panelLeft = centerX - PANEL_WIDTH / 2;
        int panelRight = centerX + PANEL_WIDTH / 2;
        int panelTop = centerY - 94;
        int panelBottom = centerY + 94;

        UiSurface.obsidianPanel(g, panelLeft, panelTop, PANEL_WIDTH, panelBottom - panelTop, SRETheme.GOLD, 1.0F);

        QuestMinigame game = io.wifi.starrailexpress.content.minigame.QuestMinigames.get(minigameId);
        String title = game != null ? game.displayName().getString() : minigameId;
        UiSurface.brassHeader(g, this.font, panelLeft + 1, panelTop + 1, PANEL_WIDTH - 2, 24,
                Component.literal(Component.translatable("screen.noellesroles.scoreboard.title").getString() + " - " + title),
                null, SRETheme.GOLD);

        int headerY = panelTop + 30;
        g.drawString(this.font, "#", panelLeft + 10, headerY, SRETheme.MUTED, false);
        g.drawString(this.font,
                Component.translatable("screen.noellesroles.scoreboard.player").getString(),
                panelLeft + 32, headerY, SRETheme.MUTED, false);
        g.drawString(this.font,
                Component.translatable("screen.noellesroles.scoreboard.score").getString(),
                panelRight - 78, headerY, SRETheme.MUTED, false);
        g.drawString(this.font,
                Component.translatable("screen.noellesroles.scoreboard.time").getString(),
                panelRight - 138, headerY, SRETheme.MUTED, false);

        UiSurface.brassRailDivider(g, panelLeft + 8, headerY + 11, PANEL_WIDTH - 16, SRETheme.GOLD, 0.7F);

        List<ScoreboardDataS2CPacket.Entry> scores = CLIENT_CACHE.getOrDefault(minigameId, Collections.emptyList());
        int dataStartY = headerY + 16;

        if (scores.isEmpty() && loading) {
            g.drawCenteredString(this.font,
                    Component.translatable("screen.noellesroles.scoreboard.loading"),
                    centerX, centerY, SRETheme.MUTED);
            loading = false;
        } else if (scores.isEmpty()) {
            g.drawCenteredString(this.font,
                    Component.translatable("screen.noellesroles.scoreboard.empty"),
                    centerX, centerY, SRETheme.MUTED);
        } else {
            if (maxScroll == 0 && scores.size() > VISIBLE_ROWS) {
                int totalHeight = scores.size() * ROW_HEIGHT;
                int visibleHeight = VISIBLE_ROWS * ROW_HEIGHT;
                maxScroll = Math.max(0, totalHeight - visibleHeight);
            }

            int firstVisible = scrollOffset / ROW_HEIGHT;
            for (int i = firstVisible; i < Math.min(scores.size(), firstVisible + VISIBLE_ROWS + 1); i++) {
                int rowY = dataStartY + i * ROW_HEIGHT - scrollOffset;
                if (rowY < panelTop + 42 || rowY > panelBottom - 16) continue;

                ScoreboardDataS2CPacket.Entry entry = scores.get(i);

                int rankColor = i == 0 ? SRETheme.GILT : (i == 1 ? 0xFFD9E1EE : (i == 2 ? 0xFFE09F67 : SRETheme.IVORY));
                UiSurface.card(g, panelLeft + 6, rowY, PANEL_WIDTH - 14, ROW_HEIGHT - 2,
                        i % 2 == 0 ? SRETheme.CARD_BG : SRETheme.SURFACE_BOTTOM_ALT,
                        i < 3 ? SRETheme.withAlpha(rankColor, 0.65F) : SRETheme.CARD_BORDER,
                        UiSurface.RADIUS_CHIP);

                g.drawString(this.font, String.valueOf(i + 1), panelLeft + 12, rowY + 6, rankColor, false);
                g.drawString(this.font, entry.playerName(), panelLeft + 32, rowY + 6, SRETheme.IVORY, false);
                g.drawString(this.font, String.valueOf(entry.score()), panelRight - 78, rowY + 6, SRETheme.GREEN, false);
                g.drawString(this.font, DATE_FORMAT.format(new Date(entry.timestamp())),
                        panelRight - 138, rowY + 6, SRETheme.MUTED, false);
            }
        }

        if (maxScroll > 0) {
            int scrollBarX = panelRight - 9;
            int scrollBarH = panelBottom - panelTop - 52;
            int thumbH = Math.max(18, (int) ((float) (VISIBLE_ROWS * ROW_HEIGHT)
                    / (scores.size() * ROW_HEIGHT) * scrollBarH));
            int thumbY = panelTop + 44 + (int) ((float) scrollOffset / maxScroll * (scrollBarH - thumbH));
            UiSurface.scrollbar(g, scrollBarX, panelTop + 44, scrollBarH, thumbY, thumbH, false);
        }

        g.drawCenteredString(this.font,
                Component.translatable("screen.noellesroles.scoreboard.close_hint"),
                centerX, panelBottom + 8, SRETheme.MUTED);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
        scrollOffset = Mth.clamp((int) (scrollOffset - scrollY * ROW_HEIGHT), 0, maxScroll);
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE || keyCode == GLFW.GLFW_KEY_GRAVE_ACCENT) {
            onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void onClose() {
        if (minecraft != null) {
            minecraft.setScreen(parent);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
