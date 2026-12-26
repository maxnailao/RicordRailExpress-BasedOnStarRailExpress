package org.agmas.noellesroles.game.apocalypse.client;

import com.mojang.blaze3d.vertex.*;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.index.TMMSounds;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.client.StormClient;
import org.agmas.noellesroles.game.apocalypse.ApocalypseChronicleSavedData.Act;
import org.agmas.noellesroles.init.ModEffects;

import static java.lang.Math.*;

@Environment(EnvType.CLIENT)
public final class Act2WorldEasterEgg {
    private static final int GOLD = 0xffca65, RED = 0xff244c, BLUE = 0x589cff, PEARL = 0xfff2c2;
    private static final Vec3 X = new Vec3(1,0,0), Y = new Vec3(0,1,0), Z = new Vec3(0,0,1);
    private static final RenderType INK = layer(false), LIGHT = layer(true);
    private static final MultiBufferSource.BufferSource BUFFER = MultiBufferSource.immediate(new ByteBufferBuilder(131072));
    private static ClientLevel world;
    private static boolean preview, running, outside;
    private static float intensity, alignment;
    private static int ticks, roundTicks, cooldown, nextTrail;
    private static Vec3 anchor;
    private static Trail meteor, window;

    private record Trail(Vec3 origin, Vec3 direction, int start, boolean electric, boolean glint) {}

    private static RenderType layer(boolean light) {
        return RenderType.create(light ? "act2_light" : "act2_ink", DefaultVertexFormat.POSITION_COLOR,
                VertexFormat.Mode.QUADS, 16384, false, false, RenderType.CompositeState.builder()
                        .setShaderState(light ? RenderStateShard.RENDERTYPE_LIGHTNING_SHADER : RenderStateShard.POSITION_COLOR_SHADER)
                        .setTransparencyState(light ? RenderStateShard.LIGHTNING_TRANSPARENCY : RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                        .setOutputState(RenderStateShard.WEATHER_TARGET)
                        .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                        .setCullState(RenderStateShard.NO_CULL).createCompositeState(false));
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(Act2WorldEasterEgg::tick);
        WorldRenderEvents.AFTER_TRANSLUCENT.register(Act2WorldEasterEgg::render);
    }

    private static boolean suppressed() {
        return SeventhSealVoteHud.sunrise() > .05f || ChronicleClient.isShaderActive();
    }

    public static float skyTintStrength() {
        var player = Minecraft.getInstance().player;
        if (intensity <= 0 || player == null || player.level() != world || suppressed()
                || StormClient.inStorm() || player.hasEffect(ModEffects.BLINDNESS_SICKNESS)) return 0;
        return .36f * intensity;
    }

    public static float fogTintStrength() {
        var camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        return outside && camera.getFluidInCamera() == FogType.NONE && skyTintStrength() > 0 ? .22f * intensity : 0;
    }

    private static void tick(Minecraft mc) {
        var player = mc.player;
        if (world != mc.level || player == null) {
            world = mc.level;
            intensity = alignment = 0;
            roundTicks = cooldown = ticks = nextTrail = 0;
            meteor = window = null;
            anchor = null;
        }
        if (world == null || player == null || mc.isPaused()) return;
        ticks++;
        running = SREClient.gameComponent != null && SREClient.gameComponent.isRunning();
        roundTicks = running ? roundTicks + 1 : 0;
        boolean requested = DualityHud.isAct2ScenePreview();
        if (preview != requested) {
            preview = requested;
            anchor = null;
            cooldown = 0;
        }
        var data = ChronicleClient.snapshot;
        boolean active = preview || data != null && data.currentAct() != Act.ACT_1_HORSEMEN;
        if (!active && intensity == 0) return;
        int seals = data == null ? 0 : data.currentAct() == Act.ACT_3_SEVENTH_SEAL ? 2 : data.count(Act.ACT_2_DUALITY);
        boolean visible = active && !suppressed();
        float target = seals == 0 ? .65f : seals == 1 ? .85f : 1;
        intensity = Mth.lerp(.09f, intensity, visible ? target : 0);
        if (intensity < .001f) {
            intensity = 0;
            anchor = null;
        }
        alignment = Mth.lerp(.045f, alignment, seals / 2f);
        if (cooldown > 0) cooldown--;
        if (running && !preview) anchor = null;
        if (!visible) {
            meteor = window = null;
            return;
        }

        outside = world.canSeeSky(BlockPos.containing(mc.gameRenderer.getMainCamera().getPosition()));
        var random = world.random;
        if (outside && ticks % 104 == 0)
            meteor = new Trail(player.position().add(-14, 34, random.nextInt(31)-15), new Vec3(1,-.35,.25),ticks,true,false);
        if (!running || preview) {
            if (anchor == null || !preview && ticks % 20 == 0) {
                Vec3 spawn = preview ? player.position() : AreasWorldComponent.KEY.maybeGet(world)
                        .map(area -> area.getSpawnPos()).map(pos -> pos.pos)
                        .orElseGet(() -> world.getSharedSpawnPos().getBottomCenter());
                anchor = spawn.add(0,6.2,0);
            }
            double distance = anchor.subtract(player.position()).horizontalDistance();
            if (cooldown == 0 && distance <= 10 && (player.getXRot() < -15 || distance <= 4.5)) {
                cooldown = 900;
                player.playSound(SoundEvents.BELL_RESONATE,.32f,.78f);
                player.playSound(TMMSounds.UI_PIANO,.25f,.95f);
                player.displayClientMessage(Component.translatable("message.noellesroles.apocalypse.act2_whisper."
                        + random.nextInt(4)), true);
            }
        }
        if (!running || DualityHud.active()) {
            window = null;
            return;
        }
        boolean bell = roundTicks == 1200 || roundTicks == 3000;
        if (bell) player.playSound(SoundEvents.BELL_RESONATE,.18f,.58f);
        if (bell || ticks >= nextTrail) {
            nextTrail = ticks + 24 + random.nextInt(21);
            double yaw = toRadians(player.getYRot());
            for (int i = 0; i < 6; i++) {
                double a = yaw + (i % 2 == 0 ? 1 : -1) * (.32 + i*.23);
                Vec3 side = new Vec3(-sin(a),0,cos(a));
                Vec3 at = player.getEyePosition().add(side.scale(14 + random.nextDouble()*12)).add(0,random.nextDouble()*3,0);
                if (world.canSeeSky(BlockPos.containing(at)) || bell && i == 5) {
                    window = new Trail(at, side.cross(Y), ticks, bell || random.nextBoolean(), bell);
                    break;
                }
            }
        }
    }

    private static void render(WorldRenderContext context) {
        if (intensity <= 0 || world == null || world != context.world() || context.matrixStack() == null || suppressed()) return;
        Vec3 camera = context.camera().getPosition();
        double t = ticks + context.tickCounter().getGameTimeDeltaPartialTick(false);
        double offset = 25 - 18 * alignment;
        Vec3 moon = new Vec3(-offset,42,-offset), sun = new Vec3(offset,42,offset);
        Vec3 u = new Vec3(.707,0,-.707);
        var pose = context.matrixStack().last();
        var ink = new Brush(pose, BUFFER.getBuffer(INK));
        ink.disc(moon,u,moon.normalize().cross(u),4.6,0x100917,1.45);
        BUFFER.endBatch(INK);
        var light = new Brush(pose, BUFFER.getBuffer(LIGHT));
        light.sky(moon,sun,u,t);
        if (outside) light.trail(meteor,camera,t,32);
        if (running && !DualityHud.active()) light.trail(window,camera,t,16);
        if (anchor != null && (!running || preview) && anchor.distanceToSqr(camera) < 96*96)
            light.altar(anchor.subtract(camera),t);
        BUFFER.endBatch(LIGHT);
    }

    // 所有顶点均为相机相对坐标。只读深度，屋顶和车厢自然遮挡星体。
    private record Brush(PoseStack.Pose pose, VertexConsumer vertices) {
        void point(Vec3 p, int color, double opacity) {
            vertices.addVertex(pose,(float)p.x,(float)p.y,(float)p.z)
                    .setColor(color >> 16 & 255,color >> 8 & 255,color & 255,(int)(255*clamp(opacity*intensity,0,1)));
        }

        void line(Vec3 a, Vec3 b, double width, int c, double alpha) {
            Vec3 n = a.cross(b);
            if (n.lengthSqr() < 1e-8) {
                Vec3 dir = b.subtract(a);
                n = dir.cross(abs(dir.y) > .9 ? X : Y);
            }
            if (n.lengthSqr() < 1e-8) return;
            n = n.normalize().scale(width*.5);
            point(a.add(n),c,alpha);
            point(a.subtract(n),c,alpha);
            point(b.subtract(n),c,alpha);
            point(b.add(n),c,alpha);
        }

        Vec3 radial(Vec3 center, Vec3 u, Vec3 v, double r, double a) {
            return center.add(u.scale(r*cos(a))).add(v.scale(r*sin(a)));
        }

        void disc(Vec3 o, Vec3 u, Vec3 v, double r, int c, double alpha) {
            Vec3 p = o.add(u.scale(r));
            for (int i=1;i<=48;i++) {
                Vec3 q = radial(o,u,v,r,i*PI/24);
                point(o,c,alpha);
                point(p,c,alpha);
                point(q,c,alpha);
                point(o,c,alpha);
                p = q;
            }
        }

        void arc(Vec3 o, Vec3 u, Vec3 v, double r, double angle, double sweep, double w, int c, double alpha) {
            int steps = max(8,(int)ceil(sweep*r*.65 + sweep*5));
            Vec3 p = radial(o,u,v,r,angle);
            for (int i=1;i<=steps;i++) {
                Vec3 q = radial(o,u,v,r,angle+sweep*i/steps);
                line(p,q,w,c,alpha);
                p = q;
            }
        }

        void sky(Vec3 moon, Vec3 sun, Vec3 u, double t) {
            Vec3 v = moon.normalize().cross(u), w = sun.normalize().cross(u);
            double pulse = .5+.17*sin(t*.065);
            arc(moon,u,v,4.65,0,TAU,1.2,RED,pulse*.35);
            arc(moon,u,v,4.65,0,TAU,.23,RED,1);
            arc(moon,u,v,5.2,t*.018,2.3,.13,BLUE,.9);
            disc(sun,u,w,3.5,PEARL,1);
            arc(sun,u,w,3.6,0,TAU,2,GOLD,.23);
            arc(sun,u,w,4.9,0,TAU,.12,GOLD,.85);
            for (int i=0;i<8;i++) {
                double a = t*.003+i*PI/4;
                line(radial(sun,u,w,3.7,a),radial(sun,u,w,i%2==0?8:6,a),.16,GOLD,.88);
            }
            Vec3 top = Y.scale(42);
            arc(top,X,Z,28,t*.002,TAU,.085,GOLD,.39);
            arc(top,u,new Vec3(.68,.27,.68),26,-t*.003,4.9,.09,PEARL,.52);
            arc(top,u,Y,12,0,PI,.11,GOLD,.49);
            for (int i=0;i<48;i++) {
                double a = t*.002+i*PI/24;
                line(radial(top,X,Z,28,a),radial(top,X,Z,i%6==0?26:27.4,a),.09,GOLD,.58);
            }
            if (outside) for (int i=0;i<9;i++) {
                double f = (t+i*43)%190/190;
                Vec3 p = radial(top,X,Z,13+i*2,i*2.4+t*.001).add(0,-12*f,0);
                double glint = sin(PI*f)*.76;
                Vec3 tip = p.add(.38,.88,.14);
                line(p,tip,.065,PEARL,glint);
                for (int j=1;j<=4;j++) {
                    Vec3 shaft = p.lerp(tip,j*.17);
                    double spread = .17*sin(j*PI/5);
                    line(shaft,shaft.add(-spread,.22,0),.066,GOLD,glint);
                    line(shaft,shaft.add(spread+.08,.12,0),.066,GOLD,glint);
                }
            }
        }

        void trail(Trail trail, Vec3 camera, double t, int duration) {
            if (trail == null) return;
            double f = (t-trail.start)/duration;
            if (f < 0 || f >= 1) return;
            Vec3 p = trail.origin.subtract(camera).add(trail.direction.scale((f-.5)*duration*.65));
            for (int i=0;i<9;i++) {
                Vec3 q = p.add(trail.direction.scale(.73)).add(0,trail.electric?.34*sin(i*3.6):.06*cos(i*.55),0);
                double alpha = sin(PI*f)*i*.075;
                line(p,q,.16,trail.electric?RED:GOLD,alpha*.48);
                line(p,q,.048,trail.electric?BLUE:PEARL,alpha);
                if (trail.glint)
                    line(p,p.add(0,.32,0),.055,GOLD,alpha);
                p = q;
            }
        }

        void altar(Vec3 o, double t) {
            double turn = t*.007;
            arc(o,X,Z,3.4,turn,TAU,.045,GOLD,.85);
            arc(o,X,Z,3.4,turn,TAU,.18,GOLD,.12);
            arc(o,X,new Vec3(0,.24,.97),3.17,-turn,5.85,.035,0xbbdaff,.78);
            for (int i=0;i<48;i++) {
                double a = turn+i*PI/24;
                Vec3 p = radial(o,X,Z,3.4,a);
                line(p,radial(o,X,Z,i%4==0?3.08:3.26,a),.032,GOLD,.8);
                Vec3 foot = radial(o,X,Z,2.25,a);
                line(foot,foot.add(0,-2.1-.4*sin(i+t*.04),0),.17,GOLD,.038);
                if (i%12 != 0) continue;
                int color = ApocalypseClient.SEAL_COLORS[i/12];
                Vec3 axis = new Vec3(-sin(a),0,cos(a));
                for (int j=0;j<4;j++) {
                    Vec3 corner = radial(p,X,Z,.28,j*PI/2+turn);
                    line(corner,p.add(0,.55,0),.04,color,.94);
                    line(corner,p.add(0,-.55,0),.04,color,.94);
                }
                arc(p,axis,Y,.67,0,TAU,.024,color,.64);
                line(p.add(0,-.32,0),p.add(0,.32,0),.17,color,.4);
            }
            Vec3 core = o.add(0,.22*sin(t*.044),0);
            Vec3 axis = new Vec3(cos(turn),0,sin(turn));
            arc(core,axis,Y,1.4,0,TAU,.055,RED,.9);
            arc(core,axis,Y,1.29,turn,4.2,.024,BLUE,.88);
            for (int i=0;i<8;i++) {
                double a = i*PI/4-turn;
                line(radial(core,X,Z,1.4,a),radial(core,X,Z,1.4,a+3*PI/4),.045,GOLD,.94);
                for (int j=0;j<2;j++) {
                    double b = i*PI/4+j*PI/8+turn;
                    arc(core,axis,Y,1.51,b,.19,.12,RED,.85);
                }
            }
            if (cooldown > 828) for (int i=0;i<36;i++) {
                double f = (900-cooldown+t-ticks-i*.56)/52;
                if (f <= 0 || f >= 1) continue;
                Vec3 p = radial(o,X,Z,1+i%7*.38,i*2.4+f*.4).add(0,-4.8*f,0);
                line(p,p.add(.02,.12,0),.045,i%3==0?RED:GOLD,sin(PI*f));
            }
        }
    }
}
