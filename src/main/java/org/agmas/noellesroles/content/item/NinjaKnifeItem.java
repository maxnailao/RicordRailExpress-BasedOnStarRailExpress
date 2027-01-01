package org.agmas.noellesroles.content.item;

import io.wifi.starrailexpress.content.item.KnifeItem;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.init.ModItems;
import io.wifi.starrailexpress.index.TMMSounds;
import org.agmas.noellesroles.game.roles.neutral.cuckoo.CuckooEggHandler;

import java.util.List;

public class NinjaKnifeItem extends KnifeItem {

    public NinjaKnifeItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!(player instanceof ServerPlayer attacker)) {
            return InteractionResultHolder.pass(stack);
        }

        // 检查物品冷却
        if (attacker.getCooldowns().isOnCooldown(ModItems.NINJA_KNIFE)) {
            return InteractionResultHolder.pass(stack);
        }

        var collision = KnifeItem.getKnifeTarget(attacker);
        if (collision instanceof net.minecraft.world.phys.EntityHitResult entityHitResult) {
            var target = entityHitResult.getEntity();
            // 布谷鸟的蛋：右键直接打碎，不消耗忍者刀、不进冷却（蓄力要求仅适用于普通刀）
            if (CuckooEggHandler.isEggInteraction(target)) {
                if (target.distanceTo(attacker) <= 4.0
                        && CuckooEggHandler.tryBreakEggByAttacker(target, attacker)) {
                    target.playSound(TMMSounds.ITEM_KNIFE_STAB, 1.0f, 1.0f);
                    attacker.swing(InteractionHand.MAIN_HAND);
                    return InteractionResultHolder.consume(stack);
                }
                return InteractionResultHolder.pass(stack);
            }
            // 密客无人机：忍者刀同样一击击落
            if (target instanceof org.agmas.noellesroles.game.roles.neutral.cipher.CipherDroneEntity drone) {
                if (drone.distanceTo(attacker) <= 4.0 && drone.destroyByPlayer(attacker)) {
                    target.playSound(TMMSounds.ITEM_KNIFE_STAB, 1.0f, 1.0f);
                    attacker.swing(InteractionHand.MAIN_HAND);
                    stack.shrink(1);
                    attacker.getCooldowns().addCooldown(ModItems.NINJA_KNIFE, 30 * 20);
                    return InteractionResultHolder.consume(stack);
                }
                return InteractionResultHolder.pass(stack);
            }
            // 雪原猎手无线电雷达：忍者刀一击摧毁
            if (target instanceof org.agmas.noellesroles.game.roles.killer.snow_hunter.RadioRadarEntity radar) {
                if (radar.distanceTo(attacker) <= 4.0 && radar.destroyByAttack(attacker)) {
                    target.playSound(TMMSounds.ITEM_KNIFE_STAB, 1.0f, 1.0f);
                    attacker.swing(InteractionHand.MAIN_HAND);
                    stack.shrink(1);
                    attacker.getCooldowns().addCooldown(ModItems.NINJA_KNIFE, 30 * 20);
                    return InteractionResultHolder.consume(stack);
                }
                return InteractionResultHolder.pass(stack);
            }
            if (target instanceof Player victim) {
                GameUtils.killPlayer(victim, true, attacker, Noellesroles.id("ninja_knife_kill"));
                stack.shrink(1);
                // 30秒冷却
                attacker.getCooldowns().addCooldown(ModItems.NINJA_KNIFE, 30 * 20);
                return InteractionResultHolder.consume(stack);
            }
        }
        return InteractionResultHolder.pass(stack);
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity user) {
        return 0;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.NONE;
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        return false;
    }

    @Override
    public String getItemSkinType() {
        return "";
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.noellesroles.ninja_knife.desc").withStyle(ChatFormatting.GRAY));
        super.appendHoverText(stack, context, tooltip, flag);
    }
}