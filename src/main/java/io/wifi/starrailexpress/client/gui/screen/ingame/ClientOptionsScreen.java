package io.wifi.starrailexpress.client.gui.screen.ingame;

import org.agmas.noellesroles.game.roles.neutral.chara.client.CharaClientConfig;
import org.agmas.noellesroles.game.roles.neutral.chara.client.CharaUiMeta;
import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.client.gui.lobby.LobbyLiveSyncBus;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import net.exmo.sre.loading.CinemaUiBridge;
import net.exmo.sre.loading.CinemaUiBridge.FrameClock;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * <b>列车客户端配置台（月夜曜石黄铜原生界面）</b>。
 *
 * <p>
 * 彻底取代易崩溃且风格割裂的 Cloth Config 弹窗，采用与《午夜天文深井巨轮》同源的曜石黄铜工艺，
 * 按 4 个直白分类呈现所有高频客户端设置（实体黄铜拨动开关、可拖拽/点击的步进数值轨与枚举切换器），
 * 所有改动实时落盘并即时生效，底部保留安全模式完整配置与恢复默认入口。
 * </p>
 */
@Environment(EnvType.CLIENT)
public final class ClientOptionsScreen extends Screen {

    private static final String[] CATEGORY_NAMES = {
            "I · 画面与演出",
            "II · 提示与 HUD",
            "III · 外观与声音",
            "IV · 票选与性能"
    };

    private enum RowKind { TOGGLE, INT_STEPPER, ENUM_CYCLE }

    private static final class OptionRow {
        final String title;
        final String desc;
        final RowKind kind;
        final Supplier<Boolean> boolGet;
        final Consumer<Boolean> boolSet;
        final Supplier<Integer> intGet;
        final Consumer<Integer> intSet;
        final int min;
        final int max;
        final int step;
        final String unit;
        final Supplier<String> enumLabel;
        final Runnable enumNext;
        float knobAnim;
        float hoverAnim;

        static OptionRow toggle(String title, String desc, Supplier<Boolean> get, Consumer<Boolean> set) {
            return new OptionRow(title, desc, RowKind.TOGGLE, get, set, null, null, 0, 1, 1, "", null, null);
        }

        static OptionRow stepper(String title, String desc, Supplier<Integer> get, Consumer<Integer> set,
                                 int min, int max, int step, String unit) {
            return new OptionRow(title, desc, RowKind.INT_STEPPER, null, null, get, set, min, max, step, unit, null, null);
        }

        static OptionRow cycle(String title, String desc, Supplier<String> label, Runnable next) {
            return new OptionRow(title, desc, RowKind.ENUM_CYCLE, null, null, null, null, 0, 1, 1, "", label, next);
        }

        private OptionRow(String title, String desc, RowKind kind,
                          Supplier<Boolean> boolGet, Consumer<Boolean> boolSet,
                          Supplier<Integer> intGet, Consumer<Integer> intSet,
                          int min, int max, int step, String unit,
                          Supplier<String> enumLabel, Runnable enumNext) {
            this.title = title;
            this.desc = desc;
            this.kind = kind;
            this.boolGet = boolGet;
            this.boolSet = boolSet;
            this.intGet = intGet;
            this.intSet = intSet;
            this.min = min;
            this.max = max;
            this.step = Math.max(1, step);
            this.unit = unit == null ? "" : unit;
            this.enumLabel = enumLabel;
            this.enumNext = enumNext;
            this.knobAnim = (kind == RowKind.TOGGLE && Boolean.TRUE.equals(boolGet.get())) ? 1.0F : 0.0F;
        }
    }

    @Nullable
    private final Screen parent;
    private final FrameClock clock = new FrameClock();
    private final List<List<OptionRow>> categories = new ArrayList<>();

    private int activeCat;
    private float scrollY;
    private float scrollTarget;
    private int draggingStepperRow = -1;
    private long openedAtMs;
    private float introAlpha;

    // 布局几何
    private int panelX, panelY, panelW, panelH;
    private int navX, navY, navW;
    private int listX, listY, listW, listH;
    private int rowH = 44;
    private int rowGap = 7;

    // 悬停状态
    private int hoveredCat = -1;
    private int hoveredRow = -1;
    private boolean hoveredBack;
    private boolean hoveredReset;
    private boolean hoveredAdvanced;
    private String statusFlash = "";
    private long statusFlashUntilMs;

    public ClientOptionsScreen(@Nullable Screen parent) {
        super(Component.literal("列车客户端配置台"));
        this.parent = parent;
        rebuildCategories();
    }

    private void rebuildCategories() {
        categories.clear();
        SREClientConfig cfg = SREClientConfig.instance();
        if (cfg == null) {
            for (int i = 0; i < CATEGORY_NAMES.length; i++) {
                categories.add(List.of());
            }
            return;
        }

        // I · 画面与演出
        List<OptionRow> visuals = new ArrayList<>();
        visuals.add(OptionRow.cycle("Chara 演出强度", "柔和降低滤镜与反色闪击，竞技关闭局外彩蛋与终局滤镜",
                CharaClientConfig::label, () -> {
                    if (!CharaUiMeta.onOptionsIntensityClick()) CharaClientConfig.cycle();
                }));
        visuals.add(OptionRow.toggle("极速性能模式", "关闭高耗光晕并简化透视细分，核显或光影环境下显著提帧",
                () -> cfg.ultraPerfMode, v -> cfg.ultraPerfMode = v));
        visuals.add(OptionRow.toggle("主菜单开合与推镜动画", "开启 E 键天文深井巨轮的倾角展翼与进子页穿屏推镜",
                () -> cfg.menuAnimationsEnabled, v -> cfg.menuAnimationsEnabled = v));
        visuals.add(OptionRow.toggle("启用动态列车场景", "允许大厅与发车舞台的动态粒子与场景流动效果",
                () -> cfg.enableMovingScenes, v -> cfg.enableMovingScenes = v));
        visuals.add(OptionRow.toggle("报纸自下而上入场动画", "查看午夜晚报与结算简报时播放平滑升起动画",
                () -> cfg.newspaperOpenAnimation, v -> cfg.newspaperOpenAnimation = v));
        visuals.add(OptionRow.toggle("禁用屏幕震动", "关闭击杀、撞击与机械动作引起的微幅镜头震颤",
                () -> cfg.disableScreenShake, v -> cfg.disableScreenShake = v));
        visuals.add(OptionRow.toggle("使用旧版地图投票界面", "关闭新版车票牌桌与命运转盘，切回传统地图卡片墙",
                () -> cfg.useLegacyMapSelector, v -> cfg.useLegacyMapSelector = v));
        visuals.add(OptionRow.toggle("禁用自定义标题屏", "切回原版 Minecraft 主标题页面（重启或返回标题生效）",
                () -> cfg.disableCustomTitleScreen, v -> cfg.disableCustomTitleScreen = v));
        visuals.add(OptionRow.toggle("禁用自定义加载遮罩", "启动与重载资源时使用原版红色加载进度条",
                () -> cfg.disableCustomLoadingScreen, v -> cfg.disableCustomLoadingScreen = v));
        categories.add(visuals);

        // II · 提示与 HUD
        List<OptionRow> hud = new ArrayList<>();
        hud.add(OptionRow.toggle("局内游戏操作提示", "在游戏过程中展示职业与场景快捷提示",
                () -> cfg.gameplayTipsEnabled, v -> cfg.gameplayTipsEnabled = v));
        hud.add(OptionRow.cycle("耐力条视觉样式", "切换局内奔跑耐力条的外观风格",
                () -> staminaStyleLabel(cfg.staminaStyle),
                () -> {
                    SREClientConfig.StaminaStyle[] all = SREClientConfig.StaminaStyle.values();
                    cfg.staminaStyle = all[(cfg.staminaStyle.ordinal() + 1) % all.length];
                }));
        hud.add(OptionRow.toggle("快捷栏手持物品说明", "切出特殊道具时在快捷栏上方展示名称与多行说明",
                () -> cfg.heldItemTooltip, v -> cfg.heldItemTooltip = v));
        hud.add(OptionRow.stepper("手持说明停留时长", "0 表示只要手持就常驻显示（单位：tick，20 tick = 1 秒）",
                () -> cfg.heldItemTooltipTicks, v -> cfg.heldItemTooltipTicks = v, 0, 400, 10, "t"));
        hud.add(OptionRow.stepper("手持说明最多显示行数", "超出部分按末行提示折叠",
                () -> cfg.heldItemTooltipMaxLines, v -> cfg.heldItemTooltipMaxLines = v, 1, 12, 1, "行"));
        hud.add(OptionRow.toggle("准心方块交互提示", "看向模组可交互方块时在准心旁显示右键操作提示",
                () -> cfg.blockInteractionHint, v -> cfg.blockInteractionHint = v));
        hud.add(OptionRow.toggle("左下角物品拾取提示", "拾取道具时弹出简洁名称与数量提示条",
                () -> cfg.showItemPickupHud, v -> cfg.showItemPickupHud = v));
        hud.add(OptionRow.toggle("HUD 显示金币下方信息行", "在主界面状态栏下方展示附加信息行",
                () -> cfg.showInfoLinesInHud, v -> cfg.showInfoLinesInHud = v));
        hud.add(OptionRow.toggle("物品栏内显示信息行", "打开背包时在界面内展示金币下方信息行",
                () -> cfg.showInfoLinesInInventory, v -> cfg.showInfoLinesInInventory = v));
        hud.add(OptionRow.toggle("伪装身份状态提示", "处于伪装状态时在左上角标明当前伪装对象",
                () -> cfg.showDisguiseHud, v -> cfg.showDisguiseHud = v));
        hud.add(OptionRow.toggle("启用安全摄像头 HUD", "查看监控时叠加车站监控边框与状态信息",
                () -> cfg.enableSecurityCameraHUD, v -> cfg.enableSecurityCameraHUD = v));
        String feedKey = "text.autoconfig.starrailexpress-client.option.enableSecurityMonitorFeed";
        hud.add(OptionRow.toggle(Component.translatable(feedKey).getString(),
                Component.translatable(feedKey + ".@Tooltip").getString(),
                () -> cfg.enableSecurityMonitorFeed, v -> cfg.enableSecurityMonitorFeed = v));
        hud.add(OptionRow.toggle("增强聊天栏渲染", "优化局内多频道聊天消息的层次与可读性",
                () -> cfg.enhancedChatHud, v -> cfg.enhancedChatHud = v));
        hud.add(OptionRow.toggle("快捷栏上方显示冷却时间", "在物品槽上方以文字/进度提示技能或武器冷却",
                () -> cfg.showHotbarCooldown, v -> cfg.showHotbarCooldown = v));
        hud.add(OptionRow.toggle("主手物品冷却显示", "单独显示当前主手装备的冷却状态",
                () -> cfg.showMainhandCooldown, v -> cfg.showMainhandCooldown = v));
        hud.add(OptionRow.toggle("状态条仅按 Shift 显示图标", "平时保持简洁进度条，按住 Shift 展开完整图标",
                () -> cfg.statusBarIconsOnShiftOnly, v -> cfg.statusBarIconsOnShiftOnly = v));
        categories.add(hud);

        // III · 外观与声音
        List<OptionRow> look = new ArrayList<>();
        look.add(OptionRow.toggle("隐藏所有人的帽子", "关闭大厅与局内全部玩家的头饰渲染",
                () -> cfg.hideAllHats, v -> cfg.hideAllHats = v));
        look.add(OptionRow.toggle("只显示自己的帽子", "保留自身头饰，隐藏其他玩家帽子以减少视觉干扰",
                () -> cfg.showOwnHatOnly, v -> cfg.showOwnHatOnly = v));
        look.add(OptionRow.toggle("主播随机内置皮肤", "开启后启用资源包配置的随机皮肤替换模式",
                () -> cfg.enableRandomSkinForStreaming, v -> cfg.enableRandomSkinForStreaming = v));
        look.add(OptionRow.toggle("禁用主标题背景音乐", "在标题界面保持静音，不再播放列车环境音",
                () -> cfg.disableTitleScreenSound, v -> cfg.disableTitleScreenSound = v));
        look.add(OptionRow.toggle("旁观视角背景音效", "死亡旁观期间保留环境背景声音",
                () -> cfg.bgsoundForSpectator, v -> cfg.bgsoundForSpectator = v));
        look.add(OptionRow.toggle("开局欢迎语音", "进入新对局时播放语音播报",
                () -> cfg.welcome_voice, v -> cfg.welcome_voice = v));
        categories.add(look);

        // IV · 票选与性能
        List<OptionRow> net = new ArrayList<>();
        net.add(OptionRow.toggle("职业轮选自动跟随滚动", "轮选界面自动滚动聚焦当前正在选职的玩家",
                () -> cfg.roleRotationAutoScroll, v -> cfg.roleRotationAutoScroll = v));
        net.add(OptionRow.toggle("投票选项自动排序", "按得票高低实时排列会议与模式投票选项",
                () -> cfg.autoSortVotes, v -> cfg.autoSortVotes = v));
        net.add(OptionRow.toggle("启用实时服务器列表", "在多人游戏页拉取官方在线服务器清单",
                () -> cfg.serverDirectoryEnabled, v -> cfg.serverDirectoryEnabled = v));
        net.add(OptionRow.stepper("服务器列表刷新间隔", "实时服务器清单自动轮询间隔秒数",
                () -> cfg.serverDirectoryPollSeconds, v -> cfg.serverDirectoryPollSeconds = v, 15, 300, 15, "s"));
        net.add(OptionRow.toggle("禁用场内路标指引", "隐藏场景中辅助定位的 3D 路径标记",
                () -> cfg.disableWaypoints, v -> cfg.disableWaypoints = v));
        net.add(OptionRow.toggle("创造模式去除迷雾", "地图编辑与创造巡游时关闭远景迷雾",
                () -> cfg.creativeNoFog, v -> cfg.creativeNoFog = v));
        net.add(OptionRow.toggle("关闭耐力条平滑插值", "以即时数值直刷耐力条（略微降低 CPU 占用）",
                () -> cfg.disableStaminaBarSmoothing, v -> cfg.disableStaminaBarSmoothing = v));
        categories.add(net);
    }

    private static String staminaStyleLabel(SREClientConfig.StaminaStyle style) {
        if (style == null) return "默认";
        return switch (style) {
            case DEFAULT -> "默认风格";
            case OLD_STYLE -> "经典旧版";
            case SPLIT_STYLE -> "分段刻度";
            case MINECRAFT_STYLE -> "原版风格";
            case NONE -> "隐藏";
        };
    }

    @Override
    protected void init() {
        super.init();
        if (openedAtMs == 0L) {
            CharaUiMeta.onOptionsOpened();
            openedAtMs = System.currentTimeMillis();
        }
        computeLayout();
    }

    private void computeLayout() {
        panelW = Mth.clamp(Math.round(width * 0.84F), 460, 760);
        panelH = Mth.clamp(Math.round(height * 0.82F), 270, 440);
        panelX = (width - panelW) / 2;
        panelY = (height - panelH) / 2;

        navW = Mth.clamp(Math.round(panelW * 0.24F), 116, 154);
        navX = panelX + 12;
        navY = panelY + 42;

        listX = navX + navW + 12;
        listY = panelY + 42;
        listW = panelX + panelW - listX - 16;
        listH = panelH - 86;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** 严禁原版糊屏。 */
    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
    }

    private float maxScroll() {
        List<OptionRow> rows = categories.get(activeCat);
        int contentH = rows.size() * (rowH + rowGap) - rowGap + 8;
        return Math.max(0.0F, contentH - listH);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        float dt = clock.tick();
        boolean motion = CinemaUiBridge.motionEnabled();
        introAlpha = motion
                ? SRETheme.easeOutCubic(Mth.clamp((System.currentTimeMillis() - openedAtMs) / 220.0F, 0.0F, 1.0F))
                : 1.0F;

        float maxS = maxScroll();
        scrollTarget = Mth.clamp(scrollTarget, 0.0F, maxS);
        scrollY = motion ? SRETheme.approach(scrollY, scrollTarget, dt, 16.0F) : scrollTarget;

        updateHover(mouseX, mouseY);

        // 1. 统一月夜曜石黄铜底幕与主面板
        LobbySubscreenRenderer.background(g, width, height);
        LobbySubscreenRenderer.panel(g, panelX, panelY, panelW, panelH);

        String rightTag = (System.currentTimeMillis() < statusFlashUntilMs && !statusFlash.isEmpty())
                ? statusFlash
                : "实时保存 · 即刻生效";
        boolean headerTampered = CharaUiMeta.isOptionsHeaderTampered();
        LobbySubscreenRenderer.header(g, font, panelX + 1, panelY + 1, panelW - 2,
                headerTampered ? "" : "列车客户端配置台", rightTag);
        if (headerTampered) {
            drawText(g, CharaUiMeta.tamperOptionsHeader("列车客户端配置台"), panelX + 14, panelY + 12, 0xFFFF2A42);
        }

        // 2. 左侧 4 组分类纵轨
        for (int i = 0; i < CATEGORY_NAMES.length; i++) {
            int cy = navY + i * 34;
            boolean active = i == activeCat;
            boolean hov = i == hoveredCat;
            LobbySubscreenRenderer.card(g, navX, cy, navW, 28, active, hov);
            int col = active ? 0xFFFFF5D4 : (hov ? SRETheme.GILT : SRETheme.IVORY);
            drawText(g, CATEGORY_NAMES[i], navX + 10, cy + 10, SRETheme.withAlpha(col, introAlpha));
        }

        // 左下角快捷操作：高级完整配置（已修复防崩） & 恢复默认
        int advY = panelY + panelH - 76;
        int rstY = panelY + panelH - 44;
        LobbySubscreenRenderer.card(g, navX, advY, navW, 26, false, hoveredAdvanced);
        drawCentered(g, "高级完整配置", navX + navW / 2, advY + 9,
                SRETheme.withAlpha(hoveredAdvanced ? SRETheme.GILT : SRETheme.MUTED, introAlpha));
        LobbySubscreenRenderer.card(g, navX, rstY, navW, 26, false, hoveredReset);
        drawCentered(g, "恢复默认设置", navX + navW / 2, rstY + 9,
                SRETheme.withAlpha(hoveredReset ? SRETheme.EMBER : SRETheme.MUTED, introAlpha));

        // 3. 右侧可滚动配置卡片列表
        List<OptionRow> rows = categories.get(activeCat);
        g.flush();
        g.enableScissor(listX - 2, listY, listX + listW + 10, listY + listH);
        for (int i = 0; i < rows.size(); i++) {
            OptionRow row = rows.get(i);
            int ry = Math.round(listY + i * (rowH + rowGap) - scrollY);
            if (ry + rowH < listY || ry > listY + listH) continue;

            boolean hov = i == hoveredRow;
            row.hoverAnim = motion ? SRETheme.approach(row.hoverAnim, hov ? 1.0F : 0.0F, dt, 16.0F) : (hov ? 1.0F : 0.0F);
            if (row.kind == RowKind.TOGGLE) {
                float target = Boolean.TRUE.equals(row.boolGet.get()) ? 1.0F : 0.0F;
                row.knobAnim = motion ? SRETheme.approach(row.knobAnim, target, dt, 18.0F) : target;
            }

            LobbySubscreenRenderer.card(g, listX, ry, listW, rowH, false, hov);
            int controlW = row.kind == RowKind.INT_STEPPER ? 136 : (row.kind == RowKind.ENUM_CYCLE ? 96 : 56);
            int textMaxW = Math.max(60, listW - controlW - 22);
            boolean charaRow = "Chara 演出强度".equals(row.title);
            boolean tampered = charaRow && CharaUiMeta.isOptionsCharaRowTampered();
            drawText(g, clipText(charaRow ? CharaUiMeta.tamperOptionsRowTitle(row.title) : row.title, textMaxW), listX + 12, ry + 9,
                    SRETheme.withAlpha(tampered ? 0xFFFF2A42 : hov ? 0xFFFFF6D8 : SRETheme.IVORY, introAlpha));
            drawText(g, clipText(charaRow ? CharaUiMeta.tamperOptionsRowDesc(row.desc) : row.desc, textMaxW), listX + 12, ry + 24,
                    SRETheme.withAlpha(tampered ? 0xFFFF2A42 : SRETheme.MUTED, 0.88F * introAlpha));

            int ctrlRight = listX + listW - 12;
            switch (row.kind) {
                case TOGGLE -> {
                    boolean on = Boolean.TRUE.equals(row.boolGet.get());
                    int sw = 38, sh = 16;
                    UiSurface.switchTrack(g, ctrlRight - sw, ry + (rowH - sh) / 2, sw, sh, on, row.knobAnim, hov);
                }
                case ENUM_CYCLE -> {
                    int bw = 88, bh = 22;
                    int bx = ctrlRight - bw;
                    int by = ry + (rowH - bh) / 2;
                    UiSurface.roundRect(g, bx, by, bx + bw, by + bh, 4,
                            SRETheme.withAlpha(hov ? 0xDD38281B : 0xCC161320, introAlpha));
                    UiSurface.roundBorder(g, bx, by, bx + bw, by + bh, 4, 1,
                            SRETheme.withAlpha(hov ? SRETheme.GILT : SRETheme.GOLD_DIM, introAlpha));
                    drawCentered(g, charaRow ? CharaUiMeta.tamperOptionsRowBtn(row.enumLabel.get()) : row.enumLabel.get(), bx + bw / 2, by + 7,
                            SRETheme.withAlpha(tampered ? 0xFFFF2A42 : hov ? 0xFFFFF6D8 : SRETheme.GILT, introAlpha));
                }
                case INT_STEPPER -> {
                    int val = row.intGet.get();
                    int trackW = 86, trackX = ctrlRight - trackW - 22;
                    int trackY = ry + rowH / 2 + 4;
                    float ratio = (row.max > row.min) ? Mth.clamp((val - row.min) / (float) (row.max - row.min), 0.0F, 1.0F) : 0.0F;
                    // 数值读数
                    drawCentered(g, val + row.unit, trackX + trackW / 2, ry + 8,
                            SRETheme.withAlpha(SRETheme.GILT, introAlpha));
                    // 减号与加号按钮
                    drawStepperBtn(g, trackX - 18, trackY - 7, "-", hov);
                    drawStepperBtn(g, trackX + trackW + 4, trackY - 7, "+", hov);
                    // 黄铜滑轨
                    UiSurface.roundRect(g, trackX, trackY - 2, trackX + trackW, trackY + 3, 2,
                            SRETheme.withAlpha(0xCC16121F, introAlpha));
                    int fillW = Math.max(2, Math.round(trackW * ratio));
                    UiSurface.roundRect(g, trackX, trackY - 2, trackX + fillW, trackY + 3, 2,
                            SRETheme.withAlpha(SRETheme.GILT, introAlpha));
                    int kx = trackX + Math.round(trackW * ratio);
                    UiSurface.roundRect(g, kx - 4, trackY - 6, kx + 4, trackY + 7, 3,
                            SRETheme.withAlpha(0xFFFFF4CE, introAlpha));
                }
            }
        }
        g.flush();
        g.disableScissor();

        // 滚动条
        if (maxS > 1.0F) {
            int trackY = listY + 2;
            int trackH = Math.max(12, listH - 4);
            int thumbH = Math.max(20, Math.round(trackH * (listH / (listH + maxS))));
            int thumbY = trackY + Math.round((scrollY / maxS) * Math.max(0, trackH - thumbH));
            UiSurface.scrollbar(g, listX + listW + 4, trackY, trackH, thumbY, thumbH, false);
        }

        // 4. 底栏与返回按钮
        int footerY = panelY + panelH - 34;
        LobbySubscreenRenderer.footer(g, font, listX, footerY, listW, "ESC 返回上一界面 · 全部改动已自动保存");
        int backW = 92, backH = 22;
        int backX = panelX + panelW - backW - 14;
        int backY = footerY + 6;
        UiSurface.roundRect(g, backX, backY, backX + backW, backY + backH, 5,
                SRETheme.withAlpha(hoveredBack ? 0xDD3D2B1B : 0xCC181421, introAlpha));
        UiSurface.roundBorder(g, backX, backY, backX + backW, backY + backH, 5, 1,
                SRETheme.withAlpha(hoveredBack ? SRETheme.GILT : SRETheme.GOLD, introAlpha));
        drawCentered(g, CharaUiMeta.tamperOptionsBack("返回 [ESC]"), backX + backW / 2, backY + 7,
                SRETheme.withAlpha(CharaUiMeta.isOptionsBackTampered() ? 0xFFFF2A42 : hoveredBack ? 0xFFFFF6D8 : SRETheme.GILT, introAlpha));
    }

    private void drawStepperBtn(GuiGraphics g, int x, int y, String label, boolean parentHover) {
        UiSurface.roundRect(g, x, y, x + 14, y + 14, 3, SRETheme.withAlpha(parentHover ? 0xDD2E221A : 0xCC181421, introAlpha));
        UiSurface.roundBorder(g, x, y, x + 14, y + 14, 3, 1, SRETheme.withAlpha(SRETheme.GOLD_DIM, introAlpha));
        drawCentered(g, label, x + 7, y + 3, SRETheme.withAlpha(SRETheme.GILT, introAlpha));
    }

    private void updateHover(int mx, int my) {
        hoveredCat = -1;
        hoveredRow = -1;
        for (int i = 0; i < CATEGORY_NAMES.length; i++) {
            int cy = navY + i * 34;
            if (mx >= navX && mx <= navX + navW && my >= cy && my <= cy + 28) {
                hoveredCat = i;
                break;
            }
        }
        int advY = panelY + panelH - 76;
        int rstY = panelY + panelH - 44;
        hoveredAdvanced = mx >= navX && mx <= navX + navW && my >= advY && my <= advY + 26;
        hoveredReset = mx >= navX && mx <= navX + navW && my >= rstY && my <= rstY + 26;

        int footerY = panelY + panelH - 34;
        int backW = 92, backH = 22;
        int backX = panelX + panelW - backW - 14;
        int backY = footerY + 6;
        hoveredBack = mx >= backX && mx <= backX + backW && my >= backY && my <= backY + backH;

        if (mx >= listX && mx <= listX + listW && my >= listY && my <= listY + listH) {
            List<OptionRow> rows = categories.get(activeCat);
            for (int i = 0; i < rows.size(); i++) {
                int ry = Math.round(listY + i * (rowH + rowGap) - scrollY);
                if (my >= ry && my <= ry + rowH) {
                    hoveredRow = i;
                    break;
                }
            }
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) return false;
        if (hoveredCat >= 0 && hoveredCat < CATEGORY_NAMES.length) {
            if (hoveredCat != activeCat) {
                activeCat = hoveredCat;
                scrollY = 0.0F;
                scrollTarget = 0.0F;
                playClick(1.18F);
            }
            return true;
        }
        if (hoveredBack) {
            playClick(0.95F);
            onClose();
            return true;
        }
        if (hoveredReset) {
            SREClientConfig.HANDLER.reset();
            SREClientConfig.HANDLER.save();
            rebuildCategories();
            flashStatus("已恢复默认客户端设置");
            LobbyLiveSyncBus.notifyAction("client_options", "已恢复默认客户端设置", 0xFF9CD4FF);
            playClick(0.82F);
            return true;
        }
        if (hoveredAdvanced) {
            playClick(1.06F);
            Screen cloth = SREClientConfig.HANDLER.generateGui().generateScreen(this);
            if (cloth != null && cloth != this && !(cloth instanceof ClientOptionsScreen)) {
                minecraft.setScreen(cloth);
            } else {
                flashStatus("高级配置页在当前环境下不可用");
            }
            return true;
        }
        if (hoveredRow >= 0) {
            List<OptionRow> rows = categories.get(activeCat);
            if (hoveredRow < rows.size()) {
                OptionRow row = rows.get(hoveredRow);
                switch (row.kind) {
                    case TOGGLE -> {
                        boolean next = !Boolean.TRUE.equals(row.boolGet.get());
                        row.boolSet.accept(next);
                        saveAndNotify(row.title + (next ? "：已开启" : "：已关闭"));
                        playClick(next ? 1.24F : 0.88F);
                    }
                    case ENUM_CYCLE -> {
                        row.enumNext.run();
                        saveAndNotify(row.title + "：" + row.enumLabel.get());
                        playClick(1.14F);
                    }
                    case INT_STEPPER -> {
                        int ctrlRight = listX + listW - 12;
                        int trackW = 86, trackX = ctrlRight - trackW - 22;
                        if (mouseX >= trackX - 20 && mouseX <= trackX - 2) {
                            int next = Mth.clamp(row.intGet.get() - row.step, row.min, row.max);
                            row.intSet.accept(next);
                            saveAndNotify(row.title + "：" + next + row.unit);
                            playClick(0.94F);
                        } else if (mouseX >= trackX + trackW + 2 && mouseX <= trackX + trackW + 20) {
                            int next = Mth.clamp(row.intGet.get() + row.step, row.min, row.max);
                            row.intSet.accept(next);
                            saveAndNotify(row.title + "：" + next + row.unit);
                            playClick(1.18F);
                        } else if (mouseX >= trackX - 4 && mouseX <= trackX + trackW + 4) {
                            draggingStepperRow = hoveredRow;
                            applyStepperDrag(row, mouseX, trackX, trackW);
                            playClick(1.08F);
                        }
                    }
                }
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (button == 0 && draggingStepperRow >= 0) {
            List<OptionRow> rows = categories.get(activeCat);
            if (draggingStepperRow < rows.size()) {
                int ctrlRight = listX + listW - 12;
                int trackW = 86, trackX = ctrlRight - trackW - 22;
                applyStepperDrag(rows.get(draggingStepperRow), mouseX, trackX, trackW);
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0 && draggingStepperRow >= 0) {
            draggingStepperRow = -1;
            SREClientConfig.HANDLER.save();
            return true;
        }
        return false;
    }

    private void applyStepperDrag(OptionRow row, double mouseX, int trackX, int trackW) {
        float t = Mth.clamp((float) ((mouseX - trackX) / Math.max(1, trackW)), 0.0F, 1.0F);
        int raw = row.min + Math.round(t * (row.max - row.min));
        int snapped = row.min + Math.round((raw - row.min) / (float) row.step) * row.step;
        int clamped = Mth.clamp(snapped, row.min, row.max);
        if (clamped != row.intGet.get()) {
            row.intSet.accept(clamped);
            flashStatus(row.title + "：" + clamped + row.unit);
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        float maxS = maxScroll();
        if (maxS > 0.5F) {
            scrollTarget = Mth.clamp(scrollTarget - (float) (scrollY * 34.0), 0.0F, maxS);
            return true;
        }
        return false;
    }

    @Override
    public void onClose() {
        SREClientConfig.HANDLER.save();
        if (minecraft != null) {
            minecraft.setScreen(parent);
        }
    }

    private void saveAndNotify(String msg) {
        SREClientConfig.HANDLER.save();
        flashStatus(msg);
        LobbyLiveSyncBus.notifyAction("client_options", msg, 0xFF9CD4FF);
    }

    private void flashStatus(String msg) {
        statusFlash = msg;
        statusFlashUntilMs = System.currentTimeMillis() + 2400L;
    }

    private void playClick(float pitch) {
        if (minecraft != null) {
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), pitch, 0.45F));
        }
    }

    private void drawText(GuiGraphics g, String text, int x, int y, int argb) {
        if (text == null || text.isEmpty() || (argb >>> 24) < 6) return;
        g.drawString(font, text, x, y, argb, false);
    }

    private void drawCentered(GuiGraphics g, String text, int cx, int y, int argb) {
        if (text == null || text.isEmpty() || (argb >>> 24) < 6) return;
        g.drawString(font, text, cx - font.width(text) / 2, y, argb, false);
    }

    private String clipText(String text, int maxWidth) {
        if (text == null || text.isEmpty() || maxWidth <= 4) return "";
        if (font.width(text) <= maxWidth) return text;
        int dotsW = font.width("..");
        if (maxWidth <= dotsW + 4) return font.plainSubstrByWidth(text, maxWidth);
        return font.plainSubstrByWidth(text, maxWidth - dotsW) + "..";
    }
}
