package org.agmas.noellesroles.game.apocalypse.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;

import static java.lang.Math.*;

/** 同一矩阵下的图形合并为一次提交。颜色用 ARGB，角度和扫角均用弧度。 */
final class ApocalypseVector2D implements AutoCloseable {
    private static final double TAU = PI * 2;
    private final GuiGraphics graphics;
    private final Matrix4f matrix;
    private final BufferBuilder buffer;

    static ApocalypseVector2D begin(GuiGraphics g, boolean additive) {
        return new ApocalypseVector2D(g, additive);
    }

    private ApocalypseVector2D(GuiGraphics g, boolean additive) {
        graphics = g;
        g.flush();
        g.setColor(1, 1, 1, 1);
        matrix = g.pose().last().pose();
        RenderSystem.enableBlend();
        RenderSystem.disableCull();
        if (additive) RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA,
                GlStateManager.DestFactor.ONE, GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        else RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
    }

    @Override public void close() { end(graphics); }

    void end(GuiGraphics g) {
        try {
            var mesh = buffer.build();
            if (mesh != null) BufferUploader.drawWithShader(mesh);
        } finally {
            RenderSystem.defaultBlendFunc();
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
            g.setColor(1, 1, 1, 1);
            g.flush();
        }
    }

    static int fade(int c, double alpha) {
        return (c & 0xffffff) | ((int) round((c >>> 24) * clamp(alpha, 0, 1)) << 24);
    }

    private static int core(int c) { return c | 0xfff8ee; }

    private void vertex(double x, double y, int c) {
        buffer.addVertex(matrix, (float)x, (float)y, 0).setColor(c);
    }

    void quad(double x, double y, double u, double v, double a, double b, double h, double k, int near, int far) {
        vertex(x,y,near);
        vertex(u,v,near);
        vertex(a,b,far);
        vertex(h,k,far);
    }

    private void band(double x, double y, double inner, double outer, double start, double sweep,
                      int steps, int inside, int outside) {
        double u = cos(start), v = sin(start);
        for (int i = 1; i <= steps; i++) {
            double t = start + sweep * i / steps, a = cos(t), b = sin(t);
            quad(x+u*inner,y+v*inner,x+a*inner,y+b*inner,x+a*outer,y+b*outer,x+u*outer,y+v*outer,inside,outside);
            u = a;
            v = b;
        }
    }

    void disc(double x, double y, double r, int center, int edge) {
        band(x,y,0,r,0,TAU,64,center,edge);
    }

    void radialGlow(double x, double y, double r, int c) {
        disc(x,y,r,c,fade(c,0));
        disc(x,y,r*.42,fade(core(c),.6),fade(c,0));
    }

    void ring(double x, double y, double r, double width, double start, double sweep, int steps, int c) {
        double inner = max(0,r-width*.5), outer = r+width*.5;
        band(x,y,inner,outer,start,sweep,steps,c,c);
        band(x,y,outer,outer+.45,start,sweep,steps,c,fade(c,0));
        band(x,y,max(0,inner-.45),inner,start,sweep,steps,fade(c,0),c);
    }

    void glowRing(double x, double y, double r, double width, double start, double sweep, int steps, int c) {
        band(x,y,max(0,r-width*4),r,start,sweep,steps,fade(c,0),fade(c,.38));
        band(x,y,r,r+width*4,start,sweep,steps,fade(c,.38),fade(c,0));
        ring(x,y,r,width,start,sweep,steps,c);
        band(x,y,r-width*.16,r+width*.16,start,sweep,steps,core(c),core(c));
    }

    void segment(double x, double y, double u, double v, double width, int c) {
        double f = .5/max(.0001,hypot(u-x,v-y)), a = (y-v)*f, b = (u-x)*f;
        quad(x-a*width,y-b*width,u-a*width,v-b*width,u+a*width,v+b*width,x+a*width,y+b*width,c,c);
        for (int i=-1; i<=1; i+=2) {
            double d = width*i, e = (width+.95)*i;
            quad(x+a*d,y+b*d,u+a*d,v+b*d,u+a*e,v+b*e,x+a*e,y+b*e,c,fade(c,0));
        }
    }

    void glowSegment(double x, double y, double u, double v, double width, int c) {
        segment(x,y,u,v,width*3.8,fade(c,.15));
        segment(x,y,u,v,width,c);
        segment(x,y,u,v,width*.27,fade(core(c),.68));
    }

    void glowLine(double x, double y, double angle, double length, double width, int c) {
        glowSegment(x,y,x+cos(angle)*length,y+sin(angle)*length,width,c);
    }

    void starPolygon(double x, double y, double r, double turn, int points, int skip, double width, int c) {
        for (int i=0; i<points; i++) {
            double a=turn+TAU*i/points, b=a+TAU*skip/points;
            glowSegment(x+r*cos(a),y+r*sin(a),x+r*cos(b),y+r*sin(b),width,c);
        }
    }

    void octagram(double x, double y, double r, double turn, int c) {
        starPolygon(x,y,r,turn,8,2,max(.45,r*.023),c);
    }

    void sawGear(double x, double y, double r, double turn, int red, int blue) {
        for (int i=0; i<12; i++) {
            double t=turn+i*PI/6, tip=t+.38;
            int c=i%2==0 ? red : blue;
            glowRing(x,y,r*.79,.8,t,PI/6,8,c);
            double a=x+r*cos(tip), b=y+r*sin(tip);
            quad(a,b,a,b,x+r*.72*cos(t+.49),y+r*.72*sin(t+.49),x+r*.72*cos(t),y+r*.72*sin(t),c,fade(c,0));
            glowSegment(x+r*.79*cos(t),y+r*.79*sin(t),a,b,max(.55,r*.025),c);
            glowSegment(a,b,x+r*.79*cos(t+.49),y+r*.79*sin(t+.49),.55,c);
        }
    }

    void godRays(double x, double y, double r, double turn, int count, int c) {
        for (int i=0; i<count; i++) {
            double a=turn+i*TAU/count, d=r*(.82+.18*cos(i*17+turn)), w=1.8/count;
            quad(x,y,x,y,x+d*cos(a-w),y+d*sin(a-w),x+d*cos(a+w),y+d*sin(a+w),c,fade(c,0));
        }
    }

    void feather(double x, double y, double size, double angle, int c) {
        double u=cos(angle)*size, v=sin(angle)*size;
        for (int i=0; i<12; i++) {
            double a=i/12., b=(i+1)/12., h=sin(a*PI), k=sin(b*PI);
            double ax=x+a*u-.11*h*v, ay=y+a*v+.11*h*u, bx=x+b*u-.11*k*v, by=y+b*v+.11*k*u;
            for (int side=-1; side<=1; side+=2) {
                double w=side*.17;
                quad(ax,ay,bx,by,bx-(v*w+.09*u)*k,by+(u*w-.09*v)*k,
                        ax-(v*w+.09*u)*h,ay+(u*w-.09*v)*h,c,fade(c,.04));
            }
            segment(ax,ay,bx,by,.55,fade(core(c),1-a*.6));
        }
    }

    void shard(double x, double y, double size, double angle, int c) {
        double u=cos(angle)*size, v=sin(angle)*size;
        quad(x-u*.3,y-v*.3,x+u,y+v,x-v*.2,y+u*.2,x-v*.2,y+u*.2,c,fade(c,.1));
        quad(x-u*.3,y-v*.3,x+u,y+v,x+v*.14,y-u*.14,x+v*.14,y-u*.14,core(c),c);
    }

    void sweepingWave(double x, double height, double depth, int c) {
        for (int i=0; i<64; i++) {
            double a=i/32.-1, b=a+1./32, u=x-a*a*depth, v=x-b*b*depth;
            double y=i*height/64, z=(i+1)*height/64;
            quad(u,y,v,z,v-depth,z,u-depth,y,c,fade(c,0));
            glowSegment(u,y,v,z,1.15,c);
        }
    }

    void edgeFrameGlow(double w, double h, double d, int c) {
        int zero=fade(c,0);
        quad(0,0,w,0,w-d,d,d,d,c,zero);
        quad(w,0,w,h,w-d,h-d,w-d,d,c,zero);
        quad(w,h,0,h,d,h-d,w-d,h-d,c,zero);
        quad(0,h,0,0,d,d,d,h-d,c,zero);
    }

    void metallicScale(double x, double y, double r, double tilt, double split, int gold, int blue) {
        double base=y+r*.72;
        int light=core(gold), bronze=gold & 0xff977249;
        quad(x-r*.065,y,x-r*.11,base,x+r*.11,base,x+r*.065,y,light,bronze);
        segment(x-r*.025,y,x-r*.05,base,r*.025,light);
        for (int i=0; i<3; i++) {
            double w=r*(.2+i*.09), h=base+i*r*.06;
            quad(x-w,h,x+w,h,x+w+.04*r,h+r*.06,x-w-.04*r,h+r*.06,light,bronze);
        }
        for (int side=-1; side<=1; side+=2) {
            int ink=side<0 ? gold : blue;
            double shift=side*split*r*.48, x0=x+shift, y0=y+(split*.4+split*split)*r;
            double u=x0+side*r*cos(tilt+side*split), v=y0+side*r*sin(tilt+side*split);
            quad(x0,y0,u,v,u,v+r*.105,x0,y0+r*.105,light,bronze);
            glowSegment(x0,y0,u,v,r*.024,gold);
            for (int j=1;j<8;j++) {
                double f=j/8.;
                disc(x0+(u-x0)*f,y0+(v-y0)*f+r*.058,r*.024,light,bronze);
            }
            quad(u-r*.28,v+r*.65,u+r*.28,v+r*.65,u+r*.13,v+r*.76,u-r*.13,v+r*.76,light,bronze);
            radialGlow(u,v,r*.14,ink);
            for (int i=-1; i<=1; i++) {
                double h=v+r*(.64+.06*(1-abs(i)));
                segment(u,v,u+i*r*.28,h,r*.012,light);
                for (int j=1; j<6; j++) disc(u+i*r*.28*j/6,v+(h-v)*j/6,r*.021,light,bronze);
            }
            for (int i=0; i<2; i++)
                glowRing(u,v+r*(.39+i*.06),r*(.39-i*.035),r*.035,.77,PI-1.54,28,ink);
            glowSegment(u-r*.285,v+r*.65,u+r*.285,v+r*.65,r*.028,ink);
            shard(x+side*r*.16,base-r*.06,r*.17,side<0 ? -2.6 : -.54,gold);
        }
        radialGlow(x,y,r*.4,gold);
        disc(x,y,r*.11,light,gold);
        glowRing(x,y,r*.16,.8,0,TAU,40,gold);
    }
}
