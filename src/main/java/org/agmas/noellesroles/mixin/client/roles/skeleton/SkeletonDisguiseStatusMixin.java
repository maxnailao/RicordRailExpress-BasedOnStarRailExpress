package org.agmas.noellesroles.mixin.client.roles.skeleton;

import io.wifi.starrailexpress.client.disguise.DisguiseStatusResolver;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.game.roles.innocence.skeleton.SkeletonRole;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/**
 * 骷髅的「骷髅模型」是职业本身的一部分，不是需要藏起来的伪装，所以不应该在左上角顶着
 * 「当前伪装：骷髅」，旁观者/创造模式瞄准时也不需要「当前伪装成：骷髅」这一行。
 *
 * <p>
 * 这里只过滤返回的名单，不改 {@code io/wifi} 里的任何文件：伪装状态 HUD 与瞄准提示共用
 * {@link DisguiseStatusResolver#describe(Player)}，把骷髅的返回清空，两处就一起消失。
 * </p>
 */
@Environment(EnvType.CLIENT)
@Mixin(DisguiseStatusResolver.class)
public abstract class SkeletonDisguiseStatusMixin {

    @Inject(method = "describe", at = @At("HEAD"), cancellable = true)
    private static void noellesroles$hideSkeletonDisguiseStatus(Player player,
            CallbackInfoReturnable<List<Component>> cir) {
        if (SkeletonRole.isSkeleton(player)) {
            // 直接短路，连「名字列表」都不必拼：骷髅不需要伪装状态提示。
            cir.setReturnValue(List.of());
        }
    }
}
