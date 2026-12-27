package net.exmo.mixin.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.PauseScreen;
import org.agmas.noellesroles.game.roles.neutral.chara.client.CharaUiMeta;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PauseScreen.class)
public abstract class CharaPauseMixin {
    @Inject(method = "render", at = @At("TAIL"))
    private void chara$draw(GuiGraphics graphics, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        CharaUiMeta.pause(graphics, (PauseScreen) (Object) this);
    }
}
