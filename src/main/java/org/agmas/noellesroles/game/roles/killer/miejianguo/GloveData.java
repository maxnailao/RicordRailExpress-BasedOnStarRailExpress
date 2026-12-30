package org.agmas.noellesroles.game.roles.killer.miejianguo;

import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.api.data.RoleDataContext;
import io.wifi.starrailexpress.api.impl.SimpleRoleData;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.roles.innocence.qiyidazhuan.PortalRoleData;
import org.agmas.noellesroles.game.roles.killer.miejianguo.MieRole.Stone;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.packet.PortalDestinationPacket;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;

public final class GloveData extends SimpleRoleData {
    private int stones, spent;
    boolean reserved;
    PortalDestinationPacket destination;

    public GloveData(RoleDataContext ctx) {
        super(ctx);
    }

    @Override
    public void init() {
        if (player instanceof ServerPlayer sp) {
            stones = StoneRound.stones(sp);
            spent = StoneRound.spent(sp);
            reserved = StoneRound.reserved(sp);
            sync();
        }
    }

    @Override
    public void serverTick() {
        if (!(player instanceof ServerPlayer sp) || sp.tickCount % 10 != 0) return;
        boolean blocked = StoneRound.reserved(sp);
        int used = StoneRound.spent(sp);
        if (reserved != blocked || spent != used) {
            reserved = blocked;
            spent = used;
            sync();
        }
    }

    boolean has(Stone stone) {
        return stone == Stone.SNAP ? stones == Stone.SNAP.bit() - 1 : (stones & stone.bit()) != 0;
    }

    boolean used(Stone stone) {
        return (spent & stone.bit()) != 0;
    }

    boolean unlock(Stone stone) {
        if (has(stone) || stone == Stone.SNAP) return false;
        stones |= stone.bit();
        if (player instanceof ServerPlayer sp) StoneRound.saveStones(sp, stones);
        sync();
        return true;
    }

    static boolean ready(ServerPlayer sp) {
        var game = SREGameWorldComponent.getInstance(sp);
        return game.isRunning() && game.isRole(sp, ModRoles.MIEJIANGUO) && game.isSkillAvailable
                && StoneRound.alive(sp) && sp.getMainHandItem().is(ModItems.INFINITY_GLOVE)
                && !sp.hasEffect(ModEffects.SAFE_TIME) && !sp.hasEffect(ModEffects.USED_BANED)
                && !sp.hasEffect(ModEffects.SKILL_BANED);
    }

    /** 服务端沿准星选择第一个可见目标，力量宝石不受原版三格拾取射线限制。 */
    static ServerPlayer aim(ServerPlayer sp, int range) {
        Vec3 eye = sp.getEyePosition();
        Vec3 end = sp.level().clip(new ClipContext(eye, eye.add(sp.getLookAngle().scale(range)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, sp)).getLocation();
        ServerPlayer closest = null;
        double best = Double.MAX_VALUE;
        for (var p : sp.serverLevel().getEntitiesOfClass(ServerPlayer.class, new AABB(eye, end).inflate(.2))) {
            if (p == sp || !StoneRound.alive(p) || !sp.hasLineOfSight(p)) continue;
            var box = p.getBoundingBox().inflate(.1);
            Vec3 point = box.contains(eye) ? eye : box.clip(eye, end).orElse(null);
            if (point != null && point.distanceToSqr(eye) < best) {
                closest = p;
                best = point.distanceToSqr(eye);
            }
        }
        return closest;
    }

    private boolean fail(String key) {
        player.displayClientMessage(MieRole.message(key), true);
        return false;
    }

    boolean cast(Stone stone, ServerPlayer sp) {
        if (!ready(sp)) return fail("hold");
        if (stone == Stone.SNAP && !has(Stone.SNAP)) {
            // 拒绝响指只校正本人 HUD，不消耗宝石、次数或冷却。
            syncTo(sp);
            return fail("collect");
        }
        if (!has(stone)) {
            if (stone == Stone.TIME && StoneRound.reserved(sp)) {
                if (!StoneRound.recoverNearby(sp)) fail("recover");
                return false; // 只领取，不触发技能冷却
            }
            return fail("locked");
        }
        if ((StoneRound.spent(sp) & stone.bit()) != 0) return fail("spent");
        if (stone == Stone.SPACE) return teleport(sp);
        if (stone == Stone.SNAP) return StoneRound.snap(sp) || fail("civilian");
        ServerPlayer target = aim(sp, 6);
        if (target == null) return fail("aim");
        if ((stone == Stone.MIND || stone == Stone.SOUL) && !StoneRound.civilian(target)) return fail("civilian");
        switch (stone) {
            case TIME -> target.addEffect(new MobEffectInstance(ModEffects.TIME_STONE, 300));
            case POWER -> StoneRound.launch(sp, target);
            case MIND -> {
                var mood = SREPlayerMoodComponent.KEY.get(target);
                mood.setMood(0);
                mood.sync();
            }
            case SOUL -> {
                StoneRound.mark(sp, stone);
                target.stopUsingItem();
                target.closeContainer();
                RoleUtils.changeRole(target, TMMRoles.KILLER);
                target.getInventory().clearContent();
                target.inventoryMenu.setCarried(net.minecraft.world.item.ItemStack.EMPTY);
                target.containerMenu.broadcastChanges();
                SREPlayerShopComponent.KEY.get(target).setBalance(115);
                target.sendSystemMessage(MieRole.message("converted"));
            }
            default -> { return false; }
        }
        return true;
    }

    private boolean teleport(ServerPlayer sp) {
        if (destination == null) return false;
        var level = sp.serverLevel();
        var area = AreasWorldComponent.KEY.get(level).getPlayArea();
        if (area == null) return fail("invalid");
        Vec3 end = PortalRoleData.ground(level, area, destination.x() + .5, destination.z() + .5,
                sp.getBlockY(), level.getHeight());
        if (end == null || !level.noCollision(sp, sp.getBoundingBox().move(end.subtract(sp.position()))))
            return fail("invalid");
        rift(sp);
        sp.teleportTo(end.x, end.y, end.z);
        sp.fallDistance = 0;
        rift(sp);
        return true;
    }

    private static void rift(ServerPlayer sp) {
        var level = sp.serverLevel();
        level.playSound(null, sp.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, .7f, .7f);
        for (int i = 0; i < 24; i++) {
            double t = i * Math.PI / 12;
            level.sendParticles(ParticleTypes.REVERSE_PORTAL, sp.getX() + .42 * Math.cos(t),
                    sp.getY() + 1 + Math.sin(t), sp.getZ(), 4, .035, .05, .035, .03);
        }
    }

    @Override public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider lookup) {
        tag.putInt("stones", stones);
        tag.putInt("spent", spent);
        tag.putBoolean("reserved", reserved);
    }

    @Override public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider lookup) {
        if (tag.contains("stones")) stones = tag.getInt("stones");
        if (tag.contains("spent")) spent = tag.getInt("spent");
        if (tag.contains("reserved")) reserved = tag.getBoolean("reserved");
    }

    @Override public void readFromRewindNbt(CompoundTag tag, HolderLookup.Provider lookup) {
        readFromSyncNbt(tag, lookup);
        if (player instanceof ServerPlayer sp) StoneRound.saveStones(sp, stones);
    }
}
