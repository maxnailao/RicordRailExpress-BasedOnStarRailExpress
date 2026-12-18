package io.wifi.starrailexpress.mixin.compat.handheldmoon;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 修复 HandheldMoon (1.0.0 / 1.1.0) 与 TaCZ 同时加载时的启动崩溃：
 * {@code TaczCompat.init()} 在检测到 {@code tacz} 模组后会向注册表注册非法大写路径
 * {@code handheldmoon:poweredMoonlightLamp}，触发 MC 1.21.1 的
 * {@code ResourceLocationException}。
 * <p>
 * 在 {@code HEAD} 取消 {@code init()} 后，{@code TaczCompat.INSTALLED} 保持 {@code false}，
 * HandheldMoon 自身手电筒与满月灯功能完全不受影响，所有 TaCZ 联动入口均安全返回默认值。
 */
@Pseudo
@Mixin(targets = "com.sighs.handheldmoon.compat.tacz.TaczCompat", remap = false)
public abstract class HandheldMoonTaczCompatMixin {

    @Inject(method = "init", at = @At("HEAD"), cancellable = true, require = 0)
    private static void rre$skipBrokenTaczCompatInit(CallbackInfo ci) {
        ci.cancel();
    }
}
