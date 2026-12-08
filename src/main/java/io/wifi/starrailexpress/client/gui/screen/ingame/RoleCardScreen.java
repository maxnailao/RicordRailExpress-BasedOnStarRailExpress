package io.wifi.starrailexpress.client.gui.screen.ingame;

import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.client.gui.endfield.menu.animation.PageTransition;
import io.wifi.starrailexpress.client.data.ClientPlayerDataCache;
import io.wifi.starrailexpress.progression.ProgressionState.FactionCardType;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.HashSet;
import java.util.Set;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/**
 * 职业卡界面（从主菜单"职业卡"按钮进入）。
 * <p>
 * 顶部五张卡面：杀(红) / 平(绿) / 中(黄) / 中(紫, 杀手中立) / 自(彩色, 自选卡)，
 * 下面一行显示当前拥有的各职业卡数量。面板风格与 {@link MenuHubScreen} 一致。
 * </p>
 */
public class RoleCardScreen extends Screen {

    // 与主菜单同源的配色
    private static final int BG_COLOR = LobbyUiTheme.BACKGROUND;
    private static final int PANEL_COLOR = LobbyUiTheme.PANEL;
    private static final int ACCENT = LobbyUiTheme.ACCENT;
    private static final int TEXT_COLOR = LobbyUiTheme.TEXT;
    private static final int TEXT_DIM = LobbyUiTheme.TEXT_DIM;

    // 白色标题栏/描边 + 深色标题文字（与主菜单统一）
    private static final int BORDER_COLOR = LobbyUiTheme.BORDER;
    private static final int HEADER_TEXT = LobbyUiTheme.TEXT;
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm:ss");

    private static final int MINI = 28;
    private int tile = 40;     // 卡面边长：随面板宽度放大
    private int tileGap = 10;  // 卡面间距

    // 布局（init 时计算，render/按钮共用）
    private int panelX, panelY, panelW, panelH;
    private int tileRowX, tileRowY;

    /** 已使用状态：客户端记录（结合背包卡片实际扣减/退还同步校正，避免跨局或被服务端拒绝/自动退卡后残留"已使用"） */
    private static final Set<Integer> USED_KINDS = new HashSet<>();
    private static final java.util.Map<Integer, Integer> EXPECTED_COUNT_AFTER_USE = new java.util.HashMap<>();
    private static boolean wasGameActive = false;
    private static final int STATUS_USED_COLOR = 0xFF55FF55;

    public static void clearUsedKinds() {
        USED_KINDS.clear();
        EXPECTED_COUNT_AFTER_USE.clear();
    }

    /** 供平民卡选职子界面回写"已请求使用平民卡"状态，使主界面同步显示取消入口。 */
    public static void markCivilianCardRequested(int beforeCount) {
        USED_KINDS.add(1);
        EXPECTED_COUNT_AFTER_USE.put(1, Math.max(0, beforeCount - 1));
    }

    /** 供自选卡选职子界面回写"已选定自选卡"状态，使主界面同步显示已使用状态。 */
    public static void markSelfSelectRequested(int beforeCount) {
        USED_KINDS.add(4);
        EXPECTED_COUNT_AFTER_USE.put(4, Math.max(0, beforeCount - 1));
    }

    public static void clearSelfSelectRequested() {
        USED_KINDS.remove(4);
        EXPECTED_COUNT_AFTER_USE.remove(4);
    }

    public static boolean isSelfSelectMarkedUsed() {
        return USED_KINDS.contains(4);
    }

    public static void onBackpackSynced() {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        if (mc == null || mc.player == null) {
            return;
        }
        var backpack = ClientPlayerDataCache.backpack(mc.player.getUUID());
        for (int index : new java.util.ArrayList<>(USED_KINDS)) {
            if (index < 0 || index >= KINDS.length) {
                continue;
            }
            int current = KINDS[index].type() == null
                    ? backpack.selfSelectCards
                    : backpack.cards.getOrDefault(KINDS[index].type(), 0);
            Integer expected = EXPECTED_COUNT_AFTER_USE.get(index);
            // 服务端拒绝扣卡（人数不足/冷却/上限）或开局自动退卡后，背包实际数量高于扣卡预期值，立即清除"已使用"标记
            if (expected != null && current > expected) {
                USED_KINDS.remove(index);
                EXPECTED_COUNT_AFTER_USE.remove(index);
            }
        }
    }

    /** 一张卡面的定义：字、底色、是否彩色、对应阵营、名称、字色 */
    private record CardKind(String glyph, int color, boolean rainbow, FactionCardType type,
                            String name, int textColor) {
    }

    private static final CardKind[] KINDS = {
            new CardKind("杀", 0xFFAA0000, false, FactionCardType.KILLER, "杀手卡", 0xFFFFFFFF),
            new CardKind("平", 0xFF00AA00, false, FactionCardType.CIVILIAN, "平民卡", 0xFFFFFFFF),
            new CardKind("中", 0xFFFFAA00, false, FactionCardType.NEUTRAL, "中立卡", 0xFF202020),
            new CardKind("中", 0xFFAA00AA, false, FactionCardType.NEUTRAL_FOR_KILLER, "狼中卡", 0xFFFFFFFF),
            new CardKind("自", 0xFF8855FF, true, null, "自选卡", 0xFFFFFFFF),
    };

    private final Screen parent;
    private final PageTransition transition = new PageTransition();

    public RoleCardScreen(Screen parent) {
        super(Component.literal("职业卡"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        super.init();
        syncRoundTransition();
        onBackpackSynced();
        panelW = width - 16;
        panelH = height - 48;
        panelX = (width - panelW) / 2;
        panelY = (height - panelH) / 2 + 14;

        tile = Math.max(40, Math.min(110, panelW / (KINDS.length * 3)));
        tileGap = Math.max(10, tile / 4);

        int rowW = KINDS.length * tile + (KINDS.length - 1) * tileGap;
        tileRowX = panelX + (panelW - rowW) / 2;
        // 整体居中：内容块 = 卡面 + 间距 + 三行文字（状态行 + 卡名行 + 今日额度行），在面板内垂直居中
        int blockH = tile + 8 + 22 + font.lineHeight;
        tileRowY = panelY + (panelH - blockH) / 2;

        for (int i = 0; i < KINDS.length; i++) {
            final int index = i;
            addRenderableWidget(new CardTileButton(tileRowX + i * (tile + tileGap), tileRowY, KINDS[i], index,
                    b -> useCard(index)));
        }

        addRenderableWidget(Button.builder(Component.literal("返回"), b -> transition.startReturn(
                () -> minecraft.execute(() -> minecraft.setScreen(parent != null ? parent : new MenuHubScreen()))))
                .pos(panelX + 6, panelY + panelH - 26).size(50, 20).build());

        if (minecraft.player != null && minecraft.player.hasPermissions(2)) {
            addRenderableWidget(Button.builder(Component.literal("§e上限设置"),
                    b -> minecraft.setScreen(new CardLimitConfigScreen(this)))
                    .pos(panelX + panelW - 76, panelY + panelH - 26).size(70, 20).build());
        }

        if (!isReducedMotion()) {
            transition.beginCrtOnce(minecraft);
        }
    }

    private boolean isReducedMotion() {
        return minecraft.options.screenEffectScale().get() == 0 && !SREClientConfig.menuAnimationsEnabled();
    }

    /** 读取当前玩家该卡面的拥有数量（与仓库"职业卡"分类同源） */
    private int countOf(CardKind kind) {
        if (minecraft.player == null) return 0;
        var backpack = ClientPlayerDataCache.backpack(minecraft.player.getUUID());
        if (kind.type() == null) {
            return backpack.selfSelectCards;
        }
        return backpack.cards.getOrDefault(kind.type(), 0);
    }

    /** 点击卡面：使用对应职业卡（服务端真实消耗），并标记为已使用；再次点击已使用的 = 取消退卡 */
    private void useCard(int index) {
        CardKind kind = KINDS[index];
        if (USED_KINDS.contains(index)) {
            if (kind.type() == null) {
                // 自选卡已选定：再次点击进入自选页，可直接改选其它职业或在底部一键取消退卡
                minecraft.setScreen(new org.agmas.noellesroles.client.screen.SelfSelectCardScreen(this));
                return;
            }
            // 阵营卡取消使用：服务端撤销锁定并退回卡片与今日次数
            if (minecraft.player != null && minecraft.player.connection != null) {
                minecraft.player.connection.sendCommand("sre:pass cancel " + kind.type().questKey);
                USED_KINDS.remove(index);
                EXPECTED_COUNT_AFTER_USE.remove(index);
                actionBar("§e已取消使用：" + kind.name() + "（卡片与今日次数已退回）");
            }
            return;
        }
        if (kind.type() == null) {
            // 自选卡必须指定具体职业才能消耗，本界面不做假扣卡
            if (countOf(kind) <= 0) {
                actionBar("§c未拥有自选职业卡");
            } else {
                minecraft.setScreen(new org.agmas.noellesroles.client.screen.SelfSelectCardScreen(this));
            }
            return;
        }
        if (countOf(kind) <= 0) {
            actionBar("§c未拥有" + kind.name());
            return;
        }
        if (kind.type() == FactionCardType.CIVILIAN) {
            // 平民卡要先选具体平民职业，选完才真正扣卡
            minecraft.setScreen(org.agmas.noellesroles.client.screen.SelfSelectCardScreen.forCivilianCard(this));
            return;
        }
        if (minecraft.player != null && minecraft.player.connection != null) {
            int before = countOf(kind);
            minecraft.player.connection.sendCommand("sre:pass activate " + kind.type().questKey);
            USED_KINDS.add(index);
            EXPECTED_COUNT_AFTER_USE.put(index, Math.max(0, before - 1));
            actionBar("§a已请求使用：" + kind.name());
        }
    }

    private void syncRoundTransition() {
        try {
            if (minecraft != null && minecraft.level != null) {
                var game = io.wifi.starrailexpress.cca.SREGameWorldComponent.KEY.get(minecraft.level);
                boolean active = game != null
                        && game.getGameStatus() == io.wifi.starrailexpress.cca.SREGameWorldComponent.GameStatus.ACTIVE;
                if (active && !wasGameActive) {
                    // 新一局正式开局，上一局大厅使用的占位已结算或退回，重置界面标记
                    clearUsedKinds();
                }
                wasGameActive = active;
            }
        } catch (Throwable ignored) {
        }
    }

    private void actionBar(String msg) {
        if (minecraft.player != null) {
            minecraft.player.displayClientMessage(Component.literal(msg), true);
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        LobbySubscreenRenderer.background(graphics, width, height);

        int headerH = 24;
        LobbySubscreenRenderer.panel(graphics, panelX, panelY - headerH, panelW, panelH + headerH);
        LobbySubscreenRenderer.header(graphics, font, panelX, panelY - headerH, panelW, "职业卡档案", null);
        String timeStr = LocalTime.now().format(TIME_FMT);
        graphics.drawString(font, timeStr, panelX + panelW - font.width(timeStr) - 12, panelY - headerH + 10, TEXT_DIM);
        LobbySubscreenRenderer.section(graphics, font, panelX + 12, tileRowY - 20, panelW - 24, "可用通行证");

        super.render(graphics, mouseX, mouseY, partialTick);

        // 严格对齐在每张卡面正下方：上一行"已拥有N张/已使用/未拥有"，中行卡名，下行今日已用/上限
        int rowY = tileRowY + tile + 8;
        io.wifi.starrailexpress.SREConfig cfg = io.wifi.starrailexpress.SREConfig.HANDLER.instance();
        boolean limitOn = cfg != null && cfg.enableDailyCardLimit;
        var bp = minecraft.player == null ? null : ClientPlayerDataCache.backpack(minecraft.player.getUUID());
        boolean sameDay = bp != null && java.time.LocalDate.now().toString().equals(bp.dailyUsageDay);

        for (int i = 0; i < KINDS.length; i++) {
            CardKind kind = KINDS[i];
            // 列中心 = 对应顶部卡面的水平中心
            int cx = tileRowX + i * (tile + tileGap) + tile / 2;

            int count = countOf(kind);
            String status;
            int statusColor;
            if (USED_KINDS.contains(i)) {
                status = kind.type() == null ? "已选定" : "已使用";
                statusColor = STATUS_USED_COLOR;
            } else if (count > 0) {
                status = "已拥有" + count + "张";
                statusColor = TEXT_COLOR;
            } else {
                status = "未拥有";
                statusColor = TEXT_DIM;
            }
            graphics.drawCenteredString(font, status, cx, rowY, statusColor);
            // 数量下面一行：卡名
            graphics.drawCenteredString(font, kind.name(), cx, rowY + 11, TEXT_DIM);
            // 第三行：今日可用额度
            if (bp != null) {
                int used = !sameDay ? 0
                        : (kind.type() == null ? Math.max(0, bp.dailySelfSelectUses)
                                : Math.max(0, bp.dailyCardUses.getOrDefault(kind.type(), 0)));
                int cap = cfg == null ? 2 : (kind.type() == null ? cfg.dailySelfSelectCardLimit : cfg.dailyFactionCardLimit);
                String quotaText = (limitOn && cap > 0) ? ("今日 " + used + "/" + cap) : "今日不限";
                int quotaColor = (limitOn && cap > 0 && used >= cap) ? 0xFFFF6666 : LobbyUiTheme.TEXT_FAINT;
                graphics.drawCenteredString(font, quotaText, cx, rowY + 22, quotaColor);
            }
        }
        LobbySubscreenRenderer.footer(graphics, font, panelX + 8, panelY + panelH - 34, panelW - 16,
                "点击卡片使用（再次点击可取消退卡）；未生效对局自动退回且不计入今日次数");
        transition.render(graphics, width, height);
    }

    // 自绘界面已铺满整屏底色；屏蔽原版 renderBackground，避免背景模糊与泥土遮罩盖在上面发糊。
    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** 画卡面底色（彩色卡为竖向彩虹条纹） */
    private static void drawTileBackground(GuiGraphics graphics, int x, int y, int w, int h, CardKind kind) {
        if (kind.rainbow()) {
            int[] rainbow = {0xFFFF4444, 0xFFFFAA33, 0xFFFFFF55, 0xFF55DD55, 0xFF5599FF, 0xFFBB66FF};
            int stripes = rainbow.length;
            for (int i = 0; i < stripes; i++) {
                int sx = x + w * i / stripes;
                int ex = x + w * (i + 1) / stripes;
                graphics.fill(sx, y, ex, y + h, rainbow[i]);
            }
        } else {
            graphics.fill(x, y, x + w, y + h, kind.color());
        }
    }

    /** 顶部卡面按钮：已使用时卡面上显示绿色"取消"，点击取消使用 */
    private class CardTileButton extends Button {
        private final CardKind kind;
        private final int index;

        CardTileButton(int x, int y, CardKind kind, int index, OnPress action) {
            super(x, y, tile, tile, Component.literal(kind.glyph()), action, DEFAULT_NARRATION);
            this.kind = kind;
            this.index = index;
        }

        @Override
        public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            drawTileBackground(graphics, getX(), getY(), getWidth(), getHeight(), kind);
            boolean used = USED_KINDS.contains(index);
            graphics.renderOutline(getX(), getY(), getWidth(), getHeight(),
                    used ? STATUS_USED_COLOR : (isHoveredOrFocused() ? 0xFFFFFFFF : 0xFFB8C4DC));
            int cx = getX() + getWidth() / 2;
            if (used) {
                // 已使用：字上移，下方显示"取消"或"改选/退"
                graphics.drawCenteredString(font, kind.glyph(), cx, getY() + 7, kind.textColor());
                graphics.drawCenteredString(font, kind.type() == null ? "改/退" : "取消",
                        cx, getY() + getHeight() - 13, STATUS_USED_COLOR);
            } else {
                graphics.drawCenteredString(font, kind.glyph(), cx,
                        getY() + (getHeight() - font.lineHeight) / 2, kind.textColor());
            }
        }
    }
}
