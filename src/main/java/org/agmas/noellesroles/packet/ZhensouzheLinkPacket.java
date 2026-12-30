package org.agmas.noellesroles.packet;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.agmas.noellesroles.Noellesroles;

import java.util.UUID;

/** 空串请求出题，服务端返回右侧端子顺序，客户端提交每个左端连接的右端行号。 */
public record ZhensouzheLinkPacket(UUID target, long session, String wires) implements CustomPacketPayload {
    public static final Type<ZhensouzheLinkPacket> ID = new Type<>(Noellesroles.id("zhensouzhe_link"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ZhensouzheLinkPacket> CODEC =
            StreamCodec.ofMember(ZhensouzheLinkPacket::write, ZhensouzheLinkPacket::read);

    private void write(FriendlyByteBuf buf) {
        buf.writeUUID(target);
        buf.writeLong(session);
        buf.writeUtf(wires, 4);
    }

    private static ZhensouzheLinkPacket read(FriendlyByteBuf buf) {
        return new ZhensouzheLinkPacket(buf.readUUID(), buf.readLong(), buf.readUtf(4));
    }

    @Override
    public Type<ZhensouzheLinkPacket> type() {
        return ID;
    }
}
