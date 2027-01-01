package org.agmas.noellesroles.game.roles.neutral.chara;

import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import org.agmas.noellesroles.init.ModEntities;

final class CharaSave {
    private CharaSave() {}

    static void register() {
        io.wifi.starrailexpress.event.AfterShieldAllowPlayerDeathWithKiller.EVENT.register(CharaRole.CHARA_REFUSE_PHASE, (victim, killer, reason) -> {
            if (!(victim instanceof ServerPlayer player) || CharaRole.bypassHealth(player, reason)) return true;
            var data = CharaRole.data(player);
            if (!tryAutoRefuse(player, data)) return true;
            if (killer instanceof ServerPlayer attacker && attacker != player)
                CharaPackets.say(attacker, "refuse_attacker");
            CharaReplay.starRefuse(player, killer);
            boolean firstRefuse = !data.refugeeRefuseCommented && !data.refugeeHijack
                    && org.agmas.harpymodloader.component.WorldModifierComponent.KEY.get(player.level()).isModifier(
                            player.getUUID(), pro.fazeclan.river.stupid_express.constants.SEModifiers.REFUGEE);
            if (firstRefuse) data.refugeeRefuseCommented = true;
            data.later(26, () -> CharaPackets.say(player, firstRefuse ? "refugee_self.refuse" : "refuse_after"));
            data.publish();
            return false;
        });
        org.agmas.noellesroles.api.time.TimeRewindEvents.BEFORE_RESTORE.register((player, state) -> {
            var data = CharaRole.data(player);
            if (data == null || !data.restoring) return;
            state.put("Inventory", player.getInventory().save(new net.minecraft.nbt.ListTag()));
            state.putInt("SelectedItemSlot", player.getInventory().selected);
        });
        org.agmas.noellesroles.api.time.TimeRewindEvents.CAPTURE.register((player, tag) -> {
            var data = CharaRole.data(player);
            if (data == null || !data.capturing) return;
            for (var key : new String[]{"AbsorptionAmount", "HurtTime", "Invulnerable", "noellesroles:time_rewind_camera", "noellesroles:time_rewind_vehicle"}) tag.remove(key);
            tag.getList("active_effects", net.minecraft.nbt.Tag.TAG_COMPOUND).removeIf(effect -> {
                String id = ((net.minecraft.nbt.CompoundTag) effect).getString("id");
                return id.endsWith(":invincible") || id.endsWith(":safe_time") || id.equals("minecraft:absorption") || id.equals("minecraft:resistance");
            });
        });
    }

    static boolean canStarEscapeKidnap(ServerPlayer player) {
        var data = CharaRole.data(player);
        return data != null && data.level == 1 && data.star != null && !data.star.isRemoved()
                && data.star.level() == player.level() && data.snapshot != null;
    }

    static boolean canExternalRefuse(ServerPlayer player) {
        return canStarEscapeKidnap(player) && !CharaRole.blocked(player) && CharaRole.data(player).bond == null;
    }

    static boolean tryExternalRefuse(ServerPlayer player, ServerPlayer attacker, String cause) {
        var data = CharaRole.data(player);
        if (!tryAutoRefuse(player, data, true)) return false;
        CharaReplay.starRefuse(player, attacker);
        if (cause.equals("cowboy")) {
            CharaReplay.cross("cowboy_frisk_refuse", player, attacker);
            CharaCrossRole.line(attacker, "cowboy_frisk_refuse_other");
            data.later(26, () -> CharaCrossRole.line(player, "cowboy_frisk_refuse"));
        } else {
            CharaReplay.cross(cause, player, attacker);
            CharaCrossRole.line(attacker, "star_attacker");
            data.later(26, () -> CharaCrossRole.line(player, "star_frisk"));
        }
        data.publish();
        return true;
    }

    static boolean tryVoodooRefuse(ServerPlayer player, ServerPlayer voodoo) {
        var data = CharaRole.data(player);
        if (!tryAutoRefuse(player, data)) return false;
        data.later(26, () -> CharaPackets.say(player, "cross.voodoo_frisk_refuse_chara"));
        data.publish();
        return true;
    }

    private static boolean tryAutoRefuse(ServerPlayer player, CharaRoleData data) {
        return tryAutoRefuse(player, data, false);
    }

    private static boolean tryAutoRefuse(ServerPlayer player, CharaRoleData data, boolean external) {
        if (external ? !canExternalRefuse(player) : !canAutoRefuse(player, data)) return false;
        if (!restore(player, data)) return false;
        long now = player.level().getGameTime();
        data.rescueAt = now + 1200;
        data.safeUntil = now + 51;
        data.clearStar();
        CharaPackets.play(player, CharaPackets.Scene.REFUSE);
        CharaPackets.fx(player, CharaPackets.FxType.REFUSE_3D, player.position().add(0, 1, 0));
        return true;
    }

    static boolean canAutoRefuse(ServerPlayer player, CharaRoleData data) {
        long now = player.level().getGameTime();
        return data != null && data.level == 1 && CharaRole.active(player)
                && GameUtils.isPlayerAliveAndSurvival(player) && data.bond == null
                && now > data.saveExposedUntil && now > data.loadLockUntil && now >= data.rescueAt
                && data.star != null && !data.star.isRemoved() && data.star.level() == player.level() && data.snapshot != null;
    }

    static boolean restore(ServerPlayer player, CharaRoleData data) {
        try {
            data.restoring = true;
            var result = org.agmas.noellesroles.api.time.TimeRewind.restore(player, data.snapshot);
            if (result.failures().stream().anyMatch(f -> f.scope().equals("vanilla") || f.scope().equals("player")))
                return false;
            long now = player.level().getGameTime();
            int knifeRemaining = (int) (data.knifeAt - now);
            if (knifeRemaining > 0) player.getCooldowns().addCooldown(CharaItems.KNIFE, knifeRemaining);
            if (data.actAt > now) player.getCooldowns().addCooldown(CharaItems.ACT, (int) (data.actAt - now));
            CharaRole.soundWorld(player, CharaSounds.LOAD);
            return true;
        } catch (RuntimeException | LinkageError e) {
            org.agmas.noellesroles.Noellesroles.LOGGER.warn("Chara LOAD {}", player.getUUID(), e);
            return false;
        } finally {
            data.restoring = false;
        }
    }

    static boolean use(ServerPlayer player, boolean reset) {
        if (CharaCrossRole.controlled(player)) return false;
        var data = CharaRole.data(player);
        if (data == null || !CharaRole.active(player)) return false;
        if (data.refugeeHijack) {
            CharaPackets.say(player, "hijack_no_save");
            return false;
        }
        var star = data.star;
        long now = player.level().getGameTime();
        if (!reset && star != null && data.loadLockUntil > now) {
            CharaPackets.hud(player, "load_locked", 0xFFD84D, (data.loadLockUntil - now + 19) / 20);
            return false;
        }
        if (data.bond != null) return false;
        if (data.level == 1 && (reset || star == null && data.peaceSaved)) {
            CharaRole.tell(player, data.peaceSaved && star == null ? "peace_spent" : "unavailable");
            return false;
        }
        var ability = SREAbilityPlayerComponent.KEY.get(player);
        if (ability.hasCooldown()) return false;
        if (star != null && !reset) {
            if (star.isRemoved() || star.level() != player.level()) {
                CharaRole.tell(player, "unavailable");
                return false;
            }
            if (star.tickCount < 20) {
                CharaPackets.say(player, "star_hurry");
                return false;
            }
            if (!player.level().noCollision(player, player.getBoundingBox().move(star.position().subtract(player.position())))) {
                CharaRole.tell(player, "unavailable");
                return false;
            }
            if (data.level == 1 && data.snapshot != null) {
                if (!restore(player, data)) return false;
            } else {
                var origin = player.position();
                player.stopRiding();
                player.teleportTo(star.getX(), star.getY(), star.getZ());
                player.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
                player.fallDistance = 0;
                if (data.level >= 2) {
                    player.serverLevel().playSound(player, origin.x, origin.y, origin.z,
                            CharaSounds.TIME_TEAR, SoundSource.PLAYERS, .58F, 1.05F);
                    player.serverLevel().playSound(player, star.getX(), star.getY(), star.getZ(),
                            CharaSounds.TIME_TEAR, SoundSource.PLAYERS, .58F, 1.05F);
                }
            }
            if (data.level == 1) data.clearStar();
            else ability.setCooldown(2000);
            CharaPackets.play(player, CharaPackets.Scene.LOAD);
            CharaRole.tell(player, "loaded");
            if (data.level == 1) CharaPackets.say(player, "load_frisk");
            CharaReplay.starLoad(player);
            data.publish();
            return true;
        }
        var next = new SaveStarEntity(ModEntities.SAVE_STAR, player.level());
        next.place(player);
        if (!player.level().noCollision(player, player.getBoundingBox().move(next.position().subtract(player.position())))) return false;
        org.agmas.noellesroles.api.time.TimeRewindSnapshot snapshot = null;
        if (data.level == 1) {
            try {
                data.capturing = true;
                snapshot = org.agmas.noellesroles.api.time.TimeRewind.capture(player,
                        org.agmas.noellesroles.api.time.TimeRewindOptions.builder()
                        .excludeComponent(io.wifi.starrailexpress.cca.SREArmorPlayerComponent.KEY)
                        .excludeComponent(io.wifi.starrailexpress.cca.SREWeakArmorPlayerComponent.KEY)
                        .excludeComponent(io.wifi.starrailexpress.cca.SRERoleDataPlayerComponent.KEY)
                        .excludeComponent(io.wifi.starrailexpress.cca.SREPlayerPsychoComponent.KEY)
                        .excludeComponent(SREAbilityPlayerComponent.KEY).build());
            } finally {
                data.capturing = false;
            }
        }
        if (!player.serverLevel().addFreshEntity(next)) return false;
        data.clearStar();
        if (data.level == 1) data.peaceSaved = true;
        data.star = next;
        data.snapshot = snapshot;
        data.publish();
        player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(), CharaSounds.SAVE,
                SoundSource.PLAYERS, 1F, 1F);
        CharaReplay.starPlace(player);
        if (!data.refugeeSaveCommented && !data.refugeeHijack
                && org.agmas.harpymodloader.component.WorldModifierComponent.KEY.get(player.level()).isModifier(
                        player.getUUID(), pro.fazeclan.river.stupid_express.constants.SEModifiers.REFUGEE)) {
            data.refugeeSaveCommented = true;
            String key = data.level == 1 ? "refugee_self.save_frisk" : "refugee_self.save_chara";
            data.later(30, () -> CharaPackets.say(player, key));
        }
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
}
