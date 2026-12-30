package io.wifi.starrailexpress.client.gui.screen.ingame;

import org.agmas.noellesroles.game.roles.neutral.chara.client.CharaUiMeta;
import com.mojang.blaze3d.platform.Lighting;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.SREPlayerNoteComponent;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import io.wifi.starrailexpress.network.original.NoteEditPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.CommonColors;
import net.minecraft.world.item.DyeColor;
import org.jetbrains.annotations.NotNull;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

import java.util.Arrays;

/**
 * 便签编辑界面。
 * <p>
 * 4 行输入均由原版 {@link EditBox} 承载（通过 {@code addWidget} 注册并保持焦点），
 * 使 IMBlocker / IngameIME / ModernUI 及系统中文输入法能够正常解锁并在对应行位置弹出候选窗；
 * 视觉上仍保留原有的羊皮纸便签居中黑字渲染与单行 90px 宽度限制。
 */
public class NoteScreen extends Screen {
    private static final int ROW_COUNT = 4;
    private static final int MAX_LINE_WIDTH = 90;

    private final String[] text = new String[]{"", "", "", ""};
    private final EditBox[] rowBoxes = new EditBox[ROW_COUNT];
    private int currentRow = 0;
    private boolean initializedFromComponent = false;

    public NoteScreen() {
        super(Component.literal("Edit Note"));
    }

    @Override
    protected void init() {
        if (!this.initializedFromComponent && this.minecraft != null && this.minecraft.player != null) {
            SREPlayerNoteComponent component = SREPlayerNoteComponent.KEY.get(this.minecraft.player);
            for (int i = 0; i < ROW_COUNT; i++) {
                String line = i < component.text.length && component.text[i] != null ? component.text[i] : "";
                this.text[i] = line;
            }
            this.initializedFromComponent = true;
        }

        int baseX = this.width / 2 - 48;
        int baseY = 114;
        for (int row = 0; row < ROW_COUNT; row++) {
            final int rowIndex = row;
            EditBox box = new EditBox(this.font, baseX, baseY + row * 10, 96, 10, Component.literal("Note Line " + (row + 1)));
            box.setBordered(false);
            box.setMaxLength(64);
            box.setFilter(s -> this.font.width(s) <= MAX_LINE_WIDTH);
            box.setValue(this.text[row] != null ? this.text[row] : "");
            box.moveCursorToEnd(false);
            box.setResponder(value -> this.setRowMessage(rowIndex, value));
            this.rowBoxes[row] = box;
            this.addWidget(box);
        }

        this.addRenderableWidget(Button.builder(Component.translatable("sre.gui.reset"), button -> this.resetEditing())
                .bounds(this.width / 2 - 100, this.height / 4 + 144, 98, 20).build());
        this.addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> this.finishEditing())
                .bounds(this.width / 2 + 2, this.height / 4 + 144, 98, 20).build());

        this.focusRow(this.currentRow, true);
        if (this.rowBoxes[this.currentRow] != null) {
            this.setInitialFocus(this.rowBoxes[this.currentRow]);
        }
    }

    private void focusRow(int row, boolean moveCursorToEnd) {
        this.currentRow = row & 3;
        for (int i = 0; i < ROW_COUNT; i++) {
            if (this.rowBoxes[i] != null) {
                this.rowBoxes[i].setFocused(i == this.currentRow);
            }
        }
        EditBox active = this.rowBoxes[this.currentRow];
        if (active != null) {
            this.setFocused(active);
            if (moveCursorToEnd) {
                active.moveCursorToEnd(false);
            }
        }
    }

    private EditBox getActiveBox() {
        return this.rowBoxes[this.currentRow];
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        for (int row = 0; row < ROW_COUNT; row++) {
            EditBox box = this.rowBoxes[row];
            if (box != null && box.isMouseOver(mouseX, mouseY)) {
                this.focusRow(row, false);
                box.mouseClicked(mouseX, mouseY, button);
                return true;
            }
        }
        boolean handled = super.mouseClicked(mouseX, mouseY, button);
        // 点击空白区域时保持当前行 EditBox 焦点，防止 IMBlocker 重新锁住中文输入法
        if (!handled && this.getActiveBox() != null) {
            this.focusRow(this.currentRow, false);
        }
        return handled;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            return super.keyPressed(keyCode, scanCode, modifiers);
        }
        if (keyCode == GLFW.GLFW_KEY_UP) {
            this.focusRow(this.currentRow - 1, true);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_DOWN || keyCode == GLFW.GLFW_KEY_ENTER
                || keyCode == GLFW.GLFW_KEY_KP_ENTER || keyCode == GLFW.GLFW_KEY_TAB) {
            this.focusRow(this.currentRow + 1, true);
            return true;
        }
        EditBox active = this.getActiveBox();
        if (active != null) {
            if (this.getFocused() != active) {
                this.focusRow(this.currentRow, false);
            }
            if (active.keyPressed(keyCode, scanCode, modifiers)) {
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char chr, int modifiers) {
        EditBox active = this.getActiveBox();
        if (active != null) {
            if (this.getFocused() != active) {
                this.focusRow(this.currentRow, false);
            }
            if (active.charTyped(chr, modifiers)) {
                return true;
            }
        }
        return super.charTyped(chr, modifiers);
    }

    @Override
    public void render(GuiGraphics context, int mouseX, int mouseY, float delta) {
        UiSurface.backdrop(context, this.width, this.height);
        int panelW = 240;
        int panelH = Math.max(198, this.height / 4 + 150);
        int panelX = (this.width - panelW) / 2;
        int panelY = 24;
        UiSurface.obsidianPanel(context, panelX, panelY, panelW, panelH, SRETheme.GOLD, 0.96F);
        UiSurface.brassRailDivider(context, panelX + 18, 54, panelW - 36, SRETheme.GOLD, 0.85F);
        CharaUiMeta.note(context, panelX, panelY, panelH);
        super.render(context, mouseX, mouseY, delta);
        Lighting.setupForFlatItems();
        context.drawCenteredString(this.font, this.title, this.width / 2, 36, SRETheme.TITLE);
        this.renderSign(context);
        Lighting.setupFor3DItems();
    }

    @Override
    public void renderBackground(GuiGraphics context, int mouseX, int mouseY, float delta) {
    }

    @Override
    public void onClose() {
        this.finishEditing();
    }

    @Override
    public void removed() {
        ClientPlayNetworking.send(new NoteEditPayload(this.text[0], this.text[1], this.text[2], this.text[3]));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    protected Vector3f getTextScale() {
        return new Vector3f(0.9765628F, 0.9765628F, 0.9765628F);
    }

    private void renderSign(@NotNull GuiGraphics context) {
        context.pose().pushPose();
        context.pose().translate((float) this.width / 2.0F, 90.0F, 50.0F);
        this.renderSignText(context);
        context.pose().popPose();
    }

    private void renderSignText(@NotNull GuiGraphics context) {
        if (this.minecraft == null || this.minecraft.player == null) return;
        EditBox active = this.getActiveBox();
        if (active == null) return;
        context.pose().translate(0.0F, 0.0F, 4.0F);
        Vector3f vector3f = this.getTextScale();
        context.pose().scale(vector3f.x(), vector3f.y(), vector3f.z());
        context.pose().pushPose();
        float scale = 8f;
        context.pose().scale(scale, scale, scale);
        context.pose().translate(-8, -4, 0);
        UiSurface.safeBlitSprite(context, SRE.watheId("gui/note"), 0, 0, 16, 16);
        context.pose().popPose();
        context.pose().translate(0, 45, 0);
        int textColor = DyeColor.BLACK.getTextColor();
        boolean blink = this.minecraft.player.tickCount / 6 % 2 == 0;
        int cursorPos = active.getCursorPosition();
        int halfHeight = ROW_COUNT * 10 / 2;
        int activeY = this.currentRow * 10 - halfHeight;
        for (int row = 0; row < ROW_COUNT; row++) {
            String line = this.text[row];
            if (line == null) continue;
            String display = this.font.isBidirectional() ? this.font.bidirectionalShaping(line) : line;
            int lineX = -this.font.width(display) / 2;
            context.drawString(this.font, display, lineX, row * 10 - halfHeight, textColor, false);
            if (row != this.currentRow || cursorPos < 0 || !blink) continue;
            int clampedCursor = Math.min(cursorPos, line.length());
            int cursorOffset = this.font.width(line.substring(0, clampedCursor));
            int cursorX = cursorOffset - this.font.width(line) / 2;
            if (clampedCursor >= line.length()) {
                context.drawString(this.font, "_", cursorX, activeY, textColor, false);
            } else {
                context.fill(cursorX, activeY - 1, cursorX + 1, activeY + 10, CommonColors.BLACK | textColor);
            }
        }
    }

    private void setRowMessage(int row, String message) {
        this.text[row] = message != null ? message : "";
        this.syncNoteComponent();
        CharaUiMeta.onNoteEdited(this.text);
    }

    private void syncNoteComponent() {
        if (this.minecraft == null || this.minecraft.player == null) return;
        SREPlayerNoteComponent.KEY.get(this.minecraft.player).setNote(this.text[0], this.text[1], this.text[2], this.text[3]);
    }

    private void resetEditing() {
        Arrays.fill(this.text, "");
        for (int row = 0; row < ROW_COUNT; row++) {
            if (this.rowBoxes[row] != null) {
                this.rowBoxes[row].setValue("");
            }
        }
        this.syncNoteComponent();
        this.focusRow(0, true);
    }

    private void finishEditing() {
        if (this.minecraft != null) this.minecraft.setScreen(null);
    }
}
