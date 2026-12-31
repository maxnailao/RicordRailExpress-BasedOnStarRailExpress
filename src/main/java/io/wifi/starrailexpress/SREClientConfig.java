/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package io.wifi.starrailexpress;

import java.util.HashMap;
import java.util.LinkedHashMap;

import io.wifi.ConfigCompact.ConfigClassHandler;
import me.shedaniel.autoconfig.ConfigData;
import me.shedaniel.autoconfig.annotation.Config;
import me.shedaniel.autoconfig.annotation.ConfigEntry;
import me.shedaniel.autoconfig.annotation.ConfigEntry.Category;

/**
 * 写翻译键 at config_translations/lang/zh_cn.json
 * key为text.autoconfig.(Config.name).option.项
 * 如text.autoconfig.starrailexpress-client.option.ultraPerfMode
 */
@Config(name = "starrailexpress-client")
public class SREClientConfig implements ConfigData {

    // 存储默认配置值 - 在静态初始化块中设置
    public static ConfigClassHandler<SREClientConfig> HANDLER = new ConfigClassHandler<>(
            SREClientConfig.class);
    // 客户端专用配置 - 仅在客户端环境生效

    @ConfigEntry.Gui.Tooltip
    public boolean ultraPerfMode = false;
    @ConfigEntry.Gui.Tooltip
    public boolean enhancedChatHud = true;
    @ConfigEntry.Gui.Tooltip
    public boolean gameplayTipsEnabled = true;
    public boolean bgsoundForSpectator = false;

    /**
     * 开发端测试模式开关。
     * 只在开发环境（IDEA 启动）下显示并生效；正式导出的客户端不会注册自动进档逻辑。
     * 开启后启动游戏会自动进入单机存档 {@code aaaabakacanyuecat}。
     * 非开发环境的“客户端设置”界面会通过 ConfigClassHandler 里的 GUI provider 隐藏这一项。
     */
    @ConfigEntry.Gui.Tooltip
    public boolean devTestMode = false;
    /** 测试模式自动进入的存档 ID（对应 run/saves 下的文件夹名，也可以填世界显示名）。 */
    @ConfigEntry.Gui.Excluded
    public String devTestWorldId = "aaaabakacanyuecat";

    /**
     * 实时服务器列表（官网 /sre-api/servers）。
     * 关闭后多人游戏界面只显示本地 servers.dat。
     */
    @ConfigEntry.Gui.Tooltip
    public boolean serverDirectoryEnabled = true;

    /**
     * 高级设置：清单地址。默认指向当前官网；换域名时改这里即可，不开放到 GUI。
     */
    @ConfigEntry.Gui.Excluded
    public String serverDirectoryUrl = "https://39.96.202.48/sre-api/servers";

    @ConfigEntry.Gui.Tooltip
    @ConfigEntry.BoundedDiscrete(min = 15, max = 300)
    public int serverDirectoryPollSeconds = 30;

    @ConfigEntry.Gui.Excluded
    public HashMap<Integer, Boolean> taskStatus = new LinkedHashMap<>();

    // Skills configuration
    /**
     * Broadcaster - Broadcast message display duration in seconds
     */
    public enum StaminaStyle {
        DEFAULT,
        OLD_STYLE,
        SPLIT_STYLE,
        MINECRAFT_STYLE,
        NONE
    }

    // 样式
    @Category("style")
    public StaminaStyle staminaStyle = StaminaStyle.DEFAULT;
    @Category("style")
    public int moodTopOffset = 0;
    @Category("style")
    public int moodLeftOffset = 0;
    @Category("style")
    public float playerHudScale = 0.6f;
    @Category("style")
    public float bodyHudScale = 0.6f;

    @Category("style")
    public int minWinCenterColumns = 3;
    @Category("style")
    public int maxWinCenterColumns = 8;
    @Category("style")
    public int winCenterColumnsDiv = 3;

    @Category("style")
    public int minWinSideColumns = 1;
    @Category("style")
    public int maxWinSideColumns = 5;
    @Category("style")
    public int winSideColumnsDiv = 2;

    @Category("style")
    @ConfigEntry.Gui.Tooltip
    public boolean showInfoLinesInInventory = false; // 金币下方的信息行改为在物品栏界面中显示，不再显示在HUD上

    @Category("style")
    @ConfigEntry.Gui.Tooltip
    public boolean showInfoLinesInHud = true; // 显示在HUD上

    @Category("style")
    @ConfigEntry.Gui.Tooltip
    public boolean showDisguiseHud = true; // 伪装时在左上角信息行下方显示「当前伪装：xxx」

    @Category("style")
    @ConfigEntry.Gui.Tooltip
    public boolean useLegacyMapSelector = false; // 使用旧版地图投票界面（卡片墙）

    @Category("style")
    @ConfigEntry.Gui.Tooltip
    public boolean newspaperOpenAnimation = true; // 报纸界面打开时的自下而上入场动画

    @Category("style")
    @ConfigEntry.Gui.Tooltip
    public boolean menuAnimationsEnabled = true; // E键菜单进入/关闭动画（独立于原版"屏幕效果缩放"）

    @Category("style")
    public boolean showItemCooldownOverlayNum = false; // 物品栏物品上显示冷却数字
    @Category("style")
    public boolean showHotbarCooldown = true; // 快捷栏上方显示冷却时间
    @Category("style")
    public boolean showMainhandCooldown = true; // 主手物品冷却
    // 通用
    public int broadcasterMessageDuration = 10;
    public boolean disableTitleScreenSound = false;
    public boolean disableCustomTitleScreen = false;
    public boolean disableCustomLoadingScreen = false;
    public boolean disableScreenShake = false;
    public boolean disableWaypoints = false;
    public boolean creativeNoFog = true;
    @ConfigEntry.Gui.Tooltip
    public boolean enableMovingScenes = true;
    // VT主播随机内置皮肤（可资源包自定义，player_skins.json）
    public boolean enableRandomSkinForStreaming = false;

    public boolean disableStaminaBarSmoothing = false;

    @Category("style")
    @ConfigEntry.Gui.Tooltip
    public boolean showItemPickupHud = true; // 拾取物品时在左下角显示图标 + 名字 + 数量（同名折叠）

    @Category("style")
    @ConfigEntry.Gui.Tooltip
    public boolean statusBarIconsOnShiftOnly = true; // 状态条默认只显示 bar，按住 Shift 才补上图标

    @Category("style")
    @ConfigEntry.Gui.Tooltip
    public boolean heldItemTooltip = true; // 快捷栏上方显示手持物品名称与多行说明

    @Category("style")
    @ConfigEntry.Gui.Tooltip
    @ConfigEntry.BoundedDiscrete(min = 0, max = 400)
    public int heldItemTooltipTicks = 40; // 手持物品提示停留 tick 数，0 = 只要手持就一直显示

    @Category("style")
    @ConfigEntry.Gui.Tooltip
    @ConfigEntry.BoundedDiscrete(min = 1, max = 12)
    public int heldItemTooltipMaxLines = 4; // 手持物品提示最多显示几行

    @Category("style")
    @ConfigEntry.Gui.Tooltip
    @ConfigEntry.BoundedDiscrete(min = 1, max = 200)
    public int heldItemTooltipUpdateInterval = 4; // 手持物品提示重建间隔（tick）

    @Category("style")
    @ConfigEntry.Gui.Tooltip
    public boolean heldItemTooltipMoreLinesHint = true; // 行数不够时用「还有 N 行」占末行

    @Category("style")
    @ConfigEntry.Gui.Tooltip
    public boolean blockInteractionHint = true; // 准心右侧显示本模组可交互方块的右键提示

    public boolean enableSecurityCameraHUD = true; // 启用安全摄像头HUD显示
    @ConfigEntry.Gui.Tooltip
    public boolean enableSecurityMonitorFeed = false; // 实时小窗需要额外渲染整个世界
    public boolean welcome_voice = false;

    @ConfigEntry.Gui.Excluded
    public boolean gameDisclaimerAccepted = false; // 已阅读并同意开局免责声明，确认后不再弹出

    public boolean autoSortVotes = false;

    @ConfigEntry.Gui.Tooltip
    public boolean roleRotationAutoScroll = true; // 职业轮选界面：玩家列表自动滚动跟随当前选择玩家

    @Category("skin")
    @ConfigEntry.Gui.Tooltip
    public boolean hideAllHats = false; // 隐藏所有人的饰品（头饰与背饰）

    @Category("skin")
    @ConfigEntry.Gui.Tooltip
    public boolean showOwnHatOnly = false; // 只显示自己的饰品（头饰与背饰）

    /**
     * 饰品显示模式：隐藏 -> 只显示自己 -> 显示全部（循环切换）。
     * 底层复用 {@link #hideAllHats} 与 {@link #showOwnHatOnly} 字段以保持旧配置完全兼容。
     */
    public enum CosmeticDisplayMode {
        HIDE("隐藏"),
        SELF_ONLY("只显示自己"),
        ALL("显示全部");

        private final String label;

        CosmeticDisplayMode(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }

        public CosmeticDisplayMode next() {
            return switch (this) {
                case HIDE -> SELF_ONLY;
                case SELF_ONLY -> ALL;
                case ALL -> HIDE;
            };
        }
    }

    public CosmeticDisplayMode getCosmeticDisplayMode() {
        if (hideAllHats) {
            return CosmeticDisplayMode.HIDE;
        }
        if (showOwnHatOnly) {
            return CosmeticDisplayMode.SELF_ONLY;
        }
        return CosmeticDisplayMode.ALL;
    }

    public void setCosmeticDisplayMode(CosmeticDisplayMode mode) {
        CosmeticDisplayMode target = mode == null ? CosmeticDisplayMode.ALL : mode;
        switch (target) {
            case HIDE -> {
                this.hideAllHats = true;
                this.showOwnHatOnly = false;
            }
            case SELF_ONLY -> {
                this.hideAllHats = false;
                this.showOwnHatOnly = true;
            }
            case ALL -> {
                this.hideAllHats = false;
                this.showOwnHatOnly = false;
            }
        }
    }

    public CosmeticDisplayMode cycleCosmeticDisplayMode() {
        CosmeticDisplayMode next = getCosmeticDisplayMode().next();
        setCosmeticDisplayMode(next);
        HANDLER.save();
        return next;
    }

    public boolean isUltraPerfMode() {
        return ultraPerfMode;
    }

    /** 供 HUD/菜单等处直接判断菜单动画是否启用。 */
    public static boolean menuAnimationsEnabled() {
        SREClientConfig config = instance();
        return config == null || config.menuAnimationsEnabled;
    }

    /**
     * 重新加载配置文件
     * 服务端：只从文件读取，不修改
     * 客户端：可以通过UI修改
     */
    public void reload() {
        HANDLER.load();
    }

    /**
     * 重置配置为默认值
     * 通过精确修改配置文件内容来实现，不删除文件
     */
    public void reset() {
        HANDLER.reset();
    }

    /**
     * 接口不需要了
     */
    public void init() {
    }

    public static SREClientConfig instance() {
        return HANDLER.instance();
    }
}
