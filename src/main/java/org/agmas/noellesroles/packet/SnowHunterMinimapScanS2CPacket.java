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
 * 雪原猎手常驻左下角圆形小地图雷达定期扫描结果（仅下发给雪原猎手本人）。
 * <p>
 * {@code rangeBlocks <= 0} 时表示清空客户端小地图缓存；
 * {@code intervalTicks} 为本次扫描生效后下一周期的扫描间隔（5s / 7s / 10s）。
 */
public record SnowHunterMinimapScanS2CPacket(
        int rangeBlocks,
        int intervalTicks,
        double originX,
        double originY,
        double originZ,
        List<Blip> blips
) implements CustomPacketPayload {

    public static final byte COLOR_KILLER_RED = 0;
    public static final byte COLOR_NEUTRAL_KILLER_PURPLE = 1;
    public static final byte COLOR_OTHER_GREEN = 2;

    public record Blip(double x, double y, double z, byte colorCode) {
    }

    public static final ResourceLocation PACKET_ID =
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "snow_hunter_minimap_scan");

    public static final Type<SnowHunterMinimapScanS2CPacket> ID = new Type<>(PACKET_ID);

    public static final StreamCodec<RegistryFriendlyByteBuf, SnowHunterMinimapScanS2CPacket> CODEC =
            StreamCodec.ofMember(SnowHunterMinimapScanS2CPacket::encode, SnowHunterMinimapScanS2CPacket::decode);

    public static SnowHunterMinimapScanS2CPacket clearPacket() {
        return new SnowHunterMinimapScanS2CPacket(0, 0, 0.0, 0.0, 0.0, List.of());
    }

    private void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(this.rangeBlocks);
        buf.writeVarInt(this.intervalTicks);
        buf.writeDouble(this.originX);
        buf.writeDouble(this.originY);
        buf.writeDouble(this.originZ);
        buf.writeVarInt(this.blips.size());
        for (Blip blip : this.blips) {
            buf.writeDouble(blip.x());
            buf.writeDouble(blip.y());
            buf.writeDouble(blip.z());
            buf.writeByte(blip.colorCode());
        }
    }

    private static SnowHunterMinimapScanS2CPacket decode(FriendlyByteBuf buf) {
        int range = buf.readVarInt();
        int interval = buf.readVarInt();
        double ox = buf.readDouble();
        double oy = buf.readDouble();
        double oz = buf.readDouble();
        int count = Math.min(256, Math.max(0, buf.readVarInt()));
        List<Blip> list = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            list.add(new Blip(buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readByte()));
        }
        return new SnowHunterMinimapScanS2CPacket(range, interval, ox, oy, oz, list);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
