package org.agmas.noellesroles.game.roles.innocence.steve;

import io.wifi.starrailexpress.content.item.api.SREItemProperties;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public final class KnockbackStick extends Item implements SREItemProperties.LeftClickHurtable {
    static final int LEVEL = 3;

    public KnockbackStick() {
        super(new Properties().durability(3));
    }

    @Override
    public boolean onServerAttack(ServerPlayer attacker, ServerPlayer target, ItemStack stack) {
        if (attacker == target || !SteveRole.canUse(attacker) || !target.isAlive()
                || !GameUtils.isPlayerAliveAndSurvival(target) || !attacker.hasLineOfSight(target)
                || !attacker.canInteractWithEntity(target, 0)) return false;
        // 模组武器接管左键，不调用原版伤害逻辑，按击退附魔每级 0.5 的强度处理。
        double yaw = Math.toRadians(attacker.getYRot());
        target.knockback(LEVEL * .5, Math.sin(yaw), -Math.cos(yaw));
        target.hurtMarked = true;
        stack.hurtAndBreak(1, attacker, EquipmentSlot.MAINHAND);
        attacker.serverLevel().playSound(null, target.blockPosition(), SoundEvents.PLAYER_ATTACK_KNOCKBACK,
                SoundSource.PLAYERS, 1f, 1f);
        return false;
    }
}
