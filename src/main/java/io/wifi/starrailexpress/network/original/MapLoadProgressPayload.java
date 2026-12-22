package io.wifi.starrailexpress.network.original;

import io.wifi.starrailexpress.SRE;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.Nullable;

/** 当前世界的地图加载阶段与已完成工作量。 */
public record MapLoadProgressPayload(String mapId, int stage, int current, int total, boolean active)
        implements CustomPacketPayload {
    public static final int STAGE_DISPATCH = 0;
    public static final int STAGE_CHUNKS = 1;
    public static final int STAGE_BLOCKS = 2;
    public static final int STAGE_ENTERING = 3;
    public static final Type<MapLoadProgressPayload> ID = new Type<>(SRE.id("map_load_progress"));
    public static final StreamCodec<FriendlyByteBuf, MapLoadProgressPayload> CODEC =
            StreamCodec.of(MapLoadProgressPayload::write, MapLoadProgressPayload::read);

    public MapLoadProgressPayload {
        mapId = mapId == null ? "" : mapId.substring(0, Math.min(96, mapId.length()));
        stage = Math.clamp(stage, STAGE_DISPATCH, STAGE_ENTERING);
        current = Math.max(0, current);
        total = Math.max(0, total);
    }

    private static void write(FriendlyByteBuf buf, MapLoadProgressPayload payload) {
        buf.writeUtf(payload.mapId, 96);
        buf.writeVarInt(payload.stage);
        buf.writeVarInt(payload.current);
        buf.writeVarInt(payload.total);
        buf.writeBoolean(payload.active);
    }

    private static MapLoadProgressPayload read(FriendlyByteBuf buf) {
        return new MapLoadProgressPayload(buf.readUtf(96), buf.readVarInt(), buf.readVarInt(),
                buf.readVarInt(), buf.readBoolean());
    }

    @Override
    public Type<MapLoadProgressPayload> type() {
        return ID;
    }

    public static void broadcast(@Nullable ServerLevel level, @Nullable String mapId, int stage,
                                 int current, int total, boolean active) {
        if (level == null) return;
        var payload = new MapLoadProgressPayload(mapId, stage, current, total, active);
        for (var player : level.players()) {
            try {
                ServerPlayNetworking.send(player, payload);
            } catch (RuntimeException | LinkageError error) {
                SRE.LOGGER.warn("Failed to send map progress to {}", player.getUUID(), error);
            }
        }
    }
}
