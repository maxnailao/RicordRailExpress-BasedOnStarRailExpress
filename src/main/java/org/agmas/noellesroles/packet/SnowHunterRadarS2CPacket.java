package org.agmas.noellesroles.packet;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;

/**
 * 雪原猎手雷达技能全场动画同步包（S2C）。
 * <ul>
 *     <li>{@code durationTicks > 0}：向全员开启（或刷新）顶部中央雷达扫描动画，持续对应 tick 数；</li>
 *     <li>{@code durationTicks <= 0}：提前结束雷达扫描动画（如雪原猎手死亡或对局结束）；</li>
 *     <li>{@code isSelf == true}：发给释放技能的雪原猎手本人，保留完整全屏边缘压迫特效；</li>
 *     <li>{@code isSelf == false}：发给其他玩家/观战者，仅显示顶部中央雷达扫描仪与「雪原猎手雷达扫描中」提示，无边缘暗角特效。</li>
 * </ul>
 */
public record SnowHunterRadarS2CPacket(int durationTicks, boolean isSelf) implements CustomPacketPayload {
    public static final ResourceLocation PAYLOAD_ID = ResourceLocation
            .fromNamespaceAndPath(Noellesroles.MOD_ID, "snow_hunter_radar_fx");
    public static final Type<SnowHunterRadarS2CPacket> ID = new Type<>(PAYLOAD_ID);
    public static final StreamCodec<RegistryFriendlyByteBuf, SnowHunterRadarS2CPacket> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, SnowHunterRadarS2CPacket::durationTicks,
            ByteBufCodecs.BOOL, SnowHunterRadarS2CPacket::isSelf,
            SnowHunterRadarS2CPacket::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
