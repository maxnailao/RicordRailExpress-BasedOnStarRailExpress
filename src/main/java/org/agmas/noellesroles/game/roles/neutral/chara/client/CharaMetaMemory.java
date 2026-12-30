package org.agmas.noellesroles.game.roles.neutral.chara.client;

import com.google.gson.Gson;
import io.wifi.starrailexpress.game.GameUtils;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.Util;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import org.agmas.noellesroles.Noellesroles;

/** 仅在本机保存的互动记忆，以及不会改动真实设置的界面演出状态。 */
public final class CharaMetaMemory {
    public enum Tone { DEFY, NEUTRAL, BOND }

    private static final class Memory {
        int charaRefugeeCount;
        long lastCharaRefugeeAtMs;
        int attitude;
        int dismissCount;
        int interruptCount;
        int muteAttempts;
        int dragCount;
        int ignoreCount;
        int fileTamperCount;
        int rosterBanCount;
        int zeroRateUpCount;
        int gestureCount;
        int dodgeCount;
        int sliderTeaseCount;
        int commandSummonCount;
        boolean utNameAcked;
        boolean abandonedFinale;
        long abandonedAtMs;
        String abandonedKind = "";
        String lastLateNightDate = "";
        String lastGrudge = "";
        long grudgeAtMs;
    }

    private record Tamper(String key, long until) {}
    private static final Gson JSON = new Gson();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("noellesroles/chara_meta.json");
    private static final Memory memory = load();
    private static final ArrayDeque<Long> interruptTimes = new ArrayDeque<>();
    private static final ArrayDeque<Long> collectTimes = new ArrayDeque<>();
    private static long collectCooldownUntil;

    public static boolean tryAckUtName() {
        if (memory.utNameAcked) return false;
        memory.utNameAcked = true;
        save();
        return true;
    }

    public static boolean recordCollectAttempt() {
        long now = Util.getMillis();
        if (record(collectTimes, 180_000L) < 5 || now < collectCooldownUntil) return false;
        collectTimes.clear();
        collectCooldownUntil = now + 180_000L;
        return true;
    }

    private static final ArrayDeque<Long> rateUpTimes = new ArrayDeque<>();
    private static final Map<String, Tamper> tampers = new HashMap<>();
    private static long calmUntil, carryoverAt, glitchUntil, glitchStarted, nextAmbient;
    private static String carryoverTopic = "", carryoverFrom = "";
    private static boolean optionsIntercepted;
    private static int sessionDismissStreak;

    private CharaMetaMemory() {}

    private static Memory load() {
        try {
            if (Files.exists(FILE)) {
                Memory value = JSON.fromJson(Files.readString(FILE, StandardCharsets.UTF_8), Memory.class);
                if (value != null) {
                    value.attitude = Math.clamp(value.attitude, -100, 100);
                    if (value.lastGrudge == null) value.lastGrudge = "";
                    return value;
                }
            }
        } catch (IOException | RuntimeException e) {
            Noellesroles.LOGGER.warn("读取 Chara 互动记忆失败", e);
        }
        return new Memory();
    }

    private static CompletableFuture<Void> pending = CompletableFuture.completedFuture(null);

    private static void save() {
        String snapshot = JSON.toJson(memory);
        pending = pending.thenRunAsync(() -> write(snapshot), Util.ioPool());
    }

    static void flush() {
        pending.join();
    }

    private static void write(String snapshot) {
        Path temporary = null;
        try {
            Files.createDirectories(FILE.getParent());
            temporary = Files.createTempFile(FILE.getParent(), "chara_meta-", ".tmp");
            Files.writeString(temporary, snapshot, StandardCharsets.UTF_8);
            try {
                Files.move(temporary, FILE, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temporary, FILE, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException | RuntimeException e) {
            Noellesroles.LOGGER.warn("保存 Chara 互动记忆失败", e);
        } finally {
            if (temporary != null) {
                try { Files.deleteIfExists(temporary); }
                catch (IOException | SecurityException e) { Noellesroles.LOGGER.warn("清理 Chara 记忆临时文件失败", e); }
            }
        }
    }

    public static Tone tone() {
        if (memory.attitude <= -15 || memory.dismissCount >= 5 || memory.muteAttempts >= 2) return Tone.DEFY;
        return memory.attitude >= 15 ? Tone.BOND : Tone.NEUTRAL;
    }

    public static boolean inCalm() { return Util.getMillis() < calmUntil; }
    public static int attitude() { return memory.attitude; }
    public static int dismissCount() { return memory.dismissCount; }
    public static int interruptCount() { return memory.interruptCount; }
    public static int muteAttempts() { return memory.muteAttempts; }
    public static int fileTamperCount() { return memory.fileTamperCount; }
    public static int draggedCornerCount() { return memory.dragCount; }
    public static int ignoredCount() { return memory.ignoreCount; }
    public static int rosterBanCount() { return memory.rosterBanCount; }
    public static int zeroRateUpCount() { return memory.zeroRateUpCount; }
    public static int gestureCount() { return memory.gestureCount; }
    public static int dodgeCount() { return memory.dodgeCount; }
    public static int sliderTease() { return memory.sliderTeaseCount; }
    public static int commandSummonCount() { return memory.commandSummonCount; }
    public static void resetOptionsIntercept() { optionsIntercepted = false; }
    public static boolean wasOptionsIntercepted() { return optionsIntercepted; }
    public static void markOptionsIntercepted() { optionsIntercepted = true; }

    public static String freshGrudge() {
        long age = Util.getMillis() - memory.grudgeAtMs;
        return age >= 0 && age < 180_000 ? memory.lastGrudge : "";
    }
    public static boolean hasFreshGrudge(String topic) { return !topic.isEmpty() && topic.equals(freshGrudge()); }
    public static void clearGrudge() { memory.lastGrudge = ""; memory.grudgeAtMs = 0; save(); }
    public static void shiftAttitude(int amount) {
        memory.attitude = (int) Math.clamp((long) memory.attitude + amount, -100, 100);
        save();
    }

    private static void grudge(String topic, int amount) {
        memory.lastGrudge = topic;
        memory.grudgeAtMs = Util.getMillis();
        shiftAttitude(amount);
    }

    public static void armCarryover(String topic, String fromScreen) {
        carryoverTopic = topic;
        carryoverFrom = fromScreen;
        carryoverAt = Util.getMillis();
        memory.lastGrudge = topic;
        memory.grudgeAtMs = carryoverAt;
        save();
    }

    public static String consumeCarryover(String nextScreen) {
        if (carryoverTopic.isEmpty()) return "";
        if (Util.getMillis() - carryoverAt >= 180_000) { carryoverTopic = ""; return ""; }
        if (inCalm() || carryoverFrom.equals(nextScreen)) return "";
        String topic = carryoverTopic;
        carryoverTopic = "";
        return topic;
    }

    private static int record(ArrayDeque<Long> times, long window) {
        long now = Util.getMillis();
        while (!times.isEmpty() && now - times.peekFirst() > window) times.removeFirst();
        times.addLast(now);
        return times.size();
    }

    public static boolean onInterrupt() {
        memory.interruptCount++;
        shiftAttitude(-1);
        if (record(interruptTimes, 15_000) < 2) return false;
        interruptTimes.clear();
        return true;
    }

    public static boolean onDismiss() {
        memory.dismissCount++;
        grudge("silenced", -3);
        boolean calm = ++sessionDismissStreak >= 3;
        if (calm) {
            calmUntil = Util.getMillis() + 90_000;
            sessionDismissStreak = 0;
            tampers.clear();
        }
        CharaDialogueOverlay.onDialogueDismissed();
        return calm;
    }

    public static void onPositiveEngage() {
        sessionDismissStreak = 0;
        calmUntil = 0;
        CharaDialogueOverlay.clearWatchingHeart();
    }
    public static void onDodged() { memory.dodgeCount++; pulseScreenGlitch(160); save(); }
    public static void onDraggedCorner() { memory.dragCount++; grudge("dragged_corner", -2); }
    public static void onIgnored() { memory.ignoreCount++; grudge("ignored", -2); }
    public static void onGesture(int amount) { memory.gestureCount++; shiftAttitude(amount); }
    public static void onFileMissing() { onFileTamper("file_deleted"); }
    public static void onFileTamper(String topic) { memory.fileTamperCount++; grudge(topic, -4); }

    public static void markAbandonedFinale(String kind) {
        memory.abandonedFinale = true;
        memory.abandonedAtMs = System.currentTimeMillis();
        memory.abandonedKind = kind;
        save();
    }

    public static String consumeAbandonedFinale() {
        if (!memory.abandonedFinale) return "";
        long age = System.currentTimeMillis() - memory.abandonedAtMs;
        String kind = age >= 0 && age <= 7L * 86_400_000L && memory.abandonedKind != null ? memory.abandonedKind : "";
        memory.abandonedFinale = false;
        memory.abandonedAtMs = 0;
        memory.abandonedKind = "";
        save();
        return kind;
    }

    public static boolean tryConsumeLateNightToday() {
        String today = java.time.LocalDate.now().toString();
        if (today.equals(memory.lastLateNightDate)) return false;
        memory.lastLateNightDate = today;
        save();
        return true;
    }
    public static void onRosterBan() { memory.rosterBanCount++; grudge("banned_roster", -4); armCarryover("banned_roster", "roster"); }
    public static void onZeroRateUp() { memory.zeroRateUpCount++; grudge("zero_rateup", -2); armCarryover("zero_rateup", "rateup"); }
    public static boolean recordRateUpChange() {
        if (record(rateUpTimes, 8000) < 3) return false;
        rateUpTimes.clear();
        memory.sliderTeaseCount++;
        save();
        return true;
    }
    public static void onMuteAttempt() { memory.muteAttempts++; grudge("muted_options", -4); }
    public static boolean recentCharaRefugeeExperience() {
        long age = System.currentTimeMillis() - memory.lastCharaRefugeeAtMs;
        return memory.charaRefugeeCount > 0 && age >= 0 && age <= 30 * 60_000L;
    }

    public static void onCharaRefugeeExperience() { memory.charaRefugeeCount++; memory.lastCharaRefugeeAtMs = System.currentTimeMillis(); armCarryover("chara_refugee", "lobby"); }
    public static void onHijackOutcome(String outcome) {
        if (outcome != null && !outcome.isEmpty()) armCarryover("hijack_" + outcome, "lobby");
    }
    public static void onCommandSummon() {
        memory.commandSummonCount++;
        shiftAttitude(1);
        pulseScreenGlitch(180);
    }
    public static void onCommandStrip() {
        grudge("cmd_strip", -2);
        pulseScreenGlitch(220);
    }

    public static void triggerTamper(String target, String prefix, int variants, int durationMs) {
        if (!CharaClientConfig.full() || inCalm() || variants <= 0 || durationMs <= 0) return;
        String key = prefix + "." + ThreadLocalRandom.current().nextInt(variants);
        tampers.put(target, new Tamper(key, Util.getMillis() + durationMs));
        pulseScreenGlitch(180);
    }

    public static void pulseScreenGlitch(int durationMs) {
        if (!CharaClientConfig.full() || inCalm()) return;
        glitchStarted = Util.getMillis();
        glitchUntil = Math.max(glitchUntil, glitchStarted + Math.max(0, durationMs));
    }

    public static boolean isTampered(String target) {
        Tamper value = tampers.get(target);
        return CharaClientConfig.full() && !inCalm() && value != null && value.until > Util.getMillis();
    }

    public static String tamperText(String target, String original) {
        return isTampered(target) ? CharaClientArchive.text(tampers.get(target).key).getString() : original;
    }

    public static float screenGlitchAlpha() {
        long now = Util.getMillis();
        if (!CharaClientConfig.full() || inCalm() || now >= glitchUntil) return 0;
        return Math.clamp((glitchUntil - now) / 180F, 0, 1);
    }

    public static void tick() {
        long now = Util.getMillis();
        tampers.values().removeIf(value -> value.until <= now);
        if (!CharaClientConfig.full() || inCalm() || !CharaClientArchive.isSoulless()) return;
        var client = Minecraft.getInstance();
        if (client.screen == null || client.player == null || GameUtils.isGameRunning(client.player)) return;
        if (nextAmbient == 0) { nextAmbient = now + ThreadLocalRandom.current().nextLong(18_000, 28_001); return; }
        if (now < nextAmbient) return;
        nextAmbient = now + ThreadLocalRandom.current().nextLong(18_000, 28_001);
        String screen = client.screen.getClass().getSimpleName();
        String target = switch (screen) {
            case "ClientOptionsScreen" -> ThreadLocalRandom.current().nextBoolean() ? "options_header" : "options_back";
            case "RoleIntroduceScreen" -> "intro_header";
            case "CustomRoleSelectScreen" -> "select_badge";
            default -> "";
        };
        if (!target.isEmpty()) triggerTamper(target, "tamper." + target, 2, 1100);
    }
}
