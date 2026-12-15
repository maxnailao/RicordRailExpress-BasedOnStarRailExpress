package io.wifi.starrailexpress.client.tutorial;

import com.mojang.blaze3d.platform.InputConstants;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.tutorial.TutorialKeybindsDoneC2SPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvents;
import org.agmas.noellesroles.client.NoellesrolesClient;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 新手教程开始前的常用按键调整界面。
 *
 * <p>只展示最常用的五个按键：语音通话界面、杀手本能、任务点透视、技能键、技能切换键。
 * 点击右侧按钮后按下新的按键或鼠标按钮即可重新绑定；界面会实时标出与其他按键的冲突，
 * 并提示按键重复可能导致按键失效。</p>
 */
public class TutorialKeybindsScreen extends Screen {

    private static final int ROW_HEIGHT = 22;
    private static final int TITLE_COLOR = 0xFFF5E8C8;
    private static final int GOLD = 0xFFD4AF37;
    private static final int TEXT = 0xFFFFF4DC;
    private static final int MUTED = 0xFF9E8B6E;
    private static final int RED = 0xFFE06B65;
    private static final int GREEN = 0xFF72C17B;
    private static final int ROW_DIVIDER = 0x22FFE8C0;

    private final List<Row> rows = new ArrayList<>();
    private final List<Component> conflictLines = new ArrayList<>();
    private final Set<KeyMapping> conflictingMappings = new HashSet<>();
    private Row listeningRow;
    private boolean notifiedServer;

    public TutorialKeybindsScreen() {
        super(Component.translatable("tutorial.keybinds.title"));
    }

    @Override
    protected void init() {
        rows.clear();
        listeningRow = null;
        conflictLines.clear();
        conflictingMappings.clear();

        int labelX = panelLeft() + 18;
        int buttonX = panelRight() - 18 - 140;
        int rowY = rowsTop();

        addBindingRow(Component.translatable("tutorial.keybinds.voice_gui"),
                findMappingByTranslationKey("key.voice_chat"), labelX, buttonX, rowY);
        rowY += ROW_HEIGHT;
        addBindingRow(Component.translatable("tutorial.keybinds.instinct"),
                SREClient.instinctKeybind, labelX, buttonX, rowY);
        rowY += ROW_HEIGHT;
        addBindingRow(Component.translatable("tutorial.keybinds.task_instinct"),
                NoellesrolesClient.taskInstinctBind, labelX, buttonX, rowY);
        rowY += ROW_HEIGHT;
        addBindingRow(Component.translatable("tutorial.keybinds.ability"),
                NoellesrolesClient.abilityBind, labelX, buttonX, rowY);
        rowY += ROW_HEIGHT;
        addBindingRow(Component.translatable("tutorial.keybinds.next_ability"),
                NoellesrolesClient.nextAbilityBind, labelX, buttonX, rowY);

        int doneWidth = 120;
        addRenderableWidget(Button.builder(Component.translatable("tutorial.keybinds.done"),
                button -> onClose())
                .bounds(width / 2 - doneWidth / 2, doneButtonY(), doneWidth, 20)
                .build());

        refreshConflictState();
    }

    private void addBindingRow(Component label, KeyMapping mapping, int labelX, int buttonX, int rowY) {
        Row row = new Row(label, mapping);
        row.button = Button.builder(Component.empty(), button -> beginListening(row))
                .bounds(buttonX, rowY + 1, 140, 18)
                .build();
        addRenderableWidget(row.button);
        rows.add(row);
    }

    private static KeyMapping findMappingByTranslationKey(String name) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.options == null) {
            return null;
        }
        for (KeyMapping mapping : client.options.keyMappings) {
            if (mapping != null && name.equals(mapping.getName())) {
                return mapping;
            }
        }
        return null;
    }

    // ==================== 布局 ====================

    private int panelWidth() {
        return Math.min(420, width - 32);
    }

    private int panelHeight() {
        return Math.max(190, Math.min(340, height - 16));
    }

    private int panelLeft() {
        return (width - panelWidth()) / 2;
    }

    private int panelRight() {
        return panelLeft() + panelWidth();
    }

    private int panelTop() {
        return (height - panelHeight()) / 2;
    }

    private int rowsTop() {
        return panelTop() + 36;
    }

    private int doneButtonY() {
        return panelTop() + panelHeight() - 26;
    }

    // ==================== 冲突检测 ====================

    private void refreshConflictState() {
        conflictLines.clear();
        conflictingMappings.clear();

        Minecraft client = Minecraft.getInstance();
        if (client == null || client.options == null) {
            refreshButtonMessages();
            return;
        }

        // 1.21.1 的 KeyMapping 没有公开 getKey()，saveString() 正好是“按键类型+键码”的稳定标识
        Map<String, List<KeyMapping>> groups = new LinkedHashMap<>();
        for (KeyMapping mapping : client.options.keyMappings) {
            if (mapping == null || mapping.isUnbound()) {
                continue;
            }
            groups.computeIfAbsent(mapping.saveString(), key -> new ArrayList<>()).add(mapping);
        }

        Set<String> handledKeys = new HashSet<>();
        for (Row row : rows) {
            if (row.mapping == null || row.mapping.isUnbound()) {
                continue;
            }
            String key = row.mapping.saveString();
            List<KeyMapping> group = groups.get(key);
            if (group == null || group.size() <= 1) {
                continue;
            }
            conflictingMappings.add(row.mapping);
            if (!handledKeys.add(key)) {
                continue;
            }
            Component names = Component.empty();
            boolean first = true;
            for (KeyMapping mapping : group) {
                if (!first) {
                    names = names.copy().append(Component.literal("、"));
                }
                names = names.copy().append(labelOf(mapping));
                first = false;
            }
            conflictLines.add(Component.translatable("tutorial.keybinds.conflict_line",
                    group.get(0).getTranslatedKeyMessage(), names));
        }
        refreshButtonMessages();
    }

    private Component labelOf(KeyMapping mapping) {
        for (Row row : rows) {
            if (row.mapping == mapping) {
                return row.label;
            }
        }
        return Component.translatable(mapping.getName());
    }

    private void refreshButtonMessages() {
        for (Row row : rows) {
            if (row.button == null) {
                continue;
            }
            if (row.mapping == null) {
                row.button.active = false;
                row.button.setMessage(Component.translatable("tutorial.keybinds.unavailable")
                        .withStyle(ChatFormatting.GRAY));
            } else if (row == listeningRow) {
                row.button.active = true;
                row.button.setMessage(Component.translatable("tutorial.keybinds.listening")
                        .withStyle(ChatFormatting.GOLD));
            } else {
                row.button.active = true;
                MutableComponent message = row.mapping.getTranslatedKeyMessage().copy();
                if (conflictingMappings.contains(row.mapping)) {
                    message.withStyle(ChatFormatting.RED);
                }
                row.button.setMessage(message);
            }
        }
    }

    // ==================== 交互 ====================

    private void beginListening(Row row) {
        if (row.mapping == null) {
            return;
        }
        listeningRow = row;
        refreshButtonMessages();
        playClick();
    }

    private void assignKey(InputConstants.Key key) {
        Row row = listeningRow;
        if (row == null || row.mapping == null) {
            return;
        }
        row.mapping.setKey(key);
        KeyMapping.resetMapping();
        listeningRow = null;
        refreshConflictState();
        playClick();
    }

    private void playClick() {
        if (minecraft != null && minecraft.getSoundManager() != null) {
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        }
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (listeningRow != null) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                listeningRow = null;
                refreshButtonMessages();
                return true;
            }
            if (keyCode > 0) {
                assignKey(InputConstants.Type.KEYSYM.getOrCreate(keyCode));
            }
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (listeningRow != null) {
            if (button >= 0) {
                assignKey(InputConstants.Type.MOUSE.getOrCreate(button));
            }
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean isPauseScreen() {
        // 让教程世界的淡入在调整按键时继续推进，关闭界面后即可直接开始
        return false;
    }

    @Override
    public void onClose() {
        TutorialClient.onKeybindsScreenClosed();
        if (!notifiedServer) {
            notifiedServer = true;
            if (minecraft != null) {
                KeyMapping.resetMapping();
                if (minecraft.options != null) {
                    minecraft.options.save();
                }
                if (minecraft.player != null && minecraft.getConnection() != null) {
                    ClientPlayNetworking.send(new TutorialKeybindsDoneC2SPayload());
                }
            }
        }
        super.onClose();
    }

    // ==================== 渲染 ====================

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(graphics, mouseX, mouseY, partialTick);
        int left = panelLeft();
        int top = panelTop();
        int width = panelWidth();
        int height = panelHeight();
        graphics.fillGradient(left, top, left + width, top + height, 0xD81A1008, 0xD820140A);
        graphics.renderOutline(left, top, width, height, 0xFF8B6914);
        graphics.fill(left + 1, top + 1, left + width - 1, top + 2, 0x33FFE8C0);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);

        int left = panelLeft();
        int top = panelTop();
        int centerX = width / 2;

        graphics.drawCenteredString(font, Component.translatable("tutorial.keybinds.title")
                .withStyle(ChatFormatting.BOLD), centerX, top + 8, TITLE_COLOR);
        graphics.drawCenteredString(font, Component.translatable("tutorial.keybinds.subtitle"),
                centerX, top + 21, MUTED);

        graphics.fill(left + 16, top + 31, panelRight() - 16, top + 32, ROW_DIVIDER);

        int rowY = rowsTop();
        for (Row row : rows) {
            int color = TEXT;
            if (row.mapping == null) {
                color = MUTED;
            } else if (row == listeningRow) {
                color = GOLD;
            } else if (conflictingMappings.contains(row.mapping)) {
                color = RED;
            }
            graphics.drawString(font, row.label, left + 18, rowY + 5, color, false);
            rowY += ROW_HEIGHT;
        }

        int warningY = rowsTop() + rows.size() * ROW_HEIGHT + 6;
        boolean hasConflicts = !conflictLines.isEmpty();
        graphics.drawString(font, Component.translatable("tutorial.keybinds.conflict_warning"),
                left + 18, warningY, hasConflicts ? RED : MUTED, false);

        int conflictY = warningY + 12;
        int conflictBottom = doneButtonY() - 4;
        if (hasConflicts) {
            if (conflictY + 10 > conflictBottom) {
                return;
            }
            graphics.drawString(font, Component.translatable("tutorial.keybinds.conflicts_title"),
                    left + 18, conflictY, RED, false);
            conflictY += 11;
            int maxWidth = panelWidth() - 36;
            for (Component conflict : conflictLines) {
                for (var line : font.split(conflict, maxWidth)) {
                    if (conflictY + 9 > conflictBottom) {
                        return;
                    }
                    graphics.drawString(font, line, left + 18, conflictY, 0xFFC8B898, false);
                    conflictY += 10;
                }
            }
        } else if (conflictY + 9 <= conflictBottom) {
            graphics.drawString(font, Component.translatable("tutorial.keybinds.no_conflict"),
                    left + 18, conflictY, GREEN, false);
        }
    }

    private static final class Row {
        private final Component label;
        private final KeyMapping mapping;
        private Button button;

        private Row(Component label, KeyMapping mapping) {
            this.label = label;
            this.mapping = mapping;
        }
    }
}
