package io.wifi.starrailexpress.leaderboard;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;

/** One atomic file per round. Only the network worker drains, and the server thread adds new files. */
final class RoundOutbox {
    enum Result { CONFIRMED, REJECTED, UNAVAILABLE }
    private static final List<String> ROUTES = List.of("leaderboard", "match", "lottery/play");
    private final Path dir;

    RoundOutbox(Path dir) { this.dir = dir; }

    void enqueue(JsonObject reports) throws IOException {
        if (reports.size() == 0) return;
        JsonObject play = reports.getAsJsonObject("lottery/play");
        Files.createDirectories(dir);
        write(dir.resolve(play.get("endedAt").getAsLong() + "-" + play.get("roundId").getAsString() + ".json"), reports);
    }

    private static void write(Path path, JsonObject reports) throws IOException {
        Path temp = path.resolveSibling(path.getFileName() + ".tmp");
        try (FileChannel channel = FileChannel.open(temp, StandardOpenOption.CREATE, StandardOpenOption.WRITE,
                StandardOpenOption.TRUNCATE_EXISTING)) {
            ByteBuffer data = StandardCharsets.UTF_8.encode(reports.toString());
            while (data.hasRemaining()) channel.write(data);
            channel.force(true);
        }
        Files.move(temp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
    }

    int drain(BiFunction<String, JsonObject, Result> send, BiConsumer<Path, Exception> failure) throws IOException {
        if (!Files.isDirectory(dir)) return 0;
        Set<String> failed = new HashSet<>();
        int pending = 0;
        try (var files = Files.list(dir)) {
            for (Path path : files.filter(f -> f.toString().endsWith(".json")).sorted().toList()) {
                try {
                    JsonObject reports = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
                    if (reports.size() == 0 || !ROUTES.containsAll(reports.keySet()))
                        throw new IOException("Invalid round file");
                    for (String route : ROUTES) {
                        if (!reports.has(route) || failed.contains(route)) continue;
                        Result result = send.apply(route, reports.getAsJsonObject(route));
                        if (result != Result.CONFIRMED) {
                            // A rejected individual payload must not prevent newer rounds from reaching this route.
                            if (result == Result.UNAVAILABLE) failed.add(route);
                            else failure.accept(path, new IOException("Rejected " + route));
                            continue;
                        }
                        reports.remove(route);
                        if (reports.size() == 0) Files.delete(path);
                        else write(path, reports);
                    }
                    if (reports.size() > 0) pending++;
                } catch (Exception e) {
                    pending++;
                    failure.accept(path, e);
                }
            }
        }
        return pending;
    }
}
