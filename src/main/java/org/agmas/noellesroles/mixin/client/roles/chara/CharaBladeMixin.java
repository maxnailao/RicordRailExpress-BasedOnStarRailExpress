package org.agmas.noellesroles.mixin.client.roles.chara;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaItems;
import org.agmas.noellesroles.game.roles.neutral.chara.client.CharaBladeTrace;
import org.agmas.noellesroles.game.roles.neutral.chara.client.CharaKnifeAnim;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
public abstract class CharaBladeMixin {
    @Inject(method = "renderItem", at = @At("HEAD"))
    private void chara$turn(LivingEntity entity, ItemStack stack, ItemDisplayContext context, boolean left,
                             PoseStack poses, MultiBufferSource buffer, int light, CallbackInfo ci) {
        if (stack.is(CharaItems.KNIFE) && entity instanceof Player p && (p.getMainArm() == HumanoidArm.LEFT) == left
                && (context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND || context == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND))
            CharaKnifeAnim.thirdGrip(poses, p);
    }

    @Inject(method = "renderItem", at = @At("TAIL"))
    private void chara$trace(LivingEntity entity, ItemStack stack, ItemDisplayContext context, boolean left,
                             PoseStack poses, MultiBufferSource buffer, int light, CallbackInfo ci) {
        if (stack.is(CharaItems.KNIFE) && entity instanceof Player p && (p.getMainArm() == HumanoidArm.LEFT) == left)
            CharaBladeTrace.draw(p, stack, context, left, poses, buffer);
    }
}
