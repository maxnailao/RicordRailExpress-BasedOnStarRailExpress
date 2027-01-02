package org.agmas.noellesroles.game.roles.neutral.wanghun;

import io.wifi.starrailexpress.api.ChargeableItem;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.item.KnifeItem;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import org.agmas.noellesroles.init.ModEffects;

/**
 * 已确认的嗜血镰刃表现物品。复用右键蓄力和原有蓄力条，不增加按键。
 * 正式局内必须由亡魂 RoleData 授权；职业尚未接入时仅允许局外创造模式检查资源。
 */
public final class BloodScytheItem extends KnifeItem implements ChargeableItem {
    public static final int CHARGE_TICKS = WanghunRules.SCYTHE_CHARGE;
    public static final int ATTACK_COOLDOWN_TICKS = WanghunRules.SCYTHE_COOLDOWN;
    public static final int RETURN_TICKS = WanghunRules.SCYTHE_RETURN;
    public static final float BASE_REACH = WanghunRules.SCYTHE_BASE_REACH;

    public BloodScytheItem() {
        super(new Properties().stacksTo(1).fireResistant());
    }

    public static boolean isScythe(ItemStack stack) { return stack.getItem() instanceof BloodScytheItem; }

    private static BloodScytheBearer bearer(Player player) {
        return RoleData.getNullable(player) instanceof BloodScytheBearer data ? data : null;
    }

    private static boolean preview(Player player) {
        return player.isCreative() && !SREGameWorldComponent.KEY.get(player.level()).isRunning();
    }

    private static boolean permitted(Player player) {
        var data = bearer(player);
        return player.isAlive() && !player.isSpectator() && !player.hasEffect(ModEffects.USED_BANED)
                && ((data != null && data.canWieldBloodScythe()) || preview(player));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level world, Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        if (hand != InteractionHand.MAIN_HAND || !permitted(player) || player.getCooldowns().isOnCooldown(this))
            return InteractionResultHolder.fail(stack);
        player.startUsingItem(hand);
        if (player instanceof ServerPlayer server) BloodScytheAssets.animate(server, BloodScytheAssets.Action.CHARGE, 0);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public boolean onKnifeChargeReleased(ItemStack stack, Level world, Player player, int usedTicks) {
        if (!(player instanceof ServerPlayer server)) return true;
        if (!permitted(player) || !player.getMainHandItem().is(this)) {
            BloodScytheAssets.animate(server, BloodScytheAssets.Action.CLEAR, 0);
            return true;
        }
        // 松开不足十三刻仅回转。命中分支、三秒攻击冷却均由服务端确认。
        boolean hit = false;
        if (usedTicks >= CHARGE_TICKS && !player.getCooldowns().isOnCooldown(this)) {
            var data = bearer(player);
            float reach = BASE_REACH + (data == null ? 0 : Math.clamp(data.bloodScytheReachBonus(), 0, 1));
            var target = preview(player)
                    ? net.minecraft.world.entity.projectile.ProjectileUtil.getHitResultOnViewVector(player,
                            entity -> entity instanceof LivingEntity && entity != player && entity.isAlive(), reach)
                    : KnifeItem.getKnifeTarget(player, reach);
            if (target instanceof EntityHitResult result && result.getEntity() instanceof ServerPlayer victim
                    && GameUtils.isPlayerAliveAndSurvival(victim) && player.hasLineOfSight(victim)) {
                hit = data != null ? data.onBloodScytheHit(server, victim) : preview(player);
            } else if (preview(player) && target instanceof EntityHitResult) {
                // 局外创造模式只演示命中动作，不造成死亡或普通伤害。
                hit = true;
            }
            if (hit) player.getCooldowns().addCooldown(this, ATTACK_COOLDOWN_TICKS);
        }
        BloodScytheAssets.animate(server, hit ? BloodScytheAssets.Action.HIT : BloodScytheAssets.Action.RETURN, usedTicks);
        return true;
    }

    @Override public int getMinKnifeChargeTicks(ItemStack stack, LivingEntity user) { return CHARGE_TICKS; }
    @Override public int getMaxChargeTime(ItemStack stack, Player player) { return CHARGE_TICKS; }
    @Override public int getUseDuration(ItemStack stack, LivingEntity user) { return 72000; }
    @Override public UseAnim getUseAnimation(ItemStack stack) { return UseAnim.NONE; }
    @Override public boolean canFitInsideContainerItems() { return false; }
    @Override public void inventoryTick(ItemStack stack, Level level, net.minecraft.world.entity.Entity entity, int slot, boolean selected) {
        super.inventoryTick(stack, level, entity, slot, selected);
        if (level.isClientSide || !(entity instanceof Player holder)) return;
        var custom = stack.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        if (custom == null || !custom.copyTag().hasUUID("wanghunOwner")) return;
        var data = WanghunRole.data(holder);
        if (!custom.copyTag().getUUID("wanghunOwner").equals(holder.getUUID()) || data == null
                || data.phase != WanghunRules.Phase.TRIAL || !data.shieldBroken) stack.setCount(0);
    }
    @Override public String getItemSkinType() { return "wanghun_blood_scythe"; }
    @Override public float getChargePercentage(ItemStack stack, Player player, int ticks) {
        return Math.clamp((float) ticks / CHARGE_TICKS, 0, 1);
    }
}
