package org.agmas.noellesroles.mixin.roles.puppeteer;

import org.agmas.noellesroles.game.roles.neutral.chara.CharaItems;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaMeta;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.index.TMMSounds;
import io.wifi.starrailexpress.network.original.KnifeStabPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import org.agmas.noellesroles.game.roles.killer.ma_chen_xu.SackGhostActions;
import org.agmas.noellesroles.content.entity.PuppeteerBodyEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 允许刀攻击傀儡本体实体
 */
@Mixin(KnifeStabPayload.Receiver.class)
public class PuppeteerBodyKnifePayloadMixin {
    
    @Inject(method = "receive", at = @At("HEAD"), cancellable = true)
    private void handlePuppeteerBodyTarget(KnifeStabPayload payload, ServerPlayNetworking.Context context, CallbackInfo ci) {
        ServerPlayer player = context.player();
        if (player.getMainHandItem().is(CharaItems.KNIFE) || CharaMeta.disarmed(player)) return;
        
        // 检查目标是否是傀儡本体实体
        if (player.serverLevel().getEntity(payload.target()) instanceof PuppeteerBodyEntity bodyEntity) {
            if (SackGhostActions.attacksBlocked(player)) {
                ci.cancel();
                return;
            }
            if (bodyEntity.distanceTo(player) > 4.0) return;
            SackGhostActions.allowAttack(player);
            
            // 对傀儡本体造成致命伤害（20点以上确保击杀）
            bodyEntity.playerHurt(player, GameConstants.DeathReasons.PUPPETEER_KNIFE);
            
            bodyEntity.playSound(TMMSounds.ITEM_KNIFE_STAB, 1.0f, 1.0f);
            player.swing(InteractionHand.MAIN_HAND);
            
            if (!player.isCreative()) {
                player.getCooldowns().addCooldown(TMMItems.KNIFE, GameConstants.ITEM_COOLDOWNS.getOrDefault(TMMItems.KNIFE, 600));
            }
            
            ci.cancel();
        }
    }
}
