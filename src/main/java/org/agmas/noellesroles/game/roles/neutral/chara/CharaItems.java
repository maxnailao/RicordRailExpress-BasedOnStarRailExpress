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
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import java.util.function.Predicate;
import java.util.function.ObjIntConsumer;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import org.agmas.noellesroles.game.roles.neutral.roulette_devil.RouletteDevilRole;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.game.apocalypse.ApocalypseItems;
import pro.fazeclan.river.stupid_express.constants.SEItems;

public final class CharaItems {
    public static final int WORN_AWAKEN_TICKS = 40;
    public static final int WORN_HALF_TICKS = 20;
    public static final int WORN_RESUME_TICKS = 16;
    public static final int WORN_RESUME_WINDOW = 80;
    public static final int KNIFE_SWEEP_TICKS = 24;
    public static final int KNIFE_RETURN_END_TICKS = 48;

    public static float knifeCursorPos(float ticks) {
        if (ticks <= KNIFE_SWEEP_TICKS) return Math.max(0F, ticks);
        return Math.max(0F, KNIFE_RETURN_END_TICKS - ticks);
    }

    public static boolean isPerfectWindow(float ticks, boolean widened) {
        if (ticks < 8F || ticks > KNIFE_RETURN_END_TICKS + .5F) return false;
        float pos = knifeCursorPos(ticks);
        return widened ? pos >= 8F && pos <= 17F : Math.abs(pos - 12F) <= 2.5F;
    }

    private static Predicate<Player> localAttackBlocked = p -> false;
    private static Predicate<Player> localRiposte = p -> false;

    private static ObjIntConsumer<Player> localRelease = (p, ticks) -> {};

    public static void setLocalKnifeProbes(Predicate<Player> attackBlocked, Predicate<Player> riposte,
                                           ObjIntConsumer<Player> release) {
        localAttackBlocked = attackBlocked;
        localRelease = release;
        localRiposte = riposte;
    }

    public static float knifeReach(Player user) {
        return user.getMainHandItem().is(KNIFE) && awakened(user.getMainHandItem())
                ? (float) CharaCombatTrace.NORMAL : 4F;
    }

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
            if (p instanceof ServerPlayer sp) genocideAct(sp);
            return InteractionResultHolder.consume(p.getItemInHand(hand));
        }
    }

    private CharaItems() {}
    public static void init() {}

    public static boolean bound(ItemStack stack) {
        return stack.is(KNIFE) || stack.is(ACT) || stack.is(CUT) || stack.is(MERCY);
    }

    public static boolean gun(ItemStack stack) {
        return !stack.is(ModItems.FAKE_REVOLVER) && (stack.is(TMMItemTags.GUNS) || stack.is(TMMItems.SNIPER_RIFLE)
                || TaczXm20Compat.isXm20Any(stack) || stack.is(ModItems.SHORT_SHOTGUN)
                || stack.is(ModItems.EXECUTIONER_GUN) || stack.is(ModItems.ZERO_ONE_FIVE_GUN)
                || stack.is(ModItems.DESPERADO_GUN) || stack.is(ModItems.SILENCED_PISTOL)
                || stack.is(ModItems.DUAL_PISTOL_LEFT) || stack.is(ModItems.DUAL_PISTOL_RIGHT)
                || stack.is(ApocalypseItems.JUDGEMENT_REVOLVER));
    }

    private static boolean contraband(ItemStack stack) {
        return stack.is(ApocalypseItems.STRIFE_GREATSWORD) || stack.is(ApocalypseItems.PALE_SCYTHE)
                || stack.is(ApocalypseItems.CONQUEST_BOW) || stack.is(ModItems.DREAM_MACE)
                || stack.is(TMMItems.GRENADE) || stack.is(ModItems.BOMB) || stack.is(ModItems.THROWING_AXE)
                || stack.is(ModItems.THROWING_KNIFE) || stack.is(ModItems.NINJA_SHURIKEN)
                || stack.is(ModItems.SCARLET_PERCEPTION_SWORD) || stack.is(ModItems.YINYANG_SWORD)
                || stack.is(ModItems.PIGE_SWORD) || stack.is(ModItems.FIRE_AXE)
                || stack.is(ModItems.DREAM_AXE) || stack.is(ModItems.DREAM_DIAMOND_SWORD)
                || stack.is(ModItems.BENEVOLENCE_SWORD) || stack.is(SEItems.FLAMETHROWER)
                || stack.is(SEItems.FIRE_GUN) || stack.is(SEItems.LIGHTER)
                || stack.getItem() instanceof KnifeItem
                && !stack.is(ModItems.FAKE_KNIFE) && (!stack.is(KNIFE) || awakened(stack));
    }

    public static boolean weapon(ItemStack stack) {
        return gun(stack) || contraband(stack) || stack.is(TMMItems.BAT)
                || stack.is(TMMItems.NUNCHUCK) || stack.is(ModItems.BATON);
    }

    public static boolean ready(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getBoolean("chara_save_ready");
    }

    public static boolean killerTool(ItemStack stack) {
        return weapon(stack) || stack.is(TMMItems.POISON_VIAL) || stack.is(TMMItems.SCORPION)
                || stack.is(TMMItems.GRENADE) || stack.is(TMMItems.BLACKOUT) || stack.is(TMMItems.BODY_BAG)
                || stack.is(TMMItems.LOCKPICK) || stack.is(TMMItems.CROWBAR) || stack.is(ModItems.BOMB)
                || stack.is(ModItems.FLASH_GRENADE) || stack.is(ModItems.SMOKE_GRENADE);
    }

    private static boolean hasShield(ServerPlayer target) {
        var inventory = target.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            var stack = inventory.getItem(slot);
            if (stack.is(ModItems.RIOT_SHIELD) || stack.is(net.minecraft.world.item.Items.SHIELD)) return true;
        }
        return false;
    }

    private static EntityHitResult aimedPlayer(ServerPlayer owner, double range) {
        return CharaCombatTrace.aim(owner, entity -> entity instanceof ServerPlayer target
                && GameUtils.isPlayerAliveAndSurvival(target)
                && (CharaMeta.isGenocideOwner(owner) || RouletteDevilRole.canTarget(target)), range);
    }

    static ServerPlayer aim(ServerPlayer owner, double range) {
        var hit = aimedPlayer(owner, range);
        return hit == null ? null : (ServerPlayer) hit.getEntity();
    }

    static BlockHitResult aimedBell(ServerPlayer owner) {
        // 原版 pick 使用头部插值，快速转向时可能与本次 ACT 的朝向不同。
        var eye = owner.getEyePosition();
        var hit = owner.level().clip(new ClipContext(eye, eye.add(owner.getLookAngle().scale(5.5)),
                ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, owner));
        if (hit.getType() != HitResult.Type.BLOCK || hit.isInside()
                || !owner.level().getBlockState(hit.getBlockPos()).is(Blocks.BELL)) return null;
        var target = aimedPlayer(owner, 10);
        return target != null && eye.distanceToSqr(target.getLocation()) < eye.distanceToSqr(hit.getLocation()) ? null : hit;
    }

    public static void genocideAct(ServerPlayer owner) {
        var data = CharaRole.data(owner);
        if (data == null || data.level < 2 || !CharaRole.active(owner) || CharaMeta.isHeldSlotBroken(owner)) return;
        if (owner.isShiftKeyDown()) {
            var choices = CharaPackets.GenocideChoice.values();
            var next = choices[(data.genocideActMode.ordinal() + 1) % choices.length];
            if (data.level < 7) CharaPackets.say(owner, "gact_locked", 7);
            data.chooseGenocide(data.level >= next.requiredLevel() ? next : choices[0]);
            owner.playNotifySound(CharaSounds.UI_SELECT, SoundSource.PLAYERS, .5F, 1F);
            return;
        }
        var bell = data.level >= 7 ? aimedBell(owner) : null;
        if (bell != null) {
            CharaMeta.armBell(owner, data, bell.getBlockPos());
            return;
        }
        long now = owner.level().getGameTime();
        if (now < data.genocideActGlobalAt || data.level < data.genocideActMode.requiredLevel()) return;
        switch (data.genocideActMode) {
            case CHECK -> {
                if (now < data.huntCheckReadyAt) return;
                var target = aim(owner, 10);
                if (target != null) CharaMeta.castHuntCheck(owner, target, data, now);
            }
            case BREAK -> {
                if (now < data.breakReadyAt) return;
                var hit = aimedPlayer(owner, 8.5);
                if (hit != null) CharaMeta.castSlotBreak(owner, (ServerPlayer) hit.getEntity(), hit.getLocation(), data, now);
            }
            case ERASE -> {
                if (now >= data.eraseReadyAt) CharaMeta.castEraseSlash(owner, data, now);
            }
        }
    }

    static void act(ServerPlayer owner) {
        var data = CharaRole.data(owner);
        if (data == null || data.level != 1 || !CharaRole.active(owner) || CharaMeta.isHeldSlotBroken(owner)) return;
        if (owner.isShiftKeyDown()) {
            data.choose(switch (data.actMode) {
                case CHECK -> CharaPackets.Choice.PROTECT;
                case PROTECT -> CharaPackets.Choice.CALM;
                default -> CharaPackets.Choice.CHECK;
            });
            return;
        }
        long now = owner.level().getGameTime();
        var target = aim(owner, data.actMode == CharaPackets.Choice.CHECK ? 3.5 : 5);
        if (target == null || data.actAt > now || owner.getCooldowns().isOnCooldown(ACT)) return;
        var level = owner.serverLevel();
        var id = target.getUUID();
        int cooldown;
        switch (data.actMode) {
            case CHECK -> {
                ItemStack main = target.getMainHandItem(), off = target.getOffhandItem();
                boolean armored = CharaRole.shieldCount(target) > 0
                        || target.getArmorValue() > 0 || hasShield(target);
                boolean uneasy = CharaMeta.hasRecentKill(level, id) || CharaMeta.hasRecentBody(level, id)
                        || weapon(main) || weapon(off) || armored || target.isUsingItem()
                        || SREPlayerMoodComponent.KEY.get(target).getMood() < 0.45F;
                data.notebook.observe(target, uneasy);
                CharaPackets.say(owner, uneasy ? "check.uneasy" : "check.clear", target.getScoreboardName());
                CharaReplay.check(owner, target, uneasy);
                CharaCrossRole.encounter(owner, target);
                if (uneasy && data.uneasyRewarded.add(id)) data.hope(owner, 8, false);
                cooldown = 800;
            }
            case PROTECT -> {
                if (data.hopeStage < 2 || !data.spared.contains(id)) {
                    CharaPackets.say(owner, "need_spare");
                    return;
                }
                data.notebook.remember(target, CharaNotebook.WARD);
                CharaMeta.protect(owner, target);
                CharaReplay.protect(owner, target);
                CharaPackets.say(owner, "protected", target.getScoreboardName());
                cooldown = 440;
            }
            case CALM -> {
                if (data.hopeStage < 2) return;
                boolean danger = target.isUsingItem() && weapon(target.getUseItem())
                        || weapon(target.getMainHandItem()) || weapon(target.getOffhandItem());
                CharaMeta.calm(owner, target);
                CharaReplay.calm(owner, target, danger);
                if (danger && now >= data.calmDeedReadyAt.getOrDefault(id, 0L)) {
                    data.calmDeedReadyAt.put(id, now + 1200);
                    data.hope(owner, 20, true);
                }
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
            return InteractionResultHolder.consume(player.getItemInHand(hand));
        }
    }

    private static final class Mercy extends UtItem {
        Mercy() { super(new Properties().stacksTo(1)); }
        @Override public boolean isFoil(ItemStack stack) { return ready(stack); }
        @Override public int getUseDuration(ItemStack stack, LivingEntity user) { return 72000; }
        @Override public String getDescriptionId(ItemStack stack) {
            return getDescriptionId() + (ready(stack) ? ".save" : "");
        }

        @Override public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
            if (!(target instanceof Player) || hand != InteractionHand.MAIN_HAND || !ready(stack)
                    || player.getCooldowns().isOnCooldown(this)) return InteractionResult.PASS;
            return use(player.level(), player, hand).getResult();
        }

        @Override public InteractionResultHolder<ItemStack> use(Level world, Player player, InteractionHand hand) {
            var stack = player.getItemInHand(hand);
            if (hand != InteractionHand.MAIN_HAND) return InteractionResultHolder.fail(stack);
            if (player instanceof ServerPlayer owner) {
                var data = CharaRole.data(owner);
                var target = aim(owner, 4.5);
                long now = world.getGameTime();
                if (data == null || data.level != 1 || !CharaRole.active(owner) || data.mercyAt > now || target == null
                        || owner.getInventory().selected != 8 || data.bond != null || CharaMeta.isHeldSlotBroken(owner)
                        || data.hopeStage >= 3 && CharaCrossRole.controlled(owner)) return InteractionResultHolder.fail(stack);
                if (data.hopeStage < 3) {
                    data.mercyAt = now + 320;
                    owner.getCooldowns().addCooldown(MERCY, 320);
                    SREPlayerMoodComponent.KEY.get(target).addMood(.12F);
                    owner.serverLevel().sendParticles(owner, ParticleTypes.WAX_ON, false, target.getX(), target.getY() + .25, target.getZ(),
                            22, .36, .16, .36, .025);
                    if (data.spared.add(target.getUUID())) {
                        data.notebook.remember(target, CharaNotebook.SPARED);
                        CharaReplay.spare(owner, target);
                        int required = Math.max(1, data.required);
                        data.hope(owner, Math.max(10, (70 + required - 1) / required), false);
                    }
                    CharaPackets.say(owner, "spare_normal");
                    CharaRole.sound(owner, CharaSounds.ACT_SPARE);
                    data.publish();
                    return InteractionResultHolder.success(owner.getItemInHand(hand));
                }
                boolean eligible = SREGameWorldComponent.KEY.get(world).isKillerTeam(target) && !CharaMeta.isPacified(world, target);
                if (!eligible || CharaMeta.isSaveImmune(owner.serverLevel(), target.getUUID())) {
                    data.mercyAt = now + 600;
                    owner.getCooldowns().addCooldown(MERCY, 600);
                    CharaPackets.say(owner, eligible ? "save_immune" : "no_shadow");
                    data.publish();
                    return InteractionResultHolder.fail(stack);
                }
                data.bond = target;
                data.bondEnd = now + CharaRoleData.BOND_TICKS;
                data.bondStruggle = 0;
                CharaPackets.mark(target, owner, 25, 0xFF4D4D);
                CharaPackets.say(target, "wrist");
                CharaPackets.say(owner, "reach", target.getScoreboardName());
                data.publish();
            }
            if (ready(stack) && !player.getCooldowns().isOnCooldown(this)) player.startUsingItem(hand);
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

        @Override public UseAnim getUseAnimation(ItemStack stack) {
            return UseAnim.NONE;
        }

        @Override public int getMinKnifeChargeTicks(ItemStack stack, LivingEntity user) {
            return awakened(stack) ? 8 : WORN_AWAKEN_TICKS;
        }

        @Override public int getMaxChargeTime(ItemStack stack, Player player) {
            return awakened(stack) ? KNIFE_SWEEP_TICKS : WORN_AWAKEN_TICKS;
        }

        @Override public float getChargePercentage(ItemStack stack, Player player, int usedTicks) {
            return Math.min(1F, (float) usedTicks / getMaxChargeTime(stack, player));
        }

        @Override public boolean canStartKnifeCharge(Level world, Player user, InteractionHand hand, ItemStack stack) {
            if (hand != InteractionHand.MAIN_HAND || user.getCooldowns().isOnCooldown(this)) return false;
            if (!(user instanceof ServerPlayer player)) return !localAttackBlocked.test(user);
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
            if (hand == InteractionHand.MAIN_HAND && awakened(stack)) {
                if (user instanceof ServerPlayer player) {
                    var data = CharaRole.data(player);
                    if (data != null && data.riposteUntil > world.getGameTime()
                            && CharaRole.active(player) && !CharaMeta.disarmed(player)) {
                        CharaRole.performRiposte(player);
                        return InteractionResultHolder.consume(stack);
                    }
                } else if (world.isClientSide && localRiposte.test(user)) {
                    return InteractionResultHolder.consume(stack);
                }
            }
            return super.use(world, user, hand);
        }

        @Override public void onKnifeChargeStarted(Level world, Player user, InteractionHand hand, ItemStack stack) {
            if (!(user instanceof ServerPlayer player)) return;
            var data = CharaRole.data(player);
            long now = world.getGameTime();
            data.chargeStartTick = now;
            if (awakened(stack)) {
                data.releaseAt = -1;
                data.knifeTrace.clearHistory();
                CharaPackets.knifeAction(player, "charge", KNIFE_RETURN_END_TICKS + 2);
                if (now - data.lastSlash >= 9) {
                    data.lastSlash = now;
                    CharaRole.soundWorld(player, CharaSounds.SLASH);
                }
            } else if (data.level == 1) {
                data.awakenBaseTicks = data.confirmUntil > 0 && now <= data.confirmUntil ? WORN_RESUME_TICKS : 0;
                data.awakenHalfCue = false;
                data.publish();
                CharaPackets.knifeAction(player, "worn_charge", WORN_AWAKEN_TICKS + 2);
            }
        }

        @Override public int getUseDuration(ItemStack stack, LivingEntity user) {
            return awakened(stack) ? super.getUseDuration(stack, user) : 72000;
        }

        @Override public void onUseTick(Level world, LivingEntity user, ItemStack stack, int remaining) {
            if (!(user instanceof ServerPlayer player)) return;
            int held = getUseDuration(stack, user) - remaining + 1;
            var data = CharaRole.data(player);
            if (data == null || !CharaRole.active(player) || CharaMeta.fireBlocked(player)
                    || data.chargeStartTick < 0 || (data.level > 1) != awakened(stack)) {
                player.stopUsingItem();
                if (data != null) {
                    data.resetAwakening();
                    data.cancelCharge(player, world.getGameTime());
                }
                return;
            }
            if (awakened(stack)) {
                if (held >= KNIFE_RETURN_END_TICKS + 1 && data.chargeStartTick >= 0) {
                    data.chargeStartTick = -1;
                    data.knifeAt = world.getGameTime() + 10;
                    player.getCooldowns().addCooldown(KNIFE, 10);
                    player.stopUsingItem();
                    CharaPackets.knifeAction(player, "clear", 0);
                }
                return;
            }
            if (data.level != 1) return;
            int progress = Math.min(WORN_AWAKEN_TICKS, data.awakenBaseTicks + held);
            if (progress == 6 || progress == 16)
                player.playNotifySound(net.minecraft.sounds.SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, .30F, .85F);
            if (progress == 26 || progress == 33)
                player.playNotifySound(net.minecraft.sounds.SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, .55F, 1.08F);
            if (progress >= WORN_HALF_TICKS && !data.awakenHalfCue) {
                data.awakenHalfCue = true;
                data.confirmUntil = world.getGameTime() + WORN_RESUME_WINDOW;
                data.publish();
                CharaRole.sound(player, CharaSounds.ENCOUNTER);
                CharaPackets.say(player, "draw");
                CharaPackets.knifeAction(player, "worn_critical", WORN_AWAKEN_TICKS - progress + 4);
            }
            if (progress >= WORN_AWAKEN_TICKS) {
                player.stopUsingItem();
                data.chargeStartTick = -1;
                data.resetAwakening();
                data.fall(player);
                // 难民复活期间可能拒绝堕落。
                if (data.level == 1) {
                    CharaPackets.knifeAction(player, "clear", 0);
                    data.publish();
                    return;
                }
                CharaPackets.knifeAction(player, "awaken", 14);
                CharaPackets.fx(player, CharaPackets.FxType.KNIFE_AWAKEN, player.position().add(0, 1.05, 0));
            }
        }

        @Override public boolean onKnifeChargeReleased(ItemStack stack, Level world, Player attacker, int usedTicks) {
            if (!awakened(stack)) {
                if (attacker instanceof ServerPlayer player) {
                    var data = CharaRole.data(player);
                    if (data != null) data.cancelCharge(player, world.getGameTime());
                    else CharaPackets.knifeAction(player, "clear", 0);
                }
                return true;
            }
            if (world.isClientSide && usedTicks >= 8 && usedTicks <= KNIFE_RETURN_END_TICKS)
                localRelease.accept(attacker, usedTicks);
            if (attacker instanceof ServerPlayer player) {
                var data = CharaRole.data(player);
                CharaPackets.knifeAction(player, "clear", 0);
                if (data == null || data.chargeStartTick < 0) return true;
                data.chargeStartTick = -1;
                if (usedTicks >= 7 && usedTicks <= KNIFE_RETURN_END_TICKS && canStartKnifeCharge(world, player, InteractionHand.MAIN_HAND, stack)) {
                    // 时间宝石只减慢物品使用进度，世界时间仍正常流逝。
                    data.releaseTicks = usedTicks;
                    data.releaseAt = world.getGameTime();
                    data.knifeTrace.release(player, data.releaseAt);
                    if (usedTicks >= 8) player.getCooldowns().addCooldown(KNIFE, 80);
                }
            }
            // 真刀有独立的选人和松手包，不再触发通用刀的第二次选人。
            return true;
        }
    }
}
