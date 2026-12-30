package org.agmas.noellesroles.mixin.roles.dagou;

import org.agmas.noellesroles.game.roles.innocence.dagou.DogRole;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import io.wifi.starrailexpress.cca.SREPlayerTaskComponent;

@Mixin(value = SREPlayerTaskComponent.class, remap = false)
public abstract class DogTaskMixin {
    // 狂躁症会在职业任务过滤之前直接分配乱码任务。
    @Inject(method = "generateTask", at = @At("HEAD"), cancellable = true)
    private void dog$onlyFood(CallbackInfoReturnable<SREPlayerTaskComponent.TrainTask> cir) {
        var tasks = (SREPlayerTaskComponent) (Object) this;
        if (DogRole.isDog(tasks.getPlayer()))
            cir.setReturnValue(tasks.tasks.isEmpty() ? new SREPlayerTaskComponent.EatTask() : null);
    }

    @ModifyExpressionValue(method = "serverTick", at = @At(value = "INVOKE",
            target = "Lio/wifi/starrailexpress/cca/SREPlayerMoodComponent;isLowerThanDepressed()Z"))
    private boolean dog$keepStreak(boolean low) {
        return low && !DogRole.isDog(((SREPlayerTaskComponent) (Object) this).getPlayer());
    }
}
