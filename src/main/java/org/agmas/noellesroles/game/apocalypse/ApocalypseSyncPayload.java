package org.agmas.noellesroles.game.apocalypse;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.agmas.noellesroles.Noellesroles;

import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

public record ApocalypseSyncPayload(String knight, Stage stage, boolean resonance, boolean crusade,
                                    int revealedMask,
                                    List<Line> lines, List<Highlight> highlights,
                                    int bountyCooldownTicks, @Nullable UUID bountyTarget, int bountyRemainingTicks,
                                    boolean bountyPaused, int tempShieldCount, int tempShieldRemainingTicks,
                                    int tempShieldMaxTicks) implements CustomPacketPayload {
    public static final Type<ApocalypseSyncPayload> ID = new Type<>(Noellesroles.id("apocalypse_sync"));
    public static final StreamCodec<FriendlyByteBuf, ApocalypseSyncPayload> CODEC =
            StreamCodec.ofMember(ApocalypseSyncPayload::write, ApocalypseSyncPayload::read);

    public enum Stage { HIDDEN, HOST, SEALED, KNIGHT }

    public enum LineState { INFO, PENDING, COMPLETE, TRIAL }

    public record Line(String key, List<String> args, LineState state, int progress, int target) {
        public Line {
            args = List.copyOf(args);
        }

        private void write(FriendlyByteBuf buf) {
            buf.writeUtf(key);
            buf.writeCollection(args, FriendlyByteBuf::writeUtf);
            buf.writeEnum(state);
            buf.writeVarInt(progress);
            buf.writeVarInt(target);
        }

        private static Line read(FriendlyByteBuf buf) {
            return new Line(buf.readUtf(), buf.readList(FriendlyByteBuf::readUtf),
                    buf.readEnum(LineState.class), buf.readVarInt(), buf.readVarInt());
        }
    }

    public record Highlight(int entityId, int color, boolean instinctOnly, BlockPos fallbackPosition) {
        private void write(FriendlyByteBuf buf) {
            buf.writeVarInt(entityId);
            buf.writeInt(color);
            buf.writeBoolean(instinctOnly);
            buf.writeNullable(fallbackPosition, (buffer, pos) -> buffer.writeBlockPos(pos));
        }

        private static Highlight read(FriendlyByteBuf buf) {
            return new Highlight(buf.readVarInt(), buf.readInt(), buf.readBoolean(),
                    buf.readNullable(buffer -> buffer.readBlockPos()));
        }
    }

    public ApocalypseSyncPayload {
        lines = List.copyOf(lines);
        highlights = List.copyOf(highlights);
    }

    public ApocalypseSyncPayload(String knight, Stage stage, boolean resonance, boolean crusade, List<Line> lines) {
        this(knight, stage, resonance, crusade, 0, lines, List.of(), 0, null, 0, false, 0, 0, 0);
    }

    boolean shouldSend(@Nullable ApocalypseSyncPayload previous, boolean refreshTimers) {
        if (previous == null) return stage != Stage.HIDDEN || revealedMask != 0 || !highlights.isEmpty();
        if (refreshTimers) return !equals(previous);
        return stage != previous.stage || !knight.equals(previous.knight) || resonance != previous.resonance
                || crusade != previous.crusade || revealedMask != previous.revealedMask
                || !lines.equals(previous.lines) || !highlights.equals(previous.highlights)
                || !java.util.Objects.equals(bountyTarget, previous.bountyTarget)
                || bountyPaused != previous.bountyPaused
                || (bountyCooldownTicks > 0) != (previous.bountyCooldownTicks > 0)
                || (bountyRemainingTicks > 0) != (previous.bountyRemainingTicks > 0)
                || tempShieldCount != previous.tempShieldCount
                || tempShieldMaxTicks != previous.tempShieldMaxTicks
                || (tempShieldRemainingTicks > 0) != (previous.tempShieldRemainingTicks > 0);
    }

    public static void register() {
        PayloadTypeRegistry.playS2C().register(ID, CODEC);
        ApocalypseCinematicPayload.register();
        RedBountyPayload.register();
    }

    private void write(FriendlyByteBuf buf) {
        buf.writeUtf(knight);
        buf.writeEnum(stage);
        buf.writeBoolean(resonance);
        buf.writeBoolean(crusade);
        buf.writeVarInt(revealedMask);
        buf.writeCollection(lines, (buffer, line) -> line.write(buffer));
        buf.writeCollection(highlights, (buffer, highlight) -> highlight.write(buffer));
        buf.writeVarInt(bountyCooldownTicks);
        buf.writeNullable(bountyTarget, (buffer, target) -> buffer.writeUUID(target));
        buf.writeVarInt(bountyRemainingTicks);
        buf.writeBoolean(bountyPaused);
        buf.writeVarInt(tempShieldCount);
        buf.writeVarInt(tempShieldRemainingTicks);
        buf.writeVarInt(tempShieldMaxTicks);
    }

    private static ApocalypseSyncPayload read(FriendlyByteBuf buf) {
        return new ApocalypseSyncPayload(buf.readUtf(), buf.readEnum(Stage.class), buf.readBoolean(),
                buf.readBoolean(), buf.readVarInt(), buf.readList(Line::read), buf.readList(Highlight::read),
                buf.readVarInt(), buf.readNullable(buffer -> buffer.readUUID()), buf.readVarInt(), buf.readBoolean(),
                buf.readVarInt(), buf.readVarInt(), buf.readVarInt());
    }

    @Override
    public Type<ApocalypseSyncPayload> type() {
        return ID;
    }
}
