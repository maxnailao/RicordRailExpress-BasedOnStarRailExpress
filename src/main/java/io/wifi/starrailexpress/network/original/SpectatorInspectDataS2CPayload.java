package io.wifi.starrailexpress.network.original;

import io.wifi.starrailexpress.SRE;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * 服务端 → 旁观客户端：下发准星所指存活玩家的当前金币余额、手持槽位、快捷栏与背包非空物品。
 */
public record SpectatorInspectDataS2CPayload(
        boolean valid,
        @Nullable UUID targetUuid,
        int balance,
        int selectedSlot,
        List<ItemStack> hotbar,
        List<ItemStack> extraItems
) implements CustomPacketPayload {

    public static final int HOTBAR_SLOTS = 9;
    public static final int MAX_EXTRA_SLOTS = 9;

    public static final Type<SpectatorInspectDataS2CPayload> TYPE = new Type<>(SRE.id("spectator_inspect_data_s2c"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SpectatorInspectDataS2CPayload> STREAM_CODEC = StreamCodec.ofMember(
            SpectatorInspectDataS2CPayload::write,
            SpectatorInspectDataS2CPayload::read
    );

    public SpectatorInspectDataS2CPayload {
        hotbar = copyStacks(hotbar, HOTBAR_SLOTS);
        extraItems = copyStacks(extraItems, MAX_EXTRA_SLOTS);
    }

    public static SpectatorInspectDataS2CPayload empty() {
        return new SpectatorInspectDataS2CPayload(false, null, 0, -1, List.of(), List.of());
    }

    private void write(RegistryFriendlyByteBuf buf) {
        buf.writeBoolean(valid);
        buf.writeBoolean(targetUuid != null);
        if (targetUuid != null) {
            buf.writeUUID(targetUuid);
        }
        buf.writeVarInt(balance);
        buf.writeVarInt(selectedSlot);

        buf.writeVarInt(hotbar.size());
        for (ItemStack stack : hotbar) {
            ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, stack);
        }

        buf.writeVarInt(extraItems.size());
        for (ItemStack stack : extraItems) {
            ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, stack);
        }
    }

    private static SpectatorInspectDataS2CPayload read(RegistryFriendlyByteBuf buf) {
        boolean valid = buf.readBoolean();
        UUID targetUuid = buf.readBoolean() ? buf.readUUID() : null;
        int balance = buf.readVarInt();
        int selectedSlot = buf.readVarInt();

        int hotbarSize = buf.readVarInt();
        if (hotbarSize < 0 || hotbarSize > HOTBAR_SLOTS) {
            throw new IllegalArgumentException("Invalid spectator inspect hotbar size: " + hotbarSize);
        }
        List<ItemStack> hotbar = new ArrayList<>(hotbarSize);
        for (int i = 0; i < hotbarSize; i++) {
            hotbar.add(ItemStack.OPTIONAL_STREAM_CODEC.decode(buf));
        }

        int extraSize = buf.readVarInt();
        if (extraSize < 0 || extraSize > MAX_EXTRA_SLOTS) {
            throw new IllegalArgumentException("Invalid spectator inspect extra size: " + extraSize);
        }
        List<ItemStack> extraItems = new ArrayList<>(extraSize);
        for (int i = 0; i < extraSize; i++) {
            extraItems.add(ItemStack.OPTIONAL_STREAM_CODEC.decode(buf));
        }

        return new SpectatorInspectDataS2CPayload(valid, targetUuid, balance, selectedSlot, hotbar, extraItems);
    }

    private static List<ItemStack> copyStacks(List<ItemStack> source, int maxCount) {
        if (source == null || source.isEmpty()) {
            return List.of();
        }
        int limit = Math.min(source.size(), maxCount);
        List<ItemStack> out = new ArrayList<>(limit);
        for (int i = 0; i < limit; i++) {
            ItemStack stack = source.get(i);
            out.add(stack == null || stack.isEmpty() ? ItemStack.EMPTY : stack.copy());
        }
        return Collections.unmodifiableList(out);
    }

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
