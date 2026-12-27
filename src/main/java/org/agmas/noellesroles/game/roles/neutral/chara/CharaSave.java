package org.agmas.noellesroles.game.roles.neutral.chara;

import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREArmorPlayerComponent;
import io.wifi.starrailexpress.cca.SRERoleDataPlayerComponent;
import io.wifi.starrailexpress.cca.SREWeakArmorPlayerComponent;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.event.AfterShieldAllowPlayerDeathWithKiller;
import io.wifi.starrailexpress.event.AllowPlayerDeathWithKiller;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.api.time.TimeRewind;
import org.agmas.noellesroles.api.time.TimeRewindEvents;
import org.agmas.noellesroles.api.time.TimeRewindOptions;
import org.agmas.noellesroles.init.ModEntities;

final class CharaSave {
    private CharaSave() {}

    static void register() {
        TimeRewindEvents.BEFORE_RESTORE.register((player, state) -> {
            var data = CharaRole.data(player);
            if (data == null || !data.restoring) return;
            state.put("Inventory", player.getInventory().save(new net.minecraft.nbt.ListTag()));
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
                String id = ((net.minecraft.nbt.CompoundTag) effect).getString("id");
                return id.endsWith(":invincible") || id.endsWith(":safe_time")
                        || id.equals("minecraft:absorption") || id.equals("minecraft:resistance");
            });
        });
        AllowPlayerDeathWithKiller.EVENT.register((victim, killer, reason) -> {
            var d = CharaRole.data(victim);
            return d == null || victim.level().getGameTime() >= d.safeUntil;
        });
        // 先让普通盾和弱盾结算，只在致命命中时消耗星体。
        AfterShieldAllowPlayerDeathWithKiller.EVENT.register((victim, killer, reason) -> {
            if (!(victim instanceof ServerPlayer p) || GameUtils.isForcedDeathInProgress(p)) return true;
            var d = CharaRole.data(p);
            long now = p.level().getGameTime();
            if (d == null || !GameUtils.isPlayerAliveAndSurvival(p) || d.rescueAt > now || !valid(p, d) || CharaRole.blocked(p)) return true;
            if (!restore(p, d)) return true;
            d.rescueAt = now + 1800;
            SREAbilityPlayerComponent.KEY.get(p).setCooldown(600);
            CharaPackets.fx(p, CharaPackets.FxType.REFUSE_3D, d.star.position().add(0, 1, 0));
            d.safeUntil = now + 31;
            d.clearStar();
            CharaPackets.play(p, CharaPackets.Scene.REFUSE);
            return false;
        });
    }

    private static boolean valid(ServerPlayer p, CharaRoleData d) {
        return d.star != null && d.star.tickCount >= 20 && !d.star.isRemoved() && d.star.level() == p.level() && d.snapshot != null;
    }

    static boolean use(ServerPlayer p, boolean reset) {
        var d = CharaRole.data(p);
        var ability = SREAbilityPlayerComponent.KEY.get(p);
        if (d == null || !CharaRole.active(p) || ability.hasCooldown()) return false;
        if (d.star != null && d.star.tickCount < 20) return false;
        if (d.level == 1 && (valid(p, d) || d.peaceSaved)) {
            CharaRole.tell(p, valid(p, d) ? "passive" : "peace_spent");
            return false;
        }
        if (!reset && valid(p, d)) {
            if (!restore(p, d)) {
                CharaRole.tell(p, "unavailable");
                return false;
            }
            ability.setCooldown(1100);
            CharaPackets.play(p, CharaPackets.Scene.LOAD);
            CharaRole.tell(p, "loaded");
            d.publish();
            return true;
        }
        try {
            d.capturing = true;
            var options = TimeRewindOptions.builder().excludeComponent(SREArmorPlayerComponent.KEY)
                    .excludeComponent(SREWeakArmorPlayerComponent.KEY).excludeComponent(SRERoleDataPlayerComponent.KEY)
                    .excludeComponent(SREPlayerPsychoComponent.KEY).excludeComponent(SREAbilityPlayerComponent.KEY).build();
            var snapshot = TimeRewind.capture(p, options);
            var star = new SaveStarEntity(ModEntities.SAVE_STAR, p.level());
            star.place(p);
            if (!p.serverLevel().addFreshEntity(star)) return false;
            d.clearStar();
            if (d.level == 1) d.peaceSaved = true;
            d.star = star;
            d.snapshot = snapshot;
            d.publish();
            p.serverLevel().playSound(null, p.getX(), p.getY(), p.getZ(), CharaSounds.SAVE,
                    net.minecraft.sounds.SoundSource.PLAYERS, 1F, 1F);
            inspect(p);
            return true;
        } catch (RuntimeException | LinkageError e) {
            Noellesroles.LOGGER.warn("Chara SAVE {}", p.getUUID(), e);
            return false;
        } finally {
            d.capturing = false;
        }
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
            int remaining = (int) (d.knifeAt - p.level().getGameTime());
            if (remaining > 0) p.getCooldowns().addCooldown(CharaItems.KNIFE, remaining);
            if (d.slashCooldown > 0) p.getCooldowns().addCooldown(CharaItems.CUT, d.slashCooldown);
            if (d.actAt > p.level().getGameTime()) p.getCooldowns().addCooldown(CharaItems.ACT, (int) (d.actAt - p.level().getGameTime()));
            if (d.mercyAt > p.level().getGameTime()) p.getCooldowns().addCooldown(CharaItems.MERCY, (int) (d.mercyAt - p.level().getGameTime()));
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
