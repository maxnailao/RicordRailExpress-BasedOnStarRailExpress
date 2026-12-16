package io.wifi.starrailexpress.tutorial;

import io.wifi.starrailexpress.SRE;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.jetbrains.annotations.NotNull;

/** 玩家通过杀手本能键主动开启了透视。 */
public record TutorialInstinctEnabledC2SPayload() implements CustomPacketPayload {
    public static final Type<TutorialInstinctEnabledC2SPayload> ID = new Type<>(
            SRE.id("tutorial_instinct_enabled"));
    public static final StreamCodec<RegistryFriendlyByteBuf, TutorialInstinctEnabledC2SPayload> CODEC = StreamCodec
            .unit(new TutorialInstinctEnabledC2SPayload());

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
