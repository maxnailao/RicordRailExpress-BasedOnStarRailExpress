package io.wifi.starrailexpress.api.replay;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.replay.event.ReplayEventsSavedCallback;
import io.wifi.starrailexpress.api.replay.event.ReplayEventsSavingCallback;
import net.minecraft.Util;
import net.minecraft.server.MinecraftServer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayDeque;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

public final class ReplayStorage {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String REPLAY_FILE_NAME = "game_replay.json";

    private final MinecraftServer server;
    private final Path replayFile;
    private final ArrayDeque<PendingSave> pendingSaves = new ArrayDeque<>();

    private record PendingSave(CompletableFuture<Path> staged, List<ReplayTimelineEvent> events) {}

    public ReplayStorage(MinecraftServer server) {
        this.server = server;
        this.replayFile = server.getServerDirectory().resolve(REPLAY_FILE_NAME);
    }

    public Path save(GameReplayData data, List<ReplayTimelineEvent> events) throws IOException {
        flush();
        ReplayEventsSavingCallback.EVENT.invoker().onReplayEventsSaving(events);
        publish(stage(data), events);
        return replayFile;
    }

    void saveAsync(GameReplayData data, List<ReplayTimelineEvent> events) {
        ReplayEventsSavingCallback.EVENT.invoker().onReplayEventsSaving(events);
        GameReplayData snapshot = data.snapshot();
        PendingSave previous = pendingSaves.peekLast();
        var ready = previous == null ? CompletableFuture.completedFuture(null) : previous.staged();
        var staged = ready.handleAsync((ignored, error) -> {
            try {
                return stage(snapshot);
            } catch (IOException exception) {
                throw new CompletionException(exception);
            }
        }, Util.ioPool());
        pendingSaves.addLast(new PendingSave(staged, List.copyOf(events)));
        staged.whenComplete((path, error) -> server.execute(this::publishCompleted));
    }

    void flush() {
        while (!pendingSaves.isEmpty()) {
            pendingSaves.getFirst().staged().handle((path, error) -> null).join();
            publishCompleted();
        }
    }

    private void publishCompleted() {
        while (!pendingSaves.isEmpty() && pendingSaves.getFirst().staged().isDone()) {
            PendingSave save = pendingSaves.removeFirst();
            try {
                publish(save.staged().join(), save.events());
            } catch (IOException | RuntimeException exception) {
                SRE.LOGGER.error("Failed to save game replay", exception);
            }
        }
    }

    private Path stage(GameReplayData data) throws IOException {
        Path temporary = Files.createTempFile(replayFile.toAbsolutePath().getParent(), "game-replay-", ".tmp");
        try (var writer = Files.newBufferedWriter(temporary)) {
            GSON.toJson(data, writer);
        } catch (IOException | RuntimeException exception) {
            try {
                Files.deleteIfExists(temporary);
            } catch (IOException cleanupError) {
                exception.addSuppressed(cleanupError);
            }
            throw exception;
        }
        return temporary;
    }

    private void publish(Path temporary, List<ReplayTimelineEvent> events) throws IOException {
        try {
            Files.move(temporary, replayFile, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException exception) {
            try {
                Files.deleteIfExists(temporary);
            } catch (IOException cleanupError) {
                exception.addSuppressed(cleanupError);
            }
            throw exception;
        }
        ReplayEventsSavedCallback.EVENT.invoker().onReplayEventsSaved(replayFile, events);
        SRE.LOGGER.info("Game replay saved to {}", replayFile.toAbsolutePath());
    }
}
