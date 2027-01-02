package io.wifi.starrailexpress.compat.tacz;

import io.wifi.starrailexpress.SRE;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * 客户端 → 服务端：开火瞬间上报当前 XM-20 瞄准镜晃动后的真实瞄准角 {@code (pitch, yaw)}，
 * 使服务端生成的子弹与 3D 弹道精准命中晃动后的倍镜十字中心（而非固定在屏幕中心）。
 */
public record TaczSwayAimC2SPacket(float pitch, float yaw) implements CustomPacketPayload {

    public static final ResourceLocation PACKET_ID = SRE.id("tacz_sway_aim");
    public static final Type<TaczSwayAimC2SPacket> ID = new Type<>(PACKET_ID);

    public static final StreamCodec<RegistryFriendlyByteBuf, TaczSwayAimC2SPacket> CODEC =
            StreamCodec.ofMember(TaczSwayAimC2SPacket::encode, TaczSwayAimC2SPacket::decode);

    private void encode(FriendlyByteBuf buf) {
        buf.writeFloat(this.pitch);
        buf.writeFloat(this.yaw);
    }

    private static TaczSwayAimC2SPacket decode(FriendlyByteBuf buf) {
        return new TaczSwayAimC2SPacket(buf.readFloat(), buf.readFloat());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
