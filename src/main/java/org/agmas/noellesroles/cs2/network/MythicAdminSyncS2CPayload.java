package org.agmas.noellesroles.cs2.network;

import io.wifi.starrailexpress.SRE;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 服务端→客户端：同步各箱子独立的每周神话配额、已出次数与当期神话饰品池配置。
 */
public record MythicAdminSyncS2CPayload(
        boolean openScreen,
        double dropChance,
        Map<String, Integer> crateQuotas,
        Map<String, Integer> crateUsed,
        String weekKey,
        List<String> poolIds,
        String feedback
) implements CustomPacketPayload {

    public static final Type<MythicAdminSyncS2CPayload> ID =
            new Type<>(SRE.id("cs2_mythic_admin_sync"));

    public static final StreamCodec<FriendlyByteBuf, MythicAdminSyncS2CPayload> CODEC =
            StreamCodec.ofMember(
                    (payload, buf) -> {
                        buf.writeBoolean(payload.openScreen);
                        buf.writeDouble(payload.dropChance);
                        Map<String, Integer> quotas = payload.crateQuotas != null ? payload.crateQuotas : Map.of();
                        buf.writeVarInt(quotas.size());
                        for (Map.Entry<String, Integer> e : quotas.entrySet()) {
                            buf.writeUtf(e.getKey() != null ? e.getKey() : "", 64);
                            buf.writeVarInt(e.getValue() != null ? e.getValue() : 0);
                        }
                        Map<String, Integer> used = payload.crateUsed != null ? payload.crateUsed : Map.of();
                        buf.writeVarInt(used.size());
                        for (Map.Entry<String, Integer> e : used.entrySet()) {
                            buf.writeUtf(e.getKey() != null ? e.getKey() : "", 64);
                            buf.writeVarInt(e.getValue() != null ? e.getValue() : 0);
                        }
                        buf.writeUtf(payload.weekKey != null ? payload.weekKey : "", 32);
                        List<String> ids = payload.poolIds != null ? payload.poolIds : List.of();
                        buf.writeVarInt(ids.size());
                        for (String id : ids) {
                            buf.writeUtf(id != null ? id : "", 128);
                        }
                        buf.writeUtf(payload.feedback != null ? payload.feedback : "", 128);
                    },
                    buf -> {
                        boolean open = buf.readBoolean();
                        double chance = buf.readDouble();
                        int qSize = Math.max(0, Math.min(256, buf.readVarInt()));
                        Map<String, Integer> quotas = new LinkedHashMap<>();
                        for (int i = 0; i < qSize; i++) {
                            quotas.put(buf.readUtf(64), buf.readVarInt());
                        }
                        int uSize = Math.max(0, Math.min(256, buf.readVarInt()));
                        Map<String, Integer> used = new LinkedHashMap<>();
                        for (int i = 0; i < uSize; i++) {
                            used.put(buf.readUtf(64), buf.readVarInt());
                        }
                        String week = buf.readUtf(32);
                        int size = Math.max(0, Math.min(2048, buf.readVarInt()));
                        List<String> ids = new ArrayList<>(size);
                        for (int i = 0; i < size; i++) {
                            ids.add(buf.readUtf(128));
                        }
                        String fb = buf.readUtf(128);
                        return new MythicAdminSyncS2CPayload(open, chance, quotas, used, week, ids, fb);
                    });

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
