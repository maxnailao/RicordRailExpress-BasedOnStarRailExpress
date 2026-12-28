package org.agmas.noellesroles.game.roles.neutral.chara;

import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import org.agmas.noellesroles.init.ModEntities;

final class CharaSave {
    private CharaSave() {}

    static boolean use(ServerPlayer player, boolean reset) {
        var data = CharaRole.data(player);
        if (data == null || !CharaRole.active(player)) return false;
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
            player.stopRiding();
            player.teleportTo(star.getX(), star.getY(), star.getZ());
            player.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
            player.fallDistance = 0;
            if (data.level == 1) data.clearStar();
            else ability.setCooldown(900);
            CharaPackets.play(player, CharaPackets.Scene.LOAD);
            CharaRole.tell(player, "loaded");
            data.publish();
            return true;
        }
        var next = new SaveStarEntity(ModEntities.SAVE_STAR, player.level());
        next.place(player);
        if (!player.serverLevel().addFreshEntity(next)) return false;
        data.clearStar();
        if (data.level == 1) data.peaceSaved = true;
        data.star = next;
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
}
