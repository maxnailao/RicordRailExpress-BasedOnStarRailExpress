package org.agmas.noellesroles.game.roles.innocence.gangtiedan;

import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.api.data.RoleDataContext;
import io.wifi.starrailexpress.api.impl.SimpleRoleData;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.event.OnKillPlayerTriggered;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundRemoveMobEffectPacket;
import net.minecraft.network.protocol.game.ClientboundUpdateMobEffectPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.economy.MoneyFlow;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;

public final class ArmorRoleData extends SimpleRoleData {
    public static final int CHARGE = 80;
    private static final int COST = 200, DURATION = 600, STUN = 120, RANGE = 16;
    private boolean armored;
    private int charge;
    private long lastInput = -1;

    public ArmorRoleData(RoleDataContext context) {
        super(context);
    }

    public static void registerEvents() {
        // 原版伤害与本模组直接判杀分别处理，不拦截伤害或死亡。
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((victim, source, amount) -> {
            if (victim instanceof ServerPlayer sp && amount > 0 && source.getEntity() != sp
                    && (source.getEntity() != null || source.getDirectEntity() != null)) breakArmor(sp);
            return true;
        });
        OnKillPlayerTriggered.EVENT.register((victim, body, attacker, reason, force) -> {
            if (victim instanceof ServerPlayer sp && attacker != null && attacker != sp) breakArmor(sp);
        });
        EntityTrackingEvents.START_TRACKING.register((entity, viewer) -> {
            if (entity instanceof ServerPlayer sp) {
                var armor = sp.getEffect(ModEffects.POWER_ARMOR);
                if (armor != null) viewer.connection.send(new ClientboundUpdateMobEffectPacket(sp.getId(), armor, false));
            }
        });
    }

    private static void breakArmor(ServerPlayer sp) {
        if (!sp.hasEffect(ModEffects.POWER_ARMOR)) return;
        var data = RoleData.getNullable(ArmorRoleData.class, sp);
        if (data != null) data.clear();
        sp.displayClientMessage(Component.translatable("message.noellesroles.gangtiedan.broken"), true);
    }

    private static boolean eligible(ServerPlayer sp) {
        var game = SREGameWorldComponent.getInstance(sp);
        return game.isRunning() && game.isRole(sp, ModRoles.GANGTIEDAN)
                && sp.isAlive() && GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(sp);
    }

    private static boolean usable(ServerPlayer sp) {
        return SREGameWorldComponent.getInstance(sp).isSkillAvailable && !sp.hasEffect(ModEffects.SKILL_BANED)
                && !sp.hasEffect(ModEffects.SAFE_TIME);
    }

    public boolean activate() {
        if (!(player instanceof ServerPlayer sp) || armored || !eligible(sp) || !usable(sp)
                || sp.hasEffect(ModEffects.POWER_ARMOR)) return false;
        var shop = SREPlayerShopComponent.KEY.get(sp);
        if (shop.balance < COST) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.insufficient_funds_money", COST), true);
            return false;
        }
        var armor = new MobEffectInstance(ModEffects.POWER_ARMOR, DURATION, 0, false, false, false);
        if (!sp.addEffect(armor)) return false;
        shop.spendCoins(COST, MoneyFlow.ExpenseType.SKILL);
        armored = true;
        var packet = new ClientboundUpdateMobEffectPacket(sp.getId(), armor, false);
        PlayerLookup.tracking(sp).forEach(viewer -> viewer.connection.send(packet));
        sp.serverLevel().playSound(null, sp.blockPosition(), SoundEvents.ARMOR_EQUIP_IRON.value(),
                SoundSource.PLAYERS, 1, .85f);
        return true;
    }

    public static void input(ServerPlayer sp, boolean held) {
        var data = RoleData.getNullable(ArmorRoleData.class, sp);
        if (data == null || !data.armored) return;
        if (!held || !sp.getMainHandItem().isEmpty() || !usable(sp)) data.cancelCharge();
        else data.lastInput = sp.level().getGameTime();
    }

    private void cancelCharge() {
        lastInput = -1;
        charge = 0;
    }

    @Override
    public void serverTick() {
        if (!armored || !(player instanceof ServerPlayer sp)) return;
        if (!eligible(sp) || !sp.hasEffect(ModEffects.POWER_ARMOR)) {
            clear();
            return;
        }
        if (lastInput < 0) return;
        if (sp.level().getGameTime() - lastInput > 10 || !sp.getMainHandItem().isEmpty()
                || sp.isUsingItem() || !usable(sp) || sp.hasEffect(ModEffects.USED_BANED)) {
            cancelCharge();
            return;
        }
        if (++charge == CHARGE) {
            fire(sp);
            charge = 0;
        } else if (charge % 4 == 0) {
            Vec3 hand = sp.getEyePosition().add(sp.getLookAngle().scale(.65)).add(0, -.26, 0);
            sp.serverLevel().sendParticles(ParticleTypes.ELECTRIC_SPARK, hand.x, hand.y, hand.z,
                    1 + charge / 20, .07, .07, .07, .015);
        }
    }

    /** 以方块碰撞截断光束，逐一检测沿途玩家。 */
    private static void fire(ServerPlayer sp) {
        var level = sp.serverLevel();
        Vec3 start = sp.getEyePosition(), aim = sp.getLookAngle();
        Vec3 end = level.clip(new ClipContext(start, start.add(aim.scale(RANGE)), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, sp)).getLocation();
        Vec3 push = new Vec3(aim.x, 0, aim.z).normalize().scale(2.25).add(0, .52, 0);
        for (var target : level.getEntitiesOfClass(ServerPlayer.class, new AABB(start, end).inflate(.45))) {
            if (target == sp || !target.isAlive() || !GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(target)
                    || !sp.hasLineOfSight(target)) continue;
            var box = target.getBoundingBox().inflate(.4);
            if (!box.contains(start) && box.clip(start, end).isEmpty()) continue;
            target.setDeltaMovement(push);
            target.hurtMarked = true;
            target.addEffect(new MobEffectInstance(MobEffects.DARKNESS, STUN));
            target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, STUN));
            target.addEffect(new MobEffectInstance(MobEffects.CONFUSION, STUN));
        }
        level.playSound(null, sp.blockPosition(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, .7f, 1.6f);
        for (double length = .5; length < start.distanceTo(end); length += .5) {
            Vec3 pos = start.add(aim.scale(length));
            level.sendParticles(ParticleTypes.END_ROD, pos.x, pos.y, pos.z, 2, .055, .055, .055, .01);
        }
        level.sendParticles(ParticleTypes.FLASH, end.x, end.y, end.z, 1, 0, 0, 0, 0);
    }

    @Override
    public void clear() {
        cancelCharge();
        if (!armored || !(player instanceof ServerPlayer sp)) return;
        armored = false;
        sp.removeEffect(ModEffects.POWER_ARMOR);
        var packet = new ClientboundRemoveMobEffectPacket(sp.getId(), ModEffects.POWER_ARMOR);
        PlayerLookup.tracking(sp).forEach(viewer -> viewer.connection.send(packet));
    }

    @Override public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider lookup) {
        // 战甲由效果同步，蓄力条在客户端模拟。
    }

    @Override public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider lookup) {

    }
}
