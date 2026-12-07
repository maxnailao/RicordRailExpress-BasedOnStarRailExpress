package org.agmas.noellesroles.game.transition;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;

public record RoleTransitionPayload(ResourceLocation oldRoleId, ResourceLocation newRoleId,
        ResourceLocation oldDisplayRoleId, String themeId, String tierId, boolean quick,
        int accentColorOverride, boolean muteSound, boolean showCenterBanner,
        boolean openingTicket, boolean preview) implements CustomPacketPayload {
    public static final Type<RoleTransitionPayload> ID = new Type<>(Noellesroles.id("role_transition"));
    public static final StreamCodec<FriendlyByteBuf, RoleTransitionPayload> CODEC =
            StreamCodec.ofMember(RoleTransitionPayload::write, RoleTransitionPayload::read);

    public RoleTransitionPayload(ResourceLocation oldRoleId, ResourceLocation newRoleId,
            ResourceLocation oldDisplayRoleId, String themeId, String tierId, boolean quick,
            int accentColorOverride, boolean muteSound, boolean showCenterBanner, boolean openingTicket) {
        this(oldRoleId, newRoleId, oldDisplayRoleId, themeId, tierId, quick, accentColorOverride,
                muteSound, showCenterBanner, openingTicket, false);
    }

    private void write(FriendlyByteBuf buffer) {
        buffer.writeResourceLocation(oldRoleId);
        buffer.writeResourceLocation(newRoleId);
        buffer.writeResourceLocation(oldDisplayRoleId);
        buffer.writeUtf(themeId);
        buffer.writeUtf(tierId);
        buffer.writeInt(accentColorOverride);
        buffer.writeByte((quick ? 1 : 0) | (muteSound ? 2 : 0)
                | (showCenterBanner ? 4 : 0) | (openingTicket ? 8 : 0) | (preview ? 16 : 0));
    }

    private static RoleTransitionPayload read(FriendlyByteBuf buffer) {
        var oldRole = buffer.readResourceLocation();
        var newRole = buffer.readResourceLocation();
        var displayRole = buffer.readResourceLocation();
        String theme = buffer.readUtf();
        String tier = buffer.readUtf();
        int accent = buffer.readInt();
        int flags = buffer.readUnsignedByte();
        return new RoleTransitionPayload(oldRole, newRole, displayRole, theme, tier, (flags & 1) != 0, accent,
                (flags & 2) != 0, (flags & 4) != 0, (flags & 8) != 0, (flags & 16) != 0);
    }

    @Override
    public Type<RoleTransitionPayload> type() {
        return ID;
    }
}
