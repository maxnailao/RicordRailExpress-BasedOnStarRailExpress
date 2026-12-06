package org.agmas.noellesroles.game.transition;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;

public record RoleTransitionPayload(ResourceLocation oldRoleId, ResourceLocation newRoleId,
        ResourceLocation oldDisplayRoleId, String themeId, String tierId, boolean quick,
        int accentColorOverride, boolean muteSound) implements CustomPacketPayload {
    public static final Type<RoleTransitionPayload> ID = new Type<>(Noellesroles.id("role_transition"));
    public static final StreamCodec<FriendlyByteBuf, RoleTransitionPayload> CODEC =
            StreamCodec.ofMember(RoleTransitionPayload::write, RoleTransitionPayload::read);

    private void write(FriendlyByteBuf buffer) {
        buffer.writeResourceLocation(oldRoleId);
        buffer.writeResourceLocation(newRoleId);
        buffer.writeResourceLocation(oldDisplayRoleId);
        buffer.writeUtf(themeId);
        buffer.writeUtf(tierId);
        buffer.writeBoolean(quick);
        buffer.writeInt(accentColorOverride);
        buffer.writeBoolean(muteSound);
    }

    private static RoleTransitionPayload read(FriendlyByteBuf buffer) {
        return new RoleTransitionPayload(buffer.readResourceLocation(), buffer.readResourceLocation(),
                buffer.readResourceLocation(), buffer.readUtf(), buffer.readUtf(), buffer.readBoolean(),
                buffer.readInt(), buffer.readBoolean());
    }

    @Override
    public Type<RoleTransitionPayload> type() {
        return ID;
    }
}
