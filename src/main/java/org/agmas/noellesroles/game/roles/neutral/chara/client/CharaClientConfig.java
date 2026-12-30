package org.agmas.noellesroles.game.roles.neutral.chara.client;

import com.google.gson.Gson;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaPackets;

public final class CharaClientConfig {
    public enum CharaMetaIntensity {
        FULL, SOFT, COMPETITIVE
    }

    private record Settings(CharaMetaIntensity intensity) {}
    private static final Gson JSON = new Gson();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("noellesroles/chara_client.json");
    private static CharaMetaIntensity mode = load();

    private static CharaMetaIntensity load() {
        try {
            if (Files.exists(FILE)) {
                var settings = JSON.fromJson(Files.readString(FILE), Settings.class);
                if (settings != null && settings.intensity != null) return settings.intensity;
            }
        } catch (IOException | RuntimeException e) {
            Noellesroles.LOGGER.warn("读取 Chara 演出设置失败", e);
        }
        return CharaMetaIntensity.FULL;
    }

    public static String label() {
        return net.minecraft.network.chat.Component.translatable("hud.noellesroles.chara.intensity."
                + mode.name().toLowerCase(java.util.Locale.ROOT)).getString();
    }
    public static boolean full() { return mode == CharaMetaIntensity.FULL; }
    public static boolean enabled() { return mode != CharaMetaIntensity.COMPETITIVE; }

    static void syncHeartbeat() {
        if (Minecraft.getInstance().getConnection() != null)
            ClientPlayNetworking.send(new CharaPackets.HeartbeatPreference(enabled()));
    }

    public static void cycle() {
        var modes = CharaMetaIntensity.values();
        setMode(modes[(mode.ordinal() + 1) % modes.length], false);
    }

    public static void setMode(CharaMetaIntensity next, boolean fromInteractive) {
        var old = mode;
        if (next == null || next == old) return;
        mode = next;
        if ((old == CharaMetaIntensity.COMPETITIVE) != (next == CharaMetaIntensity.COMPETITIVE)) syncHeartbeat();
        if (!enabled()) CharaMusicClient.stopInRoundMusic();
        if (!full()) CharaDialogueOverlay.clearWatchingHeart();
        try {
            Files.createDirectories(FILE.getParent());
            Files.writeString(FILE, JSON.toJson(new Settings(mode)));
        } catch (IOException | SecurityException e) {
            Noellesroles.LOGGER.warn("保存 Chara 演出设置失败", e);
        }
        if (next == CharaMetaIntensity.FULL) CharaDialogueOverlay.onReturnedToFull();
        else if (next == CharaMetaIntensity.COMPETITIVE && fromInteractive)
            CharaDialogueOverlay.onForcedCompetitive();
        else if (!fromInteractive) CharaDialogueOverlay.intensityChanged();
        CharaWindowMeta.refreshTitle(net.minecraft.client.Minecraft.getInstance());
    }
}
