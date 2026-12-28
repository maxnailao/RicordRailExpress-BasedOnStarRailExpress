package org.agmas.noellesroles.mixin.client.roles.gunmugunmu;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.game.roles.innocence.gunmugunmu.GunmuRoleData;
import org.spongepowered.asm.mixin.Mixin;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

@Mixin(value = Minecraft.class, priority = 900)
public abstract class GunmuOutlineMixin {
    @WrapMethod(method = "shouldEntityAppearGlowing")
    private boolean noellesroles$blockOutline(Entity target, Operation<Boolean> original) {
        if (target instanceof Player p && GunmuRoleData.form(p) != GunmuRoleData.NORMAL) return false;
        return original.call(target);
    }
}
