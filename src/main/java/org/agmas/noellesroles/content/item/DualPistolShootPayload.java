package org.agmas.noellesroles.content.item;

import org.agmas.noellesroles.game.roles.neutral.chara.CharaMeta;

import org.agmas.noellesroles.content.entity.UndeadEntity;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.AllowShootRevolverDrop;
import io.wifi.starrailexpress.event.IsShootBackFire;
import io.wifi.starrailexpress.event.OnRevolverUsed;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.index.TMMSounds;
import io.wifi.starrailexpress.network.PacketTracker;
import io.wifi.starrailexpress.network.original.ShootMuzzleS2CPayload;
import io.wifi.starrailexpress.util.TrueFalseResult;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.game.roles.killer.ma_chen_xu.SackGhostActions;
import org.agmas.noellesroles.content.entity.GhostPhantomEntity;
import org.agmas.noellesroles.content.entity.IllusionDecoyEntity;
import org.agmas.noellesroles.content.entity.PuppeteerBodyEntity;
import org.agmas.noellesroles.game.roles.neutral.cuckoo.CuckooEggHandler;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.init.ModItems;
import org.jetbrains.annotations.NotNull;

/**
 * 双枪（左手/右手）射击网络包。
 * - leftHand=true 表示双枪-左手（副手）开枪，服务端只校验左手枪自身的冷却
 * - leftHand=false 表示双枪-右手（主手）开枪
 * 左右手冷却互相独立。命中与掉落逻辑与左轮手枪保持一致。
 */
public record DualPistolShootPayload(boolean leftHand, int targetId) implements CustomPacketPayload {

    public static final Type<DualPistolShootPayload> ID = new Type<>(SRE.id("dual_pistol_shoot"));
    public static final StreamCodec<FriendlyByteBuf, DualPistolShootPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, DualPistolShootPayload::leftHand,
            ByteBufCodecs.INT, DualPistolShootPayload::targetId,
            DualPistolShootPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }

    public static class Receiver implements ServerPlayNetworking.PlayPayloadHandler<DualPistolShootPayload> {
        @Override
        public void receive(@NotNull DualPistolShootPayload payload,
                ServerPlayNetworking.@NotNull Context context) {
            ServerPlayer player = context.player();
            if (CharaMeta.fireBlocked(player)) return;
            if (!SackGhostActions.allowAttack(player)) return;
            var cooldowns = player.getCooldowns();

            ItemStack stack;
            if (payload.leftHand()) {
                stack = player.getOffhandItem();
                if (!stack.is(ModItems.DUAL_PISTOL_LEFT))
                    return;
            } else {
                stack = player.getMainHandItem();
                if (!stack.is(ModItems.DUAL_PISTOL_RIGHT))
                    return;
            }
            // 独立冷却校验：每把枪只受自身冷却限制
            if (cooldowns.isOnCooldown(stack.getItem()))
                return;

            Entity targetEntity = player.serverLevel().getEntity(payload.targetId());
            boolean killedUndead = UndeadEntity.destroyByGun(targetEntity, player, 30);
            if (killedUndead) {
                cooldowns.removeCooldown(stack.getItem());
            } else {
                cooldowns.addCooldown(stack.getItem(), CharaMeta.gunCooldown(player, DualPistolItem.getRevolverCooldown()));
            }

            // 扳机声与枪声（与左轮手枪一致）
            player.level().playSound(null, player.getX(), player.getEyeY(), player.getZ(),
                    TMMSounds.ITEM_REVOLVER_CLICK, SoundSource.PLAYERS, 0.5f,
                    1f + player.getRandom().nextFloat() * .1f - .05f);
            player.level().playSound(null, player.getX(), player.getEyeY(), player.getZ(),
                    TMMSounds.ITEM_REVOLVER_SHOOT, SoundSource.PLAYERS, 5f,
                    1f + player.getRandom().nextFloat() * .1f - .05f);

            // 枪口火焰效果
            for (ServerPlayer tracking : PlayerLookup.tracking(player))
                PacketTracker.sendToClient(tracking, new ShootMuzzleS2CPayload(player.getId()));
            PacketTracker.sendToClient(player, new ShootMuzzleS2CPayload(player.getId()));

            if (targetEntity instanceof org.agmas.noellesroles.game.roles.neutral.chara.GunTarget gunTarget
                    && gunTarget.distanceToSqr(player) < 22 * 22
                    && gunTarget.shotByGun(player)) {
                // 双枪：走各自既有枪声/冷却后直接结束本次结算
                return;
            }

            // 布谷鸟的蛋：命中蛋的交互实体即打爆（音效/枪口火焰/冷却已在前段统一处理）
            if (CuckooEggHandler.isEggInteraction(targetEntity) && targetEntity.distanceToSqr(player) < 30 * 30) {
                CuckooEggHandler.tryBreakEggByAttacker(targetEntity, player);
                return;
            }

            // 特殊实体命中处理（与左轮手枪一致）
            if (targetEntity instanceof GhostPhantomEntity phantomEntity
                    && phantomEntity.distanceToSqr(player) < 65 * 65) {
                phantomEntity.playerHurt(player, GameConstants.DeathReasons.PHANTOM_DESTROYED);
                return;
            }
            if (targetEntity instanceof IllusionDecoyEntity illusionDecoy
                    && illusionDecoy.distanceToSqr(player) < 65 * 65) {
                illusionDecoy.playerHurt(player);
                return;
            }
            if (targetEntity instanceof PuppeteerBodyEntity puppeteerBody
                    && puppeteerBody.distanceToSqr(player) < 30 * 30) {
                puppeteerBody.playerHurt(player, Noellesroles.id("gun_puppeteer_body"));
                return;
            }

            if (targetEntity instanceof ServerPlayer target
                    && target.distanceToSqr(player) < 30 * 30) {
                SREGameWorldComponent game = SREGameWorldComponent.KEY.get(player.level());

                boolean backfire = false;
                final var role = game.getRole(player);
                if (role != null) {
                    if (!role.onGunHit(player, target)) {
                        return;
                    }
                }
                if (org.agmas.noellesroles.game.roles.neutral.chara.CharaRole.parry(target, player)) {
                    OnRevolverUsed.fire(player, target, false);
                    return;
                }
                backfire = IsShootBackFire.EVENT.invoker().isShootBackFire(player, target);

                boolean shouldDropRevolver = (game.isInnocent(target) || org.agmas.noellesroles.game.roles.neutral.chara.CharaRole.humanWillDieFromGun(target)) && !player.isCreative();
                var dropResult = AllowShootRevolverDrop.EVENT.invoker().allowDrop(player, target);
                if (dropResult.equals(TrueFalseResult.FALSE)) {
                    shouldDropRevolver = false;
                } else if (dropResult.equals(TrueFalseResult.TRUE)) {
                    shouldDropRevolver = true;
                }

                if (backfire) {
                    GameUtils.killPlayer(player, true, null, GameConstants.DeathReasons.BACKFIRE);
                } else if (shouldDropRevolver) {
                    // 误杀平民：清掉开枪的那把枪并掉落左轮手枪
                    player.setItemInHand(payload.leftHand() ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND,
                            ItemStack.EMPTY);
                    ItemEntity item = player.drop(TMMItems.REVOLVER.getDefaultInstance(), false, false);
                    if (item != null) {
                        item.setPickUpDelay(10);
                        item.setThrower(player);
                    }
                }

                if (!backfire) {
                    GameUtils.killPlayer(target, true, player, GameConstants.DeathReasons.REVOLVER);
                }
                OnRevolverUsed.fire(player, target, false);
            } else {
                OnRevolverUsed.fire(player, null, killedUndead);
            }
        }
    }
}
