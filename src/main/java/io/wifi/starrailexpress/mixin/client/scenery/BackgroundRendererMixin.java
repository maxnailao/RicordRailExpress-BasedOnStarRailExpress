package io.wifi.starrailexpress.mixin.client.scenery;

import org.agmas.noellesroles.client.StormClient;
import org.agmas.noellesroles.game.apocalypse.client.Act2WorldEasterEgg;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import io.wifi.starrailexpress.client.SREClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.util.CubicSampler;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.init.ModEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.awt.Color;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FogRenderer.class)
public class BackgroundRendererMixin {
    @WrapOperation(method = "setupColor", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/CubicSampler;gaussianSampleVec3(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/util/CubicSampler$Vec3Fetcher;)Lnet/minecraft/world/phys/Vec3;"))
    private static Vec3 tmm$overrideFogColor(Vec3 pos, CubicSampler.Vec3Fetcher rgbFetcher, Operation<Vec3> original, @Local(argsOnly = true) ClientLevel world) {
        // ── 失明症雾颜色：纯黑，优先级最高 ──
        LocalPlayer blindnessPlayer = Minecraft.getInstance().player;
        if (blindnessPlayer != null && blindnessPlayer.hasEffect(ModEffects.BLINDNESS_SICKNESS)) {
            return Vec3.ZERO;
        }
        if (SREClient.isTrainMoving() && world.getDayTime() == 18000) {
            Color color = new Color(0xE406060B, true);
            return new Vec3(color.getRed() / 255f, color.getGreen() / 255f, color.getBlue() / 255f);
        }

        return original.call(pos, rgbFetcher);
    }

    @Shadow private static float fogRed;
    @Shadow private static float fogGreen;
    @Shadow private static float fogBlue;

    // 原版失明在采样后还会压暗颜色，室外风沙须在最后混色。
    @Inject(method = "setupColor", at = @At("RETURN"))
    private static void sre$stormColor(CallbackInfo ci) {
        var player = Minecraft.getInstance().player;
        float sand = StormClient.sand() * .78f;
        float snow = StormClient.snow() * .90f;
        if (player == null || player.hasEffect(ModEffects.BLINDNESS_SICKNESS)) return;
        if (sand == 0 && snow == 0) {
            float twilight = Act2WorldEasterEgg.fogTintStrength();
            if (twilight <= 0) return;
            fogRed = Mth.lerp(twilight, fogRed, .72f);
            fogGreen = Mth.lerp(twilight, fogGreen, .43f);
            fogBlue = Mth.lerp(twilight, fogBlue, .24f);
            RenderSystem.clearColor(fogRed, fogGreen, fogBlue, 0);
            return;
        }
        fogRed = Mth.lerp(sand, Mth.lerp(snow, fogRed, .78f), .83f);
        fogGreen = Mth.lerp(sand, Mth.lerp(snow, fogGreen, .85f), .64f);
        fogBlue = Mth.lerp(sand, Mth.lerp(snow, fogBlue, .95f), .39f);
        RenderSystem.clearColor(fogRed, fogGreen, fogBlue, 0);
    }
}
