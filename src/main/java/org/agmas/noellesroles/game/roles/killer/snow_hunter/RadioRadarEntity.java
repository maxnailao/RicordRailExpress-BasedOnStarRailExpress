package org.agmas.noellesroles.game.roles.killer.snow_hunter;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.item.api.SREItemProperties;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.index.tag.TMMItemTags;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.game.roles.neutral.chara.GunTarget;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.Optional;
import java.util.UUID;

/**
 * 雪原猎手部署的「无线电雷达」地面实体。
 * <ul>
 *     <li>占地 ≤ 1×1 方块（0.80×0.80），高 1.35 格；</li>
 *     <li>部署后上方信号接收器通过 GeckoLib {@code animation.radio_radar.spin} 持续 360° 转动；</li>
 *     <li>雪原猎手同时最多存在一个雷达，部署后方可正常使用左下角战术雷达与「雷达锁定」技能；</li>
 *     <li>可被其他玩家使用刀、枪、手雷、球棒、警棍等致死方式摧毁（实现 {@link GunTarget} + 致死近战/爆炸响应）。</li>
 * </ul>
 */
public class RadioRadarEntity extends Entity implements GeoEntity, GunTarget {

    private static final EntityDataAccessor<Optional<UUID>> OWNER_UUID = SynchedEntityData.defineId(
            RadioRadarEntity.class, EntityDataSerializers.OPTIONAL_UUID);

    private static final RawAnimation SPIN_ANIM = RawAnimation.begin()
            .thenLoop("animation.radio_radar.spin");

    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);
    private boolean destroyed = false;

    public RadioRadarEntity(EntityType<?> type, Level level) {
        super(type, level);
        this.blocksBuilding = true;
    }

    // ==================== GeckoLib ====================

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "spin", 0, state -> state.setAndContinue(SPIN_ANIM)));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.geoCache;
    }

    // ==================== 同步数据 ====================

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(OWNER_UUID, Optional.empty());
    }

    public void setOwner(@Nullable UUID ownerUuid) {
        this.entityData.set(OWNER_UUID, Optional.ofNullable(ownerUuid));
    }

    public Optional<UUID> getOwnerUuid() {
        return this.entityData.get(OWNER_UUID);
    }

    @Nullable
    public ServerPlayer getOwnerPlayer(ServerLevel serverLevel) {
        Optional<UUID> ownerId = getOwnerUuid();
        if (ownerId.isEmpty() || serverLevel.getServer() == null) {
            return null;
        }
        return serverLevel.getServer().getPlayerList().getPlayer(ownerId.get());
    }

    // ==================== 物理与交互属性 ====================

    @Override
    public boolean isPickable() {
        return !this.isRemoved();
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    /** 扩大客户端渲染距离（256 格），确保雪原猎手/杀手/杀手中立开启直觉时远距离也能透视到雷达轮廓。 */
    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 256.0D * 256.0D;
    }

    @Override
    public void tick() {
        super.tick();
        // 轻重力贴地，落稳后静止不动
        if (!this.onGround()) {
            Vec3 vel = this.getDeltaMovement();
            double ny = Math.max(-0.8, vel.y - 0.08);
            this.setDeltaMovement(0.0, ny, 0.0);
            this.move(MoverType.SELF, this.getDeltaMovement());
        } else if (this.getDeltaMovement().lengthSqr() > 1.0e-6) {
            this.setDeltaMovement(Vec3.ZERO);
        }

        if (this.level().isClientSide() || !(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }

        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(serverLevel);
        if (gameWorld == null || !gameWorld.isRunning()) {
            this.discard();
            return;
        }

        Optional<UUID> ownerId = getOwnerUuid();
        if (ownerId.isEmpty()) {
            this.discard();
            return;
        }
        ServerPlayer owner = getOwnerPlayer(serverLevel);
        if (owner == null || !GameUtils.isPlayerAliveAndSurvival(owner)
                || !gameWorld.isRole(owner, ModRoles.SNOW_HUNTER)) {
            this.discard();
        }
    }

    private static final double SCAN_BEEP_RADIUS = 10.0D;
    private static final double SCAN_BEEP_RADIUS_SQ = SCAN_BEEP_RADIUS * SCAN_BEEP_RADIUS;

    /**
     * 与雪原猎手 5 秒常规扫描同步：在雷达碟盘处发出一声较轻的“滴”声，仅 10 格范围内的玩家可听见。
     */
    public void emitScanBeep() {
        if (this.destroyed || this.isRemoved() || !(this.level() instanceof ServerLevel sl)) {
            return;
        }
        double rx = this.getX();
        double ry = this.getY() + 0.95D;
        double rz = this.getZ();
        long seed = sl.getRandom().nextLong();
        for (ServerPlayer listener : sl.players()) {
            double distSq = listener.distanceToSqr(rx, ry, rz);
            if (distSq > SCAN_BEEP_RADIUS_SQ) {
                continue;
            }
            double dist = Math.sqrt(distSq);
            float atten = (float) Math.max(0.0D, 1.0D - dist / SCAN_BEEP_RADIUS);
            float volume = 0.06F + 0.22F * atten;
            listener.connection.send(new ClientboundSoundPacket(
                    SoundEvents.NOTE_BLOCK_BIT,
                    SoundSource.BLOCKS,
                    rx,
                    ry,
                    rz,
                    volume,
                    1.92F,
                    seed));
        }
    }

    // ==================== 拆毁与致死攻击判定 ====================

    /** 主动由雪原猎手通过商店屏障图标拆毁（不计入“遭摧毁”次数）。 */
    public void demolishByOwner() {
        if (this.destroyed || this.isRemoved()) {
            return;
        }
        this.destroyed = true;
        if (this.level() instanceof ServerLevel sl) {
            sl.playSound(null, this.getX(), this.getY() + 0.6, this.getZ(),
                    SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 0.85F, 0.85F);
            sl.sendParticles(ParticleTypes.SMOKE, this.getX(), this.getY() + 0.7, this.getZ(),
                    10, 0.25, 0.35, 0.25, 0.02);
        }
        this.discard();
    }

    /** 被他人使用致死武器/攻击摧毁雷达实体（计入雪原猎手雷达遭摧毁次数）。 */
    public boolean destroyByAttack(@Nullable Entity attacker) {
        if (this.destroyed || this.isRemoved() || !(this.level() instanceof ServerLevel sl)) {
            return false;
        }
        this.destroyed = true;

        double cx = this.getX();
        double cy = this.getY() + 0.75;
        double cz = this.getZ();
        sl.playSound(null, cx, cy, cz, SoundEvents.IRON_GOLEM_DAMAGE, SoundSource.BLOCKS, 1.15F, 0.75F);
        sl.playSound(null, cx, cy, cz, SoundEvents.GLASS_BREAK, SoundSource.BLOCKS, 0.75F, 1.25F);
        sl.sendParticles(ParticleTypes.SMOKE, cx, cy, cz, 22, 0.35, 0.45, 0.35, 0.05);
        sl.sendParticles(ParticleTypes.CRIT, cx, cy, cz, 16, 0.35, 0.45, 0.35, 0.14);
        sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, cx, cy + 0.2, cz, 18, 0.35, 0.40, 0.35, 0.12);

        ServerPlayer owner = getOwnerPlayer(sl);
        if (owner != null) {
            SnowHunterPlayerComponent comp = ModComponents.SNOW_HUNTER.maybeGet(owner).orElse(null);
            if (comp != null) {
                comp.onRadarEntityDestroyed(owner, this.getUUID(), true);
            }
        }
        this.discard();
        return true;
    }

    @Override
    public boolean shotByGun(ServerPlayer shooter) {
        return destroyByAttack(shooter);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (this.level().isClientSide() || this.isRemoved()) {
            return false;
        }
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                || source.is(DamageTypeTags.IS_EXPLOSION)
                || source.is(DamageTypeTags.IS_PROJECTILE)) {
            return destroyByAttack(source.getEntity());
        }
        if (source.getEntity() instanceof ServerPlayer attacker) {
            if (attacker.isCreative() || amount >= 2.0F || isLethalWeaponStack(attacker.getMainHandItem())) {
                return destroyByAttack(attacker);
            }
            return false;
        }
        if (amount >= 2.0F) {
            return destroyByAttack(source.getEntity());
        }
        return false;
    }

    /** 判断手持物品是否为可致死武器（刀、枪、球棒、警棍、斧、剑、近战致死道具等）。 */
    public static boolean isLethalWeaponStack(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        var item = stack.getItem();
        if (stack.is(TMMItems.KNIFE)
                || stack.is(TMMItems.BAT)
                || stack.is(TMMItems.NUNCHUCK)
                || stack.is(ModItems.BATON)
                || stack.is(ModItems.NINJA_KNIFE)
                || stack.is(ModItems.PIRATE_CUTLASS)
                || stack.is(ModItems.TOXIN)
                || stack.is(ModItems.THROWING_KNIFE)
                || stack.is(ModItems.THROWING_AXE)
                || stack.is(ModItems.HAMMER)
                || stack.is(TMMItemTags.GUNS)
                || io.wifi.starrailexpress.compat.tacz.TaczXm20Compat.isTaczXm20(stack)) {
            return true;
        }
        return item instanceof SREItemProperties.LeftClickHurtable
                || item instanceof SREItemProperties.LeftClickKillable
                || item instanceof SwordItem
                || item instanceof AxeItem
                || item instanceof TridentItem;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.hasUUID("Owner")) {
            setOwner(tag.getUUID("Owner"));
        }
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        getOwnerUuid().ifPresent(uuid -> tag.putUUID("Owner", uuid));
    }
}
