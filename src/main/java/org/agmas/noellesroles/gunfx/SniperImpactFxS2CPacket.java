package org.agmas.noellesroles.gunfx;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;

/**
 * 服务端 → 客户端：狙击枪着弹点专属 3D 材质特效数据包（替代原版方块/火焰粒子）。
 * <p>
 * 携带精确撞击点、命中面法线方向、入射弹道方向、6 类材质枚举、方块真实色值与随机种子，
 * 客户端由 {@link SniperImpactFxRenderer} 渲染高写实 3D 碎片、粉尘/雪雾羽流、反射跳弹火花与表面弹痕。
 */
public record SniperImpactFxS2CPacket(
        double x,
        double y,
        double z,
        byte faceOrdinal,
        float inX,
        float inY,
        float inZ,
        byte materialOrdinal,
        int blockTintRgb,
        long seed
) implements CustomPacketPayload {

    public static final ResourceLocation PACKET_ID =
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "sniper_impact_fx");

    public static final Type<SniperImpactFxS2CPacket> ID = new Type<>(PACKET_ID);

    public static final StreamCodec<RegistryFriendlyByteBuf, SniperImpactFxS2CPacket> CODEC =
            StreamCodec.ofMember(SniperImpactFxS2CPacket::encode, SniperImpactFxS2CPacket::decode);

    private void encode(FriendlyByteBuf buf) {
        buf.writeDouble(this.x);
        buf.writeDouble(this.y);
        buf.writeDouble(this.z);
        buf.writeByte(this.faceOrdinal);
        buf.writeFloat(this.inX);
        buf.writeFloat(this.inY);
        buf.writeFloat(this.inZ);
        buf.writeByte(this.materialOrdinal);
        buf.writeInt(this.blockTintRgb);
        buf.writeLong(this.seed);
    }

    private static SniperImpactFxS2CPacket decode(FriendlyByteBuf buf) {
        return new SniperImpactFxS2CPacket(
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readByte(),
                buf.readFloat(),
                buf.readFloat(),
                buf.readFloat(),
                buf.readByte(),
                buf.readInt(),
                buf.readLong()
        );
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
