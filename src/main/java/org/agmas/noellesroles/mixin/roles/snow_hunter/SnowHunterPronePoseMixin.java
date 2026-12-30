package org.agmas.noellesroles.mixin.roles.snow_hunter;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.init.ModEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 雪原猎手「狙击姿态」趴下物理与姿态控制（服务端 + 客户端同步生效）：
 * <ul>
 *   <li>强制 {@link Pose#SWIMMING} 趴姿（真实 0.6x0.6 碰撞箱与低位视角）</li>
 *   <li>狙击姿态下禁止跳跃，防止伏地状态原地起跳破坏动作与掩体判定</li>
 * </ul>
 */
@Mixin(Player.class)
public abstract class SnowHunterPronePoseMixin {

    @Unique
    private static boolean noellesroles$isSnowHunterSniperStance(Player player) {
        if (player == null || player.level() == null || !GameUtils.isPlayerAliveAndSurvival(player)) {
            return false;
        }
        var gameOpt = SREGameWorldComponent.KEY.maybeGet(player.level());
        if (gameOpt.isEmpty() || !gameOpt.get().isRunning() || !gameOpt.get().isRole(player, ModRoles.SNOW_HUNTER)) {
            return false;
        }
        var compOpt = ModComponents.SNOW_HUNTER.maybeGet(player);
        return compOpt.isPresent() && compOpt.get().isSniperStance();
    }

    @Inject(method = "updatePlayerPose", at = @At("HEAD"), cancellable = true)
    private void noellesroles$forceSnowHunterPronePose(CallbackInfo ci) {
        Player player = (Player) (Object) this;
        if (player.hasEffect(ModEffects.DOG_DOWN) || noellesroles$isSnowHunterSniperStance(player)) {
            player.setPose(Pose.SWIMMING);
            ci.cancel();
        }
    }

    @Inject(method = "jumpFromGround", at = @At("HEAD"), cancellable = true)
    private void noellesroles$blockJumpInSniperStance(CallbackInfo ci) {
        Player player = (Player) (Object) this;
        if (player.hasEffect(ModEffects.DOG_DOWN) || noellesroles$isSnowHunterSniperStance(player)) {
            ci.cancel();
        }
    }
}
