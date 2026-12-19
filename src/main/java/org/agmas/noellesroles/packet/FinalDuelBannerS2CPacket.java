package org.agmas.noellesroles.packet;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.agmas.noellesroles.Noellesroles;

import java.util.UUID;

/** 只在决斗开场下发一次，供客户端绘制双方选手与曲名。 */
public record FinalDuelBannerS2CPacket(
        int trackOrdinal,
        boolean hasDuelists,
        UUID leftUuid,
        String leftName,
        UUID rightUuid,
        String rightName) implements CustomPacketPayload {

    public static final int MAX_NAME_LENGTH = 64;
    public static final UUID EMPTY_UUID = new UUID(0L, 0L);

    public FinalDuelBannerS2CPacket {
        if (hasDuelists) {
            leftName = boundedName(leftName);
            rightName = boundedName(rightName);
        }
    }

    // 编码在网络线程执行，不能依赖调用 send 时的异常处理。
    private static String boundedName(String name) {
        if (name.length() <= MAX_NAME_LENGTH) return name;
        int end = Character.isHighSurrogate(name.charAt(MAX_NAME_LENGTH - 1)) ? MAX_NAME_LENGTH - 1 : MAX_NAME_LENGTH;
        return name.substring(0, end);
    }

    public static final Type<FinalDuelBannerS2CPacket> ID = new Type<>(
            Noellesroles.id("final_duel_banner"));

    public static final StreamCodec<RegistryFriendlyByteBuf, FinalDuelBannerS2CPacket> CODEC = StreamCodec.of(
            (buf, packet) -> {
                buf.writeVarInt(packet.trackOrdinal);
                buf.writeBoolean(packet.hasDuelists);
                if (packet.hasDuelists) {
                    buf.writeUUID(packet.leftUuid);
                    buf.writeUtf(packet.leftName, MAX_NAME_LENGTH);
                    buf.writeUUID(packet.rightUuid);
                    buf.writeUtf(packet.rightName, MAX_NAME_LENGTH);
                }
            },
            buf -> {
                int ordinal = buf.readVarInt();
                boolean hasDuelists = buf.readBoolean();
                if (!hasDuelists) {
                    return new FinalDuelBannerS2CPacket(ordinal, false, EMPTY_UUID, "", EMPTY_UUID, "");
                }
                UUID leftUuid = buf.readUUID();
                String leftName = buf.readUtf(MAX_NAME_LENGTH);
                UUID rightUuid = buf.readUUID();
                String rightName = buf.readUtf(MAX_NAME_LENGTH);
                return new FinalDuelBannerS2CPacket(ordinal, true, leftUuid, leftName, rightUuid, rightName);
            });

    @Override
    public Type<FinalDuelBannerS2CPacket> type() {
        return ID;
    }
}
