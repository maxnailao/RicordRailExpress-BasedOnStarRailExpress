package org.agmas.noellesroles.mixin.client.roles.chara;

import net.minecraft.client.model.PlayerModel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaItems;
import org.agmas.noellesroles.game.roles.neutral.chara.client.CharaKnifeAnim;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerModel.class)
public abstract class CharaKnifeModelMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("RETURN"))
    private void chara$knifePose(LivingEntity entity, float limbSwing, float limbAmount, float age,
                                 float yaw, float pitch, CallbackInfo ci) {
        if (entity instanceof Player player && player.getMainHandItem().is(CharaItems.KNIFE))
            CharaKnifeAnim.applyThirdPerson((PlayerModel<?>) (Object) this, player, limbAmount);
    }
}
