package org.agmas.noellesroles.content.item;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerPoisonComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.init.NRSounds;
import org.agmas.noellesroles.packet.ToxinStabPayload;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;

/**
 * 毒针。
 *
 * <p>判定架构与刀（{@link io.wifi.starrailexpress.content.item.KnifeItem}）一致：
 * <ul>
 * <li><b>客户端</b>在 {@link #releaseUsing} 里用本地视线射线选出目标，只把实体 id 发给服务端；</li>
 * <li><b>服务端</b>在 {@link ToxinStabPayload#handle} 里复检手持物品、耐久、冷却、封印状态与距离，再结算中毒；</li>
 * <li>服务端不再自己跑射线，也不依赖服务端的用物状态（旧实现正是在这里静默丢命中）。</li>
 * </ul>
 *
 * <p>中毒仍然是「延迟结算」：命中只挂 {@link #POISON_TICKS}（35 秒）中毒计时，到点由
 * {@link SREPlayerPoisonComponent#serverTick()} 走正常死亡流程。心跳/视野预警从中毒后第 8 秒开始，
 * 见 {@link SREPlayerPoisonComponent#WARNING_DELAY_TICKS}。
 */
public class ToxinItem extends Item {
    /**
     * 毒针命中的中毒时长（刻）：35 秒后毒发身亡。
     *
     * <p>刻意不复用 {@code HSRConstants.toxinPoisonTime}（30 秒）：那个常量同时被鹤顶红、
     * 有毒药丸等道具共享，改动它会连带改变它们的数值。
     */
    public static final int POISON_TICKS = 35 * 20;

    /** 客户端瞄准射线长度（格）。 */
    public static final double RANGE = 15.0D;

    /**
     * 服务端复检距离的宽松上限。
     *
     * <p>客户端射线从眼睛出发、命中目标是打在它的碰撞箱上，而 {@code distanceToSqr} 比的是脚底，
     * 因此合法的 15 格命中在服务端可能量到略大于 15 的脚底距离；留 0.75 格容错，
     * 既不会把正常命中判掉，也仍然把改包能扎到的距离卡在 15.75 格内。
     */
    public static final double SERVER_RANGE = RANGE + 0.75D;

    /** 最短蓄力刻数：必须超过它才允许扎出（与旧实现一致，0.3 秒）。 */
    public static final int MIN_CHARGE_TICKS = 6;

    public ToxinItem(Item.Properties settings) {
        super(settings);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level world, @NotNull Player user, InteractionHand hand) {
        ItemStack itemStack = user.getItemInHand(hand);
        // 耐久耗尽的毒针无法使用（需回商店补满）。/ A depleted toxin cannot be used until refilled at the shop.
        if (!world.isClientSide) {
            if (ToxinDurability.isDepleted(itemStack)) {
                user.displayClientMessage(
                        Component.translatable("message.noellesroles.toxin.depleted").withStyle(ChatFormatting.DARK_RED),
                        true);
                return InteractionResultHolder.fail(itemStack);
            }
        } else if (itemStack.isDamageableItem() && itemStack.getDamageValue() >= itemStack.getMaxDamage()) {
            return InteractionResultHolder.fail(itemStack);
        }
        user.startUsingItem(hand);
        return InteractionResultHolder.consume(itemStack);
    }

    @Override
    public void releaseUsing(ItemStack stack, Level world, LivingEntity user, int remainingUseTicks) {
        if (user.isSpectator() || !(user instanceof Player attacker)) {
            return;
        }
        // 与刀一致：目标只在客户端选（客户端射线与玩家看到的准星同源），服务端只做复检。
        // 旧实现把射线与服务端计时放在一起，服务端看到的刻数/用物状态和客户端不一致时会整体静默失效。
        if (!world.isClientSide) {
            return;
        }
        int usedTicks = this.getUseDuration(stack, user) - remainingUseTicks;
        if (usedTicks <= MIN_CHARGE_TICKS) {
            return;
        }
        HitResult collision = getToxinTarget(attacker);
        if (collision instanceof EntityHitResult entityHitResult) {
            ClientPlayNetworking.send(new ToxinStabPayload(entityHitResult.getEntity().getId(),
                    attacker.getUsedItemHand() == InteractionHand.OFF_HAND));
        }
    }

    public static HitResult getToxinTarget(Player user) {
        return ProjectileUtil.getHitResultOnViewVector(user, (entity) -> {
            if (entity instanceof Player player) {
                if (GameUtils.isPlayerAliveAndSurvival(player)) {
                    return true;
                }
            }
            // 密客无人机 / 雪原猎手无线电雷达：毒针可以瞄准并摧毁
            if (entity instanceof org.agmas.noellesroles.game.roles.neutral.cipher.CipherDroneEntity
                    || entity instanceof org.agmas.noellesroles.game.roles.killer.snow_hunter.RadioRadarEntity) {
                return true;
            }
            return false;
        }, RANGE);
    }

    /**
     * 服务端结算：扎中一名玩家（仅由 {@link ToxinStabPayload} 在完整校验后调用）。
     *
     * @param shooter 下毒者
     * @param target  被扎的玩家
     * @param stack   实际使用的那把毒针（主手或副手，扣这把的耐久）
     * @param hand    使用的是一只哪只手（只影响挥臂动画）
     */
    public static void applyPlayerHit(ServerPlayer shooter, ServerPlayer target, ItemStack stack,
            InteractionHand hand) {
        ((SREPlayerPoisonComponent) SREPlayerPoisonComponent.KEY.get(target))
                .setPoisonTicks(POISON_TICKS, shooter.getUUID());
        shooter.playSound(NRSounds.SYRINGE_STAB, 0.15F, 1.0F);
        shooter.swing(hand);
        recordUse(shooter, stack);
        if (shooter.isCreative()) {
            return;
        }
        consumeDurability(shooter, stack);
        notifyNearbyDoctor(shooter);
        shooter.getCooldowns().addCooldown(ModItems.TOXIN, ModItems.ITEM_COOLDOWNS.get(ModItems.TOXIN));
    }

    /**
     * 服务端结算：扎中密客无人机（非玩家目标，不触发中毒）。
     *
     * @return 是否真的击落了无人机
     */
    public static boolean applyDroneHit(ServerPlayer shooter,
            org.agmas.noellesroles.game.roles.neutral.cipher.CipherDroneEntity drone,
            ItemStack stack, InteractionHand hand) {
        if (!drone.destroyByPlayer(shooter)) {
            return false;
        }
        shooter.playSound(NRSounds.SYRINGE_STAB, 0.15F, 1.0F);
        shooter.swing(hand);
        recordUse(shooter, stack);
        if (!shooter.isCreative()) {
            consumeDurability(shooter, stack);
            shooter.getCooldowns().addCooldown(ModItems.TOXIN, ModItems.ITEM_COOLDOWNS.get(ModItems.TOXIN));
        }
        return true;
    }

    /** 扣 1 点耐久；扣到耗尽时提示回商店补满（毒针不会消失）。 */
    private static void consumeDurability(ServerPlayer shooter, ItemStack stack) {
        if (ToxinDurability.consumeOne(stack)) {
            shooter.displayClientMessage(
                    Component.translatable("message.noellesroles.toxin.depleted").withStyle(ChatFormatting.DARK_RED),
                    true);
        }
    }

    /** 回放记录：与刀一致，命中时记一次物品使用。 */
    private static void recordUse(ServerPlayer shooter, ItemStack stack) {
        if (SRE.REPLAY_MANAGER != null) {
            SRE.REPLAY_MANAGER.recordItemUse(shooter.getUUID(), BuiltInRegistries.ITEM.getKey(stack.getItem()));
        }
    }

    /** 通知 10 格内的医生「有人被扎毒针」。 */
    private static void notifyNearbyDoctor(ServerPlayer shooter) {
        if (!(shooter.level() instanceof ServerLevel level)) {
            return;
        }
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(level);
        for (ServerPlayer nearby : level.players()) {
            if (nearby.distanceToSqr(shooter) <= 100.0D && game.isRole(nearby, ModRoles.DOCTOR)) {
                nearby.displayClientMessage(
                        Component.translatable("message.noellesroles.doctor.someone_toxin")
                                .withStyle(ChatFormatting.YELLOW),
                        true);
            }
        }
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.SPEAR;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity user) {
        return 72000;
    }
}
