package org.agmas.noellesroles.mixin.client;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Camera;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.client.handcuffs.HandcuffsClientState;
import org.agmas.noellesroles.content.item.HandCuffsItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 第一人称手铐镜头微抖与肩背束缚反馈：
 * <ul>
 *   <li>上铐瞬间：短促有力的卡扣冲击微震；</li>
 *   <li>挣扎 / 按下受限按键：高频低幅金属拉扯微抖（后铐时额外带轻微肩背牵扯摇摆）；</li>
 *   <li>解铐 / 挣脱瞬间：瞬间放松的轻幅回弹。</li>
 * </ul>
 */
@Environment(EnvType.CLIENT)
@Mixin(Camera.class)
public abstract class HandCuffsCameraMixin {

    @Shadow
    protected abstract void setRotation(float yRot, float xRot);

    @Shadow
    public abstract float getYRot();

    @Shadow
    public abstract float getXRot();

    @Shadow
    public abstract void setPosition(Vec3 pos);

    @Shadow
    public abstract Vec3 getPosition();

    @Inject(method = "setup", at = @At("RETURN"))
    private void noellesroles$handcuffCameraFeedback(BlockGetter area, Entity focusedEntity, boolean thirdPerson,
                                                     boolean inverseView, float tickDelta, CallbackInfo ci) {
        if (thirdPerson || !(focusedEntity instanceof LocalPlayer player) || player.isSpectator()) {
            return;
        }
        HandcuffsClientState.PlayerCuffVisual visual = HandcuffsClientState.get(player);
        if (visual == null) return;

        boolean cuffed = HandCuffsItem.hasHandCuff(player);
        if (!cuffed && visual.jolt(tickDelta) <= 0.01F) return;

        float jolt = visual.jolt(tickDelta);
        float phase = visual.phase(tickDelta);
        if (jolt <= 0.01F) return;

        // 仅在离散的金属音效/拉扯脉冲瞬间短促微震一下，避免持续晃屏
        float backMul = (!visual.frontCuffed && cuffed) ? 1.22F : 1.0F;
        float wave = Mth.sin(jolt * (float) Math.PI);

        float shakeYaw = Mth.sin(phase * 2.6F) * 0.85F * wave * backMul;
        float shakePitch = Mth.cos(phase * 2.2F) * 0.65F * wave * backMul;
        float dipY = -0.015F * wave * backMul;

        setRotation(getYRot() + shakeYaw, Mth.clamp(getXRot() + shakePitch, -89.5F, 89.5F));
        setPosition(getPosition().add(0.0, dipY, 0.0));
    }
}
