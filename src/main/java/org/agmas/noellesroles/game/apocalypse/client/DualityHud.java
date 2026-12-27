package org.agmas.noellesroles.game.apocalypse.client;

import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.StatusBarHUD;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.apocalypse.ApocalypseCinematicPayload;

import java.util.*;

import static org.agmas.noellesroles.game.apocalypse.client.ApocalypseCinematic.*;

public final class DualityHud {
    static final int[] COLORS = {0, 0xFF7A38, 0x7E1022, 0x8DB34A, 0x2B1B3D};
    static final int[] LIGHT = {0, 0xFFC07A, 0xB23A48, 0xC9D98A, 0x6B4FA0};
    private static final String BAR = "apocalypse_moment";
    private static final int JUDGE_NOTICE_MS = 2400;
    private static int lowestJudgeRemaining = 4;
    private static long judgeNoticeUntil;
    private static CompoundTag state = new CompoundTag();
    private static final Set<Integer> protectedIds = new HashSet<>();
    private static final Map<Integer, Long> bells = new HashMap<>();
    private static final Map<Integer, Long> lastBell = new HashMap<>();
    private static final Map<Integer, Vec3> sources = new HashMap<>();
    private static long changed, dimChange, flash, expiry, lastFrame;
    private static int number, previous, previewKnight = -1;
    private static float radius = 7;
    static float radius() { return radius; }
    static float previewShock() { return preview == null ? 1 : Math.min(1,preview.elapsed()/760f); }
    private static float pointer, mode, warmth, burn;
    private static ApocalypseCinematic preview;
    private static Vec3 previewPosition;
    private static long previewFinish;
    private static boolean previewChain, previewBreak;

    private static String scene = "";
    private static long previewStart;
    private static CompoundTag live;

    static int previewKnight() { return previewKnight; }

    static void beginAwakening(ApocalypseCinematicPayload payload, int ordinal) {
        beginPreview(payload.knight() + "_awaken", Util.getMillis());
        previewKnight = ordinal;
        preview = ApocalypseClient.preview(payload, ordinal);
    }

    private static boolean act2ScenePreview;
    private static long executionUntil;

    public static void toggleAct2ScenePreview() { act2ScenePreview = !act2ScenePreview; }
    public static boolean isAct2ScenePreview() { return act2ScenePreview; }
    static void executionPulse() { executionUntil = Util.getMillis()+480; }

    static void clearPreview() {
        act2ScenePreview = false;
        executionUntil = 0;
        if (live == null) return;
        var saved = live;
        live = null;
        scene = "";
        expiry = previewFinish = flash = 0;
        previewKnight = -1;
        preview = null;
        previewPosition = null;
        number = previous = 0;
        pointer = burn = warmth = 0;
        StatusBarHUD.getInstance().removeStatusBar(BAR);
        ApocalypseBeaconHud.removePreview();
        ApocalypseClient.clearPreview();
        state = saved;
        number = previous = saved.getInt("number");
        changed = 0;
        protectedIds.clear();
        for (int id : saved.getIntArray("hidden")) protectedIds.add(id);
        if (number > 0) bar(saved);
        else ApocalypseClient.restoreStatusBar();
    }

    static void clear() {
        clearPreview();
        if (number != 0) StatusBarHUD.getInstance().removeStatusBar(BAR);
        state = new CompoundTag();
        protectedIds.clear();
        bells.clear();
        lastBell.clear();
        ApocalypseSounds.clear();
        sources.clear();
        ApocalypseBeaconHud.clear();
        radius = 7;
        preview = null;
        previewPosition = null;
        previewKnight = -1;
        number = previous = 0;
        pointer = mode = warmth = burn = 0;
        changed = dimChange = flash = expiry = lastFrame = 0;
        lowestJudgeRemaining = 4;
        judgeNoticeUntil = 0;
    }

    static boolean previewing() { return live != null; }
    static int mask() { return scene.equals("rift_duel") ? 48 : previewKnight < 0 ? ApocalypseClient.revealedMask() : 1 << previewKnight; }
    static int number() { return number; }
    static boolean tidePulse() { return number == 2 && state.getBoolean("tide"); }
    static boolean sanctuary() { return state.getBoolean("safe"); }
    static boolean riftPreview() { return live != null && scene.startsWith("rift_"); }
    static boolean paused() { return state.getBoolean("paused"); }
    public static boolean active() { return (mask() & 48) != 0 || number > 0; }
    public static float balance() { return state.getFloat("balance"); }
    public static float bitterness() { return state.getInt("number") != 3 || state.getBoolean("safe") ? 0 : intensity(); }
    private static float intensity() { return balance() < -25 ? 1.3f : balance() > 25 ? .5f : 1; }
    public static float warmth() { return warmth; }
    public static float burn() { return burn; }
    public static float weight(int bit) { return (mask() & bit) == 0 ? 0 : .19f; }
    public static float mix() { return Mth.clamp((Util.getMillis()-changed)/3000f, 0, 1); }
    public static float color(int shift) {
        return Mth.lerp(mix(), (COLORS[previous == 0 ? number : previous] >> shift & 255)/255f,
                (COLORS[number] >> shift & 255)/255f);
    }
    public static float strength() { return number == 0 ? 0 : previous == 0 ? mix() : 1; }
    public static float dim() {
        float age = Util.getMillis()-dimChange;
        float amount = switch (state.getInt("eclipse")) {
            case 3 -> .33f * Math.abs(Mth.sin(age * Mth.TWO_PI/500));
            case 2 -> 1;
            case 1 -> Math.max(0, 1-age/600);
            default -> 0;
        };
        return Math.min(1, amount * intensity());
    }

    public static boolean blocked(Entity target) {
        if (!(target instanceof Player)) return false;
        if (protectedIds.contains(target.getId())) return true;
        var self = Minecraft.getInstance().player;
        if (state.getInt("eclipse") != 2 || self == null || SREClient.gameComponent == null) return false;
        var role = SREClient.getCachedPlayerRole();
        return SREClient.gameComponent.isKillerTeamRole(role)
                && SREClient.isInstinctEnabled() && self.distanceToSqr(target) > 196;
    }

    private static Component text(String key, Object... args) {
        return Component.translatable("apocalypse.dual." + key, args);
    }

    static void accept(Minecraft mc, CompoundTag tag) {
        if (mc.level == null || mc.player == null) return;
        String event = tag.getString("event");
        if (previewing()) {
            switch (event) {
                case "state" -> live = tag;
                case "stop" -> live = new CompoundTag();
                case "off" -> live.putInt("number", 0);
                case "silence" -> live.putInt("silence", tag.getInt("silence"));
                default -> { }
            }
            return;
        }
        long now = Util.getMillis();
        int id = tag.getInt("id");
        int duration = tag.getInt("duration");
        var pos = new Vec3(tag.getDouble("x"), tag.getDouble("y"), tag.getDouble("z"));
        switch (event) {
            case "stop" -> clear();
            case "off" -> change(0);
            case "silence" -> state.putInt("silence", tag.getInt("silence"));
            case "state" -> {
                if (tag.getInt("segment") != state.getInt("segment") || tag.getInt("number") != number && !previewing())
                    change(tag.getInt("number"));
                if (tag.getInt("eclipse") != state.getInt("eclipse")) dimChange = now;
                if (tag.getBoolean("tide") && !state.getBoolean("tide")) ApocalypseSounds.play("tide", null);
                protectedIds.clear();
                for (int target : tag.getIntArray("hidden")) protectedIds.add(target);
                state = tag;
                if (number > 0) bar(tag);
            }
            case "chime", "stamp" -> {
                if (event.equals("chime")) flash = now;
                ApocalypseSounds.play(event, null);
            }
            case "court" -> ApocalypseClient.triggerImpactShake(.3f, 9);
            case "warrant", "warrant_done" -> ApocalypseSounds.play(event, null);
            case "bell", "siren", "broken", "risen" -> {
                ApocalypseBeaconHud.add(id, event, pos, duration);
                ApocalypseSounds.play(event, pos);
                if (event.equals("bell")) {
                    bells.put(id, now + duration*50L/3);
                    lastBell.put(id,now + duration*100L/3);
                    sources.put(id, pos);
                } else {
                    bells.remove(id);
                    lastBell.remove(id);
                    sources.remove(id);
                }
            }
            default -> { }
        }
    }

    private static void bar(CompoundTag tag) {
        int left = tag.getInt("left");
        String label = text("bar", text("title" + number), left).getString();
        StatusBarHUD.getInstance().addStatusBar(BAR, label, () -> left * 20f / Math.max(1, tag.getInt("total")), 3600000L, true);
    }

    private static void change(int next) {
        previous = number;
        number = next;
        changed = Util.getMillis();
        if (next > 0) {
            ApocalypseBorderParticles.triggerPresetSurge(ApocalypseBorderParticles.TRUMPET_1+next-1);
            ApocalypseSounds.play("trumpet"+next, null);
            var mc = Minecraft.getInstance();
            if (mc.level != null && mc.player != null) {
                ApocalypseWorldRenderer.add(mc.level, ApocalypseWorldRenderer.Kind.TRUMPET_WAVE,
                        mc.player.position(), 44, 4, next, mc.player.getId(), null);
            }
        }
        else StatusBarHUD.getInstance().removeStatusBar(BAR);
    }

    private static void beginPreview(String event, long now) {
        if (riftPreview()) clearPreview();
        ChronicleClient.stopAll();
        live = state;
        state = new CompoundTag();
        scene = event;
        previewStart = now;
        previous = number = 0;
        StatusBarHUD.getInstance().removeStatusBar(BAR);
        expiry = now + switch (event) {
            case "rift_duel", "rift_soul", "rift_judge", "rift_1", "rift_2", "rift_3", "rift_4" -> 12000;
            case "sanctuary" -> 12000;
            case "mourning", "trail" -> 4000;
            case "ash_curl" -> 6000;
            case "eclipse" -> 5100;
            default -> event.startsWith("trumpet") ? 10000 : 5000;
        };
    }

    static void preview(Minecraft mc, CompoundTag tag) {
        if (mc.player == null || mc.level == null) return;
        String event = tag.getString("event");
        if (event.equals("act2_scene")) {
            toggleAct2ScenePreview();
            return;
        }
        if (event.matches("(white|red|black|pale)_awaken")) {
            ApocalypseClient.previewActOne(event.substring(0, event.indexOf('_')));
            return;
        }
        long now = Util.getMillis();
        if (event.startsWith("rift_") && previewing()) clearPreview();
        beginPreview(event, now);
        var player = mc.player;
        var pos = player.position().add(Vec3.directionFromRotation(0,player.getYRot()).scale(4));
        int id = player.getId();
        if (riftPreview()) {
            char variant = event.charAt(5);
            if (variant >= '1' && variant <= '4') {
                number = previous = variant - '0';
                state.putInt("number", number);
                changed = now - 3000;
            }
            previewKnight = variant == 'j' || variant == '2' || variant == '4' ? 5 : 4;
            String name = previewKnight == 4 ? "soul" : "judgement";
            preview = ApocalypseClient.preview(new ApocalypseCinematicPayload(name, previewKnight + 1, mask(), ""), previewKnight);
            ApocalypseParticles.dual(mc.level, "awaken", player.position(), 65, new float[]{id, previewKnight, player.getYRot()});
            ApocalypseSounds.play(previewKnight == 4 ? "soul_awaken" : "judge_awaken", null);
        } else if (event.startsWith("beacon_") || event.equals("pressure")) {
            String kind = event.equals("pressure") ? "siren" : event.substring(7);
            var beacon = player.position().add(Vec3.directionFromRotation(0, player.getYRot() + 65).scale(20));
            ApocalypseBeaconHud.add(-1, kind, beacon, 100);
            ApocalypseSounds.play(kind, beacon);
            if (event.equals("pressure")) ApocalypseParticles.dual(mc.level, event, pos, 100, new float[]{-1});
        } else if (event.equals("chime") || event.equals("stamp")) {
            flash = now;
            ApocalypseSounds.play(event, null);
            if (event.equals("stamp")) ApocalypseClient.triggerImpactShake(.65f, 7);
        } else if (event.equals("chain")) {
            state.putInt("silence", 4);
            ApocalypseParticles.dual(mc.level, event, pos, 70, new float[]{-1});
        } else if (event.equals("cleanse")) {
            ApocalypseParticles.dual(mc.level, event, pos, 1, new float[]{id});
            ApocalypseWorldRenderer.add(mc.level, ApocalypseWorldRenderer.Kind.SOUL_RING, pos, 35, 4, 0, -1, null);
            ApocalypseWorldRenderer.add(mc.level, ApocalypseWorldRenderer.Kind.DAWN_PILLAR, pos, 35, 4, 0, -1, null);
        } else if (event.equals("ash_curl") || event.equals("tide") || event.equals("eclipse")) {
            number = previous = event.equals("ash_curl") ? 1 : event.equals("tide") ? 2 : 4;
            changed = now - 3000;
            if (number == 1) state.putInt("still", 10);
            if (number == 2) ApocalypseSounds.play("tide", null);
        } else if (event.startsWith("trumpet")) {
            change(event.charAt(7)-'0');
            state.putInt("number", number);
            state.putFloat("balance", tag.getInt("balance"));
            state.putInt("total", 200);
            state.putInt("left", 10);
            bar(state);
        } else if (event.endsWith("_awaken")) {
            previewKnight = event.startsWith("soul") ? 4 : 5;
            String name = previewKnight == 4 ? "soul" : "judgement";
            preview = ApocalypseClient.preview(new ApocalypseCinematicPayload(name, previewKnight+1, mask(), ""), previewKnight);
            ApocalypseParticles.dual(mc.level, "awaken", pos, 65, new float[]{id, previewKnight, player.getYRot()});
            ApocalypseSounds.play(event, null);
            ApocalypseBorderParticles.onKnightAwakened(previewKnight);
        } else if (event.equals("wave")) {
            ApocalypseParticles.dual(mc.level,event,player.position(),7,new float[]{player.getYRot()});
        } else if (event.startsWith("tracer")) {
            Vec3 ray = player.getLookAngle().scale(7);
            ApocalypseParticles.dual(mc.level,"tracer",player.getEyePosition(),17,
                    new float[]{(float)ray.x,(float)ray.y,(float)ray.z,
                            event.equals("tracer_kill") ? 3 : event.equals("tracer_pierce") ? 1 : 0,id,0});
        } else {
            previewBreak = event.equals("revive_break");
            if (previewBreak) event = "revive";
            int duration = event.equals("revive") ? 70 : event.equals("sanctuary") ? 240 : event.equals("mourning") || event.equals("trail") ? 80 : 40;
            ApocalypseParticles.dual(mc.level, event, pos, duration, new float[]{id, 7});
            if (event.equals("gavel") || event.equals("revive")) {
                previewPosition = pos;
                previewChain = event.equals("gavel");
                previewFinish = now + (previewChain ? 200 : previewBreak ? 1850 : 3500);
                if (previewChain) ApocalypseClient.triggerImpactShake(.3f, 9);
            }
            if (event.equals("revive")) {
                ApocalypseBeaconHud.add(-1, "bell", pos, duration);
                ApocalypseSounds.play("bell", pos);
                ApocalypseSounds.after(1167,pos,net.minecraft.sounds.SoundEvents.BELL_BLOCK,.88f,.6f);
                if (!previewBreak) ApocalypseSounds.after(2333,pos,net.minecraft.sounds.SoundEvents.BELL_BLOCK,1.14f,.65f);
            }
        }
    }

    private static void updateJudgeNotice(long now) {
        int remaining = state.getInt("judgeRemaining");
        if (!state.getBoolean("judgePresent") || remaining <= 0
                || !state.contains("gun") && !state.getBoolean("judgeSuppressed")) {
            judgeNoticeUntil = 0;
            return;
        }
        if (remaining < lowestJudgeRemaining) {
            lowestJudgeRemaining = remaining;
            judgeNoticeUntil = now + JUDGE_NOTICE_MS;
            ApocalypseSounds.ui(SoundEvents.IRON_TRAPDOOR_CLOSE, .65f, .48f);
        } else if (remaining > lowestJudgeRemaining) {
            judgeNoticeUntil = 0;
        }
    }

    static void tick(Minecraft mc) {
        long now = Util.getMillis();
        ApocalypseSounds.tick(now);
        if (previewing() && now >= expiry) clearPreview();
        if (!previewing()) updateJudgeNotice(now);
        if (previewing() && mc.player != null && mc.level != null) {
            int age = (int)(now - previewStart);
            switch (scene) {
                case "chain" -> {
                    int left = Math.max(0, (4499 - age) / 1000);
                    if (left == 0 && state.getInt("silence") > 0)
                        ApocalypseParticles.dual(mc.level, "release", mc.player.position(), 1, new float[]{mc.player.getId()});
                    state.putInt("silence", left);
                }
                case "rift_2" -> state.putBoolean("tide", age % 3600 < 750);
                case "tide" -> {
                    state.putBoolean("tide", age < 1000);
                    state.putBoolean("guilt", age >= 1000);
                }
                case "rift_4", "eclipse" -> {
                    state.putInt("eclipse", age < 500 ? 3 : age < 4500 ? 2 : 1);
                    dimChange = previewStart + (age < 500 ? 0 : age < 4500 ? 500 : 4500);
                }
                default -> {
                    if (scene.startsWith("trumpet") && state.getInt("left") != 10 - age / 1000) {
                        state.putInt("left", 10 - age / 1000);
                        bar(state);
                    }
                }
            }
        }
        if (previewPosition != null && now >= previewFinish && mc.player != null && mc.level != null) {
            int id = mc.player.getId();
            if (!previewChain && !previewBreak) previewPosition = mc.player.position();
            ApocalypseParticles.dual(mc.level, previewChain ? "chain" : previewBreak ? "break" : "ring", previewPosition,
                    previewChain ? 60 : previewBreak ? 12 : 30, previewBreak ? new float[]{id,.53f} : new float[]{-1,id});
            if (!previewChain) {
                String cue = previewBreak ? "broken" : "risen";
                ApocalypseSounds.play(cue, previewPosition);
                ApocalypseBeaconHud.add(-1,cue,previewPosition,16);
            }
            previewPosition = null;
        }
        bells.entrySet().removeIf(e -> {
            if (now < e.getValue()) return false;
            Long next = lastBell.remove(e.getKey());
            if (next != null) {
                ApocalypseSounds.play("bell",sources.get(e.getKey()));
                e.setValue(next);
                return false;
            }
            ApocalypseSounds.play("bell", sources.remove(e.getKey()));
            return true;
        });
        if (mc.level != null && mc.level.getGameTime()%20 == 0) {
            if (state.getBoolean("safe")) ApocalypseSounds.play("hum", null);
            if (state.getInt("still") >= 10) ApocalypseSounds.play("ember", null);
        }
        if (!state.getBoolean("paused")) radius = approach(radius,balance()>25 ? 8.5f : 7,.125f);
        warmth = approach(warmth, state.getBoolean("safe") ? 1 : 0, .125f);
        burn = scene.equals("ash_curl") ? 1 : approach(burn, Mth.clamp((state.getInt("still")-5)/5f, 0, 1), .1f);
    }

    private static float approach(float x, float y, float step) { return x + Mth.clamp(y-x, -step, step); }

    private static void panel(GuiGraphics g,int left,int top,int right,int bottom,int ink,float alpha) {
        g.fillGradient(left,top,right,bottom,tint(0x252337,.95f*alpha),tint(0x090913,.93f*alpha));
        try (var v=ApocalypseVector2D.begin(g,false)) {
            int edge=tint(ink,.83f*alpha);
            v.segment(left,top,right,top,.72,edge);
            v.segment(left,bottom,right,bottom,.56,tint(0xA2ACC6,.57f*alpha));
            for (int side=-1;side<=1;side+=2) {
                int x=side<0 ? left : right;
                v.segment(x,top,x,bottom,.6,tint(0xA2ACC6,.55f*alpha));
                v.shard(x,top,5,side<0 ? 0 : Mth.PI,edge);
            }
        }
    }

    // 通用状态栏只在实局中绘制，大厅预览单独占用顶部空间。
    static void previewBar(GuiGraphics g, Component title, float fraction, int color) {
        int x = g.guiWidth() / 2;
        panel(g, x-98, 5, x+98, 21, color, .92f);
        drawLabel(g, Minecraft.getInstance().font, title, x, 8, .88f, 184, tint(color, 1));
        g.fill(x-92, 18, x-92 + Math.round(184 * Mth.clamp(fraction, 0, 1)), 19, tint(color, 1));
    }

    private static void drawJudgeSeals(GuiGraphics graphics, int center, int top, int remaining, long now) {
        if (remaining < 1 || remaining > 3) return;
        float pulse = remaining == 1 ? Mth.sin(now % 1800 * Mth.TWO_PI / 1800) : 0;
        try (var pen = ApocalypseVector2D.begin(graphics, false)) {
            for (int slot = -1; slot <= 1; slot++) {
                int left = center + slot * 12;
                boolean lit = slot == 0 || remaining == 3 || remaining == 2 && slot == 1;
                if (!lit) {
                    pen.ring(left, top, 3.5, .7, 0, Mth.TWO_PI, 16, 0xFF65434B);
                    continue;
                }
                float size = 3.8f + .4f * pulse;
                pen.radialGlow(left, top, size * 1.7, tint(0xFF2039, .55f + .2f * pulse));
                pen.disc(left, top, size, 0xFFFF4151, 0xFF991128);
                pen.ring(left, top, size, .6, 0, Mth.TWO_PI, 20, 0xFFFF6670);
                pen.starPolygon(left, top, size * .56, 0, 4, 1, .5, 0xFFFFD3A3);
            }
        }
    }

    static int cardHeight() {
        return state.contains("gun") && !state.getString("warrantName").isBlank() ? 51 : 36;
    }

    private static int judgeBanner(GuiGraphics graphics, Minecraft client, int top, long now, int remaining) {
        if (SeventhSealVoteHud.mode() != 0 || !state.getBoolean("judgePresent")) return top;
        int seconds = state.getInt("judgeTimeLeft");
        boolean disarmed = state.getBoolean("judgeDisarmed");
        boolean suppressed = state.getBoolean("judgeSuppressed");
        if (!disarmed && seconds <= 0 && !suppressed) return top;
        int center = graphics.guiWidth() / 2;
        boolean urgent = !disarmed && seconds > 0 && seconds <= 15;
        float pulse = urgent ? .86f + .14f * Mth.cos(now % 1000 * Mth.TWO_PI / 1000) : 1;
        var label = Component.empty();
        if (disarmed) label.append(text("disarmed"));
        else {
            if (seconds > 0) label.append(text("countdown", String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60)));
            if (suppressed) {
                if (seconds > 0) label.append(" · ");
                label.append(text("judge_suppressed")).append(" · ").append(text("judge_remaining", remaining));
            }
        }
        int half = Math.min(center - 8, Math.max(101, Math.min(142, client.font.width(label) / 2 + 8)));
        panel(graphics, center - half, top, center + half, top + 15, 0xD22A43, .92f);
        drawLabel(graphics, client.font, label, center, top + 3, .86f, half * 2 - 10,
                tint(urgent || disarmed ? 0xFF9489 : 0xFFDA88, pulse));
        if (!disarmed && seconds > 0) {
            float fraction = Mth.clamp((float) seconds / Math.max(1, state.getInt("judgeTimeTotal")), 0, 1);
            int left = center - half + 6, width = 2 * half - 12;
            graphics.fill(left, top + 12, left + width, top + 13, 0x605D5060);
            graphics.fill(left, top + 12, left + Math.round(width * fraction), top + 13, tint(0xFF624D, pulse));
        }
        return top + 18;
    }

    static void render(GuiGraphics g, Minecraft mc, int bottom) {
        if (mc.level == null || mc.player == null || mc.options.hideGui || mc.screen != null) return;
        long now = Util.getMillis();
        int w = g.guiWidth(), h = g.guiHeight(), x = w/2, y = StatusBarHUD.getInstance().getOccupiedBottomEdge();
        if (previewing() && scene.startsWith("trumpet") && (SREClient.gameComponent == null || !SREClient.gameComponent.isRunning())) {
            previewBar(g, text("bar", text("title" + number), state.getInt("left")), (expiry-now)/10000f, LIGHT[number]);
            y = 23;
        }
        if (preview != null) preview.render(g, mc.font, y+40);
        if (now-flash < 400) {
            if (scene.equals("stamp")) ChronicleClient.emblem(g, 5, x, h/2f, 14, 1);
            else emblem(g,x,h/2,9,8,0,0xFFF4C860,0xFFFFF6E0);
        }
        if (executionUntil>now) {
            float intensity=(executionUntil-now)/480f;
            try (var v=ApocalypseVector2D.begin(g,true)) {
                v.edgeFrameGlow(w,h,32,tint(0xAC0E36,intensity));
                v.edgeFrameGlow(w,h,9,tint(0x357AFF,intensity));
            }
        }
        int remaining = state.getInt("judgeRemaining");
        int belowBar = y+(number==0 ? 3 : now-changed<2500 ? 38 : 19);
        belowBar = judgeBanner(g, mc, belowBar, now, remaining);
        boolean marked = state.getBoolean("isWarrant");
        int trial = state.getInt("trialMark");
        if (marked) {
            float beat = .5f + .5f * Mth.sin(now % 1250 * Mth.TWO_PI / 1250);
            try (var pen = ApocalypseVector2D.begin(g, true)) {
                pen.edgeFrameGlow(w, h, 8 + 4 * beat, tint(0x980E23, .14f + .16f * beat));
            }
        }
        if (marked || trial > 0) {
            var message = Component.empty();
            if (marked) message.append(text("warrant_locked"));
            if (marked && trial > 0) message.append(" · ");
            if (trial > 0) message.append(text("trial_warning", trial));
            int half = Math.min(x - 8, Math.max(84, Math.min(142, mc.font.width(message) / 2 + 7)));
            panel(g, x - half, belowBar, x + half, belowBar + 13, 0xAD3037, .85f);
            drawLabel(g, mc.font, message, x, belowBar + 3, .84f, 2 * half - 8, 0xFFFFB9A3);
            belowBar += 16;
        }
        if (belowBar + 14 < h / 2 - 10 && !previewing() && now < judgeNoticeUntil && remaining == lowestJudgeRemaining) {
            long left = judgeNoticeUntil - now;
            float alpha = Mth.clamp(Math.min((JUDGE_NOTICE_MS - left) / 160f, left / 360f), 0, 1);
            panel(g, x-101, belowBar, x+101, belowBar+14, 0xB01C32, alpha);
            drawLabel(g, mc.font, text("judge_last_" + remaining), x, belowBar+3, .9f, 194, tint(0xFFFFB3A4, alpha));
            belowBar += 17;
        }
        ApocalypseBeaconHud.render(g, mc, belowBar, bottom-cardHeight()+1);
        float pulse = .55f + .4f*Mth.sin(now%1000*Mth.TWO_PI/1000);
        long age = now-changed;
        if (number > 0) {
            pointer += (balance()-pointer)*.15f;
            int top = y+3;
            panel(g,x-75,top-2,x+75,top+5,0x989BB6,.84f);
            try (var v=ApocalypseVector2D.begin(g,true)) {
                v.glowSegment(x-70,top+1,x,top+1,.9,0xC0F4C860);
                v.glowSegment(x,top+1,x+70,top+1,.9,0xC0C81E32);
                for (int dx=-18;dx<=18;dx+=18) v.segment(x+dx,top-1,x+dx,top+4,.64,0xFFB5BDD6);
                v.radialGlow(x-pointer*.7,top+1,5,0xBBD8DCE6);
                v.starPolygon(x-pointer*.7,top+1,2.8,0,4,1,.72,0xFFFFFFFF);
            }
            if (Math.abs(balance()) > 25) {
                boolean gold = balance() > 0;
                int end = x+(gold ? -70 : 70), color = gold ? 0xF4C860 : 0xC81E32;
                try (var v=ApocalypseVector2D.begin(g,true)) {
                    v.radialGlow(end,top+1,8,tint(color,pulse));
                }
                if (age >= 2500) drawLabel(g,mc.font,text(gold ? "light" : "blood"),end,top+5,.67f,80,tint(color,.7f+.3f*pulse));
            }
            if (age < 2500) {
                float a = Math.min(1,(2500-age)/400f);
                panel(g,x-107,y+10,x+107,y+35,LIGHT[number],a);
                drawLabel(g,mc.font,text("title"+number),x,y+12,1,200,tint(LIGHT[number],a));
                drawLabel(g,mc.font,text("rule"+number),x,y+24,.8f,203,tint(0xD8DCE6,a));
                try (var v=ApocalypseVector2D.begin(g,true)) {
                    if (age<800) v.sweepingWave((w+135)*age/800f,h,64,tint(COLORS[number],.37f));
                    if (number==3 && age<1200) {
                        float f=age/1200f, u=w*(1-f), z=h*f;
                        v.quad(u-3,z-4,u+3,z+4,u+w*.28,z-h*.28,u+w*.28,z-h*.28,0xCD9BF562,0x0043AE55);
                        v.radialGlow(u,z,16,0xAA8BD862);
                        v.shard(u,z,8,2.58,0xFFE4FFB3);
                    }
                }
            }
        }
        boolean chained = state.getInt("silence") > 0;
        if (chained || state.getBoolean("tide") || state.getBoolean("guilt")) {
            int color = chained ? 0x2E7BFF : 0x7E1022;
            try (var v=ApocalypseVector2D.begin(g,true)) {
                v.edgeFrameGlow(w,h,13+8*pulse,tint(color,.34f+.42f*pulse));
                if (chained) for (int side : new int[]{8, w - 8}) {
                    for (int j = 0; j < h / 12 + 1; j++) {
                        float cy = j * 12 + 3 * pulse;
                        v.glowRing(side, cy, 6.6, 1.2, 0, Mth.TWO_PI, 20, tint(0x518DFF, .52f));
                        v.glowSegment(side, cy + 4, side, cy + 8, 2, tint(0xB1DFFF, pulse));
                    }
                }
                for (int side=-1;side<=1;side+=2) {
                    int u=side<0 ? 8 : w-8;
                    v.glowSegment(u,h-24,u,h-9,.85,tint(color,.86f));
                    v.glowSegment(u,h-9,u-side*23,h-9,.85,tint(color,.86f));
                    v.shard(u-side*6,h-14,6,side<0 ? -.74 : -2.4,tint(color,pulse));
                }
            }
            if (chained || state.getBoolean("guilt")) {
                int center=state.contains("charges") || state.contains("gun") ? Math.min(x,w-199) : x;
                panel(g,center-59,h-58,center+59,h-43,color,.91f);
                drawLabel(g,mc.font,chained ? text("silence",state.getInt("silence")) : text("guilt"),
                        center,h-55,.94f,112,chained ? 0xFF9DC8FF : 0xFFFF9FA6);
            }
        }
        if (state.contains("charges") || state.contains("gun")) {
            boolean soul = state.contains("charges");
            int right = w-7, top = bottom-35;
            panel(g,right-126,top,right,top+31,soul ? 0xF4C860 : 0x609AFF,1);
            if (soul) {
                for (int i=0;i<3;i++) {
                    int c = i<state.getInt("charges") ? 0xFFF4C860 : 0xFF554F57;
                    emblem(g,right-33+12*i,top+7,4,8,0,c,c);
                }
                mode = approach(mode,state.getBoolean("aim") ? 1 : 0,Math.min(1,(now-lastFrame)/150f));
                int c = tint(0xFFE3A3,1-mode);
                emblem(g,right-116,top+15,7,8,0,c,c);
                try (var v=ApocalypseVector2D.begin(g,true)) {
                    v.feather(right-120,top+21,15,-1.1,tint(0xFFF6E0,mode));
                }
                drawLabel(g, mc.font, text("revive", state.getInt("revive")), right-72, top+5, .86f, 69, 0xFFD8DCE6);
                drawLabel(g, mc.font, text("zone", state.getInt("zone")), right-72, top+18, .86f, 90, 0xFFFFE3A3);
            } else {
                String target = state.getString("warrantName");
                if (!target.isBlank()) {
                    panel(g, right-126, top-15, right, top-2, 0xC81E32, .96f);
                    drawLabel(g, mc.font, text("warrant_target", target), right-63, top-12, .86f, 116, 0xFFFFD38A);
                }
                emblem(g,right-116,top+15,7,12,0,0xFFC81E32,0xFF2E7BFF);
                drawLabel(g, mc.font, text("judge_remaining", remaining), right-74, top+5, .86f, 67, 0xFFFFCB87);
                drawJudgeSeals(g, right-21, top+9, remaining, now);
                int cooldown = io.wifi.starrailexpress.cca.SREAbilityPlayerComponent.KEY.get(mc.player).getCooldown();
                drawLabel(g, mc.font, text("court", (cooldown+19)/20), right-82, top+18, .82f, 50, 0xFFD8DCE6);
                drawLabel(g, mc.font, text("gun", state.getInt("gun")), right-29, top+18, .82f, 50, 0xFF74AAFF);
            }
        }
        lastFrame = now;
    }
}
