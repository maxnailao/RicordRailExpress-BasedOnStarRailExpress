package org.agmas.noellesroles.game.roles.innocence.lvguifen;

import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.api.data.RoleDataContext;
import io.wifi.starrailexpress.api.impl.SimpleRoleData;
import io.wifi.starrailexpress.cca.SREArmorPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.economy.MoneyFlow;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public final class GiantRoleData extends SimpleRoleData {
    private static final int COST = 150, DURATION = 600;
    private static final AttributeModifier SIZE = new AttributeModifier(Noellesroles.id("giant_size"),
            2, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    // 三倍站姿的视点高于普通玩家头顶约三格，补足拳头距离。
    private static final AttributeModifier REACH = new AttributeModifier(Noellesroles.id("giant_reach"),
            3, AttributeModifier.Operation.ADD_VALUE);

    private long expiry;
    private Vec3 previous;
    private final Set<UUID> touching = new HashSet<>();

    public GiantRoleData(RoleDataContext context) {
        super(context);
    }

    public static int remaining(Player player) {
        var data = RoleData.getNullable(GiantRoleData.class, player);
        return data == null ? 0 : (int) Math.max(0, data.expiry - player.level().getGameTime());
    }

    private static boolean alive(ServerPlayer player) {
        return player.isAlive() && GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player);
    }

    public boolean activate() {
        if (!(player instanceof ServerPlayer sp) || expiry != 0 || !alive(sp)) return false;
        var game = SREGameWorldComponent.getInstance(sp);
        if (!game.isRunning() || !game.isRole(sp, ModRoles.LVGUIFEN) || !game.isSkillAvailable
                || sp.hasEffect(ModEffects.SKILL_BANED) || sp.hasEffect(ModEffects.SAFE_TIME)) return false;
        var shop = SREPlayerShopComponent.KEY.get(sp);
        if (shop.balance < COST) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.insufficient_funds_money", COST), true);
            return false;
        }
        var size = sp.getAttribute(Attributes.SCALE);
        var reach = sp.getAttribute(Attributes.ENTITY_INTERACTION_RANGE);
        if (size == null || reach == null) return false;
        AABB box = sp.getDimensions(Pose.STANDING).scale(3f).makeBoundingBox(sp.position());
        if (sp.isPassenger() || !sp.level().getWorldBorder().isWithinBounds(box)
                || !sp.level().noCollision(sp, box)) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.lvguifen.space"), true);
            return false;
        }
        shop.spendCoins(COST, MoneyFlow.ExpenseType.SKILL);
        size.addTransientModifier(SIZE);
        reach.addTransientModifier(REACH);
        expiry = sp.level().getGameTime() + DURATION;
        previous = sp.position();
        SREArmorPlayerComponent.KEY.get(sp).addTimedArmor(1, DURATION);
        sp.serverLevel().playSound(null, sp.blockPosition(), SoundEvents.IRON_GOLEM_REPAIR,
                SoundSource.PLAYERS, 1f, .6f);
        sync();
        return true;
    }

    @Override
    public void serverTick() {
        if (expiry == 0 || !(player instanceof ServerPlayer sp)) return;
        if (sp.level().getGameTime() >= expiry || !alive(sp)
                || !SREGameWorldComponent.getInstance(sp).isRole(sp, ModRoles.LVGUIFEN)) {
            clear();
            sync();
            return;
        }
        Vec3 from = previous, to = sp.position();
        previous = to;
        if (from == null) return;
        Vec3 delta = to.subtract(from);
        if (delta.lengthSqr() > 16) {
            touching.clear();
            return;
        }
        AABB body = sp.getBoundingBox().inflate(.08);
        touching.removeIf(id -> !(sp.serverLevel().getPlayerByUUID(id) instanceof ServerPlayer other)
                || !body.intersects(other.getBoundingBox()));
        if (delta.horizontalDistanceSqr() < 1.0e-6) return;
        // 检测两次位置间扫过的身体范围，同一次接触只击飞一次。
        var sweep = body.expandTowards(delta.scale(-1));
        for (var other : sp.serverLevel().getEntitiesOfClass(ServerPlayer.class, sweep)) {
            if (sp == other || !alive(other) || !sp.hasLineOfSight(other)) continue;
            var hit = other.getBoundingBox().inflate(body.getXsize() / 2, body.getYsize() / 2, body.getZsize() / 2);
            var center = body.getCenter();
            if (!hit.contains(center) && hit.clip(center.subtract(delta), center).isEmpty()) continue;
            if (touching.add(other.getUUID())) launch(sp, other, 1.75, .85);
        }
    }

    public static void punch(ServerPlayer sp, ServerPlayer target) {
        double reach = sp.entityInteractionRange();
        if (sp == target || !alive(sp) || !alive(target) || sp.level() != target.level()
                || sp.hasEffect(ModEffects.USED_BANED) || !sp.hasLineOfSight(target)
                || target.getBoundingBox().distanceToSqr(sp.getEyePosition()) > reach * reach) return;
        launch(sp, target, 2.65, .68);
    }

    private static void launch(ServerPlayer sp, ServerPlayer target, double strength, double up) {
        Vec3 away = target.position().subtract(sp.position()).multiply(1, 0, 1);
        if (away.lengthSqr() < .0001) away = Vec3.directionFromRotation(0, sp.getYRot());
        target.setDeltaMovement(away.normalize().scale(strength).add(0, up, 0));
        target.hurtMarked = true;
        sp.serverLevel().sendParticles(ParticleTypes.POOF, target.getX(), target.getY() + .9, target.getZ(),
                8, .25, .25, .25, .05);
        sp.serverLevel().playSound(null, target.blockPosition(), SoundEvents.IRON_GOLEM_ATTACK,
                SoundSource.PLAYERS, .8f, .8f);
    }

    @Override
    public void clear() {
        if (expiry == 0 || !(player instanceof ServerPlayer sp)) return;
        var size = sp.getAttribute(Attributes.SCALE);
        var reach = sp.getAttribute(Attributes.ENTITY_INTERACTION_RANGE);
        if (size != null) size.removeModifier(SIZE.id());
        if (reach != null) reach.removeModifier(REACH.id());
        // 只回收本次到期时间下的一层，不消耗其他来源的永久盾。
        var armor = SREArmorPlayerComponent.KEY.get(sp);
        if (armor.timedArmor.containsKey(expiry)) {
            armor.timedArmor.computeIfPresent(expiry, (tick, count) -> count > 1 ? count - 1 : null);
            armor.sync();
        }
        expiry = 0;
        previous = null;
        touching.clear();
    }

    @Override
    public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider lookup) {
        tag.putLong("giantExpiry", expiry);
    }

    @Override
    public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider lookup) {
        expiry = tag.getLong("giantExpiry");
        // 回溯可能复用旧实例。下一刻从恢复后的位置重新记录移动，避免把回溯当成冲撞。
        previous = null;
        touching.clear();
    }
}
