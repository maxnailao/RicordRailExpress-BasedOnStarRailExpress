package io.wifi.starrailexpress.content.command;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.backpack.BackpackManager;
import io.wifi.starrailexpress.backpack.BackpackState;
import io.wifi.starrailexpress.content.mail.OfflineMailService;
import io.wifi.starrailexpress.progression.ProgressionState.FactionCardType;
import net.exmo.sre.sync.MysqlPlayerDataStore;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;
import java.util.zip.GZIPInputStream;

/**
 * {@code /sre:cards [天数]} —— 离线统计最近 N 天登录过的玩家各自持有的职业卡数量。
 *
 * <p>为什么需要这条命令：{@code BackpackManager} 的数据是「玩家在线时加载进内存」的，
 * 服务器没人时内存里是空的。这里直接绕过内存：
 * <ul>
 *   <li>开了 MySQL 玩家数据同步 → 直接从 {@link MysqlPlayerDataStore} 读 {@code backpack} 分区；</li>
 *   <li>没开 → 读 {@code world/playerdata/<uuid>.dat} 里的 {@code StateJson}。</li>
 * </ul>
 *
 * <p>「最近 N 天登录过」用 playerdata 文件的修改时间近似（每次下线都会写盘）。
 * 结果写一份 CSV 到服务端根目录，聊天栏只播报汇总和前几名。
 *
 * <p>权限 2。扫描在后台线程执行，不卡主线程。
 */
public final class OfflineCardsCommand {

    private static final Gson GSON = new GsonBuilder().create();
    /** 聊天栏最多播报多少人（完整名单在 CSV 里） */
    private static final int CHAT_TOP = 25;
    private static final DateTimeFormatter TIME_FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault());
    private static final DateTimeFormatter FILE_FMT =
            DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneId.systemDefault());

    /** 后台扫描用的执行器：每条任务一个守护线程，不拖住关服 */
    private static final java.util.concurrent.Executor EXECUTOR = runnable -> {
        Thread thread = new Thread(runnable, "sre-offline-cards");
        thread.setDaemon(true);
        thread.start();
    };

    private OfflineCardsCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("sre:cards")
                .requires(source -> source.hasPermission(2))
                .executes(ctx -> run(ctx.getSource(), 14))
                .then(Commands.argument("days", IntegerArgumentType.integer(1, 365))
                        .executes(ctx -> run(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "days")))));
    }

    private record Row(String name, String uuid, long lastSeen,
            int killer, int civilian, int neutral, int neutralKiller, int selfSelect) {
        int total() {
            return killer + civilian + neutral + neutralKiller;
        }
    }

    private static int run(CommandSourceStack source, int days) {
        MinecraftServer server = source.getServer();
        long cutoff = System.currentTimeMillis() - days * 24L * 60L * 60L * 1000L;
        boolean mysql = SREConfig.instance().mysqlPlayerSyncEnabled && MysqlPlayerDataStore.isAvailable();

        source.sendSuccess(() -> net.minecraft.network.chat.Component.literal(
                "§7[职业卡统计] 开始扫描最近 " + days + " 天的玩家（数据源："
                        + (mysql ? "MySQL" : "本地玩家存档") + "），完成后会在这里播报…"), false);

        CompletableFuture.runAsync(() -> {
            List<Row> rows;
            int scanned;
            int noData = 0;
            Path csv = null;
            String failReason = null;
            try {
                Map<UUID, Long> candidates = recentPlayerFiles(server, cutoff);
                scanned = candidates.size();
                Map<UUID, String> names = OfflineMailService.knownPlayers(server);

                rows = new ArrayList<>();
                for (Map.Entry<UUID, Long> e : candidates.entrySet()) {
                    UUID uuid = e.getKey();
                    // 在线的直接读内存（最准），离线的才去翻存储
                    ServerPlayer online = server.getPlayerList().getPlayer(uuid);
                    BackpackState state;
                    if (online != null) {
                        state = new BackpackState();
                        state.cards.putAll(BackpackManager.getCards(online));
                        state.selfSelectCards = BackpackManager.getSelfSelectCount(online);
                    } else {
                        String stateJson = mysql ? loadFromMysql(uuid) : loadFromPlayerData(server, uuid);
                        if (stateJson == null || stateJson.isBlank()) {
                            noData++;
                            continue;
                        }
                        state = parse(stateJson);
                        if (state == null) {
                            noData++;
                            continue;
                        }
                    }
                    String name = names.getOrDefault(uuid, uuid.toString().substring(0, 8));
                    rows.add(new Row(name, uuid.toString(), e.getValue(),
                            state.cards.getOrDefault(FactionCardType.KILLER, 0),
                            state.cards.getOrDefault(FactionCardType.CIVILIAN, 0),
                            state.cards.getOrDefault(FactionCardType.NEUTRAL, 0),
                            state.cards.getOrDefault(FactionCardType.NEUTRAL_FOR_KILLER, 0),
                            state.selfSelectCards));
                }
                rows.sort(Comparator.comparingInt(Row::total).reversed());
                csv = writeCsv(server, rows, days);
            } catch (RuntimeException | IOException exception) {
                SRE.LOGGER.error("[职业卡统计] 扫描失败", exception);
                failReason = exception.getMessage();
                rows = List.of();
                scanned = 0;
            }

            final int scannedFinal = scanned;
            final int noDataFinal = noData;
            final List<Row> rowsFinal = rows;
            final Path csvFinal = csv;
            final String failFinal = failReason;

            server.execute(() -> {
                if (failFinal != null) {
                    source.sendFailure(net.minecraft.network.chat.Component.literal(
                            "§c[职业卡统计] 扫描失败：" + failFinal));
                    return;
                }
                int withCards = (int) rowsFinal.stream().filter(r -> r.total() > 0 || r.selfSelect() > 0).count();
                int sum = rowsFinal.stream().mapToInt(Row::total).sum();
                int sumSelf = rowsFinal.stream().mapToInt(Row::selfSelect).sum();
                source.sendSuccess(() -> net.minecraft.network.chat.Component.literal(
                        "§a[职业卡统计] 最近 " + days + " 天玩家 " + scannedFinal + " 人，"
                                + "有数据的 " + rowsFinal.size() + " 人（无记录 " + noDataFinal + "），"
                                + "其中持有卡的 " + withCards + " 人；"
                                + "合计阵营卡 " + sum + " 张、自选卡 " + sumSelf + " 张"), false);

                int top = Math.min(CHAT_TOP, rowsFinal.size());
                for (int i = 0; i < top; i++) {
                    Row r = rowsFinal.get(i);
                    if (r.total() == 0 && r.selfSelect() == 0) {
                        break;
                    }
                    String line = String.format("§e%2d. §f%-16s §7杀%2d 民%2d 中%2d 杀中%2d §d自选%2d §7共 %2d",
                            i + 1, r.name(), r.killer(), r.civilian(), r.neutral(),
                            r.neutralKiller(), r.selfSelect(), r.total());
                    source.sendSuccess(() -> net.minecraft.network.chat.Component.literal(line), false);
                }
                if (csvFinal != null) {
                    source.sendSuccess(() -> net.minecraft.network.chat.Component.literal(
                            "§7完整结果已写入：" + csvFinal.toAbsolutePath()), false);
                }
            });
        }, EXECUTOR);

        return 1;
    }

    /** 最近 N 天内写过存档的玩家：uuid -> 最后写入时间 */
    private static Map<UUID, Long> recentPlayerFiles(MinecraftServer server, long cutoff) throws IOException {
        Map<UUID, Long> out = new LinkedHashMap<>();
        Path dir = server.getWorldPath(LevelResource.PLAYER_DATA_DIR);
        if (!Files.isDirectory(dir)) {
            return out;
        }
        try (Stream<Path> stream = Files.list(dir)) {
            for (Path path : stream.toList()) {
                String name = path.getFileName().toString();
                if (!name.endsWith(".dat")) {
                    continue;
                }
                try {
                    UUID uuid = UUID.fromString(name.substring(0, name.length() - 4));
                    long mtime = Files.getLastModifiedTime(path).toMillis();
                    if (mtime >= cutoff) {
                        out.put(uuid, mtime);
                    }
                } catch (IllegalArgumentException | IOException ignored) {
                    // 不是玩家存档或读不到时间，跳过
                }
            }
        }
        return out;
    }

    private static String loadFromMysql(UUID uuid) {
        try {
            Map<String, MysqlPlayerDataStore.SyncRecord> records =
                    MysqlPlayerDataStore.loadBatchAsync(uuid, List.of(BackpackManager.PART)).join();
            MysqlPlayerDataStore.SyncRecord record = records.get(BackpackManager.PART);
            return record == null ? null : record.payload();
        } catch (RuntimeException exception) {
            SRE.LOGGER.debug("[职业卡统计] 读取 MySQL 失败 {}", uuid, exception);
            return null;
        }
    }

    /** 从玩家存档里挖出背包组件的 StateJson */
    private static String loadFromPlayerData(MinecraftServer server, UUID uuid) {
        Path file = server.getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(uuid + ".dat");
        if (!Files.isRegularFile(file)) {
            return null;
        }
        try (InputStream raw = Files.newInputStream(file);
                DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(raw)))) {
            CompoundTag root = NbtIo.read(in, NbtAccounter.unlimitedHeap());
            if (root == null) {
                return null;
            }
            // CCA 组件挂在 cardinal_components 下，键名形如 starrailexpress:backpack_persistence
            if (!root.contains("cardinal_components", CompoundTag.TAG_COMPOUND)) {
                return null;
            }
            CompoundTag components = root.getCompound("cardinal_components");
            for (String key : components.getAllKeys()) {
                if (!components.contains(key, CompoundTag.TAG_COMPOUND)) {
                    continue;
                }
                CompoundTag component = components.getCompound(key);
                if (component.contains("StateJson", CompoundTag.TAG_STRING)) {
                    return component.getString("StateJson");
                }
            }
            return null;
        } catch (IOException | RuntimeException exception) {
            SRE.LOGGER.debug("[职业卡统计] 读取玩家存档失败 {}", uuid, exception);
            return null;
        }
    }

    private static BackpackState parse(String json) {
        try {
            BackpackState state = GSON.fromJson(json, BackpackState.class);
            return state == null ? null : state.normalized();
        } catch (RuntimeException exception) {
            return null;
        }
    }

    private static Path writeCsv(MinecraftServer server, List<Row> rows, int days) throws IOException {
        Path out = server.getServerDirectory()
                .resolve("sre-cards-" + days + "d-" + FILE_FMT.format(Instant.now()) + ".csv");
        StringBuilder sb = new StringBuilder();
        sb.append("name,uuid,last_seen,killer,civilian,neutral,neutral_for_killer,self_select,total\n");
        for (Row r : rows) {
            sb.append(csv(r.name())).append(',')
                    .append(csv(r.uuid())).append(',')
                    .append(csv(TIME_FMT.format(Instant.ofEpochMilli(r.lastSeen())))).append(',')
                    .append(r.killer()).append(',')
                    .append(r.civilian()).append(',')
                    .append(r.neutral()).append(',')
                    .append(r.neutralKiller()).append(',')
                    .append(r.selfSelect()).append(',')
                    .append(r.total()).append('\n');
        }
        Files.writeString(out, sb.toString(), StandardCharsets.UTF_8);
        return out;
    }

    private static String csv(String raw) {
        if (raw == null) {
            return "";
        }
        if (raw.indexOf(',') < 0 && raw.indexOf('"') < 0 && raw.indexOf('\n') < 0) {
            return raw;
        }
        return '"' + raw.replace("\"", "\"\"") + '"';
    }
}
