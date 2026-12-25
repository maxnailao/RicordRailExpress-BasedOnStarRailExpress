package io.wifi.starrailexpress.battlepass.network;

import io.wifi.starrailexpress.SRE;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.jetbrains.annotations.NotNull;

/**
 * C2S：管理员在游戏内可视化编辑器发出的管理与保存操作（服务端强制校验 permission >= 2）。
 */
public record PassAdminActionC2SPayload(String action, String arg1, String arg2, String payloadJson)
        implements CustomPacketPayload {
    public static final Type<PassAdminActionC2SPayload> ID = new Type<>(SRE.id("battle_pass_admin_action"));
    private static final int MAX_LEN = 2_000_000;

    public static final String ACT_OPEN_EDITOR = "open_editor";
    public static final String ACT_SELECT_SEASON = "select_season";
    public static final String ACT_SAVE_SEASON = "save_season";
    public static final String ACT_SAVE_GLOBAL = "save_global";
    public static final String ACT_CREATE_BLANK = "create_blank";
    public static final String ACT_GENERATE_50 = "generate_50";
    public static final String ACT_CLONE_SEASON = "clone_season";
    public static final String ACT_SWITCH_ACTIVE = "switch_active";
    public static final String ACT_RELOAD_DISK = "reload_disk";
    public static final String ACT_PLAYER_VOUCHER_GIVE = "player_voucher_give";
    public static final String ACT_PLAYER_VOUCHER_TAKE = "player_voucher_take";
    public static final String ACT_PLAYER_ADD_XP = "player_add_xp";
    public static final String ACT_PLAYER_UNLOCK_PREMIUM = "player_unlock_premium";
    public static final String ACT_PLAYER_RESET_PACT = "player_reset_pact";

    public static final StreamCodec<FriendlyByteBuf, PassAdminActionC2SPayload> CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeUtf(p.action == null ? "" : p.action, 64);
                buf.writeUtf(p.arg1 == null ? "" : p.arg1, 256);
                buf.writeUtf(p.arg2 == null ? "" : p.arg2, 256);
                buf.writeUtf(p.payloadJson == null ? "" : p.payloadJson, MAX_LEN);
            },
            buf -> new PassAdminActionC2SPayload(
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
