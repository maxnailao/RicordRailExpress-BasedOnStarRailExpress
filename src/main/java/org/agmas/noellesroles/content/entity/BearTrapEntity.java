package org.agmas.noellesroles.content.entity;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.util.ParticleFx;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.agmas.noellesroles.init.ModEffects;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.Optional;
import java.util.UUID;

/**
 * 盗猎者道具「捕兽夹」的落地实体。
 *
 * <p>放置后对全部玩家可见；第一个踩上来的非杀手阵营玩家会被夹住：
 * 无法移动、转向速度大幅下降、全部物品进入 5 秒冷却；
 * 被困者持续按住潜行键约 2 秒可提前挣脱，否则会在 15 秒后自动松开。
 * 捕兽夹是一次性的，松开后直接消失。
 *
 * <p>动画：{@code idle(open_hold)} 张开待触发，触发后播放 {@code close} 并停在合拢帧。
 */
public class BearTrapEntity extends Entity implements GeoEntity {

    private static final EntityDataAccessor<Optional<UUID>> OWNER_UUID = SynchedEntityData.defineId(
            BearTrapEntity.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<Optional<UUID>> VICTIM_UUID = SynchedEntityData.defineId(
            BearTrapEntity.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<Boolean> TRIGGERED = SynchedEntityData.defineId(
            BearTrapEntity.class, EntityDataSerializers.BOOLEAN);

    /** 触发半径（格，水平）。 */
    public static final double TRIGGER_RADIUS = 1.1;
    /** 夹住期间所有物品的强制冷却（5 秒）。 */
    public static final int ITEM_COOLDOWN_TICKS = 5 * 20;
    /** 持续潜行挣脱所需 tick（2 秒）。 */
    public static final int SNEAK_ESCAPE_TICKS = 2 * 20;
    /** 未挣脱时的最长困住时间（15 秒），避免永久困住。 */
    public static final int MAX_TRAPPED_TICKS = 15 * 20;

    private static final RawAnimation OPEN_ANIM = RawAnimation.begin()
            .thenLoop("animation.bear_trap.open_hold");
    private static final RawAnimation CLOSE_ANIM = RawAnimation.begin()
            .thenPlayAndHold("animation.bear_trap.close");

    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

    private Player ownerCache;

    /** 剩余潜行挣脱进度（tick）。 */
    private int sneakTicks;
    /** 已被夹住的 tick 数。 */
    private int trappedTicks;
    /** 找不到被困者的连续 tick 数（掉线/跨维度时用于兜底清理）。 */
    private int victimLostTicks;

    public BearTrapEntity(EntityType<?> type, Level level) {
        super(type, level);
        this.setNoGravity(true);
        this.noPhysics = true;
    }

    // ==================== GeckoLib ====================

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "state", 0,
                state -> state.setAndContinue(this.isTriggered() ? CLOSE_ANIM : OPEN_ANIM)));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.geoCache;
    }

    // ==================== 同步数据 ====================

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(OWNER_UUID, Optional.empty());
        builder.define(VICTIM_UUID, Optional.empty());
        builder.define(TRIGGERED, false);
    }

    public void setOwner(Player owner) {
        if (owner != null) {
            this.entityData.set(OWNER_UUID, Optional.of(owner.getUUID()));
            this.ownerCache = owner;
        }
    }

    public Optional<UUID> getOwnerUuid() {
        return this.entityData.get(OWNER_UUID);
    }

    public Player getOwner() {
        if (this.ownerCache != null && this.ownerCache.isAlive()) {
            return this.ownerCache;
        }
        Optional<UUID> ownerUuid = getOwnerUuid();
        if (ownerUuid.isPresent()) {
            this.ownerCache = level().getPlayerByUUID(ownerUuid.get());
            return this.ownerCache;
        }
        return null;
    }

    public boolean isTriggered() {
        return this.entityData.get(TRIGGERED);
    }

    private void setTriggered(boolean triggered) {
        this.entityData.set(TRIGGERED, triggered);
    }

    public Optional<UUID> getVictimUuid() {
        return this.entityData.get(VICTIM_UUID);
    }

    private void setVictim(UUID victim) {
        this.entityData.set(VICTIM_UUID, Optional.ofNullable(victim));
    }

    // ==================== Tick ====================

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide()) {
            return;
        }
        if (!(level() instanceof ServerLevel serverLevel)) {
            return;
        }
        if (!SREGameWorldComponent.KEY.get(serverLevel).isRunning()) {
            return;
        }
        if (isTriggered()) {
            tickTrapped(serverLevel);
        } else {
            tickIdle(serverLevel);
        }
    }

    private void tickIdle(ServerLevel serverLevel) {
        AABB detection = new AABB(
                getX() - TRIGGER_RADIUS, getY() - 0.6, getZ() - TRIGGER_RADIUS,
                getX() + TRIGGER_RADIUS, getY() + 1.2, getZ() + TRIGGER_RADIUS);
        for (Player player : serverLevel.getEntitiesOfClass(Player.class, detection, this::canTrigger)) {
            trigger(serverLevel, player);
            return;
        }
    }

    private boolean canTrigger(Player player) {
        Optional<UUID> ownerUuid = getOwnerUuid();
        if (ownerUuid.isPresent() && player.getUUID().equals(ownerUuid.get())) {
            return false;
        }
        if (!(player instanceof ServerPlayer)) {
            return false;
        }
        if (!GameUtils.isPlayerAliveAndSurvival(player) || player.isSpectator()) {
            return false;
        }
        if (player.isCreative()) {
            return false;
        }
        // 不对杀手阵营生效，避免夹到队友
        if (SREGameWorldComponent.KEY.get(level()).isKillerTeam(player)) {
            return false;
        }
        double dx = player.getX() - getX();
        double dz = player.getZ() - getZ();
        if (dx * dx + dz * dz > TRIGGER_RADIUS * TRIGGER_RADIUS) {
            return false;
        }
        return Math.abs(player.getY() - getY()) <= 1.2;
    }

    private void trigger(ServerLevel serverLevel, Player target) {
        setTriggered(true);
        setVictim(target.getUUID());
        this.sneakTicks = 0;
        this.trappedTicks = 0;

        if (target instanceof ServerPlayer victim) {
            applyTrappedEffects(victim);
            applyItemCooldowns(victim, ITEM_COOLDOWN_TICKS);
            victim.displayClientMessage(
                    Component.translatable("message.noellesroles.poacher.bear_trap_triggered_victim")
                            .withStyle(ChatFormatting.RED, ChatFormatting.BOLD),
                    true);
        }

        if (getOwner() instanceof ServerPlayer owner) {
            owner.displayClientMessage(
                    Component.translatable("message.noellesroles.poacher.bear_trap_triggered_owner",
                            target.getName().getString()).withStyle(ChatFormatting.GREEN),
                    true);
        }

        serverLevel.playSound(null, getX(), getY(), getZ(),
                SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 1.2F, 0.75F);
        serverLevel.playSound(null, getX(), getY(), getZ(),
                SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.5F, 1.8F);
        ParticleFx.burst(serverLevel, ParticleTypes.CRIT,
                getX(), getY() + 0.3, getZ(), 18, 0.35, 0.15, 0.35, 0.08);

        Optional<UUID> ownerUuid = getOwnerUuid();
        if (ownerUuid.isPresent()) {
            SRE.REPLAY_MANAGER.recordTrapTriggered(ownerUuid.get(), target.getUUID());
        }
    }

    private void tickTrapped(ServerLevel serverLevel) {
        Player victim = getVictimUuid().map(serverLevel::getPlayerByUUID).orElse(null);
        if (!(victim instanceof ServerPlayer player) || !GameUtils.isPlayerAliveAndSurvival(player)) {
            // 被困者死亡/掉线：捕兽夹已经夹坏了，延迟一段时间后直接消失
            if (++this.victimLostTicks >= 40) {
                this.discard();
            }
            return;
        }
        this.victimLostTicks = 0;

        // 被传送/异常位移离开陷阱时直接松开
        if (player.distanceToSqr(this) > 36.0D) {
            release(player, false);
            return;
        }

        if (this.trappedTicks % 10 == 0) {
            applyTrappedEffects(player);
        }
        this.trappedTicks++;

        if (player.isShiftKeyDown()) {
            this.sneakTicks++;
            if (this.sneakTicks % 5 == 0) {
                int percent = Math.min(100, this.sneakTicks * 100 / SNEAK_ESCAPE_TICKS);
                player.displayClientMessage(
                        Component.translatable("message.noellesroles.poacher.bear_trap_escape_progress", percent)
                                .withStyle(ChatFormatting.YELLOW),
                        true);
            }
            if (this.sneakTicks >= SNEAK_ESCAPE_TICKS) {
                release(player, true);
                return;
            }
        } else {
            this.sneakTicks = 0;
            if (this.trappedTicks % 20 == 0) {
                player.displayClientMessage(
                        Component.translatable("message.noellesroles.poacher.bear_trap_hold_sneak")
                                .withStyle(ChatFormatting.GRAY),
                        true);
            }
        }

        if (this.trappedTicks >= MAX_TRAPPED_TICKS) {
            release(player, false);
        }
    }

    /** 维持「夹住」状态的效果，每 10 tick 刷新一次。 */
    private void applyTrappedEffects(ServerPlayer player) {
        player.addEffect(new MobEffectInstance(ModEffects.MOVE_BANED, 20, 0, false, false, false));
        player.addEffect(new MobEffectInstance(ModEffects.BEAR_TRAPPED, 20, 0, false, false, true));
        player.addEffect(new MobEffectInstance(ModEffects.TURN_WEAK, 20, 0, false, false, false));
    }

    /** 让背包里所有物品进入原版物品冷却（客户端会显示冷却扫条）。 */
    private void applyItemCooldowns(ServerPlayer player, int ticks) {
        for (ItemStack stack : player.getInventory().items) {
            addItemCooldown(player, stack, ticks);
        }
        for (ItemStack stack : player.getInventory().offhand) {
            addItemCooldown(player, stack, ticks);
        }
        for (ItemStack stack : player.getInventory().armor) {
            addItemCooldown(player, stack, ticks);
        }
    }

    private void addItemCooldown(ServerPlayer player, ItemStack stack, int ticks) {
        if (!stack.isEmpty()) {
            player.getCooldowns().addCooldown(stack.getItem(), ticks);
        }
    }

    /** 松开（挣脱或超时）并销毁陷阱。 */
    private void release(ServerPlayer player, boolean escaped) {
        player.removeEffect(ModEffects.MOVE_BANED);
        player.removeEffect(ModEffects.BEAR_TRAPPED);
        player.removeEffect(ModEffects.TURN_WEAK);

        player.displayClientMessage(
                Component.translatable(escaped
                        ? "message.noellesroles.poacher.bear_trap_escaped"
                        : "message.noellesroles.poacher.bear_trap_released")
                        .withStyle(escaped ? ChatFormatting.GREEN : ChatFormatting.GRAY),
                true);

        if (getOwner() instanceof ServerPlayer owner) {
            owner.displayClientMessage(
                    Component.translatable(escaped
                            ? "message.noellesroles.poacher.bear_trap_escaped_owner"
                            : "message.noellesroles.poacher.bear_trap_released_owner",
                            player.getName().getString()).withStyle(ChatFormatting.YELLOW),
                    true);
        }

        if (level() instanceof ServerLevel serverLevel) {
            serverLevel.playSound(null, getX(), getY(), getZ(),
                    SoundEvents.CHAIN_BREAK, SoundSource.BLOCKS, 0.8F, escaped ? 1.1F : 0.8F);
        }

        this.discard();
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean canBeCollidedWith() {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag nbt) {
        if (nbt.hasUUID("OwnerUUID")) {
            this.entityData.set(OWNER_UUID, Optional.of(nbt.getUUID("OwnerUUID")));
        }
        if (nbt.hasUUID("VictimUUID")) {
            this.entityData.set(VICTIM_UUID, Optional.of(nbt.getUUID("VictimUUID")));
        }
        setTriggered(nbt.getBoolean("Triggered"));
        this.trappedTicks = nbt.getInt("TrappedTicks");
        this.sneakTicks = nbt.getInt("SneakTicks");
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag nbt) {
        getOwnerUuid().ifPresent(uuid -> nbt.putUUID("OwnerUUID", uuid));
        getVictimUuid().ifPresent(uuid -> nbt.putUUID("VictimUUID", uuid));
        nbt.putBoolean("Triggered", isTriggered());
        nbt.putInt("TrappedTicks", this.trappedTicks);
        nbt.putInt("SneakTicks", this.sneakTicks);
    }
}
