package io.wifi.starrailexpress.tutorial;

import io.wifi.starrailexpress.SRE;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.jetbrains.annotations.NotNull;

/**
 * 服务端 → 客户端：新手教程的常驻操作提示。
 *
 * <p>提示会一直显示在 actionbar 位置，直到服务端发送空文本清除。
 * 发送 {@link Component#empty()} 表示清除当前提示。</p>
 *
 * @param text 提示文本；空文本表示清除
 */
public record TutorialHintS2CPayload(Component text) implements CustomPacketPayload {
    public static final Type<TutorialHintS2CPayload> ID = new Type<>(
            SRE.id("tutorial_hint"));
    public static final StreamCodec<RegistryFriendlyByteBuf, TutorialHintS2CPayload> CODEC = StreamCodec.composite(
            ComponentSerialization.TRUSTED_STREAM_CODEC, TutorialHintS2CPayload::text,
            TutorialHintS2CPayload::new);

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
