package org.agmas.noellesroles.game.apocalypse;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.agmas.noellesroles.Noellesroles;

public record SeventhSealStateS2CPacket(Phase phase, int ticks, int n, int k, Choice own) implements CustomPacketPayload {
    public enum Phase { CLEAR, BUFFER, SILENCE, REVEAL, DAWN, ASHES, BATTLE;

        public static final int REVEAL_TICKS = 100, DAWN_TICKS = 280;
        public static final int FIRST_STRIKE = 36, LAST_STRIKE = 112;

        public static int ashesTicks(int sacrifices) {
            return Math.max(160, 48 + sacrifices * 6);
        }

        public static int strikeTick(int index, int count) {
            return FIRST_STRIKE + Math.round((LAST_STRIKE - FIRST_STRIKE) * index / (float) Math.max(1, count - 1));
        }
    }
    public enum Choice { OBSERVER, UNDECIDED, REVEAL, KEEP_SEAL }
    public static final Type<SeventhSealStateS2CPacket> ID = new Type<>(Noellesroles.id("seventh_seal_state"));
    public static final StreamCodec<FriendlyByteBuf, SeventhSealStateS2CPacket> CODEC =
            StreamCodec.ofMember(SeventhSealStateS2CPacket::write, SeventhSealStateS2CPacket::read);

    private void write(FriendlyByteBuf b) {
        b.writeEnum(phase);
        b.writeVarInt(ticks);
        b.writeVarInt(n);
        b.writeVarInt(k);
        b.writeEnum(own);
    }

    private static SeventhSealStateS2CPacket read(FriendlyByteBuf b) {
        return new SeventhSealStateS2CPacket(b.readEnum(Phase.class), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readEnum(Choice.class));
    }

    @Override public Type<? extends CustomPacketPayload> type() { return ID; }
}
