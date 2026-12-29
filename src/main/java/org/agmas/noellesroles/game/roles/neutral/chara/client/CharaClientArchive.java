package org.agmas.noellesroles.game.roles.neutral.chara.client;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaPackets.*;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaSounds;

public final class CharaClientArchive {
    private static CompoundTag archive = new CompoundTag();
    private static boolean peace;

    static void clear() {
        archive = new CompoundTag();
        peace = false;
    }

    static void receive(CharaArchiveSyncS2C packet) {
        archive = packet.data();
        switch (packet.reason()) {
            case JOIN -> {
                peace = false;
                var mc = Minecraft.getInstance();
                if (isSoulless() && mc.player != null) {
                    switch (CharaSoulFile.inspect(mc.player.getScoreboardName(), archive.getLong("soulAcceptedAt"))) {
                        case MISSING -> send(SoulAction.MISSING);
                        case EMPTIED -> send(SoulAction.FILE_EMPTIED);
                        case EDITED -> send(SoulAction.FILE_EDITED);
                        case OK -> {}
                    }
                }
                CharaWindowMeta.onJoinedWorld();
                CharaDialogueOverlay.onJoinCheckPendingMeta();
            }
            case START -> {
                peace = false;
                CharaDialogueOverlay.resetRound();
            }
            case WRITE, DELETE -> {
                CharaSoulFile.update(isSoulless(), Minecraft.getInstance().player.getScoreboardName(),
                        archive.getLong("soulAcceptedAt"));
            }
            case UPDATE -> {}
        }
        CharaWindowMeta.refreshTitle(Minecraft.getInstance());
    }

    public static boolean isSoulless() { return archive.getBoolean("soulless"); }
    public static boolean isLastRoundErased() { return archive.getBoolean("lastRoundErased"); }
    public static int cleansedCount() { return archive.getInt("cleansedCount"); }
    public static int peaceRuns() { return archive.getInt("peaceRuns"); }
    public static int genocideRuns() { return archive.getInt("genocideRuns"); }
    public static int hijackCount() { return archive.getInt("hijackCount"); }
    public static int hijackEraseCount() { return archive.getInt("hijackEraseCount"); }
    public static String lastHijackOutcome() { return archive.getString("lastHijackOutcome"); }
    public static long lastHijackAt() { return archive.getLong("lastHijackAt"); }
    public static boolean isLastRoundHijacked() { return archive.getBoolean("lastRoundHijacked"); }
    public static boolean wasLastHijacker() { return archive.getBoolean("lastHijacker"); }
    public static boolean hasRecentHijack() { return hijackCount() > 0 && lastHijackAt() > 0 && System.currentTimeMillis() - lastHijackAt() < 600_000L; }
    static boolean lastEraser() { return archive.getBoolean("lastEraser"); }
    static boolean wasErased() { return archive.getInt("victimErasedCount") > 0; }
    static boolean killedChara() { return archive.getInt("killedCharaCount") > 0; }
    static void peaceful() { peace = true; }

    public static boolean takeSoullessPeace() {
        boolean show = peace && isSoulless() && CharaClientConfig.enabled();
        peace = false;
        return show;
    }

    static void send(SoulAction action) {
        if (ClientPlayNetworking.canSend(SoulRequest.ID)) ClientPlayNetworking.send(new SoulRequest(action));
    }

    public static void cleanse() { send(SoulAction.CLEANSE); }

    public static void sound(SoundEvent event) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(event, 1f));
    }

    public static int variantCount(String base) {
        int count = 0;
        while (net.minecraft.client.resources.language.I18n.exists("message.noellesroles.chara." + base + "." + count)) count++;
        return count;
    }

    public static String pickVariantKey(String base, int seed) {
        return pickVariantKey(base, (long) seed);
    }

    public static String pickVariantKey(String base, long seed) {
        int count = variantCount(base);
        return count == 0 ? base : base + "." + Math.floorMod(seed, count);
    }

    public static Component text(String key, Object... args) {
        return CharaFont.style(Component.translatable("message.noellesroles.chara." + key, args));
    }

    public static String letter() {
        var date = Instant.ofEpochMilli(archive.getLong("soulAcceptedAt")).atZone(ZoneId.systemDefault())
                .format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        return text("letter", Minecraft.getInstance().player.getScoreboardName(), archive.getInt("erasedCount"),
                date, text(CharaSoulFile.missing() ? "absent" : "present")).getString();
    }

    public static void readLetter() { sound(CharaSounds.TXT_CHARA); }
}
