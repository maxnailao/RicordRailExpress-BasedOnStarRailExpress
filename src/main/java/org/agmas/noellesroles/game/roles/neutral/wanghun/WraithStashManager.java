package org.agmas.noellesroles.game.roles.neutral.wanghun;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.SRERole;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundSetCameraPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.component.DeathPenaltyComponent;

import java.util.UUID;
import java.util.function.Predicate;

/** 独立于鹈鹕腹中队列的暂存生命周期，记录全部由亡魂 RoleData 持有。 */
public final class WraithStashManager {
    private static Predicate<UUID> clientProbe = id -> false;

    private WraithStashManager() {}

    /** 客户端入口仅安装查询函数，公共类不引用任何客户端类型。 */
    public static void setClientProbe(Predicate<UUID> probe) { clientProbe = probe; }

    public static final class Entry {
        public final UUID target;
        public final GameType mode;
        public final boolean invisible;
        public final float health;
        public final SRERole role;
        public final WanghunRestrictions restrictions = new WanghunRestrictions();
        public final CompoundTag oldPenalty = new CompoundTag();
        public boolean dead;

        Entry(ServerPlayer player, SRERole role) {
            target = player.getUUID();
            mode = player.gameMode.getGameModeForPlayer();
            invisible = player.isInvisible();
            health = player.getHealth();
            this.role = role;
            DeathPenaltyComponent.KEY.get(player).writeToRewindNbt(oldPenalty, player.registryAccess());
        }
        Entry(CompoundTag tag,SRERole role,long shift){
            target=tag.getUUID("target");mode=GameType.byId(tag.getInt("mode"));invisible=tag.getBoolean("invisible");health=tag.getFloat("health");
            this.role=role;dead=tag.getBoolean("dead");oldPenalty.merge(tag.getCompound("penalty").copy());restrictions.readSnapshot(tag.getCompound("restrictions"),shift);
        }

        CompoundTag snapshot() {
            var tag = new CompoundTag();
            tag.putUUID("target", target); tag.putInt("mode", mode.getId());
            tag.putBoolean("invisible", invisible); tag.putFloat("health", health); tag.putBoolean("dead", dead);
            if (role != null) tag.putString("role", role.identifier().toString());
            tag.put("restrictions", restrictions.snapshot()); tag.put("penalty", oldPenalty.copy());
            return tag;
        }
    }

    public static WanghunRoleData owner(UUID target) {
        var server = SRE.SERVER;
        if (server == null || target == null) return null;
        for (var player : server.getPlayerList().getPlayers()) {
            var data = WanghunRole.data(player);
            if (data != null && data.stashed.containsKey(target)) return data;
        }
        return null;
    }

    public static boolean isStashed(UUID target) { return owner(target) != null; }
    public static boolean isStashed(Player target) {
        return target != null && (target.level().isClientSide ? clientProbe.test(target.getUUID()) : isStashed(target.getUUID()));
    }

    public static boolean stash(WanghunRoleData data, ServerPlayer target, WanghunRules.Cause cause, Vec3 anchor, boolean guns) {
        if (!WanghunRole.activeTarget(target) || !data.secondPhase() || data.finishing) return false;
        var entry = new Entry(target, io.wifi.starrailexpress.cca.SREGameWorldComponent.KEY.get(target.level()).getRole(target));
        data.stashed.put(target.getUUID(), entry);
        target.stopUsingItem();
        target.stopRiding();
        target.setShiftKeyDown(false);
        entry.restrictions.apply(target, true);
        target.setGameMode(GameType.SPECTATOR);
        target.setInvisible(true);
        var owner = (ServerPlayer) data.getPlayer();
        target.teleportTo(owner.serverLevel(), owner.getX(), owner.getY(), owner.getZ(), owner.getYRot(), owner.getXRot());
        DeathPenaltyComponent.KEY.get(target).setPenaltyWithCameraLimit(-1, owner, true);
        target.setCamera(owner);
        if (guns) data.takeGuns(target, anchor, true);
        if (target.getUUID().equals(data.mark)) data.clearMark();
        WanghunRole.record(owner, "stash_" + cause.name().toLowerCase(java.util.Locale.ROOT), target.getDisplayName());
        data.publish();
        return true;
    }

    public static void tick(WanghunRoleData data) {
        var owner = (ServerPlayer) data.getPlayer();
        for (var entry : java.util.List.copyOf(data.stashed.values())) {
            var target = owner.server.getPlayerList().getPlayer(entry.target);
            if (target == null) continue;
            var role = io.wifi.starrailexpress.cca.SREGameWorldComponent.KEY.get(target.level()).getRole(target);
            if (entry.dead) continue;
            if (role != entry.role || !target.isAlive()) {
                release(data, target, owner.position(), !target.isAlive());
                continue;
            }
            if (target.gameMode.getGameModeForPlayer() != GameType.SPECTATOR) target.setGameMode(GameType.SPECTATOR);
            target.setInvisible(true);
            if (target.level() != owner.level() || target.distanceToSqr(owner) > 4)
                target.teleportTo(owner.serverLevel(), owner.getX(), owner.getY(), owner.getZ(), owner.getYRot(), owner.getXRot());
            if (target.getCamera() != owner) target.setCamera(owner);
        }
    }

    public static void release(WanghunRoleData data, ServerPlayer target, Vec3 at, boolean dead) {
        var entry = data.stashed.remove(target.getUUID());
        if (entry == null) return;
        // 先撤销本人记录，再恢复游戏模式，通用存活查询不会把释放过程误当成暂存。
        data.returnGuns(target);
        DeathPenaltyComponent.KEY.get(target).init();
        entry.restrictions.restore(target, true);
        target.setCamera(target);
        target.connection.send(new ClientboundSetCameraPacket(target));
        target.setInvisible(entry.invisible);
        if (!dead && !entry.dead && target.isAlive()) {
            target.setGameMode(entry.mode);
            target.setHealth(Math.max(.1F, entry.health));
            var owner = (ServerPlayer) data.getPlayer();
            Vec3 safe = WanghunRole.safePoint(owner.serverLevel(), at, target);
            target.teleportTo(owner.serverLevel(), safe.x, safe.y, safe.z, target.getYRot(), target.getXRot());
            DeathPenaltyComponent.KEY.get(target).readFromRewindNbt(entry.oldPenalty, target.registryAccess());
            DeathPenaltyComponent.KEY.get(target).sync();
            WanghunRole.record(owner, "release", target.getDisplayName());
        }
        data.publish();
    }

    public static void releaseAll(WanghunRoleData data, Vec3 at) {
        var owner = (ServerPlayer) data.getPlayer();
        for (var entry : java.util.List.copyOf(data.stashed.values())) {
            var target = owner.server.getPlayerList().getPlayer(entry.target);
            if (target != null) release(data, target, at, entry.dead);
        }
        data.stashed.clear();
    }

    public static void trulyDied(ServerPlayer player) {
        if (player == null) return;
        var data = owner(player.getUUID());
        if (data != null) release(data, player, player.position(), true);
    }
}
