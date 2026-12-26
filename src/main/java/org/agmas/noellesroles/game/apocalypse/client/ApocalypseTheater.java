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

    public void backdrop(GuiGraphics g, float t, float alpha) {
        if (alpha <= 0) return;
        double w=g.guiWidth(), h=g.guiHeight(), x=w/2, y=h*(this==DAWN?.19:.31), r=min(h*.25,w*.22);
        if (this==JUDGE) try (var v=ApocalypseVector2D.begin(g,false)) {
            v.eclipseOrb(x,y,r*.81,t,tint(0x0e0613,.8f*alpha),tint(color,.47f*alpha),tint(0x518bff,.31f*alpha));
        }
        try (var v=ApocalypseVector2D.begin(g,true)) {
            if (this==DAWN) {
                int gold=tint(color,.37f*alpha), pearl=tint(0xfff4dc,.24f*alpha);
                v.godRays(x,y,h*.85,t*.06,16,tint(color,.10f*alpha));
                v.lensFlare(x,y,w*.38,r*.085,gold,pearl);
                for (int side=-1;side<=1;side+=2) {
                    double radius=r*(.88+side*.12), roll=side*(.45+.12*t), tilt=.94+side*.23;
                    v.tiltedRing(x,y,radius,tilt,roll,1.4,0,TAU,96,gold,true);
                    v.tiltedTicks(x,y,radius,tilt,roll,t*side*.18,72,6,r*.12,.9,pearl);
                    double span=w*(.29+.012*sin(t*1.55));
                    v.seraphWing(x+side*w*.21,h*.47,span,side,sin(t*1.55),
                            tint(color,.19f*alpha),tint(0xffefce,.12f*alpha));
                    for (int i=0;i<6;i++) {
                        double u=x+side*(.05+i*.056)*w, z=x+(u-x)*1.72;
                        v.quad(u,0,u+5,0,z+24,h*.88,z,h*.88,tint(color,alpha*(.046f+.019f*Mth.sin(t+i))),0);
                    }
                }
            } else if (this==JUDGE) {
                double step=floor(t*2), click=min(1,(t*2-step)*5);
                v.sawGear(x,y,r*1.23,(step+click*click*(3-2*click))*PI/12,
                        tint(color,.4f*alpha),tint(0x72acff,.32f*alpha));
                for (int side=-1;side<=1;side+=2) {
                    for (int row=0;row<2;row++) {
                        double x0=x+side*w*.52, y0=h*(.02+.85*row), x1=x+side*r*.62, y1=y+r*(row-.5);
                        double sag=r*(.09+.05*sin(3*t+row));
                        int arc=tint(row==0?color:0x568fff,alpha*.42f);
                        v.chainStrand(x0,y0,x1,y1,sag,max(4,r*.09),tint(0xa6a1be,.21f*alpha),arc,t*3);
                        double px=x0,py=y0;
                        for (int i=1;i<=32;i++) {
                            double u=i/32., z=y0+(y1-y0)*u+sag*sin(u*PI)+3*sin(i*37+floor(t*13));
                            double nx=x0+(x1-x0)*u;
                            if ((u+t*.68+row*.5)%1<.21) v.glowSegment(px,py,nx,z,1.3,arc);
                            px=nx; py=z;
                        }
                    }
                    double last = 0;
                    for (int i = 1; i <= 42; i++) {
                        double dx = 4 + 13 * Math.abs(Math.sin(i * 87.2 + t * 2));
                        double edge = side < 0 ? 0 : w;
                        float pulse = .18f + .15f * Mth.sin(t * 3 + i * .4f);
                        v.glowSegment(edge - side * last, (i - 1) * h / 42, edge - side * dx, i * h / 42,
                                .85, tint(Math.sin(t * 3 + i * .34) * side > 0 ? color : 0x468aff, alpha * pulse));
                        last = dx;
                    }
                }
            } else {
                for (int i=0;i<4;i++) {
                    double tilt=1.17+.07*i, roll=-.36+.17*i+.08*sin(t*.37+i);
                    int ink=tint(i%2==0?color:0xffc671,alpha*(.47f-.06f*i));
                    v.tiltedRing(x,y,r*(.81+i*.21),tilt,roll,2.6-i*.45,0,TAU,96,ink,true);
                }
                for (int i=0;i<96;i++) {
                    double f=(i*.618034+t*.13)%1, a=i*2.4-f*f*9;
                    double radius=r*(1.98-1.7*f), u=x+radius*cos(a), z=y+radius*.45*sin(a);
                    v.shard(u,z,1.2+i%3,a,tint(0xffca77,alpha*.5f*(float)sin(f*PI)));
                    if (i%6==0) for (int j=1;j<=12;j++) {
                        double b=a+j*.09, d=radius*(1+j*.04);
                        double nx=x+d*cos(b), ny=y+d*.45*sin(b);
                        v.glowSegment(u,z,nx,ny,1.3,tint(0x8147df,alpha*.24f*(1-j/13f)));
                        u=nx; z=ny;
                    }
                }
            }
            if (this!=FAMINE) for (int i = 0; i < 72; i++) {
                double p = (i * .618 + t * (.043 + .009 * (i % 5))) % 1;
                double px = (i * .381966 % 1) * w + Math.sin(i + p * 9) * 9;
                double py = h * (1 - p);
                int ink = tint(this == DAWN && i%3==1 ? Mth.hsvToRgb(i/72f,.42f,1) : color,
                        alpha * .39f * (float)Math.sin(p * Math.PI));
                if (this == DAWN && i % 6 == 0) v.feather(px, py, 8, t + i, ink);
                else v.shard(px, py, 1.4 + i % 3, -1.6 + .4 * Math.sin(i + t), ink);
            }
        }
        if (this==FAMINE) try (var v=ApocalypseVector2D.begin(g,false)) {
            v.disc(x,y,r*.55,tint(0x020109,alpha),tint(0x080212,.93f*alpha));
            v.glowRing(x,y,r*.55,2,0,TAU,96,tint(color,.51f*alpha));
            v.tiltedRing(x,y,r*1.18,1.31,-.17,2,0,PI,64,tint(0xffcf86,.48f*alpha),true);
        }
    }

    public void landing(GuiGraphics g, float x, float y, float p, float alpha) {
        if (p < 0 || p >= 1) return;
        try (var v = ApocalypseVector2D.begin(g, true)) {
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
