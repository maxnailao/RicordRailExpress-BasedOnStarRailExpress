import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.PushbackInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.GZIPInputStream;

/**
 * Ricord Rail Express 本地玩家数据 -> MySQL 一键迁移工具（零外部依赖，仅需 Java 21 + MySQL JDBC 驱动）。
 *
 * 迁移范围：
 *   1) <world>/playerdata/<uuid>.dat（必要时自动从 <uuid>.dat_old 救回被空库覆盖的职业卡） -> data_key = "backpack"
 *   2) config/sre_pass/players/<uuid>.pass.json                                          -> data_key = "battle_pass"
 *   3) config/sre_pass/players/<uuid>.voucher.json                                       -> data_key = "gilded_voucher"
 *
 * 默认安全策略：
 *   - 自动读取 config/starrailexpress.json 中的 MySQL 连接参数与 server.properties 中的 level-name；
 *   - MySQL 中不存在该记录 -> INSERT；
 *   - MySQL 中存在但为空背包（全 0 卡）且本地有非零卡 -> UPDATE 覆盖救回；
 *   - MySQL 中已存在非空记录 -> 默认跳过不覆盖（加 --overwrite 可强制覆盖）。
 */
public final class SreLocalToMysqlMigrator {

    private static final Pattern TABLE_PREFIX_PATTERN = Pattern.compile("[A-Za-z0-9_]*");
    private static final Pattern USERCACHE_ENTRY = Pattern.compile(
            "\"name\"\\s*:\\s*\"([^\"]+)\"\\s*,\\s*\"uuid\"\\s*:\\s*\"([0-9a-fA-F\\-]{36})\"");
    private static final Pattern USERCACHE_ENTRY_REV = Pattern.compile(
            "\"uuid\"\\s*:\\s*\"([0-9a-fA-F\\-]{36})\"\\s*,\\s*\"name\"\\s*:\\s*\"([^\"]+)\"");

    private record CardCounts(int killer, int civilian, int neutral, int neutralKiller, int selfSelect) {
        int totalFaction() {
            return killer + civilian + neutral + neutralKiller;
        }

        int totalAll() {
            return totalFaction() + selfSelect;
        }
    }

    private record MigrationItem(UUID uuid, String playerName, String dataKey, String payloadJson,
                                 long createdAt, long updatedAt, String sourceTag, CardCounts cards) {
    }

    private static final class DbConfig {
        String host = "127.0.0.1";
        int port = 3306;
        String database = "starrailexpress";
        String username = "root";
        String password = "";
        String tablePrefix = "sre_";
        boolean useSsl = false;
    }

    public static void main(String[] args) {
        try {
            run(args);
        } catch (Exception e) {
            System.err.println("\n[错误] 迁移过程发生异常: " + e.getMessage());
            e.printStackTrace(System.err);
            System.exit(1);
        }
    }

    private static void run(String[] args) throws Exception {
        Path serverDir = Paths.get(".").toAbsolutePath().normalize();
        boolean dryRun = false;
        boolean interactive = false;
        boolean overwrite = false;
        String overrideHost = null;
        Integer overridePort = null;
        String overrideDb = null;
        String overrideUser = null;
        String overridePass = null;
        String overridePrefix = null;
        String overrideWorld = null;

        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--server-dir" -> serverDir = Paths.get(requireArg(args, ++i, "--server-dir")).toAbsolutePath().normalize();
                case "--world-dir" -> overrideWorld = requireArg(args, ++i, "--world-dir");
                case "--dry-run" -> dryRun = true;
                case "--interactive" -> interactive = true;
                case "--overwrite" -> overwrite = true;
                case "--host" -> overrideHost = requireArg(args, ++i, "--host");
                case "--port" -> overridePort = Integer.parseInt(requireArg(args, ++i, "--port"));
                case "--db" -> overrideDb = requireArg(args, ++i, "--db");
                case "--user" -> overrideUser = requireArg(args, ++i, "--user");
                case "--password" -> overridePass = requireArg(args, ++i, "--password");
                case "--prefix" -> overridePrefix = requireArg(args, ++i, "--prefix");
                case "--help", "-h" -> {
                    printHelp();
                    return;
                }
                default -> {
                    System.err.println("未知参数: " + args[i]);
                    printHelp();
                    System.exit(2);
                }
            }
        }

        System.out.println("============================================================");
        System.out.println("  Ricord Rail Express 本地数据 -> MySQL 一键搬家工具");
        System.out.println("============================================================");
        System.out.println("服务端目录: " + serverDir);
        System.out.println("运行模式  : " + (dryRun ? "仅扫描预览 (--dry-run，不写数据库)" : "正式导入 MySQL")
                + (overwrite ? " [强制覆盖模式]" : " [安全模式：不覆盖已有非空数据]"));

        DbConfig db = loadDbConfig(serverDir);
        if (overrideHost != null) db.host = overrideHost;
        if (overridePort != null) db.port = overridePort;
        if (overrideDb != null) db.database = overrideDb;
        if (overrideUser != null) db.username = overrideUser;
        if (overridePass != null) db.password = overridePass;
        if (overridePrefix != null) db.tablePrefix = overridePrefix;

        String tableName = sanitizeTablePrefix(db.tablePrefix) + "player_sync_data";
        Path worldDir = overrideWorld != null
                ? Paths.get(overrideWorld).toAbsolutePath().normalize()
                : detectWorldDir(serverDir);
        Path playerDataDir = worldDir.resolve("playerdata");
        Path passPlayersDir = serverDir.resolve("config").resolve("sre_pass").resolve("players");

        System.out.println("目标数据库: " + db.host + ":" + db.port + "/" + db.database + " (表: " + tableName + ", 用户: " + db.username + ")");
        System.out.println("玩家存档目录: " + playerDataDir);
        System.out.println("通行证目录  : " + passPlayersDir);

        Map<UUID, String> names = loadUserCache(serverDir.resolve("usercache.json"));

        List<MigrationItem> backpackItems = scanBackpacks(playerDataDir, names);
        List<MigrationItem> passItems = scanPassJsonDir(passPlayersDir, ".pass.json", "battle_pass", names);
        List<MigrationItem> voucherItems = scanPassJsonDir(passPlayersDir, ".voucher.json", "gilded_voucher", names);

        printScanSummary(backpackItems, passItems, voucherItems);

        List<MigrationItem> all = new ArrayList<>();
        all.addAll(backpackItems);
        all.addAll(passItems);
        all.addAll(voucherItems);

        if (all.isEmpty()) {
            System.out.println("\n[提示] 未扫描到任何可迁移的本地玩家数据。请检查是否在正确的服务端根目录运行！");
            return;
        }

        if (dryRun) {
            System.out.println("\n[预览结束] 以上数据尚未写入 MySQL。确认无误后去掉 --dry-run 再运行即可正式导入。");
            return;
        }

        if (interactive) {
            System.out.print("\n请核对上面的人数和职业卡数量。确认导入到 MySQL 请输入 Y 并回车（其他键取消）: ");
            System.out.flush();
            java.io.BufferedReader br = new java.io.BufferedReader(
                    new java.io.InputStreamReader(System.in, StandardCharsets.UTF_8));
            String line = br.readLine();
            if (line == null || !line.trim().equalsIgnoreCase("Y")) {
                System.out.println("已取消导入，未对数据库做任何修改。");
                return;
            }
        }

        importToMysql(db, tableName, all, overwrite);
    }

    private static void printHelp() {
        System.out.println("用法: java -cp \"sre-local-to-mysql-migrator.jar;mods/mysql-connector-j-8.4.0-fabric.jar\" SreLocalToMysqlMigrator [选项]");
        System.out.println("选项:");
        System.out.println("  --server-dir <目录>   MC 服务端根目录（默认当前目录）");
        System.out.println("  --world-dir <目录>    手动指定世界目录（默认读 server.properties 的 level-name）");
        System.out.println("  --dry-run             仅扫描预览，不写入数据库");
        System.out.println("  --overwrite           强制覆盖 MySQL 中已存在的非空记录");
        System.out.println("  --host / --port / --db / --user / --password / --prefix  手动覆盖数据库配置");
    }

    private static String requireArg(String[] args, int idx, String flag) {
        if (idx >= args.length) {
            throw new IllegalArgumentException("参数 " + flag + " 缺少值");
        }
        return args[idx];
    }

    private static DbConfig loadDbConfig(Path serverDir) {
        DbConfig cfg = new DbConfig();
        Path configFile = serverDir.resolve("config").resolve("starrailexpress.json");
        if (!Files.isRegularFile(configFile)) {
            Path alt = serverDir.resolve("config").resolve("starrailexpress-config.json");
            if (Files.isRegularFile(alt)) {
                configFile = alt;
            }
        }
        if (!Files.isRegularFile(configFile)) {
            System.out.println("[提示] 未找到 " + configFile + "，将使用默认 MySQL 配置（可用命令行参数覆盖）。");
            return cfg;
        }
        try {
            String json = Files.readString(configFile, StandardCharsets.UTF_8);
            String host = readJsonString(json, "mysqlSyncHost");
            Integer port = readJsonInt(json, "mysqlSyncPort");
            String database = readJsonString(json, "mysqlSyncDatabase");
            String user = readJsonString(json, "mysqlSyncUsername");
            String pass = readJsonString(json, "mysqlSyncPassword");
            String prefix = readJsonString(json, "mysqlSyncTablePrefix");
            Boolean useSsl = readJsonBoolean(json, "mysqlSyncUseSsl");
            if (host != null && !host.isBlank()) cfg.host = host;
            if (port != null && port > 0) cfg.port = port;
            if (database != null && !database.isBlank()) cfg.database = database;
            if (user != null && !user.isBlank()) cfg.username = user;
            if (pass != null) cfg.password = pass;
            if (prefix != null && !prefix.isBlank()) cfg.tablePrefix = prefix;
            if (useSsl != null) cfg.useSsl = useSsl;
            System.out.println("已读取配置文件: " + configFile);
        } catch (IOException e) {
            System.out.println("[警告] 读取配置文件失败: " + e.getMessage());
        }
        return cfg;
    }

    private static Path detectWorldDir(Path serverDir) {
        String levelName = "world";
        Path propsFile = serverDir.resolve("server.properties");
        if (Files.isRegularFile(propsFile)) {
            Properties props = new Properties();
            try (InputStream in = Files.newInputStream(propsFile)) {
                props.load(in);
                String val = props.getProperty("level-name");
                if (val != null && !val.isBlank()) {
                    levelName = val.trim();
                }
            } catch (IOException ignored) {
            }
        }
        return serverDir.resolve(levelName);
    }

    private static Map<UUID, String> loadUserCache(Path usercacheFile) {
        Map<UUID, String> map = new HashMap<>();
        if (!Files.isRegularFile(usercacheFile)) {
            return map;
        }
        try {
            String raw = Files.readString(usercacheFile, StandardCharsets.UTF_8);
            Matcher m1 = USERCACHE_ENTRY.matcher(raw);
            while (m1.find()) {
                try {
                    map.put(UUID.fromString(m1.group(2)), m1.group(1));
                } catch (IllegalArgumentException ignored) {
                }
            }
            Matcher m2 = USERCACHE_ENTRY_REV.matcher(raw);
            while (m2.find()) {
                try {
                    map.putIfAbsent(UUID.fromString(m2.group(1)), m2.group(2));
                } catch (IllegalArgumentException ignored) {
                }
            }
        } catch (IOException ignored) {
        }
        return map;
    }

    // =========================================================================
    // 扫描本地数据
    // =========================================================================

    private static List<MigrationItem> scanBackpacks(Path playerDataDir, Map<UUID, String> names) throws IOException {
        List<MigrationItem> items = new ArrayList<>();
        if (!Files.isDirectory(playerDataDir)) {
            System.out.println("[提示] 玩家存档目录不存在，跳过职业卡扫描: " + playerDataDir);
            return items;
        }

        Set<UUID> uuids = new LinkedHashSet<>();
        try (Stream<Path> stream = Files.list(playerDataDir)) {
            for (Path path : stream.toList()) {
                String fn = path.getFileName().toString();
                String base = null;
                if (fn.endsWith(".dat")) {
                    base = fn.substring(0, fn.length() - 4);
                } else if (fn.endsWith(".dat_old")) {
                    base = fn.substring(0, fn.length() - 8);
                }
                if (base != null) {
                    try {
                        uuids.add(UUID.fromString(base));
                    } catch (IllegalArgumentException ignored) {
                    }
                }
            }
        }

        long now = System.currentTimeMillis();
        for (UUID uuid : uuids) {
            Path datFile = playerDataDir.resolve(uuid + ".dat");
            Path oldFile = playerDataDir.resolve(uuid + ".dat_old");

            String datJson = Files.isRegularFile(datFile) ? extractBackpackStateJson(datFile) : null;
            String oldJson = Files.isRegularFile(oldFile) ? extractBackpackStateJson(oldFile) : null;

            CardCounts datCards = datJson != null ? parseCardCounts(datJson) : new CardCounts(0, 0, 0, 0, 0);
            CardCounts oldCards = oldJson != null ? parseCardCounts(oldJson) : new CardCounts(0, 0, 0, 0, 0);

            String chosenJson;
            CardCounts chosenCards;
            Path chosenFile;
            String sourceTag;

            // 若 .dat 里的职业卡已经变成 0，而 .dat_old 里还有非零职业卡，自动从 .dat_old 救回！
            if (datCards.totalAll() == 0 && oldCards.totalAll() > 0 && oldJson != null) {
                chosenJson = oldJson;
                chosenCards = oldCards;
                chosenFile = oldFile;
                sourceTag = ".dat_old(自动救回)";
            } else if (datJson != null && isMeaningfulBackpack(datJson, datCards)) {
                chosenJson = datJson;
                chosenCards = datCards;
                chosenFile = datFile;
                sourceTag = ".dat";
            } else if (oldJson != null && isMeaningfulBackpack(oldJson, oldCards)) {
                chosenJson = oldJson;
                chosenCards = oldCards;
                chosenFile = oldFile;
                sourceTag = ".dat_old";
            } else {
                continue;
            }

            long mtime = now;
            try {
                mtime = Files.getLastModifiedTime(chosenFile).toMillis();
            } catch (IOException ignored) {
            }
            Long firstJoinAt = readJsonLong(chosenJson, "firstJoinAt");
            long createdAt = (firstJoinAt != null && firstJoinAt > 0L) ? Math.min(firstJoinAt, mtime) : mtime;
            long updatedAt = Math.max(now, mtime);
            String playerName = names.getOrDefault(uuid, uuid.toString().substring(0, 8));
            items.add(new MigrationItem(uuid, playerName, "backpack", chosenJson, createdAt, updatedAt, sourceTag, chosenCards));
        }

        items.sort(Comparator.comparingInt((MigrationItem it) -> it.cards().totalAll()).reversed());
        return items;
    }

    private static List<MigrationItem> scanPassJsonDir(Path dir, String suffix, String dataKey, Map<UUID, String> names)
            throws IOException {
        List<MigrationItem> items = new ArrayList<>();
        if (!Files.isDirectory(dir)) {
            return items;
        }
        long now = System.currentTimeMillis();
        try (Stream<Path> stream = Files.list(dir)) {
            for (Path path : stream.toList()) {
                if (!Files.isRegularFile(path)) continue;
                String fn = path.getFileName().toString();
                if (!fn.endsWith(suffix)) continue;
                String rawUuid = fn.substring(0, fn.length() - suffix.length());
                UUID uuid;
                try {
                    uuid = UUID.fromString(rawUuid);
                } catch (IllegalArgumentException ignored) {
                    continue;
                }
                String json = Files.readString(path, StandardCharsets.UTF_8).trim();
                if (json.isEmpty() || !json.startsWith("{")) continue;
                long mtime = now;
                try {
                    mtime = Files.getLastModifiedTime(path).toMillis();
                } catch (IOException ignored) {
                }
                String playerName = names.getOrDefault(uuid, uuid.toString().substring(0, 8));
                items.add(new MigrationItem(uuid, playerName, dataKey, json, mtime, Math.max(now, mtime), fn, null));
            }
        }
        return items;
    }

    private static void printScanSummary(List<MigrationItem> backpacks,
                                         List<MigrationItem> passes,
                                         List<MigrationItem> vouchers) {
        int totalFaction = 0;
        int totalSelf = 0;
        int rescuedOld = 0;
        int playersWithCards = 0;
        for (MigrationItem it : backpacks) {
            if (it.cards() != null) {
                totalFaction += it.cards().totalFaction();
                totalSelf += it.cards().selfSelect();
                if (it.cards().totalAll() > 0) playersWithCards++;
            }
            if (it.sourceTag().contains("dat_old")) rescuedOld++;
        }

        System.out.println("\n---------------------- 扫描结果汇总 ----------------------");
        System.out.printf("职业卡/背包 (backpack)      : %d 名玩家（持有卡 %d 人，合计阵营卡 %d 张、自选卡 %d 张）%n",
                backpacks.size(), playersWithCards, totalFaction, totalSelf);
        if (rescuedOld > 0) {
            System.out.printf("  * 其中自动从 .dat_old 救回 : %d 名玩家！%n", rescuedOld);
        }
        System.out.printf("赛季通行证 (battle_pass)    : %d 名玩家%n", passes.size());
        System.out.printf("曜金券     (gilded_voucher) : %d 名玩家%n", vouchers.size());

        if (!backpacks.isEmpty()) {
            System.out.println("\n[职业卡持有人前 30 名预览]");
            int limit = Math.min(30, backpacks.size());
            for (int i = 0; i < limit; i++) {
                MigrationItem it = backpacks.get(i);
                CardCounts c = it.cards();
                if (c.totalAll() == 0 && i >= 10) break;
                System.out.printf("  %2d. %-18s 杀:%2d 民:%2d 中:%2d 杀中:%2d 自选:%2d  [%s]%n",
                        i + 1, it.playerName(), c.killer(), c.civilian(), c.neutral(),
                        c.neutralKiller(), c.selfSelect(), it.sourceTag());
            }
        }
        System.out.println("----------------------------------------------------------");
    }

    // =========================================================================
    // 写入 MySQL
    // =========================================================================

    private static void importToMysql(DbConfig db, String tableName, List<MigrationItem> items, boolean overwrite)
            throws SQLException {
        String url = "jdbc:mysql://" + db.host + ":" + db.port + "/" + db.database
                + "?useUnicode=true&characterEncoding=utf8&serverTimezone=UTC&allowPublicKeyRetrieval=true&useSSL="
                + db.useSsl + "&connectTimeout=8000&socketTimeout=15000";

        System.out.println("\n正在连接 MySQL: " + db.host + ":" + db.port + "/" + db.database + " ...");
        try (Connection conn = DriverManager.getConnection(url, db.username, db.password)) {
            ensureSchema(conn, tableName);
            conn.setAutoCommit(false);

            String selectSql = "SELECT payload_json, record_version FROM " + tableName
                    + " WHERE player_uuid = ? AND data_key = ?";
            String insertSql = "INSERT INTO " + tableName
                    + " (player_uuid, data_key, payload_json, updated_at, record_version, created_at, updated_by) "
                    + "VALUES (?, ?, ?, ?, 1, ?, 'local_migrator')";
            String updateSql = "UPDATE " + tableName
                    + " SET payload_json = ?, updated_at = GREATEST(updated_at, ?), "
                    + "record_version = record_version + 1, updated_by = 'local_migrator' "
                    + "WHERE player_uuid = ? AND data_key = ?";

            int inserted = 0;
            int updated = 0;
            int skipped = 0;

            try (PreparedStatement sel = conn.prepareStatement(selectSql);
                 PreparedStatement ins = conn.prepareStatement(insertSql);
                 PreparedStatement upd = conn.prepareStatement(updateSql)) {
                for (MigrationItem item : items) {
                    sel.setString(1, item.uuid().toString());
                    sel.setString(2, item.dataKey());
                    String existingPayload = null;
                    boolean exists = false;
                    try (ResultSet rs = sel.executeQuery()) {
                        if (rs.next()) {
                            exists = true;
                            existingPayload = rs.getString("payload_json");
                        }
                    }

                    if (!exists) {
                        ins.setString(1, item.uuid().toString());
                        ins.setString(2, item.dataKey());
                        ins.setString(3, item.payloadJson());
                        ins.setLong(4, item.updatedAt());
                        ins.setLong(5, item.createdAt());
                        ins.executeUpdate();
                        inserted++;
                    } else {
                        boolean dbBackpackEmptyAndLocalHasCards =
                                "backpack".equals(item.dataKey())
                                        && item.cards() != null
                                        && item.cards().totalAll() > 0
                                        && parseCardCounts(existingPayload == null ? "" : existingPayload).totalAll() == 0;
                        if (overwrite || dbBackpackEmptyAndLocalHasCards) {
                            upd.setString(1, item.payloadJson());
                            upd.setLong(2, item.updatedAt());
                            upd.setString(3, item.uuid().toString());
                            upd.setString(4, item.dataKey());
                            upd.executeUpdate();
                            updated++;
                            if (dbBackpackEmptyAndLocalHasCards && !overwrite) {
                                System.out.printf("  [覆盖空库记录救回] %s (%s) 职业卡已恢复%n",
                                        item.playerName(), item.uuid());
                            }
                        } else {
                            skipped++;
                        }
                    }
                }
            }

            conn.commit();
            System.out.println("\n================ 导入成功！ ================");
            System.out.printf("新写入记录 : %d 条%n", inserted);
            System.out.printf("更新/救回  : %d 条%n", updated);
            System.out.printf("跳过已存在 : %d 条%n", skipped);
            System.out.println("============================================");
            System.out.println("下一步：把 config/starrailexpress.json 里的 \"mysqlPlayerSyncEnabled\" 改为 true，重启开服即可！");
        }
    }

    private static void ensureSchema(Connection connection, String tableName) throws SQLException {
        String ddl = "CREATE TABLE IF NOT EXISTS " + tableName + " ("
                + "player_uuid CHAR(36) NOT NULL,"
                + "data_key VARCHAR(64) NOT NULL,"
                + "payload_json LONGTEXT NOT NULL,"
                + "updated_at BIGINT NOT NULL,"
                + "record_version BIGINT NOT NULL DEFAULT 1,"
                + "created_at BIGINT NOT NULL DEFAULT 0,"
                + "updated_by VARCHAR(64) NOT NULL DEFAULT 'game_server',"
                + "PRIMARY KEY (player_uuid, data_key),"
                + "KEY idx_updated_at (updated_at),"
                + "KEY idx_data_key_updated_at (data_key, updated_at),"
                + "KEY idx_player_uuid_updated_at (player_uuid, updated_at)"
                + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci";
        try (Statement st = connection.createStatement()) {
            st.execute(ddl);
        }
    }

    private static String sanitizeTablePrefix(String rawPrefix) {
        String prefix = rawPrefix == null ? "" : rawPrefix.trim();
        if (!TABLE_PREFIX_PATTERN.matcher(prefix).matches() || prefix.isEmpty()) {
            return "sre_";
        }
        return prefix;
    }

    // =========================================================================
    // 内置标准 NBT 解析器（仅提取 cardinal_components -> backpack StateJson）
    // =========================================================================

    private static String extractBackpackStateJson(Path datFile) {
        try (InputStream raw = new BufferedInputStream(Files.newInputStream(datFile))) {
            PushbackInputStream pb = new PushbackInputStream(raw, 2);
            int b1 = pb.read();
            int b2 = pb.read();
            if (b1 < 0 || b2 < 0) return null;
            pb.unread(b2);
            pb.unread(b1);
            InputStream effective = (b1 == 0x1F && b2 == 0x8B) ? new GZIPInputStream(pb) : pb;
            try (DataInputStream in = new DataInputStream(new BufferedInputStream(effective))) {
                int rootType = in.readUnsignedByte();
                if (rootType != 10) return null; // TAG_Compound
                in.readUTF(); // root name
                Map<String, String> found = new LinkedHashMap<>();
                scanRootCompound(in, found);
                for (Map.Entry<String, String> e : found.entrySet()) {
                    if (e.getKey().toLowerCase(Locale.ROOT).contains("backpack")) {
                        return e.getValue();
                    }
                }
                return found.isEmpty() ? null : found.values().iterator().next();
            }
        } catch (IOException e) {
            System.out.println("[警告] 读取玩家存档失败 " + datFile.getFileName() + ": " + e.getMessage());
            return null;
        }
    }

    private static void scanRootCompound(DataInputStream in, Map<String, String> found) throws IOException {
        while (true) {
            int type = in.readUnsignedByte();
            if (type == 0) return;
            String name = in.readUTF();
            if (type == 10 && "cardinal_components".equals(name)) {
                scanCardinalComponents(in, found);
            } else {
                skipTagPayload(in, type);
            }
        }
    }

    private static void scanCardinalComponents(DataInputStream in, Map<String, String> found) throws IOException {
        while (true) {
            int type = in.readUnsignedByte();
            if (type == 0) return;
            String compKey = in.readUTF();
            if (type == 10) {
                String stateJson = scanComponentForStateJson(in);
                if (stateJson != null && !stateJson.isBlank()) {
                    found.put(compKey, stateJson);
                }
            } else {
                skipTagPayload(in, type);
            }
        }
    }

    private static String scanComponentForStateJson(DataInputStream in) throws IOException {
        String stateJson = null;
        while (true) {
            int type = in.readUnsignedByte();
            if (type == 0) return stateJson;
            String fieldName = in.readUTF();
            if (type == 8 && "StateJson".equals(fieldName)) {
                stateJson = in.readUTF();
            } else {
                skipTagPayload(in, type);
            }
        }
    }

    private static void skipTagPayload(DataInputStream in, int type) throws IOException {
        switch (type) {
            case 0 -> {}
            case 1 -> skipExact(in, 1);
            case 2 -> skipExact(in, 2);
            case 3, 5 -> skipExact(in, 4);
            case 4, 6 -> skipExact(in, 8);
            case 7 -> {
                int len = in.readInt();
                if (len < 0) throw new IOException("Invalid TAG_Byte_Array len: " + len);
                skipExact(in, len);
            }
            case 8 -> in.readUTF();
            case 9 -> {
                int elemType = in.readUnsignedByte();
                int len = in.readInt();
                if (len < 0) throw new IOException("Invalid TAG_List len: " + len);
                for (int i = 0; i < len; i++) {
                    skipTagPayload(in, elemType);
                }
            }
            case 10 -> {
                while (true) {
                    int childType = in.readUnsignedByte();
                    if (childType == 0) break;
                    in.readUTF();
                    skipTagPayload(in, childType);
                }
            }
            case 11 -> {
                int len = in.readInt();
                if (len < 0) throw new IOException("Invalid TAG_Int_Array len: " + len);
                skipExact(in, (long) len * 4L);
            }
            case 12 -> {
                int len = in.readInt();
                if (len < 0) throw new IOException("Invalid TAG_Long_Array len: " + len);
                skipExact(in, (long) len * 8L);
            }
            default -> throw new IOException("Unknown NBT tag type: " + type);
        }
    }

    private static void skipExact(DataInputStream in, long bytes) throws IOException {
        long remaining = bytes;
        while (remaining > 0) {
            long skipped = in.skip(remaining);
            if (skipped <= 0) {
                if (in.read() < 0) throw new EOFException("Unexpected EOF while skipping NBT");
                remaining--;
            } else {
                remaining -= skipped;
            }
        }
    }

    // =========================================================================
    // 轻量 JSON 字段提取（零依赖）
    // =========================================================================

    private static boolean isMeaningfulBackpack(String json, CardCounts c) {
        if (c.totalAll() > 0) return true;
        Boolean migrated = readJsonBoolean(json, "migrated");
        Integer mask = readJsonInt(json, "levelRewardMask");
        Long firstJoin = readJsonLong(json, "firstJoinAt");
        Long version = readJsonLong(json, "version");
        return Boolean.TRUE.equals(migrated)
                || (mask != null && mask != 0)
                || (firstJoin != null && firstJoin > 0L)
                || (version != null && version > 0L);
    }

    private static CardCounts parseCardCounts(String json) {
        if (json == null || json.isBlank()) {
            return new CardCounts(0, 0, 0, 0, 0);
        }
        String cardsObj = extractJsonObject(json, "cards");
        int killer = cardsObj == null ? 0 : Math.max(0, orZero(readJsonInt(cardsObj, "KILLER")));
        int civilian = cardsObj == null ? 0 : Math.max(0, orZero(readJsonInt(cardsObj, "CIVILIAN")));
        int neutral = cardsObj == null ? 0 : Math.max(0, orZero(readJsonInt(cardsObj, "NEUTRAL")));
        int neutralKiller = cardsObj == null ? 0 : Math.max(0, orZero(readJsonInt(cardsObj, "NEUTRAL_FOR_KILLER")));
        int selfSelect = Math.max(0, orZero(readJsonInt(json, "selfSelectCards")));
        return new CardCounts(killer, civilian, neutral, neutralKiller, selfSelect);
    }

    private static int orZero(Integer v) {
        return v == null ? 0 : v;
    }

    private static String extractJsonObject(String json, String key) {
        Matcher m = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*\\{").matcher(json);
        if (!m.find()) return null;
        int start = m.end() - 1;
        int depth = 0;
        boolean inStr = false;
        boolean esc = false;
        for (int i = start; i < json.length(); i++) {
            char ch = json.charAt(i);
            if (inStr) {
                if (esc) esc = false;
                else if (ch == '\\') esc = true;
                else if (ch == '"') inStr = false;
            } else {
                if (ch == '"') inStr = true;
                else if (ch == '{') depth++;
                else if (ch == '}') {
                    depth--;
                    if (depth == 0) {
                        return json.substring(start, i + 1);
                    }
                }
            }
        }
        return null;
    }

    private static String readJsonString(String json, String key) {
        Matcher m = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*\"").matcher(json);
        if (!m.find()) return null;
        StringBuilder sb = new StringBuilder();
        boolean esc = false;
        for (int i = m.end(); i < json.length(); i++) {
            char ch = json.charAt(i);
            if (esc) {
                switch (ch) {
                    case 'n' -> sb.append('\n');
                    case 'r' -> sb.append('\r');
                    case 't' -> sb.append('\t');
                    case 'b' -> sb.append('\b');
                    case 'f' -> sb.append('\f');
                    case 'u' -> {
                        if (i + 4 < json.length()) {
                            sb.append((char) Integer.parseInt(json.substring(i + 1, i + 5), 16));
                            i += 4;
                        }
                    }
                    default -> sb.append(ch);
                }
                esc = false;
            } else if (ch == '\\') {
                esc = true;
            } else if (ch == '"') {
                return sb.toString();
            } else {
                sb.append(ch);
            }
        }
        return null;
    }

    private static Integer readJsonInt(String json, String key) {
        Long val = readJsonLong(json, key);
        return val == null ? null : val.intValue();
    }

    private static Long readJsonLong(String json, String key) {
        Matcher m = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*(-?\\d+)").matcher(json);
        if (!m.find()) return null;
        try {
            return Long.parseLong(m.group(1));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Boolean readJsonBoolean(String json, String key) {
        Matcher m = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*(true|false)").matcher(json);
        if (!m.find()) return null;
        return Boolean.parseBoolean(m.group(1));
    }
}
