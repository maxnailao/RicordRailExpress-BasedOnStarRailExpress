package io.wifi.starrailexpress.network.original;

import org.agmas.noellesroles.game.roles.neutral.chara.CharaMeta;

import org.agmas.noellesroles.content.entity.UndeadEntity;
import org.agmas.noellesroles.game.roles.killer.ma_chen_xu.SackGhostActions;
import org.agmas.noellesroles.game.roles.neutral.roulette_devil.RouletteDevilRole;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.event.AllowShootRevolverDrop;
import io.wifi.starrailexpress.event.IsShootBackFire;
import io.wifi.starrailexpress.event.OnRevolverUsed;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.SREDataComponentTypes;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.index.TMMSounds;
import io.wifi.starrailexpress.index.tag.TMMItemTags;
import io.wifi.starrailexpress.network.PacketTracker;
import io.wifi.starrailexpress.util.BrokenGunDropUtils;
import io.wifi.starrailexpress.util.SREItemUtils;
import io.wifi.starrailexpress.util.Scheduler;
import io.wifi.starrailexpress.util.ShengxuanSkinHandler;
import io.wifi.starrailexpress.util.TrueFalseResult;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.content.entity.GhostPhantomEntity;
import org.agmas.noellesroles.content.entity.IllusionDecoyEntity;
import org.agmas.noellesroles.content.entity.PuppeteerBodyEntity;
import org.agmas.noellesroles.game.roles.neutral.cuckoo.CuckooEggHandler;
import org.agmas.noellesroles.content.item.SheriffRevolverItem;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.NotNull;

public record GunShootPayload(int target) implements CustomPacketPayload {
    public static final Type<GunShootPayload> ID = new Type<>(SRE.id("gunshoot"));
    public static final StreamCodec<FriendlyByteBuf, GunShootPayload> CODEC = StreamCodec.composite(ByteBufCodecs.INT,
            GunShootPayload::target, GunShootPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }

    public static class Receiver implements ServerPlayNetworking.PlayPayloadHandler<GunShootPayload> {
        @Override
        public void receive(@NotNull GunShootPayload payload, ServerPlayNetworking.@NotNull Context context) {
            ServerPlayer player = context.player();
            if (CharaMeta.fireBlocked(player)) return;
            if (!SackGhostActions.allowAttack(player)
                    || org.agmas.noellesroles.game.apocalypse.DualityCombat.silenced(player)
                    || org.agmas.noellesroles.game.apocalypse.DualityCombat.disarmed(player)
                    || org.agmas.noellesroles.game.apocalypse.DualityCombat.soulCannotShoot(player, player.getMainHandItem())) return;
            if (io.wifi.starrailexpress.anticheat.ClickAntiCheat.isLocked(player)) {
                return;
            }
            Entity targetEntity = player.serverLevel().getEntity(payload.target());
            if (!RouletteDevilRole.canTarget(targetEntity)) return;

            ItemStack mainHandStack = player.getMainHandItem();

            if (player.getCooldowns().isOnCooldown(mainHandStack.getItem()))
                return;
            if (mainHandStack.is(ModItems.SHERIFF_REVOLVER)) {
                if (!SheriffRevolverItem.isLoaded(mainHandStack)) {
                    return;
                }
                if (!player.isCreative()) {
                    SheriffRevolverItem.markEmpty(mainHandStack);
                }
            }
            
            boolean killedUndead = shoot(player, mainHandStack, targetEntity);
            if (mainHandStack.is(ModItems.ONCE_REVOLVER)) {
                mainHandStack.hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
                if (!killedUndead) {
                    player.getCooldowns().addCooldown(ModItems.ONCE_REVOLVER, CharaMeta.gunCooldown(player, SREConfig.instance().revolverCooldown * 20));
                }
            }
        }

        /** 返回本次是否打掉亡灵，供一次性左轮结算耐久与冷却。 */
        private int shotCooldown(ServerPlayer player, ItemStack stack) {
            return CharaMeta.gunCooldown(player, GameConstants.ITEM_COOLDOWNS.getOrDefault(stack.getItem(),
                    GameConstants.ITEM_COOLDOWNS.getOrDefault(TMMItems.REVOLVER, 0)));
        }

        private boolean shoot(ServerPlayer player, ItemStack mainHandStack, Entity targetEntity) {
            // 圣宣皮肤特殊处理：不播放扳机声，避免与专属枪声叠加产生延迟感
            boolean hasShengxuanSkin = ShengxuanSkinHandler.hasShengxuanSkinEquipped(player, mainHandStack);
            boolean hasJianshouzheSkin = io.wifi.starrailexpress.util.JianshouzheSkinHandler.hasJianshouzheSkinEquipped(player, mainHandStack);
            boolean hasXueyuSkin = io.wifi.starrailexpress.util.XueyujihaiSkinHandler.hasSkinEquipped(player, mainHandStack);
            if (!hasShengxuanSkin && !hasJianshouzheSkin && !hasXueyuSkin) {
                player.level().playSound(null, player.getX(), player.getEyeY(), player.getZ(),
                        TMMSounds.ITEM_REVOLVER_CLICK, SoundSource.PLAYERS, 0.5f,
                        1f + player.getRandom().nextFloat() * .1f - .05f);
            }

            if (org.agmas.noellesroles.game.roles.neutral.chara.CharaCrossRole.resolveCowboyJusticeShot(
                    player, mainHandStack, targetEntity)) {
                playGunshotSound(player, hasXueyuSkin);
                for (ServerPlayer tracking : PlayerLookup.tracking(player))
                    PacketTracker.sendToClient(tracking, new ShootMuzzleS2CPayload(player.getId()));
                PacketTracker.sendToClient(player, new ShootMuzzleS2CPayload(player.getId()));
                OnRevolverUsed.fire(player, targetEntity instanceof ServerPlayer target ? target : null, false);
                return false;
            }

            // 密客无人机：任意枪械命中即一击击落（本体无法打落自己的无人机）
            if (mainHandStack.is(TMMItemTags.GUNS)
                    && targetEntity instanceof org.agmas.noellesroles.game.roles.neutral.chara.GunTarget gunTarget
                    && targetEntity.distanceToSqr(player) < 30 * 30 && gunTarget.shotByGun(player)) {
                playGunshotSound(player, hasXueyuSkin);
                for (ServerPlayer tracking : PlayerLookup.tracking(player))
                    PacketTracker.sendToClient(tracking, new ShootMuzzleS2CPayload(player.getId()));
                PacketTracker.sendToClient(player, new ShootMuzzleS2CPayload(player.getId()));
                if (!player.isCreative() && mainHandStack.is(TMMItemTags.COOLDOWN_GUNS)) {
                    player.getCooldowns().addCooldown(mainHandStack.getItem(),
                            shotCooldown(player, mainHandStack));
                }
                return false;
            }

            // 布谷鸟的蛋：任意枪械命中蛋的交互实体即打爆（蛋非玩家：无误伤惩罚、不掉落枪）
            if (mainHandStack.is(TMMItemTags.GUNS) && CuckooEggHandler.isEggInteraction(targetEntity)
                    && targetEntity.distanceToSqr(player) < 30 * 30) {
                CuckooEggHandler.tryBreakEggByAttacker(targetEntity, player);

                playGunshotSound(player, hasXueyuSkin);

                for (ServerPlayer tracking : PlayerLookup.tracking(player))
                    PacketTracker.sendToClient(tracking, new ShootMuzzleS2CPayload(player.getId()));
                PacketTracker.sendToClient(player, new ShootMuzzleS2CPayload(player.getId()));

                if (!player.isCreative() && mainHandStack.is(TMMItemTags.COOLDOWN_GUNS)) {
                    var cooldowns = player.getCooldowns();
                    if (!cooldowns.isOnCooldown(mainHandStack.getItem())) {
                        cooldowns.addCooldown(mainHandStack.getItem(),
                                shotCooldown(player, mainHandStack));
                    }
                }
                return false;
            }

            if (mainHandStack.is(TMMItemTags.GUNS) && targetEntity instanceof GhostPhantomEntity phantomEntity
                    && phantomEntity.distanceToSqr(player) < 65 * 65) {
                phantomEntity.playerHurt(player, GameConstants.DeathReasons.PHANTOM_DESTROYED);

                playGunshotSound(player, hasXueyuSkin);

                for (ServerPlayer tracking : PlayerLookup.tracking(player))
                    PacketTracker.sendToClient(tracking, new ShootMuzzleS2CPayload(player.getId()));
                PacketTracker.sendToClient(player, new ShootMuzzleS2CPayload(player.getId()));

                if (!player.isCreative() && mainHandStack.is(TMMItemTags.COOLDOWN_GUNS)) {
                    var cooldowns = player.getCooldowns();
                    if (!cooldowns.isOnCooldown(mainHandStack.getItem())) {
                        cooldowns.addCooldown(mainHandStack.getItem(),
                                shotCooldown(player, mainHandStack));
                    }
                }
                return false;
            }

            // 检查是否是幻术师假人
            if (mainHandStack.is(TMMItemTags.GUNS) && targetEntity instanceof IllusionDecoyEntity illusionDecoy
                    && illusionDecoy.distanceToSqr(player) < 65 * 65) {
                illusionDecoy.playerHurt(player);

                playGunshotSound(player, hasXueyuSkin);

                for (ServerPlayer tracking : PlayerLookup.tracking(player))
                    PacketTracker.sendToClient(tracking, new ShootMuzzleS2CPayload(player.getId()));
                PacketTracker.sendToClient(player, new ShootMuzzleS2CPayload(player.getId()));

                if (!player.isCreative() && mainHandStack.is(TMMItemTags.COOLDOWN_GUNS)) {
                    var cooldowns = player.getCooldowns();
                    if (!cooldowns.isOnCooldown(mainHandStack.getItem())) {
                        cooldowns.addCooldown(mainHandStack.getItem(),
                                shotCooldown(player, mainHandStack));
                    }
                }
                return false;
            }

            // 检查是否是傀儡师假人
            if (mainHandStack.is(TMMItemTags.GUNS) && targetEntity instanceof PuppeteerBodyEntity puppeteerBodyEntity
                    && puppeteerBodyEntity.distanceToSqr(player) < 30 * 30) {
                puppeteerBodyEntity.playerHurt(player, Noellesroles.id("gun_puppeteer_body"));

                playGunshotSound(player, hasXueyuSkin);

                for (ServerPlayer tracking : PlayerLookup.tracking(player))
                    PacketTracker.sendToClient(tracking, new ShootMuzzleS2CPayload(player.getId()));
                PacketTracker.sendToClient(player, new ShootMuzzleS2CPayload(player.getId()));

                if (!player.isCreative() && mainHandStack.is(TMMItemTags.COOLDOWN_GUNS)) {
                    var cooldowns = player.getCooldowns();
                    if (!cooldowns.isOnCooldown(mainHandStack.getItem())) {
                        cooldowns.addCooldown(mainHandStack.getItem(),
                                shotCooldown(player, mainHandStack));
                    }
                }
                return false;
            }

            // cancel if derringer has been shot
            Boolean isUsed = mainHandStack.getOrDefault(SREDataComponentTypes.USED, false);
            if (org.agmas.noellesroles.content.item.DesperadoGunItem.isDerringerWeapon(mainHandStack)) {
                if (isUsed == null) {
                    isUsed = false;
                }
                if (isUsed) {
                    return false;
                }

                if (!player.isCreative()) {
                    mainHandStack.set(SREDataComponentTypes.USED, true);
                }
            }
            boolean killedUndead = mainHandStack.is(TMMItemTags.GUNS) && GameUtils.isPlayerAliveAndSurvival(player)
                    && UndeadEntity.destroyByGun(targetEntity, player, 30);

            if (mainHandStack.is(TMMItemTags.GUNS)
                    && targetEntity instanceof io.wifi.starrailexpress.traindummy.TrainDummyEntity dummy
                    && dummy.canReceiveHits()
                    && dummy.distanceToSqr(player) < 30 * 30) {
                ResourceLocation dummyReason = org.agmas.noellesroles.content.item.DesperadoGunItem.isDerringerWeapon(mainHandStack)
                        ? GameConstants.DeathReasons.DERRINGER
                        : GameConstants.DeathReasons.REVOLVER;
                if (mainHandStack.is(ModItems.EXECUTIONER_GUN)) {
                    dummyReason = GameConstants.DeathReasons.EXECUTE;
                }
                playGunshotSound(player, hasXueyuSkin);
                io.wifi.starrailexpress.traindummy.TrainDummyCombat.applyLethal(dummy, player, dummyReason);
                return false;
            }
            if (mainHandStack.is(TMMItemTags.GUNS)
                    && targetEntity instanceof ServerPlayer target
                    && target.distanceToSqr(player) < 30 * 30) {
                SREGameWorldComponent game = SREGameWorldComponent.KEY.get(player.level());
                Item revolver = TMMItems.REVOLVER;
                boolean isDerringer = org.agmas.noellesroles.content.item.DesperadoGunItem.isDerringerWeapon(mainHandStack);
                ResourceLocation deathReason = isDerringer ? GameConstants.DeathReasons.DERRINGER
                        : GameConstants.DeathReasons.REVOLVER;
                if (mainHandStack.is(ModItems.EXECUTIONER_GUN)) {
                    deathReason = GameConstants.DeathReasons.EXECUTE;
                }

                boolean backfire = false;
                final var role = game.getRole(player);
                if (role != null) {
                    if (!role.onGunHit(player, target)) {
                        return false;
                    }
                }
                if (org.agmas.noellesroles.game.roles.neutral.chara.CharaRole.parry(target, player)) {
                    return false;
                }
                backfire = IsShootBackFire.EVENT.invoker().isShootBackFire(player, target);
                boolean shouldDropRevolver = (game.isInnocent(target) || org.agmas.noellesroles.game.roles.neutral.chara.CharaRole.humanWillDieFromGun(target))
                        && !player.isCreative()
                        && mainHandStack.is(TMMItemTags.GUNS) && !org.agmas.noellesroles.content.item.DesperadoGunItem.isDerringerWeapon(mainHandStack);
                var dropresult = AllowShootRevolverDrop.EVENT.invoker().allowDrop(player, target);
                if (dropresult.equals(TrueFalseResult.FALSE)) {
                    shouldDropRevolver = false;
                } else if (dropresult.equals(TrueFalseResult.TRUE)) {
                    shouldDropRevolver = true;
                }
                boolean shouldDropBrokenKillerGun = !dropresult.equals(TrueFalseResult.FALSE)
                        && BrokenGunDropUtils.shouldBreakKillerGunOnGunKill(game, player, target, mainHandStack);
                if (backfire) {
                    GameUtils.killPlayer(player, true, null, GameConstants.DeathReasons.BACKFIRE);
                } else if (shouldDropRevolver || shouldDropBrokenKillerGun) {
                    {
                        Scheduler.schedule(() -> {
                            {
                                boolean flag = false;
                                if (player.getMainHandItem().is(TMMItemTags.GUNS)) {
                                    player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                                    flag = true;
                                } else if (SREItemUtils.clearItem(player, TMMItems.REVOLVER, 1) >= 1) {
                                    flag = true;
                                } else if (SREItemUtils.clearItem(player, ModItems.BANDIT_REVOLVER, 1) >= 1) {
                                    flag = true;
                                }

                                if (flag) {
                                    ItemEntity item = shouldDropBrokenKillerGun
                                            ? BrokenGunDropUtils.dropBrokenGun(player, false)
                                            : player.drop(revolver.getDefaultInstance(), false, false);
                                    if (item != null) {
                                        if (!shouldDropBrokenKillerGun) {
                                            item.setPickUpDelay(10);
                                        }
                                        item.setThrower(player);
                                    }
                                    PacketTracker.sendToClient(player, new GunDropPayload());
                                    SREPlayerMoodComponent.KEY.get(player).setMood(0);
                                }
                            }
                        }, 1);
                    }
                }

                if (!backfire) {
                    if (!isGodfather(player)) {
                        mainHandStack.set(SREDataComponentTypes.USED, false);
                    }
                    GameUtils.killPlayer(target, true, player, deathReason);

                    // 血狱棘骸（传承枪皮）：击杀玩家后仅向击杀者发送棘笼特效
                    if (io.wifi.starrailexpress.util.XueyujihaiSkinHandler.hasSkinEquipped(player, mainHandStack)) {
                        io.wifi.starrailexpress.util.XueyujihaiSkinHandler.sendKillFx(player, target);
                    }

                    // 圣宣皮肤特殊逻辑：击杀后切换形态（复用开头的判定结果，确保与其他特殊逻辑一致）
                    if (hasShengxuanSkin) {
                        ShengxuanSkinHandler.switchForm(player);
                    } else if (hasJianshouzheSkin) {
                        io.wifi.starrailexpress.util.JianshouzheSkinHandler.switchForm(player);
                    }
                }
                OnRevolverUsed.fire(player, target, false);

            } else {
                OnRevolverUsed.fire(player, null, killedUndead);
            }

            // 血狱棘骸专属枪声：命中/空枪完全一致；专属声只给射击者，其他人听普通枪声
            if (hasXueyuSkin) {
                playGunshotSound(player, true);
            } else if (hasShengxuanSkin) {
                // 对射击者本人播放专属枪声（ClientboundSoundPacket 仅发送给射击者）
                ShengxuanSkinHandler.playShootSound(player, player.getX(), player.getEyeY(), player.getZ());
                // 对其他玩家播放普通枪声：传入 player 作为排除对象，确保射击者不会听到原版枪声
                player.level().playSound(player, player.getX(), player.getEyeY(), player.getZ(),
                        TMMSounds.ITEM_REVOLVER_SHOOT, SoundSource.PLAYERS, 5f,
                        1f + player.getRandom().nextFloat() * .1f - .05f);
            } else if (hasJianshouzheSkin) {
                // 坚守者之怒：射手本人听原版监守者咆哮，其他人听普通枪声
                io.wifi.starrailexpress.util.JianshouzheSkinHandler.playShootSound(player, player.getX(), player.getEyeY(), player.getZ());
                player.level().playSound(player, player.getX(), player.getEyeY(), player.getZ(),
                        TMMSounds.ITEM_REVOLVER_SHOOT, SoundSource.PLAYERS, 5f,
                        1f + player.getRandom().nextFloat() * .1f - .05f);
            } else {
                // 普通皮肤：所有人听到相同枪声
                playGunshotSound(player, hasXueyuSkin);
            }

            for (ServerPlayer tracking : PlayerLookup.tracking(player))
                PacketTracker.sendToClient(tracking, new ShootMuzzleS2CPayload(player.getId()));
            PacketTracker.sendToClient(player, new ShootMuzzleS2CPayload(player.getId()));
            if (!killedUndead && !player.isCreative() && mainHandStack.is(TMMItemTags.COOLDOWN_GUNS)) {
                var cooldowns = player.getCooldowns();
                if (!cooldowns.isOnCooldown(mainHandStack.getItem())) {
                    cooldowns.addCooldown(mainHandStack.getItem(),
                            shotCooldown(player, mainHandStack));
                }
            }
            return killedUndead;
        }
    }

    /**
     * 统一枪声：血狱棘骸的专属枪声只发给射击者本人，其他玩家听普通左轮枪声；
     * 其它皮肤所有人听到普通左轮枪声。
     */
    private static void playGunshotSound(ServerPlayer player, boolean hasXueyuSkin) {
        if (hasXueyuSkin) {
            // 专属枪声仅射击者本人能听到（ClientboundSoundPacket 直发）
            io.wifi.starrailexpress.util.XueyujihaiSkinHandler.playShootSound(player);
            // 普通枪声广播给其他玩家；把 player 作为排除对象，确保射击者不会同时听到两遍
            player.level().playSound(player, player.getX(), player.getEyeY(), player.getZ(),
                    TMMSounds.ITEM_REVOLVER_SHOOT, SoundSource.PLAYERS, 5f,
                    1f + player.getRandom().nextFloat() * .1f - .05f);
        } else {
            player.level().playSound(null, player.getX(), player.getEyeY(), player.getZ(),
                    TMMSounds.ITEM_REVOLVER_SHOOT, SoundSource.PLAYERS, 5f,
                    1f + player.getRandom().nextFloat() * .1f - .05f);
        }
    }

    private static boolean isGodfather(ServerPlayer player) {
        var role = SREGameWorldComponent.KEY.get(player.level()).getRole(player);
        return role != null && RoleUtils.compareRole(role, ModRoles.GODFATHER);
    }
}
