package org.agmas.noellesroles.packet;

import io.wifi.ConfigCompact.ConfigClassHandler;
import io.wifi.ConfigCompact.network.SyncConfigPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.config.NoellesRolesConfig;

/** 远程管理员保存设置时只提交决斗的两项配置。 */
public record FinalDuelSettingsC2SPacket(boolean enabled, int chance) implements CustomPacketPayload {
    public static final Type<FinalDuelSettingsC2SPacket> ID = new Type<>(Noellesroles.id("final_duel_settings"));
    public static final StreamCodec<RegistryFriendlyByteBuf, FinalDuelSettingsC2SPacket> CODEC = StreamCodec.of(
            (buf, packet) -> {
                buf.writeBoolean(packet.enabled);
                buf.writeVarInt(packet.chance);
            },
            buf -> new FinalDuelSettingsC2SPacket(buf.readBoolean(), buf.readVarInt()));

    @Override
    public Type<FinalDuelSettingsC2SPacket> type() {
        return ID;
    }

    public static void register() {
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
                NoellesRolesConfig.HANDLER.syncToClient(handler.player));
        ServerPlayNetworking.registerGlobalReceiver(ID, (packet, ctx) -> {
            if (!ctx.player().hasPermissions(2) || packet.chance < 0 || packet.chance > 100) return;
            var config = NoellesRolesConfig.instance();
            if (config.enableFinalDuelEvent == packet.enabled && config.finalDuelEventChance == packet.chance) return;
            config.enableFinalDuelEvent = packet.enabled;
            config.finalDuelEventChance = packet.chance;
            NoellesRolesConfig.HANDLER.save();
            sync(ctx.server());
        });
    }

    public static void sync(MinecraftServer server) {
        var config = NoellesRolesConfig.instance();
        var fields = java.util.List.of(
                new ConfigClassHandler.SyncInfo("enableFinalDuelEvent", config.enableFinalDuelEvent),
                new ConfigClassHandler.SyncInfo("finalDuelEventChance", config.finalDuelEventChance));
        var payload = new SyncConfigPayload(NoellesRolesConfig.class.getName(), ConfigClassHandler.gson.toJson(fields));
        for (var player : server.getPlayerList().getPlayers()) {
            try {
                ServerPlayNetworking.send(player, payload);
            } catch (RuntimeException | LinkageError error) {
                Noellesroles.LOGGER.warn("Cannot sync duel settings to {}", player.getUUID(), error);
            }
        }
    }
}
