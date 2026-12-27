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
    private static boolean offered, peace;

    static void clear() {
        archive = new CompoundTag();
        offered = peace = false;
    }

    static void receive(CharaArchiveSyncS2C packet) {
        archive = packet.data();
        switch (packet.reason()) {
            case JOIN -> {
                offered = peace = false;
                if (isSoulless() && CharaSoulFile.missing()) send(SoulAction.MISSING);
            }
            case START -> {
                offered = peace = false;
                CharaDialogueOverlay.resetRound();
            }
            case OFFER -> offered = true;
            case WRITE, DELETE -> {
                offered = false;
                CharaSoulFile.update(isSoulless(), Minecraft.getInstance().player.getScoreboardName(),
                        archive.getLong("soulAcceptedAt"));
            }
            case UPDATE -> {}
        }
    }

    public static boolean isSoulless() { return archive.getBoolean("soulless"); }
    public static boolean isLastRoundErased() { return archive.getBoolean("lastRoundErased"); }
    static boolean lastEraser() { return archive.getBoolean("lastEraser"); }
    static boolean wasErased() { return archive.getInt("victimErasedCount") > 0; }
    static boolean killedChara() { return archive.getInt("killedCharaCount") > 0; }
    public static boolean offered() { return offered; }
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
