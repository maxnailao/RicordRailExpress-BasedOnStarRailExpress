package org.agmas.noellesroles.packet;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.agmas.noellesroles.Noellesroles;

/**
 * 服务端 → 客户端：打开雕刻家的「选择要雕刻的长相」界面。
 *
 * @param stoneEntityId 被右键的石料实体 id（客户端选择后原样回传）
 */
public record SculptorCarveOpenS2CPacket(int stoneEntityId) implements CustomPacketPayload {

    public static final Type<SculptorCarveOpenS2CPacket> ID =
            new Type<>(Noellesroles.id("sculptor_carve_open"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SculptorCarveOpenS2CPacket> CODEC =
            StreamCodec.ofMember(SculptorCarveOpenS2CPacket::encode, SculptorCarveOpenS2CPacket::decode);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }

    public void encode(RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(this.stoneEntityId);
    }

    public static SculptorCarveOpenS2CPacket decode(RegistryFriendlyByteBuf buf) {
        return new SculptorCarveOpenS2CPacket(buf.readVarInt());
    }
}
