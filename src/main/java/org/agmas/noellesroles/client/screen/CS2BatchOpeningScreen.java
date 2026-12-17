package org.agmas.noellesroles.client.screen;

import io.wifi.starrailexpress.index.SREDataComponentTypes;
import io.wifi.starrailexpress.index.TMMItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.agmas.noellesroles.cs2.CS2SkinInfo;

import java.util.List;

/**
 * 复古列车 · 批量开箱联票签收清单（支持逐张弹出动效）。
 */
public class CS2BatchOpeningScreen extends Screen {

    private final List<Integer> qualities;
    private final List<String> skinIds;
    private final List<Boolean> duplicates;

    private int panelX, panelY, panelW, panelH;
    private int gridX, gridY, gridW, gridH;
    private final int cardW = 74;
    private final int cardH = 84;
    private final int gap = 7;
    private int cols = 4;
    private int scroll = 0;

    private long openedAtMs = 0L;
    private boolean soundPlayed = false;

    public CS2BatchOpeningScreen(List<Integer> qualities, List<String> skinIds, List<Boolean> duplicates) {
        super(Component.literal("批量开箱签收单"));
        this.qualities = qualities;
        this.skinIds = skinIds;
        this.duplicates = duplicates;
    }

    @Override
    protected void init() {
        super.init();
        if (openedAtMs == 0L) {
            openedAtMs = System.currentTimeMillis();
        }
        if (!soundPlayed) {
            soundPlayed = true;
            boolean hasHigh = qualities.stream().anyMatch(q -> q >= 4);
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(
                    hasHigh ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE : SoundEvents.EXPERIENCE_ORB_PICKUP,
                    1.0f, 1.0f));
        }

        panelW = Math.min(width - 24, 580);
        panelH = Math.min(height - 20, 340);
        if (panelW < 280) panelW = Math.max(240, width - 8);
        if (panelH < 190) panelH = Math.max(170, height - 8);
        panelX = (width - panelW) / 2;
        panelY = (height - panelH) / 2;

        gridX = panelX + 16;
        gridY = panelY + 38;
        gridW = panelW - 38;
        gridH = panelH - 76;
        cols = Math.max(1, (gridW - 8) / (cardW + gap));

        addRenderableWidget(new VintageTrainTicketTheme.TicketButton(
                panelX + panelW / 2 - 64, panelY + panelH - 30, 128, 19,
                Component.literal("签收完毕 · 返回仓库"),
                b -> closeToWarehouse(),
                VintageTrainTicketTheme.ButtonStyle.PRIMARY));
    }

    private void closeToWarehouse() {
        CS2WarehouseScreen.isBoxOpening = false;
        if (minecraft != null) {
            minecraft.setScreen(new CS2WarehouseScreen());
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        float timeSec = VintageTrainTicketTheme.timeSeconds();
        float elapsed = (System.currentTimeMillis() - openedAtMs) / 1000.0f;

        VintageTrainTicketTheme.drawBackdrop(g, width, height, timeSec);
        VintageTrainTicketTheme.drawTicketPanel(g, font, panelX, panelY, panelW, panelH, timeSec, true);

        int cx = panelX + panelW / 2;
        g.drawCenteredString(font, "批量补给箱签收单 · 共 " + qualities.size() + " 件",
                cx, panelY + 15, VintageTrainTicketTheme.INK_DARK);
        VintageTrainTicketTheme.drawPerforatedDividerHorizontal(g, panelX + 16, panelY + 30, panelW - 32);

        VintageTrainTicketTheme.drawInsetWell(g, gridX, gridY, gridW, gridH);

        int totalRows = (qualities.size() + cols - 1) / cols;
        int contentH = totalRows * (cardH + gap) + 8;
        int maxScroll = Math.max(0, contentH - gridH);
        if (scroll > maxScroll) scroll = maxScroll;

        int usedW = cols * cardW + (cols - 1) * gap;
        int padX = Math.max(4, (gridW - usedW) / 2);

        g.enableScissor(gridX + 1, gridY + 1, gridX + gridW - 1, gridY + gridH - 1);

        for (int i = 0; i < qualities.size(); i++) {
            int row = i / cols;
            int col = i % cols;
            int x = gridX + padX + col * (cardW + gap);
            int y = gridY + 6 + row * (cardH + gap) - scroll;
            if (y + cardH < gridY || y > gridY + gridH) continue;

            // 逐张交错入场动画
            float delay = Math.min(i, 24) * 0.045f;
            float t = Mth.clamp((elapsed - delay) / 0.28f, 0f, 1f);
            if (t <= 0f) continue;

            float pop = VintageTrainTicketTheme.easeOutBack(t);
            int dropY = Math.round((1.0f - pop) * 14.0f);
            int dy = y + dropY;

            int q = Mth.clamp(qualities.get(i), 0, VintageTrainTicketTheme.QUALITY_NAMES.length - 1);
            String skinId = skinIds.get(i);
            boolean dup = duplicates.get(i);
            int qColor = VintageTrainTicketTheme.qualityColor(q);
            boolean hovered = mouseX >= x && mouseX < x + cardW && mouseY >= dy && mouseY < dy + cardH;

            if (q >= 4) {
                int ga = (int) (45 + 25 * Mth.sin(timeSec * 4f + i));
                g.fill(x - 2, dy - 2, x + cardW + 2, dy + cardH + 2,
                        VintageTrainTicketTheme.withAlpha(qColor, ga));
            }

            VintageTrainTicketTheme.drawTicketCard(g, x, dy, cardW, cardH, qColor, true, q >= 4, hovered, hovered ? 1f : 0f);
            renderSkinCard(g, skinId, x + (cardW - 36) / 2, dy + 8, 36);

            String name = VintageTrainTicketTheme.clampText(font, CS2SkinInfo.getName(skinId), cardW - 6);
            g.drawString(font, name, x + (cardW - font.width(name)) / 2, dy + cardH - 27,
                    VintageTrainTicketTheme.INK_DARK, false);

            String qText = VintageTrainTicketTheme.qualityName(q) + (dup ? "·重" : "");
            g.drawString(font, qText, x + (cardW - font.width(qText)) / 2, dy + cardH - 14, qColor, false);
        }

        g.disableScissor();

        if (maxScroll > 0) {
            int barX = gridX + gridW + 3;
            int thumbH = Math.max(16, gridH * gridH / Math.max(1, contentH));
            int travel = Math.max(1, gridH - thumbH);
            int thumbY = gridY + (int) ((long) travel * scroll / maxScroll);
            VintageTrainTicketTheme.drawBrassScrollbar(g, barX, gridY, 5, gridH, thumbY, thumbH, false);
        }

        VintageTrainTicketTheme.drawPerforatedDividerHorizontal(g, panelX + 16, panelY + panelH - 36, panelW - 32);
        super.render(g, mouseX, mouseY, delta);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
    }

    private void renderSkinCard(GuiGraphics g, String skinId, int x, int y, int size) {
        if (VintageTrainTicketTheme.drawStickerReward(g, skinId, x, y, size)) return;
        ItemStack stack = VintageTrainTicketTheme.resolveSafeSkinStack(skinId);
        if (stack != null && !stack.isEmpty()) {
            float scale = size / 16f;
            g.pose().pushPose();
            g.pose().translate(x, y, 0);
            g.pose().scale(scale, scale, 1f);
            g.renderFakeItem(stack, 0, 0);
            g.pose().popPose();
        } else {
            String name = CS2SkinInfo.getName(skinId);
            String abbr = (name == null || name.isEmpty()) ? "?" : name.substring(0, Math.min(2, name.length()));
            g.drawCenteredString(font, abbr, x + size / 2, y + size / 2 - 4, VintageTrainTicketTheme.INK_BODY);
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double deltaX, double deltaY) {
        scroll -= (int) (deltaY * 32);
        if (scroll < 0) scroll = 0;
        return true;
    }

    @Override
    public void onClose() {
        closeToWarehouse();
    }

    @Override
    public void removed() {
        CS2WarehouseScreen.isBoxOpening = false;
        super.removed();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
