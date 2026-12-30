package org.agmas.noellesroles.mixin.roles.kidnapper;

import org.agmas.noellesroles.game.roles.neutral.chara.CharaCrossRole;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.game.roles.neutral.kidnapper.KidnapperPlayerComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 绑匪审判阶段：任何击杀（枪杀/刀杀）都不致死，
 * 改为「受害者被传送回自己的房间并捆绑」。
 * force=true 的强制击杀（游戏重置/管理员清理）不做拦截。
 */
@Mixin(GameUtils.class)
public class KidnapperKillMixin {

    @Inject(method = "killPlayer(Lnet/minecraft/world/entity/player/Player;ZLnet/minecraft/world/entity/player/Player;Lnet/minecraft/resources/ResourceLocation;Z)V", at = @At("HEAD"), cancellable = true)
    private static void onKidnapperKill(Player victim, boolean spawnBody, Player killer,
                                        ResourceLocation identifier, boolean force, CallbackInfo ci) {
        if (killer == null || victim == null || force)
            return;
        if (!(killer instanceof ServerPlayer killerSp) || !(victim instanceof ServerPlayer victimSp))
            return;
        if (!KidnapperPlayerComponent.isJudgmentPhase(killer))
            return;
        if (!GameUtils.isPlayerAliveAndSurvival(victimSp))
            return;

        if (CharaCrossRole.isChara(victim)) return;
        KidnapperPlayerComponent.captureJudgment(killerSp, victimSp);
        ci.cancel();
    }
}
