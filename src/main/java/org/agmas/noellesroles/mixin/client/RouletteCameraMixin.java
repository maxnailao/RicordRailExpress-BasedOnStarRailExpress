package org.agmas.noellesroles.mixin.client;

import org.agmas.noellesroles.client.hud.CorruptCopSpawnHud;

import org.agmas.noellesroles.client.StormClient;
import net.minecraft.Util;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import org.agmas.noellesroles.client.roulette.RouletteEffects;
import org.agmas.noellesroles.client.transition.LooseEndCinematicClient;
import org.agmas.noellesroles.game.apocalypse.client.ApocalypseClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 只对受击参与者叠加短暂角度扰动，不移动相机，不改变玩家朝向或准星射线。 */
@Mixin(Camera.class)
public abstract class RouletteCameraMixin {
    @Shadow public abstract float getYRot();
    @Shadow public abstract float getXRot();
    @Shadow protected abstract void setRotation(float yaw, float pitch);

    @Inject(method = "setup", at = @At("RETURN"))
    private void roulette$shake(BlockGetter level, Entity entity, boolean detached, boolean reverse,
                                 float partialTick, CallbackInfo ci) {
        var mc = Minecraft.getInstance();
        if (mc.level == null) return;
        if (entity == mc.player && StormClient.wind() > 0
                && !io.wifi.starrailexpress.SREClientConfig.instance().disableScreenShake) {
            double windTime = mc.level.getGameTime() + partialTick;
            float pressure = StormClient.wind() * .095f;
            setRotation(getYRot() + (float) Math.sin(windTime * .18) * pressure,
                    getXRot() + (float) Math.cos(windTime * .12) * pressure * .55f);
        }
        float looseEnd = LooseEndCinematicClient.cameraShake(partialTick);
        float other = entity == mc.player
                ? Math.max(RouletteEffects.shake(partialTick), ApocalypseClient.cameraShake(partialTick)) : 0F;
        if (entity == mc.player) other = Math.max(other, CorruptCopSpawnHud.cameraShake(partialTick));
        float strength = Math.max(Math.max(other, looseEnd),
                org.agmas.noellesroles.game.roles.neutral.chara.client.CharaEffects.shake());
        if (strength <= 0) return;
        double time = looseEnd >= other ? Util.getMillis() / 50.0 : mc.level.getGameTime() + partialTick;
        setRotation(getYRot() + (float) Math.sin(time * 3.7) * strength,
                getXRot() + (float) Math.cos(time * 4.3) * strength * .7F);
    }
}
