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
 * 客户端→服务端：管理员保存各箱子独立每周神话配额与当期神话饰品池（OP>=2）。
 */
public record MythicAdminSaveC2SPayload(
        double dropChance,
        Map<String, Integer> crateQuotas,
        boolean resetUsed,
        List<String> poolIds
) implements CustomPacketPayload {

    public static final Type<MythicAdminSaveC2SPayload> ID =
            new Type<>(SRE.id("cs2_mythic_admin_save"));

    public static final StreamCodec<FriendlyByteBuf, MythicAdminSaveC2SPayload> CODEC =
            StreamCodec.ofMember(
                    (payload, buf) -> {
                        buf.writeDouble(payload.dropChance);
                        Map<String, Integer> quotas = payload.crateQuotas != null ? payload.crateQuotas : Map.of();
                        buf.writeVarInt(quotas.size());
                        for (Map.Entry<String, Integer> e : quotas.entrySet()) {
                            buf.writeUtf(e.getKey() != null ? e.getKey() : "", 64);
                            buf.writeVarInt(e.getValue() != null ? e.getValue() : 0);
                        }
                        buf.writeBoolean(payload.resetUsed);
                        List<String> ids = payload.poolIds != null ? payload.poolIds : List.of();
                        buf.writeVarInt(ids.size());
                        for (String id : ids) {
                            buf.writeUtf(id != null ? id : "", 128);
                        }
                    },
                    buf -> {
                        double chance = buf.readDouble();
                        int qSize = Math.max(0, Math.min(256, buf.readVarInt()));
                        Map<String, Integer> quotas = new LinkedHashMap<>();
                        for (int i = 0; i < qSize; i++) {
                            quotas.put(buf.readUtf(64), buf.readVarInt());
                        }
                        boolean reset = buf.readBoolean();
                        int size = Math.max(0, Math.min(2048, buf.readVarInt()));
                        List<String> ids = new ArrayList<>(size);
                        for (int i = 0; i < size; i++) {
                            ids.add(buf.readUtf(128));
                        }
                        return new MythicAdminSaveC2SPayload(chance, quotas, reset, ids);
                    });

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
