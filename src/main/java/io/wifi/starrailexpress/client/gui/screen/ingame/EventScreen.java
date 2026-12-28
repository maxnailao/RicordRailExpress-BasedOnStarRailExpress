package io.wifi.starrailexpress.client.gui.screen.ingame;

import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import io.wifi.starrailexpress.event.EventEntry;
import io.wifi.starrailexpress.event.client.EventClient;
import net.exmo.sre.loading.CinemaUiBridge;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 全屏活动展示页。卡片风格与公告列表一致；有结束日期的卡片右侧显示倒计时。
 * 配置了图片的卡片以图片铺满作背景板并压暗，文字加黑色阴影保证可读。
 */
public class EventScreen extends Screen {

    private static final int HEADER_H = 30;
    private static final int MARGIN_X = 16;
    private static final int TOP_STRIP = 12;
    private static final int BIG_H = 66;

    private int panelX, panelY, panelW, panelH;
    private int contentY, contentBottom;
    private int scrollOffset = 0;
    private int selectedIdx = -1;
    private int mouseX, mouseY;
    /** 每帧重建的点击热区：{x, y, w, h, 活动下标} */
    private final List<int[]> hits = new ArrayList<>();
    @org.jetbrains.annotations.Nullable
    private final Screen parent;
    /** 详情弹窗活动（null = 未打开） */
    private EventEntry detail;
    /** 详情弹窗内每帧重建的“领取”热区：{x, y, w, h, 包下标} */
    private final List<int[]> detailClaimHits = new ArrayList<>();

    public EventScreen() {
        this(null);
    }

    public EventScreen(@org.jetbrains.annotations.Nullable Screen parent) {
        super(Component.literal("活动"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        super.init();
        panelW = Math.min(680, this.width - MARGIN_X * 2);
        panelH = Math.max(160, this.height - 56);
        panelX = (this.width - panelW) / 2;
        panelY = (this.height - panelH) / 2 + HEADER_H / 2;
        contentY = panelY + TOP_STRIP;
        contentBottom = panelY + panelH - 10;
        detail = null;
        if (!EventClient.hasRequestedSync()) {
            EventClient.requestSync();
        }
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        // 空实现：阻断主菜单模糊采样链盖在我们的背景上（与 AnnouncementScreen 同款）
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float pt) {
        this.mouseX = mouseX;
        this.mouseY = mouseY;
        hits.clear();
        UiSurface.backdrop(g, this.width, this.height);

        int bx = panelX + 10;
        int textX = bx + 10;
        int textW = panelW - 20;

        UiSurface.obsidianPanel(g, panelX, panelY - HEADER_H, panelW, panelH + HEADER_H, SRETheme.GOLD, 1.0F);
        LobbySubscreenRenderer.header(g, font, panelX + 1, panelY - HEADER_H + 1, panelW - 2, "活动", "正在进行");

        List<EventEntry> evs = visibleEntries();
        int totalH = computeTotalH(evs);
        int maxScroll = Math.max(0, totalH - (contentBottom - contentY));
        if (scrollOffset > maxScroll) scrollOffset = maxScroll;
        if (scrollOffset < 0) scrollOffset = 0;

        g.enableScissor(bx, contentY, bx + textW, contentBottom);
        g.pose().pushPose();
        g.pose().translate(0, -scrollOffset, 0);

        EventEntry featured = null;
        int fIdx = -1;
        for (int i = 0; i < evs.size(); i++) {
            if (evs.get(i).featured()) { featured = evs.get(i); fIdx = i; break; }
        }
        if (featured != null) {
            card(g, featured, textX - 10, contentY, panelW - 20, BIG_H, fIdx);
        }

        int smallH = 54, gap = 8, cols = 2;
        int cellW = (panelW - 20 - gap * (cols - 1)) / cols;
        int cy = contentY + (featured != null ? BIG_H + 8 : 0);
        for (int i = 0; i < evs.size(); i++) {
            EventEntry e = evs.get(i);
            if (e.featured()) continue;
            int col = i % cols;
            int cx0 = bx + col * (cellW + gap);
            if (col == 0 && cy + smallH > contentBottom + scrollOffset) break;
            card(g, e, cx0, cy, cellW, smallH, i);
            if (col == cols - 1) cy += smallH + gap;
        }

        g.pose().popPose();
        g.disableScissor();

        int xW = 22, xH = 20, xX = panelX + panelW - xW - 6, xY = panelY - HEADER_H + 5;
        boolean xHov = mouseX >= xX && mouseX < xX + xW && mouseY >= xY && mouseY < xY + xH;
        UiSurface.controlCard(g, xX, xY, xW, xH, xHov ? 1.0F : 0.0F, false, true, SRETheme.SIGNAL, 1.0F);
        g.drawCenteredString(font, "X", xX + xW / 2, xY + (xH - 8) / 2, xHov ? SRETheme.EMBER : SRETheme.MUTED);
        hit(xX, xY, xW, xH, -2);

        int listBottom = contentY + totalH - scrollOffset;
        if (listBottom < contentBottom - 4) {
            String tip = evs.isEmpty() ? "暂无活动" : "— 没有更多活动了 —";
            g.drawCenteredString(font, tip, panelX + panelW / 2, listBottom + 4, SRETheme.MUTED);
        }
        if (maxScroll > 0) {
            int trackTop = contentY + 2, trackH = Math.max(1, contentBottom - trackTop - 4);
            int viewH = Math.max(1, contentBottom - contentY);
            int barH = Math.max(18, trackH * viewH / Math.max(viewH, totalH));
            int barY = trackTop + (int) ((long) scrollOffset * Math.max(0, trackH - barH) / maxScroll);
            UiSurface.scrollbar(g, panelX + panelW - 8, trackTop, trackH, barY, barH, false);
        }

        if (detail != null) renderDetail(g);

        super.render(g, mouseX, mouseY, pt);
    }

    /** 单张卡片：月夜曜石黄铜卡板；有图时铺图并加暗色渐变压暗，确保高对比 */
    private void card(GuiGraphics g, EventEntry e, int bx, int cy0, int w, int hh, int idx) {
        int screenY = cy0 - scrollOffset;
        boolean hover = detail == null && mouseX >= bx && mouseX < bx + w && mouseY >= screenY && mouseY < screenY + hh;
        boolean selected = hover || idx == selectedIdx;
        int accent = e.featured() ? SRETheme.GILT : SRETheme.GOLD;
        UiSurface.controlCard(g, bx, cy0, w, hh, hover ? 0.9F : 0.0F, idx == selectedIdx, true, accent, 1.0F);

        int textX = bx + 12;
        g.flush();
        boolean imgBg = !e.imageId().isEmpty() && EventClient.drawImage(g, e.imageId(), bx + 1, cy0 + 1, w - 2, hh - 2);
        if (imgBg) {
            g.fillGradient(bx + 1, cy0 + 1, bx + w - 1, cy0 + hh - 1, 0x88100E16, 0xCC0A090F);
            g.renderOutline(bx, cy0, w, hh, selected ? SRETheme.GILT : SRETheme.BORDER);
        }
        int tw = Math.max(50, bx + w - 12 - textX);
        String cd = countdown(e);
        int cdW = cd.isEmpty() ? 0 : font.width(cd) + 14;
        String title = clip(e.title(), cd.isEmpty() ? tw - 8 : tw - cdW - 8);
        String range = clip("时间: " + timeRange(e), tw);
        String reward = "点击查看活动详情与实际奖励: " + EventClient.displayRewards(e.rewards());
        if (hh <= 40) reward = clip("奖励: " + EventClient.displayRewards(e.rewards()), tw);
        else reward = clip(reward, tw);

        int tCol = selected ? SRETheme.GILT : SRETheme.IVORY;
        int rCol = imgBg ? SRETheme.BODY : SRETheme.MUTED;
        int cCol = imgBg ? SRETheme.IVORY : SRETheme.GOLD_DIM;
        if (imgBg) {
            shadow(g, title, textX, cy0 + 7, tCol);
            shadow(g, range, textX, cy0 + 21, rCol);
            if (hh > 40) shadow(g, reward, textX, cy0 + 36, cCol);
        } else {
            CinemaUiBridge.drawDiamond(g, bx + 6, cy0 + 11, 2, e.featured() ? SRETheme.GILT : SRETheme.GOLD);
            g.drawString(font, title, textX, cy0 + 7, tCol, false);
            g.drawString(font, range, textX, cy0 + 21, rCol, false);
            if (hh > 40) g.drawString(font, reward, textX, cy0 + 36, cCol, false);
        }
        if (!cd.isEmpty()) {
            UiSurface.badgeChip(g, font, bx + w - 8 - cdW, cy0 + 5, 14, Component.literal(cd), SRETheme.AMBER);
        }

        hit(bx, screenY, w, hh, idx);
    }

    /** 黑色阴影文字：阴影偏移 1px */
    private void shadow(GuiGraphics g, String s, int x, int y, int color) {
        g.drawString(font, s, x + 1, y + 1, 0xA0000000, false);
        g.drawString(font, s, x, y, color, false);
    }

    /** 详情弹窗：高 Z 独立曜石幕布（ModernUI 防穿字）+ Skija 3× 雕花面板 */
    private void renderDetail(GuiGraphics g) {
        detailClaimHits.clear();
        g.flush();
        g.pose().pushPose();
        g.pose().translate(0.0F, 0.0F, 240.0F);
        g.fill(0, 0, this.width, this.height, 0xDC08070D);
        int w = Math.min(360, this.width - 36), h = Math.min(268, this.height - 40);
        int x = (this.width - w) / 2, y = (this.height - h) / 2 + 12;
        UiSurface.obsidianPanel(g, x, y - HEADER_H, w, h + HEADER_H, SRETheme.GOLD, 1.0F);
        boolean imgBg = detail.imageId() != null && !detail.imageId().isEmpty()
                && EventClient.drawImage(g, detail.imageId(), x + 1, y - HEADER_H + 1, w - 2, HEADER_H - 1);
        if (imgBg) {
            g.fill(x + 1, y - HEADER_H + 1, x + w - 1, y, 0x99100E16);
            shadow(g, clip(detail.title(), w - 24), x + 12, y - HEADER_H + 10, SRETheme.GILT);
            UiSurface.brassRailDivider(g, x + 8, y - 1, w - 16, SRETheme.GOLD, 0.9F);
        } else {
            LobbySubscreenRenderer.header(g, font, x + 1, y - HEADER_H + 1, w - 2, detail.title(), "");
        }

        int ty = y + 12;
        String line = join("活动时间: " + timeRange(detail), "（结束日以服务端为准）");
        for (var ln : font.split(Component.literal(line), w - 24)) {
            g.drawString(font, ln, x + 12, ty, SRETheme.MUTED, false);
            ty += 11;
        }
        ty += 4;
        UiSurface.sectionTitle(g, font, x + 12, ty, w - 24, Component.literal("活动内容"), SRETheme.GOLD);
        ty += 13;
        String content = getContent(detail);
        for (var ln : font.split(Component.literal(content), w - 24)) {
            g.drawString(font, ln, x + 12, ty, SRETheme.IVORY, false);
            ty += 11;
            if (ty > y + h - 94) break;
        }
        ty += 4;
        UiSurface.sectionTitle(g, font, x + 12, ty, w - 24, Component.literal("实际奖励"), SRETheme.GOLD);
        ty += 13;
        for (var ln : font.split(Component.literal(EventClient.displayRewards(detail.rewards())), w - 24)) {
            g.drawString(font, ln, x + 12, ty, SRETheme.BODY, false);
            ty += 11;
            if (ty > y + h - 72) break;
        }
        java.util.List<io.wifi.starrailexpress.event.EventPack> packs = EventClient.packs(detail);
        boolean headerDrawn = false;
        for (int i = 0; i < packs.size(); i++) {
            var pk = packs.get(i);
            String key = io.wifi.starrailexpress.event.EventManager.packKey(detail.id(), i);
            int[] pr = EventClient.progress(key);
            boolean claimable = pr != null && pr.length >= 2 && pr[1] == 1;
            boolean claimed = pr != null && pr.length >= 2 && pr[0] == 1;
            boolean hasCond = !pk.conditions().isEmpty();
            if (!hasCond && !claimable && !claimed) continue;
            if (!headerDrawn) {
                ty += 4;
                UiSurface.sectionTitle(g, font, x + 12, ty, w - 24, Component.literal("任务与进度"), SRETheme.GOLD);
                ty += 13;
                headerDrawn = true;
            }
            if (ty > y + h - 42) {
                g.drawString(font, "...（空间不足，剩余任务省略）", x + 12, ty, SRETheme.MUTED, false);
                ty += 12;
                break;
            }
            if (hasCond && !claimable) {
                g.drawString(font, clip("任务" + (i + 1) + "：" + EventClient.displayCondition(String.join(";", pk.conditions())), w - 24),
                        x + 12, ty, SRETheme.GILT, false);
                ty += 11;
                g.drawString(font, clip("奖励：" + EventClient.packRewardDisplay(pk), w - 24),
                        x + 12, ty, SRETheme.BODY, false);
                ty += 11;
                long target = 0, cur = 0;
                int offset = 2;
                for (var condition : pk.parsedConditions()) {
                    if (condition.countable()) {
                        target += condition.target();
                        if (pr != null && offset < pr.length) cur += Math.min(pr[offset], condition.target());
                    }
                    offset++;
                }
                float ratio = claimed ? 1.0F : Math.min(1.0F, cur / (float) Math.max(1, target));
                UiSurface.progressRail(g, x + 12, ty + 1, Math.max(40, w - 92), 7, ratio, claimed ? SRETheme.GREEN : SRETheme.GOLD);
                String stat = claimed ? "已发放" : cur + "/" + target;
                g.drawString(font, stat, x + w - 12 - font.width(stat), ty,
                        claimed ? SRETheme.GREEN : SRETheme.MUTED, false);
                ty += 13;
            } else {
                int rewardY = ty;
                g.drawString(font, clip("奖励：" + EventClient.packRewardDisplay(pk), w - 72),
                        x + 12, rewardY, SRETheme.BODY, false);
                int cw2 = 46, ch2 = 14;
                int cx2 = x + w - 12 - cw2, cyy = rewardY - 2;
                if (claimed) {
                    g.drawString(font, "已领取", cx2 + 4, rewardY, SRETheme.MUTED, false);
                } else {
                    boolean ch = mouseX >= cx2 && mouseX < cx2 + cw2 && mouseY >= cyy && mouseY < cyy + ch2;
                    UiSurface.controlCard(g, cx2, cyy, cw2, ch2, ch ? 1.0F : 0.0F, false, true, SRETheme.GOLD, 1.0F);
                    g.drawCenteredString(font, "领取", cx2 + cw2 / 2, cyy + 3, ch ? SRETheme.GILT : SRETheme.IVORY);
                    detailClaimHits.add(new int[]{cx2, cyy, cw2, ch2, i});
                }
                ty += 16;
            }
        }
        // 关闭按钮
        int bw2 = 72, bh2 = 18, bxp = x + (w - bw2) / 2, byp = y + h - 24;
        boolean hov = mouseX >= bxp && mouseX < bxp + bw2 && mouseY >= byp && mouseY < byp + bh2;
        UiSurface.controlCard(g, bxp, byp, bw2, bh2, hov ? 1.0F : 0.0F, false, true, SRETheme.GOLD, 1.0F);
        g.drawCenteredString(font, "关闭", bxp + bw2 / 2, byp + 5, hov ? SRETheme.GILT : SRETheme.IVORY);
        g.flush();
        g.pose().popPose();
    }

    @Override
    public boolean mouseClicked(double mx, double my, int btn) {
        if (detail != null) {
            for (int[] hc : detailClaimHits) {
                if (mx >= hc[0] && mx < hc[0] + hc[2] && my >= hc[1] && my < hc[1] + hc[3]) {
                    EventClient.requestClaim(io.wifi.starrailexpress.event.EventManager
                            .packKey(detail.id(), hc[4]));
                    io.wifi.starrailexpress.client.gui.lobby.LobbyLiveSyncBus.notifyAction(
                            "events", "活动奖励已申领 · 巨轮同步",
                            io.wifi.starrailexpress.client.ui.SRETheme.AMBER);
                    return true;
                }
            }
            int w = Math.min(360, this.width - 36), h = Math.min(268, this.height - 40);
            int x = (this.width - w) / 2, y = (this.height - h) / 2 + 12;
            int bw2 = 72, bh2 = 18, bxp = x + (w - bw2) / 2, byp = y + h - 24;
            if (mx >= bxp && mx < bxp + bw2 && my >= byp && my < byp + bh2) detail = null;
            else if (mx < x || mx > x + w || my < y - HEADER_H || my > y + h) detail = null;
            return true;
        }
        if (mx >= panelX && mx <= panelX + panelW && my >= panelY - HEADER_H && my <= contentBottom) {
            if (btn == 1) { onClose(); return true; }
            for (int[] r : hits) {
                if (mx >= r[0] && mx < r[0] + r[2] && my >= r[1] && my < r[1] + r[3]) {
                    if (r[4] == -2) {
                        onClose();
                        return true;
                    }
                    if (r[4] == -1) return true;
                    List<EventEntry> evs = visibleEntries();
                    if (r[4] < evs.size()) {
                        detail = evs.get(r[4]);
                        selectedIdx = r[4];
                    }
                    return true;
                }
            }
            return true;
        }
        return super.mouseClicked(mx, my, btn);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double hx, double dy) {
        if (detail != null) return true;
        List<EventEntry> evs = visibleEntries();
        int totalH = computeTotalH(evs);
        int maxScroll = Math.max(0, totalH - (contentBottom - contentY));
        int step = (int) Math.signum(dy) * 18;
        scrollOffset = Math.max(0, Math.min(maxScroll, scrollOffset - step));
        return true;
    }

    private void hit(int x, int y, int w, int h, int idx) {
        hits.add(new int[]{x, y, w, h, idx});
    }

    /** 大卡(60+8) 或每行两小卡(52+6)，向上取整 */
    private int computeTotalH(List<EventEntry> evs) {
        int featuredCount = 0;
        int normalCount = 0;
        for (EventEntry e : evs) {
            if (e.featured()) {
                if (featuredCount == 0) featuredCount = 1;
            } else {
                normalCount++;
            }
        }
        int h = 0;
        if (featuredCount > 0) h += BIG_H + 8;
        if (normalCount > 0) h += ((normalCount + 1) / 2) * (54 + 8);
        return h;
    }

    private List<EventEntry> visibleEntries() {
        List<EventEntry> evs = new ArrayList<>();
        for (EventEntry e : EventClient.entries()) {
            if (EventClient.inWindow(e)) evs.add(e);
        }
        return evs;
    }

    private String countdown(EventEntry e) {
        long days = EventClient.remainingDays(e);
        if (days == Long.MIN_VALUE) return "";
        if (days <= 0) return "今天结束";
        return "还剩 " + days + " 天";
    }

    private String timeRange(EventEntry e) {
        String s = e.startDate(), t = e.endDate();
        if (s.isEmpty() && t.isEmpty()) return "长期有效";
        if (s.isEmpty()) return "至 " + t;
        if (t.isEmpty()) return s + " 起";
        return s + " ~ " + t;
    }

    private String join(String a, String b) {
        return a + b;
    }

    private String clip(String s, int w) {
        return font.plainSubstrByWidth(s, Math.max(10, w));
    }

    private EventEntry detail() { return detail; }
    private String getContent(EventEntry e) { return e.content().isEmpty() ? "（暂无内容）" : e.content(); }

    private static int tokenTarget(String tok) {
        int c = tok.indexOf(':');
        if (c < 0) return 1;
        try {
            return Integer.parseInt(tok.substring(c + 1).trim());
        } catch (Exception e) {
            return 1;
        }
    }

    private static int parseTarget(String cond) {
        try {
            return Integer.parseInt(cond.substring(cond.indexOf(':') + 1).trim());
        } catch (Exception e) {
            return 1;
        }
    }

    @Override
    public void onClose() {
        if (detail != null) {
            detail = null;
            return;
        }
        if (minecraft != null && parent != null) {
            minecraft.setScreen(parent);
            return;
        }
        super.onClose();
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == 256 || keyCode == 261) {
            if (detail != null) {
                detail = null;
                return true;
            }
            if (keyCode == 256) {
                onClose();
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
}