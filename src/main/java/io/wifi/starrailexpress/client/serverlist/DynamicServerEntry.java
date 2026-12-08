package io.wifi.starrailexpress.client.serverlist;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.multiplayer.ServerSelectionList;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.status.ServerStatus;

import java.net.UnknownHostException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 多人游戏界面里由官网清单生成的服务器行。
 *
 * <p>它不是 OnlineServerEntry，所以原版的编辑/删除/Shift 排序不会作用到它，
 * 也不会误写 servers.dat；加入逻辑由 JoinMultiplayerScreen mixin 接管。</p>
 *
 * <p>右上角显示 Server List Ping 返回的在线人数/上限（x/x）；原始 ID 不再展示。</p>
 */
public final class DynamicServerEntry extends ServerSelectionList.Entry {
    private static final ExecutorService PING_EXECUTOR = Executors.newFixedThreadPool(4, runnable -> {
        Thread thread = new Thread(runnable, "SRE-ServerPing");
        thread.setDaemon(true);
        return thread;
    });

    private final ServerSelectionList list;
    private final JoinMultiplayerScreen screen;
    private final ServerDirectoryEntry server;
    private final ServerData serverData;
    private volatile int online = -1;
    private volatile int max = -1;
    private boolean pingStarted;
    private long lastPingAt;
    private long lastClickTime;

    public DynamicServerEntry(ServerSelectionList list, JoinMultiplayerScreen screen, ServerDirectoryEntry server) {
        this.list = list;
        this.screen = screen;
        this.server = server;
        this.serverData = new ServerData(server.name(), server.address(), ServerData.Type.OTHER);
    }

    public ServerDirectoryEntry server() {
        return server;
    }

    public void join() {
        if (server.isMaintenance()) {
            return;
        }
        try {
            ServerAddress address = ServerAddress.parseString(server.address());
            ConnectScreen.startConnecting(screen, Minecraft.getInstance(), address, serverData, false, null);
        } catch (Throwable throwable) {
            // 地址来自远端清单，解析失败时静默忽略，避免把客户端主线程带崩
        }
    }

    private void startPingIfNeeded() {
        long now = Util.getMillis();
        if (pingStarted && now - lastPingAt < 30_000L) {
            return;
        }
        pingStarted = true;
        lastPingAt = now;
        PING_EXECUTOR.execute(() -> {
            try {
                screen.getPinger().pingServer(serverData, this::readPing, this::readPing);
            } catch (UnknownHostException exception) {
                readPing();
            } catch (Throwable throwable) {
                readPing();
            }
        });
    }

    private void readPing() {
        ServerStatus.Players players = serverData.players;
        if (players != null) {
            online = players.online();
            max = players.max();
        } else {
            online = -1;
            max = -1;
        }
    }

    @Override
    public void render(GuiGraphics graphics, int index, int top, int left, int width, int height,
                       int mouseX, int mouseY, boolean hovering, float partialTick) {
        startPingIfNeeded();

        boolean selected = list.getSelected() == this;
        if (selected) {
            graphics.fill(left - 2, top - 2, left + width + 2, top + height + 2, 0x66483A20);
        } else if (hovering) {
            graphics.fill(left - 2, top - 2, left + width + 2, top + height + 2, 0x22FFFFFF);
        }

        Minecraft minecraft = Minecraft.getInstance();
        int textLeft = left + 4;
        int nameTop = top + 3;

        String count = online >= 0 && max >= 0 ? online + "/" + max : "—/—";
        int countColor = online >= 0 && max >= 0 ? 0xFF72C17B : 0xFF9E8B6E;
        int countWidth = minecraft.font.width(count);
        int countLeft = left + width - countWidth - 4;
        graphics.drawString(minecraft.font, count, countLeft, nameTop, countColor, false);

        String name = minecraft.font.plainSubstrByWidth(server.name(), Math.max(0, width - countWidth - 14));
        graphics.drawString(minecraft.font, name, textLeft, nameTop, 0xFFFFF4DC, false);

        String tag = server.isMaintenance()
                ? translate("sre.server_directory.maintenance", "维护中")
                : (server.isMainGroup()
                ? translate("sre.server_directory.main", "主服")
                : translate("sre.server_directory.official", "官方"));
        String secondLine = server.address() + "  ·  " + tag;
        graphics.drawString(minecraft.font, minecraft.font.plainSubstrByWidth(secondLine, Math.max(0, width - 8)),
                textLeft, nameTop + 11, 0xFF9E8B6E, false);

        if (!server.description().isBlank()) {
            String description = minecraft.font.plainSubstrByWidth(server.description(), Math.max(0, width - 8));
            graphics.drawString(minecraft.font, description, textLeft, nameTop + 22, 0xFFC8B898, false);
        }
    }

    private static String translate(String key, String fallback) {
        String value = Component.translatable(key).getString();
        return value.equals(key) ? fallback : value;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) {
            return false;
        }
        screen.setSelected(this);
        if (server.isMaintenance()) {
            return true;
        }
        long now = Util.getMillis();
        if (now - lastClickTime < 250L) {
            join();
        }
        lastClickTime = now;
        return true;
    }

    @Override
    public Component getNarration() {
        return Component.literal(server.name() + "，" + server.address());
    }

    @Override
    public void close() {
    }
}
