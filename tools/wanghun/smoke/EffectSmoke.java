package org.agmas.noellesroles.smoke;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.roles.neutral.wanghun.client.WanghunPullRender;
import org.joml.Matrix4f;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

/** 仅测试模组运行的几何与顶点裁切断言。 */
public final class EffectSmoke {
    private static void check(boolean pass,String message){
        if(!pass)throw new AssertionError(message);
        System.out.println("WANGHUN_ASSERT_PASS "+message);
    }
    public static void run(){
        try {
            Class<?> model=Class.forName("org.agmas.noellesroles.game.roles.neutral.wanghun.client.WanghunEffectModel");
            for(String name:new String[]{"ALTAR","LINK","CUFF"}){
                var field=model.getDeclaredField(name);field.setAccessible(true);Object mesh=field.get(null);
                var faces=mesh.getClass().getDeclaredField("faces");faces.setAccessible(true);
                check(((List<?>)faces.get(mesh)).size()>(name.equals("ALTAR")?600:48),"detailed solid mesh "+name);
            }
            List<float[]> output=new ArrayList<>();
            VertexConsumer recorder=(VertexConsumer)Proxy.newProxyInstance(EffectSmoke.class.getClassLoader(),new Class[]{VertexConsumer.class},
                    (proxy,method,args)->{
                        if(method.getName().equals("addVertex")){
                            if(args.length==3)output.add(new float[]{(float)args[0],(float)args[1],(float)args[2]});
                            else if(args.length==4&&args[0] instanceof Matrix4f matrix){
                                var p=matrix.transformPosition(new org.joml.Vector3f((float)args[1],(float)args[2],(float)args[3]));
                                output.add(new float[]{p.x,p.y,p.z});
                            }
                        }
                        return method.getReturnType()==VertexConsumer.class?proxy:null;
                    });
            MultiBufferSource source=type->recorder;
            var clipped=new WanghunPullRender(source,new Matrix4f(),0);
            var v=clipped.getBuffer(RenderType.entitySolid(Noellesroles.id("textures/misc/wanghun_white.png")));
            for(float[] p:new float[][]{{-1,-1,0},{1,-1,0},{1,1,0},{-1,1,0}})
                v.addVertex(p[0],p[1],p[2]).setColor(255,255,255,255).setUv(.5F,.5F).setUv1(0,0).setUv2(240,240).setNormal(0,0,1);
            clipped.finish();
            check(output.size()==4&&output.stream().allMatch(p->p[1]>=0),"pull clips body at portal plane");
            output.clear();
            var rotation=new Matrix4f().rotateX(.63F).rotateY(.4F);
            clipped=new WanghunPullRender(source,rotation,0);
            v=clipped.getBuffer(RenderType.entitySolid(Noellesroles.id("textures/misc/wanghun_white.png")));
            for(float[] p:new float[][]{{-1,-2,0},{1,-2,0},{1,-1,0},{-1,-1,0}}){
                var point=new org.joml.Vector3f(p[0],p[1],p[2]);rotation.transformPosition(point);
                v.addVertex(point.x,point.y,point.z).setColor(255,255,255,255).setUv(0,0).setUv1(0,0).setUv2(240,240).setNormal(0,0,1);
            }
            clipped.finish();
            check(output.isEmpty(),"camera rotation preserves clipping plane");
            var start=new net.minecraft.world.phys.Vec3(0,0,15);var portal=new net.minecraft.world.phys.Vec3(0,2,-.6);
            var a=org.agmas.noellesroles.game.roles.neutral.wanghun.client.WanghunWorldEffects.interpolatePull(start,portal,5);
            var b=org.agmas.noellesroles.game.roles.neutral.wanghun.client.WanghunWorldEffects.interpolatePull(start,portal,5.5);
            check(a.feet().distanceToSqr(b.feet())>0,"fractional tick changes pull position");
            var finalPose=org.agmas.noellesroles.game.roles.neutral.wanghun.client.WanghunWorldEffects.interpolatePull(start,portal,10);
            boolean entirelyInside=true;
            for(double x:new double[]{-.3,.3})for(double y:new double[]{0,1.8})for(double z:new double[]{-.3,.3})
                entirelyInside&=finalPose.feet().add(x,y,z).subtract(portal).dot(finalPose.normal())<0;
            check(entirelyInside,"entire player bounds pass through portal plane");
            var chain=model.getDeclaredMethod("chain",com.mojang.blaze3d.vertex.PoseStack.class,VertexConsumer.class,
                    net.minecraft.world.phys.Vec3.class,net.minecraft.world.phys.Vec3.class,double.class,double.class,int.class,boolean.class);
            chain.setAccessible(true);
            output.clear();
            chain.invoke(null,new com.mojang.blaze3d.vertex.PoseStack(),recorder,net.minecraft.world.phys.Vec3.ZERO,
                    new net.minecraft.world.phys.Vec3(0,1.4,0),.2,.051,15728880,false);
            var first=output.stream().map(float[]::clone).toList();output.clear();
            chain.invoke(null,new com.mojang.blaze3d.vertex.PoseStack(),recorder,net.minecraft.world.phys.Vec3.ZERO,
                    new net.minecraft.world.phys.Vec3(0,1.4,0),.2,.052,15728880,false);
            check(first.size()==output.size()&&!java.util.Arrays.equals(first.getFirst(),output.getFirst()),
                    "sub-link extension changes actual mesh vertices without waiting for next whole link");
            output.clear();
            chain.invoke(null,new com.mojang.blaze3d.vertex.PoseStack(),recorder,net.minecraft.world.phys.Vec3.ZERO,
                    new net.minecraft.world.phys.Vec3(0,1.2299,0),0D,1D,15728880,false);
            var before=output.getFirst().clone();output.clear();
            chain.invoke(null,new com.mojang.blaze3d.vertex.PoseStack(),recorder,net.minecraft.world.phys.Vec3.ZERO,
                    new net.minecraft.world.phys.Vec3(0,1.2301,0),0D,1D,15728880,false);
            double delta=0;for(int i=0;i<3;i++)delta+=Math.pow(before[i]-output.getFirst()[i],2);
            check(delta<1E-8,"crossing link-count threshold preserves existing link placement");
            var phase=model.getDeclaredMethod("phase",double.class,double.class);phase.setAccessible(true);
            long oldWorldTime=12_000_000L;float subFrame=1F/6;
            check((double)(oldWorldTime+subFrame)==(double)oldWorldTime,
                    "reproduced old long-world float promotion dropping a rendered subframe");
            check((double)oldWorldTime+subFrame>oldWorldTime,
                    "double frame clock preserves subframe after twelve million world ticks");
            float phaseA=(float)phase.invoke(null,(double)oldWorldTime,.045);
            float phaseB=(float)phase.invoke(null,(double)oldWorldTime+subFrame,.045);
            check(Math.abs(phaseA-phaseB)>.001&&Math.abs(phaseA-phaseB)<.02,
                    "long-running map portal rotation preserves smooth fractional angle");
            var effects=org.agmas.noellesroles.game.roles.neutral.wanghun.client.WanghunWorldEffects.class;
            var receive=effects.getDeclaredMethod("state",net.minecraft.nbt.CompoundTag.class);receive.setAccessible(true);
            var registry=effects.getDeclaredField("rituals");registry.setAccessible(true);
            var rituals=(java.util.Map<?,?>)registry.get(null);
            var mc=net.minecraft.client.Minecraft.getInstance();
            var ownerId=java.util.UUID.randomUUID();var targetId=java.util.UUID.randomUUID();
            var tag=new net.minecraft.nbt.CompoundTag();tag.putUUID("owner",ownerId);tag.putUUID("chainTarget",targetId);
            long now=mc.level.getGameTime();tag.putLong("chainStart",now-54);tag.putLong("tick",now);
            receive.invoke(null,tag);Object original=rituals.get(ownerId);
            double age=org.agmas.noellesroles.game.roles.neutral.wanghun.client.WanghunWorldEffects.ritualAge(targetId);
            tag.putLong("tick",now+100);receive.invoke(null,tag);
            check(rituals.get(ownerId)==original,"repeated or delayed phase-one state keeps animation instance");
            check(age>=54&&org.agmas.noellesroles.game.roles.neutral.wanghun.client.WanghunWorldEffects.ritualAge(targetId)-age<1,
                    "large packet tick correction cannot jump ritual animation age");
            check(org.agmas.noellesroles.game.roles.neutral.wanghun.client.WanghunWorldEffects.sink(targetId,0)>0,
                    "late observer initializes phase-one sink from server event age");
            rituals.remove(ownerId);
            ImpaleSmoke.run(mc);
            System.out.println("WANGHUN_EFFECT_SMOKE_PASS");
        }catch(ReflectiveOperationException error){throw new AssertionError(error);}
    }
}
