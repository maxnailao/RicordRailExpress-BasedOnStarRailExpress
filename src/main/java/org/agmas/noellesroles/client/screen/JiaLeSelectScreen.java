package org.agmas.noellesroles.client.screen;

import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.agmas.noellesroles.game.roles.killer.jialekiller.JiaLeAbility;
import org.agmas.noellesroles.game.roles.killer.jialekiller.JiaLeKillerRoleData;
import org.agmas.noellesroles.packet.JiaLeSelectAbilityC2SPacket;

/**
 * JiaLe 杀手的能力选择界面。
 *
 * <p>4 列 × 6 行铺满 22 个能力。已解锁的显示 ✔ 并禁用；还有选择次数时点击即可解锁，
 * 界面不关闭，方便一次里程碑连续选（击杀 1/3/5/7 各一次，但一次多杀可能攒下多次）。</p>
 */
public class JiaLeSelectScreen extends Screen {

    private static final int COLS = 4;
    private static final int CELL_W = 130;
    private static final int CELL_H = 34;
    private static final int GAP = 2;

    private int lastChoices = -2;
    private int lastUnlocked = -2;
    private Component status = Component.empty();

    public JiaLeSelectScreen() {
        super(Component.translatable("screen.noellesroles.jiale_select.title"));
    }

    private static JiaLeKillerRoleData data() {
        if (Minecraft.getInstance().player == null) {
            return null;
        }
        return RoleData.getNullable(JiaLeKillerRoleData.class, Minecraft.getInstance().player);
    }

    @Override
    protected void init() {
        super.init();
        JiaLeKillerRoleData data = data();
        int gridW = COLS * CELL_W + (COLS - 1) * GAP;
        int left = (width - gridW) / 2;
        int top = 54;
        for (JiaLeAbility ability : JiaLeAbility.values()) {
            int index = ability.ordinal();
            int col = index % COLS;
            int row = index / COLS;
            boolean unlocked = data != null && data.unlocked.contains(ability.id());
            boolean pickable = data != null && data.choices > 0 && !unlocked;
            MutableComponent label = Component.empty();
            if (unlocked) {
                label.append(Component.literal("[*] ").withStyle(ChatFormatting.GREEN));
            }
            label.append(Component.translatable(ability.nameKey()));
            label.append(Component.literal(" [").withStyle(ChatFormatting.DARK_GRAY));
            label.append(Component.translatable(ability.kindKey()).withStyle(ChatFormatting.DARK_GRAY));
            label.append(Component.literal("]").withStyle(ChatFormatting.DARK_GRAY));

            Button button = Button.builder(label, b -> pick(ability))
                    .bounds(left + col * (CELL_W + GAP), top + row * (CELL_H + GAP), CELL_W, CELL_H)
                    .build();
            button.active = pickable;
            button.setTooltip(Tooltip.create(Component.translatable(ability.descKey(),
                    org.agmas.noellesroles.client.NoellesrolesClient.abilityBind.getTranslatedKeyMessage())
                    .copy().withStyle(ChatFormatting.GRAY)));
            addRenderableWidget(button);
        }
        lastChoices = data == null ? -1 : data.choices;
        lastUnlocked = data == null ? -1 : data.unlocked.size();
    }

    private void pick(JiaLeAbility ability) {
        JiaLeKillerRoleData data = data();
        if (data == null) {
            return;
        }
        if (data.choices <= 0) {
            status = Component.translatable("message.noellesroles.jiale_killer.no_choice")
                    .withStyle(ChatFormatting.RED);
            return;
        }
        if (data.unlocked.contains(ability.id())) {
            return;
        }
        ClientPlayNetworking.send(new JiaLeSelectAbilityC2SPacket(ability.id()));
        status = Component.translatable("message.noellesroles.jiale_killer.selecting",
                Component.translatable(ability.nameKey())).withStyle(ChatFormatting.YELLOW);
    }

    @Override
    public void tick() {
        super.tick();
        JiaLeKillerRoleData data = data();
        int choices = data == null ? -1 : data.choices;
        int unlocked = data == null ? -1 : data.unlocked.size();
        if (choices != lastChoices || unlocked != lastUnlocked) {
            lastChoices = choices;
            lastUnlocked = unlocked;
            status = Component.empty();
            clearWidgets();
            init();
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int gridW = COLS * CELL_W + (COLS - 1) * GAP;
        int gridH = 6 * CELL_H + 5 * GAP;
        int left = (width - gridW) / 2;
        int top = 54;

        UiSurface.midnightBackdrop(graphics, width, height, SRETheme.SIGNAL);
        UiSurface.obsidianPanel(graphics, left - 12, top - 48, gridW + 24, gridH + 84, SRETheme.SIGNAL, 1.0F);
        UiSurface.brassRailDivider(graphics, left, top - 10, gridW, SRETheme.SIGNAL, 0.85F);

        graphics.drawCenteredString(font, title, width / 2, top - 39, SRETheme.TITLE);
        JiaLeKillerRoleData data = data();
        if (data != null) {
            int next = data.nextMilestone();
            Component line = Component.translatable("screen.noellesroles.jiale_select.progress",
                    String.valueOf(data.kills),
                    next < 0 ? "-" : String.valueOf(next),
                    String.valueOf(data.choices),
                    String.valueOf(data.unlocked.size()));
            graphics.drawCenteredString(font, line, width / 2, top - 25, SRETheme.BODY);
        }
        if (!status.getString().isEmpty()) {
            graphics.drawCenteredString(font, status, width / 2, top + gridH + 10, SRETheme.GILT);
        } else {
            graphics.drawCenteredString(font,
                    Component.translatable("screen.noellesroles.jiale_select.hint"),
                    width / 2, top + gridH + 10, SRETheme.MUTED);
        }
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        // 背景在 render 里自绘
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
