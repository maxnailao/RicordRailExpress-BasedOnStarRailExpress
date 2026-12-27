package org.agmas.noellesroles.game.roles.neutral.chara;

import io.wifi.starrailexpress.cca.SREArmorPlayerComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.component.CustomData;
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
import org.agmas.noellesroles.game.roles.neutral.roulette_devil.RouletteDevilRole;
import org.agmas.noellesroles.init.ModItems;

public final class CharaItems {
    public static final Item ACT = ModItems.register(new Act(), "chara_act");
    public static final Item KNIFE = ModItems.register(new Knife(), "chara_knife");

    public static final Item CUT = ModItems.register(new MetaTool(), "chara_cut");
    public static final Item TEAR = ModItems.register(new MetaTool(), "chara_time_tear");

    private static final class MetaTool extends Item {
        MetaTool() { super(new Properties().stacksTo(1)); }

        @Override public InteractionResultHolder<ItemStack> use(Level world, Player p, InteractionHand hand) {
            if (p instanceof ServerPlayer sp && CharaRole.active(sp)) {
                if (this == CUT) CharaMeta.cut(sp, aim(sp, 10));
                else CharaMeta.tear(sp, p.getItemInHand(hand));
            }
            return InteractionResultHolder.sidedSuccess(p.getItemInHand(hand), world.isClientSide);
        }
    }

    private CharaItems() {}
    public static void init() {}

    private static Player aim(ServerPlayer p, int range) {
        if (ProjectileUtil.getHitResultOnViewVector(p, entity -> entity instanceof Player target
                && GameUtils.isPlayerAliveAndSurvival(target) && RouletteDevilRole.canTarget(target), range)
                instanceof EntityHitResult hit && hit.getEntity() instanceof Player target) return target;
        return null;
    }

    static void spare(ServerPlayer p, Player target) {
        var d = CharaRole.data(p);
        long now = p.level().getGameTime();
        if (d == null || d.level != 1 || d.actAt > now || !CharaRole.active(p) || target == null
                || target == p || !GameUtils.isPlayerAliveAndSurvival(target) || p.distanceToSqr(target) > 16
                || !p.hasLineOfSight(target) || p.getCooldowns().isOnCooldown(ACT)) return;
        d.actAt = now + 160;
        p.getCooldowns().addCooldown(ACT, 160);
        SREPlayerMoodComponent.KEY.get(target).addMood(.1F);
        var armor = SREArmorPlayerComponent.KEY.get(target);
        if (armor.getTimedArmorCount() == 0) armor.addTimedArmor(1, 50, false);
        d.spared.add(target.getUUID());
        CharaRole.sound(p, CharaSounds.ACT_SPARE);
        d.publish();
    }

    private static final class Act extends Item {
        Act() { super(new Properties().stacksTo(1)); }

        @Override public InteractionResultHolder<ItemStack> use(Level world, Player p, InteractionHand hand) {
            if (p instanceof ServerPlayer sp) spare(sp, aim(sp, 4));
            return InteractionResultHolder.sidedSuccess(p.getItemInHand(hand), world.isClientSide);
        }
    }

    public static boolean awakened(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getBoolean("chara_awakened");
    }

    private static final class Knife extends Item {
        @Override public String getDescriptionId(ItemStack stack) {
            return getDescriptionId() + (awakened(stack) ? ".real" : ".worn");
        }

        @Override public Component getName(ItemStack stack) {
            return Component.translatable(getDescriptionId(stack)).withStyle(awakened(stack) ? ChatFormatting.RED : ChatFormatting.GRAY);
        }

        Knife() { super(new Properties().stacksTo(1)); }

        @Override public int getUseDuration(ItemStack stack, LivingEntity user) { return 72000; }
        @Override public UseAnim getUseAnimation(ItemStack stack) { return UseAnim.SPEAR; }

        @Override public InteractionResultHolder<ItemStack> use(Level world, Player p, InteractionHand hand) {
            ItemStack stack = p.getItemInHand(hand);
            if (hand != InteractionHand.MAIN_HAND || p.getCooldowns().isOnCooldown(this)
                    || p instanceof ServerPlayer sp && (!CharaRole.active(sp) || CharaRole.data(sp) == null))
                return InteractionResultHolder.fail(stack);
            p.startUsingItem(hand);
            return InteractionResultHolder.consume(stack);
        }

        @Override public void onUseTick(Level world, LivingEntity user, ItemStack stack, int remaining) {
            if (user instanceof ServerPlayer p && getUseDuration(stack, user) - remaining >= 30
                    && CharaRole.human(p) && CharaRole.active(p)) {
                p.stopUsingItem();
                CharaRole.data(p).fall(p);
            }
        }

        @Override public void releaseUsing(ItemStack stack, Level world, LivingEntity user, int remaining) {
            if (!(user instanceof ServerPlayer p) || !CharaRole.active(p) || p.getMainHandItem() != stack
                    || getUseDuration(stack, user) - remaining < 8 || p.getCooldowns().isOnCooldown(this)
                    || io.wifi.starrailexpress.anticheat.ClickAntiCheat.isLocked(p)
                    || !org.agmas.noellesroles.game.roles.killer.ma_chen_xu.SackGhostActions.allowAttack(p)) return;
            var d = CharaRole.data(p);
            long now = world.getGameTime();
            if (d == null || d.level == 1 || d.knifeAt > now) return;
            Player target = aim(p, 3);
            if (target == null || p.distanceToSqr(target) > 9 || !p.hasLineOfSight(target)) return;
            int cooldown = 100 - d.level / 5 * 5 - (d.judgementActive ? 10 : 0);
            d.knifeAt = now + cooldown;
            p.getCooldowns().addCooldown(this, cooldown);
            if (CharaMeta.dodge(target, p)) return;
            var armor = SREArmorPlayerComponent.KEY.get(target);
            if (d.level >= 13 && armor.getPermanentArmor() == 1 && !armor.hasPotionShield()) {
                armor.breakPermanentArmor();
                CharaRole.sound(p, CharaSounds.HEAVY_DAMAGE);
            }
            GameUtils.killPlayer(target, true, p, GameConstants.DeathReasons.KNIFE);
        }
    }
}
