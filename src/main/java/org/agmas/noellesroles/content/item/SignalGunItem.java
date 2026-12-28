package org.agmas.noellesroles.content.item;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.content.entity.SkyFlareEntity;
import org.agmas.noellesroles.init.ModEntities;

/** 单发信号枪，发射成功即消耗，照明弹未升到规定高度也不返还。 */
public final class SignalGunItem extends Item {
    public SignalGunItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide) {
            SkyFlareEntity flare = new SkyFlareEntity(ModEntities.SKY_FLARE, level);
            flare.launch(player.getEyePosition(), player.getLookAngle());
            if (!level.addFreshEntity(flare)) return InteractionResultHolder.fail(stack);

            level.playSound(null, player.blockPosition(), SoundEvents.FIREWORK_ROCKET_LAUNCH,
                    SoundSource.PLAYERS, 1.0F, 0.85F);
            player.awardStat(Stats.ITEM_USED.get(this));
            stack.shrink(1);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }
}
