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
import org.agmas.noellesroles.game.apocalypse.ApocalypseChronicleSavedData.Era;
import org.agmas.noellesroles.game.apocalypse.ApocalypseChronicleSyncPayload;
import org.agmas.noellesroles.game.apocalypse.ApocalypseChronicleSyncPayload.Event;

import static org.agmas.noellesroles.game.apocalypse.client.ApocalypseCinematic.*;

public final class ChronicleClient {
    private static ClientLevel level;
    static ApocalypseChronicleSavedData snapshot;
    private static Event event;
    private static ApocalypseChronicleSyncPayload pendingTransition;
    private static boolean settlementOpened;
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
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            pendingTransition = null;
            useLevel(null);
        });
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
        if (pendingTransition != null) {
            if (mc.screen instanceof io.wifi.starrailexpress.client.gui.settlement.RoundSettlementScreen)
                settlementOpened = true;
            else if (settlementOpened && visible() && !RoundSettlementClient.isHandlingCurrentEnd()) {
                var pending = pendingTransition;
                pendingTransition = null;
                accept(mc, pending);
            }
        }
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
        // 测试指令可能早于开局，独立保存，避免被开局清理或普通换幕超时逻辑取消。
        if (tag.getBoolean("waitForScreen")) {
            var queued = tag.copy();
            queued.remove("waitForScreen");
            queued.putBoolean("afterSettlement", false);
            pendingTransition = ApocalypseChronicleSyncPayload.effect(next, queued);
            settlementOpened = client.screen instanceof io.wifi.starrailexpress.client.gui.settlement.RoundSettlementScreen;
            return;
        }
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

    static boolean canReplay() {
        return SREClient.gameComponent == null || !SREClient.gameComponent.isRunning();
    }

    public static void replayMemory(Event targetEvent, int recordCycle, Era era) {
        if (!canReplay() || snapshot == null) return;
        if (targetEvent == Event.CYCLE) {
            targetEvent = era == Era.DAWN ? Event.CYCLE_DAWN : Event.CYCLE_ASHES;
        }
        if (targetEvent != Event.TRANSITION && targetEvent != Event.SEVENTH_LOOSEN
                && targetEvent != Event.CYCLE_DAWN && targetEvent != Event.CYCLE_ASHES) return;
        var client = Minecraft.getInstance();
        client.setScreen(null);
        var memory = new net.minecraft.nbt.CompoundTag();
        memory.putBoolean("preview", true);
        memory.putInt("cycle", recordCycle);
        accept(client, ApocalypseChronicleSyncPayload.effect(targetEvent, memory));
    }

    static Component label(String key, Object... args) {
        return Component.translatable("message.noellesroles.apocalypse.chronicle." + key, args);
    }

    private static float smooth(float t) {
        t = Mth.clamp(t, 0F, 1F);
        return t * t * (3 - 2 * t);
    }

    private static float age() { return started == 0 ? 0 : ((pausedAt == 0 ? Util.getMillis() : pausedAt) - started) / 1000f; }
    private static float duration() { return event == Event.OMEN ? 2.5f : loosening() ? 6.5f : 10.0f; }
    private static float impact() { return loosening() ? 1.45f : event == Event.TRANSITION ? 4.35f : 3.0f; }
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
        if (!loosening() && crossed(t, 0)) sound(SoundEvents.BELL_RESONATE, .52f, .7f);
        for (int i = 0; i < 4; i++) {
            if (!loosening() && crossed(t, (transition ? .08f : 5.05f) + .39f * i))
                sound(SoundEvents.AMETHYST_BLOCK_CHIME, .72f + i * .14f, .72f);
            if (transition && crossed(t, 2.63f + .39f * i)) {
                sound(SoundEvents.CHAIN_PLACE, .85f + i * .1f, .55f);
                sound(SoundEvents.BELL_BLOCK, .56f, .28f);
            }
        }
        if (dawn && crossed(t, .35f)) sound(SoundEvents.AMETHYST_BLOCK_RESONATE, 1.3f, .6f);
        if (crossed(t, impact())) {
            ApocalypseClient.triggerImpactShake(loosening() ? .55f : dawn ? .85f : 1.6f, 12);
            if (loosening()) {
                sound(SoundEvents.BELL_RESONATE, .55f, .7f);
                sound(SoundEvents.LIGHTNING_BOLT_THUNDER, .65f, .45f);
            } else if (transition) {
                sound(SoundEvents.GLASS_BREAK, .68f, .8f);
                sound(SoundEvents.BEACON_ACTIVATE, .63f, .6f);
                for (float pitch : new float[]{.72f, 1.08f})
                    sound(SoundEvents.GOAT_HORN_SOUND_VARIANTS.get(1).value(), pitch, .42f);
            } else if (dawn) {
                sound(SoundEvents.BEACON_ACTIVATE, 1.18f, .55f);
                sound(SoundEvents.TOTEM_USE, 1.1f, .42f);
            } else {
                sound(SoundEvents.CHAIN_BREAK, .65f, .7f);
                sound(SoundEvents.GLASS_BREAK, .55f, .65f);
                sound(SoundEvents.ANVIL_LAND, .5f, .55f);
                sound(SoundEvents.WARDEN_HEARTBEAT, .62f, .8f);
            }
            if (transition) {
                triggerPresetSurge(SOUL);
                triggerPresetSurge(JUDGE);
            } else triggerPresetSurge(dawn || loosening() ? SEVENTH_DAWN : SEVENTH_ASHES);
        }
        if (transition || dawn) for (int i = 0; i < 3; i++)
            if (crossed(t, (transition ? 6.15f : impact()) + .08f * i))
                sound(SoundEvents.AMETHYST_BLOCK_RESONATE, .8f * (float)Math.pow(1.25, i), .7f);
        lastCue = t;
    }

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
        if (loosening()) {
            loosen(g, t, alpha);
            if (preview) skipControl(g, mc, now, dt, alpha);
            return;
        }
        int w = g.guiWidth(), h = g.guiHeight();
        if (w <= 0 || h <= 0) return;
        float scale = Math.min(w / 360f, h / 250f);
        backdrop(g, t, alpha);
        g.pose().pushPose();
        g.pose().translate(w * .5f, h * .5f, 300);
        g.pose().scale(scale, scale, 1);
        dial(g, t, alpha);
        if (event == Event.TRANSITION) transition(g, t, alpha);
        else cycle(g, t, alpha);
        g.pose().popPose();
        bars(g, t, alpha);
        skipControl(g, mc, now, dt, alpha);
    }

    private static void skipControl(GuiGraphics g, Minecraft mc, long now, float dt, float alpha) {
        int w = g.guiWidth(), h = g.guiHeight();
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
        float fade = duel && t < impact() ? 1 - .86f * smooth((t - 1.9f) / 2.45f) : 1;
        ApocalypseBorderParticles.renderTransition(g, Minecraft.getInstance(), mask, alpha * fade);
    }

    private static void bars(GuiGraphics g, float t, float alpha) {
        int w = g.guiWidth(), h = g.guiHeight();
        try (var v = ApocalypseVector2D.begin(g, false)) {
            for (int d = -1; d <= 1; d += 2) {
                double edge = d < 0 ? 0 : h, y = edge - d * h * .09;
                int c = event == Event.CYCLE_ASHES ? 0xFF7432 : event == Event.CYCLE_DAWN
                        ? SeventhSealVoteHud.rainbow(.3f) : GOLD;
                v.quad(0, edge, w, edge, w, y, 0, y, tint(0x04040B, alpha), tint(0x0D0C16, .96f * alpha));
                v.segment(0, y, w, y, .7, tint(c, .76f * alpha));
                double x = w * (.5 + .49 * d * Math.sin(t * 1.7));
                v.glowSegment(x - 24, y, x + 24, y, 1, tint(c, .55f * alpha));
                v.radialGlow(x, y, 7, tint(c, alpha));
                v.shard(x, y, 11, 0, tint(PEARL, alpha));
            }
        }
    }

    private static void dial(GuiGraphics g, float t, float alpha) {
        int color = event == Event.TRANSITION ? SILVER : primaryColor();
        try (var v = ApocalypseVector2D.begin(g, true)) {
            for (int layer=0; layer<3; layer++) {
                double roll=layer*1.04+t*(layer==1 ? -.19 : .12);
                double tilt=.72+layer*.25+.09*Math.sin(t*.48+layer);
                double r=103-layer*11;
                int ink=tint(layer==1 ? secondaryColor() : color,alpha*.54f);
                v.tiltedRing(0,0,r,tilt,roll,2.25,0,Math.TAU,96,ink,true);
                v.tiltedTicks(0,0,r,tilt,roll,t*(layer+1)*.22,60,6,8,1.5,ink);
            }
            for (int i = 0; i < 96; i++) {
                double a = t * .063 + i * Math.PI / 48;
                double r = 32 + (i * 73 % 149);
                v.shard(r * Math.cos(a), r * .58 * Math.sin(a), 1 + i % 3, a,
                        tint(color, alpha * (.32f + .3f * Mth.sin(t * 2 + i))));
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

    private static void thrones(GuiGraphics g, float t, float alpha, boolean archive) {
        for (int i = 0; i < 4; i++) {
            float light = smooth((t - i * .39f) / .64f), a = alpha * light;
            if (a < .01f) continue;
            float u = (i - 1.5f) * 64, h = -49 + u * u * .0036f;
            float angle = (i < 2 ? i == 0 ? 3 : 5 : i == 2 ? 7 : 1) * Mth.PI / 4;
            float tx = 48 * Mth.cos(angle), ty = 48 * Mth.sin(angle);
            float p = archive ? smooth((t - 1.94f - i * .39f) / .69f) : 0;
            float fold = archive ? smooth((t-3.75f)/.6f) : 0;
            a *= 1-fold;
            if (a < .01f) continue;
            float x = Mth.lerp(p, u, tx)*(1-fold), y = (Mth.lerp(p, h, ty) - 19*Mth.sin(p*Mth.PI))*(1-fold);
            float r = (21 - 7 * p) * (.7f + .3f * light) * (1-fold);
            int color = net.minecraft.util.FastColor.ARGB32.lerp(p, ApocalypseClient.SEAL_COLORS[i], SILVER);
            boolean scorched = event == Event.CYCLE_ASHES;
            if (!archive) color = scorched ? 0xC33324 : GOLD;
            int rim = tint(archive ? SILVER : scorched ? 0xF25735 : 0xE9AF62, a);
            try (var v = ApocalypseVector2D.begin(g, false)) {
                if (p > 0 && p < 1) {
                    double px = x, py = y;
                    for (int j = 1; j <= 18; j++) {
                        float q = Mth.lerp(j / 18f, p, Math.max(0, p - .44f));
                        float nx = Mth.lerp(q, u, tx), ny = Mth.lerp(q, h, ty) - 19 * Mth.sin(q * Mth.PI);
                        float trail=a*(1-j/19f);
                        v.glowSegment(px,py,nx,ny,7,tint(color,trail*.42f));
                        v.glowSegment(px,py,nx,ny,1.7,tint(GOLD,trail));
                        if (j % 2 == 0) v.ring(nx, ny, 1.4, .55, 0, Mth.TWO_PI, 8, rim);
                        px = nx;
                        py = ny;
                    }
                }
                double height=r*(1.72-.55*p);
                v.radialGlow(x,y-height*.35,r*2.6,tint(color,a*(.52f+.14f*Mth.sin(t*2+i))));
                v.archWindow(x,y,r,height,rim,tint(color,.58f*a),tint(scorched?0x260710:0x0a0c21,a));
                for (int star=0;star<4;star++) {
                    double phase=(t*.33+star*.27+i*.18)%1;
                    float shine=a*(float)Math.sin(Math.PI*phase);
                    v.diamondStar(x+(star-1.5)*r*.49,y-height*(.59+.73*phase),1.6,2.9,0,
                            tint(PEARL,shine),tint(color,shine));
                }
            }
            flag(g, i, x, y, (1 - .23f * p)*(1-fold), a);
            if (archive) {
                var knight = ApocalypseManager.Knight.values()[i];
                String name = transitionCarriers.get(knight);
                if ((name == null || name.isBlank()) && snapshot != null) {
                    var entry = snapshot.inscription(knight);
                    if (entry != null) name = entry.carrierName();
                }
                if (name != null && !name.isBlank()) drawLabel(g, Minecraft.getInstance().font, Component.literal(name),
                        x, y + r*1.72f + 4, .85f, 59, tint(GOLD, a * (1-p)));
            }
        }
    }

    private static void transition(GuiGraphics g, float t, float alpha) {
        float old = alpha * (1 - smooth((t - impact()) / .31f));
        if (old > 0) {
            float ring = smooth((t - 1.94f) / .7f);
            try (var v = ApocalypseVector2D.begin(g, true)) {
                v.glowRing(0, 118, 167, .8, -2.27, 1.4, 72, tint(SILVER, old * (1-ring) * .65f));
                if (ring > 0) {
                    int ink = tint(SILVER, old * ring);
                    v.tiltedRing(0,0,66*ring,.72,t*.3,1.3,0,Math.TAU,72,ink,true);
                    v.tiltedRing(0,0,61*ring,-.72,-t*.3,.8,0,Math.TAU,72,ink,false);
                    for (int i = 0; i < 12; i++) {
                        double a = Math.PI * i / 6;
                        v.shard(66*ring*Math.cos(a), 66*ring*Math.sin(a), 12, a, ink);
                    }
                }
            }
            thrones(g, t, old, true);
            if (t >= 3.75f) {
                float surge = smooth((t-3.75f)/.6f);
                double halfHeight = g.guiHeight()*.5 / Math.min(g.guiWidth()/360f,g.guiHeight()/250f);
                try (var v=ApocalypseVector2D.begin(g,true)) {
                    for (int side=-1;side<=1;side+=2) {
                        int ink=tint(side<0?GOLD:RED,old);
                        v.tiltedRing(0,0,8+126*(1-surge),1.16,side*.55,2,0,Math.TAU,84,ink,true);
                        v.softLightVeil(side*12,-halfHeight*surge,side*6,halfHeight*surge,
                                21+surge*18,tint(side<0?GOLD:RED,old*.14f),ink);
                    }
                }
            }
        }
        burst(g, t - impact(), alpha);
        if (t < 4.85f) return;
        float dt = t - 4.85f, rise = smooth(dt / .94f), lift = smooth((t - 6.45f) / 1.1f);
        float scaleY = -18 + 54 * (1 - rise) - 28 * lift;
        float a = alpha * rise * (1 - .56f * lift);
        double tilt = t >= 6.15f ? 0 : .34 * Math.sin(11.424 * dt) * Math.exp(-2.7 * dt);
        float r = 76;
        try (var v = ApocalypseVector2D.begin(g, false)) {
            for (int side=-1;side<=1;side+=2) {
                v.softLightVeil(side*35,-124,side*81,97,104,tint(side<0?GOLD:RED,a*.45f),
                        tint(side<0?PEARL:BLUE,a*.015f));
            }
            v.metallicScale(0, scaleY, r, tilt, 0, tint(GOLD, a), tint(BLUE, a));
            float flash = alpha * (1 - smooth(Math.abs(t - 6.15f) / .48f));
            v.godRays(0, scaleY, 64, t, 18, tint(RED, flash));
            v.radialGlow(0, scaleY, 38, tint(GOLD, flash));
        }
        for (int d = -1; d <= 1; d += 2) {
            float u = (float)(d * r * Math.cos(tilt));
            float y = scaleY + (float)(d * r * Math.sin(tilt)) + r * .44f;
            int i = d < 0 ? 4 : 5;
            float ink = a * smooth((dt - .18f) / .56f);
            try (var v = ApocalypseVector2D.begin(g, false)) {
                if (d < 0) {
                    for (int side=-1;side<=1;side+=2)
                        v.seraphWing(u+side*7,y,56*rise,side,Math.sin(t*3),tint(GOLD,ink),tint(PEARL,ink));
                } else {
                    v.eclipseOrb(u,y,17,t,tint(0x14061a,ink),tint(RED,ink),tint(BLUE,ink));
                    for (int side=-1;side<=1;side+=2) {
                        double turn=side*t*.72, radius=28+side*3;
                        int arc=tint(side<0?0xa31532:0x3463dc,ink);
                        v.glowRing(u,y,radius,3.6,turn,Math.PI*1.28,48,arc);
                        for (int star=0;star<3;star++) {
                            double angle=turn+star*1.4;
                            v.diamondStar(u+radius*Math.cos(angle),y+radius*Math.sin(angle),2.1,3.6,angle,
                                    tint(PEARL,ink),arc);
                        }
                    }
                    v.sawGear(u,y,22,dt*.8,tint(RED,ink),tint(BLUE,ink));
                }
            }
            if (i==4) emblem(g,i,u,y,16,ink);
            flag(g, i, u, y, .64f, ink);
        }
        chapter(g, t - 6.45f, alpha, true);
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

    private static void burst(GuiGraphics g, float dt, float alpha) {
        if (dt < 0 || dt >= 2.2f) return;
        boolean dawn = event == Event.CYCLE_DAWN, ashes = event == Event.CYCLE_ASHES;
        int count = dawn ? 72 : ashes ? 54 : 48;
        float a = alpha * (1 - smooth((dt - .45f) / 1.75f));
        float flash = alpha * (1 - smooth(dt / .82f));
        try (var v = ApocalypseVector2D.begin(g, true)) {
            double scale=Math.min(g.guiWidth()/360.,g.guiHeight()/250.);
            double w=g.guiWidth()*.5/scale,h=g.guiHeight()*.5/scale;
            float shock=alpha*(1-smooth(dt/.14f));
            int veil=tint(ashes?RED:PEARL,shock*.66f);
            v.quad(-w,-h,w,-h,w,h,-w,h,veil,veil);
            v.lensFlare(0,0,w,15,tint(ashes?RED:GOLD,flash),tint(PEARL,flash));
            if (ashes) for (int i=0;i<12;i++)
                v.tiltedRing(0,0,28+dt*(60+i*5),.81,i*.13,4,i*.54+dt,.38,12,tint(i%2==0?RED:0xff7221,flash),true);
            v.godRays(0, 0, 195, dt*.4, 12, tint(primaryColor(), flash));
            v.radialGlow(0, 0, 88, tint(PEARL, flash));
            if (dawn) for (int j = 0; j < 7; j++)
                v.glowRing(0, 0, 8 + dt*(53+j*16), 3.2, 0, Mth.TWO_PI, 72,
                        tint(Mth.hsvToRgb(j/7f, .34f, 1), a));
            for (int i = 0; i < count; i++) {
                double angle = i*2.39996 + (dawn ? dt * (1 + i%4*.23) : 0);
                double r = (45 + i*31%148) * (1 - Math.exp(-dt * (dawn ? 1.6 : 3)));
                double x = r*Math.cos(angle), y = .72*r*Math.sin(angle) + (ashes ? 52 : dawn ? 13 : 6)*dt*dt;
                int ink = tint(ashes ? (i%2==0 ? 0xFF6524 : 0xB71323) : i%3==0 ? SILVER : i%3==1 ? RED : GOLD, a);
                if (dawn || !ashes && i%4==0)
                    v.feather(x,y,7+i%10,angle+dt*2,tint(dawn && i%3==0 ? Mth.hsvToRgb(i/72f,.44f,1) : GOLD,a));
                else {
                    v.glowLine(x, y, angle, -20*(1-dt*.4), 2.4, ink);
                    v.shard(x, y, 7 + i%12, angle + dt*(i%6-3), ink);
                    if (ashes) v.radialGlow(x, y, 6, tint(0xFF7722, .62f*a));
                }
            }
        }
    }

    private static void cycle(GuiGraphics g, float t, float alpha) {
        boolean dawn = event == Event.CYCLE_DAWN;
        float old = alpha * (1 - smooth((t - impact()) / .82f));
        if (old > 0) {
            drawLabel(g, Minecraft.getInstance().font, label(dawn ? "cycle_dawn.kicker" : "cycle_ashes.kicker", cycle),
                    0, -91, .93f, 290, tint(dawn ? GOLD : 0xFF8252, old));
            for (int i = 0; i < 6; i++) {
                float angle = i * Mth.TWO_PI / 6 + (dawn ? .38f*t : .03f*Mth.sin(32*t + i));
                float r = 64 + 32 * smooth((t - impact()) * 1.5f);
                emblem(g, i, r*Mth.cos(angle), r*Mth.sin(angle), 12, old * (dawn ? 1 : .54f));
            }
            float center = old * (1 - smooth((t - impact()) * 4));
            try (var v = ApocalypseVector2D.begin(g, true)) {
                v.tiltedRing(0,0,69,.98,t*.44,1.4,0,Math.TAU,80,tint(primaryColor(),old*.72f),true);
                if (dawn) {
                    v.starPolygon(0,0,42,-Math.PI/2,7,3,1.1,tint(GOLD,center));
                    for (int i=0;i<7;i++) {
                        double a=i*Math.TAU/7-Math.PI/2;
                        v.octagram(42*Math.cos(a),42*Math.sin(a),5,t,tint(PEARL,center*smooth(t*4-i)));
                    }
                } else if (t>2.4f) {
                    double x=0,y=0;
                    for (int i=1;i<=16;i++) {
                        double nx=10*Math.sin(i*13+Math.floor(t*21)),ny=-i*9;
                        v.glowSegment(x,y,nx,ny,3,tint(RED,center));
                        x=nx; y=ny;
                    }
                }
                v.radialGlow(0, 0, 59, tint(primaryColor(), center*(.45f+.15f*Mth.sin(5*t))));
                if (dawn) v.godRays(0, 0, 55, t*.3, 14, tint(PEARL, center));
            }
            if (dawn) emblem(g, 6, 0, 0, 30, center);
            else {
                g.pose().pushPose();
                g.pose().scale(1.85f, 1.85f, 1);
                try (var v = ApocalypseVector2D.begin(g, false)) {
                    SeventhSealVoteHud.lock(v, 0, 0, tint(0xA5372D, center), tint(0x170B13, center));
                    cracks(v, 7, 10 + 32*smooth((t-2.72f)*4), center*(.71f+.28f*Mth.sin(t*15)), true);
                }
                g.pose().popPose();
            }
        }
        burst(g, t - impact(), alpha);
        if (t >= 5.05f) {
            try (var v = ApocalypseVector2D.begin(g, true)) {
                v.glowRing(0, 118, 167, 1, -2.27, 1.4, 72, tint(dawn ? GOLD : RED, alpha * smooth((t-5.05f)*3)));
            }
            thrones(g, t - 5.05f, alpha, false);
            chapter(g, t - 6.85f, alpha, false);
        }
    }

    private static void chapter(GuiGraphics g, float dt, float alpha, boolean duel) {
        if (dt < 0) return;
        float a = alpha * smooth(dt * 6);
        int gold = event == Event.CYCLE_ASHES ? 0xFF8751 : GOLD;
        var font = Minecraft.getInstance().font;
        var title = duel ? label("transition") : label("cycle_heading", nextCycle);
        String sub = duel ? "transition.sub" : event == Event.CYCLE_DAWN ? "cycle_dawn.sub" : "cycle_ashes.sub";
        try (var v = ApocalypseVector2D.begin(g, false)) {
            v.lensFlare(0,20,177,7,tint(gold,.64f*a),tint(PEARL,a));
            v.beveledPlate(0,52,154,32,12,tint(gold,a),tint(0x0B0C1A,.78f*a),tint(0x17121D,.87f*a));
            for (int side=-1;side<=1;side+=2) {
                v.beveledPlate(side*151,52,8,14,7,tint(gold,a),tint(0x73452a,a),tint(0x231727,a));
                v.diamondStar(side*151,52,6,11,0,tint(PEARL,a),tint(gold,a));
            }
        }
        if (duel) drawLabel(g, font, label("act2_kicker", cycle), 0, 26, .86f, 256, tint(gold, a));
        float y = duel ? 41 : 34;
        drawLabel(g, font, title, 0, y, 1.9f, 267, tint(duel ? 0xFFF7E8 : gold, a));
        drawLabel(g, font, label(sub), 0, y+25, 1.05f, 270, tint(0xE4DEDC, a*smooth((dt-.1f)*5)));
        // 1.21.1 的裁剪框使用屏幕坐标，不跟随姿态矩阵。
        float scale = Math.min(g.guiWidth() / 360f, g.guiHeight() / 250f);
        int x = Math.round(g.guiWidth() * .5f + (300*smooth((dt-.1f)/1.45f)-150)*scale);
        int top = Math.round(g.guiHeight() * .5f + y*scale);
        for (int i=-2;i<=2;i++) {
            int left=x+Math.round(i*6*scale);
            g.enableScissor(left,top,x+Math.round((i+1)*6*scale),top+Math.round(21*scale));
            try {
                drawLabel(g,font,title,0,y,1.9f,267,tint(Mth.hsvToRgb((i+2)/6f,.38f,1),a));
            } finally {
                g.disableScissor();
            }
        }
    }

    private static void loosen(GuiGraphics g, float t, float alpha) {
        float edge = StatusBarHUD.getInstance().getOccupiedBottomEdge();
        float scale = Math.min(1, Math.min(g.guiWidth()/270f, (g.guiHeight()*.5f - edge - 10)/79f));
        if (scale <= .15f) return;
        float collision = smooth((t-.65f)/.8f);
        float flash = 1 - smooth(Math.abs(t - impact())/.57f);
        if (t >= impact()) ApocalypseBorderParticles.renderTransition(g, Minecraft.getInstance(), 1 << SEVENTH_DAWN, flash*.73f);
        g.pose().pushPose();
        g.pose().translate(g.guiWidth()*.5, edge + 34*scale, 300);
        g.pose().scale(scale, scale, 1);
        int rainbow = SeventhSealVoteHud.rainbow(.12f);
        try (var v = ApocalypseVector2D.begin(g, true)) {
            v.radialGlow(0, 0, 29, tint(PEARL, alpha*(.25f+.65f*flash)));
            v.glowRing(0, 0, 16, 1.9, t, Mth.TWO_PI, 48, tint(SILVER, alpha));
            v.starPolygon(0, 0, 14, -Mth.HALF_PI, 7, 3, 1.3, tint(0x999EB5, alpha));
            if (t < impact()) {
                v.glowRing(0, 92, 115, 2.2, -2.42, 1.7, 64, tint(SILVER, alpha*(1-collision)));
            } else {
                int c = tint(rainbow, alpha);
                v.glowSegment(4,-14,-3,-2,2.7,c);
                v.glowSegment(-3,-2,3,1,2.4,c);
                v.glowSegment(3,1,-5,14,2.7,c);
            }
        }
        if (t < impact()) for (int i = 0; i < 6; i++) {
            float q = (i < 4 ? (i-1.5f)*.52f : (i-4.5f)*.78f)*(1-collision);
            float r = i < 4 ? 115 : 81;
            emblem(g, i, r*Mth.sin(q), r*(1-Mth.cos(q)) - (i<4 ? 23 : 5)*(1-collision),
                    i < 4 ? 6 : 9, alpha*smooth((t-i*.08f)*6)*(1-collision));
        }
        if (t > impact()) {
            float a = alpha * smooth((t-impact())*4);
            double x = 114*smooth((t-impact())*4);
            try (var v = ApocalypseVector2D.begin(g, false)) {
                v.quad(-x,18,x,18,x-6,44,6-x,44,tint(0x080C20,.82f*a),tint(0x211A27,.55f*a));
                v.glowSegment(-x,18,x,18,1.8,tint(rainbow,a));
                v.radialGlow(x*(2*smooth(t-impact()-.2f)-1),18,9,tint(PEARL,a));
            }
            var font = Minecraft.getInstance().font;
            String key = "killed".equals(loosenReason) ? "loosen_judge"
                    : "timeout".equals(loosenReason) ? "loosen_timeout" : "loosen";
            drawLabel(g,font,label(key),0,21,1.07f,210,tint(PEARL,a));
            Component sub = loosenSeconds > 0
                    ? Component.translatable("message.noellesroles.apocalypse.seventh.buffer", Math.max(0, loosenSeconds - (int) t))
                    : label(key + ".sub");
            drawLabel(g,font,sub,0,33,.85f,200,tint(SILVER,a));
        }
        g.pose().popPose();
    }

    static void emblem(GuiGraphics g, int index, float x, float y, float radius, float alpha) {
        int color = index == 6 ? 0xFFF7F4FF : ApocalypseClient.SEAL_COLORS[index];
        try (var v=ApocalypseVector2D.begin(g,index!=5)) {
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
