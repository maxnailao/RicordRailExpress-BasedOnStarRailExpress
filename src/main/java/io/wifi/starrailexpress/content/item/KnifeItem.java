package io.wifi.starrailexpress.content.item;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.compat.CrosshairaddonsCompat;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.KillerKnifeDurability;
import io.wifi.starrailexpress.index.TMMSounds;
import io.wifi.starrailexpress.network.original.KnifeStabPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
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
        if (!canStartKnifeCharge(world, user, hand, itemStack)) {
            return InteractionResultHolder.fail(itemStack);
        }
        user.startUsingItem(hand);
        onKnifeChargeStarted(world, user, hand, itemStack);
        return InteractionResultHolder.consume(itemStack);
    }

    @Override
    public void releaseUsing(ItemStack stack, Level world, LivingEntity user, int remainingUseTicks) {
        if (user.isSpectator()) {
            return;
        }
        // 猩红之爪蓄力演出：命中→快速播放"出击"剧本；未命中/蓄力不足→补转一圈回持刀位。
        // 仅客户端，且 clawSkin 判定含 isClientSide，服务端零引用客户端类。
        boolean clawSkin = world.isClientSide
                && io.wifi.starrailexpress.client.XingguangPoseManager.XINGHONG_CLAW_SKIN_ID
                        .equals(stack.get(io.wifi.starrailexpress.index.SREDataComponentTypes.SKIN));
        // 礼装·碧玺：命中走重击（前戳→剜转→拔出），未命中用第二段轻击的收刀
        boolean lizhuangSkin = world.isClientSide
                && io.wifi.starrailexpress.client.LizhuangDaoManager.LIZHUANG_SKIN_ID
                        .equals(stack.get(io.wifi.starrailexpress.index.SREDataComponentTypes.SKIN));
        // 蓄力不足也会释放：先按"空放"通知姿态机回持刀，够蓄力时下面会用真实命中结果覆盖
        if (world.isClientSide && user instanceof Player) {
            io.wifi.starrailexpress.client.XingguangPoseManager.onKnifeReleased(false);
        }
        if (user instanceof Player attackerCheck) {
            int usedTicks = this.getUseDuration(stack, user) - remainingUseTicks;
            if (onKnifeChargeReleased(stack, world, attackerCheck, usedTicks)) {
                return;
            }
        }
        int chargeTicks = getMinKnifeChargeTicks(stack, user);
        if (remainingUseTicks >= this.getUseDuration(stack, user) - chargeTicks || !(user instanceof Player attacker)
                || !world.isClientSide) {
            if (clawSkin) {
                io.wifi.starrailexpress.client.ClawFlipManager.notifyChargeReleased(false);
            }
            if (lizhuangSkin) {
                io.wifi.starrailexpress.client.LizhuangDaoManager.notifyChargeReleased(false);
            }
            return;
        }
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(world);
        final var role = game.getRole(attacker);
        if (role != null) {
            if (!role.onUseKnife(attacker)) {
                if (clawSkin) {
                    io.wifi.starrailexpress.client.ClawFlipManager.notifyChargeReleased(false);
                }
                if (lizhuangSkin) {
                    io.wifi.starrailexpress.client.LizhuangDaoManager.notifyChargeReleased(false);
                }
                return;
            }
        }
        HitResult collision = getKnifeTarget(attacker);
        if (collision instanceof EntityHitResult entityHitResult) {
            Entity target = entityHitResult.getEntity();
            if (SRE.REPLAY_MANAGER != null) {
                SRE.REPLAY_MANAGER.recordItemUse(user.getUUID(), BuiltInRegistries.ITEM.getKey(this));
            }
            io.wifi.starrailexpress.client.XingguangPoseManager.onKnifeReleased(true);
            if (clawSkin) {
                io.wifi.starrailexpress.client.ClawFlipManager.notifyChargeReleased(true);
            } else {
                io.wifi.starrailexpress.client.ClawFlipManager.notifyChargeReleased(false);
            }
            if (lizhuangSkin) {
                io.wifi.starrailexpress.client.LizhuangDaoManager.notifyChargeReleased(true);
            }
            ClientPlayNetworking.send(new KnifeStabPayload(target.getId()));
            CrosshairaddonsCompat.onAttack(target);
        } else {
            io.wifi.starrailexpress.client.XingguangPoseManager.onKnifeReleased(false);
            if (clawSkin) {
                io.wifi.starrailexpress.client.ClawFlipManager.notifyChargeReleased(false);
            }
            if (lizhuangSkin) {
                io.wifi.starrailexpress.client.LizhuangDaoManager.notifyChargeReleased(false);
            }
        }
    }

    public static HitResult getKnifeTarget(Player user) {
        return ProjectileUtil.getHitResultOnViewVector(user,
                entity ->{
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
            // 允许选中密客的无人机：所有刀/苦无均可击落
            if (entity instanceof org.agmas.noellesroles.game.roles.neutral.cipher.CipherDroneEntity) {
                return true;
            }
            return false;
                }, 4f);
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        // 星光皮肤：取消原版 SPEAR 蓄力变换。该变换会在第一人称姿态变换之后
        // 再叠加"投矛"位移+旋转，导致 XingguangPoseManager 的蓄力姿态被顶出屏幕。
        // 蓄力演出已由 XingguangPoseManager（第一人称）与 XingguangChargeThirdPersonMixin
        // （第三人称）全权接管。其他皮肤保持原版投矛动画不变。
        // SKIN_ID 是编译期常量，内联后不产生对客户端类的运行时引用，服务端安全。
        String skin = stack.get(io.wifi.starrailexpress.index.SREDataComponentTypes.SKIN);
        if (io.wifi.starrailexpress.client.XingguangClientEffects.SKIN_ID.equals(skin)) {
            return UseAnim.NONE;
        }
        // 猩红之爪：同理取消原版 SPEAR 举刀变换——否则蓄力(isUsingItem)期间
        // 刀会被顶到原版举刀位，蓄力转刀/奔跑持刀姿态全部错位。
        // 爪子蓄力演出由 ClawFlipManager 转刀通道全权接管。
        if (io.wifi.starrailexpress.client.XingguangPoseManager.XINGHONG_CLAW_SKIN_ID.equals(skin)) {
            return UseAnim.NONE;
        }
        // 礼装·碧玺：举刀/重击由 LizhuangDaoManager 接管，取消原版 SPEAR 举刀
        if (io.wifi.starrailexpress.client.LizhuangDaoManager.LIZHUANG_SKIN_ID.equals(skin)) {
            return UseAnim.NONE;
        }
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