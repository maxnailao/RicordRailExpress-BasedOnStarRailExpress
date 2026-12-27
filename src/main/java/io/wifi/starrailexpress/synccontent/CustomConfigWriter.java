package io.wifi.starrailexpress.synccontent;

import com.google.gson.Gson;
import io.wifi.starrailexpress.SRE;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/** 只在序列化及文件关闭成功后替换编辑文件。 */
public final class CustomConfigWriter {
    private CustomConfigWriter() {}

    public static boolean save(Path file, Gson gson, Object config) {
        Path temp = null;
        try {
            Files.createDirectories(file.getParent());
            temp = Files.createTempFile(file.getParent(), file.getFileName().toString(), ".tmp");
            try (var writer = Files.newBufferedWriter(temp)) {
                gson.toJson(config, writer);
            }
            try {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ex) {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
            }
            return true;
        } catch (Exception ex) {
            SRE.LOGGER.error("Failed to save {}", file, ex);
            return false;
        } finally {
            if (temp != null) {
                try {
                    Files.deleteIfExists(temp);
                } catch (java.io.IOException ex) {
                    SRE.LOGGER.warn("Failed to remove {}", temp, ex);
                }
            }
        }
    }
}
