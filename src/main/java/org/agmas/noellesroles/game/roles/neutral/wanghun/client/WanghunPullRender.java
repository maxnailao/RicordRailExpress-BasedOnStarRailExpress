package org.agmas.noellesroles.game.roles.neutral.wanghun.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 在当前被拉入者的顶点上裁切洞口平面，不改动全局裁切、着色器或其他玩家。 */
public final class WanghunPullRender implements MultiBufferSource {
    private final MultiBufferSource delegate;
    private final Vector4f plane;
    private final Map<RenderType, Clipper> consumers = new HashMap<>();

    public WanghunPullRender(MultiBufferSource delegate, Matrix4f view, double heightFromCamera) {
        this(delegate,view,new Vector4f(0,1,0,(float)-heightFromCamera));
    }
    public WanghunPullRender(MultiBufferSource delegate, Matrix4f view, Vector4f cameraPlane) {
        this.delegate=delegate;
        plane=new Vector4f(cameraPlane);
        new Matrix4f(view).invert().transpose().transform(plane);
    }
    @Override public VertexConsumer getBuffer(RenderType type) {
        // getBuffer 可能触发原版共享缓冲区换层，先完成当前四边形再切换。
        finish();
        if(type.mode()!=VertexFormat.Mode.QUADS)return delegate.getBuffer(type);
        var result=new Clipper(delegate.getBuffer(type),plane);
        consumers.put(type,result);
        return result;
    }
    public void finish() { consumers.values().forEach(Clipper::finish); }

    private static final class Point {
        final float[] a=new float[16];
        Point(float x,float y,float z) {a[0]=x;a[1]=y;a[2]=z;a[6]=255;}
        Point mix(Point other,float t) {
            var result=new Point(0,0,0);
            for(int i=0;i<a.length;i++)result.a[i]=a[i]+(other.a[i]-a[i])*t;
            return result;
        }
        float distance(Vector4f p) {return a[0]*p.x+a[1]*p.y+a[2]*p.z+p.w;}
        void write(VertexConsumer v) {
            v.addVertex(a[0],a[1],a[2]).setColor((int)a[3],(int)a[4],(int)a[5],(int)a[6])
                    .setUv(a[7],a[8]).setUv1((int)a[9],(int)a[10]).setUv2((int)a[11],(int)a[12])
                    .setNormal(a[13],a[14],a[15]);
        }
    }
    private static final class Clipper implements VertexConsumer {
        private final VertexConsumer out;
        private final Vector4f plane;
        private final List<Point> quad=new ArrayList<>(4);
        private final List<Point> polygon=new ArrayList<>(6);
        private final Point[] cached=new Point[10];
        private int used;
        private Point current;
        Clipper(VertexConsumer out,Vector4f plane){this.out=out;this.plane=plane;for(int i=0;i<cached.length;i++)cached[i]=new Point(0,0,0);}
        @Override public VertexConsumer addVertex(float x,float y,float z){
            if(quad.size()==4)flush();
            current=cached[used++];java.util.Arrays.fill(current.a,0);current.a[0]=x;current.a[1]=y;current.a[2]=z;current.a[6]=255;
            quad.add(current);return this;
        }
        @Override public VertexConsumer setColor(int r,int g,int b,int a){current.a[3]=r;current.a[4]=g;current.a[5]=b;current.a[6]=a;return this;}
        @Override public VertexConsumer setUv(float u,float v){current.a[7]=u;current.a[8]=v;return this;}
        @Override public VertexConsumer setUv1(int u,int v){current.a[9]=u;current.a[10]=v;return this;}
        @Override public VertexConsumer setUv2(int u,int v){current.a[11]=u;current.a[12]=v;return this;}
        @Override public VertexConsumer setNormal(float x,float y,float z){current.a[13]=x;current.a[14]=y;current.a[15]=z;return this;}
        void finish(){if(quad.size()==4)flush();}
        private void flush(){
            polygon.clear();
            Point previous=quad.getLast();float before=previous.distance(plane);
            for(var point:quad){
                float after=point.distance(plane);
                if((before>=0)!=(after>=0)){
                    var mixed=cached[used++];float t=before/(before-after);
                    for(int i=0;i<mixed.a.length;i++)mixed.a[i]=previous.a[i]+(point.a[i]-previous.a[i])*t;
                    polygon.add(mixed);
                }
                if(after>=0)polygon.add(point);
                previous=point;before=after;
            }
            if(polygon.size()==4)for(var point:polygon)point.write(out);
            else for(int i=1;i+1<polygon.size();i++){
                polygon.getFirst().write(out);polygon.get(i).write(out);polygon.get(i+1).write(out);polygon.get(i+1).write(out);
            }
            quad.clear();current=null;used=0;
        }
    }
}
