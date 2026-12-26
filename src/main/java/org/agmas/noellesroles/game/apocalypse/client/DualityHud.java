package org.agmas.noellesroles.game.apocalypse.client;

import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.StatusBarHUD;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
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
    private static CompoundTag state = new CompoundTag();
    private static final Set<Integer> protectedIds = new HashSet<>();
    private static final Map<Integer, Long> bells = new HashMap<>();
    private static final Map<Integer, Vec3> sources = new HashMap<>();
    private static long changed, dimChange, flash, gavel, expiry, lastFrame;
    private static int number, previous, strikes, previewKnight = -1;
    private static float radius = 7;
    static float radius() { return radius; }
    static float previewShock() { return preview == null ? 1 : Math.min(1,preview.elapsed()/760f); }
    private static float pointer, mode, warmth, burn;
    private static ApocalypseCinematic preview;
    private static Vec3 previewPosition;
    private static long previewFinish;
    private static boolean previewChain;

    static void clear() {
        if (number != 0) StatusBarHUD.getInstance().removeStatusBar(BAR);
        state = new CompoundTag();
        protectedIds.clear();
        bells.clear();
        sources.clear();
        ApocalypseBeaconHud.clear();
        radius = 7;
        preview = null;
        previewPosition = null;
        previewKnight = -1;
        number = previous = strikes = 0;
        pointer = mode = warmth = burn = 0;
        changed = dimChange = flash = gavel = expiry = lastFrame = 0;
    }

    static boolean previewing() { return expiry > Util.getMillis(); }
    static int mask() { return previewKnight < 0 ? ApocalypseClient.revealedMask() : 1 << previewKnight; }
    static int number() { return number; }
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
        long now = Util.getMillis();
        int id = tag.getInt("id");
        int duration = tag.getInt("duration");
        var pos = new Vec3(tag.getDouble("x"), tag.getDouble("y"), tag.getDouble("z"));
        switch (event) {
            case "stop" -> clear();
            case "off" -> change(0);
            case "state" -> {
                if (tag.getInt("segment") != state.getInt("segment") || tag.getInt("number") != number && !previewing())
                    change(tag.getInt("number"));
                if (tag.getInt("eclipse") != state.getInt("eclipse")) dimChange = now;
                if (tag.getBoolean("tide") && !state.getBoolean("tide")) ApocalypseSounds.play("tide", null);
                protectedIds.clear();
                for (int target : tag.getIntArray("hidden")) protectedIds.add(target);
                state = tag;
                if (number > 0) {
                    int left = tag.getInt("left");
                    String label = text("bar", text("title"+number), left).getString();
                    StatusBarHUD.getInstance().addStatusBar(BAR, label, () -> left*20f/Math.max(1,tag.getInt("total")), 3600000L, true);
                }
            }
            case "chime", "stamp" -> {
                if (event.equals("chime")) flash = now;
                ApocalypseSounds.play(event, null);
            }
            case "court" -> gavel(now);
            case "bell", "siren", "broken", "risen" -> {
                ApocalypseBeaconHud.add(id, event, pos, duration);
                ApocalypseSounds.play(event, pos);
                if (event.equals("bell")) {
                    bells.put(id, now + duration*25L);
                    sources.put(id, pos);
                } else {
                    bells.remove(id);
                    sources.remove(id);
                }
            }
            default -> preview(mc, event, now);
        }
    }

    private static void change(int next) {
        previous = number;
        number = next;
        changed = Util.getMillis();
        if (next > 0) ApocalypseSounds.play("trumpet"+next, null);
        else StatusBarHUD.getInstance().removeStatusBar(BAR);
    }

    private static void gavel(long now) {
        ApocalypseClient.triggerImpactShake(.3f, 9);
        gavel = now;
        strikes = 3;
    }

    private static void preview(Minecraft mc, String event, long now) {
        previewPosition = null;
        preview = null;
        previewKnight = -1;
        number = state.getInt("number");
        expiry = now + (event.equals("sanctuary") ? 12000 : 5000);
        var player = mc.player;
        var pos = player.position().add(Vec3.directionFromRotation(0,player.getYRot()).scale(4));
        int id = player.getId();
        if (event.startsWith("trumpet")) {
            change(event.charAt(7)-'0');
        } else if (event.endsWith("_awaken")) {
            previewKnight = event.startsWith("soul") ? 4 : 5;
            String name = previewKnight == 4 ? "soul" : "judgement";
            preview = ApocalypseClient.preview(new ApocalypseCinematicPayload(name, previewKnight+1, mask(), ""), previewKnight);
            ApocalypseParticles.dual(mc.level, "awaken", pos, 65, new float[]{id, previewKnight, player.getYRot()});
            ApocalypseSounds.play(event, null);
        } else {
            int duration = event.equals("revive") ? 70 : event.equals("sanctuary") ? 240 : 40;
            ApocalypseParticles.dual(mc.level, event, pos, duration, new float[]{id, 7});
            if (event.equals("gavel") || event.equals("revive")) {
                previewPosition = pos;
                previewChain = event.equals("gavel");
                previewFinish = now + (previewChain ? 200 : 3500);
                if (previewChain) gavel(now);
            }
            if (event.equals("revive")) {
                ApocalypseBeaconHud.add(id, "bell", pos, duration);
                ApocalypseSounds.play("bell", pos);
            }
        }
    }

    static void tick(Minecraft mc) {
        long now = Util.getMillis();
        if (expiry > 0 && now >= expiry) {
            expiry = 0;
            previewKnight = -1;
            preview = null;
            previewPosition = null;
            number = state.getInt("number");
            changed = 0;
            previous = number;
        }
        if (previewPosition != null && now >= previewFinish && mc.player != null && mc.level != null) {
            ApocalypseParticles.dual(mc.level, previewChain ? "chain" : "ring", previewPosition,
                    previewChain ? 60 : 30, new float[]{-1, mc.player.getId()});
            if (!previewChain) ApocalypseSounds.play("risen", previewPosition);
            previewPosition = null;
        }
        if (strikes > 0 && now >= gavel + (3-strikes)*210L) {
            ApocalypseSounds.play("stamp", null);
            strikes--;
        }
        bells.entrySet().removeIf(e -> {
            if (now < e.getValue()) return false;
            ApocalypseSounds.play("bell", sources.remove(e.getKey()));
            return true;
        });
        if (mc.level != null && mc.level.getGameTime()%20 == 0) {
            if (state.getBoolean("safe")) ApocalypseSounds.play("hum", null);
            if (state.getInt("still") >= 10) ApocalypseSounds.play("ember", null);
        }
        if (!state.getBoolean("paused")) radius = approach(radius,balance()>25 ? 8.5f : 7,.125f);
        warmth = approach(warmth, state.getBoolean("safe") ? 1 : 0, .125f);
        burn = approach(burn, Mth.clamp((state.getInt("still")-5)/5f, 0, 1), .1f);
    }

    private static float approach(float x, float y, float step) { return x + Mth.clamp(y-x, -step, step); }

    static void render(GuiGraphics g, Minecraft mc, int bottom) {
        if (mc.level == null || mc.player == null || mc.options.hideGui || mc.screen != null) return;
        long now = Util.getMillis();
        int w = g.guiWidth(), h = g.guiHeight(), x = w/2, y = StatusBarHUD.getInstance().getOccupiedBottomEdge();
        if (preview != null) preview.render(g, mc.font, y+40);
        if (now-flash < 400) emblem(g,x,h/2,9,8,0,0xFFF4C860,0xFFFFF6E0);
        ApocalypseBeaconHud.render(g, mc);
        float pulse = .55f + .4f*Mth.sin(now%1000*Mth.TWO_PI/1000);
        long age = now-changed;
        if (number > 0) {
            pointer += (balance()-pointer)*.15f;
            int top = y+3;
            g.fill(x-70,top,x,top+3,0xB0F4C860);
            g.fill(x,top,x+70,top+3,0xB0C81E32);
            for (int dx : new int[]{-18,18}) g.fill(x+dx,top-1,x+dx+1,top+4,0xFF8C93A3);
            diamond(g,x,top+1,1,Mth.PI/4,0xFFD8DCE6);
            diamond(g,x-pointer*.7f,top+1,1.8f,Mth.PI/4,0xFFFFFFFF);
            if (Math.abs(balance()) > 25) {
                boolean gold = balance() > 0;
                int end = x+(gold ? -70 : 70), color = gold ? 0xF4C860 : 0xC81E32;
                g.fill(end-6,top-1,end+6,top+4,tint(color,pulse));
                if (age >= 2500) drawLabel(g,mc.font,text(gold ? "light" : "blood"),end,top+5,.67f,80,tint(color,.7f+.3f*pulse));
            }
            if (age < 2500) {
                float a = Math.min(1,(2500-age)/400f);
                g.fill(x-107,y+10,x+107,y+35,tint(0x100D17,.8f*a));
                drawLabel(g,mc.font,text("title"+number),x,y+12,1,200,tint(LIGHT[number],a));
                drawLabel(g,mc.font,text("rule"+number),x,y+24,.8f,203,tint(0xD8DCE6,a));
                if (age < 800) for (int i=-20;i<20;i++) {
                    float px = (w+90)*age/800f-30;
                    line(g,px-i*i*.13f,h*(i+20)/40f,px-(i+1)*(i+1)*.13f,h*(i+21)/40f,2,tint(COLORS[number],.55f));
                }
                if (number == 3 && age < 1200) {
                    float f = age/1200f;
                    for (int i=0;i<24;i++) diamond(g,w*(1-f)+i*3,h*f-i*2,3-i*.11f,.7f,tint(0xC9D98A,1-i/24f));
                }
            }
        }
        boolean chained = state.getInt("silence") > 0;
        if (chained || state.getBoolean("tide") || state.getBoolean("guilt")) {
            int color = chained ? 0x2E7BFF : 0x7E1022;
            for (int i=0;i<48;i++) {
                int dx = chained ? (int)(Math.sin(i*68+now/40)*4+5) : (int)(pulse*12);
                int c = tint(color,.3f+pulse*.4f);
                g.fill(i*w/48,dx,(i+1)*w/48,dx+3,c);
                g.fill(i*w/48,h-dx-3,(i+1)*w/48,h-dx,c);
                g.fill(dx,i*h/48,dx+3,(i+1)*h/48,c);
                g.fill(w-dx-3,i*h/48,w-dx,(i+1)*h/48,c);
            }
            if (chained || state.getBoolean("guilt")) g.drawCenteredString(mc.font,
                    chained ? text("silence",state.getInt("silence")) : text("guilt"),x,h-54,0xFF000000|color);
        }
        if (state.contains("charges") || state.contains("gun")) {
            boolean soul = state.contains("charges");
            int right = w-7, top = bottom-35;
            g.fill(right-126,top,right,top+31,0xCB17131F);
            g.fill(right-126,top,right,top+1,0xFF8C93A3);
            if (soul) {
                for (int i=0;i<3;i++) {
                    int c = i<state.getInt("charges") ? 0xFFF4C860 : 0xFF554F57;
                    emblem(g,right-33+12*i,top+7,4,8,0,c,c);
                }
                mode = approach(mode,state.getBoolean("aim") ? 1 : 0,Math.min(1,(now-lastFrame)/150f));
                int c = tint(0xFFE3A3,1-mode);
                emblem(g,right-116,top+15,7,8,0,c,c);
                g.fill(right-118,top+7,right-114,top+23,tint(0xFFF6E0,mode));
            } else emblem(g,right-116,top+15,7,12,0,0xFFC81E32,0xFF2E7BFF);
            drawLabel(g,mc.font,soul ? text("revive",state.getInt("revive")) :
                    text("court",(io.wifi.starrailexpress.cca.SREAbilityPlayerComponent.KEY.get(mc.player).getCooldown()+19)/20),
                    right-72,top+5,.86f,69,0xFFD8DCE6);
            drawLabel(g,mc.font,soul ? text("zone",state.getInt("zone")) : text("gun",state.getInt("gun")),
                    right-72,top+18,.86f,90,soul ? 0xFFFFE3A3 : 0xFF74AAFF);
        }
        lastFrame = now;
    }
}
