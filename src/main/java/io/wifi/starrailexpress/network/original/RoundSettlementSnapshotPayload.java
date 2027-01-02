package io.wifi.starrailexpress.network.original;

import io.wifi.starrailexpress.SRE;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * 停局时服务端推送给客户端的轻量 2D 结算快照。
 *
 * <p>纯服务端/网络共享数据契约，禁止引用任何客户端类。</p>
 */
public record RoundSettlementSnapshotPayload(
        String mapId,
        String modeId,
        int durationSeconds,
        int winStatusOrdinal,
        String customWinnerId,
        int customWinnerColor,
        String looseEndWinnerName,
        Optional<UUID> mvpUuid,
        List<PlayerEntry> players,
        List<HighlightAward> awards,
        List<TimelineEntry> timeline) implements CustomPacketPayload {

    public static final int MAX_PLAYERS = 128;
    public static final int MAX_AWARDS = 6;
    public static final int MAX_TIMELINE = 48;

    public static final int TEAM_CIVILIAN = 0;
    public static final int TEAM_VIGILANTE = 1;
    public static final int TEAM_KILLER = 2;
    public static final int TEAM_NEUTRAL = 3;
    public static final int TEAM_LOOSE_END = 4;

    public static final Type<RoundSettlementSnapshotPayload> ID = new Type<>(SRE.id("round_settlement_snapshot"));

    public static final StreamCodec<FriendlyByteBuf, RoundSettlementSnapshotPayload> CODEC = StreamCodec.of(
            RoundSettlementSnapshotPayload::write,
            RoundSettlementSnapshotPayload::read);

    public RoundSettlementSnapshotPayload {
        mapId = mapId == null ? "" : mapId;
        modeId = modeId == null ? "" : modeId;
        durationSeconds = Math.max(0, durationSeconds);
        customWinnerId = customWinnerId == null ? "" : customWinnerId;
        looseEndWinnerName = looseEndWinnerName == null ? "" : looseEndWinnerName;
        mvpUuid = mvpUuid == null ? Optional.empty() : mvpUuid;
        players = players == null ? List.of() : List.copyOf(players);
        awards = awards == null ? List.of() : List.copyOf(awards);
        timeline = timeline == null ? List.of() : List.copyOf(timeline);
    }

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return ID;
    }

    private static void write(FriendlyByteBuf buf, RoundSettlementSnapshotPayload p) {
        buf.writeUtf(truncate(p.mapId, 96), 96);
        buf.writeUtf(truncate(p.modeId, 96), 96);
        buf.writeVarInt(p.durationSeconds);
        buf.writeVarInt(p.winStatusOrdinal);
        buf.writeUtf(truncate(p.customWinnerId, 96), 96);
        buf.writeInt(p.customWinnerColor);
        buf.writeUtf(truncate(p.looseEndWinnerName, 64), 64);
        buf.writeBoolean(p.mvpUuid.isPresent());
        p.mvpUuid.ifPresent(buf::writeUUID);

        int playerCount = Math.min(MAX_PLAYERS, p.players.size());
        buf.writeVarInt(playerCount);
        for (int i = 0; i < playerCount; i++) {
            PlayerEntry e = p.players.get(i);
            buf.writeUUID(e.uuid());
            buf.writeUtf(truncate(e.name(), 48), 48);
            buf.writeUtf(truncate(e.roleId(), 96), 96);
            buf.writeByte(e.teamBucket());
            buf.writeBoolean(e.winner());
            buf.writeBoolean(e.dead());
            buf.writeBoolean(e.killedBySnowHunter());
            buf.writeVarInt(Math.max(0, e.kills()));
            buf.writeVarInt(Math.max(0, e.tasks()));
        }

        int awardCount = Math.min(MAX_AWARDS, p.awards.size());
        buf.writeVarInt(awardCount);
        for (int i = 0; i < awardCount; i++) {
            HighlightAward a = p.awards.get(i);
            buf.writeUtf(truncate(a.titleKey(), 96), 96);
            buf.writeBoolean(a.playerUuid() != null);
            if (a.playerUuid() != null) {
                buf.writeUUID(a.playerUuid());
            }
            buf.writeUtf(truncate(a.playerName(), 48), 48);
            buf.writeUtf(truncate(a.roleId(), 96), 96);
            buf.writeUtf(truncate(a.valueText(), 48), 48);
        }

        int eventCount = Math.min(MAX_TIMELINE, p.timeline.size());
        buf.writeVarInt(eventCount);
        for (int i = 0; i < eventCount; i++) {
            TimelineEntry t = p.timeline.get(i);
            buf.writeVarInt(Math.max(0, t.relativeSeconds()));
            buf.writeUtf(truncate(t.eventType(), 48), 48);
            buf.writeUtf(truncate(t.actorRoleId(), 96), 96);
            buf.writeUtf(truncate(t.targetRoleId(), 96), 96);
            buf.writeUtf(truncate(t.summary(), 140), 140);
        }
    }

    private static RoundSettlementSnapshotPayload read(FriendlyByteBuf buf) {
        String mapId = buf.readUtf(96);
        String modeId = buf.readUtf(96);
        int durationSeconds = Math.max(0, buf.readVarInt());
        int winStatusOrdinal = buf.readVarInt();
        String customWinnerId = buf.readUtf(96);
        int customWinnerColor = buf.readInt();
        String looseEndWinnerName = buf.readUtf(64);
        Optional<UUID> mvpUuid = buf.readBoolean() ? Optional.of(buf.readUUID()) : Optional.empty();

        int playerCount = Math.min(MAX_PLAYERS, Math.max(0, buf.readVarInt()));
        List<PlayerEntry> players = new ArrayList<>(playerCount);
        for (int i = 0; i < playerCount; i++) {
            players.add(new PlayerEntry(
                    buf.readUUID(),
                    buf.readUtf(48),
                    buf.readUtf(96),
                    buf.readByte(),
                    buf.readBoolean(),
                    buf.readBoolean(),
                    buf.readBoolean(),
                    Math.max(0, buf.readVarInt()),
                    Math.max(0, buf.readVarInt())));
        }

        int awardCount = Math.min(MAX_AWARDS, Math.max(0, buf.readVarInt()));
        List<HighlightAward> awards = new ArrayList<>(awardCount);
        for (int i = 0; i < awardCount; i++) {
            String titleKey = buf.readUtf(96);
            UUID playerUuid = buf.readBoolean() ? buf.readUUID() : null;
            String playerName = buf.readUtf(48);
            String roleId = buf.readUtf(96);
            String valueText = buf.readUtf(48);
            awards.add(new HighlightAward(titleKey, playerUuid, playerName, roleId, valueText));
        }

        int eventCount = Math.min(MAX_TIMELINE, Math.max(0, buf.readVarInt()));
        List<TimelineEntry> timeline = new ArrayList<>(eventCount);
        for (int i = 0; i < eventCount; i++) {
            timeline.add(new TimelineEntry(
                    Math.max(0, buf.readVarInt()),
                    buf.readUtf(48),
                    buf.readUtf(96),
                    buf.readUtf(96),
                    buf.readUtf(140)));
        }

        return new RoundSettlementSnapshotPayload(
                mapId, modeId, durationSeconds, winStatusOrdinal,
                customWinnerId, customWinnerColor, looseEndWinnerName,
                mvpUuid, players, awards, timeline);
    }

    private static String truncate(@Nullable String s, int maxLen) {
        if (s == null) {
            return "";
        }
        return s.length() <= maxLen ? s : s.substring(0, maxLen);
    }

    public record PlayerEntry(
            UUID uuid,
            String name,
            String roleId,
            int teamBucket,
            boolean winner,
            boolean dead,
            boolean killedBySnowHunter,
            int kills,
            int tasks) {
        public PlayerEntry {
            name = name == null ? "" : name;
            roleId = roleId == null ? "" : roleId;
        }
    }

    public record HighlightAward(
            String titleKey,
            @Nullable UUID playerUuid,
            String playerName,
            String roleId,
            String valueText) {
        public HighlightAward {
            titleKey = titleKey == null ? "" : titleKey;
            playerName = playerName == null ? "" : playerName;
            roleId = roleId == null ? "" : roleId;
            valueText = valueText == null ? "" : valueText;
        }
    }

    public record TimelineEntry(
            int relativeSeconds,
            String eventType,
            String actorRoleId,
            String targetRoleId,
            String summary) {
        public TimelineEntry {
            eventType = eventType == null ? "" : eventType;
            actorRoleId = actorRoleId == null ? "" : actorRoleId;
            targetRoleId = targetRoleId == null ? "" : targetRoleId;
            summary = summary == null ? "" : summary;
        }
    }
}
