package org.agmas.noellesroles.mixin.roles.chara;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaMeta;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
abstract class CharaKnifeReleaseMixin {
    @Inject(method = "releaseUsingItem", at = @At("HEAD"))
    private void chara$recordRelease(CallbackInfo ci) {
        if ((Object) this instanceof ServerPlayer player) CharaMeta.recordKnifeRelease(player);
    }
}
