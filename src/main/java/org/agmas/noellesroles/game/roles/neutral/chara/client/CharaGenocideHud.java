package org.agmas.noellesroles.game.roles.neutral.chara.client;

import io.wifi.starrailexpress.game.GameUtils;
import java.util.UUID;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.apocalypse.client.DualityHud;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaPackets;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaSounds;

public final class CharaGenocideHud {
    private static boolean hijack;

    public static String subtitle(boolean preview) {
        return label("sub." + (preview || viewer == 2 ? "chara" : viewer == 1 ? "judge" : "passenger")).getString();
    }

    public static int subtitleColor(boolean preview) {
        return !preview && viewer == 1 ? BLUE : -1;
    }
    private static final int RED = 0xFFFF3047, BLUE = 0xFF55E0FF;
    private static UUID owner;
    private static int viewer, initial, initialSurvivors, judges, survivors, timeTicks, ticks;
    private static long opened, fell, locked;
    private static long bonusAt;
    private static int bonusSeconds;
    private static float proximity, heartbeat, fill;

    private static Component label(String key, Object... args) {
        return CharaFont.style(Component.translatable("hud.noellesroles.chara.genocide." + key, args));
    }

    static void sound(SoundEvent event, float volume, float pitch) {
        var player = Minecraft.getInstance().player;
        if (player != null) player.playSound(event, volume, pitch);
    }

    private static int totalTicks, lastBeat = 11;
    private static long lastTickMs, lastFrame, pulseAt;
    private static boolean secondPulse, echo;
    private static float strength, severity, near, motion, invertPulse, yaw, pitch;
    static float fadeStep;

    static UUID owner() { return owner; }
    static float shaderStrength() { return strength; }
    static float shaderTier() { return severity; }
    static float shaderProximity() { return near; }
    static float shaderMotion() { return motion; }
    static float shaderInvert() {
        return CharaClientConfig.full() ? invertPulse * (float) Math.pow(.5, (Util.getMillis() - pulseAt) / 130.0) : 0;
    }

    public static void triggerInvert(float value) {
        if (!CharaClientConfig.full()) return;
        invertPulse = Mth.clamp(Math.max(shaderInvert(), value), 0, 1);
        pulseAt = Util.getMillis();
    }

    static boolean isLastJudgeLocal() {
        return viewer == 1 && judges == 1;
    }

    static void frame(boolean active) {
        if (!active && strength <= .001F && shaderInvert() <= .005F) return;
        var mc = Minecraft.getInstance();
        long now = Util.getMillis();
        long dt = lastFrame == 0 ? 16 : Mth.clamp(now - lastFrame, 1L, 100L);
        var camera = mc.gameRenderer.getMainCamera();
        float turn = lastFrame == 0 ? 0 : (Math.abs(Mth.wrapDegrees(camera.getYRot() - yaw))
                + Math.abs(camera.getXRot() - pitch)) * 4 / dt;
        yaw = camera.getYRot();
        pitch = camera.getXRot();
        lastFrame = now;
        fadeStep = 1 - (float) Math.exp(-dt / 125.0);
        float target = active && CharaClientConfig.enabled() ? (CharaClientConfig.full() ? 1 : .55F) : 0;
        strength += (target - strength) * fadeStep;
        severity += ((tier() == 3 ? 1F : tier() == 2 ? .62F : .25F) - severity) * fadeStep;
        near += (proximity - near) * fadeStep;
        float speed = mc.player == null ? 0 : (float) mc.player.getDeltaMovement().horizontalDistance() * 3;
        motion += (Math.min(1, turn + speed) - motion) * fadeStep;
        if (secondPulse && now - opened >= 170) {
            secondPulse = false;
            if (now - opened < 400) triggerInvert(.75F);
        }
    }

    static void clear(boolean immediate) {
        if (immediate) strength = severity = motion = near = 0;
        secondPulse = echo = false;
        lastBeat = 11;
        lastFrame = 0;
        invertPulse = 0;
        owner = null;
        opened = fell = locked = 0;
        hijack = false;
        bonusAt = bonusSeconds = 0;
        proximity = heartbeat = fill = 0;
        ticks = 0;
    }

    static void lock() {
        locked = Util.getMillis();
        sound(CharaSounds.JUDGE_EYEFLASH, .35F, .72F);
    }

    static void update(CompoundTag tag) {
        owner = tag.getUUID("owner");
        viewer = tag.getInt("viewer");
        initial = tag.getInt("initial");
        initialSurvivors = tag.getInt("initialSurvivors");
        judges = tag.getInt("judges");
        survivors = tag.getInt("survivors");
        setTime(Math.max(0, tag.getInt("time")));
        totalTicks = tag.getInt("duration");
        int bonus = tag.getInt("bonus");
        if (bonus > 0) {
            bonusAt = Util.getMillis();
            bonusSeconds = bonus;
        }
        switch (tag.getString("judgement")) {
            case "start" -> {
                opened = Util.getMillis();
                hijack = tag.getBoolean("hijack");
                fill = balance();
                if (!hijack) {
                    triggerInvert(1);
                    secondPulse = true;
                    sound(CharaSounds.JUDGE_ALARM, .9F, 1);
                    sound(CharaSounds.HEAVY_DAMAGE, .65F, 1);
                    sound(SoundEvents.BELL_RESONATE, .5F, .62F);
                }
                var pos = new Vec3(tag.getDouble("x"), tag.getDouble("y"), tag.getDouble("z"));
                CharaWorldEffectsRenderer.add(new CharaPackets.WorldFx(CharaPackets.FxType.RIFT, pos));
            }
            case "fell" -> {
                fell = Util.getMillis();
                triggerInvert(.88F);
                echo = true;
                sound(CharaSounds.HEART_SHATTER, .52F, .78F);
            }
        }
    }

    private static float balance() {
        int total = Math.max(1, initial * 2 + Math.max(initialSurvivors, survivors));
        return Mth.clamp(1F - (float) (judges * 2 + survivors) / total, .08F, 1F);
    }

    private static void setTime(int value) {
        timeTicks = value;
        lastTickMs = Util.getMillis();
        int seconds = (value + 19) / 20;
        if (seconds > 10) lastBeat = 11;
        if (seconds > 0 && seconds < lastBeat && CharaEffects.isGenocideActive()) {
            lastBeat = seconds;
            triggerInvert(.42F);
            sound(SoundEvents.WARDEN_HEARTBEAT, .65F, 1);
            sound(CharaSounds.UI_HOVER, .22F, 1.2F);
        }
    }

    static int tier() {
        return judges <= 1 || timeTicks <= 600 ? 3 : judges < initial ? 2 : 1;
    }

    private static boolean timerPaused(Minecraft mc) {
        return io.wifi.starrailexpress.cca.SREGameTimeComponent.KEY.get(mc.level).isTimeFrozen()
                || pro.fazeclan.river.stupid_express.modifier.refugee.cca.RefugeeComponent.KEY.get(mc.level).isAnyRevivals;
    }

    static void tick() {
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || owner == null) return;
        if (mc.isPaused()) return;
        if (!timerPaused(mc))
            setTime(Math.max(0, timeTicks - 1));
        if (echo && Util.getMillis() - fell >= 150) {
            echo = false;
            sound(CharaSounds.HEART_SHATTER, .24F, .6F);
        }
        fill += (balance() - fill) * .22F;
        proximity = 0;
        if (!CharaClientConfig.enabled()) return;
        if (++ticks % (10 - tier() * 2) == 0)
            CharaWorldEffectsRenderer.ember(mc.player.position(), judges > 0 && mc.level.random.nextInt(6) == 0);
        var target = mc.level.getPlayerByUUID(owner);
        if (target != null && target != mc.player && GameUtils.isPlayerAliveAndSurvival(mc.player)
                && mc.player.distanceToSqr(target) <= 144 && !DualityHud.blocked(target) && !target.isInvisibleTo(mc.player)) {
            proximity = Mth.clamp((12 - mc.player.distanceTo(target)) / 9F, 0, 1);
            heartbeat += 1F / (80 - 56 * proximity);
            if (heartbeat >= 1) {
                sound(SoundEvents.WARDEN_HEARTBEAT, .22F + proximity * .4F, .9F);
                heartbeat -= 1;
            }
        } else heartbeat = 0;
    }

    static int alpha() {
        if (!CharaClientConfig.enabled()) return 0;
        double wave = Math.sin(Util.getMillis() * (.002 + tier() * .001 + proximity * .004));
        int value = (int) (32 + tier() * 24 + proximity * 84 + wave * (10 + tier() * 4));
        return CharaClientConfig.full() ? value : value / 2;
    }

    private static boolean recent(long at, int duration) {
        return at != 0 && Util.getMillis() - at < duration;
    }

    static int bottom() {
        int extra = recent(locked, 1400) ? 20 : 0;
        int logical = recent(fell, 2600) ? 56 + extra : recent(opened, 3800) ? 81 + extra : 33 + extra;
        return (int) Math.ceil(logical * Math.min(1F, (Minecraft.getInstance().getWindow().getGuiScaledWidth() - 8) / 280F));
    }

    static float shake() {
        if (recent(fell, 220)) return .75F * (1 - (Util.getMillis() - fell) / 220F);
        return !hijack && recent(opened, 500) ? 1.6F * (1 - (Util.getMillis() - opened) / 500F) : 0;
    }

    private static void box(GuiGraphics g, int x, int y, int w, int h, int color) {
        g.fill(x, y, x + w, y + h, color);
        g.fill(x + 2, y + 2, x + w - 2, y + h - 2, 0xFF000000);
    }

    private static String twoDigits(int value) {
        return value < 10 ? "0" + value : Integer.toString(value);
    }

    static void render(GuiGraphics g) {
        var mc = Minecraft.getInstance();
        int cx = g.guiWidth() / 2, cy = g.guiHeight() / 2;
        long now = Util.getMillis(), age = now - opened;
        boolean pressure = tier() == 3;
        if (!hijack && recent(opened, 340) && CharaClientConfig.enabled()) {
            float progress = age / 340F;
            if (CharaClientConfig.full()) CharaEffects.slash(g, progress);
            int flash = (int) ((1 - progress) * (CharaClientConfig.full() ? 82 : 28)) << 24 | 0xFF1028;
            g.fillGradient(0, 0, g.guiWidth(), cy, 0x00FF1028, flash);
            g.fillGradient(0, cy, g.guiWidth(), g.guiHeight(), flash, 0x00FF1028);
        }
        float barScale = Math.min(1F, (g.guiWidth() - 8) / 280F);
        int jitterX = pressure && CharaClientConfig.full() ? (int) (now / 90 % 3) - 1 : 0;
        g.pose().pushPose();
        g.pose().translate((g.guiWidth() - 280 * barScale) / 2F + jitterX, 0, 0);
        g.pose().scale(barScale, barScale, 1);
        cx = 140;
        int x = 0;
        box(g, x, 8, 280, 23, pressure ? RED : -1);
        CharaFont.fit(g, label("bar_left").getString(), x + 7, 13, 94, RED, false);
        boolean bonus = recent(bonusAt, 1300) && bonusSeconds > 0;
        int rightWidth = bonus ? 72 : 98;
        CharaFont.fit(g, label("bar_right", judges, survivors).getString(), x + 273 - rightWidth, 13, rightWidth, BLUE, true);
        boolean finalTen = timeTicks <= 200;
        int sec = finalTen ? timeTicks / 20 : (timeTicks + 19) / 20;
        String digits = twoDigits(sec / 60) + ":" + twoDigits(sec % 60);
        long offset = mc.isPaused() || timerPaused(mc)
                ? 0 : Math.clamp(now - lastTickMs, 0L, 49L);
        float remaining = Math.max(0, timeTicks - offset / 50F);
        if (finalTen) {
            long tenths = Math.max(0, timeTicks * 50L - offset + 50) / 100;
            digits = "00:" + twoDigits((int) tenths / 10) + "." + tenths % 10;
        }
        float pulse = (float) (.5 + .5 * Math.cos(now * .012));
        int hot = net.minecraft.util.FastColor.ARGB32.lerp(pulse * (finalTen ? .94F : .22F), RED, -1);
        float scale = finalTen ? 1.35F : 1.15F;
        g.pose().pushPose();
        g.pose().translate(x + 140, finalTen ? 11 : 12, 0);
        g.pose().scale(scale, scale, 1);
        g.drawCenteredString(mc.font, CharaFont.style(Component.literal(digits)), 0, 0, timeTicks > 600 ? -1 : hot);
        g.pose().popPose();
        int split = x + 2 + Math.round(276 * fill);
        g.fill(x + 2, 24, split, 25, RED);
        g.fill(split, 24, x + 278, 25, BLUE);
        float ratio = Mth.clamp(remaining / Math.max(1, totalTicks), 0, 1);
        g.fill(x + 2, 26, x + 2 + Math.round(276 * ratio), 29, timeTicks > 600 ? 0xFFFFF2CA : hot);
        if (bonus) g.drawString(mc.font, label("time_bonus", bonusSeconds), cx + 34, 12 - (int) ((now - bonusAt) / 160), RED);
        if (recent(locked, 1400)) {
            var text = label("locked_on");
            int tw = Math.min(280, mc.font.width(text) + 10);
            box(g, cx - tw / 2, 34, tw, 17, RED);
            CharaFont.fit(g, text.getString(), cx - tw / 2 + 5, 39, tw - 10, BLUE, false);
        }
        int extra = recent(locked, 1400) ? 20 : 0;
        g.pose().pushPose();
        g.pose().translate(0, extra, 0);
        if (recent(fell, 2600) && !org.agmas.noellesroles.client.transition.LooseEndCinematicClient.hijackBannerVisible()) {
            var alert = judges == 0 ? label("no_judges", survivors) : judges == 1 ? label("last_judge") : label("judge_fell", judges);
            int w = Math.min(280, mc.font.width(alert) + 18);
            box(g, cx - w / 2, 38, w, 16, RED);
            CharaFont.fit(g, alert.getString(), cx - w / 2 + 9, 42, w - 18, RED, false);
        } else if (recent(opened, 3800) && age >= (hijack ? 1050 : 180)
                && !org.agmas.noellesroles.client.transition.LooseEndCinematicClient.hijackBannerVisible()) {
            int w = 280;
            box(g, cx - w / 2, 40, w, 39, hijack ? RED : -1);
            int line = (int) (w * (.5 + .46 * Math.sin(age * .004)));
            g.fill(cx - w / 2, 40, cx - w / 2 + line, 42, RED);
            g.fill(cx - w / 2 + line, 77, cx + w / 2, 79, RED);
            g.pose().pushPose();
            g.pose().translate(cx, 45, 0);
            float ease = Math.max(0, 1 - (age - 180) / 140F);
            float slam = 1.45F + .3F * ease * ease;
            g.pose().scale(slam, slam, 1);
            var title = label("title");
            int jitter = age < 750 && CharaClientConfig.full() ? (int) (now / 45 % 3) - 1 : 0;
            g.drawCenteredString(mc.font, title, jitter + 1, 0, RED);
            g.drawCenteredString(mc.font, title, -jitter, 0, -1);
            g.pose().popPose();
            var sub = CharaFont.text(subtitle(false));
            int width = Math.min(w - 12, mc.font.width(sub));
            CharaFont.fit(g, sub.getString(), cx - width / 2, 65, width, viewer == 1 ? BLUE : -1, false);
        }
        g.pose().popPose();
        g.pose().popPose();
        beacons(g, mc);
    }

    private static void beacons(GuiGraphics g, Minecraft mc) {
        if (mc.level == null || mc.player == null || !GameUtils.isPlayerAliveAndSurvival(mc.player)) return;
        if (org.agmas.noellesroles.client.StormClient.blocksSight()
                || io.wifi.starrailexpress.client.SREClient.getDeathPenaltyType(mc.player) != 0) return;
        var camera = mc.gameRenderer.getMainCamera();
        int w = g.guiWidth(), h = g.guiHeight();
        for (var e : CharaHud.vision.values()) {
            if (!e.distant()) continue;
            var target = mc.level.getPlayerByUUID(e.id());
            if (target != null && (DualityHud.blocked(target) || target.isInvisibleTo(mc.player)
                    || !GameUtils.isPlayerAliveAndSurvival(target))) continue;
            var offset = new Vec3(e.x(), e.y(), e.z()).subtract(camera.getPosition());
            double yaw = Mth.wrapDegrees(Math.toDegrees(Math.atan2(-offset.x, offset.z)) - camera.getYRot());
            double pitch = -Math.toDegrees(Math.atan2(offset.y, offset.horizontalDistance())) - camera.getXRot();
            if (target != null && offset.lengthSqr() <= 400 && Math.abs(yaw) < 50 && Math.abs(pitch) < 35) continue;
            int x = (int) Mth.clamp(w * (.5 + yaw / 100), 18, w - 18);
            int y = (int) Mth.clamp(h * (.53 + pitch / 100), Math.max(bottom() + 8, h * .36), h * .72);
            if (Math.abs(x - w / 2) < 22 && Math.abs(y - h / 2) < 24) y = h / 2 + 24;
            // 为 Chara 底部操作提示和右侧技能卡预留距离文字的高度。
            if (viewer == 2 && CharaHud.visible()) {
                int ceiling = h - CharaHud.CARD_TOP - mc.font.lineHeight - 8;
                if (ceiling < bottom() + 8) continue;
                y = Math.min(y, ceiling);
                if (Math.abs(x - w / 2) < 22 && Math.abs(y - h / 2) < 24) x = w / 2 + (x < w / 2 ? -32 : 32);
            }
            (e.blueIcon() ? CharaSprite.HEART_BLUE : CharaSprite.HEART).draw(g, 0, x, y, .55F);
            g.drawCenteredString(mc.font, label("distant", Math.round(offset.length())), x, y + 6, e.blueIcon() ? BLUE : RED);
        }
    }
}
