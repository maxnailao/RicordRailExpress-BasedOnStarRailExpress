package io.wifi.starrailexpress.client.gui.lobby;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

import java.util.List;

/**
 * <b>大厅「无限行星齿轮环」声明式菜单注册表</b>。
 *
 * <p>
 * 为后续新增按钮与新分类提供零布局改动的拓展能力：
 * <ul>
 *     <li>向任意 {@link GearGroupSpec} 追加一条 {@link MenuGearSpec}，当条目超过单屏 6 颗时，
 *     右侧行星齿轨将自动激活链轮滚轮/拖拽滚动与弧形进度齿条，绝不重叠；</li>
 *     <li>新增分类档位时，只需在 {@link #GROUPS} 中追加一组 {@link GearGroupSpec}，
 *     顶部机械变速滑槽将自动按组数均匀排布档位；</li>
 *     <li>通过 {@link GearWidgetKind} 选择内置机械模板（标准齿轮、拨闸开关、跳字红/金标、旗帜/火漆、物理销钉锁死），
 *     无需重复编写独立渲染代码。</li>
 * </ul>
 * </p>
 */
@Environment(EnvType.CLIENT)
public final class LobbyMenuRegistry {

    /** 行星功能齿轮金属材质（决定 Skija 3× 齿环贴图与齿数传动比）。 */
    public enum GearMetal {
        BRASS(20),
        ROSE_GOLD(18),
        BLUED_STEEL(16);

        public final int teeth;

        GearMetal(int teeth) {
            this.teeth = teeth;
        }
    }

    /** 即插即用机械齿轮模板，决定轴心盖内嵌的专属机械微件。 */
    public enum GearWidgetKind {
        STANDARD,
        TOGGLE_TIPS,
        MAIL_BADGE,
        EVENT_BADGE,
        RATE_UP_FLAG,
        ROLE_CARD_SEAL,
        PARTICIPATION_STATE,
        ADMIN_LOCKED
    }

    /** 单颗行星功能齿轮注册项。 */
    public record MenuGearSpec(
            String id,
            String shortTitle,
            String fullTitle,
            GearMetal metal,
            GearWidgetKind widgetKind
    ) {
    }

    /** 一个机械变速档位分组（支持任意数量按钮，超过 6 颗自动启用链轮滚动）。 */
    public record GearGroupSpec(
            String roman,
            String shortLabel,
            String headline,
            String subtitle,
            List<MenuGearSpec> items
    ) {
    }

    private static final List<GearGroupSpec> GROUPS = List.of(
            new GearGroupSpec("I", "旅途", "I  ·  旅途核心", "VOYAGE ORRERY", List.of(
                    new MenuGearSpec("role_cards", "职业卡", "职业卡", GearMetal.BRASS, GearWidgetKind.ROLE_CARD_SEAL),
                    new MenuGearSpec("warehouse", "仓库", "典藏仓库", GearMetal.ROSE_GOLD, GearWidgetKind.STANDARD),
                    new MenuGearSpec("shop", "商城", "票务商城", GearMetal.BRASS, GearWidgetKind.STANDARD),
                    new MenuGearSpec("lottery", "抽奖", "午夜抽奖", GearMetal.ROSE_GOLD, GearWidgetKind.STANDARD),
                    new MenuGearSpec("accessories", "皮肤", "皮肤图鉴", GearMetal.BLUED_STEEL, GearWidgetKind.STANDARD),
                    new MenuGearSpec("role_rate_up", "概率UP", "概率 UP", GearMetal.BRASS, GearWidgetKind.RATE_UP_FLAG)
            )),
            new GearGroupSpec("II", "邮电", "II  ·  邮电与图鉴", "DISPATCH & ATLAS", List.of(
                    new MenuGearSpec("mail", "邮箱", "列车邮箱", GearMetal.ROSE_GOLD, GearWidgetKind.MAIL_BADGE),
                    new MenuGearSpec("events", "活动", "巡游活动", GearMetal.BRASS, GearWidgetKind.EVENT_BADGE),
                    new MenuGearSpec("announcements", "公告", "特快公告", GearMetal.BRASS, GearWidgetKind.STANDARD),
                    new MenuGearSpec("role_introduce", "图鉴", "职业图鉴", GearMetal.BLUED_STEEL, GearWidgetKind.STANDARD),
                    new MenuGearSpec("map_rotation", "地图", "地图轮换", GearMetal.BLUED_STEEL, GearWidgetKind.STANDARD)
            )),
            new GearGroupSpec("III", "档案", "III  ·  档案与偏好", "DOSSIER & PREFS", List.of(
                    new MenuGearSpec("player_stats", "战绩", "战绩统计", GearMetal.BLUED_STEEL, GearWidgetKind.STANDARD),
                    new MenuGearSpec("yuren_tutorial", "教程", "鱼仁の教程！", GearMetal.ROSE_GOLD, GearWidgetKind.STANDARD),
                    new MenuGearSpec("client_options", "选项", "客户端选项", GearMetal.BRASS, GearWidgetKind.STANDARD),
                    new MenuGearSpec("gameplay_tips", "提示", "游戏提示", GearMetal.BRASS, GearWidgetKind.TOGGLE_TIPS)
            )),
            new GearGroupSpec("IV", "调度", "IV  ·  列车长专线", "CONDUCTOR DECK", List.of(
                    new MenuGearSpec("game_management", "管理", "游戏管理", GearMetal.ROSE_GOLD, GearWidgetKind.ADMIN_LOCKED),
                    new MenuGearSpec("role_rotation", "轮换", "职业轮换管理", GearMetal.BLUED_STEEL, GearWidgetKind.ADMIN_LOCKED),
                    new MenuGearSpec("participation", "参战", "参加 / 退出本局", GearMetal.BRASS, GearWidgetKind.PARTICIPATION_STATE),
                    new MenuGearSpec("disconnect", "离开", "离开大厅", GearMetal.ROSE_GOLD, GearWidgetKind.STANDARD)
            ))
    );

    private LobbyMenuRegistry() {
    }

    public static List<GearGroupSpec> groups() {
        return GROUPS;
    }

    public static int groupCount() {
        return GROUPS.size();
    }

    public static GearGroupSpec group(int index) {
        int clamped = Math.max(0, Math.min(GROUPS.size() - 1, index));
        return GROUPS.get(clamped);
    }
}
