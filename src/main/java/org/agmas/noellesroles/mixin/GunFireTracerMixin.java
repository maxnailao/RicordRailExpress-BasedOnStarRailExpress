package org.agmas.noellesroles.mixin;

import io.wifi.starrailexpress.index.tag.TMMItemTags;
import io.wifi.starrailexpress.network.original.GunShootPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.gunfx.GunTracers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 枪械开火（左轮/德林加/处刑枪等 {@code GunShootPayload}）成功后（方法尾部）广播弹道轨迹
 * （{@link GunTracers}，客户端 {@code GunTracerRenderer} 渲染）。
 */
@Mixin(GunShootPayload.Receiver.class)
public abstract class GunFireTracerMixin {

    @Inject(method = "shoot", at = @At("TAIL"))
    private void noellesroles$gunTracer(ServerPlayer player, ItemStack stack, Entity hit,
            CallbackInfoReturnable<Boolean> cir) {
        if (stack.is(TMMItemTags.GUNS)) {
            GunTracers.broadcast(player, hit, stack);
        }
    }
}
