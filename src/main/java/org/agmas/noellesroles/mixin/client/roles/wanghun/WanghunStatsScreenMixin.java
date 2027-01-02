package org.agmas.noellesroles.mixin.client.roles.wanghun;

import io.wifi.starrailexpress.client.gui.screen.PlayerStatsScreen;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.game.roles.neutral.wanghun.client.WanghunStatsScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import java.util.UUID;

/** 在原玩家统计页底部增加职业明细入口，不更换原有统计页。 */
@Mixin(PlayerStatsScreen.class)
public abstract class WanghunStatsScreenMixin extends Screen {
    @Shadow @Final private UUID targetPlayerUuid;
    protected WanghunStatsScreenMixin(){super(Component.empty());}
    @Inject(method="init",at=@At("TAIL"))
    private void wanghun$button(CallbackInfo ci){
        addRenderableWidget(Button.builder(Component.translatable("stats.noellesroles.wanghun.title"),b->minecraft.setScreen(new WanghunStatsScreen(this,targetPlayerUuid)))
                .bounds(width/2-60,height-20,120,18).build());
    }
}
