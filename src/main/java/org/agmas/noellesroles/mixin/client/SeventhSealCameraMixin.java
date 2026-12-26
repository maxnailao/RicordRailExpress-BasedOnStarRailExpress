package org.agmas.noellesroles.mixin.client;

import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import org.agmas.noellesroles.game.apocalypse.client.SeventhSealVoteHud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = Camera.class, priority = 2000)
public abstract class SeventhSealCameraMixin {
    @Inject(method = "setup", at = @At("RETURN"))
    private void seventh$rise(BlockGetter area, Entity entity, boolean thirdPerson, boolean reverse,
                              float partial, CallbackInfo ci) {
        if (entity != null) SeventhSealVoteHud.camera((Camera)(Object)this);
    }
}
