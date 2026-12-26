package org.agmas.noellesroles.mixin.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.apocalypse.client.Act2WorldEasterEgg;
import org.agmas.noellesroles.game.apocalypse.client.SeventhSealVoteHud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClientLevel.class)
public abstract class SeventhSealSkyMixin {
    @Inject(method = "getSkyColor", at = @At("RETURN"), cancellable = true)
    private void seventh$sky(CallbackInfoReturnable<Vec3> cir) {
        float p = SeventhSealVoteHud.sunrise();
        if (p > 0) {
            // 三段式日出天色：紫金暮曙 → 炽橙朝霞 → 璀璨圣白晨曦
            Vec3 base = cir.getReturnValue();
            Vec3 dusk = new Vec3(0.58, 0.30, 0.56);
            Vec3 amber = new Vec3(1.00, 0.58, 0.34);
            Vec3 dawn = new Vec3(1.00, 0.90, 0.74);
            Vec3 target = p < 0.45f
                    ? dusk.lerp(amber, p / 0.45f)
                    : amber.lerp(dawn, (p - 0.45f) / 0.55f);
            cir.setReturnValue(base.lerp(target, Mth.clamp(p * 1.15f, 0f, 1f)));
            return;
        }
        float ashSky = SeventhSealVoteHud.ashSkyStrength();
        if (ashSky > 0) {
            // 灰烬终局与血战：深渊血烬暗红天穹
            cir.setReturnValue(cir.getReturnValue().lerp(new Vec3(0.24, 0.032, 0.055), ashSky));
            return;
        }
        float silentSky = SeventhSealVoteHud.silentSkyStrength();
        if (silentSky > 0) {
            // 天上寂静：银蓝星夜苍穹
            cir.setReturnValue(cir.getReturnValue().lerp(new Vec3(0.08, 0.13, 0.25), silentSky));
            return;
        }
        float twilight = Act2WorldEasterEgg.skyTintStrength();
        if (twilight > 0) {
            cir.setReturnValue(cir.getReturnValue().lerp(new Vec3(0.38, 0.10, 0.26), twilight));
        }
    }

    @Inject(method = "getSkyDarken", at = @At("RETURN"), cancellable = true)
    private void seventh$light(CallbackInfoReturnable<Float> cir) {
        float p = SeventhSealVoteHud.sunrise();
        if (p > 0) {
            cir.setReturnValue(Mth.lerp(p, cir.getReturnValue(), 1f));
            return;
        }
        float ashSky = SeventhSealVoteHud.ashSkyStrength();
        if (ashSky > 0) {
            cir.setReturnValue(Mth.lerp(ashSky * 0.55f, cir.getReturnValue(), 0.24f));
        }
    }
}
