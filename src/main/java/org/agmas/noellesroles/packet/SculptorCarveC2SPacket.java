package org.agmas.noellesroles.packet;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.agmas.noellesroles.Noellesroles;

/**
 * 客户端 → 服务端：在雕刻界面里选定了要雕刻的长相。
 *
 * @param stoneEntityId   石料实体 id
 * @param appearanceIndex 已记录长相列表中的下标
 */
public record SculptorCarveC2SPacket(int stoneEntityId, int appearanceIndex) implements CustomPacketPayload {

    public static final Type<SculptorCarveC2SPacket> ID =
            new Type<>(Noellesroles.id("sculptor_carve"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SculptorCarveC2SPacket> CODEC =
            StreamCodec.ofMember(SculptorCarveC2SPacket::encode, SculptorCarveC2SPacket::decode);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }

    public void encode(RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(this.stoneEntityId);
        buf.writeVarInt(this.appearanceIndex);
    }

    public static SculptorCarveC2SPacket decode(RegistryFriendlyByteBuf buf) {
        return new SculptorCarveC2SPacket(buf.readVarInt(), buf.readVarInt());
    }
}
