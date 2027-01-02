package org.agmas.noellesroles.game.roles.neutral.chara;

import org.agmas.noellesroles.game.roles.neutral.wanghun.WraithStashManager;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import org.agmas.noellesroles.init.ModEntities;
import org.agmas.noellesroles.game.roles.neutral.pelican.PelicanManager;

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
            if (!org.agmas.noellesroles.content.item.HandCuffsItem.hasHandCuff(player))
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
        return data != null && data.level == 1 && usableStar(player, data);
    }

    static boolean canExternalRefuse(ServerPlayer player) {
        return canStarEscapeKidnap(player) && !CharaRole.blocked(player) && CharaRole.data(player).bond == null;
    }

    static boolean tryExternalRefuse(ServerPlayer player, ServerPlayer attacker, String cause) {
        var data = CharaRole.data(player);
        if (PelicanManager.isStashed(player) && (!cause.equals("digest") || !PelicanManager.isStashedAlive(player))) return false;
        if (!tryAutoRefuse(player, data, true)) return false;
        CharaReplay.starRefuse(player, attacker);
        String key = cause.equals("cowboy") ? "cowboy_frisk_refuse" : cause;
        CharaReplay.cross(key, player, attacker);
        if (cause.equals("cowboy") || cause.startsWith("wanghun_")) {
            CharaCrossRole.line(attacker, key + "_other");
            data.later(26, () -> CharaCrossRole.line(player, key));
        } else {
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
        var witness = data.restraint.witness(player);
        if (!restore(player, data)) return false;
        if (PelicanManager.isStashed(player)) PelicanManager.releasePlayer(player);
        data.restraint.refused(player, data, witness);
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
        return data != null && data.level == 1 && CharaRole.loadAllowed(player, false)
                && GameUtils.isPlayerAliveAndSurvival(player) && data.bond == null
                && now > data.saveExposedUntil && now >= data.loadLockUntil && now >= data.rescueAt
                && usableStar(player, data);
    }

    static boolean usableStar(ServerPlayer player, CharaRoleData data) {
        var star = data.star;
        if (star == null || star.isRemoved() || star.level() != player.level()
                || data.level == 1 && data.snapshot == null) return false;
        return clearDestination(player, star);
    }

    private static boolean clearDestination(ServerPlayer player, SaveStarEntity star) {
        // 腹中旁观或潜行时的碰撞箱不能代表落地后站立所需的空间。
        var box = player.getDimensions(net.minecraft.world.entity.Pose.STANDING).makeBoundingBox(star.position());
        return player.level().getWorldBorder().isWithinBounds(box) && player.level().noCollision(player, box);
    }

    static boolean restore(ServerPlayer player, CharaRoleData data) {
        if (data == null || data.restoring || data.snapshot == null || !usableStar(player, data)) return false;
        try {
            data.restoring = true;
            var result = org.agmas.noellesroles.api.time.TimeRewind.restore(player, data.snapshot);
            if (result.failures().stream().anyMatch(f -> f.scope().equals("vanilla") || f.scope().equals("player")))
                return false;
            long now = player.level().getGameTime();
            // 职业状态不回溯。清掉存档时已存在、如今已结束的物品冷却，并补回存档后产生的冷却。
            syncCooldown(player, CharaItems.KNIFE, data.knifeAt - now);
            syncCooldown(player, CharaItems.ACT, data.actAt - now);
            syncCooldown(player, CharaItems.MERCY, data.mercyAt - now);
            CharaRole.soundWorld(player, CharaSounds.LOAD);
            return true;
        } catch (RuntimeException | LinkageError e) {
            org.agmas.noellesroles.Noellesroles.LOGGER.warn("Chara LOAD {}", player.getUUID(), e);
            return false;
        } finally {
            data.restoring = false;
        }
    }

    private static void syncCooldown(ServerPlayer player, net.minecraft.world.item.Item item, long remaining) {
        var cooldowns = player.getCooldowns();
        if (remaining > 0) cooldowns.addCooldown(item, (int) remaining);
        else if (cooldowns.isOnCooldown(item)) cooldowns.removeCooldown(item);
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
        if (star != null && !reset) return load(player, data, false);
        return place(player, data);
    }

    static boolean load(ServerPlayer player, CharaRoleData data, boolean restrained) {
        var star = data.star;
        var ability = SREAbilityPlayerComponent.KEY.get(player);
        var holder = WraithStashManager.owner(player.getUUID());
        boolean belly = holder != null || PelicanManager.isStashed(player);
        if (holder != null && (!restrained || data.level >= 19 || holder.finishing || !holder.secondPhase()
                || CharaCrossRole.escapedWanghun(player))) return false;
        if (star == null || data.restoring || data.bond != null || data.refugeeHijack || ability.hasCooldown()
                || data.loadLockUntil > player.level().getGameTime() || CharaCrossRole.controlled(player)
                || !(restrained ? CharaRole.loadAllowed(player, belly) : CharaRole.active(player))) return false;
        if (!usableStar(player, data)) {
            CharaRole.tell(player, "unavailable");
            return false;
        }
        if (star.tickCount < 20) {
            CharaPackets.say(player, "star_hurry");
            return false;
        }
        var witness = data.restraint.witness(player);
        var captor = holder == null && belly
                ? player.serverLevel().getPlayerByUUID(PelicanManager.getPelicanForStashed(player.getUUID())) : null;
        var origin = player.position();
        var starPos = star.position();
        if (holder != null) WraithStashManager.release(holder, player, starPos, false);
        if (data.level == 1) {
            if (!restore(player, data) && holder == null) return false;
        } else {
            player.serverLevel().playSound(player, origin.x, origin.y, origin.z,
                    CharaSounds.TIME_TEAR, SoundSource.PLAYERS, .58F, 1.05F);
            player.serverLevel().playSound(player, star.getX(), star.getY(), star.getZ(),
                    CharaSounds.TIME_TEAR, SoundSource.PLAYERS, .58F, 1.05F);
        }
        if (data.level != 1 || holder != null) {
            // 释放时会寻找附近的实心地面，最终落点以已通过碰撞校验的星为准。
            player.stopRiding();
            player.teleportTo(starPos.x, starPos.y, starPos.z);
            player.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
            player.fallDistance = 0;
        }
        if (holder != null) CharaCrossRole.escapeWanghun(player, (ServerPlayer) holder.getPlayer(), data);
        else {
            if (belly) PelicanManager.releasePlayer(player);
            if (restrained) data.restraint.loaded(player, data, witness, captor);
        }
        if (data.level == 1) data.clearStar();
        else ability.setCooldown(2000);
        CharaPackets.play(player, CharaPackets.Scene.LOAD);
        CharaRole.tell(player, "loaded");
        if (!restrained && data.level == 1) CharaPackets.say(player, "load_frisk");
        data.successfulLoads++;
        CharaReplay.starLoad(player);
        data.publish();
        return true;
    }

    private static boolean place(ServerPlayer player, CharaRoleData data) {
        var next = new SaveStarEntity(ModEntities.SAVE_STAR, player.level());
        next.place(player);
        if (!clearDestination(player, next)) return false;
        org.agmas.noellesroles.api.time.TimeRewindSnapshot snapshot = null;
        if (data.level == 1) {
            try {
                data.capturing = true;
                snapshot = org.agmas.noellesroles.api.time.TimeRewind.capture(player,
                        org.agmas.noellesroles.api.time.TimeRewindOptions.builder()
                        .excludeComponent(io.wifi.starrailexpress.cca.ExtraSlotComponent.KEY)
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
