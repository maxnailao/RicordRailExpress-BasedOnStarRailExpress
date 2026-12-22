package io.wifi.starrailexpress.game.data;

import com.google.gson.Gson;
import com.google.gson.annotations.SerializedName;

import net.minecraft.core.BlockPos;

import java.util.ArrayList;
import java.util.List;

public class MapConfig {
    public static final Gson gson = new Gson();
    public static MapConfig instance;

    @SerializedName("maps")
    public List<MapEntry> maps;

    public static class MapEntry {
        public static final int MAX_ID_CHARS = 256;

        public static boolean hasValidId(MapEntry entry) {
            return entry != null && !entry.getId().isBlank() && entry.id.length() <= MAX_ID_CHARS;
        }

        @SerializedName("id")
        public String id;

        @SerializedName("displayName")
        public String displayName;

        /**
         * 最小容纳人数要求。-1忽略
         */
        @SerializedName("mincount")
        public int minCount = -1;

        /**
         * 最大可容纳人数。-1忽略
         */
        @SerializedName("maxcount")
        public int maxCount = -1;

        @SerializedName("canSelect")
        public boolean canSelect = true;

        /**
         * 地图进入投票候选池的相对权重。缺省为 1，0 或负数表示不参与随机抽取。
         */
        @SerializedName("weight")
        public int weight = 1;

        @SerializedName("description")
        public String description;

        @SerializedName("color")
        public String color;

        // 支持的游戏模式列表（如 "repairmode", "murder" 等），为空表示支持所有模式。不包含namespace，只包含path
        @SerializedName("gameModes")
        public List<String> gameModes = new ArrayList<>();

        @SerializedName("werewolf")
        public WerewolfConfig werewolf;

        // 用于运行时转换颜色值
        public transient int parsedColor;

        public MapEntry(String id, String displayName, String description, String color, int maxCount) {
            this.id = id;
            this.displayName = displayName;
            this.description = description;
            this.color = color;
            this.parsedColor = parseColor(color);
            this.maxCount = maxCount;
        }

        // 为Gson反序列化添加无参构造函数
        public MapEntry() {
        }

        public String getId() {
            return id != null ? id : "";
        }

        public String getDisplayName() {
            return displayName != null ? displayName : "";
        }

        public String getDescription() {
            return description != null ? description : "";
        }

        public int getColor() {
            if (parsedColor == 0) {
                parsedColor = parseColor(color);
            }
            return parsedColor;
        }

        public int parseColor(String colorStr) {
            if (colorStr != null && colorStr.startsWith("0x")) {
                try {
                    return (int) Long.parseLong(colorStr.substring(2), 16);
                } catch (NumberFormatException e) {
                    return 0xFFFFFFFF; // 默认白色
                }
            }
            return 0xFFFFFFFF; // 默认白色
        }

        public boolean isSupportedGameMode(String gameModePath) {
            if (gameModePath == null || gameModes == null || gameModes.isEmpty() || gameModes.getFirst().isBlank())
                return true;
            return gameModes.contains(gameModePath);
        }

        // Getter方法用于序列化
        public String getColorStr() {
            return color != null ? color : "0xFFFFFFFF";
        }
    }

    /**
     * 狼人杀模式配置
     */
    public static class WerewolfConfig {
        /** 座位坐标映射："1"~"12" -> 坐标 */
        @SerializedName("seats")
        public java.util.Map<String, Pos> seats = new java.util.HashMap<>();
    }

    public static class Pos {
        @SerializedName("x")
        public int x;
        @SerializedName("y")
        public int y;
        @SerializedName("z")
        public int z;

        public Pos() {
        }

        public Pos(int x, int y, int z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }

        public BlockPos toBlockPos() {
            return new BlockPos(x, y, z);
        }

        public static Pos from(BlockPos pos) {
            return new Pos(pos.getX(), pos.getY(), pos.getZ());
        }
    }

    public List<MapEntry> getMaps() {
        return maps;
    }

    public static synchronized MapConfig getInstance() {
        if (instance == null) {
            instance = loadConfig();
        }
        return instance;
    }

    public static synchronized void reload() {
        instance = loadConfig();
    }

    public static MapConfig loadConfig() {
        // 直接显示默认配置
        return createDefaultConfig();
    }

    public static MapConfig createDefaultConfig() {
        MapConfig config = new MapConfig();
        config.maps = java.util.Arrays.asList(
                new MapEntry("random",
                        "gui.sre.map_selector.random",
                        "gui.sre.map_selector.random.desc",
                        "0xFF4CC9F0", 100));
        return config;
    }

    public MapEntry getMapById(String id) {
        if (maps != null) {
            for (MapEntry entry : maps) {
                if (entry.getId().equals(id)) {
                    return entry;
                }
            }
        }
        return null;
    }
}
