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
    private static float crossed, impactFlash;
    private static final int GOLD=0xffffd67c;

    static void reset() {
        landed=lights=bolts=cue=0;
        crossed=impactFlash=-1;
        setRevealTilt(0);
    }

    private static float landing(int i,int n) {
        return .45f+2.75f*i/max(1,n-1);
    }

    // 重连只恢复已发生的计数，避免同一帧补播整段雷击和音效。
    static void seek(Phase phase, SeventhSealRevealS2CPacket vote, float t) {
        if (phase == Phase.REVEAL) {
            while (landed < vote.n() && t >= landing(landed, vote.n())) {
                if (vote.stones().get(landed++)) lights++;
            }
            if (t >= 3.6f) cue = 1;
        } else if (phase == Phase.ASHES) {
            while (bolts < vote.bolts().size() && t >= Phase.strikeTick(bolts, vote.bolts().size()) / 20f) bolts++;
            if (t >= 5.6f) cue = 1;
        } else if (phase == Phase.DAWN) {
            cue = t >= 3.5f ? 3 : t >= 2.3f ? 2 : t >= 1.15f ? 1 : 0;
        }
    }

    private static void chord() {
        for (float pitch : new float[]{1,1.25f,1.5f})
            sound(SoundEvents.AMETHYST_BLOCK_CHIME,pitch,.54f);
    }

    static void advance(ClientLevel level,Phase phase,SeventhSealRevealS2CPacket vote,float t,boolean preview) {
        if (phase==Phase.REVEAL) {
            int previousLanded=landed;
            while (landed<vote.n() && t>=landing(landed,vote.n())) {
                if (vote.stones().get(landed++)) {
                    sound(SoundEvents.AMETHYST_CLUSTER_HIT,.78f+landed*1.12f/vote.n(),.68f);
                    if (++lights==vote.k()) {
                        crossed=t;
                        chord();
                        sound(SoundEvents.BELL_RESONATE,.75f,.72f);
                    }
                } else sound(SoundEvents.BASALT_PLACE,.62f,.74f);
            }

            if (landed!=previousLanded) setRevealTilt(weigh(vote,t));
            if (t>=3.6f && cue==0) {
                cue++;
                impact(2.45f);
                sound(SoundEvents.ANVIL_LAND,.65f,.68f);
                sound(SoundEvents.IRON_GOLEM_DAMAGE,.56f,.57f);
            }
        } else if (phase==Phase.DAWN) {
            while (cue<2 && t>=1.15f*(cue+1)) {
                cue++;
                sound(SoundEvents.BELL_RESONATE,1+cue*.32f,.73f);
                sound(SoundEvents.BEACON_ACTIVATE,.83f+cue*.26f,.46f);
            }
            if (t>=3.5f && cue==2) {
                cue++;
                ApocalypseBorderParticles.triggerPresetSurge(ApocalypseBorderParticles.SEVENTH_DAWN);
                sound(SoundEvents.BELL_BLOCK,1.7f,.78f);
                sound(SoundEvents.AMETHYST_BLOCK_RESONATE,.84f,.72f);
                sound(SoundEvents.TOTEM_USE,1.13f,.67f);
                chord();
                pillars(level,preview);
            }
        } else if (phase==Phase.ASHES) {
            while (bolts<vote.bolts().size() && t>=Phase.strikeTick(bolts,vote.bolts().size())/20f) {
                Vec3 pos=vote.bolts().get(bolts++);
                ApocalypseWorldRenderer.add(level,ApocalypseWorldRenderer.Kind.SACRIFICE_BOLT,pos,26,5,0,-1,null);
                ApocalypseParticles.strike(pos);
                ApocalypseBorderParticles.triggerPresetSurge(ApocalypseBorderParticles.SEVENTH_ASHES);
                impactFlash=t;
                impact(2.2f);
                sound(SoundEvents.LIGHTNING_BOLT_THUNDER,.63f+.08f*(bolts%4),.6f);
                sound(SoundEvents.LIGHTNING_BOLT_IMPACT,1.13f,.54f);
            }
            if (t>=5.6f && cue==0) {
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
                .forEach(pos -> ApocalypseWorldRenderer.add(level,ApocalypseWorldRenderer.Kind.DAWN_PILLAR,pos,195,4,0,-1,null));
    }

    static void draw(GuiGraphics g,Phase phase,SeventhSealRevealS2CPacket vote,float t,float w,float h) {
        if (phase==Phase.REVEAL) {
            scale(g,vote,t,0,1);
            if (crossed>=0 && t-crossed<.14f) {
                float flash=1-smooth((t-crossed)/.14f);
                try (var v=ApocalypseVector2D.begin(g,false)) {
                    int veil=fade(0xfffff7df,.59*flash);
                    v.quad(-w/2,-h/2,w/2,-h/2,w/2,h/2,-w/2,h/2,veil,veil);
                    v.lensFlare(0,-8,w*.52,20,fade(GOLD,flash),fade(PEARL,flash));
                }
            }
        }
        if (phase==Phase.DAWN) redemption(g,vote,t,w,h);
        if (phase==Phase.ASHES) judgment(g,vote,t,w,h);
    }

    static double weigh(SeventhSealRevealS2CPacket vote,float t) {
        int n=vote.n(), r=0, dark=0;
        double wobble=0;
        for (int i=0;i<n;i++) {
            float dt=t-landing(i,n);
            if (dt<0) break;
            boolean light=vote.stones().get(i);
            if (light) r++; else dark++;
            wobble+=(light?-1:1)*.085*sin(27*dt)*exp(-8*dt);
        }
        float slam=smooth((t-3.6f)/.19f);
        return Mth.lerp((double)slam,(dark-r)*.12/max(n,1)+Mth.clamp(wobble,-.18,.18),vote.era()==Era.DAWN?-.21:.21);
    }

    private static void scale(GuiGraphics g,SeventhSealRevealS2CPacket vote,float t,float split,float opacity) {
        int n=vote.n(), r=revealing()?lights:vote.r(), dark=(revealing()?landed:n)-r;
        double tilt=revealing()?screenTilt():weigh(vote,t);
        float y=-8+74*(1-smooth(t/.36f));
        int gold=fade(GOLD,opacity), silver=fade(PEARL,opacity);
        int mark=r>=vote.k()?gold:silver;
        try (var v=ApocalypseVector2D.begin(g,false)) {
            v.radialGlow(0,y,146,fade(gold,.27));
            v.tiltedRing(0,y,108,.88,t*.23,1.5,0,TAU,96,fade(silver,.34),true);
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
                int count=light?vote.r():n-vote.r();
                int columns=max(5,(int)ceil(sqrt(count*1.4)));
                double spacing=min(8.,40./columns);
                double x1=px+spacing*(seat%columns-(columns-1)*.5),y1=py-5-spacing*.88*(seat/columns);
                double x=x0+(x1-x0)*fall*fall, z=y0+(y1-y0)*fall*fall;
                int c=fall==0?fade(0xff958ea6,opacity):light?silver:fade(0xffb42536,opacity);
                if (fall>0 && fall<1) v.glowSegment(x,z,x+(x0-x)*.23,z+(y0-z)*.23,2,c);
                if (dt>=0 && dt<.28) v.glowRing(px,py,4+dt*90,1.6,0,TAU,40,fade(c,1-dt/.28));
                v.radialGlow(x,z,spacing*1.38,c);
                v.disc(x,z,spacing*.5,c,light && fall>0?gold:fade(0xff28142d,opacity));
                v.shard(x,z,spacing*.625,fall*PI-PI/2,c);
            }
            if (split==0) {
                v.glowSegment(-133,21,-65,21,2.2,mark);
                if (crossed>=0 && t-crossed<.55) {
                    double f=(t-crossed)/.55;
                    v.octagram(-99,21,12+35*f,t,fade(gold,1-f));
                }
                if (t>=3.6f) v.radialGlow(0,111,47,fade(mark,.5));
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
        if (t>=3.6f) verdictStamp(g,vote,t,opacity);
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
        float elapsed=t-3.6f;
        boolean dawn=vote.era()==Era.DAWN;
        int rim=fade(dawn?GOLD:COAL,opacity);
        double hit=smooth(elapsed/.15f), decay=1-smooth(elapsed/.58f);
        try (var v=ApocalypseVector2D.begin(g,false)) {
            if (dawn) {
                v.starPolygon(0,-8,26+8*hit,-PI/2,7,3,1.5,rim);
                for (int i=0;i<7;i++) {
                    double a=i*TAU/7-PI/2, dx=cos(a), dy=sin(a), tip=240-264*hit;
                    int ray=fade(rainbow(i/7f),opacity*decay);
                    v.glowSegment(280*dx,-8+280*dy,tip*dx,-8+tip*dy,3.2,ray);
                    v.shard(tip*dx,-8+tip*dy,22,a+PI,ray);
                    v.glowRing(0,-8,12+elapsed*286+i*3,1.75,0,TAU,88,fade(ray,hit));
                }
                v.lensFlare(0,-8,230,12,fade(rim,hit*decay),fade(PEARL,opacity*hit*decay));
            } else {
                double x=0,y=-8;
                for (int j=1;j<=16;j++) {
                    double u=sin(j*13.7+floor(elapsed*25))*12+j*.8, z=-8-j*13;
                    v.glowSegment(x,y,u,z,8,fade(0xffdc1025,opacity*decay));
                    v.segment(x,y,u,z,2,fade(PEARL,opacity*decay));
                    x=u; y=z;
                }
                for (int i=0;i<7;i++) {
                    double a=i*TAU/7, radius=22+hit*(6+i%3*4);
                    v.glowRing(0,-8,radius,2.3,a+.04,.65,10,fade(BLOOD,opacity));
                    v.shard(radius*cos(a),-8+radius*sin(a),7,a+.6,rim);
                }
                v.glowSegment(-5,-14,4,-6,3,rim);
                v.glowSegment(4,-6,-3,5,2,rim);
                for (int i=0;i<36;i++) {
                    double a=i*2.4, r=elapsed*(78+i%9*18);
                    v.shard(r*cos(a),-8+r*sin(a)+122*elapsed*elapsed,4+i%8,a,fade(rim,decay));
                }
            }
            for (int side=-1;side<=1;side+=2) {
                v.glowSegment(side*8,96,side*94,96,1,rim);
                v.shard(side*99,96,9,side<0?PI:0,rim);
            }
        }
        label(g,text(dawn?"stamp_dawn":"stamp_ashes"),0,103,1.8f,202,fade(dawn?PEARL:0xffff805e,opacity));
        label(g,Component.literal(vote.r()+" / "+vote.n()),0,126,1.12f,90,rim);
    }

    private static void wheel(ApocalypseVector2D v,float t) {
        float p=unit((t-.45f)/3.05f), open=smooth(p*5)*(1-smooth((p-.84f)/.16f));
        for (int side=-1;side<=1;side+=2) {
            double roll=side*(.31+p*.79), radius=(110+side*12)*(1-.52*p*p*p);
            int ink=fade(side<0?GOLD:PEARL,.46*open);
            v.tiltedRing(0,0,radius,1.04,roll,2.4,0,TAU,96,ink,true);
            v.tiltedTicks(0,0,radius,1.04,roll,side*p*3,48,6,8,1.5,ink);
        }
        double orbit=102*(1-smooth(p));
        for (int seal=0;seal<6;seal++) {
            double angle=seal*TAU/6+p*(1.4+3.6*p);
            int ink=fade(ApocalypseClient.SEAL_COLORS[seal],smooth(p*6));
            double x=orbit*cos(angle), y=orbit*.69*sin(angle);
            v.diamondStar(x,y,6+3*p,10+5*p,angle,fade(PEARL,smooth(p*6)),ink);
            v.radialGlow(x,y,18+11*p,fade(ink,.6));
        }
        v.radialGlow(0,0,22+61*p,fade(GOLD,p*p));
    }

    private static void redemption(GuiGraphics g,SeventhSealRevealS2CPacket vote,float t,float w,float h) {
        if (t<.65f && vote!=null) scale(g,vote,5,0,1-smooth(t/.65f));
        float dt=t-3.5f;
        try (var v=ApocalypseVector2D.begin(g,true)) {
            if (t<.45f) {
                v.radialGlow(0,-8,54+19*sin(t*8)+t*54,fade(GOLD,.48*(1-t/.45)));
                v.glowRing(0,-8,16+t*83,2,0,TAU,96,fade(PEARL,1-t/.45));
            } else if (dt<0) wheel(v,t);
            else {
                float flash=1-smooth(dt/.62f);
                if (dt<1.8f) {
                    float wave=smooth(dt/1.8f);
                    v.godRays(0,0,h,dt*.26,14,fade(GOLD,.47*(1-wave)));
                    v.glowRing(0,0,13+h*.66*sqrt(wave),5,0,TAU,96,fade(PEARL,.85*(1-wave)));
                }
                v.lensFlare(0,0,w*.55,18,fade(GOLD,flash),fade(PEARL,flash));
            }
        }
        if (dt>=0 && dt<4.7f) {
            float alpha=smooth(dt/.38f)*smooth((4.7f-dt)/.62f);
            Component title=text("dawn_title");
            float width=min(264,w*.8f);
            int gold=fade(GOLD,alpha), pearl=fade(PEARL,alpha);
            try (var v=ApocalypseVector2D.begin(g,false)) {
                double y=-104;
                v.starPolygon(0,y,16,dt*.16-PI/2,7,3,1.35,gold);
                for (int side=-1;side<=1;side+=2) {
                    v.seraphWing(side*16,y+5,83,side,sin(dt*2),fade(gold,.64),fade(pearl,.72));
                    v.glowSegment(side*6,-52,side*110,-52,1,gold);
                }
                v.lensFlare(0,-85,width*.65,6,fade(gold,.48),pearl);
            }
            for (int side=-1;side<=1;side+=2)
                label(g,title,side*.85f,-76,2.26f,width-12,fade(gold,.28));
            label(g,title,0,-76,2.26f,width-12,fade(0xffffffff,alpha));
            if (vote!=null) label(g,text("dawn_sub",vote.r(),vote.n()),0,-44,1.04f,width*.86f,gold);
            int dx=round((smooth((dt-.52f)/3.1f)-.5f)*(width+56));
            float scale=g.guiWidth()/w;
            int cx=g.guiWidth()/2;
            for (int i=-2;i<=2;i++) {
                int x=cx+round((dx+i*7)*scale);
                g.enableScissor(x,0,cx+round((dx+i*7+7)*scale),g.guiHeight());
                try {
                    label(g,title,0,-76,2.26f,width-12,fade(rainbow(.2f+i*.09f),alpha));
                } finally {
                    g.disableScissor();
                }
            }
        }
        if (t>=8.2f) try (var v=ApocalypseVector2D.begin(g,false)) {
            float morning=t-8.2f, alpha=smooth(morning/1.1f), light=smooth(morning/5.8f);
            v.godRays(0,-h*.52,h*1.5,t*.045,16,fade(GOLD,.39*alpha));
            for (int beam=-3;beam<=3;beam++) {
                double origin=w*(beam*.095+.035*sin(t*.51+beam));
                v.softLightVeil(origin,-h*.6,origin*1.86,h*.54,w*.19,
                        fade(beam%2==0?PEARL:GOLD,.42*alpha),fade(GOLD,0));
            }
            for (int plume=0;plume<48;plume++) {
                double drift=(plume*.38197+morning*(.063+plume%6*.012))%1;
                double x=w*((plume*.618034)%1-.5)+18*sin(plume+t*.78);
                double y=(h+84)*(drift-.5);
                v.broadPlume(x,y,19+plume%24,plume+sin(t*.71+plume)*.85,
                        fade(plume%3==0?rainbow(plume/48f):GOLD,.74*alpha*sin(PI*drift)));
            }
            v.quad(-w/2,-h/2,w/2,-h/2,w/2,h/2,-w/2,h/2,fade(PEARL,.46*light),fade(0xfffff4d9,.13*light));
        }
    }

    private static void judgment(GuiGraphics g,SeventhSealRevealS2CPacket vote,float t,float w,float h) {
        if (t<.6f) scale(g,vote,5,smooth(t/.6f),1-smooth(t/.6f));
        try (var v=ApocalypseVector2D.begin(g,false)) {
            if (impactFlash>=0 && t-impactFlash<.14f) {
                int flash=fade(0xffff1724,.35*(1-smooth((t-impactFlash)/.14f)));
                v.quad(-w/2,-h/2,w/2,-h/2,w/2,h/2,-w/2,h/2,flash,flash);
            }
            if (t<.6f || t>=5.6f && t<8f) {
                boolean end=t>=5.6f;
                double p=end?max(0,(t-5.6)/2.4):t/.6, reach=hypot(w,h)*.56;
                v.glowRing(0,0,reach*sqrt(p),6,0,TAU,96,fade(0xffe42216,1-p));
                for (int i=0;i<(end?48:24);i++) {
                    double a=i*2.39996,r=reach*sqrt(p)*(.35+.65*(i%11)/10.);
                    double x=r*cos(a),y=r*sin(a)+90*p*p;
                    if (end) {
                        double spin=a+p*(5+i%7), len=(13+i%21)/(1.4-.7*p);
                        double u=len*cos(spin), z=len*sin(spin), depth=.46*cos(i+p*13);
                        v.quad(x-u,y-z,x-z*depth,y+u*depth,x+u,y+z,x+z*depth*.6,y-u*depth*.6,
                                fade(i%2==0?BLOOD:0xff160c19,1-p*p),fade(0xff090610,1-p));
                        v.glowSegment(x-u,y-z,x-z*depth,y+u*depth,1.2,fade(COAL,1-p));
                    } else v.shard(x,y,8+i%11,a+p*4,fade(COAL,1-p*p));
                    v.radialGlow(x,y,16,fade(COAL,.6*(1-p)));
                    for (int j=0;j<3;j++) v.shard(x+17*sin(i+j),y-31*j*p,5,a,fade(COAL,1-p));
                }
            }
            if (t>0) {
                float rise=smooth(t/1.8f);
                double y=-56-41*rise, r=12+24*rise+3*pulse(t);
                float alpha=rise*(1-smooth((t-5.6f)/2.4f));
                int ember=fade(COAL,alpha), red=fade(0xffda2423,alpha);
                v.radialGlow(0,y,63,fade(0xff750a14,.62*alpha));
                v.eclipseOrb(0,y,r,t,fade(0xff160716,alpha),red,ember);
                v.lensFlare(0,y+9,142,6,fade(red,.68),ember);
            }
        }
        if (t>=1.18f) battleBanner(g,vote,t,min(146,w*.46f));
    }

    private static void battleBanner(GuiGraphics g,SeventhSealRevealS2CPacket vote,float t,float width) {
        float alpha=smooth((t-1.18f)/.62f)*(1-smooth((t-6.85f)/1.15f));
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
            v.beveledPlate(0,-37,width*.84,4,4,ember,fade(GOLD,alpha),shadow);
            v.diamondStar(0,-37,11,9,0,fade(PEARL,alpha),ember);
            for (int spark=0;spark<7;spark++) {
                double drift=(t*.33+spark*.618)%1;
                double x=(spark-3)*width*.23+4*sin(spark+t);
                v.radialGlow(x,-40-17*drift,5+spark%3,fade(ember,.58*sin(PI*drift)));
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
            v.lensFlare(0,49,width,4,fade(BLOOD,alpha),fade(COAL,.64*alpha));
            plaque(v,0,67,width,split==names.size()?10:18,fade(0xffa1222b,alpha),fade(0xff470f22,alpha),
                    fade(0xff1b0913,alpha));
            for (int i=0;i<names.size();i++) {
                boolean struck=i<bolts;
                double flash=struck?1-smooth((t-Phase.strikeTick(i,names.size())/20f)/.34f):0;
                int pin=fade(struck?0xffff4d44:0xff702135,alpha);
                float pinX=starts[i]+5*scale, y=i<split?firstY:75;
                if (flash>0) {
                    v.glowSegment(pinX+4,y-16,pinX-2,y-7,1.6,fade(COAL,flash));
                    v.glowSegment(pinX-2,y-7,pinX,y,1.2,fade(PEARL,flash));
                    v.radialGlow(pinX,y,7+8*flash,fade(pin,flash));
                }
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
