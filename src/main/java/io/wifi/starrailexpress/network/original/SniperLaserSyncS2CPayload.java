package io.wifi.starrailexpress.network.original;

import io.wifi.starrailexpress.SRE;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.jetbrains.annotations.NotNull;

import java.util.UUID;

/**
 * 服务端 → 全员客户端：广播某名狙击手是否处于开镜激光瞄准状态。
 */
public record SniperLaserSyncS2CPayload(UUID shooterId, boolean aiming) implements CustomPacketPayload {
    public static final Type<SniperLaserSyncS2CPayload> TYPE = new Type<>(SRE.id("sniper_laser_sync_s2c"));
    public static final StreamCodec<FriendlyByteBuf, SniperLaserSyncS2CPayload> STREAM_CODEC = StreamCodec.ofMember(
            SniperLaserSyncS2CPayload::write,
            SniperLaserSyncS2CPayload::new
    );

    private SniperLaserSyncS2CPayload(FriendlyByteBuf buf) {
        this(buf.readUUID(), buf.readBoolean());
    }

    private void write(FriendlyByteBuf buf) {
        buf.writeUUID(shooterId);
        buf.writeBoolean(aiming);
    }

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
