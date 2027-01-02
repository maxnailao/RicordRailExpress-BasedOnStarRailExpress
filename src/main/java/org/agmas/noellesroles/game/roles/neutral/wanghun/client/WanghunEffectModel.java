package org.agmas.noellesroles.game.roles.neutral.wanghun.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import java.util.ArrayList;
import java.util.List;

/** 黑铁祭坛与带刺骨链的缓存几何模型。仅在客户端绘制，不参与射线或碰撞。 */
final class WanghunEffectModel {
    private record Face(Vector3f[] points, Vector3f normal, int color, boolean glow) {}
    private static final int FULL_LIGHT = 15728880;
    private static final Mesh ALTAR = altar(48), DISTANT_ALTAR = altar(24), SMALL_ALTAR=altar(12),
            LINK = link(false,12), LOW_LINK=link(false,6), CUFF = link(true,12),
            SPIRAL=spiral(22), LOW_SPIRAL=spiral(10), IMPALE_SPIKE=impaleSpike();
    private WanghunEffectModel() {}

    private static final class Mesh {
        final List<Face> faces = new ArrayList<>();
        void quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int color, boolean glow) {
            Vec3 normal = b.subtract(a).cross(c.subtract(a));
            if(normal.lengthSqr()<1E-12)normal=c.subtract(a).cross(d.subtract(a));
            normal=normal.normalize();
            faces.add(new Face(new Vector3f[]{a.toVector3f(), b.toVector3f(), c.toVector3f(), d.toVector3f()}, normal.toVector3f(), color, glow));
        }
        void draw(PoseStack p, VertexConsumer v, int light) {
            var pose = p.last();
            for (var face : faces) for (var point : face.points)
                v.addVertex(pose.pose(), point.x, point.y, point.z).setColor(face.color).setUv(.5F,.5F)
                        .setOverlay(OverlayTexture.NO_OVERLAY).setLight(face.glow ? FULL_LIGHT : light)
                        .setNormal(pose, face.normal.x, face.normal.y, face.normal.z);
        }
    }
    private static Vec3 polar(double radius, double angle, double y) { return new Vec3(Math.cos(angle)*radius,y,Math.sin(angle)*radius); }
    private static void band(Mesh mesh, int count, double inner, double outer, double bottom, double top, int color, boolean glow) {
        for (int i=0;i<count;i++) {
            double a=i*Math.PI*2/count,b=(i+1)*Math.PI*2/count;
            Vec3 ia=polar(inner,a,top),ib=polar(inner,b,top),oa=polar(outer,a,top),ob=polar(outer,b,top);
            mesh.quad(ia,ib,ob,oa,color,glow);
            mesh.quad(oa,ob,polar(outer,b,bottom),polar(outer,a,bottom),color,glow);
            mesh.quad(ib,ia,polar(inner,a,bottom),polar(inner,b,bottom),color,glow);
        }
    }
    private static void spike(Mesh m, Vec3 base, Vec3 tip, double radius, int color, boolean glow) {
        Vec3 axis=tip.subtract(base).normalize();
        Vec3 side=axis.cross(Math.abs(axis.y)<.9?new Vec3(0,1,0):new Vec3(1,0,0)).normalize().scale(radius);
        Vec3 other=axis.cross(side).normalize().scale(radius);
        for(int i=0;i<4;i++) {
            double a=i*Math.PI/2,b=(i+1)*Math.PI/2;
            Vec3 p=base.add(side.scale(Math.cos(a))).add(other.scale(Math.sin(a)));
            Vec3 q=base.add(side.scale(Math.cos(b))).add(other.scale(Math.sin(b)));
            m.quad(p,q,tip,tip,color,glow);
        }
    }
    private static Mesh altar(int segments) {
        var m=new Mesh();
        band(m,segments,.82,1.13,.015,.10,0xFF252329,false);
        band(m,segments,1.10,1.16,.035,.065,0xFF4A363D,false);
        band(m,segments,.81,.855,.07,.114,0xFFE32940,true);
        band(m,segments,.935,.975,.10,.116,0xFF8A142A,true);
        band(m,segments,1.03,1.08,.10,.125,0xFF42343C,false);
        // 洞口底面遮住原方块表面，中心保持近黑色，环壁具有真实厚度。
        band(m,segments,0,.81,.024,.026,0xFF10060C,true);
        for(int i=0;i<12;i++) {
            double a=i*Math.PI/6;
            Vec3 base=polar(1.045,a,.13);
            spike(m,base,polar(1.09,a,.21),.043,0xFF706067,false);
            spike(m,polar(.89,a-.035,.12),polar(.91,a+.035,.125),.024,0xFFFF4052,true);
            spike(m,polar(.91,a+.035,.125),polar(.92,a-.025,.17),.019,0xFFCC1939,true);
        }
        for(int i=0;i<6;i++) {
            double a=i*Math.PI/3;
            spike(m,polar(.8,a,.07),polar(.73,a,.22),.06,0xFF68152C,false);
        }
        return m;
    }
    private static Mesh link(boolean cuff,int count) {
        var m=new Mesh();
        double width=cuff?.18:.095,height=cuff?.18:.16,tube=cuff?.033:.027;
        for(int i=0;i<count;i++) {
            double a=i*Math.PI*2/count,b=(i+1)*Math.PI*2/count;
            for(int j=0;j<4;j++) {
                double u=j*Math.PI/2,w=(j+1)*Math.PI/2;
                m.quad(linkPoint(a,u,width,height,tube),linkPoint(b,u,width,height,tube),
                        linkPoint(b,w,width,height,tube),linkPoint(a,w,width,height,tube),
                        i%3==0?0xFF897166:0xFFB18C75,false);
            }
        }
        for(int s:new int[]{-1,1}) spike(m,new Vec3(s*width,0,0),new Vec3(s*(width+.075),.045,0),.033,0xFF771A30,false);
        return m;
    }
    private static Mesh spiral(int segments) {
        var mesh=new Mesh();
        for(int arm=0;arm<4;arm++)for(int j=0;j<segments;j++) {
            double t=j/(double)segments,u=(j+1D)/segments;
            double a=arm*Math.PI/2+t*4,b=arm*Math.PI/2+u*4;
            double r=.075+t*.69,s=.075+u*.69;
            mesh.quad(polar(r,a,.029),polar(s,b,.029),polar(s+.018,b,.029),polar(r+.018,a,.029),0xFF66122B,true);
        }
        return mesh;
    }
    private static Vec3 linkPoint(double a,double t,double width,double height,double tube) {
        return new Vec3(Math.cos(a)*(width+Math.cos(t)*tube),Math.sin(a)*(height+Math.cos(t)*tube),Math.sin(t)*tube);
    }

    /** 旋涡绞刺的弯曲四棱锥，预建网格后只缩放伸出长度。 */
    private static Mesh impaleSpike() {
        var mesh=new Mesh();
        for(int i=0;i<12;i++)for(int face=0;face<4;face++) {
            double t=i/12D,u=(i+1)/12D,a=face*Math.PI/2,b=(face+1)*Math.PI/2;
            mesh.quad(impalePoint(t,a),impalePoint(u,a),impalePoint(u,b),impalePoint(t,b),
                    face==0?0xFFFFAA91:face==1?0xFFEC304C:0xFF6C132F,true);
        }
        return mesh;
    }
    private static Vec3 impalePoint(double t,double angle) {
        double radius=.115*(1-t);
        return new Vec3(.22*Math.sin(t*Math.PI)+Math.cos(angle)*radius,t,
                .09*Math.sin(t*Math.PI*2)+Math.sin(angle)*radius);
    }
    static void impaleSpike(PoseStack p,VertexConsumer v,double length,double extension) {
        if(extension<=.001)return;
        p.pushPose();p.scale(1,(float)(length*extension),1);IMPALE_SPIKE.draw(p,v,FULL_LIGHT);p.popPose();
    }

    static void portal(PoseStack p, VertexConsumer v, Vec3 at, double scale, double time, int light, boolean distant) {
        if(scale<.005)return;
        p.pushPose();p.translate(at.x,at.y,at.z);p.scale((float)scale,(float)scale,(float)scale);
        boolean small=scale<.3;
        (small?SMALL_ALTAR:distant?DISTANT_ALTAR:ALTAR).draw(p,v,light);
        // 四条缓慢旋动的暗红螺旋，与实体金属环独立运动。
        p.pushPose();p.mulPose(new Quaternionf().rotateY(phase(time,.045)));
        (distant||small?LOW_SPIRAL:SPIRAL).draw(p,v,FULL_LIGHT);p.popPose();
        if(!distant&&!small) for(int i=0;i<7;i++) {
            double age=((time+i*6)%42)/42D,a=i*2.399+time*.01;
            Vec3 ember=polar(.35+age*.38,a,.09+age*.48);
            p.pushPose();p.translate(ember.x,ember.y,ember.z);
            p.mulPose(new Quaternionf().rotateY((float)(a%(Math.PI*2))).rotateZ(phase(time,.06)));
            WanghunWorldEffects.cube(p,v,.018F,.035F,.018F,0xFFC82A3D,FULL_LIGHT);p.popPose();
        }
        p.popPose();
    }
    /** 先用双精度归约角度再转 float，避免运行很久的地图丢失帧间旋转精度。 */
    private static float phase(double time,double speed) { return (float)((time*speed)%(Math.PI*2)); }
    /** 弧垂逐步收紧。环的长轴沿曲线切线，邻环交错九十度。 */
    static void chain(PoseStack p,VertexConsumer v,Vec3 from,Vec3 to,double sag,double extension,int light,boolean distant) {
        Vec3 delta=to.subtract(from);double length=delta.length();if(length<.04||extension<=0)return;
        // 固定链环节距，只让末端链环连续长出；禁止每变一环就重新均分整条链。
        double pitch=Math.max(.205,length/(distant?44:100));
        double revealed=length*Math.clamp(extension,0,1);
        int visible=Math.min(distant?44:100,(int)Math.ceil(revealed/pitch));
        var rotation=new Quaternionf();var axis=new Vector3f();
        for(int i=0;i<visible;i++) {
            double coverage=Math.clamp((revealed-i*pitch)/pitch,0,1);
            if(coverage<.0001)continue;
            double t=(i+coverage*.5)*pitch/length;
            p.pushPose();p.translate(from.x+delta.x*t,from.y+delta.y*t-4*sag*t*(1-t),from.z+delta.z*t);
            axis.set((float)delta.x,(float)(delta.y-4*sag*(1-2*t)),(float)delta.z).normalize();
            p.mulPose(rotation.rotationTo(0,1,0,axis.x,axis.y,axis.z));
            if(i%2!=0)p.mulPose(rotation.rotationY((float)Math.PI/2));
            float growth=(float)(coverage*coverage*(3-2*coverage));
            p.scale(growth,growth,growth);
            (distant||length>6?LOW_LINK:LINK).draw(p,v,light);p.popPose();
        }
    }
    static void cuff(PoseStack p,VertexConsumer v,Vec3 at,int light,float tilt) {
        p.pushPose();p.translate(at.x,at.y,at.z);
        p.mulPose(new Quaternionf().rotateX((float)Math.PI/2).rotateY(tilt));CUFF.draw(p,v,light);p.popPose();
    }
    private static void quad(PoseStack p,VertexConsumer v,Vec3 a,Vec3 b,Vec3 c,Vec3 d,int color,int light) {
        for(var point:new Vec3[]{a,b,c,d})v.addVertex(p.last().pose(),(float)point.x,(float)point.y,(float)point.z)
                .setColor(color).setUv(.5F,.5F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p.last(),0,1,0);
    }
}
