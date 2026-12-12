package org.agmas.noellesroles.content.entity;

import com.mojang.authlib.GameProfile;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.game.roles.killer.ma_chen_xu.SackGhostItems;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.game.roles.neutral.puppeteer.PuppeteerPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
import org.jspecify.annotations.Nullable;

import java.util.Optional;
import java.util.UUID;

/**
 * 傀儡本体实体
 * 
 * 当傀儡师使用假人技能时，本体会在原位置生成一个本体实体。
 * 这个实体使用玩家的模型和皮肤，可以被攻击。
 * 如果本体被杀死，傀儡师也会死亡。
 */
public class PuppeteerBodyEntity extends LivingEntity {

    @Override
    public void kill() {
        if (isSackGhostBody()) {
            forwardSackGhostHit(damageSources().genericKill());
            return;
        }
        this.discard();
    }

    /** 所有者 UUID */
    private static final EntityDataAccessor<Optional<UUID>> OWNER_UUID = SynchedEntityData.defineId(
            PuppeteerBodyEntity.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<Integer> SACK_GHOST_DIRECTION = SynchedEntityData.defineId(
            PuppeteerBodyEntity.class, EntityDataSerializers.INT);
    // 不会被自然刷新
    private boolean persistenceRequired = false;

    /** 皮肤 GameProfile（用于渲染玩家皮肤） */
    private GameProfile skinProfile = null;

    /** 所有者玩家名称 */
    private String ownerName = "";

    /** 最大存活时间（10分钟 = 12000 tick），防止无限存在 */
    public static final int MAX_LIFETIME = 12000;

    /** 存活时间计数器 */
    private int lifetime = 0;

    /** 所有者玩家引用（缓存） */
    private Player ownerCache = null;
    private Vec3 sackGhostPosition;
    private boolean forwardingSackGhostHit;
    private long lastSackGhostHitTick = Long.MIN_VALUE;
    private Entity lastSackGhostAttacker;

    public boolean isPersistenceRequired() {
        return this.persistenceRequired;
    }

    @Override
    public boolean hasCustomName() {
        return false;
    }

    @Override
    public void setCustomName(@Nullable Component component) {
        return;
    }

    @Override
    public boolean isCustomNameVisible() {
        return false;
    }

    @Override
    public boolean shouldShowName() {
        return false;
    }

    public PuppeteerBodyEntity(EntityType<? extends LivingEntity> entityType, Level world) {
        super(entityType, world);
        this.setNoGravity(false); // 有重力
        this.setCustomNameVisible(false);
        this.setHealth(20.0F); // 20点生命值（和玩家一样）
        this.persistenceRequired = false;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(OWNER_UUID, Optional.empty());
        builder.define(SACK_GHOST_DIRECTION, -1);
    }

    /**
     * 设置所有者
     */
    public void setOwner(Player owner) {
        if (owner != null) {
            this.entityData.set(OWNER_UUID, Optional.of(owner.getUUID()));
            this.ownerCache = owner;
            this.ownerName = owner.getName().getString();

            // 设置皮肤（获取玩家的 GameProfile）
            if (owner instanceof ServerPlayer serverPlayer) {
                this.skinProfile = serverPlayer.getGameProfile();
                org.agmas.noellesroles.content.effects.GravityFlipEntityHandler.bind(serverPlayer, this);
            }

            // 设置自定义名称
            this.setCustomName(Component.translatable("entity.manipulator_body.name", owner.getName()));
            this.setCustomNameVisible(false);
            this.setPose(owner.getPose());
        }
    }

    public void configureSackGhostBody(Direction direction) {
        this.entityData.set(SACK_GHOST_DIRECTION, direction.get3DDataValue());
        setNoGravity(true);
        moveSackGhostBody(position());
    }

    public boolean isSackGhostBody() {
        return this.entityData != null && this.entityData.get(SACK_GHOST_DIRECTION) >= 0;
    }

    public void moveSackGhostBody(Vec3 position) {
        sackGhostPosition = position;
        setPos(position);
        setDeltaMovement(Vec3.ZERO);
        setPose(Pose.SLEEPING);
        setBoundingBox(makeBoundingBox());
    }

    @Override
    public Direction getBedOrientation() {
        return isSackGhostBody() ? Direction.from3DDataValue(this.entityData.get(SACK_GHOST_DIRECTION))
                : super.getBedOrientation();
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> accessor) {
        super.onSyncedDataUpdated(accessor);
        if (SACK_GHOST_DIRECTION.equals(accessor)) setBoundingBox(makeBoundingBox());
    }

    @Override
    protected AABB makeBoundingBox() {
        if (!isSackGhostBody()) return super.makeBoundingBox();
        Direction direction = getBedOrientation();
        double x = getX() - direction.getStepX() * 0.8D;
        double z = getZ() - direction.getStepZ() * 0.8D;
        double halfX = direction.getAxis() == Direction.Axis.X ? 1.0D : 0.3D;
        double halfZ = direction.getAxis() == Direction.Axis.Z ? 1.0D : 0.3D;
        return new AABB(x - halfX, getY(), z - halfZ, x + halfX, getY() + 0.4D, z + halfZ);
    }

    @Override
    public boolean shouldBeSaved() {
        return !isSackGhostBody() && super.shouldBeSaved();
    }

    /**
     * 获取所有者 UUID
     */
    public Optional<UUID> getOwnerUuid() {
        return this.entityData.get(OWNER_UUID);
    }

    /**
     * 获取所有者玩家
     */
    public Player getOwner() {
        if (ownerCache != null) {
            return ownerCache;
        }
        Optional<UUID> ownerUuid = getOwnerUuid();
        if (ownerUuid.isPresent()) {
            ownerCache = level().getPlayerByUUID(ownerUuid.get());
            return ownerCache;
        }
        return null;
    }

    /**
     * 获取皮肤 GameProfile（用于客户端渲染）
     */
    public GameProfile getSkinProfile() {
        return skinProfile;
    }

    /**
     * 获取所有者名称
     */
    public String getOwnerName() {
        return ownerName;
    }

    public void setPersistenceRequired() {
        this.persistenceRequired = true;
    }

    /**
     * 只更新渲染用的主人 UUID / 名字快照，不建立真正的傀儡主从关系。
     * 供雕刻家的雕像假人（{@link SculptorStatueEntity}）使用。
     */
    public void setOwnerUuidSnapshot(@Nullable UUID ownerUuid, @Nullable String ownerName) {
        this.entityData.set(OWNER_UUID, Optional.ofNullable(ownerUuid));
        this.ownerName = ownerName == null ? "" : ownerName;
        this.ownerCache = null;
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide())
            return;
        if (isSackGhostBody()) {
            Player owner = getOwner();
            var data = owner == null ? null : SackGhostItems.data(owner);
            if (data == null || owner.level() != level() || !GameUtils.isPlayerAliveAndSurvival(owner)
                    || !data.otherworldActive) {
                discard();
            } else {
                moveSackGhostBody(sackGhostPosition);
            }
            return;
        }
        if (this.persistenceRequired) {
            return;
        }
        final var gameWorldComponent = SREGameWorldComponent.KEY.get(level());
        if (gameWorldComponent != null) {
            if (!gameWorldComponent.isRunning()) {
                discard();
            }
        }
        // 增加存活时间
        lifetime++;
        if (lifetime > MAX_LIFETIME) {
            this.discard();
            return;
        }

        // 检查所有者是否还存在
        Player owner = getOwner();
        if (owner == null || !owner.isAlive()) {
            this.discard();
            return;
        }
    }

    public boolean playerHurt(Player player, ResourceLocation deathReason) {
        if (level().isClientSide())
            return false;
        if (isSackGhostBody()) return forwardSackGhostHit(damageSources().playerAttack(player));
        Player owner = getOwner();
        if (owner != null) {
            // 通知傀儡师组件本体死亡
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(level());
            if (gameWorld.isRole(owner, ModRoles.PUPPETEER)) {
                PuppeteerPlayerComponent puppeteerComp = ModComponents.PUPPETEER.get(owner);
                puppeteerComp.onBodyDeath(player, deathReason);
            } else if (gameWorld.isRole(owner, ModRoles.RAVEN)) {
                ModComponents.RAVEN.get(owner).onBodyDeath(player, deathReason);
            } else {
                owner.teleportTo(owner.getX(), owner.getY(), owner.getZ());
                // ModEffects.pierceDeath = true;
                // GameUtils.killPlayer(owner, true, player, deathReason);
                // ModEffects.pierceDeath = false;
            }
            discard();
        }
        return true;
    }

    @Override
    public boolean skipAttackInteraction(Entity attacker) {
        if (isSackGhostBody() && attacker instanceof Player player) {
            forwardSackGhostHit(damageSources().playerAttack(player));
            // 消费这次普通攻击，避免同一挥击再走 hurt 重复消耗护盾。
            return true;
        }
        return super.skipAttackInteraction(attacker);
    }

    /** 只转发有效受击；正常护盾、替死及最终死亡全部由职业数据决定。 */
    private boolean forwardSackGhostHit(DamageSource source) {
        if (level().isClientSide() || isRemoved() || forwardingSackGhostHit
                || isInvulnerableTo(source) || source.is(DamageTypes.IN_WALL)
                || source.is(DamageTypes.FREEZE) || source.is(DamageTypes.CACTUS)) return false;
        Player owner = getOwner();
        if (!(owner instanceof ServerPlayer serverOwner) || serverOwner.hasDisconnected()
                || owner.level() != level() || !owner.isAlive() || !GameUtils.isPlayerAliveAndSurvival(owner)) return false;
        var data = SackGhostItems.data(owner);
        if (data == null || !data.isActiveMaChenXu() || !data.combatClockRunning()) return false;
        long tick = level().getGameTime();
        if (lastSackGhostHitTick == tick && lastSackGhostAttacker == source.getEntity()) return false;
        lastSackGhostHitTick = tick;
        lastSackGhostAttacker = source.getEntity();
        forwardingSackGhostHit = true;
        try {
            data.onBodyHit(this, source);
            return true;
        } finally {
            forwardingSackGhostHit = false;
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (isSackGhostBody()) return amount > 0 && Float.isFinite(amount) && forwardSackGhostHit(source);
        if (level().isClientSide())
            return false;

        if (source.is(DamageTypes.IN_WALL))
            return false;
        if (source.is(DamageTypes.PLAYER_ATTACK))
            return false;
        // 调用父类处理伤害
        boolean result = super.hurt(source, amount);

        // 如果死亡，通知傀儡师
        if (this.isDeadOrDying()) {
            Player owner = getOwner();
            if (owner != null) {
                // 通知傀儡师组件本体死亡
                SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(level());
                if (gameWorld.isRole(owner, ModRoles.PUPPETEER)) {
                    ModComponents.PUPPETEER.get(owner).onBodyDeath();
                } else if (gameWorld.isRole(owner, ModRoles.RAVEN)) {
                    ModComponents.RAVEN.get(owner).onBodyDeath(null, Noellesroles.id("raven_body_death"));
                } else {
                    owner.teleportTo(owner.getX(), owner.getY(), owner.getZ());
                    // ModEffects.pierceDeath = true;
                    // Player killer = null;
                    // if (source.getEntity() instanceof Player k) {
                    // killer = k;
                    // }
                    // GameUtils.killPlayer(owner, true, killer,
                    // GameConstants.DeathReasons.GENERAL_ATTACK);
                    // ModEffects.pierceDeath = false;
                    // discard();
                }
                discard();
            }
        }

        return result;
    }

    @Override
    public void die(DamageSource damageSource) {
        if (isSackGhostBody()) {
            if (getHealth() <= 0) setHealth(getMaxHealth());
            forwardSackGhostHit(damageSource);
            return;
        }
        super.die(damageSource);

        // 确保通知傀儡师
        Player owner = getOwner();
        if (owner != null) {
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(level());
            if (gameWorld.isRole(owner, ModRoles.PUPPETEER)) {
                ModComponents.PUPPETEER.get(owner).onBodyDeath();
            } else if (gameWorld.isRole(owner, ModRoles.RAVEN)) {
                ModComponents.RAVEN.get(owner).onBodyDeath(null, Noellesroles.id("raven_body_death"));
            }
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag nbt) {
        super.readAdditionalSaveData(nbt);
        if (nbt.contains("PersistenceRequired")) {
            this.persistenceRequired = nbt.getBoolean("PersistenceRequired");
        }
        if (nbt.contains("OwnerUUID")) {
            this.entityData.set(OWNER_UUID, Optional.of(nbt.getUUID("OwnerUUID")));
        }
        if (nbt.contains("OwnerName")) {
            this.ownerName = nbt.getString("OwnerName");
        }
        // SkinProfile 通过 OwnerUUID 在客户端动态获取，不需要从 NBT 加载
        this.lifetime = nbt.contains("Lifetime") ? nbt.getInt("Lifetime") : 0;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag nbt) {
        super.addAdditionalSaveData(nbt);
        nbt.putBoolean("PersistenceRequired", this.persistenceRequired);

        Optional<UUID> ownerUuid = getOwnerUuid();
        ownerUuid.ifPresent(uuid -> nbt.putUUID("OwnerUUID", uuid));
        nbt.putString("OwnerName", this.ownerName);
        // SkinProfile 通过 OwnerUUID 在客户端动态获取，不需要保存到 NBT
        nbt.putInt("Lifetime", this.lifetime);
    }

    @Override
    public boolean isPickable() {
        return true; // 可以被击中
    }

    @Override
    public boolean isPushable() {
        return false; // 不能被推动
    }

    @Override
    public boolean isAttackable() {
        return true; // 可以被攻击
    }

    @Override
    public boolean canBeHitByProjectile() {
        return true; // 可以被远程武器击中（手枪、弓箭等）
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        // 免疫淹死伤害（渡鸦/傀儡师的玩家傀儡不应被淹死）
        if (source.is(DamageTypes.DROWN)) {
            return true;
        }
        // 虚空伤害不免疫，让实体正常死亡
        if (source.is(DamageTypes.FELL_OUT_OF_WORLD)) {
            return false;
        }
        // 对其他所有伤害都不免疫
        return false;
    }

    @Override
    public Iterable<net.minecraft.world.item.ItemStack> getArmorSlots() {
        return java.util.Collections.emptyList();
    }

    @Override
    public net.minecraft.world.item.ItemStack getItemBySlot(net.minecraft.world.entity.EquipmentSlot slot) {
        return net.minecraft.world.item.ItemStack.EMPTY;
    }

    @Override
    public void setItemSlot(net.minecraft.world.entity.EquipmentSlot slot, net.minecraft.world.item.ItemStack stack) {
        // 不装备任何物品
    }

    @Override
    public net.minecraft.world.entity.HumanoidArm getMainArm() {
        return net.minecraft.world.entity.HumanoidArm.RIGHT;
    }
}
