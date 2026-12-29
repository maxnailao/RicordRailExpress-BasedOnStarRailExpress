package org.agmas.noellesroles.game.roles.killer.miejianguo;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.role.ModRoles;

public final class InfinityGlove extends Item {
    public InfinityGlove() {
        super(new Properties().stacksTo(1));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        if (hand != InteractionHand.MAIN_HAND || !SREGameWorldComponent.getInstance(player).isRole(player, ModRoles.MIEJIANGUO)
                || player.getCooldowns().isOnCooldown(this)) return InteractionResultHolder.fail(stack);
        player.startUsingItem(hand);
        if (!level.isClientSide) level.playSound(null, player.blockPosition(), SoundEvents.RESPAWN_ANCHOR_CHARGE,
                SoundSource.PLAYERS, .8f, 1.35f);
        return InteractionResultHolder.consume(stack);
    }

    @Override public UseAnim getUseAnimation(ItemStack stack) { return UseAnim.BOW; }
    @Override public int getUseDuration(ItemStack stack, LivingEntity user) { return 72000; }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity user, int remaining) {
        if (!(user instanceof ServerPlayer sp) || getUseDuration(stack, user) - remaining < 10
                || !GloveData.ready(sp) || sp.getCooldowns().isOnCooldown(this)) return;
        ServerPlayer target = GloveData.aim(sp, 3);
        if (target == null || SREGameWorldComponent.getInstance(sp).getRole(target).isKillerTeam()) return;
        sp.getCooldowns().addCooldown(this, 600);
        GameUtils.killPlayer(target, true, sp, GameConstants.DeathReasons.KNIFE);
    }
}
