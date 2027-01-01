package org.agmas.noellesroles.content.item;

import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Equipable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.game.roles.neutral.kidnapper.KidnappedCCA;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 测试绳子：
 * <ul>
 *   <li>可穿戴在胸甲栏（{@link EquipmentSlot#CHEST}），不渲染原版护甲贴图，直接展示 3D 三圈捆绑麻绳与坐姿反剪手效果；</li>
 *   <li>穿戴期间会持续绑定在原地（施加 {@link ModEffects#MOVE_BANED}）；</li>
 *   <li>仅创造模式（{@link Player#isCreative()}）可从胸甲栏摘下，生存/冒险等其他模式无法取下或替换。</li>
 * </ul>
 */
public class TestKidnapRopeItem extends Item implements Equipable {

    public TestKidnapRopeItem(Properties properties) {
        super(properties);
    }

    @Override
    public EquipmentSlot getEquipmentSlot() {
        return EquipmentSlot.CHEST;
    }

    @Override
    public Holder<SoundEvent> getEquipSound() {
        return SoundEvents.ARMOR_EQUIP_LEATHER;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        // 非创造模式下已穿戴测试绳子时禁止通过右键替换摘下
        if (!player.isCreative() && isWearing(player)) {
            return InteractionResultHolder.fail(player.getItemInHand(hand));
        }
        return this.swapWithEquipmentSlot(this, level, player, hand);
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slotId, boolean isSelected) {
        if (level.isClientSide || !(entity instanceof ServerPlayer sp)) {
            return;
        }
        if (sp.isSpectator()) {
            return;
        }
        // 仅在穿戴于胸甲栏时生效
        if (sp.getItemBySlot(EquipmentSlot.CHEST) == stack) {
            sp.addEffect(new MobEffectInstance(ModEffects.MOVE_BANED, 10, 0, true, false, false));
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.noellesroles.test_kidnap_rope.tooltip")
                .withStyle(ChatFormatting.GRAY));
    }

    /** 目标实体当前胸甲栏是否穿戴了测试绳子 */
    public static boolean isWearing(@Nullable LivingEntity entity) {
        return entity != null && entity.getItemBySlot(EquipmentSlot.CHEST).is(ModItems.TEST_KIDNAP_ROPE);
    }

    /**
     * 判断玩家当前是否应呈现「被绳子捆住并坐下、双手反剪」的 3D 捆绑状态：
     * <ul>
     *   <li>绑匪绑架人质并将其放下后（{@code isKidnapped && boundIdle}）；</li>
     *   <li>或玩家胸甲栏穿戴了 {@link ModItems#TEST_KIDNAP_ROPE 测试绳子}。</li>
     * </ul>
     */
    public static boolean isBoundVisual(@Nullable Player player) {
        if (player == null) {
            return false;
        }
        if (isWearing(player)) {
            return true;
        }
        KidnappedCCA cca = KidnappedCCA.KEY.maybeGet(player).orElse(null);
        return cca != null && cca.isKidnapped && cca.boundIdle;
    }
}
