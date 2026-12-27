package org.agmas.noellesroles.game.roles.neutral.chara.client;

import java.util.ArrayDeque;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaPackets;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaSounds;
import org.lwjgl.glfw.GLFW;
import static org.agmas.noellesroles.game.roles.neutral.chara.client.CharaSprite.*;

final class CharaDialogueOverlay {
    private record Line(String key, String message) {}
    private static final ArrayDeque<Line> queue = new ArrayDeque<>();
    private static final Set<String> choices = Set.of("draw", "crit", "whiff", "idle", "spare_killer");
    private static final Set<String> urgent = Set.of("draw", "nobody", "wrist", "fall", "saved_self", "saved_killer", "defeat");
    private static Line current, review;
    private static int anchor = -1, typed, letters;
    private static long start, lastVoice;
    private static boolean yesDown, noDown;

    static void clear() {
        current = review = null;
        queue.clear();
    }

    static void receive(CompoundTag tag) {
        String key = tag.getString("dialogue");
        Object[] args = new Object[tag.getInt("argc")];
        for (int index = 0; index < args.length; index++) args[index] = tag.getString("arg" + index);
        var line = new Line(key, CharaClientArchive.text(key, args).getString());
        if (key.equals("defeat")) { review = line; return; }
        if (key.equals("fall")) queue.clear();
        if (current == null || urgent.contains(key) && (!current.key.equals("draw") || key.equals("fall"))) begin(line);
        else if (queue.size() < 4) queue.add(line);
    }

    private static void begin(Line line) {
        current = line;
        start = Util.getMillis();
        typed = 0;
        if (line == null) return;
        if (urgent.contains(line.key)) anchor = 2;
        else anchor = (anchor + 1 + ThreadLocalRandom.current().nextInt(5)) % 6;
    }

    static void voice(char letter, SoundEvent event) {
        if (Character.isWhitespace(letter) || ++letters % 2 != 0) return;
        long now = Util.getMillis();
        if (now - lastVoice < 80) return;
        lastVoice = now;
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(event, 1F, .33F));
    }

    static void tick(Minecraft client) {
        if (client.player == null) return;
        if (review != null && client.screen == null && !io.wifi.starrailexpress.game.GameUtils.isGameRunning(client.player)) {
            queue.clear();
            begin(review);
            review = null;
        }
        long window = client.getWindow().getWindow();
        boolean yes = GLFW.glfwGetKey(window, GLFW.GLFW_KEY_Y) == GLFW.GLFW_PRESS;
        boolean no = GLFW.glfwGetKey(window, GLFW.GLFW_KEY_N) == GLFW.GLFW_PRESS;
        boolean select = yes && !yesDown || no && !noDown;
        yesDown = yes;
        noDown = no;
        if (current == null) return;
        if (Util.getMillis() - start >= duration()) { begin(queue.poll()); return; }
        if (client.screen != null || !select || !choices.contains(current.key)) return;
        CharaClientArchive.sound(CharaSounds.UI_SELECT);
        if (current.key.equals("draw")) {
            ClientPlayNetworking.send(new CharaPackets.Action(yes ? CharaPackets.Choice.DRAW : CharaPackets.Choice.CANCEL));
            begin(queue.poll());
        } else {
            String key = current.key + (yes ? ".yes" : ".no");
            begin(new Line(key, CharaClientArchive.text(key).getString()));
        }
    }

    private static int duration() { return choices.contains(current.key) ? 6500 : 4600; }

    private static CharaSprite face(String key) {
        return switch (key) {
            case "miss", "resolve" -> SANS_BLUEEYE;
            case "nobody", "remaining", "passive", "no_shadow" -> null;
            case "hope1", "hope2", "hope3", "saved_self", "saved_killer", "reach", "wrist", "refused", "refused_self" -> HEART;
            case "crit", "fall", "draw", "defeat", "corpse" -> CHARA_WEIRD;
            default -> CHARA_HEAD;
        };
    }

    static void render(GuiGraphics graphics) {
        if (current == null) return;
        var font = Minecraft.getInstance().font;
        int screenWidth = graphics.guiWidth(), screenHeight = graphics.guiHeight();
        String key = current.key;
        boolean options = choices.contains(key);
        var portrait = face(key);
        int inset = portrait == null ? 9 : 36;
        String yes = options ? "♥ [Y] " + CharaClientArchive.text(key + ".a").getString() : "";
        String no = options ? "[N] " + CharaClientArchive.text(key + ".b").getString() : "";
        int width = Math.min(screenWidth - 24, Math.max(Math.min(244, font.width(current.message) + inset + 12),
                Math.max(144, font.width(yes) + font.width(no) + 32)));
        int textWidth = width - inset - 9;
        int height = Math.max(38, font.wordWrapHeight(current.message, textWidth) + 16) + (options ? 14 : 0);
        int topLimit = screenHeight / 2 - 18;
        float scale = Math.min(1F, (topLimit - 12F) / height);
        int wide = Math.round(width * scale), high = Math.round(height * scale);
        int center = screenWidth / 2;
        boolean side = anchor >= 3 && wide + 12 < center - 95;
        int left = switch (anchor) {
            case 0, 3 -> 12;
            case 2 -> (screenWidth - wide) / 2;
            default -> screenWidth - wide - 12;
        };
        int top = side ? (anchor == 5 ? screenHeight - 88 - high : (screenHeight - high) / 2)
                : anchor >= 3 ? topLimit - high : 12;
        top = Math.clamp(top, 12, Math.max(12, screenHeight - 74 - high));
        long elapsed = Util.getMillis() - start;
        int alpha = Math.clamp((int) ((duration() - elapsed) * .85F), 0, 255);
        if (alpha < 5) return;
        int count = (int) Math.min(current.message.length(), elapsed / 33);
        if (typed < count) {
            SoundEvent voice = portrait == SANS_BLUEEYE ? CharaSounds.TXT_JUDGE : portrait == HEART || portrait == null
                    ? CharaSounds.TXT_NARRATOR : CharaSounds.TXT_CHARA;
            for (; typed < count; typed++) voice(current.message.charAt(typed), voice);
        }
        graphics.pose().pushPose();
        graphics.pose().translate(left, top, 350);
        graphics.pose().scale(scale, scale, 1);
        int white = alpha << 24 | 0xFFFFFF;
        graphics.fill(0, 0, width, height, white);
        graphics.fill(2, 2, width - 2, height - 2, alpha << 24);
        if (portrait != null) {
            graphics.setColor(1, 1, 1, alpha / 255F);
            portrait.draw(graphics, 0, 19, (height - (options ? 14 : 0)) / 2F, portrait == SANS_BLUEEYE ? .68F : 1F);
            graphics.setColor(1, 1, 1, 1);
        }
        graphics.drawWordWrap(font, Component.literal(current.message.substring(0, count)), inset, 8, textWidth, white);
        if (options) {
            graphics.drawString(font, yes, 10, height - 15, alpha << 24 | 0xFFDA28, false);
            graphics.drawString(font, no, width - 10 - font.width(no), height - 15, white, false);
        }
        graphics.pose().popPose();
    }
}
