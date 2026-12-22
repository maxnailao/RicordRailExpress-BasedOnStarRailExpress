package org.agmas.noellesroles.client.screen;

import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import net.exmo.sre.loading.CinemaUiBridge;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.packet.DianxueMasterClickC2SPacket;
import org.agmas.noellesroles.packet.DianxueMasterSyncS2CPacket;

public class DianxueMasterScreen extends Screen {

    public static DianxueMasterScreen CURRENT;

    private static final int POINT_COUNT = 5;
    private static final int BG = 0xCC0A0A14;
    private static final int BODY = 0xFF3A3A5A;
    private static final int DIM = 0xFF555555;
    private static final int RED = 0xFFFF3030;
    private static final int HIT_COLOR = 0xFF55FF55;
    private static final int R = 15;

    private int phase;
    private int activeIndex;
    private String targetName;
    private long endAtMillis;
    private long maxMillis;

    public DianxueMasterScreen(DianxueMasterSyncS2CPacket p) {
        super(Component.translatable("screen.noellesroles.dianxue_master.title",
                p.targetName() == null || p.targetName().isEmpty() ? "?" : p.targetName()));
        this.phase = p.phase();
        this.activeIndex = p.activeIndex();
        this.targetName = p.targetName();
        applyTiming(p);
    }

    private void applyTiming(DianxueMasterSyncS2CPacket p) {
        this.phase = p.phase();
        this.activeIndex = p.activeIndex();
        if (p.targetName() != null && !p.targetName().isEmpty()) this.targetName = p.targetName();
        this.maxMillis = p.maxTicks() * 50L;
        this.endAtMillis = System.currentTimeMillis() + p.remainingTicks() * 50L;
    }

    @Override protected void init() { super.init(); CURRENT = this; }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void removed() { if (CURRENT == this) CURRENT = null; super.removed(); }

    public static void handleSync(DianxueMasterSyncS2CPacket p) {
        Minecraft client = Minecraft.getInstance();
        switch (p.action()) {
            case 0 -> client.setScreen(new DianxueMasterScreen(p));
            case 1 -> { if (CURRENT != null) CURRENT.applyTiming(p); }
            case 2 -> { if (CURRENT != null) client.setScreen(null); }
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        UiSurface.midnightBackdrop(g, this.width, this.height, SRETheme.SIGNAL);
        int cx = this.width / 2;
        int top = this.height / 2 - 100;
        int panelW = 248;
        int panelH = 266;
        UiSurface.obsidianPanel(g, cx - panelW / 2, top - 28, panelW, panelH, SRETheme.GOLD, 0.96F);
        g.drawCenteredString(this.font, this.title, cx, top - 19, SRETheme.TITLE);
        UiSurface.brassRailDivider(g, cx - panelW / 2 + 16, top - 6, panelW - 32, SRETheme.GOLD, 0.85F);

        super.render(g, mouseX, mouseY, partialTick);

        drawBody(g, cx, top);

        long now = System.currentTimeMillis();
        boolean blink = (now / 180L) % 2 == 0;
        for (int i = 0; i < POINT_COUNT; i++) {
            int[] xy = pointPos(cx, top, i);
            boolean active = i == activeIndex;
            int col = active ? (blink ? SRETheme.EMBER : SRETheme.SIGNAL) : SRETheme.BRONZE;
            UiSurface.circle(g, xy[0], xy[1], R, active ? SRETheme.withAlpha(col, 0.92F) : 0xCC221E26);
            if (active) {
                CinemaUiBridge.fillRadialGlow(g, xy[0], xy[1], R * 1.9F, R * 1.9F,
                        SRETheme.withAlpha(SRETheme.EMBER, blink ? 0.34F : 0.16F),
                        SRETheme.withAlpha(SRETheme.SIGNAL, 0.0F), true);
                CinemaUiBridge.drawDiamond(g, xy[0], xy[1], 5, SRETheme.GILT);
            } else {
                CinemaUiBridge.drawDiamond(g, xy[0], xy[1], 3, SRETheme.BORDER);
            }
        }

        renderTimerBar(g);
        String hintKey = phase == 0 ? "screen.noellesroles.dianxue_master.gate_hint"
                : "screen.noellesroles.dianxue_master.hint";
        Component hint = phase == 0
                ? Component.translatable(hintKey)
                : Component.translatable(hintKey, activeIndex + 1, POINT_COUNT);
        g.drawCenteredString(this.font, hint.getString(), cx, top + 206, SRETheme.TITLE);
    }

    // 自绘界面已铺满整屏底色；屏蔽原版 renderBackground，避免原版对已绘制内容再做模糊并叠加泥土遮罩。
    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
    }

    private void renderTimerBar(GuiGraphics g) {
        int cx = this.width / 2;
        int bw = 200;
        int bx = cx - bw / 2;
        int by = this.height / 2 + 122;
        float frac = maxMillis > 0 ? Math.max(0f, Math.min(1f, (endAtMillis - System.currentTimeMillis()) / (float) maxMillis)) : 0f;
        UiSurface.progressRail(g, bx, by, bw, 7, frac, frac < 0.25f ? SRETheme.SIGNAL : SRETheme.GOLD);
    }

    private void drawBody(GuiGraphics g, int cx, int top) {
        int bodyFill = 0xCC241F2C;
        int bodyBorder = SRETheme.BORDER;
        UiSurface.card(g, cx - 22, top, 44, 40, bodyFill, bodyBorder, UiSurface.RADIUS_CARD);
        UiSurface.card(g, cx - 22, top + 45, 44, 70, bodyFill, bodyBorder, UiSurface.RADIUS_ROW);
        UiSurface.card(g, cx - 22, top + 115, 18, 70, bodyFill, bodyBorder, UiSurface.RADIUS_ROW);
        UiSurface.card(g, cx + 4, top + 115, 18, 70, bodyFill, bodyBorder, UiSurface.RADIUS_ROW);
        UiSurface.card(g, cx - 42, top + 48, 18, 10, bodyFill, bodyBorder, UiSurface.RADIUS_ROW);
        UiSurface.card(g, cx + 24, top + 48, 18, 10, bodyFill, bodyBorder, UiSurface.RADIUS_ROW);
    }

    private int[] pointPos(int cx, int top, int i) {
        return switch (i) {
            case 0 -> new int[]{cx, top + 20};
            case 1 -> new int[]{cx, top + 70};
            case 2 -> new int[]{cx, top + 105};
            case 3 -> new int[]{cx - 13, top + 155};
            default -> new int[]{cx + 13, top + 155};
        };
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button == 0 && activeIndex >= 0 && activeIndex < POINT_COUNT) {
            int cx = this.width / 2;
            int top = this.height / 2 - 100;
            int[] xy = pointPos(cx, top, activeIndex);
            if ((mx - xy[0]) * (mx - xy[0]) + (my - xy[1]) * (my - xy[1]) <= R * R) {
                ClientPlayNetworking.send(new DianxueMasterClickC2SPacket(activeIndex));
                return true;
            }
        }
        return super.mouseClicked(mx, my, button);
    }
}
