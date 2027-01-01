package io.wifi.starrailexpress.mixin.entity.player;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.datafixers.util.Either;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREArmorPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.cca.SREPlayerPoisonComponent;
import io.wifi.starrailexpress.content.item.CocktailItem;
import io.wifi.starrailexpress.content.item.api.SREItemProperties;
import io.wifi.starrailexpress.event.AllowPlayerPunching;
import io.wifi.starrailexpress.event.IsPlayerPunchable;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.SREDataComponentTypes;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.util.PlayerBackSync;
import io.wifi.starrailexpress.util.PlayerHatSync;
import io.wifi.starrailexpress.util.PlayerStaminaGetter;
import io.wifi.starrailexpress.util.PoisonComponentUtils;
import io.wifi.starrailexpress.util.Scheduler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.Unit;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.HoneyBottleItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.level.Level;

import org.agmas.noellesroles.content.entity.WheelchairEntity;
import org.agmas.noellesroles.game.roles.innocence.coward.CowardRoleData;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaMeta;
import org.agmas.noellesroles.game.roles.neutral.priest.PriestHeavenManager;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.UUID;

@Mixin(Player.class)
public abstract class PlayerEntityMixin extends LivingEntity implements PlayerStaminaGetter {

    @Shadow
    public abstract float getAttackStrengthScale(float baseTime);

    @Override
    public float starrailexpress$getStamina() {
        return sprintingTicks;
    }

    @Override
    public void starrailexpress$setStamina(float value) {
        this.sprintingTicks = value;
    }

    @Unique
    public float sprintingTicks;
    @Unique
    private Scheduler.ScheduledTask poisonSleepTask;

    /**
     * 病娇角色 SAN 值过低不受减速影响
     */
    @Unique
    private boolean tmm$isYandere(Player player) {
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        return gameWorld != null
                && gameWorld.isRole(player, org.agmas.noellesroles.role.ModRoles.YANDERE);
    }

    /**
     * 胆小鬼角色：独处时基础移速 +0.01，且 SAN 值过低不减速。
     */
    @Unique
    private boolean tmm$isCoward(Player player) {
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        return gameWorld != null
                && gameWorld.isRunning()
                && gameWorld.isRole(player, ModRoles.COWARD);
    }

    protected PlayerEntityMixin(EntityType<? extends LivingEntity> entityType, Level world) {
        super(entityType, world);
    }

    /**
     * 注册帽子皮肤实体数据，使装备的帽子对所有客户端可见
     */
    @Inject(method = "defineSynchedData", at = @At("TAIL"))
    private void sre$defineHatSkinData(SynchedEntityData.Builder builder, CallbackInfo ci) {
        PlayerHatSync.define(builder);
        PlayerBackSync.define(builder);
        io.wifi.starrailexpress.util.PlayerPsychoSync.define(builder);
    }

    @ModifyReturnValue(method = "getSpeed", at = @At("RETURN"))
    public float tmm$overrideMovementSpeed(float original) {
        if (SRE.isLobby) {
            return original;
        }
        final var player = (Player) (Object) this;
        if (GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player)) {
            float speedModifier = 1.0f;

            SREPlayerMoodComponent srePlayerMoodComponent = SREPlayerMoodComponent.KEY.get(player);
            if (srePlayerMoodComponent.isLowerThanDepressed() && !tmm$isYandere(player) && !tmm$isCoward(player)) {
                // 病娇 / 胆小鬼 SAN 值过低不会造成减速
                speedModifier *= 0.8f;
            } else if (srePlayerMoodComponent.isHigherThanAngry()) {
                speedModifier *= 1.2f;
            }
            if (player.hasEffect(MobEffects.MOVEMENT_SPEED)) {
                final var speedEffect = player.getEffect(MobEffects.MOVEMENT_SPEED);
                speedModifier *= (1f + (speedEffect.getAmplifier() + 1) * 0.25f);
            }

            if (player.hasEffect(MobEffects.MOVEMENT_SLOWDOWN)) {
                final var slowEffect = player.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
                speedModifier *= (1 - (slowEffect.getAmplifier() + 1) * 0.2f);
                if (speedModifier < 0)
                    speedModifier = 0;
            }

            if (player.hasEffect(ModEffects.TRIPWIRE_SLOW)) {
                speedModifier *= 0.1f;
            }

            // The game replaces the vanilla movement-speed calculation here, so the priest's
            // acceleration must be applied to this final modifier instead of the attribute.
            if (SREGameWorldComponent.KEY.get(player.level()).isRole(player, ModRoles.PRIEST)) {
                speedModifier *= PriestHeavenManager.movementSpeedMultiplier(player);
            }
            speedModifier *= CharaMeta.movementSpeedMultiplier(player);

            // 胆小鬼独处：基础移速绝对值 +0.01（不是 +1%），再乘其它速度修正。
            float baseSpeed = this.isSprinting() ? 0.1f : 0.07f;
            if (tmm$isCoward(player) && CowardRoleData.isAlone(player)) {
                baseSpeed += CowardRoleData.ALONE_SPEED_BONUS;
            }

            return baseSpeed * speedModifier;
        } else {
            return original;
        }
    }

    @ModifyReturnValue(method = "getFlyingSpeed", at = @At("RETURN"))
    private float tmm$applyCharaAirSpeed(float original) {
        var player = (Player) (Object) this;
        if (SRE.isLobby || player.getAbilities().flying || !GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player))
            return original;
        float mult = CharaMeta.movementSpeedMultiplier(player);
        return mult > 1.0F ? original * mult : original;
    }

    @Inject(method = "aiStep", at = @At("HEAD"))
    public void tmm$limitSprint(CallbackInfo ci) {
        if (SRE.isLobby) {
            return;
        }
        SREGameWorldComponent gameComponent = SREGameWorldComponent.KEY.get(this.level());
        final var player = (Player) (Object) this;
        if (GameUtils.isPlayerAliveAndSurvival(player) && gameComponent != null && gameComponent.isRunning()) {
            SRERole role = gameComponent.getRole(player);
            int maxSprintTime = Integer.MAX_VALUE;
            if (role != null) {
                maxSprintTime = role.getMaxSprintTime(player);
            }
            boolean hasInfiniteStaminaEffect = ModEffects.hasInfiniteStamina(player);
            if (role != null && (maxSprintTime == Integer.MAX_VALUE || hasInfiniteStaminaEffect)) {
                return;
            }
            if (role != null && maxSprintTime >= 0) {
                if (sprintingTicks == -1) {
                    sprintingTicks = maxSprintTime;
                }
                float maxStaminaMultiplier = ModEffects.getStaminaCapacityMultiplier(player);
                float maxSprintTimeWithEffects = maxSprintTime * maxStaminaMultiplier;
                float staminaRecoveryRate = 0.4f * ModEffects.getStaminaRecoveryMultiplier(player)
                        * role.getStaminaRecoveryMultiplier();

                if (this.isSprinting()) {
                    sprintingTicks = Math.max(sprintingTicks - 1, 0);
                } else {
                    sprintingTicks = Math.min(sprintingTicks + staminaRecoveryRate, maxSprintTimeWithEffects);
                }

                sprintingTicks = Math.min(sprintingTicks, maxSprintTimeWithEffects);

                if (sprintingTicks <= 0) {
                    this.setSprinting(false);
                }
            }
        }

    }

    @WrapMethod(method = "attack")
    public void attack(Entity ttarget, Operation<Void> original) {
        if (SRE.isLobby) {
            original.call(ttarget);
            return;
        }
        Player self = (Player) (Object) this;
        Entity target = ttarget;
        if (!self.isCreative()) {
            if (target instanceof WheelchairEntity wc) {
                if (wc.getRider() != null) {
                    target = wc.getRider();
                }
            }
        }
        if ((self.isSpectator() || self.isCreative()) || this.getMainHandItem().is(TMMItems.KNIFE)
                || this.getMainHandItem().getItem() instanceof SREItemProperties.LeftClickHurtable
                // 密客无人机 / 雪原猎手无线电雷达：允许近战武器走到原版/服务端攻击链路
                || target instanceof org.agmas.noellesroles.game.roles.neutral.cipher.CipherDroneEntity
                || target instanceof org.agmas.noellesroles.game.roles.killer.snow_hunter.RadioRadarEntity
                || IsPlayerPunchable.EVENT.invoker().gotPunchable(target)
                || AllowPlayerPunching.EVENT.invoker().allowPunching(self)) {
            // 在攻击实体之前调用角色的左键点击实体方法
            if (this.getMainHandItem().getItem() instanceof SREItemProperties.LeftClickHurtable itt) {
                var result = itt.onTryHurt(self, target, this.getMainHandItem());
                if (result == InteractionResult.CONSUME || result == InteractionResult.FAIL) {
                    return;
                }
            }
            var result = io.wifi.starrailexpress.api.RoleMethodDispatcher.callLeftClickEntity(self, target);
            if (result != InteractionResult.CONSUME)
                original.call(target);
        }
    }

    @Inject(method = "eat(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/food/FoodProperties;)Lnet/minecraft/world/item/ItemStack;", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/food/FoodData;eat(Lnet/minecraft/world/food/FoodProperties;)V", shift = At.Shift.AFTER))
    private void tmm$poisonedFoodEffect(@NotNull Level world, ItemStack stack, FoodProperties foodComponent,
            CallbackInfoReturnable<ItemStack> cir) {
        if (world.isClientSide)
            return;
        if (SRE.isLobby)
            return;
        var player = (Player) (Object) this;
        String poisoner = stack.getOrDefault(SREDataComponentTypes.POISONER, null);
        String armorer = stack.getOrDefault(SREDataComponentTypes.ARMORER, null);
        if (poisoner != null) {
            int poisonTicks = SREPlayerPoisonComponent.KEY.get(this).poisonTicks;
            if (SRE.REPLAY_MANAGER != null) {
                if (armorer == null) {
                    SRE.REPLAY_MANAGER.recordItemEatFlaggedItem(player, stack.getItem(), "poison");
                }
            }
            if (poisonTicks == -1) {
                SREPlayerPoisonComponent.KEY.get(this).setPoisonTicks(
                        world.getRandom().nextIntBetweenInclusive(SREPlayerPoisonComponent.clampTime.getA(),
                                SREPlayerPoisonComponent.clampTime.getB()),
                        UUID.fromString(poisoner));
            } else {
                SREPlayerPoisonComponent.KEY.get(this)
                        .setPoisonTicks(Mth.clamp(poisonTicks - world.getRandom().nextIntBetweenInclusive(100, 300), 0,
                                SREPlayerPoisonComponent.clampTime.getB()), UUID.fromString(poisoner));
            }
            // this.playSound(SoundEvents.WITCH_DRINK, 1f, 1f);
        }
        if (armorer != null) {
            if (SRE.REPLAY_MANAGER != null) {
                if (poisoner == null) {
                    SRE.REPLAY_MANAGER.recordItemEatFlaggedItem(player, stack.getItem(), "armor");
                }
            }
            SREArmorPlayerComponent bartenderPlayerComponent = SREArmorPlayerComponent.KEY.get(this);
            // this.playSound(SoundEvents.SHIELD_BLOCK, 1f, 1f);
            bartenderPlayerComponent.giveArmor();
        }
        String virtualArmorer = stack.getOrDefault(SREDataComponentTypes.VIRTUAL_ARMORER, null);
        if (virtualArmorer != null) {
            if (SRE.REPLAY_MANAGER != null) {
                SRE.REPLAY_MANAGER.recordItemEatFlaggedItem(player, stack.getItem(), "virtual_armor");
            }
            // 虚拟护盾是「点数条」而不是层数：只在空条时补满，避免重复进食无限叠加
            org.agmas.noellesroles.game.roles.killer.dream.VirtualShieldComponent virtualShield =
                    org.agmas.noellesroles.game.roles.killer.dream.VirtualShieldComponent.KEY.get(this);
            if (virtualShield.currentShield() <= 0) {
                virtualShield.setShield(
                        org.agmas.noellesroles.game.roles.killer.dream.VirtualShieldComponent.DEFAULT_SHIELD);
            }
        }
        if (poisoner != null && armorer != null) {
            SRE.REPLAY_MANAGER.recordItemEatFlaggedItem(player, stack.getItem(), "poison_and_armor");
        }

    }

    @Inject(method = "stopSleepInBed(ZZ)V", at = @At("HEAD"))
    private void tmm$poisonSleep(boolean skipSleepTimer, boolean updateSleepingPlayers, CallbackInfo ci) {
        if (this.poisonSleepTask != null) {
            this.poisonSleepTask.cancel();
            this.poisonSleepTask = null;
        }
    }

    @Inject(method = "startSleepInBed", at = @At("TAIL"))
    private void tmm$poisonSleepMessage(BlockPos pos,
            CallbackInfoReturnable<Either<Player.BedSleepingProblem, Unit>> cir) {
        Player self = (Player) (Object) (this);
        if (cir.getReturnValue().right().isPresent() && self instanceof ServerPlayer serverPlayer) {
            if (this.poisonSleepTask != null)
                this.poisonSleepTask.cancel();

            this.poisonSleepTask = Scheduler.schedule(
                    () -> PoisonComponentUtils.bedPoison(serverPlayer),
                    40);
        }
    }

    @Inject(method = "canEat(Z)Z", at = @At("HEAD"), cancellable = true)
    private void tmm$allowEatingRegardlessOfHunger(boolean ignoreHunger, @NotNull CallbackInfoReturnable<Boolean> cir) {
        if (SRE.isLobby) {
            return;
        }

        cir.setReturnValue(true);
    }

    @Inject(method = "eat(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/food/FoodProperties;)Lnet/minecraft/world/item/ItemStack;", at = @At("HEAD"))
    private void tmm$eat(Level world, ItemStack stack, FoodProperties foodComponent,
            @NotNull CallbackInfoReturnable<ItemStack> cir) {
        if (SRE.isLobby) {
            return;
        }
        if (stack.getItem() instanceof CocktailItem) {
            return;
        }
        if (stack.getItem() instanceof PotionItem || stack.getItem() instanceof HoneyBottleItem) {
            SREPlayerMoodComponent.KEY.get(this).drinkCocktail();
            return;
        }
        if (stack.get(DataComponents.FOOD) != null) {
            SREPlayerMoodComponent.KEY.get(this).eatFood();
            return;
        }
    }

    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void tmm$saveData(CompoundTag nbt, CallbackInfo ci) {
        nbt.putFloat("sprintingTicks", this.sprintingTicks);
    }

    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void tmm$readData(CompoundTag nbt, CallbackInfo ci) {
        this.sprintingTicks = nbt.getFloat("sprintingTicks");
    }
}
