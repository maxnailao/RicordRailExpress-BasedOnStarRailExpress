package org.agmas.noellesroles.game.roles.neutral.wanghun.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.UUID;

/** 六个错层红洞与旋转弯刺。服务端只同步起止事件，客户端连续绘制。 */
public final class WanghunImpaleEffects {
    private record Key(UUID owner,UUID target) {}
    private static final class Animation {
        final Vec3 at;final long start;final double received,initialAge;
        double finished=-1,finishAge;boolean hit;
        Animation(Vec3 at,long start,double age){this.at=at;this.start=start;initialAge=age;received=clock();}
        double age(){return finished<0?Math.min(40,initialAge+clock()-received):finishAge;}
        void finish(boolean success){if(finished>=0)return;finishAge=success?40:age();finished=clock();hit=success;}
    }
    private static final Map<Key,Animation> animations=new HashMap<>();
    private static long lastMillis;
    private static double elapsed;
    private static int lastDrawn;
    private WanghunImpaleEffects() {}
    private static double clock(){
        long now=Util.getMillis();
        if(lastMillis!=0&&!Minecraft.getInstance().isPaused())elapsed+=Math.max(0,now-lastMillis)/50D;
        lastMillis=now;return elapsed;
    }
    private static Vec3 point(CompoundTag tag){return new Vec3(tag.getDouble("x"),tag.getDouble("y"),tag.getDouble("z"));}
    private static void start(Key key,Vec3 at,long start,double age){
        var existing=animations.get(key);if(existing!=null&&existing.start==start)return;
        if(animations.size()>=32&&!animations.containsKey(key))animations.remove(animations.keySet().iterator().next());
        animations.put(key,new Animation(at,start,Math.clamp(age,0,40)));
    }
    static void state(CompoundTag tag){
        UUID owner=tag.getUUID("owner");var live=new HashSet<Key>();var entries=tag.getList("visualImpales",10);
        for(int i=0;i<entries.size();i++){
            var entry=entries.getCompound(i);var key=new Key(owner,entry.getUUID("target"));live.add(key);
            if(!"FINISHED".equals(tag.getString("phase")))start(key,point(entry),entry.getLong("start"),tag.getLong("tick")-entry.getLong("start"));
        }
        for(var entry:animations.entrySet())if(entry.getKey().owner.equals(owner)
                &&(!live.contains(entry.getKey())||"FINISHED".equals(tag.getString("phase"))))entry.getValue().finish(false);
    }
    static void effect(CompoundTag tag){
        var key=new Key(tag.getUUID("owner"),tag.getUUID("target"));String effect=tag.getString("effect");
        if("impale".equals(effect))start(key,point(tag),tag.getLong("tick"),0);
        else {
            var animation=animations.get(key);
            if(animation==null&&"impale_hit".equals(effect)){start(key,point(tag),tag.getLong("tick")-40,40);animation=animations.get(key);}
            if(animation!=null)animation.finish("impale_hit".equals(effect));
        }
    }
    static void tick(){double now=clock();animations.values().removeIf(a->a.finished>=0?now-a.finished>=8:now-a.received+a.initialAge>65);}
    public static void clear(){animations.clear();lastDrawn=0;lastMillis=0;elapsed=0;}
    public static int count(){return animations.size();}
    public static int lastDrawn(){return lastDrawn;}
    public static double age(UUID target){for(var entry:animations.entrySet())if(entry.getKey().target.equals(target))return entry.getValue().age();return -1;}
    public static boolean hit(UUID target){for(var entry:animations.entrySet())if(entry.getKey().target.equals(target))return entry.getValue().hit;return false;}
    /** 绕身位置仅由连续年龄决定，不依赖世界大整数时间或逐刻实体位置包。 */
    static Vec3 portalOffset(int index,double age){
        double angle=index*Math.PI/3+age*.0375;
        return new Vec3(Math.cos(angle)*1.55,.28+index*.27,Math.sin(angle)*1.55);
    }
    static void render(PoseStack p,VertexConsumer v,Vec3 camera){
        lastDrawn=0;double now=clock();
        for(var animation:animations.values()){
            if(animation.at.distanceToSqr(camera)>4096)continue;
            double age=animation.age(),closing=animation.finished<0?1:1-smooth((now-animation.finished)/7);
            double opening=smooth(age/6)*closing,extension=smooth((age-8)/24)*closing;
            if(opening<.001)continue;
            var rotation=new Quaternionf();
            for(int i=0;i<6;i++){
                Vec3 offset=portalOffset(i,age),from=animation.at.add(offset);
                double angle=i*Math.PI/3+age*.0375;
                Vec3 to=animation.at.add(Math.cos(angle+.8)*.27,1.05,Math.sin(angle+.8)*.27);
                Vec3 direction=to.subtract(from);
                p.pushPose();p.translate(from.x,from.y,from.z);
                p.mulPose(rotation.rotationTo(new Vector3f(0,1,0),direction.normalize().toVector3f()));
                WanghunEffectModel.portal(p,v,Vec3.ZERO,.27*opening,age+i*3,15728880,true);
                p.mulPose(rotation.rotationY((float)(angle+.8)));
                WanghunEffectModel.impaleSpike(p,v,direction.length(),extension);p.popPose();lastDrawn++;
            }
            if(animation.hit&&animation.finished>=0){
                double ending=now-animation.finished;
                for(int i=0;i<12;i++){
                    double a=i*2.399,r=.48+ending*.095;
                    Vec3 shard=animation.at.add(Math.cos(a)*r,.4+(i%4)*.37+ending*.025,Math.sin(a)*r);
                    p.pushPose();p.translate(shard.x,shard.y,shard.z);p.mulPose(rotation.rotationXYZ((float)(a+ending*.08),(float)a,.6F));
                    float size=(float)(.065*closing);WanghunWorldEffects.cube(p,v,size,size*2.5F,size,0xFFFF6C79,15728880);p.popPose();
                }
            }
        }
    }
    private static double smooth(double t){t=Math.clamp(t,0,1);return t*t*(3-2*t);}
}
