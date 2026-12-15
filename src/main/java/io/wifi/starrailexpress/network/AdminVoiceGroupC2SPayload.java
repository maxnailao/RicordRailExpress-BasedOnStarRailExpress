package io.wifi.starrailexpress.network;

import io.wifi.starrailexpress.SRE;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 客户端（管理员后台）→ 服务端：快捷语音群聊请求。
 *
 * <p>请求把 {@code players} 中的在线玩家从当前语音群组移出，强制拉入一个
 * 隐藏的新语音群组。服务端会再次校验管理员权限（权限 2）。</p>
 *
 * @param groupName 新语音群组的显示名称
 * @param players   要拉入的玩家 UUID
 */
public record AdminVoiceGroupC2SPayload(String groupName, List<UUID> players) implements CustomPacketPayload {

    /** 一次请求最多携带的玩家数量（防御性上限）。 */
    public static final int MAX_PLAYERS = 64;
    /** 群组名称最大长度，与 Simple Voice Chat 的 Builder 截断长度一致。 */
    public static final int MAX_NAME_LENGTH = 16;

    public static final Type<AdminVoiceGroupC2SPayload> ID =
            new Type<>(SRE.id("admin_voice_group"));
    public static final StreamCodec<FriendlyByteBuf, AdminVoiceGroupC2SPayload> CODEC =
            StreamCodec.ofMember(AdminVoiceGroupC2SPayload::encode, AdminVoiceGroupC2SPayload::decode);

    private static void encode(AdminVoiceGroupC2SPayload payload, FriendlyByteBuf buf) {
        String name = payload.groupName() == null ? "" : payload.groupName();
        if (name.length() > MAX_NAME_LENGTH) name = name.substring(0, MAX_NAME_LENGTH);
        buf.writeUtf(name, MAX_NAME_LENGTH);
        List<UUID> players = payload.players() == null ? List.of() : payload.players();
        int n = Math.min(players.size(), MAX_PLAYERS);
        buf.writeVarInt(n);
        for (int i = 0; i < n; i++) {
            UUID id = players.get(i);
            buf.writeUUID(id == null ? new UUID(0L, 0L) : id);
        }
    }

    private static AdminVoiceGroupC2SPayload decode(FriendlyByteBuf buf) {
        String name = buf.readUtf(MAX_NAME_LENGTH);
        int n = Math.max(0, Math.min(buf.readVarInt(), MAX_PLAYERS));
        List<UUID> players = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            players.add(buf.readUUID());
        }
        return new AdminVoiceGroupC2SPayload(name, players);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
