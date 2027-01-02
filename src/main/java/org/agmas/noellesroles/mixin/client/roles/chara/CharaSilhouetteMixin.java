package org.agmas.noellesroles.mixin.client.roles.chara;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import io.wifi.starrailexpress.SRE;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.game.roles.neutral.chara.client.CharaAfterlife;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntityRenderer.class)
abstract class CharaSilhouetteMixin {
    @Unique private static final ResourceLocation CHARA_WHITE = SRE.id("textures/block/white.png");

    @ModifyReturnValue(method = "getRenderType", at = @At("RETURN"))
    private RenderType chara$anonymous(RenderType original, LivingEntity entity) {
        if (!CharaAfterlife.active() || !(entity instanceof Player) || original == null) return original;
        return entity.isInvisible() ? null : RenderType.entityCutoutNoCull(CHARA_WHITE);
    }

    // 只跳过模型的装备与饰品层，不改实体状态和其他观察者看到的外观。
    @ModifyExpressionValue(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;isSpectator()Z"))
    private boolean chara$skipLayers(boolean spectator, LivingEntity entity) {
        return spectator || CharaAfterlife.active() && entity instanceof Player;
    }
}
