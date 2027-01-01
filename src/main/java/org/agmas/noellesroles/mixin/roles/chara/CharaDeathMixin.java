package org.agmas.noellesroles.mixin.roles.chara;

import io.wifi.starrailexpress.api.GameMode;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaSpectators;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameMode.class)
abstract class CharaDeathMixin {
    // 免死、替身等均已结算。普通死亡事件晚于旁观模式包，可能先显示一帧职业。
    @Inject(method = "killPlayer", remap = false, at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/server/level/ServerPlayer;setGameMode(Lnet/minecraft/world/level/GameType;)Z"))
    private void chara$beforeSpectating(Player victim, boolean body, Player killer, ResourceLocation reason,
                                        boolean forced, CallbackInfo ci) {
        if (victim instanceof ServerPlayer player) CharaSpectators.beforeSpectating(player);
    }
}
