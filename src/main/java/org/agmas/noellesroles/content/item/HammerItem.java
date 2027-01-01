package org.agmas.noellesroles.content.item;

import io.wifi.starrailexpress.api.ChargeableItem;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.roles.neutral.cipher.CipherDroneEntity;
import org.jetbrains.annotations.Nullable;

public class HammerItem extends Item implements ChargeableItem {
    private static final int CHARGE_TICKS = 8;
    private static final double REACH = 4.5;
    private static final double AIM_MARGIN = 0.30;
    private static final double KNOCKBACK = 3.0;
    private static final int DEBUFF_TICKS = 5 * 20;

    public HammerItem(Item.Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand usedHand) {
        ItemStack itemStack = player.getItemInHand(usedHand);
        player.startUsingItem(usedHand);
        // 蓄力时没有声音
        return InteractionResultHolder.consume(itemStack);
    }

    @Override
    public int getMaxChargeTime(ItemStack stack, Player player) {
        return CHARGE_TICKS;
    }

    @Override
    public float getChargePercentage(ItemStack stack, Player player, int ticksUsingItem) {
        return Math.clamp((float) ticksUsingItem / CHARGE_TICKS, 0f, 1f);
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity user, int remainingTicks) {
        if (!(user instanceof ServerPlayer player) || player.isSpectator()
                || getUseDuration(stack, user) - remainingTicks < CHARGE_TICKS) return;

        Entity hit = findTarget(player);
        if (hit instanceof Player target) {
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, DEBUFF_TICKS, 4));
            target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, DEBUFF_TICKS, 0));

            // 保留原有伤害和归属，最后施加重击，避免被原版受伤击退覆盖。
            target.hurt(player.damageSources().playerAttack(player), 2.0F);
            double yaw = Math.toRadians(player.getYRot());
            target.knockback(KNOCKBACK, Math.sin(yaw), -Math.cos(yaw));
            target.hurtMarked = true;

            player.displayClientMessage(Component.translatable("message.noellesroles.hammer.hit", target.getName())
                    .withStyle(ChatFormatting.GREEN), true);
            target.displayClientMessage(Component.translatable("message.noellesroles.hammer.hit_by", player.getName())
                    .withStyle(ChatFormatting.RED), true);
        } else if (hit instanceof org.agmas.noellesroles.game.roles.killer.snow_hunter.RadioRadarEntity radar) {
            if (!radar.destroyByAttack(player)) {
                return;
            }
        } else if (!(hit instanceof CipherDroneEntity drone) || !drone.destroyByPlayer(player)) {
            return;
        }

        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.PLAYERS, 1.0F, 1.0F);
        stack.shrink(1);
    }

    /** 优先选择准星直击的最近目标。擦边时仍按真实碰撞箱校验距离和遮挡。 */
    @Nullable
    private static Entity findTarget(ServerPlayer player) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getViewVector(1.0F);
        Vec3 end = eye.add(look.scale(REACH));
        AABB search = new AABB(eye, end).inflate(AIM_MARGIN);
        Entity best = null;
        boolean bestDirect = false;
        double bestDistance = Double.POSITIVE_INFINITY;

        for (Entity candidate : player.level().getEntities(player, search, HammerItem::canHit)) {
            if (candidate instanceof CipherDroneEntity drone && player.getUUID().equals(drone.getOwner())) continue;
            AABB box = candidate.getBoundingBox();
            Vec3 contact = box.contains(eye) ? eye : box.clip(eye, end).orElse(null);
            boolean direct = contact != null;
            if (!direct) {
                if (bestDirect) continue;
                double along = box.getCenter().subtract(eye).dot(look);
                if (along <= 0) continue;
                Vec3 aim = eye.add(look.scale(Math.min(along, REACH)));
                contact = new Vec3(Math.clamp(aim.x, box.minX, box.maxX),
                        Math.clamp(aim.y, box.minY, box.maxY), Math.clamp(aim.z, box.minZ, box.maxZ));
                if (contact.distanceToSqr(aim) > AIM_MARGIN * AIM_MARGIN + 1.0e-8) continue;
            }
            double distance = eye.distanceToSqr(contact);
            if (distance > REACH * REACH || (direct == bestDirect && distance >= bestDistance)) continue;
            if (player.level().clip(new ClipContext(eye, contact, ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, player)).getType() != HitResult.Type.MISS) continue;
            best = candidate;
            bestDistance = distance;
            bestDirect = direct;
        }
        return best;
    }

    private static boolean canHit(Entity entity) {
        return (entity instanceof Player
                || entity instanceof CipherDroneEntity
                || entity instanceof org.agmas.noellesroles.game.roles.killer.snow_hunter.RadioRadarEntity)
                && entity.isAlive() && !entity.isSpectator() && entity.isPickable();
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return 72000;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.SPEAR;
    }
}
