package io.wifi.starrailexpress.network;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.content.sticker.StickerHelper;
import io.wifi.starrailexpress.content.sticker.StickerPlacement;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * 客户端 → 服务端：保存某只手上道具的贴纸。
 *
 * <p>
 * 客户端只发「贴在哪、多大、转多少」这组数据；服务端负责最终校验
 * （道具是不是刀 / 手枪 / 球棒、物品 ID 是否与打开界面时一致、ID 是否存在、
 * 坐标是否越界、是否超过 3 张），然后写进该物品的 {@code starrailexpress:stickers} 组件。
 * 组件本身由原版容器同步发回客户端，所以不需要额外的 S2C 包。
 *
 * @param offhand  是否编辑副手（false = 主手）
 * @param itemId   打开界面时那只手上物品的注册 ID；服务端用它挡住「界面开着时换了手持物」
 * @param stickers 贴纸列表（服务端会重新过滤 / 夹紧 / 截断）
 */
public record StickerSaveC2SPayload(boolean offhand, String itemId, List<StickerPlacement> stickers)
        implements CustomPacketPayload {

    public static final Type<StickerSaveC2SPayload> ID = new Type<>(SRE.id("sticker_save"));

    public static final StreamCodec<FriendlyByteBuf, StickerSaveC2SPayload> CODEC = StreamCodec.ofMember(
            StickerSaveC2SPayload::encode, StickerSaveC2SPayload::decode);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }

    private void encode(FriendlyByteBuf buffer) {
        buffer.writeBoolean(offhand);
        buffer.writeUtf(itemId == null ? "" : itemId, 120);
        List<StickerPlacement> list = stickers == null ? List.of() : stickers;
        buffer.writeVarInt(Math.min(list.size(), StickerPlacement.MAX_PER_ITEM));
        for (int i = 0; i < list.size() && i < StickerPlacement.MAX_PER_ITEM; i++) {
            StickerPlacement placement = list.get(i);
            buffer.writeUtf(placement.id(), 64);
            buffer.writeFloat(placement.x());
            buffer.writeFloat(placement.y());
            buffer.writeFloat(placement.size());
            buffer.writeFloat(placement.rotation());
        }
        // 保留旧版前缀，无 3D 贴纸时不追加数据。
        int count = Math.min(list.size(), StickerPlacement.MAX_PER_ITEM);
        if (list.subList(0, count).stream().anyMatch(p -> p.surface() != null)) {
            for (int i = 0; i < count; i++) {
                var surface = list.get(i).surface();
                buffer.writeBoolean(surface != null);
                if (surface != null) {
                    buffer.writeFloat(surface.z());
                    buffer.writeShort(surface.nx());
                    buffer.writeShort(surface.ny());
                    buffer.writeShort(surface.nz());
                }
            }
        }
    }

    private static StickerSaveC2SPayload decode(FriendlyByteBuf buffer) {
        boolean offhand = buffer.readBoolean();
        String itemId = buffer.readUtf(120);
        // 上限按 3 读取，恶意客户端塞再多也只读这么多，绝不会把内存吃爆
        int size = Math.min(buffer.readVarInt(), StickerPlacement.MAX_PER_ITEM);
        List<StickerPlacement> list = new ArrayList<>(Math.max(0, size));
        for (int i = 0; i < size; i++) {
            String id = buffer.readUtf(64);
            float x = buffer.readFloat();
            float y = buffer.readFloat();
            float scale = buffer.readFloat();
            float rotation = buffer.readFloat();
            list.add(new StickerPlacement(id, x, y, scale, rotation));
        }
        if (buffer.isReadable()) {
            for (int i = 0; i < size; i++) {
                if (!buffer.readBoolean()) continue;
                var p = list.get(i);
                var surface = new StickerPlacement.Surface(buffer.readFloat(), buffer.readShort(),
                        buffer.readShort(), buffer.readShort());
                list.set(i, new StickerPlacement(p.id(), p.x(), p.y(), p.size(), p.rotation(), surface));
            }
        }
        return new StickerSaveC2SPayload(offhand, itemId, list);
    }

    /** 服务端接收器：在 {@code SREReceiverRegister} 中注册。 */
    public static void registerReceiver() {
        ServerPlayNetworking.registerGlobalReceiver(ID, (payload, context) -> context.server().execute(() -> {
            ServerPlayer player = context.player();
            ItemStack stack = payload.offhand() ? player.getOffhandItem() : player.getMainHandItem();
            if (!StickerHelper.isStickerable(stack)) {
                return;
            }
            // 界面打开后玩家可能换了手持物：物品 ID 对不上就丢弃这次保存
            String heldId = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
            if (payload.itemId() != null && !payload.itemId().isEmpty() && !heldId.equals(payload.itemId())) {
                return;
            }
            if (!io.wifi.starrailexpress.cca.CS2InventoryComponent.KEY.get(player).ownsStickers(payload.stickers())) {
                player.displayClientMessage(net.minecraft.network.chat.Component.translatable("screen.sre.stickers.locked"), true);
                return;
            }
            StickerHelper.set(stack, payload.stickers());
            // 手持槽位在容器菜单里，立刻推一次，避免客户端要等下一 tick 才看到更新
            player.containerMenu.broadcastChanges();
        }));
    }
}
