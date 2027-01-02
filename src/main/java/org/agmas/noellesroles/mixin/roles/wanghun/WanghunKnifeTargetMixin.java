package org.agmas.noellesroles.mixin.roles.wanghun;

import io.wifi.starrailexpress.content.item.KnifeItem;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.game.roles.neutral.wanghun.WraithStashManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import java.util.function.Predicate;

/** 暂存存活只用于结算，普通刀的选中射线必须跳过暂存者。 */
@Mixin(KnifeItem.class)
public abstract class WanghunKnifeTargetMixin {
    @ModifyArg(method = "getKnifeTarget(Lnet/minecraft/world/entity/player/Player;F)Lnet/minecraft/world/phys/HitResult;",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/projectile/ProjectileUtil;getHitResultOnViewVector(Lnet/minecraft/world/entity/Entity;Ljava/util/function/Predicate;D)Lnet/minecraft/world/phys/HitResult;"), index = 1)
    private static Predicate<Entity> wanghun$target(Predicate<Entity> original) {
        return original.or(e->e instanceof org.agmas.noellesroles.game.roles.neutral.wanghun.WanghunChainTarget)
                .and(e -> !(e instanceof Player player) || !WraithStashManager.isStashed(player));
    }
}
