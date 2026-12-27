package org.agmas.noellesroles.game.roles.neutral.chara;

import io.wifi.starrailexpress.compat.tacz.TaczXm20Compat;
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
    public static final Item MERCY = ModItems.register(new Mercy(), "chara_mercy");
    public static final Item ACT = ModItems.register(new Act(), "chara_act");
    public static final Item KNIFE = ModItems.register(new Knife(), "chara_knife");

    public static final Item CUT = ModItems.register(new CrimsonSlash(), "chara_cut");

    private abstract static class UtItem extends Item {
        UtItem(Properties properties) { super(properties); }

        @Override public Component getName(ItemStack stack) {
            return super.getName(stack).copy().withStyle(style -> style.withFont(org.agmas.noellesroles.Noellesroles.id("ut_pixel")));
        }
    }

    private static final class CrimsonSlash extends UtItem {
        CrimsonSlash() { super(new Properties().stacksTo(1)); }

        @Override public InteractionResultHolder<ItemStack> use(Level world, Player p, InteractionHand hand) {
            if (p instanceof ServerPlayer sp) CharaMeta.cast(sp, false);
            return InteractionResultHolder.sidedSuccess(p.getItemInHand(hand), world.isClientSide);
        }
    }

    private CharaItems() {}
    public static void init() {}

    public static boolean bound(ItemStack stack) {
        return stack.is(KNIFE) || stack.is(ACT) || stack.is(CUT) || stack.is(MERCY);
    }

    public static boolean gun(ItemStack stack) {
        return !stack.is(ModItems.FAKE_REVOLVER) && (stack.is(TMMItemTags.GUNS) || stack.is(TMMItems.SNIPER_RIFLE)
                || TaczXm20Compat.isXm20Any(stack) || stack.is(ModItems.SHORT_SHOTGUN));
    }

    private static boolean contraband(ItemStack stack) {
        return stack.is(TMMItems.GRENADE) || stack.is(ModItems.BOMB) || stack.is(ModItems.THROWING_AXE)
                || stack.is(ModItems.SCARLET_PERCEPTION_SWORD) || stack.getItem() instanceof KnifeItem
                && !stack.is(ModItems.FAKE_KNIFE) && (!stack.is(KNIFE) || awakened(stack));
    }

    public static boolean weapon(ItemStack stack) {
        return gun(stack) || contraband(stack) || stack.getItem() instanceof KnifeItem || stack.is(TMMItems.BAT)
                || stack.is(TMMItems.NUNCHUCK) || stack.is(ModItems.BATON);
    }

    public static boolean ready(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getBoolean("chara_save_ready");
    }

    private static ServerPlayer aim(ServerPlayer owner, double range) {
        if (ProjectileUtil.getHitResultOnViewVector(owner, entity -> entity instanceof ServerPlayer target
                && GameUtils.isPlayerAliveAndSurvival(target) && RouletteDevilRole.canTarget(target), range)
                instanceof EntityHitResult hit && hit.getEntity() instanceof ServerPlayer target
                && target != owner && owner.hasLineOfSight(target) && owner.distanceToSqr(target) <= range * range) return target;
        return null;
    }

    static void act(ServerPlayer owner) {
        var data = CharaRole.data(owner);
        if (data == null || data.level != 1 || !CharaRole.active(owner)) return;
        if (owner.isShiftKeyDown()) {
            data.choose(switch (data.actMode) {
                case CHECK -> CharaPackets.Choice.PROTECT;
                case PROTECT -> CharaPackets.Choice.CALM;
                default -> CharaPackets.Choice.CHECK;
            });
            return;
        }
        long now = owner.level().getGameTime();
        var target = aim(owner, 5);
        if (target == null || data.actAt > now || owner.getCooldowns().isOnCooldown(ACT)) return;
        var game = SREGameWorldComponent.KEY.get(owner.level());
        var id = target.getUUID();
        int cooldown;
        switch (data.actMode) {
            case CHECK -> {
                boolean blood = game.getPlayerKills(id) > 0 || game.isKillerTeam(target)
                        || target.getInventory().hasAnyMatching(CharaItems::contraband);
                var role = game.getRole(target);
                boolean guard = role != null && role.isVigilanteTeam() || target.getInventory().hasAnyMatching(CharaItems::gun);
                String clue = blood ? "blood" : guard ? "guard" : "clear";
                data.checkedRecords.put(target.getScoreboardName(), clue);
                CharaPackets.say(owner, "check." + clue, target.getScoreboardName());
                if (blood && data.foundBlood.add(id)) data.hope(owner, 15, true);
                cooldown = 160;
            }
            case PROTECT -> {
                if (data.hopeStage < 2 || !data.spared.contains(id) || game.isKillerTeam(target)) {
                    CharaPackets.say(owner, "need_spare");
                    return;
                }
                CharaMeta.protect(owner, target);
                CharaPackets.say(owner, "protected", target.getScoreboardName());
                cooldown = 440;
            }
            case CALM -> {
                if (data.hopeStage < 2) return;
                boolean danger = game.isKillerTeam(target) || target.isUsingItem() && weapon(target.getUseItem());
                CharaMeta.calm(target);
                if (danger) data.hope(owner, 20, true);
                CharaPackets.say(owner, "calm", target.getScoreboardName());
                cooldown = 360;
            }
            default -> { return; }
        }
        data.actAt = now + cooldown;
        owner.getCooldowns().addCooldown(ACT, cooldown);
        data.publish();
    }

    private static final class Act extends UtItem {
        Act() { super(new Properties().stacksTo(1)); }

        @Override public InteractionResultHolder<ItemStack> use(Level world, Player player, InteractionHand hand) {
            if (player instanceof ServerPlayer owner) act(owner);
            return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), world.isClientSide);
        }
    }

    private static final class Mercy extends UtItem {
        Mercy() { super(new Properties().stacksTo(1)); }
        @Override public boolean isFoil(ItemStack stack) { return ready(stack); }
        @Override public int getUseDuration(ItemStack stack, LivingEntity user) { return 72000; }
        @Override public String getDescriptionId(ItemStack stack) {
            return getDescriptionId() + (ready(stack) ? ".save" : "");
        }

        @Override public InteractionResultHolder<ItemStack> use(Level world, Player player, InteractionHand hand) {
            var stack = player.getItemInHand(hand);
            if (hand != InteractionHand.MAIN_HAND) return InteractionResultHolder.fail(stack);
            if (player instanceof ServerPlayer owner) {
                var data = CharaRole.data(owner);
                var target = aim(owner, 4.5);
                long now = world.getGameTime();
                if (data == null || data.level != 1 || !CharaRole.active(owner) || data.mercyAt > now || target == null
                        || owner.getInventory().selected != 8 || data.bond != null) return InteractionResultHolder.fail(stack);
                boolean killer = SREGameWorldComponent.KEY.get(world).isKillerTeam(target);
                if (data.hopeStage < 3) {
                    data.mercyAt = now + 140;
                    owner.getCooldowns().addCooldown(MERCY, 140);
                    SREPlayerMoodComponent.KEY.get(target).addMood(.12F);
                    owner.serverLevel().sendParticles(ParticleTypes.WAX_ON, target.getX(), target.getY() + .25, target.getZ(),
                            22, .36, .16, .36, .025);
                    if (data.spared.add(target.getUUID())) data.hope(owner, Math.round(100F / (data.required + 2)), false);
                    if (killer) CharaPackets.say(owner, "spare_killer");
                    CharaRole.soundWorld(owner, CharaSounds.ACT_SPARE);
                    data.publish();
                    return InteractionResultHolder.success(stack);
                }
                if (!killer || CharaMeta.isPacified(world, target)) {
                    CharaPackets.say(owner, "no_shadow");
                    owner.getCooldowns().addCooldown(MERCY, 10);
                    return InteractionResultHolder.fail(stack);
                }
                data.bond = target;
                data.bondEnd = now + 50;
                data.flower = true;
                CharaPackets.say(target, "wrist");
                CharaPackets.say(owner, "reach", target.getScoreboardName());
                data.publish();
            }
            if (ready(stack)) player.startUsingItem(hand);
            return InteractionResultHolder.consume(stack);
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
            return Component.translatable(getDescriptionId(stack)).withStyle(awakened(stack) ? ChatFormatting.RED : ChatFormatting.GRAY)
                    .withStyle(style -> style.withFont(org.agmas.noellesroles.Noellesroles.id("ut_pixel")));
        }

        Knife() { super(new Properties().stacksTo(1)); }

        @Override public String getItemSkinType() { return null; }

        @Override public int getMinKnifeChargeTicks(ItemStack stack, LivingEntity user) {
            return awakened(stack) ? 8 : 30;
        }

        @Override public int getMaxChargeTime(ItemStack stack, Player player) {
            return awakened(stack) ? 24 : 30;
        }

        @Override public float getChargePercentage(ItemStack stack, Player player, int usedTicks) {
            return Math.min(1F, (float) usedTicks / getMaxChargeTime(stack, player));
        }

        @Override public boolean canStartKnifeCharge(Level world, Player user, InteractionHand hand, ItemStack stack) {
            if (hand != InteractionHand.MAIN_HAND || user.getCooldowns().isOnCooldown(this)) return false;
            if (!(user instanceof ServerPlayer player)) return true;
            var data = CharaRole.data(player);
            return data != null && CharaRole.active(player) && (data.level > 1) == awakened(stack)
                    && !CharaMeta.disarmed(player) && data.staggerUntil <= world.getGameTime() && data.stabUntil == 0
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
            if (!(user instanceof ServerPlayer player)) return;
            var data = CharaRole.data(player);
            long now = world.getGameTime();
            data.chargeStartTick = now;
            if (awakened(stack) && now - data.lastSlash >= 9) {
                data.lastSlash = now;
                CharaRole.soundWorld(player, CharaSounds.SLASH);
            }
        }

        @Override public int getUseDuration(ItemStack stack, LivingEntity user) {
            return awakened(stack) ? super.getUseDuration(stack, user) : 72000;
        }

        @Override public void onUseTick(Level world, LivingEntity user, ItemStack stack, int remaining) {
            if (!(user instanceof ServerPlayer player) || awakened(stack)) return;
            int held = getUseDuration(stack, user) - remaining + 1;
            if (held != 20 && held != 30) return;
            var data = CharaRole.data(player);
            if (data == null || data.level != 1 || !CharaRole.active(player)) return;
            long now = world.getGameTime();
            if (held == 20 && now <= data.confirmUntil && data.confirmUntil > 0) {
                player.stopUsingItem();
                data.fall(player);
            } else if (held == 30) {
                data.confirmUntil = now + 120;
                CharaPackets.say(player, "draw");
            }
        }

        @Override public boolean onKnifeChargeReleased(ItemStack stack, Level world, Player attacker, int usedTicks) {
            if (!awakened(stack)) return true;
            if (attacker instanceof ServerPlayer player) {
                var data = CharaRole.data(player);
                if (data == null || data.chargeStartTick < 0) return true;
                long elapsed = world.getGameTime() - data.chargeStartTick;
                data.chargeStartTick = -1;
                if (elapsed >= 8 && canStartKnifeCharge(world, player, InteractionHand.MAIN_HAND, stack)) {
                    data.crit = usedTicks >= 10 && usedTicks <= 14;
                    data.stabUntil = world.getGameTime() + 5;
                    player.getCooldowns().addCooldown(KNIFE, 80);
                }
            }
            return false;
        }
    }
}
