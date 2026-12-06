package org.agmas.noellesroles.content.item;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerPoisonComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import org.agmas.noellesroles.init.HSRConstants;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.init.NRSounds;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;

public class ToxinItem extends Item {
    public ToxinItem(Item.Properties settings) {
        super(settings);
    }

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

    public void releaseUsing(ItemStack stack, Level world, LivingEntity user, int remainingUseTicks) {
        if (!user.isSpectator()) {
            if (remainingUseTicks < this.getUseDuration(stack, user) - 6 && user instanceof Player) {
                Player attacker = (Player) user;
                if (!world.isClientSide) {
                    HitResult collision = getToxinTarget(attacker);
                    if (collision instanceof EntityHitResult) {
                        EntityHitResult entityHitResult = (EntityHitResult) collision;
                        Entity target1 = entityHitResult.getEntity();
                        if (user instanceof ServerPlayer player) {
                            // 密客无人机：毒针一击击落（消耗 1 点耐久并进入冷却，与扎玩家一致）
                            if (target1 instanceof org.agmas.noellesroles.game.roles.neutral.cipher.CipherDroneEntity drone) {
                                if (drone.destroyByPlayer(player)) {
                                    player.playSound(NRSounds.SYRINGE_STAB, 0.15F, 1.0F);
                                    player.swing(InteractionHand.MAIN_HAND);
                                    if (!player.isCreative()) {
                                        if (ToxinDurability.consumeOne(player.getMainHandItem())) {
                                            player.displayClientMessage(Component
                                                    .translatable("message.noellesroles.toxin.depleted")
                                                    .withStyle(ChatFormatting.DARK_RED), true);
                                        }
                                        player.getCooldowns().addCooldown(ModItems.TOXIN,
                                                (Integer) ModItems.ITEM_COOLDOWNS.get(ModItems.TOXIN));
                                    }
                                }
                            } else if (target1 instanceof Player target) {
                                ((SREPlayerPoisonComponent) SREPlayerPoisonComponent.KEY.get(target))
                                        .setPoisonTicks(HSRConstants.toxinPoisonTime, player.getUUID());
                                player.playSound(NRSounds.SYRINGE_STAB, 0.15F, 1.0F);
                                player.swing(InteractionHand.MAIN_HAND);
                                if (!player.isCreative()) {
                                    // 不再消耗整支毒针，而是消耗 1 点耐久（耗尽提示，但保留毒针，可回商店补满）。
                                    if (ToxinDurability.consumeOne(player.getMainHandItem())) {
                                        player.displayClientMessage(Component
                                                .translatable("message.noellesroles.toxin.depleted")
                                                .withStyle(ChatFormatting.DARK_RED), true);
                                    }
                                    if (player.level() instanceof ServerLevel slevel) {
                                        var gameComponent = SREGameWorldComponent.KEY.get(player.level());
                                        slevel.players().forEach((pl) -> {
                                            if (pl.distanceToSqr(player) <= 100) {
                                                if (gameComponent.isRole(pl, ModRoles.DOCTOR)) {
                                                    pl.displayClientMessage(Component
                                                            .translatable("message.noellesroles.doctor.someone_toxin")
                                                            .withStyle(ChatFormatting.YELLOW), true);
                                                }
                                            }
                                        });
                                    }
                                    player.getCooldowns().addCooldown(ModItems.TOXIN,
                                            (Integer) ModItems.ITEM_COOLDOWNS.get(ModItems.TOXIN));
                                }
                            }
                        }
                    }

                    return;
                }
            }

        }
    }

    public static HitResult getToxinTarget(Player user) {
        return ProjectileUtil.getHitResultOnViewVector(user, (entity) -> {
            boolean var10000;
            if (entity instanceof Player player) {
                if (GameUtils.isPlayerAliveAndSurvival(player)) {
                    var10000 = true;
                    return var10000;
                }
            }
            // 密客无人机：毒针可以瞄准并击落
            if (entity instanceof org.agmas.noellesroles.game.roles.neutral.cipher.CipherDroneEntity) {
                return true;
            }

            var10000 = false;
            return var10000;
        }, (double) 15.0F);
    }

    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.SPEAR;
    }

    public int getUseDuration(ItemStack stack, LivingEntity user) {
        return 72000;
    }
}
