package org.agmas.noellesroles.client.transition;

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
import org.agmas.noellesroles.game.transition.RoleTransitionTheme;
import org.agmas.noellesroles.game.transition.RoleTransitionTier;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import org.joml.Quaternionf;

import java.util.Random;

final class RoleTransitionAnimation {
    static final int STRIKE_MS = 460;
    private static final int GRAND_MS = 2800;
    private static final int NORMAL_MS = 2000;
    private static final int QUICK_MS = 900;
    private static final int OPEN_MS = 280;
    private static final int LABEL_FADE_MS = 200;
    private static final int FLAG_W = 14;
    private static final int FLAG_H = 17;
    private static final int TICKET_H = 30;
    private static final int COLLAPSED_W = 24;
    private static final int TEXT_INSET = 29;
    private static final int TAIL_INSET = 8;
    private static final Quaternionf OVERWRITE_ANGLE = new Quaternionf().rotationZ(0.85F);
    private static final Quaternionf SLASH_ANGLE = new Quaternionf().rotationZ(0.52F);

    private final SRERole newRole;
    private final RoleTransitionPalette palette;
    private final ResourceLocation oldFlag;
    private final ResourceLocation newFlag;
    private final String name;
    private final String goal;
    private final long startedAt;
    private final boolean quick;
    private final boolean opening;
    private final RoleTransitionTheme theme;
    private final int duration;
    private final int foldAt;
    private final int foldedAt;
    private final int nameWidth;
    private final int goalWidth;
    private final Quaternionf flip = new Quaternionf();
    private final RoleTransitionSoundPlayer sound;
    private final Ember[] embers = new Ember[12];

    RoleTransitionAnimation(RoleTransitionPayload payload, SRERole displayRole, SRERole newRole,
            RoleTransitionTheme theme, RoleTransitionPalette palette, Font font, long startedAt,
            boolean playSound) {
        this.newRole = newRole;
        this.palette = palette;
        this.startedAt = startedAt;
        quick = payload.quick();
        opening = payload.openingTicket();
        this.theme = theme;
        duration = quick ? QUICK_MS : !opening && RoleTransitionTier.GRAND.id().equals(payload.tierId())
                ? GRAND_MS : NORMAL_MS;
        foldAt = duration - 580;
        foldedAt = duration - 180;
        oldFlag = ticketFlag(displayRole);
        newFlag = ticketFlag(newRole);
        name = singleLine(RoleUtils.getRoleName(newRole).getString());
        var roleGoal = newRole.getGoal();
        String goalLine = roleGoal == null ? "" : singleLine(roleGoal.getString());
        goal = goalLine.isBlank() ? name : goalLine;
        nameWidth = font.width(name);
        goalWidth = font.width(goal);
        sound = playSound ? new RoleTransitionSoundPlayer(payload, theme) : null;

        if (!quick && theme == RoleTransitionTheme.CORRUPTION) {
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

    private static ResourceLocation ticketFlag(SRERole role) {
        return ModRoles.isLooseEndVariant(role) ? HudMoodRenderer.MOOD_KILLER : HudMoodRenderer.getMoodIconByTeam(role);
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
        return duration;
    }

    int skillStart() {
        return quick ? 100 : foldAt + 60;
    }

    int skillEnd() {
        return quick ? 560 : duration;
    }

    void updateSound(Minecraft client) {
        if (sound != null) {
            sound.update(client, elapsed());
        }
    }

    float moodTaskAlpha() {
        if (quick) {
            return 1F;
        }
        long time = elapsed();
        float restoreAt = foldAt + LABEL_FADE_MS * 0.85F;
        return 1F - smooth(time / (float) OPEN_MS) + smooth((time - restoreAt) / (foldedAt - restoreAt));
    }

    void render(GuiGraphics graphics, Font font, int x, int y) {
        long time = elapsed();
        if (quick) {
            renderQuick(graphics, x, y, time);
        } else {
            renderTicket(graphics, font, x, y, time);
        }
    }

    private void renderQuick(GuiGraphics graphics, int x, int y, long time) {
        float progress = smooth(time / 360F);
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(x + FLAG_W / 2F, y + FLAG_H / 2F, 0);
        pose.mulPose(flip.rotationY(Mth.PI * (time < 180 ? progress : progress - 1F)));
        graphics.blitSprite(time < 180 ? oldFlag : newFlag, -FLAG_W / 2, -FLAG_H / 2, FLAG_W, FLAG_H);
        pose.popPose();
        float flash = 1F - unit(Math.abs(time - 180) / 70F);
        if (flash > 0F) {
            graphics.fill(x + 6, y - 1, x + 9, y + FLAG_H + 1, color(palette.accent(), flash * 0.45F));
            graphics.fill(x + 7, y, x + 8, y + FLAG_H, color(palette.light(), flash));
        }
        drawRing(graphics, x, y, time, 180, 620);
    }

    private void renderTicket(GuiGraphics graphics, Font font, int x, int y, long time) {
        int ticketX = x - 2;
        int ticketY = y - 4;
        int rightLimit = StatusBarHUD.getInstance().getOccupiedLeftEdge(graphics.guiWidth()) - 5;
        int room = rightLimit - ticketX;
        float close = smooth((time - foldAt) / (float) (foldedAt - foldAt));
        float open = easeOut(time / (float) OPEN_MS) * (1F - close);
        if (time < foldedAt && room >= COLLAPSED_W) {
            int desiredWidth = TEXT_INSET + TAIL_INSET
                    + Math.max(Mth.ceil(nameWidth * 1.15F), Mth.ceil(goalWidth * 0.9F));
            int fullWidth = Math.min(Mth.clamp(desiredWidth, 126, 228), room);
            int ticketWidth = Math.round(Mth.lerp(open, COLLAPSED_W, fullWidth));
            float opacity = smooth(time / 100F) * (1F - close);
            int end = ticketX + ticketWidth;
            drawTicket(graphics, ticketX, ticketY, end, opacity, time);
            graphics.enableScissor(ticketX + 1, ticketY + 1, end - 4, ticketY + TICKET_H - 1);
            drawTicketEffect(graphics, ticketX, ticketY, ticketWidth, time, opacity);
            if (fullWidth > TEXT_INSET + TAIL_INSET + 8) {
                float labelOpacity = 1F - smooth((time - foldAt) / (float) LABEL_FADE_MS);
                drawLabels(graphics, font, ticketX + TEXT_INSET, ticketY,
                        fullWidth - TEXT_INSET - TAIL_INSET, time, labelOpacity);
            }
            graphics.disableScissor();
        }

        if (theme != RoleTransitionTheme.CORRUPTION) {
            drawThemeFlag(graphics, x, y, time);
            return;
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

    private void drawTicketEffect(GuiGraphics graphics, int x, int y, int width, long time, float alpha) {
        float strike = smooth(1F - Math.abs(time - STRIKE_MS) / 220F) * alpha;
        switch (theme) {
            case AWAKENING -> {
                float sweep = unit(time / 540F);
                int head = x + Math.round((width + 18) * sweep);
                for (int row = 4; row < TICKET_H - 3; row++) {
                    int px = head - row / 2;
                    int relief = (row & 3) == 0 ? palette.light() : palette.accent();
                    graphics.fill(px - 14, y + row, px, y + row + 1, color(relief, 0.26F * alpha * (1F - sweep)));
                    graphics.fill(px, y + row, px + 1, y + row + 1,
                            color(palette.light(), 0.72F * alpha * (1F - sweep)));
                }
            }
            case CORRUPTION -> {
                drawOverwrite(graphics, x, y, width, time);
                drawAmbientEmbers(graphics, x, y, width, time, alpha);
            }
            case DISGUISE -> {
                int seam = y + TICKET_H / 2;
                graphics.fill(x + 2, seam, x + width - 3, seam + 1, color(palette.bottom(), 0.9F * alpha));
                for (int px = x + 4; px < x + width - 4; px += 12) {
                    graphics.fill(px, seam - 2, px + 1, seam + 3, color(palette.accent(), strike * 0.5F));
                }
                graphics.fill(x + 2, seam, x + width - 3, seam + 1, color(palette.light(), strike));
            }
            case FATE -> {
                float travel = easeOut(time / (float) STRIKE_MS);
                int cursor = x + 3 + Math.round((width - 9) * travel);
                for (int px = x + 5; px < x + width - 5; px += 5) {
                    graphics.fill(px, y + 24, px + 1, y + 26,
                            color(px < cursor ? palette.light() : palette.trim(), 0.65F * alpha));
                }
                graphics.fill(cursor - 1, y + 23, cursor + 1, y + 27, color(palette.accent(), alpha));
                if (time >= STRIKE_MS) {
                    graphics.fill(x + width - 10, y + 13, x + width - 5, y + 17, color(palette.bottom(), alpha));
                    graphics.fill(x + width - 9, y + 12, x + width - 6, y + 18, color(palette.bottom(), alpha));
                    graphics.fill(x + width - 9, y + 17, x + width - 6, y + 18, color(palette.light(), strike));
                }
            }
            case FACTION -> {
                float sweep = unit(time / 500F);
                int cursor = x + Math.round((width - 4) * sweep);
                graphics.fill(cursor, y + 3, cursor + 1, y + 27, color(palette.light(), alpha * (1F - sweep) * 0.32F));
            }
        }
    }

    private void drawThemeFlag(GuiGraphics graphics, int x, int y, long time) {
        ResourceLocation flag = opening || time >= STRIKE_MS ? newFlag : oldFlag;
        float impact = unit((time - STRIKE_MS) / 450F);
        int cx = x + FLAG_W / 2;
        int cy = y + FLAG_H / 2;
        switch (theme) {
            case AWAKENING -> {
                drawFlag(graphics, flag, x, y, 1F, 1F, 1F);
                if (time >= STRIKE_MS && impact < 1F) {
                    float spread = easeOut(impact);
                    tickRing(graphics, cx, cy, 8 + spread * 8, impact * 0.28F, palette.accent(), 1F - impact);
                    tickRing(graphics, cx, cy, 6 + spread * 5, -impact * 0.2F, palette.light(), 1F - impact);
                    int reach = 2 + Math.round(spread * 9);
                    graphics.fill(cx - reach, cy, cx + reach + 1, cy + 1, color(palette.light(), 1F - impact));
                    graphics.fill(cx, cy - reach, cx + 1, cy + reach + 1, color(palette.light(), 1F - impact));
                }
            }
            case DISGUISE -> drawFlapFlag(graphics, x, y, time);
            case FATE -> {
                drawFlag(graphics, flag, x, y, 1F, 1F, 1F);
                float lock = easeOut(time / (float) STRIKE_MS);
                if (time < STRIKE_MS || impact < 1F) {
                    float radius = 14F - lock * 6F + 10F * easeOut(impact);
                    tickRing(graphics, cx, cy, radius, -4F * (1F - lock), palette.accent(), (1F - impact) * 0.9F);
                    tickRing(graphics, cx, cy, radius - 3, 3.5F * (1F - lock), palette.light(), (1F - impact) * 0.8F);
                }
            }
            case FACTION -> {
                float reveal = opening ? smooth(time / 310F) : 1F;
                float turn = opening ? Math.max(0.12F, reveal) : Math.max(0.04F,
                        smooth(Math.abs(time - STRIKE_MS) / 175F));
                drawFlag(graphics, flag, x, y, turn, 1F, opening ? reveal : 1F);
            }
            default -> { }
        }
        drawRing(graphics, x, y, time, foldedAt, duration);
    }

    private void drawFlapFlag(GuiGraphics graphics, int x, int y, long time) {
        int seam = y + FLAG_H / 2;
        float turn = Mth.cos(Mth.HALF_PI * smooth((time - 270F) / 190F));
        float unfold = Mth.sin(Mth.HALF_PI * smooth((time - STRIKE_MS) / 175F));
        graphics.enableScissor(x, y - 1, x + FLAG_W, seam);
        if (time < STRIKE_MS) {
            drawFlag(graphics, oldFlag, x, y + FLAG_H / 2F * (1F - turn), 1F, turn, 1F);
        } else {
            drawFlag(graphics, newFlag, x, y, 1F, 1F, 1F);
        }
        graphics.disableScissor();
        graphics.enableScissor(x, seam, x + FLAG_W, y + FLAG_H + 1);
        if (time < STRIKE_MS) {
            drawFlag(graphics, oldFlag, x, y, 1F, 1F, 1F);
        } else {
            drawFlag(graphics, newFlag, x, y, 1F, unfold, 1F);
        }
        graphics.disableScissor();
        graphics.fill(x - 2, seam, x + FLAG_W + 2, seam + 1,
                color(palette.light(), smooth(1F - Math.abs(time - STRIKE_MS) / 125F)));
    }

    private static void tickRing(GuiGraphics graphics, int x, int y, float radius, float angle, int rgb, float alpha) {
        for (int i = 0; i < 20; i++) {
            float theta = angle + i * (Mth.TWO_PI / 20F);
            float sin = Mth.sin(theta);
            float cos = Mth.cos(theta);
            int px = Math.round(x + radius * cos);
            int py = Math.round(y + radius * sin);
            int tx = Math.round(x + (radius + 1.4F) * cos);
            int ty = Math.round(y + (radius + 1.4F) * sin);
            graphics.fill(Math.min(px, tx), Math.min(py, ty), Math.max(px, tx) + 1,
                    Math.max(py, ty) + 1, color(rgb, alpha));
        }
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
        if (theme == RoleTransitionTheme.DISGUISE && time < 650) {
            drawFlapLabels(graphics, font, x, y, width, time, opacity);
            return;
        }
        int revealAt = opening ? 90 : theme == RoleTransitionTheme.DISGUISE ? 375 : 485;
        float rise = easeOut((time - revealAt) / 250F);
        float nameX = x + 8F * (1F - rise);
        float nameScale = fittedScale(nameWidth, width - (nameX - x), 1.15F);
        int nameColor = SRETheme.blendColors(palette.accent(), palette.light(), 0.63F);
        drawLabel(graphics, font, name, nameX, y + 5, nameScale, color(nameColor, rise * opacity));

        float sweep = (time - revealAt - 170F) / 560F;
        if (sweep > 0F && sweep < 1F) {
            int glintX = Math.round(nameX + Mth.lerp(sweep, -8F, nameWidth * nameScale + 8F));
            graphics.enableScissor(glintX - 5, y + 4, glintX + 6, y + 16);
            float strength = Mth.sin(Mth.PI * sweep) * rise * opacity;
            drawLabel(graphics, font, name, nameX, y + 5, nameScale, color(palette.light(), 0.66F * strength));
            graphics.disableScissor();
            graphics.enableScissor(glintX - 2, y + 4, glintX + 3, y + 16);
            drawLabel(graphics, font, name, nameX, y + 5, nameScale, color(0xFFFFFF, 0.85F * strength));
            graphics.disableScissor();
        }

        float revealGoal = smooth((time - revealAt - 100F) / 340F);
        int goalColor = SRETheme.blendColors(palette.light(), palette.trim(), 0.25F);
        drawLabel(graphics, font, goal, x, y + 18, fittedScale(goalWidth, width, 0.9F),
                color(goalColor, revealGoal * opacity));
    }

    private void drawFlapLabels(GuiGraphics graphics, Font font, int x, int y, int width, long time, float opacity) {
        int seam = y + TICKET_H / 2;
        if (time < STRIKE_MS) {
            float fold = Mth.cos(Mth.HALF_PI * smooth((time - 270F) / 190F));
            int ink = color(palette.trim(), opacity * smooth(time / 120F));
            for (int i = 0; i < width - 6; i += 9) {
                int row = seam - Math.round((5 + i % 4) * fold);
                graphics.fill(x + i, row, x + i + 5, row + 1, ink);
                graphics.fill(x + i, seam + 6, x + i + 3, seam + 7, ink);
            }
            return;
        }
        float unfold = smooth((time - STRIKE_MS) / 190F);
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(0, seam, 0);
        pose.scale(1F, Math.max(0.01F, unfold), 1F);
        drawLabel(graphics, font, name, x, -10, fittedScale(nameWidth, width, 1.15F),
                color(palette.light(), opacity * unfold));
        drawLabel(graphics, font, goal, x, 3, fittedScale(goalWidth, width, 0.9F),
                color(palette.light(), opacity * smooth((time - STRIKE_MS - 45F) / 195F)));
        pose.popPose();
    }

    private static float fittedScale(int textWidth, float width, float maximum) {
        return Math.min(maximum, width / Math.max(1, textWidth));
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
        float dock = unit((time - foldedAt) / (float) (duration - foldedAt));
        float scale = 1F + 0.30F * recoil(swap);
        if (time >= foldedAt) {
            scale += 0.32F * recoil(dock);
        }
        drawFlag(graphics, newFlag, x, y, scale, scale, 1F);

        if (swap < 1F) {
            float distance = easeOut(swap) * 4F;
            float alpha = (1F - swap) * 0.86F;
            int gap = Math.round(distance * 0.5F);
            for (int dx = -4; dx < FLAG_W + 4; dx += 3) {
                int seam = y + 4 + Math.round(dx * 0.52F);
                graphics.enableScissor(x + dx, y - 5, x + dx + 3, seam - gap);
                drawFlag(graphics, oldFlag, x - distance, y - distance * 0.5F, 1F, 1F, alpha);
                graphics.disableScissor();
                graphics.enableScissor(x + dx, seam + gap, x + dx + 3, y + FLAG_H + 5);
                drawFlag(graphics, oldFlag, x + distance, y + distance * 0.5F, 1F, 1F, alpha);
                graphics.disableScissor();
            }
        }
        drawRing(graphics, x, y, time, foldedAt, duration);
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
        drawStreak(graphics, x + wave - 17, y - 5, OVERWRITE_ANGLE, 50, 13, color(palette.trim(), alpha));
        drawStreak(graphics, x + wave - 4, y - 5, OVERWRITE_ANGLE, 50, 2, color(palette.accent(), alpha * 0.5F));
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
        drawStreak(graphics, startX, startY, SLASH_ANGLE, length, 7, color(palette.trim(), opacity * 0.65F));
        drawStreak(graphics, startX, startY, SLASH_ANGLE, length, 3, color(palette.accent(), opacity));
        drawStreak(graphics, startX + 3F, startY + 1.5F, SLASH_ANGLE, length - 3, 1,
                color(palette.light(), opacity));
        graphics.disableScissor();
    }

    private static void drawStreak(GuiGraphics graphics, float x, float y, Quaternionf angle,
            int length, int width, int color) {
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(x, y, 0F);
        pose.mulPose(angle);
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

    static int color(int rgb, float alpha) {
        return (Math.round(unit(alpha) * 255F) << 24) | (rgb & 0xFFFFFF);
    }

    private record Ember(float vx, float vy, int lifetime, int size, float brightness) {
    }
}
