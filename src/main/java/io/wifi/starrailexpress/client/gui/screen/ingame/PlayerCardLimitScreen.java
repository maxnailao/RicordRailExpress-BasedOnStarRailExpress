package io.wifi.starrailexpress.client.gui.screen.ingame;

import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.backpack.DailyCardUsage;
import io.wifi.starrailexpress.client.data.PlayerCardQuotaCache;
import io.wifi.starrailexpress.client.gui.endfield.menu.animation.PageTransition;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.network.PlayerCardQuotaQueryC2SPayload;
import io.wifi.starrailexpress.network.PlayerCardQuotaSnapshotS2CPayload.PlayerQuota;
import io.wifi.starrailexpress.network.PlayerCardQuotaUpdateC2SPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * 管理员专用「玩家独立职业卡每日次数与上限设置」GUI。
 *
 * <p>左侧显示在线玩家列表（支持搜索、高亮已配置独立规则的玩家），右侧可逐卡种独立调整：
 * <ul>
 *   <li>5 种卡片：自选职业卡 / 平民卡 / 杀手卡 / 中立卡 / 杀手方中立卡；</li>
 *   <li>今日已用次数（0..99，可直接加减或一键清零）；</li>
 *   <li>独立每日上限（{@code -1} 跟随全服默认 / {@code 0} 今日禁用 / {@code 1..99} 每日 N 次 / {@code -2} 不限次数）。</li>
 * </ul>
 */
public class PlayerCardLimitScreen extends Screen {

    private static final int SLOTS = 5;
    private static final String[] CARD_NAMES = {
            "自选职业卡",
            "平民卡",
            "杀手卡",
            "中立卡",
            "杀手方中立卡"
    };
    private static final int[] CARD_COLORS = {
            0xFFFFD466,
            0xFF66E08A,
            0xFFFF6E6E,
            0xFFF2D66A,
            0xFFD08CFF
    };

    private static final int LIST_ROW_H = 20;

    private final Screen parent;
    private final PageTransition transition = new PageTransition();

    private int panelX, panelY, panelW, panelH;
    private int leftX, leftW, listY, listH;
    private int rightX, rightW, contentTop, contentBottom;
    private int usedColX, limitColX, rowsStartY, rowStep;
    private int usedBoxX, usedBoxW, limitBoxX, limitBoxW;

    private EditBox searchBox;
    private String searchQuery = "";
    private int listScroll = 0;

    private long lastCacheVersion = -1L;
    private final List<PlayerQuota> filteredPlayers = new ArrayList<>();
    private UUID selectedUuid = null;
    private String selectedName = "";

    private final int[] draftOwned = new int[SLOTS];
    private final int[] draftUsed = new int[SLOTS];
    private final int[] draftOverrides = new int[SLOTS];
    private boolean dirty = false;

    private final List<Button> editorButtons = new ArrayList<>();
    private Button saveButton;
    private Button resetUsedButton;
    private Button clearOverrideButton;

    private String statusToast = "";
    private int statusToastColor = SRETheme.GREEN;
    private long statusToastUntil = 0L;

    public PlayerCardLimitScreen(Screen parent) {
        super(Component.literal("玩家独立用卡次数设置"));
        this.parent = parent;
        Arrays.fill(draftOverrides, DailyCardUsage.LIMIT_FOLLOW_GLOBAL);
    }

    @Override
    protected void init() {
        super.init();
        editorButtons.clear();

        panelW = Math.min(556, width - 12);
        panelH = Math.min(286, height - 12);
        panelX = (width - panelW) / 2;
        panelY = (height - panelH) / 2;

        contentTop = panelY + 32;
        contentBottom = panelY + panelH - 34;

        leftX = panelX + 10;
        leftW = Mth.clamp(panelW / 4, 108, 138);
        listY = contentTop + 22;
        listH = Math.max(40, contentBottom - listY - 4);

        rightX = leftX + leftW + 12;
        rightW = panelX + panelW - 10 - rightX;

        // 左侧搜索框
        searchBox = new EditBox(font, leftX, contentTop, leftW, 18, Component.literal("搜索玩家"));
        searchBox.setHint(Component.literal("搜索在线玩家..."));
        searchBox.setMaxLength(32);
        searchBox.setValue(searchQuery);
        searchBox.setResponder(val -> {
            searchQuery = val == null ? "" : val.trim();
            listScroll = 0;
            rebuildFilteredList(false);
        });
        addRenderableWidget(searchBox);

        // 右侧顶部快捷操作按钮
        int topBtnW = Math.min(78, (rightW - 120) / 2);
        topBtnW = Math.max(64, topBtnW);
        clearOverrideButton = addRenderableWidget(Button.builder(Component.literal("恢复全服默认"), b -> {
            if (selectedUuid == null) return;
            Arrays.fill(draftOverrides, DailyCardUsage.LIMIT_FOLLOW_GLOBAL);
            dirty = true;
            showToast("§e已恢复全部卡为跟随全服（点击保存生效）", SRETheme.AMBER);
        }).pos(panelX + panelW - 10 - topBtnW, contentTop).size(topBtnW, 18).build());

        resetUsedButton = addRenderableWidget(Button.builder(Component.literal("清零今日已用"), b -> {
            if (selectedUuid == null) return;
            Arrays.fill(draftUsed, 0);
            dirty = true;
            showToast("§e已清零该玩家今日已用次数（点击保存生效）", SRETheme.AMBER);
        }).pos(clearOverrideButton.getX() - 4 - topBtnW, contentTop).size(topBtnW, 18).build());

        // 计算 5 张卡片行的自适应列宽
        boolean compact = rightW < 360;
        int btnStep = compact ? 15 : 16;
        int quickW = compact ? 28 : 34;
        usedBoxW = compact ? 22 : 26;
        limitBoxW = compact ? 52 : 60;

        int limitGroupW = btnStep + 2 + limitBoxW + 2 + btnStep + 4 + quickW * 3 + 4;
        int usedGroupW = btnStep + 2 + usedBoxW + 2 + btnStep;
        limitColX = panelX + panelW - 10 - limitGroupW;
        usedColX = Math.max(rightX + 74, limitColX - 8 - usedGroupW);
        usedBoxX = usedColX + btnStep + 2;
        limitBoxX = limitColX + btnStep + 2;

        rowsStartY = contentTop + 38;
        int availRowsH = Math.max(115, contentBottom - 16 - rowsStartY);
        rowStep = Mth.clamp(availRowsH / SLOTS, 23, 30);

        for (int idx = 0; idx < SLOTS; idx++) {
            final int slot = idx;
            int ry = rowsStartY + slot * rowStep + 2;

            // 今日已用：[-] [+]
            editorButtons.add(addRenderableWidget(Button.builder(Component.literal("-"), b -> adjustUsed(slot, -1))
                    .pos(usedColX, ry).size(btnStep, 18).build()));
            editorButtons.add(addRenderableWidget(Button.builder(Component.literal("+"), b -> adjustUsed(slot, 1))
                    .pos(usedBoxX + usedBoxW + 2, ry).size(btnStep, 18).build()));

            // 独立每日上限：[-] [+] [默认] [禁用] [不限]
            editorButtons.add(addRenderableWidget(Button.builder(Component.literal("-"), b -> adjustLimit(slot, -1))
                    .pos(limitColX, ry).size(btnStep, 18).build()));
            int plusX = limitBoxX + limitBoxW + 2;
            editorButtons.add(addRenderableWidget(Button.builder(Component.literal("+"), b -> adjustLimit(slot, 1))
                    .pos(plusX, ry).size(btnStep, 18).build()));

            int qx = plusX + btnStep + 4;
            editorButtons.add(addRenderableWidget(Button.builder(Component.literal("默认"), b -> setOverride(slot, DailyCardUsage.LIMIT_FOLLOW_GLOBAL))
                    .pos(qx, ry).size(quickW, 18).build()));
            editorButtons.add(addRenderableWidget(Button.builder(Component.literal("禁用"), b -> setOverride(slot, 0))
                    .pos(qx + quickW + 2, ry).size(quickW, 18).build()));
            editorButtons.add(addRenderableWidget(Button.builder(Component.literal("不限"), b -> setOverride(slot, DailyCardUsage.LIMIT_UNLIMITED))
                    .pos(qx + (quickW + 2) * 2, ry).size(quickW, 18).build()));
        }

        // 底部导航与保存栏
        int bottomY = panelY + panelH - 26;
        addRenderableWidget(Button.builder(Component.literal("返回"), b -> onClose())
                .pos(panelX + 10, bottomY).size(48, 20).build());

        addRenderableWidget(Button.builder(Component.literal("← 全局上限"), b -> {
            if (minecraft != null) {
                minecraft.setScreen(new CardLimitConfigScreen(parent));
            }
        }).pos(panelX + 62, bottomY).size(76, 20).build());

        addRenderableWidget(Button.builder(Component.literal("刷新数据"), b -> {
            dirty = false;
            requestSnapshot();
            showToast("§e正在从服务端刷新在线玩家数据...", SRETheme.AMBER);
        }).pos(panelX + 142, bottomY).size(62, 20).build());

        saveButton = addRenderableWidget(Button.builder(Component.literal("§a保存该玩家设置"), b -> saveCurrentPlayer())
                .pos(panelX + panelW - 118, bottomY).size(108, 20).build());

        rebuildFilteredList(true);
        requestSnapshot();

        if (!isReducedMotion()) {
            transition.beginCrtOnce(minecraft);
        }
    }

    @Override
    public void tick() {
        super.tick();
        long ver = PlayerCardQuotaCache.version();
        if (ver != lastCacheVersion) {
            lastCacheVersion = ver;
            rebuildFilteredList(!dirty);
        }
    }

    private void requestSnapshot() {
        if (minecraft != null && minecraft.getConnection() != null) {
            ClientPlayNetworking.send(new PlayerCardQuotaQueryC2SPayload());
        }
    }

    private void rebuildFilteredList(boolean reloadSelectedDraft) {
        filteredPlayers.clear();
        String q = searchQuery.toLowerCase(Locale.ROOT);
        for (PlayerQuota entry : PlayerCardQuotaCache.entries()) {
            if (q.isEmpty() || entry.name().toLowerCase(Locale.ROOT).contains(q)) {
                filteredPlayers.add(entry);
            }
        }
        int maxScroll = Math.max(0, filteredPlayers.size() - visibleListRows());
        listScroll = Mth.clamp(listScroll, 0, maxScroll);

        PlayerQuota matched = null;
        if (selectedUuid != null) {
            for (PlayerQuota entry : filteredPlayers) {
                if (entry.uuid().equals(selectedUuid)) {
                    matched = entry;
                    break;
                }
            }
        }
        if (matched == null && !filteredPlayers.isEmpty()) {
            matched = filteredPlayers.get(0);
            reloadSelectedDraft = true;
        }
        if (matched != null) {
            boolean switched = !matched.uuid().equals(selectedUuid);
            selectedUuid = matched.uuid();
            selectedName = matched.name();
            if (switched || reloadSelectedDraft) {
                loadDraftFrom(matched);
            }
        } else {
            selectedUuid = null;
            selectedName = "";
            Arrays.fill(draftOwned, 0);
            Arrays.fill(draftUsed, 0);
            Arrays.fill(draftOverrides, DailyCardUsage.LIMIT_FOLLOW_GLOBAL);
            dirty = false;
        }
        updateEditorActiveState();
    }

    private void loadDraftFrom(PlayerQuota quota) {
        for (int i = 0; i < SLOTS; i++) {
            draftOwned[i] = i < quota.owned().length ? Math.max(0, quota.owned()[i]) : 0;
            draftUsed[i] = i < quota.used().length ? Math.max(0, quota.used()[i]) : 0;
            draftOverrides[i] = i < quota.limitOverrides().length
                    ? DailyCardUsage.normalizeOverride(quota.limitOverrides()[i])
                    : DailyCardUsage.LIMIT_FOLLOW_GLOBAL;
        }
        dirty = false;
    }

    private void updateEditorActiveState() {
        boolean hasSelection = selectedUuid != null;
        for (Button btn : editorButtons) {
            btn.active = hasSelection;
        }
        if (saveButton != null) saveButton.active = hasSelection;
        if (resetUsedButton != null) resetUsedButton.active = hasSelection;
        if (clearOverrideButton != null) clearOverrideButton.active = hasSelection;
    }

    private void adjustUsed(int slot, int delta) {
        if (selectedUuid == null) return;
        draftUsed[slot] = Mth.clamp(draftUsed[slot] + delta, 0, 99);
        dirty = true;
    }

    private void adjustLimit(int slot, int delta) {
        if (selectedUuid == null) return;
        int cur = draftOverrides[slot];
        int base;
        if (cur == DailyCardUsage.LIMIT_FOLLOW_GLOBAL || cur == DailyCardUsage.LIMIT_UNLIMITED) {
            base = globalCapForSlot(slot);
        } else {
            base = cur;
        }
        draftOverrides[slot] = Mth.clamp(base + delta, 0, 99);
        dirty = true;
    }

    private void setOverride(int slot, int value) {
        if (selectedUuid == null) return;
        draftOverrides[slot] = DailyCardUsage.normalizeOverride(value);
        dirty = true;
    }

    private void saveCurrentPlayer() {
        if (selectedUuid == null) return;
        if (minecraft == null || minecraft.getConnection() == null) return;
        int[] usedCopy = Arrays.copyOf(draftUsed, SLOTS);
        int[] ovCopy = Arrays.copyOf(draftOverrides, SLOTS);
        ClientPlayNetworking.send(new PlayerCardQuotaUpdateC2SPayload(selectedUuid, usedCopy, ovCopy));
        dirty = false;
        showToast("§a已保存「" + selectedName + "」的用卡次数配置！", SRETheme.GREEN);
    }

    private int globalCapForSlot(int slot) {
        SREConfig cfg = SREConfig.HANDLER.instance();
        if (cfg == null) return 2;
        if (!cfg.enableDailyCardLimit) return 2;
        int cap = slot == 0 ? cfg.dailySelfSelectCardLimit : cfg.dailyFactionCardLimit;
        return cap <= 0 ? 2 : cap;
    }

    private String formatOverrideLabel(int slot, int override) {
        if (override == DailyCardUsage.LIMIT_UNLIMITED) {
            return "不限";
        }
        if (override == DailyCardUsage.LIMIT_FOLLOW_GLOBAL) {
            SREConfig cfg = SREConfig.HANDLER.instance();
            boolean on = cfg != null && cfg.enableDailyCardLimit;
            int gCap = cfg == null ? 2 : (slot == 0 ? cfg.dailySelfSelectCardLimit : cfg.dailyFactionCardLimit);
            return (!on || gCap <= 0) ? "默认(不限)" : ("默认(" + gCap + ")");
        }
        if (override == 0) {
            return "禁用(0)";
        }
        return override + " 次/天";
    }

    private int overrideColor(int slot, int override) {
        if (override == DailyCardUsage.LIMIT_UNLIMITED) return 0xFF66E8A8;
        if (override == DailyCardUsage.LIMIT_FOLLOW_GLOBAL) return 0xFF9EA8B8;
        if (override == 0) return 0xFFFF6666;
        int gCap = globalCapForSlot(slot);
        if (override < gCap) return 0xFFFFB84D;
        if (override > gCap) return 0xFF66D8FF;
        return 0xFFEAEFF8;
    }

    private static boolean hasCustomOverride(PlayerQuota q) {
        for (int v : q.limitOverrides()) {
            if (v != DailyCardUsage.LIMIT_FOLLOW_GLOBAL) return true;
        }
        return false;
    }

    private static int totalUsedToday(PlayerQuota q) {
        int sum = 0;
        for (int v : q.used()) sum += Math.max(0, v);
        return sum;
    }

    private int visibleListRows() {
        return Math.max(1, listH / LIST_ROW_H);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && mouseX >= leftX && mouseX <= leftX + leftW
                && mouseY >= listY && mouseY <= listY + listH) {
            int rowIdx = (int) ((mouseY - listY) / LIST_ROW_H) + listScroll;
            if (rowIdx >= 0 && rowIdx < filteredPlayers.size()) {
                PlayerQuota picked = filteredPlayers.get(rowIdx);
                selectedUuid = picked.uuid();
                selectedName = picked.name();
                loadDraftFrom(picked);
                updateEditorActiveState();
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (mouseX >= leftX && mouseX <= leftX + leftW && mouseY >= listY && mouseY <= listY + listH) {
            int maxScroll = Math.max(0, filteredPlayers.size() - visibleListRows());
            if (maxScroll > 0) {
                listScroll = Mth.clamp(listScroll - (int) Math.signum(scrollY), 0, maxScroll);
                return true;
            }
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    private void showToast(String msg, int color) {
        this.statusToast = msg;
        this.statusToastColor = color;
        this.statusToastUntil = System.currentTimeMillis() + 3200L;
    }

    private boolean isReducedMotion() {
        return minecraft != null
                && minecraft.options.screenEffectScale().get() == 0
                && !SREClientConfig.menuAnimationsEnabled();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        LobbySubscreenRenderer.background(g, width, height);
        LobbySubscreenRenderer.panel(g, panelX, panelY, panelW, panelH);

        SREConfig live = SREConfig.HANDLER.instance();
        String globalSummary = live == null ? ""
                : ("全服默认: " + (live.enableDailyCardLimit
                        ? ("自选 " + (live.dailySelfSelectCardLimit <= 0 ? "不限" : live.dailySelfSelectCardLimit + "次")
                                + " | 阵营 " + (live.dailyFactionCardLimit <= 0 ? "不限" : live.dailyFactionCardLimit + "次"))
                        : "不限"));
        LobbySubscreenRenderer.header(g, font, panelX, panelY, panelW, "玩家独立用卡次数设置（管理员）", globalSummary);

        // 左侧在线玩家列表背景
        g.fill(leftX, listY, leftX + leftW, listY + listH, 0x80101522);
        g.renderOutline(leftX, listY, leftW, listH, 0x554E6488);

        int maxVis = visibleListRows();
        if (filteredPlayers.isEmpty()) {
            g.drawCenteredString(font, "暂无匹配在线玩家", leftX + leftW / 2, listY + listH / 2 - 4, LobbyUiTheme.TEXT_FAINT);
        } else {
            for (int i = 0; i < maxVis; i++) {
                int idx = listScroll + i;
                if (idx >= filteredPlayers.size()) break;
                PlayerQuota pq = filteredPlayers.get(idx);
                int ry = listY + i * LIST_ROW_H;
                boolean isSel = pq.uuid().equals(selectedUuid);
                boolean hovered = mouseX >= leftX && mouseX <= leftX + leftW && mouseY >= ry && mouseY < ry + LIST_ROW_H;
                if (isSel) {
                    g.fill(leftX + 1, ry + 1, leftX + leftW - 1, ry + LIST_ROW_H - 1, 0xAA234466);
                    g.fill(leftX + 1, ry + 1, leftX + 3, ry + LIST_ROW_H - 1, 0xFF66D8FF);
                } else if (hovered) {
                    g.fill(leftX + 1, ry + 1, leftX + leftW - 1, ry + LIST_ROW_H - 1, 0x55223348);
                }
                boolean custom = hasCustomOverride(pq);
                int usedTotal = totalUsedToday(pq);
                String tag = custom ? "★" : (usedTotal > 0 ? String.valueOf(usedTotal) : "");
                int tagW = tag.isEmpty() ? 0 : font.width(tag) + 4;
                String name = font.plainSubstrByWidth(pq.name(), Math.max(24, leftW - 12 - tagW));
                int nameCol = isSel ? 0xFFFFFFFF : (custom ? 0xFFFFE28A : LobbyUiTheme.TEXT);
                g.drawString(font, name, leftX + 6, ry + 6, nameCol, false);
                if (!tag.isEmpty()) {
                    g.drawString(font, tag, leftX + leftW - 4 - font.width(tag), ry + 6,
                            custom ? 0xFFFFD24A : 0xFF7D9BB8, false);
                }
            }
            // 简易滚动条
            if (filteredPlayers.size() > maxVis) {
                int barH = Math.max(16, listH * maxVis / filteredPlayers.size());
                int maxScroll = filteredPlayers.size() - maxVis;
                int barY = listY + (listH - barH) * listScroll / Math.max(1, maxScroll);
                g.fill(leftX + leftW - 3, barY, leftX + leftW - 1, barY + barH, 0xAA7AB8E8);
            }
        }

        // 左右竖向分隔线
        int divX = leftX + leftW + 6;
        g.fill(divX, contentTop, divX + 1, contentBottom - 4, 0x444E6488);

        // 右侧选中玩家标题与表格
        if (selectedUuid == null) {
            g.drawCenteredString(font, "请在左侧选择一名在线玩家", rightX + rightW / 2, contentTop + 80, LobbyUiTheme.TEXT_DIM);
        } else {
            String title = "玩家：" + selectedName + (dirty ? " §e*" : "");
            g.drawString(font, title, rightX + 2, contentTop + 5, 0xFFFFFFFF, false);

            // 表头
            int headerY = contentTop + 24;
            g.fill(rightX, headerY - 2, panelX + panelW - 10, headerY + 11, 0x55182235);
            g.drawString(font, "卡片类型", rightX + 4, headerY, LobbyUiTheme.TEXT_DIM, false);
            g.drawString(font, "今日已用", usedColX + 6, headerY, LobbyUiTheme.TEXT_DIM, false);
            g.drawString(font, "独立每日上限", limitColX + 20, headerY, LobbyUiTheme.TEXT_DIM, false);

            // 5 行卡片
            for (int i = 0; i < SLOTS; i++) {
                int ry = rowsStartY + i * rowStep;
                if (i % 2 == 1) {
                    g.fill(rightX, ry - 1, panelX + panelW - 10, ry + rowStep - 2, 0x261A2538);
                }
                g.drawString(font, CARD_NAMES[i], rightX + 4, ry + 2, CARD_COLORS[i], false);
                g.drawString(font, "持有 " + draftOwned[i], rightX + 4, ry + 13, 0xFF7D8FA6, false);

                // 今日已用数字框
                int boxY = ry + 2;
                g.fill(usedBoxX, boxY, usedBoxX + usedBoxW, boxY + 18, 0xAA0C1320);
                g.renderOutline(usedBoxX, boxY, usedBoxW, 18, 0x66587296);
                g.drawCenteredString(font, String.valueOf(draftUsed[i]),
                        usedBoxX + usedBoxW / 2, boxY + 5,
                        draftUsed[i] > 0 ? 0xFFFFD466 : 0xFFD0D8E4);

                // 独立上限状态框
                int ov = draftOverrides[i];
                String ovLabel = formatOverrideLabel(i, ov);
                int ovCol = overrideColor(i, ov);
                g.fill(limitBoxX, boxY, limitBoxX + limitBoxW, boxY + 18, 0xAA0C1320);
                g.renderOutline(limitBoxX, boxY, limitBoxW, 18,
                        ov == DailyCardUsage.LIMIT_FOLLOW_GLOBAL ? 0x55587296 : (0x99000000 | (ovCol & 0x00FFFFFF)));
                g.drawCenteredString(font, font.plainSubstrByWidth(ovLabel, limitBoxW - 4),
                        limitBoxX + limitBoxW / 2, boxY + 5, ovCol);
            }

            // 底部说明
            g.drawString(font, "§7注：默认=跟随全服；禁用=0次/天；不限=该卡不限次；改完请点右下角保存。",
                    rightX + 2, contentBottom - 12, LobbyUiTheme.TEXT_FAINT, false);
        }

        // 底部分隔线与提示
        LobbySubscreenRenderer.divider(g, panelX + 10, panelY + panelH - 32, panelW - 20);
        if (System.currentTimeMillis() < statusToastUntil && !statusToast.isEmpty()) {
            g.drawString(font, statusToast, panelX + 210, panelY + panelH - 20, statusToastColor, false);
        }

        super.render(g, mouseX, mouseY, partialTick);
        transition.render(g, width, height);
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
    }

    @Override
    public void onClose() {
        if (minecraft != null) {
            minecraft.setScreen(parent != null ? parent : new MenuHubScreen());
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
