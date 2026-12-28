package org.agmas.noellesroles.game.roles.neutral.chara.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.Noellesroles;

final class CharaSoulFile {
    private static final Path FILE = FabricLoader.getInstance().getConfigDir()
            .resolve("noellesroles/system_information_962.dat");

    static boolean missing() { return Files.notExists(FILE); }

    static void update(boolean write, String name, long time) {
        try {
            if (write) {
                Files.createDirectories(FILE.getParent());
                Files.writeString(FILE, "Greetings, " + name
                        + ".\nThe world was restored. Your SOUL is mine.\n" + Instant.ofEpochMilli(time) + "\n=)\n");
            } else Files.deleteIfExists(FILE);
        } catch (IOException | SecurityException e) {
            Noellesroles.LOGGER.warn("Chara 962", e);
            var player = Minecraft.getInstance().player;
            if (player != null) player.displayClientMessage(Component.translatable("message.noellesroles.chara.io"), false);
        }
    }
}
