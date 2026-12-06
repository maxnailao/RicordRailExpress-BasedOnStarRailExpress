package org.agmas.noellesroles.client.transition;

import com.mojang.math.Axis;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.client.StatusBarHUD;
import io.wifi.starrailexpress.client.gui.HudMoodRenderer;
import io.wifi.starrailexpress.client.ui.SRETheme;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.game.transition.RoleTransitionPayload;
import org.agmas.noellesroles.utils.RoleUtils;

import java.util.Random;

final class RoleTransitionAnimation {
    static final int STRIKE_MS = 460;
    private static final int GRAND_MS = 2800;
    private static final int QUICK_MS = 900;
    private static final int OPEN_MS = 280;
    private static final int FOLD_MS = 2220;
    private static final int LABEL_FADE_MS = 200;
    private static final int FOLDED_MS = 2620;
    private static final int FLAG_W = 14;
    private static final int FLAG_H = 17;
    private static final int TICKET_H = 30;
    private static final int COLLAPSED_W = 24;
    private static final int TEXT_INSET = 29;
    private static final int TAIL_INSET = 8;

    private final SRERole newRole;
    private final RoleTransitionPalette palette;
    private final ResourceLocation oldFlag;
    private final ResourceLocation newFlag;
    private final String name;
    private final String goal;
    private final long startedAt;
    private final boolean quick;
    private final RoleTransitionSoundPlayer sound;
    private final Ember[] embers = new Ember[12];

    RoleTransitionAnimation(RoleTransitionPayload payload, SRERole displayRole, SRERole newRole,
            RoleTransitionPalette palette, long startedAt) {
        this.newRole = newRole;
        this.palette = palette;
        this.startedAt = startedAt;
        quick = payload.quick();
        oldFlag = HudMoodRenderer.getMoodIconByTeam(displayRole);
        newFlag = HudMoodRenderer.getMoodIconByTeam(newRole);
        name = singleLine(RoleUtils.getRoleName(newRole).getString());
        var roleGoal = newRole.getGoal();
        String goalLine = roleGoal == null ? "" : singleLine(roleGoal.getString());
        goal = goalLine.isBlank() ? name : goalLine;
        sound = new RoleTransitionSoundPlayer(payload);

        if (!quick) {
            Random random = new Random(31L * payload.oldRoleId().hashCode() + payload.newRoleId().hashCode());
            for (int i = 0; i < embers.length; i++) {
                float speed = 16F + random.nextFloat() * 23F;
                float direction = i % 3 == 0 ? -1F : 1F;
                embers[i] = new Ember(direction * speed, direction * speed * 0.57F - 5F + random.nextFloat() * 9F,
                        260 + random.nextInt(270), i % 4 == 0 ? 2 : 1, random.nextFloat());
            }
        }
    }

    private static String singleLine(String text) {
        return text.replace('\n', ' ').replace('\r', ' ').strip();
    }

    SRERole newRole() {
        return newRole;
    }

    RoleTransitionPalette palette() {
        return palette;
    }

    boolean quick() {
        return quick;
    }

    long elapsed() {
        return Util.getMillis() - startedAt;
    }

    int duration() {
        return quick ? QUICK_MS : GRAND_MS;
    }

    int skillStart() {
        return quick ? 100 : 2280;
    }

    int skillEnd() {
        return quick ? 560 : GRAND_MS;
    }

    void updateSound(Minecraft client) {
        sound.update(client, elapsed());
    }

    float moodTaskAlpha() {
        if (quick) {
            return 1F;
        }
        long time = elapsed();
        float restoreAt = FOLD_MS + LABEL_FADE_MS * 0.85F;
        return 1F - smooth(time / (float) OPEN_MS) + smooth((time - restoreAt) / (FOLDED_MS - restoreAt));
    }

    void render(GuiGraphics graphics, Font font, int x, int y) {
        long time = elapsed();
        if (quick) {
            renderQuick(graphics, x, y, time);
        } else {
            renderGrand(graphics, font, x, y, time);
        }
    }

    private void renderQuick(GuiGraphics graphics, int x, int y, long time) {
        float width = Math.abs(Mth.cos(Mth.PI * unit(time / 360F)));
        drawFlag(graphics, time < 180 ? oldFlag : newFlag, x, y, width, 1F, 1F);
        float flash = 1F - unit(Math.abs(time - 180) / 70F);
        if (flash > 0F) {
            graphics.fill(x + 6, y - 1, x + 9, y + FLAG_H + 1, color(palette.accent(), flash * 0.45F));
            graphics.fill(x + 7, y, x + 8, y + FLAG_H, color(palette.light(), flash));
        }
        drawRing(graphics, x, y, time, 180, 620);
    }

    private void renderGrand(GuiGraphics graphics, Font font, int x, int y, long time) {
        int ticketX = x - 2;
        int ticketY = y - 4;
        int rightLimit = StatusBarHUD.getInstance().getOccupiedLeftEdge(graphics.guiWidth()) - 5;
        int room = rightLimit - ticketX;
        float close = smooth((time - FOLD_MS) / (float) (FOLDED_MS - FOLD_MS));
        float open = easeOut(time / (float) OPEN_MS) * (1F - close);
        if (time < FOLDED_MS && room >= COLLAPSED_W) {
            int desiredWidth = TEXT_INSET + TAIL_INSET
                    + Math.max(Mth.ceil(font.width(name) * 1.15F), Mth.ceil(font.width(goal) * 0.9F));
            int fullWidth = Math.min(Mth.clamp(desiredWidth, 126, 228), room);
            int ticketWidth = Math.round(Mth.lerp(open, COLLAPSED_W, fullWidth));
            float opacity = smooth(time / 100F) * (1F - close);
            int end = ticketX + ticketWidth;
            drawTicket(graphics, ticketX, ticketY, end, opacity, time);
            graphics.enableScissor(ticketX + 1, ticketY + 1, end - 4, ticketY + TICKET_H - 1);
            drawOverwrite(graphics, ticketX, ticketY, ticketWidth, time);
            drawAmbientEmbers(graphics, ticketX, ticketY, ticketWidth, time, opacity);
            if (fullWidth > TEXT_INSET + TAIL_INSET + 8) {
                float labelOpacity = 1F - smooth((time - FOLD_MS) / (float) LABEL_FADE_MS);
                drawLabels(graphics, font, ticketX + TEXT_INSET, ticketY,
                        fullWidth - TEXT_INSET - TAIL_INSET, time, labelOpacity);
            }
            graphics.disableScissor();
        }

        if (time < STRIKE_MS) {
            float charge = smooth((time - 160F) / 300F);
            graphics.fillGradient(x - 1, y - 1, x + FLAG_W + 1, y + FLAG_H + 1,
                    color(palette.accent(), 0.13F * charge), color(palette.accent(), 0.28F * charge));
            drawFlag(graphics, oldFlag, x, y, 1F, 1F, 1F);
        } else {
            drawNewFlag(graphics, x, y, time);
        }
        drawSlash(graphics, x, y, Math.max(COLLAPSED_W, room), time);
        drawBurst(graphics, x, y, time);
    }

    private void drawTicket(GuiGraphics graphics, int x, int y, int end, float alpha, long time) {
        float pulse = 0.81F + 0.12F * Mth.sin(time * 0.006F);
        int trim = color(palette.accent(), alpha * pulse);
        int inner = color(palette.trim(), alpha * 0.86F);
        // 右侧剪口向内收两级，逐段延续同一条垂直渐变。
        drawTicketBand(graphics, x, y, end, 1, 12, alpha);
        drawTicketBand(graphics, x, y, end - 2, 12, 13, alpha);
        drawTicketBand(graphics, x, y, end - 4, 13, 17, alpha);
        drawTicketBand(graphics, x, y, end - 2, 17, 18, alpha);
        drawTicketBand(graphics, x, y, end, 18, 29, alpha);

        graphics.fill(x + 1, y, end - 2, y + 1, trim);
        graphics.fill(x + 1, y + 29, end - 2, y + 30, trim);
        graphics.fill(x, y + 1, x + 1, y + 29, trim);
        graphics.fill(x + 2, y + 2, end - 3, y + 3, inner);
        graphics.fill(x + 2, y + 27, end - 3, y + 28, inner);
        graphics.fill(end - 2, y + 1, end, y + 12, trim);
        graphics.fill(end - 2, y + 18, end, y + 29, trim);
        graphics.fill(end - 4, y + 12, end - 2, y + 13, trim);
        graphics.fill(end - 5, y + 13, end - 4, y + 17, trim);
        graphics.fill(end - 4, y + 17, end - 2, y + 18, trim);

        for (int dash = 4; dash < 26; dash += 4) {
            graphics.fill(x + 22, y + dash, x + 23, y + dash + 2, inner);
        }
    }

    private void drawTicketBand(GuiGraphics graphics, int x, int y, int end, int from, int to, float alpha) {
        int top = SRETheme.blendColors(palette.top(), palette.bottom(), from / (float) TICKET_H);
        int bottom = SRETheme.blendColors(palette.top(), palette.bottom(), to / (float) TICKET_H);
        graphics.fillGradient(x, y + from, end, y + to, color(top, alpha * 0.92F), color(bottom, alpha * 0.92F));
    }

    private void drawLabels(GuiGraphics graphics, Font font, int x, int y, int width, long time, float opacity) {
        float rise = easeOut((time - 560F) / 280F);
        float nameX = x + 8F * (1F - rise);
        float nameScale = fittedScale(font, name, width - (nameX - x), 1.15F);
        int nameColor = SRETheme.blendColors(palette.accent(), palette.light(), 0.63F);
        drawLabel(graphics, font, name, nameX, y + 5, nameScale, color(nameColor, rise * opacity));

        float sweep = (time - 760F) / 660F;
        if (sweep > 0F && sweep < 1F) {
            int glintX = Math.round(nameX + Mth.lerp(sweep, -8F, font.width(name) * nameScale + 8F));
            graphics.enableScissor(glintX - 5, y + 4, glintX + 6, y + 16);
            float strength = Mth.sin(Mth.PI * sweep) * rise * opacity;
            drawLabel(graphics, font, name, nameX, y + 5, nameScale, color(palette.light(), 0.66F * strength));
            graphics.disableScissor();
            graphics.enableScissor(glintX - 2, y + 4, glintX + 3, y + 16);
            drawLabel(graphics, font, name, nameX, y + 5, nameScale, color(0xFFFFFF, 0.85F * strength));
            graphics.disableScissor();
        }

        float revealGoal = smooth((time - 660F) / 380F);
        int goalColor = SRETheme.blendColors(palette.light(), palette.trim(), 0.25F);
        drawLabel(graphics, font, goal, x, y + 18, fittedScale(font, goal, width, 0.9F),
                color(goalColor, revealGoal * opacity));
    }

    private static float fittedScale(Font font, String text, float width, float maximum) {
        return Math.min(maximum, width / Math.max(1, font.width(text)));
    }

    private static void drawLabel(GuiGraphics graphics, Font font, String text, float x, int y, float scale, int color) {
        if (color >>> 24 < 5) {
            return;
        }
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(x, y, 0);
        pose.scale(scale, scale, 1F);
        graphics.drawString(font, text, 0, 0, color, false);
        pose.popPose();
    }

    private void drawNewFlag(GuiGraphics graphics, int x, int y, long time) {
        float swap = unit((time - STRIKE_MS) / 220F);
        float dock = unit((time - 2300F) / 500F);
        float scale = 1F + 0.30F * recoil(swap);
        if (time >= 2300) {
            scale += 0.32F * recoil(dock);
        }
        drawFlag(graphics, newFlag, x, y, scale, scale, 1F);

        if (swap < 1F) {
            float distance = easeOut(swap) * 4F;
            float alpha = (1F - swap) * 0.86F;
            int seam = y + FLAG_H / 2;
            graphics.enableScissor(x - 6, y - 6, x + FLAG_W + 6, seam - Math.round(distance * 0.5F));
            drawFlag(graphics, oldFlag, x - distance, y - distance * 0.5F, 1F, 1F, alpha);
            graphics.disableScissor();
            graphics.enableScissor(x - 6, seam + Math.round(distance * 0.5F), x + FLAG_W + 6, y + FLAG_H + 6);
            drawFlag(graphics, oldFlag, x + distance, y + distance * 0.5F, 1F, 1F, alpha);
            graphics.disableScissor();
        }
        drawRing(graphics, x, y, time, 2300, GRAND_MS);
    }

    private static void drawFlag(GuiGraphics graphics, ResourceLocation sprite, float x, float y,
            float scaleX, float scaleY, float alpha) {
        if (scaleX < 0.01F || alpha < 0.01F) {
            return;
        }
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(x + FLAG_W / 2F, y + FLAG_H / 2F, 0F);
        pose.scale(scaleX, scaleY, 1F);
        pose.translate(-FLAG_W / 2F, -FLAG_H / 2F, 0F);
        graphics.setColor(1F, 1F, 1F, alpha);
        graphics.blitSprite(sprite, 0, 0, FLAG_W, FLAG_H);
        graphics.setColor(1F, 1F, 1F, 1F);
        pose.popPose();
    }

    private void drawRing(GuiGraphics graphics, int x, int y, long time, int start, int end) {
        if (time < start || time >= end) {
            return;
        }
        float age = (time - start) / (float) (end - start);
        int spread = Math.round(easeOut(age) * 4F);
        float alpha = (1F - smooth(age)) * 0.84F;
        graphics.renderOutline(x - spread, y - spread, FLAG_W + 2 * spread, FLAG_H + 2 * spread,
                color(palette.accent(), alpha));
    }

    private void drawOverwrite(GuiGraphics graphics, int x, int y, int width, long time) {
        float age = (time - STRIKE_MS) / 260F;
        if (age < 0F || age >= 1F) {
            return;
        }
        float wave = easeOut(age) * (width + 22);
        float alpha = (1F - age) * 0.65F;
        drawStreak(graphics, x + wave - 17, y - 5, 0.85F, 50, 13, color(palette.trim(), alpha));
        drawStreak(graphics, x + wave - 4, y - 5, 0.85F, 50, 2, color(palette.accent(), alpha * 0.5F));
    }

    private void drawSlash(GuiGraphics graphics, int x, int y, int room, long time) {
        if (time < OPEN_MS || time >= 720) {
            return;
        }
        float sweep = unit((time - 390F) / 240F);
        float reach = Math.min(51F, room - 7F);
        float tipX = x + Mth.lerp(easeOut(sweep), -5F, reach);
        float tipY = y + (tipX - x) * 0.57F + 1F;
        float opacity = smooth((time - OPEN_MS) / 160F) * (1F - smooth((time - STRIKE_MS) / 260F));
        if (time < 390) {
            graphics.fill(x, y - 4, x + 3, y - 3, color(palette.accent(), opacity));
            return;
        }
        int length = Math.min(28, 4 + Math.round(sweep * 48F));
        float startX = tipX - length * 0.87F;
        float startY = tipY - length * 0.49F;
        graphics.enableScissor(Math.max(0, x - 8), Math.max(0, y - 9), x + Math.round(reach) + 2, y + 29);
        drawStreak(graphics, startX, startY, 0.52F, length, 7, color(palette.trim(), opacity * 0.65F));
        drawStreak(graphics, startX, startY, 0.52F, length, 3, color(palette.accent(), opacity));
        drawStreak(graphics, startX + 3F, startY + 1.5F, 0.52F, length - 3, 1,
                color(palette.light(), opacity));
        graphics.disableScissor();
    }

    private static void drawStreak(GuiGraphics graphics, float x, float y, float angle, int length, int width, int color) {
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(x, y, 0F);
        pose.mulPose(Axis.ZP.rotation(angle));
        graphics.fill(0, -width / 2, length, (width + 1) / 2, color);
        pose.popPose();
    }

    private void drawBurst(GuiGraphics graphics, int x, int y, long time) {
        long age = time - STRIKE_MS;
        if (age < 0 || age >= 530) {
            return;
        }
        float seconds = age / 1000F;
        for (Ember ember : embers) {
            float life = age / (float) ember.lifetime();
            if (life >= 1F) {
                continue;
            }
            int px = Math.round(x + 7F + ember.vx() * seconds);
            int py = Math.round(y + 8F + ember.vy() * seconds + 34F * seconds * seconds);
            int tint = SRETheme.blendColors(palette.trim(), palette.accent(), ember.brightness());
            graphics.fill(px, py, px + ember.size(), py + ember.size(), color(tint, 0.88F * (1F - life)));
        }
    }

    private void drawAmbientEmbers(GuiGraphics graphics, int x, int y, int width, long time, float alpha) {
        if (time < 720 || width < 42) {
            return;
        }
        for (int i = 0; i < 4; i++) {
            float age = ((time - 720 + 223 * i) % 1170) / 1170F;
            int px = x + 25 + (width - 31) * (i + 1) / 5 + Math.round(2F * Mth.sin(age * Mth.PI));
            int py = y + 25 - Math.round(age * (11F + i * 2F));
            float opacity = Mth.sin(age * Mth.PI) * alpha * 0.32F;
            graphics.fill(px, py, px + 1, py + 1, color(palette.accent(), opacity));
        }
    }

    private static float recoil(float t) {
        return (1F - t) * (1F - t) * Mth.cos(t * Mth.PI * 2.25F);
    }

    static float easeOut(float value) {
        float remaining = 1F - unit(value);
        return 1F - remaining * remaining * remaining;
    }

    static float smooth(float value) {
        float t = unit(value);
        return t * t * (3F - 2F * t);
    }

    private static float unit(float value) {
        return Mth.clamp(value, 0F, 1F);
    }

    private static int color(int rgb, float alpha) {
        return (Math.round(unit(alpha) * 255F) << 24) | (rgb & 0xFFFFFF);
    }

    private record Ember(float vx, float vy, int lifetime, int size, float brightness) {
    }
}
