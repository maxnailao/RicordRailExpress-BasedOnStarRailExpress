package org.agmas.noellesroles.game.roles.neutral.chara.client;

import io.wifi.starrailexpress.util.ClientHighlightCache;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import org.agmas.noellesroles.mixin.client.roles.chara.CharaKeyAccessor;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaSounds;

import java.util.UUID;

/** 演出强度只影响声画。名单由服务端确认，不能用旁观模式或计划倒计时推断死亡。 */
public final class CharaAfterlife {
    private static UUID owner;
    private static boolean won, pendingWait, judge, triedChat, triedLeave, lastSeen, star;
    private static long died, echo, spoke, pulse, rewind;
    private static int cue, survivors, initial;
    private static String line = "";
    private static boolean showStar;
    private static final int RED = 0xFFFF3547;
    private static final int BLUE = 0xFF65E2FF;

    private CharaAfterlife() {}

    public static boolean active() {
        return owner != null;
    }

    static void clear() {
        if (active()) ClientHighlightCache.clearOnClient(Minecraft.getInstance().player);
        owner = null;
        rewind = died = echo = spoke = pulse = 0;
        survivors = initial = cue = 0;
        won = pendingWait = triedChat = triedLeave = lastSeen = star = judge = false;
        line = "";
        showStar = false;
    }

    static void receive(CompoundTag tag) {
        String action = tag.getString("afterlife");
        boolean blue = tag.getBoolean("judge");
        clear();
        judge = blue;
        won = action.equals("win");
        if (action.equals("death") || action.equals("resume")) {
            owner = tag.getUUID("owner");
            var mc = Minecraft.getInstance();
            if (mc.screen instanceof ChatScreen) mc.setScreen(null);
            mc.gui.setOverlayMessage(Component.empty(), false);
            died = Util.getMillis();
            if (action.equals("resume")) {
                died -= 4000;
                cue = 4;
            }
            ClientHighlightCache.clearOnClient(Minecraft.getInstance().player);
        } else if (action.equals("rewind") && CharaClientConfig.enabled()) {
            rewind = Util.getMillis();
        }
    }

    static void progress(CompoundTag tag) {
        if (!active() || !owner.equals(tag.getUUID("owner"))) return;
        int remaining = tag.getInt("survivors");
        long now = Util.getMillis();
        if (remaining < survivors && now - died > 3000 && (echo == 0 || now - echo > 1300)) {
            echo = now;
            if (remaining > 1 && (spoke == 0 || now - spoke > 12000)) speak("echo");
        }
        initial = tag.getInt("initialSurvivors");
        survivors = remaining;
        if (remaining == 1 && !lastSeen && now - died > 3000) {
            lastSeen = true;
            speak("last");
        }
    }

    private static void speak(String key) {
        spoke = Util.getMillis();
        line = text(key);
        showStar = key.equals("star");
    }

    private static String text(String key) {
        return Component.translatable("hud.noellesroles.chara.afterlife." + key).getString();
    }

    public static void attempt(boolean chat) {
        long now = Util.getMillis();
        if (!active() || !CharaClientConfig.enabled() || now - died < 3200 || now - spoke < 4000) return;
        if (chat && !triedChat) {
            triedChat = true;
            speak("chat");
        } else if (!chat && !triedLeave) {
            triedLeave = true;
            speak("leave");
        }
    }

    static void waitForErase() {
        // 最后一人死亡和 LV 20 可以在同一刻到达，先让死亡时关闭界面的请求执行完。
        pendingWait = true;
    }

    static void endWait() {
        won = pendingWait = false;
    }

    static void tick(Minecraft mc) {
        if (pendingWait && mc.player != null) {
            pendingWait = false;
            mc.setScreen(new CharaEraseChoiceScreen(false, false));
        }
        if ((!active() && rewind == 0) || mc.player == null || !CharaClientConfig.enabled()) return;
        if (!active()) {
            if (Util.getMillis() - rewind > 2500) rewind = 0;
            else if (Util.getMillis() - rewind >= 380 && cue == 0) {
                cue = 1;
                if (Util.getMillis() - rewind < 950)
                    CharaGenocideHud.sound(SoundEvents.WARDEN_HEARTBEAT, .36F, 1.2F);
            }
            return;
        }
        long now = Util.getMillis(), age = now - died;
        if (mc.screen == null && ((CharaKeyAccessor) mc.options.keyShift).chara$held()) attempt(false);
        if (age > 1300 && age < 2350 && (mc.player.tickCount & 3) == 0)
            CharaGenocideHud.sound(CharaSounds.TXT_NARRATOR, .18F, 1F);
        float gain = CharaClientConfig.full() ? .7F : .3F;
        int step = age < 350 ? 1 : age < 800 ? 2 : age < 1100 ? 3 : 4;
        if (cue < step) {
            cue = step;
            if (age < 1500) CharaGenocideHud.sound(switch (step) {
                case 3 -> CharaSounds.HEART_CRACK;
                case 4 -> CharaSounds.HEART_SHATTER;
                default -> SoundEvents.WARDEN_HEARTBEAT;
            }, gain, step == 2 ? .75F : 1F);
        }
        if (age > 3000 && survivors == 1 && now - pulse > 940) {
            pulse = now;
            CharaGenocideHud.sound(SoundEvents.WARDEN_HEARTBEAT, gain * .45F, .84F);
        }
        if (age > 3000 && !star && CharaGenocideHud.secondsLeft() <= 8 && CharaGenocideHud.secondsLeft() > 0) {
            star = true;
            if (mc.player.getRandom().nextInt(5) == 0 && now - spoke > 4000) speak("star");
        }
    }

    public static float ambience() {
        if (!CharaClientConfig.enabled()) return 1;
        return Util.getMillis() - died < 2800 || survivors == 1 ? 0 : .28F;
    }

    static float erosion() {
        if (!active() || !CharaClientConfig.enabled()) return 0;
        if (!CharaClientConfig.full()) return .18F;
        if (survivors == 1) return 1;
        return survivors * 4 <= initial ? .83F : survivors * 2 <= initial ? .58F : .33F;
    }

    static boolean render(GuiGraphics g) {
        if (!active()) return false;
        long now = Util.getMillis(), age = now - died;
        int w = g.guiWidth(), h = g.guiHeight(), x = w / 2, y = h / 2;
        boolean fx = CharaClientConfig.enabled();
        if (fx && age < 3000) {
            float shade = Mth.clamp(Math.min(age / 270F, (3000 - age) / 450F), 0F, 1F);
            g.fill(0, 0, w, h, Math.round(255 * shade) << 24);
            if (age < 300 && CharaClientConfig.full()) CharaEffects.slash(g, age / 300F);
            else if (age < 800) heart(g, x, y - 14, 1.8F + .16F * Mth.sin(age * .018F));
            else if (age < 1100) CharaSprite.HEART_BREAK.draw(g, 0, x, y - 14, 1.9F);
            else fragments(g, x, y - 14, Math.min(1, (age - 1100) / 480F), judge ? BLUE : RED);
            if (age > 1250) {
                typed(g, text("death"), x, y + 33, age - 1250, -1);
                if (age > 1980) typed(g, text("last_beat"), x, y + 47, age - 1980, judge ? BLUE : RED);
            }
            return true;
        }
        int sec = CharaGenocideHud.secondsLeft();
        String clock = sec / 60 + ":" + (sec % 60 < 10 ? "0" : "") + sec % 60;
        center(g, text("title"), x, 10, RED);
        center(g, Component.translatable("hud.noellesroles.chara.afterlife.remaining", clock, survivors).getString(), x, 24, -1);
        if (fx && CharaClientConfig.full()) {
            for (int i = 0; i < 12; i++) {
                int offset = (i * 31 + 13) % Math.max(1, w / 9);
                int py = (int)((now / (24 + i) + 37L * i) % h);
                int px = i % 2 == 0 ? offset : w - offset;
                g.fill(px, py, px + 2, py + 2, 0xAFC42035);
            }
        }
        if (fx && survivors == 1) {
            float scale = .85F + .16F * Mth.sin((now - pulse) * .007F);
            whiteHeart(g, x, h - 50, scale);
        } else if (fx && echo != 0 && now - echo < 620) {
            fragments(g, x, h - 54, (now - echo) / 620F, RED);
        }
        if (fx && spoke != 0 && now - spoke < 3300) {
            if (showStar) CharaSprite.SAVEPOINT.draw(g, (int)(now / 150 % 2), x, h - 75, .8F);
            typed(g, line, x, h - 29, now - spoke, -1);
        } else center(g, text("locked"), x, h - 23, 0xFFCEBAC0);
        return true;
    }

    private static void heart(GuiGraphics g, int x, int y, float scale) {
        (judge ? CharaSprite.HEART_BLUE : CharaSprite.HEART).draw(g, 0, x, y, scale);
    }

    private static void whiteHeart(GuiGraphics g, int x, int y, float scale) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(scale, scale, 1);
        g.fill(-6, -5, -1, -3, -1);
        g.fill(1, -5, 6, -3, -1);
        for (int i = 0; i < 4; i++) g.fill(-7 + 2 * i, -3 + 2 * i, 7 - 2 * i, -1 + 2 * i, -1);
        g.pose().popPose();
    }

    private static void fragments(GuiGraphics g, int x, int y, float t, int color) {
        for (int i = 0; i < 8; i++) {
            float angle = i * Mth.PI / 4 + .37F * t;
            int dx = Math.round(Mth.cos(angle) * t * (23 + i * 2));
            int dy = Math.round(Mth.sin(angle) * t * (22 + i));
            g.fill(x + dx, y + dy, x + dx + 3, y + dy + 3, color);
        }
    }

    public static void rewind(GuiGraphics g, long age, float fade) {
        if (rewind == 0 || Util.getMillis() - rewind > 2500 || !CharaClientConfig.enabled()) return;
        int x = g.guiWidth() / 2, y = g.guiHeight() / 2;
        if (age < 380) fragments(g, x, y, 1 - age / 380F, judge ? BLUE : RED);
        else if (fade > .5F) {
            heart(g, x, y - 58, 1.05F);
            CharaSprite.SAVEPOINT.draw(g, (int)(age / 140 % 2), x + 15, y - 65, .5F);
            typed(g, text("return"), x, y + 55, age - 380, 0xFFFFDB6A);
        }
    }

    static boolean won() { return won; }

    static boolean erased(GuiGraphics g, long age) {
        if (!won || !CharaClientConfig.enabled() || age > 3200 || Minecraft.getInstance().player == null) return false;
        String name = Minecraft.getInstance().player.getScoreboardName();
        int x = g.guiWidth() / 2, y = g.guiHeight() / 2;
        g.fill(0, 0, x * 2 + 1, y * 2 + 1, 0xFF000000);
        if (age < 350) whiteHeart(g, x, y, 1 - age / 350F);
        else {
            int cut = Math.clamp((int)((age - 900) * name.length() / 950), 0, name.length());
            center(g, name.substring(0, name.length() - cut) + "_".repeat(cut), x, y - 10, RED);
            if (age > 1950) typed(g, text("erased"), x, y + 15, age - 1950, -1);
        }
        return true;
    }

    private static void typed(GuiGraphics g, String raw, int x, int y, long elapsed, int color) {
        center(g, raw.substring(0, Math.clamp((int)(elapsed / 32), 0, raw.length())), x, y, color);
    }

    private static void center(GuiGraphics g, String raw, int x, int y, int color) {
        var text = CharaFont.text(raw);
        var font = Minecraft.getInstance().font;
        float scale = Math.min(1F, (g.guiWidth() - 16F) / Math.max(1, font.width(text)));
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(scale, scale, 1);
        g.drawCenteredString(font, text, 0, 0, color);
        g.pose().popPose();
    }
}
