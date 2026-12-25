package io.wifi.starrailexpress.battlepass.network;

import io.wifi.starrailexpress.SRE;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.jetbrains.annotations.NotNull;

/**
 * S2C：向客户端同步当前生效的赛季通行证配置与全局规则摘要。
 */
public record PassSeasonConfigS2CPayload(String seasonJson, String globalJson) implements CustomPacketPayload {
    public static final Type<PassSeasonConfigS2CPayload> ID = new Type<>(SRE.id("battle_pass_season_sync"));
    private static final int MAX_LEN = 2_000_000;

    public static final StreamCodec<FriendlyByteBuf, PassSeasonConfigS2CPayload> CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeUtf(payload.seasonJson == null ? "" : payload.seasonJson, MAX_LEN);
                buf.writeUtf(payload.globalJson == null ? "" : payload.globalJson, MAX_LEN);
            },
            buf -> new PassSeasonConfigS2CPayload(buf.readUtf(MAX_LEN), buf.readUtf(MAX_LEN))
    );

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
