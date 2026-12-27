package org.agmas.noellesroles.content.item;

import org.agmas.noellesroles.game.roles.neutral.chara.CharaMeta;

import org.agmas.noellesroles.content.entity.SculptorStatueEntity;
import org.agmas.noellesroles.content.entity.UndeadEntity;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.index.TMMSounds;
import io.wifi.starrailexpress.network.PacketTracker;
import io.wifi.starrailexpress.network.original.ShootMuzzleS2CPayload;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.game.roles.killer.ma_chen_xu.SackGhostActions;
import org.agmas.noellesroles.content.entity.IllusionDecoyEntity;
import org.agmas.noellesroles.game.roles.neutral.cuckoo.CuckooEggHandler;
import org.agmas.noellesroles.init.ModItems;
import org.jetbrains.annotations.NotNull;

public record ZeroOneFiveShootPayload(int target, boolean isAutoSecondShot) implements CustomPacketPayload {
    public static final Type<ZeroOneFiveShootPayload> ID = new Type<>(SRE.id("zero_one_five_shoot"));
    public static final StreamCodec<FriendlyByteBuf, ZeroOneFiveShootPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.INT, ZeroOneFiveShootPayload::target,
            ByteBufCodecs.BOOL, ZeroOneFiveShootPayload::isAutoSecondShot,
            ZeroOneFiveShootPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }

    public static class Receiver implements ServerPlayNetworking.PlayPayloadHandler<ZeroOneFiveShootPayload> {
        @Override
        public void receive(@NotNull ZeroOneFiveShootPayload payload, ServerPlayNetworking.@NotNull Context context) {
            ServerPlayer player = context.player();
            if (CharaMeta.fireBlocked(player)) return;
            if (!SackGhostActions.allowAttack(player)) return;
            ItemStack mainHandStack = player.getMainHandItem();

            // 自动第二枪不受冷却影响
            if (!payload.isAutoSecondShot() && player.getCooldowns().isOnCooldown(mainHandStack.getItem())) {
                return;
            }

            // 检查是否是零一五枪
            if (!mainHandStack.is(ModItems.ZERO_ONE_FIVE_GUN)) {
                return;
            }

            Entity hitEntity = player.serverLevel().getEntity(payload.target());
            SculptorStatueEntity.destroyByGun(hitEntity, player, 30);
            if (CuckooEggHandler.isEggInteraction(hitEntity) && hitEntity.distanceToSqr(player) < 30 * 30) {
                CuckooEggHandler.tryBreakEggByAttacker(hitEntity, player);
            } else if (hitEntity instanceof org.agmas.noellesroles.game.roles.neutral.chara.GunTarget gunTarget
                    && gunTarget.distanceToSqr(player) < 30 * 30) {
                gunTarget.shotByGun(player);
            } else if (hitEntity instanceof IllusionDecoyEntity illusionDecoy
                    && illusionDecoy.distanceToSqr(player) < 30 * 30) {
                illusionDecoy.playerHurt(player);
            } else if (hitEntity instanceof ServerPlayer target && target.distanceToSqr(player) < 30 * 30) {
                ZeroOneFiveGunItem.onHit(player, target);
            } else if (hitEntity instanceof io.wifi.starrailexpress.traindummy.TrainDummyEntity dummy
                    && dummy.canReceiveHits() && dummy.distanceToSqr(player) < 30 * 30) {
                ZeroOneFiveGunItem.onHitDummy(player, dummy);
            }

            if (!payload.isAutoSecondShot() && !UndeadEntity.destroyByGun(hitEntity, player, 30)) {
                player.getCooldowns().addCooldown(ModItems.ZERO_ONE_FIVE_GUN, CharaMeta.gunCooldown(player, ZeroOneFiveGunItem.getCooldown()));
            }

            // 播放音效
            player.level().playSound(null, player.getX(), player.getEyeY(), player.getZ(),
                    TMMSounds.ITEM_REVOLVER_CLICK, SoundSource.PLAYERS, 0.5f,
                    1f + player.getRandom().nextFloat() * .1f - .05f);
            player.level().playSound(null, player.getX(), player.getEyeY(), player.getZ(),
                    TMMSounds.ITEM_REVOLVER_SHOOT, SoundSource.PLAYERS, 5f,
                    1f + player.getRandom().nextFloat() * .1f - .05f);

            // 零一五有独立网络包，不经过 OnRevolverUsed：这里补一次胆小鬼枪声恐惧判定。
            org.agmas.noellesroles.game.roles.innocence.coward.CowardScareHandler.onGunFired(player);

            // 发送枪口闪光给所有追踪者
            for (ServerPlayer tracking : PlayerLookup.tracking(player)) {
                PacketTracker.sendToClient(tracking, new ShootMuzzleS2CPayload(player.getId()));
            }
            PacketTracker.sendToClient(player, new ShootMuzzleS2CPayload(player.getId()));
        }
    }
}
