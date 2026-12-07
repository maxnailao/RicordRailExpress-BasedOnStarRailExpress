package net.exmo.mixin.client;

import io.wifi.starrailexpress.client.ui.SRETheme;
import net.exmo.sre.loading.PreWorldUiTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractSliderButton.class)
abstract class PreWorldSliderMixin extends AbstractWidget {
    @Shadow protected double value;

    protected PreWorldSliderMixin(int x, int y, int width, int height, Component message) {
        super(x, y, width, height, message);
    }

    @Inject(method = "renderWidget(Lnet/minecraft/client/gui/GuiGraphics;IIF)V", at = @At("HEAD"), cancellable = true)
    private void sre$renderSlider(GuiGraphics graphics, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (!PreWorldUiTheme.shouldThemeCurrentWidgets()) return;
        int x = getX(), y = getY(), w = getWidth(), h = getHeight();
        boolean highlighted = active && isHoveredOrFocused();
        int knob = x + 4 + (int) ((w - 8) * value);
        graphics.fill(x, y, x + w, y + h, active ? SRETheme.CARD_BG : SRETheme.SURFACE_TOP);
        graphics.renderOutline(x, y, w, h, highlighted ? SRETheme.BRASS : SRETheme.BORDER);
        graphics.fill(x + 2, y + h - 4, knob, y + h - 2, SRETheme.GOLD_DIM);
        graphics.fill(knob - 2, y + h - 7, knob + 2, y + h - 2, active ? SRETheme.BRASS_BRIGHT : SRETheme.MUTED);
        renderScrollingString(graphics, Minecraft.getInstance().font, getMessage(), x + 4, y - 1,
                x + w - 4, y + h - 3, active ? SRETheme.BODY : SRETheme.MUTED);
        ci.cancel();
    }
}
