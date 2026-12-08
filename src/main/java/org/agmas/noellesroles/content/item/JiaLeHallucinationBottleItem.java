package org.agmas.noellesroles.content.item;

import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.content.entity.HallucinationAreaManager;

/**
 * JiaLe 杀手「变形者-迷幻瓶[削弱]」道具。
 *
 * <p>与迷幻师的迷幻瓶相比：半径 12 格（原 20）、持续 2 秒（原 3 秒）、
 * 取消首次失明，只保留视角偏移的干扰效果。</p>
 */
public class JiaLeHallucinationBottleItem extends Item {

    /** 削弱后的干扰半径（格）。 */
    public static final double RADIUS = 12.0D;
    /** 削弱后的持续时间（2 秒）。 */
    public static final int DURATION_TICKS = 2 * 20;
    /** 视角偏移触发间隔（1 秒）。 */
    public static final int TRIGGER_INTERVAL_TICKS = 20;

    public JiaLeHallucinationBottleItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player user, InteractionHand hand) {
        ItemStack stack = user.getItemInHand(hand);
        level.playSound(null, user.getX(), user.getY(), user.getZ(), SoundEvents.GLASS_BREAK,
                SoundSource.PLAYERS, 1.0F, 0.8F);

        if (!level.isClientSide && level instanceof ServerLevel serverLevel) {
            HallucinationAreaManager.createHallucinationArea(serverLevel, user.position(), RADIUS, DURATION_TICKS,
                    TRIGGER_INTERVAL_TICKS, user);
            serverLevel.sendParticles(net.minecraft.core.particles.ParticleTypes.DRAGON_BREATH,
                    user.getX(), user.getY() + 1.0D, user.getZ(), 80, 5.0D, 2.0D, 5.0D, 0.02D);
            if (user instanceof ServerPlayer serverPlayer) {
                serverPlayer.displayClientMessage(
                        Component.translatable("message.noellesroles.jiale_killer.bottle_used")
                                .withStyle(ChatFormatting.LIGHT_PURPLE),
                        true);
            }
        }

        if (!level.isClientSide) {
            stack.hurtAndBreak(1, user, hand == InteractionHand.MAIN_HAND
                    ? net.minecraft.world.entity.EquipmentSlot.MAINHAND
                    : net.minecraft.world.entity.EquipmentSlot.OFFHAND);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }
}
