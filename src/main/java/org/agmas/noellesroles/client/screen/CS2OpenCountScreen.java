package org.agmas.noellesroles.client.screen;

import io.wifi.starrailexpress.cca.CS2InventoryComponent;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.agmas.noellesroles.client.data.CS2ClientBoxCache;
import org.agmas.noellesroles.cs2.network.OpenBoxC2SPayload;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/**
 * 复古列车 · 补给箱连抽数量选择票签弹窗。
 */
public class CS2OpenCountScreen extends Screen {

    private static final int PANEL_W = 266;
    private static final int PANEL_H = 196;
    private static final int MAX_LIMIT = 100;
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final String boxId;
    private final String boxName;
    private final Screen parent;

    private int count = 1;
    private int maxCount = 0;
    private float openAnim = 0.0f;

    private EditBox countBox;
    private VintageTrainTicketTheme.TicketButton confirmButton;

    public CS2OpenCountScreen(String boxId, String boxName, Screen parent) {
        super(Component.literal("选择开箱数量"));
        this.boxId = boxId;
        this.boxName = boxName;
        this.parent = parent;
    }

    private int computeMaxCount() {
        var p = Minecraft.getInstance().player;
        if (p == null) return 0;
        CS2InventoryComponent inv = CS2InventoryComponent.KEY.get(p);
        int max = inv.getBoxCount(boxId);
        String keyName = CS2ClientBoxCache.getKeyName(boxId);
        if (keyName != null && !keyName.isEmpty()) {
            max = Math.min(max, inv.getKeyCount(keyName));
        }
        return Math.max(0, Math.min(max, MAX_LIMIT));
    }

    @Override
    protected void init() {
        super.init();
        org.agmas.noellesroles.client.crate.CrateShowcaseClient.setLocalInspectingBox(boxId);
        openAnim = 0.0f;
        maxCount = computeMaxCount();
        count = Math.max(1, Math.min(count, Math.max(1, maxCount)));

        int px = (width - PANEL_W) / 2;
        int py = (height - PANEL_H) / 2;
        int centerX = px + PANEL_W / 2;
        int rowY = py + 118;

        addRenderableWidget(new VintageTrainTicketTheme.TicketButton(
                centerX - 96, rowY, 34, 20, Component.literal("-10"),
                b -> stepCount(-10), VintageTrainTicketTheme.ButtonStyle.BRASS));
        addRenderableWidget(new VintageTrainTicketTheme.TicketButton(
                centerX - 58, rowY, 26, 20, Component.literal("-1"),
                b -> stepCount(-1), VintageTrainTicketTheme.ButtonStyle.BRASS));
        addRenderableWidget(new VintageTrainTicketTheme.TicketButton(
                centerX + 32, rowY, 26, 20, Component.literal("+1"),
                b -> stepCount(1), VintageTrainTicketTheme.ButtonStyle.BRASS));
        addRenderableWidget(new VintageTrainTicketTheme.TicketButton(
                centerX + 62, rowY, 34, 20, Component.literal("+10"),
                b -> stepCount(10), VintageTrainTicketTheme.ButtonStyle.BRASS));

        countBox = new EditBox(font, centerX - 26, rowY + 2, 52, 16, Component.literal("开箱数量"));
        countBox.setMaxLength(3);
        countBox.setFilter(s -> s.isEmpty() || s.chars().allMatch(Character::isDigit));
        countBox.setHint(Component.literal("1"));
        countBox.setTextColor(VintageTrainTicketTheme.INK_CREAM);
        countBox.setValue(String.valueOf(count));
        addRenderableWidget(countBox);

        confirmButton = new VintageTrainTicketTheme.TicketButton(
                px + 18, py + PANEL_H - 34, 148, 20, Component.literal("确认开箱"),
                b -> confirmOpen(), VintageTrainTicketTheme.ButtonStyle.PRIMARY);
        addRenderableWidget(confirmButton);

        addRenderableWidget(new VintageTrainTicketTheme.TicketButton(
                px + PANEL_W - 88, py + PANEL_H - 34, 70, 20, Component.literal("取消"),
                b -> onClose(), VintageTrainTicketTheme.ButtonStyle.BRASS));

        updateConfirmLabel();
        setInitialFocus(countBox);
    }

    private void flushTypedValue() {
        if (countBox == null) return;
        String s = countBox.getValue().trim();
        if (s.isEmpty()) return;
        try {
            int v = Integer.parseInt(s);
            if (v >= 1) count = v;
        } catch (NumberFormatException ignored) {
        }
    }

    private void stepCount(int delta) {
        if (maxCount < 1) return;
        flushTypedValue();
        count = Math.max(1, Math.min(maxCount, count + delta));
        countBox.setValue(String.valueOf(count));
        updateConfirmLabel();
    }

    private void updateConfirmLabel() {
        if (confirmButton == null) return;
        if (maxCount < 1) {
            confirmButton.setMessage(Component.literal("箱子或钥匙不足"));
            confirmButton.active = false;
        } else {
            int shown = Math.max(1, Math.min(count, maxCount));
            confirmButton.setMessage(Component.literal(shown == 1 ? "开启 1 个补给箱" : "批量开启 x" + shown));
            confirmButton.active = true;
        }
    }

    private void confirmOpen() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || maxCount < 1) return;
        flushTypedValue();
        int open = Math.max(1, Math.min(count, maxCount));
        CS2WarehouseScreen.isBoxOpening = true;
        ClientPlayNetworking.send(new OpenBoxC2SPayload(boxId, open));
        mc.setScreen(parent);
        if (parent instanceof CS2WarehouseScreen wh) {
            wh.refreshData();
        }
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER
                || keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER) {
            confirmOpen();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreen(parent);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        flushTypedValue();
        updateConfirmLabel();

        float timeSec = VintageTrainTicketTheme.timeSeconds();
        openAnim = Math.min(1.0f, openAnim + 0.12f);
        float eased = VintageTrainTicketTheme.easeOutCubic(openAnim);
        int dy = Math.round((1.0f - eased) * 8.0f);

        VintageTrainTicketTheme.drawBackdrop(g, width, height, timeSec);

        int px = (width - PANEL_W) / 2;
        int py = (height - PANEL_H) / 2 + dy;
        int centerX = px + PANEL_W / 2;

        VintageTrainTicketTheme.drawTicketPanel(g, font, px, py, PANEL_W, PANEL_H, timeSec, false);

        // 标题与实时车站时钟
        g.drawString(font, "补给箱拆封凭证", px + 18, py + 15, VintageTrainTicketTheme.INK_DARK, false);
        String time = LocalTime.now().format(TIME_FMT);
        g.drawString(font, time, px + PANEL_W - 18 - font.width(time), py + 15, VintageTrainTicketTheme.INK_MUTED, false);
        VintageTrainTicketTheme.drawPerforatedDividerHorizontal(g, px + 16, py + 28, PANEL_W - 32);

        // 箱子浮动画展示
        int floatY = Math.round(Mth.sin(timeSec * 2.6f) * 1.8f);
        g.fill(centerX - 24, py + 34, centerX + 24, py + 72, VintageTrainTicketTheme.PAPER_INNER);
        VintageTrainTicketTheme.drawOutline(g, centerX - 24, py + 34, 48, 38, VintageTrainTicketTheme.BRASS_MAIN);
        g.pose().pushPose();
        g.pose().translate(centerX - 16, py + 37 + floatY, 0);
        g.pose().scale(2.0f, 2.0f, 1.0f);
        g.renderFakeItem(org.agmas.noellesroles.cs2.crate.CrateRegistry.boxIconStack(boxId), 0, 0);
        g.pose().popPose();

        String name = VintageTrainTicketTheme.clampText(font,
                (boxName == null || boxName.isEmpty()) ? boxId : boxName, PANEL_W - 36);
        g.drawCenteredString(font, name, centerX, py + 78, VintageTrainTicketTheme.INK_DARK);

        String keyName = CS2ClientBoxCache.getKeyName(boxId);
        var p = Minecraft.getInstance().player;
        if (p != null) {
            CS2InventoryComponent inv = CS2InventoryComponent.KEY.get(p);
            String held = "持有箱子 x" + inv.getBoxCount(boxId);
            if (keyName != null && !keyName.isEmpty()) {
                String keyCn = CS2ClientBoxCache.getKeyDisplayName(keyName);
                held += "  ·  " + keyCn + " x" + inv.getKeyCount(keyName);
            }
            g.drawCenteredString(font, held, centerX, py + 92, VintageTrainTicketTheme.INK_MUTED);
            g.drawCenteredString(font, "可开启上限: " + maxCount + "（1 个触发滚轮动效）",
                    centerX, py + 104,
                    maxCount > 0 ? VintageTrainTicketTheme.STAMP_GREEN : VintageTrainTicketTheme.STAMP_CRIMSON);
        }

        VintageTrainTicketTheme.drawPerforatedDividerHorizontal(g, px + 16, py + PANEL_H - 42, PANEL_W - 32);

        super.render(g, mouseX, mouseY, delta);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
