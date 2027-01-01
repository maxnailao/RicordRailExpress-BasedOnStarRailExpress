package org.agmas.noellesroles.game.roles.neutral.chara.client;

import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.game.GameUtils;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.client.StormClient;
import org.agmas.noellesroles.game.apocalypse.client.DualityHud;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaPackets;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaSounds;
import org.jetbrains.annotations.Nullable;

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
    private static float previousProximity, proximity, heartbeat, fill;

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
    private static float breathPhase;
    static float fadeStep;

    static UUID owner() { return owner; }
    static float shaderStrength() { return strength; }
    static float shaderTier() { return severity; }
    static float shaderProximity() { return near; }
    static float shaderBreath() { return 0.5F + 0.5F * Mth.sin(breathPhase); }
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

    private static float sampleProximity(Minecraft mc) {
        if (owner.equals(mc.player.getUUID()) || !GameUtils.isPlayerAliveAndSurvival(mc.player)) return 0;
        var target = mc.level.getPlayerByUUID(owner);
        if (target == null || mc.player.distanceToSqr(target) >= 144
                || DualityHud.blocked(target) || target.isInvisibleTo(mc.player)) return 0;
        return Mth.clamp((12F - mc.player.distanceTo(target)) / 9F, 0F, 1F);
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
        // 玩家查找和可见性判定每刻做一次，渲染帧只插值，避免高帧率下重复遍历玩家。
        float targetNear = target > 0
                ? Mth.lerp(mc.getTimer().getGameTimeDeltaPartialTick(false), previousProximity, proximity) : 0F;
        float nearStep = 1F - (float) Math.exp(-dt / 210.0);
        near += (targetNear - near) * nearStep;
        breathPhase = (breathPhase + (dt * 0.001F) * (2.1F + tier() * 0.35F + near * 1.15F))
                % ((float) (Math.PI * 2.0));
        float speed = mc.player == null ? 0 : (float) mc.player.getDeltaMovement().horizontalDistance() * 3;
        motion += (Math.min(1, turn + speed) - motion) * fadeStep;
        if (secondPulse && now - opened >= 170) {
            secondPulse = false;
            if (now - opened < 400) triggerInvert(.75F);
        }
    }

    static void clear(boolean immediate) {
        if (immediate) strength = severity = motion = near = breathPhase = 0F;
        secondPulse = echo = false;
        lastBeat = 11;
        lastFrame = 0;
        invertPulse = 0;
        owner = null;
        opened = fell = locked = 0;
        hijack = false;
        bonusAt = bonusSeconds = 0;
        previousProximity = proximity = heartbeat = fill = 0;
        ticks = 0;
    }

    static void lock() {
        locked = Util.getMillis();
        sound(CharaSounds.JUDGE_EYEFLASH, .35F, .72F);
    }

    static void update(CompoundTag tag) {
        CharaAfterlife.progress(tag);
        owner = tag.getUUID("owner");
        viewer = tag.getInt("viewer");
        initial = tag.getInt("initial");
        initialSurvivors = tag.getInt("initialSurvivors");
        judges = tag.getInt("judges");
        survivors = tag.getInt("survivors");
        setTime(Math.max(0, tag.getInt("time")));
        totalTicks = tag.getInt("duration");
        if (CharaAfterlife.active()) return;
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
        if (seconds > 0 && seconds < lastBeat && !CharaAfterlife.active() && CharaEffects.isGenocideActive()) {
            lastBeat = seconds;
            triggerInvert(.42F);
            sound(SoundEvents.WARDEN_HEARTBEAT, .65F, 1);
            sound(CharaSounds.UI_HOVER, .22F, 1.2F);
        }
    }

    static int secondsLeft() { return (timeTicks + 19) / 20; }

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
        if (CharaAfterlife.active()) return;
        if (echo && Util.getMillis() - fell >= 150) {
            echo = false;
            sound(CharaSounds.HEART_SHATTER, .24F, .6F);
        }
        fill += (balance() - fill) * .22F;
        if (!CharaClientConfig.enabled()) {
            previousProximity = proximity = heartbeat = 0;
            return;
        }
        if (++ticks % (10 - tier() * 2) == 0)
            CharaWorldEffectsRenderer.ember(mc.player.position(), judges > 0 && mc.level.random.nextInt(6) == 0);
        previousProximity = proximity;
        proximity = sampleProximity(mc);
        if (proximity > 0) {
            heartbeat += 1F / (80 - 56 * near);
            if (heartbeat >= 1) {
                sound(SoundEvents.WARDEN_HEARTBEAT, .22F + near * .4F, .9F);
                heartbeat -= 1;
            }
        } else heartbeat = 0;
    }

    static int alpha() {
        if (!CharaClientConfig.enabled()) return 0;
        int value = (int) (32 + tier() * 24 + near * 84 + Mth.sin(breathPhase) * (10 + tier() * 4));
        return CharaClientConfig.full() ? value : value / 2;
    }

    private static boolean recent(long at, int duration) {
        return at != 0 && Util.getMillis() - at < duration;
    }

    private static int compassOffset() { return viewer == 2 ? 14 : 0; }

    static int bottom() {
        int compass = compassOffset();
        int extra = recent(locked, 1400) ? 20 : 0;
        int logical = (recent(fell, 2600) ? 56 : recent(opened, 3800) ? 81 : 33) + compass + extra;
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

    static void render(GuiGraphics g, float partialTick) {
        var mc = Minecraft.getInstance();
        var tracking = resolveTargets(mc, partialTick);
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
        if (viewer == 2) renderCompassStrip(g, mc, tracking);
        if (recent(locked, 1400)) {
            var text = label("locked_on");
            int tw = Math.min(280, mc.font.width(text) + 10);
            box(g, cx - tw / 2, 34 + compassOffset(), tw, 17, RED);
            CharaFont.fit(g, text.getString(), cx - tw / 2 + 5, 39 + compassOffset(), tw - 10, BLUE, false);
        }
        int extra = recent(locked, 1400) ? 20 : 0;
        g.pose().pushPose();
        g.pose().translate(0, compassOffset() + extra, 0);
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
        beacons(g, mc, tracking, false);
    }

    static void renderPreGenocideBeacons(GuiGraphics g, float partialTick) {
        var mc = Minecraft.getInstance();
        var tracking = resolveTargets(mc, partialTick);
        if (tracking.instinct) beacons(g, mc, tracking, true);
    }

    private record TrackTarget(CharaPackets.Entry entry, Vec3 pos, @Nullable Player player, double distSq, double dy) {}
    private record Tracking(boolean instinct, boolean obscured, List<TrackTarget> targets) {}

    private static final Comparator<TrackTarget> NEAREST = Comparator.comparingDouble(TrackTarget::distSq)
            .thenComparing(target -> !target.entry.blueIcon())
            .thenComparing(target -> !target.entry.priority())
            .thenComparing(target -> target.entry.id());

    private static Tracking resolveTargets(Minecraft mc, float partialTick) {
        if (mc.level == null || mc.player == null || !GameUtils.isPlayerAliveAndSurvival(mc.player)
                || StormClient.blocksSight() || SREClient.getDeathPenaltyType(mc.player) != 0)
            return new Tracking(false, true, List.of());
        boolean instinct = SREClient.isInstinctEnabled();
        var selfCenter = mc.player.getPosition(partialTick).add(0, mc.player.getBbHeight() * .55, 0);
        var targets = new ArrayList<TrackTarget>();
        for (var entry : CharaHud.vision.values()) {
            if (!entry.distant() || entry.instinctOnly() && !instinct) continue;
            var target = mc.level.getPlayerByUUID(entry.id());
            if (target != null && (DualityHud.blocked(target) || !GameUtils.isPlayerAliveAndSurvival(target)
                    || target.isInvisibleTo(mc.player) && !CharaEffects.isGenocideOwner(mc.player.getUUID()))) continue;
            var pos = target == null ? new Vec3(entry.x(), entry.y(), entry.z())
                    : target.getPosition(partialTick).add(0, target.getBbHeight() * .55, 0);
            targets.add(new TrackTarget(entry, pos, target, pos.distanceToSqr(selfCenter), pos.y - selfCenter.y));
        }
        return new Tracking(instinct, false, targets);
    }

    private static void renderCompassStrip(GuiGraphics g, Minecraft mc, Tracking tracking) {
        g.fill(0, 33, 280, 45, 0xD8000000);
        var nearest = tracking.targets.stream().min(NEAREST).orElse(null);
        if (nearest == null) {
            g.renderOutline(0, 33, 280, 12, 0xFF8C1D2C);
            var status = label(tracking.obscured ? "compass.obscured" : "compass.scanning");
            g.drawCenteredString(mc.font, status, 140, 35, 0xFFBC5967);
            return;
        }
        boolean judge = nearest.entry.blueIcon();
        int accent = judge ? BLUE : nearest.entry.priority() ? 0xFFFFD84D : RED;
        int border = tracking.instinct ? accent : judge ? 0xFF347C98 : 0xFF8C1D2C;
        g.renderOutline(0, 33, 280, 12, border);
        (judge ? CharaSprite.HEART_BLUE : CharaSprite.HEART).draw(g, 0, 10, 39, .40F);
        var tag = label(judge ? "compass.judge" : nearest.entry.priority() ? "compass.marked" : "compass.prey");
        CharaFont.fit(g, tag.getString(), 17, 35, 72, accent, false);

        var camera = mc.gameRenderer.getMainCamera();
        var delta = nearest.pos.subtract(camera.getPosition());
        double relYaw = Mth.wrapDegrees(Math.toDegrees(Math.atan2(-delta.x, delta.z)) - camera.getYRot());
        int dir = Math.floorMod((int) Math.round(relYaw / 45.0), 8);
        boolean behind = Math.abs(relYaw) > 110.0;
        long meters = Math.round(Math.sqrt(nearest.distSq));
        String centerStr = meters + "m" + (behind ? " · " + label("compass.rear").getString() : "");
        int width = 10 + Math.min(92, mc.font.width(CharaFont.text(centerStr)));
        int startX = Mth.clamp(144 - width / 2, 96, 198 - width);
        boolean flash = behind && CharaClientConfig.full() && ((Util.getMillis() / 220) & 1) == 0;
        CharaFont.arrow(g, startX + 4, 39, dir, flash ? 0xFFFFD84D : accent);
        CharaFont.fit(g, centerStr, startX + 10, 35, 92, behind ? 0xFFFF8894 : -1, false);

        int floor = nearest.dy >= 2.5 ? 1 : nearest.dy <= -2.5 ? -1 : 0;
        if (floor == 0) {
            CharaFont.fit(g, "· " + label("compass.level").getString(), 200, 35, 75, 0xFFCFC8C8, true);
        } else {
            var floorText = label(floor > 0 ? "compass.up" : "compass.down");
            int triX = 275 - Math.min(67, mc.font.width(floorText)) - 5;
            CharaFont.triangle(g, triX, 39, floor > 0, accent);
            CharaFont.fit(g, floorText.getString(), 208, 35, 67, -1, true);
        }
    }

    private record Beacon(TrackTarget target, int x, int y, boolean clamped) {}

    private record Viewport(int minX, int maxX, int minY, int maxY) {
        boolean contains(double x, double y) {
            return x >= minX && x <= maxX && y >= minY && y <= maxY;
        }

        Beacon clip(TrackTarget target, double cx, double cy, double dx, double dy) {
            double scaleX = dx == 0 ? Double.POSITIVE_INFINITY : ((dx < 0 ? minX : maxX) - cx) / dx;
            double scaleY = dy == 0 ? Double.POSITIVE_INFINITY : ((dy < 0 ? minY : maxY) - cy) / dy;
            double scale = dx == 0 && dy == 0 ? 0 : Math.max(0, Math.min(scaleX, scaleY));
            int x = (int) Math.round(Mth.clamp(cx + dx * scale, minX, maxX));
            int y = (int) Math.round(Mth.clamp(cy + dy * scale, minY, maxY));
            return new Beacon(target, x, y, true);
        }
    }

    private static void beacons(GuiGraphics g, Minecraft mc, Tracking tracking, boolean preGenocide) {
        if (tracking.targets.isEmpty()) return;
        int w = g.guiWidth(), h = g.guiHeight();
        int minX = 22, maxX = w - 22;
        int minY = Math.max(preGenocide ? 24 : bottom() + 12, Math.round(h * .14F));
        int maxY = (preGenocide || viewer == 2) && CharaHud.visible()
                ? h - CharaHud.CARD_TOP - mc.font.lineHeight - 10 : h - 46;
        if (maxY <= minY + 12 || maxX <= minX + 24) return;
        var bounds = new Viewport(minX, maxX, minY, maxY);
        var camera = mc.gameRenderer.getMainCamera();
        var camPos = camera.getPosition();
        var look = new Vec3(camera.getLookVector());
        var left = new Vec3(camera.getLeftVector());
        var upVec = new Vec3(camera.getUpVector());
        double vFovRad = Math.toRadians(Mth.clamp(mc.options.fov().get(), 30, 110));
        double tanHalfY = Math.tan(vFovRad * .5);
        double tanHalfX = tanHalfY * ((double) w / Math.max(1, h));
        double cx = w * .5, cy = h * .5;
        var projected = new ArrayList<Beacon>();
        for (var target : tracking.targets) {
            var offset = target.pos.subtract(camPos);
            double forward = offset.dot(look);
            double right = -offset.dot(left);
            double up = offset.dot(upVec);
            if (forward > .05) {
                double sx = cx + right / (forward * tanHalfX) * cx;
                double sy = cy - up / (forward * tanHalfY) * cy;
                if (!bounds.contains(sx, sy)) {
                    projected.add(bounds.clip(target, cx, cy, sx - cx, sy - cy));
                    continue;
                }
                if (target.player != null && offset.lengthSqr() <= 256 && mc.player.hasLineOfSight(target.player))
                    continue;
                if (Math.abs(sx - cx) < 22 && Math.abs(sy - cy) < 20)
                    sy = sy < cy ? Math.max(minY, cy - 22) : Math.min(maxY, cy + 22);
                projected.add(new Beacon(target, (int) Math.round(sx), (int) Math.round(sy), false));
            } else {
                double dx = right, dy = -up;
                if (Math.abs(dx) < Math.max(.5, Math.abs(forward) * .35))
                    dy = Math.max(dy, Math.max(.8, Math.abs(forward) * .65));
                if (Math.abs(dx) < 1e-4 && Math.abs(dy) < 1e-4) {
                    dx = 0;
                    dy = 1;
                }
                projected.add(bounds.clip(target, cx, cy, dx, dy));
            }
        }
        if (projected.isEmpty()) return;
        var primary = projected.stream().min(Comparator.comparing(Beacon::target, NEAREST)).orElseThrow();
        projected.sort(Comparator.comparing((Beacon beacon) -> beacon != primary)
                .thenComparing(beacon -> !beacon.target.entry.blueIcon())
                .thenComparing(beacon -> !beacon.target.entry.priority())
                .thenComparingDouble(beacon -> beacon.target.distSq)
                .thenComparing(beacon -> beacon.target.entry.id()));
        var clusters = new ArrayList<BeaconCluster>();
        for (var beacon : projected) placeBeacon(clusters, beacon, bounds, tracking.instinct);
        for (var cluster : clusters) drawBeacon(g, mc, cluster, cluster.leader == primary, preGenocide);
    }

    private static final int[][] FAN_OFFSETS = {
            {0, -19}, {0, 19}, {-20, 0}, {20, 0}, {-16, -16}, {16, -16}, {-16, 16}, {16, 16}
    };

    private static final class BeaconCluster {
        final Beacon leader;
        final int x, y;
        int count = 1;
        long meters;

        BeaconCluster(Beacon leader, int x, int y) {
            this.leader = leader;
            this.x = x;
            this.y = y;
            meters = Math.round(Math.sqrt(leader.target.distSq));
        }
    }

    @Nullable
    private static BeaconCluster collision(List<BeaconCluster> clusters, int x, int y) {
        BeaconCluster nearest = null;
        int best = 18 * 18;
        for (var cluster : clusters) {
            int dx = cluster.x - x, dy = cluster.y - y;
            int distSq = dx * dx + dy * dy;
            if (distSq < best) {
                nearest = cluster;
                best = distSq;
            }
        }
        return nearest;
    }

    private static void placeBeacon(List<BeaconCluster> clusters, Beacon beacon, Viewport bounds, boolean instinct) {
        var overlap = collision(clusters, beacon.x, beacon.y);
        if (overlap == null) {
            clusters.add(new BeaconCluster(beacon, beacon.x, beacon.y));
            return;
        }
        if (instinct) {
            for (var offset : FAN_OFFSETS) {
                int x = Mth.clamp(beacon.x + offset[0], bounds.minX, bounds.maxX);
                int y = Mth.clamp(beacon.y + offset[1], bounds.minY, bounds.maxY);
                if (collision(clusters, x, y) == null) {
                    clusters.add(new BeaconCluster(beacon, x, y));
                    return;
                }
            }
        }
        overlap.count++;
        overlap.meters = Math.min(overlap.meters, Math.round(Math.sqrt(beacon.target.distSq)));
    }

    private static void drawBeacon(GuiGraphics g, Minecraft mc, BeaconCluster cluster, boolean primary, boolean preGenocide) {
        var beacon = cluster.leader;
        var entry = beacon.target.entry;
        int x = cluster.x, y = cluster.y;
        boolean important = primary || entry.priority() || entry.blueIcon();
        float scale = primary || entry.priority() ? .68F : entry.blueIcon() ? .60F : .48F;
        if (preGenocide) scale = important ? .60F : .46F;
        if ((primary || entry.priority()) && CharaClientConfig.full())
            scale += .05F * (float) Math.sin(Util.getMillis() * .008);
        int accent = entry.blueIcon() ? BLUE : preGenocide ? (entry.color() & 0xFFFFFF) | 0xFF000000
                : entry.priority() ? 0xFFFF4D5E : RED;
        if (preGenocide) {
            com.mojang.blaze3d.systems.RenderSystem.enableBlend();
            if (entry.priority()) g.setColor(1, 1, 1, .90F);
            else g.setColor(.78F, .78F, .78F, .84F);
        }
        (entry.blueIcon() ? CharaSprite.HEART_BLUE : CharaSprite.HEART).draw(g, 0, x, y, scale);
        if (preGenocide) g.setColor(1, 1, 1, 1);
        int w = g.guiWidth(), h = g.guiHeight();
        boolean bottomArrow = false;
        if (beacon.clamped) {
            double dx = x - w * .5, dy = y - h * .5;
            int dir = Math.floorMod((int) Math.round(Math.toDegrees(Math.atan2(dx, -dy)) / 45.0), 8);
            bottomArrow = dir >= 3 && dir <= 5;
            double outward = 10 / Math.max(1e-4, Math.hypot(dx, dy));
            int ax = Mth.clamp((int) Math.round(x + dx * outward), 6, w - 6);
            int ay = Mth.clamp((int) Math.round(y + dy * outward), 6, h - 6);
            CharaFont.arrow(g, ax, ay, dir, accent);
        }
        int textY = bottomArrow ? y - (important ? 15 : 14) : y + (important ? 7 : 6);
        var distText = cluster.count > 1 ? label("distant_cluster", cluster.count, cluster.meters)
                : label("distant", cluster.meters);
        int halfText = mc.font.width(distText) / 2;
        int textX = Mth.clamp(x, halfText + 8, Math.max(halfText + 8, w - halfText - 8));
        g.drawCenteredString(mc.font, distText, textX, textY, accent);
        if (Math.abs(beacon.target.dy) >= 2.5) {
            int triX = textX + halfText + 5 <= w - 4 ? textX + halfText + 5 : textX - halfText - 5;
            CharaFont.triangle(g, Mth.clamp(triX, 4, w - 4), textY + 4, beacon.target.dy >= 2.5, accent);
        }
    }
}
