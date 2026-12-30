package io.wifi.starrailexpress.leaderboard;

import java.util.UUID;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.io.IOException;

/** Standalone test with Gson and Java 21, no Minecraft server or network required. */
public class RoundTransferTest {
    public static void main(String[] args) throws Exception {
        UUID player = UUID.randomUUID(), bot = UUID.randomUUID();
        RoundReport report = new RoundReport();
        report.join(player, "Tester");
        report.join(bot, "12345");
        report.kill(UUID.randomUUID());
        report.game(bot);
        report.game(player);
        report.game(player);
        report.kill(player);
        report.kill(player);
        report.mistake(player);
        long at = java.time.Instant.parse("2026-12-31T16:00:00Z").toEpochMilli();
        var reports = report.settle(at, "map", "LOOSE_END");
        var rank = reports.getAsJsonObject("leaderboard");
        for (String board : List.of("games","kills","xiaonao")) {
            var rows = rank.getAsJsonArray(board);
            assert rows.size() == 1;
            var row = rows.get(0).getAsJsonObject();
            assert row.get("uuid").getAsString().equals(player.toString());
            assert row.get("value").getAsInt() == (board.equals("kills") ? 2 : 1);
        }
        assert !report.settle(at, "map", "NO_PLAYER").has("match");
        assert reports.getAsJsonObject("lottery/play").getAsJsonArray("players").size() == 1;
        var id = rank.get("roundId");
        Path dir = Files.createTempDirectory("outbox");
        var failure = (java.util.function.BiConsumer<Path, Exception>) (file, e) -> { throw new AssertionError(e); };
        new RoundOutbox(dir).enqueue(reports);
        var sent = new ArrayList<String>();
        int pending = new RoundOutbox(dir).drain((route, body) -> {
            assert body.get("roundId").equals(id);
            sent.add(route);
            return route.equals("match") ? RoundOutbox.Result.CONFIRMED : RoundOutbox.Result.UNAVAILABLE;
        }, failure);
        assert pending == 1 && sent.size() == 3;
        sent.clear();
        pending = new RoundOutbox(dir).drain((route, body) -> {
            assert body.get("roundId").equals(id);
            sent.add(route);
            return RoundOutbox.Result.CONFIRMED;
        }, failure);
        assert pending == 0 && sent.equals(List.of("leaderboard", "lottery/play"));
        RoundOutbox queue = new RoundOutbox(dir);
        queue.enqueue(reports);
        var second = new RoundReport();
        second.join(player, "Tester");
        second.game(player);
        queue.enqueue(second.settle(at + 1, "map", "KILLERS"));
        sent.clear();
        pending = queue.drain((route, body) -> {
            if (route.equals("leaderboard") && body.get("roundId").equals(id)) return RoundOutbox.Result.REJECTED;
            sent.add(route);
            return RoundOutbox.Result.CONFIRMED;
        }, (file, e) -> { assert e instanceof IOException; });
        assert pending == 1 && sent.size() == 5 && sent.contains("leaderboard");
        assert queue.drain((route, body) -> RoundOutbox.Result.CONFIRMED, failure) == 0;
        Files.delete(dir);
        String old = "https://182-92-91-152.sslip.io/sre-api/leaderboard";
        assert WebsiteEndpoints.sibling(old,"match").equals("https://39.96.202.48/sre-api/match");
        String custom = "https://example.com/sre-api/leaderboard";
        assert WebsiteEndpoints.resolve(custom).equals(custom);
        if (args.length > 0) Files.writeString(Path.of(args[0]), reports.toString());
        System.out.println("PASS round events, UUID, partial ACK, restart, endpoint migration");
    }
}
