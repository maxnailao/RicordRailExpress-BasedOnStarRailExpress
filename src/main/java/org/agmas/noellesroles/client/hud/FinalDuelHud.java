package org.agmas.noellesroles.client.hud;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;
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

/** 最终决斗开场演出，曲名与对撞板同时退场。 */
public final class FinalDuelHud {
    private static final int IMPACT = 260;
    private static final int EXIT = 3200;
    private static final int END = 4000;
    private static final int WHITE = 0xFFFFFF;
    private static final int GOLD = 0xFFD27D;
    private static final int ICE = 0x9AF2FF;
    private static final int RED = 0xFF3B4E;
    private static final int BLUE = 0x25B8FF;
    private static final int WIDTH = 152;
    private static final int HEIGHT = 52;
    private static final int CUT = 24;
    private static final int[] BOLT = {12, -2, 5, -8, 6, -5, 1, -11};

    @Nullable
    private static BannerState banner;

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
                }));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(FinalDuelHud::clear));
        ClientWorldEvents.AFTER_CLIENT_WORLD_CHANGE.register((client, world) -> clear());
        OnGameFinishedClient.EVENT.register(FinalDuelHud::clear);
        HudRenderCallback.EVENT.register((graphics, delta) -> render(graphics));
    }

    private static void clear() {
        banner = null;
    }

    private static void render(GuiGraphics g) {
        BannerState state = banner;
        if (state == null) return;
        Minecraft mc = Minecraft.getInstance();
        long elapsed = Util.getMillis() - state.startedAtMs();
        if (elapsed >= END || mc.player == null || MomentMusicClient.current() != state.track()) {
            clear();
            return;
        }
        if (mc.options.hideGui) return;

        int screenW = g.guiWidth(), screenH = g.guiHeight();
        int baseY = Math.max(StatusBarHUD.getInstance().getOccupiedBottomEdge() + 14, Math.round(screenH * 0.16F));
        // 预留准星半径、震动和斜向退场的最大偏移。
        float layoutScale = Math.min(1F, Math.min((screenW - 8) / 376F, (screenH / 2 - 9 - baseY) / 106F));
        float exit = smooth((elapsed - EXIT) / (float) (END - EXIT));
        float alpha = smooth(elapsed / 130F) * (1 - exit);
        if (layoutScale <= 0 || alpha < 0.016F) return;

        float hit = elapsed - IMPACT;
        float shake = hit >= 0 && !SREClientConfig.instance().disableScreenShake ? 1 - unit(hit / 120) : 0;
        float slide = (1 - easeOutCubic(elapsed / (float) IMPACT) + exit * exit)
                * (screenW / (2 * layoutScale) + 12);
        float lift = exit * 9;
        g.flush();
        var shader = RenderSystem.getShader();
        float[] tint = RenderSystem.getShaderColor().clone();
        boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
        boolean depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        int src = GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB);
        int dst = GL11.glGetInteger(GL14.GL_BLEND_DST_RGB);
        int srcAlpha = GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA);
        int dstAlpha = GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA);
        g.pose().pushPose();
        try {
            RenderSystem.setShaderColor(1, 1, 1, 1);
            g.fillGradient(0, 0, screenW, Math.min(baseY, 24), argb(0, alpha * 0.42F), 0);
            g.pose().translate(screenW * 0.5F, baseY, 0);
            g.pose().scale(layoutScale, layoutScale, 1);
            g.pose().translate(shake * 2 * Mth.sin(hit * 0.21F), 47 + shake * Mth.cos(hit * 0.17F), 0);
            new Frame(g, mc.font, elapsed, alpha).draw(state, slide, lift);
        } finally {
            g.pose().popPose();
            RenderSystem.setShaderColor(tint[0], tint[1], tint[2], tint[3]);
            RenderSystem.setShader(() -> shader);
            RenderSystem.blendFuncSeparate(src, dst, srcAlpha, dstAlpha);
            if (cull) RenderSystem.enableCull(); else RenderSystem.disableCull();
            if (depth) RenderSystem.enableDepthTest(); else RenderSystem.disableDepthTest();
            if (blend) RenderSystem.enableBlend(); else RenderSystem.disableBlend();
        }
    }

    // 原点位于碰撞中心。所有几何图形分批提交，批次内不调用字体或贴图渲染。
    private static final class Frame {
        final GuiGraphics g;
        final Font font;
        final float time, alpha, hit, sweep;
        final Matrix4f matrix;
        BufferBuilder buffer;

        Frame(GuiGraphics g, Font font, float time, float alpha) {
            this.g = g;
            this.font = font;
            this.time = time;
            this.alpha = alpha;
            hit = time - IMPACT;
            sweep = -166 + 332 * unit((time - 820) / 820);
            matrix = g.pose().last().pose();
        }

        void begin() {
            g.flush();
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableDepthTest();
            RenderSystem.disableCull();
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        }

        void end() {
            BufferUploader.drawWithShader(buffer.buildOrThrow());
            RenderSystem.enableCull();
            RenderSystem.enableDepthTest();
            RenderSystem.disableBlend();
        }

        void vertex(float x, float y, int color) {
            buffer.addVertex(matrix, x, y, 0).setColor(color);
        }

        void band(float x, float y, float w, float h, float skew, int a, int b, int c, int d) {
            vertex(x, y, a);
            vertex(x + w, y, b);
            vertex(x + w + skew, y + h, c);
            vertex(x + skew, y + h, d);
        }

        void bar(float x, float y, float w, float h, float skew, int color) {
            band(x, y, w, h, skew, color, color, color, color);
        }

        void line(float x, float y, float u, float v, float width, int a, int b) {
            float k = width * 0.5F / Mth.sqrt((u-x)*(u-x) + (v-y)*(v-y));
            float dx = (y-v)*k, dy = (u-x)*k;
            vertex(x+dx, y+dy, a);
            vertex(x-dx, y-dy, a);
            vertex(u-dx, v-dy, b);
            vertex(u+dx, v+dy, b);
        }

        void diamond(float x, float y, float w, float h, int color) {
            vertex(x-w, y, color);
            vertex(x, y-h, color);
            vertex(x+w, y, color);
            vertex(x, y+h, color);
        }

        int ink(int rgb, float opacity) {
            return argb(rgb, opacity * alpha);
        }

        void draw(BannerState state, float slide, float lift) {
            String left = Component.translatable("event.noellesroles.final_duel.tag_left").getString();
            String right = Component.translatable("event.noellesroles.final_duel.tag_right").getString();
            String song = Component.translatable("event.noellesroles.final_duel.subtitle",
                    Component.translatable("event.noellesroles.final_duel." + state.track().id())).getString();
            float half = Math.min(108, Math.max(49, font.width(song) / 2F + 20));
            begin();
            int shade = ink(0x090A16, .74F);
            bar(-91, -46-lift, 182, 19, 0, shade);
            for (int s = -1; s <= 1; s += 2) {
                band(s*91, -46-lift, s*64, 19, 0, shade, 0, 0, shade);
            }
            panel(-1, slide, lift, state.hasDuelists());
            panel(1, slide, lift, state.hasDuelists());
            if (hit >= 0) {
                badge();
                plaque(half, lift);
            }
            end();
            side(-1, slide, lift, left, state.hasDuelists(), state.leftUuid(), state.leftName());
            side(1, slide, lift, right, state.hasDuelists(), state.rightUuid(), state.rightName());
            text(Component.translatable("event.noellesroles.final_duel.vs").getString(), 0, -36-lift, 1.45F, WHITE);
            if (hit < 0) return;
            text(song, -6, 40+lift, Math.min(1F, (2*half-32)/font.width(song)), WHITE);
            float size = 2.15F + 0.85F * (1-smooth(hit/110)) - 0.14F * Mth.sin(unit(hit/220)*Mth.PI);
            text("VS", 0, 2, size, 0x603211);
            text("VS", -1.4F, 0, size, RED);
            text("VS", 1.4F, 0, size, ICE);
            text("VS", 0, 0, size, WHITE);
            if (hit < 500 || Math.abs(sweep) < 132) {
                begin();
                if (hit < 500) burst(hit/500);
                if (Math.abs(sweep) < 132) {
                    bar(sweep, -44-lift, 5, 16, -7, ink(0xFFF2CB, 0.42F));
                    if (Math.abs(sweep) < 19) bar(sweep+4, -10, 4, 20, -9, ink(WHITE, 0.52F));
                }
                end();
            }
        }

        void panel(int s, float slide, float lift, boolean players) {
            int light = s < 0 ? GOLD : ICE;
            int hot = s < 0 ? RED : BLUE;
            float x = s*(26+slide), y = -HEIGHT/2F + s*lift;
            float w = s*WIDTH, cut = -s*CUT;
            int edge = ink(light, 1), rim = ink(hot, 1), clear = ink(hot, 0);
            for (int i = 0; i <= 1; i++) {
                float start = x+i*w, spread = s*(2*i-1)*7;
                band(start, y, spread, HEIGHT, cut, rim, clear, clear, rim);
                float row = y+i*HEIGHT, offset = x+i*cut;
                band(offset, row, w, (2*i-1)*4, 0, ink(hot, .6F), rim, clear, clear);
            }
            band(x, y, w, HEIGHT, cut, ink(s < 0 ? 0xD73927 : 0x128FC2, 1),
                    ink(s < 0 ? 0x481025 : 0x102D49, .98F), ink(0x080914, .98F),
                    ink(s < 0 ? 0x56081C : 0x063359, 1));
            band(x, y, w, 23, cut*23/HEIGHT, ink(light,.26F), ink(light,.08F), clear, clear);
            for (int i = 0; i < 9; i++) {
                float pos = (i*17 + 153 - time*.016F) % 153;
                float intensity = unit(Math.min(pos, WIDTH-pos)/15);
                bar(x+s*pos, y, s*Math.min(i%3 == 0 ? 6 : 1.5F, Math.max(0,WIDTH-pos)),
                        HEIGHT, cut, ink(light, intensity*.14F));
            }
            bar(x, y, w, 1.4F, 0, edge);
            bar(x+cut, y+HEIGHT, w, -1.4F, 0, rim);
            bar(x, y, s*2, HEIGHT, cut, edge);
            bar(x+w, y, -s*2, HEIGHT, cut, rim);
            float inner = x+s*4;
            bar(inner, y+3, w-s*11, 1, 0, rim);
            bar(inner+cut+s*3, y+HEIGHT-4, w-s*11, 1, 0, edge);
            bar(inner, y+3, s, HEIGHT-6, cut+s*3, rim);
            bar(inner+w-s*11, y+3, s, HEIGHT-6, cut+s*3, edge);

            float node = s*90, top = -36-lift;
            line(node, top, s*160, top, 4, ink(hot,.45F), clear);
            line(node, top, s*160, top, 1.4F, edge, clear);
            diamond(node, top, 5, 5, rim);
            diamond(node, top, 3, 3, edge);

            float cx = s*(133+slide), cy = s*lift;
            if (players) {
                bar(cx-19, cy-19, 38, 38, 0, edge);
                bar(cx-18, cy-18, 36, 36, 0, ink(0x080915,1));
                bar(cx-s*21, cy-21, s*10, 2, 0, ink(WHITE,1));
                bar(cx-s*21, cy-21, s*2, 10, 0, ink(WHITE,1));
                bar(s*(41+slide), cy+3, s*65, 14, -s*5, ink(0x060612,.68F));
                bar(s*(41+slide), cy+3, s*2, 14, -s*5, edge);
            } else {
                diamond(cx, cy, 15, 19, edge);
                diamond(cx, cy, 13, 17, ink(0x100E20,1));
                diamond(cx, cy, 9, 12, rim);
                diamond(cx, cy, 4, 10, edge);
                diamond(cx, cy, 12, 2, edge);
            }
        }

        void side(int s, float slide, float lift, String title, boolean players, UUID id, String name) {
            int light = s < 0 ? GOLD : ICE;
            float x = s*(72+slide), y = s*lift;
            float center = s*50;
            float size = Math.min(1.45F, 63F/font.width(title));
            float start = center - font.width(title)*size/2;
            for (int i = 0; i < title.length();) {
                int next = title.offsetByCodePoints(i, 1);
                String glyph = title.substring(i, next);
                float width = font.width(glyph)*size;
                float shine = 1-unit(Math.abs(start+width/2-sweep)/21);
                int color = lerpRgb(light, s < 0 ? 0xFF874A : 0x48BFFF, i/(float)title.length());
                text(glyph, start+width/2, -36-lift, size, lerpRgb(color, WHITE, shine));
                start += width;
                i = next;
            }
            if (!players) {
                text(title, s*(74+slide), y, Math.min(1.95F, 82F/font.width(title)), light);
                return;
            }
            text(clipName(font, name, 63), x, y-8, 1.15F, WHITE);
            text(title, x, y+10, Math.min(1F, 55F/font.width(title)), light);
            var connection = Minecraft.getInstance().getConnection();
            PlayerInfo info = connection == null ? null : connection.getPlayerInfo(id);
            PlayerSkin skin = info == null ? DefaultPlayerSkin.get(id) : info.getSkin();
            RenderSystem.enableBlend();
            RenderSystem.setShaderColor(1, 1, 1, alpha);
            PlayerFaceRenderer.draw(g, skin, Math.round(s*(133+slide))-16, Math.round(y)-16, 32);
            RenderSystem.setShaderColor(1, 1, 1, 1);
            RenderSystem.disableBlend();
        }

        void text(String label, float x, float y, float scale, int color) {
            g.pose().pushPose();
            try {
                g.pose().translate(x-font.width(label)*scale/2, y-4*scale, 0);
                g.pose().scale(scale, scale, 1);
                g.drawString(font, label, 0, 0, ink(color, 1), true);
            } finally {
                g.pose().popPose();
            }
        }

        void badge() {
            diamond(0, 0, 28, 28, ink(0x91602A,1));
            diamond(0, 0, 26, 26, ink(0x18101B,1));
            diamond(0, 0, 22, 22, ink(0x553723,.8F));
            float previous = BOLT[0];
            for (int i = 1; i < BOLT.length; i++) {
                float next = BOLT[i] + 2*Mth.sin((int)(time/60)*4.7F + i*8.2F);
                float y = -32+i*9;
                for (int s = -1; s <= 1; s += 2) {
                    int color = s < 0 ? RED : BLUE;
                    int glow = ink(color,.26F);
                    line(previous+s*3, y-9, next+s*3, y, 9, glow, glow);
                    int arc = ink(color,.84F);
                    line(previous+s, y-9, next+s, y, 3, arc, arc);
                }
                int core = ink(WHITE,1);
                line(previous, y-9, next, y, 1.6F, core, core);
                diamond(next, y, 1, 1, core);
                previous = next;
            }
            // 压暗字背处的电弧，避免白色电芯与 VS 的笔画连成一片。
            diamond(0, 0, 24, 19, ink(0x1B1016, .9F));
        }

        void plaque(float half, float lift) {
            float y = 31+lift;
            int dark = ink(0x080B17,.96F);
            bar(-half+5, y, half*2-10, 18, 0, dark);
            for (int s = -1; s <= 1; s += 2) {
                vertex(s*(half-5), y, dark);
                vertex(s*half, y+9, dark);
                vertex(s*(half-5), y+18, dark);
                vertex(s*(half-5), y+9, dark);
            }
            int gold = ink(GOLD,1), ice = ink(ICE,1);
            line(-half+5, y, half-5, y, 1.5F, gold, ice);
            line(-half+5, y+18, half-5, y+18, 1, ink(RED,.75F), ink(BLUE,.75F));
            for (int i = 0; i < 3; i++) {
                float h = 6+4*Mth.sin(time*.021F+i*2);
                bar(half-18+i*3, y+14-h, 2, h, 0, ice);
            }
        }

        void burst(float t) {
            float reach = easeOutCubic(t);
            for (int s = -1; s <= 1; s += 2) {
                int color = s < 0 ? RED : BLUE;
                int light = s < 0 ? GOLD : ICE;
                float flash = 1-unit(t*2.3F);
                float length = s*(12+reach*168);
                line(0, 0, length, 0, 10, ink(color,flash), ink(color,0));
                line(0, 0, length, 0, 2, ink(WHITE,flash), ink(light,0));
                for (int i = 0; i < 14; i++) {
                    float dx = s*(31+i*9), dy = 39*Mth.sin(i*2.4F+s);
                    float tail = Math.max(0, reach-.16F*(1-t));
                    line(dx*tail, dy*tail, dx*reach+.1F*s, dy*reach, 1+i%3*.4F,
                            ink(color,0), ink(light,1-t));
                }
            }
        }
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
