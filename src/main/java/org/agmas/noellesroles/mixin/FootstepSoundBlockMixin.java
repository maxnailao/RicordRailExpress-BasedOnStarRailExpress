package org.agmas.noellesroles.mixin;

import io.wifi.starrailexpress.SRE;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import org.agmas.noellesroles.init.ModEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 拦截 {@code Player#playStepSound} 与 {@code Player#playSound} 以屏蔽静步类效果玩家的声音。
 *
 * <p>注意：原实现挂在 {@code Entity#playSound} 上，但 {@link Player} 重写了
 * {@code playSound(SoundEvent, float, float)}，实际调用会走 Player 的版本，
 * Entity 上的注入根本不会命中。这里同时挂到 {@link Player} 的
 * {@code playStepSound}（脚步入口）和 {@code playSound}（所有声音入口）。</p>
 *
 * <p>客户端取消本地播放；服务端取消后不会再向其他玩家广播该声音。
 * 与 {@code FootstepVanishServerMixin}（坐标兜底）、
 * {@code PresenceFootstepsSoundBlockMixin}（PresenceFootsteps 自定义脚步）配合。</p>
 */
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

    @Inject(method = "playSound(Lnet/minecraft/sounds/SoundEvent;FF)V", at = @At("HEAD"), cancellable = true)
    private void noe$blockFootstepSound(SoundEvent sound, float volume, float pitch, CallbackInfo ci) {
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
