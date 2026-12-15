package io.wifi.starrailexpress.tutorial;

import io.wifi.starrailexpress.SRE;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.jetbrains.annotations.NotNull;

/**
 * 客户端 → 服务端：玩家已完成常用按键调整并关闭界面。
 */
public record TutorialKeybindsDoneC2SPayload() implements CustomPacketPayload {
    public static final Type<TutorialKeybindsDoneC2SPayload> ID = new Type<>(
            SRE.id("tutorial_keybinds_done"));
    public static final StreamCodec<RegistryFriendlyByteBuf, TutorialKeybindsDoneC2SPayload> CODEC = StreamCodec
            .unit(new TutorialKeybindsDoneC2SPayload());

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
