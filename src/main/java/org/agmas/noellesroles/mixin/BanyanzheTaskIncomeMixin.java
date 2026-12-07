package org.agmas.noellesroles.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import io.wifi.starrailexpress.api.RoleMethodDispatcher;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.game.roles.killer.banyanzhe.BanyanzhePlayerComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;

@Mixin(RoleMethodDispatcher.class)
public class BanyanzheTaskIncomeMixin {

    // 这里只过滤杀手共享任务奖励的收款人。扮演者本人的任务奖励由职业回调发放。
    @ModifyExpressionValue(
            method = "callOnFinishQuest(Lnet/minecraft/world/entity/player/Player;Ljava/lang/String;IZ)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;players()Ljava/util/List;"))
    private static List<? extends Player> banyanzhe$filterPassiveIncome(List<? extends Player> players) {
        return players.stream()
                .filter(player -> !BanyanzhePlayerComponent.shouldBlockPassiveIncome(player))
                .toList();
    }
}
