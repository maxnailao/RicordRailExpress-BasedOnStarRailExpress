package net.exmo.mixin.client;

import net.exmo.sre.loading.PreWorldUiTheme;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSelectionList;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractSelectionList.class)
abstract class PreWorldListMixin {
    @Inject(method = "renderListBackground(Lnet/minecraft/client/gui/GuiGraphics;)V", at = @At("HEAD"), cancellable = true)
    private void sre$listPanel(GuiGraphics graphics, CallbackInfo ci) {
        if (!PreWorldUiTheme.shouldThemeCurrentWidgets()) return;
        AbstractSelectionList<?> list = (AbstractSelectionList<?>) (Object) this;
        graphics.fill(list.getX(), list.getY(), list.getRight(), list.getBottom(), PreWorldUiTheme.PANEL);
        ci.cancel();
    }

    @Inject(method = "renderListSeparators(Lnet/minecraft/client/gui/GuiGraphics;)V", at = @At("HEAD"), cancellable = true)
    private void sre$listEdges(GuiGraphics graphics, CallbackInfo ci) {
        if (!PreWorldUiTheme.shouldThemeCurrentWidgets()) return;
        AbstractSelectionList<?> list = (AbstractSelectionList<?>) (Object) this;
        int left = list.getX(), right = list.getRight(), top = list.getY(), bottom = list.getBottom();
        graphics.fill(left, top - 2, right, top - 1, PreWorldUiTheme.PANEL);
        graphics.fill(left, top - 1, right, top, PreWorldUiTheme.EDGE);
        graphics.fill(left, bottom, right, bottom + 1, PreWorldUiTheme.EDGE);
        graphics.fill(left, bottom + 1, right, bottom + 2, PreWorldUiTheme.PANEL);
        ci.cancel();
    }

    @Redirect(method = "renderWidget(Lnet/minecraft/client/gui/GuiGraphics;IIF)V", require = 2, expect = 2, allow = 2,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Lnet/minecraft/resources/ResourceLocation;IIII)V"))
    private void sre$listScrollbar(GuiGraphics graphics, ResourceLocation sprite, int x, int y, int w, int h) {
        if (!PreWorldUiTheme.shouldThemeCurrentWidgets()) {
            graphics.blitSprite(sprite, x, y, w, h);
            return;
        }
        boolean track = sprite.getPath().endsWith("scroller_background");
        if (track) {
            graphics.fill(x, y, x + w, y + h, PreWorldUiTheme.PANEL);
            graphics.renderOutline(x, y, w, h, PreWorldUiTheme.EDGE);
        } else {
            graphics.fillGradient(x, y, x + w, y + h, PreWorldUiTheme.HIGHLIGHT, 0xFF795439);
            graphics.renderOutline(x, y, w, h, PreWorldUiTheme.GOLD);
            graphics.fill(x + 1, y + h / 2, x + w - 1, y + h / 2 + 1, PreWorldUiTheme.FOCUS);
        }
    }

    @Inject(method = "renderSelection(Lnet/minecraft/client/gui/GuiGraphics;IIIII)V", at = @At("HEAD"), cancellable = true)
    private void sre$listSelection(GuiGraphics graphics, int top, int width, int height, int outer, int inner, CallbackInfo ci) {
        if (!PreWorldUiTheme.shouldThemeCurrentWidgets()) return;
        AbstractSelectionList<?> list = (AbstractSelectionList<?>) (Object) this;
        int left = list.getX() + (list.getWidth() - width) / 2;
        PreWorldUiTheme.controlFrame(graphics, left, top - 2, width, height + 4, true, false, list.isFocused(), 1);
        ci.cancel();
    }
}
