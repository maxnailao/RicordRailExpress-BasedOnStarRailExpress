package io.wifi.starrailexpress.client.gui.lobby;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

import java.util.List;

/**
 * <b>大厅「午夜天文深井巨轮」零页签无限拓展菜单注册表</b>。
 *
 * <p>
 * 采用「左弧 4 枚高频主铭翼 + 右弧 2 列无限滚动铭砖矩阵」声明式架构：
 * <ul>
 *     <li>{@link #PRIMARY_ENTRIES}：紧贴巨轮左弧的 4 枚头等高频主入口，按 {@code E} 后零翻页秒点；</li>
 *     <li>{@link #SECONDARY_ENTRIES}：紧贴巨轮右弧的 2 列弧形精密铭砖矩阵，后续任意新增按钮
 *     只需在此列表追加一行 {@link MenuEntrySpec}，右弧矩阵即自动顺巨轮弧线无限向下滚动拓展并联动深井齿轮，
 *     <b>零布局修改、零重算坐标</b>；</li>
 *     <li>每个入口自带 {@link EntryWidgetKind} 机械微件模板，供右弧铭砖与中央巨轮 4 点活体子盘联动显化。</li>
 * </ul>
 * </p>
 */
@Environment(EnvType.CLIENT)
public final class LobbyMenuRegistry {

    /** 入口金属配色倾向（决定边框高光与 4 点活体子盘光韵）。 */
    public enum MetalTone {
        BRASS,
        ROSE_GOLD,
        BLUED_STEEL
    }

    /** 即插即用机械微件模板（同时作用于铭牌角标与中央 4 点悬停活体子盘）。 */
    public enum EntryWidgetKind {
        STANDARD,
        PASS_BADGE,
        ROLE_CARD_SEAL,
        RATE_UP_FLAG,
        MAIL_BADGE,
        EVENT_BADGE,
        TOGGLE_TIPS,
        PARTICIPATION_STATE,
        ADMIN_LOCKED
    }

    /** 单条大厅菜单入口注册项。 */
    public record MenuEntrySpec(
            String id,
            String code,
            String title,
            String englishTag,
            MetalTone tone,
            EntryWidgetKind widgetKind
    ) {
    }

    /** 左弧 4 枚头等高频主铭翼（默认 0 翻页直达）。 */
    private static final List<MenuEntrySpec> PRIMARY_ENTRIES = List.of(
            new MenuEntrySpec("role_cards", "01", "职业卡", "ROLE PASS", MetalTone.BRASS, EntryWidgetKind.ROLE_CARD_SEAL),
            new MenuEntrySpec("warehouse", "02", "典藏仓库", "ARCHIVE VAULT", MetalTone.ROSE_GOLD, EntryWidgetKind.STANDARD),
            new MenuEntrySpec("shop", "03", "票务商城", "TICKET EMPORIUM", MetalTone.BRASS, EntryWidgetKind.STANDARD),
            new MenuEntrySpec("lottery", "04", "午夜抽奖", "MIDNIGHT WHEEL", MetalTone.ROSE_GOLD, EntryWidgetKind.STANDARD)
    );

    /**
     * 右弧 2 列弧形无限滚动铭砖矩阵。
     * <p>后续新增按钮只需直接在此追加 {@link MenuEntrySpec}，滚轮自动顺巨轮弧线延展，无需任何布局改动。</p>
     */
    private static final List<MenuEntrySpec> SECONDARY_ENTRIES = List.of(
            new MenuEntrySpec("battle_pass", "05", "子夜航迹", "MIDNIGHT MERIDIAN", MetalTone.BRASS, EntryWidgetKind.PASS_BADGE),
            new MenuEntrySpec("role_rate_up", "06", "概率 UP", "RATE UP", MetalTone.BRASS, EntryWidgetKind.RATE_UP_FLAG),
            new MenuEntrySpec("mail", "07", "列车邮箱", "MAILBOX", MetalTone.ROSE_GOLD, EntryWidgetKind.MAIL_BADGE),
            new MenuEntrySpec("events", "08", "巡游活动", "EVENTS", MetalTone.BRASS, EntryWidgetKind.EVENT_BADGE),
            new MenuEntrySpec("announcements", "09", "特快公告", "BULLETIN", MetalTone.BRASS, EntryWidgetKind.STANDARD),
            new MenuEntrySpec("accessories", "10", "皮肤图鉴", "SKINS", MetalTone.BLUED_STEEL, EntryWidgetKind.STANDARD),
            new MenuEntrySpec("role_introduce", "11", "职业图鉴", "CODEX", MetalTone.BLUED_STEEL, EntryWidgetKind.STANDARD),
            new MenuEntrySpec("map_rotation", "12", "地图轮换", "ROUTES", MetalTone.BLUED_STEEL, EntryWidgetKind.STANDARD),
            new MenuEntrySpec("client_options", "13", "界面选项", "OPTIONS", MetalTone.BRASS, EntryWidgetKind.STANDARD),
            new MenuEntrySpec("gameplay_tips", "14", "游戏提示", "TIPS SWITCH", MetalTone.BRASS, EntryWidgetKind.TOGGLE_TIPS),
            new MenuEntrySpec("game_management", "15", "游戏管理", "CONDUCTOR", MetalTone.ROSE_GOLD, EntryWidgetKind.ADMIN_LOCKED),
            new MenuEntrySpec("role_rotation", "16", "职业轮换", "ROSTER", MetalTone.BLUED_STEEL, EntryWidgetKind.ADMIN_LOCKED),
            new MenuEntrySpec("participation", "17", "参战队列", "BOARDING", MetalTone.BRASS, EntryWidgetKind.PARTICIPATION_STATE),
            new MenuEntrySpec("chronicle", "18", "启示录编年史", "CHRONICLE", MetalTone.BRASS, EntryWidgetKind.STANDARD)
    );

    private LobbyMenuRegistry() {
    }

    public static List<MenuEntrySpec> primaryEntries() {
        return PRIMARY_ENTRIES;
    }

    public static List<MenuEntrySpec> secondaryEntries() {
        return SECONDARY_ENTRIES;
    }
}
