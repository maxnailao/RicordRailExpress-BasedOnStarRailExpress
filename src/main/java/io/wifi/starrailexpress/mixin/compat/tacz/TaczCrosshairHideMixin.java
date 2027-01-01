package io.wifi.starrailexpress.mixin.compat.tacz;

import com.tacz.guns.client.event.RenderCrosshairEvent;
import io.wifi.starrailexpress.compat.tacz.TaczXm20Compat;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import com.mojang.blaze3d.platform.Window;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 手持 XM-20 时隐藏 TaCZ 自带腰射准星（保留命中反馈 {@code renderHitMarker}）。
 * 仅在安装 TaCZ 时由 {@code SREMixinPlugin} 加载。
 */
@Environment(EnvType.CLIENT)
@Mixin(value = RenderCrosshairEvent.class, remap = false)
public abstract class TaczCrosshairHideMixin {

    @Inject(method = "renderCrosshair", at = @At("HEAD"), cancellable = true)
    private static void rre$hideXm20Crosshair(GuiGraphics graphics, Window window, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.player != null && TaczXm20Compat.isXm20Any(mc.player.getMainHandItem())) {
            ci.cancel();
        }
    }
}
