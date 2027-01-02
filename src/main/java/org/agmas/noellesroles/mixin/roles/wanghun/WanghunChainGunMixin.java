package org.agmas.noellesroles.mixin.roles.wanghun;

import io.wifi.starrailexpress.network.original.GunShootPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.game.roles.neutral.wanghun.WanghunRole;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 已通过开火校验后优先执行锁链救援，避免命中受缚好人时先被计算为误伤掉枪。 */
@Mixin(GunShootPayload.Receiver.class)
public abstract class WanghunChainGunMixin {
    @Inject(method="shoot",at=@At("HEAD"),cancellable=true,remap=false)
    private void wanghun$rescue(ServerPlayer player, ItemStack stack, Entity target, CallbackInfoReturnable<Boolean> ci) {
        if(org.agmas.noellesroles.content.item.DesperadoGunItem.isDerringerWeapon(stack)
                &&stack.getOrDefault(io.wifi.starrailexpress.index.SREDataComponentTypes.USED,false))return;
        if(!WanghunRole.rescue(player,target,true))return;
        player.level().playSound(null,player.getX(),player.getEyeY(),player.getZ(),
                io.wifi.starrailexpress.index.TMMSounds.ITEM_REVOLVER_SHOOT,net.minecraft.sounds.SoundSource.PLAYERS,1F,1F);
        io.wifi.starrailexpress.event.OnRevolverUsed.fire(player,null,false);
        io.wifi.starrailexpress.network.PacketTracker.sendToClient(player,
                new io.wifi.starrailexpress.network.original.ShootMuzzleS2CPayload(player.getId()));
        for(var observer:net.fabricmc.fabric.api.networking.v1.PlayerLookup.tracking(player))
            io.wifi.starrailexpress.network.PacketTracker.sendToClient(observer,
                    new io.wifi.starrailexpress.network.original.ShootMuzzleS2CPayload(player.getId()));
        if(org.agmas.noellesroles.content.item.DesperadoGunItem.isDerringerWeapon(stack)&&!player.isCreative())
            stack.set(io.wifi.starrailexpress.index.SREDataComponentTypes.USED,true);
        if(!player.isCreative()&&stack.is(io.wifi.starrailexpress.index.tag.TMMItemTags.COOLDOWN_GUNS))
            player.getCooldowns().addCooldown(stack.getItem(),org.agmas.noellesroles.game.roles.neutral.chara.CharaMeta.gunCooldown(player,
                    io.wifi.starrailexpress.game.GameConstants.ITEM_COOLDOWNS.getOrDefault(stack.getItem(),
                            io.wifi.starrailexpress.game.GameConstants.ITEM_COOLDOWNS.getOrDefault(io.wifi.starrailexpress.index.TMMItems.REVOLVER,0))));
        ci.setReturnValue(false);
    }
}
