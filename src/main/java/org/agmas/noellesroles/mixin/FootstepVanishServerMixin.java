package org.agmas.noellesroles.mixin;

import io.wifi.starrailexpress.SRE;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.init.ModEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 服务端级别的声音拦截：当玩家拥有 {@link ModEffects#FOOTSTEP_VANISH}、
 * {@link ModEffects#JINGMOQIANXING} 或 {@link ModEffects#JINGBU} 效果时，
 * 阻止该玩家产生的所有声音被广播给其他客户端。
 * <p>
 * 参考 {@code GhostSoundMixin}（拦截小透明的所有声音广播）。
 * 与 {@code FootstepVanishMixin}（客户端 Entity.playStepSound 拦截）配合，
 * 确保脚步声在服务端和客户端两侧都被正确屏蔽。
 */
@Mixin(ServerLevel.class)
public class FootstepVanishServerMixin {

    /**
     * 原实现检查的是 {@code playSeededSound} 的第一个 {@link Player} 参数，但该参数是
     * 「不需要听到声音的玩家（except）」，玩家脚步调用 {@code Entity#playSound} 时它恒为
     * {@code null}，所以静步从未真正拦住过别人的脚步广播。
     *
     * <p>坐标版 {@code playSeededSound} 不携带发声实体，这里改为按「声音坐标 1 格内是否有
     * 带静步效果的玩家」判定。脚步声音就在玩家脚下，因此能稳定命中；同时只处理
     * {@link SoundSource#PLAYERS}，不会误伤方块/环境音。</p>
     */
    @Inject(method = "playSeededSound(Lnet/minecraft/world/entity/player/Player;DDDLnet/minecraft/core/Holder;Lnet/minecraft/sounds/SoundSource;FFJ)V", at = @At("HEAD"), cancellable = true)
    private void noe$blockSoundForFootstepVanish(Player except, double x, double y, double z,
                                                  Holder<SoundEvent> sound, SoundSource category,
                                                  float volume, float pitch, long seed,
                                                  CallbackInfo ci) {
        if (SRE.isLobby) return;
        if (category != SoundSource.PLAYERS) return;
        ServerLevel level = (ServerLevel) (Object) this;
        for (Player player : level.players()) {
            if (player.distanceToSqr(x, y, z) > 0.25D) {
                continue;
            }
            if (player.hasEffect(ModEffects.FOOTSTEP_VANISH)
                    || player.hasEffect(ModEffects.JINGMOQIANXING)
                    || player.hasEffect(ModEffects.JINGBU)) {
                ci.cancel();
                return;
            }
        }
    }
}
