package io.wifi.starrailexpress.network;

import io.wifi.starrailexpress.SRE;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.jetbrains.annotations.NotNull;

/**
 * 老吴围巾受击哈气动画同步包：服务端在佩戴老吴围巾的玩家被左键击打后发给附近客户端，
 * 客户端据此触发围巾上橘猫的炸毛哈气动画。
 */
public record LaowuScarfHissS2CPayload(int targetEntityId) implements CustomPacketPayload {
    public static final Type<LaowuScarfHissS2CPayload> ID = new Type<>(SRE.id("laowu_scarf_hiss"));
    public static final StreamCodec<RegistryFriendlyByteBuf, LaowuScarfHissS2CPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, LaowuScarfHissS2CPayload::targetEntityId,
            LaowuScarfHissS2CPayload::new);

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
