package org.agmas.noellesroles.mixin.client.roles.chara;

import com.mojang.blaze3d.pipeline.RenderTarget;
import java.io.File;
import java.util.function.Consumer;
import net.minecraft.client.Screenshot;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.game.roles.neutral.chara.client.CharaWindowMeta;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Screenshot.class)
public abstract class CharaScreenshotMixin {
    @Inject(method = "_grab(Ljava/io/File;Ljava/lang/String;Lcom/mojang/blaze3d/pipeline/RenderTarget;Ljava/util/function/Consumer;)V", at = @At("HEAD"))
    private static void chara$screenshot(File directory, String name, RenderTarget target, Consumer<Component> consumer, CallbackInfo ci) {
        CharaWindowMeta.onScreenshotTaken();
    }
}
