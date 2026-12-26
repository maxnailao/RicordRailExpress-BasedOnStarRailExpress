package org.agmas.noellesroles.game.apocalypse.client;

import io.wifi.starrailexpress.client.StatusBarHUD;
import io.wifi.starrailexpress.client.gui.settlement.RoundSettlementClient;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import org.lwjgl.glfw.GLFW;
import java.util.ArrayList;
import java.util.List;
import java.util.EnumMap;
import java.util.Map;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.cca.SREGameWorldComponent.GameStatus;
import io.wifi.starrailexpress.index.TMMSounds;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import org.agmas.noellesroles.game.apocalypse.ApocalypseManager;
import static org.agmas.noellesroles.game.apocalypse.client.ApocalypseBorderParticles.*;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.game.apocalypse.ApocalypseChronicleSavedData;
import org.agmas.noellesroles.game.apocalypse.ApocalypseChronicleSyncPayload;
import org.agmas.noellesroles.game.apocalypse.ApocalypseChronicleSyncPayload.Event;

import static org.agmas.noellesroles.game.apocalypse.client.ApocalypseCinematic.*;

public final class ChronicleClient {
    private static ClientLevel level;
    static ApocalypseChronicleSavedData snapshot;
    private static Event event;
    private static long started, queuedAt, pausedAt;
    private static boolean waitingForSettlement, sawSettlement;
    private static String loosenReason;
    private static int loosenSeconds;
    private static final Map<ApocalypseManager.Knight, String> transitionCarriers =
            new EnumMap<>(ApocalypseManager.Knight.class);
    private static long previous, skipping;
    private static float skipCharge, lastCue;
    private static boolean preview;
    private static int cycle, nextCycle;
    private static final List<Cue> sounds = new ArrayList<>();
    static final int SILVER = 0xFFD8DCE6;
    static final int DARK = 0xFF8C93A3;
    static final int BLUE = 0xFF2E7BFF;
    private static final int GOLD = 0xFFDF91, RED = 0xFF334D, PEARL = 0xFFF8EF;
    private static final String[] FLAGS = {"white", "red", "black", "pale", "soul", "judgement"};

    private ChronicleClient() {}

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(ApocalypseChronicleSyncPayload.ID,
                (packet, context) -> context.client().execute(() -> accept(context.client(), packet)));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> useLevel(null));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            useLevel(client.level);
            updateClock(client);
        });
        HudRenderCallback.EVENT.register((g, delta) -> {
            updateClock(Minecraft.getInstance());
            if (started != 0 && pausedAt == 0 && visible()) render(g);
        });
    }

    private static void updateClock(Minecraft mc) {
        if (event == null) return;
        long now = Util.getMillis();
        boolean settlementActive = RoundSettlementClient.isHandlingCurrentEnd()
                || mc.screen instanceof io.wifi.starrailexpress.client.gui.settlement.RoundSettlementScreen;
        if (waitingForSettlement) {
            sawSettlement |= settlementActive;
            var status = SREClient.gameComponent == null ? null : SREClient.gameComponent.getGameStatus();
            if (now - queuedAt >= 2500L && (status == GameStatus.STARTING || status == GameStatus.ACTIVE)) {
                stop();
                return;
            }
            if (status != GameStatus.INACTIVE || settlementActive || !visible()
                    || !sawSettlement && now - queuedAt < 1800L) return;
            waitingForSettlement = false;
        }
        if (!visible() || !preview && settlementActive) {
            if (started != 0 && pausedAt == 0) pausedAt = now;
            return;
        }
        if (pausedAt != 0) {
            started += now - pausedAt;
            if (skipping != 0) skipping += now - pausedAt;
            previous = now;
            pausedAt = 0;
        }
        if (started == 0) {
            started = previous = now;
            if (event == Event.OMEN) sound(SoundEvents.RAID_HORN.value(), .6f, .35f);
        }
        if (age() >= duration() || skipFade() <= 0) stop();
    }

    private static boolean visible() {
        var mc = Minecraft.getInstance();
        return level != null && level == mc.level && mc.screen == null && !mc.options.hideGui;
    }

    private static void useLevel(ClientLevel next) {
        if (level == next) return;
        stopAll();
        level = next;
        snapshot = null;
        DualityHud.clear();
    }

    static void stopAll() {
        stop();
        DualityHud.clearPreview();
        SeventhSealVoteHud.clearPreview();
        ApocalypseClient.clearPreview();
    }

    public static void stop() {
        var manager = Minecraft.getInstance().getSoundManager();
        sounds.forEach(manager::stop);
        sounds.clear();
        if (event != null) ApocalypseBorderParticles.clear();
        if (skipping != 0) ApocalypseClient.clearPreview();
        event = null;
        transitionCarriers.clear();
        waitingForSettlement = sawSettlement = false;
        pausedAt = queuedAt = 0;
        started = skipping = previous = 0;
        lastCue = -1;
        skipCharge = 0;
        preview = false;
    }

    static boolean loosening() { return event == Event.SEVENTH_LOOSEN; }
    static void stopLoosen() { if (loosening() && !preview) stop(); }

    private static void accept(Minecraft client, ApocalypseChronicleSyncPayload packet) {
        useLevel(client.level);
        Event next = packet.event();
        var tag = packet.snapshot() == null ? new net.minecraft.nbt.CompoundTag() : packet.snapshot();
        boolean test = tag.getBoolean("preview");
        switch (next) {
            case SYNC -> snapshot = ApocalypseChronicleSavedData.decode(tag);
            case OPEN_CHRONICLE -> client.setScreen(new ChronicleScreen(client.screen));
            case STOP_PREVIEW -> stopAll();
            case CLEAR -> {
                stopAll();
                SeventhSealVoteHud.clear();
            }
            case DUALITY -> {
                if (test) DualityHud.preview(client, tag);
                else DualityHud.accept(client, tag);
            }
            case SILENCE, DAWN, ASHES, BATTLE, BUFFER -> {
                stopAll();
                SeventhSealVoteHud.preview(next, tag);
            }
            default -> {
                if (next == Event.OMEN && !test && (event != null || DualityHud.previewing())) return;
                stopAll();
                cycle = snapshot == null ? 1 : snapshot.cycleNumber();
                if (next == Event.CYCLE) {
                    var last = snapshot == null || snapshot.history().isEmpty() ? null : snapshot.history().getFirst();
                    next = last != null && last.era() == ApocalypseChronicleSavedData.Era.ASHES
                            ? Event.CYCLE_ASHES : Event.CYCLE_DAWN;
                    if (!test && last != null) cycle = last.cycle();
                }
                if (tag.contains("cycle")) cycle = tag.getInt("cycle");
                if (tag.contains("finishedCycle")) cycle = tag.getInt("finishedCycle");
                nextCycle = tag.contains("nextCycle") ? tag.getInt("nextCycle") : cycle + 1;
                event = next;
                preview = test;
                boolean afterSettlement = !test && tag.getBoolean("afterSettlement");
                if (next == Event.SEVENTH_LOOSEN) {
                    loosenReason = tag.getString("reason");
                    loosenSeconds = tag.getInt("seconds");
                } else if (next == Event.TRANSITION || next == Event.CYCLE_DAWN || next == Event.CYCLE_ASHES) {
                    var seals = tag.getCompound("seals");
                    for (var knight : ApocalypseManager.Knight.values()) {
                        String name = seals.getCompound(knight.name()).getString("carrierName");
                        if (name.isBlank() && snapshot != null && snapshot.inscription(knight) != null)
                            name = snapshot.inscription(knight).carrierName();
                        if (!name.isBlank()) transitionCarriers.put(knight, name);
                    }
                    if (afterSettlement) {
                        queuedAt = Util.getMillis();
                        sawSettlement = false;
                        waitingForSettlement = true;
                    }
                }
            }
        }
    }

    static Component label(String key, Object... args) {
        return Component.translatable("message.noellesroles.apocalypse.chronicle." + key, args);
    }

    private static float smooth(float t) {
        t = Mth.clamp(t, 0F, 1F);
        return t * t * (3 - 2 * t);
    }

    private static float age() { return started == 0 ? 0 : ((pausedAt == 0 ? Util.getMillis() : pausedAt) - started) / 1000f; }
    private static float duration() { return event == Event.OMEN ? 2.5f : loosening() ? 4.5f : 8.4f; }
    private static float impact() { return loosening() ? 1.05f : event == Event.TRANSITION ? 3.55f : 2.85f; }
    private static float skipFade() { return skipping == 0 ? 1 : 1 - smooth(((pausedAt == 0 ? Util.getMillis() : pausedAt) - skipping) / 350f); }
    private static float opacity(float t) {
        return smooth(t / .35f) * smooth((duration() - t) / (loosening() ? .5f : .75f)) * skipFade();
    }

    public static float omenStrength() {
        if (event != Event.OMEN || !visible()) return 0;
        float t = age();
        return .25f * smooth(t < 1.2f ? t / 1.2f : (2.5f - t) / 1.3f);
    }

    public static boolean wantsPostShader() { return omenStrength() > 0 || isShaderActive(); }
    public static boolean isShaderActive() {
        return !waitingForSettlement && pausedAt == 0 && event != null && event != Event.OMEN && started != 0 && visible() && age() < duration()
                && (!loosening() || shockProgress() < 1);
    }
    public static float shockProgress() {
        float dt = age() - impact();
        return event == null || event == Event.OMEN || dt < 0 ? 1 : Math.min(1, dt / .85f);
    }
    public static int primaryColor() {
        if (loosening()) return PEARL;
        return event == Event.CYCLE_ASHES ? 0xF42027 : GOLD;
    }
    public static int secondaryColor() {
        return event == Event.TRANSITION ? RED : event == Event.CYCLE_ASHES ? 0xFF863B : 0xD8E9FF;
    }
    public static float backdropStrength() { return !isShaderActive() || loosening() ? 0 : opacity(age()); }
    public static float timelineProgress() { return Math.min(1, age() / duration()); }

    // 可逐刻调节独立音量，不改变玩家的主音量设置。
    private static final class Cue extends AbstractTickableSoundInstance {
        private final float gain;
        Cue(SoundEvent sound, float pitch, float volume) {
            super(sound, net.minecraft.sounds.SoundSource.MASTER, SoundInstance.createUnseededRandom());
            relative = true;
            attenuation = SoundInstance.Attenuation.NONE;
            this.pitch = pitch;
            this.volume = gain = volume;
        }
        @Override public void tick() { volume = pausedAt == 0 ? gain * skipFade() : 0; }
    }

    private static void sound(SoundEvent sound, float pitch, float volume) {
        var cue = new Cue(sound, pitch, volume);
        sounds.add(cue);
        Minecraft.getInstance().getSoundManager().play(cue);
    }

    private static boolean crossed(float t, float at) { return lastCue < at && t >= at; }

    private static void cues(float t) {
        boolean transition = event == Event.TRANSITION, dawn = event == Event.CYCLE_DAWN;
        if (crossed(t, .12f)) sound(SoundEvents.BELL_RESONATE, .58f, .54f);
        if (!loosening() && crossed(t, .4f)) sound(TMMSounds.UI_PIANO_STINGER, .92f, .58f);
        if (!loosening() && crossed(t, 1.7f))
            sound(dawn ? SoundEvents.BEACON_ACTIVATE : SoundEvents.WARDEN_HEARTBEAT, .72f, .48f);
        if (crossed(t, impact())) {
            ApocalypseClient.triggerImpactShake(loosening() ? .55f : dawn ? .85f : 1.6f, 12);
            sound(dawn ? SoundEvents.BELL_RESONATE : SoundEvents.CHAIN_BREAK, .72f, .68f);
            sound(event == Event.CYCLE_ASHES ? SoundEvents.ANVIL_LAND : SoundEvents.BEACON_ACTIVATE,
                    dawn ? 1.16f : .58f, .53f);
            if (transition) {
                triggerPresetSurge(SOUL);
                triggerPresetSurge(JUDGE);
            } else triggerPresetSurge(dawn || loosening() ? SEVENTH_DAWN : SEVENTH_ASHES);
        }
        if (!loosening() && crossed(t, reveal())) sound(TMMSounds.UI_PIANO, dawn ? 1.08f : .88f, .65f);
        lastCue = t;
    }

    private static float reveal() { return event == Event.TRANSITION ? 4.25f : 4.05f; }

    private static void render(GuiGraphics g) {
        var mc = Minecraft.getInstance();
        long now = Util.getMillis();
        float t = age(), dt = Math.min(.1f, (now - previous) / 1000f);
        previous = now;
        if (t >= duration() || skipFade() == 0) { stop(); return; }
        if (event == Event.OMEN) {
            for (int i = 0; i < 8; i++) {
                float x = 5 + i * 13 % 17 + 3 * Mth.sin(t + i);
                float y = g.guiHeight() * ((i / 2 + .6f) / 4) - 9 * t;
                diamond(g, i % 2 == 0 ? x : g.guiWidth() - x, y, 1.2f, t + i,
                        tint(i % 2 == 0 ? GOLD : RED, omenStrength() * 3));
            }
            return;
        }
        if (skipping == 0) cues(t);
        float alpha = opacity(t);
        if (loosening()) { loosen(g, t, alpha); return; }
        int w = g.guiWidth(), h = g.guiHeight();
        float scale = Math.min(w / 360f, h / 250f);
        backdrop(g, t, alpha);
        g.pose().pushPose();
        g.pose().translate(w * .5f, h * .5f, 300);
        g.pose().scale(scale, scale, 1);
        stage(g, t, alpha);
        g.pose().popPose();
        bars(g, t, alpha);
        if (skipping == 0) {
            boolean held = mc.screen == null && mc.isWindowActive()
                    && GLFW.glfwGetKey(mc.getWindow().getWindow(), GLFW.GLFW_KEY_SPACE) == GLFW.GLFW_PRESS;
            skipCharge = Mth.clamp(skipCharge + (held ? dt / .85f : -dt * 4.5f), 0, 1);
            if (skipCharge >= 1) {
                skipping = now;
                ApocalypseSounds.ui(SoundEvents.BELL_BLOCK, 1.65f, .45f);
            }
        }
        Component hint = label("skip_hold");
        float x = w - 28 - mc.font.width(hint) * .82f, y = h * .955f;
        drawLabel(g, mc.font, hint, (x + 16 + w - 12) / 2, y - 4, .82f, 160, tint(SILVER, alpha));
        try (var v = ApocalypseVector2D.begin(g, true)) {
            v.ring(x, y, 9, .8, 0, Mth.TWO_PI, 48, tint(SILVER, alpha * .52f));
            v.glowRing(x, y, 9, 1.6, -Mth.HALF_PI, skipCharge * Mth.TWO_PI, 48, tint(GOLD, alpha));
            v.radialGlow(x + 9 * Mth.sin(skipCharge * Mth.TWO_PI), y - 9 * Mth.cos(skipCharge * Mth.TWO_PI),
                    3, tint(PEARL, alpha));
        }
    }

    private static void backdrop(GuiGraphics g, float t, float alpha) {
        int w = g.guiWidth(), h = g.guiHeight();
        boolean duel = event == Event.TRANSITION, dawn = event == Event.CYCLE_DAWN;
        try (var v = ApocalypseVector2D.begin(g, false)) {
            v.disc(w * .5, h * .5, Math.hypot(w, h) * .51,
                    tint(duel ? 0x141A31 : dawn ? 0x35243A : 0x340F1B, .58f * alpha),
                    tint(duel ? 0x07091A : dawn ? 0x1E1522 : 0x15060D, .86f * alpha));
        }
        int mask = duel ? t < impact() ? 15 : (1 << SOUL) | (1 << JUDGE)
                : 1 << (dawn ? SEVENTH_DAWN : SEVENTH_ASHES);
        float fade = duel && t < impact() ? 1 - .86f * smooth((t - 1.6f) / 2) : 1;
        ApocalypseBorderParticles.renderTransition(g, Minecraft.getInstance(), mask, alpha * fade);
    }

    private static void bars(GuiGraphics g, float t, float alpha) {
        int w = g.guiWidth(), h = g.guiHeight();
        try (var v = ApocalypseVector2D.begin(g, false)) {
            for (int d = -1; d <= 1; d += 2) {
                double edge = d < 0 ? 0 : h, y = edge - d * h * .09;
                int c = event == Event.CYCLE_ASHES ? 0xFF7432 : event == Event.CYCLE_DAWN
                        ? PEARL : GOLD;
                v.quad(0, edge, w, edge, w, y, 0, y, tint(0x04040B, alpha), tint(0x0D0C16, .96f * alpha));
                v.segment(0, y, w, y, .7, tint(c, .76f * alpha));
                double x = w * (.5 + .49 * d * Math.sin(t * 1.7));
                v.glowSegment(x - 24, y, x + 24, y, 1, tint(c, .55f * alpha));
                v.radialGlow(x, y, 7, tint(c, alpha));
                v.shard(x, y, 11, 0, tint(PEARL, alpha));
            }
        }
    }

    private static void flag(GuiGraphics g, int i, float x, float y, float scale, float alpha) {
        if (alpha < .02f) return;
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(scale, scale, 1);
        g.setColor(1, 1, 1, alpha);
        g.blitSprite(ApocalypseClient.knightFlagSprite(FLAGS[i]), -7, -8, 14, 17);
        g.setColor(1, 1, 1, 1);
        g.pose().popPose();
    }

    private static void cracks(ApocalypseVector2D v, int count, double radius, float a, boolean blood) {
        for (int i = 0; i < count; i++) {
            double x = 0, y = 0;
            for (int j = 1; j <= 7; j++) {
                double angle = i * Math.PI * 2 / count + .15 * Math.sin(i + j*3.8);
                double u = radius*j/7*Math.cos(angle), z = radius*j/7*Math.sin(angle);
                v.glowSegment(x, y, u, z, 1.35 - j*.11, tint(blood || i%2==1 ? RED : GOLD, a));
                x = u;
                y = z;
            }
        }
    }

    private static void stage(GuiGraphics g, float t, float alpha) {
        boolean duel = event == Event.TRANSITION, dawn = event == Event.CYCLE_DAWN;
        int metal = dawn || duel ? GOLD : 0xFF8247;
        float old = alpha * (1 - smooth((t - impact()) / .32f));
        float dt = t - reveal(), rise = smooth(dt / .65f), a = alpha * rise;
        var font = Minecraft.getInstance().font;
        g.pose().pushPose();
        g.pose().translate(0, -34, 0);
        try (var v = ApocalypseVector2D.begin(g, true)) {
            for (int r : new int[]{51, 57})
                v.ring(0,0,r,.53,0,Mth.TWO_PI,80,tint(metal,.22f*alpha));
            v.ring(0,0,45,.65,t*.38,5.3,72,tint(PEARL,.18f*alpha));
            for (int i=0;i<12;i++) {
                double b=i*Math.PI/6;
                v.segment(51*Math.cos(b),51*Math.sin(b),59*Math.cos(b),59*Math.sin(b),
                        i%3==0 ? 1.2 : .72,tint(metal,.28f*alpha));
            }
        }
        if (old > 0) {
            Component kicker = label(duel ? "act1_kicker" : dawn ? "cycle_dawn.kicker" : "cycle_ashes.kicker", cycle);
            drawLabel(g,font,kicker,0,duel ? -57 : 77,1.14f,280,tint(metal,old));
            float pull = duel ? smooth((t-1.7f)/1.45f) : 0;
            for (int i=0;i<(duel ? 4 : 6);i++) {
                float b = i*Mth.PI/3 + .066f*(t-1.5f);
                float x = duel ? (i-1.5f)*76*(1-pull) : 116*Mth.cos(b);
                float y = duel ? (x*x*.0014f-10)*(1-pull) : 53*Mth.sin(b);
                float ink = old*(1-smooth(pull*3.6f));
                float half = 35*(1-pull);
                try (var v=ApocalypseVector2D.begin(g,false)) {
                    if (duel) v.glowSegment((i-1.5)*76,0,x,y,.7,
                            tint(GOLD,pull*old*(1-smooth((t-3.15f)/.4f))));
                    v.quad(x-half,y-14,x+half,y-14,x+half,y+21,x-half,y+21,
                            tint(0x191523,ink),tint(0x090811,ink));
                    for (int h : new int[]{-14,21}) v.segment(x-half,y+h,x+half,y+h,.75,tint(metal,ink));
                    v.radialGlow(x,y-3,15,tint(metal,old*.28f));
                }
                flag(g,i,x,y-3,1-pull,old*(1-pull));
                String name = transitionCarriers.get(ApocalypseManager.Knight.values()[i]);
                if (name != null && ink>.03f) drawLabel(g,font,Component.literal(name),x,y+9,.9f,62*(1-pull),tint(PEARL,ink));
            }
            float core = old*(duel ? pull : 1);
            try (var v=ApocalypseVector2D.begin(g,true)) {
                v.radialGlow(0,0,40,tint(metal,.42f*core));
                v.glowRing(0,0,24,.9,t,Mth.TWO_PI,56,tint(metal,core));
                if (duel) v.starPolygon(0,0,21,t,8,3,.9,tint(GOLD,core));
                else if (dawn) v.starPolygon(0,0,23,-Mth.HALF_PI,7,3,1.2,tint(PEARL,core));
                else SeventhSealVoteHud.lock(v,0,0,tint(metal,core),tint(0x341016,core));
                float crack = smooth((t-(duel ? 3.15f : 2.45f))/.4f);
                if (!dawn) cracks(v,7,12+39*crack,core*(duel ? crack : .6f+.4f*crack),!duel);
            }
        }
        float burst = (t-impact())/(reveal()-impact()+.35f);
        if (burst>=0 && burst<1) {
            float f=1-(1-burst)*(1-burst), light=alpha*(1-burst);
            try (var v=ApocalypseVector2D.begin(g,true)) {
                v.glowRing(0,0,150*f,1.3,0,Mth.TWO_PI,84,tint(metal,light));
                for (int i=0;i<20;i++) {
                    int side=i%2==0 ? -1 : 1;
                    double x=side*f*(36+13*(i/2)), y=42*Math.sin(i*4.1)*f;
                    if (dawn || duel && side<0)
                        v.feather(x,y-(dawn ? 77 : 24)*f,14+i%6,-1.3+side*f,tint(i%3==0 ? PEARL : GOLD,light));
                    else {
                        if (!duel) {
                            y+=85*f;
                            v.radialGlow(x,y-12,17,tint(0x592226,light*.6f));
                        }
                        v.shard(x,y,16+i%7,duel ? y/85 : 1.35,tint(duel && i%4==1 ? BLUE : RED,light));
                    }
                }
            }
        }
        if (dt>=0) {
            g.pose().translate(0,12*(1-rise),0);
            try (var v=ApocalypseVector2D.begin(g,true)) {
                if (duel) {
                    v.glowSegment(-68,0,68,0,1,tint(GOLD,a));
                    v.starPolygon(0,0,10,t,4,1,.85,tint(PEARL,a));
                    for (int i=0;i<6;i++) v.feather(-92-i*4,11-i*4,30-i*2,3.4+i*.1,tint(GOLD,a*.8f));
                    v.octagram(-68,0,34,t*.36,tint(GOLD,a));
                    v.sawGear(68,0,35,-t*.7,tint(RED,a),tint(BLUE,a));
                } else {
                    if (dawn) v.godRays(0,0,53,t*.18,16,tint(GOLD,a*.65f));
                    else v.sawGear(0,0,43,t*.17,tint(0xA14132,a),tint(0x958583,a));
                    v.glowRing(0,0,37,1.3,0,Mth.TWO_PI,64,tint(metal,a));
                    v.starPolygon(0,0,23,-t*.3,8,3,1,tint(metal,a));
                    for (int i=0;i<4;i++) {
                        double b=i*Math.PI/2+t*.15;
                        v.starPolygon(37*Math.cos(b),37*Math.sin(b),9,b,i+3,1,1.3,tint(metal,a));
                    }
                }
            }
            if (duel) {
                flag(g,4,-68,0,1,a);
                flag(g,5,68,0,1,a);
            }
        }
        g.pose().popPose();
        if (dt<0) return;
        float glint = 300*smooth((dt-.55f)/1.7f)-150;
        try (var v=ApocalypseVector2D.begin(g,false)) {
            v.quad(-151,38,151,38,144,86,-144,86,tint(0x100E1B,.96f*a),tint(0x22171C,.91f*a));
            for (int y : new int[]{38,86}) {
                v.glowSegment(-146,y,146,y,.8,tint(metal,a));
                v.radialGlow(glint,y,12,tint(PEARL,a*.62f));
            }
        }
        Component title = duel ? label("transition") : label("cycle_heading", nextCycle);
        drawLabel(g,font,title,0,45,1.78f,274,tint(metal,a));
        drawLabel(g,font,label(duel ? "transition.sub" : dawn ? "cycle_dawn.sub" : "cycle_ashes.sub"),
                0,69,.98f,272,tint(PEARL,a));
        try (var v=ApocalypseVector2D.begin(g,true)) {
            v.radialGlow(glint,53,21,tint(dawn ? 0xCAE7FF : 0xFFEBC6,a*.32f));
        }
    }

    private static void loosen(GuiGraphics g, float t, float alpha) {
        float edge = StatusBarHUD.getInstance().getOccupiedBottomEdge();
        float scale = Math.min(1,Math.min(g.guiWidth()/300f,(g.guiHeight()*.5f-edge-12)/56));
        if (scale<=0) return;
        float split = smooth((t-.82f)/.42f);
        g.pose().pushPose();
        g.pose().translate(g.guiWidth()*.5,edge+30*scale,300);
        g.pose().scale(scale,scale,1);
        try (var v=ApocalypseVector2D.begin(g,false)) {
            v.quad(-145,-22,145,-22,138,22,-138,22,tint(0x120E21,.97f*alpha),tint(0x410F20,.94f*alpha));
            for (int y : new int[]{-22,22}) v.glowSegment(-140,y,140,y,1,tint(PEARL,alpha));
            v.starPolygon(-113,0,17,t*.45,7,3,1.3,tint(PEARL,alpha));
            v.glowSegment(-108,-18,-117,1,2*split,tint(RED,alpha));
            v.glowSegment(-117,1,-110,18,2*split,tint(RED,alpha));
        }
        var font=Minecraft.getInstance().font;
        String key = "killed".equals(loosenReason) ? "loosen_judge"
                : "timeout".equals(loosenReason) ? "loosen_timeout" : "loosen";
        drawLabel(g,font,label(key),15,-14,1.38f,218,tint(PEARL,alpha));
        Component sub = loosenSeconds > 0
                ? Component.translatable("message.noellesroles.apocalypse.seventh.buffer", Math.max(0, loosenSeconds - (int) t))
                : label(key + ".sub");
        drawLabel(g,font,sub,15,5,1,215,tint(GOLD,alpha));
        g.pose().popPose();
    }

    static void emblem(GuiGraphics g, int index, float x, float y, float radius, float alpha) {
        int color = index == 6 ? 0xFFF7F4FF : ApocalypseClient.SEAL_COLORS[index];
        try (var v=ApocalypseVector2D.begin(g,true)) {
            int ink=tint(color,alpha);
            v.radialGlow(x,y,radius*1.35,tint(color,alpha*.33f));
            if (index<4) {
                v.starPolygon(x,y,radius,0,4,1,.8,ink);
                v.starPolygon(x,y,radius*.63,-Mth.HALF_PI,index+3,1,.56,ink);
                v.shard(x,y,radius*.45,-Mth.HALF_PI,ink);
            } else if (index==4) v.octagram(x,y,radius,0,ink);
            else if (index==5) v.sawGear(x,y,radius,0,ink,tint(BLUE,alpha));
            else v.starPolygon(x,y,radius,-Mth.HALF_PI,7,3,.74,ink);
        }
    }
}
