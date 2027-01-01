package org.agmas.noellesroles.packet;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;

import java.util.ArrayList;
import java.util.List;

/**
 * 雪原猎手常驻左下角圆形小地图雷达每 5 秒一次的扫描结果（仅下发给雪原猎手本人）。
 * <p>
 * {@code rangeBlocks <= 0} 时表示清空客户端小地图缓存。
 */
public record SnowHunterMinimapScanS2CPacket(
        int rangeBlocks,
        double originX,
        double originY,
        double originZ,
        List<Blip> blips
) implements CustomPacketPayload {

    public record Blip(double x, double y, double z) {
    }

    public static final ResourceLocation PACKET_ID =
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "snow_hunter_minimap_scan");

    public static final Type<SnowHunterMinimapScanS2CPacket> ID = new Type<>(PACKET_ID);

    public static final StreamCodec<RegistryFriendlyByteBuf, SnowHunterMinimapScanS2CPacket> CODEC =
            StreamCodec.ofMember(SnowHunterMinimapScanS2CPacket::encode, SnowHunterMinimapScanS2CPacket::decode);

    public static SnowHunterMinimapScanS2CPacket clearPacket() {
        return new SnowHunterMinimapScanS2CPacket(0, 0.0, 0.0, 0.0, List.of());
    }

    private void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(this.rangeBlocks);
        buf.writeDouble(this.originX);
        buf.writeDouble(this.originY);
        buf.writeDouble(this.originZ);
        buf.writeVarInt(this.blips.size());
        for (Blip blip : this.blips) {
            buf.writeDouble(blip.x());
            buf.writeDouble(blip.y());
            buf.writeDouble(blip.z());
        }
    }

    private static SnowHunterMinimapScanS2CPacket decode(FriendlyByteBuf buf) {
        int range = buf.readVarInt();
        double ox = buf.readDouble();
        double oy = buf.readDouble();
        double oz = buf.readDouble();
        int count = Math.min(256, Math.max(0, buf.readVarInt()));
        List<Blip> list = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            list.add(new Blip(buf.readDouble(), buf.readDouble(), buf.readDouble()));
        }
        return new SnowHunterMinimapScanS2CPacket(range, ox, oy, oz, list);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
