package org.agmas.noellesroles.smoke;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.roles.neutral.wanghun.client.WanghunImpaleEffects;
import java.util.ArrayList;
import java.util.UUID;

/** 选定旋涡绞刺的真实顶点、续播、收尾与缓存边界检查。 */
public final class ImpaleSmoke {
    private static void check(boolean ok,String text){if(!ok)throw new AssertionError(text);System.out.println("WANGHUN_IMPALE_ASSERT_PASS "+text);}
    public static void run(Minecraft mc){try{
        check(WanghunImpaleEffects.count()==0,"completed and cancelled real impales leave no visual residue");
        var type=WanghunImpaleEffects.class;var state=type.getDeclaredMethod("state",CompoundTag.class);state.setAccessible(true);
        var event=type.getDeclaredMethod("effect",CompoundTag.class);event.setAccessible(true);
        var render=type.getDeclaredMethod("render",PoseStack.class,VertexConsumer.class,Vec3.class);render.setAccessible(true);
        var offset=type.getDeclaredMethod("portalOffset",int.class,double.class);offset.setAccessible(true);
        var registry=type.getDeclaredField("animations");registry.setAccessible(true);var map=(java.util.Map<?,?>)registry.get(null);
        var id=UUID.randomUUID();var target=UUID.randomUUID();var tag=new CompoundTag();tag.putUUID("owner",id);tag.putString("phase","PHASE_ONE");
        tag.putLong("tick",12_000_022L);var entries=new ListTag();var entry=new CompoundTag();entry.putUUID("target",target);entry.putLong("start",12_000_000L);entries.add(entry);tag.put("visualImpales",entries);
        state.invoke(null,tag);check(WanghunImpaleEffects.age(target)>=22&&WanghunImpaleEffects.age(target)<25,"late observer resumes current impale age");
        Object original=map.values().stream().filter(a->{try{var f=a.getClass().getDeclaredField("start");f.setAccessible(true);return f.getLong(a)==12_000_000L;}catch(Exception e){throw new RuntimeException(e);}}).findFirst().orElseThrow();
        tag.putLong("tick",12_000_035L);state.invoke(null,tag);check(map.containsValue(original)&&WanghunImpaleEffects.age(target)<26,"repeat sync preserves animation clock");
        var low=(Vec3)offset.invoke(null,0,22D);var high=(Vec3)offset.invoke(null,5,22D);var next=(Vec3)offset.invoke(null,0,22.01D);
        check(Math.abs(low.y-.28)<1E-8&&Math.abs(high.y-1.63)<1E-8,"six portals have distinct low-to-high positions");
        check(low.distanceToSqr(next)>1E-9&&low.distanceToSqr(next)<.001,"subtick continuously rotates portal positions");
        var output=new ArrayList<Vec3>();
        VertexConsumer recorder=(VertexConsumer)java.lang.reflect.Proxy.newProxyInstance(ImpaleSmoke.class.getClassLoader(),new Class[]{VertexConsumer.class},(proxy,method,args)->{
            if(method.getName().equals("addVertex")&&args.length==4&&args[0] instanceof org.joml.Matrix4f matrix){var p=matrix.transformPosition(new org.joml.Vector3f((float)args[1],(float)args[2],(float)args[3]));output.add(new Vec3(p.x,p.y,p.z));}
            return method.getReturnType()==VertexConsumer.class?proxy:null;
        });
        render.invoke(null,new PoseStack(),recorder,Vec3.ZERO);
        check(WanghunImpaleEffects.lastDrawn()>=6&&!output.isEmpty(),"actual render emits six portals and spike vertices");
        check(output.size()<16000&&output.stream().allMatch(p->Double.isFinite(p.x)&&Double.isFinite(p.y)&&Double.isFinite(p.z)),"impale mesh is bounded and all vertices finite");
        var model=Class.forName("org.agmas.noellesroles.game.roles.neutral.wanghun.client.WanghunEffectModel");var spike=model.getDeclaredMethod("impaleSpike",PoseStack.class,VertexConsumer.class,double.class,double.class);spike.setAccessible(true);
        output.clear();spike.invoke(null,new PoseStack(),recorder,1.5D,1D);
        check(output.size()==192&&output.stream().anyMatch(p->p.x>.15)&&output.stream().anyMatch(p->p.y>1.4),"cached solid spike has curved profile and full length");
        var before=output.get(5);output.clear();spike.invoke(null,new PoseStack(),recorder,1.5D,.999D);
        check(!output.get(5).equals(before),"spike extension changes vertices within a tick");
        var finish=new CompoundTag();finish.putUUID("owner",id);finish.putUUID("target",target);finish.putString("effect","impale_hit");finish.putLong("tick",12_000_040L);event.invoke(null,finish);
        check(WanghunImpaleEffects.hit(target)&&WanghunImpaleEffects.age(target)==40,"only confirmed hit enters shield-shatter ending");
        tag.put("visualImpales",new ListTag());state.invoke(null,tag);
        check(WanghunImpaleEffects.hit(target),"following empty state preserves confirmed hit ending");
        var target2=UUID.randomUUID();entry.putUUID("target",target2);tag.put("visualImpales",entries);state.invoke(null,tag);
        tag.putString("phase","FINISHED");state.invoke(null,tag);check(!WanghunImpaleEffects.hit(target2),"owner end retracts without fake shield shatter");
        output.clear();render.invoke(null,new PoseStack(),recorder,new Vec3(10000,10000,10000));check(output.isEmpty(),"distant impale emits no geometry");
        WanghunImpaleEffects.clear();check(WanghunImpaleEffects.count()==0&&WanghunImpaleEffects.lastDrawn()==0,"world cleanup removes all impale state");
        System.out.println("WANGHUN_IMPALE_SMOKE_PASS");
    }catch(ReflectiveOperationException e){throw new AssertionError(e);}}
}
