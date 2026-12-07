package org.agmas.noellesroles.content.item;

import pro.fazeclan.river.stupid_express.role.arsonist.SimpleFlamethrowerState;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.util.AdventureUsable;
import io.wifi.starrailexpress.util.ParticleFx;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.utils.ReplayEventLog;
import pro.fazeclan.river.stupid_express.StupidExpress;
import pro.fazeclan.river.stupid_express.constants.SEEffects;
import pro.fazeclan.river.stupid_express.role.arsonist.ArsonistRoleData;

import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;

public class ExtinguisherItem extends Item implements AdventureUsable {
    public static final int MAX_DURABILITY = 60;
    private static final int TICKS_PER_SPRAY = 20;
    private static final int MAX_USE_DURATION = MAX_DURABILITY * TICKS_PER_SPRAY;
    private static final int EFFECT_DURATION = 30;
    private static final int IMMUNITY_DURATION = 5 * 20;
    private static final int SPRAY_RANGE = 5;
    private static final double SPRAY_CONE_DOT = 0.5;
    private static final int HEAT_REDUCTION = 20;
    private static final int USE_COOLDOWN = 30 * 20;

    private final Set<ServerPlayer> sprayingPlayers = Collections.newSetFromMap(new WeakHashMap<>());

    public ExtinguisherItem(Properties settings) {
        super(settings);
    }

    public void registerUseTracking() {
        // 切换物品等情况下原版会直接停止使用，不触发 releaseUsing。
        ServerTickEvents.END_SERVER_TICK.register(server -> sprayingPlayers.removeIf(player -> {
            if (player.getServer() != server || player.isRemoved()) {
                return true;
            }
            if (player.isUsingItem() && player.getUseItem().is(this)) {
                return false;
            }
            player.getCooldowns().addCooldown(this, USE_COOLDOWN);
            return true;
        }));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level world, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.getCooldowns().isOnCooldown(this)
                || player instanceof ServerPlayer serverPlayer && sprayingPlayers.contains(serverPlayer)) {
            return InteractionResultHolder.fail(stack);
        }
        if (remainingDurability(stack) == 0) {
            if (!world.isClientSide) {
                player.displayClientMessage(Component.translatable("item.noellesroles.extinguisher.empty")
                        .withStyle(ChatFormatting.RED), true);
            }
            return InteractionResultHolder.fail(stack);
        }

        player.startUsingItem(hand);
        if (player instanceof ServerPlayer serverPlayer) {
            sprayingPlayers.add(serverPlayer);
            sendSprayParticles(serverPlayer);
            playSpraySound(serverPlayer);
            spray(serverPlayer, stack, hand);
        }
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.CROSSBOW;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity user) {
        return MAX_USE_DURATION;
    }

    @Override
    public void releaseUsing(ItemStack stack, Level world, LivingEntity user, int remainingUseDuration) {
        finishSpraying(user);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level world, LivingEntity user) {
        finishSpraying(user);
        return stack;
    }

    private void finishSpraying(LivingEntity user) {
        if (user instanceof ServerPlayer player && sprayingPlayers.remove(player)) {
            player.getCooldowns().addCooldown(this, USE_COOLDOWN);
        }
    }

    @Override
    public void onUseTick(Level world, LivingEntity user, ItemStack stack, int remainingUseDuration) {
        if (!(user instanceof ServerPlayer player)) {
            return;
        }
        if (remainingDurability(stack) == 0) {
            finishSpraying(player);
            player.stopUsingItem();
            return;
        }

        int elapsedTicks = MAX_USE_DURATION - remainingUseDuration;
        if (elapsedTicks <= 0) {
            return;
        }
        if (elapsedTicks % 4 == 0) {
            sendSprayParticles(player);
        }
        if (elapsedTicks % 10 == 0) {
            playSpraySound(player);
        }
        if (elapsedTicks % TICKS_PER_SPRAY == 0) {
            spray(player, stack, player.getUsedItemHand());
        }
    }

    private void spray(ServerPlayer player, ItemStack stack, InteractionHand hand) {
        if (SRE.REPLAY_MANAGER != null) {
            SRE.REPLAY_MANAGER.recordItemUse(player.getUUID(), BuiltInRegistries.ITEM.getKey(this));
        }

        Vec3 origin = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        var arsonists = player.serverLevel().players().stream().map(ArsonistRoleData::of)
                .filter(java.util.Objects::nonNull).toList();
        boolean cleaned = false;
        for (ServerPlayer target : player.serverLevel().players()) {
            if (target == player || !GameUtils.isPlayerAliveAndSurvival(target)) {
                continue;
            }
            Vec3 toTarget = target.getBoundingBox().getCenter().subtract(origin);
            if (toTarget.lengthSqr() > SPRAY_RANGE * SPRAY_RANGE
                    || toTarget.normalize().dot(look) < SPRAY_CONE_DOT
                    || !player.hasLineOfSight(target)) {
                continue;
            }

            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, EFFECT_DURATION, 0, false, false));
            target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, EFFECT_DURATION, 0, false, false));
            target.addEffect(new MobEffectInstance(SEEffects.EXTINGUISH_IMMUNITY, IMMUNITY_DURATION, 0, false, false));

            boolean hadBurning = target.hasEffect(SEEffects.BURNING);
            SimpleFlamethrowerState.coolTarget(target, HEAT_REDUCTION);
            for (var arsonist : arsonists) {
                boolean hadGasoline = arsonist.isDoused(target.getUUID());
                arsonist.extinguish(target, HEAT_REDUCTION);
                if (hadGasoline && !arsonist.isDoused(target.getUUID())) {
                    cleaned = true;
                    ReplayEventLog.record("replay.event.extinguisher.clean_gasoline",
                            ReplayEventLog.player(player), ReplayEventLog.player(target));
                }
            }
            if (hadBurning) {
                if (target.removeEffect(SEEffects.BURNING)) {
                    target.clearFire();
                }
                ReplayEventLog.record("replay.event.extinguisher.extinguish_flames",
                        ReplayEventLog.player(player), ReplayEventLog.player(target));
            }
        }
        if (cleaned) {
            player.displayClientMessage(Component.translatable("item.noellesroles.extinguisher.cleaned_fuel")
                    .withStyle(ChatFormatting.GREEN), true);
        }
        if (!player.isCreative()) {
            EquipmentSlot slot = hand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND;
            stack.hurtAndBreak(1, player, slot);
            if (stack.isEmpty()) {
                finishSpraying(player);
                player.stopUsingItem();
            }
        }
    }

    private void sendSprayParticles(ServerPlayer player) {
        ParticleFx.sendCustom(player.serverLevel(), StupidExpress.id("extinguisher_spray"),
                player.getEyePosition(), 1, player.getYRot(), player.getXRot(), (float) SPRAY_RANGE);
    }

    private void playSpraySound(ServerPlayer player) {
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.BREEZE_SLIDE, SoundSource.PLAYERS, 0.9F, 1.0F);
    }

    private static int remainingDurability(ItemStack stack) {
        return Math.max(0, stack.getMaxDamage() - stack.getDamageValue());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag type) {
        tooltip.add(Component.translatable("item.noellesroles.extinguisher.tooltip.durability",
                remainingDurability(stack), stack.getMaxDamage()).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.noellesroles.extinguisher.tooltip.use").withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable("item.noellesroles.extinguisher.tooltip.hold").withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable("item.noellesroles.extinguisher.tooltip.clean").withStyle(ChatFormatting.AQUA));
        super.appendHoverText(stack, context, tooltip, type);
    }
}
