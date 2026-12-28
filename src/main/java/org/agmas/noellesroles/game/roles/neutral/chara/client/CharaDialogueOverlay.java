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

public final class CharaDialogueOverlay {
    private record Line(String key, String message) {}
    private static final String[] PREVIEWS = {"idle", "crit", "whiff", "whiff_streak", "guard_whiff",
            "slash_whiff", "draw_abort", "spare_normal", "storm", "miss", "corpse",
            "blackout", "gun_pickup", "afk", "lobby_peace", "lobby_win", "hope3", "nobody"};
    private static final Set<String> TAUNTS = Set.of("whiff", "whiff_streak", "guard_whiff", "slash_whiff",
            "draw_abort", "star_hurry", "no_shadow", "corrupt");
    private static final Set<String> URGENT = Set.of("draw", "nobody", "wrist", "fall", "hurt_low", "passive",
            "genocide_timeout", "genocide_hurry", "genocide_last_judge_dead", "refuse_after", "handcuffed", "other_chaos",
            "checked_alert", "struggle_break", "bond_broken", "woken_self", "woken_ally", "woken_frisk",
            "protected", "calm", "spare_normal", "reach", "judgement_start", "genocide_counter", "hope2", "hope3", "nemesis", "rival", "resolve");
    private static final ArrayDeque<Line> queue = new ArrayDeque<>();
    private static final ArrayDeque<String> recent = new ArrayDeque<>();
    private static final Map<String, Long> ready = new HashMap<>();
    private static final Set<String> seen = new HashSet<>();
    private static Line current, review;
    private static int anchor = -1, typed, letters, preview, stillTicks;
    private static long start, lastVoice, nextAmbient, nextAttempt, nextUiReact;
    private static Vec3 rest;
    private static String farewell;
    private static String lastOutcome, reviewReply;
    private static boolean reviewClosed, reviewAnnounced;
    private static int reviewLeft, reviewTop, reviewWidth, reviewHeight, reviewOptionsTop, reviewTyped, reviewHover = -1;
    private static float reviewScale;
    private static long reviewStarted;

    static void resetRound() {
        current = review = null;
        queue.clear();
        ready.clear();
        seen.clear();
        nextAmbient = nextAttempt = stillTicks = 0;
        rest = null;
        lastOutcome = reviewReply = null;
        reviewClosed = false;
        reviewAnnounced = false;
        reviewScale = 0;
        reviewHover = -1;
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
            lastOutcome = switch (key) {
                case "lobby_win" -> "win";
                case "lobby_peace" -> "peace";
                case "lobby_judge_loss" -> "judge_loss";
                case "lobby_timeout" -> "timeout";
                default -> "loss";
            };
            reviewClosed = false;
        reviewAnnounced = false;
            reviewAnnounced = false;
            reviewReply = null;
            reviewScale = 0;
            reviewStarted = -1;
            reviewTyped = 0;
            review = CharaClientConfig.full() ? pick(key.equals("lobby_timeout") ? "genocide_timeout" : key) : null;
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
            case "whiff" -> 16;
            case "whiff_streak" -> 12;
            case "guard_whiff" -> 18;
            case "slash_whiff" -> 20;
            case "star_hurry" -> 6;
            case "draw_abort" -> 15;
            case "parry" -> 65;
            case "corpse" -> 80;
            case "afk" -> 95;
            default -> 0;
        };
        int chance = switch (group) {
            case "kill", "corpse" -> 40;
            case "crit" -> 55;
            case "whiff", "guard_whiff" -> 75;
            case "slash_whiff" -> 85;
            case "parry" -> 50;
            case "eat_topped" -> 25;
            default -> 100;
        };
        boolean taunt = TAUNTS.contains(key);
        if (taunt && (!CharaClientConfig.enabled() || current != null && current.key.equals(key)
                || queue.stream().anyMatch(line -> line.key.equals(key)))) return;
        boolean urgent = urgent(key);
        long now = Util.getMillis();
        if ((!urgent && !taunt && now < nextAmbient) || now < ready.getOrDefault(group, 0L)) return;
        if (!taunt && !CharaClientConfig.full() && (seconds > 0 || key.equals("eat_topped"))) return;
        if (ThreadLocalRandom.current().nextInt(100) >= chance) return;
        if (key.equals("fall") || key.equals("draw")) queue.clear();
        if (seconds > 0) ready.put(group, now + seconds * 1000L);
        if (!taunt && !group.equals("food_denied")) nextAmbient = now + 20_000;
        var line = pick(key, args);
        if (current != null && urgent(current.key) && (key.equals("hope2") || key.equals("hope3"))) queue.addFirst(line);
        else if (current == null || urgent && (!current.key.equals("draw") || key.equals("fall")
                || key.equals("genocide_timeout"))) begin(line);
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

    static void renderOverScreen(net.minecraft.client.gui.screens.Screen screen, GuiGraphics graphics, int mouseX, int mouseY) {
        if (current == null || !CharaClientConfig.enabled()) return;
        if (screen instanceof io.wifi.starrailexpress.client.gui.screen.ingame.LimitedInventoryScreen
                || screen instanceof CharaEraseChoiceScreen
                || screen instanceof org.agmas.noellesroles.client.screen.RoleIntroduceScreen) return;
        boolean above = screen instanceof io.wifi.starrailexpress.client.gui.screen.rateup.RoleRateUpEditScreen
                || screen instanceof io.wifi.starrailexpress.client.gui.screen.rateup.RoleRateUpViewScreen
                || screen instanceof io.wifi.starrailexpress.client.gui.screen.roster.RoleRosterEditScreen
                || screen instanceof io.wifi.starrailexpress.content.mail.MailboxScreen;
        renderAt(graphics, true, above, mouseX, mouseY);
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
        anchor = urgent(line.key) ? 0 : (anchor + 1) % 3;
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
        } else if (review != null && !reviewAnnounced && client.screen == null && current == null
                && !SREGameWorldComponent.KEY.get(client.player.level()).isRunning()) {
            reviewAnnounced = true;
            begin(review);
        }
        if (current != null && Util.getMillis() - start >= duration()) begin(queue.poll());
    }

    private static int duration() {
        int len = CharaFont.plain(current.message).length();
        if (current.key.equals("draw")) return 6000;
        if (!queue.isEmpty() && queue.peek().key.equals(current.key)) return len * 33 + 950;
        return Math.max(4200, len * 33 + 1400);
    }

    static float opening(long elapsed) {
        float phase = Math.clamp(elapsed / 140F, 0, 1);
        return 1 - .14F * (1 - phase) * (1 - phase);
    }

    static void render(GuiGraphics graphics) {
        renderAt(graphics, false, false, 0, 0);
    }

    static void inventory(GuiGraphics graphics, int mouseX, int mouseY) {
        renderAt(graphics, true, true, mouseX, mouseY);
    }

    private static boolean canReview() {
        var player = Minecraft.getInstance().player;
        return player != null && CharaClientConfig.full() && lastOutcome != null && !reviewClosed
                && !SREGameWorldComponent.KEY.get(player.level()).isRunning();
    }

    public static void renderLobbyReview(GuiGraphics graphics, int panelRight, int panelTop, int panelBottom,
                                         int mouseX, int mouseY) {
        reviewScale = 0;
        if (!canReview() || review == null || panelBottom - panelTop < 40 || panelRight < 24) return;
        if (reviewStarted < 0) reviewStarted = Util.getMillis();
        long elapsed = Util.getMillis() - reviewStarted;
        String speech = reviewReply == null ? review.message : CharaClientArchive.text(reviewReply).getString();
        String plain = CharaFont.plain(speech);
        if (reviewReply != null && elapsed >= plain.length() * 33L + 4500) {
            reviewClosed = true;
            return;
        }
        var font = Minecraft.getInstance().font;
        int logical = Math.clamp(graphics.guiWidth() / 3, 178, 210);
        int textWidth = logical - 18;
        reviewOptionsTop = 20 + font.wordWrapHeight(CharaFont.text(plain), textWidth) + 8;
        int logicalHeight = reviewOptionsTop + (reviewReply == null ? 28 : 0) + 8;
        int areaLeft = panelRight + 8, areaTop = Math.max(8, panelTop);
        int areaRight = graphics.guiWidth() - 8, areaBottom = Math.min(graphics.guiHeight() - 8, panelBottom);
        float rightScale = Math.min((areaRight - areaLeft) / (float) logical,
                (areaBottom - areaTop) / (float) logicalHeight);
        if (rightScale < .65F) {
            int above = panelTop - 16, below = graphics.guiHeight() - panelBottom - 16;
            areaLeft = 8;
            areaTop = above >= below ? 8 : panelBottom + 8;
            areaBottom = above >= below ? panelTop - 8 : graphics.guiHeight() - 8;
        }
        reviewScale = Math.min(1F, Math.min((areaRight - areaLeft) / (float) logical,
                (areaBottom - areaTop) / (float) logicalHeight));
        if (reviewScale <= 0) return;
        reviewWidth = Math.round(logical * reviewScale);
        reviewHeight = Math.round(logicalHeight * reviewScale);
        reviewLeft = areaRight - reviewWidth;
        reviewTop = areaBottom - reviewHeight;
        int hot = reviewHit(mouseX, mouseY);
        if (hot >= 0 && hot != reviewHover) CharaClientArchive.sound(CharaSounds.UI_HOVER);
        reviewHover = hot;
        int count = (int) Math.min(plain.length(), elapsed / 33);
        for (; reviewTyped < count; reviewTyped++) voice(plain.charAt(reviewTyped), CharaSounds.TXT_CHARA);
        graphics.pose().pushPose();
        graphics.pose().translate(reviewLeft, reviewTop, 950);
        graphics.pose().scale(reviewScale, reviewScale, 1);
        box(graphics, 0, 0, logical, logicalHeight);
        graphics.drawString(font, "[×]", logical - 20, 5, -1, false);
        graphics.drawWordWrap(font, CharaFont.rich(speech, count), 9, 19, textWidth, -1);
        if (reviewReply == null) for (int index = 0; index < 2; index++) {
            int y = reviewOptionsTop + index * 14;
            if (hot == index) HEART.draw(graphics, 0, 13, y + 4, .5F);
            CharaFont.fit(graphics, CharaClientArchive.text("review." + lastOutcome + ".ask" + index).getString(),
                    24, y, logical - 32, hot == index ? 0xFFFFFF00 : 0xFFFFA82E, false);
        }
        graphics.pose().popPose();
    }

    private static int reviewHit(double mouseX, double mouseY) {
        if (reviewScale <= 0 || reviewReply != null || mouseX < reviewLeft || mouseX >= reviewLeft + reviewWidth) return -1;
        double row = (mouseY - reviewTop) / reviewScale - reviewOptionsTop;
        return row >= 0 && row < 28 ? (int) (row / 14) : -1;
    }

    public static boolean clickLobbyReview(double mouseX, double mouseY, int button) {
        if (!canReview() || reviewScale <= 0 || mouseX < reviewLeft || mouseX >= reviewLeft + reviewWidth
                || mouseY < reviewTop || mouseY >= reviewTop + reviewHeight) return false;
        if (button == 0) {
            if (mouseX >= reviewLeft + reviewWidth - 24 * reviewScale && mouseY < reviewTop + 17 * reviewScale) {
                reviewClosed = true;
                reviewScale = 0;
                CharaClientArchive.sound(CharaSounds.UI_SELECT);
                return true;
            }
            int index = reviewHit(mouseX, mouseY);
            if (index >= 0) {
                reviewReply = "review." + lastOutcome + ".reply" + index;
                reviewStarted = Util.getMillis();
                reviewTyped = 0;
                CharaClientArchive.sound(CharaSounds.UI_SELECT);
            }
        }
        return true;
    }

    private static float opacity = 1;
    private static long lastFrame;

    private static void renderAt(GuiGraphics graphics, boolean overScreen, boolean above, int mouseX, int mouseY) {
        if (current == null) return;
        var font = Minecraft.getInstance().font;
        int screenWidth = graphics.guiWidth(), screenHeight = graphics.guiHeight();
        int inset = 9;
        String plain = CharaFont.plain(current.message);
        var measured = CharaFont.text(plain);
        int width = Math.clamp(font.width(measured) + inset + 12, 144, overScreen ? 236 : 244);
        int textWidth = width - inset - 9;
        int height = Math.max(40, font.wordWrapHeight(measured, textWidth) + 16);
        long now = Util.getMillis(), elapsed = now - start;
        float left, top, scale;
        if (overScreen) {
            scale = Math.min(1F, Math.min((screenHeight / 3F - 8) / height, (screenWidth - 16F) / width));
            left = (screenWidth - width * scale) / 2;
            top = above ? 8 : screenHeight - height * scale - 8;
        } else {
            int upper = Math.max(36, Math.max(io.wifi.starrailexpress.client.StatusBarHUD.getInstance().getOccupiedBottomEdge(),
                    CharaEffects.topOccupiedBottom()) + 10);
            var player = Minecraft.getInstance().player;
            boolean map = player != null && org.agmas.noellesroles.client.map.AreaMapManager.isHoldingMap(player);
            int bottom = screenHeight / 2 - (map ? 58 : 18);
            boolean onLeft = anchor == 2 && !map && bottom >= 120;
            if (map && bottom - upper < 28) {
                onLeft = true;
                bottom = screenHeight / 2 - 10;
                width = Math.min(width, screenWidth - 132);
                if (width <= inset + 12) return;
                textWidth = width - inset - 9;
                height = Math.max(40, font.wordWrapHeight(measured, textWidth) + 16);
            }
            if (onLeft) upper = Math.max(80, upper);
            scale = Math.min(1F, Math.min((bottom - upper) / (float) height, (screenWidth - 20F) / width));
            left = onLeft ? 10 : screenWidth - width * scale - 10;
            top = anchor == 0 ? upper : bottom - height * scale;
        }
        if (scale <= 0) return;
        float wide = width * scale, high = height * scale;
        boolean hovered = overScreen && mouseX >= left - 6 && mouseX <= left + wide + 6
                && mouseY >= top - 6 && mouseY <= top + high + 6;
        float target = hovered ? .22F : 1F;
        opacity += (target - opacity) * (1F - (float) Math.exp((lastFrame - now) / 55.0));
        lastFrame = now;
        int alpha = Math.round(opacity * Math.clamp((duration() - elapsed) * .85F, 0, 255));
        if (alpha < 5) return;
        int count = (int) Math.min(plain.length(), elapsed / 33);
        SoundEvent sound = switch (current.key) {
            case "miss", "resolve" -> CharaSounds.TXT_JUDGE;
            case "nemesis", "rival", "fall", "judgement_start", "genocide_counter", "genocide_locked_chara" -> CharaSounds.TXT_CHARA;
            default -> current.key.startsWith("ui_") ? CharaSounds.TXT_CHARA : CharaSounds.TXT_NARRATOR;
        };
        for (; typed < count; typed++) voice(plain.charAt(typed), sound);
        graphics.pose().pushPose();
        float zoom = opening(elapsed);
        graphics.pose().translate(left + wide * (1 - zoom) / 2, top + high * (1 - zoom) / 2, overScreen ? 900 : 600);
        graphics.pose().scale(scale * zoom, scale * zoom, 1);
        int white = alpha << 24 | 0xFFFFFF;
        graphics.renderOutline(0, 0, width, height, white);
        graphics.renderOutline(1, 1, width - 2, height - 2, white);
        graphics.fill(2, 2, width - 2, height - 2, alpha << 24);
        graphics.drawWordWrap(font, CharaFont.rich(current.message, count), inset, 8, textWidth, white);
        graphics.pose().popPose();
    }
}
