package io.wifi.starrailexpress.mixin.compat.tacz;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** TaCZ 左轮皮肤只在射手自己的客户端替换普通枪声。旧版 TaCZ 没有该皮肤类。 */
@Pseudo
@Mixin(targets = "com.tacz.guns.rreskin.client.RreRevolverGunshotSound", remap = false)
public abstract class TaczRevolverGunshotMixin {
    // 保留第三人称开火动作，在 TaCZ 读取本机枪声模式前退出。返回 null 表示继续播放原声。
    @Inject(method = "observeAndReplace", at = @At(value = "INVOKE",
            target = "Lcom/tacz/guns/rreskin/client/RreRevolverThirdPersonPose;recordShot(Lnet/minecraft/world/entity/LivingEntity;)V",
            shift = At.Shift.AFTER), cancellable = true, remap = false, require = 0)
    private static void rre$keepRemoteRevolverSound(CallbackInfoReturnable<SoundInstance> cir,
                                                    @Local Player shooter) {
        if (shooter != Minecraft.getInstance().player) {
            cir.setReturnValue(null);
        }
    }
}
