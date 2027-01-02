package org.agmas.noellesroles.client.screen;

import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.client.gui.screen.StickerEditorScreen;
import io.wifi.starrailexpress.content.sticker.StickerHelper;
import io.wifi.starrailexpress.cca.CS2InventoryComponent;
import io.wifi.starrailexpress.cca.SREPlayerSkinsComponent;
import io.wifi.starrailexpress.client.data.ClientPlayerDataCache;
import io.wifi.starrailexpress.client.gui.screen.ingame.MenuHubScreen;
import io.wifi.starrailexpress.client.render.entity.BackFeatureRenderer;
import io.wifi.starrailexpress.client.render.entity.HatFeatureRenderer;
import io.wifi.starrailexpress.client.util.SkinAssetIndex;
import io.wifi.starrailexpress.content.musicbox.MusicBox;
import io.wifi.starrailexpress.content.musicbox.MusicBoxPlayerComponent;
import io.wifi.starrailexpress.content.musicbox.MusicBoxRegistry;
import io.wifi.starrailexpress.data.PlayerEconomyManager;
import io.wifi.starrailexpress.index.SREDataComponentTypes;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.network.CardTradePayload;
import io.wifi.starrailexpress.progression.ProgressionState.FactionCardType;
import io.wifi.starrailexpress.util.ItemSkinManager;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.agmas.noellesroles.cs2.CS2SkinInfo;
import org.agmas.noellesroles.cs2.network.DestroyWarehouseItemC2SPayload;
import org.agmas.noellesroles.cs2.network.EquipMusicBoxC2SPayload;
import org.agmas.noellesroles.cs2.network.EquipSkinC2SPayload;
import org.agmas.noellesroles.cs2.network.ToggleFavoriteC2SPayload;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 复古列车 · 老式火车票质感仓库界面。
 * <p>
 * 整体居中展示：
 * <ul>
 *     <li>左侧：物品分类存根栏 + 今日职业卡使用次数凭证；</li>
 *     <li>中间：对应分类的仓库物品车票网格（左键选中/使用，右键快捷装备，F 键收藏，双击箱子看奖池）；</li>
 *     <li>右侧：仅在点击【刀 / 左轮手枪 / 帽子】分类或选中刀皮/枪皮/帽子时平滑滑出的 3D 小人实时预览舱，
 *         支持拖拽旋转视角与一键装备/卸下，装备瞬间带邮戳盖章反馈。</li>
 * </ul>
 * </p>
 */
public class CS2WarehouseScreen extends Screen {

    /** 客户端开箱锁，防止重复发送请求 */
    public static boolean isBoxOpening = false;

    /** 待预览的箱子 ID（双击时设置，收到服务端响应后清除） */
    private static String pendingPreviewBoxId = null;

    public static String getPendingPreviewBoxId() {
        return pendingPreviewBoxId;
    }

    public static void clearPendingPreviewBoxId() {
        pendingPreviewBoxId = null;
    }

    // 原始品质色匹配表（用于从 ItemSkinManager.Skin.getColor() 反查品质等级 0~6）
    private static final int[] RAW_QUALITY_COLORS = {
            0xFFEEEEEE, // 0: common
            0xFF33FF55, // 1: uncommon
            0xFFAAAAFF, // 2: rare
            0xFFAA55FF, // 3: epic
            0xFFFFAA55, // 4: legendary
            0xFFFF3F3F, // 5: unbelievable
            0xFF8B7A2E, // 6: legacy 传承
    };

    private enum Category { ALL, STICKERS, BOXES, KNIFE, REVOLVER, BAT, GRENADE, HAT, BACK, MUSIC, CARDS, TITLE }

    private StickerEditorScreen stickerPanel;
    private Category stickerReturnCategory = Category.ALL;
    private String stickerReturnSkin;
    private int stickerReturnScroll;
    private Category selectedCategory = Category.ALL;

    private static final Category[] CATEGORY_ORDER = {
            Category.ALL, Category.STICKERS, Category.BOXES, Category.KNIFE, Category.REVOLVER,
            Category.BAT, Category.GRENADE, Category.HAT, Category.BACK, Category.MUSIC,
            Category.CARDS, Category.TITLE
    };
    private static final String[] CATEGORY_LABELS = {
            "全部藏品", "贴纸", "箱子 / 钥匙", "刀皮", "左轮枪皮", "棒球棍", "手雷",
            "帽子", "背饰", "音乐盒", "职业卡", "称号"
    };

    private static final FactionCardType[] CARD_DISPLAY_ORDER = {
            FactionCardType.KILLER, FactionCardType.CIVILIAN,
            FactionCardType.NEUTRAL, FactionCardType.NEUTRAL_FOR_KILLER
    };

    // ==================== 数据状态 ====================

    private final List<WarehouseItem> items = new ArrayList<>();
    private WarehouseItem hoveredItem = null;
    private WarehouseItem selectedItem = null;
    private int selectedIndex = -1;
    private long lastClickTime = 0L;
    private String lastClickItemId = null;

    /** 本地未确认的收藏状态覆盖 */
    private final Map<String, Boolean> pendingFavorites = new ConcurrentHashMap<>();
    /** 卡片平滑悬停进度（key = index） */
    private final Map<Integer, Float> cardHoverAnim = new HashMap<>();

    // ==================== 居中车票布局 ====================

    private int ticketX, ticketY, ticketW, ticketH;
    private int headerH = 32;
    private int footerH = 30;
    private int contentTop, contentBottom;

    private int sidebarX, sidebarW;
    private static final int SIDEBAR_ROW_H = 19;
    private int sidebarScroll = 0;
    private boolean draggingSidebar = false;

    private int gridX, gridY, gridW, gridH;
    private final int cardW = 46;
    private final int cardH = 52;
    private final int cardGap = 4;
    private int cols = 4;
    private int scrollOffset = 0; // 行偏移
    private boolean draggingScrollbar = false;

    // ==================== 右侧全品类详情 & 360° 3D 小人预览舱 ====================

    private float previewSlide = 0.0f; // 0 = 隐藏, 1 = 完全滑出
    private int previewX, previewY, previewW, previewH;
    private boolean draggingPreview = false;
    private boolean userDraggedPreview = false;
    private float previewYawOffset = -24.0f;   // 360° 自由偏航角（无限制）
    private float previewPitchOffset = 4.0f;   // 俯仰角（-35° ~ +35°）
    private double lastDragX, lastDragY;

    /** 音乐盒试听播放实例（仅点击试听按钮时播放，选中不自动播） */
    private SoundInstance activeMusicPreview = null;
    private String playingMusicId = null;

    /** 装备邮戳盖章动画 */
    private float stampAnim = 0.0f;
    private String stampText = "";
    private int stampColor = VintageTrainTicketTheme.STAMP_GREEN;
    private long lastEquipSentMs = 0L;

    /** 开屏入场动画 & 侧栏滑块动画 */
    private float openAnim = 0.0f;
    private float sidebarIndicatorY = -1.0f;

    // ==================== 底部 & 预览区按钮 ====================

    @org.jetbrains.annotations.Nullable
    private final Screen parent;
    private VintageTrainTicketTheme.TicketButton catalogBtn;
    private VintageTrainTicketTheme.TicketButton tradeBtn;
    private VintageTrainTicketTheme.TicketButton shopBtn;
    private VintageTrainTicketTheme.TicketButton openBoxBtn;
    private VintageTrainTicketTheme.TicketButton actionBtn;
    private VintageTrainTicketTheme.TicketButton destroyBtn;
    private VintageTrainTicketTheme.TicketButton backBtn;
    private VintageTrainTicketTheme.TicketButton cosmeticDisplayBtn;
    private VintageTrainTicketTheme.TicketButton gunSoundBtn;
    private VintageTrainTicketTheme.TicketButton previewEquipBtn;
    private VintageTrainTicketTheme.TicketButton previewSecondaryBtn;
    private int bottomButtonsLeftX = Integer.MAX_VALUE;

    public CS2WarehouseScreen() {
        this(null);
    }

    public CS2WarehouseScreen(@org.jetbrains.annotations.Nullable Screen parent) {
        super(Component.literal("复古列车 · 藏品仓库"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        super.init();
        isBoxOpening = false;
        openAnim = 0.0f;

        // 居中老式火车票主面板尺寸（精巧留白，清晰透出后方游戏世界）
        int desiredW = Math.min(Math.round(width * 0.78f), 468);
        int desiredH = Math.min(Math.round(height * 0.78f), 268);
        ticketW = Math.min(width - 36, Math.max(310, desiredW));
        ticketH = Math.min(height - 28, Math.max(196, desiredH));
        if (ticketW > width - 16) ticketW = Math.max(240, width - 16);
        if (ticketH > height - 16) ticketH = Math.max(170, height - 16);
        ticketX = (width - ticketW) / 2;
        ticketY = (height - ticketH) / 2;

        contentTop = ticketY + headerH;
        contentBottom = ticketY + ticketH - footerH;

        sidebarW = Mth.clamp(ticketW / 5, 76, 94);
        sidebarX = ticketX + 9;

        // 右上角全图鉴入口按钮（小巧复古风）
        catalogBtn = new VintageTrainTicketTheme.TicketButton(
                ticketX + ticketW - 68, ticketY + 12, 54, 16,
                Component.literal("皮肤图鉴"),
                b -> minecraft.setScreen(new SkinPreviewScreen(this)),
                VintageTrainTicketTheme.ButtonStyle.BRASS);
        catalogBtn.setTooltip(Tooltip.create(Component.literal("查看全部皮肤与音乐盒图鉴（含未拥有项）")));
        addRenderableWidget(catalogBtn);

        tradeBtn = addRenderableWidget(new VintageTrainTicketTheme.TicketButton(
                catalogBtn.getX() - 54, ticketY + 12, 50, 16,
                Component.translatable("sre.trade.open"),
                b -> minecraft.setScreen(new CardTradeScreen(this)),
                VintageTrainTicketTheme.ButtonStyle.BRASS));
        tradeBtn.active = minecraft.getConnection() != null && ClientPlayNetworking.canSend(CardTradePayload.Request.ID);
        if (tradeBtn.active) ClientPlayNetworking.send(CardTradePayload.Request.query());

        // 底部操作按钮
        int btnY = ticketY + ticketH - 24;
        int btnH = 16;

        shopBtn = new VintageTrainTicketTheme.TicketButton(
                0, btnY, 50, btnH, Component.literal("补给商店"),
                b -> minecraft.setScreen(new io.wifi.starrailexpress.client.gui.screen.ingame.ShopScreen(this)),
                VintageTrainTicketTheme.ButtonStyle.BRASS);
        addRenderableWidget(shopBtn);

        openBoxBtn = new VintageTrainTicketTheme.TicketButton(
                0, btnY, 52, btnH, Component.literal("开启箱子"),
                b -> triggerOpenSelectedBox(),
                VintageTrainTicketTheme.ButtonStyle.PRIMARY);
        addRenderableWidget(openBoxBtn);

        actionBtn = new VintageTrainTicketTheme.TicketButton(
                0, btnY, 64, btnH, Component.literal("使用 / 装备"),
                b -> triggerContextualAction(),
                VintageTrainTicketTheme.ButtonStyle.PRIMARY);
        addRenderableWidget(actionBtn);

        destroyBtn = new VintageTrainTicketTheme.TicketButton(
                0, btnY, 44, btnH, Component.literal("销毁"),
                b -> askDestroy(selectedItem),
                VintageTrainTicketTheme.ButtonStyle.DANGER);
        addRenderableWidget(destroyBtn);

        backBtn = new VintageTrainTicketTheme.TicketButton(
                0, btnY, 50, btnH, Component.literal("返回大厅"),
                b -> minecraft.setScreen(parent != null ? parent : new MenuHubScreen()),
                VintageTrainTicketTheme.ButtonStyle.BRASS);
        addRenderableWidget(backBtn);

        cosmeticDisplayBtn = new VintageTrainTicketTheme.TicketButton(
                0, btnY, 108, btnH, Component.literal("饰品显示: 显示全部"),
                b -> cycleCosmeticDisplayMode(),
                VintageTrainTicketTheme.ButtonStyle.BRASS);
        cosmeticDisplayBtn.setTooltip(Tooltip.create(
                Component.literal("点击依次切换：隐藏 / 只显示自己 / 显示全部\n（开启直觉时自动隐藏他人饰品以优化帧数）")));
        syncCosmeticDisplayButton();
        addRenderableWidget(cosmeticDisplayBtn);

        // 右侧预览舱主操作按钮（装备/使用/开启箱子）、副按钮（贴纸/试听/奖池）与 TaCZ 枪皮专属枪声开关
        previewEquipBtn = new VintageTrainTicketTheme.TicketButton(
                0, 0, 92, 16, Component.literal("立即装备"),
                b -> triggerPreviewPrimaryAction(),
                VintageTrainTicketTheme.ButtonStyle.PRIMARY);
        addRenderableWidget(previewEquipBtn);

        previewSecondaryBtn = new VintageTrainTicketTheme.TicketButton(
                0, 0, 52, 16, Component.literal("♪ 试听"),
                b -> triggerPreviewSecondaryAction(),
                VintageTrainTicketTheme.ButtonStyle.BRASS);
        addRenderableWidget(previewSecondaryBtn);

        gunSoundBtn = TaczGunSoundBridge.createTicketButton(0, 0, 48, 16);
        if (gunSoundBtn != null) {
            gunSoundBtn.visible = false;
            addRenderableWidget(gunSoundBtn);
        }

        recomputeDynamicLayout();
        refreshItems();
        layoutBottomButtons();
        if (selectedCategory == Category.STICKERS) layoutStickerPanel();
    }

    private final Map<String, StickerEditorScreen> stickerDrafts = new LinkedHashMap<>();

    private void showEquippedStickers(String type) {
        PreviewTarget target = equippedPreview(type);
        StickerEditorScreen next = skinEditor(target);
        if (next == stickerPanel) return;
        stickerPanel = next;
        layoutStickerPanel();
    }

    private void layoutStickerPanel() {
        int x = sidebarX + sidebarW + 10;
        stickerPanel.initPanel(minecraft, x, contentTop, ticketX + ticketW - 9 - x,
                ticketY + ticketH - 7 - contentTop, this::returnFromStickers,
                this::showEquippedStickers, stickerDrafts.values());
    }

    private void returnFromStickers() {
        selectCategory(stickerReturnCategory);
        if (stickerReturnSkin != null) reselect("skin", stickerReturnSkin);
        scrollOffset = Math.min(stickerReturnScroll, maxScrollRows());
    }

    private StickerEditorScreen skinEditor(PreviewTarget target) {
        String id = target.itemType + "/" + target.skinName;
        return stickerDrafts.computeIfAbsent(id, key -> StickerEditorScreen.forSkin(
                resolvePreviewHandStack(target), key, target.displayName));
    }

    private void selectCategory(Category category) {
        selectCategory(category, null);
    }

    private void selectCategory(Category category, PreviewTarget target) {
        if (category == Category.STICKERS) {
            if (minecraft.player == null) return;
            stickerReturnCategory = selectedCategory;
            stickerReturnSkin = selectedItem != null && "skin".equals(selectedItem.type) ? selectedItem.id : null;
            stickerReturnScroll = scrollOffset;
        }
        selectedCategory = category;
        scrollOffset = 0;
        hoveredItem = null;
        setFocused(null);
        stopMusicPreview();
        stickerPanel = null;
        stickerDrafts.clear();
        if (category == Category.STICKERS) {
            previewSlide = 0;
            if (target != null) {
                stickerPanel = skinEditor(target);
                layoutStickerPanel();
            } else {
                String held = StickerHelper.stickerableType(minecraft.player.getMainHandItem());
                if (held == null) held = StickerHelper.stickerableType(minecraft.player.getOffhandItem());
                showEquippedStickers(switch (stickerReturnCategory) {
                    case BAT -> "bat";
                    case KNIFE -> "knife";
                    case REVOLVER -> "revolver";
                    default -> "bat".equals(held) ? "bat" : "revolver".equals(held) || "gun".equals(held)
                            ? "revolver" : "knife";
                });
            }
        }
        refreshItems();
        recomputeDynamicLayout();
    }

    /** 选中任意物品（职业卡/箱子/音乐盒/称号/皮肤）或进入武器/帽子分类时均展示右侧预览舱 */
    private boolean shouldShowPreview() {
        if (selectedItem != null) {
            return true;
        }
        return selectedCategory == Category.KNIFE
                || selectedCategory == Category.REVOLVER
                || selectedCategory == Category.BAT
                || selectedCategory == Category.GRENADE
                || selectedCategory == Category.HAT
                || selectedCategory == Category.BACK;
    }

    private static boolean isPreviewableSkinId(String skinId) {
        if (skinId == null) return false;
        return skinId.startsWith("knife/")
                || skinId.startsWith("revolver/")
                || skinId.startsWith("gun/")
                || skinId.startsWith("bat/")
                || skinId.startsWith("grenade/")
                || skinId.startsWith("bow/")
                || skinId.startsWith("crossbow/")
                || skinId.startsWith("hat/")
                || skinId.startsWith("back/");
    }

    /** 根据 previewSlide 实时计算中间网格区与右侧预览区坐标 */
    private void recomputeDynamicLayout() {
        int innerLeft = sidebarX + sidebarW + 10; // 中间区域起点（留出撕票虚线）
        int innerRight = ticketX + ticketW - 10;
        int availW = Math.max(100, innerRight - innerLeft);

        int maxPreviewW = Mth.clamp(ticketW / 3 - 14, 114, 142);
        float eased = VintageTrainTicketTheme.easeOutCubic(previewSlide);
        previewW = Math.round(maxPreviewW * eased);

        gridX = innerLeft;
        gridY = contentTop + 16;
        gridH = Math.max(40, contentBottom - gridY - 3);

        if (previewW > 8) {
            previewX = innerRight - previewW;
            previewY = contentTop + 3;
            previewH = Math.max(60, contentBottom - previewY - 3);
            gridW = Math.max(64, previewX - gridX - 14);
        } else {
            previewX = innerRight;
            previewY = contentTop + 3;
            previewH = Math.max(60, contentBottom - previewY - 3);
            gridW = availW - 8;
        }

        cols = Math.max(1, (gridW - 6) / (cardW + cardGap));
        int maxRows = maxScrollRows();
        if (scrollOffset > maxRows) scrollOffset = maxRows;

        updatePreviewButtons();
    }

    private void updatePreviewButtons() {
        if (previewEquipBtn == null || previewSecondaryBtn == null) return;
        boolean ready = previewSlide > 0.72f && previewW >= 96;
        if (!ready) {
            previewEquipBtn.visible = false;
            previewSecondaryBtn.visible = false;
            if (gunSoundBtn != null) gunSoundBtn.visible = false;
            return;
        }

        if (gunSoundBtn != null) {
            gunSoundBtn.visible = false;
        }
        int btnY = previewY + previewH - 21;
        int innerW = previewW - 12;

        // 1) 选中了非皮肤物品：按品类展示对应的右侧大图专属按钮
        if (selectedItem != null && !"skin".equals(selectedItem.type)) {
            switch (selectedItem.type) {
                case "card", "selfselect" -> {
                    previewSecondaryBtn.visible = false;
                    previewEquipBtn.visible = true;
                    previewEquipBtn.active = true;
                    previewEquipBtn.setX(previewX + 6);
                    previewEquipBtn.setY(btnY);
                    previewEquipBtn.setWidth(innerW);
                    previewEquipBtn.setMessage(Component.literal(
                            "selfselect".equals(selectedItem.type) ? "使用自选卡" : "使用职业卡"));
                    previewEquipBtn.setStyle(VintageTrainTicketTheme.ButtonStyle.PRIMARY);
                }
                case "box" -> {
                    int gap = 4;
                    int openW = (innerW - gap) * 55 / 100;
                    int poolW = innerW - gap - openW;
                    previewEquipBtn.visible = true;
                    previewEquipBtn.active = !isBoxOpening;
                    previewEquipBtn.setX(previewX + 6);
                    previewEquipBtn.setY(btnY);
                    previewEquipBtn.setWidth(openW);
                    previewEquipBtn.setMessage(Component.literal("开启箱子"));
                    previewEquipBtn.setStyle(VintageTrainTicketTheme.ButtonStyle.PRIMARY);

                    previewSecondaryBtn.visible = true;
                    previewSecondaryBtn.active = true;
                    previewSecondaryBtn.setX(previewX + 6 + openW + gap);
                    previewSecondaryBtn.setY(btnY);
                    previewSecondaryBtn.setWidth(poolW);
                    previewSecondaryBtn.setMessage(Component.literal("奖池"));
                    previewSecondaryBtn.setStyle(VintageTrainTicketTheme.ButtonStyle.BRASS);
                }
                case "music" -> {
                    int gap = 4;
                    int half = (innerW - gap) / 2;
                    boolean playing = isPreviewMusicPlaying(selectedItem.id);
                    boolean eq = isItemCurrentlyEquipped(selectedItem);

                    previewSecondaryBtn.visible = true;
                    previewSecondaryBtn.active = true;
                    previewSecondaryBtn.setX(previewX + 6);
                    previewSecondaryBtn.setY(btnY);
                    previewSecondaryBtn.setWidth(half);
                    previewSecondaryBtn.setMessage(Component.literal(playing ? "■ 停止" : "♪ 试听"));
                    previewSecondaryBtn.setStyle(playing
                            ? VintageTrainTicketTheme.ButtonStyle.DANGER
                            : VintageTrainTicketTheme.ButtonStyle.BRASS);

                    previewEquipBtn.visible = true;
                    previewEquipBtn.active = true;
                    previewEquipBtn.setX(previewX + 6 + half + gap);
                    previewEquipBtn.setY(btnY);
                    previewEquipBtn.setWidth(innerW - half - gap);
                    previewEquipBtn.setMessage(Component.literal(eq ? "卸下" : "装备"));
                    previewEquipBtn.setStyle(eq
                            ? VintageTrainTicketTheme.ButtonStyle.DANGER
                            : VintageTrainTicketTheme.ButtonStyle.PRIMARY);
                }
                case "title" -> {
                    boolean eq = isItemCurrentlyEquipped(selectedItem);
                    previewSecondaryBtn.visible = false;
                    previewEquipBtn.visible = true;
                    previewEquipBtn.active = true;
                    previewEquipBtn.setX(previewX + 6);
                    previewEquipBtn.setY(btnY);
                    previewEquipBtn.setWidth(innerW);
                    previewEquipBtn.setMessage(Component.literal(eq ? "卸下称号" : "装备称号"));
                    previewEquipBtn.setStyle(eq
                            ? VintageTrainTicketTheme.ButtonStyle.DANGER
                            : VintageTrainTicketTheme.ButtonStyle.PRIMARY);
                }
                default -> {
                    // 钥匙等物品仅展示详情大图
                    previewEquipBtn.visible = false;
                    previewSecondaryBtn.visible = false;
                }
            }
            return;
        }

        // 2) 皮肤 3D 实时预览
        PreviewTarget pt = resolvePreviewTarget();
        previewSecondaryBtn.visible = false;
        previewEquipBtn.visible = pt != null;
        if (pt != null) {
            previewEquipBtn.setX(previewX + 6);
            previewEquipBtn.setY(btnY);
            previewEquipBtn.setWidth(innerW);
            boolean equipped = isSkinEquipped(pt.itemType, pt.skinName);
            boolean editable = switch (pt.itemType) {
                case "knife", "bat", "revolver", "gun" -> true;
                default -> false;
            };
            boolean showGunSound = gunSoundBtn != null
                    && TaczGunSoundBridge.isTaczGunSkin(pt.itemType, pt.skinName);
            if (editable && showGunSound) {
                int gap = 3;
                int equipW = (innerW - gap * 2) * 32 / 100;
                int stickerW = (innerW - gap * 2) * 28 / 100;
                int soundW = innerW - gap * 2 - equipW - stickerW;

                previewEquipBtn.setWidth(equipW);

                previewSecondaryBtn.setX(previewX + 6 + equipW + gap);
                previewSecondaryBtn.setY(btnY);
                previewSecondaryBtn.setWidth(stickerW);
                previewSecondaryBtn.setMessage(Component.literal("贴纸"));
                previewSecondaryBtn.setStyle(VintageTrainTicketTheme.ButtonStyle.BRASS);
                previewSecondaryBtn.active = previewSecondaryBtn.visible = true;

                gunSoundBtn.setX(previewX + 6 + equipW + gap + stickerW + gap);
                gunSoundBtn.setY(btnY);
                gunSoundBtn.setWidth(soundW);
                TaczGunSoundBridge.syncTicketButton(gunSoundBtn);
                gunSoundBtn.active = gunSoundBtn.visible = true;
            } else if (editable) {
                int split = (innerW - 4) / 2;
                previewEquipBtn.setWidth(split);
                previewSecondaryBtn.setX(previewX + 6 + split + 4);
                previewSecondaryBtn.setY(btnY);
                previewSecondaryBtn.setWidth(innerW - split - 4);
                previewSecondaryBtn.setMessage(Component.literal("贴纸"));
                previewSecondaryBtn.setStyle(VintageTrainTicketTheme.ButtonStyle.BRASS);
                previewSecondaryBtn.active = previewSecondaryBtn.visible = true;
            } else if (showGunSound) {
                int gap = 4;
                int equipW = (innerW - gap) * 55 / 100;
                previewEquipBtn.setWidth(equipW);
                gunSoundBtn.setX(previewX + 6 + equipW + gap);
                gunSoundBtn.setY(btnY);
                gunSoundBtn.setWidth(innerW - equipW - gap);
                TaczGunSoundBridge.syncTicketButton(gunSoundBtn);
                gunSoundBtn.active = gunSoundBtn.visible = true;
            }
            previewEquipBtn.setMessage(Component.literal((editable || showGunSound) ? (equipped ? "卸下" : "装备")
                    : (equipped ? "卸下该皮肤" : "立即装备")));
            previewEquipBtn.setStyle(equipped
                    ? VintageTrainTicketTheme.ButtonStyle.DANGER
                    : VintageTrainTicketTheme.ButtonStyle.PRIMARY);
            previewEquipBtn.active = pt.owned;
        }
    }

    private void syncCosmeticDisplayButton() {
        if (cosmeticDisplayBtn == null) return;
        io.wifi.starrailexpress.SREClientConfig cfg = io.wifi.starrailexpress.SREClientConfig.instance();
        io.wifi.starrailexpress.SREClientConfig.CosmeticDisplayMode mode =
                cfg != null ? cfg.getCosmeticDisplayMode() : io.wifi.starrailexpress.SREClientConfig.CosmeticDisplayMode.ALL;
        String text = "饰品显示: " + mode.label();
        cosmeticDisplayBtn.setMessage(Component.literal(text));
        cosmeticDisplayBtn.setWidth(Math.max(88, font.width(text) + 12));
    }

    private void cycleCosmeticDisplayMode() {
        io.wifi.starrailexpress.SREClientConfig cfg = io.wifi.starrailexpress.SREClientConfig.instance();
        if (cfg == null) return;
        io.wifi.starrailexpress.SREClientConfig.CosmeticDisplayMode next = cfg.cycleCosmeticDisplayMode();
        syncCosmeticDisplayButton();
        layoutBottomButtons();
        if (minecraft != null && minecraft.player != null) {
            minecraft.player.displayClientMessage(
                    Component.literal("§e[饰品显示] 已切换为：§f" + next.label()), true);
        }
    }

    private void layoutBottomButtons() {
        org.agmas.noellesroles.client.crate.CrateShowcaseClient.setLocalInspectingBox(
                selectedItem != null && "box".equals(selectedItem.type) ? selectedItem.id : "");
        int btnY = ticketY + ticketH - 24;
        int gap = 5;
        List<VintageTrainTicketTheme.TicketButton> visibleBtns = new ArrayList<>();
        boolean nonSticker = selectedCategory != Category.STICKERS;
        shopBtn.visible = backBtn.visible = nonSticker;
        if (nonSticker) visibleBtns.add(shopBtn);

        // 头饰与背饰分类提供「饰品显示」三态切换按钮（隐藏 / 只显示自己 / 显示全部）
        if (cosmeticDisplayBtn != null) {
            boolean showCosmeticToggle = selectedCategory == Category.HAT || selectedCategory == Category.BACK;
            cosmeticDisplayBtn.visible = showCosmeticToggle;
            if (showCosmeticToggle) {
                syncCosmeticDisplayButton();
                visibleBtns.add(cosmeticDisplayBtn);
            }
        }

        // 右侧预览舱已接管选中物品的使用/开启/装备按钮，底栏仅保留快捷开启(未选中箱子且在箱子栏时)与销毁/返回
        openBoxBtn.visible = false;
        actionBtn.visible = false;

        updateDestroyButton();
        if (destroyBtn.visible) visibleBtns.add(destroyBtn);

        if (nonSticker) visibleBtns.add(backBtn);

        int totalW = 0;
        for (var b : visibleBtns) totalW += b.getWidth();
        totalW += Math.max(0, visibleBtns.size() - 1) * gap;

        // 优先居中；若显示了饰品显示按钮，靠右放置以给左下角碎片提示留出充足间距
        int startX = (cosmeticDisplayBtn != null && cosmeticDisplayBtn.visible)
                ? Math.max(ticketX + 12, ticketX + ticketW - 14 - totalW)
                : ticketX + (ticketW - totalW) / 2;
        bottomButtonsLeftX = visibleBtns.isEmpty() ? Integer.MAX_VALUE : startX;
        int cx = startX;
        for (var b : visibleBtns) {
            b.setX(cx);
            b.setY(btnY);
            cx += b.getWidth() + gap;
        }
    }

    private void updateContextualActionButton() {
        if (actionBtn == null) return;
        if (selectedItem == null) {
            actionBtn.visible = false;
            return;
        }
        switch (selectedItem.type) {
            case "selfselect" -> {
                actionBtn.visible = true;
                actionBtn.active = true;
                actionBtn.setMessage(Component.literal("使用自选卡"));
                actionBtn.setStyle(VintageTrainTicketTheme.ButtonStyle.PRIMARY);
                actionBtn.setTooltip(Tooltip.create(Component.literal("打开自选职业卡界面：先选阵营，再选职业")));
            }
            case "card" -> {
                actionBtn.visible = true;
                actionBtn.active = true;
                actionBtn.setMessage(Component.literal("使用职业卡"));
                actionBtn.setStyle(VintageTrainTicketTheme.ButtonStyle.PRIMARY);
                actionBtn.setTooltip(Tooltip.create(Component.literal("激活选中的阵营职业卡")));
            }
            case "skin" -> {
                // 刀/枪/帽在右侧预览舱已有专属按钮；其他皮肤（球棒/手雷）在底部给按钮
                if (isPreviewableSkinId(selectedItem.id)) {
                    actionBtn.visible = false;
                } else {
                    boolean eq = isItemCurrentlyEquipped(selectedItem);
                    actionBtn.visible = true;
                    actionBtn.active = true;
                    actionBtn.setMessage(Component.literal(eq ? "卸下皮肤" : "装备皮肤"));
                    actionBtn.setStyle(eq
                            ? VintageTrainTicketTheme.ButtonStyle.DANGER
                            : VintageTrainTicketTheme.ButtonStyle.PRIMARY);
                    actionBtn.setTooltip(Tooltip.create(Component.literal("装备或卸下当前选中的皮肤")));
                }
            }
            case "music" -> {
                boolean eq = isItemCurrentlyEquipped(selectedItem);
                actionBtn.visible = true;
                actionBtn.active = true;
                actionBtn.setMessage(Component.literal(eq ? "卸下音乐盒" : "装备音乐盒"));
                actionBtn.setStyle(eq
                        ? VintageTrainTicketTheme.ButtonStyle.DANGER
                        : VintageTrainTicketTheme.ButtonStyle.PRIMARY);
                actionBtn.setTooltip(Tooltip.create(Component.literal("装备或卸下当前选中的 MVP 音乐盒")));
            }
            case "title" -> {
                boolean eq = isItemCurrentlyEquipped(selectedItem);
                actionBtn.visible = true;
                actionBtn.active = true;
                actionBtn.setMessage(Component.literal(eq ? "卸下称号" : "装备称号"));
                actionBtn.setStyle(eq
                        ? VintageTrainTicketTheme.ButtonStyle.DANGER
                        : VintageTrainTicketTheme.ButtonStyle.PRIMARY);
                actionBtn.setTooltip(Tooltip.create(Component.literal("装备或卸下选中的称号")));
            }
            default -> actionBtn.visible = false;
        }
    }

    private void updateDestroyButton() {
        if (destroyBtn == null) return;
        boolean hasSelection = selectedItem != null;
        boolean locked = hasSelection && selectedItem.favorite;
        destroyBtn.visible = hasSelection;
        destroyBtn.active = hasSelection && !locked;
        destroyBtn.setMessage(Component.literal(locked ? "已收藏" : "销毁"));
        destroyBtn.setStyle(locked
                ? VintageTrainTicketTheme.ButtonStyle.BRASS
                : VintageTrainTicketTheme.ButtonStyle.DANGER);
        destroyBtn.setTooltip(Tooltip.create(locked
                ? Component.literal("该物品已收藏，无法销毁\n按 F 键可取消收藏")
                : Component.literal("永久销毁选中的仓库物品（不可撤销）")));
    }

    // ==================== 操作逻辑 ====================

    private void triggerOpenSelectedBox() {
        var p = Minecraft.getInstance().player;
        if (isBoxOpening) {
            if (p != null) p.displayClientMessage(Component.literal("§c正在开箱，请稍候..."), true);
            return;
        }
        if (selectedItem != null && "box".equals(selectedItem.type)) {
            if (p != null) {
                CS2InventoryComponent inv = CS2InventoryComponent.KEY.get(p);
                if (inv.getBoxCount(selectedItem.id) <= 0) {
                    p.displayClientMessage(Component.literal("§c你没有该箱子"), true);
                    return;
                }
            }
            minecraft.setScreen(new CS2OpenCountScreen(selectedItem.id, selectedItem.displayName, this));
        } else {
            if (p != null) p.displayClientMessage(Component.literal("§e请先在仓库中选中一个箱子"), true);
        }
    }

    private void triggerContextualAction() {
        if (selectedItem == null) return;
        switch (selectedItem.type) {
            case "selfselect" -> minecraft.setScreen(new SelfSelectCardScreen(this));
            case "card" -> activateFactionCard(selectedItem);
            case "skin" -> equipOrUnequipSkinId(selectedItem.id);
            case "music" -> toggleMusicBox(selectedItem.id);
            case "title" -> toggleTitle(selectedItem.id);
            default -> { }
        }
    }

    private void activateFactionCard(WarehouseItem item) {
        String cardId = item.id;
        if (FactionCardType.CIVILIAN.questKey.equals(cardId)) {
            minecraft.setScreen(SelfSelectCardScreen.forCivilianCard(this));
            return;
        }
        String cardDisplayName = item.displayName;
        minecraft.setScreen(new ConfirmScreen(
                confirmed -> {
                    if (confirmed) {
                        sendCommand("sre:pass activate " + cardId);
                        io.wifi.starrailexpress.client.gui.lobby.LobbyLiveSyncBus.notifyAction(
                                "warehouse", "已启用「" + cardDisplayName + "」",
                                io.wifi.starrailexpress.client.ui.SRETheme.GILT);
                    }
                    minecraft.setScreen(this);
                },
                Component.literal("确认使用职业卡"),
                Component.literal("确认使用「" + cardDisplayName + "」吗？"),
                Component.literal("使用"),
                Component.literal("取消")));
    }

    private void equipOrUnequipSkinId(String skinId) {
        if (skinId == null || !skinId.contains("/")) return;
        String[] parts = skinId.split("/", 2);
        String itemType = parts[0];
        String skinName = parts[1];
        var p = Minecraft.getInstance().player;
        if (p == null) return;

        boolean currentlyEquipped = isSkinEquipped(itemType, skinName);
        ClientPlayNetworking.send(new EquipSkinC2SPayload(itemType, skinName));

        long now = System.currentTimeMillis();
        if (now - lastEquipSentMs >= 3000L) {
            lastEquipSentMs = now;
            // 本地立即同步预览状态，让右侧 3D 小人与卡片邮戳零延迟更新（服务端仍为最终权威）
            SREPlayerSkinsComponent.KEY.get(p)
                    .setEquippedSkinForItemType(itemType, currentlyEquipped ? "default" : skinName);
            triggerStamp(currentlyEquipped ? "已卸下" : "已装备",
                    currentlyEquipped ? VintageTrainTicketTheme.STAMP_CRIMSON : VintageTrainTicketTheme.STAMP_GREEN);
            Minecraft.getInstance().getSoundManager().play(
                    SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, currentlyEquipped ? 0.9f : 1.15f));
        }
        layoutBottomButtons();
    }

    private void triggerPreviewPrimaryAction() {
        if (selectedItem != null && !"skin".equals(selectedItem.type)) {
            switch (selectedItem.type) {
                case "selfselect" -> minecraft.setScreen(new SelfSelectCardScreen(this));
                case "card" -> activateFactionCard(selectedItem);
                case "box" -> triggerOpenSelectedBox();
                case "music" -> toggleMusicBox(selectedItem.id);
                case "title" -> toggleTitle(selectedItem.id);
                default -> { }
            }
            return;
        }
        togglePreviewSkinEquip();
    }

    private void triggerPreviewSecondaryAction() {
        if (selectedItem == null || "skin".equals(selectedItem.type)) {
            PreviewTarget target = resolvePreviewTarget();
            if (target != null) selectCategory(Category.STICKERS, target);
            return;
        }
        if ("music".equals(selectedItem.type)) {
            toggleMusicPreview(selectedItem.id);
        } else if ("box".equals(selectedItem.type)) {
            pendingPreviewBoxId = selectedItem.id;
            ClientPlayNetworking.send(
                    new org.agmas.noellesroles.cs2.network.BoxPreviewRequestC2SPayload(selectedItem.id));
        }
    }

    private boolean isPreviewMusicPlaying(String musicId) {
        if (activeMusicPreview == null || playingMusicId == null || !playingMusicId.equals(musicId)) {
            return false;
        }
        var mc = Minecraft.getInstance();
        return mc.getSoundManager() != null && mc.getSoundManager().isActive(activeMusicPreview);
    }

    private void toggleMusicPreview(String musicId) {
        if (isPreviewMusicPlaying(musicId)) {
            stopMusicPreview();
            return;
        }
        MusicBox box = MusicBoxRegistry.get(musicId);
        if (box == null) return;
        var mc = Minecraft.getInstance();
        if (mc.getSoundManager() == null) return;
        stopMusicPreview();
        activeMusicPreview = SimpleSoundInstance.forUI(box.soundEvent(), 1.0f, box.volume());
        playingMusicId = musicId;
        mc.getSoundManager().play(activeMusicPreview);
    }

    private void stopMusicPreview() {
        if (activeMusicPreview != null) {
            var mc = Minecraft.getInstance();
            if (mc.getSoundManager() != null) {
                mc.getSoundManager().stop(activeMusicPreview);
            }
            activeMusicPreview = null;
        }
        playingMusicId = null;
    }

    private void togglePreviewSkinEquip() {
        PreviewTarget pt = resolvePreviewTarget();
        if (pt == null || !pt.owned) return;
        equipOrUnequipSkinId(pt.itemType + "/" + pt.skinName);
    }

    private void toggleMusicBox(String musicId) {
        var p = Minecraft.getInstance().player;
        if (p == null) return;
        MusicBoxPlayerComponent mc = MusicBoxPlayerComponent.KEY.get(p);
        boolean unequip = musicId.equals(mc.getEquippedBox());
        ClientPlayNetworking.send(new EquipMusicBoxC2SPayload(unequip ? "" : musicId));
        triggerStamp(unequip ? "已卸下" : "已装备",
                unequip ? VintageTrainTicketTheme.STAMP_CRIMSON : VintageTrainTicketTheme.STAMP_GREEN);
    }

    private void toggleTitle(String titleId) {
        var p = Minecraft.getInstance().player;
        if (p == null) return;
        var tc = io.wifi.starrailexpress.content.title.TitlePlayerComponent.KEY.get(p);
        boolean unequip = tc.isEquipped(titleId);
        ClientPlayNetworking.send(
                new io.wifi.starrailexpress.content.title.network.EquipTitleC2SPayload(unequip ? "" : titleId));
        triggerStamp(unequip ? "已卸下" : "已装备",
                unequip ? VintageTrainTicketTheme.STAMP_CRIMSON : VintageTrainTicketTheme.STAMP_GREEN);
    }

    private void triggerStamp(String text, int color) {
        this.stampText = text;
        this.stampColor = color;
        this.stampAnim = 1.0f;
    }

    private void askDestroy(WarehouseItem item) {
        if (item == null || minecraft == null) return;
        String name = (item.displayName == null || item.displayName.isEmpty()) ? item.id : item.displayName;
        minecraft.setScreen(new ConfirmScreen(
                confirmed -> {
                    minecraft.setScreen(this);
                    if (confirmed) {
                        ClientPlayNetworking.send(new DestroyWarehouseItemC2SPayload(
                                item.type == null ? "" : item.type, item.id));
                        pendingFavorites.remove(CS2InventoryComponent.favoriteKey(item.type, item.id));
                        selectedItem = null;
                        selectedIndex = -1;
                        layoutBottomButtons();
                    }
                },
                Component.literal("销毁物品"),
                Component.literal("确定要永久销毁「" + name + "」吗？\n此操作不可撤销，物品不会返还。"),
                Component.literal("销毁"),
                Component.literal("取消")));
    }

    // ==================== 数据加载 ====================

    private void refreshItems() {
        items.clear();
        cardHoverAnim.clear();
        selectedItem = null;
        selectedIndex = -1;
        var player = Minecraft.getInstance().player;
        if (player == null) {
            layoutBottomButtons();
            return;
        }

        CS2InventoryComponent inv = CS2InventoryComponent.KEY.get(player);
        final Set<String> favs = inv.getFavorites();
        java.util.function.BiFunction<String, String, Boolean> isFav = (type, id) -> {
            String key = CS2InventoryComponent.favoriteKey(type, id);
            boolean server = favs.contains(key);
            Boolean local = pendingFavorites.get(key);
            if (local == null) return server;
            if (local == server) {
                pendingFavorites.remove(key);
                return server;
            }
            return local;
        };

        // 箱子
        if (selectedCategory == Category.ALL || selectedCategory == Category.BOXES) {
            for (Map.Entry<String, Integer> entry : inv.getBoxes().entrySet()) {
                if (entry.getValue() == null || entry.getValue() <= 0) continue;
                String boxId = entry.getKey();
                if (!org.agmas.noellesroles.cs2.crate.CrateRegistry.isValidBoxId(boxId)) continue;
                String cachedName = org.agmas.noellesroles.client.data.CS2ClientBoxCache.getBoxName(boxId);
                String name = !cachedName.isEmpty() ? cachedName : formatBoxId(boxId);
                int q = org.agmas.noellesroles.cs2.crate.CrateRegistry.primaryQualityForBox(boxId);
                items.add(new WarehouseItem("box", boxId, name, "", entry.getValue(), q, isFav.apply("box", boxId)));
            }
        }

        // 钥匙
        if (selectedCategory == Category.ALL || selectedCategory == Category.BOXES) {
            for (Map.Entry<String, Integer> entry : inv.getKeys().entrySet()) {
                if (entry.getValue() == null || entry.getValue() <= 0) continue;
                String keyId = entry.getKey();
                if (!org.agmas.noellesroles.cs2.crate.CrateRegistry.isValidKeyId(keyId)) continue;
                String matchingBox = org.agmas.noellesroles.cs2.crate.CrateRegistry.boxIdForKey(keyId);
                int q = org.agmas.noellesroles.cs2.crate.CrateRegistry.primaryQualityForBox(matchingBox);
                items.add(new WarehouseItem("key", keyId,
                        resolveKeyDisplayName(keyId), "", entry.getValue(), q,
                        isFav.apply("key", keyId)));
            }
        }

        // 皮肤
        if (isSkinCategory(selectedCategory)) {
            for (Map.Entry<String, Integer> entry : inv.getSkins().entrySet()) {
                String skinId = entry.getKey();
                int count = entry.getValue() == null ? 0 : entry.getValue();
                if (count <= 0) continue;
                String[] parts = skinId.split("/");
                if (parts.length < 2) continue;
                String itemType = parts[0];
                String skinName = parts[1];
                if (!skinCategoryMatches(selectedCategory, itemType)) continue;

                int quality = getSkinQuality(itemType, skinName);
                items.add(new WarehouseItem("skin", skinId,
                        CS2SkinInfo.getName(skinId),
                        CS2SkinInfo.getDescription(skinId),
                        count, quality, isFav.apply("skin", skinId)));
            }
        }

        // 称号
        if (selectedCategory == Category.ALL || selectedCategory == Category.TITLE) {
            var titleComp = io.wifi.starrailexpress.content.title.TitlePlayerComponent.KEY.get(player);
            for (String titleId : titleComp.getOwned()) {
                var special = io.wifi.starrailexpress.content.title.SpecialTitles.get(titleId);
                if (special != null) {
                    items.add(new WarehouseItem("title", titleId,
                            special.asTitle().displayText(), "特殊徽章称号", 1, 5, isFav.apply("title", titleId)));
                    continue;
                }
                var title = io.wifi.starrailexpress.content.title.TitleClientCache.get(titleId);
                if (title == null) {
                    items.add(new WarehouseItem("title", titleId, titleId, "", 1, 0, false));
                    continue;
                }
                items.add(new WarehouseItem("title", titleId,
                        title.displayText(), "", 1, 0, isFav.apply("title", titleId)));
            }
        }

        // 音乐盒
        if (selectedCategory == Category.ALL || selectedCategory == Category.MUSIC) {
            for (Map.Entry<String, Integer> entry : inv.getMusicBoxes().entrySet()) {
                String boxId = entry.getKey();
                int count = entry.getValue() == null ? 0 : entry.getValue();
                if (count <= 0) continue;
                MusicBox box = MusicBoxRegistry.get(boxId);
                String displayName = box != null ? box.displayName().getString() : boxId.replace('_', ' ');
                items.add(new WarehouseItem("music", boxId, displayName, "", count, 0, isFav.apply("music", boxId)));
            }
        }

        // 职业卡 + 自选卡
        if (selectedCategory == Category.ALL || selectedCategory == Category.CARDS) {
            var backpack = ClientPlayerDataCache.backpack(player.getUUID());
            if (backpack.selfSelectCards > 0) {
                items.add(new WarehouseItem("selfselect", "selfselect", "自选职业卡",
                        "点击打开阵营与职业选择凭证", backpack.selfSelectCards, 4,
                        isFav.apply("selfselect", "selfselect")));
            }
            for (FactionCardType type : CARD_DISPLAY_ORDER) {
                int count = backpack.cards.getOrDefault(type, 0);
                if (count <= 0) continue;
                items.add(new WarehouseItem("card", type.questKey, cardName(type), "", count, 2,
                        isFav.apply("card", type.questKey)));
            }
        }

        // 收藏优先，其次按品质降序
        items.sort((a, b) -> {
            if (a.favorite != b.favorite) return a.favorite ? -1 : 1;
            return Integer.compare(b.quality, a.quality);
        });

        layoutBottomButtons();
    }

    /** 供弹窗关闭返回时刷新仓库展示 */
    public void refreshData() {
        String prevType = selectedItem != null ? selectedItem.type : null;
        String prevId = selectedItem != null ? selectedItem.id : null;
        refreshItems();
        if (prevType != null && prevId != null) {
            reselect(prevType, prevId);
        }
    }

    private boolean isItemCurrentlyEquipped(WarehouseItem item) {
        var p = Minecraft.getInstance().player;
        if (p == null || item == null) return false;
        return switch (item.type) {
            case "skin" -> {
                String[] parts = item.id.split("/", 2);
                yield parts.length >= 2 && isSkinEquipped(parts[0], parts[1]);
            }
            case "music" -> item.id.equals(MusicBoxPlayerComponent.KEY.get(p).getEquippedBox());
            case "title" -> io.wifi.starrailexpress.content.title.TitlePlayerComponent.KEY.get(p).isEquipped(item.id);
            default -> false;
        };
    }

    private boolean isSkinEquipped(String itemType, String skinName) {
        var p = Minecraft.getInstance().player;
        if (p == null || itemType == null || skinName == null) return false;
        String equipped = SREPlayerSkinsComponent.KEY.get(p).getEquippedSkin(itemType);
        return skinName.equalsIgnoreCase(equipped);
    }

    // ==================== 渲染管线 ====================

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        float timeSec = VintageTrainTicketTheme.timeSeconds();
        openAnim = Math.min(1.0f, openAnim + 0.09f);
        float targetSlide = shouldShowPreview() ? 1.0f : 0.0f;
        previewSlide += (targetSlide - previewSlide) * 0.18f;
        if (Math.abs(targetSlide - previewSlide) < 0.005f) previewSlide = targetSlide;
        if (stampAnim > 0.0f) {
            stampAnim = Math.max(0.0f, stampAnim - 0.018f);
        }

        recomputeDynamicLayout();

        // 1. 暮色车厢背景与飘浮光尘
        VintageTrainTicketTheme.drawBackdrop(g, width, height, timeSec);

        // 入场轻缓上浮
        float openEased = VintageTrainTicketTheme.easeOutCubic(openAnim);
        int enterOffsetY = Math.round((1.0f - openEased) * 10.0f);

        g.pose().pushPose();
        g.pose().translate(0, enterOffsetY, 0);

        // 2. 居中老式火车票大面板（齿孔、黄铜轨道、菱形灯、水印邮戳）
        VintageTrainTicketTheme.drawTicketPanel(g, font, ticketX, ticketY, ticketW, ticketH,
                timeSec, previewSlide < 0.25f);

        // 3. 顶部车票票头（车次、余额、神话碎片）
        renderTicketHeader(g, timeSec);

        // 4. 左侧分类存根栏 + 今日职业卡使用次数
        renderSidebar(g, mouseX, mouseY - enterOffsetY, timeSec);

        // 左侧与中间的撕票虚线分隔
        VintageTrainTicketTheme.drawPerforatedDividerVertical(
                g, sidebarX + sidebarW + 5, contentTop - 2, contentBottom - contentTop + 4);

        if (stickerPanel != null) {
            g.pose().popPose();
            super.render(g, mouseX, mouseY, delta);
            stickerPanel.render(g, mouseX, mouseY, delta);
            return;
        }

        // 5. 中间仓库物品网格 + 黄铜滚动条
        renderCenterSectionHeader(g);
        renderGrid(g, mouseX, mouseY - enterOffsetY, timeSec);
        renderScrollbar(g, mouseX, mouseY - enterOffsetY);

        // 6. 右侧 3D 小人实时预览舱（仅在刀/枪/帽分类或选中刀/枪/帽皮肤时滑出）
        if (previewW > 18) {
            VintageTrainTicketTheme.drawPerforatedDividerVertical(
                    g, previewX - 7, contentTop - 2, contentBottom - contentTop + 4);
            renderSkinPreviewBooth(g, mouseX, mouseY - enterOffsetY, timeSec);
        }

        // 7. 底部保底进度与操作提示
        renderTicketFooter(g);

        g.pose().popPose();

        // 8. 按钮组件
        super.render(g, mouseX, mouseY, delta);

        // 9. 悬停提示框（最后绘制防遮挡）
        renderTooltip(g, mouseX, mouseY);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
        // 屏蔽原版泥土/模糊背景
    }

    public void updateTradeCount(int count) {
        tradeBtn.setMessage(count > 0 ? Component.translatable("sre.trade.badge", count)
                : Component.translatable("sre.trade.open"));
        tradeBtn.setStyle(count > 0 ? VintageTrainTicketTheme.ButtonStyle.PRIMARY
                : VintageTrainTicketTheme.ButtonStyle.BRASS);
    }

    private void renderTicketHeader(GuiGraphics g, float timeSec) {
        int hx = ticketX + 16;
        int hy = ticketY + 13;

        // 标题左侧小菱形灯 + 复古标题
        float pulse = 0.7f + 0.3f * Mth.sin(timeSec * 3.0f);
        VintageTrainTicketTheme.drawDiamondLamp(g, hx + 4, hy + 5, 3, VintageTrainTicketTheme.LAMP_AMBER, pulse);
        g.drawString(font, "列车藏品仓库", hx + 12, hy + 1, VintageTrainTicketTheme.INK_DARK, false);
        int titleEndX = hx + 12 + font.width("列车藏品仓库");

        // 右侧经济货币徽标（避开换卡和图鉴按钮）
        int leftLimitForSub = tradeBtn.getX() - 6;
        var player = Minecraft.getInstance().player;
        if (player != null) {
            int coins = PlayerEconomyManager.getCoinNum(player);
            CS2InventoryComponent inv = CS2InventoryComponent.KEY.get(player);
            String coinStr = "币 " + coins;
            String shardStr = "碎片 " + inv.getMythicShards();

            int rightEdge = leftLimitForSub;
            int shardW = font.width(shardStr) + 8;
            int coinW = font.width(coinStr) + 8;

            float scale = Math.min(1f, (rightEdge - titleEndX - 4f) / (shardW + coinW + 4));
            g.pose().pushPose();
            g.pose().translate(rightEdge, hy + 5, 0);
            g.pose().scale(scale, scale, 1);
            g.pose().translate(-rightEdge, -hy - 5, 0);

            int sx = rightEdge - shardW;
            g.fill(sx, hy - 1, sx + shardW, hy + 11, VintageTrainTicketTheme.PAPER_INNER);
            VintageTrainTicketTheme.drawOutline(g, sx, hy - 1, shardW, 12, 0x99825396);
            g.drawString(font, shardStr, sx + 4, hy + 1, 0xFF6B3E80, false);

            int cx = sx - coinW - 4;
            g.fill(cx, hy - 1, cx + coinW, hy + 11, VintageTrainTicketTheme.PAPER_INNER);
            VintageTrainTicketTheme.drawOutline(g, cx, hy - 1, coinW, 12, VintageTrainTicketTheme.BRASS_MAIN);
            g.drawString(font, coinStr, cx + 4, hy + 1, 0xFF8A5E14, false);
            g.pose().popPose();
            leftLimitForSub = cx - 6;
        }

        String subTitle = SkinAssetIndex.isInstalled() ? "RICORD ARCHIVE" : "未装皮肤包";
        int subColor = SkinAssetIndex.isInstalled()
                ? VintageTrainTicketTheme.INK_FAINT
                : VintageTrainTicketTheme.STAMP_CRIMSON;
        if (titleEndX + 8 + font.width(subTitle) < leftLimitForSub) {
            g.drawString(font, subTitle, titleEndX + 8, hy + 1, subColor, false);
        }

        // 标题下方细虚线
        VintageTrainTicketTheme.drawPerforatedDividerHorizontal(g, ticketX + 12, contentTop - 3, ticketW - 24);
    }

    // ==================== 左侧分类存根栏 ====================

    private int sidebarListTop() {
        return contentTop + 4;
    }

    private int sidebarListHeight() {
        // 留出底部给今日职业卡凭证（空间够时显示）
        int reserve = (contentBottom - contentTop >= 215) ? 50 : 6;
        return Math.max(40, contentBottom - sidebarListTop() - reserve);
    }

    private int sidebarVisibleRows() {
        return Math.max(1, sidebarListHeight() / SIDEBAR_ROW_H);
    }

    private int sidebarMaxScroll() {
        return Math.max(0, CATEGORY_ORDER.length - sidebarVisibleRows());
    }

    private void renderSidebar(GuiGraphics g, int mouseX, int mouseY, float timeSec) {
        int listTop = sidebarListTop();
        int listH = sidebarListHeight();
        VintageTrainTicketTheme.drawInsetWell(g, sidebarX, listTop, sidebarW, listH);

        // 计算目标指示条 Y
        int selIdx = 0;
        for (int i = 0; i < CATEGORY_ORDER.length; i++) {
            if (CATEGORY_ORDER[i] == selectedCategory) {
                selIdx = i;
                break;
            }
        }
        int targetRow = selIdx - sidebarScroll;
        float targetIndY = listTop + 3 + targetRow * SIDEBAR_ROW_H;
        if (sidebarIndicatorY < 0) sidebarIndicatorY = targetIndY;
        else sidebarIndicatorY += (targetIndY - sidebarIndicatorY) * 0.28f;

        g.enableScissor(sidebarX + 1, listTop + 1, sidebarX + sidebarW - 1, listTop + listH - 1);

        int barReserve = sidebarMaxScroll() > 0 ? 8 : 2;
        for (int i = 0; i < CATEGORY_ORDER.length; i++) {
            int row = i - sidebarScroll;
            int ry = listTop + 2 + row * SIDEBAR_ROW_H;
            if (ry + SIDEBAR_ROW_H < listTop || ry > listTop + listH) continue;

            boolean selected = CATEGORY_ORDER[i] == selectedCategory;
            boolean hovered = mouseX >= sidebarX + 2 && mouseX < sidebarX + sidebarW - barReserve
                    && mouseY >= ry && mouseY < ry + SIDEBAR_ROW_H - 2;

            int rx = sidebarX + 3;
            int rw = sidebarW - barReserve - 4;
            int rh = SIDEBAR_ROW_H - 2;

            if (selected) {
                g.fill(rx, ry, rx + rw, ry + rh, VintageTrainTicketTheme.PAPER_CARD_SELECTED);
                VintageTrainTicketTheme.drawOutline(g, rx, ry, rw, rh, VintageTrainTicketTheme.BRASS_MAIN);
            } else if (hovered) {
                g.fill(rx, ry, rx + rw, ry + rh, VintageTrainTicketTheme.PAPER_CARD_HOVER);
            }

            // 刀/枪/帽/背饰分类在右侧标注微小“预览”菱形点
            boolean isPreviewCat = CATEGORY_ORDER[i] == Category.KNIFE
                    || CATEGORY_ORDER[i] == Category.REVOLVER
                    || CATEGORY_ORDER[i] == Category.HAT
                    || CATEGORY_ORDER[i] == Category.BACK;

            if (selected) {
                float p = 0.75f + 0.25f * Mth.sin(timeSec * 4.0f);
                VintageTrainTicketTheme.drawDiamondLamp(g, rx + 7, ry + rh / 2, 2,
                        isPreviewCat ? VintageTrainTicketTheme.LAMP_GREEN : VintageTrainTicketTheme.LAMP_AMBER, p);
            } else {
                g.fill(rx + 6, ry + rh / 2, rx + 8, ry + rh / 2 + 2, 0x888C7557);
            }

            String label = VintageTrainTicketTheme.clampText(font, CATEGORY_LABELS[i], rw - 16);
            g.drawString(font, label, rx + 14, ry + (rh - font.lineHeight) / 2 + 1,
                    selected ? VintageTrainTicketTheme.INK_DARK : VintageTrainTicketTheme.INK_BODY, false);
        }

        // 平滑滑动的左侧黄铜竖条
        if (targetRow >= 0 && targetRow < sidebarVisibleRows() + 1) {
            int iy = Math.round(sidebarIndicatorY);
            g.fill(sidebarX + 2, iy, sidebarX + 4, iy + SIDEBAR_ROW_H - 4, VintageTrainTicketTheme.BRASS_MAIN);
        }

        g.disableScissor();

        // 侧栏滚动条
        if (sidebarMaxScroll() > 0) {
            int sx = sidebarX + sidebarW - 6;
            int thumbH = Math.max(14, listH * sidebarVisibleRows() / CATEGORY_ORDER.length);
            int travel = Math.max(1, listH - thumbH);
            int thumbY = listTop + (int) ((long) travel * sidebarScroll / sidebarMaxScroll());
            VintageTrainTicketTheme.drawBrassScrollbar(g, sx, listTop + 1, 5, listH - 2, thumbY, thumbH, draggingSidebar);
        }

        // 底部今日职业卡小票签
        if (contentBottom - (listTop + listH) >= 52) {
            renderDailyCardSlip(g, sidebarX, listTop + listH + 4, sidebarW, contentBottom - (listTop + listH) - 8);
        }
    }

    private void renderDailyCardSlip(GuiGraphics g, int x, int y, int w, int h) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || h < 42) return;

        var backpack = ClientPlayerDataCache.backpack(mc.player.getUUID());
        boolean sameDay = java.time.LocalDate.now().toString().equals(backpack.dailyUsageDay);
        int uCiv = sameDay ? Math.max(0, backpack.dailyCardUses.getOrDefault(FactionCardType.CIVILIAN, 0)) : 0;
        int uKil = sameDay ? Math.max(0, backpack.dailyCardUses.getOrDefault(FactionCardType.KILLER, 0)) : 0;
        int uNeu = sameDay ? Math.max(0, backpack.dailyCardUses.getOrDefault(FactionCardType.NEUTRAL, 0)) : 0;
        int uNfk = sameDay ? Math.max(0, backpack.dailyCardUses.getOrDefault(FactionCardType.NEUTRAL_FOR_KILLER, 0)) : 0;
        int uSelf = sameDay ? Math.max(0, backpack.dailySelfSelectUses) : 0;

        int cCiv = io.wifi.starrailexpress.backpack.DailyCardUsage.getEffectiveFactionLimit(backpack, FactionCardType.CIVILIAN);
        int cKil = io.wifi.starrailexpress.backpack.DailyCardUsage.getEffectiveFactionLimit(backpack, FactionCardType.KILLER);
        int cNeu = io.wifi.starrailexpress.backpack.DailyCardUsage.getEffectiveFactionLimit(backpack, FactionCardType.NEUTRAL);
        int cNfk = io.wifi.starrailexpress.backpack.DailyCardUsage.getEffectiveFactionLimit(backpack, FactionCardType.NEUTRAL_FOR_KILLER);
        int cSelf = io.wifi.starrailexpress.backpack.DailyCardUsage.getEffectiveSelfSelectLimit(backpack);

        g.fill(x, y, x + w, y + h, VintageTrainTicketTheme.PAPER_CARD);
        VintageTrainTicketTheme.drawOutline(g, x, y, w, h, 0x998C6E44);
        g.fill(x + 1, y + 1, x + w - 1, y + 3, VintageTrainTicketTheme.BRASS_LIGHT);

        g.drawString(font, "今日验票记录", x + 5, y + 5, VintageTrainTicketTheme.INK_DARK, false);
        String sCiv = cCiv >= 0 ? "/" + cCiv : "";
        String sKil = cKil >= 0 ? "/" + cKil : "";
        String sNeu = cNeu >= 0 ? "/" + cNeu : "";
        String sNfk = cNfk >= 0 ? "/" + cNfk : "";
        String sSelf = cSelf >= 0 ? "/" + cSelf : "";

        g.pose().pushPose();
        g.pose().scale(0.85f, 0.85f, 1.0f);
        int sx = (int) ((x + 5) / 0.85f);
        int sy = (int) ((y + 17) / 0.85f);
        g.drawString(font, "平" + uCiv + sCiv + " 杀" + uKil + sKil, sx, sy, VintageTrainTicketTheme.INK_MUTED, false);
        g.drawString(font, "中" + uNeu + sNeu + " 杀中" + uNfk + sNfk, sx, sy + 11, VintageTrainTicketTheme.INK_MUTED, false);
        g.drawString(font, "自选卡: " + uSelf + sSelf, sx, sy + 22, VintageTrainTicketTheme.STAMP_CRIMSON, false);
        g.pose().popPose();
    }

    // ==================== 中间物品网格 ====================

    private void renderCenterSectionHeader(GuiGraphics g) {
        String catName = CATEGORY_LABELS[0];
        for (int i = 0; i < CATEGORY_ORDER.length; i++) {
            if (CATEGORY_ORDER[i] == selectedCategory) {
                catName = CATEGORY_LABELS[i];
                break;
            }
        }
        int y = contentTop + 4;
        g.drawString(font, catName + " (" + items.size() + ")", gridX + 2, y, VintageTrainTicketTheme.INK_DARK, false);
        String hint = (selectedCategory == Category.BOXES)
                ? "双击奖池 · 选中开箱"
                : (shouldShowPreview() ? "左键预览 · 右键装备 · F收藏" : "左键选中 · 右键装备 · F收藏");
        int hintW = font.width(hint);
        if (gridW - font.width(catName + " (" + items.size() + ")") > hintW + 8) {
            g.drawString(font, hint, gridX + gridW - hintW, y, VintageTrainTicketTheme.INK_MUTED, false);
        }
    }

    private void renderGrid(GuiGraphics g, int mouseX, int mouseY, float timeSec) {
        VintageTrainTicketTheme.drawInsetWell(g, gridX, gridY, gridW, gridH);
        hoveredItem = null;

        if (items.isEmpty()) {
            g.drawCenteredString(font, "此车厢隔间暂无藏品",
                    gridX + gridW / 2, gridY + gridH / 2 - 5, VintageTrainTicketTheme.INK_MUTED);
            return;
        }

        int totalCardW = cols * cardW + (cols - 1) * cardGap;
        int padX = Math.max(4, (gridW - totalCardW) / 2);
        int padY = 6;

        g.enableScissor(gridX + 1, gridY + 1, gridX + gridW - 1, gridY + gridH - 1);

        int startIdx = scrollOffset * cols;
        for (int i = startIdx; i < items.size(); i++) {
            int rel = i - startIdx;
            int row = rel / cols;
            int col = rel % cols;
            int x = gridX + padX + col * (cardW + cardGap);
            int y = gridY + padY + row * (cardH + cardGap);
            if (y > gridY + gridH) break;

            WarehouseItem item = items.get(i);
            boolean hovered = mouseX >= gridX && mouseX < gridX + gridW
                    && mouseY >= gridY && mouseY < gridY + gridH
                    && mouseX >= x && mouseX < x + cardW && mouseY >= y && mouseY < y + cardH;
            boolean isSelected = (selectedIndex == i);
            if (hovered) hoveredItem = item;

            float hp = cardHoverAnim.getOrDefault(i, 0.0f);
            float targetHp = (hovered || isSelected) ? 1.0f : 0.0f;
            hp += (targetHp - hp) * 0.25f;
            cardHoverAnim.put(i, hp);

            int qColor = VintageTrainTicketTheme.qualityColor(item.quality);
            VintageTrainTicketTheme.drawTicketCard(g, x, y, cardW, cardH, qColor,
                    item.quality > 0 || "selfselect".equals(item.type) || "box".equals(item.type),
                    isSelected, hovered, hp);

            int lift = Math.round(hp * 1.5f);
            renderItemIcon(g, item, x, y - lift);

            // 收藏金星 ★
            if (item.favorite) {
                g.drawString(font, "★", x + 3, y - lift + 3, 0xFFD4921E, false);
            }

            // 已装备小绿印章
            if (isItemCurrentlyEquipped(item)) {
                int bx = x + cardW - 14;
                int by = y - lift + 3;
                g.fill(bx, by, bx + 11, by + 9, VintageTrainTicketTheme.STAMP_GREEN);
                g.drawString(font, "装", bx + 1, by + 1, VintageTrainTicketTheme.INK_CREAM, false);
            }

            // 数量角标
            if (item.count > 1) {
                String cnt = "x" + item.count;
                g.drawString(font, cnt, x + cardW - font.width(cnt) - 2,
                        y - lift + cardH - 11, VintageTrainTicketTheme.INK_BODY, false);
            }

            // 底部名称（微缩防溢出）
            String shortName = VintageTrainTicketTheme.clampText(font, item.displayName, cardW - 4);
            g.drawString(font, shortName, x + (cardW - font.width(shortName)) / 2,
                    y - lift + cardH - 19, VintageTrainTicketTheme.INK_DARK, false);
        }

        g.disableScissor();
    }

    private void renderItemIcon(GuiGraphics g, WarehouseItem item, int x, int y) {
        int iconX = x + (cardW - 16) / 2;
        int iconY = y + 8;

        switch (item.type) {
            case "box" -> g.renderFakeItem(org.agmas.noellesroles.cs2.crate.CrateRegistry.boxIconStack(item.id), iconX, iconY);
            case "key" -> g.renderFakeItem(org.agmas.noellesroles.cs2.crate.CrateRegistry.keyIconStack(item.id), iconX, iconY);
            case "skin" -> {
                ItemStack skinStack = VintageTrainTicketTheme.resolveSafeSkinStack(item.id);
                if (skinStack != null) {
                    if (minecraft.player != null && StickerHelper.isStickerable(skinStack)) {
                        var layout = SREPlayerSkinsComponent.KEY.get(minecraft.player).getStickerLayout(item.id);
                        // 图鉴缓存由多个界面共享，玩家贴纸只写入副本。
                        if (!layout.isEmpty()) {
                            skinStack = skinStack.copy();
                            StickerHelper.set(skinStack, layout);
                        }
                    }
                    g.renderFakeItem(skinStack, iconX, iconY);
                } else {
                    String abbr = getAbbreviation(item.displayName);
                    g.drawCenteredString(font, abbr, x + cardW / 2, iconY + 4, VintageTrainTicketTheme.INK_BODY);
                }
            }
            case "music" -> g.renderFakeItem(new ItemStack(Items.MUSIC_DISC_13), iconX, iconY);
            case "card" -> VintageTrainTicketTheme.drawCardTexture(
                    g, VintageTrainTicketTheme.getFactionCardTexture(item.id), iconX - 3, iconY - 3, 22);
            case "selfselect" -> VintageTrainTicketTheme.drawCardTexture(
                    g, VintageTrainTicketTheme.CARD_TEX_SELFSELECT, iconX - 3, iconY - 3, 22);
            case "title" -> {
                var special = io.wifi.starrailexpress.content.title.SpecialTitles.get(item.id);
                if (special != null) {
                    Component badge = special.badge();
                    int bw = Math.max(1, font.width(badge));
                    float sc = Math.min(1.05f, (cardW - 8.0f) / bw);
                    float drawW = bw * sc;
                    float drawH = font.lineHeight * sc;
                    g.pose().pushPose();
                    g.pose().translate(x + (cardW - drawW) / 2.0f, iconY + (16.0f - drawH) / 2.0f + 1.0f, 0.0f);
                    g.pose().scale(sc, sc, 1.0f);
                    g.drawString(font, badge, 0, 0, 0xFFFFFFFF, false);
                    g.pose().popPose();
                } else {
                    var title = io.wifi.starrailexpress.content.title.TitleClientCache.get(item.id);
                    if (title != null) {
                        String t = VintageTrainTicketTheme.clampText(font, title.displayText(), cardW - 8);
                        g.drawCenteredString(font, t, x + cardW / 2, iconY + 4, title.rgb() | 0xFF000000);
                    } else {
                        g.renderFakeItem(new ItemStack(Items.NAME_TAG), iconX, iconY);
                    }
                }
            }
        }
    }

    // ==================== 右侧 3D 小人实时预览舱 ====================

    private record PreviewTarget(String itemType, String skinName, String displayName, int quality, boolean owned, boolean fromEquipped) {
    }

    /**
     * 解析右侧预览舱当前应当展示的皮肤：
     * 1. 若当前选中了刀皮 / 枪皮 / 帽子，优先展示该皮肤；
     * 2. 否则若当前分类为 刀 / 左轮手枪 / 帽子，展示玩家当前已装备的该类皮肤（或原版默认样式）。
     */
    private PreviewTarget resolvePreviewTarget() {
        var p = Minecraft.getInstance().player;
        if (p == null) return null;

        if (selectedItem != null && "skin".equals(selectedItem.type) && isPreviewableSkinId(selectedItem.id)) {
            String[] parts = selectedItem.id.split("/", 2);
            if (parts.length >= 2) {
                return new PreviewTarget(parts[0], parts[1], selectedItem.displayName,
                        selectedItem.quality, true, isSkinEquipped(parts[0], parts[1]));
            }
        }

        String catType = switch (selectedCategory) {
            case KNIFE -> "knife";
            case REVOLVER -> "revolver";
            case BAT -> "bat";
            case GRENADE -> "grenade";
            case HAT -> "hat";
            case BACK -> "back";
            default -> null;
        };
        return catType == null ? null : equippedPreview(catType);
    }

    private PreviewTarget equippedPreview(String catType) {
        SREPlayerSkinsComponent sc = SREPlayerSkinsComponent.KEY.get(minecraft.player);
        String equipped = sc.getEquippedSkin(catType);
        if ((equipped == null || equipped.isEmpty() || "default".equalsIgnoreCase(equipped))
                && "revolver".equals(catType)) {
            String gunEq = sc.getEquippedSkin("gun");
            if (gunEq != null && !gunEq.isEmpty() && !"default".equalsIgnoreCase(gunEq)) {
                catType = "gun";
                equipped = gunEq;
            }
        }

        if (equipped == null || equipped.isEmpty() || "default".equalsIgnoreCase(equipped)) {
            String defaultName = switch (catType) {
                case "knife" -> "默认小刀";
                case "bat" -> "默认棒球棍";
                case "grenade" -> "默认手雷";
                case "hat" -> "未佩戴帽子";
                case "back" -> "未佩戴背饰";
                default -> "默认左轮手枪";
            };
            return new PreviewTarget(catType, "default", defaultName, 0, false, true);
        }
        String skinId = catType + "/" + equipped;
        boolean owned = CS2InventoryComponent.KEY.get(minecraft.player).hasSkin(skinId);
        return new PreviewTarget(catType, equipped, CS2SkinInfo.getName(skinId),
                getSkinQuality(catType, equipped), owned, true);
    }

    private boolean isShowing3DPlayerPreview() {
        return selectedItem == null || "skin".equals(selectedItem.type);
    }

    private void renderSkinPreviewBooth(GuiGraphics g, int mouseX, int mouseY, float timeSec) {
        g.enableScissor(previewX - 2, previewY - 2, previewX + previewW + 2, previewY + previewH + 2);

        // 预览舱复古纸底
        g.fill(previewX, previewY, previewX + previewW, previewY + previewH, VintageTrainTicketTheme.PAPER_CARD);
        VintageTrainTicketTheme.drawOutline(g, previewX, previewY, previewW, previewH, VintageTrainTicketTheme.BRASS_MAIN);

        int cx = previewX + previewW / 2;
        boolean show3D = isShowing3DPlayerPreview();
        PreviewTarget pt = show3D ? resolvePreviewTarget() : null;

        // 顶部标题条
        g.fill(previewX + 1, previewY + 1, previewX + previewW - 1, previewY + 18, VintageTrainTicketTheme.PAPER_INNER);
        VintageTrainTicketTheme.drawDiamondLamp(g, previewX + 9, previewY + 9, 2,
                show3D ? VintageTrainTicketTheme.LAMP_GREEN : VintageTrainTicketTheme.LAMP_AMBER,
                0.7f + 0.3f * Mth.sin(timeSec * 3.5f));
        String title = "藏品详情检视";
        if (!show3D && selectedItem != null) {
            title = switch (selectedItem.type) {
                case "card" -> "职业卡 · 大图预览";
                case "selfselect" -> "自选卡 · 特快通行证";
                case "box" -> "补给箱 · 详情检视";
                case "key" -> "列车钥匙 · 详情";
                case "music" -> "音乐盒 · 唱片试听";
                case "title" -> "列车称号 · 铭牌预览";
                default -> "藏品详情";
            };
        } else if (pt != null) {
            title = switch (pt.itemType) {
                case "knife" -> "刀皮 · 3D 实时预览";
                case "bat" -> "球棒 · 3D 实时预览";
                case "grenade" -> "手雷 · 3D 实时预览";
                case "hat" -> "帽子 · 3D 实时预览";
                case "back" -> "背饰 · 3D 实时预览";
                default -> "枪皮 · 3D 实时预览";
            };
        }
        g.drawString(font, VintageTrainTicketTheme.clampText(font, title, previewW - 22),
                previewX + 16, previewY + 6, VintageTrainTicketTheme.INK_DARK, false);

        // 暖光展示舞台框
        int stageX = previewX + 5;
        int stageY = previewY + 20;
        int stageW = previewW - 10;
        int stageH = Math.max(66, previewH - 72);
        VintageTrainTicketTheme.drawStageFrame(g, stageX, stageY, stageW, stageH, timeSec);

        int stageCx = stageX + stageW / 2;
        int stageCy = stageY + stageH / 2;
        int floatY = Math.round(Mth.sin(timeSec * 2.2f) * 2.0f);

        if (show3D) {
            // 360° 鼠标可自由拖拽旋转的 3D 玩家实时预览
            if (minecraft != null && minecraft.player != null && stageW >= 40 && stageH >= 50) {
                float idleSway = (draggingPreview || userDraggedPreview) ? 0.0f : Mth.sin(timeSec * 1.1f) * 14.0f;
                int modelScale = Mth.clamp(Math.min(stageW, stageH) / 3 + 5, 22, 46);
                ItemStack handOverride = resolvePreviewHandStack(pt);
                String hatOverride = resolvePreviewHatName(pt);
                String backOverride = resolvePreviewBackName(pt);
                VintageTrainTicketTheme.renderDraggablePlayer3D(
                        g, stageX + 2, stageY + 2, stageX + stageW - 2, stageY + stageH - 2,
                        modelScale, previewYawOffset + idleSway, previewPitchOffset,
                        minecraft.player, handOverride, hatOverride, backOverride);
            }

            // 360° 拖拽提示
            g.pose().pushPose();
            g.pose().scale(0.75f, 0.75f, 1.0f);
            String dragHint = "左键360°拖拽 · 右键复位";
            g.drawString(font, dragHint,
                    (int) ((cx - font.width(dragHint) * 0.375f) / 0.75f),
                    (int) ((stageY + stageH - 9) / 0.75f),
                    0xCCDFC89D, false);
            g.pose().popPose();
        } else if (selectedItem != null) {
            // 非皮肤类物品：大图展示（职业卡/箱子/钥匙/音乐盒黑胶唱盘/称号黄铜铭牌）
            switch (selectedItem.type) {
                case "card", "selfselect" -> {
                    int bigSize = Math.min(Math.min(stageW, stageH) - 18, 56);
                    var tex = "selfselect".equals(selectedItem.type)
                            ? VintageTrainTicketTheme.CARD_TEX_SELFSELECT
                            : VintageTrainTicketTheme.getFactionCardTexture(selectedItem.id);
                    VintageTrainTicketTheme.drawCardTexture(g, tex,
                            stageCx - bigSize / 2, stageCy - bigSize / 2 - 2 + floatY, bigSize);
                }
                case "box", "key" -> {
                    ItemStack bigStack = "box".equals(selectedItem.type)
                            ? org.agmas.noellesroles.cs2.crate.CrateRegistry.boxIconStack(selectedItem.id)
                            : org.agmas.noellesroles.cs2.crate.CrateRegistry.keyIconStack(selectedItem.id);
                    float sc = Math.min(3.2f, Math.max(2.0f, (Math.min(stageW, stageH) - 24) / 16.0f));
                    int sz = Math.round(16 * sc);
                    g.pose().pushPose();
                    g.pose().translate(stageCx - sz / 2.0f, stageCy - sz / 2.0f - 2 + floatY, 120);
                    g.pose().scale(sc, sc, 1.0f);
                    g.renderFakeItem(bigStack, 0, 0);
                    g.pose().popPose();
                }
                case "music" -> {
                    boolean playing = isPreviewMusicPlaying(selectedItem.id);
                    int discR = Math.min(Math.min(stageW, stageH) / 2 - 14, 24);
                    VintageTrainTicketTheme.drawVintageMusicDisc(
                            g, stageCx, stageCy - (playing ? 4 : 0), discR, timeSec, playing);
                }
                case "title" -> {
                    var special = io.wifi.starrailexpress.content.title.SpecialTitles.get(selectedItem.id);
                    String pName = (minecraft != null && minecraft.player != null)
                            ? minecraft.player.getName().getString() : "乘客";
                    if (special != null) {
                        VintageTrainTicketTheme.drawSpecialTitleShowcase(
                                g, font, stageX, stageY, stageW, stageH, special, pName, floatY, timeSec);
                    } else {
                        var titleObj = io.wifi.starrailexpress.content.title.TitleClientCache.get(selectedItem.id);
                        String tText = titleObj != null ? titleObj.displayText() : selectedItem.displayName;
                        int tRgb = titleObj != null ? titleObj.rgb() : 0xE8CA89;
                        int pw = Math.max(48, stageW - 14);
                        int ph = 24;
                        int plaqueY = stageCy - ph / 2 - 8 + floatY / 2;
                        VintageTrainTicketTheme.drawVintageTitlePlaque(
                                g, font, stageCx - pw / 2, plaqueY, pw, ph, tText, tRgb, timeSec);

                        // 普通称号也顺带展示局内名牌拼装效果
                        int pillY = plaqueY + ph + 10;
                        if (titleObj != null && pillY + 16 <= stageY + stageH - 2) {
                            Component preview = titleObj.suffix()
                                    ? Component.literal(pName).append(titleObj.spacedComponent())
                                    : titleObj.spacedComponent().append(Component.literal(pName));
                            int rw = Math.max(1, font.width(preview));
                            float sc = Math.min(1.0f, (stageW - 18.0f) / rw);
                            int pillW = Math.min(stageW - 10, Math.round(rw * sc) + 12);
                            g.fill(stageCx - pillW / 2, pillY, stageCx + pillW / 2, pillY + 15, 0xA8111116);
                            g.pose().pushPose();
                            g.pose().translate(stageCx - (rw * sc) / 2.0f,
                                    pillY + (15.0f - font.lineHeight * sc) / 2.0f + 0.5f, 0.0f);
                            g.pose().scale(sc, sc, 1.0f);
                            g.drawString(font, preview, 0, 0, 0xFFFFFFFF, true);
                            g.pose().popPose();
                        }
                    }
                }
                default -> { }
            }
        }

        // 装备/卸下瞬间盖章特效
        if (stampAnim > 0.01f && !stampText.isEmpty()) {
            float pop = 1.0f + stampAnim * 0.55f;
            int alpha = (int) (Math.min(1.0f, stampAnim * 2.4f) * 215);
            VintageTrainTicketTheme.drawPostmark(g, font, cx, stageCy, 22,
                    stampText, "RICORD", VintageTrainTicketTheme.withAlpha(stampColor, alpha), pop);
        }

        // 下方名称、品质与状态
        int infoY = stageY + stageH + 4;
        if (show3D && pt != null) {
            String name = VintageTrainTicketTheme.clampText(font, pt.displayName, previewW - 8);
            g.drawCenteredString(font, name, cx, infoY, VintageTrainTicketTheme.INK_DARK);

            boolean equipped = pt.owned && isSkinEquipped(pt.itemType, pt.skinName);
            String sub;
            int subColor;
            if (!pt.owned) {
                sub = "未装备特殊皮肤";
                subColor = VintageTrainTicketTheme.INK_MUTED;
            } else if (equipped) {
                sub = "● 已装备 · " + VintageTrainTicketTheme.qualityName(pt.quality);
                subColor = VintageTrainTicketTheme.STAMP_GREEN;
            } else {
                sub = "○ 试穿 · " + VintageTrainTicketTheme.qualityName(pt.quality);
                subColor = VintageTrainTicketTheme.qualityColor(pt.quality);
            }
            g.drawCenteredString(font, VintageTrainTicketTheme.clampText(font, sub, previewW - 8),
                    cx, infoY + 10, subColor);
        } else if (selectedItem != null) {
            String name = VintageTrainTicketTheme.clampText(font, selectedItem.displayName, previewW - 8);
            g.drawCenteredString(font, name, cx, infoY, VintageTrainTicketTheme.INK_DARK);

            String sub = switch (selectedItem.type) {
                case "card", "selfselect" -> "持有 " + selectedItem.count + " 张 · 点击下方使用";
                case "box" -> {
                    String k = org.agmas.noellesroles.client.data.CS2ClientBoxCache.getKeyName(selectedItem.id);
                    yield (k != null && !k.isEmpty())
                            ? ("数量 x" + selectedItem.count + " · 需" + resolveKeyDisplayName(k))
                            : ("数量 x" + selectedItem.count + " · 可直接开启");
                }
                case "key" -> "数量 x" + selectedItem.count + " · 开启对应补给箱";
                case "music" -> isPreviewMusicPlaying(selectedItem.id)
                        ? "♪ 正在试听 MVP 片段..."
                        : (isItemCurrentlyEquipped(selectedItem) ? "● 当前已装备 · 可试听" : "○ 未装备 · 点击试听");
                case "title" -> {
                    boolean isSpec = io.wifi.starrailexpress.content.title.SpecialTitles.get(selectedItem.id) != null;
                    boolean eq = isItemCurrentlyEquipped(selectedItem);
                    yield isSpec
                            ? (eq ? "● 当前已佩戴 · 特殊徽章" : "○ 未佩戴 · 特殊徽章")
                            : (eq ? "● 当前已佩戴称号" : "○ 未佩戴称号");
                }
                default -> "持有 x" + selectedItem.count;
            };
            int subColor = switch (selectedItem.type) {
                case "music", "title" -> isItemCurrentlyEquipped(selectedItem)
                        ? VintageTrainTicketTheme.STAMP_GREEN
                        : VintageTrainTicketTheme.INK_MUTED;
                case "selfselect" -> VintageTrainTicketTheme.STAMP_CRIMSON;
                default -> VintageTrainTicketTheme.INK_MUTED;
            };
            g.drawCenteredString(font, VintageTrainTicketTheme.clampText(font, sub, previewW - 8),
                    cx, infoY + 10, subColor);
        }

        g.disableScissor();
    }

    private ItemStack resolvePreviewHandStack(PreviewTarget pt) {
        if (pt == null || "hat".equals(pt.itemType) || "back".equals(pt.itemType)) {
            return null;
        }
        ItemStack stack = switch (pt.itemType) {
            case "knife" -> TMMItems.KNIFE.getDefaultInstance();
            case "bat" -> TMMItems.BAT.getDefaultInstance();
            case "grenade" -> TMMItems.GRENADE.getDefaultInstance();
            case "bow" -> TMMItems.BOW.getDefaultInstance();
            case "crossbow" -> TMMItems.CROSSBOW.getDefaultInstance();
            default -> TMMItems.REVOLVER.getDefaultInstance();
        };
        if (!"default".equals(pt.skinName)) {
            stack.set(SREDataComponentTypes.SKIN, pt.skinName);
        }
        if (minecraft.player != null) {
            StickerHelper.set(stack, SREPlayerSkinsComponent.KEY.get(minecraft.player)
                    .getStickerLayout(pt.itemType + "/" + pt.skinName));
        }
        return stack;
    }

    private String resolvePreviewHatName(PreviewTarget pt) {
        if (pt == null || !"hat".equals(pt.itemType)) {
            return null;
        }
        return "default".equals(pt.skinName) ? "" : pt.skinName;
    }

    private String resolvePreviewBackName(PreviewTarget pt) {
        if (pt == null || !"back".equals(pt.itemType)) {
            return null;
        }
        return "default".equals(pt.skinName) ? "" : pt.skinName;
    }

    private void renderTicketFooter(GuiGraphics g) {
        VintageTrainTicketTheme.drawPerforatedDividerHorizontal(g, ticketX + 12, contentBottom - 1, ticketW - 24);
        var player = Minecraft.getInstance().player;
        if (player != null) {
            CS2InventoryComponent inv = CS2InventoryComponent.KEY.get(player);
            String shardHint = "✦ 开箱获 1 神话碎片（不含音乐盒/贴纸箱） · 持有 " + inv.getMythicShards();
            int leftX = ticketX + 14;
            int maxW = (bottomButtonsLeftX == Integer.MAX_VALUE)
                    ? (ticketW - 28)
                    : (bottomButtonsLeftX - leftX - 8);
            if (maxW >= 48) {
                g.drawString(font, VintageTrainTicketTheme.clampText(font, shardHint, maxW),
                        leftX, ticketY + ticketH - 20, VintageTrainTicketTheme.INK_MUTED, false);
            }
        }
    }

    // ==================== 滚动条 ====================

    private int visibleRows() {
        return Math.max(1, (gridH - 8) / (cardH + cardGap));
    }

    private int totalRows() {
        return (items.size() + cols - 1) / Math.max(1, cols);
    }

    private int maxScrollRows() {
        return Math.max(0, totalRows() - visibleRows());
    }

    private int scrollbarX() {
        return gridX + gridW + 2;
    }

    private int scrollbarTop() {
        return gridY;
    }

    private int scrollbarHeight() {
        return gridH;
    }

    private int thumbHeight() {
        int track = scrollbarHeight();
        int total = Math.max(1, totalRows());
        return Math.max(16, (int) ((long) track * visibleRows() / total));
    }

    private int thumbY() {
        int maxRows = maxScrollRows();
        if (maxRows <= 0) return scrollbarTop();
        int travel = scrollbarHeight() - thumbHeight();
        return scrollbarTop() + (int) ((long) travel * scrollOffset / maxRows);
    }

    private void scrollRows(int deltaRows) {
        scrollOffset = Mth.clamp(scrollOffset + deltaRows, 0, maxScrollRows());
    }

    private void dragScrollbarTo(double mouseY) {
        int travel = scrollbarHeight() - thumbHeight();
        if (travel <= 0) {
            scrollOffset = 0;
            return;
        }
        double ratio = Mth.clamp((mouseY - scrollbarTop()) / (double) travel, 0.0, 1.0);
        scrollOffset = (int) Math.round(ratio * maxScrollRows());
    }

    private boolean overScrollbar(double mouseX, double mouseY) {
        return maxScrollRows() > 0
                && mouseX >= scrollbarX() && mouseX < scrollbarX() + 6
                && mouseY >= scrollbarTop() && mouseY < scrollbarTop() + scrollbarHeight();
    }

    private void renderScrollbar(GuiGraphics g, int mouseX, int mouseY) {
        if (maxScrollRows() <= 0) return;
        boolean active = draggingScrollbar || overScrollbar(mouseX, mouseY);
        VintageTrainTicketTheme.drawBrassScrollbar(g, scrollbarX(), scrollbarTop(), 6, scrollbarHeight(),
                thumbY(), thumbHeight(), active);
    }

    // ==================== 悬停提示 ====================

    private void renderTooltip(GuiGraphics g, int mouseX, int mouseY) {
        if (hoveredItem == null) return;
        List<Component> tooltip = new ArrayList<>();
        tooltip.add(Component.literal(hoveredItem.displayName));

        String typeLabel = getTypeLabel(hoveredItem.type);
        if ("skin".equals(hoveredItem.type) && hoveredItem.id.contains("/")) {
            typeLabel = CS2SkinInfo.getItemTypeName(hoveredItem.id.split("/")[0]);
        }
        tooltip.add(Component.literal("类型: " + typeLabel).withStyle(ChatFormatting.GRAY));
        if (hoveredItem.id != null && !hoveredItem.id.isEmpty()) {
            tooltip.add(Component.literal("ID: " + hoveredItem.id).withStyle(ChatFormatting.DARK_AQUA));
        }

        if (hoveredItem.quality > 0) {
            tooltip.add(Component.literal("品质: " + VintageTrainTicketTheme.qualityName(hoveredItem.quality))
                    .withStyle(ChatFormatting.GOLD));
        }
        if (hoveredItem.description != null && !hoveredItem.description.isEmpty()) {
            tooltip.add(Component.literal(hoveredItem.description).withStyle(ChatFormatting.DARK_GRAY));
        }

        if ("box".equals(hoveredItem.type)) {
            String keyName = org.agmas.noellesroles.client.data.CS2ClientBoxCache.getKeyName(hoveredItem.id);
            if (keyName != null && !keyName.isEmpty()) {
                tooltip.add(Component.literal("需要钥匙: " + resolveKeyDisplayName(keyName))
                        .withStyle(ChatFormatting.AQUA));
            }
            tooltip.add(Component.literal("双击查看奖池 | 选中后点击「开启箱子」").withStyle(ChatFormatting.YELLOW));
        } else if ("skin".equals(hoveredItem.type)) {
            if (isPreviewableSkinId(hoveredItem.id)) {
                tooltip.add(Component.literal("左键右侧小人预览 | 右键立即装备/卸下").withStyle(ChatFormatting.YELLOW));
            } else {
                tooltip.add(Component.literal("右键装备 / 卸下皮肤").withStyle(ChatFormatting.YELLOW));
            }
            if (isItemCurrentlyEquipped(hoveredItem)) {
                tooltip.add(Component.literal("✔ 当前已装备").withStyle(ChatFormatting.GREEN));
            }
        } else if ("selfselect".equals(hoveredItem.type)) {
            tooltip.add(Component.literal("左键打开阵营与职业选择界面").withStyle(ChatFormatting.YELLOW));
        } else if ("card".equals(hoveredItem.type)) {
            tooltip.add(Component.literal("左键使用职业卡").withStyle(ChatFormatting.YELLOW));
        } else if ("music".equals(hoveredItem.type) || "title".equals(hoveredItem.type)) {
            tooltip.add(Component.literal("右键装备 / 卸下").withStyle(ChatFormatting.YELLOW));
            if (isItemCurrentlyEquipped(hoveredItem)) {
                tooltip.add(Component.literal("✔ 当前已装备").withStyle(ChatFormatting.GREEN));
            }
        }
        if (hoveredItem.favorite) {
            tooltip.add(Component.literal("★ 已收藏（按 F 取消）").withStyle(ChatFormatting.GOLD));
        }

        SkinTooltip.render(g, font, tooltip, mouseX, mouseY);
    }

    // ==================== 鼠标与键盘交互 ====================

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }

        // 网格滚动条
        if (stickerPanel == null && button == 0 && overScrollbar(mouseX, mouseY)) {
            draggingScrollbar = true;
            dragScrollbarTo(mouseY);
            return true;
        }

        // 侧栏滚动条
        int listTop = sidebarListTop();
        int listH = sidebarListHeight();
        if (button == 0 && sidebarMaxScroll() > 0
                && mouseX >= sidebarX + sidebarW - 8 && mouseX < sidebarX + sidebarW
                && mouseY >= listTop && mouseY < listTop + listH) {
            draggingSidebar = true;
            dragSidebarTo(mouseY);
            return true;
        }

        // 左侧分类点击
        if (button == 0 && mouseX >= sidebarX && mouseX < sidebarX + sidebarW - (sidebarMaxScroll() > 0 ? 8 : 0)
                && mouseY >= listTop && mouseY < listTop + listH) {
            for (int i = 0; i < CATEGORY_ORDER.length; i++) {
                int row = i - sidebarScroll;
                int ry = listTop + 2 + row * SIDEBAR_ROW_H;
                if (mouseY >= ry && mouseY < ry + SIDEBAR_ROW_H - 2) {
                    if (selectedCategory != CATEGORY_ORDER[i]) {
                        selectCategory(CATEGORY_ORDER[i]);
                        Minecraft.getInstance().getSoundManager().play(
                                SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.05f));
                    }
                    return true;
                }
            }
        }

        if (stickerPanel != null) return stickerPanel.mouseClicked(mouseX, mouseY, button);

        // 右侧 3D 小人展示舞台拖拽旋转（左键 360° 自由拖拽，右键复位角度）
        if (isShowing3DPlayerPreview() && previewW > 40
                && mouseX >= previewX + 5 && mouseX < previewX + previewW - 5
                && mouseY >= previewY + 20 && mouseY < previewY + previewH - 52) {
            if (button == 0) {
                draggingPreview = true;
                userDraggedPreview = true;
                lastDragX = mouseX;
                lastDragY = mouseY;
                return true;
            } else if (button == 1) {
                previewYawOffset = -24.0f;
                previewPitchOffset = 4.0f;
                userDraggedPreview = false;
                return true;
            }
        }

        // 中间网格点击
        if (hoveredItem != null) {
            long now = System.currentTimeMillis();
            boolean isDoubleClick = hoveredItem.id.equals(lastClickItemId) && (now - lastClickTime) < 400L;
            lastClickTime = now;
            lastClickItemId = hoveredItem.id;

            if (button == 0) {
                if (selectedItem != hoveredItem) {
                    stopMusicPreview();
                }
                selectedItem = hoveredItem;
                selectedIndex = items.indexOf(hoveredItem);
                layoutBottomButtons();

                if (isDoubleClick && "box".equals(hoveredItem.type)) {
                    pendingPreviewBoxId = hoveredItem.id;
                    ClientPlayNetworking.send(
                            new org.agmas.noellesroles.cs2.network.BoxPreviewRequestC2SPayload(hoveredItem.id));
                    return true;
                }
                if (isDoubleClick && "selfselect".equals(hoveredItem.type)) {
                    minecraft.setScreen(new SelfSelectCardScreen(this));
                    return true;
                }
                if (isDoubleClick && "card".equals(hoveredItem.type)) {
                    activateFactionCard(hoveredItem);
                    return true;
                }
                Minecraft.getInstance().getSoundManager().play(
                        SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.15f));
                return true;
            } else if (button == 1) {
                if (selectedItem != hoveredItem) {
                    stopMusicPreview();
                }
                selectedItem = hoveredItem;
                selectedIndex = items.indexOf(hoveredItem);
                if ("skin".equals(hoveredItem.type)) {
                    equipOrUnequipSkinId(hoveredItem.id);
                } else if ("music".equals(hoveredItem.type)) {
                    toggleMusicBox(hoveredItem.id);
                } else if ("title".equals(hoveredItem.type)) {
                    toggleTitle(hoveredItem.id);
                }
                layoutBottomButtons();
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (button == 0 && draggingPreview) {
            previewYawOffset = (previewYawOffset + (float) (mouseX - lastDragX) * 1.35f) % 360.0f;
            previewPitchOffset = Mth.clamp(previewPitchOffset + (float) (mouseY - lastDragY) * 0.65f, -35f, 35f);
            lastDragX = mouseX;
            lastDragY = mouseY;
            return true;
        }
        if (button == 0 && draggingSidebar) {
            dragSidebarTo(mouseY);
            return true;
        }
        if (button == 0 && draggingScrollbar) {
            dragScrollbarTo(mouseY);
            return true;
        }
        if (stickerPanel != null) return stickerPanel.mouseDragged(mouseX, mouseY, button, dragX, dragY);
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0 && (draggingPreview || draggingScrollbar || draggingSidebar)) {
            draggingPreview = false;
            draggingScrollbar = false;
            draggingSidebar = false;
            return true;
        }
        if (stickerPanel != null) return stickerPanel.mouseReleased(mouseX, mouseY, button);
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double deltaX, double deltaY) {
        if (mouseX >= sidebarX && mouseX < sidebarX + sidebarW && sidebarMaxScroll() > 0) {
            sidebarScroll = Mth.clamp(sidebarScroll - (int) Math.signum(deltaY), 0, sidebarMaxScroll());
            return true;
        }
        if (stickerPanel != null) return stickerPanel.mouseScrolled(mouseX, mouseY, deltaX, deltaY);
        scrollRows(-(int) Math.signum(deltaY));
        return true;
    }

    private void dragSidebarTo(double mouseY) {
        int listTop = sidebarListTop();
        int listH = sidebarListHeight();
        int max = sidebarMaxScroll();
        if (max <= 0) {
            sidebarScroll = 0;
            return;
        }
        double ratio = Mth.clamp((mouseY - listTop) / (double) Math.max(1, listH), 0.0, 1.0);
        sidebarScroll = (int) Math.round(ratio * max);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (stickerPanel != null) return stickerPanel.keyPressed(keyCode, scanCode, modifiers);
        if (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_F && selectedItem != null) {
            toggleFavorite(selectedItem);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void toggleFavorite(WarehouseItem item) {
        if (item == null) return;
        ClientPlayNetworking.send(new ToggleFavoriteC2SPayload(item.type, item.id));
        String key = CS2InventoryComponent.favoriteKey(item.type, item.id);
        pendingFavorites.put(key, !item.favorite);
        String selType = item.type;
        String selId = item.id;
        refreshItems();
        reselect(selType, selId);
    }

    private void reselect(String type, String id) {
        for (int i = 0; i < items.size(); i++) {
            WarehouseItem it = items.get(i);
            if (it.type.equals(type) && it.id.equals(id)) {
                selectedItem = it;
                selectedIndex = i;
                break;
            }
        }
        layoutBottomButtons();
    }

    @Override
    public void onClose() {
        if (stickerPanel != null) {
            stickerPanel = null;
            return;
        }
        if (minecraft != null && parent != null) {
            minecraft.setScreen(parent);
            return;
        }
        super.onClose();
    }

    @Override
    public void removed() {
        stopMusicPreview();
        HatFeatureRenderer.setPreviewHat(null);
        BackFeatureRenderer.setPreviewBack(null);
        super.removed();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ==================== 辅助方法 ====================

    private static String cardName(FactionCardType type) {
        return switch (type) {
            case KILLER -> "杀手职业卡";
            case CIVILIAN -> "平民职业卡";
            case NEUTRAL -> "中立职业卡";
            case NEUTRAL_FOR_KILLER -> "杀手中立职业卡";
            default -> type.questKey;
        };
    }

    private static boolean isSkinCategory(Category c) {
        return c == Category.ALL || c == Category.KNIFE || c == Category.REVOLVER
                || c == Category.BAT || c == Category.GRENADE || c == Category.HAT
                || c == Category.BACK;
    }

    private static boolean skinCategoryMatches(Category c, String itemType) {
        if (c == Category.ALL) return true;
        return switch (c) {
            case KNIFE -> "knife".equals(itemType);
            case REVOLVER -> "revolver".equals(itemType) || "gun".equals(itemType);
            case BAT -> "bat".equals(itemType);
            case GRENADE -> "grenade".equals(itemType);
            case HAT -> "hat".equals(itemType);
            case BACK -> "back".equals(itemType);
            default -> false;
        };
    }

    private void sendCommand(String command) {
        if (minecraft == null || minecraft.player == null || minecraft.player.connection == null) return;
        minecraft.player.connection.sendCommand(command.startsWith("/") ? command.substring(1) : command);
    }

    private static String formatBoxId(String boxId) {
        return boxId == null ? "" : boxId.replace('_', ' ');
    }

    private int getSkinQuality(String itemType, String skinName) {
        ItemSkinManager.Skin skin = ItemSkinManager.getSkinFromName(itemType, skinName);
        if (skin == null) return 0;
        int color = skin.getColor() | 0xFF000000;
        for (int i = 0; i < RAW_QUALITY_COLORS.length; i++) {
            if (RAW_QUALITY_COLORS[i] == color) return i;
        }
        return 0;
    }

    private static ItemStack getSkinItemStack(String skinId) {
        return VintageTrainTicketTheme.resolveSafeSkinStack(skinId);
    }

    private static String getAbbreviation(String name) {
        if (name == null || name.isEmpty()) return "?";
        String[] words = name.trim().split("\\s+");
        if (words.length >= 2) {
            return ("" + words[0].charAt(0) + words[1].charAt(0)).toUpperCase();
        }
        return name.substring(0, Math.min(2, name.length())).toUpperCase();
    }

    private static String getTypeLabel(String type) {
        return switch (type) {
            case "box" -> "箱子";
            case "key" -> "钥匙";
            case "skin" -> "皮肤";
            case "music" -> "音乐盒";
            case "card" -> "职业卡";
            case "selfselect" -> "自选职业卡";
            case "title" -> "称号";
            default -> type;
        };
    }

    private static String resolveKeyDisplayName(String keyId) {
        if (keyId == null || keyId.isEmpty()) return "";
        if (org.agmas.noellesroles.cs2.crate.CrateRegistry.isValidKeyId(keyId)) {
            return org.agmas.noellesroles.cs2.crate.CrateRegistry.keyDisplayName(keyId);
        }
        try {
            for (org.agmas.noellesroles.cs2.ShopConfig.ShopItem item
                    : org.agmas.noellesroles.cs2.ShopConfig.getInstance().getShopItems()) {
                if ("key".equals(item.type) && keyId.equals(item.id)) {
                    return item.name;
                }
            }
        } catch (Throwable ignored) {
        }
        String cached = org.agmas.noellesroles.client.data.CS2ClientBoxCache.getKeyDisplayName(keyId);
        return !cached.isEmpty() ? cached : keyId.replace('_', ' ');
    }

    private static class WarehouseItem {
        final String type;
        final String id;
        final String displayName;
        final String description;
        final int count;
        final int quality;
        boolean favorite;

        WarehouseItem(String type, String id, String displayName, String description,
                      int count, int quality, boolean favorite) {
            this.type = type;
            this.id = id;
            this.displayName = displayName;
            this.description = description;
            this.count = count;
            this.quality = quality;
            this.favorite = favorite;
        }
    }
}
