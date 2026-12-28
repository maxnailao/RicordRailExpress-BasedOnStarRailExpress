package io.wifi.starrailexpress.mixin.client.ui;

import org.agmas.noellesroles.game.roles.neutral.chara.client.CharaHud;
import org.agmas.noellesroles.client.StormClient;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.doctor4t.ratatouille.client.lib.render.helpers.Easing;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.client.ReporterTerminalClient;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.SansRenderer;
import io.wifi.starrailexpress.client.StaminaRenderer;
import io.wifi.starrailexpress.client.StatusBarHUD;
import io.wifi.starrailexpress.client.gui.CrosshairRenderer;
import io.wifi.starrailexpress.client.gui.OpeningPresentationCoordinator;
import io.wifi.starrailexpress.client.gui.settlement.RoundSettlementClient;
import io.wifi.starrailexpress.client.ui.CinemaWorldTransition;
import io.wifi.starrailexpress.client.hud.HeldItemTooltipHud;
import io.wifi.starrailexpress.game.GameConstants;
import net.exmo.sre.camera.client.AdvancedCameraDirector;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.NotNull;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.awt.*;

@Mixin(Gui.class)
public class InGameHudMixin {
    @Shadow
    @Final
    private Minecraft minecraft;
    @Unique
    private static final ResourceLocation TMM_HOTBAR_TEXTURE = SRE.watheId("hud/hotbar");
    @Unique
    private static final ResourceLocation TMM_HOTBAR_SELECTION_TEXTURE = SRE.watheId("hud/hotbar_selection");

    @Inject(method = "renderItemHotbar", at = @At("HEAD"), cancellable = true)
    private void sre$utHotbar(GuiGraphics graphics, DeltaTracker delta, CallbackInfo callback) {
        if (CharaHud.renderUtHotbar(graphics, delta)) callback.cancel();
    }

    @Inject(method = "renderHotbarAndDecorations", at = @At("TAIL"))
    private void tmm$renderHud(GuiGraphics trueContext, DeltaTracker tickCounter, CallbackInfo ci) {
        if (org.agmas.noellesroles.client.roulette.RoulettePresentation.active()) return;

        if (SREClient.isInLobby)
            return;
        if (SREClient.gameComponent == null)
            return;
        if (!SREClient.shouldUseTrainHud()) {
            return;
        }
        LocalPlayer player = this.minecraft.player;
        if (player == null)
            return;
        // Font renderer = Minecraft.getInstance().font;

        StatusBarHUD.getInstance().render(trueContext, tickCounter.getRealtimeDeltaTicks());
        StormClient.render(trueContext, tickCounter.getGameTimeDeltaPartialTick(true));
        StaminaRenderer.renderHud(player, trueContext, tickCounter.getGameTimeDeltaPartialTick(true));
        HeldItemTooltipHud.render(trueContext);
        SansRenderer.instance.tick(player, trueContext, tickCounter.getGameTimeDeltaPartialTick(true));
    }

    /**
     * 新手教程正在显示自定义字幕（同样在 actionbar 位置）时，
     * 暂时隐藏原版 actionbar，避免两行文字叠在一起；
     * Chara UT 底栏启用时将 actionbar 向上抬升，避开底栏上方的体力条与主手冷却百分比。
     */
    @WrapMethod(method = "renderOverlayMessage")
    private void tmm$adjustVanillaActionbar(GuiGraphics context, DeltaTracker tickCounter,
            Operation<Void> original) {
        if (io.wifi.starrailexpress.client.tutorial.TutorialClient.isLineActive()) {
            return;
        }
        if (CharaHud.visible()) {
            context.pose().pushPose();
            context.pose().translate(0.0F, -28.0F, 0.0F);
            try {
                original.call(context, tickCounter);
            } finally {
                context.pose().popPose();
            }
            return;
        }
        original.call(context, tickCounter);
    }

    @Inject(method = "renderSelectedItemName", at = @At("HEAD"), cancellable = true)
    private void tmm$replaceSelectedItemName(GuiGraphics context, CallbackInfo ci) {
        if (!HeldItemTooltipHud.replacesVanillaSelectedItemName()) {
            return;
        }
        if (this.minecraft.player == null || this.minecraft.player.isSpectator()) {
            return;
        }
        ci.cancel();
    }

    @WrapMethod(method = "renderHotbarAndDecorations")
    private void tmm$hideHotbarDuringCinematic(GuiGraphics context, DeltaTracker tickCounter,
            Operation<Void> original) {
        // 高级运镜动画期间整体跳过物品栏与装饰（含血量 / 经验 / 选中物品名 / 自定义火车 HUD），
        // 呈现与原版 F1 一致的纯净运镜画面。
        if (AdvancedCameraDirector.shouldHideHudForCamera() || ReporterTerminalClient.isActive()) {
            return;
        }
        original.call(context, tickCounter);
    }

    @WrapMethod(method = "renderCrosshair")
    private void tmm$renderHud(GuiGraphics context, DeltaTracker tickCounter, Operation<Void> original) {
        // 运镜动画期间不绘制任何准星。
        if (AdvancedCameraDirector.shouldHideHudForCamera() || ReporterTerminalClient.isActive()) {
            return;
        }
        if (SREClient.shouldRenderVanillaHud()) {
            original.call(context, tickCounter);
            return;
        }
        // 因为wathe资源包的缘故，原版的攻击指示器基本上坏的
        LocalPlayer player = this.minecraft.player;
        if (player == null)
            return;
        CrosshairRenderer.renderCrosshair(this.minecraft, player, context, tickCounter);
    }

    @WrapMethod(method = "renderPlayerHealth")
    private void tmm$removeStatusBars(GuiGraphics context, Operation<Void> original) {

        if (SREClient.shouldRenderVanillaHud()) {
            original.call(context);
        }
    }

    @WrapMethod(method = "renderExperienceBar")
    private void tmm$removeExperienceBar(GuiGraphics context, int x, Operation<Void> original) {
        if (SREClient.shouldRenderVanillaHud()) {
            original.call(context, x);
        }
    }

    @WrapMethod(method = "renderTabList")
    private void tmm$removePlayerList(GuiGraphics context, DeltaTracker tickCounter, Operation<Void> original) {
        if (SREClient.shouldRenderVanillaHud())
            original.call(context, tickCounter);
    }

    @WrapMethod(method = "renderExperienceLevel")
    private void tmm$removeExperienceLevel(GuiGraphics context, DeltaTracker tickCounter, Operation<Void> original) {
        if (SREClient.shouldRenderVanillaHud()) {
            original.call(context, tickCounter);
        }
    }

    @WrapOperation(method = "renderItemHotbar", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Lnet/minecraft/resources/ResourceLocation;IIII)V", ordinal = 0))
    private void tmm$overrideHotbarTexture(GuiGraphics instance, ResourceLocation texture, int x, int y, int width,
            int height, @NotNull Operation<Void> original) {
        if (SREClient.shouldRenderVanillaHud()) {
            original.call(instance, texture, x, y, width,
                    height);
            return;
        }
        original.call(instance, TMM_HOTBAR_TEXTURE, x, y, width,
                height);
    }

    @WrapOperation(method = "renderItemHotbar", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Lnet/minecraft/resources/ResourceLocation;IIII)V", ordinal = 1))
    private void tmm$overrideHotbarSelectionTexture(GuiGraphics instance, ResourceLocation texture, int x, int y,
            int width, int height, @NotNull Operation<Void> original) {
        if (SREClient.shouldRenderVanillaHud()) {
            original.call(instance, texture, x, y, width,
                    height);
            return;
        }
        original.call(instance, TMM_HOTBAR_SELECTION_TEXTURE, x, y,
                width, height);
    }

    @WrapMethod(method = "renderCameraOverlays")
    private void tmm$moveSleepOverlayToUnderUI(GuiGraphics context, DeltaTracker tickCounter,
            Operation<Void> original) {
        // sleep overlay
        if (SREClient.shouldRenderVanillaHud()) {
            original.call(context, tickCounter);
        } else if (this.minecraft.player != null && this.minecraft.player.getSleepTimer() > 0) {
            this.minecraft.getProfiler().push("sleep");

            float f = (float) this.minecraft.player.getSleepTimer();

            float g = Math.min(1, f / 30f);

            if (f > 100f) {
                g = 1 - (f - 100f) / 10f;
            }

            float fadeAlpha = Mth.lerp(Mth.clamp(Easing.SINE_IN.ease(g, 0, 1, 1), 0, 1), 0f, 1f);
            Color color = new Color(0.04f, 0f, 0.08f, fadeAlpha);
            context.fill(RenderType.guiOverlay(), 0, 0, context.guiWidth(), context.guiHeight(), color.getRGB());

            this.minecraft.getProfiler().pop();
        }
        org.agmas.noellesroles.client.hud.CorruptCopSpawnHud.renderBackdrop(context);
    }

    @WrapMethod(method = "renderSleepOverlay")
    private void tmm$removeSleepOverlayAndDoGameFade(GuiGraphics context, DeltaTracker tickCounter,
            Operation<Void> original) {
        if (SRE.isLobby) {
            original.call(context, tickCounter);
        } else if (SREClient.gameComponent != null && !RoundSettlementClient.shouldSuppressWorldFade()) {
            boolean hold = RoundSettlementClient.shouldHoldCurtain(SREClient.gameComponent);
            if (hold || !OpeningPresentationCoordinator.shouldSuppressWorldFade()) {
                float fadeAlpha = hold ? 1F : Mth.clamp((float) SREClient.gameComponent.getFade()
                        / GameConstants.FADE_TIME, 0F, 1F);
                if (fadeAlpha > 0.005F) {
                    this.minecraft.getProfiler().push("tmmFade");
                    try {
                        CinemaWorldTransition.renderStopFadeCurtain(context, fadeAlpha);
                    } finally {
                        this.minecraft.getProfiler().pop();
                    }
                }
            }
        }
        if (CinemaWorldTransition.isVeilActive()) {
            CinemaWorldTransition.renderHudVeil(context, tickCounter.getGameTimeDeltaPartialTick(true));
        }
    }
}
