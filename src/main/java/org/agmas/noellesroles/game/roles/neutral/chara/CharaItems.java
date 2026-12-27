package org.agmas.noellesroles.game.roles.neutral.chara;

import io.wifi.starrailexpress.cca.SREArmorPlayerComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.api.ChargeableItem;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.item.KnifeItem;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.index.tag.TMMItemTags;
import net.minecraft.core.particles.ParticleTypes;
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
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import org.agmas.noellesroles.game.roles.neutral.roulette_devil.RouletteDevilRole;
import org.agmas.noellesroles.init.ModItems;

public final class CharaItems {
    public static final Item ACT = ModItems.register(new Act(), "chara_act");
    public static final Item KNIFE = ModItems.register(new Knife(), "chara_knife");

    public static final Item CUT = ModItems.register(new CrimsonSlash(), "chara_cut");

    private static final class CrimsonSlash extends Item {
        CrimsonSlash() { super(new Properties().stacksTo(1)); }

        @Override public InteractionResultHolder<ItemStack> use(Level world, Player p, InteractionHand hand) {
            if (p instanceof ServerPlayer sp) CharaMeta.cast(sp, false);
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
        d.actAt = now + 120;
        p.getCooldowns().addCooldown(ACT, 120);
        SREPlayerMoodComponent.KEY.get(target).addMood(.1F);
        SREArmorPlayerComponent.KEY.get(target).addTimedArmor(1, 60);
        p.serverLevel().sendParticles(ParticleTypes.WAX_ON, target.getX(), target.getY() + .12, target.getZ(),
                22, .36, .08, .36, .025);
        d.spared.add(target.getUUID());
        boolean dust = SREGameWorldComponent.KEY.get(p.level()).getPlayerKills(target.getUUID()) > 0;
        boolean armed = target.getInventory().hasAnyMatching(stack -> !stack.is(ModItems.FAKE_REVOLVER)
                && (stack.is(TMMItemTags.GUNS) || stack.is(TMMItems.SNIPER_RIFLE) || stack.is(TMMItems.XM_20)
                || stack.is(ModItems.SHORT_SHOTGUN) || stack.is(TMMItems.GRENADE) || stack.is(ModItems.BOMB)
                || stack.is(ModItems.THROWING_AXE) || stack.is(ModItems.SCARLET_PERCEPTION_SWORD)
                || stack.getItem() instanceof KnifeItem && (!stack.is(KNIFE) || awakened(stack)) && !stack.is(ModItems.FAKE_KNIFE)));
        String clue = dust ? "dust" : armed ? "armed" : "safe";
        p.sendSystemMessage(Component.translatable("message.noellesroles.chara.check." + clue, target.getScoreboardName()));
        CharaRole.soundWorld(p, CharaSounds.ACT_SPARE);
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

    private static final class Knife extends KnifeItem implements ChargeableItem {
        @Override public String getDescriptionId(ItemStack stack) {
            return getDescriptionId() + (awakened(stack) ? ".real" : ".worn");
        }

        @Override public Component getName(ItemStack stack) {
            return Component.translatable(getDescriptionId(stack)).withStyle(awakened(stack) ? ChatFormatting.RED : ChatFormatting.GRAY);
        }

        Knife() { super(new Properties().stacksTo(1)); }

        @Override public String getItemSkinType() { return null; }

        @Override public int getMinKnifeChargeTicks(ItemStack stack, LivingEntity user) {
            return awakened(stack) ? 8 : 30;
        }

        @Override public int getMaxChargeTime(ItemStack stack, Player player) {
            return getMinKnifeChargeTicks(stack, player);
        }

        @Override public float getChargePercentage(ItemStack stack, Player player, int usedTicks) {
            return Math.min(1F, (float) usedTicks / getMaxChargeTime(stack, player));
        }

        @Override public boolean canStartKnifeCharge(Level world, Player user, InteractionHand hand, ItemStack stack) {
            if (hand != InteractionHand.MAIN_HAND || user.getCooldowns().isOnCooldown(this)) return false;
            if (!(user instanceof ServerPlayer player)) return true;
            var data = CharaRole.data(player);
            return data != null && CharaRole.active(player) && (data.level > 1) == awakened(stack)
                    && data.guardUntil <= world.getGameTime() && data.knifeAt <= world.getGameTime();
        }

        @Override public InteractionResultHolder<ItemStack> use(Level world, Player user, InteractionHand hand) {
            var stack = user.getItemInHand(hand);
            if (hand == InteractionHand.MAIN_HAND && user.isShiftKeyDown() && awakened(stack)) {
                if (user instanceof ServerPlayer player) CharaRole.guard(player);
                return InteractionResultHolder.sidedSuccess(stack, world.isClientSide);
            }
            return super.use(world, user, hand);
        }

        @Override public void onKnifeChargeStarted(Level world, Player user, InteractionHand hand, ItemStack stack) {
            if (user instanceof ServerPlayer player) CharaRole.data(player).stabUntil = 0;
        }

        @Override public void onUseTick(Level world, LivingEntity user, ItemStack stack, int remaining) {
            if (user instanceof ServerPlayer player && !awakened(stack) && CharaRole.human(player)
                    && getUseDuration(stack, user) - remaining + 1 >= 30 && CharaRole.active(player)) {
                player.stopUsingItem();
                CharaRole.data(player).fall(player);
            }
        }

        @Override public boolean onKnifeChargeReleased(ItemStack stack, Level world, Player attacker, int usedTicks) {
            if (!awakened(stack)) return true;
            if (attacker instanceof ServerPlayer player && usedTicks >= getMinKnifeChargeTicks(stack, attacker)
                    && canStartKnifeCharge(world, player, InteractionHand.MAIN_HAND, stack)) {
                CharaRole.data(player).stabUntil = world.getGameTime() + 5;
                CharaRole.soundWorld(player, CharaSounds.SLASH);
            }
            return false;
        }
    }
}
