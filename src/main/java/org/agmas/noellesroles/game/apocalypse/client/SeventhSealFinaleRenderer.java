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
        double tilt=Mth.lerp((double)slam,(dark-r)*.19/max(n,1)+wobble,vote.era()==Era.DAWN?-.31:.31);
        float y=-8+74*(1-smooth(t/.36f));
        int gold=fade(GOLD,opacity), silver=fade(PEARL,opacity);
        int mark=r>=vote.k()?gold:silver;
        try (var v=ApocalypseVector2D.begin(g,false)) {
            v.radialGlow(0,y,146,fade(gold,.27));
            v.glowRing(0,y,108,1.5,0,TAU,96,fade(silver,.26));
            v.starPolygon(0,y,105,t*.14,7,3,1.45,fade(gold,.18));
            v.metallicScale(0,y,98,tilt,split,gold,fade(0xffbf6890,opacity));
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
                v.glowRing(-99,5,14,1.3,0,TAU,48,mark);
                if (crossed>=0 && t-crossed<.55) {
                    double f=(t-crossed)/.55;
                    v.octagram(-99,21,12+35*f,t,fade(gold,1-f));
                }
                if (t>=2.4f) v.radialGlow(0,111,47,fade(mark,.5));
            }
        }
        if (split>0) return;
        label(g,Component.literal("K "+vote.k()),-99,1,.88f,24,mark);
        if (t>=2.4f) label(g,Component.literal(vote.r()+" / "+n),0,104,1.62f,120,silver);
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
            float alpha=smooth(dt/.55f)*smooth((3-dt)/.55f);
            Component title=text("dawn");
            try (var v=ApocalypseVector2D.begin(g,false)) {
                for (int i=-2;i<=2;i++) v.disc(46*i,0,65,fade(0xff482456,.74*alpha),0x00482456);
                v.radialGlow(0,19,30,fade(GOLD,.38*alpha));
                v.octagram(0,24,9,t,fade(GOLD,alpha));
                for (int d=-1;d<=1;d+=2) v.glowSegment(d*17,24,d*70,24,1.5,fade(GOLD,alpha));
            }
            wings(g,0,min(150,w*.37),alpha,GOLD);
            float width=min(270,w*.68f);
            label(g,title,0,-11,2.42f,width,fade(GOLD,alpha));
            int dx=round((smooth((dt-.36f)/1.96f)-.5f)*(width+56));
            float scale=g.guiWidth()/w;
            int cx=g.guiWidth()/2;
            for (int i=-2;i<=2;i++) {
                int x=cx+round((dx+i*7)*scale);
                g.enableScissor(x,0,cx+round((dx+i*7+7)*scale),g.guiHeight());
                try {
                    label(g,title,0,-11,2.42f,width,fade(rainbow(.2f+i*.09f),alpha));
                } finally {
                    g.disableScissor();
                }
            }
        }
        if (dt>=3) try (var v=ApocalypseVector2D.begin(g,false)) {
            float f=smooth((dt-3)/2);
            v.disc(0,0,reach*(.22+1.2*f),fade(0xfffff9ef,.36*f),fade(GOLD,.12*f));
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
            } else {
                double y=-97, r=36+3*pulse(t);
                v.radialGlow(0,y,63,0x99370716);
                v.sawGear(0,y,r,-t*.36,0xffda2423,COAL);
                v.starPolygon(0,y,r+9,t*.13,7,3,1.5,0xbdaf2829);
                lock(v,0,y,COAL,0xff360614);
                for (int i=0;i<5;i++) v.glowLine(0,y,i*2.4,34,1.6,0xcc450919);
            }
        }
    }
}
