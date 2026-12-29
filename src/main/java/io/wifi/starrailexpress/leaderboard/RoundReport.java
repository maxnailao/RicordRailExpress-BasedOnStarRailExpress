package io.wifi.starrailexpress.leaderboard;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Server thread only. No references to mutable players or career totals survive settlement. */
final class RoundReport {
    private static final Set<String> NO_WINNER = Set.of("NOT_MODIFY", "NONE", "NO_PLAYER");
    private final String id = UUID.randomUUID().toString();
    private final Map<UUID, Score> participants = new LinkedHashMap<>();

    private static final class Score {
        final String name;
        int games, kills, mistakes;

        Score(String name) { this.name = name; }

        void append(JsonArray target, UUID uuid, int value) {
            if (value == 0) return;
            JsonObject row = new JsonObject();
            row.addProperty("uuid", uuid.toString());
            row.addProperty("name", name);
            row.addProperty("value", value);
            target.add(row);
        }
    }

    void join(UUID uuid, String name) {
        if (name != null && !name.isBlank() && !name.matches("[0-9]{1,16}"))
            participants.putIfAbsent(uuid, new Score(name));
    }

    void game(UUID uuid) { participants.computeIfPresent(uuid, (key, score) -> { score.games = 1; return score; }); }
    void kill(UUID uuid) { participants.computeIfPresent(uuid, (key, score) -> { score.kills++; return score; }); }
    void mistake(UUID uuid) { participants.computeIfPresent(uuid, (key, score) -> { score.mistakes++; return score; }); }

    JsonObject settle(long at, String mapId, String winner) {
        JsonObject reports = new JsonObject();
        if (participants.isEmpty()) return reports;
        JsonArray games = new JsonArray(), kills = new JsonArray(), mistakes = new JsonArray(), names = new JsonArray();
        participants.forEach((uuid, score) -> {
            score.append(games, uuid, score.games);
            score.append(kills, uuid, score.kills);
            score.append(mistakes, uuid, score.mistakes);
            names.add(score.name);
        });
        if (games.size() + kills.size() + mistakes.size() > 0) {
            JsonObject rank = new JsonObject();
            rank.addProperty("roundId", id);
            rank.addProperty("generatedAt", at);
            rank.addProperty("mode", "round");
            rank.add("games", games);
            rank.add("kills", kills);
            rank.add("xiaonao", mistakes);
            reports.add("leaderboard", rank);
        }
        if (mapId != null && !mapId.isBlank() && winner != null && !winner.isBlank() && !NO_WINNER.contains(winner)) {
            JsonObject match = new JsonObject();
            match.addProperty("roundId", id);
            match.addProperty("endedAt", at);
            match.addProperty("mapId", mapId);
            match.addProperty("winner", winner);
            reports.add("match", match);
        }
        JsonObject lottery = new JsonObject();
        lottery.addProperty("roundId", id);
        lottery.addProperty("endedAt", at);
        lottery.add("players", names);
        reports.add("lottery/play", lottery);
        return reports;
    }
}
