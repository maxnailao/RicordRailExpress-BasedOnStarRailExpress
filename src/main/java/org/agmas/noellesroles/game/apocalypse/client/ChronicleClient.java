package org.agmas.noellesroles.game.apocalypse.client;

import io.wifi.starrailexpress.client.StatusBarHUD;
import io.wifi.starrailexpress.client.gui.settlement.RoundSettlementClient;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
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
    private static long started;
    private static int impacts;
    private static boolean horn;
    static final int SILVER = 0xFFD8DCE6;
    static final int DARK = 0xFF8C93A3;
    static final int BLUE = 0xFF2E7BFF;

    private ChronicleClient() {}

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(ApocalypseChronicleSyncPayload.ID,
                (packet, context) -> accept(context.client(), packet));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> useLevel(null));
        ClientTickEvents.END_CLIENT_TICK.register(client -> useLevel(client.level));
        HudRenderCallback.EVENT.register((g, delta) -> {
            if (Minecraft.getInstance().screen == null) render(g);
        });
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) ->
                ScreenEvents.afterRender(screen).register((current, g, mx, my, partial) -> render(g)));
    }

    private static void useLevel(ClientLevel next) {
        if (level == next) return;
        level = next;
        snapshot = null;
        event = null;
        DualityHud.clear();
    }

    private static void accept(Minecraft client, ApocalypseChronicleSyncPayload packet) {
        useLevel(client.level);
        if (packet.event() == Event.CLEAR) SeventhSealVoteHud.clear();
        if (packet.event() == Event.DAWN || packet.event() == Event.ASHES || packet.event() == Event.SILENCE) {
            SeventhSealVoteHud.preview(packet.event());
            return;
        }
        if (packet.event() == Event.DUALITY) {
            DualityHud.accept(client, packet.snapshot());
            return;
        }
        if (packet.event() == Event.SYNC) {
            snapshot = ApocalypseChronicleSavedData.decode(packet.snapshot());
            return;
        }
        event = packet.event() == Event.CLEAR ? null : packet.event();
        started = 0;
        impacts = 0;
        horn = false;
        if (event == Event.OMEN) {
            started = Util.getMillis();
            sound(SoundEvents.RAID_HORN.value(), 0.6F, 0.35F);
        }
    }

    private static void sound(SoundEvent sound, float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
    }

    static Component label(String key, Object... args) {
        return Component.translatable("message.noellesroles.apocalypse.chronicle." + key, args);
    }

    public static float omenStrength() {
        if (event != Event.OMEN || level != Minecraft.getInstance().level) return 0;
        float t = (Util.getMillis() - started) / 1000F;
        return 0.25F * smooth(t < 1.2F ? t / 1.2F : (2.5F - t) / 1.3F);
    }

    private static float smooth(float t) {
        t = Mth.clamp(t, 0F, 1F);
        return t * t * (3 - 2 * t);
    }

    private static void render(GuiGraphics g) {
        var client = Minecraft.getInstance();
        if (event == null || level == null || level != client.level) return;
        long now = Util.getMillis();
        if (started == 0) {
            if (RoundSettlementClient.isHandlingCurrentEnd()) return;
            started = now;
            sound(SoundEvents.BELL_RESONATE, 0.55F, 0.65F);
        }
        float t = (now - started) / 1000F;
        if (event == Event.OMEN) {
            if (t >= 2.5F) {
                event = null;
                return;
            }
            for (int i = 0; i < 8; i++) {
                float x = 5 + i * 13 % 17 + 3 * Mth.sin(t + i);
                float y = g.guiHeight() * ((i / 2 + 0.6F) / 4F) - 9 * t;
                diamond(g, i % 2 == 0 ? x : g.guiWidth() - x, y, 1.2F, t + i,
                        tint(i % 2 == 0 ? 0xF4C860 : 0xC81E32, omenStrength() * 3));
            }
            return;
        }
        if (t >= 6.5F) {
            event = null;
            return;
        }
        while (impacts < 4 && t >= 1.9F + impacts * 0.3F) {
            sound(SoundEvents.DEEPSLATE_PLACE, 0.6F, 0.7F);
            impacts++;
        }
        if (!horn && t >= 2.8F) {
            horn = true;
            sound(SoundEvents.RAID_HORN.value(), 0.8F, 0.75F);
        }
        var pose = g.pose();
        pose.pushPose();
        float scale = Math.min(g.guiWidth() / 320F, g.guiHeight() / 235F);
        float y = Math.max(StatusBarHUD.getInstance().getOccupiedBottomEdge() + 56 * scale, g.guiHeight() * 0.34F);
        pose.translate(g.guiWidth() / 2F, y, 300);
        pose.scale(scale, scale, 1);
        float alpha = smooth(t * 4) * smooth((6.5F - t) / 0.8F);
        float rise = smooth((t - 2.8F) / 1.8F);
        if (event == Event.TRANSITION) transition(g, t, alpha, rise);
        else cycle(g, t, alpha, rise);
        String key = event == Event.TRANSITION ? "transition" : "cycle";
        float title = alpha * smooth((t - 4.6F) / 0.35F);
        drawLabel(g, client.font, label(key), 0, 42, 1.55F, 290, tint(SILVER, title));
        drawLabel(g, client.font, label(key + ".sub"), 0, 62, 1, 285, tint(0xB4BDD0, title));
        pose.popPose();
    }

    private static void transition(GuiGraphics g, float t, float alpha, float rise) {
        float stone = alpha * smooth((t - 1.2F) * 3);
        for (int i = 0; i < 40; i++) {
            float a = i * Mth.TWO_PI / 40, b = a + 0.146F;
            float shift = (i < 10 || i >= 30 ? 1 : -1) * rise * 24;
            line(g, shift + 54 * Mth.cos(a), 10 + 17 * Mth.sin(a), shift + 54 * Mth.cos(b),
                    10 + 17 * Mth.sin(b), 4, tint(i % 2 == 0 ? 0x393846 : 0x454654, stone));
            line(g, shift + 54 * Mth.cos(a), 8 + 17 * Mth.sin(a), shift + 54 * Mth.cos(b),
                    8 + 17 * Mth.sin(b), 1, tint(DARK, stone));
        }
        for (int i = 0; i < 4; i++) {
            float light = smooth((t - 0.25F * i) / 0.45F);
            float down = smooth((t - 1.2F - 0.3F * i) / 0.7F);
            float x = (i - 1.5F) * 30 + Math.signum(i - 1.5F) * rise * 24;
            float y = Mth.lerp(down, 3 - 31 * light, i == 0 || i == 3 ? 18 : 25);
            int color = net.minecraft.util.FastColor.ARGB32.lerp(down, ApocalypseClient.SEAL_COLORS[i], SILVER);
            diamond(g, x, y, 7 - down * 3, Mth.PI / 4, tint(color, alpha * light));
            diamond(g, x, y, 3 - down, Mth.PI / 4, tint(0x24222D, alpha * light));
        }
        if (rise <= 0) return;
        float swing = 10 * Mth.sin((t - 2.8F) * 4 * Mth.PI / 1.8F) * (1 - rise);
        float y = 9 - 29 * rise;
        line(g, -36, y + swing, 36, y - swing, 1, tint(SILVER, alpha * rise));
        line(g, 0, y - 5, 0, y + 12, 1, tint(SILVER, alpha * rise));
        diamond(g, 0, y, 3, Mth.PI / 4, tint(SILVER, alpha * rise));
        emblem(g, 4, -55, y + swing, 17, alpha * rise);
        emblem(g, 5, 55, y - swing, 17, alpha * rise);
    }

    private static void cycle(GuiGraphics g, float t, float alpha, float rise) {
        for (int i = 0; i < 6; i++) {
            float a = Mth.TWO_PI * i / 6;
            emblem(g, i, 60 * Mth.cos(a), 33 * Mth.sin(a), 10, alpha * (1 - smooth((t - 1.2F) / 1.6F)));
        }
        float split = smooth((t - 2.4F) / 1.1F);
        emblem(g, 6, 0, 0, 18, alpha * (1 - split));
        for (int i = 0; i < 7; i++) {
            float a = Mth.TWO_PI * i / 7;
            diamond(g, 52 * split * Mth.cos(a), 42 * split * Mth.sin(a), 3, a + t,
                    tint(0xF7F4FF, alpha * 4 * split * (1 - split)));
        }
        for (int i = 0; i < 4; i++) emblem(g, i, (i - 1.5F) * 33, 0, 12, alpha * rise);
    }

    static void emblem(GuiGraphics g, int index, float x, float y, float radius, float alpha) {
        int color = index == 6 ? 0xFFF7F4FF : ApocalypseClient.SEAL_COLORS[index];
        if (index < 4) {
            diamond(g, x, y, radius * 0.7F, Mth.PI / 4, tint(color, alpha));
            diamond(g, x, y, radius * 0.37F, Mth.PI / 4, tint(0x151524, alpha));
            return;
        }
        int n = index == 5 ? 24 : index == 4 ? 16 : 14;
        for (int i = 0; i < n; i++) {
            float a = Mth.TWO_PI * i / n - Mth.HALF_PI, b = a + Mth.TWO_PI / n;
            float inner = radius * (index == 5 ? 0.74F : 0.43F);
            float r = i % 2 == 0 ? radius : inner, s = i % 2 == 0 ? inner : radius;
            line(g, x + r * Mth.cos(a), y + r * Mth.sin(a), x + s * Mth.cos(b), y + s * Mth.sin(b),
                    1, tint(index == 5 && i >= 12 ? BLUE : color, alpha));
        }
    }
}
