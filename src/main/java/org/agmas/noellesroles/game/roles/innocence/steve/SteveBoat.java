package org.agmas.noellesroles.game.roles.innocence.steve;

import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.api.data.RoleDataContext;
import io.wifi.starrailexpress.api.impl.SimpleRoleData;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.content.item.DreamBoatItem;
import org.agmas.noellesroles.role_data.killer.DreamRoleData;

/** 史蒂夫的船与 Dream 的船分别管理，互不清除。 */
public final class SteveBoat extends DreamBoatItem {
    public SteveBoat() {
        super(new Properties().stacksTo(1));
    }

    @Override
    protected int cooldownTicks() {
        return 30 * 20;
    }

    @Override
    protected boolean place(ServerPlayer sp, Vec3 pos) {
        return SteveRole.canUse(sp) && RoleData.test(Data.class, sp, data -> data.spawn(sp, pos));
    }

    static final class Data extends SimpleRoleData {
        private Boat boat;
        private long end;
        private int rides;

        Data(RoleDataContext ctx) {
            super(ctx);
        }

        private boolean spawn(ServerPlayer sp, Vec3 pos) {
            if (boat != null) return false;
            var level = sp.serverLevel();
            var trap = new Boat(EntityType.BOAT, level);
            trap.setVariant(Boat.Type.OAK);
            trap.setPos(pos.x, pos.y, pos.z);
            trap.setYRot(sp.getYRot());
            trap.setInvulnerable(true);
            trap.addTag("sre.steve_boat");
            if (!level.getWorldBorder().isWithinBounds(trap.getBoundingBox()) || !level.addFreshEntity(trap))
                return false;
            boat = trap;
            end = level.getGameTime() + 6 * 20;
            rides = DreamRoleData.pullPassengers(sp, boat, 0, 15, true);
            level.playSound(null, boat.blockPosition(), SoundEvents.WOOD_PLACE, SoundSource.PLAYERS, 1f, .8f);
            return true;
        }

        @Override
        public void serverTick() {
            if (boat == null || !(player instanceof ServerPlayer sp)) return;
            long remaining = end - sp.level().getGameTime();
            if (boat.isRemoved() || boat.level() != sp.level() || remaining <= 0) {
                clear();
                return;
            }
            rides = DreamRoleData.pullPassengers(sp, boat, rides, (int) Math.min(remaining, 15), true);
        }

        @Override
        public void clear() {
            if (boat != null) boat.discard();
            boat = null;
            rides = 0;
        }

        @Override public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider lookup) {}
        @Override public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider lookup) {}
    }
}
