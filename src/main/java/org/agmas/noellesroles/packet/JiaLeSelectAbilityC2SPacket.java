package org.agmas.noellesroles.packet;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.roles.killer.jialekiller.JiaLeKillerRoleData;

/**
 * JiaLe 杀手选择界面提交包（C2S）：客户端点击某个能力后上报能力 id。
 */
public record JiaLeSelectAbilityC2SPacket(String abilityId) implements CustomPacketPayload {

    public static final Type<JiaLeSelectAbilityC2SPacket> ID = new Type<>(
            Noellesroles.id("jiale_select_ability"));
    public static final StreamCodec<RegistryFriendlyByteBuf, JiaLeSelectAbilityC2SPacket> CODEC = StreamCodec
            .ofMember(JiaLeSelectAbilityC2SPacket::encode, JiaLeSelectAbilityC2SPacket::decode);

    public void encode(RegistryFriendlyByteBuf buf) {
        buf.writeUtf(abilityId, 64);
    }

    public static JiaLeSelectAbilityC2SPacket decode(RegistryFriendlyByteBuf buf) {
        return new JiaLeSelectAbilityC2SPacket(buf.readUtf(64));
    }

    public static void handle(JiaLeSelectAbilityC2SPacket payload, ServerPlayNetworking.Context context) {
        context.server().execute(() -> {
            JiaLeKillerRoleData data = JiaLeKillerRoleData.of(context.player());
            if (data != null) {
                data.selectAbility(context.player(), payload.abilityId());
            }
        });
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
