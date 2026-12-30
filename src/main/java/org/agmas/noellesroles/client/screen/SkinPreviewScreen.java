package org.agmas.noellesroles.client.screen;

import io.wifi.starrailexpress.cca.CS2InventoryComponent;
import io.wifi.starrailexpress.cca.SREPlayerSkinsComponent;
import io.wifi.starrailexpress.client.render.entity.BackFeatureRenderer;
import io.wifi.starrailexpress.client.render.entity.HatFeatureRenderer;
import io.wifi.starrailexpress.client.util.SkinAssetIndex;
import io.wifi.starrailexpress.content.musicbox.MusicBox;
import io.wifi.starrailexpress.content.musicbox.MusicBoxRegistry;
import io.wifi.starrailexpress.index.SREDataComponentTypes;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.util.ItemSkinManager;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.agmas.noellesroles.cs2.CS2SkinInfo;
import org.agmas.noellesroles.cs2.network.EquipSkinC2SPayload;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 复古列车 · 皮肤与音乐盒全图鉴界面（替代原饰品工坊）。
 * <p>
 * 透明复古火车票风格：
 * <ul>
 *     <li>左侧分类存根栏：全部 / 刀 / 枪 / 手雷 / 棒球棍 / 帽子 / 音乐盒；</li>
 *     <li>中间藏品网格：按品质与拥有状态排布，含已拥有绿印标记；</li>
 *     <li>右侧预览舱：选中武器/帽子时展示 360° 鼠标可自由拖拽的 3D 人物实时预览（已拥有可一键装备）；
 *         选中音乐盒时展示复古黑胶唱盘，必须点击「试听预览」按钮才会播放，绝不选中即自动播放。</li>
 * </ul>
 * </p>
 */
public class SkinPreviewScreen extends Screen {

    private static final int[] RAW_QUALITY_COLORS = {
            0xFFEEEEEE, 0xFF33FF55, 0xFFAAAAFF, 0xFFAA55FF, 0xFFFFAA55, 0xFFFF3F3F, 0xFF8B7A2E
    };

    private static final Set<String> PREVIEW_EXCLUDED_SKINS = Set.of(
            "knife/knife_anxing_1", "knife/knife_anxing_2",
            "knife/knife_emozhidao_2",
            "revolver/revolver_shengxuan_1", "revolver/revolver_shengxuan_2",
            "revolver/revolver_jianshouzhe_1", "revolver/revolver_jianshouzhe_2",
            "back/back_cat_maid");

    private enum Category {
        ALL("全部图鉴"),
        KNIFE("刀皮"),
        REVOLVER("枪皮"),
        GRENADE("手雷"),
        BAT("棒球棍"),
        HAT("帽子"),
        BACK("背饰"),
        MUSIC("音乐盒");

        final String label;

        Category(String label) {
            this.label = label;
        }
    }

    private static final Category[] CATEGORIES = Category.values();

    private static class Entry {
        String type;    // "skin" | "music"
        String id;
        String name;
        String desc;
        int quality;    // 音乐盒为 -1
        boolean owned;
    }

    @Nullable
    private final Screen parent;
    @Nullable
    private final String initialSkinId;

    private final List<Entry> allEntries = new ArrayList<>();
    private final List<Entry> entries = new ArrayList<>();
    private final Map<Integer, Float> cardHoverAnim = new HashMap<>();

    private Category selectedCategory = Category.ALL;
    private int selectedIndex = -1;
    private int scrollOffset = 0;
    @Nullable
    private Entry hoveredEntry = null;

    // 音乐盒试听状态（仅点击试听按钮触发，选中时不自动播放）
    private SoundInstance currentPreviewSound = null;
    private String playingMusicId = null;

    // 360° 3D 人物自由拖拽状态
    private boolean draggingPreview = false;
    private boolean userDraggedPreview = false;
    private float previewYaw = -24.0f;
    private float previewPitch = 4.0f;
    private double lastDragX, lastDragY;

    // 布局参数
    private int ticketX, ticketY, ticketW, ticketH;
    private int headerH = 32;
    private int footerH = 30;
    private int contentTop, contentBottom;

    private int sidebarX, sidebarW;
    private static final int SIDEBAR_ROW_H = 20;
    private float sidebarIndicatorY = -1.0f;

    private int gridX, gridY, gridW, gridH;
    private int detailX, detailY, detailW, detailH;
    private final int cardW = 46;
    private final int cardH = 52;
    private final int cardGap = 4;
    private int cols = 4;
    private boolean draggingScrollbar = false;

    private float openAnim = 0.0f;
    private float stampAnim = 0.0f;
    private String stampText = "";
    private int stampColor = VintageTrainTicketTheme.STAMP_GREEN;

    private VintageTrainTicketTheme.TicketButton detailActionBtn;
    private VintageTrainTicketTheme.TicketButton detailGunSoundBtn;

    public SkinPreviewScreen() {
        this(null, null);
    }

    public SkinPreviewScreen(@Nullable Screen parent) {
        this(parent, null);
    }

    public SkinPreviewScreen(@Nullable Screen parent, @Nullable String initialSkinId) {
        super(Component.literal("复古列车 · 皮肤图鉴"));
        this.parent = parent;
        this.initialSkinId = initialSkinId;
    }

    @Override
    protected void init() {
        super.init();
        openAnim = 0.0f;

        int desiredW = Math.min(Math.round(width * 0.78f), 478);
        int desiredH = Math.min(Math.round(height * 0.78f), 272);
        ticketW = Math.min(width - 36, Math.max(310, desiredW));
        ticketH = Math.min(height - 28, Math.max(198, desiredH));
        if (ticketW > width - 16) ticketW = Math.max(240, width - 16);
        if (ticketH > height - 16) ticketH = Math.max(170, height - 16);
        ticketX = (width - ticketW) / 2;
        ticketY = (height - ticketH) / 2;

        contentTop = ticketY + headerH;
        contentBottom = ticketY + ticketH - footerH;

        sidebarW = Mth.clamp(ticketW / 6 + 6, 72, 88);
        sidebarX = ticketX + 9;

        detailW = Mth.clamp(ticketW / 3 - 14, 114, 142);
        detailX = ticketX + ticketW - detailW - 10;
        detailY = contentTop + 3;
        detailH = Math.max(60, contentBottom - detailY - 3);

        gridX = sidebarX + sidebarW + 10;
        gridY = contentTop + 16;
        gridW = Math.max(64, detailX - gridX - 14);
        gridH = Math.max(40, contentBottom - gridY - 3);
        cols = Math.max(1, (gridW - 6) / (cardW + cardGap));

        int btnY = ticketY + ticketH - 24;
        String backLabel = parent != null ? "◀ 返回" : "◀ 返回仓库";
        addRenderableWidget(new VintageTrainTicketTheme.TicketButton(
                ticketX + 12, btnY, 64, 16, Component.literal(backLabel),
                b -> {
                    stopPreview();
                    minecraft.setScreen(parent != null ? parent : new CS2WarehouseScreen());
                },
                VintageTrainTicketTheme.ButtonStyle.BRASS));

        addRenderableWidget(new VintageTrainTicketTheme.TicketButton(
                ticketX + ticketW - 62, btnY, 50, 16, Component.literal("关闭"),
                b -> {
                    stopPreview();
                    minecraft.setScreen(null);
                },
                VintageTrainTicketTheme.ButtonStyle.BRASS));

        detailActionBtn = new VintageTrainTicketTheme.TicketButton(
                detailX + 6, detailY + detailH - 21, detailW - 12, 16,
                Component.literal("♪ 试听预览"),
                b -> onDetailActionClicked(),
                VintageTrainTicketTheme.ButtonStyle.PRIMARY);
        addRenderableWidget(detailActionBtn);

        detailGunSoundBtn = TaczGunSoundBridge.createTicketButton(0, 0, 48, 16);
        if (detailGunSoundBtn != null) {
            detailGunSoundBtn.visible = false;
            addRenderableWidget(detailGunSoundBtn);
        }

        rebuildAllEntries();
        if (initialSkinId != null && !initialSkinId.isEmpty()) {
            selectInitialSkin(initialSkinId);
        } else {
            applyFilter();
        }
        updateDetailButton();
    }

    private void rebuildAllEntries() {
        allEntries.clear();
        var player = Minecraft.getInstance().player;
        Set<String> ownedSkins = new HashSet<>();
        Set<String> ownedMusic = new HashSet<>();
        if (player != null) {
            CS2InventoryComponent inv = CS2InventoryComponent.KEY.get(player);
            for (Map.Entry<String, Integer> e : inv.getSkins().entrySet()) {
                if (e.getValue() != null && e.getValue() > 0) ownedSkins.add(e.getKey());
            }
            for (Map.Entry<String, Integer> e : inv.getMusicBoxes().entrySet()) {
                if (e.getValue() != null && e.getValue() > 0) ownedMusic.add(e.getKey());
            }
        }

        for (var typeEntry : ItemSkinManager.getSkins().entrySet()) {
            String itemType = typeEntry.getKey();
            for (var skinEntry : typeEntry.getValue().entrySet()) {
                String skinName = skinEntry.getKey();
                if ("default".equalsIgnoreCase(skinName)) continue;
                String skinId = itemType + "/" + skinName;
                if (PREVIEW_EXCLUDED_SKINS.contains(skinId)) continue;
                Entry entry = new Entry();
                entry.type = "skin";
                entry.id = skinId;
                entry.name = CS2SkinInfo.getName(skinId);
                entry.desc = CS2SkinInfo.getDescription(skinId);
                entry.quality = colorToQuality(skinEntry.getValue().getColor());
                entry.owned = ownedSkins.contains(skinId);
                allEntries.add(entry);
            }
        }

        for (MusicBox box : MusicBoxRegistry.getAll()) {
            Entry entry = new Entry();
            entry.type = "music";
            entry.id = box.id();
            entry.name = box.displayName().getString();
            entry.desc = "点击下方「试听预览」播放 MVP 片段";
            entry.quality = -1;
            entry.owned = ownedMusic.contains(box.id());
            allEntries.add(entry);
        }

        allEntries.sort(Comparator
                .comparingInt((Entry en) -> en.owned ? 0 : 1)
                .thenComparing(Comparator.comparingInt((Entry en) -> en.quality).reversed())
                .thenComparing(en -> en.type)
                .thenComparing(en -> en.name));
    }

    private void selectInitialSkin(String skinId) {
        if (skinId.startsWith("knife/")) selectedCategory = Category.KNIFE;
        else if (skinId.startsWith("revolver/") || skinId.startsWith("gun/")) selectedCategory = Category.REVOLVER;
        else if (skinId.startsWith("grenade/")) selectedCategory = Category.GRENADE;
        else if (skinId.startsWith("bat/")) selectedCategory = Category.BAT;
        else if (skinId.startsWith("hat/")) selectedCategory = Category.HAT;
        else if (skinId.startsWith("back/")) selectedCategory = Category.BACK;
        else selectedCategory = Category.ALL;

        applyFilter();
        for (int i = 0; i < entries.size(); i++) {
            if (skinId.equals(entries.get(i).id)) {
                selectedIndex = i;
                int row = i / Math.max(1, cols);
                scrollOffset = Math.max(0, Math.min(row, maxScrollRows()));
                return;
            }
        }
    }

    private void applyFilter() {
        entries.clear();
        cardHoverAnim.clear();
        for (Entry en : allEntries) {
            if (matchesCategory(en, selectedCategory)) {
                entries.add(en);
            }
        }
        selectedIndex = entries.isEmpty() ? -1 : 0;
        scrollOffset = 0;
        stopPreview();
        updateDetailButton();
    }

    private static boolean matchesCategory(Entry en, Category cat) {
        if (cat == Category.ALL) return true;
        if (cat == Category.MUSIC) return "music".equals(en.type);
        if (!"skin".equals(en.type) || en.id == null) return false;
        return switch (cat) {
            case KNIFE -> en.id.startsWith("knife/");
            case REVOLVER -> en.id.startsWith("revolver/") || en.id.startsWith("gun/");
            case GRENADE -> en.id.startsWith("grenade/");
            case BAT -> en.id.startsWith("bat/");
            case HAT -> en.id.startsWith("hat/");
            case BACK -> en.id.startsWith("back/");
            default -> true;
        };
    }

    private int colorToQuality(int rawColor) {
        int color = rawColor | 0xFF000000;
        for (int i = 0; i < RAW_QUALITY_COLORS.length; i++) {
            if (RAW_QUALITY_COLORS[i] == color) return i;
        }
        return 0;
    }

    private Entry currentSelected() {
        if (selectedIndex < 0 || selectedIndex >= entries.size()) return null;
        return entries.get(selectedIndex);
    }

    private boolean isMusicPlaying(String musicId) {
        if (currentPreviewSound == null || playingMusicId == null || !playingMusicId.equals(musicId)) {
            return false;
        }
        var mc = Minecraft.getInstance();
        return mc.getSoundManager() != null && mc.getSoundManager().isActive(currentPreviewSound);
    }

    private boolean isSkinEquipped(String skinId) {
        var player = Minecraft.getInstance().player;
        if (player == null || skinId == null || !skinId.contains("/")) return false;
        String[] parts = skinId.split("/", 2);
        String eq = SREPlayerSkinsComponent.KEY.get(player).getEquippedSkin(parts[0]);
        return parts[1].equalsIgnoreCase(eq);
    }

    private void updateDetailButton() {
        if (detailActionBtn == null) return;
        Entry en = currentSelected();
        if (detailGunSoundBtn != null) {
            detailGunSoundBtn.visible = false;
        }
        if (en == null) {
            detailActionBtn.visible = false;
            return;
        }
        int btnY = detailY + detailH - 21;
        int innerW = detailW - 12;
        boolean showGunSound = detailGunSoundBtn != null
                && "skin".equals(en.type)
                && TaczGunSoundBridge.isTaczGunSkin(en.id);

        detailActionBtn.setX(detailX + 6);
        detailActionBtn.setY(btnY);
        if (showGunSound) {
            int gap = 4;
            int soundW = Math.min(54, Math.max(44, innerW * 42 / 100));
            int actW = innerW - gap - soundW;
            detailActionBtn.setWidth(actW);
            detailGunSoundBtn.setX(detailX + 6 + actW + gap);
            detailGunSoundBtn.setY(btnY);
            detailGunSoundBtn.setWidth(soundW);
            TaczGunSoundBridge.syncTicketButton(detailGunSoundBtn);
            detailGunSoundBtn.active = detailGunSoundBtn.visible = true;
        } else {
            detailActionBtn.setWidth(innerW);
        }

        if ("music".equals(en.type)) {
            boolean playing = isMusicPlaying(en.id);
            detailActionBtn.visible = true;
            detailActionBtn.active = true;
            detailActionBtn.setMessage(Component.literal(playing ? "■ 停止试听" : "♪ 试听预览"));
            detailActionBtn.setStyle(playing
                    ? VintageTrainTicketTheme.ButtonStyle.DANGER
                    : VintageTrainTicketTheme.ButtonStyle.PRIMARY);
        } else if (en.owned) {
            boolean eq = isSkinEquipped(en.id);
            detailActionBtn.visible = true;
            detailActionBtn.active = true;
            detailActionBtn.setMessage(Component.literal(showGunSound ? (eq ? "卸下" : "装备")
                    : (eq ? "卸下该皮肤" : "立即装备")));
            detailActionBtn.setStyle(eq
                    ? VintageTrainTicketTheme.ButtonStyle.DANGER
                    : VintageTrainTicketTheme.ButtonStyle.PRIMARY);
        } else {
            detailActionBtn.visible = true;
            detailActionBtn.active = false;
            detailActionBtn.setMessage(Component.literal("尚未拥有"));
            detailActionBtn.setStyle(VintageTrainTicketTheme.ButtonStyle.BRASS);
        }
    }

    private void onDetailActionClicked() {
        Entry en = currentSelected();
        if (en == null) return;
        if ("music".equals(en.type)) {
            if (isMusicPlaying(en.id)) {
                stopPreview();
            } else {
                playClip(en);
            }
            updateDetailButton();
            return;
        }
        if ("skin".equals(en.type) && en.owned && en.id.contains("/")) {
            var p = Minecraft.getInstance().player;
            if (p == null) return;
            String[] parts = en.id.split("/", 2);
            boolean eq = isSkinEquipped(en.id);
            ClientPlayNetworking.send(new EquipSkinC2SPayload(parts[0], parts[1]));
            SREPlayerSkinsComponent.KEY.get(p)
                    .setEquippedSkinForItemType(parts[0], eq ? "default" : parts[1]);
            stampText = eq ? "已卸下" : "已装备";
            stampColor = eq ? VintageTrainTicketTheme.STAMP_CRIMSON : VintageTrainTicketTheme.STAMP_GREEN;
            stampAnim = 1.0f;
            Minecraft.getInstance().getSoundManager().play(
                    SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, eq ? 0.9f : 1.15f));
            updateDetailButton();
        }
    }

    // ==================== 渲染管线 ====================

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        float timeSec = VintageTrainTicketTheme.timeSeconds();
        openAnim = Math.min(1.0f, openAnim + 0.1f);
        if (stampAnim > 0.0f) stampAnim = Math.max(0.0f, stampAnim - 0.018f);
        updateDetailButton();

        VintageTrainTicketTheme.drawBackdrop(g, width, height, timeSec);

        int enterY = Math.round((1.0f - VintageTrainTicketTheme.easeOutCubic(openAnim)) * 8.0f);
        g.pose().pushPose();
        g.pose().translate(0, enterY, 0);

        VintageTrainTicketTheme.drawTicketPanel(g, font, ticketX, ticketY, ticketW, ticketH, timeSec, false);

        renderHeader(g, timeSec);
        renderSidebar(g, mouseX, mouseY - enterY, timeSec);
        VintageTrainTicketTheme.drawPerforatedDividerVertical(
                g, sidebarX + sidebarW + 4, contentTop - 2, contentBottom - contentTop + 4);

        renderCenterHeader(g);
        renderGrid(g, mouseX, mouseY - enterY);

        VintageTrainTicketTheme.drawPerforatedDividerVertical(
                g, detailX - 6, contentTop - 2, contentBottom - contentTop + 4);
        renderDetailPanel(g, timeSec);

        VintageTrainTicketTheme.drawPerforatedDividerHorizontal(g, ticketX + 12, contentBottom - 1, ticketW - 24);
        g.pose().popPose();

        super.render(g, mouseX, mouseY, delta);
        renderHoveredEntryTooltip(g, mouseX, mouseY);
    }

    private void renderHoveredEntryTooltip(GuiGraphics g, int mouseX, int mouseY) {
        if (hoveredEntry == null) return;
        List<Component> tooltip = new ArrayList<>();
        tooltip.add(Component.literal(hoveredEntry.name));
        String typeLabel = "music".equals(hoveredEntry.type)
                ? "音乐盒"
                : (hoveredEntry.id != null && hoveredEntry.id.contains("/")
                        ? CS2SkinInfo.getItemTypeName(hoveredEntry.id.split("/")[0])
                        : "饰品");
        tooltip.add(Component.literal("类型: " + typeLabel).withStyle(ChatFormatting.GRAY));
        if (hoveredEntry.id != null && !hoveredEntry.id.isEmpty()) {
            tooltip.add(Component.literal("ID: " + hoveredEntry.id).withStyle(ChatFormatting.DARK_AQUA));
        }
        if (hoveredEntry.quality > 0) {
            tooltip.add(Component.literal("品质: " + VintageTrainTicketTheme.qualityName(hoveredEntry.quality))
                    .withStyle(ChatFormatting.GOLD));
        }
        if (hoveredEntry.desc != null && !hoveredEntry.desc.isEmpty()) {
            tooltip.add(Component.literal(hoveredEntry.desc).withStyle(ChatFormatting.DARK_GRAY));
        }
        g.renderComponentTooltip(font, tooltip, mouseX, mouseY);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
    }

    private void renderHeader(GuiGraphics g, float timeSec) {
        int hx = ticketX + 16;
        int hy = ticketY + 13;
        float pulse = 0.7f + 0.3f * Mth.sin(timeSec * 3.0f);
        VintageTrainTicketTheme.drawDiamondLamp(g, hx + 4, hy + 5, 3, VintageTrainTicketTheme.LAMP_AMBER, pulse);
        g.drawString(font, "列车皮肤图鉴", hx + 12, hy + 1, VintageTrainTicketTheme.INK_DARK, false);

        String sub = SkinAssetIndex.isInstalled() ? "CATALOG · 360° 预览" : "未加载皮肤素材包";
        int subCol = SkinAssetIndex.isInstalled()
                ? VintageTrainTicketTheme.INK_FAINT
                : VintageTrainTicketTheme.STAMP_CRIMSON;
        int subX = hx + 12 + font.width("列车皮肤图鉴") + 8;
        int ownedCount = 0;
        for (Entry e : allEntries) if (e.owned) ownedCount++;
        String stat = "已收录 " + ownedCount + "/" + allEntries.size();
        int statX = ticketX + ticketW - 18 - font.width(stat);
        if (subX + font.width(sub) + 8 < statX) {
            g.drawString(font, sub, subX, hy + 1, subCol, false);
        }
        g.drawString(font, stat, statX, hy + 1, VintageTrainTicketTheme.STAMP_GREEN, false);
        VintageTrainTicketTheme.drawPerforatedDividerHorizontal(g, ticketX + 12, contentTop - 3, ticketW - 24);
    }

    private void renderSidebar(GuiGraphics g, int mouseX, int mouseY, float timeSec) {
        int listTop = contentTop + 3;
        int listH = Math.max(40, contentBottom - listTop - 3);
        VintageTrainTicketTheme.drawInsetWell(g, sidebarX, listTop, sidebarW, listH);

        int selIdx = selectedCategory.ordinal();
        float targetY = listTop + 3 + selIdx * SIDEBAR_ROW_H;
        if (sidebarIndicatorY < 0) sidebarIndicatorY = targetY;
        else sidebarIndicatorY += (targetY - sidebarIndicatorY) * 0.28f;

        g.enableScissor(sidebarX + 1, listTop + 1, sidebarX + sidebarW - 1, listTop + listH - 1);
        for (int i = 0; i < CATEGORIES.length; i++) {
            int ry = listTop + 2 + i * SIDEBAR_ROW_H;
            boolean sel = CATEGORIES[i] == selectedCategory;
            boolean hov = mouseX >= sidebarX + 2 && mouseX < sidebarX + sidebarW - 2
                    && mouseY >= ry && mouseY < ry + SIDEBAR_ROW_H - 2;
            int rx = sidebarX + 3;
            int rw = sidebarW - 6;
            int rh = SIDEBAR_ROW_H - 2;
            if (sel) {
                g.fill(rx, ry, rx + rw, ry + rh, VintageTrainTicketTheme.PAPER_CARD_SELECTED);
                VintageTrainTicketTheme.drawOutline(g, rx, ry, rw, rh, VintageTrainTicketTheme.BRASS_MAIN);
                float p = 0.75f + 0.25f * Mth.sin(timeSec * 3.8f);
                VintageTrainTicketTheme.drawDiamondLamp(g, rx + 6, ry + rh / 2, 2,
                        CATEGORIES[i] == Category.MUSIC
                                ? VintageTrainTicketTheme.LAMP_AMBER
                                : VintageTrainTicketTheme.LAMP_GREEN, p);
            } else if (hov) {
                g.fill(rx, ry, rx + rw, ry + rh, VintageTrainTicketTheme.PAPER_CARD_HOVER);
                g.fill(rx + 5, ry + rh / 2, rx + 7, ry + rh / 2 + 2, 0x998C7557);
            } else {
                g.fill(rx + 5, ry + rh / 2, rx + 7, ry + rh / 2 + 2, 0x778C7557);
            }
            String lbl = VintageTrainTicketTheme.clampText(font, CATEGORIES[i].label, rw - 14);
            g.drawString(font, lbl, rx + 12, ry + (rh - font.lineHeight) / 2 + 1,
                    sel ? VintageTrainTicketTheme.INK_DARK : VintageTrainTicketTheme.INK_BODY, false);
        }

        int iy = Math.round(sidebarIndicatorY);
        g.fill(sidebarX + 2, iy, sidebarX + 4, iy + SIDEBAR_ROW_H - 4, VintageTrainTicketTheme.BRASS_MAIN);
        g.disableScissor();
    }

    private void renderCenterHeader(GuiGraphics g) {
        int y = contentTop + 4;
        String head = selectedCategory.label + " (" + entries.size() + ")";
        g.drawString(font, head, gridX + 2, y, VintageTrainTicketTheme.INK_DARK, false);
        String hint = selectedCategory == Category.MUSIC ? "选中后点击右侧试听" : "点击预览 · 右侧可360°拖拽";
        if (gridW - font.width(head) > font.width(hint) + 8) {
            g.drawString(font, hint, gridX + gridW - font.width(hint), y, VintageTrainTicketTheme.INK_MUTED, false);
        }
    }

    private void renderGrid(GuiGraphics g, int mouseX, int mouseY) {
        VintageTrainTicketTheme.drawInsetWell(g, gridX, gridY, gridW, gridH);
        hoveredEntry = null;
        if (entries.isEmpty()) {
            g.drawCenteredString(font, "此分类暂无图鉴条目",
                    gridX + gridW / 2, gridY + gridH / 2 - 4, VintageTrainTicketTheme.INK_MUTED);
            return;
        }

        int usedW = cols * cardW + (cols - 1) * cardGap;
        int padX = Math.max(3, (gridW - usedW) / 2);

        g.enableScissor(gridX + 1, gridY + 1, gridX + gridW - 1, gridY + gridH - 1);
        int startIdx = scrollOffset * cols;
        for (int i = startIdx; i < entries.size(); i++) {
            int rel = i - startIdx;
            int row = rel / cols;
            int col = rel % cols;
            int x = gridX + padX + col * (cardW + cardGap);
            int y = gridY + 5 + row * (cardH + cardGap);
            if (y > gridY + gridH) break;

            Entry en = entries.get(i);
            boolean hovered = mouseX >= gridX && mouseX < gridX + gridW
                    && mouseY >= gridY && mouseY < gridY + gridH
                    && mouseX >= x && mouseX < x + cardW && mouseY >= y && mouseY < y + cardH;
            if (hovered) hoveredEntry = en;
            boolean sel = (selectedIndex == i);

            float hp = cardHoverAnim.getOrDefault(i, 0f);
            hp += (((hovered || sel) ? 1f : 0f) - hp) * 0.25f;
            cardHoverAnim.put(i, hp);

            int qc = en.quality >= 0 ? VintageTrainTicketTheme.qualityColor(en.quality) : VintageTrainTicketTheme.BRASS_MAIN;
            VintageTrainTicketTheme.drawTicketCard(g, x, y, cardW, cardH, qc, en.quality > 0, sel, hovered, hp);

            int lift = Math.round(hp * 1.5f);
            renderCardIcon(g, en, x + (cardW - 16) / 2, y + 8 - lift);

            String name = VintageTrainTicketTheme.clampText(font, en.name, cardW - 4);
            g.drawString(font, name, x + (cardW - font.width(name)) / 2, y + cardH - 17 - lift,
                    en.owned ? VintageTrainTicketTheme.INK_DARK : VintageTrainTicketTheme.INK_MUTED, false);

            if ("music".equals(en.type)) {
                g.drawString(font, "♪", x + cardW - 9, y + 2 - lift, 0xFF4C6F9E, false);
            }
            if (en.owned) {
                g.fill(x + 3, y + 3 - lift, x + 7, y + 7 - lift, VintageTrainTicketTheme.STAMP_GREEN);
            }
        }
        g.disableScissor();

        int maxRows = maxScrollRows();
        if (scrollOffset > maxRows) scrollOffset = maxRows;
        if (maxRows > 0) {
            int visibleRows = visibleRows();
            int totalRows = totalRows();
            int thumbH = Math.max(14, gridH * visibleRows / Math.max(1, totalRows));
            int travel = Math.max(1, gridH - thumbH);
            int thumbY = gridY + (int) ((long) travel * scrollOffset / maxRows);
            VintageTrainTicketTheme.drawBrassScrollbar(g, gridX + gridW + 2, gridY, 5, gridH, thumbY, thumbH, draggingScrollbar);
        }
    }

    private void renderDetailPanel(GuiGraphics g, float timeSec) {
        g.fill(detailX, detailY, detailX + detailW, detailY + detailH, VintageTrainTicketTheme.PAPER_CARD);
        VintageTrainTicketTheme.drawOutline(g, detailX, detailY, detailW, detailH, VintageTrainTicketTheme.BRASS_MAIN);

        int cx = detailX + detailW / 2;
        Entry en = currentSelected();

        // 顶部标题条
        g.fill(detailX + 1, detailY + 1, detailX + detailW - 1, detailY + 18, VintageTrainTicketTheme.PAPER_INNER);
        VintageTrainTicketTheme.drawDiamondLamp(g, detailX + 9, detailY + 9, 2,
                (en != null && "music".equals(en.type))
                        ? VintageTrainTicketTheme.LAMP_AMBER
                        : VintageTrainTicketTheme.LAMP_GREEN,
                0.7f + 0.3f * Mth.sin(timeSec * 3.5f));
        String headTitle = (en == null) ? "图鉴检视"
                : ("music".equals(en.type) ? "音乐盒 · 试听台" : "3D 人物实时预览");
        g.drawString(font, VintageTrainTicketTheme.clampText(font, headTitle, detailW - 22),
                detailX + 16, detailY + 6, VintageTrainTicketTheme.INK_DARK, false);

        if (en == null) {
            g.drawCenteredString(font, "选择左侧条目检视", cx, detailY + detailH / 2 - 4,
                    VintageTrainTicketTheme.INK_MUTED);
            return;
        }

        int stageX = detailX + 5;
        int stageY = detailY + 20;
        int stageW = detailW - 10;
        int stageH = Math.max(66, detailH - 72);
        VintageTrainTicketTheme.drawStageFrame(g, stageX, stageY, stageW, stageH, timeSec);

        int stageCx = stageX + stageW / 2;
        int stageCy = stageY + stageH / 2;

        if ("music".equals(en.type)) {
            boolean playing = isMusicPlaying(en.id);
            int discR = Math.min(Math.min(stageW, stageH) / 2 - 14, 24);
            VintageTrainTicketTheme.drawVintageMusicDisc(
                    g, stageCx, stageCy - (playing ? 4 : 0), discR, timeSec, playing);
        } else {
            // 360° 鼠标可自由拖拽旋转的 3D 玩家人物预览
            if (minecraft != null && minecraft.player != null && stageW >= 40 && stageH >= 50) {
                float idleSway = (draggingPreview || userDraggedPreview) ? 0.0f : Mth.sin(timeSec * 1.1f) * 14.0f;
                int modelScale = Mth.clamp(Math.min(stageW, stageH) / 3 + 5, 22, 46);
                ItemStack handOverride = resolvePreviewHandStack(en.id);
                String hatOverride = resolvePreviewHat(en.id);
                String backOverride = resolvePreviewBack(en.id);
                VintageTrainTicketTheme.renderDraggablePlayer3D(
                        g, stageX + 2, stageY + 2, stageX + stageW - 2, stageY + stageH - 2,
                        modelScale, previewYaw + idleSway, previewPitch,
                        minecraft.player, handOverride, hatOverride, backOverride);
            }
            g.pose().pushPose();
            g.pose().scale(0.75f, 0.75f, 1.0f);
            String dragHint = "左键360°拖拽 · 右键复位";
            g.drawString(font, dragHint,
                    (int) ((cx - font.width(dragHint) * 0.375f) / 0.75f),
                    (int) ((stageY + stageH - 9) / 0.75f),
                    0xCCDFC89D, false);
            g.pose().popPose();
        }

        if (stampAnim > 0.01f && !stampText.isEmpty()) {
            float pop = 1.0f + stampAnim * 0.55f;
            int alpha = (int) (Math.min(1.0f, stampAnim * 2.4f) * 215);
            VintageTrainTicketTheme.drawPostmark(g, font, cx, stageCy, 22,
                    stampText, "RICORD", VintageTrainTicketTheme.withAlpha(stampColor, alpha), pop);
        }

        int infoY = stageY + stageH + 4;
        g.drawCenteredString(font, VintageTrainTicketTheme.clampText(font, en.name, detailW - 8),
                cx, infoY, VintageTrainTicketTheme.INK_DARK);

        String sub;
        int subCol;
        if ("music".equals(en.type)) {
            sub = isMusicPlaying(en.id) ? "♪ 正在试听 MVP..." : (en.owned ? "● 已收录 · 点击试听" : "○ 未拥有 · 可试听");
            subCol = en.owned ? VintageTrainTicketTheme.STAMP_GREEN : VintageTrainTicketTheme.INK_MUTED;
        } else {
            String qName = VintageTrainTicketTheme.qualityName(en.quality);
            sub = (en.owned ? "● 已拥有 · " : "○ 图鉴 · ") + qName;
            subCol = en.owned ? VintageTrainTicketTheme.STAMP_GREEN : VintageTrainTicketTheme.qualityColor(en.quality);
        }
        g.drawCenteredString(font, VintageTrainTicketTheme.clampText(font, sub, detailW - 8),
                cx, infoY + 10, subCol);
    }

    private void renderCardIcon(GuiGraphics g, Entry en, int x, int y) {
        ItemStack stack = "music".equals(en.type)
                ? new ItemStack(Items.MUSIC_DISC_13)
                : VintageTrainTicketTheme.resolveSafeSkinStack(en.id);
        if (stack != null) {
            g.renderFakeItem(stack, x, y);
        } else {
            g.drawString(font, "?", x + 5, y + 4, VintageTrainTicketTheme.INK_MUTED, false);
        }
    }

    private static ItemStack resolvePreviewHandStack(String skinId) {
        if (skinId == null || skinId.startsWith("hat/") || skinId.startsWith("back/")) return null;
        String[] parts = skinId.split("/", 2);
        ItemStack stack = switch (parts[0]) {
            case "knife" -> TMMItems.KNIFE.getDefaultInstance();
            case "bat" -> TMMItems.BAT.getDefaultInstance();
            case "grenade" -> TMMItems.GRENADE.getDefaultInstance();
            case "bow" -> TMMItems.BOW.getDefaultInstance();
            case "crossbow" -> TMMItems.CROSSBOW.getDefaultInstance();
            default -> TMMItems.REVOLVER.getDefaultInstance();
        };
        if (parts.length >= 2 && !parts[1].isEmpty()) {
            stack.set(SREDataComponentTypes.SKIN, parts[1]);
        }
        return stack;
    }

    private static String resolvePreviewHat(String skinId) {
        if (skinId == null || !skinId.startsWith("hat/")) return null;
        String[] parts = skinId.split("/", 2);
        return parts.length >= 2 ? parts[1] : null;
    }

    private static String resolvePreviewBack(String skinId) {
        if (skinId == null || !skinId.startsWith("back/")) return null;
        String[] parts = skinId.split("/", 2);
        return parts.length >= 2 ? parts[1] : null;
    }

    private void playClip(Entry en) {
        if (!"music".equals(en.type)) return;
        MusicBox box = MusicBoxRegistry.get(en.id);
        if (box == null) return;
        var mc = Minecraft.getInstance();
        if (mc.getSoundManager() == null) return;
        stopPreview();
        currentPreviewSound = SimpleSoundInstance.forUI(box.soundEvent(), 1.0f, box.volume());
        playingMusicId = en.id;
        mc.getSoundManager().play(currentPreviewSound);
    }

    private void stopPreview() {
        if (currentPreviewSound != null) {
            var mc = Minecraft.getInstance();
            if (mc.getSoundManager() != null) {
                mc.getSoundManager().stop(currentPreviewSound);
            }
            currentPreviewSound = null;
        }
        playingMusicId = null;
    }

    @Override
    public void removed() {
        stopPreview();
        HatFeatureRenderer.setPreviewHat(null);
        BackFeatureRenderer.setPreviewBack(null);
        super.removed();
    }

    // ==================== 交互与滚动 ====================

    private int visibleRows() {
        return Math.max(1, (gridH - 6) / (cardH + cardGap));
    }

    private int totalRows() {
        return (entries.size() + cols - 1) / Math.max(1, cols);
    }

    private int maxScrollRows() {
        return Math.max(0, totalRows() - visibleRows());
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) return true;

        // 左侧分类点击
        int listTop = contentTop + 3;
        int listH = Math.max(40, contentBottom - listTop - 3);
        if (button == 0 && mouseX >= sidebarX && mouseX < sidebarX + sidebarW
                && mouseY >= listTop && mouseY < listTop + listH) {
            for (int i = 0; i < CATEGORIES.length; i++) {
                int ry = listTop + 2 + i * SIDEBAR_ROW_H;
                if (mouseY >= ry && mouseY < ry + SIDEBAR_ROW_H - 2) {
                    if (selectedCategory != CATEGORIES[i]) {
                        selectedCategory = CATEGORIES[i];
                        applyFilter();
                        Minecraft.getInstance().getSoundManager().play(
                                SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.05f));
                    }
                    return true;
                }
            }
        }

        // 滚动条拖拽
        if (button == 0 && maxScrollRows() > 0
                && mouseX >= gridX + gridW && mouseX <= gridX + gridW + 9
                && mouseY >= gridY && mouseY < gridY + gridH) {
            draggingScrollbar = true;
            dragScrollbarTo(mouseY);
            return true;
        }

        // 右侧 3D 人物展台拖拽（左键 360° 旋转，右键复位）
        Entry cur = currentSelected();
        if (cur != null && !"music".equals(cur.type)
                && mouseX >= detailX + 5 && mouseX < detailX + detailW - 5
                && mouseY >= detailY + 20 && mouseY < detailY + detailH - 52) {
            if (button == 0) {
                draggingPreview = true;
                userDraggedPreview = true;
                lastDragX = mouseX;
                lastDragY = mouseY;
                return true;
            } else if (button == 1) {
                previewYaw = -24.0f;
                previewPitch = 4.0f;
                userDraggedPreview = false;
                return true;
            }
        }

        // 中间图鉴网格点击（音乐盒仅选中，不自动播放）
        if (button == 0 && mouseX >= gridX && mouseX < gridX + gridW
                && mouseY >= gridY && mouseY < gridY + gridH) {
            int usedW = cols * cardW + (cols - 1) * cardGap;
            int padX = Math.max(3, (gridW - usedW) / 2);
            int startIdx = scrollOffset * cols;
            for (int i = startIdx; i < entries.size(); i++) {
                int rel = i - startIdx;
                int row = rel / cols;
                int col = rel % cols;
                int x = gridX + padX + col * (cardW + cardGap);
                int y = gridY + 5 + row * (cardH + cardGap);
                if (y > gridY + gridH) break;
                if (mouseX >= x && mouseX < x + cardW && mouseY >= y && mouseY < y + cardH) {
                    if (selectedIndex != i) {
                        stopPreview();
                    }
                    selectedIndex = i;
                    updateDetailButton();
                    Minecraft.getInstance().getSoundManager().play(
                            SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.15f));
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (button == 0 && draggingPreview) {
            previewYaw = (previewYaw + (float) (mouseX - lastDragX) * 1.35f) % 360.0f;
            previewPitch = Mth.clamp(previewPitch + (float) (mouseY - lastDragY) * 0.65f, -35f, 35f);
            lastDragX = mouseX;
            lastDragY = mouseY;
            return true;
        }
        if (button == 0 && draggingScrollbar) {
            dragScrollbarTo(mouseY);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0 && (draggingPreview || draggingScrollbar)) {
            draggingPreview = false;
            draggingScrollbar = false;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    private void dragScrollbarTo(double mouseY) {
        int max = maxScrollRows();
        if (max <= 0) {
            scrollOffset = 0;
            return;
        }
        double ratio = Mth.clamp((mouseY - gridY) / (double) Math.max(1, gridH), 0.0, 1.0);
        scrollOffset = (int) Math.round(ratio * max);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double deltaX, double deltaY) {
        scrollOffset = Mth.clamp(scrollOffset - (int) Math.signum(deltaY), 0, maxScrollRows());
        return true;
    }

    @Override
    public void onClose() {
        stopPreview();
        if (minecraft != null && parent != null) {
            minecraft.setScreen(parent);
            return;
        }
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
