package org.agmas.noellesroles.game.roles.neutral.chara;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.Noellesroles;

public final class CharaPackets {
    private CharaPackets() {}

    public record State(CompoundTag data) implements CustomPacketPayload {
        public static final Type<State> ID = new Type<>(Noellesroles.id("chara_state"));
        static final StreamCodec<FriendlyByteBuf, State> CODEC = StreamCodec.composite(
                ByteBufCodecs.COMPOUND_TAG, State::data, State::new);
        @Override public Type<State> type() { return ID; }
    }

    public enum Scene { FALL, REFUSE, REFUSE_LITE, PEACE, CUT, LOAD, ERASE, END_JUDGE, CLEAR, CHOICE, WAIT, CONTRACT, PACIFIST_SOULLESS }
    public enum FxType { KNIFE_HIT, KNIFE_CRIT, BLOCK, MISS, REFUSE_3D, BOND, PULSE }
    public enum Choice { CHECK, PROTECT, CALM }

    public record Action(Choice choice) implements CustomPacketPayload {
        public static final Type<Action> ID = new Type<>(Noellesroles.id("chara_action"));
        static final StreamCodec<FriendlyByteBuf, Action> CODEC = StreamCodec.of(
                (buf, packet) -> buf.writeEnum(packet.choice), buf -> new Action(buf.readEnum(Choice.class)));
        @Override public Type<Action> type() { return ID; }
    }

    public record WorldFx(FxType effect, Vec3 pos) implements CustomPacketPayload {
        public static final Type<WorldFx> ID = new Type<>(Noellesroles.id("chara_world_fx"));
        static final StreamCodec<FriendlyByteBuf, WorldFx> CODEC = StreamCodec.of(
                (buf, packet) -> buf.writeEnum(packet.effect).writeVec3(packet.pos),
                buf -> new WorldFx(buf.readEnum(FxType.class), buf.readVec3()));
        @Override public Type<WorldFx> type() { return ID; }
    }

    static void fx(ServerPlayer source, FxType type, Vec3 pos) {
        var packet = new WorldFx(type, pos);
        CharaRole.each(source.serverLevel(), viewer -> {
            if (viewer.position().distanceToSqr(pos) <= 576) ServerPlayNetworking.send(viewer, packet);
        });
    }

    static void mark(ServerPlayer viewer, ServerPlayer target, int ticks, int color) {
        var tag = new CompoundTag();
        tag.putString("markTarget", target.getStringUUID());
        tag.putInt("markTicks", ticks);
        tag.putInt("markColor", color);
        ServerPlayNetworking.send(viewer, new State(tag));
    }

    static void hud(ServerPlayer player, String key, int color, Object... args) {
        player.displayClientMessage(net.minecraft.network.chat.Component.translatable("hud.noellesroles.chara." + key, args)
                .withStyle(style -> style.withFont(Noellesroles.id("ut_pixel")).withColor(color)), true);
    }

    public static void react(ServerPlayer player, String key, Object... args) {
        if (player != null && !player.hasDisconnected()) say(player, key, args);
    }

    static void say(ServerPlayer player, String key, Object... args) {
        if (switch (key) {
            case "guard", "unavailable", "need_spare", "save_immune", "calm_target", "armed", "spent", "peace_spent", "interrupted", "loaded" -> true;
            default -> false;
        }) {
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.noellesroles.chara." + key, args)
                    .withStyle(style -> style.withFont(Noellesroles.id("ut_pixel"))), true);
            return;
        }
        var tag = new CompoundTag();
        tag.putString("dialogue", key);
        tag.putInt("argc", args.length);
        for (int index = 0; index < args.length; index++) tag.putString("arg" + index, args[index].toString());
        ServerPlayNetworking.send(player, new State(tag));
    }

    public record Effect(Scene scene) implements CustomPacketPayload {
        public static final Type<Effect> ID = new Type<>(Noellesroles.id("chara_effect"));
        static final StreamCodec<FriendlyByteBuf, Effect> CODEC = StreamCodec.of(
                (buf, packet) -> buf.writeEnum(packet.scene), buf -> new Effect(buf.readEnum(Scene.class)));
        @Override public Type<Effect> type() { return ID; }
    }

    public record Slash(Vec3 start, Vec3 end, Vec3 secondStart, Vec3 secondEnd, long impact, boolean burst) implements CustomPacketPayload {
        public static final Type<Slash> ID = new Type<>(Noellesroles.id("chara_slash"));
        static final StreamCodec<FriendlyByteBuf, Slash> CODEC = StreamCodec.of((buf, packet) -> {
            buf.writeVec3(packet.start);
            buf.writeVec3(packet.end);
            buf.writeVec3(packet.secondStart);
            buf.writeVec3(packet.secondEnd);
            buf.writeLong(packet.impact);
            buf.writeBoolean(packet.burst);
        }, buf -> new Slash(buf.readVec3(), buf.readVec3(), buf.readVec3(), buf.readVec3(), buf.readLong(), buf.readBoolean()));
        @Override public Type<Slash> type() { return ID; }

        public int count() { return !secondStart.equals(secondEnd) ? 2 : 1; }
        public Vec3 from(int index) { return index == 0 ? start : secondStart; }
        public Vec3 to(int index) { return index == 0 ? end : secondEnd; }
    }

    public record Hold(int entity) implements CustomPacketPayload {
        public static final Type<Hold> ID = new Type<>(Noellesroles.id("chara_hold"));
        static final StreamCodec<FriendlyByteBuf, Hold> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Hold::entity, Hold::new);
        @Override public Type<Hold> type() { return ID; }
    }

    public enum SyncReason { JOIN, START, UPDATE, WRITE, DELETE }
    public enum SoulAction { ADVANCE, CLEANSE, MISSING }

    public record CharaArchiveSyncS2C(CompoundTag data, SyncReason reason) implements CustomPacketPayload {
        public static final Type<CharaArchiveSyncS2C> ID = new Type<>(Noellesroles.id("chara_archive"));
        static final StreamCodec<FriendlyByteBuf, CharaArchiveSyncS2C> CODEC = StreamCodec.of(
                (buf, packet) -> {
                    buf.writeEnum(packet.reason);
                    buf.writeNbt(packet.data);
                }, buf -> {
                    var reason = buf.readEnum(SyncReason.class);
                    return new CharaArchiveSyncS2C(buf.readNbt(), reason);
                });
        @Override public Type<CharaArchiveSyncS2C> type() { return ID; }
    }

    public record SoulRequest(SoulAction action) implements CustomPacketPayload {
        public static final Type<SoulRequest> ID = new Type<>(Noellesroles.id("chara_soul"));
        static final StreamCodec<FriendlyByteBuf, SoulRequest> CODEC = StreamCodec.of(
                (buf, packet) -> buf.writeEnum(packet.action), buf -> new SoulRequest(buf.readEnum(SoulAction.class)));
        @Override public Type<SoulRequest> type() { return ID; }
    }

    public static void register() {
        PayloadTypeRegistry.playS2C().register(CharaArchiveSyncS2C.ID, CharaArchiveSyncS2C.CODEC);
        PayloadTypeRegistry.playC2S().register(SoulRequest.ID, SoulRequest.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(SoulRequest.ID, (msg, ctx) -> {
            if (msg.action == SoulAction.ADVANCE) CharaMeta.chooseErase(ctx.player());
            else CharaArchiveSavedData.get(ctx.player().serverLevel()).request(ctx.player(), msg.action);
        });
        PayloadTypeRegistry.playS2C().register(WorldFx.ID, WorldFx.CODEC);
        PayloadTypeRegistry.playC2S().register(Action.ID, Action.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Action.ID, (msg, ctx) -> {
            var player = ctx.player();
            var data = CharaRole.data(player);
            if (data != null && data.level == 1 && CharaRole.active(player)) data.choose(msg.choice);
        });
        PayloadTypeRegistry.playS2C().register(Slash.ID, Slash.CODEC);
        PayloadTypeRegistry.playS2C().register(State.ID, State.CODEC);
        PayloadTypeRegistry.playS2C().register(Effect.ID, Effect.CODEC);
        PayloadTypeRegistry.playC2S().register(Hold.ID, Hold.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Hold.ID, (msg, ctx) -> {
            var player = ctx.player();
            int id = msg.entity < 0 ? ~msg.entity : msg.entity;
            if (player.serverLevel().getEntity(id) instanceof SaveStarEntity star) {
                if (msg.entity < 0) star.release(player);
                else star.hold(player);
            }
        });
    }

    static void play(ServerPlayer player, Scene scene) {
        ServerPlayNetworking.send(player, new Effect(scene));
    }
}
