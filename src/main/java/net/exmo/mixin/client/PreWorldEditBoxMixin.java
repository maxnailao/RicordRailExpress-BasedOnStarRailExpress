package net.exmo.mixin.client;

import io.wifi.starrailexpress.client.ui.SRETheme;
import net.exmo.sre.loading.PreWorldUiTheme;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(EditBox.class)
abstract class PreWorldEditBoxMixin {
    @Redirect(method = "renderWidget(Lnet/minecraft/client/gui/GuiGraphics;IIF)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Lnet/minecraft/resources/ResourceLocation;IIII)V"))
    private void sre$editBoxFrame(GuiGraphics graphics, ResourceLocation sprite, int x, int y, int w, int h) {
        if (!PreWorldUiTheme.shouldThemeCurrentWidgets()) {
            graphics.blitSprite(sprite, x, y, w, h);
            return;
        }
        EditBox box = (EditBox) (Object) this;
        graphics.fill(x, y, x + w, y + h, SRETheme.SURFACE_TOP);
        graphics.renderOutline(x, y, w, h, box.isFocused() ? SRETheme.BRASS : SRETheme.BORDER);
    }
}
