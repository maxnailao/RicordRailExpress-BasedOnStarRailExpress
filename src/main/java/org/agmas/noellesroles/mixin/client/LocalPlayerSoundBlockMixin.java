package org.agmas.noellesroles.mixin.client;

import io.wifi.starrailexpress.SRE;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.sounds.SoundEvent;
import org.agmas.noellesroles.init.ModEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 本地玩家重写了 {@code Player#playSound}，直接调用 {@code level.playLocalSound}，
 * 会绕过 {@code Player}/{@code Entity} 上的静步拦截（例如踩到组合方块时的
 * playCombinationStepSounds / playMuffledStepSound）。这里单独补一层客户端拦截。
 */
@Mixin(LocalPlayer.class)
public class LocalPlayerSoundBlockMixin {

    @Inject(method = "playSound(Lnet/minecraft/sounds/SoundEvent;FF)V", at = @At("HEAD"), cancellable = true)
    private void noe$blockLocalPlayerSound(SoundEvent sound, float volume, float pitch, CallbackInfo ci) {
        if (SRE.isLobby) {
            return;
        }
        LocalPlayer player = (LocalPlayer) (Object) this;
        if (player.hasEffect(ModEffects.FOOTSTEP_VANISH)
                || player.hasEffect(ModEffects.JINGMOQIANXING)
                || player.hasEffect(ModEffects.JINGBU)) {
            ci.cancel();
        }
    }
}
