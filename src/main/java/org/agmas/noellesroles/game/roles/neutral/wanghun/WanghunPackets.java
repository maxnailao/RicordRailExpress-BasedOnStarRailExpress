package org.agmas.noellesroles.game.roles.neutral.wanghun;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.Noellesroles;

/** 公共演出状态与个人职业数据分开发送，献祭进度只同步给本人。 */
public final class WanghunPackets {
    private WanghunPackets() {}

    public record State(CompoundTag data) implements CustomPacketPayload {
        public static final Type<State> ID = new Type<>(Noellesroles.id("wanghun_state"));
        public static final StreamCodec<FriendlyByteBuf, State> CODEC = StreamCodec.composite(
                ByteBufCodecs.COMPOUND_TAG, State::data, State::new);
        @Override public Type<State> type() { return ID; }
    }
    public record StatsRequest(java.util.UUID target) implements CustomPacketPayload {
        public static final Type<StatsRequest> ID=new Type<>(Noellesroles.id("wanghun_stats"));
        public static final StreamCodec<FriendlyByteBuf,StatsRequest> CODEC=StreamCodec.of((buf,p)->buf.writeUUID(p.target),buf->new StatsRequest(buf.readUUID()));
        @Override public Type<StatsRequest> type(){return ID;}
    }

    public static void register() {
        PayloadTypeRegistry.playS2C().register(State.ID, State.CODEC);
        PayloadTypeRegistry.playC2S().register(StatsRequest.ID,StatsRequest.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(StatsRequest.ID,(packet,context)->{
            var player=context.player();var target=player.server.getPlayerList().getPlayer(packet.target());
            var tag=new CompoundTag();tag.putBoolean("stats",true);tag.putUUID("owner",packet.target());tag.putBoolean("available",target!=null);
            if(target!=null){tag.put("lifetime",WanghunStatistics.lifetime(target));var data=WanghunRole.data(target);if(data!=null)tag.put("round",data.statistics.snapshot());}
            ServerPlayNetworking.send(player,new State(tag));
        });
    }

    /** 只在服务端确认结果后发送演出事件，取消与真正献祭必须分开。 */
    public static void effect(ServerPlayer owner, String result, java.util.UUID target, net.minecraft.world.phys.Vec3 anchor) {
        effect(owner, result, target, anchor, null);
    }

    /** 外观快照在暂存传送前采集，让已离开客户端追踪范围的目标也能完成吞尸。 */
    public static CompoundTag appearance(ServerPlayer target) {
        var tag = new CompoundTag();
        tag.putString("name", target.getGameProfile().getName());
        tag.putFloat("yaw", target.getYRot()); tag.putFloat("bodyYaw", target.yBodyRot); tag.putFloat("headYaw", target.yHeadRot);
        var equipment = new CompoundTag();
        for (var slot : net.minecraft.world.entity.EquipmentSlot.values()) {
            var item = target.getItemBySlot(slot);
            if (!item.isEmpty()) equipment.put(slot.getName(), item.save(target.registryAccess()));
        }
        tag.put("equipment", equipment);
        return tag;
    }

    public static void effect(ServerPlayer owner, String result, java.util.UUID target, net.minecraft.world.phys.Vec3 anchor, CompoundTag appearance) {
        var tag = new CompoundTag();
        tag.putUUID("owner", owner.getUUID()); tag.putUUID("target", target);
        tag.putString("dimension", owner.level().dimension().location().toString());
        tag.putString("effect", result); tag.putLong("tick", owner.level().getGameTime());
        tag.putDouble("x", anchor.x); tag.putDouble("y", anchor.y); tag.putDouble("z", anchor.z);
        if (appearance != null) tag.put("appearance", appearance);
        for (var observer : owner.serverLevel().players()) ServerPlayNetworking.send(observer, new State(tag));
    }

    /** 恶魔之印施放特效只发给亡魂本人，其他客户端不接收演出事件。 */
    public static void markEffect(ServerPlayer owner, ServerPlayer target) {
        var tag = new CompoundTag();
        tag.putUUID("owner", owner.getUUID()); tag.putUUID("target", target.getUUID());
        tag.putString("dimension", owner.level().dimension().location().toString());
        tag.putBoolean("privateMark", true); tag.putLong("tick", owner.level().getGameTime());
        ServerPlayNetworking.send(owner, new State(tag));
    }

    public static void send(ServerPlayer receiver, WanghunRoleData data) {
        ServerPlayNetworking.send(receiver, new State(data.publicState()));
    }

    public static void publish(WanghunRoleData data) {
        if (!(data.getPlayer() instanceof ServerPlayer player)) return;
        var tag = data.publicState();
        for (var observer : player.serverLevel().players()) ServerPlayNetworking.send(observer, new State(tag));
        data.sync();
    }
}
