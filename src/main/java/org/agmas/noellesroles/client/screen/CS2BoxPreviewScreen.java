package org.agmas.noellesroles.client.screen;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.cs2.CS2BoxConfig;
import org.agmas.noellesroles.cs2.CS2SkinInfo;
import org.agmas.noellesroles.utils.Pair;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 复古列车 · 补给箱奖池检视车票界面（含当期动态概率神话饰品与精确单件概率展示）。
 */
public class CS2BoxPreviewScreen extends Screen {

    private final CS2BoxConfig config;
    private final Screen parent;

    private final List<PoolEntry> entries = new ArrayList<>();
    private int scrollOffset = 0;
    private PoolEntry hoveredEntry = null;

    private boolean hasMythicBonusPool = false;
    private boolean mythicQuotaAvailable = false;
    private double effectiveMythicBonusProb = 0.0;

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
        org.agmas.noellesroles.client.crate.CrateShowcaseClient.setLocalInspectingBox(config.getBoxId());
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

        List<String> bonusSkins = config.getMythicBonusSkins();
        hasMythicBonusPool = bonusSkins != null && !bonusSkins.isEmpty() && config.getMythicBonusChance() > 0.0;
        mythicQuotaAvailable = hasMythicBonusPool
                && config.getMythicBonusQuota() > 0
                && config.getMythicBonusUsed() < config.getMythicBonusQuota();
        effectiveMythicBonusProb = mythicQuotaAvailable ? config.getMythicBonusChance() : 0.0;
        double normalScale = Math.max(0.0, 1.0 - effectiveMythicBonusProb);

        // 1) 置顶展示当期 1% 神话饰品
        if (hasMythicBonusPool) {
            double eachBonusProb = effectiveMythicBonusProb / bonusSkins.size();
            for (String skinId : bonusSkins) {
                entries.add(new PoolEntry(skinId, 5, eachBonusProb, true));
            }
        }

        // 2) 常规奖池条目（按剩余概率等比缩放并计算真实单件概率）
        List<Pair<Double, List<String>>> allGroups = config.getAllQualityGroups();
        double totalGroupProb = 0.0;
        for (Pair<Double, List<String>> group : allGroups) {
            if (group.second != null && !group.second.isEmpty() && group.first > 0) {
                totalGroupProb += group.first;
            }
        }
        if (totalGroupProb <= 0.0) totalGroupProb = 1.0;

        for (int q = 0; q < allGroups.size(); q++) {
            Pair<Double, List<String>> group = allGroups.get(q);
            if (group.second != null && !group.second.isEmpty() && group.first > 0) {
                double groupRealProb = (group.first / totalGroupProb) * normalScale;
                double eachProb = groupRealProb / group.second.size();
                for (String skinId : group.second) {
                    entries.add(new PoolEntry(skinId, q, eachProb, false));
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
        String bonusStatus;
        if (hasMythicBonusPool) {
            int remaining = Math.max(0, config.getMythicBonusQuota() - config.getMythicBonusUsed());
            if (mythicQuotaAvailable) {
                bonusStatus = String.format("当期神话 %s（本箱本周剩余配额 %d/%d）",
                        formatChancePercent(config.getMythicBonusChance()), remaining, config.getMythicBonusQuota());
            } else {
                bonusStatus = String.format("当期神话（本箱本周配额已满 %d/%d）",
                        config.getMythicBonusUsed(), config.getMythicBonusQuota());
            }
        } else if (!org.agmas.noellesroles.cs2.crate.CrateRegistry.supportsMythicBonusPool(config.getBoxId())) {
            bonusStatus = "专属神话奖池（不参与额外当期神话池）";
        } else if (config.getMythicBonusSkins() != null && !config.getMythicBonusSkins().isEmpty()
                && config.getMythicBonusChance() <= 0.0) {
            bonusStatus = "当期神话已暂停（当前概率 0%）";
        } else {
            bonusStatus = "当期未配置额外神话池";
        }
        String keyInfo = !keyLabel.isEmpty()
                ? "所需钥匙: " + keyLabel + "  ·  " + bonusStatus
                : "无需钥匙  ·  " + bonusStatus;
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

        int bonusSegW = 0;
        if (hasMythicBonusPool && mythicQuotaAvailable) {
            if (effectiveMythicBonusProb >= 0.9999) {
                bonusSegW = barW;
            } else {
                int proportional = (int) Math.round(barW * effectiveMythicBonusProb);
                bonusSegW = Math.min(Math.max(38, barW - 40), Math.max(38, proportional));
            }
        }
        int normalBarW = Math.max(0, barW - bonusSegW);
        double normalScale = Math.max(0.0, 1.0 - effectiveMythicBonusProb);

        List<Pair<Double, List<String>>> allGroups = config.getAllQualityGroups();
        double totalGroupProb = 0.0;
        for (Pair<Double, List<String>> group : allGroups) {
            if (group.second != null && !group.second.isEmpty() && group.first > 0) {
                totalGroupProb += group.first;
            }
        }
        if (totalGroupProb <= 0.0) totalGroupProb = 1.0;

        int x = barX;
        int drawnGroups = 0;
        int activeGroups = 0;
        for (Pair<Double, List<String>> group : allGroups) {
            if (group.second != null && !group.second.isEmpty() && group.first > 0) activeGroups++;
        }

        if (normalBarW > 0) {
            for (int q = 0; q < allGroups.size(); q++) {
                Pair<Double, List<String>> group = allGroups.get(q);
                if (group.second == null || group.second.isEmpty() || group.first <= 0) continue;
                drawnGroups++;
                double ratio = group.first / totalGroupProb;
                int segW = (drawnGroups == activeGroups)
                        ? (barX + normalBarW - x)
                        : Math.max(3, (int) Math.round(ratio * normalBarW));
                if (x + segW > barX + normalBarW) segW = barX + normalBarW - x;
                int qc = VintageTrainTicketTheme.qualityColor(q);
                g.fill(x, barY, x + segW, barY + barH, qc);
                if (segW > 28) {
                    String pct = formatChancePercent(ratio * normalScale);
                    g.drawString(font, pct, x + (segW - font.width(pct)) / 2, barY + barH + 2, qc, false);
                }
                x += segW;
            }
        }

        if (bonusSegW > 0) {
            int bx = barX + normalBarW;
            int mythicCol = 0xFFE83E3E;
            g.fill(bx, barY, bx + bonusSegW, barY + barH, mythicCol);
            // 鎏金分隔线
            if (normalBarW > 0) {
                g.fill(bx, barY, bx + 1, barY + barH, 0xFFFFD86B);
            }
            String pct = formatChancePercent(effectiveMythicBonusProb);
            g.drawString(font, pct, bx + (bonusSegW - font.width(pct)) / 2, barY + barH + 2, mythicCol, false);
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

            int qc = entry.mythicBonus ? 0xFFE83E3E : VintageTrainTicketTheme.qualityColor(entry.quality);
            VintageTrainTicketTheme.drawTicketCard(g, x, y, cardW, cardH, qc, true, entry.mythicBonus, hovered, hovered ? 1f : 0f);

            int lift = hovered ? 1 : 0;
            renderSkinIcon(g, entry, x + (cardW - 16) / 2, y + 14 - lift);
            String name = VintageTrainTicketTheme.clampText(font, CS2SkinInfo.getName(entry.skinId), cardW - 6);
            g.drawString(font, name, x + (cardW - font.width(name)) / 2, y + cardH - 18 - lift,
                    VintageTrainTicketTheme.INK_DARK, false);

            // 当期神话饰品顶部角标（实时反映后台动态配置的红皮触发概率）
            if (entry.mythicBonus) {
                String tag = mythicQuotaAvailable
                        ? ("当期" + formatChanceCompact(effectiveMythicBonusProb))
                        : "已满额";
                int tagBg = mythicQuotaAvailable ? 0xE6C62828 : 0xCC666666;
                int tw = Math.min(cardW - 2, font.width(tag) + 4);
                int tx = x + (cardW - tw) / 2;
                int ty = y + 2;
                g.fill(tx, ty, tx + tw, ty + 10, tagBg);
                g.drawString(font, VintageTrainTicketTheme.clampText(font, tag, tw - 2), tx + 2, ty + 1, 0xFFFFF3C4, false);
            }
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
        if (hoveredEntry.mythicBonus) {
            tooltip.add(Component.literal("✦ 当期限定神话饰品（全箱通用 "
                    + formatChancePercent(config.getMythicBonusChance()) + "）")
                    .withStyle(ChatFormatting.RED));
            int remaining = Math.max(0, config.getMythicBonusQuota() - config.getMythicBonusUsed());
            if (mythicQuotaAvailable) {
                tooltip.add(Component.literal("单件出货概率: " + formatItemProbability(hoveredEntry.probability))
                        .withStyle(ChatFormatting.GOLD));
                tooltip.add(Component.literal("本箱本周剩余配额: " + remaining + " / " + config.getMythicBonusQuota())
                        .withStyle(ChatFormatting.YELLOW));
            } else {
                tooltip.add(Component.literal("本箱本周配额已耗尽，下周自动重置")
                        .withStyle(ChatFormatting.GRAY));
            }
        } else {
            tooltip.add(Component.literal("品质: " + VintageTrainTicketTheme.qualityName(hoveredEntry.quality))
                    .withStyle(ChatFormatting.GOLD));
            tooltip.add(Component.literal("单件基础概率: " + formatItemProbability(hoveredEntry.probability))
                    .withStyle(ChatFormatting.GRAY));
        }
        g.renderComponentTooltip(font, tooltip, mouseX, mouseY);
    }

    /** 格式化整体概率（如 0.01 -> 1.0%，0.001 -> 0.1%，0.0005 -> 0.05%） */
    private static String formatChancePercent(double ratio) {
        double pct = Math.max(0.0, Math.min(1.0, ratio)) * 100.0;
        if (Math.abs(pct * 10.0 - Math.round(pct * 10.0)) < 1e-4) {
            return String.format(Locale.ROOT, "%.1f%%", pct);
        }
        return String.format(Locale.ROOT, "%.2f%%", pct);
    }

    /** 格式化卡片角标用的紧凑百分比（如 0.01 -> 1%，0.001 -> 0.1%，0.0005 -> 0.05%） */
    private static String formatChanceCompact(double ratio) {
        double pct = Math.max(0.0, Math.min(1.0, ratio)) * 100.0;
        if (Math.abs(pct - Math.round(pct)) < 1e-4) {
            return String.format(Locale.ROOT, "%d%%", Math.round(pct));
        }
        if (Math.abs(pct * 10.0 - Math.round(pct * 10.0)) < 1e-4) {
            return String.format(Locale.ROOT, "%.1f%%", pct);
        }
        return String.format(Locale.ROOT, "%.2f%%", pct);
    }

    /** 格式化单件概率，避免低概率（如 0.1% / 20 = 0.005%）被截断显示为 0.00% */
    private static String formatItemProbability(double ratio) {
        double pct = Math.max(0.0, ratio) * 100.0;
        if (pct > 0.0 && pct < 0.01) {
            return String.format(Locale.ROOT, "%.4f%%", pct);
        }
        if (pct > 0.0 && pct < 0.1) {
            return String.format(Locale.ROOT, "%.3f%%", pct);
        }
        return String.format(Locale.ROOT, "%.2f%%", pct);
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
        final boolean mythicBonus;

        PoolEntry(String skinId, int quality, double probability, boolean mythicBonus) {
            this.skinId = skinId;
            this.quality = quality;
            this.probability = probability;
            this.mythicBonus = mythicBonus;
        }
    }
}
