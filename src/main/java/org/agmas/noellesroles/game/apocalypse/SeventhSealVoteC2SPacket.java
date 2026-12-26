package org.agmas.noellesroles.game.apocalypse;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.agmas.noellesroles.Noellesroles;

public record SeventhSealVoteC2SPacket(boolean reveal) implements CustomPacketPayload {
    public static final Type<SeventhSealVoteC2SPacket> ID = new Type<>(Noellesroles.id("seventh_seal_vote"));
    public static final StreamCodec<FriendlyByteBuf, SeventhSealVoteC2SPacket> CODEC =
            StreamCodec.ofMember(SeventhSealVoteC2SPacket::write, SeventhSealVoteC2SPacket::read);

    private void write(FriendlyByteBuf b) {
        b.writeBoolean(reveal);
    }

    private static SeventhSealVoteC2SPacket read(FriendlyByteBuf b) {
        return new SeventhSealVoteC2SPacket(b.readBoolean());
    }

    @Override public Type<? extends CustomPacketPayload> type() { return ID; }
}
