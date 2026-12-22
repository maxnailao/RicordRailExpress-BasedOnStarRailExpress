package org.agmas.noellesroles.game.modes.werewolf.client;

import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import net.exmo.sre.loading.CinemaUiBridge;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.game.modes.werewolf.WerewolfPhase;
import org.agmas.noellesroles.game.modes.werewolf.WerewolfRoleDef;
import org.agmas.noellesroles.game.modes.werewolf.network.WerewolfVoteC2SPacket;

/**
 * 狼人杀投票界面 v2（白天放逐投票 / PK投票）
 * 面板式布局：标题区 + 座位按钮网格 + 弃票按钮 + 倒计时条 + 身份脚注
 * Author: jiale
 */
public class WerewolfVoteScreen extends Screen {

    private static final int PANEL_WIDTH = 320;
    private static final int BTN_COLS = 3;
    private static final int BTN_H = 20;
    private static final int BTN_GAP = 4;
    private static final int COLOR_DAY_ACCENT = 0xFFFFC94A;

    public WerewolfVoteScreen() {
        super(Component.translatable("werewolf.screen.vote.title"));
    }

    @Override
    protected void init() {
        super.init();
        rebuildButtons();
    }

    private int seatButtonCount() {
        int count = 0;
        for (Integer seat : WerewolfClientState.aliveSeats) {
            if (seat == WerewolfClientState.mySeat) continue;
            count++;
        }
        return count;
    }

    private int panelHeight() {
        int rows = (seatButtonCount() + BTN_COLS - 1) / BTN_COLS;
        // 标题区 52 + 座位行 + 弃票按钮 + 底部倒计时区 30
        return 52 + (rows + 1) * (BTN_H + BTN_GAP) + 34;
    }

    private void rebuildButtons() {
        clearWidgets();

        int centerX = this.width / 2;
        int panelX = centerX - PANEL_WIDTH / 2;
        int startY = (this.height - panelHeight()) / 2 + 52;

        int btnW = (PANEL_WIDTH - 20 - (BTN_COLS - 1) * BTN_GAP) / BTN_COLS;
        int index = 0;
        for (Integer seat : WerewolfClientState.aliveSeats) {
            // 不能投自己（服务端同样校验）
            if (seat == WerewolfClientState.mySeat) {
                continue;
            }
            int col = index % BTN_COLS;
            int row = index / BTN_COLS;
            int x = panelX + 10 + col * (btnW + BTN_GAP);
            int y = startY + row * (BTN_H + BTN_GAP);
            final int targetSeat = seat;
            WerewolfSeatButton btn = new WerewolfSeatButton(x, y, btnW, BTN_H, targetSeat,
                    WerewolfClientState.getSeatName(targetSeat), b -> {
                        ClientPlayNetworking.send(new WerewolfVoteC2SPacket(targetSeat));
                        onClose();
                    });
            addRenderableWidget(btn);
            index++;
        }

        // 弃票按钮
        int skipY = startY + ((index + BTN_COLS - 1) / BTN_COLS) * (BTN_H + BTN_GAP);
        Button abstainBtn = Button.builder(Component.translatable("werewolf.screen.vote.abstain"), b -> {
            ClientPlayNetworking.send(new WerewolfVoteC2SPacket(-1));
            onClose();
        }).bounds(panelX + 10, skipY, PANEL_WIDTH - 20, BTN_H).build();
        addRenderableWidget(abstainBtn);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        boolean isPkVote = WerewolfClientState.phase == WerewolfPhase.DAY_VOTE_PK_RESULT;
        int accent = isPkVote ? SRETheme.SIGNAL : SRETheme.GOLD;
        int centerX = this.width / 2;
        int panelX = centerX - PANEL_WIDTH / 2;
        int panelH = panelHeight();
        int panelY = (this.height - panelH) / 2;

        UiSurface.midnightBackdrop(graphics, this.width, this.height, accent);
        UiSurface.obsidianPanel(graphics, panelX, panelY, PANEL_WIDTH, panelH, accent, 1.0F);

        // === 标题区 ===
        CinemaUiBridge.drawDiamond(graphics, panelX + 15, panelY + 14, 3, accent);
        Component title = isPkVote
                ? Component.translatable("werewolf.screen.vote.pk_title")
                : Component.translatable("werewolf.screen.vote.title");
        graphics.drawString(this.font, title, panelX + 24, panelY + 10, SRETheme.TITLE, true);
        graphics.drawString(this.font, Component.translatable("werewolf.screen.vote.hint"),
                panelX + 12, panelY + 26, SRETheme.MUTED, false);
        UiSurface.brassRailDivider(graphics, panelX + 12, panelY + 42, PANEL_WIDTH - 24, accent, 0.85F);

        super.render(graphics, mouseX, mouseY, partialTick);

        // === 底部：倒计时进度条 ===
        var mc = net.minecraft.client.Minecraft.getInstance();
        long currentTick = mc.level != null ? mc.level.getGameTime() : 0;
        float remaining = WerewolfClientState.getRemainingSeconds(currentTick);
        int barY = panelY + panelH - 22;
        if (remaining >= 0) {
            int barW = PANEL_WIDTH - 70;
            float total = WerewolfClientState.phase.durationTicks / 20.0f;
            float frac = total > 0 ? Math.min(1.0f, remaining / total) : 0;
            int barColor = remaining < 5 ? SRETheme.SIGNAL : COLOR_DAY_ACCENT;
            UiSurface.progressRail(graphics, panelX + 12, barY, barW, 6, frac, barColor);
            int timerColor = remaining < 5 ? SRETheme.EMBER : SRETheme.IVORY;
            graphics.drawString(this.font, String.format("%.0fs", remaining),
                    panelX + PANEL_WIDTH - 50, barY - 2, timerColor, true);
        }

        // === 轮次 + 身份脚注（左下） ===
        graphics.drawString(this.font,
                Component.translatable("werewolf.screen.round", WerewolfClientState.round),
                10, this.height - 27, SRETheme.MUTED, false);
        if (WerewolfClientState.mySeat >= 0) {
            WerewolfRoleDef roleDef = WerewolfRoleDef.byId(WerewolfClientState.myRoleId);
            Component footer = Component.translatable("werewolf.screen.my_identity",
                    WerewolfClientState.mySeat,
                    Component.translatable(roleDef.getTranslationKey()));
            graphics.drawString(this.font, footer, 10, this.height - 15, SRETheme.MUTED, false);
        }
    }

    // 自绘界面已铺满整屏底色；屏蔽原版 renderBackground，避免原版对已绘制内容再做模糊并叠加泥土遮罩。
    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
