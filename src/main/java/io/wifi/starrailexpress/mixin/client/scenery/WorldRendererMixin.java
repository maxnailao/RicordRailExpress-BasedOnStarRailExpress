package io.wifi.starrailexpress.mixin.client.scenery;

import org.agmas.noellesroles.client.StormClient;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.shaders.FogShape;
import com.mojang.blaze3d.systems.RenderSystem;

import io.wifi.starrailexpress.api.AreasSettings;
import io.wifi.starrailexpress.client.SREClient;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.world.effect.MobEffects;
import org.agmas.noellesroles.client.VerticalLoopingMirrorClient;
import org.agmas.noellesroles.init.ModEffects;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LevelRenderer.class)
public abstract class WorldRendererMixin {

    @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;renderSky(Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;FLnet/minecraft/client/Camera;ZLjava/lang/Runnable;)V"))
    public void tmm$disableSky(LevelRenderer instance, Matrix4f matrix4f, Matrix4f projectionMatrix, float tickDelta,
            Camera camera, boolean thickFog, Runnable fogCallback, Operation<Void> original) {
        if (!SREClient.isTrainMoving())
            original.call(instance, matrix4f, projectionMatrix, tickDelta, camera, thickFog, fogCallback);
    }

    @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/FogRenderer;setupFog(Lnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/FogRenderer$FogMode;FZF)V"))
    public void tmm$applyStormFog(Camera camera, FogRenderer.FogMode fogType, float viewDistance, boolean thickFog,
            float tickDelta, Operation<Void> original) {
        // ── 失明症：纯黑浓雾，优先级最高（覆盖大厅/暴风雪/地图雾）──
        // 雾起止压到极近实现"画面几乎全黑"，探路依赖导盲杖轮廓（无雾线框渲染）。
        // 见 org.agmas.noellesroles.client.blindness 包。
        LocalPlayer blindnessPlayer = Minecraft.getInstance().player;
        if (blindnessPlayer != null && blindnessPlayer.hasEffect(ModEffects.BLINDNESS_SICKNESS)) {
            tmm$doFog(0.05f, 0.35f);
            return;
        }
        if (SREClient.isInLobby) {
            original.call(camera, fogType, viewDistance, thickFog, tickDelta);
            return;
        }
        // ── 垂直无限镜面：镜面底部雾墙（覆盖常规地图雾）──
        if (VerticalLoopingMirrorClient.applyBottomFog(camera)) {
            return;
        }
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null)
            return;

        if (StormClient.blocksSight()) {
            tmm$doFog(1.5f, 9.0f + 3.0f * StormClient.sand());
            return;
        }
        tmm$baseFog(camera, fogType, viewDistance, thickFog, tickDelta, original, player);
        float sand = StormClient.sand();
        float snow = StormClient.snow();
        if (sand == 0 && snow == 0) return;
        float start = RenderSystem.getShaderFogStart();
        float end = RenderSystem.getShaderFogEnd();
        float density = Math.max(sand, snow);
        float targetStart = sand > snow ? Math.min(start, 1.5f) : 0.0f;
        float target = Math.min(end, sand > snow ? 12.0f : StormClient.snowDistance());
        tmm$doFog(start + (targetStart - start) * density, end + (target - end) * density);
    }

    @Unique
    private void tmm$baseFog(Camera camera, FogRenderer.FogMode fogType, float viewDistance, boolean thickFog,
            float tickDelta, Operation<Void> original, LocalPlayer player) {
        if (player.hasEffect(ModEffects.VISION_FOG)) {
            var instance = player.getEffect(ModEffects.VISION_FOG);
            float end = ModEffects.getVisionFogDistance(instance.getAmplifier());
            float start = Math.max(0.0f, end - 2.0f);
            tmm$doFog(start, end);
            return;
        }
        if (SREClient.trainComponent != null && SREClient.trainComponent.isFoggy()
                && SREClient.areaComponent != null && SREClient.areaComponent.areasSettings.fogEnabled
                && SREClient.isTrainMoving()) {

            if (player.hasEffect(ModEffects.OTHERWORLD_AURA)) {
                if (SREClient.gameComponent == null || !SREClient.gameComponent.canUseKillerFeatures(player)) {
                    tmm$doFog(0, 17);
                    return;
                }
            }
            if (player.hasEffect(MobEffects.BLINDNESS)) {
                if (player.hasEffect(ModEffects.TAROT_ASSEMBLY)) {
                    tmm$doFog(0, 20);
                    return;
                }
                tmm$doFog(0, 7);
                return;
            }
            // 如果地图未自定义 fogEnd（仍是默认200），则使用原默认值100
            tmm$doFog(0,
                    SREClient.areaComponent.areasSettings.fogEnd != 200.0f
                            ? SREClient.areaComponent.areasSettings.fogEnd
                            : 100,
                    SREClient.areaComponent.areasSettings.fogShape);
        } else {
            original.call(camera, fogType, viewDistance, thickFog, tickDelta);
        }
    }

    @Unique
    private static void tmm$doFog(float fogStart, float fogEnd) {
        tmm$doFog(fogStart, fogEnd, AreasSettings.FogShape.SPHERE);
    }

    @Unique
    private static void tmm$doFog(float fogStart, float fogEnd, AreasSettings.FogShape fogShape) {
        FogRenderer.FogData fogData = new FogRenderer.FogData(FogRenderer.FogMode.FOG_SKY);

        fogData.start = fogStart;
        fogData.end = fogEnd;

        FogShape shape = FogShape.SPHERE;
        if (AreasSettings.FogShape.CYLINDER.equals(fogShape)) {
            shape = FogShape.CYLINDER;
        }
        fogData.shape = shape;

        RenderSystem.setShaderFogStart(fogData.start);
        RenderSystem.setShaderFogEnd(fogData.end);
        RenderSystem.setShaderFogShape(fogData.shape);
    }

}
