package org.agmas.noellesroles.client.screen;

import io.wifi.starrailexpress.client.data.ClientRoleRateUpCache;

import com.mojang.blaze3d.vertex.VertexConsumer;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.*;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedInventoryScreen;
import io.wifi.starrailexpress.client.util.PinYinUtils;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMDescItems;
import io.wifi.starrailexpress.util.ShopEntry;
import net.minecraft.ChatFormatting;
import io.wifi.starrailexpress.client.gui.HudMoodRenderer;
import io.wifi.starrailexpress.client.ui.RoleFlagRenderer;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import org.agmas.harpymodloader.SREDisableManager;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.harpymodloader.modded_murder.PlayerRoleWeightManager;
import org.agmas.harpymodloader.modifiers.HMLModifiers;
import org.agmas.harpymodloader.modifiers.SREModifier;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.component.DeathPenaltyComponent;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.init.RoleInitialItems;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaItems;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.game.roles.neutral.chara.client.CharaIntroDialogue;
import org.agmas.noellesroles.game.roles.neutral.chara.client.CharaFont;
import org.agmas.noellesroles.game.roles.neutral.chara.client.CharaUiMeta;
import org.agmas.noellesroles.utils.FlagUtils;
import org.agmas.noellesroles.game.roles.neutral.chara.client.*;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;
import net.minecraft.Util;
import org.agmas.noellesroles.utils.RoleUtils;
import org.joml.Matrix4f;

import java.util.*;
import java.util.function.Predicate;

public class RoleIntroduceScreen extends Screen {
    /**
     * 绘制带四个角颜色的矩形（双线性插值，实现任意二维渐变）
     */
    /**
     * 绘制一个二维渐变矩形（每个角独立颜色），使用原版渲染管道保证透明度正确。
     */
    private void fillGradient2D(GuiGraphics guiGraphics,
            int x1, int y1, int x2, int y2,
            int colorTL, int colorTR, int colorBL, int colorBR) {
        VertexConsumer consumer = guiGraphics.bufferSource().getBuffer(RenderType.gui());
        Matrix4f matrix = guiGraphics.pose().last().pose();
        int z = 0; // 深度值，通常为 0

        // 顶点顺序：左上 → 左下 → 右下 → 右上（与原版 fillGradient 一致）
        consumer.addVertex(matrix, (float) x1, (float) y1, (float) z).setColor(colorTL);
        consumer.addVertex(matrix, (float) x1, (float) y2, (float) z).setColor(colorBL);
        consumer.addVertex(matrix, (float) x2, (float) y2, (float) z).setColor(colorBR);
        consumer.addVertex(matrix, (float) x2, (float) y1, (float) z).setColor(colorTR);

        // 立即刷新缓冲区，确保绘制
        guiGraphics.flush();
    }

    // ══════════════════════════════════════════════════════════════════
    // 【模式切换】四种模式：全部、谋杀、过滤
    // ══════════════════════════════════════════════════════════════════
    public enum IntroductionGameMode {
        ALL("screen.roleintroduce.mode.all", 0xFF55DD88),
        CURRENT("screen.roleintroduce.mode.current", 0xFF56A5AE),
        MURDER("screen.roleintroduce.mode.murder", 0xFFCC2233),
        FILTER("screen.roleintroduce.mode.flag", 0xFF11AA33);

        public final String labelKey;
        public final int color;

        IntroductionGameMode(String labelKey, int color) {
            this.labelKey = labelKey;
            this.color = color;
        }
    }

    private IntroductionGameMode currentMode = IntroductionGameMode.ALL;
    public static HashSet<String> filterFlags = new HashSet<>();

    private int modeButtonX = 0;
    private int modeButtonY = 0;
    public int modeButtonW = 0;
    private int modeButtonH = 16;
    private static final int MODE_GAP = 4;

    Screen parent = null;

    public static class RoleCategory {
        public final String labelKey;
        public final int activeColor;
        public final Predicate<Object> filter;

        public RoleCategory(String labelKey, int activeColor, Predicate<Object> filter) {
            this.labelKey = labelKey;
            this.activeColor = activeColor;
            this.filter = filter;
        }
    }

    public static final List<RoleCategory> CATEGORIES = new ArrayList<>();
    private static final String RATE_UP_CATEGORY = "gui.sre.role_rate_up.category";
    static {
        CATEGORIES.add(new RoleCategory("screen.roleintroduce.category.all", 0xFFEEEEEE, item -> true));
        CATEGORIES.add(new RoleCategory(RATE_UP_CATEGORY, 0xFFF0CA70,
                item -> ClientRoleRateUpCache.activeRate(item) > 0));
        // 特殊职业：只在特定地图刷新的职业（specialMapRole != ALL，如雪怪/潜水员/预备魔女等）
        CATEGORIES.add(new RoleCategory("screen.roleintroduce.category.special", 0xFFDD8844,
                item -> item instanceof SRERole r && r.isSpecialMapRole()));
        CATEGORIES.add(new RoleCategory("display.type.role.innocent", 0xFF44BB66,
                item -> item instanceof SRERole r && (PlayerRoleWeightManager.getRoleType(r) == 0
                        || PlayerRoleWeightManager.getRoleType(r) == 1)));
        CATEGORIES.add(new RoleCategory("display.type.role.vigilante", 0xFF22BBCC,
                item -> item instanceof SRERole r && PlayerRoleWeightManager.getRoleType(r) == 5));
        CATEGORIES.add(new RoleCategory("display.type.role.neutral", 0xFFCCAA22,
                item -> item instanceof SRERole r && PlayerRoleWeightManager.getRoleType(r) == 2));
        CATEGORIES.add(new RoleCategory("display.type.role.neutral_for_killer", 0xFFAA44CC,
                item -> item instanceof SRERole r && PlayerRoleWeightManager.getRoleType(r) == 3));
        CATEGORIES.add(new RoleCategory("display.type.role.killer", 0xFFCC2233,
                item -> item instanceof SRERole r && PlayerRoleWeightManager.getRoleType(r) == 4));
        CATEGORIES.add(new RoleCategory("screen.roleintroduce.category.modifier", 0xFF8877BB,
                item -> item instanceof SREModifier));
        CATEGORIES
                .add(new RoleCategory("screen.roleintroduce.category.item", 0x55FF22BB, item -> item instanceof Item));
    }

    private static final int MAX_USABLE_WIDTH = 700;
    private static final float USABLE_RATIO = 0.9f;
    private static final float LEFT_RATIO = 0.30f;

    private static final int PANEL_PAD = 6;
    private static final int CARD_H = 42;
    private static final int CARD_SPACING = 4;
    private static final int ICON_SIZE = 26;
    private static final int SCROLL_W = 7;
    private static final int SCROLL_MIN_THUMB = 20;
    private static final int BANNER_H = 26;

    private static final int TOP_BAR_H = 18;
    private static final int TOP_BAR_GAP = 6;
    private static final int TAB_GAP = 2;

    private static final int DETAIL_TAB_H = 18;
    private static final int DETAIL_TAB_GAP = 2;

    private static final ResourceLocation ICON_DEFAULT = SRE.watheId("textures/gui/sprites/hud/mood_happy.png");
    private static ResourceLocation getTypeIcon(Object entry) {
        return entry instanceof SRERole role ? HudMoodRenderer.getMoodTextureByTeam(role) : ICON_DEFAULT;
    }

    private final List<SRERole> availableRoles = new ArrayList<>();
    private final List<Object> filteredItems = new ArrayList<>();

    private int usableWidth, leftW, rightW;
    private int panelX, panelY, panelH;
    private int leftX, rightX;
    private int topBarY;

    private int selectedCategoryIndex = 0;
    private int rateUpRevision = ClientRoleRateUpCache.revision();
    private final int[] tabX = new int[64];
    private final int[] tabW = new int[64];

    private final int[] modeBtnX = new int[IntroductionGameMode.values().length + 2];
    private final int[] modeBtnW = new int[IntroductionGameMode.values().length + 2];

    private int listScrollOffset = 0;
    private int maxListScroll = 0;
    private boolean isDraggingListScroll = false;
    private double dragListStartY = 0;
    private int dragListStartOffset = 0;

    private final Map<Object, Float> hoverAnims = new HashMap<>();

    private Object selectedRole = null;
    private int activeTabIndex = 0;
    private int lastPeaceRowY;
    private long refugeeOpened;
    private boolean refugeeMarked, refugeeSpoken;

    private boolean refugeeEligible() {
        return selectedRole == SEModifiers.REFUGEE && CharaClientConfig.full()
                && (CharaClientArchive.isSoulless() || CharaClientArchive.hijackCount() > 0);
    }

    private void updateRefugee() {
        if (!refugeeEligible() || (activeTabIndex != 0 && activeTabIndex != 1)) {
            refugeeOpened = 0;
            refugeeMarked = false;
            CharaDialogueOverlay.closeRefugeeIntro();
            return;
        }
        long now = Util.getMillis();
        if (refugeeOpened == 0) refugeeOpened = now;
        if (!refugeeMarked && now - refugeeOpened >= 2000) {
            refugeeMarked = true;
            CharaMusicClient.glitch(.24F, 1000L);
        }
        if (!refugeeSpoken && now - refugeeOpened >= 2500 && !CharaMetaMemory.inCalm()) {
            refugeeSpoken = true;
            CharaDialogueOverlay.openRefugeeIntro(CharaClientArchive.hijackCount() > 0);
        }
    }

    private void markRefugee(GuiGraphics g, int x, int y, int width, int available) {
        int length = Math.min(available - 2, width);
        for (int pixel = 0; pixel < length; pixel += 4) {
            int offset = y + 5 - pixel * 3 / Math.max(1, length) + pixel / 4 % 2;
            g.fill(x + pixel, offset, x + pixel + 4, offset + 2,
                    (Screen.hasAltDown() ? 0x38000000 : 0xFF000000) | 0xCD0924);
        }
    }
    private final CharaIntroDialogue charaDialogue = new CharaIntroDialogue();
    private final SnowHunterIntroWidget snowHunterIntro = new SnowHunterIntroWidget();
    private Object lastPlayedIntroRole = null;
    public boolean isVoidAmbienceActive() {
        return selectedRole == ModRoles.CHARA && charaDialogue.isVoidAmbienceActive();
    }
    private final List<DetailTab> tabs = new ArrayList<>();

    private enum FocusArea {
        SEARCH, CATEGORY_BAR, LEFT_LIST, MODE_BUTTONS, RIGHT_TABS
    }

    private FocusArea currentFocusArea = FocusArea.SEARCH;

    private boolean isDraggingDetailScroll = false;
    private double dragDetailStartY = 0;
    private int dragDetailStartOffset = 0;

    private EditBox searchWidget = null;
    private String searchContent = null;
    private ArrayList<Object> prevRole = new ArrayList<>();
    private ArrayList<Integer> prevRoleTab = new ArrayList<>();

    public RoleIntroduceScreen() {
        super(Component.translatable("gui.roleintroduce.select_role.title"));
        availableRoles.addAll(Noellesroles.getAllRolesSorted(true));
        filterFlags.clear();
    }

    public RoleIntroduceScreen(Screen parent) {
        this();
        this.parent = parent;
    }

    public RoleIntroduceScreen(Screen parent, SRERole sreRole) {
        this();
        this.parent = parent;
        this.selectedRole = sreRole;
        this.currentMode = IntroductionGameMode.CURRENT;

    }

    public RoleIntroduceScreen(Screen parent, SREModifier modifier) {
        this();
        this.parent = parent;
        this.selectedRole = modifier;
        this.currentMode = IntroductionGameMode.CURRENT;

    }

    private static SRERole getRole(Player player) {
        if (SREClient.gameComponent != null)
            return getDisplayedRole(player);
        return null;
    }

    /**
     * 获取玩家“应当看到”的职业：扮演者未回忆前看到的是自己扮演的平民职业，
     * 不能让其知晓自己是扮演者。
     */
    private static SRERole getDisplayedRole(Player player) {
        return org.agmas.noellesroles.game.roles.killer.banyanzhe.BanyanzhePlayerComponent
                .getDisplayedRole(player, SREClient.gameComponent.getRole(player));
    }

    public RoleIntroduceScreen(Player player) {
        this(player, getRole(player));
        if (this.selectedRole != null)
            this.currentMode = IntroductionGameMode.CURRENT;

    }

    public RoleIntroduceScreen(Player player, SRERole sreRole) {
        this();
        this.selectedRole = sreRole;
        this.currentMode = IntroductionGameMode.CURRENT;

    }

    @Override
    protected void init() {
        super.init();
        if (currentMode == IntroductionGameMode.CURRENT && (SREClient.gameComponent == null
                || !SREClient.gameComponent.isRunning())) {
            currentMode = IntroductionGameMode.ALL;
        }
        computeLayout();
        initSearchBox();
        refreshFilter();
        if (selectedRole == null && !filteredItems.isEmpty())
            selectedRole = filteredItems.get(0);
        clearPrevStatus();
        onSelectionChanged();
        setFocusArea(FocusArea.SEARCH);
    }

    private void removeAPrevStatus() {
        if (!prevRole.isEmpty())
            prevRole.removeLast();
        if (!prevRoleTab.isEmpty())
            prevRoleTab.removeLast();
    }

    private void clearPrevStatus() {
        prevRole.clear();
        prevRoleTab.clear();
    }

    private void computeLayout() {
        boolean isSmall = this.height <= 300;
        usableWidth = Math.min((int) (width * USABLE_RATIO), MAX_USABLE_WIDTH);
        leftW = (int) (usableWidth * LEFT_RATIO);
        rightW = usableWidth - leftW;
        panelX = (width - usableWidth) / 2;
        panelY = 48;
        panelH = isSmall ? height - panelY - 20 : height - panelY - 42;
        leftX = panelX;
        rightX = panelX + leftW;
        topBarY = panelY - TOP_BAR_H - 4;

        int totalModeW = 0;
        for (IntroductionGameMode mode : IntroductionGameMode.values())
            totalModeW += font.width(Component.translatable(mode.labelKey)) + 20 + MODE_GAP;
        totalModeW -= MODE_GAP;
        modeButtonX = panelX + PANEL_PAD;
        modeButtonY = panelY + panelH - 24;
        modeButtonW = totalModeW;
    }

    private void initSearchBox() {
        int sx = leftX, sw = leftW - 2;
        if (searchWidget == null) {
            searchWidget = new EditBox(font, sx, topBarY, sw, TOP_BAR_H, Component.empty());
            searchWidget.setHint(
                    Component.translatable("screen.noellesroles.search.placeholder").withStyle(ChatFormatting.GRAY));
            searchWidget.setResponder(text -> {
                clearPrevStatus();
                searchContent = text.isEmpty() ? null : text;
                listScrollOffset = 0;
                refreshFilter();
                selectedRole = filteredItems.isEmpty() ? null : filteredItems.get(0);
                onSelectionChanged();
            });
        } else {
            searchWidget.setPosition(sx, topBarY);
            searchWidget.setWidth(sw);
            removeWidget(searchWidget);
        }
        addRenderableWidget(searchWidget);
        boolean noResult = filteredItems.isEmpty() && searchContent != null && !searchContent.isEmpty();
        searchWidget.setTextColor(noResult ? 0xFFAA2222 : 0xFFFFFFFF);
    }

    @Override
    public void removed() {
        charaDialogue.select(false);
        refugeeOpened = 0;
        refugeeMarked = false;
        CharaDialogueOverlay.closeRefugeeIntro();
        super.removed();
    }

    @Override
    public void onClose() {
        // 新手教程会监听职业介绍界面的关闭，用作「查看职业介绍」步骤的完成条件
        io.wifi.starrailexpress.client.tutorial.TutorialClient.onRoleIntroClosed();
        this.minecraft.setScreen(parent);
    }

    private void refreshFilter() {
        filteredItems.clear();
        RoleCategory cat = currentCategory();
        for (SRERole role : availableRoles) {
            if (!cat.filter.test(role) || !matchesMode(role))
                continue;
            String name = RoleUtils.getRoleName(role).getString();
            if (searchContent == null || name.toLowerCase().contains(searchContent.toLowerCase())
                    || role.identifier().toString().contains(searchContent.toLowerCase())
                    || PinYinUtils.contains(searchContent, name))
                filteredItems.add(role);
        }
        for (SREModifier mod : HMLModifiers.MODIFIERS) {
            if (!cat.filter.test(mod) || !matchesModifierMode(mod))
                continue;
            String name = mod.getName().getString();
            if (searchContent == null || name.toLowerCase().contains(searchContent.toLowerCase())
                    || mod.identifier().toString().contains(searchContent.toLowerCase())
                    || PinYinUtils.contains(searchContent, name))
                filteredItems.add(mod);
        }
        for (Item item : TMMDescItems.introItems) {
            if (!cat.filter.test(item) || !matchesItemMode(item))
                continue;
            String name = item.getDescription().getString();
            if (searchContent == null || name.toLowerCase().contains(searchContent.toLowerCase())
                    || BuiltInRegistries.ITEM.getKey(item).toString().contains(searchContent.toLowerCase())
                    || PinYinUtils.contains(searchContent, name))
                filteredItems.add(item);
        }
        int totalH = filteredItems.size() * (CARD_H + CARD_SPACING) - CARD_SPACING;
        maxListScroll = Math.max(0, totalH - listAreaH());
        listScrollOffset = Mth.clamp(listScrollOffset, 0, maxListScroll);
    }

    private boolean matchesMode(SRERole role) {
        return switch (currentMode) {
            case ALL -> true;
            case MURDER -> !role.isOtherModeRole();
            case FILTER -> role.isFlagWithInner(filterFlags);
            case CURRENT -> {
                if (this.minecraft.player == null || SREClient.gameComponent == null)
                    yield false;
                var nowRole = getDisplayedRole(this.minecraft.player);
                if (nowRole == null)
                    yield false;
                yield RoleUtils.compareRole(role, nowRole);
            }
        };
    }

    private boolean matchesModifierMode(SREModifier mod) {
        return switch (currentMode) {
            case ALL -> true;
            case MURDER -> !mod.isOtherModeRole();
            case FILTER -> mod.isFlagWithInner(filterFlags);
            case CURRENT -> {
                if (this.minecraft.player == null || SREClient.modifierComponent == null)
                    yield false;
                if (!(GameUtils.isPlayerSpectatingOrCreative(this.minecraft.player)
                        && !DeathPenaltyComponent.hasStrictPenalty(this.minecraft.player))) {
                    // 未似不可见
                    if (WorldModifierComponent.isHiddenModifier(mod))
                        yield false;
                }
                yield SREClient.modifierComponent.isModifier(minecraft.player, mod);
            }
        };
    }

    private boolean matchesItemMode(Item item) {
        String path = BuiltInRegistries.ITEM.getKey(item).getPath();
        return switch (currentMode) {
            case ALL -> true;
            case MURDER -> !isOtherModeItem(path);
            case FILTER -> filterFlags.isEmpty() || false;
            case CURRENT -> {
                if (this.minecraft.player == null || this.minecraft.player.getInventory() == null)
                    yield false;
                yield this.minecraft.player.getInventory().hasAnyMatching((it) -> it.is(item));
            }
        };
    }

    private boolean isOtherModeItem(String path) {
        return path.equals("magnifying_glass") || path.equals("chewing") || path.equals("clip")
                || path.equals("steel_ball") || path.equals("reversing_card") || path.equals("telephone")
                || path.equals("hot_potato");
    }

    private RoleCategory currentCategory() {
        return (selectedCategoryIndex >= 0 && selectedCategoryIndex < CATEGORIES.size())
                ? CATEGORIES.get(selectedCategoryIndex)
                : CATEGORIES.get(0);
    }

    private int listAreaH() {
        return panelH - PANEL_PAD * 2 - 24;
    }

    // ══════════════════════════════════════════════════════════════════
    // 标签页系统
    // ══════════════════════════════════════════════════════════════════
    private interface DetailTab {
        Component getTitle();

        default boolean mouseClicked(double mouseX, double mouseY, int button,
                int contentX, int contentY, int contentW, int contentH) {
            return false; // 默认不处理
        }

        boolean isVisible();

        void render(GuiGraphics g, int x, int y, int w, int h, int mouseX, int mouseY, float partialTick);

        int getScrollOffset();

        int getMaxScroll();

        void setScrollOffset(int offset);

        int getContentHeight();

        default boolean canSwitchTo() {
            return isVisible();
        };

        void onSwitchTo();

        default int getColor() {
            return 0xFFDDDDDD;
        }

        default void onSwitchAway() {
        }
    }

    private abstract class AbstractTextTab implements DetailTab {
        protected List<FormattedCharSequence> lines = new ArrayList<>();
        protected int scrollOffset = 0;
        protected int maxScroll = 0;
        protected int peaceStart = -1, peaceEnd = -1;

        private boolean hasMargin() {
            return (selectedRole == ModRoles.CHARA || refugeeEligible()) && peaceStart >= 0 && peaceEnd >= peaceStart
                    && peaceEnd < lines.size() && (selectedRole == ModRoles.CHARA
                    ? charaDialogue.isScribbled() : refugeeMarked);
        }

        protected int getLineHeight() {
            return font.lineHeight + 2;
        }

        @Override
        public void render(GuiGraphics g, int x, int y, int w, int h, int mouseX, int mouseY, float partialTick) {
            g.enableScissor(x, y, x + w, y + h);
            int lineY = y - scrollOffset;
            boolean margin = hasMargin();
            for (int i = 0; i < lines.size(); i++) {
                var line = lines.get(i);
                if (lineY + getLineHeight() > y && lineY < y + h) {
                    g.drawString(font, line, x, lineY, 0xFFFFFF);
                }
                if (margin && i >= peaceStart && i <= peaceEnd) {
                    if (refugeeEligible()) markRefugee(g, x, lineY, font.width(line), w);
                    else charaDialogue.mark(g, x, lineY, font.width(line), w);
                    if (i == peaceEnd) {
                        lastPeaceRowY = lineY;
                        lineY += getLineHeight();
                        if (refugeeEligible()) CharaFont.fit(g,
                                CharaClientArchive.text(CharaClientArchive.hijackCount() > 0
                                        ? "intro.refugee_margin_used" : "intro.refugee_margin_soul").getString(),
                                x + 2, lineY, w - 4, Screen.hasAltDown() ? 0x38FF3B4D : 0xFFFF3B4D, false);
                        else charaDialogue.margin(g, x, lineY, w);
                    }
                }
                lineY += getLineHeight();
            }
            g.disableScissor();
            int totalH = getContentHeight();
            maxScroll = Math.max(0, totalH - h);
        }

        @Override
        public int getScrollOffset() {
            return scrollOffset;
        }

        @Override
        public int getMaxScroll() {
            return maxScroll;
        }

        @Override
        public void setScrollOffset(int offset) {
            this.scrollOffset = Mth.clamp(offset, 0, maxScroll);
        }

        @Override
        public int getContentHeight() {
            return (lines.size() + (hasMargin() ? 1 : 0)) * getLineHeight();
        }

        @Override
        public void onSwitchTo() {
            peaceStart = peaceEnd = -1;
            prepareLines();
            scrollOffset = 0;
        }

        // 先按译文的逻辑行定位胜利条件，再累计实际折行数，避免涂鸦偏移。
        protected void appendCharaText(Component content, int width, int victoryRow) {
            int row = 0;
            peaceStart = peaceEnd = -1;
            for (String line : content.getString().split("\n")) {
                if (line.isBlank()) {
                    lines.add(FormattedCharSequence.EMPTY);
                    continue;
                }
                int start = lines.size();
                lines.addAll(font.split(CharaFont.style(Component.literal(line)), width));
                if (row++ == victoryRow && lines.size() > start) {
                    peaceStart = start;
                    peaceEnd = lines.size() - 1;
                }
            }
        }

        protected void appendRefugeeText(Component content, int width) {
            String[] logical = content.getString().split("\n", -1);
            int target = Math.min(1, logical.length - 1);
            for (int i = 0; i < logical.length; i++) {
                String text = logical[i];
                if (text.contains("120") || text.contains("亡命徒") || text.contains("Outlaw") || text.contains("Loose End")) {
                    target = i;
                    break;
                }
            }
            for (int i = 0; i < logical.length; i++) {
                int start = lines.size();
                if (logical[i].isBlank()) lines.add(FormattedCharSequence.EMPTY);
                else lines.addAll(font.split(Component.literal(logical[i]).withStyle(ChatFormatting.WHITE), width));
                if (i == target) {
                    peaceStart = start;
                    peaceEnd = lines.size() - 1;
                }
            }
        }

        protected abstract void prepareLines();
    }

    /**
     * 技能栏位：显示职业的技能介绍。
     * <p>
     * 职业本体介绍（{@code assets/role_modifier_intro/lang}）里同样会写技能介绍；
     * 本栏位只是把职业的技能介绍在独立语言文件夹 {@code assets/skill_intro/lang}（与 item_intro / effect_intro 同级）里再写一遍：
     * <ul>
     * <li>单个技能：{@code <技能名键>.desc}，例如 {@code skill.noellesroles.phantom.invisibility.desc}</li>
     * <li>整个职业：{@code skill.intro.role.<职业路径>}，没有该键时退回
     * {@code skill.intro.role.<职业路径>.simple}</li>
     * </ul>
     * 技能列表本身直接来自 {@link RoleSkill} / {@link RolePassive} 的注册结果（名称、冷却、充能、触发方式），
     * 即使没有写文案也会显示；两者都没有的职业不显示此栏位。
     */
    private class SkillIntroTab extends AbstractTextTab {
        /** 换行用的内容区宽度，{@link #prepareLines()} 里按面板宽度算好。 */
        private int contentWidth;

        @Override
        public Component getTitle() {
            return Component.translatable("screen.roleintroduce.detail.skill");
        }

        @Override
        public boolean isVisible() {
            return selectedRole instanceof SRERole role && hasAnySkillContent(role);
        }

        @Override
        protected void prepareLines() {
            lines.clear();
            if (!(selectedRole instanceof SRERole role))
                return;
            contentWidth = rightW - PANEL_PAD * 2 - SCROLL_W - 4;
            int dashCount = contentWidth / Math.max(1, font.width("─"));
            Component dashes = Component.literal("─".repeat(dashCount)).withStyle(ChatFormatting.DARK_GRAY);

            String textKey = roleSkillTextKey(role);
            if (textKey != null) {
                lines.addAll(
                        font.split(Component.translatable(textKey).withStyle(ChatFormatting.WHITE), contentWidth));
            }

            List<RoleSkill.Definition> actives = RoleSkill.getDefinitions(role);
            if (!actives.isEmpty()) {
                lines.add(FormattedCharSequence.EMPTY);
                lines.addAll(font.split(Component.translatable("screen.roleintroduce.skill.active")
                        .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD), contentWidth));
                lines.addAll(font.split(dashes, contentWidth));
                for (RoleSkill.Definition def : actives)
                    appendActiveSkill(def);
            }

            List<RolePassive.Definition> passives = RolePassive.getDefinitions(role);
            if (!passives.isEmpty()) {
                lines.add(FormattedCharSequence.EMPTY);
                lines.addAll(font.split(Component.translatable("screen.roleintroduce.skill.passive")
                        .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD), contentWidth));
                lines.addAll(font.split(dashes, contentWidth));
                for (RolePassive.Definition def : passives) {
                    appendSkillTitle(def.nameKey());
                    lines.addAll(font.split(
                            Component.translatable("screen.roleintroduce.skill.passive").copy()
                                    .withStyle(ChatFormatting.GRAY),
                            contentWidth));
                    appendSkillDescription(def.nameKey());
                }
            }
        }

        private void appendActiveSkill(RoleSkill.Definition def) {
            appendSkillTitle(def.nameKey());
            List<Component> info = new ArrayList<>();
            Component trigger = Component
                    .translatable(def.continuous() ? "screen.roleintroduce.skill.hold"
                            : "screen.roleintroduce.skill.press");
            if (def.shifted())
                trigger = Component.translatable("screen.roleintroduce.skill.shift", trigger);
            info.add(trigger);
            if (def.cooldownTicks() > 0)
                info.add(Component.translatable("screen.roleintroduce.skill.cooldown", def.cooldownTicks() / 20));
            if (def.maxCharges() > 1)
                info.add(Component.translatable("screen.roleintroduce.skill.charges", def.maxCharges()));
            if (def.toggleable())
                info.add(Component.translatable("screen.roleintroduce.skill.toggle"));

            MutableComponent infoLine = Component.empty();
            for (int i = 0; i < info.size(); i++) {
                if (i > 0)
                    infoLine.append(Component.literal(" · "));
                infoLine.append(info.get(i));
            }
            lines.addAll(font.split(infoLine.withStyle(ChatFormatting.GRAY), contentWidth));
            appendSkillDescription(def.nameKey());
        }

        private void appendSkillTitle(String nameKey) {
            lines.addAll(font.split(Component.literal("· ").append(
                    Component.translatable(nameKey).withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD)),
                    contentWidth));
        }

        /** 单个技能的文案：{@code <技能名键>.desc}，没写就不显示。 */
        private void appendSkillDescription(String nameKey) {
            String descKey = nameKey + ".desc";
            if (!Language.getInstance().has(descKey))
                return;
            lines.addAll(font.split(Component.translatable(descKey).withStyle(ChatFormatting.WHITE), contentWidth));
        }
    }

    /** 职业整体技能文案：skill.intro.role.<路径>，没有时退回 .simple。 */
    private static String roleSkillTextKey(SRERole role) {
        String base = "skill.intro.role." + role.identifier().getPath();
        if (Language.getInstance().has(base))
            return base;
        if (Language.getInstance().has(base + ".simple"))
            return base + ".simple";
        return null;
    }

    /** 该职业是否有技能文案或已注册技能，决定「技能」栏位是否显示。 */
    private static boolean hasAnySkillContent(SRERole role) {
        if (roleSkillTextKey(role) != null)
            return true;
        return !RoleSkill.getDefinitions(role).isEmpty() || !RolePassive.getDefinitions(role).isEmpty();
    }

    private class CharaRouteTab extends AbstractTextTab {
        private final boolean peace;
        private final int width;
        private final String route;

        CharaRouteTab(boolean peace, int width) {
            this.peace = peace;
            this.width = width;
            this.route = peace ? "peace" : "genocide";
        }

        @Override public boolean isVisible() { return selectedRole == ModRoles.CHARA; }
        @Override public int getColor() { return peace ? 0xFFFFDA69 : 0xFFED2539; }
        @Override public Component getTitle() {
            return Component.translatable("screen.roleintroduce.detail.chara." + route);
        }

        @Override protected void prepareLines() {
            lines.clear();
            appendCharaText(Component.translatable("info.screen.roleid.chara." + route), width, peace ? 1 : -1);
        }
    }

    private class RelatedObjectTab implements DetailTab {
        private int scrollOffset = 0;
        private int maxScroll = 0;
        private int contentHeight = 0;

        // 三个角色分组
        private final List<SRERole> occupationRoles = new ArrayList<>();
        private final List<SRERole> oppositeRoles = new ArrayList<>();
        private final List<SRERole> otherRoles = new ArrayList<>();
        // 修饰符和物品
        private final List<SREModifier> relatedModifiers = new ArrayList<>();
        private final List<Item> relatedItems = new ArrayList<>();
        private MutableComponent otherRoleName = Component.translatable("screen.roleintroduce.related.other");

        private static final int ITEM_H = 30;
        private static final int TITLE_H = 18;
        private static final int GAP = 4;

        @Override
        public Component getTitle() {
            return Component.translatable("screen.roleintroduce.detail.related");
        }

        @Override
        public boolean isVisible() {
            if (selectedRole == null)
                return false;
            if (!(selectedRole instanceof SREAbstractInfoClass))
                return false;
            fetchRelatedObjects();
            if (occupationRoles.isEmpty() &&
                    oppositeRoles.isEmpty() &&
                    otherRoles.isEmpty() &&
                    relatedModifiers.isEmpty() &&
                    relatedItems.isEmpty())
                return false;
            return true;
        }

        @Override
        public void onSwitchTo() {
            fetchRelatedObjects();
            computeContentHeight();
            scrollOffset = 0;
        }

        private void fetchRelatedObjects() {
            occupationRoles.clear();
            oppositeRoles.clear();
            otherRoles.clear();
            relatedModifiers.clear();
            relatedItems.clear();
            if (selectedRole == ModRoles.CHARA) {
                relatedItems.add(CharaItems.CUT);
                relatedItems.add(ModItems.CHOCOLATE);
            }
            if (selectedRole instanceof SREAbstractInfoClass abic) {
                if (abic instanceof SRERole role) {
                    occupationRoles.addAll(role.getoccupationRoles());
                    oppositeRoles.addAll(role.getOpposingRoles());
                }
                otherRoles.addAll(abic.getRelatedRoles());
                relatedModifiers.addAll(abic.getRelatedModifiers());
            }
            if (occupationRoles.isEmpty() && oppositeRoles.isEmpty()) {
                otherRoleName = Component.translatable("screen.roleintroduce.related.other.only");
            } else {
                otherRoleName = Component.translatable("screen.roleintroduce.related.other");
            }
        }

        private void computeContentHeight() {
            int h = 0;
            h += getGroupHeight(occupationRoles);
            h += getGroupHeight(oppositeRoles);
            h += getGroupHeight(otherRoles);
            h += getGroupHeight(relatedModifiers);
            h += getGroupHeight(relatedItems);
            contentHeight = h;
        }

        private int getGroupHeight(List<?> list) {
            if (list.isEmpty())
                return 0;
            return TITLE_H + GAP + list.size() * (ITEM_H + GAP);
        }

        @Override
        public void render(GuiGraphics g, int x, int y, int w, int h, int mouseX, int mouseY, float partialTick) {
            g.enableScissor(x, y, x + w, y + h);

            int curY = y - scrollOffset;
            curY = drawGroup(g, x, y, h, curY, w, occupationRoles,
                    Component.translatable("screen.roleintroduce.related.occupation").withStyle(ChatFormatting.BOLD,
                            ChatFormatting.GREEN),
                    mouseX, mouseY);
            curY = drawGroup(g, x, y, h, curY, w, oppositeRoles,
                    Component.translatable("screen.roleintroduce.related.opposite").withStyle(ChatFormatting.BOLD,
                            ChatFormatting.RED),
                    mouseX, mouseY);
            curY = drawGroup(g, x, y, h, curY, w, otherRoles,
                    otherRoleName.withStyle(ChatFormatting.BOLD,
                            ChatFormatting.AQUA),
                    mouseX, mouseY);
            curY = drawGroup(g, x, y, h, curY, w, relatedModifiers,
                    Component.translatable("screen.roleintroduce.related.modifiers").withStyle(ChatFormatting.BOLD,
                            ChatFormatting.LIGHT_PURPLE),
                    mouseX, mouseY);
            curY = drawGroup(g, x, y, h, curY, w, relatedItems,
                    Component.translatable("screen.roleintroduce.related.items").withStyle(ChatFormatting.BOLD,
                            ChatFormatting.YELLOW),
                    mouseX, mouseY);

            g.disableScissor();
            maxScroll = Math.max(0, contentHeight - h);
        }

        private int drawGroup(GuiGraphics g, int contentX, int contentY, int contentH, int y, int w,
                List<?> list, Component title, int mouseX, int mouseY) {
            if (list.isEmpty())
                return y;

            if (y + TITLE_H > contentY && y < contentY + contentH) {
                g.drawString(font, title, contentX + 2, y + GAP + TITLE_H / 2 - font.lineHeight / 2, 0xFFFFFF);
            }
            y += TITLE_H + GAP;
            int i = 1;
            for (Object obj : list) {
                if (y + ITEM_H > contentY && y < contentY + contentH) {
                    boolean hovered = isInRect(mouseX, mouseY, contentX, y, w, ITEM_H);
                    if (hovered) {
                        g.fill(contentX, y, contentX + w, y + ITEM_H, 0x22FFFFFF);
                    }
                    Component name = RoleUtils.getRoleOrModifierOrItemName(obj);
                    String numText = "" + i;
                    Component idtext = Component.literal(RoleUtils.getRoleOrModifierOrItemIdentifier(obj).toString());
                    int num_w = 32;
                    int color = RoleUtils.getRoleOrModifierOrItemColor(obj);
                    g.drawString(font,
                            numText,
                            contentX + (num_w - font.width(numText)) / 2,
                            y + (ITEM_H - font.lineHeight) / 2, 0xffffffff);
                    g.fill(contentX + num_w - 2, y + 2, contentX + num_w - 1, y + ITEM_H - 3, 0x20FFFFFF);
                    g.drawString(font,
                            Component.translatable("%s", name.copy().withColor(color))
                                    .withStyle(ChatFormatting.WHITE),
                            contentX + 6 + num_w,
                            y + (ITEM_H / 2 - font.lineHeight - 1), 0xffffffff);
                    g.drawString(font, idtext.copy()
                            .withStyle(ChatFormatting.DARK_GRAY),
                            contentX + 6 + num_w,
                            y + (ITEM_H / 2 + 1), 0xffffffff);
                    g.fill(contentX + 4, y + ITEM_H - 1, contentX + w - 4, y + ITEM_H, 0x20FFFFFF);
                    if (hovered) {
                        List<FormattedCharSequence> tooltip = new ArrayList<>();
                        tooltip.addAll(font.split(name, w));
                        tooltip.addAll(font.split(idtext.copy().withStyle(ChatFormatting.DARK_GRAY), w));
                        g.renderTooltip(font, tooltip, mouseX, mouseY);
                    }
                }
                i++;
                y += ITEM_H + GAP;
            }
            return y;
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button,
                int contentX, int contentY, int contentW, int contentH) {
            if (button != 0)
                return false;

            int relY = (int) mouseY - contentY + scrollOffset;
            int curY = 0;

            // 依次检查每个分组，按顺序：relatedRoles → oppositeRoles → otherRoles → modifiers → items
            if (!occupationRoles.isEmpty()) {
                curY += TITLE_H + GAP;
                int idx = (relY - curY) / (ITEM_H + GAP);
                if (relY >= curY && idx >= 0 && idx < occupationRoles.size()) {
                    RoleIntroduceScreen.this.navigateToItem(occupationRoles.get(idx));
                    minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
                    return true;
                }
                curY += occupationRoles.size() * (ITEM_H + GAP);
            }

            if (!oppositeRoles.isEmpty()) {
                curY += TITLE_H + GAP;
                int idx = (relY - curY) / (ITEM_H + GAP);
                if (relY >= curY && idx >= 0 && idx < oppositeRoles.size()) {
                    RoleIntroduceScreen.this.navigateToItem(oppositeRoles.get(idx));
                    minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
                    return true;
                }
                curY += oppositeRoles.size() * (ITEM_H + GAP);
            }

            if (!otherRoles.isEmpty()) {
                curY += TITLE_H + GAP;
                int idx = (relY - curY) / (ITEM_H + GAP);
                if (relY >= curY && idx >= 0 && idx < otherRoles.size()) {
                    RoleIntroduceScreen.this.navigateToItem(otherRoles.get(idx));
                    minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
                    return true;
                }
                curY += otherRoles.size() * (ITEM_H + GAP);
            }

            if (!relatedModifiers.isEmpty()) {
                curY += TITLE_H + GAP;
                int idx = (relY - curY) / (ITEM_H + GAP);
                if (relY >= curY && idx >= 0 && idx < relatedModifiers.size()) {
                    RoleIntroduceScreen.this.navigateToItem(relatedModifiers.get(idx));
                    minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
                    return true;
                }
                curY += relatedModifiers.size() * (ITEM_H + GAP);
            }

            if (!relatedItems.isEmpty()) {
                curY += TITLE_H + GAP;
                int idx = (relY - curY) / (ITEM_H + GAP);
                if (relY >= curY && idx >= 0 && idx < relatedItems.size()) {
                    RoleIntroduceScreen.this.navigateToItem(relatedItems.get(idx));
                    minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
                    return true;
                }
            }

            return false;
        }

        @Override
        public int getScrollOffset() {
            return scrollOffset;
        }

        @Override
        public int getMaxScroll() {
            return maxScroll;
        }

        @Override
        public void setScrollOffset(int offset) {
            this.scrollOffset = Mth.clamp(offset, 0, maxScroll);
        }

        @Override
        public int getContentHeight() {
            return contentHeight;
        }

        @Override
        public void onSwitchAway() {
            // 无需操作
        }

        @Override
        public int getColor() {
            return 0xFFBB88AA;
        }
    }

    private class InitialItemTab implements DetailTab {
        private int scrollOffset = 0;
        private int maxScroll = 0;
        private final ArrayList<ItemStack> entries = new ArrayList<>();
        private List<FormattedCharSequence> headerLines = new ArrayList<>(); // 顶部描述文本
        private static final int ITEM_H = 32;
        private static final int TEXT_GAP = 2;
        private static final int LINE_H = 9 + 2; // 描述行高

        @Override
        public Component getTitle() {
            return Component.translatable("screen.roleintroduce.detail.initial_item");
        }

        @Override
        public boolean isVisible() {
            if (!(selectedRole instanceof SRERole role))
                return false;
            entries.clear();
            entries.addAll(getInitialItems(role));
            return !entries.isEmpty();
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button,
                int contentX, int contentY, int contentW, int contentH) {
            if (button != 0)
                return false;
            Item item = getItemAt(mouseX, mouseY, contentX, contentY, contentW, contentH);
            if (item != null && navigateToItem(item)) {
                minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
                return true;
            }
            return false;
        }

        public Item getItemAt(double mouseX, double mouseY, int x, int y, int w, int h) {
            int headerOffset = headerLines.isEmpty() ? 0 : headerLines.size() * LINE_H + 2;
            int relY = (int) mouseY - y + scrollOffset - headerOffset;
            int idx = relY / ITEM_H;
            if (relY >= 0 && idx >= 0 && idx < entries.size()) {
                return entries.get(idx).getItem();
            }
            return null;
        }

        private ArrayList<ItemStack> getInitialItems(SRERole role) {
            return RoleInitialItems.getInitialItemsForRole(role);
        }

        @Override
        public void render(GuiGraphics g, int x, int y, int w, int h, int mouseX, int mouseY, float partialTick) {
            g.enableScissor(x, y, x + w, y + h);
            int currentY = y - scrollOffset;
            // 绘制顶部描述文本（支持多行自动换行）
            if (headerLines != null && !headerLines.isEmpty()) {
                for (FormattedCharSequence line : headerLines) {
                    if (currentY + LINE_H > y && currentY < y + h) {
                        g.drawString(font, line, x + 4, currentY, 0xFFAAAAAA);
                    }
                    currentY += LINE_H;
                }
                currentY += 2; // 与物品列表的间隔
            }
            int headerOffset = headerLines.isEmpty() ? 0 : headerLines.size() * LINE_H + 2;

            int hoveredIdx = -1;
            if (mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h) {
                int relY = mouseY - y + scrollOffset - headerOffset;
                int idx = relY / ITEM_H;
                if (relY >= 0 && idx >= 0 && idx < entries.size()) {
                    hoveredIdx = idx;
                }
            }
            int itemY = currentY;
            // 绘制物品列表
            for (int i = 0; i < entries.size(); i++) {
                ItemStack stack = entries.get(i);
                if (stack != null && itemY + ITEM_H > y && itemY < y + h) {
                    if (i == hoveredIdx) {
                        g.fill(x, itemY, x + w, itemY + ITEM_H, 0x22FFFFFF);
                    }
                    g.renderItem(stack, x + 10, itemY + (ITEM_H - 16) / 2);
                    Component nameText = stack.getHoverName().copy().withStyle(ChatFormatting.WHITE);
                    Component idText = Component.literal(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString())
                            .withStyle(ChatFormatting.DARK_GRAY);
                    int textX = x + 32;
                    int lineH = font.lineHeight;
                    int blockHeight = lineH * 2 + TEXT_GAP;
                    int blockTop = itemY + (ITEM_H - blockHeight) / 2;
                    g.drawString(font, nameText, textX, blockTop, 0xFFFFFF);
                    g.drawString(font, idText, textX, blockTop + lineH + TEXT_GAP, 0xFFFFFFFF);
                    if (i < entries.size() - 1) {
                        g.fill(x + 4, itemY + ITEM_H - 1, x + w - 4, itemY + ITEM_H, 0x20FFFFFF);
                    }
                }
                itemY += ITEM_H;
            }
            g.disableScissor();

            // 更新最大滚动
            int totalH = getContentHeight();
            maxScroll = Math.max(0, totalH - h);

            // 物品悬停提示（不含描述区域）
            if (mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h) {
                int relY = mouseY - y + scrollOffset - headerOffset;
                if (relY >= 0) {
                    int idx = relY / ITEM_H;
                    if (idx >= 0 && idx < entries.size()) {
                        ItemStack stack = entries.get(idx);
                        if (stack != null && !stack.isEmpty()) {
                            List<Component> tooltipLines;
                            try {
                                TooltipFlag tooltipFlag = minecraft.options.advancedItemTooltips ? TooltipFlag.ADVANCED
                                        : TooltipFlag.NORMAL;
                                Item.TooltipContext tooltipContext = minecraft.level == null ? Item.TooltipContext.EMPTY
                                        : Item.TooltipContext.of(minecraft.level);
                                tooltipLines = stack.getTooltipLines(tooltipContext, minecraft.player,
                                        tooltipFlag);
                            } catch (Exception e) {
                                tooltipLines = List
                                        .of(Component.translatable("screen.roleintroduce.error", e.getMessage()));
                            }
                            g.renderTooltip(font, tooltipLines, stack.getTooltipImage(), mouseX, mouseY);
                        }
                    }
                }
            }
        }

        @Override
        public int getScrollOffset() {
            return scrollOffset;
        }

        @Override
        public int getMaxScroll() {
            return maxScroll;
        }

        @Override
        public void setScrollOffset(int offset) {
            this.scrollOffset = Mth.clamp(offset, 0, maxScroll);
        }

        @Override
        public int getContentHeight() {
            int headerH = headerLines.isEmpty() ? 0 : headerLines.size() * LINE_H + 2;
            return headerH + entries.size() * ITEM_H;
        }

        @Override
        public void onSwitchTo() {
            scrollOffset = 0;
            entries.clear();
            headerLines = null;
            if (selectedRole instanceof SRERole role) {
                entries.addAll(getInitialItems(role));
                // 准备顶部描述文本（从语言文件读取，支持自动换行）
                Component desc = Component.translatable("screen.roleintroduce.detail.initial_item.tip");
                int textW = rightW - PANEL_PAD * 2 - SCROLL_W - 4; // 使用内容区宽度1
                headerLines = font.split(desc, textW);
            }
        }
    }

    /**
     * 导航到一个子项目（可返回上级）
     * 
     * @param item
     * @return
     */
    private boolean navigateToItem(Object item) {
        int index = -1;
        for (int i = 0; i < filteredItems.size(); i++) {
            if (filteredItems.get(i) != null && filteredItems.get(i).equals(item)) {
                index = i;
                break;
            }
        }

        boolean showItemDetails = selectedRole == ModRoles.CHARA && item instanceof Item;
        prevRoleTab.add(activeTabIndex);
        prevRole.add(selectedRole);
        selectedRole = index >= 0 ? filteredItems.get(index) : item;
        // 物品页的第二栏展示 .desc，首栏只展示默认物品栈的提示。
        onSelectionChanged(showItemDetails ? 1 : 0);
        return true;
    }

    private class ShopTab implements DetailTab {
        private int scrollOffset = 0;
        private int maxScroll = 0;
        private final List<ShopEntry> entries = new ArrayList<>();
        private static final int ITEM_H = 32;
        private static final int TEXT_GAP = 2;

        @Override
        public Component getTitle() {
            return Component.translatable("screen.roleintroduce.detail.shop");
        }

        @Override
        public boolean isVisible() {
            if (!(selectedRole instanceof SRERole))
                return false;
            entries.clear();
            entries.addAll(LimitedInventoryScreen.getRoleShopEntries((SRERole) selectedRole));
            return !entries.isEmpty();
        }

        /**
         * 获取鼠标悬停的物品，用于点击跳转
         * 
         * @return 物品的 Item，若未悬停在有效条目上则返回 null
         */
        public Item getItemAt(double mouseX, double mouseY, int x, int y, int w, int h) {
            int relY = (int) mouseY - y + scrollOffset;
            int idx = relY / ITEM_H;
            if (relY >= 0 && idx >= 0 && idx < entries.size()) {
                return entries.get(idx).stack().getItem();
            }
            return null;
        }

        // 在 ShopTab 内部
        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button,
                int contentX, int contentY, int contentW, int contentH) {
            if (button != 0)
                return false;
            Item item = getItemAt(mouseX, mouseY, contentX, contentY, contentW, contentH);
            if (item != null && navigateToItem(item)) {
                minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
                return true;
            }
            return false;
        }

        @Override
        public void render(GuiGraphics g, int x, int y, int w, int h, int mouseX, int mouseY, float partialTick) {
            g.enableScissor(x, y, x + w, y + h);
            int itemY = y - scrollOffset;
            int hoveredIdx = -1;
            if (mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h) {
                int relY = mouseY - y + scrollOffset;
                int idx = relY / ITEM_H;
                if (relY >= 0 && idx >= 0 && idx < entries.size()) {
                    hoveredIdx = idx;
                }
            }
            for (int i = 0; i < entries.size(); i++) {
                ShopEntry entry = entries.get(i);
                if (itemY + ITEM_H > y && itemY < y + h) {
                    ItemStack stack = entry.stack();
                    // 绘制行高亮背景
                    if (i == hoveredIdx) {
                        g.fill(x, itemY, x + w, itemY + ITEM_H, 0x22FFFFFF); // 半透明白色
                    }
                    g.renderItem(stack, x + 10, itemY + (ITEM_H - 16) / 2);
                    Component nameText = stack.getHoverName().copy().withStyle(ChatFormatting.WHITE);
                    Component priceText = Component.translatable("screen.roleintroduce.shop.price", entry.price())
                            .withStyle(ChatFormatting.GOLD);
                    int textX = x + 32;
                    int lineH = font.lineHeight;
                    int blockHeight = lineH * 2 + TEXT_GAP;
                    int blockTop = itemY + (ITEM_H - blockHeight) / 2;
                    g.drawString(font, nameText, textX, blockTop, 0xFFFFFF);
                    g.drawString(font, priceText, textX, blockTop + lineH + TEXT_GAP, 0xFFFF55);
                    if (i < entries.size() - 1) {
                        g.fill(x + 4, itemY + ITEM_H - 1, x + w - 4, itemY + ITEM_H, 0x20FFFFFF);
                    }
                }
                itemY += ITEM_H;
            }
            g.disableScissor();
            int totalH = entries.size() * ITEM_H;
            maxScroll = Math.max(0, totalH - h);
            if (mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h) {
                int relY = mouseY - y + scrollOffset;
                int idx = relY / ITEM_H;
                if (idx >= 0 && idx < entries.size()) {
                    ItemStack stack = entries.get(idx).stack();
                    List<Component> tooltipLines;
                    try {
                        TooltipFlag tooltipFlag = minecraft.options.advancedItemTooltips ? TooltipFlag.ADVANCED
                                : TooltipFlag.NORMAL;
                        Item.TooltipContext tooltipContext = minecraft.level == null ? Item.TooltipContext.EMPTY
                                : Item.TooltipContext.of(minecraft.level);
                        tooltipLines = stack.getTooltipLines(tooltipContext, minecraft.player, tooltipFlag);
                    } catch (Exception e) {
                        tooltipLines = List.of(Component.translatable("screen.roleintroduce.error", e.getMessage()));
                    }
                    g.renderTooltip(font, tooltipLines, stack.getTooltipImage(), mouseX, mouseY);
                }
            }
        }

        @Override
        public int getScrollOffset() {
            return scrollOffset;
        }

        @Override
        public int getMaxScroll() {
            return maxScroll;
        }

        @Override
        public void setScrollOffset(int offset) {
            this.scrollOffset = Mth.clamp(offset, 0, maxScroll);
        }

        @Override
        public int getContentHeight() {
            return entries.size() * ITEM_H;
        }

        @Override
        public void onSwitchTo() {
            scrollOffset = 0;
            entries.clear();
            if (selectedRole instanceof SRERole)
                entries.addAll(LimitedInventoryScreen.getRoleShopEntries((SRERole) selectedRole));
        }
    }

    private void buildTabs() {
        tabs.clear();
        charaDialogue.select(selectedRole == ModRoles.CHARA);
        if (selectedRole == null) {
            return;
        }
        int textW = rightW - PANEL_PAD * 2 - SCROLL_W - 4;

        // 简介
        tabs.add(new AbstractTextTab() {
            private int snowHunterDividerLine = 6;

            @Override
            public Component getTitle() {
                return Component.translatable("screen.roleintroduce.detail.intro");
            }

            @Override
            public boolean isVisible() {
                return true;
            }

            @Override
            public void render(GuiGraphics g, int x, int y, int w, int h, int mouseX, int mouseY, float partialTick) {
                super.render(g, x, y, w, h, mouseX, mouseY, partialTick);
                if (selectedRole == ModRoles.SNOW_HUNTER) {
                    int boxW = SnowHunterIntroWidget.computeBoxWidth(w);
                    int boxX = x + w - boxW - 2;
                    int lineH = getLineHeight();
                    int topAnchor = y - scrollOffset + lineH + 1;
                    int bottomAnchor = y - scrollOffset + snowHunterDividerLine * lineH - 2;
                    int boxH = Mth.clamp(bottomAnchor - topAnchor, 48, 60);
                    int boxY = topAnchor + Math.max(0, (bottomAnchor - topAnchor - boxH) / 2);
                    g.enableScissor(x, y, x + w, y + h);
                    snowHunterIntro.renderShowcaseBox(g, font, boxX, boxY, boxW, boxH, mouseX, mouseY);
                    g.disableScissor();
                }
            }

            @Override
            public boolean mouseClicked(double mouseX, double mouseY, int button,
                    int contentX, int contentY, int contentW, int contentH) {
                if (selectedRole == ModRoles.SNOW_HUNTER
                        && snowHunterIntro.mouseClicked(mouseX, mouseY, button)) {
                    return true;
                }
                return super.mouseClicked(mouseX, mouseY, button, contentX, contentY, contentW, contentH);
            }

            @Override
            protected void prepareLines() {
                lines.clear();
                int dashCount = textW / Math.max(1, font.width("─"));
                String dashes = "─".repeat(dashCount);
                boolean isSnowHunter = selectedRole == ModRoles.SNOW_HUNTER;
                int headerWrapW = isSnowHunter
                        ? Math.max(96, textW - SnowHunterIntroWidget.computeBoxWidth(textW) - 10)
                        : textW;

                // 名称 + ID
                Component nameComp = RoleUtils.getRoleOrModifierOrItemNameWithColor(selectedRole).copy()
                        .withStyle(ChatFormatting.BOLD);
                Component idComp = Component.translatable("screen.roleintroduce.detail.name.id.warp",
                        RoleUtils.getRoleOrModifierOrItemIdentifier(selectedRole).toString())
                        .withStyle(ChatFormatting.DARK_GRAY);
                lines.addAll(font.split(Component.literal("").append(nameComp).append(idComp), textW));

                // 目标
                lines.add(FormattedCharSequence.EMPTY);
                if (selectedRole instanceof SRERole role) {
                    if (role == ModRoles.CHARA) appendCharaText(role.getSimpleDescription(), textW, 1);
                    else lines.addAll(font.split(role.getGoal(), headerWrapW));
                    if (!role.canBeRandomed()) {
                        lines.addAll(font.split(Component.translatable("screen.roleintroduce.role.cant_be_randomed")
                                .withStyle(ChatFormatting.RED), headerWrapW));
                    }
                } else if (selectedRole instanceof Item it) {
                    lines.addAll(font.split(it.getDescription(), textW));
                } else if (selectedRole instanceof SREModifier mod) {
                    lines.addAll(font.split(mod.getName(), textW));
                }

                // 分割线 + 标签
                if (selectedRole != ModRoles.CHARA && selectedRole instanceof SREAbstractInfoClass flagInfoable) {
                    if (isSnowHunter) {
                        // 为右侧 XM-20 展示框预留优雅的垂直对齐空间（确保严格在分割线上方）
                        while (lines.size() < 5) {
                            lines.add(FormattedCharSequence.EMPTY);
                        }
                    } else {
                        lines.add(FormattedCharSequence.EMPTY);
                    }
                    lines.addAll(font.split(Component.translatable("screen.roleintroduce.detail.simple_description")
                            .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD), headerWrapW));
                    snowHunterDividerLine = lines.size();
                    lines.addAll(font.split(Component.literal(dashes).withStyle(ChatFormatting.DARK_GRAY), textW));
                    if (selectedRole == SEModifiers.REFUGEE) appendRefugeeText(flagInfoable.getSimpleDescription(), textW);
                    else lines.addAll(font.split(flagInfoable.getSimpleDescription().copy().withStyle(ChatFormatting.WHITE), textW));
                } else if (selectedRole instanceof Item item) {
                    lines.add(FormattedCharSequence.EMPTY);
                    lines.addAll(font.split(Component.translatable("screen.roleintroduce.detail.simple_description")
                            .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD), textW));
                    lines.addAll(font.split(Component.literal(dashes).withStyle(ChatFormatting.DARK_GRAY), textW));
                    try {

                        TooltipFlag tooltipFlag = minecraft.options.advancedItemTooltips ? TooltipFlag.ADVANCED
                                : TooltipFlag.NORMAL;
                        var itemStack = item.getDefaultInstance();
                        Item.TooltipContext tooltipContext = minecraft.level == null ? Item.TooltipContext.EMPTY
                                : Item.TooltipContext.of(minecraft.level);
                        var tooltipLines = itemStack.getTooltipLines(tooltipContext, minecraft.player,
                                tooltipFlag);
                        for (var l : tooltipLines) {
                            lines.addAll(
                                    font.split(Component.literal("").withStyle(ChatFormatting.WHITE).append(l),
                                            textW));
                        }

                    } catch (Exception e) {
                        lines.addAll(font.split(
                                Component.translatable("screen.roleintroduce.error", e.getMessage())
                                        .withStyle(ChatFormatting.RED),
                                textW));
                    }
                }

                // 分割线 + 标签
                if (selectedRole instanceof SREAbstractInfoClass flagInfoable && !flagInfoable.getFlags().isEmpty()) {
                    lines.add(FormattedCharSequence.EMPTY);
                    lines.addAll(font.split(Component.translatable("screen.roleintroduce.detail.flags")
                            .withStyle(ChatFormatting.DARK_AQUA, ChatFormatting.BOLD), textW));
                    lines.addAll(font.split(Component.literal(dashes).withStyle(ChatFormatting.DARK_GRAY), textW));
                    lines.addAll(font.split(getFlagText(flagInfoable).withStyle(ChatFormatting.WHITE), textW));
                }
            }
        });

        if (selectedRole == ModRoles.CHARA) {
            tabs.add(new CharaRouteTab(true, textW));
            tabs.add(new CharaRouteTab(false, textW));
        } else {
            // 详细介绍
            tabs.add(new AbstractTextTab() {
                @Override
                public Component getTitle() {
                    return Component.translatable("screen.roleintroduce.detail.description");
                }

                @Override
                public boolean isVisible() {
                    return true;
                }

                @Override
                protected void prepareLines() {
                    lines.clear();
                    if (selectedRole != null) {
                        var description = RoleUtils.getRoleOrModifierOrItemDescription(selectedRole).copy().withStyle(ChatFormatting.WHITE);
                        if (selectedRole == SEModifiers.REFUGEE) appendRefugeeText(description, textW);
                        else lines.addAll(font.split(description, textW));
                    }
                }
            });
        }

        tabs.add(new SkillIntroTab());

        // 商店
        tabs.add(new ShopTab());

        // 可能的初始物品
        tabs.add(new InitialItemTab());
        // 小故事
        tabs.add(new AbstractTextTab() {
            @Override
            public Component getTitle() {
                return Component.translatable("screen.roleintroduce.detail.story");
            }

            @Override
            public boolean isVisible() {
                if (selectedRole == null)
                    return false;
                String key = "star.story." + getObjectType(selectedRole) + "." + getObjectPath(selectedRole);
                return Language.getInstance().has(key);
            }

            @Override
            protected void prepareLines() {
                lines.clear();
                String key = "star.story." + getObjectType(selectedRole) + "." + getObjectPath(selectedRole);
                if (Language.getInstance().has(key))
                    lines.addAll(font.split(Component.translatable(key).withStyle(ChatFormatting.WHITE), textW));
            }
        });

        // 设定
        tabs.add(new AbstractTextTab() {
            @Override
            public Component getTitle() {
                return Component.translatable("screen.roleintroduce.detail.settings");
            }

            @Override
            public boolean isVisible() {
                if (selectedRole == null)
                    return false;
                String settingsKey = "star.settings." + getObjectType(selectedRole) + "." + getObjectPath(selectedRole);
                return Language.getInstance().has(settingsKey);
            }

            @Override
            protected void prepareLines() {
                lines.clear();
                String settingsKey = "star.settings." + getObjectType(selectedRole) + "." + getObjectPath(selectedRole);
                if (Language.getInstance().has(settingsKey))
                    lines.addAll(
                            font.split(Component.translatable(settingsKey).withStyle(ChatFormatting.WHITE), textW));
            }
        });
        tabs.add(new RelatedObjectTab());
        // 返回
        tabs.add(new AbstractTextTab() {
            @Override
            public int getColor() {
                return new java.awt.Color(103, 255, 98).getRGB();
            }

            @Override
            public Component getTitle() {
                return Component.translatable("screen.roleintroduce.detail.back_to_role").withStyle(ChatFormatting.BOLD,
                        ChatFormatting.GREEN);
            }

            @Override
            public boolean isVisible() {
                if (selectedRole == null)
                    return false;
                if (prevRole.isEmpty())
                    return false;
                return true;
            }

            @Override
            public boolean canSwitchTo() {
                if (!prevRole.isEmpty()) {
                    selectedRole = prevRole.getLast();
                    if (!prevRoleTab.isEmpty()) {
                        int prevRoleTabN = prevRoleTab.getLast();
                        if (prevRoleTabN >= 0 && prevRoleTabN < tabs.size()) {
                            onSelectionChanged(prevRoleTabN);
                        }
                    }
                    removeAPrevStatus();
                }
                return false;
            }

            @Override
            protected void prepareLines() {
                lines.clear();
                lines.addAll(
                        font.split(Component.translatable("screen.roleintroduce.detail.back_to_role.detail")
                                .withStyle(ChatFormatting.WHITE), textW));
            }
        });
    }

    private void onSelectionChanged(int tab) {
        if (selectedRole == ModRoles.SNOW_HUNTER && lastPlayedIntroRole != ModRoles.SNOW_HUNTER) {
            SnowHunterIntroWidget.playEntryRadarPing();
            snowHunterIntro.reset();
        } else if (selectedRole != ModRoles.SNOW_HUNTER) {
            snowHunterIntro.reset();
        }
        lastPlayedIntroRole = selectedRole;
        buildTabs();
        activeTabIndex = tabs.isEmpty() ? 0 : Mth.clamp(tab, 0, tabs.size() - 1);
        if (!tabs.isEmpty())
            tabs.get(activeTabIndex).onSwitchTo();
    }

    private void onSelectionChanged() {
        onSelectionChanged(0);
    }

    private static MutableComponent getFlagText(SREAbstractInfoClass flagInfoable) {
        return ComponentUtils.formatList(flagInfoable.getFlags(), Component.literal(", "),
                t -> FlagUtils.getFlagName(t));
    }

    private String getObjectPath(Object it) {
        if (it instanceof Item)
            return RoleUtils.getRoleOrModifierOrItemIdentifier(it).toLanguageKey();
        return RoleUtils.getRoleOrModifierOrItemIdentifier(it).getPath();
    }

    private String getObjectType(Object it) {
        if (it instanceof Item)
            return "item";
        if (it instanceof SREModifier)
            return "modifier";
        if (it instanceof SRERole)
            return "role";
        return "unknown";
    }

    // ══════════════════════════════════════════════════════════════════
    // 渲染
    // ══════════════════════════════════════════════════════════════════
    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int revision = ClientRoleRateUpCache.revision();
        if (revision != rateUpRevision) {
            rateUpRevision = revision;
            if (RATE_UP_CATEGORY.equals(currentCategory().labelKey)) {
                selectCategory(selectedCategoryIndex);
            }
        }
        UiSurface.backdrop(g, width, height);
        super.render(g, mouseX, mouseY, partialTick);
        renderLeftPanel(g, mouseX, mouseY);
        renderRightPanel(g, mouseX, mouseY);
        boolean isSmall = this.height <= 300;

        int catBarX = rightX + TOP_BAR_GAP;
        int catBarW = rightW - TOP_BAR_GAP;
        renderCategoryBar(g, mouseX, mouseY, catBarX, topBarY, catBarW, TOP_BAR_H);
        g.drawCenteredString(font, this.title, width / 2, 8, SRETheme.TITLE);
        if (isSmall)
            g.drawCenteredString(font,
                    Component.translatable("screen.roleintroduce.hint"), width / 2,
                    height - 15, SRETheme.MUTED);
        else
            g.drawCenteredString(font,
                    Component.translatable("screen.roleintroduce.hint"), width / 2,
                    height - 24, SRETheme.MUTED);
        renderModeButtons(g, mouseX, mouseY, leftW - PANEL_PAD * 2);
    }

    private boolean isSmallUI() {
        return leftW <= 150;
    }

    // 可重写此方法来定制哪些模式在小 UI 下隐藏
    protected boolean shouldHideModeButton(IntroductionGameMode mode) {
        if ((SREClient.gameComponent == null || !SREClient.gameComponent.isRunning())
                && mode == IntroductionGameMode.CURRENT) {
            return true;
        }
        return isSmallUI() && mode == IntroductionGameMode.MURDER;
    }

    private void renderModeButtons(GuiGraphics g, int mouseX, int mouseY, int maxWidth) {
        IntroductionGameMode[] modes = IntroductionGameMode.values();
        int n = modes.length;
        if (n == 0)
            return;

        // 1. 确定哪些按钮可见
        boolean[] visible = new boolean[n];
        int visibleCount = 0;
        for (int i = 0; i < n; i++) {
            visible[i] = !shouldHideModeButton(modes[i]);
            if (visible[i])
                visibleCount++;
        }
        if (visibleCount == 0)
            return;

        // 2. 计算可见按钮的自然宽度
        int[] naturalW = new int[n];
        int totalNatural = 0;
        for (int i = 0; i < n; i++) {
            if (!visible[i])
                continue;
            naturalW[i] = font.width(Component.translatable(modes[i].labelKey)) + 20;
            totalNatural += naturalW[i];
        }
        int totalGap = MODE_GAP * (visibleCount - 1);
        int totalNaturalWithGap = totalNatural + totalGap;

        // 3. 缩放（若超出可用宽度）
        float scale = 1.0f;
        if (totalNaturalWithGap > maxWidth) {
            int availableForButtons = maxWidth - totalGap;
            scale = availableForButtons > 0 ? (float) availableForButtons / totalNatural : 0;
        }

        // 4. 计算缩放后每个可见按钮的宽度，并记录实际总宽度（用于居中）
        int[] scaledW = new int[n];
        int totalScaledWidth = 0;
        for (int i = 0; i < n; i++) {
            if (!visible[i])
                continue;
            scaledW[i] = (int) (naturalW[i] * scale);
            totalScaledWidth += scaledW[i];
        }
        totalScaledWidth += totalGap;

        // 5. 居中摆放
        int startX = modeButtonX + (maxWidth - totalScaledWidth) / 2;
        int curX = startX;
        int curY = modeButtonY;
        int btnH = modeButtonH;

        for (int i = 0; i < n; i++) {
            if (!visible[i]) {
                modeBtnW[i] = 0; // 标记为不可点击
                continue;
            }
            int btnW = scaledW[i];
            modeBtnX[i] = curX;
            modeBtnW[i] = btnW;

            IntroductionGameMode mode = modes[i];
            String label = Component.translatable(mode.labelKey).getString();
            String truncated = font.plainSubstrByWidth(label, Math.max(4, btnW - 8));
            boolean isActive = (mode == currentMode);
            boolean isHovered = !isActive && isInRect(mouseX, mouseY, curX, curY, btnW, btnH);

            UiSurface.controlCard(g, curX, curY, btnW, btnH,
                    isHovered ? 0.85F : 0.0F, isActive, true, mode.color, 1.0F);
            int textColor = isActive ? SRETheme.TITLE : isHovered ? SRETheme.IVORY : SRETheme.MUTED;
            g.drawCenteredString(font, truncated, curX + btnW / 2, curY + (btnH - font.lineHeight) / 2, textColor);
            curX += btnW + MODE_GAP;
        }
    }

    private void renderLeftPanel(GuiGraphics g, int mouseX, int mouseY) {
        drawPanelBg(g, leftX, panelY, leftW, panelH);

        int areaX = leftX + PANEL_PAD, areaY = panelY + PANEL_PAD;
        int areaW = leftW - PANEL_PAD * 2 - SCROLL_W - 2, areaH = listAreaH();
        g.enableScissor(areaX, areaY, areaX + areaW, areaY + areaH);

        for (int i = 0; i < filteredItems.size(); i++) {
            Object role = filteredItems.get(i);
            int cardY = areaY + i * (CARD_H + CARD_SPACING) - listScrollOffset;
            if (cardY + CARD_H < areaY || cardY > areaY + areaH)
                continue;

            boolean hovered = isInRect(mouseX, mouseY, areaX, cardY, areaW, CARD_H);
            boolean selected = role.equals(selectedRole);
            float anim = hoverAnims.getOrDefault(role, 0f);
            anim = Mth.lerp(0.3f, anim, (hovered && !selected) ? 1f : 0f);
            hoverAnims.put(role, anim);
            renderListCard(g, role, areaX, cardY, areaW, CARD_H, anim, selected);
        }
        g.disableScissor();

        if (filteredItems.isEmpty()) {
            final int lineHeight = font.lineHeight + 4;
            g.drawCenteredString(font,
                    Component.translatable("screen.noellesroles.search.empty").withStyle(ChatFormatting.RED),
                    leftX + leftW / 2, areaY + areaH / 2 - lineHeight - font.lineHeight / 2, 0xFF5555);

            g.drawCenteredString(font,
                    Component.translatable("screen.noellesroles.search.empty.2").withStyle(ChatFormatting.RED),
                    leftX + leftW / 2, areaY + areaH / 2 - font.lineHeight / 2, 0xFF5555);

            g.drawCenteredString(font,
                    Component.translatable("screen.noellesroles.search.empty.3").withStyle(ChatFormatting.RED),
                    leftX + leftW / 2, areaY + areaH / 2 + lineHeight - font.lineHeight / 2, 0xFF5555);
        }

        int sbX = leftX + leftW - PANEL_PAD - SCROLL_W;
        int totalH = Math.max(1, filteredItems.size() * (CARD_H + CARD_SPACING));
        renderVScrollbar(g, sbX, areaY, areaH, listScrollOffset, maxListScroll, totalH, mouseX, mouseY,
                isDraggingListScroll);
    }

    private void renderCategoryBar(GuiGraphics g, int mouseX, int mouseY, int barX, int barY, int barW, int barH) {
        int n = CATEGORIES.size();
        int[] naturalW = new int[n];
        int totalNatural = TAB_GAP * (n - 1);
        for (int i = 0; i < n; i++) {
            naturalW[i] = font.width(Component.translatable(CATEGORIES.get(i).labelKey)) + 10;
            totalNatural += naturalW[i];
        }
        float scale = totalNatural > barW ? (float) barW / totalNatural : 1f;
        int curX = barX;
        for (int i = 0; i < n; i++) {
            int tw = (int) (naturalW[i] * scale);
            tabX[i] = curX;
            tabW[i] = tw;

            boolean active = (i == selectedCategoryIndex);
            boolean hovered = !active && isInRect(mouseX, mouseY, curX, barY, tw, barH);
            int baseColor = CATEGORIES.get(i).activeColor;

            UiSurface.controlCard(g, curX, barY, tw, barH,
                    hovered ? 0.85F : 0.0F, active, true, baseColor, 1.0F);

            String label = Component.translatable(CATEGORIES.get(i).labelKey).getString();
            String truncated = font.plainSubstrByWidth(label, tw - 4);
            int textColor = active ? (baseColor | 0xFF000000) : hovered ? SRETheme.IVORY : SRETheme.MUTED;
            g.drawCenteredString(font, truncated, curX + tw / 2, barY + (barH - font.lineHeight) / 2, textColor);
            curX += tw + TAB_GAP;
        }
    }

    private void renderListCard(GuiGraphics g, Object role, int x, int y, int w, int h, float hover, boolean selected) {
        int rawColor = RoleUtils.getRoleOrModifierColor(role);
        int roleColor = rawColor | 0xFF000000;
        UiSurface.controlCard(g, x, y, w, h, hover, selected, true, roleColor, 1.0F);

        int barW = 3;
        g.fill(x + 1, y + 1, x + 1 + barW, y + h - 1, roleColor);
        g.fillGradient(x + 1 + barW, y + 1, x + 1 + barW + 4, y + h - 1, (rawColor & 0x00FFFFFF) | 0x38000000,
                0x00000000);

        int iconX = x + 1 + barW + 5, iconY = y + (h - ICON_SIZE) / 2;
        if (role instanceof SRERole sreRole) {
            RoleFlagRenderer.drawFramedFlag(g, RoleFlagRenderer.resolveRoleSprite(sreRole),
                    iconX + (ICON_SIZE - 18) / 2, iconY + (ICON_SIZE - 21) / 2, 1, roleColor, 1.0F, false);
        } else {
            g.fill(iconX, iconY, iconX + ICON_SIZE, iconY + ICON_SIZE,
                    SRETheme.blendColors(SRETheme.OBSIDIAN_DEEP, roleColor, 0.22F));
            boolean iconOk = false;
            if (role instanceof Item it) {
                iconOk = true;
                g.renderItem(it.getDefaultInstance(), iconX + 5, iconY + 5);
            } else {
                try {
                    UiSurface.safeBlit(g, getTypeIcon(role), iconX, iconY, ICON_SIZE, ICON_SIZE,
                            0f, 0f, ICON_SIZE, ICON_SIZE, ICON_SIZE, ICON_SIZE);
                    iconOk = true;
                } catch (Exception ignored) {
                }
            }
            if (!iconOk) {
                g.fill(iconX, iconY, iconX + ICON_SIZE, iconY + ICON_SIZE,
                        SRETheme.blendColors(SRETheme.OBSIDIAN, roleColor, 0.50F));
                String initial = RoleUtils.getRoleOrModifierOrItemName(role).getString();
                if (!initial.isEmpty())
                    g.drawCenteredString(font,
                            Component.literal(String.valueOf(initial.charAt(0)).toUpperCase())
                                    .withStyle(ChatFormatting.BOLD),
                            iconX + ICON_SIZE / 2, iconY + (ICON_SIZE - font.lineHeight) / 2, 0xFFFFFF);
            }
            g.renderOutline(iconX, iconY, ICON_SIZE, ICON_SIZE, SRETheme.withAlpha(roleColor, 0.65F));
        }

        int textX = iconX + ICON_SIZE + 5, textMaxW = w - (textX - x) - 6;
        int badgeWidth = renderRateUpBadge(g, role, x + w - 6, y + 5);
        g.drawString(font,
                font.plainSubstrByWidth(RoleUtils.getRoleOrModifierOrItemTypeName(role).getString(),
                        Math.max(0, textMaxW - badgeWidth)),
                textX, y + 5, selected ? SRETheme.GILT : blendColors(SRETheme.MUTED, SRETheme.GOLD, hover), false);

        int nameY = y + 5 + font.lineHeight + 1;
        List<FormattedCharSequence> nameLines = font.split(RoleUtils.getRoleOrModifierOrItemNameWithColor(role),
                textMaxW);
        if (!nameLines.isEmpty())
            g.drawString(font, nameLines.get(0), textX, nameY,
                    selected ? SRETheme.TITLE : (hover > 0.3f ? SRETheme.IVORY : SRETheme.BODY), selected);

        Component subText = getCardSubText(role);
        if (subText != null) {
            int subColor = 0xFFFFFFFF;
            var tc = subText.getStyle().getColor();
            if (tc != null)
                subColor = new java.awt.Color(tc.getValue()).getRGB();
            g.drawString(font, font.plainSubstrByWidth(subText.getString(), textMaxW), textX,
                    nameY + font.lineHeight + 1, subColor, false);
        }

        // 雪原猎手卡片右侧居中光学狙击镜徽章
        if (role == ModRoles.SNOW_HUNTER) {
            int nameW = font.width(RoleUtils.getRoleOrModifierOrItemName(role));
            int subW = subText != null ? font.width(subText.getString()) : 0;
            int textRight = textX + Math.max(nameW, subW);
            int availRight = x + w - 8 - (selected ? 3 : 0);
            if (availRight - textRight >= 20) {
                float scopeCx = textRight + Math.min(18.0F, (availRight - textRight) * 0.46F);
                float scopeCy = y + h * 0.5F;
                SnowHunterIntroWidget.drawScopeBadge(g, scopeCx, scopeCy, 8.2F,
                        selected ? 1.0F : Math.max(0.25F, hover));
            }
        }

        if (selected) {
            int indX = x + w - 4;
            g.fill(indX, y + 3, indX + 3, y + h - 3, blendColors(roleColor, SRETheme.GILT, 0.55f));
        }
        if (isItemDisabled(role)) {
            g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0x88000000);
            g.renderOutline(x, y, w, h, SRETheme.SIGNAL);
        }
    }

    private boolean isItemDisabled(Object role) {
        if (role instanceof SRERole r)
            return SREDisableManager.isRoleDisabled(r);
        if (role instanceof SREModifier m)
            return SREDisableManager.isModifierDisabled(m);
        return false;
    }

    private Component getCardSubText(Object role) {
        if (role instanceof SRERole r) {
            return RoleUtils.getTeamName(r);
        }
        return Component.literal("");
    }

    private int renderRateUpBadge(GuiGraphics g, Object entry, int right, int y) {
        int rate = ClientRoleRateUpCache.activeRate(entry);
        if (rate <= 0) {
            return 0;
        }
        Component label = Component.translatable("gui.sre.role_rate_up.badge", rate);
        int width = font.width(label) + 8;
        UiSurface.roundRect(g, right - width, y - 2, right, y + font.lineHeight + 2,
                UiSurface.RADIUS_CHIP, SRETheme.blendColors(SRETheme.OBSIDIAN, SRETheme.GOLD, 0.24F));
        UiSurface.roundBorder(g, right - width, y - 2, right, y + font.lineHeight + 2,
                UiSurface.RADIUS_CHIP, 1, SRETheme.GOLD);
        g.drawString(font, label, right - width + 4, y, SRETheme.GILT, false);
        return width + 4;
    }

    // 辅助方法：获取标签栏和内容区域坐标
    private int getDetailTabBarTop() {
        return panelY + BANNER_H + PANEL_PAD;
    }

    private int getRightContentTop() {
        return getDetailTabBarTop() + DETAIL_TAB_H + 6; // 6px 上边距
    }

    private int getRightContentHeight() {
        int available = panelY + panelH - getRightContentTop() - PANEL_PAD;
        return available - charaDialogue.reserve(available);
    }

    private void renderRightPanel(GuiGraphics g, int mouseX, int mouseY) {
        updateRefugee();
        charaDialogue.select(selectedRole == ModRoles.CHARA);
        drawPanelBg(g, rightX, panelY, rightW, panelH);

        if (selectedRole == null) {
            g.drawCenteredString(font,
                    Component.translatable("screen.roleintroduce.select_hint").withStyle(ChatFormatting.GRAY),
                    rightX + rightW / 2, panelY + panelH / 2, 0x9E8B6E);
            return;
        }

        int rawColor = RoleUtils.getRoleOrModifierColor(selectedRole);
        // 左半：保持不变
        g.fillGradient(rightX + 1, panelY + 1, rightX + rightW / 2, panelY + BANNER_H,
                (rawColor & 0x00FFFFFF) | 0xCC000000, (rawColor & 0x00FFFFFF) | 0x44000000);

        // 右半：使用二维渐变，水平从左到右渐变为透明，垂直保留层次
        int centerX = rightX + rightW / 2;
        int rightEdge = rightX + rightW - 1;
        int topY = panelY + 1;
        int bottomY = panelY + BANNER_H;

        int colorTopLeft = (rawColor & 0x00FFFFFF) | 0xCC000000; // 高透明度（顶部）
        int colorBottomLeft = (rawColor & 0x00FFFFFF) | 0x44000000; // 低透明度（底部）
        int colorTransparent = 0x00000000; // 完全透明

        fillGradient2D(g,
                centerX, topY, rightEdge, bottomY,
                colorTopLeft, // 左上角：与左半顶部一致
                colorTransparent, // 右上角：透明
                colorBottomLeft, // 左下角：与左半底部一致
                colorTransparent // 右下角：透明
        );

        int bIconSize = BANNER_H - 6;
        int bIconX = rightX + PANEL_PAD, bIconY = panelY + 3;
        if (selectedRole instanceof SRERole sreRole) {
            RoleFlagRenderer.drawFramedFlag(g, RoleFlagRenderer.resolveRoleSprite(sreRole),
                    bIconX + 1, panelY + 2, 1, rawColor | 0xFF000000, 1.0F, false);
        } else {
            g.fill(bIconX, bIconY, bIconX + bIconSize, bIconY + bIconSize,
                    SRETheme.blendColors(SRETheme.OBSIDIAN_DEEP, rawColor | 0xFF000000, 0.28F));
            if (selectedRole instanceof Item it) {
                g.renderItem(it.getDefaultInstance(), bIconX + (bIconSize - 16) / 2, bIconY + (bIconSize - 16) / 2);
            } else {
                try {
                    UiSurface.safeBlit(g, getTypeIcon(selectedRole), bIconX, bIconY, bIconSize, bIconSize,
                            0f, 0f, bIconSize, bIconSize, bIconSize, bIconSize);
                } catch (Exception ignored) {
                    String s = RoleUtils.getRoleOrModifierOrItemName(selectedRole).getString();
                    if (!s.isEmpty())
                        g.drawCenteredString(font,
                                Component.literal(String.valueOf(s.charAt(0)).toUpperCase()).withStyle(ChatFormatting.BOLD),
                                bIconX + bIconSize / 2, bIconY + (bIconSize - font.lineHeight) / 2, 0xFFFFFF);
                }
            }
            g.renderOutline(bIconX, bIconY, bIconSize, bIconSize, SRETheme.withAlpha(rawColor | 0xFF000000, 0.72F));
        }

        Component nameLine = Component.translatable("gui.roleintroduce.right.warp",
                RoleUtils.getRoleOrModifierOrItemTypeName(selectedRole).withStyle(ChatFormatting.BOLD,
                        ChatFormatting.AQUA),
                RoleUtils.getRoleOrModifierOrItemName(selectedRole));
        int nameX = bIconX + bIconSize + 5;
        int nameY = panelY + (BANNER_H - font.lineHeight) / 2;
        int badgeRight = rightX + rightW - PANEL_PAD;
        int badgeWidth = renderRateUpBadge(g, selectedRole, badgeRight, nameY);
        g.enableScissor(nameX, panelY, Math.max(nameX, badgeRight - badgeWidth), panelY + BANNER_H);
        try {
            if (selectedRole == ModRoles.CHARA && CharaUiMeta.isIntroHeaderTampered()) {
                g.drawString(font, CharaFont.text(CharaUiMeta.tamperIntroHeader(nameLine.getString())),
                        nameX, nameY, 0xFFFF243C, true);
            } else {
                g.drawString(font, nameLine, nameX, nameY, 0xFFFFFF, true);
            }

            if (isItemDisabled(selectedRole)) {
                g.drawString(font, Component.translatable("screen.roleintroduce.disabled").withStyle(ChatFormatting.RED),
                        nameX + font.width(nameLine) + 5, nameY, 0xFFFFFF, true);
            } else if (selectedRole == ModRoles.SNOW_HUNTER) {
                // 雪原猎手标题栏文字旁居中光学狙击镜徽章
                float scopeCx = nameX + font.width(nameLine) + 14.0F;
                float scopeCy = panelY + BANNER_H * 0.5F;
                if (scopeCx + 10.0F < badgeRight - badgeWidth) {
                    SnowHunterIntroWidget.drawScopeBadge(g, scopeCx, scopeCy, 7.6F, 1.0F);
                }
            }
        } finally {
            g.disableScissor();
        }

        int tabBarH = DETAIL_TAB_H;
        int contentY = getRightContentTop();
        int contentH = getRightContentHeight();

        renderDetailTabBar(g, mouseX, mouseY, rightX + PANEL_PAD, getDetailTabBarTop(), rightW - PANEL_PAD * 2,
                tabBarH);

        lastPeaceRowY = Integer.MIN_VALUE;
        renderDetailContent(g, mouseX, mouseY, contentY, contentH);
        charaDialogue.render(g, rightX, contentY, rightW, contentH, lastPeaceRowY, mouseX, mouseY);
    }

    private void renderDetailContent(GuiGraphics g, int mouseX, int mouseY, int contentY, int contentH) {
        if (activeTabIndex >= 0 && activeTabIndex < tabs.size()) {
            DetailTab currentTab = tabs.get(activeTabIndex);
            int contentWidth = rightW - PANEL_PAD * 2 - SCROLL_W - 2;
            currentTab.render(g, rightX + PANEL_PAD, contentY, contentWidth, contentH, mouseX, mouseY, 0);
            int sbX = rightX + rightW - PANEL_PAD - SCROLL_W;
            renderVScrollbar(g, sbX, contentY, contentH, currentTab.getScrollOffset(), currentTab.getMaxScroll(),
                    currentTab.getContentHeight(), mouseX, mouseY, isDraggingDetailScroll);
        }
    }

    private void renderDetailTabBar(GuiGraphics g, int mouseX, int mouseY, int barX, int barY, int barW, int barH) {
        int visibleCount = 0;
        for (DetailTab tab : tabs)
            if (tab.isVisible())
                visibleCount++;
        if (visibleCount == 0)
            return;

        int gap = DETAIL_TAB_GAP;
        int totalGap = gap * (visibleCount - 1);
        int btnW = (barW - totalGap) / visibleCount;
        int curX = barX;
        for (int i = 0; i < tabs.size(); i++) {
            DetailTab tab = tabs.get(i);
            if (!tab.isVisible())
                continue;

            boolean active = (i == activeTabIndex);
            boolean hovered = !active && isInRect(mouseX, mouseY, curX, barY, btnW, barH);
            int baseColor = tab.getColor();
            UiSurface.controlCard(g, curX, barY, btnW, barH,
                    hovered ? 0.85F : 0.0F, active, true, baseColor, 1.0F);

            Component title = tab.getTitle();
            Component truncated = substrByWidth(title, btnW - 4);
            int textColor = active ? SRETheme.TITLE : hovered ? SRETheme.IVORY : SRETheme.MUTED;
            g.drawCenteredString(font, truncated, curX + btnW / 2, barY + (barH - font.lineHeight) / 2, textColor);
            curX += btnW + gap;
        }
    }

    /**
     * 截断 Component 使其渲染宽度不超过 maxWidth，保留样式和兄弟顺序。
     * 在截断处末尾添加省略号（如果发生了截断）。
     */
    private Component substrByWidth(Component component, int maxWidth) {
        if (maxWidth <= 0) {
            return Component.empty();
        }
        // 先计算整个组件的宽度，如果不需要截断就直接返回
        int fullWidth = font.width(component);
        if (fullWidth <= maxWidth) {
            return component;
        }

        // 扁平化组件为样式文本片段列表
        List<Component> parts = new ArrayList<>();
        component.visit((style, text) -> {
            if (!text.isEmpty()) {
                parts.add(Component.literal(text).withStyle(style));
            }
            return Optional.empty();
        }, Style.EMPTY);

        // 计算省略号（使用最后一个片段的样式，如果有的话）
        Component ellipsisComponent = parts.isEmpty() ? Component.literal("...")
                : Component.literal("...").withStyle(parts.get(parts.size() - 1).getStyle());
        int ellipsisWidth = font.width(ellipsisComponent);

        MutableComponent result = Component.empty();
        int accumulated = 0;
        boolean truncated = false;

        for (Component part : parts) {
            int partWidth = font.width(part);
            if (accumulated + partWidth <= maxWidth) {
                result.append(part);
                accumulated += partWidth;
            } else {
                // 需要截断当前片段
                int remaining = maxWidth - accumulated;
                if (remaining > 0) {
                    String text = part.getString();
                    Style style = part.getStyle();
                    if (remaining >= ellipsisWidth) {
                        String trimmed = font.plainSubstrByWidth(text, remaining - ellipsisWidth);
                        result.append(Component.literal(trimmed + "...").withStyle(style));
                    } else {
                        result.append(Component.literal("...").withStyle(style));
                    }
                }
                truncated = true;
                break;
            }
        }

        return truncated ? result : component;
    }

    // ══════════════════════════════════════════════════════════════════
    // 焦点切换
    // ══════════════════════════════════════════════════════════════════
    private void setFocusArea(FocusArea area) {
        if (currentFocusArea == area)
            return;
        if (currentFocusArea == FocusArea.SEARCH)
            searchWidget.setFocused(false);
        currentFocusArea = area;
        if (area == FocusArea.SEARCH)
            searchWidget.setFocused(true);
    }

    // ══════════════════════════════════════════════════════════════════
    // 鼠标事件
    // ══════════════════════════════════════════════════════════════════
    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (selectedRole == ModRoles.CHARA && charaDialogue.click(mx, my, button)) return true;
        if (button == 0) {
            if (modeBtnX != null && modeBtnW != null) {
                for (int i = 0; i < modeBtnX.length; i++) {
                    int btnX = modeBtnX[i], btnW = modeBtnW[i];
                    if (btnW > 0 && isInRect((int) mx, (int) my, btnX, modeButtonY, btnW, modeButtonH)) {
                        IntroductionGameMode clickedMode = IntroductionGameMode.values()[i];
                        this.minecraft.getSoundManager()
                                .play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
                        if (clickedMode == IntroductionGameMode.FILTER)
                            openFilterScreen();
                        else if (clickedMode == IntroductionGameMode.CURRENT) {
                            if (minecraft.player != null && SREClient.gameComponent != null
                                    && SREClient.gameComponent.getRole(minecraft.player) != null) {
                                refreshFilter(clickedMode);
                            }
                        } else if (currentMode != clickedMode) {
                            refreshFilter(clickedMode);
                        }
                        setFocusArea(FocusArea.MODE_BUTTONS);
                        return true;
                    }
                }
            }

            for (int i = 0; i < CATEGORIES.size(); i++) {
                if (tabW[i] > 0 && isInRect((int) mx, (int) my, tabX[i], topBarY, tabW[i], TOP_BAR_H)) {
                    if (selectedCategoryIndex != i) {
                        this.minecraft.getSoundManager()
                                .play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
                        selectCategory(i);
                    }
                    setFocusArea(FocusArea.CATEGORY_BAR);
                    return true;
                }
            }

            if (selectedRole != null) {
                int tabBarY = getDetailTabBarTop(), tabBarH = DETAIL_TAB_H;
                int tabXStart = rightX + PANEL_PAD, tabWTotal = rightW - PANEL_PAD * 2;
                int visibleCount = (int) tabs.stream().filter(DetailTab::isVisible).count();
                if (visibleCount > 0) {
                    int gap = DETAIL_TAB_GAP, totalGap = gap * (visibleCount - 1);
                    int btnW = (tabWTotal - totalGap) / visibleCount;
                    int curX = tabXStart;
                    for (int i = 0; i < tabs.size(); i++) {
                        DetailTab tab = tabs.get(i);
                        if (!tab.isVisible())
                            continue;
                        if (isInRect((int) mx, (int) my, curX, tabBarY, btnW, tabBarH)) {
                            if (activeTabIndex != i) {
                                this.minecraft.getSoundManager()
                                        .play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
                                if (!tabs.get(i).canSwitchTo()) {
                                    return true;
                                }
                                tabs.get(activeTabIndex).onSwitchAway();
                                activeTabIndex = i;
                                tabs.get(activeTabIndex).onSwitchTo();
                            }
                            setFocusArea(FocusArea.RIGHT_TABS);
                            return true;
                        }
                        curX += btnW + gap;
                    }
                }
            }

            int areaX = leftX + PANEL_PAD, areaY = panelY + PANEL_PAD;
            int areaW = leftW - PANEL_PAD * 2 - SCROLL_W - 2, areaH = listAreaH();
            if (isInRect((int) mx, (int) my, areaX, areaY, areaW, areaH)) {
                for (int i = 0; i < filteredItems.size(); i++) {
                    int cardY = areaY + i * (CARD_H + CARD_SPACING) - listScrollOffset;
                    if (isInRect((int) mx, (int) my, areaX, cardY, areaW, CARD_H)) {
                        Object clicked = filteredItems.get(i);
                        boolean switchedToSnowHunter = clicked == ModRoles.SNOW_HUNTER && selectedRole != ModRoles.SNOW_HUNTER;
                        selectedRole = clicked;
                        clearPrevStatus();
                        onSelectionChanged();
                        if (!switchedToSnowHunter) {
                            this.minecraft.getSoundManager()
                                    .play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
                        }
                        setFocusArea(FocusArea.LEFT_LIST);
                        return true;
                    }
                }
                setFocusArea(FocusArea.LEFT_LIST);
                return true;
            }

            int lsbX = leftX + leftW - PANEL_PAD - SCROLL_W;
            if (isInRect((int) mx, (int) my, lsbX, areaY, SCROLL_W, areaH) && maxListScroll > 0) {
                isDraggingListScroll = true;
                dragListStartY = my;
                dragListStartOffset = listScrollOffset;
                setFocusArea(FocusArea.LEFT_LIST);
                return true;
            }

            if (activeTabIndex >= 0 && activeTabIndex < tabs.size()) {
                int contentY = getRightContentTop();
                int contentH = getRightContentHeight();
                int rsbX = rightX + rightW - PANEL_PAD - SCROLL_W;
                if (isInRect((int) mx, (int) my, rsbX, contentY, SCROLL_W, contentH)
                        && tabs.get(activeTabIndex).getMaxScroll() > 0) {
                    isDraggingDetailScroll = true;
                    dragDetailStartY = my;
                    dragDetailStartOffset = tabs.get(activeTabIndex).getScrollOffset();
                    setFocusArea(FocusArea.RIGHT_TABS);
                    return true;
                }
            }

            if (isInRect((int) mx, (int) my, leftX, topBarY, leftW - 2, TOP_BAR_H))
                setFocusArea(FocusArea.SEARCH);

            if (activeTabIndex >= 0 && activeTabIndex < tabs.size()) {
                DetailTab tab = tabs.get(activeTabIndex);
                int contentX = rightX + PANEL_PAD;
                int contentY = getRightContentTop();
                int contentW = rightW - PANEL_PAD * 2 - SCROLL_W - 2;
                int contentH = getRightContentHeight();
                if (isInRect((int) mx, (int) my, contentX, contentY, contentW, contentH)) {
                    if (tab.mouseClicked(mx, my, button, contentX, contentY, contentW, contentH)) {
                        return true;
                    }
                }
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    private void openFilterScreen() {
        LinkedHashMap<String, Component> optionMap = new LinkedHashMap<>();
        optionMap.put("inner.enable", Component.translatable("screen.roleintroduce.flag.inner.enable"));
        optionMap.put("inner.disable", Component.translatable("screen.roleintroduce.flag.inner.disable"));
        for (var it : FlagUtils.getAllFlagsSorted())
            optionMap.put(it, FlagUtils.getFlagName(it));
        FilterSelectionScreen screen = FilterSelectionScreen.builder(this)
                .title(Component.translatable("screen.filter_selection.title"))
                .subtitle(Component.translatable("screen.filter_selection.tip"))
                .options(optionMap).multiSelect(true).defaultSelections(filterFlags)
                .callback(selected -> {
                    filterFlags.clear();
                    filterFlags.addAll(selected);
                    refreshFilter(IntroductionGameMode.FILTER);
                })
                .build();
        screen.show(this.minecraft);
    }

    private void selectCategory(int index) {
        selectedCategoryIndex = index;
        listScrollOffset = 0;
        refreshFilter();
        if (!filteredItems.contains(selectedRole)) {
            clearPrevStatus();
            selectedRole = filteredItems.isEmpty() ? null : filteredItems.get(0);
            onSelectionChanged();
        }
    }

    public void refreshFilter(IntroductionGameMode clickedMode) {
        clearPrevStatus();
        currentMode = clickedMode;
        listScrollOffset = 0;
        refreshFilter();
        if (selectedRole != null && !filteredItems.contains(selectedRole)) {
            selectedRole = filteredItems.isEmpty() ? null : filteredItems.get(0);
            onSelectionChanged();
        }
    }

    @SuppressWarnings("unused")
    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (isDraggingListScroll && maxListScroll > 0) {
            int areaH = listAreaH();
            int totalH = Math.max(1, filteredItems.size() * (CARD_H + CARD_SPACING));
            int thumbH = Math.max(SCROLL_MIN_THUMB, (int) (areaH * Math.min(1f, (float) areaH / totalH)));
            double trackH = areaH - thumbH;
            if (trackH > 0)
                listScrollOffset = Mth.clamp(
                        (int) (dragListStartOffset + (my - dragListStartY) / trackH * maxListScroll), 0, maxListScroll);
            return true;
        }
        if (isDraggingDetailScroll && !tabs.isEmpty() && activeTabIndex < tabs.size()) {
            DetailTab tab = tabs.get(activeTabIndex);
            if (tab.getMaxScroll() > 0) {
                int contentY = getRightContentTop();
                int contentH = getRightContentHeight();
                int totalH = tab.getContentHeight();
                int thumbH = Math.max(SCROLL_MIN_THUMB, (int) (contentH * Math.min(1f, (float) contentH / totalH)));
                double trackH = contentH - thumbH;
                if (trackH > 0)
                    tab.setScrollOffset(
                            (int) (dragDetailStartOffset + (my - dragDetailStartY) / trackH * tab.getMaxScroll()));
            }
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        isDraggingListScroll = isDraggingDetailScroll = false;
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
        if (mx >= leftX && mx < leftX + leftW && my >= panelY && my < panelY + panelH) {
            listScrollOffset = Mth.clamp((int) (listScrollOffset - scrollY * (CARD_H + CARD_SPACING)), 0,
                    maxListScroll);
            return true;
        }
        if (mx >= rightX && mx < rightX + rightW && my >= panelY && my < panelY + panelH) {
            if (!tabs.isEmpty() && activeTabIndex < tabs.size()) {
                DetailTab tab = tabs.get(activeTabIndex);
                int contentY = getRightContentTop();
                int contentH = getRightContentHeight();
                int areaX = rightX + PANEL_PAD;
                int areaW = rightW - PANEL_PAD * 2 - SCROLL_W - 2;
                if (mx >= areaX && mx < areaX + areaW && my >= contentY && my < contentY + contentH) {
                    tab.setScrollOffset(tab.getScrollOffset() - (int) (scrollY * (font.lineHeight + 2) * 3));
                    return true;
                }
            }
        }
        return super.mouseScrolled(mx, my, scrollX, scrollY);
    }

    // ══════════════════════════════════════════════════════════════════
    // 键盘事件
    // ══════════════════════════════════════════════════════════════════
    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == 258) {
            boolean forward = !hasShiftDown();
            FocusArea[] vals = FocusArea.values();
            int ord = currentFocusArea.ordinal();
            int nextOrd = forward ? (ord + 1) % vals.length : (ord - 1 + vals.length) % vals.length;
            setFocusArea(vals[nextOrd]);
            return true;
        }

        if (keyCode == 266 || keyCode == 267) {
            List<Integer> visibleIndices = new ArrayList<>();
            for (int i = 0; i < tabs.size(); i++)
                if (tabs.get(i).isVisible())
                    visibleIndices.add(i);
            if (!visibleIndices.isEmpty()) {
                int currentIdx = visibleIndices.indexOf(activeTabIndex);
                if (currentIdx == -1)
                    currentIdx = 0;
                int delta = keyCode == 266 ? -1 : 1;
                int newPos = Math.floorMod(currentIdx + delta, visibleIndices.size());
                int newActiveTabIndex = visibleIndices.get(newPos);
                if (newActiveTabIndex != activeTabIndex) {
                    if (!tabs.get(newActiveTabIndex).canSwitchTo()) {
                        return true;
                    }
                    tabs.get(activeTabIndex).onSwitchAway();
                    activeTabIndex = newActiveTabIndex;
                    tabs.get(activeTabIndex).onSwitchTo();
                    setFocusArea(FocusArea.RIGHT_TABS);
                }
            }
            return true;
        }

        if (keyCode == 265 || keyCode == 264) {
            int idx = filteredItems.indexOf(selectedRole) + (keyCode == 265 ? -1 : 1);
            idx = Mth.clamp(idx, 0, filteredItems.size() - 1);
            if (idx >= 0 && idx < filteredItems.size()) {
                clearPrevStatus();
                selectedRole = filteredItems.get(idx);
                onSelectionChanged();
                int cardY = idx * (CARD_H + CARD_SPACING);
                if (cardY < listScrollOffset)
                    listScrollOffset = cardY;
                else if (cardY + CARD_H > listScrollOffset + listAreaH())
                    listScrollOffset = cardY + CARD_H - listAreaH();
                listScrollOffset = Mth.clamp(listScrollOffset, 0, maxListScroll);
            }
            return true;
        }

        if (keyCode == 263 || keyCode == 262) {
            if (currentFocusArea == FocusArea.SEARCH) {
                // let EditBox handle
            } else if (currentFocusArea == FocusArea.MODE_BUTTONS) {
                int currentModeIndex = currentMode.ordinal();
                int delta = keyCode == 263 ? -1 : 1;
                int newIndex = Mth.clamp(currentModeIndex + delta, 0, IntroductionGameMode.values().length - 1);
                IntroductionGameMode newMode = IntroductionGameMode.values()[newIndex];
                if (newMode == IntroductionGameMode.FILTER)
                    openFilterScreen();
                else if (newMode != currentMode)
                    refreshFilter(newMode);
                return true;
            } else {
                int newIdx = Mth.clamp(selectedCategoryIndex + (keyCode == 263 ? -1 : 1), 0, CATEGORIES.size() - 1);
                if (newIdx != selectedCategoryIndex) {
                    selectCategory(newIdx);
                }
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    // ══════════════════════════════════════════════════════════════════
    // 工具
    // ══════════════════════════════════════════════════════════════════
    private static boolean isInRect(int px, int py, int x, int y, int w, int h) {
        return px >= x && px < x + w && py >= y && py < y + h;
    }

    private static int blendColors(int c1, int c2, float t) {
        if (t <= 0f)
            return c1;
        if (t >= 1f)
            return c2;
        int r = (int) (((c1 >> 16) & 0xFF) + (((c2 >> 16) & 0xFF) - ((c1 >> 16) & 0xFF)) * t);
        int g = (int) (((c1 >> 8) & 0xFF) + (((c2 >> 8) & 0xFF) - ((c1 >> 8) & 0xFF)) * t);
        int b = (int) ((c1 & 0xFF) + ((c2 & 0xFF) - (c1 & 0xFF)) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private void drawPanelBg(GuiGraphics g, int x, int y, int w, int h) {
        UiSurface.obsidianPanel(g, x, y, w, h, SRETheme.GOLD, 1.0F);
    }

    private void renderVScrollbar(GuiGraphics g, int x, int y, int h,
            int scrollOffset, int maxScroll, int totalContentH,
            int mouseX, int mouseY, boolean dragging) {
        if (maxScroll <= 0)
            return;

        float ratio = Math.min(1f, (float) h / Math.max(1, totalContentH));
        int thumbH = Math.max(SCROLL_MIN_THUMB, (int) (h * ratio));
        int thumbY = y + (int) ((h - thumbH) * ((float) scrollOffset / maxScroll));
        boolean hl = dragging || isInRect(mouseX, mouseY, x, thumbY, SCROLL_W, thumbH);
        UiSurface.scrollbar(g, x + Math.max(0, (SCROLL_W - UiSurface.SCROLL_WIDTH) / 2), y, h, thumbY, thumbH, hl);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
    }
}
