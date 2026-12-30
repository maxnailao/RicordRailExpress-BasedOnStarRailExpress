package org.agmas.noellesroles.game.transition;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;

import java.util.UUID;

public record LooseEndAwakenPayload(UUID targetUuid, ResourceLocation oldRoleId, ResourceLocation newRoleId,
        double x, double y, double z, boolean preview, boolean charaHijack) implements CustomPacketPayload {
    public static final Type<LooseEndAwakenPayload> ID = new Type<>(Noellesroles.id("loose_end_awaken"));
    public static final StreamCodec<FriendlyByteBuf, LooseEndAwakenPayload> CODEC =
            StreamCodec.ofMember(LooseEndAwakenPayload::write, LooseEndAwakenPayload::read);

    private void write(FriendlyByteBuf buffer) {
        buffer.writeUUID(targetUuid);
        buffer.writeResourceLocation(oldRoleId);
        buffer.writeResourceLocation(newRoleId);
        buffer.writeDouble(x);
        buffer.writeDouble(y);
        buffer.writeDouble(z);
        buffer.writeBoolean(preview);
        buffer.writeBoolean(charaHijack);
    }

    private static LooseEndAwakenPayload read(FriendlyByteBuf buffer) {
        return new LooseEndAwakenPayload(buffer.readUUID(), buffer.readResourceLocation(),
                buffer.readResourceLocation(), buffer.readDouble(), buffer.readDouble(), buffer.readDouble(),
                buffer.readBoolean(), buffer.readBoolean());
    }

    @Override
    public Type<LooseEndAwakenPayload> type() {
        return ID;
    }
}
