package org.agmas.noellesroles.packet;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.agmas.noellesroles.Noellesroles;

import java.util.Locale;

public record StormStateS2CPacket(Kind kind, Phase phase, int remaining, int duration, boolean paused)
        implements CustomPacketPayload {
    public enum Kind {
        BLIZZARD, SANDSTORM;

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public enum Phase {
        IDLE, WARNING, STARTED, FORCED, FINAL, ENDED, STOPPED, RESET;

        public boolean active() {
            return this == STARTED || this == FORCED || this == FINAL;
        }

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public static final Type<StormStateS2CPacket> ID = new Type<>(Noellesroles.id("storm_state"));
    public static final StreamCodec<RegistryFriendlyByteBuf, StormStateS2CPacket> CODEC =
            StreamCodec.ofMember(StormStateS2CPacket::encode, buf -> new StormStateS2CPacket(
                    buf.readEnum(Kind.class), buf.readEnum(Phase.class), buf.readVarInt(), buf.readVarInt(), buf.readBoolean()));

    private void encode(RegistryFriendlyByteBuf buf) {
        buf.writeEnum(kind);
        buf.writeEnum(phase);
        buf.writeVarInt(remaining);
        buf.writeVarInt(duration);
        buf.writeBoolean(paused);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
