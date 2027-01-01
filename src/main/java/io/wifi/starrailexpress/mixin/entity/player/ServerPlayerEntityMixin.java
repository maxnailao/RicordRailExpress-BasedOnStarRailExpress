package io.wifi.starrailexpress.mixin.entity.player;

import org.agmas.noellesroles.game.roles.neutral.chara.CharaMeta;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.compat.CrosshairaddonsCompat;
import io.wifi.starrailexpress.content.item.api.SREItemProperties;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.index.TMMSounds;
import io.wifi.starrailexpress.util.SkinUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.content.effects.SimpleMobEffect;
import org.agmas.noellesroles.content.entity.PuppeteerBodyEntity;
import org.agmas.noellesroles.content.entity.WheelchairEntity;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayer.class)
public class ServerPlayerEntityMixin {
    @Inject(method = "onEffectRemoved", at = @At("TAIL"))
    private void sre$notifyEffectEnded(MobEffectInstance effect, CallbackInfo ci) {
        if (effect.getEffect().value() instanceof SimpleMobEffect simpleEffect) {
            simpleEffect.onEffectEnded((ServerPlayer) (Object) this);
        }
    }

    @WrapOperation(method = "startSleepInBed", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;displayClientMessage(Lnet/minecraft/network/chat/Component;Z)V"))
    public void tmm$disableSleepMessage(ServerPlayer instance, Component message, boolean overlay,
            Operation<Void> original) {
        if (SRE.isLobby) {
            original.call(instance, message, overlay);
        }
    }

    @WrapOperation(method = "startSleepInBed", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;setRespawnPosition(Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/core/BlockPos;FZZ)V"))
    public void tmm$disableSetSpawnpoint(ServerPlayer instance, ResourceKey<Level> dimension, @Nullable BlockPos pos,
            float angle, boolean forced, boolean sendMessage, Operation<Void> original) {
        if (SRE.isLobby) {
            original.call(dimension, pos, angle, forced, sendMessage); // 传递正确的参数
        }
    }

    @Inject(method = "attack", at = @At("HEAD"), cancellable = true)
    public void attack(Entity ctarget, CallbackInfo ci) {
        if (SRE.isLobby) {
            return;
        }
        ServerPlayer self = (ServerPlayer) (Object) this;
        if (self.isSpectator()) {
            return;
        }
        Entity target = ctarget;
        if (!self.isCreative()) {
            if (target instanceof WheelchairEntity wc) {
                if (wc.getRider() != null) {
                    target = wc.getRider();
                }
            }
        }
        var mainhandItem = self.getMainHandItem();
        if (CharaMeta.blockedTool(self, mainhandItem)) {
            ci.cancel();
            return;
        }
        if (target instanceof io.wifi.starrailexpress.traindummy.TrainDummyEntity trainDummy
                && io.wifi.starrailexpress.traindummy.TrainDummyWeapons.handleAttack(self, trainDummy, mainhandItem)) {
            CrosshairaddonsCompat.onAttack(target);
            ci.cancel();
            return;
        }
        if (!self.getCooldowns().isOnCooldown(TMMItems.BAT) && mainhandItem.is(TMMItems.BAT)
                && self.getAttackStrengthScale(0.75F) >= 1f) {
            // 球棒击杀走本分支后 ci.cancel() 会跳过原版 ServerPlayer#attack → Player#attack，
            // 而攻击冷却只有在 Player#attack 里才会 resetAttackStrengthTicker()。
            // 不在这里手动重置的话，服务端攻速刻度会一直停在满值，后续每次点击都能无视冷却秒杀。
            self.resetAttackStrengthTicker();
            if (target instanceof ServerPlayer playerTarget) {
                GameUtils.killPlayer(playerTarget, true, self, GameConstants.DeathReasons.BAT);
            }
            // 密客无人机与雪原猎手无线电雷达：球棒一击摧毁
            if (target instanceof org.agmas.noellesroles.game.roles.neutral.cipher.CipherDroneEntity drone) {
                drone.destroyByPlayer(self);
            }
            if (target instanceof org.agmas.noellesroles.game.roles.killer.snow_hunter.RadioRadarEntity radar) {
                radar.destroyByAttack(self);
            }
            if (target instanceof PuppeteerBodyEntity puppeteerBodyEntity) {
                puppeteerBodyEntity.playerHurt(self, GameConstants.DeathReasons.BAT);
            }
            if (target instanceof org.agmas.noellesroles.content.entity.GhostPhantomEntity ghostPhantomEntity) {
                ghostPhantomEntity.playerHurt(self, GameConstants.DeathReasons.BAT);
            }
            CrosshairaddonsCompat.onAttack(target);
            // 塑水刃特别皮肤：专属击打音效仅对攻击者本人播放，其他玩家听到正常球棒击打音效
            if (io.wifi.starrailexpress.util.SushuirenSkinHandler.hasSushuirenSkinEquipped(self, mainhandItem)) {
                io.wifi.starrailexpress.util.SushuirenSkinHandler.playHitSound(
                        self, self.getX(), self.getY(), self.getZ());
                // 传入 self 作为排除对象，确保攻击者不会听到原版击打音效
                self.level().playSound(self, self.blockPosition(), TMMSounds.ITEM_BAT_HIT,
                        SoundSource.PLAYERS, 3f, 1f);
            } else {
                self.level().playSound(null, self.blockPosition(), TMMSounds.ITEM_BAT_HIT,
                        SoundSource.PLAYERS, 3f, 1f);
            }
            ci.cancel();
            return;
        } else if (mainhandItem.getItem() instanceof SREItemProperties.LeftClickHurtable htit) {
            boolean original = true;
            // var result = htit.onTryHurt(self, target, self.getMainHandItem());
            // if (result.equals(InteractionResult.CONSUME) || result.equals(InteractionResult.FAIL)) {
            //     ci.cancel();
            //     return;
            // }
            if (target instanceof ServerPlayer playerTarget) {
                original = htit.onServerAttack(self, playerTarget, mainhandItem);
            }
            if (target instanceof PuppeteerBodyEntity puppeteerBodyEntity) {
                puppeteerBodyEntity.playerHurt(self, SkinUtils.getItemTypeResourceLocation(mainhandItem));
            }
            if (target instanceof org.agmas.noellesroles.content.entity.GhostPhantomEntity ghostPhantomEntity) {
                ghostPhantomEntity.playerHurt(self, SkinUtils.getItemTypeResourceLocation(mainhandItem));
            }
            if (target instanceof org.agmas.noellesroles.game.roles.killer.snow_hunter.RadioRadarEntity radar) {
                radar.destroyByAttack(self);
            }
            // self.level().playSound(null, self.blockPosition(), TMMSounds.ITEM_BAT_HIT,
            // SoundSource.PLAYERS, 3f, 1f);
            CrosshairaddonsCompat.onAttack(target);
            if (!original) {
                ci.cancel();
            }
            return;
        }

        // 双节棍左键和Shift+左键攻击处理
        if (mainhandItem.is(TMMItems.NUNCHUCK)
                && target instanceof org.agmas.noellesroles.game.roles.killer.snow_hunter.RadioRadarEntity radar) {
            radar.destroyByAttack(self);
            CrosshairaddonsCompat.onAttack(target);
            ci.cancel();
            return;
        }
        if (mainhandItem.is(TMMItems.NUNCHUCK) && target instanceof ServerPlayer playerTarget
                && GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(playerTarget)
                && self instanceof ServerPlayer spself) {
            boolean isShiftLeftClick = self.isShiftKeyDown();
            int direction = isShiftLeftClick ? 2 : 1; // Shift+左键=2(向后), 左键=1(向右)
            io.wifi.starrailexpress.network.original.NunchuckHitPayload
                    .onHurt(spself, playerTarget, direction);
            CrosshairaddonsCompat.onAttack(target);
            ci.cancel();
            return;
        }
    }

    @Inject(method = "drop(Z)Z", at = @At("HEAD"), cancellable = true)
    private void sre$checkCustomItemDrop(boolean dropAll,
            org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Boolean> cir) {
        ServerPlayer player = (ServerPlayer) (Object) this;
        if (CharaMeta.isHeldSlotBroken(player)) {
            cir.setReturnValue(false);
            return;
        }
        if (!SRE.isLobby && !player.isCreative()
                && io.wifi.starrailexpress.customitem.CustomItemRuntime.isCustomItem(player.getMainHandItem())) {
            var result = io.wifi.starrailexpress.api.RoleMethodDispatcher.callOnDropItem(player, player.getMainHandItem());
            if (result == net.minecraft.world.InteractionResult.PASS) {
                if (!io.wifi.starrailexpress.customitem.CustomItemRuntime.canDropCustomItem(player)) {
                    cir.setReturnValue(false);
                }
            } else if (!result.consumesAction() || result == net.minecraft.world.InteractionResult.CONSUME
                    || result == net.minecraft.world.InteractionResult.CONSUME_PARTIAL) {
                cir.setReturnValue(false);
            }
        }
    }
}
