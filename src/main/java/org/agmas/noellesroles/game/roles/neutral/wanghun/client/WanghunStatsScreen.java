package org.agmas.noellesroles.game.roles.neutral.wanghun.client;

import io.wifi.starrailexpress.client.ui.UiSurface;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.game.roles.neutral.wanghun.WanghunPackets;
import org.agmas.noellesroles.game.roles.neutral.wanghun.WanghunStatistics;
import java.util.UUID;

/** 从现有玩家统计页进入的亡魂分类明细，复用原版按钮和项目背景。 */
public final class WanghunStatsScreen extends Screen {
    private final Screen parent;private final UUID target;
    private CompoundTag data;
    public WanghunStatsScreen(Screen parent,UUID target){super(Component.translatable("stats.noellesroles.wanghun.title"));this.parent=parent;this.target=target;}
    @Override protected void init(){
        addRenderableWidget(Button.builder(Component.translatable("gui.back"),b->onClose()).bounds(width/2-50,height-27,100,20).build());
        ClientPlayNetworking.send(new WanghunPackets.StatsRequest(target));
    }
    static void receive(CompoundTag tag){
        var client=net.minecraft.client.Minecraft.getInstance();
        if(client.screen instanceof WanghunStatsScreen screen&&screen.target.equals(tag.getUUID("owner")))screen.data=tag.copy();
    }
    @Override public void render(GuiGraphics g,int mx,int my,float partial){
        UiSurface.backdrop(g,width,height);super.render(g,mx,my,partial);
        g.drawCenteredString(font,title,width/2,15,0xFFFF6072);
        if(data==null||!data.getBoolean("available")){
            g.drawCenteredString(font,Component.translatable("stats.noellesroles.wanghun."+(data==null?"loading":"offline")),width/2,52,0xFFCCCCCC);return;
        }
        int x=Math.max(8,width/2-175),right=Math.min(width-8,width/2+175),step=Math.min(19,Math.max(10,(height-100)/WanghunStatistics.KINDS.size()));
        g.drawString(font,Component.translatable("stats.noellesroles.wanghun.columns"),x,40,0xFFFFB6B6);
        int y=62;
        for(var kind:WanghunStatistics.KINDS){
            g.drawString(font,Component.translatable("stat.noellesroles.wanghun_"+kind),x,y,0xFFEEEEEE);
            String count=data.getCompound("round").getInt(kind)+" / "+data.getCompound("lifetime").getInt(kind);
            g.drawString(font,count,right-font.width(count),y,0xFFFFB6B6);y+=step;
        }
    }
    @Override public void onClose(){minecraft.setScreen(parent);}
    @Override public boolean isPauseScreen(){return false;}
}
