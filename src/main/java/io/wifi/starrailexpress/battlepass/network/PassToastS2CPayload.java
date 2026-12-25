package io.wifi.starrailexpress.battlepass.network;

import io.wifi.starrailexpress.SRE;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.jetbrains.annotations.NotNull;

/**
 * S2C：通行证升级 / 完成任务 / 获得曜金券 / 领奖反馈的轻提示浮条。
 */
public record PassToastS2CPayload(String badge, String title, String detail, int accentColor) implements CustomPacketPayload {
    public static final Type<PassToastS2CPayload> ID = new Type<>(SRE.id("battle_pass_toast"));

    public static final StreamCodec<FriendlyByteBuf, PassToastS2CPayload> CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeUtf(p.badge == null ? "" : p.badge, 64);
                buf.writeUtf(p.title == null ? "" : p.title, 256);
                buf.writeUtf(p.detail == null ? "" : p.detail, 512);
                buf.writeInt(p.accentColor);
            },
            buf -> new PassToastS2CPayload(buf.readUtf(64), buf.readUtf(256), buf.readUtf(512), buf.readInt())
    );

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
