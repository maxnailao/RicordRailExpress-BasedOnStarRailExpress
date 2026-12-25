package io.wifi.starrailexpress.battlepass.network;

import io.wifi.starrailexpress.SRE;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.jetbrains.annotations.NotNull;

/**
 * S2C：向具备 OP 权限的管理员下发编辑器完整数据包
 * （全部赛季摘要 + 选中赛季完整 JSON + 全局配置 JSON + 资产目录提示 JSON + 操作反馈消息）。
 */
public record PassAdminDataS2CPayload(
        boolean openScreen,
        String summariesJson,
        String selectedSeasonJson,
        String globalJson,
        String catalogJson,
        String feedbackMessage,
        boolean feedbackError
) implements CustomPacketPayload {
    public static final Type<PassAdminDataS2CPayload> ID = new Type<>(SRE.id("battle_pass_admin_data"));
    private static final int MAX_LEN = 2_000_000;

    public static final StreamCodec<FriendlyByteBuf, PassAdminDataS2CPayload> CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeBoolean(p.openScreen);
                buf.writeUtf(p.summariesJson == null ? "[]" : p.summariesJson, MAX_LEN);
                buf.writeUtf(p.selectedSeasonJson == null ? "" : p.selectedSeasonJson, MAX_LEN);
                buf.writeUtf(p.globalJson == null ? "" : p.globalJson, MAX_LEN);
                buf.writeUtf(p.catalogJson == null ? "{}" : p.catalogJson, MAX_LEN);
                buf.writeUtf(p.feedbackMessage == null ? "" : p.feedbackMessage, 1024);
                buf.writeBoolean(p.feedbackError);
            },
            buf -> new PassAdminDataS2CPayload(
                    buf.readBoolean(),
                    buf.readUtf(MAX_LEN),
                    buf.readUtf(MAX_LEN),
                    buf.readUtf(MAX_LEN),
                    buf.readUtf(MAX_LEN),
                    buf.readUtf(1024),
                    buf.readBoolean()
            )
    );

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
