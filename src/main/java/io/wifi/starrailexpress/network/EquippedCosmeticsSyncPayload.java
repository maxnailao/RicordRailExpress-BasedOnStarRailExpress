package io.wifi.starrailexpress.network;

import io.wifi.starrailexpress.SRE;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 玩家公开已装备外观皮肤同步包（S2C）：
 * 同步每个玩家当前装备的刀皮 / 枪皮 / 球棒皮 / 手雷皮 / 帽子 / 弓弩皮，
 * 供变形、夺舍、窃皮、变装等伪装职业在客户端完整复刻目标玩家的武器皮肤与头顶帽子。
 * <p>仅包含当前装备的公开外观映射，不含金币、解锁列表等隐私经济数据。</p>
 */
public record EquippedCosmeticsSyncPayload(
        boolean fullSync,
        Map<UUID, Map<String, String>> entries) implements CustomPacketPayload {

    public static final Type<EquippedCosmeticsSyncPayload> ID = new Type<>(SRE.id("equipped_cosmetics_sync"));
    public static final StreamCodec<FriendlyByteBuf, EquippedCosmeticsSyncPayload> CODEC = StreamCodec
            .ofMember(EquippedCosmeticsSyncPayload::encode, EquippedCosmeticsSyncPayload::decode);

    public static EquippedCosmeticsSyncPayload full(Map<UUID, Map<String, String>> entries) {
        return new EquippedCosmeticsSyncPayload(true, entries);
    }

    public static EquippedCosmeticsSyncPayload single(UUID playerUuid, Map<String, String> equipped) {
        Map<UUID, Map<String, String>> map = new HashMap<>(1);
        map.put(playerUuid, equipped == null ? Map.of() : new HashMap<>(equipped));
        return new EquippedCosmeticsSyncPayload(false, map);
    }

    private void encode(FriendlyByteBuf buf) {
        buf.writeBoolean(fullSync);
        buf.writeVarInt(entries.size());
        for (Map.Entry<UUID, Map<String, String>> playerEntry : entries.entrySet()) {
            buf.writeUUID(playerEntry.getKey());
            Map<String, String> skins = playerEntry.getValue();
            if (skins == null || skins.isEmpty()) {
                buf.writeVarInt(0);
            } else {
                buf.writeVarInt(skins.size());
                for (Map.Entry<String, String> skinEntry : skins.entrySet()) {
                    buf.writeUtf(skinEntry.getKey() == null ? "" : skinEntry.getKey(), 64);
                    buf.writeUtf(skinEntry.getValue() == null ? "default" : skinEntry.getValue(), 128);
                }
            }
        }
    }

    private static EquippedCosmeticsSyncPayload decode(FriendlyByteBuf buf) {
        boolean full = buf.readBoolean();
        int playerCount = buf.readVarInt();
        Map<UUID, Map<String, String>> entries = new HashMap<>(Math.max(0, playerCount));
        for (int i = 0; i < playerCount; i++) {
            UUID uuid = buf.readUUID();
            int skinCount = buf.readVarInt();
            Map<String, String> skins = new HashMap<>(Math.max(0, skinCount));
            for (int j = 0; j < skinCount; j++) {
                String type = buf.readUtf(64);
                String skin = buf.readUtf(128);
                if (!type.isEmpty()) {
                    skins.put(type, skin.isEmpty() ? "default" : skin);
                }
            }
            entries.put(uuid, skins);
        }
        return new EquippedCosmeticsSyncPayload(full, entries);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
