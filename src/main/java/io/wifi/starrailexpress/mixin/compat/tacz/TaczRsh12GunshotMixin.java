package io.wifi.starrailexpress.mixin.compat.tacz;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** 安魂左轮只在射手自己的客户端替换普通枪声。旧版 TaCZ 没有该皮肤类。 */
@Pseudo
@Mixin(targets = "com.tacz.guns.rreskin.client.RreRevolverGunshotSound", remap = false)
public abstract class TaczRsh12GunshotMixin {
    @Unique
    private static final ResourceLocation RRE_RSH12_SHOT =
            ResourceLocation.fromNamespaceAndPath("tacz", "rsh12/rsh12_shoot");

    // TaCZ 在检查音效开关之前已记录第三人称开火动作。仅阻止换声，让原来的普通左轮声继续播放。
    @ModifyExpressionValue(method = "observeAndReplace", at = @At(value = "INVOKE",
            target = "Lcom/tacz/guns/rreskin/RreSkinRegistry;isGunSoundEnabled()Z"), remap = false, require = 0)
    private static boolean rre$onlyReplaceOwnRsh12Shot(boolean enabled, @Local Player shooter,
                                                       @Local ResourceLocation customShot) {
        return enabled && (!RRE_RSH12_SHOT.equals(customShot) || shooter == Minecraft.getInstance().player);
    }
}
