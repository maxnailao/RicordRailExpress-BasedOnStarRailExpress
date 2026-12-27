package org.agmas.noellesroles.game.apocalypse.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

import static java.lang.Math.*;
import static org.agmas.noellesroles.game.apocalypse.client.ApocalypseCinematic.tint;

public enum ApocalypseTheater {
    DAWN(0xffd479), JUDGE(0xff3048), FAMINE(0x9851ec);

    private final int color;

    ApocalypseTheater(int color) { this.color = color; }

    public static ApocalypseTheater forWinner(String id) {
        if (id == null) return null;
        return switch (id.substring(id.indexOf(':') + 1)) {
            case "seventh_seal_dawn" -> DAWN;
            case "sixth_seal_judgement" -> JUDGE;
            case "black_knight_famine" -> FAMINE;
            default -> null;
        };
    }

    private static float ease(float time, float start, float end) {
        float phase=Mth.clamp((time-start)/(end-start),0,1);
        return phase*phase*(3-2*phase);
    }

    public void backdrop(GuiGraphics g, float t, float alpha) {
        if (alpha <= 0) return;
        float arrival=ease(t,0,1.5f), opening=ease(t,1.5f,3.6f), settle=ease(t,3.6f,5.5f);
        float pulse=1-ease(abs(t-2.35f),0,.83f);
        alpha*=arrival*(1-.38f*settle);
        double w=g.guiWidth(), h=g.guiHeight(), x=w*.5, y=h*((this==DAWN?.23:.34)-.075*settle);
        double radius=min(h*.25,w*.22)*(.65+.35*arrival+.16*opening+.09*pulse);
        try (var view=ApocalypseVector2D.begin(g,false)) {
            view.radialGlow(x,y,radius*2.7,tint(color,alpha*(.33f+.22f*pulse)));
            switch (this) {
                case DAWN -> {
                    int gold=tint(color,.71f*alpha), pearl=tint(0xfff4dc,.63f*alpha);
                    view.godRays(x,y,h*1.26,t*.065,14,tint(color,alpha*(.24f+.3f*opening)));
                    for (int side=-1;side<=1;side+=2) {
                        double roll=side*(.45+.12*t), tilt=.94+side*.23;
                        view.tiltedRing(x,y,radius*(1+side*.12),tilt,roll,3.2,0,TAU,84,gold,true);
                        double root=x+side*radius*.48, spread=min(w*.39,h*.72)*(.56+.44*opening);
                        view.seraphWing(root,y+radius*.62,spread,side,sin(t*1.55),
                                tint(color,.46f*alpha),tint(0xfff1d1,.38f*alpha));
                        view.softLightVeil(x+side*w*.09,-h*.1,x+side*w*(.36+.12*opening),h,w*.32,
                                tint(color,alpha*.56f),tint(0xffebcd,0));
                    }
                    view.lensFlare(x,y,w*.38,radius*.105,gold,pearl);
                    for (int plume=0;plume<28;plume++) {
                        double phase=(plume*.618+t*(.053+.008*(plume%5)))%1;
                        double px=w*((plume*.38197)%1)+16*sin(plume+t*.86);
                        view.broadPlume(px,(h+70)*phase-35,17+plume%19,plume+sin(t*.74+plume),
                                tint(plume%3==0?0xfff6dd:color,.64f*alpha*(float)sin(phase*PI)));
                    }
                }
                case JUDGE -> {
                    view.eclipseOrb(x,y,radius*.78,t,tint(0x0e0613,.87f*alpha),tint(color,.78f*alpha),tint(0x518bff,.66f*alpha));
                    double step=floor(t*2), click=ease((float)(t*2-step),0,.32f);
                    view.sawGear(x,y,radius*1.23,(step+click)*PI/12,tint(color,.7f*alpha),tint(0x72acff,.63f*alpha));
                    for (int side=-1;side<=1;side+=2) {
                        double edge=side<0?0:w;
                        int primary=side<0?0x9f122f:0x2049bd, accent=side<0?0x498bff:color;
                        view.softLightVeil(edge,-h*.08,edge-side*w*.06,h*1.14,w*.23,
                                tint(primary,.78f*alpha),tint(accent,.41f*alpha));
                        double drift=.5+.5*sin(t*1.36+side);
                        view.softLightVeil(edge,h*(drift-.36),edge-side*w*.34,h*(drift+.23),radius*.36,
                                tint(accent,.68f*alpha),tint(primary,0));
                        for (int row=0;row<2;row++) {
                            double startY=h*(.02+.85*row), endX=x+side*radius*.62, endY=y+radius*(row-.5);
                            double sag=radius*(.09+.05*sin(2*t+row));
                            view.chainStrand(edge,startY,endX,endY,sag,max(5,radius*.11),
                                    tint(0x8c8aa4,.62f*alpha),tint(accent,alpha*.65f),t);
                        }
                    }
                }
                case FAMINE -> {
                    double roll=-.28+.09*sin(t*.65);
                    for (int ring=0;ring<4;ring++) {
                        int ink=tint(ring%2==0?color:0xffc671,alpha*(.74f-.09f*ring));
                        view.orbitalRibbon(x,y,radius*(.77+.32*ring),radius*.37,1.08+ring*.072,roll,0,TAU,ink);
                    }
                    view.disc(x,y,radius*.59,tint(0x020109,alpha),tint(0x080212,.96f*alpha));
                    view.glowRing(x,y,radius*.59,3.4,0,TAU,92,tint(color,.77f*alpha));
                    view.orbitalRibbon(x,y,radius*1.19,radius*.24,1.28,roll,0,PI,tint(0xffc47b,.82f*alpha));
                    for (int star=0;star<58;star++) {
                        double phase=(star*.618034+t*.084)%1, angle=star*2.4-phase*phase*8;
                        double orbit=radius*(2.1-1.54*phase), dx=orbit*cos(angle), dy=orbit*.43*sin(angle);
                        double px=x+dx*cos(roll)-dy*sin(roll), py=y+dx*sin(roll)+dy*cos(roll);
                        int ink=tint(star%3==0?0xffcb76:0xb685ff,alpha*(float)sin(phase*PI));
                        view.diamondStar(px,py,1.7+star%3,3.4+star%4,angle,ink,ink);
                    }
                }
            }
        }
    }

    public void landing(GuiGraphics g, float x, float y, float p, float alpha) {
        if (p < 0 || p >= 1) return;
        try (var v = ApocalypseVector2D.begin(g, this!=JUDGE)) {
            double r = 26 + 86 * (1 - (1 - p) * (1 - p));
            int ink = tint(color, alpha * (1 - p));
            int gold=tint(0xffda87,alpha*(1-p));
            if (this==DAWN) {
                v.lensFlare(x,y,r*1.85,9,ink,gold);
                v.glowRing(x,y,r,1.6,0,TAU,96,ink);
                v.glowRing(x,y,r*.79,1,0,TAU,96,gold);
                for (int i=0;i<7;i++) {
                    double a=i*TAU/7-PI/2, b=a+3*TAU/7;
                    int ray=tint(Mth.hsvToRgb(i/7f,.48f,1),alpha*(1-p));
                    v.glowSegment(x+r*cos(a),y+r*sin(a),x+r*cos(b),y+r*sin(b),1.5,ray);
                    v.shard(x+r*cos(a),y+r*sin(a),12,a,ray);
                }
            } else if (this==JUDGE) {
                int blue=tint(0x438aff,alpha*(1-p));
                v.sawGear(x,y,r,p*2.4,ink,blue);
                v.lensFlare(x,y,r*1.8,8,ink,ink);
                for (int side=-1;side<=1;side+=2) {
                    double dx=side*(65+1.35*r), dy=dx*.61*side;
                    v.glowSegment(x-dx,y-dy,x+dx,y+dy,6*(1-p),side<0?ink:blue);
                    v.segment(x-dx,y-dy,x+dx,y+dy,1.2,tint(0xfff4fa,alpha*(1-p)));
                }
            } else {
                double f=p<.32 ? 1-p/.32 : (p-.32)/.68;
                double radius=7+117*(p<.32 ? f*f : 1-pow(1-f,3));
                v.radialGlow(x,y,48, tint(0xd996ff,alpha*(float)exp(-abs(p-.32)*15)));
                for (int i=0;i<4;i++)
                    v.tiltedRing(x,y,radius*(1-.13*i),.54+i*.18,p*.9-i*.35,2,0,TAU,80,i%2==0?ink:gold,true);
            }
        }
    }
}
