package org.agmas.noellesroles.cs2.network;

import io.wifi.starrailexpress.SRE;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 服务端→同维度客户端：玩家开箱得出物品时的世界围观展示动画包（支持单开与连续开箱连续弹出）。
 */
public record CrateOpenShowcaseS2CPayload(
        UUID playerUuid,
        String boxId,
        List<ShowcaseDrop> drops
) implements CustomPacketPayload {

    public record ShowcaseDrop(String rewardId, int quality, String displayName) {}

    public static final Type<CrateOpenShowcaseS2CPayload> ID =
            new Type<>(SRE.id("cs2_crate_open_showcase"));

    public static final StreamCodec<FriendlyByteBuf, CrateOpenShowcaseS2CPayload> CODEC =
            StreamCodec.ofMember(
                    (payload, buf) -> {
                        buf.writeUUID(payload.playerUuid);
                        buf.writeUtf(payload.boxId != null ? payload.boxId : "", 64);
                        List<ShowcaseDrop> list = payload.drops != null ? payload.drops : List.of();
                        buf.writeVarInt(list.size());
                        for (ShowcaseDrop d : list) {
                            buf.writeUtf(d.rewardId() != null ? d.rewardId() : "", 128);
                            buf.writeVarInt(d.quality());
                            buf.writeUtf(d.displayName() != null ? d.displayName() : "", 128);
                        }
                    },
                    buf -> {
                        UUID uuid = buf.readUUID();
                        String boxId = buf.readUtf(64);
                        int size = Math.max(0, Math.min(64, buf.readVarInt()));
                        List<ShowcaseDrop> list = new ArrayList<>(size);
                        for (int i = 0; i < size; i++) {
                            list.add(new ShowcaseDrop(buf.readUtf(128), buf.readVarInt(), buf.readUtf(128)));
                        }
                        return new CrateOpenShowcaseS2CPayload(uuid, boxId, list);
                    });

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
