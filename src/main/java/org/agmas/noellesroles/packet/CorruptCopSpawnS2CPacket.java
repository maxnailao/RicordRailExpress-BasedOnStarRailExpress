package org.agmas.noellesroles.packet;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;

/**
 * 黑警产生演出同步包（S2C）。
 * <ul>
 *     <li>{@code isSelf == true}：发给新诞生的黑警本人，触发左上角蓝色警察旗帜中弹→燃烧殆尽→变为黑警旗帜的专属动画；</li>
 *     <li>{@code isSelf == false}：发给除黑警外的其他所有玩家，触发广播栏下方蓝旗>>>黑警旗三轮循环动画、铁砧砸地音效与屏幕边缘压迫暗黑效果。</li>
 * </ul>
 */
public record CorruptCopSpawnS2CPacket(boolean isSelf) implements CustomPacketPayload {
    public static final ResourceLocation PAYLOAD_ID = ResourceLocation
            .fromNamespaceAndPath(Noellesroles.MOD_ID, "corrupt_cop_spawn_fx");
    public static final Type<CorruptCopSpawnS2CPacket> ID = new Type<>(PAYLOAD_ID);
    public static final StreamCodec<RegistryFriendlyByteBuf, CorruptCopSpawnS2CPacket> CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, CorruptCopSpawnS2CPacket::isSelf,
            CorruptCopSpawnS2CPacket::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
