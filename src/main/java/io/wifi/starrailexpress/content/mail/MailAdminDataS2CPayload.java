package io.wifi.starrailexpress.content.mail;

import io.wifi.starrailexpress.SRE;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.jetbrains.annotations.NotNull;

/**
 * S2C：向 OP 管理员下发邮件管理后台快照数据
 * （在线与离线全服玩家名册 + 资产图标目录 + 常用模板 + 查阅目标玩家邮箱 + 操作反馈）。
 */
public record MailAdminDataS2CPayload(
        boolean openScreen,
        String playersJson,
        String catalogJson,
        String templatesJson,
        String inspectedUuid,
        String inspectedName,
        String inspectedMailsJson,
        String feedbackMessage,
        boolean feedbackError
) implements CustomPacketPayload {
    public static final Type<MailAdminDataS2CPayload> ID = new Type<>(SRE.id("mail_admin_data"));
    private static final int MAX_LEN = 2_000_000;

    public static final StreamCodec<FriendlyByteBuf, MailAdminDataS2CPayload> CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeBoolean(p.openScreen);
                buf.writeUtf(p.playersJson == null ? "[]" : p.playersJson, MAX_LEN);
                buf.writeUtf(p.catalogJson == null ? "{}" : p.catalogJson, MAX_LEN);
                buf.writeUtf(p.templatesJson == null ? "[]" : p.templatesJson, MAX_LEN);
                buf.writeUtf(p.inspectedUuid == null ? "" : p.inspectedUuid, 64);
                buf.writeUtf(p.inspectedName == null ? "" : p.inspectedName, 128);
                buf.writeUtf(p.inspectedMailsJson == null ? "[]" : p.inspectedMailsJson, MAX_LEN);
                buf.writeUtf(p.feedbackMessage == null ? "" : p.feedbackMessage, 1024);
                buf.writeBoolean(p.feedbackError);
            },
            buf -> new MailAdminDataS2CPayload(
                    buf.readBoolean(),
                    buf.readUtf(MAX_LEN),
                    buf.readUtf(MAX_LEN),
                    buf.readUtf(MAX_LEN),
                    buf.readUtf(64),
                    buf.readUtf(128),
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
