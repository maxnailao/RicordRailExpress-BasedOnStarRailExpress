package org.agmas.noellesroles.packet;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;

import java.util.UUID;

/**
 * 魔法师「变形术」：客户端在背包点击玩家头像后，请求把目标变成随机动物。
 * <p>
 * 只带目标 UUID；花费、冷却、存活、职业校验全部在服务端 {@code MageRole#castPolymorph} 里做。
 * </p>
 */
public record MagePolymorphC2SPacket(UUID target) implements CustomPacketPayload {

    public static final ResourceLocation MAGE_POLYMORPH_PAYLOAD_ID =
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "mage_polymorph");
    public static final CustomPacketPayload.Type<MagePolymorphC2SPacket> ID =
            new CustomPacketPayload.Type<>(MAGE_POLYMORPH_PAYLOAD_ID);
    public static final StreamCodec<RegistryFriendlyByteBuf, MagePolymorphC2SPacket> CODEC;

    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return ID;
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeUUID(this.target);
    }

    public static MagePolymorphC2SPacket read(FriendlyByteBuf buf) {
        return new MagePolymorphC2SPacket(buf.readUUID());
    }

    static {
        CODEC = StreamCodec.ofMember(MagePolymorphC2SPacket::write, MagePolymorphC2SPacket::read);
    }
}
