package org.agmas.noellesroles.game.roles.neutral.wanghun.client;

import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.Util;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.roles.neutral.wanghun.WanghunRules;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.Map;
import java.util.HashMap;

/** 已确认红手模型的客户端表面装饰，以及链锁红洞。不会创建实体或碰撞。 */
public final class WanghunWorldEffects {
    private record Box(Matrix4f transform, float x, float y, float z, int color) {}
    private record Arm(Vec3 at, Vec3 normal, long start, float scale, float twist) {}
    private record Thrust(UUID owner, UUID target, Vec3 start, Vec3 end, long tick, long serverTick) {}
    private record Ending(UUID owner, UUID target, Vec3 at, long tick, boolean success) {}
    private record Ritual(UUID owner, UUID target, Vec3 at, long tick, double receivedAt, double ageOnReceipt) {
        double elapsed() { return ageOnReceipt + animationTime() - receivedAt; }
        double age() { return Math.min(WanghunRules.CHAIN_END - .001, elapsed()); }
    }
    private record Corpse(UUID owner, net.minecraft.client.player.RemotePlayer body, Vec3 at, long tick) {}
    private record PullBody(UUID owner, net.minecraft.client.player.RemotePlayer body, Thrust thrust) {}
    public record PullPose(Vec3 feet, Vec3 normal, Vec3 portal, double progress) {}
    private static final List<Box> model = new ArrayList<>();
    private static final List<Arm> arms = new ArrayList<>();
    private static final List<Thrust> thrusts = new ArrayList<>();
    private static final List<Ending> endings = new ArrayList<>();
    private static final Map<UUID, Ritual> rituals = new HashMap<>();
    private static final Map<UUID, Corpse> corpses = new HashMap<>();
    private static final Map<UUID, PullBody> pullBodies = new HashMap<>();
    private static final MultiBufferSource.BufferSource BUFFER = MultiBufferSource.immediate(new ByteBufferBuilder(131072));
    private static final RenderType LAYER = RenderType.entityCutoutNoCull(Noellesroles.id("textures/misc/wanghun_white.png"));
    private static long nextArm, stopAt = -1;
    private static long lastAnimationMillis;
    private static double animationTicks;
    private static final float[][] CUBE_POINTS={{-.5F,-.5F,-.5F},{.5F,-.5F,-.5F},{.5F,.5F,-.5F},{-.5F,.5F,-.5F},
            {-.5F,-.5F,.5F},{.5F,-.5F,.5F},{.5F,.5F,.5F},{-.5F,.5F,.5F}};
    private static final int[][] CUBE_FACES={{0,3,2,1},{4,5,6,7},{0,4,7,3},{1,2,6,5},{0,1,5,4},{3,7,6,2}};
    private static final float[][] CUBE_NORMALS={{0,0,-1},{0,0,1},{-1,0,0},{1,0,0},{0,-1,0},{0,1,0}};
    private WanghunWorldEffects() {}
    public static void clear() { WanghunImpaleEffects.clear(); arms.clear(); thrusts.clear(); endings.clear(); rituals.clear(); corpses.clear(); pullBodies.clear(); nextArm = 0; stopAt = -1; lastAnimationMillis = 0; animationTicks = 0; }

    /** 短演出使用暂停感知的单调时钟，不受世界时间同步、补刻或重复状态包重置。 */
    private static double animationTime() {
        long millis=Util.getMillis();
        if(lastAnimationMillis!=0&&!Minecraft.getInstance().isPaused())animationTicks+=Math.max(0,millis-lastAnimationMillis)/50D;
        lastAnimationMillis=millis;
        return animationTicks;
    }

    private static Vec3 point(CompoundTag tag) { return new Vec3(tag.getDouble("x"),tag.getDouble("y"),tag.getDouble("z")); }
    static void state(CompoundTag tag) {
        WanghunImpaleEffects.state(tag);
        UUID owner=tag.getUUID("owner");
        if(tag.hasUUID("chainTarget")) {
            UUID target=tag.getUUID("chainTarget");long start=tag.getLong("chainStart");
            var existing=rituals.get(owner);
            if(existing==null||!target.equals(existing.target)||start!=existing.tick) {
                long sent=tag.contains("tick")?tag.getLong("tick"):Minecraft.getInstance().level.getGameTime();
                double age=Math.clamp(sent-start,0,WanghunRules.CHAIN_END-1);
                rituals.put(owner,new Ritual(owner,target,point(tag),start,animationTime(),age));
            }
        }
        else rituals.remove(owner);
        var pulls=tag.getList("visualPulls",10);
        for(int i=0;i<pulls.size();i++) {
            var p=pulls.getCompound(i);p.putUUID("owner",owner);thrust(p);
        }
        if("FINISHED".equals(tag.getString("phase"))) {
            thrusts.removeIf(t->t.owner.equals(owner)); endings.removeIf(e->e.owner.equals(owner));
            corpses.values().removeIf(c->c.owner.equals(owner));
            pullBodies.values().removeIf(c->c.owner.equals(owner));
        }
    }
    static void effect(CompoundTag tag) {
        UUID owner=tag.getUUID("owner"),target=tag.getUUID("target");
        if(tag.getString("effect").startsWith("impale")){WanghunImpaleEffects.effect(tag);return;}
        if("scythe_corpse".equals(tag.getString("effect"))) {
            var client=Minecraft.getInstance();var original=client.level==null?null:client.level.getPlayerByUUID(target);
            if(client.level==null)return;
            var appearance=tag.getCompound("appearance");
            var info=client.getConnection()==null?null:client.getConnection().getPlayerInfo(target);
            var profile=original!=null?original.getGameProfile():info!=null?info.getProfile()
                    :new com.mojang.authlib.GameProfile(target,appearance.getString("name"));
            var body=original!=null?copyBody(original):newBody(profile);
            body.setPos(point(tag));
            if(tag.contains("appearance")){
                body.setYRot(appearance.getFloat("yaw"));body.yBodyRot=appearance.getFloat("bodyYaw");body.yHeadRot=appearance.getFloat("headYaw");
                var equipment=appearance.getCompound("equipment");
                for(var slot:net.minecraft.world.entity.EquipmentSlot.values())body.setItemSlot(slot,
                        net.minecraft.world.item.ItemStack.parseOptional(client.level.registryAccess(),equipment.getCompound(slot.getName())));
            }
            body.yRotO=body.getYRot();body.yBodyRotO=body.yBodyRot;body.yHeadRotO=body.yHeadRot;
            body.setInvisible(false);body.setHealth(0);body.setOnGround(true);
            if(corpses.size()>=16)corpses.remove(corpses.keySet().iterator().next());
            // 服务端决定击杀，短演出从收包时启动，避免卡帧追赶直接跳过倒地。
            corpses.put(target,new Corpse(owner,body,point(tag),client.level.getGameTime()));return;
        }
        boolean success="sacrifice".equals(tag.getString("effect"));
        // 同一刻先清理束缚、再确认击杀的服务端顺序不会产生两段矛盾演出。
        endings.removeIf(e->e.owner.equals(owner)&&e.target.equals(target));
        if(endings.size()>=32)endings.removeFirst();
        endings.add(new Ending(owner,target,point(tag),tag.getLong("tick"),success));
        rituals.remove(owner);
    }

    /** 仅用于第三人称渲染偏移。服务端坐标、实体包围盒和技能时序保持原样。 */
    public static double sink(UUID target, float partial) {
        double age=ritualAge(target);
        if(age<52||age>62)return 0;
        double t=Math.clamp((age-52)/10D,0,1);return 2.15*t*t*(3-2*t);
    }
    /** 身体、锁链与洞口共用同一连续年龄，避免世界刻校正让身体和特效错位。 */
    public static double ritualAge(UUID target) {
        if(Minecraft.getInstance().level==null)return -1;
        for(var ritual:rituals.values()) if(ritual.target.equals(target)) {
            return ritual.age();
        }
        return -1;
    }
    public static double clipHeight(UUID target) {
        for(var ritual:rituals.values()) if(ritual.target.equals(target))return ritual.at.y+.04;
        return Double.NEGATIVE_INFINITY;
    }
    public static boolean bound(UUID target) {
        var level=Minecraft.getInstance().level;if(level==null)return false;
        for(var ritual:rituals.values())if(ritual.target.equals(target)) {
            double age=ritual.age();return age>=4&&age<62;
        }
        return false;
    }

    /** 冲击的确定性逐帧轨迹，末段越过洞口平面，整个人完全进入红洞。 */
    public static PullPose pullPose(UUID target,float partial) {
        var level=Minecraft.getInstance().level;if(level==null)return null;
        for(var thrust:thrusts)if(target.equals(thrust.target)) {
            double age=level.getGameTime()-thrust.tick+partial;
            return interpolatePull(thrust.end,thrust.start,age);
        }
        return null;
    }
    public static PullPose interpolatePull(Vec3 origin,Vec3 portal,double age){
        if(age<0||age>WanghunRules.THRUST_PULL)return null;
        double progress=smooth((age-1)/(WanghunRules.THRUST_PULL-1D));
        Vec3 normal=origin.add(0,.9,0).subtract(portal).normalize();
        if(normal.lengthSqr()<.01)normal=new Vec3(0,0,1);
        Vec3 destination=portal.subtract(normal.scale(1.3)).subtract(0,.9,0);
        return new PullPose(origin.lerp(destination,progress),normal,portal,progress);
    }
    public static boolean hideOriginal(net.minecraft.world.entity.Entity entity) {
        var corpse=corpses.get(entity.getUUID());var pull=pullBodies.get(entity.getUUID());
        return corpse!=null&&corpse.body!=entity||pull!=null&&pull.body!=entity;
    }
    public static boolean visualBody(net.minecraft.world.entity.Entity entity){
        var corpse=corpses.get(entity.getUUID());var pull=pullBodies.get(entity.getUUID());
        return corpse!=null&&corpse.body==entity||pull!=null&&pull.body==entity;
    }
    private static net.minecraft.client.player.RemotePlayer copyBody(net.minecraft.world.entity.player.Player original){
        var body=newBody(original.getGameProfile());
        body.setPos(original.position());body.setYRot(original.getYRot());body.yRotO=body.getYRot();
        body.yBodyRot=original.yBodyRot;body.yBodyRotO=body.yBodyRot;body.yHeadRot=original.yHeadRot;body.yHeadRotO=body.yHeadRot;
        for(var slot:net.minecraft.world.entity.EquipmentSlot.values())body.setItemSlot(slot,original.getItemBySlot(slot).copy());
        return body;
    }
    private static net.minecraft.client.player.RemotePlayer newBody(com.mojang.authlib.GameProfile profile){
        return new net.minecraft.client.player.RemotePlayer(Minecraft.getInstance().level,profile){
            @Override public boolean isSpectator(){return false;}
            @Override public boolean isInvisibleTo(net.minecraft.world.entity.player.Player viewer){return false;}
        };
    }
    public static int corpseCount(){return corpses.size();}

    public static void reload(net.minecraft.server.packs.resources.ResourceManager manager) {
        model.clear();
        try (var reader = manager.getResourceOrThrow(Noellesroles.id("models/wanghun/red_arm.json")).openAsReader()) {
            var json = JsonParser.parseReader(reader).getAsJsonObject();
            var nodes = json.getAsJsonArray("nodes");
            var transforms = new ArrayList<Matrix4f>();
            for (var value : nodes) {
                var node = value.getAsJsonObject();
                int parent = node.get("parent").getAsInt();
                var matrix = parent < 0 ? new Matrix4f() : new Matrix4f(transforms.get(parent));
                var t = node.getAsJsonArray("t"); var q = node.getAsJsonArray("q");
                matrix.translate(t.get(0).getAsFloat()/16, t.get(1).getAsFloat()/16, t.get(2).getAsFloat()/16)
                        .rotate(new Quaternionf(q.get(0).getAsFloat(), q.get(1).getAsFloat(), q.get(2).getAsFloat(), q.get(3).getAsFloat()));
                transforms.add(matrix);
                if (!node.has("size")) continue;
                var size = node.getAsJsonArray("size");
                var rgb = json.getAsJsonArray("palette").get(node.get("material").getAsInt()).getAsJsonArray();
                int color = 0xFF000000 | Math.round(rgb.get(0).getAsFloat()*255)<<16
                        | Math.round(rgb.get(1).getAsFloat()*255)<<8 | Math.round(rgb.get(2).getAsFloat()*255);
                model.add(new Box(matrix, size.get(0).getAsFloat()/16, size.get(1).getAsFloat()/16, size.get(2).getAsFloat()/16, color));
            }
        } catch (Exception error) { Noellesroles.LOGGER.error("亡魂红手模型读取失败", error); }
    }

    static void thrust(CompoundTag tag) {
        UUID id=tag.hasUUID("target")?tag.getUUID("target"):null;
        long serverTick=tag.getLong("tick");
        if(id!=null&&thrusts.stream().anyMatch(t->id.equals(t.target)&&t.serverTick==serverTick))return;
        if(tag.hasUUID("target"))thrusts.removeIf(t->tag.getUUID("target").equals(t.target));
        if(thrusts.size()>=16)thrusts.removeFirst();
        var client=Minecraft.getInstance();long tick=client.level==null?serverTick:Math.max(serverTick,client.level.getGameTime()-2);
        var thrust=new Thrust(tag.getUUID("owner"),id,point(tag),
                new Vec3(tag.getDouble("ex"), tag.getDouble("ey"), tag.getDouble("ez")),tick,serverTick);
        thrusts.add(thrust);
        var original=id==null||client.level==null?null:client.level.getPlayerByUUID(id);
        if(original!=null)pullBodies.put(id,new PullBody(thrust.owner,copyBody(original),thrust));
    }

    static void tick(Minecraft client, boolean active) {
        if (client.level == null || client.player == null) return;
        animationTime();
        WanghunImpaleEffects.tick();
        long now = client.level.getGameTime();
        thrusts.removeIf(t -> now - t.tick > 16);
        pullBodies.values().removeIf(b->now-b.thrust.tick>WanghunRules.THRUST_PULL);
        endings.removeIf(e -> now-e.tick>14);
        corpses.values().removeIf(c->now-c.tick>WanghunRules.CORPSE_FALL+WanghunRules.CORPSE_HOLD+WanghunRules.CORPSE_SINK);
        rituals.values().removeIf(r->r.elapsed()>100);
        if (!active) {
            if (stopAt < 0) stopAt = now;
            if (now - stopAt >= 4) arms.clear();
            return;
        }
        stopAt = -1;
        arms.removeIf(a -> now - a.start >= WanghunRules.ARM_EXTEND + WanghunRules.ARM_HOLD + WanghunRules.ARM_RETRACT);
        if (arms.size() >= WanghunRules.ARM_LIMIT || now < nextArm) return;
        nextArm = now + 10 + client.level.random.nextInt(21);
        Vec3 eye = client.gameRenderer.getMainCamera().getPosition();
        for (int tries = 0; tries < 20; tries++) {
            var random = client.level.random;
            Vec3 end = eye.add((random.nextDouble()-.5)*16, random.nextDouble()*5-5, (random.nextDouble()-.5)*16);
            var hit = client.level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, client.player));
            if (hit.getType() != HitResult.Type.BLOCK || hit.getDirection() == Direction.DOWN) continue;
            var block = hit.getBlockPos();
            if (!client.level.hasChunkAt(block) || !client.level.getBlockState(block).isFaceSturdy(client.level, block, hit.getDirection())) continue;
            Vec3 normal = Vec3.atLowerCornerOf(hit.getDirection().getNormal());
            Vec3 at = hit.getLocation().add(normal.scale(.015));
            if (at.distanceToSqr(eye) < 3 || arms.stream().anyMatch(a -> a.at.distanceToSqr(at) < 2.25)) continue;
            if (!client.level.getBlockState(BlockPos.containing(at.add(normal.scale(.4)))).getCollisionShape(client.level, BlockPos.containing(at.add(normal.scale(.4)))).isEmpty()) continue;
            arms.add(new Arm(at, normal, now, .85F + random.nextFloat()*.2F, random.nextFloat()*.4F-.2F));
            break;
        }
    }

    static void render(WorldRenderContext context) {
        if (context.matrixStack() == null || context.world() == null) return;
        long now = context.world().getGameTime();
        float partial = context.tickCounter().getGameTimeDeltaPartialTick(false);
        double frameTime = (double)now + partial;
        var poses = context.matrixStack();
        var camera = context.camera().getPosition();
        poses.pushPose(); poses.translate(-camera.x, -camera.y, -camera.z);
        var vertices = BUFFER.getBuffer(LAYER);
        for (var arm : arms) {
            float age = now - arm.start + partial;
            float fraction = Math.clamp(Math.min(age / 4, (48-age)/4), 0, 1);
            if (stopAt >= 0) fraction *= Math.clamp(1-(now-stopAt+partial)/4F,0,1);
            if (fraction <= 0) continue;
            fraction = fraction*fraction*(3-2*fraction);
            poses.pushPose(); poses.translate(arm.at.x, arm.at.y, arm.at.z);
            poses.mulPose(new Quaternionf().rotationTo(new Vector3f(0,1,0), arm.normal.toVector3f()));
            poses.mulPose(new Quaternionf().rotateY(arm.twist));
            poses.scale(arm.scale, arm.scale*fraction, arm.scale);
            int light = LevelRenderer.getLightColor(context.world(), BlockPos.containing(arm.at.add(arm.normal.scale(.2))));
            for (var box : model) {
                poses.pushPose(); poses.mulPose(box.transform);
                cube(poses, vertices, box.x, box.y, box.z, box.color, light);
                poses.popPose();
            }
            poses.popPose();
        }
        for (var state : WanghunClient.states.values()) {
            var ritual=rituals.get(state.getUUID("owner"));
            if(ritual!=null) renderRitual(poses,vertices,ritual,camera,context);
            if ("TRIAL".equals(state.getString("phase")) && !state.getBoolean("broken")) {
                var owner = context.world().getPlayerByUUID(state.getUUID("owner"));
                if (owner != null && owner.distanceToSqr(camera)<4096) {
                    Vec3 look=owner.getViewVector(partial);
                    Vec3 back = look.multiply(1,0,1).normalize().scale(-.65);
                    Vec3 side = new Vec3(-back.z,0,back.x).normalize();
                    for (int i=0;i<6;i++) if ((state.getInt("holes") & (1<<i))==0) {
                        double a = i*Math.PI/3;
                        Vec3 at=owner.getPosition(partial).add(back).add(side.scale(Math.cos(a)*.7)).add(0,1.4+Math.sin(a)*.8,0);
                        poses.pushPose(); poses.translate(at.x,at.y,at.z);
                        poses.mulPose(new Quaternionf().rotationTo(new Vector3f(0,1,0), look.toVector3f()));
                        WanghunEffectModel.portal(poses,vertices,Vec3.ZERO,.24,frameTime,15728880,at.distanceToSqr(camera)>400); poses.popPose();
                        WanghunEffectModel.chain(poses,vertices,at,at.add(look.scale(.4)),.1,1,15728880,false);
                    }
                }
            }
            var pending=state.getList("gunHoles",10);
            for (int i=0;i<pending.size();i++) {
                var g=pending.getCompound(i);
                Vec3 at=point(g).add(0,.012,0);
                // 一名目标的多把枪共用洞口，避免重复绘制相同位置。
                boolean duplicate=false;
                for(int j=0;j<i;j++)if(pending.getCompound(j).getLong("due")>=now
                        &&point(pending.getCompound(j)).distanceToSqr(point(g))<.0001){duplicate=true;break;}
                if(!duplicate&&g.getLong("due")>=now&&at.distanceToSqr(camera)<4096)
                    WanghunEffectModel.portal(poses,vertices,at,.64,frameTime,15728880,at.distanceToSqr(camera)>400);
            }
        }
        for (var thrust : thrusts) {
            if(thrust.start.distanceToSqr(camera)>4096)continue;
            float age = now-thrust.tick+partial;
            float f = thrust.target!=null ? Math.clamp(age/4F,0,1)*Math.clamp((12-age)/3F,0,1)
                    : age < 5 ? age/5 : Math.max(0,(16-age)/11);
            Vec3 end=thrust.target==null?thrust.end:thrust.end.add(0,1,0);
            var target=thrust.target==null?null:context.world().getPlayerByUUID(thrust.target);
            var pull=thrust.target==null?null:pullPose(thrust.target,partial);
            if(pull!=null)end=pull.feet.add(0,1,0);
            if(thrust.target!=null&&age<WanghunRules.THRUST_PULL+4) {
                Vec3 normal=thrust.end.add(0,.9,0).subtract(thrust.start).normalize();
                poses.pushPose();poses.translate(thrust.start.x,thrust.start.y,thrust.start.z);
                poses.mulPose(new Quaternionf().rotationTo(new Vector3f(0,1,0),normal.toVector3f()));
                WanghunEffectModel.portal(poses,vertices,Vec3.ZERO,.65*smooth((14-age)/4),frameTime,15728880,false);
                poses.popPose();
            }
            WanghunEffectModel.chain(poses,vertices,thrust.start,thrust.start.lerp(end,f),0,1,15728880,thrust.start.distanceToSqr(camera)>400);
            if(target!=null&&age<10)WanghunEffectModel.cuff(poses,vertices,end,15728880,0);
        }
        for(var ending:endings) {
            if(ending.at.distanceToSqr(camera)>4096)continue;
            float age=now-ending.tick+partial;
            float close=Math.clamp(1-age/(ending.success?14F:6F),0,1);
            if(close<=0)continue;
            boolean heldOpen=false;
            for(var state:WanghunClient.states.values()) {
                var pending=state.getList("gunHoles",10);
                for(int i=0;i<pending.size();i++)if(pending.getCompound(i).getLong("due")>=now
                        &&point(pending.getCompound(i)).distanceToSqr(ending.at)<.0001){heldOpen=true;break;}
                if(heldOpen)break;
            }
            if(!heldOpen)WanghunEffectModel.portal(poses,vertices,ending.at.add(0,.012,0),.74*close,frameTime,15728880,false);
            for(int i=0;i<(ending.success?12:6);i++) {
                double a=i*2.399+ending.tick;
                double radius=.24+age*.035;
                poses.pushPose();poses.translate(ending.at.x+Math.cos(a)*radius,ending.at.y+.12+age*.045,ending.at.z+Math.sin(a)*radius);
                poses.mulPose(new Quaternionf().rotateXYZ(age*.13F,(float)a,age*.09F));
                float size=.04F*close;
                cube(poses,vertices,size,size*1.8F,size,ending.success?0xFFBE1D39:0xFF9D7A68,15728880);poses.popPose();
            }
        }
        for(var corpse:corpses.values()) {
            if(corpse.at.distanceToSqr(camera)>4096)continue;
            double age=now-corpse.tick+partial;
            double opening=smooth((age-WanghunRules.CORPSE_FALL)/4);
            double close=smooth((32-age)/4);
            if(opening>0){
                WanghunEffectModel.portal(poses,vertices,corpse.at.add(0,.02,0),.88*opening*close,frameTime,15728880,false);
                double sinking=smooth((age-WanghunRules.CORPSE_FALL-WanghunRules.CORPSE_HOLD)/WanghunRules.CORPSE_SINK);
                for(int side:new int[]{-1,1})WanghunEffectModel.chain(poses,vertices,
                        corpse.at.add(side*.6,.04,0),corpse.at.add(side*.2,.3*(1-sinking),.2),
                        .08*(1-sinking),opening*close,15728880,false);
            }
        }
        WanghunImpaleEffects.render(poses,vertices,camera);
        poses.popPose(); BUFFER.endBatch();
        renderCorpses(context,now,partial,camera);
        for(var body:pullBodies.values()) {
            var pose=interpolatePull(body.thrust.end,body.thrust.start,now-body.thrust.tick+partial);
            if(pose==null||pose.feet.distanceToSqr(camera)>4096)continue;
            var n=pose.normal;var at=pose.portal.subtract(camera);
            var plane=new org.joml.Vector4f((float)n.x,(float)n.y,(float)n.z,(float)-n.dot(at));
            var clipped=new WanghunPullRender(BUFFER,poses.last().pose(),plane);
            Minecraft.getInstance().getEntityRenderDispatcher().render(body.body,pose.feet.x-camera.x,pose.feet.y-camera.y,
                    pose.feet.z-camera.z,body.body.getYRot(),partial,poses,clipped,15728880);clipped.finish();
        }
        BUFFER.endBatch();
    }

    private static void renderCorpses(WorldRenderContext context,long now,float partial,Vec3 camera) {
        var client=Minecraft.getInstance();var p=context.matrixStack();
        for(var corpse:corpses.values()) {
            if(corpse.at.distanceToSqr(camera)>4096)continue;
            double age=now-corpse.tick+partial;
            double sink=1.3*smooth((age-WanghunRules.CORPSE_FALL-WanghunRules.CORPSE_HOLD)/WanghunRules.CORPSE_SINK);
            corpse.body.deathTime=(int)Math.min(20,age*2);
            var clipped=new WanghunPullRender(BUFFER,p.last().pose(),corpse.at.y+.025-camera.y);
            client.getEntityRenderDispatcher().render(corpse.body,corpse.at.x-camera.x,corpse.at.y-camera.y-sink,
                    corpse.at.z-camera.z,corpse.body.getYRot(),partial,p,clipped,15728880);
            clipped.finish();
        }
        BUFFER.endBatch();
    }

    private static void renderRitual(PoseStack p,VertexConsumer v,Ritual ritual,Vec3 camera,WorldRenderContext context) {
        Vec3 at=ritual.at.add(0,.012,0);if(at.distanceToSqr(camera)>4096)return;
        double age=ritual.age(),now=ritual.tick+age;if(age<0)return;
        boolean distant=at.distanceToSqr(camera)>400;
        int light=LevelRenderer.getLightColor(context.world(),BlockPos.containing(at.add(0,.3,0)));
        double appear=smooth(age/4),merge=smooth((age-28)/24),spread=.46*(1-merge);
        double scale=(.37+.37*merge)*appear;
        WanghunEffectModel.portal(p,v,at.add(-spread,0,0),scale,now,light,distant);
        double secondScale=scale*smooth((1-merge)/.18);
        if(secondScale>.005)WanghunEffectModel.portal(p,v,at.add(spread,.002,0),secondScale,now+7,light,distant);
        if(age<4)return;
        double extension=smooth((age-4)/6),tight=smooth((age-20)/30),sink=sink(ritual.target,(float)(now-Math.floor(now)));
        for(int side:new int[]{-1,1}) {
            Vec3 hand=at.add(side*.29,Math.max(.045,1.1-sink),.02);
            Vec3 start=at.add(side*Math.max(.3,spread),.08,0);
            WanghunEffectModel.chain(p,v,start,hand,.22*(1-tight),extension,light,distant);
            if(extension>.95&&sink<1.15)WanghunEffectModel.cuff(p,v,hand,light,side*.15F);
        }
    }
    private static double smooth(double t) { t=Math.clamp(t,0,1);return t*t*(3-2*t); }
    static void cube(PoseStack p, VertexConsumer v,float x,float y,float z,int color,int light) {
        for(int i=0;i<6;i++)for(int n:CUBE_FACES[i])vertex(p,v,CUBE_POINTS[n][0]*x,CUBE_POINTS[n][1]*y,CUBE_POINTS[n][2]*z,
                CUBE_NORMALS[i][0],CUBE_NORMALS[i][1],CUBE_NORMALS[i][2],color,light);
    }
    private static void vertex(PoseStack p,VertexConsumer v,float x,float y,float z,float nx,float ny,float nz,int color,int light) {
        v.addVertex(p.last().pose(),x,y,z).setColor(color).setUv(.5F,.5F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p.last(),nx,ny,nz);
    }
}
