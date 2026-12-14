package org.agmas.noellesroles.mixin.roles.cowboy;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.wifi.starrailexpress.cca.SREWorldBlackoutComponent;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.game.roles.vigilante.cowboy.CowboyDuelManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SREWorldBlackoutComponent.class)
public abstract class CowboyDuelBlackoutMixin {
    // 在职业免疫判断前跳过参赛者，避免关灯扣除慈善家的声望。
    @WrapOperation(method = "playBlackoutSound(Lnet/minecraft/core/BlockPos;I)V",
            at = @At(value = "INVOKE", target = "Lio/wifi/starrailexpress/game/GameUtils;isPlayerAliveAndSurvival(Lnet/minecraft/world/entity/player/Player;)Z"))
    private boolean noellesroles$outsideDuel(Player player, Operation<Boolean> original) {
        return !CowboyDuelManager.isInDuel(player.getUUID()) && original.call(player);
    }
}
