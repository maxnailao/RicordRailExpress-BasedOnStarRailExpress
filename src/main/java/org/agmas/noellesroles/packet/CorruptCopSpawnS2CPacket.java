package org.agmas.noellesroles.packet;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;

/** 黑警诞生演出只同步视角与误杀分支。 */
public record CorruptCopSpawnS2CPacket(boolean isSelf, boolean hadInjustice) implements CustomPacketPayload {
    public static final ResourceLocation PAYLOAD_ID = ResourceLocation
            .fromNamespaceAndPath(Noellesroles.MOD_ID, "corrupt_cop_spawn_fx");
    public static final Type<CorruptCopSpawnS2CPacket> ID = new Type<>(PAYLOAD_ID);
    public static final StreamCodec<RegistryFriendlyByteBuf, CorruptCopSpawnS2CPacket> CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, CorruptCopSpawnS2CPacket::isSelf,
            ByteBufCodecs.BOOL, CorruptCopSpawnS2CPacket::hadInjustice,
            CorruptCopSpawnS2CPacket::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
