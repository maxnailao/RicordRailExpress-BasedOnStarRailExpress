package io.wifi.starrailexpress.client.gui.lobby;

import io.wifi.starrailexpress.client.gui.screen.ingame.MenuHubScreen;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import net.exmo.sre.loading.CinemaUiBridge;
import net.exmo.sre.loading.CinemaUiBridge.FrameClock;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;

/**
 * <b>全大厅子页悬浮「天文联轨」快跳抽屉与统一过场挂接器</b>。
 *
 * <p>
 * 静息时收纳为紧贴屏幕最顶缘中央的 13px 极简黄铜拉耳（零遮挡、不碰任何子页按钮或标题），
 * 鼠标掠过顶缘拉耳时以二阶弹性平滑滑出 24px 悬浮曜石黄铜联轨条：
 * <ul>
 *     <li>左侧「返回巨轮」一键回跳同一个活体 {@link MenuHubScreen}（绝不叠套娃栈）；</li>
 *     <li>中央按 4 大玩家流（备战流 / 资产流 / 动态流 / 车长流 & 控制台）直接单点横跳关联子页；</li>
 *     <li>右侧实时大厅遥测胶囊（投票/发车倒计时、未读邮件红点直达、或就地原位切换参战/暂留）。</li>
 * </ul>
 * 仅在由 {@link MenuHubScreen} 发起的大厅会话期间生效，绝不打扰局内游戏或独立打开的界面。
 * </p>
 */
@Environment(EnvType.CLIENT)
public final class LobbyQuickRailOverlay {

    private record RailItem(String id, String label) {
    }

    private record WorkflowGroup(String flowName, List<RailItem> items) {
    }

    private static final WorkflowGroup FLOW_PREP = new WorkflowGroup("备战流", List.of(
            new RailItem("role_cards", "职业卡"),
            new RailItem("role_rate_up", "概率UP"),
            new RailItem("role_introduce", "职业图鉴"),
            new RailItem("map_rotation", "地图轮换")
    ));

    private static final WorkflowGroup FLOW_VAULT = new WorkflowGroup("资产流", List.of(
            new RailItem("warehouse", "典藏仓库"),
            new RailItem("shop", "票务商城"),
            new RailItem("lottery", "午夜抽奖"),
            new RailItem("accessories", "皮肤图鉴")
    ));

    private static final WorkflowGroup FLOW_CHRONICLE = new WorkflowGroup("动态流", List.of(
            new RailItem("battle_pass", "子夜航迹"),
            new RailItem("mail", "列车邮箱"),
            new RailItem("events", "巡游活动"),
            new RailItem("announcements", "特快公告"),
            new RailItem("player_stats", "乘客战绩")
    ));

    private static final WorkflowGroup FLOW_CONDUCTOR = new WorkflowGroup("车长流", List.of(
            new RailItem("game_management", "游戏管理"),
            new RailItem("role_rotation", "职业轮换"),
            new RailItem("role_rate_up", "概率UP"),
            new RailItem("map_rotation", "地图轮换")
    ));

    private static final WorkflowGroup FLOW_CONSOLE = new WorkflowGroup("控制台", List.of(
            new RailItem("client_options", "界面选项"),
            new RailItem("role_cards", "职业卡"),
            new RailItem("warehouse", "典藏仓库"),
            new RailItem("mail", "列车邮箱")
    ));

    private static final int TAB_H = 13;
    private static final int BAR_H = 24;
    private static final int BAR_Y_OPEN = 3;

    private static final FrameClock CLOCK = new FrameClock();
    private static boolean registered;
    private static float openAnim;
    private static boolean expanded;
    private static Screen lastScreen;

    // 当帧点击热区（由 render 计算并供 allowMouseClick 精准命中）
    private static final List<HitZone> HIT_ZONES = new ArrayList<>(10);
    private static int barX0, barY0, barX1, barY1;
    private static int tabX0, tabX1;

    private record HitZone(int x0, int y0, int x1, int y1, String action, int arg) {
        boolean contains(double mx, double my) {
            return mx >= x0 && mx <= x1 && my >= y0 && my <= y1;
        }
    }

    private LobbyQuickRailOverlay() {
    }

    /** 在 {@code SREClient.onInitializeClient()} 注册一次即可自动覆盖全部大厅子页。 */
    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            if (client == null || client.player == null || client.level == null) {
                LobbyLiveSyncBus.endSession();
                return;
            }
            if (screen == null || screen instanceof MenuHubScreen) {
                return;
            }
            String entryId = LobbyLiveSyncBus.entryIdForScreen(screen);
            boolean showRail = entryId != null && LobbyLiveSyncBus.isSessionActive();
            if (showRail) {
                LobbyLiveSyncBus.onEnterSubscreen(entryId);
                if (screen != lastScreen) {
                    lastScreen = screen;
                    expanded = false;
                    openAnim = 0.0F;
                }
                ScreenEvents.afterRender(screen).register((rendered, g, mx, my, partialTick) -> {
                    if (LobbyLiveSyncBus.isSessionActive()) {
                        renderRail(client, rendered, entryId, g, mx, my);
                    }
                    HorologiumTransition.render(g, rendered.width, rendered.height);
                });
                ScreenMouseEvents.allowMouseClick(screen).register((clicked, mx, my, button) -> {
                    if (!LobbyLiveSyncBus.isSessionActive()) {
                        return true;
                    }
                    return !handleMouseClick(client, entryId, mx, my, button);
                });
            } else if (HorologiumTransition.isActive()) {
                ScreenEvents.afterRender(screen).register((rendered, g, mx, my, partialTick) ->
                        HorologiumTransition.render(g, rendered.width, rendered.height));
            }
        });
    }

    private static WorkflowGroup groupFor(String entryId, boolean isOp) {
        return switch (entryId) {
            case "role_cards", "role_rate_up", "role_introduce", "map_rotation" -> FLOW_PREP;
            case "warehouse", "shop", "lottery", "accessories" -> FLOW_VAULT;
            case "battle_pass", "mail", "events", "announcements", "player_stats" -> FLOW_CHRONICLE;
            case "game_management", "role_rotation" -> isOp ? FLOW_CONDUCTOR : FLOW_PREP;
            case "client_options" -> FLOW_CONSOLE;
            default -> FLOW_PREP;
        };
    }

    private static void renderRail(Minecraft mc, Screen screen, String entryId, GuiGraphics g, int mx, int my) {
        if (mc == null || screen.width < 320 || screen.height < 180) {
            return;
        }
        Font font = mc.font;
        float dt = CLOCK.tick();
        boolean motion = CinemaUiBridge.motionEnabled();
        SalonLiveDataSnapshot snap = LobbyLiveSyncBus.cachedSnapshot(mc);
        WorkflowGroup group = groupFor(entryId, snap.operator());

        // 计算顶部极简拉耳几何
        String tabLabel = "联轨 · " + group.flowName();
        int tabW = Math.max(88, font.width(tabLabel) + 24);
        tabX0 = (screen.width - tabW) / 2;
        tabX1 = tabX0 + tabW;

        // 判定是否展开悬浮联轨条（鼠标触达顶缘拉耳即开，移出联轨区即收回，零遮挡！）
        boolean hitTab = mx >= tabX0 - 6 && mx <= tabX1 + 6 && my >= 0 && my <= TAB_H + 4;
        boolean insideExpanded = expanded && mx >= barX0 - 8 && mx <= barX1 + 8 && my >= 0 && my <= BAR_Y_OPEN + BAR_H + 8;
        expanded = hitTab || insideExpanded;
        openAnim = motion ? SRETheme.approach(openAnim, expanded ? 1.0F : 0.0F, dt, 18.0F) : (expanded ? 1.0F : 0.0F);

        HIT_ZONES.clear();

        g.flush();
        g.pose().pushPose();
        g.pose().translate(0.0F, 0.0F, 415.0F);
        try {
            // 1. 静息拉耳（展开后平滑淡出）
            float tabAlpha = 1.0F - Mth.clamp(openAnim * 1.4F, 0.0F, 1.0F);
            if (tabAlpha > 0.04F) {
                int statusDot = statusDotColor(snap);
                int bg = SRETheme.withAlpha(0xE813101D, tabAlpha);
                int border = SRETheme.withAlpha(hitTab ? SRETheme.GILT : SRETheme.GOLD_DIM, tabAlpha);
                UiSurface.roundRect(g, tabX0, -3, tabX1, TAB_H, 4, bg);
                g.fill(tabX0 + 2, TAB_H - 1, tabX1 - 2, TAB_H, border);
                CinemaUiBridge.drawDiamond(g, tabX0 + 8, TAB_H / 2, 2, SRETheme.withAlpha(statusDot, tabAlpha));
                drawText(g, font, tabLabel, tabX0 + 14, 2, SRETheme.withAlpha(hitTab ? 0xFFFFF4CC : SRETheme.GILT, tabAlpha));
                if (snap.unreadMailCount() > 0 && !"mail".equals(entryId)) {
                    CinemaUiBridge.drawDiamond(g, tabX1 - 7, TAB_H / 2, 2, SRETheme.withAlpha(SRETheme.SIGNAL, tabAlpha));
                }
                HIT_ZONES.add(new HitZone(tabX0, 0, tabX1, TAB_H + 2, "expand", 0));
            }

            // 2. 展开态悬浮「天文联轨」条
            if (openAnim > 0.03F) {
                renderExpandedBar(g, font, screen.width, entryId, group, snap, mx, my, openAnim);
            }

            // 3. 联轨内即时反馈轻提示（例如在任意子页内点参战切换或领奖）
            String toast = LobbyLiveSyncBus.activeRailToast();
            if (!toast.isEmpty()) {
                int tw = font.width(toast) + 22;
                int tx0 = (screen.width - tw) / 2;
                int ty0 = openAnim > 0.25F ? (BAR_Y_OPEN + BAR_H + 5) : (TAB_H + 5);
                int accent = LobbyLiveSyncBus.activeRailToastColor();
                UiSurface.roundRect(g, tx0, ty0, tx0 + tw, ty0 + 16, 4, 0xEC13101D);
                UiSurface.roundBorder(g, tx0, ty0, tx0 + tw, ty0 + 16, 4, 1, SRETheme.withAlpha(accent, 0.88F));
                CinemaUiBridge.drawDiamond(g, tx0 + 7, ty0 + 8, 2, accent);
                drawText(g, font, toast, tx0 + 13, ty0 + 4, 0xFFFFF5D8);
            }
        } finally {
            g.pose().popPose();
        }
    }

    private static void renderExpandedBar(GuiGraphics g, Font font, int screenW, String currentId,
                                          WorkflowGroup group, SalonLiveDataSnapshot snap,
                                          int mx, int my, float anim) {
        // 准备所有段宽，按屏幕宽度自动适配紧凑间距
        String backLabel = "返回巨轮";
        int backW = font.width(backLabel) + 18;

        int currentIdx = -1;
        List<RailItem> items = group.items();
        int[] itemWidths = new int[items.size()];
        int itemsTotalW = 0;
        for (int i = 0; i < items.size(); i++) {
            RailItem it = items.get(i);
            if (it.id().equals(currentId)) {
                currentIdx = i;
            }
            String lbl = itemLabelWithBadge(it, snap);
            itemWidths[i] = font.width(lbl) + 14;
            itemsTotalW += itemWidths[i] + (i > 0 ? 4 : 0);
        }

        String telText = telemetryText(snap, currentId);
        int telColor = telemetryColor(snap, currentId);
        int telW = font.width(telText) + 16;

        int totalW = 8 + backW + 12 + itemsTotalW + 12 + telW + 8;
        boolean compactTel = totalW > screenW - 12;
        if (compactTel) {
            totalW = 8 + backW + 10 + itemsTotalW + 8;
        }

        int y = Math.round(Mth.lerp(anim, -BAR_H, BAR_Y_OPEN));
        barX0 = Math.max(6, (screenW - totalW) / 2);
        barY0 = y;
        barX1 = Math.min(screenW - 6, barX0 + totalW);
        barY1 = y + BAR_H;

        // 主体深曜石黄铜底座
        UiSurface.roundRect(g, barX0, barY0, barX1, barY1, 5, SRETheme.withAlpha(0xF2120F1B, anim));
        UiSurface.roundBorder(g, barX0, barY0, barX1, barY1, 5, 1, SRETheme.withAlpha(SRETheme.GOLD, 0.85F * anim));
        g.fill(barX0 + 6, barY0 + 1, barX1 - 6, barY0 + 2, SRETheme.withAlpha(0x66FCE6A8, anim));

        int curX = barX0 + 6;
        int pillY0 = barY0 + 3;
        int pillY1 = barY1 - 3;
        int textY = barY0 + (BAR_H - 8) / 2;

        // 1. 返回巨轮按钮
        boolean backHov = mx >= curX && mx <= curX + backW && my >= pillY0 && my <= pillY1;
        UiSurface.roundRect(g, curX, pillY0, curX + backW, pillY1, 4,
                SRETheme.withAlpha(backHov ? 0xEE3E2B1C : 0xCC1E1828, anim));
        UiSurface.roundBorder(g, curX, pillY0, curX + backW, pillY1, 4, 1,
                SRETheme.withAlpha(backHov ? SRETheme.GILT : SRETheme.GOLD_DIM, anim));
        CinemaUiBridge.drawDiamond(g, curX + 6, barY0 + BAR_H / 2, 2, SRETheme.withAlpha(SRETheme.GILT, anim));
        drawText(g, font, backLabel, curX + 12, textY, SRETheme.withAlpha(backHov ? 0xFFFFF8DF : SRETheme.GILT, anim));
        HIT_ZONES.add(new HitZone(curX, pillY0, curX + backW, pillY1, "hub", 0));
        curX += backW + 5;

        // 分隔菱形
        CinemaUiBridge.drawDiamond(g, curX + 2, barY0 + BAR_H / 2, 2, SRETheme.withAlpha(SRETheme.GOLD_DIM, 0.75F * anim));
        curX += 7;

        // 2. 同流子页快跳胶囊
        for (int i = 0; i < items.size(); i++) {
            RailItem it = items.get(i);
            int w = itemWidths[i];
            if (curX + w > barX1 - 6) {
                break;
            }
            boolean active = i == currentIdx;
            boolean hov = !active && mx >= curX && mx <= curX + w && my >= pillY0 && my <= pillY1;
            int pillBg = active ? 0xEE35261A : (hov ? 0xDD271F30 : 0x88161320);
            int pillRim = active ? SRETheme.GILT : (hov ? SRETheme.GOLD : SRETheme.withAlpha(SRETheme.GOLD_DIM, 0.45F));
            UiSurface.roundRect(g, curX, pillY0, curX + w, pillY1, 4, SRETheme.withAlpha(pillBg, anim));
            UiSurface.roundBorder(g, curX, pillY0, curX + w, pillY1, 4, 1, SRETheme.withAlpha(pillRim, anim));
            if (active) {
                g.fill(curX + 4, pillY1 - 2, curX + w - 4, pillY1 - 1, SRETheme.withAlpha(0xFFFFF2B8, anim));
            }
            String lbl = itemLabelWithBadge(it, snap);
            int tx = curX + (w - font.width(lbl)) / 2;
            int col = active ? 0xFFFFF6D6 : (hov ? SRETheme.GILT : SRETheme.IVORY);
            drawText(g, font, lbl, tx, textY, SRETheme.withAlpha(col, anim));

            if (!active) {
                int dir = (currentIdx >= 0 && i < currentIdx) ? -1 : 1;
                HIT_ZONES.add(new HitZone(curX, pillY0, curX + w, pillY1, "jump:" + it.id(), dir));
            }
            curX += w + 4;
        }

        // 3. 右侧实时大厅遥测交互胶囊
        if (!compactTel && curX + telW + 8 <= barX1) {
            CinemaUiBridge.drawDiamond(g, curX + 2, barY0 + BAR_H / 2, 2, SRETheme.withAlpha(SRETheme.GOLD_DIM, 0.75F * anim));
            curX += 8;
            boolean telHov = mx >= curX && mx <= curX + telW && my >= pillY0 && my <= pillY1;
            UiSurface.roundRect(g, curX, pillY0, curX + telW, pillY1, 4,
                    SRETheme.withAlpha(telHov ? 0xEE2B2232 : 0xAA171422, anim));
            UiSurface.roundBorder(g, curX, pillY0, curX + telW, pillY1, 4, 1,
                    SRETheme.withAlpha(telColor, (telHov ? 0.95F : 0.65F) * anim));
            CinemaUiBridge.drawDiamond(g, curX + 6, barY0 + BAR_H / 2, 2, SRETheme.withAlpha(telColor, anim));
            drawText(g, font, telText, curX + 11, textY, SRETheme.withAlpha(telHov ? 0xFFFFF6DC : telColor, anim));
            String telAction = (snap.unreadMailCount() > 0 && !"mail".equals(currentId)
                    && !snap.mapVotingActive() && !snap.autoStartActive()) ? "jump:mail" : "toggle_part";
            HIT_ZONES.add(new HitZone(curX, pillY0, curX + telW, pillY1, telAction, 1));
        }
    }

    private static boolean handleMouseClick(Minecraft mc, String currentId, double mx, double my, int button) {
        if (button != 0) {
            return false;
        }
        for (HitZone zone : HIT_ZONES) {
            if (!zone.contains(mx, my)) {
                continue;
            }
            String act = zone.action();
            if ("expand".equals(act)) {
                expanded = true;
                return true;
            }
            if ("hub".equals(act)) {
                LobbyLiveSyncBus.returnToHub(mc);
                return true;
            }
            if ("toggle_part".equals(act)) {
                LobbyLiveSyncBus.toggleParticipationInline(mc);
                return true;
            }
            if (act.startsWith("jump:")) {
                String targetId = act.substring(5);
                if (!targetId.equals(currentId)) {
                    LobbyLiveSyncBus.jumpToSubscreen(mc, targetId, zone.arg());
                }
                return true;
            }
        }
        // 点击落在展开条空白区也消费掉，避免误触背后子页按钮
        return expanded && openAnim > 0.35F && mx >= barX0 && mx <= barX1 && my >= barY0 && my <= barY1;
    }

    private static String itemLabelWithBadge(RailItem item, SalonLiveDataSnapshot snap) {
        if ("battle_pass".equals(item.id())) {
            int n = io.wifi.starrailexpress.battlepass.client.BattlePassClientCache.claimableCount();
            if (n > 0) return item.label() + "(" + Math.min(99, n) + ")";
        }
        if ("mail".equals(item.id()) && snap.unreadMailCount() > 0) {
            return item.label() + "(" + Math.min(99, snap.unreadMailCount()) + ")";
        }
        if ("events".equals(item.id()) && snap.activeEventCount() > 0) {
            return item.label() + "(" + snap.activeEventCount() + ")";
        }
        return item.label();
    }

    private static int statusDotColor(SalonLiveDataSnapshot snap) {
        if (snap.mapVotingActive() || (snap.autoStartActive() && snap.autoStartSeconds() <= 10)) {
            return SRETheme.AMBER;
        }
        if (snap.unreadMailCount() > 0) {
            return SRETheme.SIGNAL;
        }
        return snap.participating() ? SRETheme.GREEN : SRETheme.AMBER;
    }

    private static String telemetryText(SalonLiveDataSnapshot snap, String currentId) {
        if (snap.mapVotingActive()) {
            return "投票 " + snap.mapVotingSeconds() + "s";
        }
        if (snap.autoStartActive() && snap.readyCount() >= Math.max(1, snap.minPlayerCount())) {
            return snap.autoStartSeconds() <= 0 ? "即将发车" : ("发车 " + snap.autoStartSeconds() + "s");
        }
        if (snap.unreadMailCount() > 0 && !"mail".equals(currentId)) {
            return "未读 " + snap.unreadMailCount() + " 封";
        }
        return (snap.participating() ? "满弦 " : "卸弦 ") + snap.readyCount() + "/" + Math.max(1, snap.minPlayerCount());
    }

    private static int telemetryColor(SalonLiveDataSnapshot snap, String currentId) {
        if (snap.mapVotingActive() || (snap.autoStartActive() && snap.readyCount() >= Math.max(1, snap.minPlayerCount()))) {
            return SRETheme.AMBER;
        }
        if (snap.unreadMailCount() > 0 && !"mail".equals(currentId)) {
            return SRETheme.SIGNAL;
        }
        return snap.participating() ? SRETheme.GREEN : SRETheme.AMBER;
    }

    private static void drawText(GuiGraphics g, Font font, String text, int x, int y, int argb) {
        if (text == null || text.isEmpty() || (argb >>> 24) < 6) {
            return;
        }
        g.drawString(font, text, x, y, argb, false);
    }
}
