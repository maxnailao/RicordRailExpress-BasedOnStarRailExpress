package org.agmas.noellesroles.game.roles.innocence.qiyidazhuan;

import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.api.data.RoleDataContext;
import io.wifi.starrailexpress.api.impl.SimpleRoleData;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.content.entity.ArcaneGateEntity;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.packet.PortalDestinationPacket;
import org.agmas.noellesroles.role.ModRoles;

import java.util.HashMap;
import java.util.Map;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;
import java.util.UUID;

public final class PortalRoleData extends SimpleRoleData {
    public static final ResourceLocation SKILL = Noellesroles.id("arcane_gate");
    private final Map<UUID, Passage> paths = new HashMap<>();
    // 记录脚下的支撑方块，区分同一平面坐标上的不同楼层。仅在选点时向本人同步。
    private final Set<BlockPos> trail = new HashSet<>();
    private long nextTrailSync;

    public static void requestTrail(ServerPlayer sp) {
        if (!eligible(sp)) return;
        var data = RoleData.getNullable(PortalRoleData.class, sp);
        long now = sp.level().getGameTime();
        if (data == null || now < data.nextTrailSync) return;
        data.nextTrailSync = now + 5;
        data.syncTo(sp);
    }

    public static void forEachVisited(Player player, Consumer<BlockPos> draw) {
        var data = RoleData.getNullable(PortalRoleData.class, player);
        if (data != null) data.trail.forEach(draw);
    }

    public static boolean visited(Player player, BlockPos support) {
        var data = RoleData.getNullable(PortalRoleData.class, player);
        return data != null && data.trail.contains(support);
    }

    private ArcaneGateEntity first, second;
    private Vec3 normal;
    private long expiry;
    private PortalDestinationPacket selection;

    public PortalRoleData(RoleDataContext context) {
        super(context);
    }

    public static int remaining(Player p) {
        var data = RoleData.getNullable(PortalRoleData.class, p);
        return data == null ? 0 : (int) Math.max(0, data.expiry - p.level().getGameTime());
    }

    private static boolean eligible(ServerPlayer sp) {
        var game = SREGameWorldComponent.getInstance(sp);
        return game.isRunning() && game.isRole(sp, ModRoles.QIYIDAZHUAN)
                && sp.isAlive() && GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(sp);
    }

    /** 选点包也走统一技能入口，只有成功生成两端才会记账。 */
    public static void select(ServerPlayer sp, PortalDestinationPacket point) {
        if (!eligible(sp)) return;
        var data = RoleData.getNullable(PortalRoleData.class, sp);
        if (data == null || data.first != null || !SREAbilityPlayerComponent.KEY.get(sp).canUseSkill(SKILL)) return;
        data.selection = point;
        try {
            RoleSkill.beginUse(sp, null, 0, RoleSkill.Phase.PRESS, false);
        } finally {
            data.selection = null;
        }
    }

    public static boolean activate(RoleSkill.RoleSkillContext ctx) {
        ServerPlayer sp = ctx.player();
        var data = RoleData.getNullable(PortalRoleData.class, sp);
        if (data == null || !eligible(sp)) return false;
        if (data.first != null) {
            data.close();
            // 手动关闭不触发第二次施法，也不覆盖原冷却。
            return false;
        }
        if (!ctx.skillReady()) {
            SREAbilityPlayerComponent.KEY.get(sp).showUnavailableMessage(SKILL);
            return false;
        }
        if (data.selection == null || !SREGameWorldComponent.getInstance(sp).isSkillAvailable
                || sp.hasEffect(ModEffects.SKILL_BANED) || sp.hasEffect(ModEffects.SAFE_TIME)) return false;
        if (!data.open(sp, data.selection)) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.qiyidazhuan.invalid"), true);
            return false;
        }
        return true;
    }

    private boolean open(ServerPlayer sp, PortalDestinationPacket point) {
        ServerLevel level = sp.serverLevel();
        AABB area = AreasWorldComponent.KEY.get(level).getPlayArea();
        if (area == null) return false;
        normal = Vec3.directionFromRotation(0, sp.getYRot());
        Vec3 ahead = sp.position().add(normal.scale(1.35));
        Vec3 start = ground(level, area, ahead.x, ahead.z, sp.getBlockY(), 1);
        if (start == null || level.clip(new ClipContext(sp.getEyePosition(), start.add(0, 1, 0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, sp)).getType() != HitResult.Type.MISS) {
            start = ground(level, area, sp.getX(), sp.getZ(), sp.getBlockY(), 1);
        }
        Vec3 end = ground(level, area, point.x() + 0.5, point.z() + 0.5, sp.getBlockY(), level.getHeight());
        if (start == null || end == null || !trail.contains(BlockPos.containing(end.add(0, -.001, 0)))
                || start.distanceToSqr(end) < 2.4 * 2.4) return false;

        long until = level.getGameTime() + 200;
        var a = new ArcaneGateEntity(sp, start, until);
        var b = new ArcaneGateEntity(sp, end, until);
        if (!level.addFreshEntity(a) || !level.addFreshEntity(b)) {
            a.discard();
            b.discard();
            return false;
        }
        first = a;
        second = b;
        expiry = until;
        for (var visitor : level.players()) paths.put(visitor.getUUID(), new Passage(visitor));
        sound(first);
        sound(second);
        sync();
        return true;
    }

    /** 从地图切片向下找第一个实面。遇墙、液体或不足两格的空间时拒绝穿层选点。 */
    public static Vec3 ground(ServerLevel level, AABB area, double x, double z, int y, int depth) {
        if (x < area.minX || x >= area.maxX || z < area.minZ || z >= area.maxZ) return null;
        BlockPos pos = BlockPos.containing(x, y, z);
        if (!level.hasChunkAt(pos) || !level.getWorldBorder().isWithinBounds(pos)) return null;
        int min = Math.max(level.getMinBuildHeight(), Math.max((int) Math.floor(area.minY) - 1, y - depth - 1));
        for (; pos.getY() >= min; pos = pos.below()) {
            var state = level.getBlockState(pos);
            if (!state.getFluidState().isEmpty() || state.is(Blocks.FIRE) || state.is(Blocks.SOUL_FIRE)) return null;
            var shape = state.getCollisionShape(level, pos);
            if (shape.isEmpty()) continue;
            var feet = new Vec3(x, pos.getY() + shape.max(Direction.Axis.Y), z);
            return safe(level, area, feet) ? feet : null;
        }
        return null;
    }

    private static boolean safe(ServerLevel level, AABB area, Vec3 feet) {
        if (area == null || !area.contains(feet) || !level.hasChunkAt(BlockPos.containing(feet))) return false;
        var below = level.getBlockState(BlockPos.containing(feet.add(0, -.05, 0)));
        if (below.is(Blocks.MAGMA_BLOCK) || below.is(Blocks.CACTUS) || below.is(Blocks.CAMPFIRE)
                || below.is(Blocks.SOUL_CAMPFIRE) || below.is(Blocks.POWDER_SNOW)) return false;
        var at = level.getBlockState(BlockPos.containing(feet));
        if (at.is(Blocks.FIRE) || at.is(Blocks.SOUL_FIRE)) return false;
        var body = new AABB(feet.x - .3, feet.y, feet.z - .3, feet.x + .3, feet.y + 1.8, feet.z + .3);
        return level.noCollision(body) && !level.containsAnyLiquid(body)
                && !level.noCollision(body.move(0, -.055, 0));
    }

    @Override
    public void serverTick() {
        if (!(player instanceof ServerPlayer owner)) return;
        var level = owner.serverLevel();
        boolean active = eligible(owner);
        if (active && owner.onGround() && !owner.isPassenger()) {
            var area = AreasWorldComponent.KEY.get(level).getPlayArea();
            if (area != null && area.contains(owner.position())) {
                trail.add(BlockPos.containing(owner.getX(), owner.getY() - .001, owner.getZ()));
            }
        }
        if (first == null) return;
        if (!active || first.level() != level || first.isRemoved() || second.isRemoved()
                || level.getGameTime() >= expiry) {
            close();
            return;
        }
        for (ServerPlayer visitor : level.players()) {
            if (!visitor.isAlive() || !GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(visitor)
                    || visitor.isPassenger() || SREGameWorldComponent.getInstance(visitor).getRole(visitor) == null) {
                paths.remove(visitor.getUUID());
                continue;
            }
            paths.computeIfAbsent(visitor.getUUID(), id -> new Passage(visitor)).move(visitor);
        }
    }

    private final class Passage {
        private Vec3 previous;
        private ArcaneGateEntity exit;

        Passage(ServerPlayer visitor) {
            previous = visitor.getBoundingBox().getCenter();
        }

        void move(ServerPlayer visitor) {
            Vec3 from = previous;
            Vec3 to = visitor.getBoundingBox().getCenter();
            previous = to;
            if (from.equals(to)) return;
            // 离开出口平面后才允许反向穿越，停在原地不会反弹。
            if (exit != null) {
                Vec3 offset = to.subtract(exit.position());
                if (Math.abs(offset.dot(normal)) > .35 || offset.horizontalDistanceSqr() > 1.44) exit = null;
                return;
            }
            // 其它传送技能造成的大跨度位移不视为徒步穿门。
            if (from.distanceToSqr(to) > 64) return;
            var target = crosses(first, from, to) ? second : crosses(second, from, to) ? first : null;
            if (target == null) return;
            var feet = target.position();
            var level = visitor.serverLevel();
            if (!safe(level, AreasWorldComponent.KEY.get(level).getPlayArea(), feet)) return;
            var exitBox = visitor.getBoundingBox().move(feet.subtract(visitor.position()));
            if (!level.noCollision(visitor, exitBox) || level.containsAnyLiquid(exitBox)
                    || !level.getWorldBorder().isWithinBounds(exitBox)) return;
            visitor.teleportTo(feet.x, feet.y, feet.z);
            visitor.fallDistance = 0;
            previous = visitor.getBoundingBox().getCenter();
            exit = target;
            sound(target);
        }
    }

    private boolean crosses(ArcaneGateEntity gate, Vec3 from, Vec3 to) {
        float radius = ArcaneGateEntity.RADIUS;
        var center = gate.position().add(0, radius, 0);
        double a = from.subtract(center).dot(normal);
        double b = to.subtract(center).dot(normal);
        if (a * b > 0 || Math.abs(a - b) < 1.0e-6) return false;
        return from.lerp(to, a / (a - b)).distanceToSqr(center) <= radius * radius;
    }

    private static void sound(ArcaneGateEntity gate) {
        gate.level().playSound(null, gate.blockPosition(), SoundEvents.ENDERMAN_TELEPORT,
                SoundSource.PLAYERS, .45f, 1.3f);
    }

    private void close() {
        discardGates();
        sync();
    }

    @Override
    public void clear() {
        discardGates();
        trail.clear();
        nextTrailSync = 0;
    }

    private void discardGates() {
        if (first != null) first.discard();
        if (second != null) second.discard();
        first = second = null;
        expiry = 0;
        paths.clear();
    }

    @Override
    public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider lookup) {
        tag.putLong("gateExpiry", expiry);
        tag.putLongArray("trail", trail.stream().mapToLong(BlockPos::asLong).toArray());
    }

    @Override
    public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider lookup) {
        expiry = tag.getLong("gateExpiry");
        trail.clear();
        for (long pos : tag.getLongArray("trail")) trail.add(BlockPos.of(pos));
    }
}
