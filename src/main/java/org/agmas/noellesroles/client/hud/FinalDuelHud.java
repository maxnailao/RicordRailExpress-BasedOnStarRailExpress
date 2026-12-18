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
import io.wifi.starrailexpress.index.TMMSounds;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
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

/** 最终决斗开场，斩裂分镜与曲名同步退场。 */
public final class FinalDuelHud {
    private static final int SLASH_HIT = 120;
    private static final int OPEN = 360;
    private static final int EXIT = 3250;
    private static final int END = 4000;
    private static final float WIDTH = 148F, HEIGHT = 46F, GAP = 7F, SKEW = 16F;
    private static final float SLOPE = -SKEW / HEIGHT;
    private static final int BLACK = 0x07070B, IVORY = 0xF5F3EE, SILVER = 0xD2E8FF;
    private static final int RED = 0xC42238, BLUE = 0x3CA9E0;
    private static int soundStage;

    @Nullable
    private static BannerState banner;

    private record Label(String text, int width) {
        Label(Font font, String text) {
            this(text, font.width(text));
        }
    }

    private record Side(UUID id, Label title, Label name) {
        Side(Font font, String side, UUID id, String name) {
            this(id, new Label(font, Component.translatable("event.noellesroles.final_duel.tag_" + side).getString()),
                    new Label(font, clipName(font, name, 74)));
        }
    }

    private record BannerState(MomentType track, boolean hasDuelists, Side left, Side right,
                               Label versus, Label song, long startedAtMs) {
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
                    Font font = context.client().font;
                    String song = Component.translatable("event.noellesroles.final_duel.subtitle",
                            Component.translatable("event.noellesroles.final_duel." + track.id())).getString();
                    banner = new BannerState(track, packet.hasDuelists(),
                            new Side(font, "left", packet.leftUuid(), packet.leftName()),
                            new Side(font, "right", packet.rightUuid(), packet.rightName()),
                            new Label(font, "VS"), new Label(font, song), Util.getMillis());
                    soundStage = 0;
                    playSounds(context.client(), 0);
                }));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(FinalDuelHud::clear));
        ClientWorldEvents.AFTER_CLIENT_WORLD_CHANGE.register((client, world) -> clear());
        OnGameFinishedClient.EVENT.register(FinalDuelHud::clear);
        HudRenderCallback.EVENT.register((graphics, delta) -> render(graphics));
    }

    private static void clear() {
        banner = null;
        soundStage = 0;
    }

    private static void playSounds(Minecraft mc, long elapsed) {
        if (soundStage == 2) return;
        var audio = mc.getSoundManager();
        if (audio == null) return;
        if (soundStage == 0) {
            soundStage = 1;
            audio.play(SimpleSoundInstance.forUI(TMMSounds.ITEM_KNIFE_PREPARE, 1.32F, 0.34F));
        }
        if (soundStage == 1 && elapsed >= SLASH_HIT) {
            soundStage = 2;
            audio.play(SimpleSoundInstance.forUI(TMMSounds.UI_PIANO_STINGER, 0.78F, 0.42F));
            audio.play(SimpleSoundInstance.forUI(SoundEvents.PLAYER_ATTACK_SWEEP, 1.38F, 0.24F));
        }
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
        playSounds(mc, elapsed);
        if (mc.options.hideGui) return;

        int screenW = g.guiWidth(), screenH = g.guiHeight();
        int baseY = Math.max(StatusBarHUD.getInstance().getOccupiedBottomEdge() + 14, Math.round(screenH * 0.14F));
        float layoutScale = Math.min(1F, Math.min((screenW - 24F) / 360F, (screenH * 0.5F - 14F - baseY) / 76F));
        if (layoutScale <= 0 || elapsed <= 0) return;

        float centerY = baseY + 34F * layoutScale;
        float exit = smooth((elapsed - EXIT) / (float) (END - EXIT));
        float hit = elapsed - SLASH_HIT;
        float shake = hit >= 0 && !SREClientConfig.instance().disableScreenShake ? 1.4F * (1 - unit(hit / 110)) : 0;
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
            g.flush();
            RenderSystem.setShaderColor(1, 1, 1, 1);
            Frame frame = new Frame(g, mc.font, elapsed, exit);
            frame.atmosphere(screenW, screenH, centerY, layoutScale);
            g.pose().translate(screenW * 0.5F, centerY, 0);
            g.pose().scale(layoutScale, layoutScale, 1);
            g.pose().translate(shake * Mth.sin(hit * .21F), shake * Mth.cos(hit * .21F), 0);
            g.flush();
            frame.draw(state);
            g.flush();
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
        final float time, alpha, hit, panelAlpha, songAlpha, slide;
        Matrix4f matrix;
        BufferBuilder buffer;

        Frame(GuiGraphics g, Font font, float time, float exit) {
            this.g = g;
            this.font = font;
            this.time = time;
            hit = time - SLASH_HIT;
            alpha = 1 - exit;
            panelAlpha = alpha * smooth(hit / 90);
            songAlpha = alpha * smooth((time - 240) / 180);
            slide = -34 * (1 - easeOutQuint(hit / (OPEN - SLASH_HIT)))
                    + 4.5F * unit((time - OPEN) / (EXIT - OPEN)) - 8 * exit;
            matrix = g.pose().last().pose();
        }

        void begin() {
            matrix = g.pose().last().pose();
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

        void fade(float x, float y, float width, float height, float skew, int color) {
            int clear = color & 0xFFFFFF;
            band(x, y, width, height, skew, color, clear, clear, color);
        }

        void atmosphere(int w, int h, float centerY, float scale) {
            begin();
            float opacity = alpha * smooth(time / SLASH_HIT);
            int edge = Math.min(Math.round(h * .095F), 28);
            int dark = argb(0x050509, opacity * .70F);
            int silver = argb(SILVER, opacity * .10F);
            band(0, 0, w, edge, 0, dark, dark, 0x050509, 0x050509);
            band(0, h, w, -edge, 0, dark, dark, 0x050509, 0x050509);
            bar(0, edge, w, 1, 0, silver);
            bar(0, h-edge-1, w, 1, 0, silver);

            float top = Math.max(0, centerY - HEIGHT * scale / 2 - 36);
            float bottom = Math.min(h * .5F - 8, centerY + HEIGHT * scale / 2 + 42);
            for (int i = 0; i < 20; i++) {
                float length = 12 + i * 11 % 15;
                float span = bottom - top - length;
                if (span <= 0) break;
                float pos = (time * .072F + span * (i * 37 % 101) / 101) % span;
                float x = w * (.11F + .78F * ((i * 13 % 20) + .5F) / 20) - .22F * (pos - span / 2);
                float y = top + pos;
                float intensity = smooth(Math.min(pos, span - pos) / 14) * (.08F + .02F * (i * 5 % 9));
                line(x, y, x - .22F * length, y + length, .85F + .1F * (i % 4),
                        SILVER, argb(SILVER, opacity * intensity));
            }
            end();
        }

        void draw(BannerState state) {
            float vsSize = 1.05F + .4F * (1 - smooth(hit / 140));
            begin();
            if (panelAlpha > 0) {
                panel(-1, state.hasDuelists());
                panel(1, state.hasDuelists());
            }
            slash();
            if (hit >= 0) {
                backing(vsSize, state.versus().width());
                if (songAlpha > 0) {
                    float half = state.song().width() * .425F + 5;
                    for (int s = -1; s <= 1; s += 2) {
                        fade(0, 26.5F, s * (half + 38), 13, 0, argb(0, .48F * songAlpha));
                        fade(s * half, 32.5F, s * 22, 1, 0, argb(SILVER, .48F * songAlpha));
                    }
                }
            }
            end();
            if (hit < 0) return;
            if (panelAlpha > 0 && hit >= 20) {
                side(-1, state.hasDuelists(), state.left());
                side(1, state.hasDuelists(), state.right());
            }
            text(state.versus(), 0, 0, vsSize, IVORY, alpha);
            text(state.song(), 0, 33, .85F, 0xA5B0C2, songAlpha);
        }

        void panel(int s, boolean players) {
            // 展开时固定缝宽，外端和内容同步向外移动，避免两格穿过中轴。
            float x = s * (GAP + Math.max(0, slide)) + SKEW / 2;
            float y = -HEIGHT / 2;
            float width = WIDTH + Math.min(0, slide);
            int core = argb(s < 0 ? RED : BLUE, panelAlpha);
            int edge = argb(s < 0 ? 0xDF485B : 0xB4ECFF, panelAlpha * .82F);
            int inner = argb(s < 0 ? 0x14080D : 0x08121B, panelAlpha);
            int outer = argb(0x08070C, panelAlpha);
            float body = s * (width - 26);
            band(x, y, body, HEIGHT, -SKEW, inner, outer, outer, inner);
            fade(x + body, y, s * 26, HEIGHT, -SKEW, outer);
            bar(x, y, s * 1.6F, HEIGHT, -SKEW, core);
            fade(x, y, s * width, 1, SLOPE, edge);
            fade(x - SKEW, -y, s * width, -1, -SLOPE, edge);

            float cx = s * (116 + slide);
            if (!players) {
                for (int i = 0; i < 3; i++) {
                    float h = 6 + i * 4;
                    bar(cx + s * i * 5 - SLOPE * h / 2, -h / 2, 1, h, SLOPE * h,
                            argb(SILVER, panelAlpha * .20F));
                }
                return;
            }
            bar(cx-17, -17, 34, 34, 0, core);
            bar(cx-16, -16, 32, 32, 0, argb(0, panelAlpha));
            for (int v = -1; v <= 1; v += 2) {
                bar(cx+s*19, v*19, -s*5, -v, 0, edge);
                bar(cx+s*19, v*19, -s, -v*5, 0, edge);
            }
            bar(s * (23 + slide), 6.5F, s*2, 7, 0, core);
        }

        void side(int s, boolean players, Side side) {
            Label title = side.title();
            if (!players) {
                text(title, s * (65 + slide), 0, Math.min(1.52F, 84F / title.width()), IVORY, panelAlpha);
                return;
            }
            float size = Math.min(1.32F, 69F / title.width());
            text(title, s * (24 + slide + title.width() * size / 2), -7, size, IVORY, panelAlpha);
            text(side.name(), s * (28 + slide + side.name().width() * .44F), 10, .88F, 0xBEB9C6, panelAlpha);

            UUID id = side.id();
            var connection = Minecraft.getInstance().getConnection();
            PlayerInfo info = connection == null ? null : connection.getPlayerInfo(id);
            PlayerSkin skin = info == null ? DefaultPlayerSkin.get(id) : info.getSkin();
            g.flush();
            g.pose().pushPose();
            try {
                g.pose().translate(s * (116 + slide), 0, 0);
                RenderSystem.enableBlend();
                RenderSystem.defaultBlendFunc();
                RenderSystem.setShaderColor(1, 1, 1, panelAlpha);
                PlayerFaceRenderer.draw(g, skin, -15, -15, 30);
            } finally {
                RenderSystem.setShaderColor(1, 1, 1, 1);
                RenderSystem.disableBlend();
                g.pose().popPose();
            }
        }

        void text(Label label, float x, float y, float scale, int color, float opacity) {
            // 原版字体会把接近零的 alpha 当作未指定透明度。
            if (opacity < .016F) return;
            g.pose().pushPose();
            try {
                g.pose().translate(x-label.width()*scale/2, y-4*scale, 0);
                g.pose().scale(scale, scale, 1);
                g.drawString(font, label.text(), 0, 0, argb(color, opacity), true);
            } finally {
                g.pose().popPose();
            }
        }

        void slash() {
            float reach = HEIGHT / 2 + 16;
            if (time < 140) {
                float tip = reach * (2 * unit(time / SLASH_HIT) - 1);
                float sharp = smooth((time - 100) / 40);
                line(-reach * SLOPE, -reach, tip * SLOPE, tip, 3.6F - 2.4F * sharp,
                        SILVER, argb(0xFFFFFF, 1 - sharp));
            }
            if (hit < 0) return;
            int core = argb(0xFFFFFF, alpha * .92F);
            float pulse = .25F + .055F * Mth.sin(hit * .004F);
            for (int s = -1; s <= 1; s += 2) {
                int glow = argb(s < 0 ? 0x7A1022 : 0x164466, alpha * pulse);
                float half = HEIGHT / 2;
                fade(-half * SLOPE, -half, s * 9, HEIGHT, -SKEW, glow);
                int clear = glow & 0xFFFFFF;
                for (int v = -1; v <= 1; v += 2) {
                    float y = v * half;
                    band(y * SLOPE, y, s * 9, v * 16, v * 16 * SLOPE, glow, clear, clear, clear);
                }
            }
            for (int s = -1; s <= 1; s += 2) {
                float y = s * reach;
                float mid = s * 18;
                line(0, 0, SLOPE * mid, mid, 1.2F, core, core);
                line(SLOPE * mid, mid, SLOPE * y, y, 1.2F, core, SILVER);
            }
            if (hit >= 340) return;
            float t = hit / 340;
            float travel = 1 - (1-t)*(1-t);
            for (int s = -1; s <= 1; s += 2) {
                float length = s * (28 + travel * 65);
                line(0, 0, length, -.075F * length, 2.2F - t, argb(0xFFFFFF, .72F * (1-t)), SILVER);
                for (int i = 0; i < 5; i++) {
                    float x = s * (12 + (17 + i * 9) * travel);
                    float y = (27 * Mth.sin(i * 2.4F + s)) * travel - 6 * t;
                    float radius = .75F + (i * 3 % 4) * .15F;
                    diamond(x, y, radius, radius, argb(s < 0 ? RED : 0xB4ECFF, (1-t) * .88F));
                }
            }
        }

        void backing(float size, int width) {
            float h = 8 * size + 9;
            float half = width * size / 2 + 5;
            float x = -SLOPE * h / 2;
            bar(x-half, -h/2, 2*half, h, SLOPE*h, argb(BLACK, alpha));
            for (int s = -1; s <= 1; s += 2) {
                bar(x+s*half, -h/2, -s, h, SLOPE*h, argb(s < 0 ? RED : BLUE, alpha * .65F));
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

    private static float easeOutQuint(float t) {
        float inv = 1F - unit(t);
        return 1F - inv * inv * inv * inv * inv;
    }

    private static int argb(int rgb, float alpha) {
        int a = Mth.clamp(Math.round(alpha * 255F), 0, 255);
        return (a << 24) | (rgb & 0xFFFFFF);
    }
}
