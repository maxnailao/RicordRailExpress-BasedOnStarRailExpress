package org.agmas.noellesroles.game.roles.neutral.chara.client;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaSounds;
import static org.agmas.noellesroles.game.roles.neutral.chara.client.CharaSprite.*;

public final class CharaIntroDialogue {
    private static final int HEIGHT = 78;
    private long opened, started;
    private String scene;
    private String[] options;
    private int typed, hover = -1, left, top, width, turns;
    private float scale;
    private boolean scribbled;

    public void select(boolean selected) {
        if (!selected) {
            scale = 0;
            scene = null;
            scribbled = false;
            turns = 0;
            options = null;
            return;
        }
        if (scene != null) return;
        opened = Util.getMillis();
        String greeting = CharaHud.inRound() ? (CharaHud.isHuman() ? "frisk" : "fallen")
                : CharaClientArchive.isSoulless() ? "soul" : CharaClientArchive.lastEraser() ? "eraser"
                : CharaClientArchive.killedChara() ? "killer" : CharaClientArchive.wasErased() ? "victim" : "new";
        enter("open." + greeting);
    }

    private void enter(String next) {
        scene = next;
        typed = 0;
        hover = -1;
        started = Util.getMillis();
        options = switch (scene) {
            case "peace" -> new String[]{"trust", "draw"};
            case "file" -> new String[]{"forget", "soul"};
            case "ink" -> new String[]{"erase", "keep"};
            case "trust", "draw", "forget", "soul", "erase", "keep" -> new String[]{"promise", "doubt"};
            case "promise", "doubt" -> new String[]{"again", "quiet"};
            case "quiet" -> new String[]{"again"};
            default -> new String[]{"peace", CharaClientArchive.isSoulless() ? "soul" : "file"};
        };
    }

    public int reserve(int available) {
        return scene == null ? 0 : Math.clamp(available / 2, 0, HEIGHT + 4);
    }

    public void mark(GuiGraphics graphics, int column, int row, int lineWidth, int available) {
        if (!scribbled || scene == null) return;
        int length = Math.min(available - 2, lineWidth);
        for (int pixel = 0; pixel < length; pixel += 4) {
            int offset = row + 5 - pixel * 3 / Math.max(1, length) + pixel / 4 % 2;
            graphics.fill(column + pixel, offset, column + pixel + 4, offset + 2, 0xFFCD0924);
        }
        graphics.fill(column, row + 10, column + available, row + 21, 0xF20F0004);
        CharaFont.fit(graphics, line("margin"), column + 2, row + 11, available - 4, 0xFFFF3B4D, false);
    }

    private static String line(String key) {
        return CharaClientArchive.text("intro." + key).getString();
    }

    private int optionCount() {
        return options.length + (scribbled && options.length == 2 && !scene.equals("ink") ? 1 : 0);
    }

    private String choice(int index) { return index == options.length ? "ink" : options[index]; }

    private int hit(double mouseX, double mouseY) {
        if (scene == null || scale <= 0 || mouseX < left || mouseX >= left + width) return -1;
        double row = (mouseY - top) / scale - 38;
        return row >= 0 && row < optionCount() * 12 ? (int) (row / 12) : -1;
    }

    public boolean click(double mouseX, double mouseY) {
        int index = hit(mouseX, mouseY);
        if (index < 0) return false;
        String next = choice(index);
        CharaClientArchive.sound(CharaSounds.UI_SELECT);
        scribbled = true;
        turns++;
        if (next.equals("again")) enter(turns >= 4 ? "open.persistent" : "open.again");
        else enter(next);
        return true;
    }

    public void render(GuiGraphics graphics, int column, int row, int available, int height, int mouseX, int mouseY) {
        if (scene == null || height < 8 || available < 16) return;
        long now = Util.getMillis(), elapsed = now - started;
        if (now - opened >= 4000) scribbled = true;
        float zoom = CharaDialogueOverlay.opening(elapsed);
        scale = Math.min((height - 4F) / HEIGHT, Math.min(1F, available / 260F)) * zoom;
        int logical = Math.round(available * zoom / scale);
        width = Math.round(logical * scale);
        left = column + (available - width) / 2;
        top = row + height - Math.round(HEIGHT * scale);
        int hot = hit(mouseX, mouseY);
        if (hot != hover && hot >= 0) CharaClientArchive.sound(CharaSounds.UI_HOVER);
        hover = hot;
        var font = Minecraft.getInstance().font;
        var portrait = switch (scene) {
            case "ink", "draw", "keep", "doubt", "erase", "open.eraser", "open.persistent" -> CHARA_LAUGH;
            case "file", "forget", "soul", "quiet", "open.soul", "open.killer", "open.fallen" -> CHARA_WEIRD;
            default -> CHARA_HEAD;
        };
        graphics.pose().pushPose();
        graphics.pose().translate(left, top, 110);
        graphics.pose().scale(scale, scale, 1);
        box(graphics, 0, 0, logical, HEIGHT);
        portrait.draw(graphics, (int) (elapsed / 115 % portrait.frames), 19, 20, .9F);
        String speech = line(scene);
        String plain = CharaFont.plain(speech);
        int count = (int) Math.min(plain.length(), elapsed / 32);
        for (; typed < count; typed++) CharaDialogueOverlay.voice(plain.charAt(typed), CharaSounds.TXT_CHARA);
        graphics.drawWordWrap(font, CharaFont.rich(speech, count), 37, 6, logical - 45, -1);
        for (int index = 0; index < optionCount(); index++) {
            int optionTop = 39 + index * 12;
            if (index == hot) HEART.draw(graphics, 0, 15, optionTop + 4, .5F);
            CharaFont.fit(graphics, line("ask." + choice(index)), 26, optionTop, logical - 34,
                    index == hot ? 0xFFFFFF00 : 0xFFFFA82E, false);
        }
        graphics.pose().popPose();
    }
}
