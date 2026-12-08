package io.wifi.starrailexpress.server;

import net.minecraft.server.MinecraftServer;

/**
 * 游戏内软人数上限（不修改 server.properties / PlayerList 的真实 maxPlayers）。
 *
 * <p>只影响两件事：</p>
 * <ul>
 *   <li>新玩家登录时，在线人数达到软上限就按“服务器已满”拒绝；</li>
 *   <li>服务器列表 ping 的 max 字段显示软上限，所以客户端/网站显示 x/软上限。</li>
 * </ul>
 *
 * <p>软上限不能高于服务器当前真实上限；设置为 -1 表示不限制，恢复使用真实上限。</p>
 */
public final class ServerSoftCap {
    private static volatile int cap = -1;

    private ServerSoftCap() {
    }

    public static boolean isActive() {
        return cap >= 0;
    }

    public static int configuredCap() {
        return cap;
    }

    /**
     * 实际生效的上限：软上限和服务器当前真实上限取较小值。
     */
    public static int effectiveCap(MinecraftServer server) {
        int actual = server == null ? 0 : server.getMaxPlayers();
        int value = cap;
        return value < 0 ? actual : Math.min(value, actual);
    }

    /**
     * @return false 表示值非法或高于服务器真实上限
     */
    public static boolean set(MinecraftServer server, int value) {
        if (server == null) {
            return false;
        }
        int actual = server.getMaxPlayers();
        if (value < 0 || value > actual) {
            return false;
        }
        cap = value;
        server.invalidateStatus();
        return true;
    }

    public static void reset(MinecraftServer server) {
        cap = -1;
        if (server != null) {
            server.invalidateStatus();
        }
    }
}
