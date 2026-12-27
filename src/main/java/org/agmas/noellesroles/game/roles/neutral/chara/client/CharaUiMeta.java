package org.agmas.noellesroles.game.roles.neutral.chara.client;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.game.GameUtils;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.exmo.sre.meeting.client.MeetingClientHandler;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.nbt.CompoundTag;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaSounds;
import org.agmas.noellesroles.role.ModRoles;

import static org.agmas.noellesroles.game.roles.neutral.chara.client.CharaClientConfig.*;

public final class CharaUiMeta {
    private static final int INK = 0xFFD92339;
    private static int tier;
    private static boolean bellCut;
    private static long eraseUntil, statsSoundUntil, mapUntil;
    private static int voidCard;
    private static String title;
    private static boolean titleSoul = !CharaSoulFile.missing();

    private static Minecraft mc() { return Minecraft.getInstance(); }
    private static String id() { return mc().getUser().getName(); }
    private static boolean flash(int period, int duration) { return Util.getMillis() % period < duration; }
    private static boolean running() {
        return enabled() && mc().player != null && GameUtils.isGameRunning(mc().player);
    }

    static void atmosphere(CompoundTag tag) {
        tier = tag.getInt("charaTier");
        bellCut = tag.getBoolean("bellCut");
    }

    static void reset() {
        tier = 0;
        bellCut = false;
        restore();
    }

    static void rememberSoul(boolean value) { titleSoul = value; }

    public static String overrideWindowTitle(String original) {
        return title == null || !full() ? original : title;
    }

    static void endTitle() {
        eraseUntil = 0;
        if (title != null) {
            title = null;
            mc().updateTitle();
        }
    }

    static void restore() {
        endTitle();
        if (mc().screen instanceof CharaFakeCrashScreen screen) screen.onClose();
    }

    static void erase() {
        if (!full()) return;
        eraseUntil = Util.getMillis() + 5000;
        title = "CHARA";
        mc().updateTitle();
    }

    static void previewCrash() {
        if (!full() || mc().screen != null || mc().player == null) return;
        mc().setScreen(new CharaFakeCrashScreen());
        title = "999999999";
        mc().updateTitle();
    }

    static void tick(Minecraft client) {
        if (eraseUntil == 0) return;
        long left = eraseUntil - Util.getMillis();
        if (left <= 0 || !running()) restore();
        else if (left <= 3000 && client.screen == null) previewCrash();
    }

    public static void status(GuiGraphics g) {
        if (tier < 7 || !running() || !flash(12500, 310)) return;
        CharaSprite.HEART.draw(g, 0, g.guiWidth() / 2 + 45, 11, .5F);
        g.drawCenteredString(mc().font, "* 别躲了。", g.guiWidth() / 2 + 78, 7, INK);
    }

    private static void cracks(GuiGraphics g, int x, int y, int w, int h, int color) {
        for (int i = 0; i < Math.min(24, h); i++) {
            int dx = i / 3 + (i / 4 % 2 == 0 ? i % 4 : 4 - i % 4);
            g.fill(x + dx, y + i, x + dx + 2, y + i + 1, color);
            g.fill(x + w - dx - 2, y + h - i - 1, x + w - dx, y + h - i, color);
            if (i > 8 && i < 16) g.fill(x + i - 5, y + i, x + i - 4, y + i + 1, color);
        }
    }

    public static void meeting(GuiGraphics g, int x, int y, int w, int h) {
        if (!(bellCut || tier >= 13) || !running()) return;
        cracks(g, x, y, w, h, INK);
        int[] skip = MeetingClientHandler.skipButtonRect();
        int frame = 4 + (int) (Util.getMillis() / 140 % 5);
        CharaSprite.BTN_MERCY_SHATTER.draw(g, frame, skip[0] + skip[2] + 28, skip[1] + skip[3] / 2, .45F);
    }

    public static void inventory(GuiGraphics g) {
        if (running() && (tier >= 13 || CharaEffects.watched()) && flash(7300, 1200)) {
            CharaSprite.CHARA_HEAD.draw(g, 0, g.guiWidth() / 2 - 86, 10, .8F);
            g.drawCenteredString(mc().font, "* 你在找武器吗，" + id() + "？", g.guiWidth() / 2, 5, 0xBBD92339);
        }
    }

    public static void note(GuiGraphics g, int x, int y) {
        if (enabled() && (CharaClientArchive.isSoulless() || tier >= 13 && running())) {
            CharaSprite.HEART.draw(g, 0, x + 12, y + 16, .5F);
            g.drawString(mc().font, "* 我看见了。", x + 20, y + 12, 0x65BD2334, false);
        }
    }

    public static void pause(GuiGraphics g, Screen screen) {
        if (tier < 13 || !running()) return;
        quitting(g);
        if (!flash(4700, 620)) return;
        for (var child : screen.children()) {
            if (!(child instanceof Button b) || !b.visible
                    || !(b.getMessage().getContents() instanceof TranslatableContents text)) continue;
            String line = switch (text.getKey()) {
                case "menu.returnToGame" -> "* 继续";
                case "menu.disconnect", "menu.returnToMenu" -> "* 无处可逃";
                default -> null;
            };
            if (line == null || b.isHoveredOrFocused()) continue;
            int cy = b.getY() + b.getHeight() / 2;
            g.fill(b.getX() + 3, cy - 6, b.getX() + b.getWidth() - 3, cy + 6, 0xFF342327);
            g.drawCenteredString(mc().font, line, b.getX() + b.getWidth() / 2, cy - 4, INK);
        }
    }

    static void quitting(GuiGraphics graphics) {
        CharaSprite.QUITTING.draw(graphics, (int) (Util.getMillis() / 240 % 3), 55, 17, 1);
        for (int step = 0; step < 98; step++) {
            int top = 26 - step / 5;
            graphics.fill(6 + step, top, 7 + step, top + 2, INK);
        }
    }

    public static void scar(GuiGraphics g, int x, int y, int size, boolean self, boolean settled) {
        if (!self || !settled || !enabled() || !CharaClientArchive.isSoulless()) return;
        CharaPeace.cross(g, x, y, size, size);
        CharaSprite.HEART_BREAK.draw(g, 0, x + size - 4, y + size - 4, .6F);
    }

    public static void stats(GuiGraphics g, int y) {
        if (!enabled() || !CharaClientArchive.isSoulless() || !flash(6300, 550)) return;
        long now = Util.getMillis();
        if (now >= statsSoundUntil) {
            statsSoundUntil = now + 1000;
            mc().getSoundManager().play(SimpleSoundInstance.forUI(CharaSounds.GLITCH_NOISE, 1f, .16f));
        }
        int x = g.guiWidth() / 2;
        g.fill(x - 90, y - 1, x + 90, y + 10, 0xFF140D10);
        CharaSprite.HEART_BREAK.draw(g, 0, x - 80, y + 4, .55F);
        g.drawCenteredString(mc().font, "LV 20 / 灵魂状态：已移交", x, y, INK);
    }

    public static void paper(GuiGraphics g, int x, int y, int width, float scale) {
        if (!enabled() || !CharaClientArchive.isLastRoundErased()) return;
        cracks(g, x, y, width, (int) (50 * scale), 0xCC890813);
        g.pose().pushPose();
        g.pose().translate(x, y, 1);
        g.pose().scale(scale, scale, 1);
        g.fill(46, 16, 254, 31, 0xFF28060B);
        CharaSprite.CHARA_HEAD.draw(g, 0, 57, 23, .75F);
        g.drawCenteredString(mc().font, "* 本次列车共 0 名生还者。=)", 150, 19, 0xFFFF3343);
        g.pose().popPose();
    }

    public static String map(GuiGraphics g, String name, int index, int count, int x, int y, int w, int h) {
        if (!enabled() || !CharaClientArchive.isLastRoundErased() || count == 0) return name;
        cracks(g, x, y, w, h, 0x75950817);
        long now = Util.getMillis();
        if (now >= mapUntil) {
            voidCard = ThreadLocalRandom.current().nextInt(count);
            mapUntil = now + 4700;
        }
        if (index != voidCard || mapUntil - now > 350) return name;
        CharaSprite.HEART_BREAK.draw(g, 0, x + w - 13, y + 12, .85F);
        return "THE VOID";
    }

    public static void role(GuiGraphics g, SRERole role, boolean focused, int x, int y, int w, int h) {
        if (!enabled() || role == null || role != ModRoles.CHARA) return;
        cracks(g, x, y, w, h, INK);
        g.fill(x + 6, y + h - 4, x + w - 6, y + h - 3, INK);
        CharaSprite.CHARA_HEAD.draw(g, 0, x + w - 12, y + h - 11, .85F);
        if (!focused) return;
        String line = "* " + id() + (CharaClientArchive.isSoulless() ? "，你的灵魂还在我这里。"
                : CharaClientArchive.wasErased() ? "，还记得被抹去的世界吗？"
                : CharaClientArchive.killedChara() ? "，上次是你杀了我。"
                : "，第一次见面？");
        int length = mc().font.width(line);
        int left = Math.max(4, Math.min(x + (w - length) / 2, g.guiWidth() - length - 4));
        g.pose().pushPose();
        g.pose().translate(0, 0, 200);
        g.fill(left - 3, y + 2, left + length + 3, y + 15, 0xF219090D);
        g.drawString(mc().font, line, left, y + 4, 0xFFFF475A);
        g.pose().popPose();
    }

    public static void corner(GuiGraphics g) {
        if (enabled() && titleSoul && flash(29000, 510))
            (Util.getMillis() / 29000 % 2 == 0 ? CharaSprite.HEART : CharaSprite.CHARA_HEAD).draw(g, 0, 16, 15, 1);
    }
}
