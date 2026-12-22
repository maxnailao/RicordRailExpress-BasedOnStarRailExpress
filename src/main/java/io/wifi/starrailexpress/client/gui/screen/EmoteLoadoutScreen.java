package io.wifi.starrailexpress.client.gui.screen;

import io.wifi.starrailexpress.client.emote.EmoteLoadout;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import io.wifi.starrailexpress.emote.EmoteType;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * 表情装配设置界面：
 * <ul>
 *   <li>左键点击槽位选中，再点击下方表情即装配到该槽位；未选中时自动装配到第一个空槽</li>
 *   <li>右键点击槽位卸下表情</li>
 *   <li>关闭界面时自动保存到 config/emote_loadout.json</li>
 * </ul>
 */
@Environment(EnvType.CLIENT)
public class EmoteLoadoutScreen extends Screen {

    private static final int SLOT_SIZE = 40;
    private static final int SLOT_GAP = 8;

    private static final int COLOR_SLOT_BG = 0xC82A2A33;
    private static final int COLOR_SLOT_SELECTED = 0xE04A4A5A;
    private static final int COLOR_BORDER = 0xFF888899;
    private static final int COLOR_BORDER_SELECTED = 0xFFFFD966;
    private static final int COLOR_ICON = 0xFFEEEEF4;

    /** 当前选中的装配槽位，-1 表示未选中 */
    private int selectedSlot = -1;
    /** 悬停目标：>=0 为槽位索引，100+ 为表情列表索引 */
    private int hoverTarget = -1;

    public EmoteLoadoutScreen() {
        super(Component.translatable("screen.starrailexpress.emote_loadout"));
    }

    @Override
    protected void init() {
        int buttonY = this.height - 32;
        this.addRenderableWidget(Button.builder(
                Component.translatable("screen.starrailexpress.emote_loadout.reset"),
                button -> {
                    EmoteLoadout.resetDefaults();
                    this.selectedSlot = -1;
                })
                .bounds(this.width / 2 - 126, buttonY, 120, 20)
                .build());
        this.addRenderableWidget(Button.builder(
                Component.translatable("gui.done"),
                button -> this.onClose())
                .bounds(this.width / 2 + 6, buttonY, 120, 20)
                .build());
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        EmoteLoadout.save();
        // 返回表情罗盘
        if (this.minecraft != null) {
            this.minecraft.setScreen(new EmoteCompassScreen());
            return;
        }
        super.onClose();
    }

    @Override
    public void renderBackground(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        UiSurface.backdrop(guiGraphics, this.width, this.height);

        int centerX = this.width / 2;
        int slotsWidth = EmoteLoadout.SLOT_COUNT * (SLOT_SIZE + SLOT_GAP) - SLOT_GAP;
        EmoteType[] all = EmoteType.values();
        int listWidth = all.length * (SLOT_SIZE + SLOT_GAP) - SLOT_GAP;
        int frameW = Math.min(this.width - 24, Math.max(slotsWidth, listWidth) + 44);
        int frameX = centerX - frameW / 2;
        int frameY = 10;
        int frameH = Math.max(196, this.height - 52);
        UiSurface.obsidianPanel(guiGraphics, frameX, frameY, frameW, frameH, SRETheme.GOLD, 1.0F);

        super.render(guiGraphics, mouseX, mouseY, partialTick);

        guiGraphics.drawCenteredString(this.font, this.title, centerX, 18, SRETheme.TITLE);
        guiGraphics.drawCenteredString(this.font,
                Component.translatable("screen.starrailexpress.emote_loadout.hint"),
                centerX, 31, SRETheme.MUTED);
        UiSurface.brassRailDivider(guiGraphics, frameX + 18, 43, frameW - 36, SRETheme.GOLD, 0.85F);

        hoverTarget = hitTest(mouseX, mouseY);

        int slotsX = centerX - slotsWidth / 2;
        int slotsY = 62;
        UiSurface.sectionTitle(guiGraphics, this.font, slotsX, slotsY - 14, slotsWidth,
                Component.translatable("screen.starrailexpress.emote_loadout.slots"), SRETheme.GOLD);
        for (int i = 0; i < EmoteLoadout.SLOT_COUNT; i++) {
            int x = slotsX + i * (SLOT_SIZE + SLOT_GAP);
            boolean selected = selectedSlot == i;
            boolean hovered = hoverTarget == i;
            UiSurface.controlCard(guiGraphics, x, slotsY, SLOT_SIZE, SLOT_SIZE,
                    hovered ? 0.9F : 0.0F, selected, true, SRETheme.GOLD, 1.0F);
            EmoteType emote = EmoteLoadout.get(i);
            if (emote != null) {
                String icon = iconOf(emote);
                guiGraphics.drawString(this.font, icon,
                        x + SLOT_SIZE / 2 - this.font.width(icon) / 2,
                        slotsY + SLOT_SIZE / 2 - 4, selected ? SRETheme.GILT : SRETheme.IVORY, false);
            }
            guiGraphics.drawString(this.font, String.valueOf(i + 1),
                    x + SLOT_SIZE - 8, slotsY + SLOT_SIZE - 10, SRETheme.MUTED, false);
        }

        int listX = centerX - listWidth / 2;
        int listY = slotsY + SLOT_SIZE + 44;
        UiSurface.sectionTitle(guiGraphics, this.font, listX, listY - 14, Math.max(120, listWidth),
                Component.translatable("screen.starrailexpress.emote_loadout.all"), SRETheme.GOLD);
        for (int i = 0; i < all.length; i++) {
            int x = listX + i * (SLOT_SIZE + SLOT_GAP);
            boolean hovered = hoverTarget == 100 + i;
            UiSurface.controlCard(guiGraphics, x, listY, SLOT_SIZE, SLOT_SIZE,
                    hovered ? 0.95F : 0.0F, false, true, SRETheme.GOLD, 1.0F);
            String icon = iconOf(all[i]);
            guiGraphics.drawString(this.font, icon,
                    x + SLOT_SIZE / 2 - this.font.width(icon) / 2,
                    listY + SLOT_SIZE / 2 - 4, hovered ? SRETheme.GILT : SRETheme.IVORY, false);
            String name = Component.translatable(all[i].translationKey()).getString();
            guiGraphics.drawCenteredString(this.font, name, x + SLOT_SIZE / 2, listY + SLOT_SIZE + 4, SRETheme.BODY);
        }

        if (hoverTarget >= 100) {
            EmoteType emote = all[hoverTarget - 100];
            guiGraphics.drawCenteredString(this.font,
                    Component.translatable("screen.starrailexpress.emote_loadout.assign",
                            Component.translatable(emote.translationKey())),
                    centerX, listY + SLOT_SIZE + 20, SRETheme.GILT);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int target = hitTest((int) mouseX, (int) mouseY);
        if (button == 0) {
            if (target >= 0 && target < EmoteLoadout.SLOT_COUNT) {
                // 选中槽位（再点一次取消选中）
                this.selectedSlot = this.selectedSlot == target ? -1 : target;
                return true;
            }
            if (target >= 100) {
                EmoteType emote = EmoteType.values()[target - 100];
                int slot = selectedSlot >= 0 ? selectedSlot : EmoteLoadout.firstEmptySlot();
                if (slot >= 0) {
                    EmoteLoadout.set(slot, emote);
                }
                return true;
            }
        } else if (button == 1 && target >= 0 && target < EmoteLoadout.SLOT_COUNT) {
            // 右键卸下
            EmoteLoadout.set(target, null);
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private int hitTest(int mouseX, int mouseY) {
        int centerX = this.width / 2;
        int slotsWidth = EmoteLoadout.SLOT_COUNT * (SLOT_SIZE + SLOT_GAP) - SLOT_GAP;
        int slotsX = centerX - slotsWidth / 2;
        int slotsY = 62;
        for (int i = 0; i < EmoteLoadout.SLOT_COUNT; i++) {
            int x = slotsX + i * (SLOT_SIZE + SLOT_GAP);
            if (mouseX >= x && mouseX < x + SLOT_SIZE && mouseY >= slotsY && mouseY < slotsY + SLOT_SIZE) {
                return i;
            }
        }
        EmoteType[] all = EmoteType.values();
        int listWidth = all.length * (SLOT_SIZE + SLOT_GAP) - SLOT_GAP;
        int listX = centerX - listWidth / 2;
        int listY = slotsY + SLOT_SIZE + 44;
        for (int i = 0; i < all.length; i++) {
            int x = listX + i * (SLOT_SIZE + SLOT_GAP);
            if (mouseX >= x && mouseX < x + SLOT_SIZE && mouseY >= listY && mouseY < listY + SLOT_SIZE) {
                return 100 + i;
            }
        }
        return -1;
    }

    private static String iconOf(EmoteType emote) {
        String name = Component.translatable(emote.translationKey()).getString();
        return name.isEmpty() ? "?" : name.substring(0, Math.min(2, name.length()));
    }
}

