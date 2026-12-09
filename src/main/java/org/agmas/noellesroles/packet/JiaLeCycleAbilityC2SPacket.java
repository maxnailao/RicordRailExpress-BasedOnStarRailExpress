package org.agmas.noellesroles.packet;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.roles.killer.jialekiller.JiaLeKillerRoleData;

/**
 * JiaLe 杀手切换技能包（C2S，无字段）。
 *
 * <p>客户端按「切换技能键（Y）」时发送；服务端在已解锁的主动能力之间循环。
 * 选择界面仍由 Shift+G 打开。</p>
 */
public record JiaLeCycleAbilityC2SPacket() implements CustomPacketPayload {

    public static final Type<JiaLeCycleAbilityC2SPacket> ID = new Type<>(
            Noellesroles.id("jiale_cycle_ability"));
    public static final StreamCodec<RegistryFriendlyByteBuf, JiaLeCycleAbilityC2SPacket> CODEC = StreamCodec
            .unit(new JiaLeCycleAbilityC2SPacket());

    public static void handle(JiaLeCycleAbilityC2SPacket payload, ServerPlayNetworking.Context context) {
        context.server().execute(() -> {
            JiaLeKillerRoleData data = JiaLeKillerRoleData.of(context.player());
            if (data != null) {
                data.cycleActive(context.player());
            }
        });
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
