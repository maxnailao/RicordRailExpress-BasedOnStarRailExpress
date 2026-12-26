package org.agmas.noellesroles.game.apocalypse.client;

import io.wifi.starrailexpress.client.StatusBarHUD;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.*;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.*;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.game.apocalypse.*;
import org.agmas.noellesroles.game.apocalypse.ApocalypseChronicleSavedData.Era;
import org.agmas.noellesroles.game.apocalypse.ApocalypseChronicleSyncPayload.Event;
import org.agmas.noellesroles.game.apocalypse.SeventhSealStateS2CPacket.*;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.world.phys.Vec3;
import net.exmo.sre.camera.client.AdvancedCameraDirector;
import org.agmas.noellesroles.client.PriestHeavenClient;
import io.wifi.starrailexpress.SREClientConfig;

import static java.lang.Math.*;
import static org.agmas.noellesroles.game.apocalypse.client.ApocalypseVector2D.fade;

import static org.agmas.noellesroles.game.apocalypse.client.ApocalypseCinematic.*;

public final class SeventhSealVoteHud {
    static final int PEARL = 0xFFF7F4FF, BLOOD = 0xFF8A111D, COAL = 0xFFFF6A2A;
    private static final String BAR = "seventh_seal_buffer";
    private static ClientLevel level;
    private static Phase phase = Phase.CLEAR;
    private static Choice own = Choice.OBSERVER;
    private static SeventhSealRevealS2CPacket result;
    private static int n, k, seconds, duration;
    private static long start, previous, nextBeat, nextHum;
    private static float left, right;
    private static boolean preview, released, flow;

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(SeventhSealStateS2CPacket.ID,
                (packet, ctx) -> ctx.client().execute(() -> accept(packet)));
        ClientPlayNetworking.registerGlobalReceiver(SeventhSealRevealS2CPacket.ID,
                (packet, ctx) -> ctx.client().execute(() -> {
                    if (phase == Phase.REVEAL) result = packet;
                }));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clear());
        ClientTickEvents.START_CLIENT_TICK.register(mc -> {
            if (level != null && level != mc.level) clear();
            if (level != null) advance();
            if (cinematic() && age() < .75f) refreshAudio(mc);
            if (battle() && !preview && mc.player != null && mc.level.getGameTime() % 3 == 0)
                mc.player.getCooldowns().tick();
            if (!locked() || mc.player == null) return;
            for (var key : List.of(mc.options.keyAttack, mc.options.keyUse, mc.options.keyDrop,
                    mc.options.keyUp, mc.options.keyDown, mc.options.keyLeft, mc.options.keyRight,
                    mc.options.keyJump, mc.options.keyShift, mc.options.keyInventory)) {
                key.setDown(false);
                while (key.consumeClick()) {}
            }
            mc.player.setDeltaMovement(0, 0, 0);
        });
        HudRenderCallback.EVENT.register((g, delta) -> render(g));
    }

    public static boolean locked() { return !preview && cinematic(); }
    public static float volume() { return phase == Phase.SILENCE ? 1-silence() : 0; }
    public static boolean cinematic() { return phase != Phase.CLEAR && phase != Phase.BUFFER && phase != Phase.BATTLE; }
    static boolean battle() { return phase == Phase.BATTLE; }
    private static Vec3 eye;
    private static float yaw, pitch, stampTime, hitTime, hitPower;
    private static final List<SimpleSoundInstance> sounds = new ArrayList<>();

    static boolean silentVote() { return phase == Phase.SILENCE; }
    static boolean dawn() { return phase == Phase.DAWN; }
    static boolean ashes() { return phase == Phase.ASHES; }
    static float smooth(float p) {
        p = unit(p);
        return p*p*(3-2*p);
    }

    public static boolean controlsLens() {
        return (phase == Phase.REVEAL || dawn() || ashes()) && level == Minecraft.getInstance().level
                && level != null && !AdvancedCameraDirector.shouldOverride() && !PriestHeavenClient.isOverheadCamera();
    }

    public static boolean controlsFov() {
        return cinematic() && level == Minecraft.getInstance().level
                && level != null && !AdvancedCameraDirector.shouldOverride() && !PriestHeavenClient.isOverheadCamera();
    }

    public static boolean isCameraDetached() { return eye != null && dawn() && controlsLens(); }
    public static float sunrise() { return dawn() && level == Minecraft.getInstance().level ? smooth(age()/7) : 0; }

    static void impact(float power) {
        hitTime = age();
        hitPower = power;
    }

    static float pulse(float t) {
        float p = 1-unit((t-hitTime)/.36f);
        return p*p*hitPower;
    }

    public static void camera(Camera camera) {
        if (!controlsLens()) return;
        float t = age();
        if (dawn() && eye != null) {
            float p = smooth(t/9.5f), facing = yaw+50*p, a = facing*Mth.DEG_TO_RAD;
            camera.setPosition(eye.add(2.6*p*Mth.sin(a), 15.5*p, -2.6*p*Mth.cos(a)));
            camera.setRotation(facing, t < 3.2f ? Mth.lerp(smooth(t/3.2f),pitch,-22f)
                    : Mth.lerp(smooth((t-3.2f)/5.3f),-22f,68f));
        } else if (pulse(t)>0 && !SREClientConfig.instance().disableScreenShake) {
            float dt = t-hitTime;
            camera.setRotation(camera.getYRot()+pulse(t)*Mth.sin(dt*83),
                    camera.getXRot()+pulse(t)*.74f*Mth.cos(dt*69));
        }
    }

    static void endGame() {
        if (!preview && phase != Phase.CLEAR) clear();
    }
    private static float phaseSeconds = 1;
    public static float finaleProgress() {
        float t = age();
        if (dawn()) return t < 4.5f ? t*.1f : .45f+.55f*unit((t-4.5f)/5);
        return phase == Phase.CLEAR ? 0 : unit(t / phaseSeconds);
    }
    static float buffer() { return phase == Phase.BUFFER ? unit(age() / duration) : 0; }
    static float age() { return (Util.getMillis() - start) / 1000f; }
    static float unit(float value) { return Mth.clamp(value, 0, 1); }
    public static float mode() { return battle() ? 4 : phase == Phase.DAWN ? 3 : cinematic() ? 2 : 0; }
    public static float silence() {
        return switch (phase) {
            case SILENCE -> unit(age() / .6f);
            case REVEAL -> 1;
            case DAWN -> 1 - unit((age() - 4.5f) / 1.5f);
            case ASHES -> 1 - unit((age() - 2.2f) / 1.3f);
            default -> 0;
        };
    }
    public static float crack() { return phase == Phase.ASHES ? unit(age() / .3f) * silence() : 0; }
    public static float fov() {
        float t = age();
        float base = 1-.05f*silence()*(phase == Phase.REVEAL ? smooth(t/.55f) : 1);
        if (dawn()) return base+.16f*smooth((t-4.43f)/.17f)*(1-smooth((t-4.6f)/1.65f));
        return base-.047f*pulse(t)*Mth.cos((t-hitTime)*22);
    }
    static int rainbow(float offset) {
        return 0xFF000000 | Mth.hsvToRgb((Util.getMillis() % 6000 / 6000f + offset) % 1, .22f, 1);
    }

    private static void refreshAudio(Minecraft mc) {
        mc.getSoundManager().updateSourceVolume(SoundSource.MUSIC, mc.options.getSoundSourceVolume(SoundSource.MUSIC));
    }

    static void clear() {
        StatusBarHUD.getInstance().removeStatusBar(BAR);
        boolean restore = cinematic();
        phase = Phase.CLEAR;
        if (restore) refreshAudio(Minecraft.getInstance());
        stopSounds();
        ApocalypseWorldRenderer.clearSeventh();
        ApocalypseParticles.clearSeventh();
        ApocalypseBorderParticles.clear();
        eye = null;
        yaw = pitch = hitPower = 0;
        preview = flow = false;
        level = null;
        result = null;
        own = Choice.OBSERVER;
        left = right = 0;
        SeventhSealFinaleRenderer.reset();
    }

    static void clearPreview() {
        if (preview) clear();
    }

    static void preview(Event event, net.minecraft.nbt.CompoundTag tag) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || !preview && phase != Phase.CLEAR) return;
        clear();
        level = mc.level;
        preview = true;
        n = tag.contains("total") ? tag.getInt("total") : 6;
        k = n / 2 + 1;
        switch (event) {
            case SILENCE -> {
                flow = tag.getString("event").equals("silence_flow");
                own = tag.getString("event").equals("observer") ? Choice.OBSERVER : Choice.UNDECIDED;
                begin(Phase.SILENCE, 300);
            }
            case BUFFER -> begin(Phase.BUFFER, tag.getInt("seconds") * 20);
            case BATTLE -> begin(Phase.BATTLE, 200);
            default -> previewReveal(tag.contains("reveals") ? tag.getInt("reveals") : event == Event.DAWN ? 4 : 2);
        }
    }

    private static void previewReveal(int r) {
        var player = Minecraft.getInstance().player;
        if (player == null) { clear(); return; }
        var targets = new ArrayList<Vec3>();
        var stones = new ArrayList<Boolean>();
        for (int i = 0; i < n; i++) stones.add(i < r);
        java.util.Collections.shuffle(stones);
        if (r < k) for (int i = 0; i < r; i++) {
            float a = (player.getYRot() + (i * 37 % 83 - 41)) * Mth.DEG_TO_RAD;
            double distance = 5 + i * 3 % 5;
            targets.add(player.position().add(-distance * Mth.sin(a), 0, distance * Mth.cos(a)));
        }
        result = new SeventhSealRevealS2CPacket(stones, r, n, k, r >= k ? Era.DAWN : Era.ASHES, targets);
        begin(Phase.REVEAL, 60);
    }

    private static void accept(SeventhSealStateS2CPacket state) {
        if (state.phase() == Phase.SILENCE && (phase != Phase.SILENCE || preview)) ChronicleClient.stopAll();
        if (state.phase() == Phase.CLEAR) ChronicleClient.stopLoosen();
        if (preview || level != Minecraft.getInstance().level) clear();
        if (state.phase() == Phase.CLEAR) { clear(); return; }
        level = Minecraft.getInstance().level;
        n = state.n();
        k = state.k();
        if (phase != state.phase()) {
            if (state.phase() == Phase.SILENCE && state.own() != Choice.OBSERVER) {
                var mc = Minecraft.getInstance();
                if (mc.screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>)
                    mc.player.closeContainer();
            }
            begin(state.phase(), state.ticks());
        }
        if (own != state.own() && state.phase() == Phase.SILENCE && stamped(state.own())) stamp();
        own = state.own();
    }

    private static void begin(Phase next, int ticks) {
        stopSounds();
        if (phase == Phase.BUFFER) {
            StatusBarHUD.getInstance().removeStatusBar(BAR);
            if (next == Phase.SILENCE && age() + .15f < duration) {
                sound(SoundEvents.GLASS_BREAK, .6f, .65f);
            }
        }
        phase = next;
        eye = null;
        hitPower = 0;
        stampTime = -1;
        SeventhSealFinaleRenderer.reset();
        if (next != Phase.BATTLE) ApocalypseBorderParticles.clear();
        if (next == Phase.BATTLE) {
            ApocalypseWorldRenderer.clearSeventh();
            ApocalypseParticles.clearSeventh();
            refreshAudio(Minecraft.getInstance());
        }
        start = previous = Util.getMillis();
        phaseSeconds = next == Phase.SILENCE ? 15 : Math.max(.05f, ticks / 20f);
        if (next == Phase.ASHES || next == Phase.BATTLE)
            ApocalypseBorderParticles.triggerPresetSurge(ApocalypseBorderParticles.SEVENTH_ASHES);
        duration = next == Phase.SILENCE ? 15 : Math.max(1,(ticks + 19) / 20);
        seconds = -1;
        released = false;
        nextBeat = start + 1200;
        nextHum = start + 600;
        if (phase == Phase.BUFFER) StatusBarHUD.getInstance().addStatusBar(BAR,
                text("buffer", duration).getString(), () -> 1 - buffer(), ticks * 50L + 1000, true);
        if (phase == Phase.SILENCE) start -= Math.max(0, 300 - ticks)*50L;
        if (phase == Phase.DAWN) {
            var player = Minecraft.getInstance().player;
            if (player != null) {
                eye = player.getEyePosition();
                yaw = player.getYRot();
                pitch = player.getXRot();
                ApocalypseWorldRenderer.add(level, ApocalypseWorldRenderer.Kind.DAWN_DOMINION,
                        player.position().add(0,11.5,0),190,4,0,-1,null);
            }
            sound(SoundEvents.BELL_BLOCK, .86f, .76f);
            sound(SoundEvents.BEACON_ACTIVATE, .72f, .52f);
        }
        if (phase == Phase.ASHES) {
            impact(3.55f);
            sound(SoundEvents.CHAIN_BREAK, .75f, .78f);
            sound(SoundEvents.GLASS_BREAK, .5f, .8f);
            sound(SoundEvents.ANVIL_LAND, .5f, .55f);
        }
    }

    static void drawThreshold(GuiGraphics g, Component threshold, int color, double opacity) {
        try (var v=ApocalypseVector2D.begin(g,false)) {
            v.quad(-129,-4,-69,-4,-72,14,-126,14,fade(0xFF11131F,opacity),fade(0xFF28142D,opacity));
            v.glowSegment(-127,-4,-71,-4,.8,color);
        }
        label(g,threshold,-99,1,.88f,52,color);
    }

    static Component text(String key, Object... args) {
        return Component.translatable("message.noellesroles.apocalypse.seventh." + key, args);
    }

    static void sound(SoundEvent sound, float pitch, float volume) {
        var instance = SimpleSoundInstance.forUI(sound,pitch,Math.min(.8f,volume));
        sounds.add(instance);
        Minecraft.getInstance().getSoundManager().play(instance);
    }

    private static void stopSounds() {
        var manager = Minecraft.getInstance().getSoundManager();
        sounds.forEach(manager::stop);
        sounds.clear();
    }

    private static boolean stamped(Choice c) { return c == Choice.REVEAL || c == Choice.KEEP_SEAL; }
    private static void stamp() {
        stampTime = age();
        sound(SoundEvents.CANDLE_EXTINGUISH, .8f, .7f);
        sound(SoundEvents.BOOK_PUT, .68f, .7f);
    }

    private static void hold(Minecraft mc, long now, float t) {
        float dt = Math.min(.1f, (now - previous) / 1000f);
        previous = now;
        if (flow && stamped(own) || own == Choice.OBSERVER || t < .6f || mc.screen != null || !mc.isWindowActive()) {
            left = right = 0;
            released = false;
            return;
        }
        long window = mc.getWindow().getWindow();
        boolean l = GLFW.glfwGetMouseButton(window, 0) == 1;
        boolean r = GLFW.glfwGetMouseButton(window, 1) == 1;
        if (!l && !r) released = true;
        left = unit(left + (released && l && !r && own != Choice.REVEAL ? dt : -5 * dt));
        right = unit(right + (released && r && !l && own != Choice.KEEP_SEAL ? dt : -5 * dt));
        if (left < 1 && right < 1) return;
        if (preview) {
            own = left >= 1 ? Choice.REVEAL : Choice.KEEP_SEAL;
            stamp();
        } else ClientPlayNetworking.send(new SeventhSealVoteC2SPacket(left >= 1));
        left = right = 0;
        released = false;
    }

    private static void advance() {
        float t = age();
        if (flow && phase == Phase.SILENCE && stamped(own)) {
            if (t >= stampTime + 1.2f) previewReveal(own == Choice.REVEAL ? 4 : 2);
            return;
        }
        if (preview && t >= phaseSeconds) {
            if (phase == Phase.REVEAL) {
                if (result.era() == Era.DAWN) begin(Phase.DAWN, 190);
                else begin(Phase.ASHES, result.r() == 0 ? 12 : Math.max(70, 14 + result.r() * 12 / 5));
            }
            else if (phase == Phase.ASHES) begin(Phase.BATTLE, 100);
            else clear();
            return;
        }
        if (dawn() || result != null && (phase == Phase.REVEAL || ashes()))
            SeventhSealFinaleRenderer.advance(level,phase,result,t,preview);
    }

    private static void render(GuiGraphics g) {
        var mc = Minecraft.getInstance();
        if (phase == Phase.CLEAR || mc.level == null || level != mc.level) return;
        advance();
        if (phase == Phase.CLEAR || mc.options.hideGui || mc.screen != null) return;
        float t = age();
        int w = g.guiWidth(), h = g.guiHeight();
        long now = Util.getMillis();
        if (battle()) {
            ApocalypseBorderParticles.renderSeventhSeal(g,mc,false,.58f);
            try (var v=ApocalypseVector2D.begin(g,false)) {
                double x=w*.5, y=h-51;
                v.quad(x-77,y-9,x+77,y-9,x+69,y+9,x-69,y+9,0xf3451622,0xef100d18);
                for (int d=-1;d<=1;d+=2) {
                    v.glowSegment(x-71,y+d*8,x+71,y+d*8,1.3,0xbcbc4528);
                    v.shard(x+d*72,y,19,d<0?PI:0,COAL);
                    v.shard(x+d*69,y,12,d<0?PI:0,BLOOD);
                }
            }
            label(g, text("battle"), w/2f, h-55, .9f, min(132,w-12), 0xFFFFAC74);
            return;
        }
        int sec = Math.max(0, Mth.ceil(duration - t));
        if (phase == Phase.BUFFER) {
            ApocalypseBorderParticles.renderSeventhSeal(g,mc,true,.25f+.6f*buffer());
            if (sec != seconds) {
                seconds = sec;
                if (sec == duration || sec == 10 || sec > 0 && sec <= 3) {
                    sound(SoundEvents.BELL_BLOCK, sec <= 3 ? 1.35f : .5f, .75f);
                    sound(SoundEvents.BELL_RESONATE,.72f+buffer()*.65f,.48f);
                }
                StatusBarHUD.getInstance().updateStatusBar(BAR, text("buffer", sec).getString(), 1-buffer());
            }
            if (ChronicleClient.loosening()) return;
            int y = StatusBarHUD.getInstance().getOccupiedBottomEdge() + 13;
            if (preview && (io.wifi.starrailexpress.client.SREClient.gameComponent == null
                    || !io.wifi.starrailexpress.client.SREClient.gameComponent.isRunning())) {
                DualityHud.previewBar(g, text("buffer", sec), 1-buffer(), PEARL);
                y += 24;
            }
            try (var v=ApocalypseVector2D.begin(g,false)) {
                double x=w*.5;
                v.radialGlow(x,y,19,fade(PEARL,.43+buffer()*.4));
                v.starPolygon(x,y,10,t*.2,7,3,1.3,rainbow(0));
                for (int i=0;i<4 && i<=buffer()*4;i++) {
                    double a=i*PI/2+.3, u=x+5*cos(a), b=y+5*sin(a);
                    int c=fade(rainbow(i*.2f),.38+.4*buffer()+.6*(1-unit((t%(duration/4f))/.7f)));
                    v.glowSegment(x,y,u,b,1.3,c);
                    v.glowLine(u,b,a-.68,7+buffer()*3,1.6,c);
                }
            }
            return;
        }
        if (dawn() || ashes()) {
            ApocalypseBorderParticles.renderSeventhSeal(g,mc,dawn(),dawn()?smooth((t-1.2f)/3.3f):.85f);
            if (ashes()) try (var v=ApocalypseVector2D.begin(g,true)) {
                v.edgeFrameGlow(w,h,h*.23,fade(0xffff1b11,pulse(t)*.27));
            }
        }
        float bars = dawn() ? 1-smooth(t/1.5f) : smooth(silence());
        try (var v=ApocalypseVector2D.begin(g,false)) {
            for (int d=-1;d<=1;d+=2) {
                double y=d<0?0:h, b=y-d*.09*h*bars;
                v.quad(0,y,w,y,w,b,0,b,0xff040309,0xf30b0916);
                v.glowSegment(0,b,w,b,1.3,fade(PEARL,.48*bars));
                v.radialGlow(w*(.5+.46*sin(t*.8*d)),b,12,fade(rainbow(.3f),.45*bars));
            }
        }
        var pose = g.pose();
        pose.pushPose();
        pose.translate(w*.5f,h*.5f,300);
        float scale = Math.min(w/320f,h/360f);
        pose.scale(scale,scale,1);
        if (phase == Phase.SILENCE) {
            hold(mc, now, t);
            if (now >= nextHum) {
                sound(SoundEvents.BEACON_AMBIENT, .6f, .12f);
                nextHum = now + 2500;
            }
            if (now >= nextBeat) {
                sound(SoundEvents.WARDEN_HEARTBEAT, 1, sec <= 3 ? .75f : .4f);
                nextBeat = now + Math.round(60000 / (60 + 40 * unit((t-1.2f)/8.8f)));
            }
            if (t > .6f) {
                float a = unit((t-.6f)/.6f);
                boolean observer = own == Choice.OBSERVER;
                wings(g,-128,85,a,observer?PEARL:rainbow(.2f));
                label(g,text(observer?"observe":"silence"),0,-134,1.4f,158,tint(PEARL,a));
                label(g,text("threshold",k,n),0,-110,1.1f,294,tint(0xFFE8B9,a));
                card(g,true,a,t);
                card(g,false,a,t);
                if (stamped(own)) label(g,text("locked"),0,88,1,280,tint(PEARL,a));
                hourglass(g,t,a,sec);
            }
        } else if (result != null || dawn()) SeventhSealFinaleRenderer.draw(g,phase,result,t,w/scale,h/scale);
        pose.popPose();
    }

    static void label(GuiGraphics g, Component c, float x, float y, float scale, float width, int color) {
        drawLabel(g,Minecraft.getInstance().font,c,x,y,scale,width,color);
    }

    static void wings(GuiGraphics g, double y, double x, float alpha, int color) {
        try (var v=ApocalypseVector2D.begin(g,false)) {
            for (int d=-1;d<=1;d+=2) {
                int c=fade(color,alpha);
                v.octagram(d*x,y,7,.4,c);
                for (int i=0;i<3;i++) {
                    double u=d*(x+9+i*3);
                    v.shard(u,y+i*3-3,44-i*9,d<0?PI+.12:-.12,c);
                }
                v.radialGlow(d*x,y,16,fade(c,.45));
            }
        }
    }

    private static void hourglass(GuiGraphics g,float t,float alpha,int sec) {
        double beat=sec<=3?pow(.5+.5*cos(t*11),5):0, p=unit(t/15);
        int c=fade(sec<=3?0xffff4630:PEARL,alpha);
        try (var v=ApocalypseVector2D.begin(g,false)) {
            v.radialGlow(0,119,25,fade(c,.25+.6*beat));
            v.glowRing(0,119,15+beat*3,1.35+beat,-PI/2,TAU*(1-p),64,c);
            v.glowRing(0,119,14+beat*3,1.2,0,TAU,64,fade(c,.55));
            for (int d=-1;d<=1;d+=2) {
                double y=119+d*9;
                v.quad(-6,y,6,y,.6,119,-.6,119,fade(PEARL,.5*alpha),fade(c,.08));
                v.glowSegment(-8,y,8,y,2,c);
                for (int s=-1;s<=1;s+=2) v.glowSegment(6*s,y,.5*s,119,1.15,fade(c,.78));
            }
            double r=sqrt(1-p);
            int sand=fade(0xffffc35e,alpha);
            v.quad(-5*r,119-8*r,5*r,119-8*r,0,119,0,119,sand,c);
            v.quad(-5,127,5,127,0,127-7*p,0,127-7*p,sand,c);
            v.glowSegment(0,119,0,127-7*p,1.2,sand);
            v.radialGlow(0,119+(t*5%1)*(8-7*p),2.5,c);
        }
        label(g,Component.literal(sec+"s"),0,138,1,80,c);
    }

    static void lock(ApocalypseVector2D v,double x,double y,int rim,int dark) {
        v.glowRing(x,y-5,9,3,PI,PI,32,rim);
        v.quad(x-14,y-5,x+14,y-5,x+12,y+12,x-12,y+12,rim,dark);
        v.glowSegment(x-13,y-5,x+13,y-5,2,rim);
        for (int d=-1;d<=1;d+=2) v.shard(x+d*10,y+1,8,PI/2,rim);
        v.disc(x,y+1,3,dark,dark);
        v.segment(x,y+1,x,y+8,3,dark);
    }

    private static void wax(ApocalypseVector2D v, boolean light, double elapsed) {
        int high=light?rainbow(.32f):0xffef6844, low=light?0xff9b7ca7:0xff480615;
        double p=min(1,elapsed/.45);
        v.glowRing(0,0,21+49*sqrt(p),3,0,TAU,96,fade(high,1-p));
        for (int i=0;i<96;i++) {
            double a=i*TAU/96,b=(i+1)*TAU/96;
            double r=26+sin(9*a)+1.5*sin(5*a)+.6*cos(17*a);
            double s=26+sin(9*b)+1.5*sin(5*b)+.6*cos(17*b);
            v.quad(0,0,0,0,r*cos(a),r*sin(a)+2,s*cos(b),s*sin(b)+2,high,low);
            v.quad(17*cos(a),17*sin(a),17*cos(b),17*sin(b),s*cos(b),s*sin(b),r*cos(a),r*sin(a),
                    high,fade(high,.55-.4*sin(a)));
        }
        v.glowRing(0,0,22,2,2.9,3.2,48,high);
        v.disc(0,0,20,high,low);
        v.ring(0,0,18,2,0,TAU,64,low);
        v.ring(0,1,16,1.3,0,TAU,64,high);
        if (light) v.starPolygon(0,0,14,-PI/2,7,3,1.9,low);
        else lock(v,0,1,high,low);
    }

    private static void card(GuiGraphics g, boolean light, float alpha, float t) {
        boolean observer=own==Choice.OBSERVER, picked=own==(light?Choice.REVEAL:Choice.KEEP_SEAL);
        float charge=light?left:right, lift=smooth(charge), elapsed=t-stampTime;
        float dim=stamped(own)&&!picked?smooth(elapsed/.35f):0;
        float size=1+.05f*lift;
        var pose=g.pose();
        pose.pushPose();
        pose.translate(light?-84:84,picked?2+4*(1-smooth(elapsed/.28f)):-3*lift,0);
        pose.scale(size,size,1);
        int ink=fade(observer?0xffc4cbdc:light?0xff392441:PEARL,alpha);
        int rim=fade(observer?0xffadbad4:light?0xffc58a39:0xffec5728,alpha);
        int shine=fade(observer?PEARL:light?rainbow(0):0xffa72036,alpha);
        int metal=fade(observer?0xff9198ad:0xffedc27a,alpha);
        try (var v=ApocalypseVector2D.begin(g,false)) {
            v.quad(-63,-78,63,-78,63,78,-63,78,fade(observer?0xff394254:light?0xfffff6df:0xff30172e,alpha),
                    fade(observer?0xff11131e:light?0xffc5bedf:0xff090812,alpha));
            v.radialGlow(0,0,64,fade(shine,.47+.19*sin(t*2)+.32*lift));
            for (int d=-1;d<=1;d+=2) {
                v.glowSegment(-63,d*78,63,d*78,2+2*lift,rim);
                v.glowSegment(d*63,-78,d*63,78,2+2*lift,rim);
                v.glowSegment(-59,d*74,59,d*74,1.4,shine);
                v.glowSegment(d*59,-74,d*59,74,1.4,shine);
                v.radialGlow(d*61,67*sin(t*d),14+lift*10,shine);
                v.glowSegment(-43,d*40,43,d*40,1.2,fade(rim,.76));
                for (int e=-1;e<=1;e+=2) {
                    v.disc(d*55,e*70,5,metal,rim);
                    v.octagram(d*55,e*70,7,t*.16,metal);
                }
            }
            v.glowRing(0,0,28,1.4,0,TAU,80,rim);
            for (int i=0;i<36;i++) {
                double a=i*TAU/36+t*.18;
                v.glowLine(29*cos(a),29*sin(a),a+(light?0:.55),i%3==0?6:2,1.25,rim);
            }
            if (light) for (int i=0;i<3;i++)
                v.starPolygon(0,0,25-i*4,t*(i==1?-.34:.28),7,3,1.4,i==1?rim:ink);
            else lock(v,0,0,metal,fade(0xff180d1b,alpha));
            if (charge>0) {
                for (int i=0;i<3;i++) v.glowRing(0,0,32+i*2,1.7,-PI/2,TAU*charge,96,
                        i==1?shine:light?0xff8152ce:COAL);
                for (int i=0;i<12;i++) {
                    double a=i*TAU/12+charge*2,r=60-52*lift;
                    v.radialGlow(r*cos(a),r*sin(a),5,fade(shine,unit(charge*5)));
                }
            }
            if (picked) wax(v,light,elapsed);
            if (dim>0) v.quad(-65,-80,65,-80,65,80,-65,80,fade(0xff000000,.65*dim),fade(0xff000000,.65*dim));
        }
        String key=light?"light":"dark";
        ink=fade(ink,1-.65*dim);
        label(g,text(key),0,-63,1.17f,105,ink);
        label(g,text(key+"_sub"),0,-50,.86f,104,ink);
        label(g,text(key+"_rule"),0,46,.9f,110,ink);
        label(g,text(key+"_risk"),0,58,.9f,110,ink);
        if (!observer && !stamped(own)) label(g,text(key+"_hold"),0,88,1,120,fade(PEARL,alpha));
        pose.popPose();
    }
}
