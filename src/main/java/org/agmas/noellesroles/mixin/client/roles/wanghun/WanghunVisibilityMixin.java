package org.agmas.noellesroles.mixin.client.roles.wanghun;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.game.roles.neutral.wanghun.client.WanghunClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 不可见阶段同步隐藏客户端的可见性查询及脚下冲刺粒子。 */
@Mixin(Entity.class)
public abstract class WanghunVisibilityMixin {
    @Inject(method="isInvisibleTo",at=@At("RETURN"),cancellable=true)
    private void wanghun$invisible(Player viewer,CallbackInfoReturnable<Boolean> ci){
        if(WanghunClient.hidden((Entity)(Object)this,viewer))ci.setReturnValue(true);
    }
    @Inject(method="spawnSprintParticle",at=@At("HEAD"),cancellable=true)
    private void wanghun$noSprint(CallbackInfo ci){if(WanghunClient.hidden((Entity)(Object)this))ci.cancel();}
}
