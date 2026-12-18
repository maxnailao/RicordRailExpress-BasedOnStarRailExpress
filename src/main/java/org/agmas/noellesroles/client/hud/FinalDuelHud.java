package org.agmas.noellesroles.client.hud;

import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.client.StatusBarHUD;
import io.wifi.starrailexpress.event.client.OnGameFinishedClient;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientWorldEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.client.MomentMusicClient;
import org.agmas.noellesroles.game.moment.MomentType;
import org.agmas.noellesroles.packet.FinalDuelBannerS2CPacket;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * 1v1 最终决斗专属客户端演出 HUD：
 * <ul>
 *   <li>触发瞬间播放 4.2 秒双侧斜切对撞横幅（史上最强 vs 现代最强），无原版 Title 遮挡；</li>
 *   <li>横幅退场后（以及重连/曲目持续期间）在左上角常驻小巧的「♪ 曲名」动态标签，随音乐停止平滑消失。</li>
 * </ul>
 */
public final class FinalDuelHud {

    private static final long BANNER_DURATION_MS = 4200L;
    private static final long ENTER_MS = 340L;
    private static final long FADE_START_MS = 3300L;
    private static final long PILL_HANDOFF_MS = 3150L;
    private static final long PILL_FADE_MS = 420L;

    // 左方「史上最强」赤金/绯红配色
    private static final int LEFT_PRIMARY = 0xFF4B4B;
    private static final int LEFT_GOLD = 0xFFD27D;
    private static final int LEFT_BG_TOP = 0x261015;
    private static final int LEFT_BG_BOT = 0x14080C;

    // 右方「现代最强」冰青/苍蓝配色
    private static final int RIGHT_PRIMARY = 0x38D4FF;
    private static final int RIGHT_ICE = 0xA8F0FF;
    private static final int RIGHT_BG_TOP = 0x0C1D2B;
    private static final int RIGHT_BG_BOT = 0x071019;

    private static final int TEXT_LIGHT = 0xFFF7EE;
    private static final int TEXT_SUB = 0xD8E2EC;

    private static final float[] SPARK_DX = {
            -1.00F, -0.82F, -0.58F, -0.35F, -0.92F, -0.45F, -0.18F,
            1.00F, 0.84F, 0.61F, 0.34F, 0.90F, 0.48F, 0.20F
    };
    private static final float[] SPARK_DY = {
            -0.36F, 0.44F, -0.68F, 0.76F, 0.08F, -0.25F, 0.62F,
            0.34F, -0.48F, 0.66F, -0.74F, -0.10F, 0.28F, -0.58F
    };
    private static final float[] SPARK_SPEED = {
            58F, 46F, 42F, 36F, 64F, 50F, 34F,
            60F, 48F, 44F, 38F, 62F, 52F, 35F
    };

    @Nullable
    private static BannerState banner;
    @Nullable
    private static MomentType displayedPillTrack;
    private static float pillAlpha;
    private static long lastFrameMs;

    private record BannerState(
            MomentType track,
            boolean hasDuelists,
            UUID leftUuid,
            String leftName,
            UUID rightUuid,
            String rightName,
            long startedAtMs) {
    }

    private FinalDuelHud() {
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(FinalDuelBannerS2CPacket.ID, (packet, context) ->
                context.client().execute(() -> {
                    MomentType track = MomentType.byOrdinal(packet.trackOrdinal());
                    if (track == null || !track.isFinalDuel()) {
                        return;
                    }
                    long now = Util.getMillis();
                    banner = new BannerState(
                            track,
                            packet.hasDuelists(),
                            packet.leftUuid(),
                            packet.leftName(),
                            packet.rightUuid(),
                            packet.rightName(),
                            now);
                    displayedPillTrack = track;
                }));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(FinalDuelHud::clear));
        ClientWorldEvents.AFTER_CLIENT_WORLD_CHANGE.register((client, world) -> clear());
        OnGameFinishedClient.EVENT.register(FinalDuelHud::clear);
        HudRenderCallback.EVENT.register((graphics, delta) -> render(graphics));
    }

    private static void clear() {
        banner = null;
        displayedPillTrack = null;
        pillAlpha = 0F;
        lastFrameMs = 0L;
    }

    private static void render(GuiGraphics graphics) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) {
            return;
        }
        long now = Util.getMillis();
        long dtMs = lastFrameMs == 0L ? 16L : Mth.clamp(now - lastFrameMs, 0L, 100L);
        lastFrameMs = now;

        MomentType activeMusic = MomentMusicClient.current();
        boolean duelMusicPlaying = activeMusic != null && activeMusic.isFinalDuel();

        // 若手动停止决斗音乐，立即结束尚未播完的开场横幅。
        if (banner != null) {
            long elapsed = now - banner.startedAtMs();
            if (elapsed >= BANNER_DURATION_MS || (elapsed > 260L && !duelMusicPlaying)) {
                banner = null;
            }
        }

        if (duelMusicPlaying) {
            displayedPillTrack = activeMusic;
        }

        boolean bannerHoldingFocus = banner != null && (now - banner.startedAtMs()) < PILL_HANDOFF_MS;
        boolean wantPill = duelMusicPlaying && !bannerHoldingFocus && !mc.getDebugOverlay().showDebugScreen();
        float step = dtMs / (float) PILL_FADE_MS;
        pillAlpha = wantPill ? Math.min(1F, pillAlpha + step) : Math.max(0F, pillAlpha - step);
        if (pillAlpha <= 0.005F && !duelMusicPlaying) {
            displayedPillTrack = null;
        }

        Font font = mc.font;
        if (banner != null) {
            renderBanner(graphics, mc, font, banner, now - banner.startedAtMs());
        }
        if (pillAlpha > 0.01F && displayedPillTrack != null) {
            renderNowPlayingPill(graphics, font, displayedPillTrack, now, pillAlpha);
        }
    }

    private static void renderBanner(GuiGraphics graphics, Minecraft mc, Font font, BannerState state, long elapsed) {
        if (elapsed < 0L || elapsed >= BANNER_DURATION_MS) {
            return;
        }
        int screenW = graphics.guiWidth();
        int screenH = graphics.guiHeight();

        float enter = easeOutCubic(unit(elapsed / (float) ENTER_MS));
        float exit = 1F - smooth(unit((elapsed - FADE_START_MS) / (float) (BANNER_DURATION_MS - FADE_START_MS)));
        float alpha = easeOutCubic(unit(elapsed / 120F)) * exit;
        if (alpha <= 0.01F) {
            return;
        }

        // 顶部与底部极薄电影暗边，保证屏幕中心完全通透不遮挡准星。
        int barH = Math.max(10, Math.min(18, screenH / 18));
        graphics.fillGradient(0, 0, screenW, barH, argb(0x06070C, 0.42F * alpha), argb(0x06070C, 0F));
        graphics.fillGradient(0, screenH - barH, screenW, screenH, argb(0x06070C, 0F), argb(0x06070C, 0.36F * alpha));

        int baseY = Math.max(24, StatusBarHUD.getInstance().getOccupiedBottomEdge() + 10);
        int centerX = screenW / 2;

        // 碰撞瞬间极轻微横震，尊重客户端「禁用屏幕震动」设置。
        float shakeX = 0F;
        if (elapsed >= 240L && elapsed <= 380L && !SREClientConfig.instance().disableScreenShake) {
            float decay = 1F - (elapsed - 240F) / 140F;
            shakeX = Mth.sin(elapsed * 0.14F) * 2.4F * decay * decay;
        }

        float scale = Mth.clamp(screenW / 440F, 0.72F, 1.0F);
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(centerX + shakeX, baseY, 0F);
        pose.scale(scale, scale, 1F);

        renderHeader(graphics, font, elapsed, alpha);

        int cardTop = 22;
        int cardH = 30;
        if (state.hasDuelists()) {
            renderDuelistCards(graphics, mc, font, state, cardTop, cardH, enter, exit, alpha, elapsed);
        } else {
            renderSoloRibbon(graphics, font, cardTop, cardH, enter, alpha, elapsed);
        }

        // 底部曲名细条
        float subIn = smooth(unit((elapsed - 200F) / 260F));
        float subAlpha = subIn * exit;
        if (subAlpha > 0.02F) {
            renderTrackStrip(graphics, font, state.track(), cardTop + cardH + 7, subAlpha, elapsed);
        }

        pose.popPose();
    }

    private static void renderHeader(GuiGraphics graphics, Font font, long elapsed, float alpha) {
        String leftTag = Component.translatable("event.noellesroles.final_duel.tag_left").getString();
        String vsText = Component.translatable("event.noellesroles.final_duel.vs").getString();
        String rightTag = Component.translatable("event.noellesroles.final_duel.tag_right").getString();

        float titleScale = 1.15F;
        int gap = 6;
        int wLeft = font.width(leftTag);
        int wVs = font.width(vsText);
        int wRight = font.width(rightTag);
        int totalW = wLeft + gap + wVs + gap + wRight;
        float halfScaled = totalW * titleScale * 0.5F;

        float lineGrow = easeOutCubic(unit((elapsed - 80F) / 320F));
        int lineLen = Math.round(54F * lineGrow);
        int lineY = 5;
        if (lineLen > 4) {
            int leftStart = Math.round(-halfScaled) - 10;
            int rightStart = Math.round(halfScaled) + 10;
            graphics.fill(leftStart - lineLen, lineY, leftStart, lineY + 1, argb(LEFT_GOLD, 0.72F * alpha));
            graphics.fill(rightStart, lineY, rightStart + lineLen, lineY + 1, argb(RIGHT_PRIMARY, 0.72F * alpha));
            drawDiamond(graphics, leftStart + 4, lineY, 2, argb(LEFT_GOLD, 0.9F * alpha));
            drawDiamond(graphics, rightStart - 4, lineY, 2, argb(RIGHT_ICE, 0.9F * alpha));
        }

        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(-halfScaled, 0F, 0F);
        pose.scale(titleScale, titleScale, 1F);
        graphics.drawString(font, leftTag, 0, 0, argb(LEFT_GOLD, alpha), true);
        graphics.drawString(font, vsText, wLeft + gap, 0, argb(TEXT_LIGHT, alpha), true);
        graphics.drawString(font, rightTag, wLeft + gap + wVs + gap, 0, argb(RIGHT_ICE, alpha), true);
        pose.popPose();

        // 金属白金扫光：380ms ~ 1180ms 从左到右掠过标题。
        if (elapsed > 380L && elapsed < 1180L) {
            float sweep = (elapsed - 380F) / 800F;
            float glintLocalX = Mth.lerp(sweep, -halfScaled - 12F, halfScaled + 12F);
            float glintAlpha = Mth.sin(sweep * Mth.PI) * 0.85F * alpha;
            if (glintAlpha > 0.04F) {
                int gx = Math.round(glintLocalX);
                graphics.fill(gx - 4, -1, gx + 4, 11, argb(0xFFFFFF, glintAlpha * 0.28F));
                graphics.fill(gx - 1, -1, gx + 1, 11, argb(0xFFF6DE, glintAlpha * 0.65F));
            }
        }
    }

    private static void renderDuelistCards(
            GuiGraphics graphics,
            Minecraft mc,
            Font font,
            BannerState state,
            int top,
            int h,
            float enter,
            float exit,
            float alpha,
            long elapsed) {
        int cardW = 128;
        int centerGap = 14;
        int skew = 10;
        float slideOut = (1F - enter) * 96F + (1F - exit) * 26F;

        int leftRightEdge = Math.round(-centerGap - slideOut);
        int leftLeftEdge = leftRightEdge - cardW;
        int rightLeftEdge = Math.round(centerGap + slideOut);
        int rightRightEdge = rightLeftEdge + cardW;

        // 左侧斜切卡（内侧右端向右下斜切）
        drawSlantedCard(graphics, leftLeftEdge, top, leftRightEdge, h, skew, true,
                LEFT_BG_TOP, LEFT_BG_BOT, LEFT_PRIMARY, LEFT_GOLD, alpha);
        // 右侧斜切卡（内侧左端与左卡平行斜切）
        drawSlantedCard(graphics, rightLeftEdge, top, rightRightEdge, h, skew, false,
                RIGHT_BG_TOP, RIGHT_BG_BOT, RIGHT_PRIMARY, RIGHT_ICE, alpha);

        // 头像与文字
        int faceSize = 20;
        int faceY = top + (h - faceSize) / 2;
        int leftFaceX = leftLeftEdge + 6;
        int rightFaceX = rightRightEdge - 6 - faceSize;

        drawPlayerFace(graphics, mc, state.leftUuid(), leftFaceX, faceY, faceSize, LEFT_GOLD, alpha);
        drawPlayerFace(graphics, mc, state.rightUuid(), rightFaceX, faceY, faceSize, RIGHT_ICE, alpha);

        int maxNameW = cardW - faceSize - 26;
        String leftDisplay = clipName(font, state.leftName(), maxNameW);
        String rightDisplay = clipName(font, state.rightName(), maxNameW);
        String leftRoleTag = Component.translatable("event.noellesroles.final_duel.tag_left").getString();
        String rightRoleTag = Component.translatable("event.noellesroles.final_duel.tag_right").getString();

        int leftTextX = leftFaceX + faceSize + 6;
        graphics.drawString(font, leftDisplay, leftTextX, top + 6, argb(TEXT_LIGHT, alpha), true);
        drawMiniText(graphics, font, leftRoleTag, leftTextX, top + 18, 0.82F, argb(LEFT_GOLD, 0.92F * alpha));

        int rightTextEnd = rightFaceX - 6;
        graphics.drawString(font, rightDisplay, rightTextEnd - font.width(rightDisplay), top + 6,
                argb(TEXT_LIGHT, alpha), true);
        int rightTagW = Math.round(font.width(rightRoleTag) * 0.82F);
        drawMiniText(graphics, font, rightRoleTag, rightTextEnd - rightTagW, top + 18, 0.82F,
                argb(RIGHT_ICE, 0.92F * alpha));

        // 碰撞光斩与火花（250ms ~ 880ms）
        int midY = top + h / 2;
        if (elapsed >= 250L && elapsed <= 880L) {
            float slashT = (elapsed - 250F) / 630F;
            float slashAlpha = (1F - slashT) * (1F - slashT) * alpha;
            drawSlashAndSparks(graphics, midY, slashT, slashAlpha);
        }

        // 中央菱形 VS 徽章
        float vsPop = easeOutCubic(unit((elapsed - 220F) / 220F));
        float vsAlpha = vsPop * exit;
        if (vsAlpha > 0.02F) {
            float vsScale = Mth.lerp(vsPop, 1.85F, 1.0F);
            var pose = graphics.pose();
            pose.pushPose();
            pose.translate(0F, midY, 0F);
            pose.scale(vsScale, vsScale, 1F);
            drawDiamond(graphics, 0, 0, 14, argb(0x11121B, 0.92F * vsAlpha));
            drawDiamondOutline(graphics, 0, 0, 14, argb(LEFT_GOLD, 0.88F * vsAlpha), argb(RIGHT_PRIMARY, 0.88F * vsAlpha));
            pose.pushPose();
            pose.scale(1.18F, 1.18F, 1F);
            int vw = font.width("VS");
            graphics.drawString(font, "VS", -vw / 2 - 1, -4, argb(LEFT_PRIMARY, 0.75F * vsAlpha), false);
            graphics.drawString(font, "VS", -vw / 2 + 1, -4, argb(RIGHT_PRIMARY, 0.75F * vsAlpha), false);
            graphics.drawString(font, "VS", -vw / 2, -4, argb(TEXT_LIGHT, vsAlpha), false);
            pose.popPose();
            pose.popPose();
        }
    }

    private static void renderSoloRibbon(
            GuiGraphics graphics,
            Font font,
            int top,
            int h,
            float enter,
            float alpha,
            long elapsed) {
        int halfW = Math.round(Mth.lerp(enter, 42F, 118F));
        int skew = 8;
        int midY = top + h / 2;

        // 居中双色渐变条（左红金 -> 右冰蓝）
        for (int row = 0; row < h; row++) {
            float t = row / (float) Math.max(1, h - 1);
            int offset = Math.round((t - 0.5F) * skew);
            int x1 = -halfW + offset;
            int x2 = halfW + offset;
            int leftBg = lerpRgb(LEFT_BG_TOP, LEFT_BG_BOT, t);
            int rightBg = lerpRgb(RIGHT_BG_TOP, RIGHT_BG_BOT, t);
            graphics.fill(x1, top + row, offset, top + row + 1, argb(leftBg, 0.88F * alpha));
            graphics.fill(offset, top + row, x2, top + row + 1, argb(rightBg, 0.88F * alpha));
        }
        graphics.fill(-halfW - skew / 2, top, 0, top + 1, argb(LEFT_GOLD, 0.85F * alpha));
        graphics.fill(0, top, halfW - skew / 2, top + 1, argb(RIGHT_ICE, 0.85F * alpha));
        graphics.fill(-halfW + skew / 2, top + h - 1, 0, top + h, argb(LEFT_PRIMARY, 0.75F * alpha));
        graphics.fill(0, top + h - 1, halfW + skew / 2, top + h, argb(RIGHT_PRIMARY, 0.75F * alpha));

        String slogan = Component.translatable("event.noellesroles.final_duel.title").getString();
        int sw = font.width(slogan);
        graphics.drawString(font, slogan, -sw / 2, midY - 4, argb(TEXT_LIGHT, alpha), true);

        if (elapsed >= 200L && elapsed <= 820L) {
            float slashT = (elapsed - 200F) / 620F;
            drawSlashAndSparks(graphics, midY, slashT, (1F - slashT) * (1F - slashT) * alpha);
        }
    }

    private static void renderTrackStrip(
            GuiGraphics graphics,
            Font font,
            MomentType track,
            int y,
            float alpha,
            long elapsed) {
        String label = Component.translatable("event.noellesroles.final_duel.subtitle",
                Component.translatable("event.noellesroles.final_duel." + track.id())).getString();
        int textW = font.width(label);
        int eqW = 10;
        int padX = 8;
        int totalW = padX + eqW + 4 + textW + padX;
        int x1 = -totalW / 2;
        int x2 = x1 + totalW;
        int h = 14;

        graphics.fill(x1, y, x2, y + h, argb(0x0E1018, 0.78F * alpha));
        graphics.fill(x1, y, 0, y + 1, argb(LEFT_GOLD, 0.55F * alpha));
        graphics.fill(0, y, x2, y + 1, argb(RIGHT_PRIMARY, 0.55F * alpha));
        graphics.fill(x1, y + h - 1, x2, y + h, argb(0x3B475C, 0.45F * alpha));

        drawEqualizer(graphics, x1 + padX, y + h - 3, elapsed, alpha);
        graphics.drawString(font, label, x1 + padX + eqW + 4, y + 3, argb(TEXT_SUB, alpha), true);
    }

    private static void renderNowPlayingPill(
            GuiGraphics graphics,
            Font font,
            MomentType track,
            long now,
            float alpha) {
        String label = Component.translatable("event.noellesroles.final_duel.subtitle",
                Component.translatable("event.noellesroles.final_duel." + track.id())).getString();
        int x = 8;
        int y = 8;
        int h = 16;
        int eqW = 10;
        int textW = font.width(label);
        int w = 4 + 6 + eqW + 4 + textW + 8;

        // 半透明深空底 + 红金/冰蓝双色左侧饰条
        graphics.fillGradient(x, y, x + w, y + h, argb(0x131622, 0.76F * alpha), argb(0x0B0E16, 0.72F * alpha));
        graphics.fillGradient(x, y, x + 2, y + h, argb(LEFT_GOLD, 0.95F * alpha), argb(RIGHT_PRIMARY, 0.95F * alpha));
        graphics.fill(x + 2, y, x + w, y + 1, argb(0x6D7B95, 0.36F * alpha));
        graphics.fill(x + 2, y + h - 1, x + w, y + h, argb(0x283244, 0.50F * alpha));
        graphics.fill(x + w - 1, y, x + w, y + h, argb(0x39455B, 0.40F * alpha));

        drawEqualizer(graphics, x + 7, y + h - 4, now, alpha);
        graphics.drawString(font, label, x + 7 + eqW + 4, y + 4, argb(TEXT_LIGHT, 0.94F * alpha), true);
    }

    private static void drawSlantedCard(
            GuiGraphics graphics,
            int x1,
            int y,
            int x2,
            int h,
            int skew,
            boolean isLeft,
            int bgTop,
            int bgBot,
            int primary,
            int highlight,
            float alpha) {
        for (int row = 0; row < h; row++) {
            float t = row / (float) Math.max(1, h - 1);
            int bg = lerpRgb(bgTop, bgBot, t);
            int shift = Math.round((t - 0.5F) * skew);
            int rowStart = isLeft ? x1 : x1 + shift;
            int rowEnd = isLeft ? x2 + shift : x2;
            if (rowEnd > rowStart) {
                graphics.fill(rowStart, y + row, rowEnd, y + row + 1, argb(bg, 0.88F * alpha));
                // 内侧斜切高亮棱线
                if (isLeft) {
                    graphics.fill(rowEnd - 2, y + row, rowEnd, y + row + 1, argb(highlight, 0.88F * alpha));
                } else {
                    graphics.fill(rowStart, y + row, rowStart + 2, y + row + 1, argb(highlight, 0.88F * alpha));
                }
            }
        }
        // 外侧竖边强色条
        if (isLeft) {
            graphics.fillGradient(x1, y, x1 + 2, y + h, argb(highlight, 0.96F * alpha), argb(primary, 0.90F * alpha));
            graphics.fill(x1, y, x2 - skew / 2, y + 1, argb(highlight, 0.78F * alpha));
            graphics.fill(x1, y + h - 1, x2 + skew / 2, y + h, argb(primary, 0.65F * alpha));
        } else {
            graphics.fillGradient(x2 - 2, y, x2, y + h, argb(highlight, 0.96F * alpha), argb(primary, 0.90F * alpha));
            graphics.fill(x1 - skew / 2, y, x2, y + 1, argb(highlight, 0.78F * alpha));
            graphics.fill(x1 + skew / 2, y + h - 1, x2, y + h, argb(primary, 0.65F * alpha));
        }
    }

    private static void drawPlayerFace(
            GuiGraphics graphics,
            Minecraft mc,
            UUID uuid,
            int x,
            int y,
            int size,
            int borderColor,
            float alpha) {
        graphics.fill(x - 1, y - 1, x + size + 1, y + size + 1, argb(borderColor, 0.82F * alpha));
        graphics.fill(x, y, x + size, y + size, argb(0x10121A, 0.95F * alpha));
        PlayerSkin skin = DefaultPlayerSkin.get(uuid);
        if (mc.getConnection() != null) {
            PlayerInfo info = mc.getConnection().getPlayerInfo(uuid);
            if (info != null) {
                skin = info.getSkin();
            }
        }
        graphics.setColor(1F, 1F, 1F, alpha);
        PlayerFaceRenderer.draw(graphics, skin, x, y, size);
        graphics.setColor(1F, 1F, 1F, 1F);
    }

    private static void drawSlashAndSparks(GuiGraphics graphics, int midY, float t, float alpha) {
        if (alpha <= 0.02F) {
            return;
        }
        // 斜向白金光斩线
        int reach = Math.round(Mth.lerp(easeOutCubic(Math.min(1F, t * 2.2F)), 6F, 26F));
        for (int dy = -reach; dy <= reach; dy++) {
            int dx = Math.round(dy * 0.42F);
            float core = 1F - Math.abs(dy) / (float) Math.max(1, reach);
            graphics.fill(dx - 2, midY + dy, dx + 3, midY + dy + 1, argb(LEFT_GOLD, 0.34F * core * alpha));
            graphics.fill(dx, midY + dy, dx + 1, midY + dy + 1, argb(0xFFFFFF, 0.95F * core * alpha));
        }
        // 飞溅双色火花
        float flight = easeOutCubic(t);
        for (int i = 0; i < SPARK_DX.length; i++) {
            int sx = Math.round(SPARK_DX[i] * SPARK_SPEED[i] * flight);
            int sy = midY + Math.round(SPARK_DY[i] * SPARK_SPEED[i] * 0.55F * flight);
            int color = (i & 1) == 0 ? LEFT_GOLD : RIGHT_ICE;
            int sz = (i % 3 == 0) ? 2 : 1;
            graphics.fill(sx, sy, sx + sz, sy + sz, argb(color, 0.92F * alpha));
        }
    }

    private static void drawEqualizer(GuiGraphics graphics, int x, int baselineY, long timeMs, float alpha) {
        for (int i = 0; i < 3; i++) {
            double phase = timeMs * 0.0085 + i * 1.45;
            int barH = 3 + (int) Math.round((0.5 + 0.5 * Math.sin(phase)) * 5.0);
            int col = i == 0 ? LEFT_GOLD : (i == 1 ? TEXT_LIGHT : RIGHT_PRIMARY);
            int bx = x + i * 3;
            graphics.fill(bx, baselineY - barH, bx + 2, baselineY, argb(col, 0.92F * alpha));
        }
    }

    private static void drawDiamond(GuiGraphics graphics, int cx, int cy, int radius, int color) {
        for (int dy = -radius; dy <= radius; dy++) {
            int span = radius - Math.abs(dy);
            graphics.fill(cx - span, cy + dy, cx + span + 1, cy + dy + 1, color);
        }
    }

    private static void drawDiamondOutline(GuiGraphics graphics, int cx, int cy, int radius, int leftCol, int rightCol) {
        for (int dy = -radius; dy <= radius; dy++) {
            int span = radius - Math.abs(dy);
            graphics.fill(cx - span, cy + dy, cx - span + 1, cy + dy + 1, leftCol);
            graphics.fill(cx + span, cy + dy, cx + span + 1, cy + dy + 1, rightCol);
        }
    }

    private static void drawMiniText(GuiGraphics graphics, Font font, String text, int x, int y, float scale, int color) {
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(x, y, 0F);
        pose.scale(scale, scale, 1F);
        graphics.drawString(font, text, 0, 0, color, true);
        pose.popPose();
    }

    private static String clipName(Font font, String raw, int maxWidth) {
        if (raw == null || raw.isEmpty()) {
            return "???";
        }
        if (font.width(raw) <= maxWidth) {
            return raw;
        }
        String ellipsis = "...";
        int limit = Math.max(8, maxWidth - font.width(ellipsis));
        return font.plainSubstrByWidth(raw, limit) + ellipsis;
    }

    private static float unit(float value) {
        return Mth.clamp(value, 0F, 1F);
    }

    private static float smooth(float t) {
        float x = unit(t);
        return x * x * (3F - 2F * x);
    }

    private static float easeOutCubic(float t) {
        float inv = 1F - unit(t);
        return 1F - inv * inv * inv;
    }

    private static int lerpRgb(int c1, int c2, float t) {
        int r = Mth.lerpInt(t, (c1 >> 16) & 0xFF, (c2 >> 16) & 0xFF);
        int g = Mth.lerpInt(t, (c1 >> 8) & 0xFF, (c2 >> 8) & 0xFF);
        int b = Mth.lerpInt(t, c1 & 0xFF, c2 & 0xFF);
        return (r << 16) | (g << 8) | b;
    }

    private static int argb(int rgb, float alpha) {
        int a = Mth.clamp(Math.round(alpha * 255F), 0, 255);
        return (a << 24) | (rgb & 0xFFFFFF);
    }
}
