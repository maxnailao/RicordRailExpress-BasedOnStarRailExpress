package org.agmas.noellesroles.mixin.roles.chara;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.sugar.Local;
import io.wifi.starrailexpress.api.GameMode;
import io.wifi.starrailexpress.index.TMMSounds;
import io.wifi.starrailexpress.network.BreakArmorPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaRole;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(GameMode.class)
abstract class CharaShieldSoundMixin {
    @WrapWithCondition(method = "killPlayer", remap = false, at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/world/entity/player/Player;playNotifySound(Lnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FF)V"))
    private boolean chara$victimSound(Player victim, SoundEvent sound, SoundSource source, float volume, float pitch,
                                       @Local(argsOnly = true, ordinal = 1) Player attacker) {
        return sound != TMMSounds.ITEM_PSYCHO_ARMOUR || !CharaRole.knifeImpact(attacker, victim);
    }

    @WrapWithCondition(method = "killPlayer", remap = false, at = @At(value = "INVOKE",
            target = "Lnet/fabricmc/fabric/api/networking/v1/ServerPlayNetworking;send(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/network/protocol/common/custom/CustomPacketPayload;)V"))
    private boolean chara$attackerSound(ServerPlayer recipient, CustomPacketPayload packet,
                                         @Local(argsOnly = true, ordinal = 0) Player victim) {
        return !(packet instanceof BreakArmorPayload) || !CharaRole.knifeImpact(recipient, victim);
    }
}
