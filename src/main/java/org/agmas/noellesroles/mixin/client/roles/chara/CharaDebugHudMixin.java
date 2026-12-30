package org.agmas.noellesroles.mixin.client.roles.chara;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import java.util.List;
import net.minecraft.client.gui.components.DebugScreenOverlay;
import org.agmas.noellesroles.game.roles.neutral.chara.client.CharaUiMeta;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(DebugScreenOverlay.class)
public abstract class CharaDebugHudMixin {
    @ModifyReturnValue(method = "getGameInformation()Ljava/util/List;", at = @At("RETURN"))
    private List<String> chara$debugLine(List<String> original) { return CharaUiMeta.appendDebugLine(original); }
}
