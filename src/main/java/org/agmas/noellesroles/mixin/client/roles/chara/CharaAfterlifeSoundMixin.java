package org.agmas.noellesroles.mixin.client.roles.chara;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import org.agmas.noellesroles.game.roles.neutral.chara.client.CharaAfterlife;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SoundEngine.class)
abstract class CharaAfterlifeSoundMixin {
    @ModifyReturnValue(method = "calculateVolume(Lnet/minecraft/client/resources/sounds/SoundInstance;)F", at = @At("RETURN"))
    private float chara$distantWorld(float volume, SoundInstance sound) {
        if (!CharaAfterlife.active()) return volume;
        return switch (sound.getSource()) {
            case AMBIENT, BLOCKS, WEATHER, NEUTRAL, HOSTILE -> volume * CharaAfterlife.ambience();
            default -> volume;
        };
    }
}
