package org.agmas.noellesroles.game.apocalypse;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.agmas.noellesroles.Noellesroles;

/**
 * 全图天启揭印电影级演出包（绝不使用原版 Title，客户端自绘高规格影院横幅+暗角+雷闪+镜头震动）。
 */
public record ApocalypseCinematicPayload(String knight, int stage, int revealedMask,
                                         String carrierName) implements CustomPacketPayload {
    public static final Type<ApocalypseCinematicPayload> ID =
            new Type<>(Noellesroles.id("apocalypse_cinematic"));
    public static final StreamCodec<FriendlyByteBuf, ApocalypseCinematicPayload> CODEC =
            StreamCodec.ofMember(ApocalypseCinematicPayload::write, ApocalypseCinematicPayload::read);

    public static void register() {
        PayloadTypeRegistry.playS2C().register(ID, CODEC);
    }

    private void write(FriendlyByteBuf buf) {
        buf.writeUtf(knight);
        buf.writeVarInt(stage);
        buf.writeVarInt(revealedMask);
        buf.writeUtf(carrierName);
    }

    private static ApocalypseCinematicPayload read(FriendlyByteBuf buf) {
        return new ApocalypseCinematicPayload(buf.readUtf(), buf.readVarInt(), buf.readVarInt(), buf.readUtf());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
