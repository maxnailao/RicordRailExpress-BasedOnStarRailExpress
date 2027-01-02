package org.agmas.noellesroles.mixin.client.roles.wanghun;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.client.gui.HudMoodRenderer;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.roles.neutral.wanghun.WanghunRole;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 使用既有 HUD 与职业百科图标入口，核心资源选择器保持原文件。 */
@Mixin(HudMoodRenderer.class)
public abstract class WanghunMoodFlagMixin {
    @Inject(method = "getMoodIconByTeam", at = @At("HEAD"), cancellable = true, remap = false)
    private static void wanghun$flag(SRERole role, CallbackInfoReturnable<ResourceLocation> ci) {
        if (role instanceof WanghunRole) ci.setReturnValue(Noellesroles.id("hud/mood_wanghun"));
    }
}
