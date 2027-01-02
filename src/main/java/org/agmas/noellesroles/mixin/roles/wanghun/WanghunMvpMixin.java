package org.agmas.noellesroles.mixin.roles.wanghun;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.stats.MvpRecorder;
import org.agmas.noellesroles.game.roles.neutral.wanghun.WanghunRole;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 亡魂的暂存只在最终胜利后参与 MVP 贡献，失败回归不计击杀贡献。 */
@Mixin(MvpRecorder.Candidate.class)
public abstract class WanghunMvpMixin {
    @Inject(method="score",at=@At("RETURN"),cancellable=true,remap=false)
    private void wanghun$score(CallbackInfoReturnable<Integer> ci){
        var candidate=(MvpRecorder.Candidate)(Object)this;
        if(SRE.SERVER==null||!WanghunRole.ID.toString().equals(candidate.role()))return;
        var data=WanghunRole.data(SRE.SERVER.getPlayerList().getPlayer(candidate.id()));
        if(data!=null)ci.setReturnValue(Math.max(ci.getReturnValue(),candidate.tasks()+data.statistics.mvpContribution()));
    }
}
