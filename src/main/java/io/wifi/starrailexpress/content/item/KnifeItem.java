package io.wifi.starrailexpress.content.item;

import org.agmas.noellesroles.game.roles.neutral.chara.CharaItems;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.KillerKnifeDurability;
import io.wifi.starrailexpress.index.TMMSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import org.jetbrains.annotations.NotNull;

public class KnifeItem extends SkinableItem {
    public KnifeItem(Properties settings) {
        super(settings);
    }

    /**
     * (target, killer)
     */
    // public static BiConsumer<ServerPlayer, ServerPlayer> PlayerKilledPlayer;
    public static final ResourceLocation ITEM_ID = SRE.TMMId("knife");

    public boolean canStartKnifeCharge(Level world, Player user, InteractionHand hand, ItemStack stack) {
        return true;
    }

    public void onKnifeChargeStarted(Level world, Player user, InteractionHand hand, ItemStack stack) {
    }

    public boolean onKnifeChargeReleased(ItemStack stack, Level world, Player attacker, int usedTicks) {
        return false;
    }

    public int getMinKnifeChargeTicks(ItemStack stack, LivingEntity user) {
        return 8;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level world, @NotNull Player user, InteractionHand hand) {
        ItemStack itemStack = user.getItemInHand(hand);
        if (!world.isClientSide) {
            boolean durabilityKnife = KillerKnifeDurability.isDurabilityModeEnabled(user.level())
                    && KillerKnifeDurability.isMarkedKnife(itemStack);
            if (durabilityKnife && KillerKnifeDurability.isDepleted(itemStack)) {
                user.displayClientMessage(
                        Component.translatable("message.sre.knife.depleted").withStyle(ChatFormatting.DARK_RED), true);
                return InteractionResultHolder.fail(itemStack);
            }
        } else {
            if (itemStack.getMaxDamage() > 0 && itemStack.getDamageValue() >= itemStack.getMaxDamage()) {
                return InteractionResultHolder.fail(itemStack);
            }
        }
        if (!itemStack.is(CharaItems.KNIFE)) prepare(user, itemStack);
        if (!canStartKnifeCharge(world, user, hand, itemStack)) return InteractionResultHolder.fail(itemStack);
        user.startUsingItem(hand);
        onKnifeChargeStarted(world, user, hand, itemStack);
        return InteractionResultHolder.consume(itemStack);
    }

    private void prepare(Player user, ItemStack itemStack) {
        // 特别皮肤专属切刀音效：仅对持刀者播放，其他玩家听到正常切刀音效
        boolean hasKunaiSkin = io.wifi.starrailexpress.util.SushuiKunaiSkinHandler
                .hasKunaiSkinEquipped(user, itemStack);
        boolean hasAnxingSkin = io.wifi.starrailexpress.util.AnxingSkinHandler
                .hasAnxingSkinEquipped(user, itemStack);
        boolean hasEmozhidaoSkin = io.wifi.starrailexpress.util.EmozhidaoSkinHandler
                .hasEmozhidaoSkinEquipped(user, itemStack);
        if (hasKunaiSkin || hasAnxingSkin || hasEmozhidaoSkin) {
            if (user instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
                // 服务端：专属音效仅发给持刀者，正常切刀声排除持刀者
                if (hasKunaiSkin) {
                    io.wifi.starrailexpress.util.SushuiKunaiSkinHandler.playSwitchSound(
                            serverPlayer, user.getX(), user.getY(), user.getZ());
                } else if (hasAnxingSkin) {
                    io.wifi.starrailexpress.util.AnxingSkinHandler.playSwitchSound(
                            serverPlayer, user.getX(), user.getY(), user.getZ());
                } else {
                    // 恶魔之刃拔刀音效（独立事件）：仅持刀者本人听见
                    serverPlayer.connection.send(new net.minecraft.network.protocol.game.ClientboundSoundPacket(
                            net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.wrapAsHolder(
                                    TMMSounds.ITEM_KNIFE_EMOZHIDAO_DRAW),
                            net.minecraft.sounds.SoundSource.PLAYERS,
                            user.getX(), user.getY(), user.getZ(), 1.0f, 1.0f, serverPlayer.getRandom().nextLong()));
                }
                user.level().playSound(serverPlayer, user.blockPosition(), TMMSounds.ITEM_KNIFE_PREPARE,
                        net.minecraft.sounds.SoundSource.PLAYERS, 1.0f, 1.0f);
            }
            // 客户端：跳过本地普通音效，等待服务端专属音效包，避免双重播放
        } else {
            user.playSound(TMMSounds.ITEM_KNIFE_PREPARE, 1.0f, 1.0f);
        }
    }

    @Override
    public void releaseUsing(ItemStack stack, Level world, LivingEntity user, int remainingUseTicks) {
        if (user.isSpectator()) {
            return;
        }
        if (!(user instanceof Player attacker)) return;
        int usedTicks = getUseDuration(stack, user) - remainingUseTicks;
        if (onKnifeChargeReleased(stack, world, attacker, usedTicks)) return;
        if (world.isClientSide && releaseHandler != null) {
            int minimum = getMinKnifeChargeTicks(stack, user);
            releaseHandler.release(attacker, stack, stack.is(CharaItems.KNIFE) ? usedTicks >= minimum : usedTicks > minimum);
        }
    }

    public interface ReleaseHandler {
        void release(Player player, ItemStack stack, boolean charged);
    }

    public static ReleaseHandler releaseHandler;
    public static final String XINGGUANG = "knife_xingguang";
    public static final String CLAW = "knife_xinghongzhizhua";
    public static final String BLOODLETTER = "knife_bloodletter";
    public static final String LIZHUANG = "knife_lizhuangdao";

    public static HitResult getKnifeTarget(Player user) {
        return getKnifeTarget(user, CharaItems.knifeReach(user));
    }

    public static HitResult getKnifeTarget(Player user, float reach) {
        return ProjectileUtil.getHitResultOnViewVector(user,
                entity ->{
            if (user.getMainHandItem().is(CharaItems.KNIFE)
                    && entity instanceof io.wifi.starrailexpress.traindummy.TrainDummyEntity dummy) return dummy.canReceiveHits();
            // 允许选中玩家
            if (entity instanceof Player player) {
                return GameUtils.isPlayerAliveAndSurvival(player);
            }
            // 允许选中傀儡师本体实体
            if (entity instanceof org.agmas.noellesroles.content.entity.PuppeteerBodyEntity) {
                return true;
            }
            // 允许选中鬼魅幻影实体
            if (entity instanceof org.agmas.noellesroles.content.entity.GhostPhantomEntity) {
                return true;
            }
            // 允许选中布谷鸟的蛋（交互实体）：举刀蓄力后松开即可刀碎
            if (org.agmas.noellesroles.game.roles.neutral.cuckoo.CuckooEggHandler.isEggInteraction(entity)) {
                return true;
            }
            // 允许选中密客的无人机与雪原猎手无线电雷达：所有刀/苦无均可摧毁
            if (entity instanceof org.agmas.noellesroles.game.roles.neutral.cipher.CipherDroneEntity
                    || entity instanceof org.agmas.noellesroles.game.roles.killer.snow_hunter.RadioRadarEntity) {
                return true;
            }
            return false;
                }, reach);
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        String skin = stack.get(io.wifi.starrailexpress.index.SREDataComponentTypes.SKIN);
        if (XINGGUANG.equals(skin) || CLAW.equals(skin) || LIZHUANG.equals(skin)) return UseAnim.NONE;
        return UseAnim.SPEAR;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity user) {
        return 110;
    }

    @Override
    public String getItemSkinType() {
        return "knife";
    }
}
