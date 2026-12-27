package org.agmas.noellesroles.game.roles.neutral.chara;

import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREArmorPlayerComponent;
import io.wifi.starrailexpress.cca.SRERoleDataPlayerComponent;
import io.wifi.starrailexpress.cca.SREWeakArmorPlayerComponent;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.event.AfterShieldAllowPlayerDeathWithKiller;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.api.time.TimeRewind;
import org.agmas.noellesroles.api.time.TimeRewindEvents;
import org.agmas.noellesroles.api.time.TimeRewindOptions;
import org.agmas.noellesroles.api.time.TimeRewindSnapshot;
import org.agmas.noellesroles.init.ModEntities;

final class CharaSave {
    private CharaSave() {}

    static void register() {
        TimeRewindEvents.BEFORE_RESTORE.register((player, state) -> {
            var data = CharaRole.data(player);
            if (data == null || !data.restoring) return;
            state.put("Inventory", player.getInventory().save(new ListTag()));
            state.putInt("SelectedItemSlot", player.getInventory().selected);
        });
        TimeRewindEvents.CAPTURE.register((p, tag) -> {
            var d = CharaRole.data(p);
            if (d == null || !d.capturing) return;
            tag.remove("AbsorptionAmount");
            tag.remove("HurtTime");
            tag.remove("Invulnerable");
            tag.remove("noellesroles:time_rewind_camera");
            tag.remove("noellesroles:time_rewind_vehicle");
            tag.getList("active_effects", Tag.TAG_COMPOUND).removeIf(effect -> {
                String id = ((CompoundTag) effect).getString("id");
                return id.endsWith(":invincible") || id.endsWith(":safe_time")
                        || id.equals("minecraft:absorption") || id.equals("minecraft:resistance");
            });
        });
        AfterShieldAllowPlayerDeathWithKiller.EVENT.register((victim, killer, reason) -> {
            if (!(victim instanceof ServerPlayer p) || CharaRole.bypassHealth(p, reason)) return true;
            var d = CharaRole.data(p);
            long now = p.level().getGameTime();
            if (d == null || d.level != 1 || !GameUtils.isPlayerAliveAndSurvival(p) || d.rescueAt > now
                    || !valid(p, d) || CharaRole.blocked(p)) return true;
            var star = d.star;
            if (!restore(p, d)) return true;
            d.rescueAt = now + 1800;
            SREAbilityPlayerComponent.KEY.get(p).setCooldown(600);
            d.safeUntil = now + 31;
            CharaPackets.fx(p, CharaPackets.FxType.REFUSE_3D, star.position().add(0, 1, 0));
            CharaPackets.play(p, CharaPackets.Scene.REFUSE);
            d.clearStar();
            return false;
        });
    }

    private static boolean valid(ServerPlayer p, CharaRoleData d) {
        return d.snapshot != null && d.star != null && d.star.tickCount >= 20
                && !d.star.isRemoved() && d.star.level() == p.level();
    }

    private static TimeRewindSnapshot capture(ServerPlayer player, CharaRoleData data) {
        try {
            data.capturing = true;
            var options = TimeRewindOptions.builder().excludeComponent(SREArmorPlayerComponent.KEY)
                    .excludeComponent(SREWeakArmorPlayerComponent.KEY).excludeComponent(SRERoleDataPlayerComponent.KEY)
                    .excludeComponent(SREPlayerPsychoComponent.KEY).excludeComponent(SREAbilityPlayerComponent.KEY).build();
            return TimeRewind.capture(player, options);
        } catch (RuntimeException | LinkageError exception) {
            Noellesroles.LOGGER.warn("Chara SAVE {}", player.getUUID(), exception);
            return null;
        } finally {
            data.capturing = false;
        }
    }

    static boolean use(ServerPlayer player, boolean reset) {
        var data = CharaRole.data(player);
        if (data == null || !CharaRole.active(player)) return false;
        var star = data.star;
        if (data.level == 1 && (star != null || data.peaceSaved)) {
            CharaRole.tell(player, star != null && !star.isRemoved() ? "passive" : "peace_spent");
            return false;
        }
        var ability = SREAbilityPlayerComponent.KEY.get(player);
        if (ability.hasCooldown()) return false;
        if (data.level >= 2 && star != null && !reset) {
            if (star.isRemoved() || star.level() != player.level() || star.tickCount < 20
                    || !player.level().noCollision(player, player.getBoundingBox().move(star.position().subtract(player.position())))) {
                CharaRole.tell(player, "unavailable");
                return false;
            }
            player.stopRiding();
            player.teleportTo(star.getX(), star.getY(), star.getZ());
            player.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
            player.fallDistance = 0;
            ability.setCooldown(900);
            CharaPackets.play(player, CharaPackets.Scene.LOAD);
            CharaRole.tell(player, "loaded");
            data.publish();
            return true;
        }
        TimeRewindSnapshot snapshot = null;
        if (data.level == 1) {
            snapshot = capture(player, data);
            if (snapshot == null) return false;
        }
        var next = new SaveStarEntity(ModEntities.SAVE_STAR, player.level());
        next.place(player);
        if (!player.serverLevel().addFreshEntity(next)) return false;
        data.clearStar();
        if (data.level == 1) data.peaceSaved = true;
        data.star = next;
        data.snapshot = snapshot;
        data.publish();
        player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(), CharaSounds.SAVE,
                SoundSource.PLAYERS, 1F, 1F);
        inspect(player);
        return true;
    }

    static void inspect(ServerPlayer owner) {
        if (CharaRole.human(owner)) CharaPackets.say(owner, "passive");
        else {
            var count = new java.util.concurrent.atomic.AtomicInteger();
            CharaRole.each(owner.serverLevel(), other -> {
                if (other != owner && GameUtils.isPlayerAliveAndSurvival(other)) count.incrementAndGet();
            });
            CharaPackets.say(owner, "remaining", count.get());
        }
    }

    private static boolean restore(ServerPlayer p, CharaRoleData d) {
        try {
            d.restoring = true;
            var result = TimeRewind.restore(p, d.snapshot);
            if (result.failures().stream().anyMatch(f -> f.scope().equals("vanilla") || f.scope().equals("player")))
                return false;
            long now = p.level().getGameTime();
            int remaining = (int) (d.knifeAt - now);
            if (remaining > 0) p.getCooldowns().addCooldown(CharaItems.KNIFE, remaining);
            if (d.slashCooldown > 0) p.getCooldowns().addCooldown(CharaItems.CUT, d.slashCooldown);
            if (d.actAt > now) p.getCooldowns().addCooldown(CharaItems.ACT, (int) (d.actAt - now));
            if (d.mercyAt > now) p.getCooldowns().addCooldown(CharaItems.MERCY, (int) (d.mercyAt - now));
            d.equip();
            return true;
        } catch (RuntimeException | LinkageError e) {
            Noellesroles.LOGGER.warn("Chara LOAD {}", p.getUUID(), e);
            return false;
        } finally {
            d.restoring = false;
        }
    }
}
