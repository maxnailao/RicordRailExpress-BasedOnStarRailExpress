package org.agmas.noellesroles.game.roles.neutral.chara.client;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREWorldBlackoutComponent;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.client.StormClient;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaItems;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaSounds;
import static org.agmas.noellesroles.game.roles.neutral.chara.client.CharaSprite.*;

final class CharaDialogueOverlay {
    private record Line(String key, String message) {}
    private static final String[] PREVIEWS = {"idle", "crit", "whiff", "spare_normal", "storm", "miss", "corpse",
            "blackout", "gun_pickup", "afk", "lobby_peace", "lobby_win", "hope3", "nobody"};
    private static final Set<String> URGENT = Set.of("draw", "nobody", "wrist", "fall", "hurt_low", "passive",
            "checked_alert", "struggle_break", "bond_broken", "woken_self", "woken_ally", "woken_frisk",
            "protected", "calm", "spare_normal", "reach", "judgement_start", "hope2", "hope3", "nemesis", "rival", "resolve");
    private static final ArrayDeque<Line> queue = new ArrayDeque<>();
    private static final ArrayDeque<String> recent = new ArrayDeque<>();
    private static final Map<String, Long> ready = new HashMap<>();
    private static final Set<String> seen = new HashSet<>();
    private static Line current, review;
    private static int anchor = -1, typed, letters, preview, stillTicks;
    private static long start, lastVoice, nextAmbient, nextAttempt, nextUiReact;
    private static Vec3 rest;
    private static String farewell;

    static void resetRound() {
        current = review = null;
        queue.clear();
        ready.clear();
        seen.clear();
        nextAmbient = nextAttempt = stillTicks = 0;
        rest = null;
    }

    static void clear() {
        resetRound();
        farewell = null;
        recent.clear();
    }

    private static Line pick(String key, Object... args) {
        var candidates = new ArrayList<String>();
        for (int index = 0; I18n.exists("message.noellesroles.chara." + key + "." + index); index++)
            candidates.add(key + "." + index);
        String chosen = key;
        if (!candidates.isEmpty()) {
            for (String previous : recent) if (candidates.size() > 1) candidates.remove(previous);
            chosen = candidates.get(ThreadLocalRandom.current().nextInt(candidates.size()));
        }
        recent.addFirst(chosen);
        if (recent.size() > 12) recent.removeLast();
        return new Line(key, CharaClientArchive.text(chosen, args).getString());
    }

    static void receive(CompoundTag tag) {
        String key = tag.getString("dialogue");
        if (key.equals("preview")) {
            queue.clear();
            begin(pick(PREVIEWS[preview++ % PREVIEWS.length]));
            return;
        }
        Object[] args = new Object[tag.getInt("argc")];
        for (int index = 0; index < args.length; index++) args[index] = tag.getString("arg" + index);
        if (key.startsWith("eat_") && args.length > 0) {
            var level = Minecraft.getInstance().level;
            if (level == null) return;
            String raw = tag.getString("arg0");
            try {
                var item = Component.Serializer.fromJson(raw, level.registryAccess());
                args[0] = item != null ? item : Component.literal(raw);
            } catch (RuntimeException ignored) {
                args[0] = Component.literal(raw);
            }
        }
        if (key.startsWith("ui_")) {
            react(key, args);
            return;
        }
        if (key.startsWith("lobby_")) {
            queue.clear();
            current = null;
            if (CharaClientConfig.full()) review = pick(key);
        } else say(key, args);
    }

    private static boolean urgent(String key) {
        return URGENT.contains(key) || key.startsWith("saved_") || key.startsWith("check.")
                || (key.startsWith("eat_") && !key.equals("eat_topped"));
    }

    private static void say(String key, Object... args) {
        String group = switch (key) {
            case "eat_cooldown", "eat_limit" -> "food_denied";
            case "idle" -> "afk";
            default -> key.startsWith("kill_") ? "kill" : key;
        };
        int seconds = switch (group) {
            case "food_denied" -> 3;
            case "kill" -> 55;
            case "crit" -> 75;
            case "whiff" -> 90;
            case "parry" -> 65;
            case "corpse" -> 80;
            case "afk" -> 150;
            default -> 0;
        };
        int chance = switch (group) {
            case "kill", "corpse" -> 40;
            case "crit" -> 55;
            case "whiff" -> 35;
            case "parry" -> 50;
            case "eat_topped" -> 25;
            default -> 100;
        };
        boolean urgent = urgent(key);
        long now = Util.getMillis();
        if ((!urgent && now < nextAmbient) || now < ready.getOrDefault(group, 0L)) return;
        if (!CharaClientConfig.full() && (seconds > 0 || key.equals("eat_topped"))) return;
        if (ThreadLocalRandom.current().nextInt(100) >= chance) return;
        if (key.equals("fall") || key.equals("draw")) queue.clear();
        if (seconds > 0) ready.put(group, now + seconds * 1000L);
        if (!group.equals("food_denied")) nextAmbient = now + 20_000;
        var line = pick(key, args);
        if (current != null && urgent(current.key) && (key.equals("hope2") || key.equals("hope3"))) queue.addFirst(line);
        else if (current == null || urgent && (!current.key.equals("draw") || key.equals("fall"))) begin(line);
        else queue.add(line);
    }

    static void react(String key, Object... args) {
        if (!CharaClientConfig.enabled()) return;
        long now = Util.getMillis();
        if (current != null && current.key.equals(key) && now < nextUiReact) return;
        nextUiReact = now + 700;
        queue.removeIf(queued -> queued.key.startsWith("ui_"));
        begin(pick(key, args));
    }

    static void renderOverScreen(net.minecraft.client.gui.screens.Screen screen, GuiGraphics graphics) {
        if (current == null || !CharaClientConfig.enabled()) return;
        if (screen instanceof io.wifi.starrailexpress.client.gui.screen.ingame.LimitedInventoryScreen
                || screen instanceof CharaEraseChoiceScreen
                || screen instanceof org.agmas.noellesroles.client.screen.RoleIntroduceScreen) return;
        renderAt(graphics, true);
    }
    static void attempt(boolean mercy) {
        long now = Util.getMillis();
        if (now < nextAttempt || !CharaClientConfig.full()) return;
        nextAttempt = now + 1200;
        var line = pick(mercy ? "mercy_spam" : "drop_roast");
        if (current != null && urgent(current.key)) {
            queue.removeIf(queued -> queued.key.equals(line.key));
            queue.add(line);
        } else begin(line);
    }

    static void intensityChanged() {
        queue.clear();
        current = null;
        farewell = CharaClientConfig.full() ? "welcome" : "farewell";
    }

    static void notebook() {
        if (!CharaHud.inRound() || !CharaClientConfig.full() || !seen.add("notebook")) return;
        say(CharaHud.isHuman() ? "notes_frisk" : "notes_chara");
    }

    private static void observe(Minecraft client) {
        var player = client.player;
        if (client.isPaused() || !CharaHud.inRound()) {
            rest = null;
            stillTicks = 0;
            return;
        }
        if (!CharaClientConfig.full()) return;
        if (SREWorldBlackoutComponent.KEY.get(player.level()).isBlackoutActive() && seen.add("blackout")) say("blackout");
        if (StormClient.inStorm() && seen.add("storm")) say("storm");
        if (!seen.contains("gun_pickup") && (CharaItems.gun(player.getMainHandItem())
                || player.tickCount % 5 == 0 && player.getInventory().hasAnyMatching(CharaItems::gun))) {
            seen.add("gun_pickup");
            say("gun_pickup");
        }
        if (rest == null || rest.distanceToSqr(player.position()) > .16) {
            rest = player.position();
            stillTicks = 0;
        } else if (++stillTicks >= 500 && Util.getMillis() >= ready.getOrDefault("afk", 0L)) {
            say(CharaHud.isHuman() && player.getMainHandItem().is(CharaItems.KNIFE) ? "idle" : "afk");
            stillTicks = 0;
        }
    }

    private static void begin(Line line) {
        current = line;
        start = Util.getMillis();
        typed = 0;
        if (line == null) return;
        anchor = urgent(line.key) ? 1 : (anchor + 1 + ThreadLocalRandom.current().nextInt(5)) % 6;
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
        observe(client);
        if (client.screen == null && farewell != null) {
            begin(pick(farewell));
            farewell = null;
        } else if (review != null && client.screen == null && current == null
                && SREGameWorldComponent.KEY.get(client.player.level()).getGameStatus() == SREGameWorldComponent.GameStatus.INACTIVE) {
            begin(review);
            review = null;
        }
        if (current != null && Util.getMillis() - start >= duration()) begin(queue.poll());
    }

    private static int duration() {
        int len = CharaFont.plain(current.message).length();
        if (current.key.equals("draw")) return 6000;
        if (!queue.isEmpty() && queue.peek().key.equals(current.key)) return len * 33 + 950;
        return Math.max(4200, len * 33 + 1400);
    }

    private static CharaSprite face(String key) {
        return switch (key) {
            case "draw", "nemesis", "rival", "welcome",
                    "ui_rateup_up", "ui_rateup_view", "ui_roster_on", "ui_select_pick", "ui_gambler_pick" -> CHARA_HEAD;
            case "fall", "judgement_start", "farewell",
                    "ui_rateup_down", "ui_rateup_remove", "ui_rateup_off", "ui_roster_off",
                    "ui_select_cancel", "ui_select_locked", "ui_mail_burn" -> CHARA_WEIRD;
            case "ui_rateup_max", "ui_mail_keep" -> CHARA_LAUGH;
            default -> null;
        };
    }

    static float opening(long elapsed) {
        float phase = Math.clamp(elapsed / 140F, 0, 1);
        return 1 - .14F * (1 - phase) * (1 - phase);
    }

    static void render(GuiGraphics graphics) {
        renderAt(graphics, false);
    }

    private static void renderAt(GuiGraphics graphics, boolean overScreen) {
        if (current == null) return;
        var font = Minecraft.getInstance().font;
        int screenWidth = graphics.guiWidth(), screenHeight = graphics.guiHeight();
        var portrait = face(current.key);
        int inset = portrait == null ? 9 : 36;
        String plain = CharaFont.plain(current.message);
        var measured = CharaFont.text(plain);
        int width = Math.clamp(font.width(measured) + inset + 12, 144, overScreen ? 236 : 244);
        int textWidth = width - inset - 9;
        int height = Math.max(40, font.wordWrapHeight(measured, textWidth) + 16);
        int limit = overScreen ? Math.min(screenHeight / 3, screenHeight - 24) : Math.min(screenHeight / 2 - 16, screenHeight - 84);
        if (limit < 16 || screenWidth < 24) return;
        long elapsed = Util.getMillis() - start;
        float scale = Math.min(1F, Math.min((limit - 8F) / height, (screenWidth - 16F) / width));
        float wide = width * scale, high = height * scale;
        float left = overScreen ? screenWidth - wide - 10 : 8 + (screenWidth - 16 - wide) * (anchor % 3) / 2;
        float top = overScreen ? 8 : (anchor < 3 ? 8 : limit - high);
        int alpha = Math.clamp((int) ((duration() - elapsed) * .85F), 0, 255);
        if (alpha < 5) return;
        int count = (int) Math.min(plain.length(), elapsed / 33);
        SoundEvent sound = current.key.equals("miss") || current.key.equals("resolve") ? CharaSounds.TXT_JUDGE : portrait == null
                ? CharaSounds.TXT_NARRATOR : CharaSounds.TXT_CHARA;
        for (; typed < count; typed++) voice(plain.charAt(typed), sound);
        graphics.pose().pushPose();
        float zoom = opening(elapsed);
        graphics.pose().translate(left + wide * (1 - zoom) / 2, top + high * (1 - zoom) / 2, overScreen ? 900 : 600);
        graphics.pose().scale(scale * zoom, scale * zoom, 1);
        int white = alpha << 24 | 0xFFFFFF;
        graphics.fill(0, 0, width, height, white);
        graphics.fill(2, 2, width - 2, height - 2, alpha << 24);
        if (portrait != null) {
            com.mojang.blaze3d.systems.RenderSystem.enableBlend();
            graphics.setColor(1, 1, 1, alpha / 255F);
            portrait.draw(graphics, (int) (elapsed / 115 % portrait.frames), 19, height / 2F, 1F);
            graphics.setColor(1, 1, 1, 1);
        }
        graphics.drawWordWrap(font, CharaFont.rich(current.message, count), inset, 8, textWidth, white);
        graphics.pose().popPose();
    }
}
