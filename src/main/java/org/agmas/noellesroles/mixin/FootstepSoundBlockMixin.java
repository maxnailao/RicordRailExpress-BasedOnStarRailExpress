package org.agmas.noellesroles.mixin;

import io.wifi.starrailexpress.SRE;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import org.agmas.noellesroles.init.ModEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 组合方块的脚步由 Player 单独处理，按发声者拦截，避免误消附近的技能声。 */
@Mixin(Player.class)
public class FootstepSoundBlockMixin {

    @Inject(method = "playStepSound", at = @At("HEAD"), cancellable = true)
    private void noe$blockPlayerStepSound(BlockPos pos, BlockState state, CallbackInfo ci) {
        if (SRE.isLobby) {
            return;
        }
        if (hasSilentEffect((Player) (Object) this)) {
            ci.cancel();
        }
    }

    private static boolean hasSilentEffect(Player player) {
        return player.hasEffect(ModEffects.FOOTSTEP_VANISH)
                || player.hasEffect(ModEffects.JINGMOQIANXING)
                || player.hasEffect(ModEffects.JINGBU);
    }
}
