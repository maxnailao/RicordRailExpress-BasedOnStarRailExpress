package org.agmas.noellesroles.packet;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.agmas.noellesroles.Noellesroles;

import java.util.UUID;

/**
 * 服务端向客户端广播「1v1 最终决斗」开场横幅演出数据。
 *
 * <p>仅在触发决斗瞬间下发一次，客户端 {@code FinalDuelHud} 据此播放双侧对撞横幅，
 * 常驻的「♪ 曲名」标签则与 {@code MomentMusicClient} 播放状态自动同步。</p>
 */
public record FinalDuelBannerS2CPacket(
        int trackOrdinal,
        boolean hasDuelists,
        UUID leftUuid,
        String leftName,
        UUID rightUuid,
        String rightName) implements CustomPacketPayload {

    public static final UUID EMPTY_UUID = new UUID(0L, 0L);

    public static final Type<FinalDuelBannerS2CPacket> ID = new Type<>(
            Noellesroles.id("final_duel_banner"));

    public static final StreamCodec<RegistryFriendlyByteBuf, FinalDuelBannerS2CPacket> CODEC = StreamCodec.of(
            (buf, packet) -> {
                buf.writeVarInt(packet.trackOrdinal);
                buf.writeBoolean(packet.hasDuelists);
                if (packet.hasDuelists) {
                    buf.writeUUID(packet.leftUuid);
                    buf.writeUtf(packet.leftName, 64);
                    buf.writeUUID(packet.rightUuid);
                    buf.writeUtf(packet.rightName, 64);
                }
            },
            buf -> {
                int ordinal = buf.readVarInt();
                boolean hasDuelists = buf.readBoolean();
                if (!hasDuelists) {
                    return new FinalDuelBannerS2CPacket(ordinal, false, EMPTY_UUID, "", EMPTY_UUID, "");
                }
                UUID leftUuid = buf.readUUID();
                String leftName = buf.readUtf(64);
                UUID rightUuid = buf.readUUID();
                String rightName = buf.readUtf(64);
                return new FinalDuelBannerS2CPacket(ordinal, true, leftUuid, leftName, rightUuid, rightName);
            });

    @Override
    public Type<FinalDuelBannerS2CPacket> type() {
        return ID;
    }
}
