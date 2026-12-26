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

import java.util.List;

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
    private static boolean preview, released;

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
    private static boolean dawnBurst;
    private static float phaseSeconds = 1;
    public static float finaleProgress() {
        return phase == Phase.CLEAR ? 0 : unit(age() / phaseSeconds);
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
    public static float fov() { return 1 - .05f * silence(); }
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
        preview = false;
        level = null;
        result = null;
        own = Choice.OBSERVER;
        left = right = 0;
        SeventhSealFinaleRenderer.reset();
    }

    static void preview(Event event) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || !preview && phase != Phase.CLEAR) return;
        clear();
        level = mc.level;
        preview = true;
        n = 6;
        k = 4;
        if (event == Event.SILENCE) {
            own = Choice.UNDECIDED;
            begin(Phase.SILENCE, 300);
        } else {
            boolean dawn = event == Event.DAWN;
            var pos = mc.player.position().add(mc.player.getLookAngle().scale(5));
            result = new SeventhSealRevealS2CPacket(List.of(true, false, dawn, true, dawn, false),
                    dawn ? 4 : 2, n, k, dawn ? Era.DAWN : Era.ASHES,
                    dawn ? List.of() : List.of(pos, pos.add(1, 0, 1)));
            begin(Phase.REVEAL, 60);
        }
    }

    private static void accept(SeventhSealStateS2CPacket state) {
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
        if (phase == Phase.BUFFER) {
            StatusBarHUD.getInstance().removeStatusBar(BAR);
            if (next == Phase.SILENCE && age() + .15f < duration) {
                Minecraft.getInstance().getSoundManager().stop(SoundEvents.BELL_BLOCK.getLocation(), SoundSource.MASTER);
                sound(SoundEvents.GLASS_BREAK, .6f, .65f);
            }
        }
        phase = next;
        dawnBurst = false;
        start = previous = Util.getMillis();
        phaseSeconds = next == Phase.SILENCE ? 15 : Math.max(.05f, ticks / 20f);
        if (next == Phase.DAWN || next == Phase.BUFFER || next == Phase.ASHES || next == Phase.BATTLE)
            ApocalypseBorderParticles.triggerPresetSurge(next == Phase.DAWN || next == Phase.BUFFER
                    ? ApocalypseBorderParticles.SEVENTH_DAWN : ApocalypseBorderParticles.SEVENTH_ASHES);
        duration = (ticks + 19) / 20;
        seconds = -1;
        released = false;
        nextBeat = start + 1200;
        nextHum = start + 600;
        if (phase == Phase.BUFFER) StatusBarHUD.getInstance().addStatusBar(BAR,
                text("buffer", duration).getString(), () -> 1 - buffer(), ticks * 50L + 1000, true);
        if (phase == Phase.SILENCE) start -= Math.max(0, 300 - ticks)*50L;
        if (phase == Phase.DAWN) sound(SoundEvents.BELL_RESONATE, 1.1f, .75f);
        if (phase == Phase.ASHES) {
            sound(SoundEvents.GLASS_BREAK, .5f, .8f);
            sound(SoundEvents.ANVIL_LAND, .5f, .55f);
        }
    }

    static Component text(String key, Object... args) {
        return Component.translatable("message.noellesroles.apocalypse.seventh." + key, args);
    }

    static void sound(SoundEvent sound, float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
    }

    private static boolean stamped(Choice c) { return c == Choice.REVEAL || c == Choice.KEEP_SEAL; }
    private static void stamp() {
        sound(SoundEvents.CANDLE_EXTINGUISH, .8f, .7f);
        sound(SoundEvents.BOOK_PUT, .68f, .7f);
    }

    private static void hold(Minecraft mc, long now, float t) {
        float dt = Math.min(.1f, (now - previous) / 1000f);
        previous = now;
        if (own == Choice.OBSERVER || t < .6f || mc.screen != null || !mc.isWindowActive()) {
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

    private static void render(GuiGraphics g) {
        var mc = Minecraft.getInstance();
        if (phase == Phase.CLEAR || mc.level == null || level != mc.level) return;
        float t = age();
        int w = g.guiWidth(), h = g.guiHeight();
        long now = Util.getMillis();
        if (preview && t >= switch (phase) {
            case REVEAL -> 3f;
            case DAWN -> 9.5f;
            case ASHES -> 3.5f;
            case BATTLE -> 5f;
            default -> 15f;
        }) {
            if (phase == Phase.REVEAL) begin(result.era() == Era.DAWN ? Phase.DAWN : Phase.ASHES, result.era() == Era.DAWN ? 190 : 70);
            else if (phase == Phase.ASHES) begin(Phase.BATTLE, 100);
            else clear();
            return;
        }
        if (battle()) {
            ApocalypseBorderParticles.embers(g);
            label(g, text("battle"), w/2f, h-55, .9f, w-12, 0xFFFFAC74);
            return;
        }
        int sec = Math.max(0, Mth.ceil(duration - t));
        if (phase == Phase.BUFFER) {
            ApocalypseBorderParticles.renderSeventhSeal(g,mc,true,.28f+.55f*buffer());
            if (sec != seconds) {
                seconds = sec;
                if (sec == duration || sec == 10 || sec > 0 && sec <= 3)
                    sound(SoundEvents.BELL_BLOCK, sec <= 3 ? 1.35f : .5f, .75f);
                StatusBarHUD.getInstance().updateStatusBar(BAR, text("buffer", sec).getString(), 1-buffer());
            }
            int y = StatusBarHUD.getInstance().getOccupiedBottomEdge() + 13;
            star(g, w/2f, y, 9, t % 5 < .6 ? rainbow(0) : PEARL);
            for (int i=0; i<4 && i<=t/5; i++) {
                float a = 1.57f*i;
                line(g, w/2f, y, w/2f+7*Mth.cos(a), y+7*Mth.sin(a), 1, 0xFF646074);
            }
            return;
        }
        if (phase == Phase.DAWN && !dawnBurst && finaleProgress() >= .45f) {
            dawnBurst = true;
            ApocalypseBorderParticles.triggerPresetSurge(ApocalypseBorderParticles.SEVENTH_DAWN);
        }
        if (phase == Phase.DAWN || phase == Phase.ASHES)
            ApocalypseBorderParticles.renderSeventhSeal(g, mc, phase == Phase.DAWN, .7f);
        float bars = phase == Phase.DAWN ? 1-unit(t/4.5f) : silence();
        int inset = Math.round(.09f*h*bars);
        g.fill(0,0,w,inset,0xFF07060C);
        g.fill(0,h-inset,w,h,0xFF07060C);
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
                label(g, text(observer ? "observe" : "silence"), 0,-134,1.4f,300,tint(PEARL,a));
                label(g,text("threshold",k,n),0,-111,1,300,tint(0xFFE8B9,a));
                card(g,true,a,t);
                card(g,false,a,t);
                if (stamped(own)) label(g,text("locked"),0,88,1,280,tint(PEARL,a));
                int c = tint(sec <= 3 ? 0xFF4141 : PEARL,a);
                ring(g,0,120,14+(sec <= 3 ? Mth.sin(t*6.28f)*2 : 0),1,c);
                for (int side : new int[]{-1,1}) {
                    line(g,-6,120+7*side,6,120+7*side,1,c);
                    line(g,-6,120+7*side,6,120-7*side,1,c);
                }
                int sand = Math.round(6 * unit(t/15));
                g.fill(-2,114+sand,2,120,c);
                g.fill(-2,127-sand,2,127,c);
                label(g,Component.literal(sec+"s"),0,137,1,80,c);
            }
        } else if (result != null) SeventhSealFinaleRenderer.draw(g,phase,result,t,w/scale,h/scale);
        pose.popPose();
    }

    static void label(GuiGraphics g, Component c, float x, float y, float scale, float width, int color) {
        drawLabel(g,Minecraft.getInstance().font,c,x,y,scale,width,color);
    }

    static void ring(GuiGraphics g,float x,float y,float radius,float portion,int color) {
        for (int i=0; i<Math.round(48*portion); i++) {
            float a = i*Mth.TWO_PI/48, b = (i+1)*Mth.TWO_PI/48;
            line(g,x+radius*Mth.sin(a),y-radius*Mth.cos(a),x+radius*Mth.sin(b),y-radius*Mth.cos(b),1,color);
        }
    }

    static void star(GuiGraphics g,float x,float y,float radius,int color) {
        for (int i=0;i<7;i++) {
            float a=i*Mth.TWO_PI/7, b=(i+3)*Mth.TWO_PI/7;
            line(g,x+radius*Mth.sin(a),y-radius*Mth.cos(a),x+radius*Mth.sin(b),y-radius*Mth.cos(b),1,color);
        }
    }

    private static void card(GuiGraphics g, boolean light, float alpha, float t) {
        boolean observer = own == Choice.OBSERVER;
        boolean picked = own == (light ? Choice.REVEAL : Choice.KEEP_SEAL);
        var pose = g.pose();
        pose.pushPose();
        pose.translate(light ? -80 : 80, picked ? 4 : 0, 0);
        int ink = tint(observer ? 0xEEEEEE : light ? 0x392E48 : PEARL,alpha);
        int edge = tint(observer ? 0xAAAAAA : light ? rainbow(0) : BLOOD,alpha);
        g.fill(-60,-75,60,75,edge);
        g.fill(-58,-73,58,73,tint(observer ? 0x4B4B4B : light ? PEARL : 0x100C16,alpha));
        for (int side : new int[]{-1,1}) {
            diamond(g,0,side*69,3,0,edge);
            line(g,-41,side*39,41,side*39,1,edge);
        }
        String key = light ? "light" : "dark";
        label(g,text(key),0,-60,1.14f,109,ink);
        label(g,text(key+"_sub"),0,-48,.8f,106,ink);
        label(g,text(key+"_rule"),0,46,.85f,108,ink);
        label(g,text(key+"_risk"),0,57,.85f,108,ink);
        if (picked) {
            for (int y=-23;y<=23;y++) {
                int x = Math.round((float)Math.sqrt(529-y*y)+Mth.sin(y*2)*1.2f);
                g.fill(-x,y,x,y+1,light ? rainbow(.2f) : BLOOD);
            }
        }
        ring(g,0,0,25,1,edge);
        if (light) star(g,0,0,20,ink);
        else {
            ring(g,0,-6,9,1,ink);
            g.fill(-12,-4,12,14,ink);
            g.fill(-2,1,2,9,edge);
        }
        ring(g,0,0,30,light ? left : right,light ? 0xFF865FD1 : COAL);
        float pulse = Mth.sin(t*Mth.TWO_PI/3);
        g.fill(-60,-75,60,75,tint(pulse>0 ? 0xFFFFFF : 0,Math.abs(pulse)*.06f*alpha));
        if (!picked && stamped(own)) g.fill(-60,-75,60,75,0xA6000000);
        if (!observer && !stamped(own)) label(g,text(key+"_hold"),0,87,1,120,tint(PEARL,alpha));
        pose.popPose();
    }
}
