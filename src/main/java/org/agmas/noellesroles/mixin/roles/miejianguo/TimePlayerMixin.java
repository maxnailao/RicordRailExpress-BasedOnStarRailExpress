package org.agmas.noellesroles.mixin.roles.miejianguo;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.WrapWithCondition;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemCooldowns;
import org.agmas.noellesroles.init.ModEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = Player.class, priority = 800)
public abstract class TimePlayerMixin {
    @ModifyReturnValue(method = {"getSpeed", "getDestroySpeed"}, at = @At("RETURN"))
    private float mie$slowMovement(float speed) {
        return ((Player) (Object) this).hasEffect(ModEffects.TIME_STONE) ? speed / 6f : speed;
    }

    @ModifyReturnValue(method = "getCurrentItemAttackStrengthDelay", at = @At("RETURN"))
    private float mie$slowAttack(float delay) {
        return ((Player) (Object) this).hasEffect(ModEffects.TIME_STONE) ? delay * 6f : delay;
    }

    @WrapWithCondition(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemCooldowns;tick()V"))
    private boolean mie$slowItems(ItemCooldowns cooldowns) {
        Player p = (Player) (Object) this;
        int step = org.agmas.noellesroles.game.apocalypse.SeventhSealManager.playerCooldownStep(p);
        if (step == 2) cooldowns.tick();
        return step != 0;
    }
}
