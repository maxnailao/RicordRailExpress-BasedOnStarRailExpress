package org.agmas.noellesroles.game.apocalypse;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.agmas.noellesroles.Noellesroles;
import java.util.List;
import net.minecraft.world.phys.Vec3;

public record SeventhSealRevealS2CPacket(List<Boolean> stones, int r, int n, int k,
        ApocalypseChronicleSavedData.Era era, List<Vec3> bolts) implements CustomPacketPayload {
    public static final Type<SeventhSealRevealS2CPacket> ID = new Type<>(Noellesroles.id("seventh_seal_reveal"));
    public static final StreamCodec<FriendlyByteBuf, SeventhSealRevealS2CPacket> CODEC =
            StreamCodec.ofMember(SeventhSealRevealS2CPacket::write, SeventhSealRevealS2CPacket::read);

    private void write(FriendlyByteBuf b) {
        b.writeCollection(stones, (out, value) -> out.writeBoolean(value));
        b.writeVarInt(r);
        b.writeVarInt(n);
        b.writeVarInt(k);
        b.writeEnum(era);
        b.writeCollection(bolts, FriendlyByteBuf::writeVec3);
    }

    private static SeventhSealRevealS2CPacket read(FriendlyByteBuf b) {
        return new SeventhSealRevealS2CPacket(b.readList(FriendlyByteBuf::readBoolean),
                b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readEnum(ApocalypseChronicleSavedData.Era.class),
                b.readList(FriendlyByteBuf::readVec3));
    }

    @Override public Type<? extends CustomPacketPayload> type() { return ID; }
}
