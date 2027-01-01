package io.wifi.starrailexpress.client.gui.screen.ingame;

import io.wifi.starrailexpress.client.data.ClientPlayerDataCache;
import io.wifi.starrailexpress.progression.ProgressionState.FactionCardType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.client.screen.SelfSelectCardScreen;
import org.agmas.noellesroles.client.screen.VintageTrainTicketTheme;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * 复古列车 · 职业卡检票档案界面（透明老式火车票风格）。
 * <p>
 * 展示五种乘车职业凭证：杀手卡 / 平民卡 / 中立卡 / 狼中卡 / 自选卡，
 * 支持使用/取消退卡、平民卡选职、自选卡两步选职、今日额度显示及 OP 上限设置。
 * </p>
 */
public class RoleCardScreen extends Screen {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final int STATUS_USED_COLOR = VintageTrainTicketTheme.STAMP_GREEN;

    /** 已使用状态：客户端记录（结合背包卡片实际扣减/退还同步校正） */
    private static final Set<Integer> USED_KINDS = new HashSet<>();
    private static final Map<Integer, Integer> EXPECTED_COUNT_AFTER_USE = new HashMap<>();
    private static net.minecraft.resources.ResourceLocation LAST_SELECTED_ROLE_ID = null;
    private static boolean wasGameActive = false;

    public static void clearUsedKinds() {
        USED_KINDS.clear();
        EXPECTED_COUNT_AFTER_USE.clear();
        LAST_SELECTED_ROLE_ID = null;
    }

    /** 供第一至三幕黄铜检票暗匣同步查询或标记某类职业卡已请求使用（0杀/1平/2中/3狼/4自选）。 */
    public static boolean isKindUsed(int index) {
        return USED_KINDS.contains(index);
    }

    /** 返回当前最先激活的职业卡下标（无则返回 -1）。 */
    public static int activeUsedKindIndex() {
        for (int i = 0; i < KINDS.length; i++) {
            if (USED_KINDS.contains(i)) {
                return i;
            }
        }
        return -1;
    }

    public static void markKindRequested(int index, int beforeCount) {
        if (index < 0 || index >= KINDS.length) {
            return;
        }
        USED_KINDS.clear();
        EXPECTED_COUNT_AFTER_USE.clear();
        USED_KINDS.add(index);
        EXPECTED_COUNT_AFTER_USE.put(index, Math.max(0, beforeCount - 1));
        if (index != 1 && index != 4) {
            LAST_SELECTED_ROLE_ID = null;
        }
    }

    public static void clearKindUsed(int index) {
        USED_KINDS.remove(index);
        EXPECTED_COUNT_AFTER_USE.remove(index);
        if (index == 1 || index == 4) {
            LAST_SELECTED_ROLE_ID = null;
        }
    }

    public static void setLastSelectedRoleId(net.minecraft.resources.ResourceLocation roleId) {
        LAST_SELECTED_ROLE_ID = roleId;
    }

    public static net.minecraft.resources.ResourceLocation getLastSelectedRoleId() {
        return LAST_SELECTED_ROLE_ID;
    }

    /** 检查对局激活切换并在开局瞬间清空上一局的已使用占位。 */
    public static void syncRoundTransitionStatic() {
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc != null && mc.level != null) {
                var game = io.wifi.starrailexpress.cca.SREGameWorldComponent.KEY.get(mc.level);
                boolean active = game != null
                        && game.getGameStatus() == io.wifi.starrailexpress.cca.SREGameWorldComponent.GameStatus.ACTIVE;
                if (active && !wasGameActive) {
                    clearUsedKinds();
                }
                wasGameActive = active;
            }
        } catch (Throwable ignored) {
        }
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
        Minecraft mc = Minecraft.getInstance();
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
            if (expected != null && current > expected) {
                USED_KINDS.remove(index);
                EXPECTED_COUNT_AFTER_USE.remove(index);
                if (index == 1 || index == 4) {
                    LAST_SELECTED_ROLE_ID = null;
                }
            }
        }
    }

    private record CardKind(String glyph, int accentColor, FactionCardType type, String name, String subtitle) {
    }

    private static final CardKind[] KINDS = {
            new CardKind("杀", 0xFF9E332B, FactionCardType.KILLER, "杀手卡", "KILLER PASS"),
            new CardKind("平", 0xFF3E7A55, FactionCardType.CIVILIAN, "平民卡", "CIVILIAN PASS"),
            new CardKind("中", 0xFFB8832C, FactionCardType.NEUTRAL, "中立卡", "NEUTRAL PASS"),
            new CardKind("狼", 0xFF7B4294, FactionCardType.NEUTRAL_FOR_KILLER, "狼中卡", "TWILIGHT PASS"),
            new CardKind("自", 0xFFC99532, null, "自选卡", "VIP MASTER"),
    };

    private final Screen parent;
    private int ticketX, ticketY, ticketW, ticketH;
    private int cardW, cardH, cardGap, rowX, rowY;
    private float openAnim = 0.0f;
    private final float[] hoverAnim = new float[KINDS.length];

    public RoleCardScreen(Screen parent) {
        super(Component.literal("复古列车 · 职业卡档案"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        super.init();
        syncRoundTransition();
        onBackpackSynced();
        openAnim = 0.0f;

        int desiredW = Math.min(Math.round(width * 0.78f), 468);
        int desiredH = Math.min(Math.round(height * 0.74f), 248);
        ticketW = Math.min(width - 36, Math.max(310, desiredW));
        ticketH = Math.min(height - 28, Math.max(196, desiredH));
        if (ticketW > width - 16) ticketW = Math.max(240, width - 16);
        if (ticketH > height - 16) ticketH = Math.max(170, height - 16);
        ticketX = (width - ticketW) / 2;
        ticketY = (height - ticketH) / 2;

        int innerW = ticketW - 36;
        cardGap = Mth.clamp(innerW / 55, 5, 10);
        cardW = Mth.clamp((innerW - cardGap * (KINDS.length - 1)) / KINDS.length, 52, 82);
        cardH = Mth.clamp(ticketH - 96, 100, 146);

        int totalRowW = KINDS.length * cardW + (KINDS.length - 1) * cardGap;
        rowX = ticketX + (ticketW - totalRowW) / 2;
        rowY = ticketY + 46 + Math.max(0, (ticketH - 86 - cardH) / 2);

        for (int i = 0; i < KINDS.length; i++) {
            final int index = i;
            addRenderableWidget(new CardTileButton(
                    rowX + i * (cardW + cardGap), rowY, cardW, cardH, KINDS[i], index,
                    b -> useCard(index)));
        }

        int btnY = ticketY + ticketH - 24;
        addRenderableWidget(new VintageTrainTicketTheme.TicketButton(
                ticketX + 14, btnY, 60, 16, Component.literal("◀ 返回"),
                b -> minecraft.setScreen(parent != null ? parent : new MenuHubScreen()),
                VintageTrainTicketTheme.ButtonStyle.BRASS));

        if (minecraft.player != null && minecraft.player.hasPermissions(2)) {
            addRenderableWidget(new VintageTrainTicketTheme.TicketButton(
                    ticketX + ticketW - 76, btnY, 62, 16, Component.literal("上限设置"),
                    b -> minecraft.setScreen(new CardLimitConfigScreen(this)),
                    VintageTrainTicketTheme.ButtonStyle.PRIMARY));
        }
    }

    private int countOf(CardKind kind) {
        if (minecraft.player == null) return 0;
        var backpack = ClientPlayerDataCache.backpack(minecraft.player.getUUID());
        if (kind.type() == null) {
            return backpack.selfSelectCards;
        }
        return backpack.cards.getOrDefault(kind.type(), 0);
    }

    private void useCard(int index) {
        CardKind kind = KINDS[index];
        Minecraft.getInstance().getSoundManager().play(
                SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 1.05f));
        if (USED_KINDS.contains(index)) {
            if (kind.type() == null) {
                minecraft.setScreen(new SelfSelectCardScreen(this));
                return;
            }
            if (minecraft.player != null && minecraft.player.connection != null) {
                minecraft.player.connection.sendCommand("sre:pass cancel " + kind.type().questKey);
                USED_KINDS.remove(index);
                EXPECTED_COUNT_AFTER_USE.remove(index);
                io.wifi.starrailexpress.client.gui.lobby.LobbyLiveSyncBus.notifyAction(
                        "role_cards", "已取消职业卡：" + kind.name(),
                        io.wifi.starrailexpress.client.ui.SRETheme.GOLD);
                actionBar("§e已取消使用：" + kind.name() + "（卡片与今日次数已退回）");
            }
            return;
        }
        if (kind.type() == null) {
            if (countOf(kind) <= 0) {
                actionBar("§c未拥有自选职业卡");
            } else {
                minecraft.setScreen(new SelfSelectCardScreen(this));
            }
            return;
        }
        if (countOf(kind) <= 0) {
            actionBar("§c未拥有" + kind.name());
            return;
        }
        if (kind.type() == FactionCardType.CIVILIAN) {
            minecraft.setScreen(SelfSelectCardScreen.forCivilianCard(this));
            return;
        }
        if (minecraft.player != null && minecraft.player.connection != null) {
            int before = countOf(kind);
            minecraft.player.connection.sendCommand("sre:pass activate " + kind.type().questKey);
            USED_KINDS.add(index);
            EXPECTED_COUNT_AFTER_USE.put(index, Math.max(0, before - 1));
            io.wifi.starrailexpress.client.gui.lobby.LobbyLiveSyncBus.notifyAction(
                    "role_cards", "已装填职业卡：" + kind.name(),
                    io.wifi.starrailexpress.client.ui.SRETheme.GREEN);
            actionBar("§a已请求使用：" + kind.name());
        }
    }

    @Override
    public void onClose() {
        if (minecraft != null && parent != null) {
            minecraft.setScreen(parent);
            return;
        }
        super.onClose();
    }

    private void syncRoundTransition() {
        try {
            if (minecraft != null && minecraft.level != null) {
                var game = io.wifi.starrailexpress.cca.SREGameWorldComponent.KEY.get(minecraft.level);
                boolean active = game != null
                        && game.getGameStatus() == io.wifi.starrailexpress.cca.SREGameWorldComponent.GameStatus.ACTIVE;
                if (active && !wasGameActive) {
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
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        float timeSec = VintageTrainTicketTheme.timeSeconds();
        openAnim = Math.min(1.0f, openAnim + 0.1f);

        // 1. 透明轻雾背景（后方世界清晰可见）
        VintageTrainTicketTheme.drawBackdrop(g, width, height, timeSec);

        int enterY = Math.round((1.0f - VintageTrainTicketTheme.easeOutCubic(openAnim)) * 8.0f);
        g.pose().pushPose();
        g.pose().translate(0, enterY, 0);

        // 2. 复古火车票主面板（黄铜双轨、护角、齿孔、菱形灯、水印邮戳）
        VintageTrainTicketTheme.drawTicketPanel(g, font, ticketX, ticketY, ticketW, ticketH, timeSec, true);

        // 3. 顶部票头
        int hx = ticketX + 16;
        int hy = ticketY + 13;
        float pulse = 0.7f + 0.3f * Mth.sin(timeSec * 3.0f);
        VintageTrainTicketTheme.drawDiamondLamp(g, hx + 4, hy + 5, 3, VintageTrainTicketTheme.LAMP_AMBER, pulse);
        g.drawString(font, "职业卡检票档案", hx + 12, hy + 1, VintageTrainTicketTheme.INK_DARK, false);
        int subX = hx + 12 + font.width("职业卡检票档案") + 8;

        String timeStr = LocalTime.now().format(TIME_FMT);
        int clockW = font.width(timeStr) + 10;
        int clockX = ticketX + ticketW - 16 - clockW;
        g.fill(clockX, hy - 1, clockX + clockW, hy + 11, VintageTrainTicketTheme.PAPER_INNER);
        VintageTrainTicketTheme.drawOutline(g, clockX, hy - 1, clockW, 12, VintageTrainTicketTheme.BRASS_MAIN);
        g.drawString(font, timeStr, clockX + 5, hy + 1, VintageTrainTicketTheme.INK_BODY, false);

        if (subX + font.width("EXPRESS PASS") + 6 < clockX) {
            g.drawString(font, "EXPRESS PASS", subX, hy + 1, VintageTrainTicketTheme.INK_FAINT, false);
        }

        VintageTrainTicketTheme.drawPerforatedDividerHorizontal(g, ticketX + 12, ticketY + 30, ticketW - 24);

        // 4. 中央票夹凹槽与小标题
        int wellX = ticketX + 12;
        int wellY = ticketY + 34;
        int wellW = ticketW - 24;
        int wellH = ticketH - 68;
        VintageTrainTicketTheme.drawInsetWell(g, wellX, wellY, wellW, wellH);

        g.drawString(font, "✦ 乘车通行证（点击卡面检票使用，再次点击可取消退卡）",
                wellX + 6, wellY + 4, VintageTrainTicketTheme.INK_MUTED, false);

        // 5. 底部分割线与提示
        VintageTrainTicketTheme.drawPerforatedDividerHorizontal(g, ticketX + 12, ticketY + ticketH - 30, ticketW - 24);
        String footNote = "未生效对局自动退回且不计今日次数";
        int footW = font.width(footNote);
        if (ticketW > footW + 170) {
            g.drawCenteredString(font, footNote, ticketX + ticketW / 2, ticketY + ticketH - 20,
                    VintageTrainTicketTheme.INK_MUTED);
        }

        g.pose().popPose();

        // 6. 五张职业卡按钮 + 返回/上限按钮
        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** 复古火车票风格的职业卡大卡面按钮 */
    private class CardTileButton extends Button {
        private final CardKind kind;
        private final int index;

        CardTileButton(int x, int y, int w, int h, CardKind kind, int index, OnPress action) {
            super(x, y, w, h, Component.literal(kind.name()), action, DEFAULT_NARRATION);
            this.kind = kind;
            this.index = index;
        }

        @Override
        public void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            float timeSec = VintageTrainTicketTheme.timeSeconds();
            boolean used = USED_KINDS.contains(index);
            int count = countOf(kind);
            boolean hovered = isHoveredOrFocused();

            hoverAnim[index] += ((hovered ? 1.0f : 0.0f) - hoverAnim[index]) * 0.25f;
            float hp = hoverAnim[index];
            int lift = Math.round(hp * 2.0f);

            int x = getX();
            int y = getY();
            int w = getWidth();
            int h = getHeight();

            VintageTrainTicketTheme.drawTicketCard(g, x, y, w, h, kind.accentColor(), true, used, hovered, hp);

            int dy = y - lift;
            int cx = x + w / 2;

            // 上半区：暖暗木框大图展示专属职业卡贴图
            int stagePad = 5;
            int stageW = w - stagePad * 2;
            int stageH = Math.max(36, h - 52);
            int stageX = x + stagePad;
            int stageY = dy + 6;
            VintageTrainTicketTheme.drawStageFrame(g, stageX, stageY, stageW, stageH, timeSec);

            String key = kind.type() == null ? "selfselect" : kind.type().questKey;
            var tex = VintageTrainTicketTheme.getFactionCardTexture(key);
            int artSize = Math.min(Math.min(stageW, stageH) - 6, 44);
            int floatY = hovered ? Math.round(Mth.sin(timeSec * 4.0f) * 1.5f) : 0;
            VintageTrainTicketTheme.drawCardTexture(g, tex,
                    cx - artSize / 2, stageY + (stageH - artSize) / 2 + floatY, artSize);

            // 若已使用：盖上绿色复古检票邮戳
            if (used) {
                VintageTrainTicketTheme.drawPostmark(g, font, cx, stageY + stageH / 2, 16,
                        "已检票", "PASS", VintageTrainTicketTheme.withAlpha(STATUS_USED_COLOR, 220), 1.0f);
            }

            // 下半区：卡名、持有状态、今日额度
            int textY = stageY + stageH + 4;
            g.drawCenteredString(font, VintageTrainTicketTheme.clampText(font, kind.name(), w - 6),
                    cx, textY, VintageTrainTicketTheme.INK_DARK);

            io.wifi.starrailexpress.SREConfig cfg = io.wifi.starrailexpress.SREConfig.HANDLER.instance();
            int maxHold = cfg == null ? io.wifi.starrailexpress.backpack.BackpackState.MAX_CARDS_PER_TYPE
                    : Math.max(0, cfg.maxCardsPerType);

            String status;
            int statusCol;
            if (used) {
                status = kind.type() == null ? "● 已选·改/退" : "● 已用·取消";
                statusCol = STATUS_USED_COLOR;
            } else if (count > 0) {
                status = maxHold > 0 ? ("拥有 " + count + "/" + maxHold) : ("拥有 " + count + " 张");
                statusCol = kind.accentColor();
            } else {
                status = maxHold > 0 ? ("未拥有 0/" + maxHold) : "未拥有";
                statusCol = VintageTrainTicketTheme.INK_FAINT;
            }
            g.drawCenteredString(font, VintageTrainTicketTheme.clampText(font, status, w - 4),
                    cx, textY + 11, statusCol);

            // 今日使用额度（优先采用管理员设置的个人独立上限）
            var bp = minecraft.player == null ? null : ClientPlayerDataCache.backpack(minecraft.player.getUUID());
            if (bp != null) {
                boolean sameDay = java.time.LocalDate.now().toString().equals(bp.dailyUsageDay);
                int usedToday = !sameDay ? 0
                        : (kind.type() == null ? Math.max(0, bp.dailySelfSelectUses)
                                : Math.max(0, bp.dailyCardUses.getOrDefault(kind.type(), 0)));
                int effCap = kind.type() == null
                        ? io.wifi.starrailexpress.backpack.DailyCardUsage.getEffectiveSelfSelectLimit(bp)
                        : io.wifi.starrailexpress.backpack.DailyCardUsage.getEffectiveFactionLimit(bp, kind.type());
                String quotaText = effCap < 0 ? "今日不限"
                        : (effCap == 0 ? "今日禁用" : ("今日 " + usedToday + "/" + effCap));
                int quotaCol = (effCap >= 0 && usedToday >= effCap)
                        ? VintageTrainTicketTheme.STAMP_CRIMSON
                        : VintageTrainTicketTheme.INK_MUTED;
                g.drawCenteredString(font, VintageTrainTicketTheme.clampText(font, quotaText, w - 4),
                        cx, textY + 22, quotaCol);
            }
        }
    }
}
