package org.agmas.noellesroles.client.screen;

import io.wifi.starrailexpress.index.SREDataComponentTypes;
import io.wifi.starrailexpress.index.TMMItems;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.agmas.noellesroles.cs2.CS2BoxConfig;
import org.agmas.noellesroles.cs2.CS2SkinInfo;
import org.agmas.noellesroles.utils.Pair;

import java.util.ArrayList;
import java.util.List;

/**
 * 复古列车 · 补给箱奖池检视车票界面。
 */
public class CS2BoxPreviewScreen extends Screen {

    private final CS2BoxConfig config;
    private final Screen parent;

    private final List<PoolEntry> entries = new ArrayList<>();
    private int scrollOffset = 0;
    private PoolEntry hoveredEntry = null;

    private int panelX, panelY, panelW, panelH;
    private int gridX, gridY, gridW, gridH;
    private final int cardW = 54;
    private final int cardH = 60;
    private final int cardGap = 6;
    private int cols = 5;

    public CS2BoxPreviewScreen(CS2BoxConfig config, Screen parent) {
        super(Component.literal(config.getBoxName()));
        this.config = config;
        this.parent = parent;
    }

    @Override
    protected void init() {
        super.init();
        panelW = Math.min(width - 24, 560);
        panelH = Math.min(height - 20, 340);
        if (panelW < 280) panelW = Math.max(240, width - 8);
        if (panelH < 200) panelH = Math.max(176, height - 8);
        panelX = (width - panelW) / 2;
        panelY = (height - panelH) / 2;

        gridX = panelX + 16;
        gridY = panelY + 68;
        gridW = panelW - 38;
        gridH = panelH - 106;
        cols = Math.max(1, (gridW - 8) / (cardW + cardGap));

        entries.clear();
        List<Pair<Double, List<String>>> allGroups = config.getAllQualityGroups();
        for (int q = 0; q < allGroups.size(); q++) {
            Pair<Double, List<String>> group = allGroups.get(q);
            if (group.second != null && !group.second.isEmpty()) {
                for (String skinId : group.second) {
                    // 开箱先抽品质，再从该品质的列表等概率抽取一项。
                    double probability = skinId.startsWith("sticker/") ? group.first / group.second.size() : group.first;
                    entries.add(new PoolEntry(skinId, q, probability));
                }
            }
        }

        int btnY = panelY + panelH - 29;
        addRenderableWidget(new VintageTrainTicketTheme.TicketButton(
                panelX + panelW / 2 - 76, btnY, 68, 19, Component.literal("返回仓库"),
                b -> minecraft.setScreen(parent),
                VintageTrainTicketTheme.ButtonStyle.BRASS));

        addRenderableWidget(new VintageTrainTicketTheme.TicketButton(
                panelX + panelW / 2 + 8, btnY, 68, 19, Component.literal("开启箱子"),
                b -> {
                    Screen back = (parent instanceof CS2WarehouseScreen) ? parent : new CS2WarehouseScreen();
                    minecraft.setScreen(new CS2OpenCountScreen(config.getBoxId(), config.getBoxName(), back));
                },
                VintageTrainTicketTheme.ButtonStyle.PRIMARY));
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        float timeSec = VintageTrainTicketTheme.timeSeconds();
        VintageTrainTicketTheme.drawBackdrop(g, width, height, timeSec);
        VintageTrainTicketTheme.drawTicketPanel(g, font, panelX, panelY, panelW, panelH, timeSec, true);

        int cx = panelX + panelW / 2;
        g.drawCenteredString(font, "补给箱奖池 · " + config.getBoxName(), cx, panelY + 14, VintageTrainTicketTheme.INK_DARK);
        String keyId = config.getKeyName();
        String keyLabel = (keyId != null && !keyId.isEmpty())
                ? org.agmas.noellesroles.client.data.CS2ClientBoxCache.getKeyDisplayName(keyId)
                : "";
        String keyInfo = !keyLabel.isEmpty()
                ? "所需钥匙: " + keyLabel + "  ·  额外 1% 概率出当期神话饰品"
                : "无需钥匙  ·  额外 1% 概率出当期神话饰品";
        g.drawCenteredString(font, keyInfo, cx, panelY + 26, VintageTrainTicketTheme.INK_MUTED);

        renderProbabilityBar(g);
        renderGrid(g, mouseX, mouseY);

        VintageTrainTicketTheme.drawPerforatedDividerHorizontal(g, panelX + 16, panelY + panelH - 36, panelW - 32);
        super.render(g, mouseX, mouseY, delta);
        renderTooltip(g, mouseX, mouseY);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
    }

    private void renderProbabilityBar(GuiGraphics g) {
        int barX = panelX + 18;
        int barY = panelY + 42;
        int barW = panelW - 36;
        int barH = 9;

        g.fill(barX - 1, barY - 1, barX + barW + 1, barY + barH + 1, VintageTrainTicketTheme.BRASS_DARK);
        int x = barX;
        List<Pair<Double, List<String>>> allGroups = config.getAllQualityGroups();
        for (int q = 0; q < allGroups.size(); q++) {
            Pair<Double, List<String>> group = allGroups.get(q);
            if (group.second == null || group.second.isEmpty()) continue;
            int segW = Math.max(3, (int) (group.first * barW));
            if (x + segW > barX + barW) segW = barX + barW - x;
            int qc = VintageTrainTicketTheme.qualityColor(q);
            g.fill(x, barY, x + segW, barY + barH, qc);
            if (segW > 28) {
                String pct = String.format("%.1f%%", group.first * 100);
                g.drawString(font, pct, x + (segW - font.width(pct)) / 2, barY + barH + 2, qc, false);
            }
            x += segW;
        }
    }

    private void renderGrid(GuiGraphics g, int mouseX, int mouseY) {
        VintageTrainTicketTheme.drawInsetWell(g, gridX, gridY, gridW, gridH);
        hoveredEntry = null;

        int usedW = cols * cardW + (cols - 1) * cardGap;
        int padX = Math.max(4, (gridW - usedW) / 2);

        g.enableScissor(gridX + 1, gridY + 1, gridX + gridW - 1, gridY + gridH - 1);

        int startIdx = scrollOffset * cols;
        for (int i = startIdx; i < entries.size(); i++) {
            int rel = i - startIdx;
            int row = rel / cols;
            int col = rel % cols;
            int x = gridX + padX + col * (cardW + cardGap);
            int y = gridY + 6 + row * (cardH + cardGap);
            if (y > gridY + gridH) break;

            PoolEntry entry = entries.get(i);
            boolean hovered = mouseX >= gridX && mouseX < gridX + gridW
                    && mouseY >= gridY && mouseY < gridY + gridH
                    && mouseX >= x && mouseX < x + cardW && mouseY >= y && mouseY < y + cardH;
            if (hovered) hoveredEntry = entry;

            int qc = VintageTrainTicketTheme.qualityColor(entry.quality);
            VintageTrainTicketTheme.drawTicketCard(g, x, y, cardW, cardH, qc, true, false, hovered, hovered ? 1f : 0f);

            int lift = hovered ? 1 : 0;
            renderSkinIcon(g, entry, x + (cardW - 16) / 2, y + 10 - lift);
            String name = VintageTrainTicketTheme.clampText(font, CS2SkinInfo.getName(entry.skinId), cardW - 6);
            g.drawString(font, name, x + (cardW - font.width(name)) / 2, y + cardH - 20 - lift,
                    VintageTrainTicketTheme.INK_DARK, false);
        }

        g.disableScissor();

        int visibleRows = Math.max(1, (gridH - 8) / (cardH + cardGap));
        int totalRows = (entries.size() + cols - 1) / Math.max(1, cols);
        int maxRows = Math.max(0, totalRows - visibleRows);
        if (scrollOffset > maxRows) scrollOffset = maxRows;
        if (maxRows > 0) {
            int thumbH = Math.max(16, gridH * visibleRows / Math.max(1, totalRows));
            int travel = Math.max(1, gridH - thumbH);
            int thumbY = gridY + (int) ((long) travel * scrollOffset / maxRows);
            VintageTrainTicketTheme.drawBrassScrollbar(g, gridX + gridW + 3, gridY, 5, gridH, thumbY, thumbH, false);
        }
    }

    private void renderSkinIcon(GuiGraphics g, PoolEntry entry, int x, int y) {
        if (VintageTrainTicketTheme.drawStickerReward(g, entry.skinId, x, y, 16)) return;
        ItemStack stack = VintageTrainTicketTheme.resolveSafeSkinStack(entry.skinId);
        if (stack != null) {
            g.renderFakeItem(stack, x, y);
        } else {
            g.drawString(font, "?", x + 5, y + 4, VintageTrainTicketTheme.INK_MUTED, false);
        }
    }

    private void renderTooltip(GuiGraphics g, int mouseX, int mouseY) {
        if (hoveredEntry == null) return;
        List<Component> tooltip = new ArrayList<>();
        tooltip.add(Component.literal(CS2SkinInfo.getName(hoveredEntry.skinId)));
        String desc = CS2SkinInfo.getDescription(hoveredEntry.skinId);
        if (!desc.isEmpty()) {
            tooltip.add(Component.literal(desc).withStyle(ChatFormatting.DARK_GRAY));
        }
        tooltip.add(Component.literal("品质: " + VintageTrainTicketTheme.qualityName(hoveredEntry.quality))
                .withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.literal(String.format("基础概率: %.2f%%", hoveredEntry.probability * 100))
                .withStyle(ChatFormatting.GRAY));
        g.renderComponentTooltip(font, tooltip, mouseX, mouseY);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double deltaX, double deltaY) {
        scrollOffset = Math.max(0, scrollOffset - (int) Math.signum(deltaY));
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private static class PoolEntry {
        final String skinId;
        final int quality;
        final double probability;

        PoolEntry(String skinId, int quality, double probability) {
            this.skinId = skinId;
            this.quality = quality;
            this.probability = probability;
        }
    }
}
