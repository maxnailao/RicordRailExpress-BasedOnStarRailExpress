package io.wifi.starrailexpress.client.gui.screen;

import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import io.wifi.starrailexpress.client.util.SkinAssetIndex;
import net.exmo.sre.loading.CinemaUiBridge;
import io.wifi.starrailexpress.cca.SREPlayerSkinsComponent;
import io.wifi.starrailexpress.content.item.SkinableItem;
import io.wifi.starrailexpress.index.SREDataComponentTypes;
import io.wifi.starrailexpress.util.ItemSkinManager;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

public class SkinSelectionList extends ObjectSelectionList<SkinSelectionList.SkinEntry> {
    public static final int ENTRY_HEIGHT = 54;
    public static final int ENTRY_PADDING = 4;
    public static final int SCROLLBAR_WIDTH = 8;

    public final SkinManagementScreen parentScreen;
    private final String itemTypeName;
    private final ItemStack itemType;

    private final SREPlayerSkinsComponent skinsComponent;
    private final List<String> availableSkins = new ArrayList<>();
    private final Consumer<String> onSkinSelected;

    private static final int BACKGROUND_COLOR = SRETheme.CARD_BG;
    private static final int BORDER_COLOR = SRETheme.BORDER;
    private static final int HOVER_COLOR = SRETheme.CARD_BG_HOVER;
    private static final int SELECTED_COLOR = SRETheme.SELECTED_TOP;
    private static final int TEXT_COLOR = SRETheme.IVORY;
    private static final int TEXT_SECONDARY_COLOR = SRETheme.MUTED;

    /** Suffix appended when a string is truncated. */
    private static final String ELLIPSIS = "...";

    public SkinSelectionList(SkinManagementScreen parentScreen, Minecraft mc,
            int x, int width, int height, int y, ItemStack itemType,
            SREPlayerSkinsComponent skinsComponent, Consumer<String> onSkinSelected) {
        this(parentScreen, mc, x, width, height, y, itemType, null, skinsComponent, onSkinSelected);
    }

    /**
     * @param explicitTypeName 显式指定的皮肤类型名（如 "hat"）；为 null 时从物品注册名推导，
     *                         用于帽子等没有 SkinableItem 载体的皮肤类型
     */
    public SkinSelectionList(SkinManagementScreen parentScreen, Minecraft mc,
            int x, int width, int height, int y, ItemStack itemType, String explicitTypeName,
            SREPlayerSkinsComponent skinsComponent, Consumer<String> onSkinSelected) {
        super(mc, width, height, y, ENTRY_HEIGHT);
        this.setX(x);

        this.parentScreen = parentScreen;
        this.itemType = itemType;
        this.itemTypeName = explicitTypeName != null ? explicitTypeName : getItemTypeName(itemType);
        this.skinsComponent = skinsComponent;
        this.onSkinSelected = onSkinSelected;

        collectAvailableSkins();

        for (String skinName : availableSkins) {
            this.addEntry(new SkinEntry(skinName));
        }
        children().sort((o1, o2) -> {
            if (o1.isUnlocked != o2.isUnlocked) {
                return o1.isUnlocked ? -1 : 1;
            }
            var qColors = ItemSkinManager.QualityColor.values();
            for (ItemSkinManager.QualityColor qColor : qColors) {
                if (o1.skinColor == qColor.getColor()) {
                    return o2.skinColor == qColor.getColor() ? 0 : -1;
                } else if (o2.skinColor == qColor.getColor()) {
                    return 1;
                }
            }
            return 0;
        });
        this.children().addFirst(new SkinEntry("default"));
    }

    private String getItemTypeName(ItemStack itemStack) {
        Item item = itemStack.getItem();
        return BuiltInRegistries.ITEM.getKey(item).toString();
    }

    private void collectAvailableSkins() {
        availableSkins.clear();
        // 皮肤模型与显示名由 ricord_skins 素材包提供：素材包未安装时不列出任何皮肤，
        // 否则界面会列出上百个只有裸 ID、预览是缺失贴图的条目（构造器随后追加的"默认"选项不受影响）
        if (!SkinAssetIndex.isInstalled()) {
            return;
        }
        var unlockedSkins = skinsComponent.getUnlockedSkinsForItemType(itemTypeName);
        for (var entry : unlockedSkins.entrySet()) {
            availableSkins.add(entry.getKey());
        }
        String skinTypeKey = itemType.getItem() instanceof SkinableItem it
                ? it.getItemSkinType()
                : itemTypeName;
        var allSkins = ItemSkinManager.getSkins(skinTypeKey);
        if (allSkins != null) {
            for (String skinName : allSkins.keySet()) {
                if (!availableSkins.contains(skinName)) {
                    availableSkins.add(skinName);
                }
            }
        }
    }

    // ─── Ellipsis helper ─────────────────────────────────────────────────────────

    /**
     * Truncates {@code text} so that it fits within {@code maxWidth} pixels,
     * appending "..." when a truncation occurs.
     * Works on the plain string of the component, then wraps back in a literal.
     */
    private static Component ellipsis(Component text, int maxWidth) {
        Font font = Minecraft.getInstance().font;
        if (font.width(text) <= maxWidth)
            return text;

        String raw = text.getString();
        String suffix = ELLIPSIS;
        int suffixW = font.width(suffix);
        int budget = maxWidth - suffixW;
        if (budget <= 0)
            return Component.literal(suffix);

        // Binary-search the longest prefix that still fits
        int lo = 0, hi = raw.length();
        while (lo < hi) {
            int mid = (lo + hi + 1) / 2;
            if (font.width(raw.substring(0, mid)) <= budget)
                lo = mid;
            else
                hi = mid - 1;
        }
        return Component.literal(raw.substring(0, lo) + suffix);
    }

    // ─── ObjectSelectionList overrides ───────────────────────────────────────────

    @Override
    protected int getScrollbarPosition() {
        return this.getX() + this.width - SCROLLBAR_WIDTH - 2;
    }

    @Override
    public int getRowWidth() {
        return this.width - SCROLLBAR_WIDTH - 10;
    }

    @Override
    protected void renderHeader(GuiGraphics guiGraphics, int i, int j) {
    }

    @Override
    protected void renderListBackground(@NotNull GuiGraphics guiGraphics) {
        UiSurface.obsidianPanel(guiGraphics, this.getX(), this.getY(), this.width, this.height, SRETheme.GOLD, 0.94F);
    }

    @Override
    public void renderWidget(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        renderListBackground(guiGraphics);
        super.renderWidget(guiGraphics, mouseX, mouseY, partialTick);
    }

    public void refresh() {
        this.clearEntries();
        collectAvailableSkins();
        for (String skinName : availableSkins) {
            this.addEntry(new SkinEntry(skinName));
        }
    }

    // ─── SkinEntry
    // ────────────────────────────────────────────────────────────────

    public class SkinEntry extends ObjectSelectionList.Entry<SkinEntry> {
        public final String skinName;
        public boolean hovered = false;
        public float hoverAnimation = 0f;
        public final int skinColor;
        public final boolean isUnlocked;

        private String currentSkin;
        public boolean isCurrent = false;

        public SkinEntry(String skinName) {
            this.skinName = skinName;
            int sskinColor = java.awt.Color.WHITE.getRGB();
            if (itemType.getItem() instanceof SkinableItem it) {
                var skin = ItemSkinManager.Skin.fromString(it.getItemSkinType(), skinName);
                if (skin != null)
                    sskinColor = skin.getColor();
            } else {
                // 非 SkinableItem 载体（如帽子），直接按类型名查找品质颜色
                var skin = ItemSkinManager.Skin.fromString(itemTypeName, skinName);
                if (skin != null)
                    sskinColor = skin.getColor();
            }
            this.skinColor = sskinColor;
            this.isUnlocked = skinName.equals("default")
                    || skinsComponent.isSkinUnlockedForItemType(itemTypeName, skinName);
            updateCurrentSkin();
        }

        private void updateCurrentSkin() {
            this.currentSkin = skinsComponent.getEquippedSkin(itemTypeName);
            this.isCurrent = skinName.equals(currentSkin);
        }

        @Override
        public void render(GuiGraphics guiGraphics, int index, int y, int x,
                int entryWidth, int entryHeight,
                int mouseX, int mouseY, boolean hovered, float partialTick) {
            this.hovered = hovered;
            hoverAnimation = Mth.lerp(0.2f, hoverAnimation, hovered ? 1f : 0f);
            updateCurrentSkin();

            renderEntryBackground(guiGraphics, x, y, entryWidth, entryHeight);
            renderSkinIcon(guiGraphics, x, y, entryHeight);
            renderSkinInfo(guiGraphics, x, y, entryWidth, entryHeight);
            renderEquipStatus(guiGraphics, x, y, entryWidth, entryHeight);
            // renderDescriptionTooltip(guiGraphics, x, y, entryWidth, entryHeight);
        }

        public void renderDescriptionTooltip(GuiGraphics guiGraphics, int x, int y, int entryWidth, int entryHeight) {
            if (!hovered)
                return;
            String skinLowerName = skinName.toLowerCase();
            var rl = ResourceLocation.tryParse(itemTypeName);
            String itemTypeKey = (rl != null) ? rl.getPath() : itemTypeName;

            ArrayList<FormattedCharSequence> tooltipList = new ArrayList<>();
            MutableComponent description = !isUnlocked
                    ? Component.translatable("screen.sre.skins.locked")
                    : Component.translatableWithFallback(
                            "screen.sre.skins." + itemTypeKey + "." + skinLowerName + ".desc",
                            formatSkinName(skinName.toLowerCase()));
            tooltipList.addAll(minecraft.font.split(Component
                    .translatable("screen.sre.skins.skin.tooltip.line1",
                            Component.translatableWithFallback(
                                    "screen.sre.skins." + itemTypeKey + "." + skinLowerName + ".name",
                                    formatSkinName(skinName.toLowerCase())).withStyle(ChatFormatting.WHITE))
                    .withStyle(ChatFormatting.GOLD), entryWidth));
            tooltipList.addAll(
                    minecraft.font.split(Component.translatable("screen.sre.skins.skin.tooltip.line2", description.withStyle(ChatFormatting.WHITE))
                            .withStyle(ChatFormatting.GOLD), entryWidth));
            tooltipList.addAll(minecraft.font.split(Component
                    .translatable("screen.sre.skins.skin.tooltip.line3",
                            Component.literal(skinName).withStyle(ChatFormatting.GRAY))
                    .withStyle(ChatFormatting.GOLD), entryWidth));
            guiGraphics.renderTooltip(minecraft.font, tooltipList,
                    x - 10, y + entryHeight + 16);
        }

        private void renderEntryBackground(GuiGraphics guiGraphics, int x, int y, int width, int height) {
            int accent = isCurrent ? SRETheme.GILT : (skinColor != 0 ? (0xFF000000 | (skinColor & 0x00FFFFFF)) : SRETheme.GOLD);
            UiSurface.controlCard(guiGraphics, x + 2, y + 2, Math.max(8, width - 8), Math.max(8, height - 4),
                    hoverAnimation, isCurrent, isUnlocked, accent, 1.0F);
        }

        private void renderSkinIcon(GuiGraphics guiGraphics, int x, int y, int height) {
            int iconSize = height - 16;
            int iconX = x + 8;
            int iconY = y + (height - iconSize) / 2;

            int accent = isCurrent ? SRETheme.GILT : (skinColor != 0 ? (0xFF000000 | (skinColor & 0x00FFFFFF)) : SRETheme.BORDER);
            UiSurface.card(guiGraphics, iconX, iconY, iconSize, iconSize,
                    SRETheme.blendColors(SRETheme.OBSIDIAN_DEEP, accent, 0.22F), accent, UiSurface.RADIUS_CHIP);

            int textX = iconX + iconSize / 2 - 8;
            int textY = iconY + iconSize / 2 - 8;
            ItemStack skinedItem = itemType.copy();
            skinedItem.set(SREDataComponentTypes.SKIN, this.skinName);
            guiGraphics.renderFakeItem(skinedItem, textX, textY);
        }

        private void renderSkinInfo(GuiGraphics guiGraphics, int x, int y, int width, int height) {
            // ── Layout constants ──────────────────────────────────────────────
            // Text starts after the icon column (≈70 px) and must stop before
            // the equip-button column (60 px wide + 10 px gap + some breathing
            // room). We derive maxTextWidth from these two anchors so it scales
            // with entryWidth automatically.
            final int ICON_COLUMN_END = 70; // x-offset where text begins
            final int BUTTON_WIDTH = 60;
            final int BUTTON_GAP = 10;
            // Extra breathing room between text and button (lock icon may sit here)
            final int LOCK_ICON_ZONE = 20;

            int infoX = x + ICON_COLUMN_END;
            int maxTextW = width - ICON_COLUMN_END - BUTTON_WIDTH - BUTTON_GAP - LOCK_ICON_ZONE - 6;
            // Guard against very narrow entries
            if (maxTextW < 20)
                maxTextW = 20;

            int infoY = y + 10;

            // ── Build raw components ──────────────────────────────────────────
            String skinLowerName = skinName.toLowerCase();
            var rl = ResourceLocation.tryParse(itemTypeName);
            String itemTypeKey = (rl != null) ? rl.getPath() : itemTypeName;

            Component displayName = Component.translatableWithFallback(
                    "screen.sre.skins." + itemTypeKey + "." + skinLowerName + ".name",
                    formatSkinName(skinLowerName));

            Component description = !isUnlocked
                    ? Component.translatable("screen.sre.skins.locked")
                    : Component.translatableWithFallback(
                            "screen.sre.skins." + itemTypeKey + "." + skinLowerName + ".desc",
                            formatSkinName(skinLowerName));

            Component idText = Component.literal("ID: " + skinName);

            // ── Truncate with ellipsis ────────────────────────────────────────
            Component nameClipped = ellipsis(displayName, maxTextW);
            Component descClipped = ellipsis(description, maxTextW);
            Component idClipped = ellipsis(idText, maxTextW);

            // ── Render ───────────────────────────────────────────────────────
            int nameColor = !isUnlocked ? SRETheme.MUTED : (isCurrent ? SRETheme.GILT : TEXT_COLOR);
            guiGraphics.drawString(Minecraft.getInstance().font, nameClipped, infoX, infoY, nameColor, false);

            int descColor = !isUnlocked ? 0xFF7B6B54 : TEXT_SECONDARY_COLOR;
            guiGraphics.drawString(Minecraft.getInstance().font, descClipped, infoX, infoY + 12, descColor, false);

            guiGraphics.drawString(Minecraft.getInstance().font, idClipped, infoX, infoY + 24, 0xFF7B6B54, false);
        }

        private void renderEquipStatus(GuiGraphics guiGraphics, int x, int y, int width, int height) {
            int buttonWidth = 60;
            int buttonHeight = 20;
            int buttonX = x + width - buttonWidth - 10;
            int buttonY = y + (height - buttonHeight) / 2;

            if (!isUnlocked) {
                UiSurface.controlCard(guiGraphics, buttonX, buttonY, buttonWidth, buttonHeight,
                        0.0F, false, false, SRETheme.BORDER, 1.0F);
                Component buttonText = Component.translatable("screen.sre.skins.locked_short");
                int textX = buttonX + buttonWidth / 2 - Minecraft.getInstance().font.width(buttonText) / 2;
                int textY = buttonY + (buttonHeight - 8) / 2;
                guiGraphics.drawString(Minecraft.getInstance().font, buttonText, textX, textY, SRETheme.MUTED, false);
                return;
            }

            UiSurface.controlCard(guiGraphics, buttonX, buttonY, buttonWidth, buttonHeight,
                    hovered && !isCurrent ? 1.0F : 0.0F, isCurrent, true, isCurrent ? SRETheme.GREEN : SRETheme.GOLD, 1.0F);

            Component buttonText = isCurrent
                    ? Component.translatable("screen.sre.skins.equipped")
                    : Component.translatable("screen.sre.skins.equip");
            int textColor = isCurrent ? SRETheme.GREEN : (hovered ? SRETheme.GILT : SRETheme.IVORY);
            int textX = buttonX + buttonWidth / 2 - Minecraft.getInstance().font.width(buttonText) / 2;
            int textY = buttonY + (buttonHeight - 8) / 2;
            guiGraphics.drawString(Minecraft.getInstance().font, buttonText, textX, textY, textColor, false);

            if (isCurrent) {
                CinemaUiBridge.drawDiamond(guiGraphics, buttonX - 10, buttonY + buttonHeight / 2, 3, SRETheme.GILT);
            }
        }

        private String formatSkinName(String skinName) {
            String[] parts = skinName.split("[_\\-]");
            StringBuilder result = new StringBuilder();
            for (String part : parts) {
                if (!part.isEmpty()) {
                    result.append(Character.toUpperCase(part.charAt(0)))
                            .append(part.substring(1).toLowerCase())
                            .append(" ");
                }
            }
            return result.toString().trim();
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            if (button == 0) {
                if (!isUnlocked) {
                    Minecraft.getInstance().getSoundManager().play(
                            net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                                    net.minecraft.sounds.SoundEvents.VILLAGER_NO, 1.0f));
                    return true;
                }
                Minecraft.getInstance().getSoundManager().play(
                        net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                                net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1.0f));
                if (onSkinSelected != null)
                    onSkinSelected.accept(skinName);
                return true;
            }
            return false;
        }

        @Override
        public @NotNull Component getNarration() {
            return Component.translatable("screen.sre.skins.narration",
                    skinName.equals("default")
                            ? Component.translatable("screen.sre.skins.default_skin")
                            : Component.literal(skinName));
        }
    }

    // ─── Drawing utilities
    // ────────────────────────────────────────────────────────

    private static void drawRoundedRect(GuiGraphics guiGraphics,
            int x, int y, int width, int height, int radius, int color) {
        guiGraphics.fill(x + radius, y, x + width - radius, y + height, color);
        guiGraphics.fill(x, y + radius, x + width, y + height - radius, color);
        for (int i = 0; i < radius; i++) {
            int alpha = (int) ((1.0 - (double) i / radius) * ((color >> 24) & 0xFF)) << 24;
            int cornerColor = alpha | (color & 0xFFFFFF);
            guiGraphics.fill(x + i, y + radius - i, x + radius, y + radius - i, cornerColor);
            guiGraphics.fill(x + width - radius + i, y + radius - i, x + width - i, y + radius - i, cornerColor);
            guiGraphics.fill(x + i, y + height - radius + i, x + radius, y + height - radius + i, cornerColor);
            guiGraphics.fill(x + width - radius + i, y + height - radius + i, x + width - i, y + height - radius + i,
                    cornerColor);
        }
    }

    private static void drawRoundedRectBorder(GuiGraphics guiGraphics,
            int x, int y, int width, int height, int radius, int color) {
        guiGraphics.fill(x + radius, y, x + width - radius, y + 1, color);
        guiGraphics.fill(x + radius, y + height - 1, x + width - radius, y + height, color);
        guiGraphics.fill(x, y + radius, x + 1, y + height - radius, color);
        guiGraphics.fill(x + width - 1, y + radius, x + width, y + height - radius, color);
    }

    private static int blendColors(int color1, int color2, float ratio) {
        int a1 = (color1 >> 24) & 0xFF, r1 = (color1 >> 16) & 0xFF,
                g1 = (color1 >> 8) & 0xFF, b1 = color1 & 0xFF;
        int a2 = (color2 >> 24) & 0xFF, r2 = (color2 >> 16) & 0xFF,
                g2 = (color2 >> 8) & 0xFF, b2 = color2 & 0xFF;
        return ((int) (a1 + (a2 - a1) * ratio) << 24)
                | ((int) (r1 + (r2 - r1) * ratio) << 16)
                | ((int) (g1 + (g2 - g1) * ratio) << 8)
                | (int) (b1 + (b2 - b1) * ratio);
    }
}