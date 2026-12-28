package org.agmas.noellesroles.game.roles.innocence.penguin;

import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.api.data.RoleDataContext;
import io.wifi.starrailexpress.api.impl.SimpleRoleData;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.init.NRSounds;
import org.agmas.noellesroles.role.TraitorAndModifiers;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;

public final class PenguinRole extends NormalRole {
    public static final int KICK_TICKS = 14;
    private static final int IDLE_TICKS = 200;
    private static final ResourceLocation SIZE = Noellesroles.id("penguin_size");

    public PenguinRole() {
        super(Noellesroles.id("stinky_penguin"), 0xA4ADCE, true, false, MoodType.REAL,
                TMMRoles.CIVILIAN.getMaxSprintTime(), false);
        setRoleData(Data::new);
    }

    public static void registerSkills(SRERole role) {
        RoleSkill.register(role,
                RoleSkill.skill(Noellesroles.id("penguin_call"), "skill.noellesroles.stinky_penguin.call",
                        ctx -> {
                            Data data = active(ctx.player());
                            if (data == null) return false;
                            SoundEvent sound = switch (data.nextCall) {
                                case 1 -> NRSounds.PENGUIN_GUGU;
                                case 2 -> NRSounds.PENGUIN_CRY;
                                default -> NRSounds.PENGUIN_HEY;
                            };
                            play(ctx.player(), sound);
                            data.nextCall = (data.nextCall + 1) % 3;
                            return true;
                        }).cooldownSeconds(20).noCastCCA(true).showOnHud(true).build(),
                RoleSkill.skill(Noellesroles.id("penguin_kick"), "skill.noellesroles.stinky_penguin.kick",
                        ctx -> {
                            Data data = active(ctx.player());
                            if (data == null || ctx.player().isPassenger()) return false;
                            data.startKick(ctx.player());
                            return true;
                        }).cooldownSeconds(45).noCastCCA(true).showOnHud(true).build());
    }

    private static Data active(ServerPlayer player) {
        return !player.isSpectator() && GameUtils.isPlayerAliveAndSurvival(player)
                ? RoleData.getNullable(Data.class, player) : null;
    }

    private static void play(Player player, SoundEvent sound) {
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), sound,
                SoundSource.PLAYERS, 1f, 1f);
    }

    @Override
    public void onDeath(Player victim, boolean spawnBody, Player killer, ResourceLocation deathReason) {
        if (victim instanceof ServerPlayer) play(victim, NRSounds.PENGUIN_DEATH);
    }

    public static final class Data extends SimpleRoleData {
        private int nextCall;
        private int stillTicks;
        private Vec3 anchor;
        private Vec3 previous;
        private Vec3 direction;
        private long kickStart = -1;
        private long danceStart = -1;

        public Data(RoleDataContext ctx) {
            super(ctx);
            anchor = player.position();
        }

        public long kickStart() { return kickStart; }
        public long danceStart() { return danceStart; }

        @Override
        public boolean shouldSyncWith(ServerPlayer viewer) {
            return true;
        }

        @Override
        public void init() {
            updateSize();
        }

        // 保留标签本身，只抵消高大、矮小的加值。已有侏儒时不重复乘 0.67。
        private void updateSize() {
            var scale = player.getAttribute(Attributes.SCALE);
            if (scale == null) return;
            double base = scale.getBaseValue();
            var tall = scale.getModifier(SEModifiers.TALL_MODIFIER.id());
            var tiny = scale.getModifier(SEModifiers.TINY_MODIFIER.id());
            double adjusted = base + (tall == null ? 0 : tall.amount()) + (tiny == null ? 0 : tiny.amount());
            var dwarf = TraitorAndModifiers.DWARF_MODIFIER;
            double factor = scale.hasModifier(dwarf.id()) ? 1 : 1 + dwarf.amount();
            double amount = adjusted > 0 ? base * factor / adjusted - 1 : 0;
            var current = scale.getModifier(SIZE);
            if (current != null && current.amount() == amount) return;
            scale.removeModifier(SIZE);
            scale.addTransientModifier(new AttributeModifier(SIZE, amount, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }

        @Override
        public void clear() {
            var scale = player.getAttribute(Attributes.SCALE);
            if (!player.level().isClientSide && scale != null) scale.removeModifier(SIZE);
        }

        private static void launch(ServerPlayer target, Vec3 velocity) {
            target.setDeltaMovement(velocity);
            target.connection.send(new ClientboundSetEntityMotionPacket(target.getId(), velocity));
        }

        private void startKick(ServerPlayer source) {
            direction = Vec3.directionFromRotation(0, source.getYRot());
            previous = source.position();
            kickStart = source.level().getGameTime();
            danceStart = -1;
            stillTicks = 0;
            launch(source, direction.scale(0.96).add(0, 0.42, 0));
            sync();
        }

        private void checkHit(ServerPlayer source) {
            Vec3 now = source.position();
            Vec3 from = previous.add(0, 0.32, 0);
            Vec3 to = now.add(0, 0.32, 0).add(direction.scale(0.62));
            previous = now;
            // 扫过上次位置到脚尖的线段，避免高速越过目标或传送穿墙命中。
            if (from.distanceToSqr(to) > 9) {
                direction = null;
                return;
            }
            ServerPlayer first = null;
            double closest = Double.POSITIVE_INFINITY;
            for (ServerPlayer target : source.level().getEntitiesOfClass(ServerPlayer.class,
                    new AABB(from, to).inflate(0.28))) {
                if (target == source || target.isSpectator() || !GameUtils.isPlayerAliveAndSurvival(target)
                        || target.position().subtract(from).dot(direction) < 0 || !source.hasLineOfSight(target)) continue;
                var box = target.getBoundingBox().inflate(0.24);
                Vec3 hit = box.contains(from) ? from : box.clip(from, to).orElse(null);
                if (hit != null && hit.distanceToSqr(from) < closest) {
                    first = target;
                    closest = hit.distanceToSqr(from);
                }
            }
            if (first != null) {
                // 平地起跳初帧摩擦 0.546、空中 0.91，水平累计位移约为初速度的 5.34 倍。
                double travel = first.onGround() ? 5.34 : 8.24;
                launch(first, direction.scale(8.0 / travel).add(0, 0.42, 0));
                direction = null;
            }
        }

        @Override
        public void serverTick() {
            if (!(player instanceof ServerPlayer source)) return;
            boolean alive = !source.isSpectator() && GameUtils.isPlayerAliveAndSurvival(source);
            long now = source.level().getGameTime();
            if (alive) updateSize();
            if (kickStart >= 0) {
                if (!alive || now - kickStart >= KICK_TICKS || source.isPassenger()) {
                    direction = null;
                    kickStart = -1;
                    sync();
                } else if (direction != null) {
                    checkHit(source);
                }
            }
            if (!alive || kickStart >= 0 || source.isPassenger() || !source.onGround()
                    || anchor.distanceToSqr(source.position()) > 0.0001) {
                anchor = source.position();
                stillTicks = 0;
                if (danceStart >= 0) {
                    danceStart = -1;
                    sync();
                }
            } else if (stillTicks < IDLE_TICKS && ++stillTicks == IDLE_TICKS) {
                danceStart = now;
                sync();
            }
        }

        @Override
        public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider lookup) {
            tag.putLong("kick", kickStart);
            tag.putLong("dance", danceStart);
        }

        @Override
        public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider lookup) {
            kickStart = tag.getLong("kick");
            danceStart = tag.getLong("dance");
        }

        @Override
        public void writeToRewindNbt(CompoundTag tag, HolderLookup.Provider lookup) {
            writeToSyncNbt(tag, lookup);
            tag.putInt("nextCall", nextCall);
            tag.putInt("still", stillTicks);
        }

        @Override
        public void readFromRewindNbt(CompoundTag tag, HolderLookup.Provider lookup) {
            readFromSyncNbt(tag, lookup);
            nextCall = tag.getInt("nextCall");
            stillTicks = tag.getInt("still");
            anchor = player.position();
            direction = null;
            kickStart = -1;
        }
    }
}
