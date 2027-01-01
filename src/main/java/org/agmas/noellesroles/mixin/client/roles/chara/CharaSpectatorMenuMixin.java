package org.agmas.noellesroles.mixin.client.roles.chara;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.spectator.SpectatorGui;
import org.agmas.noellesroles.game.roles.neutral.chara.client.CharaAfterlife;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SpectatorGui.class)
abstract class CharaSpectatorMenuMixin {
    @Inject(method = {"onHotbarSelected", "onMouseScrolled", "onMouseMiddleClick"}, at = @At("HEAD"), cancellable = true)
    private void chara$lockMenu(CallbackInfo ci) {
        if (CharaAfterlife.active()) {
            CharaAfterlife.attempt(false);
            ci.cancel();
        }
    }

    @Inject(method = {"renderHotbar", "renderTooltip"}, at = @At("HEAD"), cancellable = true)
    private void chara$hideMenu(CallbackInfo ci) {
        if (CharaAfterlife.active()) ci.cancel();
    }
}

@Mixin(KeyMapping.class)
abstract class CharaSpectatorKeysMixin {
    @ModifyReturnValue(method = {"isDown", "consumeClick", "matches"}, at = @At("RETURN"))
    private boolean chara$lockControls(boolean pressed) {
        if (!pressed || !CharaAfterlife.active()) return pressed;
        var key = (KeyMapping) (Object) this;
        var options = Minecraft.getInstance().options;
        return key != options.keyShift && key != options.keyJump && key != options.keySprint
                && key != options.keyUp && key != options.keyDown && key != options.keyLeft && key != options.keyRight
                && key != options.keyAttack && key != options.keyUse && key != options.keyDrop
                && key != options.keyInventory && key != options.keyPlayerList && key != options.keyTogglePerspective;
    }
}
