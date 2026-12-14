package org.agmas.noellesroles.client.screen;

import io.wifi.starrailexpress.network.AdminVoiceGroupC2SPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * 管理员后台 → 快捷语音群聊。
 *
 * <p>在这里输入语音群组名称、按名字或 UUID 字符段搜索在线玩家、点击玩家行
 * 多选，然后把选中的玩家从当前语音群组强制拉入一个隐藏的新语音群组。</p>
 *
 * <p>实际的服务端逻辑见
 * {@link io.wifi.starrailexpress.compat.AdminVoiceGroupManager}，客户端只发送
 * {@link AdminVoiceGroupC2SPayload} 请求。</p>
 */
public class AdminVoiceGroupScreen extends Screen {

    private static final int BLUE = 0xFF5577CC;
    private static final int GOLD = 0xFFDDAA33;
    private static final int GREEN = 0xFF44BB66;
    private static final int RED = 0xFFBB5533;
    private static final int ROW_H = 14;

    private final Screen parent;
    /** 已选玩家：UUID → 显示名字（保持选中顺序）。 */
    private final Map<UUID, String> selected = new LinkedHashMap<>();

    private EditBox nameBox;
    private EditBox searchBox;

    private int panelX, panelY, panelW, panelH;
    private int contentX, contentW;
    private int nameLabelY, searchLabelY;
    private int listX, listY, listW, listH;
    private int selectedLabelY, buttonsY, hintY;
    private int listScroll = 0;

    private final List<UiButton> buttons = new ArrayList<>();

    private String toastText = "";
    private long toastUntil = 0L;

    private static final class UiButton {
        final int x, y, w, h;
        final Supplier<Component> label;
        final Runnable action;
        final BooleanSupplier enabled;
        final int color;

        UiButton(int x, int y, int w, int h, Supplier<Component> label,
                Runnable action, BooleanSupplier enabled, int color) {
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
            this.label = label;
            this.action = action;
            this.enabled = enabled;
            this.color = color;
        }
    }

    public AdminVoiceGroupScreen(Screen parent) {
        super(Component.translatable("gui.sre.voice_group.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        super.init();

        // 进入时再次校验权限；服务端还会再校验一次
        if (this.minecraft == null || this.minecraft.player == null
                || !this.minecraft.player.hasPermissions(2)) {
            if (this.minecraft != null && this.minecraft.player != null) {
                this.minecraft.player.displayClientMessage(
                        Component.translatable("gui.sre.voice_group.no_permission")
                                .withStyle(ChatFormatting.RED), false);
            }
            this.onClose();
            return;
        }

        // resize 后重建时保留已输入内容与已选玩家
        String keepName = nameBox == null
                ? Component.translatable("gui.sre.voice_group.default_name").getString()
                : nameBox.getValue();
        String keepSearch = searchBox == null ? "" : searchBox.getValue();

        buttons.clear();

        panelW = Math.min(460, this.width - 30);
        panelH = Math.min(380, this.height - 24);
        panelX = (this.width - panelW) / 2;
        panelY = (this.height - panelH) / 2;
        contentX = panelX + 12;
        contentW = panelW - 24;

        int y = panelY + 24;
        nameLabelY = y;
        nameBox = makeBox(contentX, y + 11, Math.min(260, contentW), keepName,
                Component.translatable("gui.sre.voice_group.name_hint").getString(),
                AdminVoiceGroupC2SPayload.MAX_NAME_LENGTH);
        y += 32;

        searchLabelY = y;
        searchBox = makeBox(contentX, y + 11, contentW, keepSearch,
                Component.translatable("gui.sre.voice_group.search_hint").getString(),
                64);
        y += 32;

        listX = contentX;
        listY = y;
        listW = contentW;
        listH = Math.max(40, panelH - (listY - panelY) - 104);
        selectedLabelY = listY + listH + 4;
        buttonsY = selectedLabelY + 12;
        hintY = buttonsY + 24;

        int gap = 4;
        int bw = (contentW - gap * 3) / 4;
        buttons.add(new UiButton(contentX, buttonsY, bw, 20,
                () -> Component.translatable("gui.sre.voice_group.pull"),
                this::sendPull, this::canPull, GREEN));
        buttons.add(new UiButton(contentX + bw + gap, buttonsY, bw, 20,
                () -> Component.translatable("gui.sre.voice_group.select_all"),
                this::selectAllFiltered, () -> true, BLUE));
        buttons.add(new UiButton(contentX + (bw + gap) * 2, buttonsY, bw, 20,
                () -> Component.translatable("gui.sre.voice_group.clear"),
                selected::clear, () -> !selected.isEmpty(), RED));
        buttons.add(new UiButton(contentX + (bw + gap) * 3, buttonsY, bw, 20,
                () -> Component.translatable("gui.sre.voice_group.back"),
                this::onClose, () -> true, GOLD));
    }

    /**
     * 空实现：阻断原版背景模糊链，背景由 render() 自己绘制
     * （与 AdminBackendScreen 相同处理）。
     */
    @Override
    public void renderBackground(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // 不透明底色，遮住上一级界面
        g.fillGradient(0, 0, this.width, this.height, 0xFF0C1020, 0xFF101828);
        // 面板
        g.fillGradient(panelX, panelY, panelX + panelW, panelY + panelH, 0xD80C1020, 0xD8101828);
        g.renderOutline(panelX, panelY, panelW, panelH, 0xFF1E3060);
        g.fill(panelX + 1, panelY + 1, panelX + panelW - 1, panelY + 2, 0x22FFFFFF);
        g.fill(panelX + 1, panelY + 1, panelX + 4, panelY + 22, GOLD | 0xFF000000);
        g.drawCenteredString(this.font, this.title, panelX + panelW / 2, panelY + 6, 0xEEEEFF);

        // 静态标签
        g.drawString(this.font, Component.translatable("gui.sre.voice_group.name_label").getString(),
                contentX, nameLabelY, 0xFFCCDDFF, false);
        g.drawString(this.font, Component.translatable("gui.sre.voice_group.search_label").getString(),
                contentX, searchLabelY, 0xFFCCDDFF, false);

        // 在线玩家列表
        drawPlayerList(g, mouseX, mouseY);

        // 已选玩家摘要
        String selectedText = selectedSummary();
        g.drawString(this.font, this.font.plainSubstrByWidth(selectedText, contentW),
                contentX, selectedLabelY, 0xFFCCDDFF, false);

        // 底部提示
        g.drawString(this.font, this.font.plainSubstrByWidth(
                        Component.translatable("gui.sre.voice_group.hidden_hint").getString(), contentW),
                contentX, hintY, 0xFF778899, false);

        // EditBox 等原版控件
        super.render(g, mouseX, mouseY, partialTick);

        // 按钮
        for (UiButton b : buttons) {
            drawUiButton(g, b, mouseX, mouseY);
        }

        renderToast(g);
    }

    private String selectedSummary() {
        if (selected.isEmpty()) {
            return Component.translatable("gui.sre.voice_group.no_selected").getString();
        }
        StringBuilder names = new StringBuilder();
        int shown = 0;
        for (String name : selected.values()) {
            if (shown >= 8) {
                names.append("…");
                break;
            }
            if (shown > 0) names.append(", ");
            names.append(name);
            shown++;
        }
        return Component.translatable("gui.sre.voice_group.selected", selected.size(), names.toString()).getString();
    }

    // ══════════════════════ 玩家搜索与列表 ══════════════════════

    /** 按搜索框内容过滤在线玩家：名字或 UUID 任意字符段（不区分大小写）匹配。 */
    private List<PlayerInfo> filteredPlayers() {
        List<PlayerInfo> result = new ArrayList<>();
        if (this.minecraft == null || this.minecraft.getConnection() == null) {
            return result;
        }
        String query = searchBox == null ? "" : searchBox.getValue().trim().toLowerCase(Locale.ROOT);
        String queryNoDash = query.replace("-", "");
        for (PlayerInfo info : this.minecraft.getConnection().getOnlinePlayers()) {
            String name = info.getProfile().getName();
            String uuid = info.getProfile().getId().toString();
            boolean match = query.isEmpty()
                    || name.toLowerCase(Locale.ROOT).contains(query)
                    || uuid.toLowerCase(Locale.ROOT).contains(query)
                    || (!queryNoDash.isEmpty() && uuid.replace("-", "").toLowerCase(Locale.ROOT).contains(queryNoDash));
            if (match) {
                result.add(info);
            }
        }
        return result;
    }

    private int visibleRows() {
        return Math.max(1, (listH - 6) / ROW_H);
    }

    private void clampListScroll(List<PlayerInfo> players) {
        int maxScroll = Math.max(0, players.size() - visibleRows());
        listScroll = Mth.clamp(listScroll, 0, maxScroll);
    }

    private void drawPlayerList(GuiGraphics g, int mouseX, int mouseY) {
        g.fill(listX, listY, listX + listW, listY + listH, 0xA00A0E1A);
        g.renderOutline(listX, listY, listW, listH, 0xFF334466);

        List<PlayerInfo> players = filteredPlayers();
        clampListScroll(players);
        if (players.isEmpty()) {
            g.drawString(this.font, Component.translatable("gui.sre.voice_group.no_match").getString(),
                    listX + 6, listY + 6, 0xFF8899BB, false);
            return;
        }

        int rows = visibleRows();
        for (int i = 0; i < rows; i++) {
            int idx = listScroll + i;
            if (idx >= players.size()) break;
            PlayerInfo info = players.get(idx);
            int ry = listY + 3 + i * ROW_H;
            boolean hover = isIn(mouseX, mouseY, listX + 1, ry, listW - 2, ROW_H);
            UUID id = info.getProfile().getId();
            boolean isSelected = selected.containsKey(id);

            if (isSelected) {
                g.fill(listX + 1, ry, listX + listW - 1, ry + ROW_H, 0x2244AA66);
            } else if (hover) {
                g.fill(listX + 1, ry, listX + listW - 1, ry + ROW_H, 0x22FFFFFF);
            }

            String text = (isSelected ? "[x] " : "[ ] ")
                    + info.getProfile().getName() + "  " + id;
            text = this.font.plainSubstrByWidth(text, listW - 14);
            g.drawString(this.font, text, listX + 5, ry + 3,
                    isSelected ? 0xFF88EEAA : (hover ? 0xFFFFFFFF : 0xFFCCDDFF), false);
        }

        // 滚动条
        if (players.size() > rows) {
            int trackX = listX + listW - 4;
            int trackTop = listY + 3;
            int trackH = listH - 6;
            int maxScroll = Math.max(1, players.size() - rows);
            int thumbH = Math.max(8, trackH * rows / players.size());
            int thumbY = trackTop + (trackH - thumbH) * listScroll / maxScroll;
            g.fill(trackX, trackTop, trackX + 3, trackTop + trackH, 0x33000000);
            g.fill(trackX, thumbY, trackX + 3, thumbY + thumbH, 0xFF5577CC);
        }
    }

    // ══════════════════════ 输入处理 ══════════════════════

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button == 0) {
            int x = (int) mx, y = (int) my;

            // 点击玩家列表行：切换选中
            if (isIn(x, y, listX, listY, listW, listH)) {
                List<PlayerInfo> players = filteredPlayers();
                int row = (y - listY - 3) / ROW_H;
                int idx = listScroll + row;
                if (row >= 0 && row < visibleRows() && idx >= 0 && idx < players.size()) {
                    UUID id = players.get(idx).getProfile().getId();
                    if (selected.containsKey(id)) {
                        selected.remove(id);
                    } else {
                        selected.put(id, players.get(idx).getProfile().getName());
                    }
                    playClick();
                }
                return true;
            }

            for (UiButton b : buttons) {
                if (isIn(x, y, b.x, b.y, b.w, b.h)) {
                    if (b.enabled.getAsBoolean()) {
                        b.action.run();
                        playClick();
                        return true;
                    }
                }
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
        if (isIn((int) mx, (int) my, listX, listY, listW, listH)) {
            List<PlayerInfo> players = filteredPlayers();
            int maxScroll = Math.max(0, players.size() - visibleRows());
            int dir = scrollY > 0 ? -1 : (scrollY < 0 ? 1 : 0);
            listScroll = Mth.clamp(listScroll + dir, 0, maxScroll);
            return true;
        }
        return super.mouseScrolled(mx, my, scrollX, scrollY);
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.setScreen(parent);
        }
    }

    // ══════════════════════ 操作 ══════════════════════

    private boolean canPull() {
        return nameBox != null && !nameBox.getValue().trim().isEmpty() && !selected.isEmpty();
    }

    private void sendPull() {
        if (this.minecraft == null || this.minecraft.player == null || !canPull()) return;
        String name = nameBox.getValue().trim();
        if (name.length() > AdminVoiceGroupC2SPayload.MAX_NAME_LENGTH) {
            name = name.substring(0, AdminVoiceGroupC2SPayload.MAX_NAME_LENGTH);
        }
        List<UUID> ids = new ArrayList<>(selected.keySet());
        ClientPlayNetworking.send(new AdminVoiceGroupC2SPayload(name, ids));
        showToast(Component.translatable("gui.sre.voice_group.sent").getString());
    }

    private void selectAllFiltered() {
        for (PlayerInfo info : filteredPlayers()) {
            selected.putIfAbsent(info.getProfile().getId(), info.getProfile().getName());
        }
    }

    // ══════════════════════ 渲染小工具 ══════════════════════

    private void showToast(String text) {
        toastText = text;
        toastUntil = System.currentTimeMillis() + 1800L;
    }

    private void renderToast(GuiGraphics g) {
        if (toastText == null || toastText.isEmpty()) return;
        if (System.currentTimeMillis() >= toastUntil) return;
        int w = this.font.width(toastText) + 28;
        int h = this.font.lineHeight + 18;
        int x = (this.width - w) / 2;
        int y = (this.height - h) / 2;
        g.fill(x, y, x + w, y + h, 0xF00C1A12);
        g.renderOutline(x, y, w, h, GREEN | 0xFF000000);
        g.drawCenteredString(this.font, Component.literal(toastText).withStyle(ChatFormatting.GREEN),
                x + w / 2, y + 9, 0xFF66EE88);
    }

    private EditBox makeBox(int x, int y, int w, String value, String hint, int maxLen) {
        EditBox box = new EditBox(this.font, x, y, w, 16, Component.literal(hint));
        box.setValue(value);
        box.setMaxLength(maxLen);
        this.addRenderableWidget(box);
        return box;
    }

    private void playClick() {
        if (this.minecraft == null) return;
        this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
    }

    private void drawUiButton(GuiGraphics g, UiButton b, int mx, int my) {
        boolean en = b.enabled.getAsBoolean();
        boolean hov = en && isIn(mx, my, b.x, b.y, b.w, b.h);
        int full = b.color | 0xFF000000;
        g.renderOutline(b.x, b.y, b.w, b.h, hov ? full : 0xFF334466);
        g.fillGradient(b.x + 1, b.y + 1, b.x + b.w - 1, b.y + b.h - 1,
                hov ? blend(full, 0xFF223380, 0.45f) : 0xFF141828,
                hov ? blend(full, 0xFF162060, 0.30f) : 0xFF0E1020);
        int col = !en ? 0xFF556677 : hov ? 0xFFFFFFFF : 0xFFCCDDFF;
        String plain = this.font.plainSubstrByWidth(b.label.get().getString(), b.w - 4);
        g.drawCenteredString(this.font, Component.literal(plain), b.x + b.w / 2,
                b.y + (b.h - this.font.lineHeight) / 2, col);
    }

    private static boolean isIn(int pxv, int pyv, int x, int y, int w, int h) {
        return pxv >= x && pxv < x + w && pyv >= y && pyv < y + h;
    }

    private static int blend(int c1, int c2, float t) {
        int r = (int) (((c1 >> 16) & 0xFF) + (((c2 >> 16) & 0xFF) - ((c1 >> 16) & 0xFF)) * t);
        int gg = (int) (((c1 >> 8) & 0xFF) + (((c2 >> 8) & 0xFF) - ((c1 >> 8) & 0xFF)) * t);
        int bb = (int) ((c1 & 0xFF) + ((c2 & 0xFF) - (c1 & 0xFF)) * t);
        return 0xFF000000 | (r << 16) | (gg << 8) | bb;
    }
}
