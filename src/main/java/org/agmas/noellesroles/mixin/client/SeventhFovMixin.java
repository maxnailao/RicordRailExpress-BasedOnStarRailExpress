package org.agmas.noellesroles.mixin.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.sounds.SoundSource;
import org.agmas.noellesroles.game.apocalypse.client.SeventhSealVoteHud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(GameRenderer.class)
abstract class SeventhFovMixin {
    @Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
    private void seventh$focus(CallbackInfoReturnable<Double> cir) {
        if (SeventhSealVoteHud.controlsFov()) cir.setReturnValue(cir.getReturnValue() * SeventhSealVoteHud.fov());
    }
}

@Mixin(LocalPlayer.class)
abstract class SeventhMotionMixin {
    @Shadow private void sendPosition() {}

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void seventh$freeze(CallbackInfo ci) {
        if (!SeventhSealVoteHud.locked()) return;
        sendPosition();
        ci.cancel();
    }
}

@Mixin(Minecraft.class)
abstract class SeventhClickMixin {
    @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
    private void seventh$attack(CallbackInfoReturnable<Boolean> cir) {
        if (SeventhSealVoteHud.locked()) cir.setReturnValue(false);
    }

    @Inject(method = {"startUseItem", "continueAttack"}, at = @At("HEAD"), cancellable = true)
    private void seventh$use(CallbackInfo ci) {
        if (SeventhSealVoteHud.locked()) ci.cancel();
    }
}

@Mixin(SoundEngine.class)
abstract class SeventhSoundMixin {
    @Inject(method = "calculateVolume(Lnet/minecraft/client/resources/sounds/SoundInstance;)F",
            at = @At("RETURN"), cancellable = true)
    private void seventh$fade(SoundInstance sound, CallbackInfoReturnable<Float> cir) {
        if (SeventhSealVoteHud.cinematic() && (sound.getSource() != SoundSource.MASTER
                || !sound.isRelative() || sound instanceof net.minecraft.client.resources.sounds.TickableSoundInstance))
            cir.setReturnValue(cir.getReturnValue() * SeventhSealVoteHud.volume());
    }
}
