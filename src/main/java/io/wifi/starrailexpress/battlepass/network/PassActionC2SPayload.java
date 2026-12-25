package io.wifi.starrailexpress.battlepass.network;

import io.wifi.starrailexpress.SRE;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.jetbrains.annotations.NotNull;

/**
 * C2S：玩家在通行证界面发起的交互请求（全部由服务端权威校验执行）。
 */
public record PassActionC2SPayload(String action, int intParam, String strParam) implements CustomPacketPayload {
    public static final Type<PassActionC2SPayload> ID = new Type<>(SRE.id("battle_pass_action"));

    public static final String ACT_REQUEST_SYNC = "request_sync";
    public static final String ACT_CLAIM_FREE = "claim_free";
    public static final String ACT_CLAIM_PREMIUM = "claim_premium";
    public static final String ACT_CLAIM_OVERFLOW = "claim_overflow";
    public static final String ACT_CLAIM_ALL = "claim_all";
    public static final String ACT_BUY_PREMIUM = "buy_premium";
    public static final String ACT_CLAIM_WEEKLY_MILESTONE = "claim_weekly_milestone";
    public static final String ACT_BUY_EXCHANGE = "buy_exchange";
    public static final String ACT_SELECT_BRANCH = "select_branch";
    public static final String ACT_CLAIM_BRANCH = "claim_branch";
    public static final String ACT_SIGN_PACT = "sign_pact";
    public static final String ACT_OPEN_DOSSIER = "open_dossier";

    public static final StreamCodec<FriendlyByteBuf, PassActionC2SPayload> CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeUtf(p.action == null ? "" : p.action, 64);
                buf.writeVarInt(p.intParam);
                buf.writeUtf(p.strParam == null ? "" : p.strParam, 256);
            },
            buf -> new PassActionC2SPayload(buf.readUtf(64), buf.readVarInt(), buf.readUtf(256))
    );

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
