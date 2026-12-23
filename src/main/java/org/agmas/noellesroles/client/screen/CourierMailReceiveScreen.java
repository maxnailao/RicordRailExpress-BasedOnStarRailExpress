package org.agmas.noellesroles.client.screen;

import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedHandledScreen;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import net.exmo.sre.loading.CinemaUiBridge;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.font.TextFieldHelper;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.content.item.CourierMailData;
import org.agmas.noellesroles.content.item.CourierMailItem;
import org.agmas.noellesroles.packet.CourierMailReceiveC2SPacket;
import org.agmas.noellesroles.packet.CourierMailReplyC2SPacket;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;


/** 收信人阅读/领取/回信 GUI — 信纸风格 */
public class CourierMailReceiveScreen extends Screen {
    private static final int GUI_W = 256, GUI_H = 210;
    private static final int LINE_TOP = 42;

    private final InteractionHand hand;
    private final String message;
    private final int effect;
    private final boolean hasItem;
    private final String attachName;
    private final boolean isReplyItem;
    private static final int REPLY_LINES = 5;
    private boolean claimed;
    private boolean showingReply;
    private final String[] replyLines = new String[]{"", "", "", "", ""};
    private int replyRow;
    private @Nullable TextFieldHelper replyField;
    private int replyItemSlot = -1;
    private boolean showingItems;

    public CourierMailReceiveScreen(InteractionHand hand) {
        super(Component.translatable("screen.noellesroles.courier.receive"));
        this.hand = hand;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            ItemStack stack = mc.player.getItemInHand(hand);
            this.message = CourierMailData.getMessage(stack);
            this.effect = CourierMailData.getEffect(stack);
            this.hasItem = CourierMailData.hasAttached(stack);
            this.attachName = CourierMailData.getAttachmentName(stack);
            this.isReplyItem = CourierMailData.isReply(stack);
            this.claimed = CourierMailData.isClaimed(stack);
            // 非回信且已领取过效果 → 直接进入回信页
            if (!isReplyItem && this.claimed) {
                this.showingReply = true;
            }
            if (!isReplyItem && CourierMailData.isReplyMode(stack)) {
                this.claimed = true;
                this.showingReply = true;
            }
        } else {
            this.message = "";
            this.effect = 0;
            this.hasItem = false;
            this.attachName = "";
            this.isReplyItem = false;
        }
    }

    private int tickCounter;

    @Override
    public void tick() {
        // 每 20 tick（1 秒）检查一次手中是否有信件
        if (++tickCounter % 20 == 0 && minecraft != null && minecraft.player != null) {
            ItemStack stack = minecraft.player.getItemInHand(hand);
            if (stack.isEmpty() || !(stack.getItem() instanceof CourierMailItem)) {
                onClose();
            }
        }
    }

    @Override
    protected void init() {
        int cx = (width - GUI_W) / 2;
        int cy = (height - GUI_H) / 2;

        if (showingReply) {
            if (minecraft != null) {
                replyField = new TextFieldHelper(
                        () -> replyLines[replyRow],
                        s -> replyLines[replyRow] = s,
                        TextFieldHelper.createClipboardGetter(minecraft),
                        TextFieldHelper.createClipboardSetter(minecraft),
                        s -> minecraft.font.width(s) <= GUI_W - 80
                );
            }
            addRenderableWidget(Button.builder(
                    Component.translatable("screen.noellesroles.courier.reply_item"), b -> showingItems = !showingItems)
                    .bounds(cx + 30, cy + LINE_TOP + 80, 80, 20).build());
            addRenderableWidget(Button.builder(
                    Component.translatable("screen.noellesroles.courier.confirm"), b -> sendReply())
                    .bounds(cx + GUI_W / 2 - 40, cy + GUI_H - 30, 80, 20).build());
            return;
        }

        if (!claimed) {
            if (isReplyItem) {
                // 收件回信 — 仅领取效果后关闭
                addRenderableWidget(Button.builder(
                        Component.translatable("screen.noellesroles.courier.claim"), b -> claim())
                        .bounds(cx + GUI_W / 2 - 40, cy + GUI_H - 35, 80, 20).build());
            } else {
                // 他人来信 — 领取效果并直接进入回信页
                addRenderableWidget(Button.builder(
                        Component.translatable("screen.noellesroles.courier.claim_reply"), b -> claimAndReply())
                        .bounds(cx + GUI_W - 130, cy + GUI_H - 35, 100, 20).build());
            }
        }
    }

    private void claim() {
        ClientPlayNetworking.send(new CourierMailReceiveC2SPacket(hand == InteractionHand.MAIN_HAND));
        claimed = true;
        if (isReplyItem && minecraft != null && minecraft.player != null) {
            minecraft.player.getItemInHand(hand).shrink(1);
        }
        // 领取后自动关闭页面
        onClose();
    }

    private void claimAndReply() {
        ClientPlayNetworking.send(new CourierMailReceiveC2SPacket(hand == InteractionHand.MAIN_HAND));
        claimed = true;
        // 将回信模式写入物品 NBT，重开页面时直接回到回信页
        if (minecraft != null && minecraft.player != null) {
            ItemStack stack = minecraft.player.getItemInHand(hand);
            CourierMailData.setReplyMode(stack, true);
        }
        showingReply = true;
        clearWidgets();
        init();
    }

    private void startReply() {
        showingReply = true;
        clearWidgets();
        init();
    }

    private void sendReply() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < REPLY_LINES; i++) {
            if (i > 0) sb.append('\n');
            sb.append(replyLines[i]);
        }
        byte[] msgBytes = sb.toString().trim().getBytes(java.nio.charset.StandardCharsets.UTF_8);
        ClientPlayNetworking.send(new CourierMailReplyC2SPacket(hand == InteractionHand.MAIN_HAND, msgBytes, replyItemSlot));
        onClose();
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (showingReply && replyField != null) {
            if (keyCode == GLFW.GLFW_KEY_UP && replyRow > 0) { replyRow--; replyField.setCursorToEnd(); return true; }
            if (keyCode == GLFW.GLFW_KEY_DOWN && replyRow < REPLY_LINES - 1) { replyRow++; replyField.setCursorToEnd(); return true; }
            if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
                if (replyRow < REPLY_LINES - 1) { replyRow++; replyField.setCursorToEnd(); }
                return true;
            }
            if (replyField.keyPressed(keyCode)) return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char chr, int modifiers) {
        if (showingReply && replyField != null) {
            replyField.charTyped(chr);
            return true;
        }
        return super.charTyped(chr, modifiers);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int btn) {
        if (showingItems && minecraft != null && minecraft.player != null) {
            int cx = (width - GUI_W) / 2, cy = (height - GUI_H) / 2;
            int sx = cx + 25, sy = cy + GUI_H - 120;
            for (int i = 0; i < 9; i++) {
                int ix = sx + i * 21;
                if (mx >= ix && mx <= ix + 18 && my >= sy && my <= sy + 18) {
                    ItemStack s = minecraft.player.getInventory().getItem(i);
                    if (!s.isEmpty() && !isFiltered(s)) {
                        replyItemSlot = i;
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

        if (showingReply) {
            g.drawString(font, Component.translatable("screen.noellesroles.courier.reply"), cx + 26, cy + 32, SRETheme.GILT, false);

            for (int i = 0; i < REPLY_LINES; i++) {
                int lineY = cy + LINE_TOP + 14 + i * 14;
                g.fill(cx + 34, lineY, cx + GUI_W - 34, lineY + 1,
                        replyRow == i ? SRETheme.withAlpha(SRETheme.GOLD, 0.72F) : SRETheme.ROW_SEPARATOR);
                int textY = lineY - font.lineHeight + 1;
                g.drawString(font, replyLines[i], cx + 34, textY, replyRow == i ? SRETheme.IVORY : SRETheme.BODY, false);
            }
        } else {
            int drawY = cy + LINE_TOP - 8;
            for (var line : font.split(Component.literal(message), GUI_W - 40)) {
                g.drawString(font, line, cx + 20, drawY, SRETheme.IVORY, false);
                drawY += 12;
            }
            UiSurface.brassRailDivider(g, cx + 18, cy + GUI_H - 70, GUI_W - 36, SRETheme.GOLD, 0.65F);

            String effKey = switch (effect) {
                case 1 -> "item.noellesroles.courier_mail.effect.san";
                case 2 -> "item.noellesroles.courier_mail.effect.speed";
                case 3 -> "item.noellesroles.courier_mail.effect.disguise";
                default -> null;
            };
            if (effKey != null) {
                CinemaUiBridge.drawDiamond(g, cx + 24, cy + GUI_H - 60, 2, SRETheme.GREEN);
                g.drawString(font, Component.translatable(effKey), cx + 32, cy + GUI_H - 64, SRETheme.GREEN, false);
            }
            if (hasItem) {
                String name = attachName.isEmpty() ? Component.translatable("screen.noellesroles.courier.has_attached").getString() : attachName;
                CinemaUiBridge.drawDiamond(g, cx + 24, cy + GUI_H - 46, 2, SRETheme.GILT);
                g.drawString(font, font.plainSubstrByWidth(name, GUI_W - 52), cx + 32, cy + GUI_H - 50, SRETheme.GILT, false);
            }
        }

        super.render(g, mouseX, mouseY, delta);

        if (showingReply && showingItems && minecraft != null && minecraft.player != null) {
            g.flush();
            g.pose().pushPose();
            g.pose().translate(0.0F, 0.0F, 220.0F);
            int sx = cx + 25, sy = cy + GUI_H - 120;
            UiSurface.obsidianPanel(g, sx - 6, sy - 20, 204, 52, SRETheme.GOLD, 0.98F);
            g.drawString(font, Component.translatable("screen.noellesroles.courier.pick_item"), sx, sy - 14, SRETheme.TITLE, false);
            for (int i = 0; i < 9; i++) {
                ItemStack s = minecraft.player.getInventory().getItem(i);
                if (s.isEmpty() || isFiltered(s)) continue;
                int ix = sx + i * 21;
                UiSurface.controlCard(g, ix, sy, 18, 18, 0.0F, replyItemSlot == i, true, SRETheme.GOLD, 1.0F);
                g.renderItem(s, ix + 1, sy + 1);
                g.renderItemDecorations(font, s, ix + 1, sy + 1);
            }
            g.pose().popPose();
        }
    }

    private boolean isFiltered(ItemStack stack) {
        if (stack.isEmpty()) return true;
        if (stack.getItem() instanceof CourierMailItem) return true;
        for (var predicate : LimitedHandledScreen.NotAllowItemTakePredicates) {
            if (predicate.test(stack)) return true;
        }
        return false;
    }
}
