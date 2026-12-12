package io.wifi.starrailexpress.network;

import io.wifi.starrailexpress.SRE;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import org.jetbrains.annotations.NotNull;

/**
 * 摸头动画同步包：服务端在“摸头爱好者”摸到玩家后发给附近客户端，
 * 客户端据此播放与 PatPat 一致的手部贴图、目标压缩和音效。
 */
public record PatS2CPayload(int patterId, int targetId) implements CustomPacketPayload {
    public static final Type<PatS2CPayload> ID = new Type<>(SRE.id("pat_anim"));
    public static final StreamCodec<RegistryFriendlyByteBuf, PatS2CPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, PatS2CPayload::patterId,
            ByteBufCodecs.VAR_INT, PatS2CPayload::targetId,
            PatS2CPayload::new);

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
