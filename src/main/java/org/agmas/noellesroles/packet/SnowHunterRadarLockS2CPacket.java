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
 * 雪原猎手「雷达锁定」技能每次脉冲（共 8 次，每 1 秒一次）下发的静止玩家轮廓快照（仅发给雪原猎手本人）。
 * <p>
 * 轮廓按阵营分色：杀手为红色、杀手中立为紫色、其余为绿色；
 * 玩家在两次脉冲之间移动时，轮廓停留在扫描瞬间的位置不刷新；下一次脉冲时整体刷新；技能结束后清空全部轮廓。
 */
public record SnowHunterRadarLockS2CPacket(
        int pulseIndex,
        List<TargetSnapshot> targets
) implements CustomPacketPayload {

    public static final byte COLOR_OTHER_GREEN = 0;
    public static final byte COLOR_KILLER_RED = 1;
    public static final byte COLOR_NEUTRAL_KILLER_PURPLE = 2;

    /**
     * 单个目标被扫描瞬间的静止快照。
     *
     * @param poseCode  0 = 站立，1 = 潜行，2 = 伏地/游泳/卧姿
     * @param colorCode 0 = 其余（绿），1 = 杀手（红），2 = 杀手中立（紫）
     */
    public record TargetSnapshot(double x, double y, double z, float bodyYaw, byte poseCode, byte colorCode) {
    }

    public static final ResourceLocation PACKET_ID =
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "snow_hunter_radar_lock");

    public static final Type<SnowHunterRadarLockS2CPacket> ID = new Type<>(PACKET_ID);

    public static final StreamCodec<RegistryFriendlyByteBuf, SnowHunterRadarLockS2CPacket> CODEC =
            StreamCodec.ofMember(SnowHunterRadarLockS2CPacket::encode, SnowHunterRadarLockS2CPacket::decode);

    public static SnowHunterRadarLockS2CPacket clearPacket() {
        return new SnowHunterRadarLockS2CPacket(0, List.of());
    }

    private void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(this.pulseIndex);
        buf.writeVarInt(this.targets.size());
        for (TargetSnapshot t : this.targets) {
            buf.writeDouble(t.x());
            buf.writeDouble(t.y());
            buf.writeDouble(t.z());
            buf.writeFloat(t.bodyYaw());
            buf.writeByte(t.poseCode());
            buf.writeByte(t.colorCode());
        }
    }

    private static SnowHunterRadarLockS2CPacket decode(FriendlyByteBuf buf) {
        int pulse = buf.readVarInt();
        int count = Math.min(256, Math.max(0, buf.readVarInt()));
        List<TargetSnapshot> list = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            list.add(new TargetSnapshot(
                    buf.readDouble(),
                    buf.readDouble(),
                    buf.readDouble(),
                    buf.readFloat(),
                    buf.readByte(),
                    buf.readByte()));
        }
        return new SnowHunterRadarLockS2CPacket(pulse, list);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
