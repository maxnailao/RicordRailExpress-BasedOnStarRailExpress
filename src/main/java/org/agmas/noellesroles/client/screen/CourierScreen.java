package org.agmas.noellesroles.client.screen;

import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedHandledScreen;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.font.TextFieldHelper;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/** 信使送信 GUI — 信纸风格，参考便签实现多行编辑 */
public class CourierScreen extends Screen {
    private static final int GUI_W = 256, GUI_H = 210;
    private static final int LINE_TOP = 42;
    private static final int LINE_COUNT = 7;
    private static final int TEXT_WIDTH = GUI_W - 60;

    private final InteractionHand hand;
    private final String[] lines = new String[]{"", "", "", "", "", "", ""};
    private int currentRow;
    private @Nullable TextFieldHelper textField;
    private int selectedEffect;
    private int selectedItemSlot = -1;
    private Button effectBtn, itemBtn, confirmBtn;
    private boolean showingItems;

    public CourierScreen(InteractionHand hand) {
        super(Component.translatable("screen.noellesroles.courier.title"));
        this.hand = hand;
    }

    private String getFullMessage() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < LINE_COUNT; i++) {
            if (i > 0) sb.append('\n');
            sb.append(lines[i]);
        }
        return sb.toString().trim();
    }

    @Override
    protected void init() {
        int cx = (width - GUI_W) / 2;
        int cy = (height - GUI_H) / 2;

        if (minecraft != null) {
            textField = new TextFieldHelper(
                    () -> lines[currentRow],
                    s -> lines[currentRow] = s,
                    TextFieldHelper.createClipboardGetter(minecraft),
                    TextFieldHelper.createClipboardSetter(minecraft),
                    s -> minecraft.font.width(s) <= TEXT_WIDTH
            );
        }

        effectBtn = Button.builder(getEffectLabel(), b -> cycleEffect())
                .bounds(cx + 22, cy + GUI_H - 68, 100, 20).build();
        addRenderableWidget(effectBtn);

        itemBtn = Button.builder(Component.translatable("screen.noellesroles.courier.item_btn"), b -> showingItems = !showingItems)
                .bounds(cx + GUI_W - 122, cy + GUI_H - 68, 100, 20).build();
        addRenderableWidget(itemBtn);

        confirmBtn = Button.builder(Component.translatable("screen.noellesroles.courier.confirm"), b -> confirmSend())
                .bounds(cx + GUI_W / 2 - 40, cy + GUI_H - 30, 80, 20).build();
        addRenderableWidget(confirmBtn);
    }

    private Component getEffectLabel() {
        return switch (selectedEffect) {
            case 1 -> Component.translatable("screen.noellesroles.courier.effect.san");
            case 2 -> Component.translatable("screen.noellesroles.courier.effect.speed");
            case 3 -> Component.translatable("screen.noellesroles.courier.effect.disguise");
            default -> Component.translatable("screen.noellesroles.courier.effect.none");
        };
    }

    private void cycleEffect() {
        selectedEffect = (selectedEffect + 1) % 4;
        effectBtn.setMessage(getEffectLabel());
    }

    private void confirmSend() {
        String msg = getFullMessage();
        if (msg.isEmpty() && selectedEffect == 0 && selectedItemSlot < 0) return;
        Minecraft.getInstance().setScreen(new CourierPlayerSelectScreen(hand, msg, selectedEffect, selectedItemSlot));
    }

    // ── 键盘输入（与便签一致）──
    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (textField == null) return super.keyPressed(keyCode, scanCode, modifiers);
        if (keyCode == GLFW.GLFW_KEY_UP && currentRow > 0) {
            currentRow--;
            textField.setCursorToEnd();
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_DOWN && currentRow < LINE_COUNT - 1) {
            currentRow++;
            textField.setCursorToEnd();
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            if (currentRow < LINE_COUNT - 1) {
                currentRow++;
                textField.setCursorToEnd();
            }
            return true;
        }
        if (textField.keyPressed(keyCode)) return true;
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char chr, int modifiers) {
        if (textField != null) {
            textField.charTyped(chr);
            return true;
        }
        return super.charTyped(chr, modifiers);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int btn) {
        // 点击行选择
        int cx = (width - GUI_W) / 2;
        int cy = (height - GUI_H) / 2;
        int relY = (int) Math.floor(my - cy - LINE_TOP + font.lineHeight - 1);
        int clickedRow = relY / 14;
        if (!showingItems && mx >= cx + 36 && mx < cx + GUI_W - 24 && relY >= 0 && clickedRow < LINE_COUNT && textField != null) {
            currentRow = clickedRow;
            textField.setCursorToEnd();
        }

        if (showingItems && minecraft != null && minecraft.player != null) {
            int sx = cx + 25, sy = cy + GUI_H - 120;
            for (int i = 0; i < 9; i++) {
                int ix = sx + i * 21;
                if (mx >= ix && mx <= ix + 18 && my >= sy && my <= sy + 18) {
                    ItemStack s = minecraft.player.getInventory().getItem(i);
                    if (!s.isEmpty() && !isFilteredItem(s)) {
                        selectedItemSlot = i;
                        showingItems = false;
                    }
                    return true;
                }
            }
        }
        return super.mouseClicked(mx, my, btn);
    }

    @Override
    public void renderBackground(@NotNull GuiGraphics g, int mouseX, int mouseY, float delta) {
    }

    @Override
    public void render(@NotNull GuiGraphics g, int mouseX, int mouseY, float delta) {
        UiSurface.backdrop(g, width, height);

        int cx = (width - GUI_W) / 2;
        int cy = (height - GUI_H) / 2;

        UiSurface.obsidianPanel(g, cx, cy, GUI_W, GUI_H, SRETheme.GOLD, 1.0F);
        g.drawCenteredString(font, title, cx + GUI_W / 2, cy + 12, SRETheme.TITLE);
        UiSurface.brassRailDivider(g, cx + 16, cy + 25, GUI_W - 32, SRETheme.GOLD, 0.85F);
        g.fill(cx + 28, cy + 30, cx + 29, cy + GUI_H - 74, SRETheme.withAlpha(SRETheme.SIGNAL, 0.55F));

        // 横格线 + 文字
        for (int i = 0; i < LINE_COUNT; i++) {
            int lineY = cy + LINE_TOP + i * 14;
            g.fill(cx + 36, lineY, cx + GUI_W - 24, lineY + 1,
                    currentRow == i ? SRETheme.withAlpha(SRETheme.GOLD, 0.72F) : SRETheme.ROW_SEPARATOR);
            int textY = lineY - font.lineHeight + 1;
            g.drawString(font, lines[i], cx + 36, textY, currentRow == i ? SRETheme.IVORY : SRETheme.BODY, false);
        }

        // 鎏金闪烁光标
        if (textField != null && currentRow < LINE_COUNT && (System.currentTimeMillis() / 420L) % 2 == 0) {
            int cursorX = cx + 36 + font.width(lines[currentRow].substring(0, textField.getCursorPos()));
            int cursorLineY = cy + LINE_TOP + currentRow * 14;
            g.fill(cursorX, cursorLineY - font.lineHeight + 1, cursorX + 1, cursorLineY, SRETheme.GILT);
        }

        UiSurface.brassRailDivider(g, cx + 18, cy + GUI_H - 74, GUI_W - 36, SRETheme.GOLD, 0.65F);

        super.render(g, mouseX, mouseY, delta);

        // 物品选择弹层（Z=+220 深度隔离）
        if (showingItems && minecraft != null && minecraft.player != null) {
            g.flush();
            g.pose().pushPose();
            g.pose().translate(0.0F, 0.0F, 220.0F);
            int sx = cx + 25, sy = cy + GUI_H - 120;
            UiSurface.obsidianPanel(g, sx - 6, sy - 20, 204, 52, SRETheme.GOLD, 0.98F);
            g.drawString(font, Component.translatable("screen.noellesroles.courier.pick_item"), sx, sy - 14, SRETheme.TITLE, false);
            for (int i = 0; i < 9; i++) {
                ItemStack s = minecraft.player.getInventory().getItem(i);
                if (isFilteredItem(s)) continue;
                int ix = sx + i * 21;
                UiSurface.controlCard(g, ix, sy, 18, 18, 0.0F, selectedItemSlot == i, true, SRETheme.GOLD, 1.0F);
                if (!s.isEmpty()) {
                    g.renderItem(s, ix + 1, sy + 1);
                    g.renderItemDecorations(font, s, ix + 1, sy + 1);
                }
            }
            g.pose().popPose();
        }
    }

    private boolean isFilteredItem(ItemStack stack) {
        if (stack.isEmpty()) return true;
        if (stack.getItem() instanceof org.agmas.noellesroles.content.item.CourierMailItem) return true;
        for (var predicate : LimitedHandledScreen.NotAllowItemTakePredicates) {
            if (predicate.test(stack)) return true;
        }
        return false;
    }
}
