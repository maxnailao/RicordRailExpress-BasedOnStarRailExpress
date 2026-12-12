package org.agmas.noellesroles.mixin.roles.cowboy;

import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.game.roles.vigilante.cowboy.CowboyDuelManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Set;

/** 场地在列车外，越界检查会强制判死。其它强制结算必须先还原背包和位置。 */
@Mixin(GameUtils.class)
public abstract class CowboyDuelDeathImmunityMixin {

    /** 决斗领域内应被免疫的「环境 / 区域判定」死因（与咒术师领域保持同一口径）。 */
    private static final Set<ResourceLocation> DUEL_IMMUNE = Set.of(
            GameConstants.DeathReasons.FELL_OUT_OF_TRAIN,
            GameConstants.DeathReasons.CANNOT_SWIM,
            GameConstants.DeathReasons.LAVA);

    @Inject(method = "killPlayer(Lnet/minecraft/world/entity/player/Player;Z"
            + "Lnet/minecraft/world/entity/player/Player;"
            + "Lnet/minecraft/resources/ResourceLocation;Z)V",
            at = @At("HEAD"), cancellable = true)
    private static void noellesroles$cowboyDuelEnvironmentImmunity(
            Player victim, boolean spawnBody, Player killer,
            ResourceLocation deathReason, boolean forceDeath, CallbackInfo ci) {
        if (deathReason == null || victim == null) {
            return;
        }
        if (!forceDeath && (CowboyDuelManager.isProtected(victim) || CowboyDuelManager.isProtected(killer))) {
            ci.cancel();
        } else if (CowboyDuelManager.isProtected(victim) && DUEL_IMMUNE.contains(deathReason)) {
            ci.cancel();
        } else if (CowboyDuelManager.isInDuel(victim.getUUID())) {
            CowboyDuelManager.endArena();
        }
    }
}
