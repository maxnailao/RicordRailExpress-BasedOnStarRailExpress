package io.wifi.starrailexpress.network.original;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.component.DeathPenaltyComponent;
import org.agmas.noellesroles.game.roles.neutral.pelican.PelicanManager;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;
import pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SplitPersonalityComponent;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 客户端 → 服务端：旁观玩家准星瞄准某名存活玩家时，请求该目标当前的金币与物品栏快照。
 * 服务端严格校验旁观身份及死亡惩罚（阴谋家/殉道者/未参与/双重人格未死透等），阻挡状态下拒绝下发。
 */
public record SpectatorInspectTargetC2SPayload(@Nullable UUID targetUuid) implements CustomPacketPayload {
    public static final Type<SpectatorInspectTargetC2SPayload> TYPE = new Type<>(SRE.id("spectator_inspect_target_c2s"));
    public static final StreamCodec<FriendlyByteBuf, SpectatorInspectTargetC2SPayload> STREAM_CODEC = StreamCodec.ofMember(
            SpectatorInspectTargetC2SPayload::write,
            SpectatorInspectTargetC2SPayload::read
    );

    private static final double MAX_INSPECT_DISTANCE_SQR = 12.0 * 12.0;

    private void write(FriendlyByteBuf buf) {
        buf.writeBoolean(targetUuid != null);
        if (targetUuid != null) {
            buf.writeUUID(targetUuid);
        }
    }

    private static SpectatorInspectTargetC2SPayload read(FriendlyByteBuf buf) {
        UUID uuid = buf.readBoolean() ? buf.readUUID() : null;
        return new SpectatorInspectTargetC2SPayload(uuid);
    }

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    /**
     * 服务端与客户端通用的旁观检视阻挡判定：
     * 涵盖阴谋家/殉道者/未参与等 {@link DeathPenaltyComponent} 惩罚、双重人格未死透旁观与鹈鹕肚内状态。
     */
    public static boolean isSpectatorInspectBlocked(@Nullable Player viewer) {
        if (viewer == null || !viewer.isSpectator()) {
            return true;
        }
        if (DeathPenaltyComponent.hasPenalty(viewer)) {
            return true;
        }
        if (PelicanManager.isStashed(viewer)) {
            return true;
        }
        try {
            WorldModifierComponent worldModifiers = WorldModifierComponent.KEY.get(viewer.level());
            if (worldModifiers != null && worldModifiers.isModifier(viewer, SEModifiers.SPLIT_PERSONALITY)) {
                SplitPersonalityComponent split = SplitPersonalityComponent.KEY.get(viewer);
                if (split != null && !split.isDeath()) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    public static class Receiver implements ServerPlayNetworking.PlayPayloadHandler<SpectatorInspectTargetC2SPayload> {
        @Override
        public void receive(@NotNull SpectatorInspectTargetC2SPayload payload, ServerPlayNetworking.@NotNull Context context) {
            ServerPlayer viewer = context.player();
            context.server().execute(() -> {
                if (payload.targetUuid() == null || isSpectatorInspectBlocked(viewer)) {
                    ServerPlayNetworking.send(viewer, SpectatorInspectDataS2CPayload.empty());
                    return;
                }

                ServerPlayer target = viewer.serverLevel().getServer().getPlayerList().getPlayer(payload.targetUuid());
                if (target == null || target == viewer || target.serverLevel() != viewer.serverLevel()) {
                    ServerPlayNetworking.send(viewer, SpectatorInspectDataS2CPayload.empty());
                    return;
                }
                if (!GameUtils.isPlayerAliveAndSurvival(target)) {
                    ServerPlayNetworking.send(viewer, SpectatorInspectDataS2CPayload.empty());
                    return;
                }
                if (viewer.distanceToSqr(target) > MAX_INSPECT_DISTANCE_SQR) {
                    ServerPlayNetworking.send(viewer, SpectatorInspectDataS2CPayload.empty());
                    return;
                }

                int balance = SREPlayerShopComponent.KEY.get(target).balance;
                Inventory inv = target.getInventory();
                int selectedSlot = Math.max(0, Math.min(SpectatorInspectDataS2CPayload.HOTBAR_SLOTS - 1, inv.selected));

                List<ItemStack> hotbar = new ArrayList<>(SpectatorInspectDataS2CPayload.HOTBAR_SLOTS);
                for (int i = 0; i < SpectatorInspectDataS2CPayload.HOTBAR_SLOTS; i++) {
                    ItemStack stack = inv.getItem(i);
                    hotbar.add(stack.isEmpty() ? ItemStack.EMPTY : stack.copy());
                }

                // 副手 + 背包主栏非空物品（最多展示 9 格，自动略过空格）
                List<ItemStack> extraItems = new ArrayList<>();
                ItemStack offhand = target.getOffhandItem();
                if (!offhand.isEmpty()) {
                    extraItems.add(offhand.copy());
                }
                for (int i = SpectatorInspectDataS2CPayload.HOTBAR_SLOTS; i < inv.items.size()
                        && extraItems.size() < SpectatorInspectDataS2CPayload.MAX_EXTRA_SLOTS; i++) {
                    ItemStack stack = inv.getItem(i);
                    if (!stack.isEmpty()) {
                        extraItems.add(stack.copy());
                    }
                }

                ServerPlayNetworking.send(viewer, new SpectatorInspectDataS2CPayload(
                        true, target.getUUID(), balance, selectedSlot, hotbar, extraItems));
            });
        }
    }
}
