package io.wifi.starrailexpress.network;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.game.data.MapConfig;
import io.wifi.starrailexpress.game.data.MapConfig.MapEntry;
import io.wifi.starrailexpress.game.data.ServerMapConfig;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;

public record SyncMapConfigPayload(List<MapEntry> maps, int offset, boolean last) implements CustomPacketPayload {
    public static final Type<SyncMapConfigPayload> ID = new Type<>(ResourceLocation.fromNamespaceAndPath(SRE.MOD_ID, "sync_map_config"));
    public static final StreamCodec<FriendlyByteBuf, SyncMapConfigPayload> CODEC =
            StreamCodec.ofMember(SyncMapConfigPayload::encode, SyncMapConfigPayload::decode);

    // 即使每个字符占 3 字节，一批也小于 1 MiB。普通列表只发送一包。
    private static final int BATCH_SIZE = 128;
    private static final int MAX_NAME = 256;
    private static final int MAX_DESCRIPTION = 1024;
    private static final int MAX_COLOR = 64;

    static List<SyncMapConfigPayload> batches(List<MapEntry> entries) {
        List<MapEntry> maps = entries.stream().filter(MapEntry::hasValidId).toList();
        if (maps.isEmpty()) return List.of(new SyncMapConfigPayload(List.of(), 0, true));
        List<SyncMapConfigPayload> result = new ArrayList<>();
        for (int start = 0; start < maps.size(); start += BATCH_SIZE) {
            int end = Math.min(start + BATCH_SIZE, maps.size());
            result.add(new SyncMapConfigPayload(maps.subList(start, end), start, end == maps.size()));
        }
        return result;
    }

    private void encode(FriendlyByteBuf buf) {
        buf.writeInt(maps.size());
        for (MapEntry map : maps) {
            buf.writeUtf(map.getId(), MapEntry.MAX_ID_CHARS);
            buf.writeUtf(MapDisplayInfo.clampUtf(map.getDisplayName(), MAX_NAME), MAX_NAME);
            buf.writeUtf(MapDisplayInfo.clampUtf(map.getDescription(), MAX_DESCRIPTION), MAX_DESCRIPTION);
            buf.writeBoolean(map.canSelect);
            buf.writeUtf(MapDisplayInfo.clampUtf(map.getColorStr(), MAX_COLOR), MAX_COLOR);
        }
        if (offset != 0 || !last) {
            buf.writeVarInt(offset);
            buf.writeBoolean(last);
        }
    }

    private static SyncMapConfigPayload decode(FriendlyByteBuf buf) {
        int size = buf.readInt();
        if (size < 0 || size > buf.readableBytes() / 5) {
            throw new io.netty.handler.codec.DecoderException("Invalid map count: " + size);
        }
        List<MapEntry> maps = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            MapEntry entry = new MapEntry();
            entry.id = buf.readUtf(MapEntry.MAX_ID_CHARS);
            entry.displayName = buf.readUtf(MAX_NAME);
            entry.description = buf.readUtf(MAX_DESCRIPTION);
            entry.canSelect = buf.readBoolean();
            entry.color = buf.readUtf(MAX_COLOR);
            maps.add(entry);
        }
        return buf.isReadable() ? new SyncMapConfigPayload(maps, buf.readVarInt(), buf.readBoolean())
                : new SyncMapConfigPayload(maps, 0, true);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }

    public static void sendToPlayer(ServerPlayer player) {
        for (var batch : batches(ServerMapConfig.getInstance(player.server).getMaps())) {
            ServerPlayNetworking.send(player, batch);
        }
    }

    public static void sendToAllPlayers() {
        var batches = batches(ServerMapConfig.getInstance(SRE.SERVER).getMaps());
        for (ServerPlayer player : PlayerLookup.all(SRE.SERVER)) {
            for (var batch : batches) ServerPlayNetworking.send(player, batch);
        }
    }

    @Environment(EnvType.CLIENT)
    public static void registerReceiver() {
        List<MapEntry> pending = new ArrayList<>();
        ClientPlayNetworking.registerGlobalReceiver(ID, (payload, context) -> {
            if (payload.offset == 0) pending.clear();
            if (payload.offset != pending.size()) return;
            pending.addAll(payload.maps);
            if (payload.last) {
                MapConfig.getInstance().maps = List.copyOf(pending);
                pending.clear();
            }
        });
    }
}
