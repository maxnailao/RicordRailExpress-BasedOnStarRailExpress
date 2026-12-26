package org.agmas.noellesroles.game.apocalypse.client;

import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.apocalypse.ApocalypseChronicleSavedData.Era;
import org.agmas.noellesroles.game.apocalypse.SeventhSealRevealS2CPacket;
import org.agmas.noellesroles.game.apocalypse.SeventhSealStateS2CPacket.Phase;
import java.util.LinkedHashSet;
import java.util.Comparator;

import static java.lang.Math.*;
import static org.agmas.noellesroles.game.apocalypse.client.ApocalypseVector2D.fade;
import static org.agmas.noellesroles.game.apocalypse.client.SeventhSealVoteHud.*;

final class SeventhSealFinaleRenderer {
    private static int landed, lights, bolts, cue;
    private static float crossed;
    private static final int GOLD=0xffffd67c;

    static void reset() {
        landed=lights=bolts=cue=0;
        crossed=-1;
    }

    private static float landing(int i,int n) {
        return .56f+1.84f*i/max(1,n-1);
    }

    private static void chord() {
        for (float pitch : new float[]{1,1.25f,1.5f})
            sound(SoundEvents.AMETHYST_BLOCK_CHIME,pitch,.54f);
    }

    static void advance(ClientLevel level,Phase phase,SeventhSealRevealS2CPacket vote,float t,boolean preview) {
        if (phase==Phase.REVEAL) {
            while (landed<vote.n() && t>=landing(landed,vote.n())) {
                if (vote.stones().get(landed++)) {
                    sound(SoundEvents.AMETHYST_CLUSTER_HIT,.78f+landed*1.12f/vote.n(),.68f);
                    if (++lights==vote.k()) {
                        crossed=t;
                        chord();
                    }
                } else sound(SoundEvents.BASALT_PLACE,.62f,.74f);
            }
            if (t>=2.4f && cue==0) {
                cue++;
                impact(2.45f);
                sound(SoundEvents.ANVIL_LAND,.65f,.68f);
                sound(SoundEvents.IRON_GOLEM_DAMAGE,.56f,.57f);
            }
        } else if (phase==Phase.DAWN) {
            while (cue<2 && t>=1.5f*(cue+1)) {
                cue++;
                sound(SoundEvents.BELL_RESONATE,1+cue*.32f,.73f);
                sound(SoundEvents.BEACON_ACTIVATE,.83f+cue*.26f,.46f);
            }
            if (t>=4.5f && cue==2) {
                cue++;
                ApocalypseBorderParticles.triggerPresetSurge(ApocalypseBorderParticles.SEVENTH_DAWN);
                sound(SoundEvents.BELL_BLOCK,1.7f,.78f);
                sound(SoundEvents.AMETHYST_BLOCK_RESONATE,.84f,.72f);
                sound(SoundEvents.TOTEM_USE,1.13f,.67f);
                chord();
                pillars(level,preview);
            }
        } else if (phase==Phase.ASHES) {
            while (bolts<vote.bolts().size() && t>=.6f+bolts*.12f) {
                Vec3 pos=vote.bolts().get(bolts++);
                ApocalypseWorldRenderer.add(level,ApocalypseWorldRenderer.Kind.SACRIFICE_BOLT,pos,26,5,0,-1,null);
                ApocalypseParticles.strike(pos);
                ApocalypseBorderParticles.triggerPresetSurge(ApocalypseBorderParticles.SEVENTH_ASHES);
                impact(2.2f);
                sound(SoundEvents.LIGHTNING_BOLT_THUNDER,.63f+.08f*(bolts%4),.6f);
                sound(SoundEvents.LIGHTNING_BOLT_IMPACT,1.13f,.54f);
            }
            if (t>=2.2f && cue==0) {
                cue++;
                impact(2.8f);
                sound(SoundEvents.GLASS_BREAK,1.32f,.69f);
                sound(SoundEvents.DEEPSLATE_BREAK,.52f,.76f);
                sound(SoundEvents.WARDEN_HEARTBEAT,.63f,.8f);
            }
        }
    }

    private static void pillars(ClientLevel level,boolean preview) {
        var player=Minecraft.getInstance().player;
        if (player==null) return;
        var points=new LinkedHashSet<Vec3>();
        for (var entity : level.entitiesForRendering()) {
            if (entity instanceof PlayerBodyEntity body && !body.isNonInteractable()) points.add(body.position());
        }
        for (var p : level.players()) {
            if (preview && p==player || p.isAlive() && GameUtils.isPlayerAliveAndSurvival(p)) points.add(p.position());
        }
        Vec3 center=player.position();
        if (points.size()<4 || preview && level.players().size()==1) {
            for (int i=0;i<6;i++) points.add(center.add(7.5*cos(i*PI/3),0,7.5*sin(i*PI/3)));
        }
        points.stream().sorted(Comparator.comparingDouble(center::distanceToSqr)).limit(23)
                .forEach(pos -> ApocalypseWorldRenderer.add(level,ApocalypseWorldRenderer.Kind.DAWN_PILLAR,pos,100,4,0,-1,null));
    }

    static void draw(GuiGraphics g,Phase phase,SeventhSealRevealS2CPacket vote,float t,float w,float h) {
        if (phase==Phase.REVEAL) scale(g,vote,t,0,1);
        if (phase==Phase.DAWN) redemption(g,vote,t,w,h);
        if (phase==Phase.ASHES) judgment(g,vote,t,w,h);
    }

    private static void scale(GuiGraphics g,SeventhSealRevealS2CPacket vote,float t,float split,float opacity) {
        int n=vote.n(), r=0, dark=0;
        double wobble=0;
        for (int i=0;i<n;i++) {
            float dt=t-landing(i,n);
            if (dt<0) break;
            boolean light=vote.stones().get(i);
            if (light) r++; else dark++;
            wobble+=(light?-1:1)*.085*sin(27*dt)*exp(-8*dt);
        }
        float slam=smooth((t-2.4f)/.19f);
        double tilt=Mth.lerp((double)slam,(dark-r)*.12/max(n,1)+wobble,vote.era()==Era.DAWN?-.21:.21);
        float y=-8+74*(1-smooth(t/.36f));
        int gold=fade(GOLD,opacity), silver=fade(PEARL,opacity);
        int mark=r>=vote.k()?gold:silver;
        try (var v=ApocalypseVector2D.begin(g,false)) {
            v.radialGlow(0,y,146,fade(gold,.27));
            v.glowRing(0,y,108,1.5,0,TAU,96,fade(silver,.26));
            v.starPolygon(0,y,105,t*.14,7,3,1.45,fade(gold,.18));
            v.metallicScale(0,y,98,tilt,split,gold,fade(0xffbe322e,opacity));
            int l=0,b=0;
            for (int i=0;i<n;i++) {
                float dt=t-landing(i,n);
                boolean light=vote.stones().get(i);
                int seat=light?l++:b++, side=light?-1:1;
                double u=(i+.5)/n-.5, fall=unit(1+dt/.31f);
                double px=side*98*(cos(tilt+side*split)+.48*split);
                double py=y+98*(.65+side*sin(tilt+side*split)+.4*split+split*split);
                double x0=u*254,y0=-124+110*u*u+2*sin(t*4+i);
                double x1=px-16+8*(seat%5),y1=py-5-7*(seat/5);
                double x=x0+(x1-x0)*fall*fall, z=y0+(y1-y0)*fall*fall;
                int c=fall==0?fade(0xff958ea6,opacity):light?silver:fade(0xffb42536,opacity);
                if (fall>0 && fall<1) v.glowSegment(x,z,x+(x0-x)*.23,z+(y0-z)*.23,2,c);
                if (dt>=0 && dt<.28) v.glowRing(px,py,4+dt*90,1.6,0,TAU,40,fade(c,1-dt/.28));
                v.radialGlow(x,z,11,c);
                v.disc(x,z,4,c,light && fall>0?gold:fade(0xff28142d,opacity));
                v.shard(x,z,5,fall*PI-PI/2,c);
            }
            if (split==0) {
                v.glowSegment(-133,21,-65,21,2.2,mark);
                if (crossed>=0 && t-crossed<.55) {
                    double f=(t-crossed)/.55;
                    v.octagram(-99,21,12+35*f,t,fade(gold,1-f));
                }
                if (t>=2.4f) v.radialGlow(0,111,47,fade(mark,.5));
            }
        }
        if (split>0) return;
        try (var v=ApocalypseVector2D.begin(g,false)) {
            plaque(v,-91,-105,56,13,gold,fade(0xff5a3b1f,opacity),fade(0xff241820,opacity));
            plaque(v,91,-105,56,13,fade(COAL,opacity),fade(0xff561b26,opacity),fade(0xff250b16,opacity));
            plaque(v,0,-145,64,9,mark,fade(0xff322334,opacity),fade(0xff18121e,opacity));
        }
        label(g,text("count_open",r),-91,-109,1.1f,96,silver);
        label(g,text("count_keep",dark),91,-109,1.1f,96,fade(0xffffb186,opacity));
        label(g,text("threshold_short",vote.k()),0,-149,.88f,108,mark);
        if (t>=2.4f) verdictStamp(g,vote,t,opacity);
    }

    private static void plaque(ApocalypseVector2D v,double x,double y,double width,double height,int rim,int top,int bottom) {
        v.quad(x-width,y-height,x+width,y-height,x+width-7,y+height,x-width+7,y+height,top,bottom);
        v.glowSegment(x-width,y-height,x+width,y-height,1.2,rim);
        v.glowSegment(x-width+7,y+height,x+width-7,y+height,1.2,rim);
        for (int side=-1;side<=1;side+=2) {
            v.glowSegment(x+side*width,y-height,x+side*(width-7),y+height,1.2,rim);
            v.shard(x+side*(width-9),y,7,side<0?PI:0,rim);
        }
    }

    private static void verdictStamp(GuiGraphics g,SeventhSealRevealS2CPacket vote,float t,float opacity) {
        float elapsed=t-2.4f;
        boolean dawn=vote.era()==Era.DAWN;
        int rim=fade(dawn?GOLD:COAL,opacity);
        int wax=fade(dawn?0xff803122:0xff9e1d29,opacity);
        int shadow=fade(0xff340d19,opacity);
        double y=18;
        double radius=68+36*exp(-elapsed*17);
        double shock=1-smooth(elapsed/.53f);
        try (var v=ApocalypseVector2D.begin(g,false)) {
            v.godRays(0,y,radius+120*elapsed,.4,18,fade(rim,shock));
            v.glowRing(0,y,radius+180*elapsed,2.8,0,TAU,96,fade(rim,shock));
            v.glowRing(0,y,radius+112*elapsed,1.3,0,TAU,96,fade(rim,shock*.7));
            for (int i=0;i<72;i++) {
                double a=i*TAU/72, b=(i+1)*TAU/72;
                double outer=radius+2.8*sin(11*a)+1.6*sin(17*a);
                double next=radius+2.8*sin(11*b)+1.6*sin(17*b);
                v.quad(0,y,0,y,next*cos(b),y+next*sin(b),outer*cos(a),y+outer*sin(a),shadow,wax);
            }
            v.ring(0,y,radius*.91,2.2,0,TAU,80,shadow);
            v.glowRing(0,y,radius*.82,1.3,0,TAU,80,rim);
            v.starPolygon(0,y,radius*.77,-PI/2,7,3,1,fade(rim,.34));
            plaque(v,0,y-2,radius*.86,12,rim,wax,shadow);
        }
        label(g,text(dawn?"stamp_dawn":"stamp_ashes"),0,(float)y-8,1.65f,95,fade(PEARL,opacity));
        label(g,Component.literal(vote.r()+" / "+vote.n()),0,(float)y+19,1.46f,90,rim);
    }

    private static void wheel(ApocalypseVector2D v,float t) {
        float p=unit((t-1.5f)/3), charge=smooth((t-3)/1.5f), open=smooth(p*4);
        double radius=118*open, turn=p+6*p*p*p;
        int gold=fade(GOLD,open), pearl=fade(PEARL,open);
        v.glowRing(0,0,radius,2,turn,TAU,96,gold);
        v.glowRing(0,0,radius*.77,1.7,-turn,TAU,96,pearl);
        for (int i=0;i<60;i++) {
            double a=i*TAU/60+turn*.32;
            v.glowLine(radius*cos(a),radius*sin(a),a+PI,i%5==0?17:7,i%5==0?2.4:1.3,gold);
        }
        for (int i=0;i<12;i++) {
            double a=i*PI/6-turn*.55, x=radius*.77*cos(a), y=radius*.77*sin(a);
            v.shard(x,y,17,a+PI,pearl);
            v.glowLine(x,y,a+.64,8,1.5,gold);
            v.glowLine(x,y,a-.64,8,1.5,gold);
        }
        for (int i=0;i<3;i++) v.starPolygon(0,0,(70-i*12)*open,turn*(i==1?-.5:.4)+i*.24,
                7,3,1.65,i==1?pearl:gold);
        double r=119*(1-p*p);
        for (int i=0;i<6;i++) {
            double a=i*PI/3+turn,x=r*cos(a),y=r*sin(a);
            int c=fade(ApocalypseClient.SEAL_COLORS[i],open);
            for (int j=0;j<5;j++) v.glowRing(0,0,r,2,a-.1*(j+1),.1,4,fade(c,1-j*.2));
            v.radialGlow(x,y,26,c);
            if (i==5) v.sawGear(x,y,15,a,c,fade(0xff498aff,open));
            else if (i==4) v.octagram(x,y,16,a,c);
            else {
                v.starPolygon(x,y,14,a,4,1,2,c);
                v.shard(x,y,12,a,c);
                v.shard(x,y,12,a+PI,c);
            }
        }
        v.radialGlow(0,0,22+74*charge,fade(pearl,.46+charge*.54));
        for (int i=0;i<7;i++) {
            double a=i*TAU/7+turn*.13, length=charge*(34+6*sin(t*32+i));
            int c=fade(rainbow(i/7f),charge);
            v.glowLine(0,0,a,length,3,c);
            v.glowLine(length*cos(a),length*sin(a),a+.64,length*.72,1.6,c);
        }
    }

    private static void redemption(GuiGraphics g,SeventhSealRevealS2CPacket vote,float t,float w,float h) {
        if (t<1.5f && vote!=null) scale(g,vote,3,0,1-smooth((t-1)/.5f));
        double reach=hypot(w,h)*.5;
        float dt=t-4.5f;
        try (var v=ApocalypseVector2D.begin(g,true)) {
            if (t<1.5f) {
                v.radialGlow(0,-8,54+19*sin(t*8)+t*54,GOLD);
                v.glowRing(0,-8,16+t*83,2,0,TAU,96,fade(PEARL,1-t/1.5));
            } else if (dt<0) wheel(v,t);
            else {
                v.godRays(0,0,reach*1.4,t*.14,14,fade(GOLD,.26+.48*exp(-dt*2)));
                if (dt<1.5) for (int i=0;i<7;i++)
                    v.glowRing(0,0,reach*dt*.66+i*3,4,0,TAU,96,fade(rainbow(i/7f),1-dt/1.5));
                if (dt<3.5f) for (int i=0;i<120;i++) {
                    double a=i*2.39996+dt*(.16+.04*(i%5)), r=(1-exp(-dt*2.7))*(38+reach*(i%43)/43);
                    double x=r*cos(a)+8*sin(dt*3+i), y=r*sin(a)-dt*(9+i%19);
                    int c=net.minecraft.util.FastColor.ARGB32.lerp(smooth(dt/2),rainbow(i/120f),GOLD);
                    v.feather(x,y,9+i%18,a+dt*.7,fade(c,1-smooth((dt-2.4f)/1.1f)));
                }
            }
        }
        if (dt>=0 && dt<3) {
            float alpha=smooth(dt/.38f)*smooth((3-dt)/.35f);
            Component title=text("dawn_title");
            float width=min(264,w*.8f);
            int gold=fade(GOLD,alpha), pearl=fade(PEARL,alpha);
            try (var v=ApocalypseVector2D.begin(g,false)) {
                double crownY=-52;
                v.radialGlow(0,crownY,75,fade(GOLD,.52*alpha));
                v.glowRing(0,crownY,55,1.5,0,TAU,80,gold);
                v.glowRing(0,crownY,48,1.2,0,TAU,80,pearl);
                v.starPolygon(0,crownY,46,dt*.32,7,3,1.3,fade(gold,.64));
                v.quad(-25,crownY+2,25,crownY+2,18,crownY+18,-18,crownY+18,gold,fade(0xff97602a,alpha));
                for (int i=-3;i<=3;i++) {
                    double x=i*7, y=crownY-24+abs(i)*4;
                    v.quad(x,y,x,y,x+5,crownY+10,x-5,crownY+10,pearl,gold);
                    v.shard(x,y,5,-PI/2,fade(rainbow((i+3)/7f),alpha));
                    v.disc(x,crownY+10,2.1,pearl,gold);
                }
                for (int side=-1;side<=1;side+=2) {
                    for (int i=0;i<10;i++)
                        v.feather(side*(55+6*i),-40-i*1.5,28+i*3,side<0?PI+.37+i*.021:-.37-i*.021,
                                fade(i%3==0?pearl:gold,.88-i*.05));
                }
                for (int i=0;i<42;i++) {
                    double a=i*2.39996, r=23+(i*29%118), y=r*sin(a)-39-dt*8;
                    v.octagram(r*cos(a),y,1.8+i%4,dt+i,fade(pearl,.32+.62*pow(.5+.5*sin(dt*5+i),3)));
                }
                plaque(v,0,4,width*.54,17,gold,fade(0xff81602d,alpha),fade(0xff2e1929,alpha));
                plaque(v,0,32,width*.46,10,pearl,fade(0xff5c3a24,alpha),fade(0xff20151e,alpha));
            }
            label(g,title,0,-6,2.26f,width-12,pearl);
            if (vote!=null) label(g,text("dawn_sub",vote.r(),vote.n()),0,27,1.1f,width*.86f,gold);
            int dx=round((smooth((dt-.36f)/1.96f)-.5f)*(width+56));
            float scale=g.guiWidth()/w;
            int cx=g.guiWidth()/2;
            for (int i=-2;i<=2;i++) {
                int x=cx+round((dx+i*7)*scale);
                g.enableScissor(x,0,cx+round((dx+i*7+7)*scale),g.guiHeight());
                try {
                    label(g,title,0,-6,2.26f,width-12,fade(rainbow(.2f+i*.09f),alpha));
                } finally {
                    g.disableScissor();
                }
            }
        }
        if (dt>=3) try (var v=ApocalypseVector2D.begin(g,false)) {
            float f=smooth((dt-3)/2);
            float alpha=smooth((dt-3)/.3f);
            v.disc(0,0,reach*(.22+1.2*f),fade(0xfffff9ef,.36*f),fade(GOLD,.12*f));
            for (int side=-1;side<=1;side+=2) {
                double x=side*reach*(.18+.15*f), y=-reach*(.06+.11*f), r=reach*(.12+.32*f);
                v.radialGlow(x,y,r,fade(PEARL,.44*alpha));
                v.glowRing(x,y,r,2.4,side*t*.47,TAU,96,fade(GOLD,.73*alpha));
                v.starPolygon(x,y,r*.81,side*t*.47,7,3,1.5,fade(PEARL,.63*alpha));
            }
            v.quad(-w/2,-h/2,w/2,-h/2,w/2,h/2,-w/2,h/2,fade(PEARL,.58*f),fade(GOLD,.28*f));
        }
    }

    private static void judgment(GuiGraphics g,SeventhSealRevealS2CPacket vote,float t,float w,float h) {
        if (t<.6f) scale(g,vote,3,smooth(t/.6f),1-smooth(t/.6f));
        try (var v=ApocalypseVector2D.begin(g,false)) {
            if (t<.6f || t>=2.2f) {
                boolean end=t>=2.2f;
                double p=end?max(0,(t-2.2)/1.3):t/.6, reach=hypot(w,h)*.56;
                v.glowRing(0,0,reach*sqrt(p),6,0,TAU,96,fade(0xffe42216,1-p));
                for (int i=0;i<(end?36:24);i++) {
                    double a=i*2.39996,r=reach*sqrt(p)*(.35+.65*(i%11)/10.);
                    double x=r*cos(a),y=r*sin(a)+90*p*p;
                    v.shard(x,y,end?22+i%27:8+i%11,a+p*4,fade(end?BLOOD:COAL,1-p*p));
                    v.radialGlow(x,y,16,fade(COAL,.6*(1-p)));
                    for (int j=0;j<3;j++) v.shard(x+17*sin(i+j),y-31*j*p,5,a,fade(COAL,1-p));
                }
            }
            if (t>=.6f) {
                double y=-97, r=36+3*pulse(t);
                float alpha=smooth((t-.6f)/.23f);
                int ember=fade(COAL,alpha), red=fade(0xffda2423,alpha);
                v.radialGlow(0,y,63,fade(0xff750a14,.62*alpha));
                v.sawGear(0,y,r,-t*.36,red,ember);
                v.starPolygon(0,y,r+9,t*.13,7,3,1.5,fade(red,.62));
                lock(v,0,y,ember,fade(0xff360614,alpha));
            }
        }
        if (t>=.6f) battleBanner(g,vote,t,min(146,w*.46f));
    }

    private static void battleBanner(GuiGraphics g,SeventhSealRevealS2CPacket vote,float t,float width) {
        float alpha=smooth((t-.6f)/.23f);
        int ember=fade(COAL,alpha), red=fade(0xffd1382c,alpha), shadow=fade(0xff290b16,alpha);
        try (var v=ApocalypseVector2D.begin(g,false)) {
            for (int side=-1;side<=1;side+=2) {
                double inner=side*(width-25), outer=side*(width+10);
                v.quad(inner,-38,outer,-47,outer,24,inner,35,fade(0xff882026,alpha),shadow);
                v.quad(outer,24,inner,35,side*(width-10),54,side*(width+4),40,red,shadow);
                v.glowSegment(outer,-47,outer,24,1,red);
            }
            plaque(v,0,3,width,40,ember,fade(0xff76222a,alpha),shadow);
            plaque(v,0,27,width*.82,10,red,fade(0xff621925,alpha),shadow);
            for (int i=0;i<10;i++) {
                double x=(i/9.-.5)*width*1.8;
                double y=-35+(i%3)*1.4;
                v.glowSegment(x,y,x+3*sin(i),y+4+i%4,1.15,fade(ember,.48+.35*sin(t*5+i)));
                v.shard(x,y-5-i%5,4+i%6,-1.4,fade(red,.72));
            }
        }
        label(g,text("ashes_title"),0,-22,2.15f,width*1.81f,fade(0xffffd4a9,alpha));
        Component subtitle=vote.r()==0?text("ashes_none"):text("ashes_sub",vote.r());
        label(g,subtitle,0,22,1.05f,width*1.52f,fade(0xffffad7b,alpha));
        sacrificeRoll(g,vote,t,width,alpha);
    }

    private static void sacrificeRoll(GuiGraphics g,SeventhSealRevealS2CPacket vote,float t,float width,float alpha) {
        var names=vote.sacrificeNames();
        if (names.isEmpty()) return;
        var font=Minecraft.getInstance().font;
        int[] slots=names.stream().mapToInt(name -> font.width(name)+17).toArray();
        int total=java.util.Arrays.stream(slots).sum();
        float available=width*2-18;
        int split=names.size(), first=total;
        if (total>available && names.size()>1) {
            first=0;
            for (split=0;split<names.size()-1;split++) {
                int next=first+slots[split];
                if (split>0 && abs(total-2*first)<=abs(total-2*next)) break;
                first=next;
            }
        }
        float scale=min(1,available/max(first,total-first));
        float[] starts=new float[names.size()];
        float x=-first*scale*.5f;
        for (int i=0;i<names.size();i++) {
            if (i==split) x=-(total-first)*scale*.5f;
            starts[i]=x;
            x+=slots[i]*scale;
        }
        float firstY=split==names.size()?67:59;
        try (var v=ApocalypseVector2D.begin(g,false)) {
            plaque(v,0,67,width,split==names.size()?10:18,fade(0xffa1222b,alpha),fade(0xff470f22,alpha),
                    fade(0xff1b0913,alpha));
            for (int i=0;i<names.size();i++) {
                boolean struck=i<bolts;
                double flash=struck?1-smooth((t-.6f-i*.12f)/.34f):0;
                int pin=fade(struck?0xffff4d44:0xff702135,alpha);
                float pinX=starts[i]+5*scale, y=i<split?firstY:75;
                if (flash>0) v.radialGlow(pinX,y,7+8*flash,fade(pin,flash));
                v.disc(pinX,y,4.1*scale,pin,fade(0xff3f1121,alpha));
                v.ring(pinX,y,3*scale,.75,0,TAU,20,pin);
            }
        }
        for (int i=0;i<names.size();i++) {
            float textWidth=(slots[i]-17)*scale;
            float y=i<split?firstY:75;
            label(g,Component.literal(names.get(i)),starts[i]+11*scale+textWidth*.5f,y-4*scale,scale,textWidth+1,
                    fade(i<bolts?0xffffb4a5:0xffb57079,alpha));
        }
    }
}
