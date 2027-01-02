package org.agmas.noellesroles.mixin.client.roles.wanghun;

import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.game.roles.neutral.wanghun.client.WanghunMusic;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import java.util.concurrent.CompletableFuture;

/** 只为亡魂自有曲目跳转播放位置，其余声音保持原流程。 */
@Mixin(SoundBufferLibrary.class)
public abstract class WanghunMusicStreamMixin {
    @Inject(method="getStream",at=@At("RETURN"),cancellable=true)
    private void wanghun$seek(ResourceLocation file,boolean loop,CallbackInfoReturnable<CompletableFuture<AudioStream>> ci){
        if(!file.equals(WanghunMusic.requestedFile()))return;
        int offset=WanghunMusic.offsetTicks();
        long generation=WanghunMusic.generation();
        ci.setReturnValue(ci.getReturnValue().thenApply(stream->WanghunMusic.monitor(stream,offset,generation)));
    }
}
