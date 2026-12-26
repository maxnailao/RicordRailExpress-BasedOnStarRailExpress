package org.agmas.noellesroles.game.apocalypse.client;

import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.game.apocalypse.ApocalypseChronicleSavedData.Era;
import org.agmas.noellesroles.game.apocalypse.SeventhSealRevealS2CPacket;
import org.agmas.noellesroles.game.apocalypse.SeventhSealStateS2CPacket.Phase;

import static org.agmas.noellesroles.game.apocalypse.client.ApocalypseCinematic.*;
import static org.agmas.noellesroles.game.apocalypse.client.SeventhSealVoteHud.*;

final class SeventhSealFinaleRenderer {
    private static int flipped, bolts, cue;
    private static final int GOLD = 0xFFFFD67C;

    static void reset() { flipped = bolts = cue = 0; }

    static void draw(GuiGraphics g, Phase phase, SeventhSealRevealS2CPacket vote, float t, float w, float h) {
        if (phase == Phase.REVEAL) scale(g, vote, t, 0);
        if (phase == Phase.DAWN) dawn(g, vote, t, w, h);
        if (phase == Phase.ASHES) ashes(g, vote, t, w, h);
    }

    private static void scale(GuiGraphics g, SeventhSealRevealS2CPacket vote, float t, float split) {
        int n = vote.n();
        float interval = Mth.clamp(2.4f/n, .09f, .4f);
        float up = unit(t/.35f);
        g.pose().pushPose();
        g.pose().translate(0, 30+70*(1-up), 0);
        int r = 0, dark = 0;
        float tilt = 0, flash = 0;
        for (int i=0; i<n; i++) {
            float since = t - Math.min(2.28f, i*interval);
            if (since < 0) break;
            boolean light = vote.stones().get(i);
            if (i >= flipped) {
                sound(light ? SoundEvents.AMETHYST_CLUSTER_HIT : SoundEvents.DEEPSLATE_PLACE,
                        light ? .85f+.98f*i/n : .65f, .64f);
                flipped++;
            }
            if (light) {
                if (++r == vote.k()) flash = 1-unit(since/.55f);
            } else dark++;
            tilt = (r-dark)*20f/n + (light ? 1 : -1)*Mth.sin(25*since)*5*(1-unit(since/.24f));
        }
        float slam = unit((t-2.4f)/.35f);
        tilt = Mth.lerp(slam*slam,tilt,(vote.era()==Era.DAWN ? 1 : -1)*28f);
        int silver = tint(0xD8DCE6,up);
        line(g,0,-8,0,75,3,silver);
        line(g,-28,75,28,75,3,silver);
        line(g,0,0,tilt,-47,2,GOLD);
        diamond(g,0,0,6,t,GOLD);
        for (int side : new int[]{-1,1}) {
            float x = side*(100+split*14), y = -side*tilt+split*split*220;
            int col = side<0 ? PEARL : COAL;
            line(g,side*split*25,split*split*130,x,y,4,silver);
            line(g,x,y,x-26,y+37,1,col);
            line(g,x,y,x+26,y+37,1,col);
            line(g,x-26,y+37,x+26,y+37,3,col);
            line(g,x-26,y+37,x,y+46,1,col);
            line(g,x+26,y+37,x,y+46,1,col);
        }
        int a = 0, b = 0;
        for (int i=0;i<n;i++) {
            float since = t-Math.min(2.28f,i*interval);
            float u = (i+.5f)/n-.5f;
            boolean light = vote.stones().get(i);
            int seat = light ? a++ : b++;
            float drop = unit(since/.12f);
            float x = Mth.lerp(drop*drop,u*250,(light ? -100 : 100)-16+8*(seat%5));
            float y = Mth.lerp(drop*drop,-124+120*u*u,31+(light ? tilt : -tilt)-7*(seat/5)+split*split*220);
            diamond(g,x,y,Math.min(4,105f/n)+2*Mth.sin(drop*Mth.PI),drop*Mth.PI,
                    since<0 ? 0xFF858395 : light ? PEARL : BLOOD);
        }
        int mark = r>=vote.k() ? GOLD : silver;
        line(g,-134,8,-68,8,1,mark);
        label(g,Component.literal("K = "+vote.k()),-104,-5,.8f,54,mark);
        if (flash>0) star(g,-100,8,28*flash,tint(GOLD,flash));
        if (t>=2.4f) label(g,Component.literal(vote.r()+" / "+n),0,90,1.4f,120,PEARL);
        g.pose().popPose();
    }

    private static void dawn(GuiGraphics g, SeventhSealRevealS2CPacket vote, float t, float w, float h) {
        if (t<1.5f) {
            scale(g,vote,3,0);
            for (int i=1;i<=7;i++) diamond(g,0,30,(9+i*5)*t,t*.12f,tint(GOLD,.15f));
        } else if (t<4.5f) {
            if (cue==0) {
                sound(SoundEvents.BELL_BLOCK,1.32f,.68f);
                sound(SoundEvents.BEACON_ACTIVATE,1.12f,.45f);
                cue++;
            }
            if (t>=3 && cue==1) {
                sound(SoundEvents.BELL_RESONATE,1.65f,.73f);
                sound(SoundEvents.BEACON_ACTIVATE,1.4f,.42f);
                cue++;
            }
            float p=(t-1.5f)/3, radius=120*(1-p);
            ring(g,0,0,radius,1,tint(GOLD,1-p));
            star(g,0,0,90*Mth.sin(p*Mth.PI),rainbow(0));
            for (int i=0;i<6;i++) {
                float a=i*Mth.TWO_PI/6+t;
                int c=ApocalypseClient.SEAL_COLORS[i];
                emblem(g,radius*Mth.sin(a),radius*Mth.cos(a),10,i==5 ? 12 : 8,a,c,i==5 ? 0xFF2E7BFF : c);
            }
        }
        if (t>=3 && t<7.5f) {
            float p=unit((t-3)/2.4f);
            for (int i=0;i<66;i++) {
                float a=i*2.39996f, r=p*(45+i*4);
                float x=r*Mth.cos(a), y=r*Mth.sin(a)-(t-3)*12;
                int color=tint(p<.44f ? rainbow(i/66f) : GOLD,unit(7.5f-t));
                diamond(g,x,y,2,a+t,color);
                line(g,x,y,x+5*Mth.cos(a),y+10*p,1,color);
            }
        }
        if (t>=4.5f && cue<3) {
            cue=3;
            sound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE,1,.66f);
            var level=Minecraft.getInstance().level;
            for (var entity : level.entitiesForRendering()) {
                if (entity instanceof PlayerBodyEntity body && !body.isNonInteractable())
                    ApocalypseWorldRenderer.add(level,ApocalypseWorldRenderer.Kind.DAWN_PILLAR,
                            body.position(),100,4,0,-1,null);
            }
        }
        if (t>=4.5f && t<7.5f) {
            float p=unit((t-4.5f)/2);
            label(g,text("dawn"),0,-10,2.2f,304,tint(GOLD,unit(p*4)));
            var mc=Minecraft.getInstance();
            int center=g.guiWidth()/2, dx=Math.round((p*340-170)*g.guiHeight()/360f);
            g.enableScissor(center+dx-16,0,center+dx+16,g.guiHeight());
            label(g,text("dawn"),0,-10,2.2f,304,PEARL);
            g.disableScissor();
        }
        if (t>=7.5f) wash(g,w,h,tint(0xFFF6E0,.85f*unit((t-7.5f)/2)));
    }

    private static void wash(GuiGraphics g,float w,float h,int color) {
        int x=Mth.ceil(w/2), y=Mth.ceil(h/2);
        g.fill(-x,-y,x,y,color);
    }

    private static void ashes(GuiGraphics g, SeventhSealRevealS2CPacket vote, float t, float w, float h) {
        if (t<.6f) scale(g,vote,3,t/.6f);
        var level=Minecraft.getInstance().level;
        while (bolts<vote.bolts().size() && t>=.6f+bolts*.12f) {
            var pos=vote.bolts().get(bolts++);
            ApocalypseWorldRenderer.add(level,ApocalypseWorldRenderer.Kind.SACRIFICE_BOLT,pos,26,5,0,-1,null);
            sound(SoundEvents.LIGHTNING_BOLT_THUNDER,.76f,.44f);
            for (int i=0;i<18;i++) level.addParticle(i%3==0 ? ParticleTypes.FLAME : ParticleTypes.ASH,
                    pos.x+.48*Mth.sin(i),pos.y+.12,pos.z+.48*Mth.cos(i),0,.03,0);
        }
        if (t>=2.2f) {
            if (cue==0) {
                sound(SoundEvents.DEEPSLATE_BREAK,.5f,.7f);
                cue++;
            }
            wash(g,w,h,tint(BLOOD,.46f*(1-unit((t-2.2f)/.62f))));
        }
    }
}
