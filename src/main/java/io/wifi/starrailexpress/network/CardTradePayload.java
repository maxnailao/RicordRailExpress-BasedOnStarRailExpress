package io.wifi.starrailexpress.network;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.backpack.TradeCard;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;
import java.util.UUID;

public final class CardTradePayload {
    private CardTradePayload() {}

    public enum Action { QUERY, SEND, ACCEPT, DECLINE, CANCEL }
    public enum Result { NONE, SENT, DONE, DECLINED, CANCELLED, EXPIRED, OFFLINE, INVALID, BUSY, LIMIT, DUPLICATE, STOCK, FULL }

    /** SEND 携带目标玩家 UUID 和两张卡，其余操作仅以服务器签发的申请 ID 为准。 */
    public record Request(Action action, UUID id, TradeCard give, TradeCard take) implements CustomPacketPayload {
        public static final Type<Request> ID = new Type<>(SRE.id("card_trade_request"));
        public static final StreamCodec<FriendlyByteBuf, Request> CODEC =
                StreamCodec.ofMember(Request::encode, Request::decode);

        public static Request query() {
            return new Request(Action.QUERY, null, null, null);
        }

        private void encode(FriendlyByteBuf buf) {
            buf.writeEnum(action);
            if (action != Action.QUERY) buf.writeUUID(id);
            if (action == Action.SEND) {
                buf.writeEnum(give);
                buf.writeEnum(take);
            }
        }

        private static Request decode(FriendlyByteBuf buf) {
            Action action = buf.readEnum(Action.class);
            if (action == Action.QUERY) return query();
            UUID id = buf.readUUID();
            if (action == Action.SEND)
                return new Request(action, id, buf.readEnum(TradeCard.class), buf.readEnum(TradeCard.class));
            return new Request(action, id, null, null);
        }

        @Override public Type<Request> type() { return ID; }
    }

    /** 两端均按查看者视角展示「我付出 / 我获得」，不向他人同步持卡数量。 */
    public record Offer(UUID id, String peer, boolean incoming, TradeCard give, TradeCard take, int seconds) {}

    public record Snapshot(List<Offer> offers, Result result, String peer) implements CustomPacketPayload {
        public static final Type<Snapshot> ID = new Type<>(SRE.id("card_trade_snapshot"));
        public static final StreamCodec<FriendlyByteBuf, Snapshot> CODEC =
                StreamCodec.ofMember(Snapshot::encode, Snapshot::decode);

        private void encode(FriendlyByteBuf buf) {
            buf.writeEnum(result);
            buf.writeUtf(peer, 64);
            buf.writeCollection(offers, (b, offer) -> {
                b.writeUUID(offer.id);
                b.writeUtf(offer.peer, 64);
                b.writeBoolean(offer.incoming);
                b.writeEnum(offer.give);
                b.writeEnum(offer.take);
                b.writeVarInt(offer.seconds);
            });
        }

        private static Snapshot decode(FriendlyByteBuf buf) {
            Result result = buf.readEnum(Result.class);
            String peer = buf.readUtf(64);
            List<Offer> offers = buf.readList(b -> new Offer(b.readUUID(), b.readUtf(64), b.readBoolean(),
                    b.readEnum(TradeCard.class), b.readEnum(TradeCard.class), b.readVarInt()));
            return new Snapshot(offers, result, peer);
        }

        public int incomingCount() {
            return (int) offers.stream().filter(Offer::incoming).count();
        }

        @Override public Type<Snapshot> type() { return ID; }
    }
}
