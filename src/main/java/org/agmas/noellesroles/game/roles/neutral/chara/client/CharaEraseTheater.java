package org.agmas.noellesroles.game.roles.neutral.chara.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.exmo.sre.loading.CinemaUiBridge;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.sounds.SoundEvents;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaSounds;

import static org.agmas.noellesroles.game.roles.neutral.chara.client.CharaSprite.*;

/** 抉择屏交给案卷的单次演出。所有时间均相对首帧，重排窗口不重置。 */
public final class CharaEraseTheater {
    public static final float REVEAL = 2.8F, DESK = 4.8F;
    private final String name;
    private final boolean victim, refused;
    public final boolean owner;
    private float time;
    private boolean fast;
    private int cue;
    private Burst burst;

    public CharaEraseTheater() {
        var mc = Minecraft.getInstance();
        var choice = mc.screen instanceof CharaEraseChoiceScreen s ? s : null;
        victim = choice != null && choice.victim();
        owner = choice != null && choice.deciding();
        refused = owner && choice.refused();
        name = mc.player == null ? "" : mc.player.getScoreboardName();
    }

    public static boolean full() { return CinemaUiBridge.motionEnabled() && CharaClientConfig.full(); }
    public float time() { return time; }
    public boolean ready() { return time >= DESK; }
    public void skip() { if (time >= REVEAL) fast = true; }

    public void advance(float dt) {
        time = Math.min(9, time + dt * (fast && !ready() ? 5 : 1));
        if (cue == 0 && time >= .30F) { cue++; CharaClientArchive.sound(CharaSounds.ERASE_SLASH); }
        if (cue == 1 && time >= .65F) {
            cue++;
            burst = new Burst();
            Minecraft.getInstance().getSoundManager().play(burst);
        }
        if (burst != null) burst.fade(time);
        if (cue == 2 && time >= 2.35F) {
            cue++;
            close();
            CharaGenocideHud.sound(CharaSounds.CUT_BUTTON, .38F, .58F);
        }
        if (cue == 3 && time >= 3.55F) {
            cue++;
            CharaGenocideHud.sound(SoundEvents.BOOK_PAGE_TURN, .32F, .78F);
        }
    }

    public void close() {
        if (burst != null) burst.finish();
        burst = null;
    }

    private static final class Burst extends net.minecraft.client.resources.sounds.AbstractTickableSoundInstance {
        Burst() {
            super(CharaSounds.ERASE_BURST, net.minecraft.sounds.SoundSource.MASTER,
                    net.minecraft.client.resources.sounds.SoundInstance.createUnseededRandom());
            relative = true;
            attenuation = Attenuation.NONE;
        }
        void fade(float t) {
            volume = Math.clamp((2.35F - t) / 1.0F, 0, 1) * (full() ? 1 : .34F);
            if (full() && t > 1.35F && (int)(t * 18) % 4 == 0) volume *= .24F;
        }
        void finish() { stop(); }
        @Override public void tick() {}
    }

    public float fraction(float from, float to) {
        float x = Math.clamp((time - from) / (to - from), 0, 1);
        return x*x*(3-2*x);
    }

    public static String label(String key) { return CharaClientArchive.text("finale." + key).getString(); }

    private void center(GuiGraphics g, String message, int y, int color) {
        g.drawCenteredString(Minecraft.getInstance().font, CharaFont.text(message), g.guiWidth()/2, y, color);
    }

    public void erase(GuiGraphics g) {
        int w = g.guiWidth(), h = g.guiHeight(), x = w/2, y = h/2;
        g.fill(0, 0, w, h, 0xFF000000);
        if (time < .52F) {
            if (time < .30F) {
                int r = owner && !refused ? 26 : (int)(26 * fraction(0,.30F));
                g.fill(x-1,y-r,x+1,y+r,0xFFFF152D);
            }
            if (victim) {
                int cut = Math.round(name.length() * fraction(.30F,.50F));
                center(g, name.substring(0,name.length()-cut) + "_".repeat(cut), y-4, -1);
                if (time >= .30F) {
                    int tip = Math.round(w * (1 - fraction(.30F, .50F)));
                    g.fill(tip, y - 1, w, y + 2, 0xFFC30B22);
                    g.fill(tip, y, w, y + 1, 0xFFFFEBEB);
                }
            } else if (time >= .3F) CharaEffects.slash(g, fraction(.3F,.52F));
        } else if (time < .65F) {
            g.fill(0,0,w,h,full() ? 0xFFFFE4E6 : 0xFF420914);
        } else if (time < 2.35F) {
            if (full()) matrix(g);
            else center(g, "999999", y-4, 0xFFAE1F32);
            if (victim && time > 1.22F) {
                g.fill(0,y-12,w,y+12,0xDA070002);
                center(g, net.minecraft.network.chat.Component.translatable("hud.noellesroles.chara.afterlife.erased").getString(), y-4, -1);
            }
        } else if (time < 2.65F) {
            int r = (int)(x * (1-fraction(2.45F,2.65F)));
            g.fill(x-r,y-2,x+r,y+2,0xFF990014);
            g.fill(x-r,y-1,x+r,y+1,0xFFFFDEE3);
        }
    }

    public void reveal(GuiGraphics g, int pad, int headerY) {
        int x = g.guiWidth()/2, y = g.guiHeight()/2;
        float move = fraction(3.45F,4.1F);
        int py = y + Math.round((headerY-y)*move);
        int r = Math.round((x-pad) * (.63F+.37F*move) * fraction(2.8F,2.99F));
        int beat = Math.round(11 * fraction(2.93F,3.06F) * (1-fraction(3.06F,3.2F)));
        g.fill(x-r, py, x+r, py+1, 0xFF9D1524);
        if (beat > 0) {
            CharaCombatOverlay.line(g,x-9,py,x,py-beat,1,0xFFFF1835);
            CharaCombatOverlay.line(g,x,py-beat,x+9,py,1,0xFFFF1835);
        }
        float alpha = fraction(3.15F,3.32F)*(1-fraction(3.45F,3.73F));
        if (alpha > .03F) center(g,net.minecraft.network.chat.Component.translatable("gui.sre.settlement.chara.flatline").getString(),
                y+15, (int)(255*alpha)<<24 | 0xFFE0E0);
    }

    private void matrix(GuiGraphics graphics) {
        int width = graphics.guiWidth(), height = graphics.guiHeight(), elapsed = (int)(time*1000);
        float slam = Math.max(0, (805 - elapsed) / 110F);
        float scale = 1 + .18F * slam * slam;
        float squeeze = Math.min(1, (2380 - elapsed) / 270F);
        graphics.pose().pushPose();
        graphics.pose().translate(width / 2F, height / 2F, 0);
        graphics.pose().scale(scale, scale * squeeze * squeeze, 1);
        graphics.pose().translate(-width / 2F, -height / 2F, 0);
        boolean shake = time < 1.35F && CharaClientConfig.full() && !io.wifi.starrailexpress.SREClientConfig.instance().disableScreenShake;
        var random = ThreadLocalRandom.current();
        int cellW = Math.max(18, width / 18);
        int cellH = Math.max(20, Math.round(cellW * ((float) DMG_NUM.height / DMG_NUM.width)));
        int jitterX = shake ? random.nextInt(-cellW / 2, cellW / 2 + 1) : 0;
        int jitterY = shake ? random.nextInt(-cellH / 2, cellH / 2 + 1) : 0;
        int cols = width / cellW + 4;
        int rows = height / cellH + 4;
        int originX = -cellW * 2 + jitterX;
        int originY = -cellH * 2 + jitterY;
        graphics.flush();
        if (DMG_NUM.ensureReady()) {
            RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
            RenderSystem.enableBlend();
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            RenderSystem.setShaderTexture(0, DMG_NUM.texture);
            var matrix = graphics.pose().last().pose();
            var buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            int color = 0xFF000019 | (int)(255 - 176 * fraction(1.35F,2.35F)) << 16;
            float missing = fraction(1.35F, 2.42F);
            int stride = Math.max(1, (rows - 4) / 3);
            int glitch = random.nextInt(stride);
            for (int row = 0; row < rows; row++) {
                int tear = shake && (row + glitch) % stride == 0 ? random.nextInt(-cellW, cellW + 1) : 0;
                if (time > 1.35F) tear += (int)(missing * cellW * (row % 5 - 2));
                int top = originY + row * cellH;
                int bottom = top + cellH - 2;
                for (int col = 0; col < cols; col++) {
                    if (missing > 0 && ((row * 157 + col * 47 + row * col * 11) % 101) < missing * 98) continue;
                    int left = originX + tear + col * cellW;
                    int right = left + cellW - 2;
                    buffer.addVertex(matrix, left, top, 0).setUv(.9F, 0).setColor(color);
                    buffer.addVertex(matrix, left, bottom, 0).setUv(.9F, 1).setColor(color);
                    buffer.addVertex(matrix, right, bottom, 0).setUv(1, 1).setColor(color);
                    buffer.addVertex(matrix, right, top, 0).setUv(1, 0).setColor(color);
                }
            }
            var mesh = buffer.build();
            if (mesh != null) BufferUploader.drawWithShader(mesh);
            RenderSystem.disableBlend();
        }
        graphics.pose().popPose();
    }
}
