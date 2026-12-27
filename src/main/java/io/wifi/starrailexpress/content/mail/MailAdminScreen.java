package io.wifi.starrailexpress.content.mail;

import io.wifi.starrailexpress.battlepass.PassReward;
import io.wifi.starrailexpress.battlepass.client.PassAssetPickerOverlay;
import io.wifi.starrailexpress.battlepass.client.PassRewardIconRenderer;
import io.wifi.starrailexpress.client.gui.screen.ingame.LobbySubscreenRenderer;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import org.jetbrains.annotations.Nullable;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 列车邮件系统 · 零代码可视化发件台与离线邮箱管理后台（风格与子夜航迹管理员编辑器完全统一）。
 * <ul>
 *     <li>无需记忆任何命令或物品 ID，直接从图标货架点选职业卡/皮肤/箱子/钥匙/贴纸/音乐盒/称号/货币/碎片等奖励；</li>
 *     <li>支持单个离线玩家、多选在线/离线玩家、全服在线、全服所有（含离线）投递；</li>
 *     <li>内置常用邮件模板一键套用与自定义保存；</li>
 *     <li>支持查阅与管理任意在线或离线玩家的邮箱。</li>
 * </ul>
 */
@Environment(EnvType.CLIENT)
public class MailAdminScreen extends Screen {

    private static final int TAB_COMPOSE = 0;
    private static final int TAB_INSPECT = 1;

    private static final String MODE_SELECTED = "selected";
    private static final String MODE_ONLINE_ALL = "online_all";
    private static final String MODE_EVERYONE_ALL = "everyone_all";

    private static final SimpleDateFormat DATE_FMT = new SimpleDateFormat("MM-dd HH:mm");

    @Nullable
    private final Screen parent;

    private MailAdminClientCache.AdminSnapshot snapshot;
    private float uiScale = 1;
    private int logicalWidth, logicalHeight;
    private int onlineCnt;
    private String cachedSearch;
    private List<MailAdminClientCache.PlayerEntry> searchResults;
    private String recipientSummary;
    private int activeTab = TAB_COMPOSE;

    // ── 发件台草稿状态 ───────────────────────────────────────────────────────
    private String sendMode = MODE_SELECTED;
    /** 已勾选的玩家 UUID -> 展示名 */
    private final Map<String, String> selectedPlayers = new LinkedHashMap<>();
    /** 手动输入的离线玩家名/UUID */
    private final Set<String> manualTargets = new LinkedHashSet<>();
    private final List<PassReward> draftRewards = new ArrayList<>();
    private String draftSender = "列车邮政局";
    private String draftTitle = "";
    private String draftContent = "";
    private int draftDays = 0;

    // ── 滚动与交互状态 ───────────────────────────────────────────────────────
    private int playerListScroll = 0;
    private int rewardGridScroll = 0;
    private int inspectMailScroll = 0;
    private boolean confirmBroadcast = false;
    private boolean confirmClearInspect = false;

    private String statusText = "";
    private boolean statusError = false;

    private PassAssetPickerOverlay picker;

    // ── 布局参数 ─────────────────────────────────────────────────────────────
    private int panelX, panelY, panelW, panelH;
    private int leftX, leftW, rightX, rightW, bodyY, bodyH;
    private final List<HitBox> hitBoxes = new ArrayList<>();
    private String hoverTooltip = null;

    // ── 输入框控件 ───────────────────────────────────────────────────────────
    private EditBox playerSearchBox;
    private EditBox titleBox;
    private EditBox senderBox;
    private EditBox daysBox;
    private EditBox contentBox;

    private record HitBox(int x, int y, int w, int h, Runnable action) {
        boolean contains(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    public MailAdminScreen(@Nullable Screen parent, MailAdminClientCache.AdminSnapshot initial) {
        super(Component.literal("列车邮政局 · 零代码发件管理后台"));
        this.parent = parent;
        this.snapshot = initial == null ? MailAdminClientCache.AdminSnapshot.empty() : initial;
        refreshPlayers();
        this.statusText = this.snapshot.feedbackMessage();
        this.statusError = this.snapshot.feedbackError();
    }

    public void applySnapshot(MailAdminClientCache.AdminSnapshot next) {
        if (next == null) return;
        this.snapshot = next;
        refreshPlayers();
        if (next.feedbackMessage() != null && !next.feedbackMessage().isEmpty()) {
            this.statusText = next.feedbackMessage();
            this.statusError = next.feedbackError();
        }
        this.confirmBroadcast = false;
        this.confirmClearInspect = false;
    }

    @Override
    protected void init() {
        syncDraftFromInputs();
        super.init();
        if (picker == null) {
            picker = new PassAssetPickerOverlay(font, true);
        }
        uiScale = Math.min(1F, Math.min(width / 580F, height / 380F));
        logicalWidth = Math.round(width / uiScale);
        logicalHeight = Math.round(height / uiScale);
        panelW = Math.min(820, logicalWidth - 18);
        panelH = Math.min(460, logicalHeight - 20);
        panelX = (logicalWidth - panelW) / 2;
        panelY = (logicalHeight - panelH) / 2;

        leftX = panelX + 8;
        leftW = Math.min(220, Math.max(176, (int) (panelW * 0.30F)));
        rightX = leftX + leftW + 10;
        rightW = panelX + panelW - rightX - 8;
        bodyY = panelY + 64;
        bodyH = panelH - 94;

        rebuildWidgetsForTab();
    }

    private void syncDraftFromInputs() {
        if (titleBox != null) draftTitle = titleBox.getValue();
        if (senderBox != null) draftSender = senderBox.getValue();
        if (contentBox != null) draftContent = contentBox.getValue();
        if (daysBox != null) {
            try {
                draftDays = Math.max(0, Math.min(3650, Integer.parseInt(daysBox.getValue().trim())));
            } catch (NumberFormatException ignored) {
            }
        }
    }

    private void rebuildWidgetsForTab() {
        String prevSearch = playerSearchBox == null ? "" : playerSearchBox.getValue();
        clearWidgets();

        // 左侧搜索框（两个页签共用，位置随页签微调）
        int searchY = activeTab == TAB_COMPOSE ? (bodyY + 48) : (bodyY + 22);
        int searchW = activeTab == TAB_COMPOSE ? (leftW - 50) : (leftW - 12);
        playerSearchBox = addInput(leftX + 6, searchY, searchW, 17, "搜玩家名或填离线名/UUID", prevSearch);
        playerSearchBox.setResponder(s -> playerListScroll = 0);

        if (activeTab == TAB_COMPOSE) {
            int formY = bodyY + 26;
            titleBox = addInput(rightX + 42, formY, rightW - 46, 17, "输入邮件标题（必填）", draftTitle);
            senderBox = addInput(rightX + 42, formY + 22, Math.min(130, rightW / 3), 17, "发件署名", draftSender);
            daysBox = addInput(rightX + rightW - 44, formY + 22, 40, 17, "0=永久", String.valueOf(draftDays));
            contentBox = addInput(rightX + 42, formY + 44, rightW - 46, 18, "邮件正文（用 \\n 可换行）", draftContent);
            contentBox.setMaxLength(1000);
        } else {
            titleBox = null;
            senderBox = null;
            daysBox = null;
            contentBox = null;
        }
    }

    private EditBox addInput(int x, int y, int w, int h, String hint, String value) {
        EditBox box = new EditBox(font, x, y, Math.max(32, w), h, Component.literal(hint));
        box.setMaxLength(256);
        box.setValue(value == null ? "" : value);
        box.setHint(Component.literal(hint));
        addRenderableWidget(box);
        return box;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
    }

    @Override
    public void onClose() {
        if (picker != null && picker.isOpen()) {
            picker.close();
            return;
        }
        if (this.minecraft != null) {
            this.minecraft.setScreen(this.parent);
        }
    }

    private boolean isPickerOpen() {
        return picker != null && picker.isOpen();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.pose().pushPose();
        try {
            g.pose().scale(uiScale, uiScale, 1);
            renderPanel(g, (int) (mouseX / uiScale), (int) (mouseY / uiScale), partialTick);
        } finally {
            g.pose().popPose();
        }
        if (hoverTooltip != null && !isPickerOpen()) {
            g.renderTooltip(font, Component.literal(hoverTooltip), mouseX, mouseY);
        }
    }

    private void renderPanel(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        hitBoxes.clear();
        hoverTooltip = null;

        LobbySubscreenRenderer.background(g, logicalWidth, logicalHeight);
        UiSurface.obsidianPanel(g, panelX, panelY, panelW, panelH, SRETheme.GILT, 1.0F);
        LobbySubscreenRenderer.header(g, font, panelX + 1, panelY + 1, panelW - 2,
                "列车邮政局 · 零代码发件管理",
                "支持单个/多选离线玩家 · 点击图标选职业卡与全品类奖励");

        drawBtn(g, panelX + panelW - 92, panelY + 5, 60, 20, "刷新名册", 0xFF7CAEE8, true, mouseX, mouseY, () -> {
            playClick();
            MailAdminClientCache.requestRefresh(snapshot.inspectedUuid(), snapshot.inspectedName());
        });
        drawBtn(g, panelX + panelW - 26, panelY + 5, 20, 20, "X", SRETheme.SIGNAL, true, mouseX, mouseY, this::onClose);

        renderTopTabs(g, mouseX, mouseY);

        if (activeTab == TAB_COMPOSE) {
            renderComposeLeftRecipients(g, mouseX, mouseY);
            renderComposeRightEditor(g, mouseX, mouseY);
        } else {
            renderInspectLeftPlayers(g, mouseX, mouseY);
            renderInspectRightMails(g, mouseX, mouseY);
        }

        renderBottomStatusBar(g);
        super.render(g, mouseX, mouseY, partialTick);

        if (isPickerOpen()) {
            picker.render(g, font, logicalWidth, logicalHeight, mouseX, mouseY, partialTick);
        }
    }

    // =========================================================================
    // 顶部主页签
    // =========================================================================

    private void renderTopTabs(GuiGraphics g, int mx, int my) {
        int y = panelY + 35;
        drawBtn(g, leftX, y, 136, 22, "1. 可视化发件台",
                activeTab == TAB_COMPOSE ? 0xFFF4C95D : SRETheme.BORDER, true, mx, my, () -> {
                    if (activeTab != TAB_COMPOSE) {
                        playClick();
                        activeTab = TAB_COMPOSE;
                        confirmClearInspect = false;
                        rebuildWidgetsForTab();
                    }
                });
        drawBtn(g, leftX + 142, y, 150, 22, "2. 玩家邮箱查阅与管理",
                activeTab == TAB_INSPECT ? 0xFFF4C95D : SRETheme.BORDER, true, mx, my, () -> {
                    if (activeTab != TAB_INSPECT) {
                        syncDraftFromInputs();
                        playClick();
                        activeTab = TAB_INSPECT;
                        confirmBroadcast = false;
                        rebuildWidgetsForTab();
                    }
                });

        int totalCnt = snapshot.players().size();
        String stat = "已知玩家 " + totalCnt + " 人（在线 " + onlineCnt + " / 离线 " + Math.max(0, totalCnt - onlineCnt) + "）";
        g.drawString(font, stat, panelX + panelW - font.width(stat) - 10, y + 7, SRETheme.MUTED, false);
        UiSurface.brassRailDivider(g, leftX, y + 25, panelW - 16, SRETheme.GOLD, 0.55F);
    }

    // =========================================================================
    // 页签 1 左侧：收件人选择（单个离线 / 多选 / 全服在线 / 全服含离线）
    // =========================================================================

    private void renderComposeLeftRecipients(GuiGraphics g, int mx, int my) {
        UiSurface.card(g, leftX, bodyY, leftW, bodyH, SRETheme.OBSIDIAN_DEEP, SRETheme.BORDER, UiSurface.RADIUS_ROW);
        g.drawString(font, "收件对象（支持离线）", leftX + 6, bodyY + 6, SRETheme.GILT, false);

        // 三种投递模式切换
        int modeY = bodyY + 21;
        int gap = 3;
        int mw = (leftW - 12 - gap * 2) / 3;
        drawBtn(g, leftX + 6, modeY, mw, 18, "指定玩家",
                MODE_SELECTED.equals(sendMode) ? 0xFFF4C95D : SRETheme.BORDER, true, mx, my, () -> {
                    playClick();
                    sendMode = MODE_SELECTED;
                    confirmBroadcast = false;
                });
        drawBtn(g, leftX + 6 + mw + gap, modeY, mw, 18, "全服在线",
                MODE_ONLINE_ALL.equals(sendMode) ? 0xFF5CE09A : SRETheme.BORDER, true, mx, my, () -> {
                    playClick();
                    sendMode = MODE_ONLINE_ALL;
                    confirmBroadcast = false;
                });
        drawBtn(g, leftX + 6 + (mw + gap) * 2, modeY, mw, 18, "全服含离线",
                MODE_EVERYONE_ALL.equals(sendMode) ? 0xFFFF9654 : SRETheme.BORDER, true, mx, my, () -> {
                    playClick();
                    sendMode = MODE_EVERYONE_ALL;
                    confirmBroadcast = false;
                });

        if (!MODE_SELECTED.equals(sendMode)) {
            int infoY = bodyY + 76;
            int totalCnt = snapshot.players().size();
            UiSurface.card(g, leftX + 6, infoY, leftW - 12, 92, 0xCC1B1624,
                    MODE_EVERYONE_ALL.equals(sendMode) ? 0xFFFF9654 : 0xFF5CE09A, UiSurface.RADIUS_ROW);
            String title = MODE_EVERYONE_ALL.equals(sendMode) ? "全服群发（含离线玩家）" : "仅发给当前在线玩家";
            String desc1 = MODE_EVERYONE_ALL.equals(sendMode)
                    ? ("预计投递：" + totalCnt + " 位已知玩家")
                    : ("预计投递：" + onlineCnt + " 位在线玩家");
            String desc2 = MODE_EVERYONE_ALL.equals(sendMode)
                    ? "离线玩家上线后自动收信领奖"
                    : "不会向当前离线玩家投递";
            g.drawCenteredString(font, title, leftX + leftW / 2, infoY + 14, 0xFFFFF0C4);
            g.drawCenteredString(font, desc1, leftX + leftW / 2, infoY + 38, SRETheme.IVORY);
            g.drawCenteredString(font, desc2, leftX + leftW / 2, infoY + 58, SRETheme.MUTED);
            return;
        }

        // 手动添加按钮（可输入任意曾来过的离线玩家名或 UUID）
        drawBtn(g, leftX + leftW - 42, bodyY + 48, 36, 17, "+加入", 0xFF5CE09A, true, mx, my, () -> {
            String raw = playerSearchBox == null ? "" : playerSearchBox.getValue().trim();
            if (raw.isEmpty()) {
                setLocalStatus("请先在输入框填写离线玩家名或 UUID", true);
                return;
            }
            playClick();
            // 如果刚好命中名册中某个玩家，直接勾选之；否则作为手动离线目标交服务端解析
            MailAdminClientCache.PlayerEntry exact = findPlayerByNameOrUuid(raw);
            if (exact != null) {
                recipientSummary = null;
                selectedPlayers.put(exact.uuid(), exact.name());
            } else {
                recipientSummary = null;
                manualTargets.add(raw);
            }
            playerSearchBox.setValue("");
            setLocalStatus("已加入收件人：" + (exact != null ? exact.name() : raw), false);
        });

        // 玩家名册列表（在线绿点 / 离线灰点，点击勾选）
        List<MailAdminClientCache.PlayerEntry> filtered = filteredPlayers();
        int listY = bodyY + 70;
        int summaryH = 66;
        int listH = bodyH - (listY - bodyY) - summaryH - 6;
        int rowH = 22;
        int visible = Math.max(1, listH / (rowH + 2));
        playerListScroll = Math.max(0, Math.min(Math.max(0, filtered.size() - visible), playerListScroll));

        if (filtered.isEmpty()) {
            g.drawCenteredString(font, "无匹配玩家，可点 [+加入] 手动添加",
                    leftX + leftW / 2, listY + Math.max(8, listH / 2 - 4), SRETheme.MUTED);
        } else {
            for (int i = 0; i < visible; i++) {
                int idx = playerListScroll + i;
                if (idx >= filtered.size()) break;
                MailAdminClientCache.PlayerEntry p = filtered.get(idx);
                int ry = listY + i * (rowH + 2);
                boolean sel = selectedPlayers.containsKey(p.uuid());
                boolean hov = !isPickerOpen() && mx >= leftX + 6 && mx < leftX + leftW - 6 && my >= ry && my < ry + rowH;
                int accent = sel ? 0xFFF4C95D : (p.online() ? 0xFF4AD28A : SRETheme.BORDER);
                UiSurface.controlCard(g, leftX + 6, ry, leftW - 12, rowH, hov ? 0.9F : 0.0F, sel, true, accent, 1.0F);

                // 在线/离线状态点
                g.fill(leftX + 11, ry + 8, leftX + 16, ry + 13, p.online() ? 0xFF5CE09A : 0xFF888A99);
                String name = font.plainSubstrByWidth(p.name(), leftW - 72);
                g.drawString(font, name, leftX + 21, ry + 7, sel ? 0xFFFFF2C2 : SRETheme.IVORY, false);
                String tag = sel ? "[已选]" : (p.online() ? "在线" : "离线");
                int tagCol = sel ? 0xFFF4C95D : (p.online() ? 0xFF5CE09A : SRETheme.MUTED);
                g.drawString(font, tag, leftX + leftW - font.width(tag) - 11, ry + 7, tagCol, false);

                if (!isPickerOpen()) {
                    hitBoxes.add(new HitBox(leftX + 6, ry, leftW - 12, rowH, () -> {
                        playClick();
                        if (selectedPlayers.containsKey(p.uuid())) {
                            recipientSummary = null;
                            selectedPlayers.remove(p.uuid());
                        } else {
                            recipientSummary = null;
                            selectedPlayers.put(p.uuid(), p.name());
                        }
                    }));
                }
            }
        }

        // 底部已选收件人摘要区
        int sumY = bodyY + bodyH - summaryH;
        UiSurface.brassRailDivider(g, leftX + 6, sumY - 2, leftW - 12, SRETheme.GOLD, 0.45F);
        int count = selectedPlayers.size() + manualTargets.size();
        g.drawString(font, "已选收件人 (" + count + ")", leftX + 6, sumY + 3, SRETheme.GILT, false);
        if (count > 0) {
            drawBtn(g, leftX + leftW - 44, sumY + 1, 38, 14, "清空", SRETheme.SIGNAL, true, mx, my, () -> {
                playClick();
                recipientSummary = null;
                selectedPlayers.clear();
                recipientSummary = null;
                manualTargets.clear();
            });
        }
        if (count == 0) {
            g.drawString(font, "点击上方在线或离线玩家即可选中", leftX + 6, sumY + 22, SRETheme.MUTED, false);
            g.drawString(font, "也支持上方搜索框输入名字点 +加入", leftX + 6, sumY + 36, SRETheme.MUTED, false);
        } else {
            if (recipientSummary == null) {
                List<String> chips = new ArrayList<>(selectedPlayers.values());
                chips.addAll(manualTargets);
                recipientSummary = String.join(", ", chips);
            }
            String line1 = recipientSummary;
            String clipped1 = font.plainSubstrByWidth(line1, leftW - 14);
            g.drawString(font, clipped1, leftX + 6, sumY + 22, SRETheme.IVORY, false);
            if (clipped1.length() < line1.length()) {
                String rest = line1.substring(clipped1.length());
                g.drawString(font, font.plainSubstrByWidth(rest, leftW - 14), leftX + 6, sumY + 35, SRETheme.MUTED, false);
            }
        }
    }

    // =========================================================================
    // 页签 1 右侧：写信表单 + 常用模板 + 零代码图标奖励附件栏
    // =========================================================================

    private void renderComposeRightEditor(GuiGraphics g, int mx, int my) {
        UiSurface.card(g, rightX, bodyY, rightW, bodyH, SRETheme.OBSIDIAN_DEEP, SRETheme.BORDER, UiSurface.RADIUS_ROW);

        // 1. 顶部模板快捷条
        int ty = bodyY + 4;
        g.drawString(font, "模板:", rightX + 6, ty + 5, SRETheme.GILT, false);
        int tx = rightX + 38;
        int maxTplRight = rightX + rightW - 68;
        for (MailTemplateStore.MailTemplate tpl : snapshot.templates()) {
            int tw = Math.min(88, Math.max(46, font.width(tpl.name) + 12));
            if (tx + tw > maxTplRight) break;
            drawBtn(g, tx, ty, tw, 17, tpl.name, 0xFF7CAEE8, true, mx, my, () -> {
                playClick();
                applyTemplate(tpl);
            });
            tx += tw + 3;
        }
        drawBtn(g, rightX + rightW - 64, ty, 58, 17, "存为模板", SRETheme.GOLD, true, mx, my, this::saveCurrentAsTemplate);

        // 2. 表单标签 + 有效期快捷按钮
        int fy = bodyY + 26;
        g.drawString(font, "标题", rightX + 8, fy + 5, SRETheme.IVORY, false);
        g.drawString(font, "署名", rightX + 8, fy + 27, SRETheme.IVORY, false);
        g.drawString(font, "正文", rightX + 8, fy + 49, SRETheme.IVORY, false);

        int dayBtnX = rightX + 42 + Math.min(130, rightW / 3) + 8;
        g.drawString(font, "有效期:", dayBtnX, fy + 27, SRETheme.MUTED, false);
        int qx = dayBtnX + 42;
        int[] presetDays = {0, 7, 14, 30};
        String[] presetLabels = {"永久", "7天", "14天", "30天"};
        for (int i = 0; i < presetDays.length; i++) {
            int d = presetDays[i];
            int bw = 28;
            if (qx + bw > rightX + rightW - 50) break;
            boolean active = parseDaysInput() == d;
            drawBtn(g, qx, fy + 22, bw, 17, presetLabels[i], active ? 0xFFF4C95D : SRETheme.BORDER, true, mx, my, () -> {
                playClick();
                draftDays = d;
                if (daysBox != null) daysBox.setValue(String.valueOf(d));
            });
            qx += bw + 3;
        }

        // 3. 奖励附件栏（零代码点图标货架）
        int rwHeadY = fy + 68;
        UiSurface.brassRailDivider(g, rightX + 6, rwHeadY - 3, rightW - 12, SRETheme.GOLD, 0.5F);
        g.drawString(font, "附件奖励 (" + draftRewards.size() + " 项 · 在线/离线均可直接领)",
                rightX + 8, rwHeadY + 5, 0xFFF4C95D, false);

        drawBtn(g, rightX + rightW - 196, rwHeadY, 134, 19, "+ 从图标货架选奖励", 0xFFF4C95D, true, mx, my, () -> {
            playClick();
            picker.open("选择邮件附件奖励（含职业卡/皮肤/货币/碎片等）", snapshot.catalog(), reward -> {
                mergeOrAddReward(reward);
            });
        });
        drawBtn(g, rightX + rightW - 58, rwHeadY, 52, 19, "清空附件", SRETheme.SIGNAL, !draftRewards.isEmpty(), mx, my, () -> {
            playClick();
            draftRewards.clear();
            rewardGridScroll = 0;
        });

        // 4. 已选附件卡片网格
        int gridY = rwHeadY + 23;
        int sendBarH = 34;
        int gridH = bodyY + bodyH - gridY - sendBarH - 4;
        UiSurface.card(g, rightX + 6, gridY, rightW - 12, gridH, 0xBB100E18, SRETheme.BORDER, UiSurface.RADIUS_ROW);

        if (draftRewards.isEmpty()) {
            g.drawCenteredString(font, "暂未添加附件奖励（可纯发文字信件，或点上方 [+ 从图标货架选奖励]）",
                    rightX + rightW / 2, gridY + Math.max(10, gridH / 2 - 4), SRETheme.MUTED);
        } else {
            int cardW = 152;
            int cardH = 38;
            int gap = 5;
            int cols = Math.max(2, (rightW - 24) / (cardW + gap));
            cardW = (rightW - 24 - gap * (cols - 1)) / cols;
            int visibleRows = Math.max(1, (gridH - 8) / (cardH + gap));
            int totalRows = (draftRewards.size() + cols - 1) / cols;
            rewardGridScroll = Math.max(0, Math.min(Math.max(0, totalRows - visibleRows), rewardGridScroll));

            for (int r = 0; r < visibleRows; r++) {
                int rowIdx = rewardGridScroll + r;
                for (int c = 0; c < cols; c++) {
                    int idx = rowIdx * cols + c;
                    if (idx >= draftRewards.size()) break;
                    PassReward rw = draftRewards.get(idx);
                    int cx = rightX + 12 + c * (cardW + gap);
                    int cy = gridY + 4 + r * (cardH + gap);
                    int accent = PassRewardIconRenderer.qualityAccent(rw);
                    boolean hov = !isPickerOpen() && mx >= cx && mx < cx + cardW && my >= cy && my < cy + cardH;

                    UiSurface.controlCard(g, cx, cy, cardW, cardH, hov ? 0.85F : 0.0F, false, true, accent, 1.0F);
                    g.fill(cx + 1, cy + 2, cx + 3, cy + cardH - 2, accent);
                    PassRewardIconRenderer.drawIcon(g, font, rw, cx + 6, cy + 8, 22, true);

                    String friendly = PassRewardIconRenderer.friendlyName(rw, snapshot.catalog());
                    if (hov) hoverTooltip = friendly;
                    int textMaxW = cardW - 72;
                    g.drawString(font, font.plainSubstrByWidth(friendly, Math.max(24, textMaxW)),
                            cx + 32, cy + 7, SRETheme.IVORY, false);
                    g.drawString(font, font.plainSubstrByWidth(rewardCategoryTag(rw), Math.max(24, textMaxW)),
                            cx + 32, cy + 20, SRETheme.MUTED, false);

                    final int removeIdx = idx;
                    if (canAdjustAmount(rw)) {
                        drawBtn(g, cx + cardW - 56, cy + 10, 16, 17, "-", SRETheme.BORDER, true, mx, my, () -> {
                            playClick();
                            adjustRewardAmount(removeIdx, -1);
                        });
                        drawBtn(g, cx + cardW - 38, cy + 10, 16, 17, "+", SRETheme.BORDER, true, mx, my, () -> {
                            playClick();
                            adjustRewardAmount(removeIdx, +1);
                        });
                    }
                    drawBtn(g, cx + cardW - 20, cy + 10, 16, 17, "x", SRETheme.SIGNAL, true, mx, my, () -> {
                        playClick();
                        if (removeIdx >= 0 && removeIdx < draftRewards.size()) {
                            draftRewards.remove(removeIdx);
                        }
                    });
                }
            }
        }

        // 5. 底部发送栏
        int footY = bodyY + bodyH - sendBarH + 4;
        String summary = buildSendSummary();
        g.drawString(font, font.plainSubstrByWidth(summary, rightW - 156), rightX + 8, footY + 9, SRETheme.MUTED, false);

        boolean needConfirm = !MODE_SELECTED.equals(sendMode) && !confirmBroadcast;
        String sendLabel = confirmBroadcast ? "再次点击确认群发" : (MODE_SELECTED.equals(sendMode) ? "立即发送邮件" : "准备群发邮件");
        int sendColor = confirmBroadcast ? 0xFFFF9654 : 0xFF5CE09A;
        drawBtn(g, rightX + rightW - 142, footY, 136, 24, sendLabel, sendColor, true, mx, my, () -> {
            playClick();
            if (needConfirm) {
                confirmBroadcast = true;
                setLocalStatus("请再次点击右侧按钮确认向全服发送此邮件", false);
                return;
            }
            submitSendMail();
        });
    }

    // =========================================================================
    // 页签 2：在线/离线玩家邮箱查阅与管理
    // =========================================================================

    private void renderInspectLeftPlayers(GuiGraphics g, int mx, int my) {
        UiSurface.card(g, leftX, bodyY, leftW, bodyH, SRETheme.OBSIDIAN_DEEP, SRETheme.BORDER, UiSurface.RADIUS_ROW);
        g.drawString(font, "选择玩家查阅邮箱（含离线）", leftX + 6, bodyY + 6, SRETheme.GILT, false);

        List<MailAdminClientCache.PlayerEntry> filtered = filteredPlayers();
        int listY = bodyY + 44;
        int listH = bodyH - 50;
        int rowH = 23;
        int visible = Math.max(1, listH / (rowH + 2));
        playerListScroll = Math.max(0, Math.min(Math.max(0, filtered.size() - visible), playerListScroll));

        for (int i = 0; i < visible; i++) {
            int idx = playerListScroll + i;
            if (idx >= filtered.size()) break;
            MailAdminClientCache.PlayerEntry p = filtered.get(idx);
            int ry = listY + i * (rowH + 2);
            boolean active = p.uuid().equals(snapshot.inspectedUuid());
            boolean hov = mx >= leftX + 6 && mx < leftX + leftW - 6 && my >= ry && my < ry + rowH;
            int accent = active ? 0xFFF4C95D : (p.online() ? 0xFF4AD28A : SRETheme.BORDER);
            UiSurface.controlCard(g, leftX + 6, ry, leftW - 12, rowH, hov ? 0.9F : 0.0F, active, true, accent, 1.0F);

            g.fill(leftX + 11, ry + 8, leftX + 16, ry + 13, p.online() ? 0xFF5CE09A : 0xFF888A99);
            g.drawString(font, font.plainSubstrByWidth(p.name(), leftW - 58), leftX + 21, ry + 7,
                    active ? 0xFFFFF2C2 : SRETheme.IVORY, false);
            String st = p.online() ? "在线" : "离线";
            g.drawString(font, st, leftX + leftW - font.width(st) - 11, ry + 7,
                    p.online() ? 0xFF5CE09A : SRETheme.MUTED, false);

            hitBoxes.add(new HitBox(leftX + 6, ry, leftW - 12, rowH, () -> {
                playClick();
                confirmClearInspect = false;
                inspectMailScroll = 0;
                MailAdminClientCache.inspectPlayer(p.uuid());
            }));
        }
    }

    private void renderInspectRightMails(GuiGraphics g, int mx, int my) {
        UiSurface.card(g, rightX, bodyY, rightW, bodyH, SRETheme.OBSIDIAN_DEEP, SRETheme.BORDER, UiSurface.RADIUS_ROW);

        if (snapshot.inspectedUuid().isBlank()) {
            g.drawCenteredString(font, "请在左侧点击任意在线或离线玩家，查看并管理其邮箱",
                    rightX + rightW / 2, bodyY + bodyH / 2 - 4, SRETheme.MUTED);
            return;
        }

        List<Mail> mails = snapshot.inspectedMails();
        String head = "玩家邮箱：" + snapshot.inspectedName() + "（共 " + mails.size() + " 封）";
        g.drawString(font, head, rightX + 10, bodyY + 9, 0xFFF4C95D, false);

        drawBtn(g, rightX + rightW - 190, bodyY + 5, 76, 18, "给TA写信", 0xFF5CE09A, true, mx, my, () -> {
            playClick();
            sendMode = MODE_SELECTED;
            recipientSummary = null;
            selectedPlayers.clear();
            recipientSummary = null;
            manualTargets.clear();
            recipientSummary = null;
            selectedPlayers.put(snapshot.inspectedUuid(), snapshot.inspectedName());
            activeTab = TAB_COMPOSE;
            rebuildWidgetsForTab();
        });
        String clearLbl = confirmClearInspect ? "确认清空?" : "清空全部邮件";
        drawBtn(g, rightX + rightW - 108, bodyY + 5, 100, 18, clearLbl,
                confirmClearInspect ? 0xFFFF5555 : SRETheme.SIGNAL, !mails.isEmpty(), mx, my, () -> {
                    playClick();
                    if (!confirmClearInspect) {
                        confirmClearInspect = true;
                        setLocalStatus("请再次点击确认清空玩家 " + snapshot.inspectedName() + " 的全部邮件", true);
                        return;
                    }
                    MailAdminClientCache.clearPlayer(snapshot.inspectedUuid());
                });

        UiSurface.brassRailDivider(g, rightX + 8, bodyY + 27, rightW - 16, SRETheme.GOLD, 0.5F);

        if (mails.isEmpty()) {
            g.drawCenteredString(font, "该玩家当前邮箱为空", rightX + rightW / 2, bodyY + bodyH / 2, SRETheme.MUTED);
            return;
        }

        int listY = bodyY + 32;
        int listH = bodyH - 38;
        int rowH = 44;
        int visible = Math.max(1, listH / (rowH + 4));
        inspectMailScroll = Math.max(0, Math.min(Math.max(0, mails.size() - visible), inspectMailScroll));

        for (int i = 0; i < visible; i++) {
            int idx = inspectMailScroll + i;
            if (idx >= mails.size()) break;
            Mail m = mails.get(idx);
            int ry = listY + i * (rowH + 4);
            int accent = m.claimed ? 0xFF5CE09A : (m.hasRewards() ? 0xFFF4C95D : SRETheme.BORDER);
            UiSurface.controlCard(g, rightX + 8, ry, rightW - 16, rowH, 0.0F, false, true, accent, 1.0F);

            String statusTag = m.isExpired() ? "[已过期]"
                    : (m.claimed ? "[已领取]" : (m.hasRewards() ? "[待领取]" : (m.read ? "[已读]" : "[未读]")));
            int statusCol = m.claimed ? 0xFF5CE09A : (m.hasRewards() ? 0xFFF4C95D : SRETheme.MUTED);
            g.drawString(font, statusTag, rightX + 14, ry + 6, statusCol, false);
            int tx = rightX + 18 + font.width(statusTag);
            g.drawString(font, font.plainSubstrByWidth(m.title, Math.max(40, rightW - 210)), tx, ry + 6, SRETheme.IVORY, false);

            String meta = "发件人: " + m.sender + "  时间: " + DATE_FMT.format(new Date(m.sentAt));
            g.drawString(font, font.plainSubstrByWidth(meta, Math.max(40, rightW - 210)), rightX + 14, ry + 20, SRETheme.MUTED, false);

            // 预览前 5 个结构化奖励图标
            int iconX = rightX + rightW - 168;
            int shown = Math.min(5, m.rewards.size());
            for (int r = 0; r < shown; r++) {
                PassReward rw = m.rewards.get(r);
                int ix = iconX + r * 22;
                int iy = ry + 11;
                PassRewardIconRenderer.drawIcon(g, font, rw, ix, iy, 20, true);
                if (mx >= ix && mx < ix + 20 && my >= iy && my < iy + 20) {
                    hoverTooltip = PassRewardIconRenderer.friendlyName(rw, snapshot.catalog());
                }
            }
            if (m.rewards.isEmpty() && !m.claimCommands.isEmpty()) {
                g.drawString(font, "指令x" + m.claimCommands.size(), iconX, ry + 17, SRETheme.MUTED, false);
            }

            drawBtn(g, rightX + rightW - 52, ry + 12, 38, 19, "删除", SRETheme.SIGNAL, true, mx, my, () -> {
                playClick();
                MailAdminClientCache.deleteMail(snapshot.inspectedUuid(), m.id.toString());
            });
        }
    }

    // =========================================================================
    // 底部状态栏
    // =========================================================================

    private void renderBottomStatusBar(GuiGraphics g) {
        int y = panelY + panelH - 22;
        UiSurface.brassRailDivider(g, leftX, y - 4, panelW - 16, SRETheme.GOLD, 0.45F);
        String msg = (statusText == null || statusText.isBlank())
                ? "提示：无需输入任何 /mail 命令，点选左侧玩家（支持离线）+ 右侧图标货架即可发送"
                : statusText;
        int col = (statusText == null || statusText.isBlank())
                ? SRETheme.MUTED
                : (statusError ? 0xFFFF7A7A : 0xFF7AF0AD);
        g.drawString(font, font.plainSubstrByWidth(msg, panelW - 20), leftX + 2, y, col, false);
    }

    // =========================================================================
    // 业务逻辑辅助
    // =========================================================================

    private void submitSendMail() {
        syncDraftFromInputs();
        if (draftTitle.trim().isEmpty()) {
            setLocalStatus("请先填写邮件标题", true);
            return;
        }
        if (draftContent.isBlank() && draftRewards.isEmpty()) {
            setLocalStatus("邮件正文与附件奖励不能同时为空", true);
            return;
        }
        if (MODE_SELECTED.equals(sendMode) && selectedPlayers.isEmpty() && manualTargets.isEmpty()) {
            setLocalStatus("请先在左侧勾选或添加至少 1 位收件玩家", true);
            return;
        }

        MailAdminServerNetwork.SendMailRequest req = new MailAdminServerNetwork.SendMailRequest();
        req.mode = sendMode;
        req.targetUuids = new ArrayList<>(selectedPlayers.keySet());
        req.manualTargets = new ArrayList<>(manualTargets);
        req.sender = draftSender.trim();
        req.title = draftTitle.trim();
        req.content = draftContent.replace("\\n", "\n");
        req.validDays = parseDaysInput();
        req.rewards = new ArrayList<>();
        for (PassReward r : draftRewards) {
            req.rewards.add(r.copy());
        }

        confirmBroadcast = false;
        setLocalStatus("正在投递邮件，请稍候...", false);
        MailAdminClientCache.sendMail(req);
    }

    private void applyTemplate(MailTemplateStore.MailTemplate tpl) {
        if (tpl == null) return;
        draftSender = tpl.sender;
        draftTitle = tpl.title;
        draftContent = tpl.content.replace("\n", "\\n");
        draftDays = tpl.validDays;
        draftRewards.clear();
        for (PassReward r : tpl.rewards) {
            draftRewards.add(r.copy());
        }
        if (titleBox != null) titleBox.setValue(draftTitle);
        if (senderBox != null) senderBox.setValue(draftSender);
        if (contentBox != null) contentBox.setValue(draftContent);
        if (daysBox != null) daysBox.setValue(String.valueOf(draftDays));
        setLocalStatus("已套用模板「" + tpl.name + "」", false);
    }

    private void saveCurrentAsTemplate() {
        syncDraftFromInputs();
        if (draftTitle.trim().isEmpty()) {
            setLocalStatus("保存模板前请先填写邮件标题", true);
            return;
        }
        playClick();
        MailTemplateStore.MailTemplate tpl = new MailTemplateStore.MailTemplate();
        tpl.name = font.plainSubstrByWidth(draftTitle.trim(), 56);
        tpl.sender = draftSender.trim().isEmpty() ? "列车邮政局" : draftSender.trim();
        tpl.title = draftTitle.trim();
        tpl.content = draftContent.replace("\\n", "\n");
        tpl.validDays = parseDaysInput();
        tpl.rewards = new ArrayList<>();
        for (PassReward r : draftRewards) {
            tpl.rewards.add(r.copy());
        }
        MailAdminClientCache.saveTemplate(tpl);
    }

    private void mergeOrAddReward(PassReward incoming) {
        if (incoming == null) return;
        PassReward added = incoming.copy();
        // 同类可叠加奖励自动合并数量，保持清单清爽
        for (int i = 0; i < draftRewards.size(); i++) {
            PassReward cur = draftRewards.get(i);
            if (sameStackableReward(cur, added)) {
                if (MailRewardGrantService.isMailSpecial(cur)) {
                    if (cur.command.startsWith(MailRewardGrantService.MAIL_CMD_SHARD)) {
                        int sum = MailRewardGrantService.parseMailSpecialAmount(cur, MailRewardGrantService.MAIL_CMD_SHARD)
                                + MailRewardGrantService.parseMailSpecialAmount(added, MailRewardGrantService.MAIL_CMD_SHARD);
                        draftRewards.set(i, MailRewardGrantService.mailShard(sum));
                        return;
                    }
                    if (cur.command.startsWith(MailRewardGrantService.MAIL_CMD_PASS_XP)) {
                        int sum = MailRewardGrantService.parseMailSpecialAmount(cur, MailRewardGrantService.MAIL_CMD_PASS_XP)
                                + MailRewardGrantService.parseMailSpecialAmount(added, MailRewardGrantService.MAIL_CMD_PASS_XP);
                        draftRewards.set(i, MailRewardGrantService.mailPassXp(sum));
                        return;
                    }
                } else {
                    cur.amount = Math.min(999_999, cur.amount + added.amount);
                    return;
                }
            }
        }
        draftRewards.add(added);
    }

    private static boolean sameStackableReward(PassReward a, PassReward b) {
        if (a == null || b == null || !a.type.equals(b.type)) return false;
        if (PassReward.TYPE_COMMAND.equals(a.type)) {
            if (a.command.startsWith(MailRewardGrantService.MAIL_CMD_SHARD)
                    && b.command.startsWith(MailRewardGrantService.MAIL_CMD_SHARD)) return true;
            return a.command.startsWith(MailRewardGrantService.MAIL_CMD_PASS_XP)
                    && b.command.startsWith(MailRewardGrantService.MAIL_CMD_PASS_XP);
        }
        if (!a.isStackableAmount()) return false;
        return a.id.equals(b.id) && a.cardType.equals(b.cardType);
    }

    private static boolean canAdjustAmount(PassReward r) {
        if (r == null) return false;
        if (r.isStackableAmount()) return true;
        return PassReward.TYPE_COMMAND.equals(r.type) && r.command != null
                && (r.command.startsWith(MailRewardGrantService.MAIL_CMD_SHARD)
                || r.command.startsWith(MailRewardGrantService.MAIL_CMD_PASS_XP));
    }

    private void adjustRewardAmount(int idx, int delta) {
        if (idx < 0 || idx >= draftRewards.size()) return;
        PassReward r = draftRewards.get(idx);
        int step = hasShiftDown() ? delta * 10 : delta;
        if (PassReward.TYPE_COMMAND.equals(r.type) && r.command != null) {
            if (r.command.startsWith(MailRewardGrantService.MAIL_CMD_SHARD)) {
                int next = Math.max(1, MailRewardGrantService.parseMailSpecialAmount(r, MailRewardGrantService.MAIL_CMD_SHARD) + step);
                draftRewards.set(idx, MailRewardGrantService.mailShard(next));
                return;
            }
            if (r.command.startsWith(MailRewardGrantService.MAIL_CMD_PASS_XP)) {
                int next = Math.max(1, MailRewardGrantService.parseMailSpecialAmount(r, MailRewardGrantService.MAIL_CMD_PASS_XP) + step);
                draftRewards.set(idx, MailRewardGrantService.mailPassXp(next));
                return;
            }
        }
        r.amount = Math.max(1, Math.min(999_999, r.amount + step));
    }

    private static String rewardCategoryTag(PassReward r) {
        if (PassReward.TYPE_COMMAND.equals(r.type) && r.command != null) {
            if (r.command.startsWith(MailRewardGrantService.MAIL_CMD_SHARD)) return "神话碎片 · 按Shift±10";
            if (r.command.startsWith(MailRewardGrantService.MAIL_CMD_PASS_XP)) return "航迹经验 · 按Shift±10";
            if (MailRewardGrantService.MAIL_CMD_PASS_PREMIUM.equals(r.command)) return "解锁当期鎏金航迹";
        }
        return PassReward.typeChineseName(r.type) + (r.isStackableAmount() ? " · Shift±10" : "");
    }

    private int parseDaysInput() {
        if (daysBox == null) return draftDays;
        try {
            return Math.max(0, Math.min(3650, Integer.parseInt(daysBox.getValue().trim())));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private String buildSendSummary() {
        String targetStr = switch (sendMode) {
            case MODE_ONLINE_ALL -> "目标：全服在线玩家";
            case MODE_EVERYONE_ALL -> "目标：全服所有玩家（含离线）";
            default -> "目标：已选 " + (selectedPlayers.size() + manualTargets.size()) + " 位玩家";
        };
        int d = parseDaysInput();
        return targetStr + "  |  附件：" + draftRewards.size() + " 项  |  " + (d > 0 ? ("有效 " + d + " 天") : "永久有效");
    }

    private void refreshPlayers() {
        onlineCnt = (int) snapshot.players().stream().filter(MailAdminClientCache.PlayerEntry::online).count();
        cachedSearch = null;
        searchResults = null;
    }

    private List<MailAdminClientCache.PlayerEntry> filteredPlayers() {
        String raw = playerSearchBox == null ? "" : playerSearchBox.getValue().trim();
        if (raw.isEmpty()) return snapshot.players();
        if (raw.equals(cachedSearch)) return searchResults;
        String q = raw.toLowerCase(Locale.ROOT);
        List<MailAdminClientCache.PlayerEntry> out = new ArrayList<>();
        for (MailAdminClientCache.PlayerEntry p : snapshot.players()) {
            if (p.name().toLowerCase(Locale.ROOT).contains(q)
                    || p.uuid().toLowerCase(Locale.ROOT).contains(q)) {
                out.add(p);
            }
        }
        cachedSearch = raw;
        searchResults = out;
        return out;
    }

    @Nullable
    private MailAdminClientCache.PlayerEntry findPlayerByNameOrUuid(String query) {
        for (MailAdminClientCache.PlayerEntry p : snapshot.players()) {
            if (p.name().equalsIgnoreCase(query) || p.uuid().equalsIgnoreCase(query)) {
                return p;
            }
        }
        return null;
    }

    private void setLocalStatus(String msg, boolean err) {
        this.statusText = msg;
        this.statusError = err;
    }

    // =========================================================================
    // 输入分发（优先转发给顶层图标货架弹层）
    // =========================================================================

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        mx /= uiScale;
        my /= uiScale;
        if (isPickerOpen()) {
            return picker.mouseClicked(mx, my, button);
        }
        if (super.mouseClicked(mx, my, button)) {
            return true;
        }
        if (button == 0) {
            for (int i = hitBoxes.size() - 1; i >= 0; i--) {
                if (hitBoxes.get(i).contains(mx, my)) {
                    hitBoxes.get(i).action().run();
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
        mx /= uiScale;
        my /= uiScale;
        if (isPickerOpen()) {
            return picker.mouseScrolled(mx, my, scrollY);
        }
        int dir = scrollY > 0 ? -1 : (scrollY < 0 ? 1 : 0);
        if (dir == 0) return super.mouseScrolled(mx, my, scrollX, scrollY);

        if (mx >= leftX && mx < leftX + leftW && my >= bodyY && my < bodyY + bodyH) {
            playerListScroll = Math.max(0, playerListScroll + dir);
            return true;
        }
        if (mx >= rightX && mx < rightX + rightW && my >= bodyY && my < bodyY + bodyH) {
            if (activeTab == TAB_COMPOSE) {
                rewardGridScroll = Math.max(0, rewardGridScroll + dir);
            } else {
                inspectMailScroll = Math.max(0, inspectMailScroll + dir);
            }
            return true;
        }
        return super.mouseScrolled(mx, my, scrollX, scrollY);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        return super.mouseDragged(mx / uiScale, my / uiScale, button, dx / uiScale, dy / uiScale);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        return super.mouseReleased(mx / uiScale, my / uiScale, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (isPickerOpen()) {
            return picker.keyPressed(keyCode, scanCode, modifiers);
        }
        if (keyCode == 256) {
            onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        if (isPickerOpen()) {
            return picker.charTyped(codePoint, modifiers);
        }
        return super.charTyped(codePoint, modifiers);
    }

    private void drawBtn(GuiGraphics g, int x, int y, int bw, int bh, String text,
                         int accent, boolean enabled, int mx, int my, Runnable action) {
        boolean hov = !isPickerOpen() && enabled && mx >= x && mx < x + bw && my >= y && my < y + bh;
        UiSurface.controlCard(g, x, y, bw, bh, hov ? 1.0F : 0.0F, false, enabled, accent, 1.0F);
        g.drawCenteredString(font, font.plainSubstrByWidth(text, bw - 4), x + bw / 2, y + (bh - 8) / 2,
                enabled ? (hov ? 0xFFFFF4CC : SRETheme.IVORY) : SRETheme.MUTED);
        if (enabled && !isPickerOpen()) {
            hitBoxes.add(new HitBox(x, y, bw, bh, action));
        }
    }

    private static void playClick() {
        Minecraft.getInstance().getSoundManager()
                .play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.12F, 0.38F));
    }
}
