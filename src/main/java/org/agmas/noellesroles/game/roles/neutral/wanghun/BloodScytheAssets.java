package org.agmas.noellesroles.game.roles.neutral.wanghun;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.Item;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.init.ModItems;

import java.util.UUID;

/** 已确认的镰刃物品、音效和单向动作同步。无职业刷新或胜负副作用。 */
public final class BloodScytheAssets {
    public static final Item ITEM = ModItems.register(new BloodScytheItem(), "wanghun_blood_scythe");
    public static final SoundEvent CHARGE = sound("charge_spin");
    public static final SoundEvent READY = sound("overhead_ready");
    public static final SoundEvent SLASH = sound("slash");
    public static final SoundEvent HIT = sound("hit");
    public static final SoundEvent RETURN = sound("spin_return");

    private BloodScytheAssets() {}

    private static SoundEvent sound(String name) {
        var id = Noellesroles.id("wanghun.scythe." + name);
        return Registry.register(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createVariableRangeEvent(id));
    }

    public enum Action { CHARGE, HIT, RETURN, CLEAR }

    public record Motion(UUID player, ResourceLocation dimension, Action action, long tick, int chargeTicks)
            implements CustomPacketPayload {
        public static final Type<Motion> ID = new Type<>(Noellesroles.id("wanghun_scythe_motion"));
        public static final StreamCodec<FriendlyByteBuf, Motion> CODEC = StreamCodec.of((buf, p) -> {
            buf.writeUUID(p.player).writeResourceLocation(p.dimension).writeEnum(p.action)
                    .writeLong(p.tick).writeVarInt(p.chargeTicks);
        }, buf -> new Motion(buf.readUUID(), buf.readResourceLocation(), buf.readEnum(Action.class),
                buf.readLong(), buf.readVarInt()));

        @Override public Type<Motion> type() { return ID; }
    }

    /** 在 ModItems 注册完成之前调用，只注册资源和 S2C 编解码器。 */
    public static void init() {
        PayloadTypeRegistry.playS2C().register(Motion.ID, Motion.CODEC);
        net.fabricmc.fabric.api.event.player.AttackEntityCallback.EVENT.register((player, level, hand, target, hit) ->
                BloodScytheItem.isScythe(player.getMainHandItem())
                        ? net.minecraft.world.InteractionResult.FAIL : net.minecraft.world.InteractionResult.PASS);
        io.wifi.starrailexpress.event.OnGameEnd.EVENT.register((level, game) -> {
            for (var player : level.players()) {
                if (BloodScytheItem.isScythe(player.getUseItem())) player.stopUsingItem();
                animate(player, Action.CLEAR, 0);
            }
        });
    }

    /** 只有服务端能够决定命中、落空和取消分支，不接收客户端上报命中。 */
    public static void animate(ServerPlayer player, Action action, int chargeTicks) {
        var packet = new Motion(player.getUUID(), player.level().dimension().location(), action,
                player.level().getGameTime(), Math.clamp(chargeTicks, 0, BloodScytheItem.CHARGE_TICKS));
        for (var observer : PlayerLookup.tracking(player)) ServerPlayNetworking.send(observer, packet);
        ServerPlayNetworking.send(player, packet);
    }
}
