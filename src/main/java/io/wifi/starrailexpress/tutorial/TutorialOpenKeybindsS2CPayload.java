package io.wifi.starrailexpress.tutorial;

import io.wifi.starrailexpress.SRE;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.jetbrains.annotations.NotNull;

/**
 * 服务端 → 客户端：打开新手教程的常用按键调整界面。
 */
public record TutorialOpenKeybindsS2CPayload() implements CustomPacketPayload {
    public static final Type<TutorialOpenKeybindsS2CPayload> ID = new Type<>(
            SRE.id("tutorial_open_keybinds"));
    public static final StreamCodec<RegistryFriendlyByteBuf, TutorialOpenKeybindsS2CPayload> CODEC = StreamCodec
            .unit(new TutorialOpenKeybindsS2CPayload());

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
