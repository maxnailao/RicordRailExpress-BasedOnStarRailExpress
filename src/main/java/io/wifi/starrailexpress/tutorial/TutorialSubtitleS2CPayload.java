package io.wifi.starrailexpress.tutorial;

import io.wifi.starrailexpress.SRE;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.jetbrains.annotations.NotNull;

/**
 * 服务端 → 客户端：新手教程字幕。
 *
 * <p>客户端会把字幕显示在原版 actionbar 的位置，并把字体略微放大。
 * 本类只携带数据，不引用任何客户端类型，服务端可以安全加载。</p>
 *
 * @param text          字幕文本
 * @param durationTicks 显示时长（刻）
 */
public record TutorialSubtitleS2CPayload(Component text, int durationTicks) implements CustomPacketPayload {
    public static final Type<TutorialSubtitleS2CPayload> ID = new Type<>(
            SRE.id("tutorial_subtitle"));
    public static final StreamCodec<RegistryFriendlyByteBuf, TutorialSubtitleS2CPayload> CODEC = StreamCodec.composite(
            ComponentSerialization.TRUSTED_STREAM_CODEC, TutorialSubtitleS2CPayload::text,
            ByteBufCodecs.VAR_INT, TutorialSubtitleS2CPayload::durationTicks,
            TutorialSubtitleS2CPayload::new);

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
