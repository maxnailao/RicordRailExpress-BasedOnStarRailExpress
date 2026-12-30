package org.agmas.noellesroles.game.roles.innocence.zapi;

import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.Util;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.init.ModEffects;

import java.util.List;

public final class ZapiVideoItem extends Item {
    private static final List<String> VIDEOS = List.of(
            "BV1FPUWzBEwz", "BV1vqWe6EEKQ", "BV1uU486KEMT",
            "BV1pMWz6CEZT", "BV16XCbzrEVr", "BV1Cns667EAG");
    private static final int DURATION = 30 * 20;

    public ZapiVideoItem() {
        super(new Properties().stacksTo(1));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player user, InteractionHand hand) {
        var stack = user.getItemInHand(hand);
        if (!GameUtils.isGameRunning(user) || !GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(user)
                || user.hasEffect(ModEffects.USED_BANED) || user.getCooldowns().isOnCooldown(this)) {
            return InteractionResultHolder.fail(stack);
        }
        if (level.isClientSide) {
            // 仅在本地使用道具时打开固定视频列表，不接受服务器指定的网址。
            String id = VIDEOS.get(user.getRandom().nextInt(VIDEOS.size()));
            Util.getPlatform().openUri("https://www.bilibili.com/video/" + id + "/");
        } else {
            stack.shrink(1);
            user.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, DURATION, 0));
            user.addEffect(new MobEffectInstance(ModEffects.ZAPI_STAMINA, DURATION, 0, false, false, true));
        }
        user.getCooldowns().addCooldown(this, 10);
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.noellesroles.zapi_video.tooltip"));
    }
}
