package io.wifi.starrailexpress.network;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.CS2InventoryComponent;
import io.wifi.starrailexpress.cca.SREPlayerSkinsComponent;
import io.wifi.starrailexpress.content.sticker.StickerHelper;
import io.wifi.starrailexpress.content.sticker.StickerPlacement;
import io.wifi.starrailexpress.index.SREDataComponentTypes;
import io.netty.buffer.ByteBuf;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;
import java.util.Set;

public record SkinStickerC2SPayload(String skinId, List<StickerPlacement> placements) implements CustomPacketPayload {
    public static final Type<SkinStickerC2SPayload> ID = new Type<>(SRE.id("skin_stickers"));
    public static final StreamCodec<ByteBuf, SkinStickerC2SPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(192), SkinStickerC2SPayload::skinId,
            ByteBufCodecs.stringUtf8(100).map(StickerPlacement::parse, StickerPlacement::encode)
                    .apply(ByteBufCodecs.list(StickerPlacement.MAX_PER_ITEM)), SkinStickerC2SPayload::placements,
            SkinStickerC2SPayload::new);

    @Override
    public Type<SkinStickerC2SPayload> type() {
        return ID;
    }

    public static void registerReceiver() {
        ServerPlayNetworking.registerGlobalReceiver(ID, (payload, context) -> {
            var player = context.player();
            String[] parts = payload.skinId.split("/", 2);
            if (parts.length != 2 || !Set.of("knife", "revolver", "gun", "bat").contains(parts[0])) return;
            if (!"default".equals(parts[1]) && !CS2InventoryComponent.KEY.get(player).hasSkin(payload.skinId)) return;
            if (!CS2InventoryComponent.KEY.get(player).ownsStickers(payload.placements)) {
                player.displayClientMessage(net.minecraft.network.chat.Component.translatable("screen.sre.stickers.locked"), true);
                return;
            }
            var skins = SREPlayerSkinsComponent.KEY.get(player);
            var previous = skins.getStickerLayout(payload.skinId);
            skins.saveStickerLayout(payload.skinId, payload.placements);
            var saved = skins.getStickerLayout(payload.skinId);
            var inventory = player.getInventory();
            for (int i = 0; i < inventory.getContainerSize(); i++) {
                var stack = inventory.getItem(i);
                String type = StickerHelper.stickerableType(stack);
                if (!parts[0].equals(type)) continue;
                boolean held = stack == player.getMainHandItem() || stack == player.getOffhandItem();
                String skin = stack.get(SREDataComponentTypes.SKIN);
                if (skin == null && held) skin = skins.getEquippedSkin(type);
                if (!parts[1].equals(skin)) continue;
                // 保留背包里单独定制或邮件附带的贴纸。
                var existing = StickerHelper.get(stack);
                if (held || existing.isEmpty() || existing.equals(previous)) StickerHelper.set(stack, saved);
            }
            player.containerMenu.broadcastChanges();
        });
    }
}
