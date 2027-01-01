package io.wifi.starrailexpress.mixin.compat.tacz;

import com.tacz.guns.api.entity.ShootResult;
import com.tacz.guns.entity.shooter.LivingEntityShoot;
import io.wifi.starrailexpress.compat.tacz.TaczSwayAimServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.Supplier;

/**
 * 服务端 XM-20 开火方向晃动同步：
 * 若客户端在开火瞬间上报了倍镜实时晃动角，则替换本次射击的 {@code pitch / yaw} Supplier，
 * 使物理弹丸与 3D 弹道均射向晃动后的倍镜十字中心（而非固定在未晃动的视角中心）。
 * 仅在安装 TaCZ 时由 {@code SREMixinPlugin} 加载。
 */
@Mixin(value = LivingEntityShoot.class, remap = false)
public abstract class TaczLivingEntityShootMixin {

    @Shadow
    @Final
    private LivingEntity shooter;

    @ModifyVariable(
            method = "shoot(Ljava/util/function/Supplier;Ljava/util/function/Supplier;JFZ)Lcom/tacz/guns/api/entity/ShootResult;",
            at = @At("HEAD"),
            argsOnly = true,
            ordinal = 0
    )
    private Supplier<Float> rre$overrideSwayPitch(Supplier<Float> original) {
        if (this.shooter instanceof ServerPlayer sp) {
            TaczSwayAimServer.SwayAim aim = TaczSwayAimServer.getOrBeginShot(sp);
            if (aim != null) {
                return aim::pitch;
            }
        }
        return original;
    }

    @ModifyVariable(
            method = "shoot(Ljava/util/function/Supplier;Ljava/util/function/Supplier;JFZ)Lcom/tacz/guns/api/entity/ShootResult;",
            at = @At("HEAD"),
            argsOnly = true,
            ordinal = 1
    )
    private Supplier<Float> rre$overrideSwayYaw(Supplier<Float> original) {
        if (this.shooter instanceof ServerPlayer sp) {
            TaczSwayAimServer.SwayAim aim = TaczSwayAimServer.getOrBeginShot(sp);
            if (aim != null) {
                return aim::yaw;
            }
        }
        return original;
    }

    @Inject(
            method = "shoot(Ljava/util/function/Supplier;Ljava/util/function/Supplier;JFZ)Lcom/tacz/guns/api/entity/ShootResult;",
            at = @At("RETURN")
    )
    private void rre$endSwayAimShot(
            Supplier<Float> pitch, Supplier<Float> yaw, long timestamp, float chargeProgress, boolean checkCharge,
            CallbackInfoReturnable<ShootResult> cir) {
        TaczSwayAimServer.endShot();
    }
}
