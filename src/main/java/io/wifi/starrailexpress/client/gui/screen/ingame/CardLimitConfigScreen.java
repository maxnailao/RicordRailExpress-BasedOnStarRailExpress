package io.wifi.starrailexpress.client.gui.screen.ingame;

import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.client.gui.endfield.menu.animation.PageTransition;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/**
 * 管理员专用「职业卡上限（每日使用上限 + 拥有数量上限）」动态配置 GUI。
 *
 * <p>通过服务端命令 {@code /sre:cardlimit ...} 实时写入服务端 {@link SREConfig} 并向全服客户端热同步：
 * <ul>
 *   <li>总开关：启用 / 关闭每日卡片使用次数上限；</li>
 *   <li>自选职业卡上限：每人每天最多可用几张（{@code 0} = 不限；未在开局生效自动退回且不计次）；</li>
 *   <li>阵营职业卡上限：每人每天每种阵营卡最多可用几张（{@code 0} = 不限；未生效不计次）；</li>
 *   <li>职业卡拥有数量上限：每人每种职业卡（含自选卡）最多可拥有几张（{@code 0} = 不限）；</li>
 *   <li>今日次数重置：一键重置管理员本人或全服在线玩家今日的已用次数。</li>
 * </ul>
 */
public class CardLimitConfigScreen extends Screen {

    private static final int[] QUICK_PRESETS = { 0, 1, 2, 3, 5 };
    private static final int[] HOLD_PRESETS = { 0, 5, 10, 20, 50 };

    private final Screen parent;
    private final PageTransition transition = new PageTransition();

    private int panelX, panelY, panelW, panelH;
    private boolean limitEnabled = true;
    private int selfSelectLimit = 2;
    private int factionLimit = 2;
    private int maxHoldLimit = 10;

    private Button toggleBtn;
    private EditBox selfLimitBox;
    private EditBox factionLimitBox;
    private EditBox maxHoldBox;

    private String statusToast = "";
    private long statusToastUntil = 0L;

    public CardLimitConfigScreen(Screen parent) {
        super(Component.literal("职业卡上限配置"));
        this.parent = parent;
        loadFromSyncedConfig();
    }

    private void loadFromSyncedConfig() {
        SREConfig cfg = SREConfig.HANDLER.instance();
        if (cfg != null) {
            this.limitEnabled = cfg.enableDailyCardLimit;
            this.selfSelectLimit = Mth.clamp(cfg.dailySelfSelectCardLimit, 0, 99);
            this.factionLimit = Mth.clamp(cfg.dailyFactionCardLimit, 0, 99);
            this.maxHoldLimit = Mth.clamp(cfg.maxCardsPerType, 0, 999);
        }
    }

    @Override
    protected void init() {
        super.init();
        panelW = Math.min(444, width - 16);
        panelH = Math.min(276, height - 16);
        panelX = (width - panelW) / 2;
        panelY = (height - panelH) / 2;

        int rightAreaX = panelX + 162;
        int row1Y = panelY + 36;
        int row2Y = panelY + 64;
        int row3Y = panelY + 92;
        int row4Y = panelY + 124;
        int rowResetY = panelY + 178;
        int rowPlayerY = panelY + 204;

        // 1. 总开关按钮
        toggleBtn = addRenderableWidget(Button.builder(toggleLabel(), b -> {
            limitEnabled = !limitEnabled;
            b.setMessage(toggleLabel());
        }).pos(rightAreaX, row1Y).size(150, 20).build());

        // 2. 自选职业卡每日上限：[-] [输入框] [+] + 快捷预设
        addRenderableWidget(Button.builder(Component.literal("-"), b -> adjustSelfLimit(-1))
                .pos(rightAreaX, row2Y).size(20, 20).build());

        selfLimitBox = new EditBox(font, rightAreaX + 23, row2Y + 1, 36, 18, Component.literal("自选上限"));
        selfLimitBox.setMaxLength(2);
        selfLimitBox.setFilter(s -> s.isEmpty() || s.chars().allMatch(Character::isDigit));
        selfLimitBox.setValue(String.valueOf(selfSelectLimit));
        selfLimitBox.setResponder(val -> {
            if (!val.isEmpty()) {
                selfSelectLimit = Mth.clamp(parseSafe(val, selfSelectLimit), 0, 99);
            }
        });
        addRenderableWidget(selfLimitBox);

        addRenderableWidget(Button.builder(Component.literal("+"), b -> adjustSelfLimit(1))
                .pos(rightAreaX + 62, row2Y).size(20, 20).build());

        int presetStartX = rightAreaX + 88;
        for (int i = 0; i < QUICK_PRESETS.length; i++) {
            final int preset = QUICK_PRESETS[i];
            String label = preset == 0 ? "不限" : String.valueOf(preset);
            int btnW = preset == 0 ? 32 : 22;
            int bx = presetStartX + (i == 0 ? 0 : 35 + (i - 1) * 25);
            if (bx + btnW <= panelX + panelW - 8) {
                addRenderableWidget(Button.builder(Component.literal(label), b -> setSelfLimitValue(preset))
                        .pos(bx, row2Y).size(btnW, 20).build());
            }
        }

        // 3. 阵营职业卡每日上限：[-] [输入框] [+] + 快捷预设
        addRenderableWidget(Button.builder(Component.literal("-"), b -> adjustFactionLimit(-1))
                .pos(rightAreaX, row3Y).size(20, 20).build());

        factionLimitBox = new EditBox(font, rightAreaX + 23, row3Y + 1, 36, 18, Component.literal("阵营上限"));
        factionLimitBox.setMaxLength(2);
        factionLimitBox.setFilter(s -> s.isEmpty() || s.chars().allMatch(Character::isDigit));
        factionLimitBox.setValue(String.valueOf(factionLimit));
        factionLimitBox.setResponder(val -> {
            if (!val.isEmpty()) {
                factionLimit = Mth.clamp(parseSafe(val, factionLimit), 0, 99);
            }
        });
        addRenderableWidget(factionLimitBox);

        addRenderableWidget(Button.builder(Component.literal("+"), b -> adjustFactionLimit(1))
                .pos(rightAreaX + 62, row3Y).size(20, 20).build());

        for (int i = 0; i < QUICK_PRESETS.length; i++) {
            final int preset = QUICK_PRESETS[i];
            String label = preset == 0 ? "不限" : String.valueOf(preset);
            int btnW = preset == 0 ? 32 : 22;
            int bx = presetStartX + (i == 0 ? 0 : 35 + (i - 1) * 25);
            if (bx + btnW <= panelX + panelW - 8) {
                addRenderableWidget(Button.builder(Component.literal(label), b -> setFactionLimitValue(preset))
                        .pos(bx, row3Y).size(btnW, 20).build());
            }
        }

        // 4. 职业卡拥有数量上限（每种卡含自选卡）：[-] [输入框] [+] + 快捷预设
        addRenderableWidget(Button.builder(Component.literal("-"), b -> adjustMaxHoldLimit(-1))
                .pos(rightAreaX, row4Y).size(20, 20).build());

        maxHoldBox = new EditBox(font, rightAreaX + 23, row4Y + 1, 36, 18, Component.literal("拥有上限"));
        maxHoldBox.setMaxLength(3);
        maxHoldBox.setFilter(s -> s.isEmpty() || s.chars().allMatch(Character::isDigit));
        maxHoldBox.setValue(String.valueOf(maxHoldLimit));
        maxHoldBox.setResponder(val -> {
            if (!val.isEmpty()) {
                maxHoldLimit = Mth.clamp(parseSafe(val, maxHoldLimit), 0, 999);
            }
        });
        addRenderableWidget(maxHoldBox);

        addRenderableWidget(Button.builder(Component.literal("+"), b -> adjustMaxHoldLimit(1))
                .pos(rightAreaX + 62, row4Y).size(20, 20).build());

        int holdPresetX = presetStartX;
        for (int preset : HOLD_PRESETS) {
            final int value = preset;
            String label = value == 0 ? "不限" : String.valueOf(value);
            int btnW = value == 0 ? 32 : 24;
            if (holdPresetX + btnW <= panelX + panelW - 8) {
                addRenderableWidget(Button.builder(Component.literal(label), b -> setMaxHoldLimitValue(value))
                        .pos(holdPresetX, row4Y).size(btnW, 20).build());
                holdPresetX += btnW + 3;
            }
        }

        // 5. 今日已用次数重置按钮
        addRenderableWidget(Button.builder(Component.literal("重置本人今日次数"), b -> {
            sendCommand("sre:cardlimit reset @s");
            showToast("§a已重置你今日的用卡次数");
        }).pos(rightAreaX, rowResetY).size(112, 20).build());

        addRenderableWidget(Button.builder(Component.literal("重置全服在线今日次数"), b -> {
            sendCommand("sre:cardlimit reset");
            showToast("§a已重置全服在线玩家今日的用卡次数");
        }).pos(rightAreaX + 118, rowResetY).size(132, 20).build());

        // 5.5 玩家独立次数设置入口
        addRenderableWidget(Button.builder(Component.literal("§e进入玩家独立用卡次数设置 →"), b -> {
            if (minecraft != null) {
                minecraft.setScreen(new PlayerCardLimitScreen(parent));
            }
        }).pos(rightAreaX, rowPlayerY).size(250, 20).build());

        // 6. 底部按钮：返回 / 刷新读取 / 保存并生效
        int bottomY = panelY + panelH - 26;
        addRenderableWidget(Button.builder(Component.literal("返回"), b -> onClose())
                .pos(panelX + 10, bottomY).size(56, 20).build());

        addRenderableWidget(Button.builder(Component.literal("读取当前值"), b -> {
            loadFromSyncedConfig();
            toggleBtn.setMessage(toggleLabel());
            selfLimitBox.setValue(String.valueOf(selfSelectLimit));
            factionLimitBox.setValue(String.valueOf(factionLimit));
            maxHoldBox.setValue(String.valueOf(maxHoldLimit));
            showToast("§e已从服务端同步配置刷新");
        }).pos(panelX + 72, bottomY).size(74, 20).build());

        addRenderableWidget(Button.builder(Component.literal("§a保存并全服生效"), b -> applyToServer())
                .pos(panelX + panelW - 118, bottomY).size(108, 20).build());

        if (!isReducedMotion()) {
            transition.beginCrtOnce(minecraft);
        }
    }

    private Component toggleLabel() {
        return Component.literal(limitEnabled ? "§a已开启每日上限" : "§7已关闭（全天不限）");
    }

    private void adjustSelfLimit(int delta) {
        setSelfLimitValue(Mth.clamp(selfSelectLimit + delta, 0, 99));
    }

    private void setSelfLimitValue(int value) {
        selfSelectLimit = Mth.clamp(value, 0, 99);
        if (selfLimitBox != null) {
            selfLimitBox.setValue(String.valueOf(selfSelectLimit));
        }
    }

    private void adjustFactionLimit(int delta) {
        setFactionLimitValue(Mth.clamp(factionLimit + delta, 0, 99));
    }

    private void setFactionLimitValue(int value) {
        factionLimit = Mth.clamp(value, 0, 99);
        if (factionLimitBox != null) {
            factionLimitBox.setValue(String.valueOf(factionLimit));
        }
    }

    private void adjustMaxHoldLimit(int delta) {
        setMaxHoldLimitValue(Mth.clamp(maxHoldLimit + delta, 0, 999));
    }

    private void setMaxHoldLimitValue(int value) {
        maxHoldLimit = Mth.clamp(value, 0, 999);
        if (maxHoldBox != null) {
            maxHoldBox.setValue(String.valueOf(maxHoldLimit));
        }
    }

    private void applyToServer() {
        if (selfLimitBox != null && !selfLimitBox.getValue().isEmpty()) {
            selfSelectLimit = Mth.clamp(parseSafe(selfLimitBox.getValue(), selfSelectLimit), 0, 99);
        }
        if (factionLimitBox != null && !factionLimitBox.getValue().isEmpty()) {
            factionLimit = Mth.clamp(parseSafe(factionLimitBox.getValue(), factionLimit), 0, 99);
        }
        if (maxHoldBox != null && !maxHoldBox.getValue().isEmpty()) {
            maxHoldLimit = Mth.clamp(parseSafe(maxHoldBox.getValue(), maxHoldLimit), 0, 999);
        }
        sendCommand("sre:cardlimit apply " + limitEnabled + " " + selfSelectLimit + " " + factionLimit + " " + maxHoldLimit);
        showToast("§a配置已保存并同步全服！");
    }

    private void showToast(String msg) {
        this.statusToast = msg;
        this.statusToastUntil = System.currentTimeMillis() + 3000L;
    }

    private void sendCommand(String cmd) {
        if (minecraft != null && minecraft.player != null && minecraft.player.connection != null) {
            minecraft.player.connection.sendCommand(cmd.startsWith("/") ? cmd.substring(1) : cmd);
        }
    }

    private static int parseSafe(String raw, int fallback) {
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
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
        String liveSummary = live == null ? ""
                : ("服务端: " + (live.enableDailyCardLimit
                        ? ("自选 " + formatCap(live.dailySelfSelectCardLimit)
                                + " | 阵营 " + formatCap(live.dailyFactionCardLimit))
                        : "每日不限")
                        + " | 拥有 " + formatHold(live.maxCardsPerType));
        LobbySubscreenRenderer.header(g, font, panelX, panelY, panelW, "职业卡上限配置（管理员）", liveSummary);

        int labelX = panelX + 14;
        g.drawString(font, "每日上限总开关：", labelX, panelY + 42, LobbyUiTheme.TEXT, false);
        g.drawString(font, "自选职业卡（每人每天）：", labelX, panelY + 70, LobbyUiTheme.TEXT, false);
        g.drawString(font, "阵营职业卡（每种每天）：", labelX, panelY + 98, LobbyUiTheme.TEXT, false);
        g.drawString(font, "拥有数量上限（每种卡）：", labelX, panelY + 130, LobbyUiTheme.TEXT, false);

        g.drawString(font, "§7注：填 0 表示不限；选卡后未在开局生效自动退还且不扣次数，拥有上限对阵营卡与自选卡生效。",
                labelX, panelY + 154, LobbyUiTheme.TEXT_FAINT, false);

        LobbySubscreenRenderer.divider(g, panelX + 10, panelY + 170, panelW - 20);
        g.drawString(font, "今日额度重置：", labelX, panelY + 184, LobbyUiTheme.TEXT_DIM, false);
        g.drawString(font, "单玩家独立设置：", labelX, panelY + 210, LobbyUiTheme.TEXT_DIM, false);

        LobbySubscreenRenderer.divider(g, panelX + 10, panelY + panelH - 32, panelW - 20);
        if (System.currentTimeMillis() < statusToastUntil && !statusToast.isEmpty()) {
            g.drawString(font, statusToast, panelX + 154, panelY + panelH - 20, io.wifi.starrailexpress.client.ui.SRETheme.GREEN, false);
        }

        super.render(g, mouseX, mouseY, partialTick);
        transition.render(g, width, height);
    }

    private static String formatCap(int cap) {
        return cap <= 0 ? "不限" : (cap + "次/天");
    }

    private static String formatHold(int cap) {
        return cap <= 0 ? "不限" : (cap + "张/种");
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
