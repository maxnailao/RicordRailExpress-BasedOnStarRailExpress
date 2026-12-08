package org.agmas.noellesroles.content.item;

import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * JiaLe 杀手「运动员-加速药水[削弱]」道具：速度 II，持续 15 秒。
 */
public class JiaLeSpeedPotionItem extends Item {

    public static final int DURATION_TICKS = 15 * 20;
    /** 等级 1 = 速度 II。 */
    public static final int AMPLIFIER = 1;

    public JiaLeSpeedPotionItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player user, InteractionHand hand) {
        ItemStack stack = user.getItemInHand(hand);
        if (!level.isClientSide && user instanceof ServerPlayer serverPlayer) {
            if (!GameUtils.isPlayerAliveAndSurvival(serverPlayer)) {
                return InteractionResultHolder.fail(stack);
            }
            serverPlayer.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, DURATION_TICKS, AMPLIFIER,
                    false, false, true));
            stack.shrink(1);
            level.playSound(null, user.getX(), user.getY(), user.getZ(), SoundEvents.GENERIC_DRINK,
                    SoundSource.PLAYERS, 1.0F, 1.2F);
            serverPlayer.displayClientMessage(
                    Component.translatable("message.noellesroles.jiale_killer.speed_potion")
                            .withStyle(ChatFormatting.AQUA),
                    true);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }
}
