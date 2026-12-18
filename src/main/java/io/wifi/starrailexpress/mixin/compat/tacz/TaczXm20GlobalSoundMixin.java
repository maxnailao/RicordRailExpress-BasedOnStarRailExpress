package io.wifi.starrailexpress.mixin.compat.tacz;

import com.tacz.guns.network.NetworkHandler;
import com.tacz.guns.network.message.ServerMessageSound;
import com.tacz.guns.sound.SoundManager;
import io.wifi.starrailexpress.compat.tacz.TaczXm20Compat;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 将雪原猎手 XM-20 狙击步枪的开火枪声改为全图广播：
 * TaCZ 原生 {@link SoundManager#sendSoundToNearby} 仅向射手所在区块追踪范围内、
 * 且距离小于 {@code distance}（默认 64 格）的玩家发包，且客户端按距离平方衰减。
 * 本 Mixin 针对 {@code starrailexpress:xm_20} 的第三人称枪声改为向同维度全部玩家下发，
 * 并以接收玩家自身作为音源定位实体，确保全图任意位置（含超出实体追踪距离与旁观者）
 * 都能清晰听到狙击枪响且不会与近处音效重复叠加。
 */
@Mixin(value = SoundManager.class, remap = false)
public abstract class TaczXm20GlobalSoundMixin {

    @Inject(method = "sendSoundToNearby", at = @At("HEAD"), cancellable = true)
    private static void rre$broadcastXm20ShotMapWide(
            LivingEntity sourceEntity,
            int distance,
            ResourceLocation gunId,
            ResourceLocation gunDisplayId,
            String soundName,
            float volume,
            float pitch,
            CallbackInfo ci
    ) {
        if (!TaczXm20Compat.XM20_GUN_ID.equals(gunId)) {
            return;
        }
        if (!SoundManager.SHOOT_3P_SOUND.equals(soundName) && !SoundManager.SILENCE_3P_SOUND.equals(soundName)) {
            return;
        }
        if (!(sourceEntity.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        for (ServerPlayer listener : serverLevel.players()) {
            if (listener.getId() == sourceEntity.getId()) {
                continue;
            }
            double dist = listener.distanceTo(sourceEntity);
            // GunSoundInstance 在客户端会对 volume 做平方（vol * vol）：
            // 近处约 0.96^2 ≈ 0.92，全图远处稳定保底 0.80^2 ≈ 0.64，全图清晰可闻。
            float globalVol = (float) Math.max(0.80, 0.96 - Math.min(dist, 160.0) / 160.0 * 0.16);
            ServerMessageSound packet = new ServerMessageSound(
                    listener.getId(),
                    gunId,
                    gunDisplayId,
                    new ServerMessageSound.MessageSound(soundName, globalVol, pitch, 1024)
            );
            NetworkHandler.sendToClientPlayer(packet, listener);
        }
        ci.cancel();
    }
}
