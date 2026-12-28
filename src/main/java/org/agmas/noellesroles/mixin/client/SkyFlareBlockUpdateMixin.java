package org.agmas.noellesroles.mixin.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.agmas.noellesroles.client.SkyFlareLighting;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientLevel.class)
public abstract class SkyFlareBlockUpdateMixin {
    @Inject(method = "setBlocksDirty", at = @At("TAIL"))
    private void guide$updateShadow(BlockPos pos, BlockState before, BlockState after, CallbackInfo ci) {
        SkyFlareLighting.blockChanged(pos);
    }
}
