package org.agmas.noellesroles.game.roles.neutral.chara.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import static net.exmo.sre.loading.CinemaUiBridge.*;
import static org.agmas.noellesroles.game.roles.neutral.chara.CharaSounds.*;

/** 两屏共享的笔触与逐字旁白。时间由各自演出提供。 */
final class CharaEndingInk {
    static float ease(float x) {
        x = Math.clamp(x, 0, 1);
        return x*x*(3-2*x);
    }

    static int tint(int rgb, float opacity) {
        return rgb & 0xffffff | Math.clamp(Math.round(255*opacity),0,255)<<24;
    }

    static void glow(GuiGraphics g, float x, float y, float w, float h, float a) {
        if (a > .005F && w > 0 && h > 0)
            fillRadialGlow(g,x,y,w,h,tint(0xff102e,a),0x00bf0024,true);
    }

    static void beam(GuiGraphics g, float x, float y, float u, float v, float size, float a) {
        if (a <= 0) return;
        var buf = quads(g,true);
        var m = g.pose().last().pose();
        float length=(float)Math.hypot(u-x,v-y);
        if(length<.001F) return;
        float nx=(v-y)/length*size,ny=(x-u)/length*size;
        for(int side=-1;side<=1;side+=2){
            float inner=0;
            int hot=tint(0xff0624,a);
            for(int i=1;i<=4;i++){
                float outer=side*i*i;
                int cold=tint(0xff0923,i==4?0:a*.68F/(i*i));
                putQuad(buf,m,x+nx*inner,y+ny*inner,hot,u+nx*inner,v+ny*inner,hot,
                        u+nx*outer,v+ny*outer,cold,x+nx*outer,y+ny*outer,cold);
                inner=outer;
                hot=cold;
            }
        }
        putStrokeSegment(buf,m,x,y,u,v,size*.53F,tint(0xffeee6,a));
    }

    static void blade(GuiGraphics g, float length, float energy) {
        float x=g.guiWidth()/2, y=g.guiHeight()/2;
        glow(g,x,y,36,115,.27F*energy);
        beam(g,x,y-length,x,y+length,1.6F,energy);
    }

    static void shock(GuiGraphics g,float x,float y,float r,float a) {
        if (r<1 || a<=0) return;
        glow(g,x,y,r*1.45F,r*1.45F,a*.48F);
        var b=quads(g,true);
        var m=g.pose().last().pose();
        putRing(b,m,x,y,r*.90F,r,tint(0xff182c,.21F*a),96);
        putRing(b,m,x,y,r,r+1,tint(0xffaba0,a),96);
    }

    static void dust(GuiGraphics g,float seconds,float a) {
        if (!CharaEraseTheater.full() || a<=0) return;
        var b=triangles(g,true);
        var m=g.pose().last().pose();
        for(int i=0;i<52;i++){
            float x=(i*113.7F)%g.guiWidth()+6*(float)Math.sin(i+seconds*.42);
            float y=g.guiHeight()-(i*83+seconds*(4+i%9))%g.guiHeight();
            float r=.8F+(i%5)*.55F;
            putRadialGlow(b,m,x,y,r,r*1.4F,tint(0xff472c,a*(.6F+.3F*(float)Math.sin(i+seconds))),0x00ff0018,8);
        }
    }

    static void shards(GuiGraphics g,float x,float y,float age,int seed) {
        if (!CharaEraseTheater.full() || age<0 || age>=1) return;
        var b=quads(g,true);
        var m=g.pose().last().pose();
        for(int i=0;i<10;i++){
            float angle=seed*2.7F+i*2.4F;
            float r=age*(14+i*3);
            putDiamond(b,m,x+r*(float)Math.cos(angle),y+r*(float)Math.sin(angle)+age*age*11,
                    1.3F-age,tint(i%3==0?0xceb9b8:0xff1526,1-age));
        }
    }

    private int syllable=-1;

    void type(GuiGraphics g,String raw,float elapsed,float duration,float alpha,int x,int y,int wrap,boolean narrator) {
        if (elapsed<=0 || alpha<.025F) return;
        String plain=CharaFont.plain(raw);
        int count=Math.min(plain.length(),1+(int)(plain.length()*elapsed/duration));
        int id=31*raw.hashCode()+count;
        if (elapsed<duration && id!=syllable) {
            syllable=id;
            CharaDialogueOverlay.voice(plain.charAt(count-1),narrator?TXT_NARRATOR:TXT_CHARA);
        }
        var f=Minecraft.getInstance().font;
        var text=CharaFont.rich(raw,count);
        int color=tint(0xffffff,alpha*ease(elapsed/100));
        if ((color>>>24)<5) return;
        if(wrap==0) g.drawString(f,text,x-f.width(CharaFont.rich(raw,-1))/2,y,color,false);
        else for(var row:f.split(text,wrap)){
            g.drawString(f,row,x,y,color,false);
            y+=12;
        }
    }
}
