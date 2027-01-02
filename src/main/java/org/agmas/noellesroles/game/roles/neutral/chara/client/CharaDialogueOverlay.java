package org.agmas.noellesroles.game.roles.neutral.chara.client;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREWorldBlackoutComponent;
import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedInventoryScreen;
import io.wifi.starrailexpress.client.gui.settlement.RoundSettlementScreen;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.ProgressScreen;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.client.StormClient;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaItems;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaSounds;
import org.lwjgl.glfw.GLFW;

public final class CharaDialogueOverlay {
    private record Line(String key, String message) {}
    record Option(String labelKey, String replyKey, int attitudeDelta, String action) {}
    static final class Bubble {
        String key, message;
        List<Option> options = List.of();
        long startedMs;
        int typed;
        boolean slowMockery, isReply, allowInteractive, passiveCorner;
        int dodgeRemaining;
        long redFlashUntilMs;
        boolean cornerCommented, creptBack;
        long placedCornerAtMs;
        boolean positioned;
        float curX, curY, targetX, targetY;
        int renderW, renderH, optionsTop, closeX, closeY;
        int logicalW, logicalH;
        float renderScale = 1F;
        int hoveredOption = -1;
        boolean dragging;
        double dragGrabX, dragGrabY, dragStartMouseX, dragStartMouseY;
        boolean movedDuringDrag, refugeeIntro;
        Bubble(Line line) {
            key = line.key;
            message = line.message;
            startedMs = Util.getMillis();
            refugeeIntro = key != null && key.startsWith("meta.refugee_intro");
        }
    }
    private static final Set<String> TAUNTS = Set.of("whiff", "whiff_streak", "guard_whiff", "slash_whiff", "riposte_miss",
            "erase_toggle_fidget", "erase_toggle_cd", "erase_single_whiff",
            "draw_abort", "memory.abort_twice", "memory.abort_more", "star_hurry", "no_shadow", "corrupt");
    private static final Set<String> HIGHLIGHTS = Set.of("lv13_dread", "deflect", "parry_streak", "riposte_kill",
            "exp_early_steady", "exp_surge", "exp_jump", "exp_absorb_surge",
            "absorb_cap", "milestone_lv7", "milestone_lv13", "milestone_almost", "refuse_attacker", "erase_graze",
            "erase_graze_single", "erase_double_kill",
            "last_judge_self", "last_judge_chara", "ward_saved", "load_frisk", "pacified_win");
    private static final Set<String> URGENT = Set.of("draw", "nobody", "wrist", "fall", "hurt_low", "passive",
            "gcheck_target", "gcheck_bounty", "break_hit_weapon", "break_hit_empty", "break_target_weapon",
            "break_target_empty", "bell_triggered", "erase_single_kill", "erase_double_kill", "erase_kill", "erase_combo_kill", "erase_shield_break",
            "buy_chocolate", "chocolate_full", "shop_no_chocolate",
            "genocide_timeout", "genocide_hurry", "genocide_last_judge_dead", "refuse_after", "other_chaos",
            "checked_alert", "struggle_break", "bond_broken", "woken_self", "woken_ally", "woken_frisk", "protected",
            "calm", "spare_normal", "reach", "judgement_start", "genocide_counter", "hope2", "hope3", "nemesis", "rival", "nemesis_veteran", "rival_veteran", "resolve");
    private static final String[] PREVIEWS = {"idle", "crit", "whiff", "whiff_streak", "guard_whiff", "slash_whiff",
            "draw_abort", "spare_normal", "storm", "miss", "corpse", "blackout", "gun_pickup", "afk", "lobby_peace", "lobby_win", "hope3", "nobody"};
    private static final ArrayDeque<Line> queue = new ArrayDeque<>();
    private static final ArrayDeque<String> recent = new ArrayDeque<>();
    private static final Map<String, Long> ready = new HashMap<>();
    private static final Set<String> seen = new HashSet<>();
    private static final Set<String> seenInspects = new HashSet<>();
    private static long nextInspect;
    private static Bubble current;
    private static Screen owner;
    private static final long HEART_DURATION_MS = 25_000;
    private static Screen openScreen;
    private static long heartUntil, nextSoullessHeart;
    private static int remainingHeartScreens;
    private static boolean heartOnScreen;
    private static int anchor, letters, preview, stillTicks;
    private static long lastVoice, nextAmbient, nextAttempt, nextUiReact;
    private static Vec3 rest;
    private static String pendingPostMatchOutcome, pendingMissingName, pendingCommandKey;
    private static Object[] pendingCommandArgs = new Object[0];
    private static long pendingCommandAt;
    private static boolean pendingMissingConfront, pendingRageQuit, wasRunning;
    private static String pendingFileKey = "missing";
    private static final Map<String, Long> metaReady = new HashMap<>();

    static void resetRound() {
        clearWatchingHeart();
        current = null;
        owner = null;
        queue.clear();
        ready.clear();
        seen.clear();
        seenInspects.clear();
        nextInspect = 0;
        pendingPostMatchOutcome = null;
        pendingCommandKey = null;
        pendingCommandArgs = new Object[0];
        pendingCommandAt = 0;
        nextAmbient = nextAttempt = stillTicks = 0;
        rest = null;
        CharaGestureSensor.resetRound();
        CharaScreenSensor.resetRound();
    }
    static void clear() { resetRound(); CharaScreenSensor.clear(); recent.clear(); pendingMissingConfront = false; pendingMissingName = null; pendingRageQuit = false; pendingFileKey = "missing"; metaReady.clear(); wasRunning = false; }
    private static Line pick(String key, Object... args) {
        var candidates = new ArrayList<String>();
        for (int i = 0; I18n.exists("message.noellesroles.chara." + key + "." + i); i++) candidates.add(key + "." + i);
        String chosen = key;
        if (!candidates.isEmpty()) {
            for (String previous : recent) if (candidates.size() > 1) candidates.remove(previous);
            chosen = candidates.get(ThreadLocalRandom.current().nextInt(candidates.size()));
        }
        recent.addFirst(chosen);
        if (recent.size() > 20) recent.removeLast();
        return new Line(key, CharaClientArchive.text(chosen, args).getString());
    }
    private static int alertPriority(String key) {
        return switch (key) {
            case "killer_danger_close" -> 3;
            case "killer_hit_survived", "killer_parried" -> 2;
            case "killer_sense_near", "killer_instinct_chill", "killer_ally_warn" -> 1;
            default -> 0;
        };
    }

    private static boolean urgent(String key) {
        return alertPriority(key) > 0 || key.startsWith("genocide_rewind_") || HIGHLIGHTS.contains(key) || key.startsWith("cross.") || key.startsWith("chaos.") || key.startsWith("memory.") || key.startsWith("hijack_") || key.startsWith("refugee_omen_") || key.startsWith("refugee_self.") || key.equals("lobby_chara_refugee_win") || URGENT.contains(key) || key.startsWith("saved_") || key.startsWith("check.") || key.startsWith("gcheck.")
                || key.startsWith("eat_") && !key.equals("eat_topped");
    }
    private static boolean begin(Line line) {
        // 所有对白入口都保护尚未播完的预警，避免联动、检视和交互对白绕过优先级。
        if (line != null && current != null && alertPriority(current.key) > 0
                && alertPriority(line.key) == 0 && Util.getMillis() - current.startedMs < duration()) {
            if (queue.size() >= 8) queue.removeLast();
            queue.addLast(line);
            return false;
        }
        current = line == null ? null : new Bubble(line);
        if (line == null) return true;
        anchor = urgent(line.key) ? 0 : (anchor + 1) % 3;
        var player = Minecraft.getInstance().player;
        if (CharaHud.inRound() || player != null && !SREGameWorldComponent.KEY.get(player.level()).isRunning())
            CharaGestureSensor.onCharaSpoke(line.key, TAUNTS.contains(line.key));
        return true;
    }
    static boolean hasLine(String key) {
        return CharaClientArchive.variantCount(key) > 0
                || net.minecraft.client.resources.language.I18n.exists("message.noellesroles.chara." + key);
    }
    static void receive(CompoundTag tag) {
        String key = tag.getString("dialogue");
        if (key.startsWith("memory.") && !hasLine(key)) {
            if (key.equals("memory.gaze")) key = "checked_alert";
            else if (key.startsWith("memory.abort_")) key = "draw_abort";
            else return;
        }
        int priority = alertPriority(key);
        if (priority > 0) {
            // 位置预警过时就失去意义，直接抢占普通对白。
            if (!CharaClientConfig.enabled()) {
                var player = Minecraft.getInstance().player;
                if (player != null && !CharaHud.inRound() && !key.equals("killer_instinct_chill"))
                    player.displayClientMessage(CharaFont.rich(pick(key).message(), -1), true);
            } else if (!CharaMetaMemory.inCalm()) {
                if (current == null || priority >= alertPriority(current.key)) {
                    begin(pick(key));
                } else if (priority == 2 || key.equals("killer_ally_warn")) {
                    // 扛刀、弹反和全局一次的队友传闻是已发生的事件，极危结束后仍有意义。
                    if (queue.size() >= 8) queue.removeLast();
                    queue.addFirst(pick(key));
                }
            }
            return;
        }
        if (!CharaClientConfig.enabled() && !key.startsWith("cross.")) return;
        Object[] args = new Object[Math.clamp(tag.getInt("argc"), 0, 32)];
        for (int index = 0; index < args.length; index++) args[index] = tag.getString("arg" + index);
        if (key.startsWith("cross.") && (!CharaClientConfig.enabled() || CharaMetaMemory.inCalm())) {
            var player = Minecraft.getInstance().player;
            if (player != null && switch (key) {
                case "cross.conspirator_lv1", "cross.conspirator_lv19", "cross.conspirator_repeat",
                        "cross.conspirator_reverse", "cross.conspirator_reverse_chara", "cross.conspirator_break",
                        "cross.conspirator_break_chara", "cross.conspirator_backlash_hit",
                        "cross.conspirator_backlash_chara", "cross.amon_seed_warn", "cross.amon_lv19_full",
                        "cross.manipulator_lv19_block", "cross.manipulator_lv19_chara", "cross.thief_knife_cut",
                        "cross.thief_chocolate", "cross.thief_chocolate_thief", "cross.corpse_copy_frisk",
                        "cross.corpse_copy_chara", "cross.cowboy_lv19_other", "cross.cowboy_lv19_repeat",
                        "cross.cowboy_justice_hit_other", "cross.cowboy_justice_miss_other",
                        "cross.cowboy_frisk_refuse_other", "cross.cowboy_survive_other" -> true;
                default -> key.startsWith("cross.wanghun_") && key.endsWith("_other");
            }) player.displayClientMessage(Component.literal(CharaFont.plain(pick(key, args).message)), true);
            return;
        }
        if (key.equals("preview")) {
            if (!CharaMetaMemory.inCalm() && CharaMetaMemory.recordCollectAttempt()) {
                begin(pick("meta.collect_all"));
                return;
            }
            begin(pick(PREVIEWS[preview++ % PREVIEWS.length]));
            return;
        }
        if (key.startsWith("eat_") && args.length > 0 && Minecraft.getInstance().level != null) {
            try {
                var item = Component.Serializer.fromJson(tag.getString("arg0"), Minecraft.getInstance().level.registryAccess());
                if (item != null) args[0] = item;
            } catch (RuntimeException ignored) { }
        }
        if (key.equals("missing") || key.equals("file_emptied") || key.equals("file_edited")) {
            if (key.equals("missing")) CharaMetaMemory.onFileMissing();
            else CharaMetaMemory.onFileTamper(key);
            pendingFileKey = key;
            var screen = Minecraft.getInstance().screen;
            String name = args.length > 0 ? String.valueOf(args[0])
                    : Minecraft.getInstance().player != null ? Minecraft.getInstance().player.getScoreboardName() : "";
            pendingMissingName = name;
            pendingMissingConfront = !canOpenCommandDialogue(screen);
            if (!pendingMissingConfront) open(fileOpenKey(pendingFileKey), "meta." + pendingFileKey, 0, name);
            else if (!CharaMetaMemory.inCalm()) begin(pick(key, name));
        } else if (key.equals("lobby_chara_refugee_win")) {
            CharaMetaMemory.armCarryover("chara_refugee", "lobby");
            if (!CharaMetaMemory.inCalm()) { queue.clear(); begin(pick(key)); }
        } else if (key.startsWith("lobby_hijack_")) {
            String outcome = key.equals("lobby_hijack_win") ? "erase" : key.equals("lobby_hijack_timeout") ? "timeout" : "repel";
            CharaMetaMemory.onHijackOutcome(outcome);
            if (outcome.equals("erase") && Minecraft.getInstance().screen instanceof CharaEraseChoiceScreen)
                pendingEnding = key;
            else if (!CharaMetaMemory.inCalm()) { queue.clear(); begin(pick(key)); }
        } else if (key.startsWith("lobby_")) {
            pendingPostMatchOutcome = switch (key) {
                case "lobby_first_save", "lobby_refused_erase", "lobby_win", "lobby_betrayal", "lobby_flawless_blade" -> "win";
                case "lobby_peace", "lobby_hesitant_saint" -> "peace";
                case "lobby_judge_loss" -> "judge_loss";
                case "lobby_timeout" -> "timeout";
                default -> "loss";
            };
            if ("win".equals(pendingPostMatchOutcome) && Minecraft.getInstance().screen instanceof CharaEraseChoiceScreen choice) {
                if (choice.hijacked()) CharaMetaMemory.onHijackOutcome("erase");
                pendingEnding = key;
            } else if (!CharaMetaMemory.inCalm()) { queue.clear(); begin(pick(key.equals("lobby_timeout") ? "genocide_timeout" : key)); }
        } else if (key.startsWith("meta.cmd_")) {
            receiveCommandMeta(key, args);
        } else if (key.startsWith("ui_")) react(key, args);
        else say(key, args);
    }
    private static boolean canOpenCommandDialogue(Screen s) {
        return s != null && !excluded(s) && !(s instanceof ChatScreen || s instanceof RoundSettlementScreen
                || s instanceof LevelLoadingScreen || s instanceof ReceivingLevelScreen || s instanceof ProgressScreen
                || s instanceof ConnectScreen || s instanceof DisconnectedScreen || s instanceof DeathScreen);
    }
    private static String fileOpenKey(String key) {
        return "missing".equals(key) ? "missing" : "meta." + key;
    }
    private static String commandOpenKey(String key) {
        if ((key.equals("meta.cmd_force_self") || key.equals("meta.cmd_change_in") || key.equals("meta.cmd_hijack_self")) && CharaClientArchive.isSoulless()) {
            return key + ".open_soulless";
        }
        return key + ".open";
    }
    private static void receiveCommandMeta(String key, Object[] args) {
        if (CharaMetaMemory.inCalm()) return;
        if (key.equals("meta.cmd_force_start")) {
            queue.clear();
            begin(pick(CharaClientArchive.isSoulless() ? "meta.cmd_force_start_soulless" : key, args));
            return;
        }
        boolean strip = key.equals("meta.cmd_force_cancel") || key.equals("meta.cmd_change_out");
        if (strip) {
            CharaMetaMemory.onCommandStrip();
            CharaClientArchive.sound(CharaClientConfig.full() ? CharaSounds.GLITCH_NOISE : CharaSounds.ENCOUNTER);
        } else {
            CharaMetaMemory.onCommandSummon();
            CharaClientArchive.sound(CharaSounds.ENCOUNTER);
        }
        Screen screen = Minecraft.getInstance().screen;
        if (canOpenCommandDialogue(screen) && (Minecraft.getInstance().level == null || !SREGameWorldComponent.KEY.get(Minecraft.getInstance().level).isRunning())) {
            pendingCommandKey = null;
            pendingCommandArgs = new Object[0];
            pendingCommandAt = 0;
            open(commandOpenKey(key), key, 1, args);
        } else {
            pendingCommandKey = key;
            pendingCommandArgs = args;
            pendingCommandAt = Util.getMillis();
            queue.clear();
            begin(pick(key + ".hud", args));
        }
    }
    static void sayInspect(String key) {
        long now = Util.getMillis();
        if (!CharaClientConfig.full() || CharaMetaMemory.inCalm() || now < nextInspect) return;
        if (!seenInspects.add(key) && ThreadLocalRandom.current().nextInt(100) >= 40) return;
        nextInspect = now + 35_000;
        begin(pick(key));
    }

    static void eraseFidget(boolean cooling) {
        say(cooling ? "erase_toggle_cd" : "erase_toggle_fidget");
    }

    private static void say(String key, Object... args) {
        if (!CharaClientConfig.enabled() || CharaMetaMemory.inCalm()) return;
        String group = switch (key) {
            case "eat_cooldown", "eat_limit", "chocolate_full" -> "food_denied";
            case "idle" -> "afk";
            case "erase_single_whiff" -> "slash_whiff";
            case "erase_graze_single" -> "erase_graze";
            default -> key.startsWith("kill_") ? "kill" : key;
        };
        int seconds = switch (group) {
            case "deflect", "riposte_kill", "exp_jump" -> 20;
            case "parry_streak", "exp_surge", "exp_absorb_surge" -> 25;
            case "riposte_miss", "exp_rise" -> 35;
            case "absorb_done" -> 40;
            case "erase_graze" -> 30;
            case "erase_toggle_fidget" -> 75;
            case "erase_toggle_cd" -> 65;
            case "riposte_hit", "chara_killer_fled" -> 45; case "perfect_streak" -> 60;
            case "shockwave_kill" -> 55; case "genocide_frenzy" -> 40;
            case "food_denied" -> 3; case "kill" -> 55; case "crit" -> 75; case "whiff" -> 16;
            case "whiff_streak" -> 12; case "guard_whiff" -> 18; case "slash_whiff" -> 20;
            case "star_hurry" -> 6; case "draw_abort" -> 15; case "parry" -> 35; case "corpse" -> 80; case "afk" -> 95;
            default -> 0;
        };
        int chance = switch (group) {
            case "riposte_hit", "riposte_miss", "shockwave_kill" -> 65;
            case "absorb_done" -> 40;
            case "perfect_streak" -> 70; case "genocide_frenzy" -> 50;
            case "kill", "corpse" -> 40; case "crit" -> 55; case "whiff", "guard_whiff" -> 75;
            case "slash_whiff" -> 85; case "parry" -> 60; case "eat_topped" -> 25; default -> 100;
        };
        boolean taunt = TAUNTS.contains(key), urgent = urgent(key);
        long now = Util.getMillis();
        if (current != null && current.allowInteractive && !urgent) return;
        if (taunt && (current != null && current.key.equals(key) || queue.stream().anyMatch(line -> line.key.equals(key)))) return;
        if ((!urgent && !taunt && now < nextAmbient) || now < ready.getOrDefault(group, 0L)) return;
        if (!taunt && !HIGHLIGHTS.contains(key) && !CharaClientConfig.full() && (seconds > 0 || key.equals("eat_topped"))) return;
        if (ThreadLocalRandom.current().nextInt(100) >= chance) return;
        if (key.equals("fall") || key.equals("draw")) queue.clear();
        if (seconds > 0) ready.put(group, now + seconds * 1000L);
        if (!taunt && !group.equals("food_denied")) nextAmbient = now + 20_000;
        var line = pick(key, args);
        // 同一击可同时堕落、跨级和接近审判，按触发顺序展示。
        boolean followUp = current != null && HIGHLIGHTS.contains(key)
                && (current.key.equals("fall") || alertPriority(current.key) > 0 || HIGHLIGHTS.contains(current.key));
        if (current != null && (current.key.equals("bell_triggered") && key.equals("nobody")
                || current.key.equals("fall") && key.equals("memory.after_save")
                || current.key.equals("lobby_peace") && key.equals("memory.peace"))) queue.addFirst(line);
        else if (current == null || key.startsWith("cross.") || urgent && !followUp
                && (!current.key.equals("draw") || key.equals("fall")
                || key.equals("genocide_timeout") || key.startsWith("genocide_rewind_"))) begin(line);
        else { if (queue.size() >= 8) queue.removeLast(); queue.add(line); }
    }
    public static boolean hasVisibleBubble() {
        return CharaClientConfig.enabled() && !CharaMetaMemory.inCalm() && current != null;
    }

    public static void sayPassiveCorner(String key, long cooldownMs) {
        long now = Util.getMillis();
        if (!CharaClientConfig.full() || CharaMetaMemory.inCalm()
                || now < metaReady.getOrDefault(key, 0L)
                || current != null && current.allowInteractive && !current.isReply) return;
        metaReady.put(key, now + cooldownMs);
        if (!begin(pick(key))) return;
        current.allowInteractive = false;
        current.passiveCorner = true;
        current.isReply = true;
        owner = null;
    }

    public static void reactMeta(String key, long cooldownMs) {
        long now = Util.getMillis();
        if (!CharaClientConfig.enabled() || CharaMetaMemory.inCalm()
                || now < metaReady.getOrDefault(key, 0L) || current != null && current.allowInteractive) return;
        metaReady.put(key, now + cooldownMs);
        Line line = pick(key);
        if (current == null) begin(line);
        else if (queue.size() < 8) queue.add(line);
    }

    public static void onJoinCheckPendingMeta() {
        String kind = CharaMetaMemory.consumeAbandonedFinale();
        if (kind.isEmpty() || !CharaClientConfig.enabled() || CharaMetaMemory.inCalm()) return;
        pendingRageQuit = true;
        if (canOpenCommandDialogue(Minecraft.getInstance().screen)) {
            open("meta.rage_quit", "meta.rage_quit", 0);
            pendingRageQuit = false;
        } else reactMeta("meta.rage_quit", 60_000L);
    }

    static void react(String key, Object... args) {
        if (!CharaClientConfig.enabled() || CharaMetaMemory.inCalm() || !key.startsWith("cross.") && Util.getMillis() < nextUiReact) return;
        nextUiReact = Util.getMillis() + 700;
        begin(pick(key, args));
    }
    static void sayGesture(String key, Object... args) {
        if (!CharaClientConfig.enabled() || CharaMetaMemory.inCalm()
                || recent.stream().anyMatch(previous -> previous.equals(key) || previous.startsWith(key + "."))) return;
        begin(pick(key, args));
    }
    static void attempt(boolean mercy, int count) {
        if (!CharaClientConfig.full() || CharaMetaMemory.inCalm() || Util.getMillis() < nextAttempt) return;
        nextAttempt = Util.getMillis() + 1200;
        begin(pick(count >= 3 ? (mercy ? "gesture.stubborn_mercy" : "gesture.stubborn_drop")
                : (mercy ? "mercy_spam" : "drop_roast"), count));
    }
    static void notebook() {
        if (CharaHud.inRound() && CharaClientConfig.full() && seen.add("notebook")) say(CharaHud.isHuman() ? "notes_frisk" : "notes_chara");
    }
    static void intensityChanged() { queue.clear(); current = null; }
    public static void onForcedCompetitive() { intensityChanged(); }
    public static void onReturnedToFull() {
        queue.clear();
        if (!CharaMetaMemory.inCalm()) {
            if (!begin(pick(CharaMetaMemory.muteAttempts() >= 2 ? "meta.mute.return_repeat" : "meta.mute.return"))) return;
            makeInteractive();
            current.isReply = true;
        }
    }
    private static void makeInteractive() {
        Screen screen = Minecraft.getInstance().screen;
        current.allowInteractive = screen != null && !excluded(screen);
        if (current.options.isEmpty()) current.isReply = true;
        owner = current.allowInteractive ? screen : null;
    }
    private static List<Option> choices(String prefix) {
        return List.of(new Option(prefix + ".ask0", prefix + ".reply0", -1, ""),
                new Option(prefix + ".ask1", prefix + ".reply1", 2, ""));
    }
    private static boolean open(String key, String prefix, int dodges, Object... args) {
        if (!CharaClientConfig.enabled() || CharaMetaMemory.inCalm() || !begin(pick(key, args))) return false;
        makeInteractive();
        current.options = choices(prefix);
        current.isReply = false;
        current.dodgeRemaining = CharaClientConfig.full() ? Math.clamp(dodges, 0, 2) : 0;
        return true;
    }
    public static void openMuteIntercept() {
        if (!open(CharaClientArchive.isSoulless() ? "meta.mute.open_soulless" : "meta.mute.open", "meta.mute", CharaClientArchive.isSoulless() ? 1 : 0)) return;
        if (current != null && CharaClientConfig.full()) current.options = List.of(
                new Option("meta.mute.ask0", "meta.mute.reply0", -4, "force_comp"),
                new Option("meta.mute.ask1", "meta.mute.reply1", 0, "force_soft"),
                new Option("meta.mute.ask2", "meta.mute.reply2", 2, "keep_full"));
    }
    public static void openRefugeeIntro(boolean used) {
        if (!CharaClientConfig.full()) return;
        if (!open(used ? "meta.refugee_intro.open_used" : "meta.refugee_intro.open", "meta.refugee_intro", 1)) return;
        if (current != null) current.refugeeIntro = true;
    }
    public static void closeRefugeeIntro() {
        if (current != null && current.refugeeIntro) {
            current = null;
            owner = null;
        }
    }
    public static void openRosterBan() { open("meta.roster_ban.open", "meta.roster_ban", 1); }
    public static void openRateUpTease() { open("meta.rateup_tease.open", "meta.rateup_tease", 1); }
    private static boolean excluded(Screen s) {
        return s instanceof CharaEraseChoiceScreen || s instanceof org.agmas.noellesroles.client.screen.RoleIntroduceScreen && (current == null || !current.refugeeIntro)
                || s instanceof io.wifi.starrailexpress.content.mail.MailboxScreen && CharaMailDialogue.isAnyOpen()
                || s instanceof LimitedInventoryScreen && Minecraft.getInstance().level != null
                && SREGameWorldComponent.KEY.get(Minecraft.getInstance().level).isRunning();
    }
    static String screenTag(Screen s) {
        return switch (s.getClass().getSimpleName()) {
            case "ClientOptionsScreen" -> "options";
            case "RoleRosterEditScreen", "RoleRosterViewScreen" -> "roster";
            case "RoleRateUpEditScreen", "RoleRateUpViewScreen" -> "rateup";
            case "RoleIntroduceScreen" -> "intro"; case "MailboxScreen" -> "mail";
            case "CustomRoleSelectScreen" -> "select"; case "MenuHubScreen" -> "menu";
            case "LimitedInventoryScreen" -> "lobby_inv"; case "MapVoteScreen" -> "map_vote"; default -> "other";
        };
    }
    static void onScreenOpened(Screen s) {
        boolean newScreen = openScreen != s;
        openScreen = s;
        if (!CharaClientConfig.enabled() || excluded(s) || CharaMetaMemory.inCalm() || Minecraft.getInstance().level != null && SREGameWorldComponent.KEY.get(Minecraft.getInstance().level).isRunning()) return;
        if (owner == s && current != null) return;
        String tag = screenTag(s);
        if (pendingRageQuit && canOpenCommandDialogue(s)) {
            pendingRageQuit = false;
            open("meta.rage_quit", "meta.rage_quit", 0);
        } else if (pendingMissingConfront && canOpenCommandDialogue(s)) {
            pendingMissingConfront = false;
            String name = pendingMissingName != null && !pendingMissingName.isEmpty() ? pendingMissingName
                    : Minecraft.getInstance().player != null ? Minecraft.getInstance().player.getScoreboardName() : "";
            open(fileOpenKey(pendingFileKey), "meta." + pendingFileKey, 0, name);
        } else {
            if (pendingCommandKey != null && Util.getMillis() - pendingCommandAt >= 180_000) {
                pendingCommandKey = null;
                pendingCommandArgs = new Object[0];
                pendingCommandAt = 0;
            }
            if (pendingCommandKey != null && canOpenCommandDialogue(s)) {
                String cmdKey = pendingCommandKey;
                Object[] cmdArgs = pendingCommandArgs;
                pendingCommandKey = null;
                pendingCommandArgs = new Object[0];
                pendingCommandAt = 0;
                open(commandOpenKey(cmdKey), cmdKey, 1, cmdArgs);
            } else {
                String carry = CharaClientConfig.full() ? CharaMetaMemory.consumeCarryover(tag) : "";
                if (!carry.isEmpty()) open("meta.carry." + carry, "meta.carry." + carry, 1);
                else if (pendingPostMatchOutcome != null && (tag.equals("menu") || tag.equals("lobby_inv"))) {
                    String outcome = pendingPostMatchOutcome;
                    pendingPostMatchOutcome = null;
                    open(outcome.equals("timeout") ? "genocide_timeout" : "lobby_" + outcome, "review." + outcome, 0);
                } else if (current != null && !current.passiveCorner) makeInteractive();
            }
        }
        long now = Util.getMillis();
        if (newScreen && current == null && now >= heartUntil && now >= nextSoullessHeart
                && CharaClientArchive.isSoulless() && canWatch(s) && ThreadLocalRandom.current().nextInt(4) == 0) {
            heartUntil = now + HEART_DURATION_MS;
            nextSoullessHeart = now + 32_000;
            remainingHeartScreens = 0;
            heartOnScreen = true;
        }
    }
    static void onScreenClosed(Screen s) {
        if (openScreen == s) {
            openScreen = null;
            heartOnScreen = false;
            if (remainingHeartScreens == 0) clearWatchingHeart();
        }
        if (owner != s || current == null) return;
        current.dragging = false;
        if (current.allowInteractive && !current.isReply && CharaClientConfig.full()) {
            if (current.key != null && current.key.startsWith("meta.mute.open")) {
                CharaMetaMemory.armCarryover("muted_options", screenTag(s));
            } else if (current.typed >= CharaFont.plain(current.message).length() && Util.getMillis() - current.startedMs > 2800) {
                CharaMetaMemory.onIgnored();
                CharaMetaMemory.armCarryover("ignored", screenTag(s));
            } else CharaMetaMemory.armCarryover("fled_dialogue", screenTag(s));
        }
        current = null;
        owner = null;
    }
    private static String pendingEnding;
    private static long lobbySince;

    static void tick(Minecraft client) {
        boolean running = client.level != null && SREGameWorldComponent.KEY.get(client.level).isRunning();
        if (running && !wasRunning) { pendingEnding = null; resetRound(); }
        wasRunning = running;
        if (client.level == null) pendingEnding = null;
        if (running || client.screen != null || pendingEnding == null) lobbySince = 0;
        if (!running && client.screen == null && pendingEnding != null && client.player != null
                && !io.wifi.starrailexpress.client.gui.settlement.RoundSettlementClient.isHandlingCurrentEnd()) {
            long now = net.minecraft.Util.getMillis();
            if (lobbySince == 0) lobbySince = now;
            if (now - lobbySince < 600) return;
            String key = pendingEnding;
            pendingEnding = null;
            if (CharaClientConfig.enabled() && !CharaMetaMemory.inCalm()) {
                queue.clear();
                begin(pick(key));
            }
        }
        if (!CharaClientConfig.enabled()) { intensityChanged(); return; }
        if (current != null && (!current.allowInteractive || current.isReply)
                && Util.getMillis() - current.startedMs >= duration()) begin(queue.poll());
        if (client.player != null) observe(client);
    }
    private static void observe(Minecraft client) {
        if (client.isPaused() || !CharaHud.inRound()) { rest = null; stillTicks = 0; return; }
        if (!CharaClientConfig.full()) return;
        var player = client.player;
        if (SREWorldBlackoutComponent.KEY.get(player.level()).isBlackoutActive() && seen.add("blackout")) say("blackout");
        if (StormClient.inStorm() && seen.add("storm")) say("storm");
        if (!seen.contains("gun_pickup") && (CharaItems.gun(player.getMainHandItem())
                || player.tickCount % 5 == 0 && player.getInventory().hasAnyMatching(CharaItems::gun))) { seen.add("gun_pickup"); say("gun_pickup"); }
        if (rest == null || rest.distanceToSqr(player.position()) > .16) { rest = player.position(); stillTicks = 0; }
        else if (++stillTicks >= 500 && Util.getMillis() >= ready.getOrDefault("afk", 0L)) {
            say(CharaHud.isHuman() && player.getMainHandItem().is(CharaItems.KNIFE) ? "idle" : "afk"); stillTicks = 0;
        }
    }
    private static int duration() { return Math.max(4200, CharaFont.plain(current.message).length() * (current.slowMockery ? 58 : 32) + 1800); }
    static float opening(long elapsed) { float phase = Math.clamp(elapsed / 140F, 0, 1); return 1 - .14F * (1 - phase) * (1 - phase); }
    static void voice(char letter, SoundEvent event) {
        if (Character.isWhitespace(letter) || ++letters % 2 != 0 || Util.getMillis() - lastVoice < 80) return;
        lastVoice = Util.getMillis();
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(event, 1F, .33F));
    }
    private static SoundEvent voiceFor(String key) {
        if (key == null || key.startsWith("cross.wanghun_frisk_") && !key.endsWith("_other"))
            return CharaSounds.TXT_NARRATOR;
        return switch (key) {
            case "cross.conspirator_lv1_target", "cross.manipulator_frisk", "cross.psychologist_frisk",
                    "cross.corpse_copy_frisk", "cross.voodoo_frisk_refuse_chara" -> CharaSounds.TXT_NARRATOR;
            case "killer_sense_near", "killer_instinct_chill", "killer_ally_warn" -> CharaSounds.TXT_NARRATOR;
            case "killer_hit_survived", "killer_parried", "killer_danger_close", "chara_killer_fled" -> CharaSounds.TXT_CHARA;
            case "lv13_dread", "refuse_attacker", "erase_graze", "erase_graze_single", "ward_saved", "load_frisk", "pacified_win" -> CharaSounds.TXT_NARRATOR;
            case "miss", "resolve", "hijack_resolve", "genocide_judge_gun", "last_judge_self" -> CharaSounds.TXT_JUDGE;
            case "deflect", "parry_streak", "riposte_kill", "riposte_miss", "absorb_done", "absorb_cap",
                    "milestone_lv7", "milestone_lv13", "milestone_almost", "last_judge_chara" -> CharaSounds.TXT_CHARA;
            case "refugee_self.frisk_hint", "refugee_self.save_frisk", "refugee_self.refuse",
                    "memory.gaze", "memory.peace" -> CharaSounds.TXT_NARRATOR;
            case "nemesis", "rival", "nemesis_veteran", "rival_veteran", "memory_veteran",
                    "remember_veteran", "kill_old_prey", "fall", "draw", "draw_abort", "judgement_start", "genocide_counter",
                    "genocide_locked_chara", "genocide_timeout", "genocide_hurry", "genocide_last_judge_dead",
                    "whiff", "whiff_streak", "guard_whiff", "slash_whiff", "corrupt", "drop_roast", "mercy_spam",
                    "other_chaos", "star_hurry", "no_shadow" -> CharaSounds.TXT_CHARA;
            case "gcheck_bounty", "bell_triggered" -> CharaSounds.TXT_CHARA;
            default -> key.startsWith("cross.bind_") && !key.startsWith("cross.bind_chara_")
                    ? CharaSounds.TXT_NARRATOR : key.startsWith("genocide_rewind_") || key.startsWith("cross.") || key.startsWith("chaos.") || key.startsWith("memory.") || key.startsWith("hijack_") || key.startsWith("refugee_omen_") || key.startsWith("refugee_self.") || key.equals("lobby_chara_refugee_win")
                    || key.startsWith("ui_") || key.startsWith("exp_") || key.startsWith("kill_") || key.startsWith("lobby_") || key.startsWith("inspect.")
                    || key.startsWith("gcheck.") || key.startsWith("break_hit_") || key.startsWith("break_target_") || key.startsWith("erase_")
                    || key.startsWith("review.") || key.startsWith("meta.") || key.startsWith("gesture.")
                    || key.startsWith("tamper.") || key.startsWith("talk.")
                    ? CharaSounds.TXT_CHARA : CharaSounds.TXT_NARRATOR;
        };
    }
    private static void type(Bubble b) {
        String plain = CharaFont.plain(b.message);
        int count = (int) Math.min(plain.length(), (Util.getMillis() - b.startedMs) / (b.slowMockery ? 58 : 32));
        SoundEvent sound = voiceFor(b.key);
        while (b.typed < count) voice(plain.charAt(b.typed++), sound);
    }
    private static void rewrite(Bubble b, String key) {
        Line line = pick(key);
        b.key = key; b.message = line.message; b.startedMs = Util.getMillis(); b.typed = 0;
    }
    static void render(GuiGraphics g) {
        renderSafe(g, false);
    }
    static void inventory(GuiGraphics g, int mx, int my) { renderSafe(g, true); }
    private static void renderSafe(GuiGraphics g, boolean topCenter) {
        if (current == null || !CharaClientConfig.enabled() || CharaMetaMemory.inCalm()
                || current.passiveCorner && !CharaClientConfig.full()) return;
        var font = Minecraft.getInstance().font;
        int sw = g.guiWidth(), sh = g.guiHeight(), inset = 9;
        int w = Math.clamp(font.width(CharaFont.text(CharaFont.plain(current.message))) + 21, 144, topCenter ? 236 : 244), tw = w - 18;
        int h = Math.max(40, font.wordWrapHeight(CharaFont.text(CharaFont.plain(current.message)), tw) + 16);
        long elapsed = Util.getMillis() - current.startedMs;
        int alpha = Math.round(Math.clamp((duration() - elapsed) * .85F, 0, 255));
        if (alpha < 5) return;
        float leftPos, topPos, scale;
        if (current.passiveCorner) {
            scale = Math.min(1F, Math.min((sw - 20F) / w, (sh - 40F) / h));
            leftPos = sw - w * scale - 10;
            topPos = 8F;
        } else if (topCenter) {
            scale = Math.min(1F, Math.min((sh / 3F - 8) / h, (sw - 16F) / w));
            leftPos = (sw - w * scale) / 2F;
            topPos = 8F;
        } else {
            int upper = Math.max(36, Math.max(io.wifi.starrailexpress.client.StatusBarHUD.getInstance().getOccupiedBottomEdge(), CharaEffects.topOccupiedBottom()) + 10);
            upper = Math.max(upper, CharaHud.backlashBottom() + 4);
            var player = Minecraft.getInstance().player;
            boolean map = player != null && org.agmas.noellesroles.client.map.AreaMapManager.isHoldingMap(player);
            int bottom = sh / 2 - (map ? 58 : 18);
            boolean left = anchor == 2 && !map && bottom >= 120;
            if (map && bottom - upper < 28) { left = true; bottom = sh / 2 - 10; w = Math.min(w, sw - 132); if (w <= 30) return; tw = w - 18; h = Math.max(40, font.wordWrapHeight(CharaFont.text(CharaFont.plain(current.message)), tw) + 16); }
            if (left) upper = Math.max(80, upper);
            scale = Math.min(1F, Math.min((bottom - upper) / (float) h, (sw - 20F) / w));
            leftPos = left ? 10 : sw - w * scale - 10;
            topPos = anchor == 0 ? upper : bottom - h * scale;
        }
        if (scale <= 0) return;
        type(current);
        float zoom = opening(elapsed);
        float wide = w * scale, high = h * scale;
        int white = alpha << 24 | 0xFFFFFF;
        g.pose().pushPose();
        g.pose().translate(leftPos + wide * (1 - zoom) / 2F, topPos + high * (1 - zoom) / 2F, topCenter ? 900 : 600);
        g.pose().scale(scale * zoom, scale * zoom, 1);
        g.renderOutline(0, 0, w, h, white);
        g.renderOutline(1, 1, w - 2, h - 2, white);
        g.fill(2, 2, w - 2, h - 2, alpha << 24);
        g.drawWordWrap(font, CharaFont.rich(current.message, current.typed), inset, 8, tw, white);
        g.pose().popPose();
    }

    private static float clamp(float value, int extent, int screen, int margin) {
        return Math.clamp(value, Math.min(margin, Math.max(0, screen - extent)), Math.max(margin, screen - extent - margin));
    }
    private static boolean visible() {
        return current != null && CharaClientConfig.enabled();
    }
    static void renderOverScreen(Screen screen, GuiGraphics g, int mx, int my) {
        if (current != null && current.passiveCorner) {
            renderSafe(g, false);
            return;
        }
        if (screen instanceof ChatScreen) return;
        if (excluded(screen)) return;
        if (!visible()) { renderWatchingHeart(screen, g, mx, my); return; }
        if (!current.allowInteractive) makeInteractive();
        Bubble b = current;
        boolean alt = Screen.hasAltDown();
        var client = Minecraft.getInstance();
        int sw = g.guiWidth(), sh = g.guiHeight();
        var font = client.font;
        b.logicalW = Math.min(236, Math.max(144, sw - 20));
        b.optionsTop = 24 + font.wordWrapHeight(CharaFont.text(CharaFont.plain(b.message)), b.logicalW - 18);
        b.logicalH = b.optionsTop + (b.isReply ? 0 : b.options.size() * 15) + 10;
        b.renderScale = Math.min(1F, Math.min(Math.max(1, sw - 12) / (float) b.logicalW,
                Math.max(1, sh - 12) / (float) b.logicalH));
        b.renderW = Math.max(1, (int) Math.ceil(b.logicalW * b.renderScale));
        b.renderH = Math.max(1, (int) Math.ceil(b.logicalH * b.renderScale));
        if (!b.positioned) {
            b.curX = b.targetX = Math.max(6, sw - b.renderW - 12);
            b.curY = b.targetY = Math.max(6, sh - b.renderH - 12);
            b.positioned = true;
        }
        if (b.dragging && (alt || GLFW.glfwGetMouseButton(client.getWindow().getWindow(), GLFW.GLFW_MOUSE_BUTTON_LEFT) != GLFW.GLFW_PRESS)) finishDrag(screen);
        if (b.dragging) {
            b.targetX = clamp((float) (mx - b.dragGrabX), b.renderW, sw, 6);
            b.targetY = clamp((float) (my - b.dragGrabY), b.renderH, sh, 6);
            b.curX = b.targetX; b.curY = b.targetY;
            b.movedDuringDrag |= Math.hypot(mx - b.dragStartMouseX, my - b.dragStartMouseY) > 3;
        }
        long now = Util.getMillis();
        if (!alt && !b.dragging && b.placedCornerAtMs > 0 && CharaClientConfig.full()) {
            if (!b.cornerCommented && now - b.placedCornerAtMs >= 500) {
                b.cornerCommented = true;
                CharaMetaMemory.onDraggedCorner();
                rewrite(b, "meta.drag_corner.open"); b.options = choices("meta.drag_corner"); b.isReply = false;
            }
            if (!b.creptBack && CharaClientArchive.isSoulless() && now - b.placedCornerAtMs >= 1800) {
                b.creptBack = true;
                b.targetX += Math.signum(sw / 2F - b.curX - b.renderW / 2F) * 42;
                b.targetY += Math.signum(sh / 2F - b.curY - b.renderH / 2F) * 42;
                CharaClientArchive.sound(CharaSounds.GLITCH_NOISE);
                if (b.isReply) rewrite(b, "meta.drag_creep");
            }
        }
        b.targetX = clamp(b.targetX, b.renderW, sw, 6);
        b.targetY = clamp(b.targetY, b.renderH, sh, 6);
        b.curX = clamp(b.curX + (b.targetX - b.curX) * .24F, b.renderW, sw, 6);
        b.curY = clamp(b.curY + (b.targetY - b.curY) * .24F, b.renderH, sh, 6);
        b.closeX = Math.round(b.curX + (b.logicalW - 23) * b.renderScale);
        b.closeY = Math.round(b.curY + 4 * b.renderScale);
        if (CharaClientConfig.full() && !alt && !b.dragging && b.dodgeRemaining > 0
                && mx >= b.closeX - 5 && mx <= b.closeX + 18 * b.renderScale + 5
                && my >= b.closeY - 5 && my <= b.closeY + 9 * b.renderScale + 5) {
            b.dodgeRemaining--;
            CharaMetaMemory.onDodged();
            int distance = ThreadLocalRandom.current().nextInt(64, 93);
            float dx = mx >= b.curX + b.renderW / 2F ? -distance : distance;
            float dy = my >= b.curY + b.renderH / 2F ? -distance : distance;
            if (b.targetX + dx < 10 || b.targetX + dx + b.renderW > sw - 10) dx = -dx;
            if (b.targetY + dy < 10 || b.targetY + dy + b.renderH > sh - 10) dy = -dy;
            b.targetX = clamp(b.targetX + dx, b.renderW, sw, 10);
            b.targetY = clamp(b.targetY + dy, b.renderH, sh, 10);
            rewrite(b, "meta.dodge"); b.redFlashUntilMs = now + 220;
            CharaClientArchive.sound(CharaSounds.GLITCH_NOISE);
        }
        type(b);
        int x = Math.round(b.curX), y = Math.round(b.curY);
        double localX = (mx - x) / b.renderScale, localY = (my - y) / b.renderScale;
        boolean finished = b.typed >= CharaFont.plain(b.message).length();
        int hot = !alt && finished && !b.isReply && localX >= 0 && localX < b.logicalW && localY >= b.optionsTop
                && localY < b.optionsTop + b.options.size() * 15 ? (int) ((localY - b.optionsTop) / 15) : -1;
        if (hot >= 0 && hot != b.hoveredOption) CharaClientArchive.sound(CharaSounds.UI_HOVER);
        b.hoveredOption = hot;
        int alpha = alt ? 56 : 255;
        int border = alpha << 24 | (CharaClientConfig.full() && now < b.redFlashUntilMs ? 0xFF1836 : 0xFFFFFF);
        g.pose().pushPose();
        g.pose().translate(x, y, 950);
        g.pose().scale(b.renderScale, b.renderScale, 1F);
        g.fill(0, 0, b.logicalW, b.logicalH, alpha << 24);
        g.renderOutline(0, 0, b.logicalW, b.logicalH, border);
        g.renderOutline(1, 1, b.logicalW - 2, b.logicalH - 2, border);
        g.drawString(font, "[×]", b.logicalW - 23, 4, alpha << 24 | (!alt && localX >= b.logicalW - 23 && localX < b.logicalW - 3 && localY >= 4 && localY < 14 ? 0xFFFF00 : 0xFFFFFF), false);
        g.drawWordWrap(font, CharaFont.rich(b.message, b.typed), 9, 19, b.logicalW - 18, alpha << 24 | 0xFFFFFF);
        if (finished && !b.isReply) for (int i = 0; i < b.options.size(); i++) {
            int row = b.optionsTop + i * 15;
            if (i == b.hoveredOption) {
                g.setColor(1, 1, 1, alt ? .22F : 1F);
                CharaSprite.HEART.draw(g, 0, 12, row + 4, .45F);
                g.setColor(1, 1, 1, 1);
            }
            CharaFont.fit(g, CharaClientArchive.text(b.options.get(i).labelKey).getString(), 23, row, b.logicalW - 30,
                    alpha << 24 | (i == b.hoveredOption ? 0xFFFF00 : 0xFFA82E), false);
        }
        g.pose().popPose();
    }
    static void clearWatchingHeart() {
        heartUntil = 0;
        remainingHeartScreens = 0;
        heartOnScreen = false;
    }
    private static boolean canWatchInWorld() {
        var level = Minecraft.getInstance().level;
        return CharaClientConfig.full() && !CharaMetaMemory.inCalm() && level != null
                && !SREGameWorldComponent.KEY.get(level).isRunning();
    }
    static void onDialogueDismissed() {
        clearWatchingHeart();
        if (!canWatchInWorld()) return;
        heartUntil = Util.getMillis() + HEART_DURATION_MS;
        remainingHeartScreens = 2;
    }
    private static boolean canWatch(Screen s) {
        return s == openScreen && !(s instanceof ChatScreen || s instanceof RoundSettlementScreen
                || s instanceof LevelLoadingScreen || s instanceof ReceivingLevelScreen || s instanceof ProgressScreen
                || s instanceof ConnectScreen || s instanceof DisconnectedScreen || s instanceof DeathScreen)
                && canWatchInWorld();
    }
    private static boolean watching(Screen s) {
        return current == null && Util.getMillis() < heartUntil && canWatch(s);
    }
    private static void renderWatchingHeart(Screen screen, GuiGraphics g, int mx, int my) {
        if (!watching(screen)) return;
        // 首次实际绘制才计次，窗口缩放和气泡遮挡不会重复扣减。
        if (!heartOnScreen) {
            if (remainingHeartScreens == 0) return;
            remainingHeartScreens--;
            heartOnScreen = true;
        }
        int x = g.guiWidth() - 22, y = g.guiHeight() - 22;
        g.pose().pushPose(); g.pose().translate(0, 0, 950);
        int alpha = Screen.hasAltDown() ? 56 : 255;
        g.fill(x, y, x + 16, y + 16, alpha << 24);
        g.renderOutline(x, y, 16, 16, alpha << 24 | 0xA52A40);
        g.setColor(1, .18F, .27F, Screen.hasAltDown() ? .22F : 1F);
        CharaSprite.HEART.draw(g, 0, x + 8 + Math.clamp((mx - x - 8) / 80F, -1.5F, 1.5F),
                y + 8 + Math.clamp((my - y - 8) / 80F, -1.5F, 1.5F), .55F);
        g.setColor(1, 1, 1, 1); g.pose().popPose();
    }
    static boolean mouseClicked(Screen s, double mx, double my, int button) {
        if (s instanceof ChatScreen || current != null && current.passiveCorner) return false;
        if (Screen.hasAltDown() || excluded(s) || !CharaClientConfig.enabled()) return false;
        if (heartOnScreen && watching(s) && button == 0 && mx >= s.width - 22 && mx < s.width - 6 && my >= s.height - 22 && my < s.height - 6) {
            CharaMetaMemory.onPositiveEngage();
            CharaClientArchive.sound(CharaSounds.UI_SELECT);
            String key = switch (CharaMetaMemory.tone()) { case DEFY -> "meta.poke_heart_defy"; case BOND -> "meta.poke_heart_bond"; default -> "meta.poke_heart"; };
            if (begin(pick(key))) { makeInteractive(); current.isReply = true; }
            return true;
        }
        Bubble b = current;
        if (b == null || !b.allowInteractive || !b.positioned || mx < b.curX || mx >= b.curX + b.renderW || my < b.curY || my >= b.curY + b.renderH) return false;
        if (button != 0) return false;
        double localX = (mx - Math.round(b.curX)) / b.renderScale;
        double localY = (my - Math.round(b.curY)) / b.renderScale;
        if (localX >= b.logicalW - 23 && localX < b.logicalW - 1 && localY >= 4 && localY < 16) {
            if (b.dodgeRemaining > 0 && CharaClientConfig.full()) return true;
            boolean wasRefugee = b.refugeeIntro;
            boolean streak = CharaMetaMemory.onDismiss();
            if (b.key.startsWith("meta.poke_heart")) clearWatchingHeart();
            queue.clear(); current = null;
            if (streak && CharaClientConfig.full()) {
                begin(pick("meta.dismiss_streak"));
                if (wasRefugee && current != null) current.refugeeIntro = true;
                makeInteractive(); current.isReply = true; current.dodgeRemaining = 0;
            }
            return true;
        }
        boolean finished = b.typed >= CharaFont.plain(b.message).length();
        int row = (int) ((localY - b.optionsTop) / 15);
        if (finished && !b.isReply && localY >= b.optionsTop && row >= 0 && row < b.options.size()) {
            Option option = b.options.get(row);
            CharaMetaMemory.shiftAttitude(option.attitudeDelta);
            rewrite(b, option.replyKey); b.isReply = true; b.dodgeRemaining = 0; b.options = List.of();
            CharaMetaMemory.onPositiveEngage();
            CharaClientArchive.sound(CharaSounds.UI_SELECT);
            switch (option.action) {
                case "force_comp" -> CharaClientConfig.setMode(CharaClientConfig.CharaMetaIntensity.COMPETITIVE, true);
                case "force_soft" -> CharaClientConfig.setMode(CharaClientConfig.CharaMetaIntensity.SOFT, true);
                default -> { }
            }
            return true;
        }
        if (!finished && localY >= 18 && localY < b.optionsTop) {
            b.typed = CharaFont.plain(b.message).length();
            if (CharaMetaMemory.onInterrupt() && CharaClientConfig.full()) { rewrite(b, "meta.interrupt"); b.slowMockery = true; }
            return true;
        }
        b.dragging = true; b.dragGrabX = mx - b.curX; b.dragGrabY = my - b.curY;
        b.dragStartMouseX = mx; b.dragStartMouseY = my; b.movedDuringDrag = false;
        return true;
    }
    private static void finishDrag(Screen s) {
        Bubble b = current;
        if (b == null || !b.dragging) return;
        b.dragging = false;
        if (b.movedDuringDrag && (b.curX <= 24 || b.curX + b.renderW >= s.width - 24)
                && (b.curY <= 24 || b.curY + b.renderH >= s.height - 24)) b.placedCornerAtMs = Util.getMillis();
        else b.placedCornerAtMs = 0;
    }
    static void mouseReleased(Screen s, double mx, double my, int button) { if (button == 0) finishDrag(s); }
}
