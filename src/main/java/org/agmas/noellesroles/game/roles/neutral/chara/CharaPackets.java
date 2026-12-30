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

    public record Entry(java.util.UUID id, int color, boolean instinctOnly, boolean distant,
                        double x, double y, double z, boolean blueIcon, boolean priority) {}

    public record Vision(java.util.List<Entry> entries) implements CustomPacketPayload {
        public static final Type<Vision> ID = new Type<>(Noellesroles.id("chara_vision"));
        static final StreamCodec<FriendlyByteBuf, Vision> CODEC = StreamCodec.of((buf, packet) -> {
            buf.writeByte(packet.entries.size());
            for (var e : packet.entries) {
                buf.writeUUID(e.id);
                buf.writeInt(e.color).writeByte((e.instinctOnly ? 1 : 0) | (e.distant ? 2 : 0)
                        | (e.blueIcon ? 4 : 0) | (e.priority ? 8 : 0));
                if (e.distant) buf.writeDouble(e.x).writeDouble(e.y).writeDouble(e.z);
            }
        }, buf -> {
            int count = buf.readUnsignedByte();
            var entries = new java.util.ArrayList<Entry>(count);
            for (int i = 0; i < count; i++) {
                var id = buf.readUUID();
                int color = buf.readInt(), flags = buf.readUnsignedByte();
                var pos = (flags & 2) != 0 ? buf.readVec3() : Vec3.ZERO;
                entries.add(new Entry(id, color, (flags & 1) != 0, (flags & 2) != 0,
                        pos.x, pos.y, pos.z, (flags & 4) != 0, (flags & 8) != 0));
            }
            return new Vision(entries);
        });
        @Override public Type<Vision> type() { return ID; }
    }

    public record State(CompoundTag data) implements CustomPacketPayload {
        public static final Type<State> ID = new Type<>(Noellesroles.id("chara_state"));
        static final StreamCodec<FriendlyByteBuf, State> CODEC = StreamCodec.composite(
                ByteBufCodecs.COMPOUND_TAG, State::data, State::new);
        @Override public Type<State> type() { return ID; }
    }

    public enum Scene { FALL, REFUSE, REFUSE_LITE, PEACE, CUT, LOAD, ERASE, END_JUDGE, CLEAR, CHOICE, WAIT, CONTRACT, PACIFIST_SOULLESS }
    public enum FxType { KNIFE_HIT, KNIFE_CRIT, BLOCK, MISS, REFUSE_3D, BOND, PULSE, JUDGE_AWAKEN, RIFT, MARK, SLOT_BREAK,
        KNIFE_RIPOSTE, KNIFE_SHOCKWAVE, KNIFE_AWAKEN, KNIFE_RISE, KNIFE_SHIELD, KNIFE_BLUE, DEFLECT, KNIFE_SOUL, SOUL_DRAW, SOUL_TAKEN, SOUL_STOP }
    public enum GenocideChoice {
        CHECK, BREAK, ERASE;

        public int requiredLevel() {
            return switch (this) {
                case CHECK -> 2;
                case BREAK -> 7;
                case ERASE -> 13;
            };
        }
    }
    public enum Choice { CHECK, PROTECT, CALM }

    public record Action(Choice choice) implements CustomPacketPayload {
        public static final Type<Action> ID = new Type<>(Noellesroles.id("chara_action"));
        static final StreamCodec<FriendlyByteBuf, Action> CODEC = StreamCodec.of(
                (buf, packet) -> buf.writeEnum(packet.choice), buf -> new Action(buf.readEnum(Choice.class)));
        @Override public Type<Action> type() { return ID; }
    }

    public record WorldFx(FxType effect, Vec3 pos, boolean left, boolean rising) implements CustomPacketPayload {
        public WorldFx(FxType effect, Vec3 pos) {
            this(effect, pos, false, effect == FxType.KNIFE_RISE || effect == FxType.KNIFE_RIPOSTE);
        }

        public static boolean slash(FxType type) {
            return type == FxType.KNIFE_HIT || type == FxType.KNIFE_CRIT
                    || type == FxType.KNIFE_RISE || type == FxType.KNIFE_RIPOSTE;
        }

        public static final Type<WorldFx> ID = new Type<>(Noellesroles.id("chara_world_fx"));
        static final StreamCodec<FriendlyByteBuf, WorldFx> CODEC = StreamCodec.of(
                (buf, packet) -> {
                    buf.writeEnum(packet.effect).writeVec3(packet.pos);
                    if (slash(packet.effect)) buf.writeByte((packet.left ? 1 : 0) | (packet.rising ? 2 : 0));
                },
                buf -> {
                    var type = buf.readEnum(FxType.class);
                    Vec3 pos = buf.readVec3();
                    int direction = slash(type) ? buf.readByte() : 0;
                    return new WorldFx(type, pos, (direction & 1) != 0, (direction & 2) != 0);
                });
        @Override public Type<WorldFx> type() { return ID; }
    }

    static void knifeAction(ServerPlayer actor, String action, int durationTicks) {
        var tag = new CompoundTag();
        tag.putUUID("knifeActor", actor.getUUID());
        tag.putString("knifeAction", action);
        tag.putInt("knifeActionTicks", durationTicks);
        var data = CharaRole.data(actor);
        if (data != null) {
            tag.putFloat("knifeRelease", data.releaseTicks);
            tag.putInt("knifeBase", data.awakenBaseTicks);
            if (action.equals("riposte_ready") && data.riposteTarget != null
                    && actor.serverLevel().getPlayerByUUID(data.riposteTarget) instanceof ServerPlayer target) {
                var pos = target.position().add(0, target.getBbHeight() * .6, 0);
                tag.putDouble("cutX", pos.x);
                tag.putDouble("cutY", pos.y);
                tag.putDouble("cutZ", pos.z);
            }
        }
        var packet = new State(tag);
        CharaRole.each(actor.serverLevel(), viewer -> {
            if (viewer.distanceToSqr(actor) <= 48 * 48) ServerPlayNetworking.send(viewer, packet);
        });
    }

    static void fxOnly(ServerPlayer viewer, FxType type, Vec3 pos) {
        ServerPlayNetworking.send(viewer, new WorldFx(type, pos));
    }

    static void fx(ServerPlayer source, FxType type, Vec3 pos) {
        var packet = WorldFx.slash(type) ? slash(source, type, pos) : new WorldFx(type, pos);
        CharaRole.each(source.serverLevel(), viewer -> {
            if (type == FxType.KNIFE_AWAKEN ? viewer.distanceToSqr(source) <= 48 * 48
                    : viewer.position().distanceToSqr(pos) <= 576) ServerPlayNetworking.send(viewer, packet);
        });
    }

    private static WorldFx slash(ServerPlayer source, FxType type, Vec3 pos) {
        var data = CharaRole.data(source);
        boolean returning = data != null && data.releaseTicks > CharaItems.KNIFE_SWEEP_TICKS;
        boolean rising = switch (type) {
            case KNIFE_RIPOSTE -> !returning;
            case KNIFE_HIT -> returning;
            default -> type == FxType.KNIFE_RISE;
        };
        return new WorldFx(type, pos, source.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT, rising);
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
            case "genocide_judge_gun", "guard", "unavailable", "need_spare", "save_immune", "calm_target", "armed", "spent", "bell_already_armed", "gact_locked", "peace_spent", "interrupted", "loaded" -> true;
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

    public record Slash(Vec3 start, Vec3 end, Vec3 secondStart, Vec3 secondEnd, long impact, boolean burst, int warnTicks) implements CustomPacketPayload {
        public static final Type<Slash> ID = new Type<>(Noellesroles.id("chara_slash"));
        static final StreamCodec<FriendlyByteBuf, Slash> CODEC = StreamCodec.of((buf, packet) -> {
            buf.writeVec3(packet.start);
            buf.writeVec3(packet.end);
            buf.writeVec3(packet.secondStart);
            buf.writeVec3(packet.secondEnd);
            buf.writeLong(packet.impact);
            buf.writeBoolean(packet.burst);
            buf.writeVarInt(packet.warnTicks);
        }, buf -> new Slash(buf.readVec3(), buf.readVec3(), buf.readVec3(), buf.readVec3(),
                buf.readLong(), buf.readBoolean(), buf.readVarInt()));
        public Slash(Vec3 start, Vec3 end, Vec3 secondStart, Vec3 secondEnd, long impact, boolean burst) {
            this(start, end, secondStart, secondEnd, impact, burst, burst ? 0 : 15);
        }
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
    public enum SoulAction { ADVANCE, CLEANSE, MISSING, FILE_EMPTIED, FILE_EDITED }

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

    public record HeartbeatPreference(boolean enabled) implements CustomPacketPayload {
        public static final Type<HeartbeatPreference> ID = new Type<>(Noellesroles.id("chara_heartbeat_preference"));
        static final StreamCodec<FriendlyByteBuf, HeartbeatPreference> CODEC = StreamCodec.composite(
                ByteBufCodecs.BOOL, HeartbeatPreference::enabled, HeartbeatPreference::new);
        @Override public Type<HeartbeatPreference> type() { return ID; }
    }

    public static void register() {
        PayloadTypeRegistry.playC2S().register(HeartbeatPreference.ID, HeartbeatPreference.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(HeartbeatPreference.ID, (msg, ctx) ->
                CharaMeta.setHeartbeatEnabled(ctx.player(), msg.enabled()));
        PayloadTypeRegistry.playS2C().register(CharaArchiveSyncS2C.ID, CharaArchiveSyncS2C.CODEC);
        PayloadTypeRegistry.playC2S().register(SoulRequest.ID, SoulRequest.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(SoulRequest.ID, (msg, ctx) -> {
            if (msg.action == SoulAction.ADVANCE) CharaMeta.chooseErase(ctx.player());
            else CharaArchiveSavedData.get(ctx.player().serverLevel()).request(ctx.player(), msg.action);
        });
        PayloadTypeRegistry.playS2C().register(Vision.ID, Vision.CODEC);
        PayloadTypeRegistry.playS2C().register(WorldFx.ID, WorldFx.CODEC);
        PayloadTypeRegistry.playC2S().register(Action.ID, Action.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Action.ID, (msg, ctx) -> {
            var player = ctx.player();
            var data = CharaRole.data(player);
            if (data == null || !CharaRole.active(player)) return;
            if (data.level == 1) data.choose(msg.choice);
            else if (data.level >= 2) data.chooseGenocide(GenocideChoice.values()[msg.choice.ordinal()]);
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
