package org.agmas.noellesroles.mixin.client.roles.steve;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.level.GameType;
import org.agmas.noellesroles.game.roles.innocence.steve.SteveRole;
import org.agmas.noellesroles.init.ModItems;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(MultiPlayerGameMode.class)
public abstract class StevePickaxeMixin {
    /** 冒险模式的提前返回在 Fabric 方块攻击事件之前。只放行本次点击，实际破坏由 SteveMining 处理。 */
    @ModifyExpressionValue(method = "startDestroyBlock", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;blockActionRestricted(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/GameType;)Z"))
    private boolean steve$allowPickaxeClick(boolean restricted) {
        if (!restricted) return false;
        var client = Minecraft.getInstance();
        var player = client.player;
        return player == null || client.gameMode == null || client.gameMode.getPlayerMode() != GameType.ADVENTURE
                || !player.getMainHandItem().is(ModItems.STEVE_PICKAXE) || !SteveRole.canUse(player);
    }
}
