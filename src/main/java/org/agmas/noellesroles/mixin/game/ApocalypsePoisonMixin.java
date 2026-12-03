package org.agmas.noellesroles.mixin.game;

import io.wifi.starrailexpress.cca.SREPlayerPoisonComponent;
import io.wifi.starrailexpress.util.PoisonComponentUtils;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.content.entity.ChlorineBombEntity;
import org.agmas.noellesroles.content.entity.PoisonGasCloudEntity;
import org.agmas.noellesroles.content.item.HedinghongItem;
import org.agmas.noellesroles.content.item.PillItem;
import org.agmas.noellesroles.content.item.ReusableToxinItem;
import org.agmas.noellesroles.content.item.ToxinItem;
import org.agmas.noellesroles.game.apocalypse.ApocalypseManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Objects;
import java.util.UUID;

@Mixin(SREPlayerPoisonComponent.class)
abstract class ApocalypsePoisonMixin {
    private static final StackWalker APOCALYPSE_CALLERS = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE);

    @Inject(method = "setPoisonTicks", at = @At("RETURN"), remap = false)
    private void noellesroles$trackAwakeningRoute(int ticks, UUID owner, CallbackInfo ci) {
        var poison = (SREPlayerPoisonComponent) (Object) this;
        if (ticks <= 0 || owner == null || !(poison.getPlayer() instanceof ServerPlayer target)
                || !owner.equals(poison.poisoner) || poison.getPoisonTicks() != ticks
                || !ApocalypseManager.tracksPoison(target, owner)) return;
        // The shared poison component only stores the owner. Identify the entry point before that provenance is lost.
        String route = APOCALYPSE_CALLERS.walk(frames -> frames.skip(2).limit(12)
                .map(ApocalypsePoisonMixin::noellesroles$route).filter(Objects::nonNull)
                .findFirst().orElse(null));
        if (route != null) ApocalypseManager.recordPoison(target, owner, route);
    }

    private static String noellesroles$route(StackWalker.StackFrame frame) {
        Class<?> caller = frame.getDeclaringClass();
        if (caller == PoisonComponentUtils.class) {
            return frame.getMethodName().equals("bedPoison") ? "bed" : "toilet";
        }
        if (caller == ToxinItem.class || caller == ReusableToxinItem.class || caller == HedinghongItem.class) return "injection";
        if (caller == PillItem.class) return "pill";
        if (caller == ChlorineBombEntity.class) return "chlorine";
        if (caller == PoisonGasCloudEntity.class) return "gas";
        if (frame.getMethodName().contains("poisonedFoodEffect")) return "platter";
        return null;
    }
}
