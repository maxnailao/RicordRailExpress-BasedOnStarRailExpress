package org.agmas.noellesroles.game.roles.neutral.chara.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.Noellesroles;

public final class CharaSoulFile {
    public enum Status { OK, MISSING, EMPTIED, EDITED }
    private static long checkedAtMs;
    private static boolean cachedExists;
    private static final Path FILE = FabricLoader.getInstance().getConfigDir()
            .resolve("noellesroles/system_information_962.dat");

    static boolean missing() { return Files.notExists(FILE); }

    public static boolean existsLocal() {
        long now = System.nanoTime() / 1_000_000L;
        if (checkedAtMs == 0 || now - checkedAtMs >= 2000L) {
            cachedExists = Files.exists(FILE);
            checkedAtMs = now;
        }
        return cachedExists;
    }

    static String expectedContent(String name, long time) {
        return "Greetings, " + name
                + ".\nThe world was restored. Your SOUL is mine.\n"
                + Instant.ofEpochMilli(time) + "\n=)\n";
    }

    static Status inspect(String name, long time) {
        try {
            if (Files.notExists(FILE)) return Status.MISSING;
            if (Files.size(FILE) > 65536L) return Status.EDITED;
            String content = Files.readString(FILE, java.nio.charset.StandardCharsets.UTF_8)
                    .replace("\r\n", "\n");
            if (content.trim().isEmpty()) return Status.EMPTIED;
            if (time > 0) return content.equals(expectedContent(name, time)) ? Status.OK : Status.EDITED;
            String prefix = "Greetings, " + name + ".\nThe world was restored. Your SOUL is mine.\n";
            return content.startsWith(prefix) && content.endsWith("\n=)\n") ? Status.OK : Status.EDITED;
        } catch (IOException | SecurityException e) {
            return Status.EDITED;
        }
    }

    static void update(boolean write, String name, long time) {
        try {
            if (write) {
                Files.createDirectories(FILE.getParent());
                Files.writeString(FILE, expectedContent(name, time), java.nio.charset.StandardCharsets.UTF_8);
            } else Files.deleteIfExists(FILE);
            checkedAtMs = 0;
        } catch (IOException | SecurityException e) {
            Noellesroles.LOGGER.warn("Chara 962", e);
            var player = Minecraft.getInstance().player;
            if (player != null) player.displayClientMessage(Component.translatable("message.noellesroles.chara.io"), false);
        }
    }
}
