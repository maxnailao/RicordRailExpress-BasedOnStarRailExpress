package io.wifi.starrailexpress.tutorial;

import io.wifi.starrailexpress.SRE;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.jetbrains.annotations.NotNull;

/**
 * 客户端 → 服务端：玩家关闭了职业介绍界面。
 *
 * <p>新手教程只在「查看职业介绍」这一步把该消息当作通过条件，
 * 其它步骤收到后会直接忽略。</p>
 */
public record TutorialRoleIntroClosedC2SPayload() implements CustomPacketPayload {
    public static final Type<TutorialRoleIntroClosedC2SPayload> ID = new Type<>(
            SRE.id("tutorial_role_intro_closed"));
    public static final StreamCodec<RegistryFriendlyByteBuf, TutorialRoleIntroClosedC2SPayload> CODEC = StreamCodec
            .unit(new TutorialRoleIntroClosedC2SPayload());

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
