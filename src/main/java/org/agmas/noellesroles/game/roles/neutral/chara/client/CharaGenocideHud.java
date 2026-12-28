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

final class CharaGenocideHud {
    private static final int RED = 0xFFFF3047, BLUE = 0xFF55E0FF;
    private static UUID owner;
    private static int viewer, initial, initialSurvivors, judges, survivors, time, ticks;
    private static long opened, fell, locked;
    private static float proximity, heartbeat, fill;

    private static Component label(String key, Object... args) {
        return CharaFont.style(Component.translatable("hud.noellesroles.chara.genocide." + key, args));
    }

    static void sound(SoundEvent event, float volume, float pitch) {
        var player = Minecraft.getInstance().player;
        if (player != null) player.playSound(event, volume, pitch);
    }

    static void clear() {
        owner = null;
        opened = fell = locked = 0;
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
        time = tag.getInt("time");
        switch (tag.getString("judgement")) {
            case "start" -> {
                opened = Util.getMillis();
                fill = balance();
                sound(CharaSounds.JUDGE_ALARM, .85F, 1);
                sound(SoundEvents.BELL_RESONATE, .45F, .65F);
                var pos = new Vec3(tag.getDouble("x"), tag.getDouble("y"), tag.getDouble("z"));
                CharaWorldEffectsRenderer.add(new CharaPackets.WorldFx(CharaPackets.FxType.RIFT, pos));
            }
            case "fell" -> {
                fell = Util.getMillis();
                sound(CharaSounds.HEART_SHATTER, .52F, .78F);
            }
        }
    }

    private static float balance() {
        int total = Math.max(1, initial * 2 + Math.max(initialSurvivors, survivors));
        return Mth.clamp(1F - (float) (judges * 2 + survivors) / total, .08F, 1F);
    }

    private static int tier() {
        return judges <= 1 || time <= 600 ? 3 : judges < initial ? 2 : 1;
    }

    static void tick() {
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || owner == null) return;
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
        return recent(fell, 2600) ? 62 : recent(opened, 3800) ? 85 : 40;
    }

    static float shake() { return recent(fell, 220) ? .55F : 0; }

    private static void box(GuiGraphics g, int x, int y, int w, int h, int color) {
        g.fill(x, y, x + w, y + h, color);
        g.fill(x + 2, y + 2, x + w - 2, y + h - 2, 0xFF000000);
    }

    static void render(GuiGraphics g) {
        var mc = Minecraft.getInstance();
        int cx = g.guiWidth() / 2, cy = g.guiHeight() / 2;
        long now = Util.getMillis(), age = now - opened;
        boolean pressure = tier() == 3;
        int x = cx - 118 + (pressure && CharaClientConfig.full() ? (int) (now / 90 % 3) - 1 : 0);
        box(g, x, 20, 236, 19, pressure ? RED : -1);
        CharaFont.fit(g, label("bar_left").getString(), x + 6, 24, 85, RED, false);
        CharaFont.fit(g, label("bar_right", judges, survivors).getString(), x + 94, 24, 136, BLUE, true);
        int split = x + 2 + Math.round(232 * fill);
        g.fill(x + 2, 34, split, 37, RED);
        g.fill(split, 34, x + 234, 37, BLUE);
        if (recent(fell, 1300)) g.drawString(mc.font, label("time_bonus"), cx + 38, 10 - (int) ((now - fell) / 200), RED);
        if (recent(locked, 1400)) {
            var text = label("locked_on");
            int tw = mc.font.width(text) + 10;
            int lx = x + 240 + tw <= g.guiWidth() - 4 ? x + 240 : Math.max(4, x - tw - 4);
            box(g, lx, 21, tw, 17, RED);
            g.drawString(mc.font, text, lx + 5, 26, BLUE, false);
        }
        if (recent(fell, 2600)) {
            var alert = judges == 0 ? label("no_judges", survivors) : judges == 1 ? label("last_judge") : label("judge_fell", judges);
            int w = Math.min(g.guiWidth() - 10, mc.font.width(alert) + 18);
            box(g, cx - w / 2, 46, w, 16, RED);
            CharaFont.fit(g, alert.getString(), cx - w / 2 + 9, 50, w - 18, RED, false);
        } else if (recent(opened, 3800) && age >= 200) {
            int w = Math.min(302, g.guiWidth() - 8);
            box(g, cx - w / 2, 48, w, 37, -1);
            int line = (int) (w * (.5 + .46 * Math.sin(age * .004)));
            g.fill(cx - w / 2, 48, cx - w / 2 + line, 50, RED);
            g.fill(cx - w / 2 + line, 83, cx + w / 2, 85, RED);
            g.pose().pushPose();
            g.pose().translate(cx, 53, 0);
            g.pose().scale(1.45F, 1.45F, 1);
            var title = label("title");
            int jitter = age < 750 && CharaClientConfig.full() ? (int) (now / 45 % 3) - 1 : 0;
            g.drawCenteredString(mc.font, title, jitter + 1, 0, RED);
            g.drawCenteredString(mc.font, title, -jitter, 0, -1);
            g.pose().popPose();
            var sub = label("sub." + (viewer == 2 ? "chara" : viewer == 1 ? "judge" : "passenger"));
            int width = Math.min(w - 12, mc.font.width(sub));
            CharaFont.fit(g, sub.getString(), cx - width / 2, 71, width, viewer == 1 ? BLUE : -1, false);
        }
        beacons(g, mc);
        if (recent(opened, 340) && CharaClientConfig.enabled()) {
            if (CharaClientConfig.full() && age % 170 < 100) {
                g.fill(0, 0, g.guiWidth(), g.guiHeight(), 0xFF000000);
                CharaSprite.HEART.draw(g, 0, cx, cy, 1.1F);
            } else if (!CharaClientConfig.full()) {
                g.fill(0, 0, g.guiWidth(), g.guiHeight(), (int) (72 * Math.sin(age * Math.PI / 340)) << 24);
            }
        }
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
            (e.blueIcon() ? CharaSprite.HEART_BLUE : CharaSprite.HEART).draw(g, 0, x, y, .55F);
            g.drawCenteredString(mc.font, label("distant", Math.round(offset.length())), x, y + 6, e.blueIcon() ? BLUE : RED);
        }
    }
}
