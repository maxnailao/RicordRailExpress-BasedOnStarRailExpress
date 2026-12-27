package org.agmas.noellesroles.content.item;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.ExtraSlotComponent;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public class HandCuffsItem extends Item {
    public HandCuffsItem(Item.Properties settings) {
        this(settings, 10);
    }

    public HandCuffsItem(Item.Properties settings, int durability) {
        super(settings.durability(durability));
    }

    public static final ResourceLocation SLOT_HANDCUFFS = SRE.id("handcuffs");

    /** CUSTOM_DATA 中标记"从前面铐住"的键 */
    public static final String TAG_CUFFED_FRONT = "noellesroles:cuffed_front";

    /** CUSTOM_DATA 中记录"为谁戴上"（戴铐者 UUID）的键 */
    public static final String TAG_CUFFER = "noellesroles:cuffer";

    public static void putOnHandCuff(Player player, ItemStack stack) {
        ExtraSlotComponent.setSlot(player, SLOT_HANDCUFFS, stack);
        if (!player.level().isClientSide) {
            playLockSound(player.level(), player);
        }
    }

    /** 服务端广播上铐瞬间的金属棘轮锁紧咔哒声 */
    public static void playLockSound(Level level, Player target) {
        level.playSound(null, target.getX(), target.getY() + 1.0, target.getZ(),
                SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.PLAYERS, 0.72F, 1.58F);
        level.playSound(null, target.getX(), target.getY() + 1.0, target.getZ(),
                SoundEvents.CHAIN_PLACE, SoundSource.PLAYERS, 0.85F, 1.32F);
        level.playSound(null, target.getX(), target.getY() + 1.0, target.getZ(),
                SoundEvents.TRIPWIRE_CLICK_ON, SoundSource.PLAYERS, 0.55F, 1.75F);
    }

    /** 服务端广播潜行挣扎时的铁链绷紧与棘轮咔哒声 */
    public static void playStruggleSound(Level level, Player target, float progress) {
        level.playSound(null, target.getX(), target.getY() + 1.0, target.getZ(),
                SoundEvents.CHAIN_HIT, SoundSource.PLAYERS, 0.62F, 1.12F + progress * 0.35F);
        level.playSound(null, target.getX(), target.getY() + 1.0, target.getZ(),
                SoundEvents.TRIPWIRE_CLICK_ON, SoundSource.PLAYERS, 0.32F, 1.45F + progress * 0.25F);
    }

    /** 服务端广播暴力挣脱手铐瞬间的断裂与弹开声 */
    public static void playBreakFreeSound(Level level, Player target) {
        level.playSound(null, target.getX(), target.getY() + 1.0, target.getZ(),
                SoundEvents.CHAIN_BREAK, SoundSource.PLAYERS, 0.90F, 1.15F);
        level.playSound(null, target.getX(), target.getY() + 1.0, target.getZ(),
                SoundEvents.IRON_TRAPDOOR_OPEN, SoundSource.PLAYERS, 0.75F, 1.50F);
    }

    /** 服务端广播钥匙解开手铐的清脆开锁声 */
    public static void playUnlockSound(Level level, Player target) {
        level.playSound(null, target.getX(), target.getY() + 1.0, target.getZ(),
                SoundEvents.IRON_TRAPDOOR_OPEN, SoundSource.PLAYERS, 0.75F, 1.55F);
        level.playSound(null, target.getX(), target.getY() + 1.0, target.getZ(),
                SoundEvents.CHAIN_STEP, SoundSource.PLAYERS, 0.70F, 1.28F);
    }

    public static ItemStack getHandCuffItemStack(Player player) {
        return ExtraSlotComponent.getSlot(player, SLOT_HANDCUFFS);
    }

    public static ItemStack putOffHandCuff(Player player) {
        return ExtraSlotComponent.removeSlot(player, SLOT_HANDCUFFS);
    }

    public static boolean hasHandCuff(Player player) {
        return ExtraSlotComponent.getSlot(player, SLOT_HANDCUFFS).getItem() instanceof HandCuffsItem;
    }

    /** 该玩家佩戴的是否为玩具手铐（区别于真手铐/重刑犯手铐） */
    public static boolean isWearingToyHandcuffs(Player player) {
        return ExtraSlotComponent.getSlot(player, SLOT_HANDCUFFS).is(
                org.agmas.noellesroles.init.ModItems.TOY_HANDCUFFS);
    }

    /** 读取"是谁给该玩家戴上手铐"的 UUID，未记录时返回 null（旧物品/初始佩戴） */
    public static java.util.UUID getCuffer(Player wearer) {
        ItemStack stack = getHandCuffItemStack(wearer);
        if (!(stack.getItem() instanceof HandCuffsItem)) {
            return null;
        }
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        if (!tag.hasUUID(TAG_CUFFER)) {
            return null;
        }
        return tag.getUUID(TAG_CUFFER);
    }

    /** 从目标身上摘下玩具手铐并交还给 retriever 的背包；目标未戴玩具手铐时返回 false */
    public static boolean takeToyHandcuffsFrom(Player target, Player retriever) {
        if (!isWearingToyHandcuffs(target)) {
            return false;
        }
        ItemStack stack = putOffHandCuff(target);
        if (!stack.isEmpty()) {
            retriever.getInventory().add(stack);
            if (!target.level().isClientSide) {
                playUnlockSound(target.level(), target);
            }
        }
        return true;
    }

    /**
     * 是否是从前面铐住的（双手应在身前相交）
     */
    public static boolean isCuffedFromFront(Player player) {
        ItemStack stack = getHandCuffItemStack(player);
        if (!(stack.getItem() instanceof HandCuffsItem)) {
            return false;
        }
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        return tag.getBoolean(TAG_CUFFED_FRONT);
    }

    @Override
    public void inventoryTick(ItemStack itemStack, Level level, Entity entity, int slot, boolean bl) {
        if (itemStack.getItem() instanceof HandCuffsItem) {
            if (entity instanceof Player player) {
                if (hasHandCuff(player)) {
                    if (!player.isSpectator()) {
                        player.addEffect(new MobEffectInstance(
                                MobEffects.MOVEMENT_SLOWDOWN,
                                (int) (20), // 持续时间（tick）
                                3, // 等级（0 = 速度 I）
                                false, // ambient（环境效果，如信标）
                                true, // showParticles（显示粒子）
                                true // showIcon（显示图标）
                        ));
                    }

                    if (!level.isClientSide && player.isShiftKeyDown() && level.getGameTime() % 20 == 0) {
                        int maxDamage = Math.max(1, itemStack.getMaxDamage());
                        int nextDamage = itemStack.getDamageValue() + 1;
                        ExtraSlotComponent.hurtAndBreak(player, itemStack, 1, SLOT_HANDCUFFS);
                        if (nextDamage >= maxDamage) {
                            playBreakFreeSound(level, player);
                        } else {
                            playStruggleSound(level, player, nextDamage / (float) maxDamage);
                        }
                    }
                }
            }
        }
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player user, InteractionHand interactionHand) {

        if (hasHandCuff(user))
            return InteractionResultHolder.pass(user.getItemInHand(interactionHand));
        if (user.getCooldowns().isOnCooldown(this))
            return InteractionResultHolder.pass(user.getItemInHand(interactionHand));
        user.getCooldowns().addCooldown(this, 20);

        return super.use(level, user, interactionHand);
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player user, LivingEntity entity,
            InteractionHand hand) {
        if (hasHandCuff(user))
            return InteractionResult.PASS;
        if (user.getCooldowns().isOnCooldown(this))
            return InteractionResult.PASS;
        user.getCooldowns().addCooldown(this, 20);
        if (user.level().isClientSide)
            return InteractionResult.SUCCESS;
        if (entity instanceof Player target) {
            if (hasHandCuff(target)) {
                user.displayClientMessage(
                        Component.translatable("item.noellesroles.handcuffs.failed", user.getName())
                                .withStyle(ChatFormatting.RED),
                        true);
                return InteractionResult.FAIL;
            }
            ItemStack cuffStack = stack.copy();
            // 判断是否从前面铐住：使用者处于被铐者正面朝向内
            CompoundTag tag = cuffStack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
            if (isInFrontOf(target, user)) {
                tag.putBoolean(TAG_CUFFED_FRONT, true);
            }
            // 记录是谁戴上的：顽童凭此收回自己铐上的玩具手铐
            tag.putUUID(TAG_CUFFER, user.getUUID());
            cuffStack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
            putOnHandCuff(target, cuffStack);
            org.agmas.noellesroles.game.roles.neutral.corruptcop.CorruptionTracker.enforcement(user);
            stack.shrink(1);
            user.displayClientMessage(Component.translatable("item.noellesroles.handcuffs.put", target.getName())
                    .withStyle(ChatFormatting.GOLD), true);
            target.displayClientMessage(
                    Component.translatable("item.noellesroles.handcuffs.recieved", user.getName())
                            .withStyle(ChatFormatting.RED),
                    true);
        } else {
            return InteractionResult.PASS;
        }
        return InteractionResult.SUCCESS;
    }

    /**
     * 判断 subject 是否位于 target 的正面朝向内（水平面点积 > 0）
     */
    private static boolean isInFrontOf(Player target, LivingEntity subject) {
        Vec3 look = target.getViewVector(1.0F);
        Vec3 toSubject = subject.position().subtract(target.position());
        return look.x * toSubject.x + look.z * toSubject.z > 0;
    }
}
