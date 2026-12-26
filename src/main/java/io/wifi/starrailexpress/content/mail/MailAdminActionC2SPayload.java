package io.wifi.starrailexpress.content.mail;

import io.wifi.starrailexpress.SRE;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.jetbrains.annotations.NotNull;

/**
 * C2S：管理员在可视化邮件后台发出的操作请求（服务端强制校验 permission >= 2）。
 */
public record MailAdminActionC2SPayload(String action, String arg1, String arg2, String payloadJson)
        implements CustomPacketPayload {
    public static final Type<MailAdminActionC2SPayload> ID = new Type<>(SRE.id("mail_admin_action"));
    private static final int MAX_LEN = 2_000_000;

    public static final String ACT_OPEN = "open";
    public static final String ACT_REFRESH = "refresh";
    public static final String ACT_SEND = "send";
    public static final String ACT_INSPECT_PLAYER = "inspect_player";
    public static final String ACT_DELETE_MAIL = "delete_mail";
    public static final String ACT_CLEAR_PLAYER = "clear_player";
    public static final String ACT_SAVE_TEMPLATE = "save_template";
    public static final String ACT_DELETE_TEMPLATE = "delete_template";

    public static final StreamCodec<FriendlyByteBuf, MailAdminActionC2SPayload> CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeUtf(p.action == null ? "" : p.action, 64);
                buf.writeUtf(p.arg1 == null ? "" : p.arg1, 256);
                buf.writeUtf(p.arg2 == null ? "" : p.arg2, 256);
                buf.writeUtf(p.payloadJson == null ? "" : p.payloadJson, MAX_LEN);
            },
            buf -> new MailAdminActionC2SPayload(
                    buf.readUtf(64),
                    buf.readUtf(256),
                    buf.readUtf(256),
                    buf.readUtf(MAX_LEN)
            )
    );

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
