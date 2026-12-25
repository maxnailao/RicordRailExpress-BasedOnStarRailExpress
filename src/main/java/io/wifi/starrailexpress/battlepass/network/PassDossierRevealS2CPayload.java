package io.wifi.starrailexpress.battlepass.network;

import io.wifi.starrailexpress.SRE;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.jetbrains.annotations.NotNull;

/**
 * S2C：密室火漆三选一案卷拆封结果回包（含保底主奖、所选加码与另外两封擦肩而过的加码预览）。
 */
public record PassDossierRevealS2CPayload(
        int level,
        boolean premium,
        int pickedIndex,
        String baseSummary,
        String pickedBonusLabel,
        String otherBonus0,
        String otherBonus1,
        boolean mistCrit,
        String mistCritLabel
) implements CustomPacketPayload {
    public static final Type<PassDossierRevealS2CPayload> ID = new Type<>(SRE.id("battle_pass_dossier_reveal"));

    public static final StreamCodec<FriendlyByteBuf, PassDossierRevealS2CPayload> CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeVarInt(p.level);
                buf.writeBoolean(p.premium);
                buf.writeVarInt(p.pickedIndex);
                buf.writeUtf(p.baseSummary == null ? "" : p.baseSummary, 512);
                buf.writeUtf(p.pickedBonusLabel == null ? "" : p.pickedBonusLabel, 256);
                buf.writeUtf(p.otherBonus0 == null ? "" : p.otherBonus0, 256);
                buf.writeUtf(p.otherBonus1 == null ? "" : p.otherBonus1, 256);
                buf.writeBoolean(p.mistCrit);
                buf.writeUtf(p.mistCritLabel == null ? "" : p.mistCritLabel, 256);
            },
            buf -> new PassDossierRevealS2CPayload(
                    buf.readVarInt(),
                    buf.readBoolean(),
                    buf.readVarInt(),
                    buf.readUtf(512),
                    buf.readUtf(256),
                    buf.readUtf(256),
                    buf.readUtf(256),
                    buf.readBoolean(),
                    buf.readUtf(256)
            )
    );

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
