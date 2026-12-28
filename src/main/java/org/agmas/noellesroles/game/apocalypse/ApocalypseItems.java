package org.agmas.noellesroles.game.apocalypse;

import io.wifi.starrailexpress.index.TMMItems;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.role.ModRoles;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import org.agmas.noellesroles.game.apocalypse.ApocalypseManager.Knight;
import org.agmas.noellesroles.game.apocalypse.ApocalypseManager.Round;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.utils.RoleUtils;

public final class ApocalypseItems {
    private static final Item WHITE_SEAL = registerSeal(Knight.WHITE);
    private static final Item RED_SEAL = registerSeal(Knight.RED);
    private static final Item BLACK_SEAL = registerSeal(Knight.BLACK);
    private static final Item SOUL_SEAL = registerSeal(Knight.SOUL);
    private static final Item JUDGEMENT_SEAL = registerSeal(Knight.JUDGEMENT);
    public static final Item SOUL_LANTERN = ModItems.register(new Relic(Knight.SOUL), "soul_lantern");
    public static final Item JUDGEMENT_REVOLVER = ModItems.register(new JudgementRevolver(), "judgement_revolver");
    private static final Item PALE_SEAL = registerSeal(Knight.PALE);
    public static final Item CONQUEST_BOW = ModItems.register(new ConquestBow(), "conquest_bow");
    public static final Item PESTILENCE_ARROW = ModItems.register(new Item(new Item.Properties()), "pestilence_arrow");
    public static final Item STRIFE_GREATSWORD = ModItems.register(new Item(new Item.Properties().stacksTo(1)), "strife_greatsword");
    public static final Item PALE_SCYTHE = ModItems.register(new PaleScythe(), "pale_scythe");

    private ApocalypseItems() {}

    public static void initialize() {
        for (Knight knight : Knight.values()) TMMItems.INVISIBLE_ITEMS.add(seal(knight));
        // 原版会在进入 Item.use 前拦截冷却中的镰刀，右键独立计时。
        UseItemCallback.EVENT.register((player, level, hand) -> {
            ItemStack held = player.getItemInHand(hand);
            if (player instanceof ServerPlayer && held.is(PALE_SCYTHE) && player.getCooldowns().isOnCooldown(PALE_SCYTHE)) {
                return PALE_SCYTHE.use(level, player, hand);
            }
            return InteractionResultHolder.pass(held);
        });
        AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
            Item held = player.getMainHandItem().getItem();
            Knight knight = held == STRIFE_GREATSWORD ? Knight.RED : held == PALE_SCYTHE ? Knight.PALE : null;
            if (knight == null) return InteractionResult.PASS;
            if (player instanceof ServerPlayer attacker && entity instanceof ServerPlayer victim) {
                ApocalypseCombat.hit(knight, attacker, victim);
            }
            return InteractionResult.SUCCESS;
        });
    }

    private static Item registerSeal(Knight knight) {
        return ModItems.register(new Seal(knight), "apocalypse_seal_" + knight.id());
    }

    static Item seal(Knight knight) {
        return switch (knight) {
            case WHITE -> WHITE_SEAL;
            case RED -> RED_SEAL;
            case BLACK -> BLACK_SEAL;
            case PALE -> PALE_SEAL;
            case SOUL -> SOUL_SEAL;
            case JUDGEMENT -> JUDGEMENT_SEAL;
        };
    }

    public static boolean isSeal(ItemStack stack) {
        return stack.getItem() instanceof Seal;
    }

    static void giveWeapon(ServerPlayer player, ItemStack stack) {
        player.getInventory().add(stack);
        if (!stack.isEmpty()) player.drop(stack, false, false);
    }

    public static volatile java.util.function.BiConsumer<Player, InteractionHand> clientJudgementShotHook;

    private static final class JudgementRevolver extends Item
            implements io.wifi.starrailexpress.content.item.api.SREItemProperties.HeldLikeRevolver {
        JudgementRevolver() {
            super(new Properties().stacksTo(1));
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            var stack = player.getItemInHand(hand);
            if (!level.isClientSide) {
                if (!(player instanceof ServerPlayer owner) || !DualityCombat.use(owner, Knight.JUDGEMENT, this))
                    return InteractionResultHolder.fail(stack);
            } else if (player.isAlive() && !player.isSpectator()
                    && RoleUtils.getPlayerRole(player) == ModRoles.BLOOD_JUDGE
                    && io.wifi.starrailexpress.cca.SREGameWorldComponent.KEY.get(level).isRunning()
                    && (io.wifi.starrailexpress.cca.SREGameWorldComponent.KEY.get(level).isSkillAvailable
                        || pro.fazeclan.river.stupid_express.modifier.refugee.cca.RefugeeComponent.allowsCombat(player))
                    && !player.getCooldowns().isOnCooldown(this)
                    && !player.hasEffect(ModEffects.USED_BANED) && !player.hasEffect(ModEffects.SKILL_BANED)) {
                var hook = clientJudgementShotHook;
                if (hook != null) hook.accept(player, hand);
            }
            return InteractionResultHolder.consume(stack);
        }
    }

    private static final class Relic extends Item {
        private final Knight knight;

        Relic(Knight knight) {
            super(new Properties().stacksTo(1));
            this.knight = knight;
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            var stack = player.getItemInHand(hand);
            if (player instanceof ServerPlayer owner && !DualityCombat.use(owner, knight, this))
                return InteractionResultHolder.fail(stack);
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
    }

    private static final class Seal extends Item {
        private final Knight knight;

        private Seal(Knight knight) {
            super(new Properties().stacksTo(1));
            this.knight = knight;
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack held = player.getItemInHand(hand);
            if (player instanceof ServerPlayer serverPlayer && !ApocalypseManager.reveal(serverPlayer, knight, false)) {
                return InteractionResultHolder.fail(held);
            }
            return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
        }
    }

    private static final class PaleScythe extends Item {
        PaleScythe() {
            super(new Properties().stacksTo(1).attributes(ItemAttributeModifiers.builder()
                    .add(Attributes.ENTITY_INTERACTION_RANGE, new AttributeModifier(Noellesroles.id("pale_scythe_reach"),
                            1.2, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND).build()));
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack held = player.getItemInHand(hand);
            if (hand != InteractionHand.MAIN_HAND || !(player instanceof ServerPlayer serverPlayer)
                    || RoleUtils.getPlayerRole(player) != ModRoles.PALE_KNIGHT) return InteractionResultHolder.pass(held);
            return ApocalypseManager.hook(serverPlayer) ? InteractionResultHolder.sidedSuccess(held, false)
                    : InteractionResultHolder.fail(held);
        }
    }

    private static final class ConquestBow extends BowItem {
        ConquestBow() {
            super(new Properties().stacksTo(1));
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack bow = player.getItemInHand(hand);
            if (player.getCooldowns().isOnCooldown(this)
                    || RoleUtils.getPlayerRole(player) != Knight.WHITE.role()
                    || ammunition(player).isEmpty()) {
                return InteractionResultHolder.fail(bow);
            }
            player.startUsingItem(hand);
            return InteractionResultHolder.consume(bow);
        }

        @Override
        public void releaseUsing(ItemStack bow, Level level, LivingEntity entity, int remaining) {
            if (!(entity instanceof ServerPlayer owner) || !ApocalypseManager.usable(owner, Knight.WHITE)
                    || owner.getCooldowns().isOnCooldown(this)) return;
            float power = getPowerForTime(getUseDuration(bow, owner) - remaining);
            ItemStack arrowStack = ammunition(owner);
            if (power < 0.1F || arrowStack.isEmpty()) return;
            var arrow = new PestilenceProjectile(owner.serverLevel());
            arrow.setOwner(owner);
            arrow.setPos(owner.getX(), owner.getEyeY() - 0.1, owner.getZ());
            arrow.shootFromRotation(owner, owner.getXRot(), owner.getYRot(), 0, power * 3, 1);
            arrow.pickup = Arrow.Pickup.DISALLOWED;
            if (level.addFreshEntity(arrow)) {
                arrowStack.shrink(1);
                int cooldown = ApocalypseManager.config().whiteBowCooldownSeconds;
                if (cooldown > 0) owner.getCooldowns().addCooldown(this, ApocalypseManager.ticks(cooldown));
                level.playSound(null, owner.getX(), owner.getY(), owner.getZ(), SoundEvents.ARROW_SHOOT, SoundSource.PLAYERS, 1.1F, 0.9F);
                level.playSound(null, owner.getX(), owner.getY(), owner.getZ(), SoundEvents.BREWING_STAND_BREW, SoundSource.PLAYERS, 0.9F, 1.3F);
            }
        }

        private static ItemStack ammunition(Player player) {
            if (player.getOffhandItem().is(PESTILENCE_ARROW)) return player.getOffhandItem();
            for (ItemStack stack : player.getInventory().items) if (stack.is(PESTILENCE_ARROW)) return stack;
            return ItemStack.EMPTY;
        }
    }

    private static final class PestilenceProjectile extends Arrow {
        private final Round round;

        PestilenceProjectile(ServerLevel level) {
            super(EntityType.ARROW, level);
            round = ApocalypseManager.round(level);
        }

        @Override
        public boolean shouldBeSaved() {
            // The vanilla arrow type cannot restore this projectile's round or poison behavior.
            return false;
        }

        @Override
        public boolean canUsePortal(boolean allowPassengers) {
            return false;
        }

        @Override
        protected boolean canHitEntity(net.minecraft.world.entity.Entity target) {
            if (!(target instanceof ServerPlayer player) || player == getOwner()) return false;
            return ApocalypseManager.alive(player);
        }

        @Override
        protected void onHitEntity(EntityHitResult hit) {
            if (getOwner() instanceof ServerPlayer owner && owner.level() == level()
                    && hit.getEntity() instanceof ServerPlayer victim) {
                round.combat.arrow(owner, victim);
            }
            discard();
        }

        @Override
        public void tick() {
            ServerLevel level = (ServerLevel) level();
            if (ApocalypseManager.currentRound(level) != round || !ApocalypseManager.running(level)) {
                discard();
                return;
            }
            super.tick();
            if (!isRemoved() && tickCount % 2 == 0) {
                io.wifi.starrailexpress.util.ParticleFx.burst(level,
                        net.minecraft.core.particles.ParticleTypes.WITCH, getX(), getY(), getZ(), 3, 0.08, 0.08, 0.08, 0.01);
            }
        }

        @Override
        protected void onHitBlock(net.minecraft.world.phys.BlockHitResult hit) {
            discard();
        }
    }
}
