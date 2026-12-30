package org.agmas.noellesroles.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.lighting.LightEngine;
import org.agmas.noellesroles.client.SkyFlareLighting;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 原版按方块读取光照，Sodium 构建区块网格时按区段读取光照。 */
@Mixin(LightEngine.class)
public abstract class SkyFlareLightMixin {
    @ModifyReturnValue(method = "getLightValue", at = @At("RETURN"))
    private int guide$flareBrightness(int original, BlockPos pos) {
        return SkyFlareLighting.brightness(this, pos, original);
    }

    @ModifyReturnValue(method = "getDataLayerData", at = @At("RETURN"))
    private DataLayer guide$flareSection(DataLayer original, SectionPos pos) {
        return SkyFlareLighting.section(this, pos, original);
    }
}
