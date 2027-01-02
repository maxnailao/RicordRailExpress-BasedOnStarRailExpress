package org.agmas.noellesroles.game.roles.neutral.chara.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import io.wifi.starrailexpress.index.TMMSounds;
import java.util.concurrent.ThreadLocalRandom;
import net.exmo.sre.loading.CinemaUiBridge;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaSounds;
import static net.exmo.sre.loading.CinemaUiBridge.*;
import static org.agmas.noellesroles.game.roles.neutral.chara.client.CharaEndingInk.*;
import static org.agmas.noellesroles.game.roles.neutral.chara.client.CharaSprite.*;

/** 抉择屏无缝移交给案卷的单次纯正 UT×NMD 像素终局演出（约 5.20s）。所有时间均相对首帧，缩放窗口不重置。 */
public final class CharaEraseTheater {
    /** Act 4 全屏抹除结束（0–2.35s 不可跳过，2.35s 起支持 5x 快进）。 */
    public static final float REVEAL = 2.35F;
    /** 假正常午夜特快结算被原版 6 帧 SLICE 劈裂的时刻。 */
    public static final float HIJACK = 2.95F;
    /** 纯黑虚空 + 2px 纯白 UT 框裁决开始（停留 0.90s）。 */
    public static final float VERDICT = 3.30F;
    /** UT 框收拢进顶部报头、揭开去色案卷并独显 Chara 卡（停留 1.00s）。 */
    public static final float INVASION = 4.20F;
    /** 败者覆盖层开始 85ms 交错剥落、进入可交互与 14 秒完整阅读倒计时。 */
    public static final float DESK = 5.20F;

    private final String name;
    private final boolean victim;
    public final boolean owner;
    private final CharaEndingInk ink = new CharaEndingInk();
    private float time;
    private boolean fast;
    private int cue;
    private Burst burst;
    private SimpleSoundInstance piano;

    public CharaEraseTheater() {
        this(false);
    }

    public CharaEraseTheater(boolean localErasedWinner) {
        var mc = Minecraft.getInstance();
        var choice = mc.screen instanceof CharaEraseChoiceScreen s ? s : null;
        victim = choice != null ? choice.victim() : CharaAfterlife.won();
        owner = choice != null ? choice.deciding() : localErasedWinner;
        name = mc.player == null ? "" : mc.player.getScoreboardName();
    }

    public static boolean full() { return CinemaUiBridge.motionEnabled() && CharaClientConfig.full(); }
    public float time() { return time; }
    public boolean ready() { return time >= DESK; }
    public void skip() { if (time >= REVEAL) fast = true; }

    public void advance(float dt) {
        time = Math.min(14.0F, time + dt * (fast && !ready() ? 5F : 1F));
        if (cue == 0 && time >= 0.12F) {
            cue++;
            CharaClientArchive.sound(CharaSounds.ERASE_SLASH);
        }
        if (cue == 1 && time >= 0.56F) {
            cue++;
            burst = new Burst();
            Minecraft.getInstance().getSoundManager().play(burst);
        }
        if (burst != null) burst.fade(time);
        if (cue == 2 && time >= 2.05F) {
            cue++;
            stopBurst();
            CharaGenocideHud.sound(CharaSounds.CUT_BUTTON, .38F, .58F);
        }
        if (cue == 3 && time >= REVEAL) {
            cue++;
            piano = SimpleSoundInstance.forUI(TMMSounds.UI_PIANO_LOSE, .87F, .48F);
            Minecraft.getInstance().getSoundManager().play(piano);
        }
        if (cue == 4 && time >= HIJACK) {
            cue++;
            stopPiano();
            CharaGenocideHud.sound(CharaSounds.GLITCH_NOISE, .46F, .94F);
            CharaGenocideHud.sound(CharaSounds.CUT_BUTTON, .64F, .84F);
        }
        if (cue == 5 && time >= VERDICT) {
            cue++;
            CharaGenocideHud.sound(CharaSounds.CUT_BUTTON, .32F, .52F);
        }
        if (cue == 6 && time >= INVASION) {
            cue++;
            CharaClientArchive.sound(CharaSounds.UI_SELECT);
        }
    }

    private void stopPiano() {
        if (piano != null) Minecraft.getInstance().getSoundManager().stop(piano);
        piano = null;
    }

    private void stopBurst() {
        if (burst != null) burst.finish();
        burst = null;
    }

    public void close() {
        stopPiano();
        stopBurst();
    }

    private static final class Burst extends net.minecraft.client.resources.sounds.AbstractTickableSoundInstance {
        Burst() {
            super(CharaSounds.ERASE_BURST, net.minecraft.sounds.SoundSource.MASTER,
                    net.minecraft.client.resources.sounds.SoundInstance.createUnseededRandom());
            relative = true;
            attenuation = Attenuation.NONE;
        }

        void fade(float t) {
            volume = Math.clamp((2.05F - t) / 0.85F, 0F, 1F) * (full() ? 1F : .34F);
            if (full() && t > 1.28F && (int) (t * 18) % 4 == 0) volume *= .24F;
        }

        void finish() { stop(); }
        @Override public void tick() {}
    }

    public float fraction(float from, float to) {
        if (to <= from) return time >= to ? 1F : 0F;
        float x = Math.clamp((time - from) / (to - from), 0F, 1F);
        return x * x * (3 - 2 * x);
    }

    public static String label(String key) { return CharaClientArchive.text("finale." + key).getString(); }

    private void splitVictimName(GuiGraphics g, int x, int y) {
        var font = Minecraft.getInstance().font;
        int left = x - font.width(CharaFont.text(name)) / 2;
        for (int i = 0; i < name.length(); i++) {
            var letter = CharaFont.text(name.substring(i, i + 1));
            float p = (time - 0.14F - 0.14F * (1 - i / (float) Math.max(1, name.length()))) / 0.20F;
            if (p < 0.36F) {
                g.drawString(font, letter, left, y - 4 + Math.round(Math.max(0, p) * 9 * (i % 2 * 2 - 1)), WHITE, false);
            } else {
                g.drawString(font, CharaFont.text("_"), left, y - 4, WHITE, false);
            }
            if (p >= 0 && p < 1) fragments(g, left + 2, y, p, WHITE);
            left += font.width(letter);
        }
    }

    /** Act 4（0.00–2.35s）：竖切线承接 → 原版 6 帧 SLICE 三层斩击 → 纯白硬闪 → 满屏 999999 矩阵离散黑块吞噬 → 水平切线收黑。 */
    public void erase(GuiGraphics g) {
        int w = g.guiWidth(), h = g.guiHeight(), x = w / 2, y = h / 2;
        g.fill(0, 0, w, h, BLACK);
        if (time < 0.45F) {
            if (victim) splitVictimName(g, x, y);
            if (time < 0.16F) {
                float hold = 1F - fraction(0.08F, 0.16F);
                cutLine(g, Math.round(Math.max(60, h * 0.42F) * hold), true);
            }
            if (time >= 0.12F) {
                float p = (time - 0.12F) / 0.33F;
                float scale = Math.max(w, h) / 76F;
                pixelSlash(g, x, y, p, scale, -38F, 1F);
            }
        } else if (time < 0.56F) {
            float flash = 1F - (time - 0.45F) / 0.11F;
            float stepped = flash > 0.65F ? 1F : flash > 0.32F ? 0.55F : 0.22F;
            g.fill(0, 0, w, h, tint(WHITE, full() ? stepped : stepped * 0.16F));
        } else if (time < 2.05F) {
            if (full()) {
                matrix(g);
            } else {
                scaledUtText(g, "999999", x, y - 9, 2F, w - 32, CRIMSON);
            }
            if (victim && time >= 0.78F && time < 1.96F) {
                float a = fraction(0.78F, 0.94F) * (1F - fraction(1.76F, 1.96F));
                String text = Component.translatable("hud.noellesroles.chara.afterlife.erased").getString();
                int bw = Math.min(w - 28, Minecraft.getInstance().font.width(CharaFont.text(text)) + 28);
                utBox(g, x - bw / 2, y - 13, bw, 26, CRIMSON, a);
                ink.type(g, text, (time - 0.84F) * 1000F, 560F, a, x, y - 4, 0, true);
            }
        } else if (time < 2.31F) {
            float close = 1F - fraction(2.05F, 2.30F);
            cutLine(g, Math.round((w * 0.52F) * close), false);
        }
    }

    /** Act 5+（2.35s+）：假正常午夜特快尝试打开 → 2.95s 原版 SLICE 斩击 + 水平剪裁错位撕裂 → 3.30s 纯黑虚空 → 4.20s 去色冷灰曜石案卷底。 */
    public void backdrop(GuiGraphics g, float clock, float desk, float alpha) {
        int w = g.guiWidth(), h = g.guiHeight(), x = w / 2, y = h / 2;
        if (time < HIJACK) {
            float rise = fraction(REVEAL, REVEAL + 0.30F);
            g.fill(0, 0, w, h, BLACK);
            if (rise > 0.02F) renderFakeNormalSettlement(g, clock, rise * alpha, 0, 0);
            return;
        }
        if (time < VERDICT) {
            g.fill(0, 0, w, h, BLACK);
            if (time < 3.21F) {
                float tearT = fraction(HIJACK, 3.21F);
                float remain = 1F - fraction(3.11F, 3.21F);
                if (full()) {
                    // 6 条水平像素剪裁带反向错位撕裂假正常结算界面
                    int bands = 6;
                    int bandH = Math.max(1, (h + bands - 1) / bands);
                    int[] dirs = {-1, 1, -1, 1, -1, 1};
                    float[] weights = {0.72F, 1.0F, 0.58F, 1.18F, 0.86F, 0.64F};
                    for (int i = 0; i < bands; i++) {
                        int top = i * bandH;
                        int bot = Math.min(h, top + bandH);
                        int shiftX = Math.round(dirs[i] * weights[i] * (12 + 44 * tearT));
                        int shiftY = Math.round(dirs[i] * (2 + 4 * tearT));
                        g.enableScissor(0, top, w, bot);
                        renderFakeNormalSettlement(g, clock, remain * alpha, shiftX, shiftY);
                        g.disableScissor();
                        if (i > 0 && tearT > 0.06F && tearT < 0.88F) {
                            int segL = (i == 2 || i == 3) ? Math.max(0, x - w / 3 + shiftX) : Math.max(0, (i * 97) % (w / 2));
                            int segR = (i == 2 || i == 3) ? Math.min(w, x + w / 3 + shiftX) : Math.min(w, segL + w / 3);
                            g.fill(segL, top, segR, top + 1, i % 2 == 0 ? PURE_RED : WHITE);
                        }
                    }
                } else {
                    renderFakeNormalSettlement(g, clock, remain * alpha, 0, 0);
                }
                float slashP = Math.clamp((time - HIJACK) / 0.27F, 0F, 1F);
                float scale = Math.max(w, h) / 72F;
                pixelSlash(g, x, y, slashP, scale, -44F, alpha);
            } else if (time < 3.26F && full()) {
                // 1-2 帧极简黑白硬边反色闪帧
                g.fill(0, 0, w, h, WHITE);
                g.fill(x - 1, 0, x + 1, h, BLACK);
            }
            return;
        }
        if (time < INVASION) {
            // 3.30–4.20s：纯粹黑底，绝无星盘、红雾或飘浮星尘
            g.fill(0, 0, w, h, BLACK);
            return;
        }
        // 4.20s+：抽干色彩的冷灰曜石案卷桌底幕（无血月星盘、无红金光晕、无粒子）
        float deskIn = fraction(INVASION, INVASION + 0.26F) * alpha;
        g.fill(0, 0, w, h, BLACK);
        if (deskIn > 0.02F) {
            g.fillGradient(0, 0, w, h, tint(0x0B0C10, deskIn), tint(0x050507, deskIn));
            CinemaUiBridge.drawCinemaVignette(g, w, h, 0.72F * deskIn);
        }
    }

    private void renderFakeNormalSettlement(GuiGraphics g, float clock, float alpha, int offsetX, int offsetY) {
        if (alpha < 0.02F) return;
        int w = g.guiWidth(), h = g.guiHeight();
        int x = w / 2 + offsetX, y = h / 2 + offsetY;
        g.fillGradient(0, 0, w, h, tint(0x131018, alpha), tint(0x05050A, alpha));
        int dial = Mth.clamp(Math.min(w, h) - 36, 150, 280);
        drawSpinningSprite(g, SpriteId.OUTER_DIAL, x, y, dial, full() ? clock * 4.5F : 0F,
                SRETheme.withAlpha(SRETheme.GOLD, 0.24F * alpha));
        drawHeadline(g, label("report"), x, y - 22, w >= 540 ? 28 : 22, w - 48,
                SRETheme.withAlpha(SRETheme.IVORY, alpha), true);
        drawDivider(g, x, y + 18, Math.min(260, w - 96), 0.85F * alpha);
        drawHeadline(g, "THE MIDNIGHT EXPRESS", x, y + 28, 9, w - 48,
                SRETheme.withAlpha(SRETheme.GILT, 0.90F * alpha), true);
    }

    /** 3.30–4.50s：纯 UT 2px 白边黑框裁决（居中停留 0.90s）→ 4.20s 起折叠归位至顶部报头覆盖条。 */
    public void renderVerdictBox(GuiGraphics g, int targetX, int targetY, int targetW, int targetH, String headline, float vis) {
        if (time < VERDICT || vis < 0.025F) return;
        float collapse = fraction(INVASION, INVASION + 0.30F);
        if (collapse >= 0.99F) return;

        int w = g.guiWidth(), h = g.guiHeight();
        int cx = w / 2, cy = h / 2;
        float open = fraction(VERDICT, VERDICT + 0.14F);
        String verdict = headline.startsWith("*") ? headline : "* " + headline;
        float textScale = w >= 760 ? 3F : 2F;
        var font = Minecraft.getInstance().font;
        int baseW = font.width(CharaFont.text(verdict));
        int fullW = Math.clamp(Math.round(baseW * textScale) + 52, 220, Math.max(220, w - 36));
        int fullH = Math.round(textScale * 9F) + 46;

        int curW = Math.max(6, Math.round(Mth.lerp(collapse, fullW * open, targetW)));
        int curH = Math.max(6, Math.round(Mth.lerp(collapse, fullH, targetH)));
        int curCx = Math.round(Mth.lerp(collapse, cx, targetX + targetW * 0.5F));
        int curCy = Math.round(Mth.lerp(collapse, cy, targetY + targetH * 0.5F));
        int left = curCx - curW / 2;
        int top = curCy - curH / 2;

        utBox(g, left, top, curW, curH, WHITE, vis);

        float contentAlpha = ease((open - 0.65F) / 0.35F) * (1F - ease(collapse / 0.45F)) * vis;
        if (contentAlpha > 0.025F) {
            g.flush();
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            g.setColor(1F, 1F, 1F, contentAlpha);
            HEART.draw(g, 0, curCx, top + 18, 1.5F);
            g.setColor(1F, 1F, 1F, 1F);
            scaledUtText(g, verdict, curCx, top + 33, textScale, fullW - 24, tint(CRIMSON, contentAlpha));
        }
    }

    /** 报头左区 2D UT 纯黑双白边像素覆盖条（全称 ut_pixel 红字，杜绝平滑现代字体）。 */
    public void renderMastheadTitleStrip(GuiGraphics g, int x, int y, int maxW, int h, String headline, float alpha) {
        if (alpha < 0.025F || maxW < 40) return;
        var font = Minecraft.getInstance().font;
        var comp = CharaFont.text(headline);
        int baseW = Math.max(1, font.width(comp));
        float scale = (baseW * 2 + 34 <= maxW) ? 2F : Math.min(1.5F, Math.max(0.9F, (maxW - 34F) / baseW));
        int drawW = Math.min(maxW, Math.round(baseW * scale) + 34);
        utBox(g, x, y, drawW, h, WHITE, alpha);
        g.fill(x + 2, y + 2, x + 4, y + h - 2, tint(CRIMSON, alpha));
        g.flush();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        g.setColor(1F, 1F, 1F, alpha);
        HEART.draw(g, 0, x + 14, y + h / 2F, 0.75F);
        g.setColor(1F, 1F, 1F, 1F);
        int textX = x + 24;
        float textY = y + (h - 8 * scale) * 0.5F;
        g.pose().pushPose();
        g.pose().translate(textX, textY, 0);
        g.pose().scale(scale, scale, 1F);
        g.drawString(font, comp, 0, 0, tint(CRIMSON, alpha), false);
        g.pose().popPose();
    }

    /** 报头右上角：去色原版银漆印被两条尖锐红斜杠(CharaPeace.cross)与 HEART_BREAK 划碎。 */
    public void renderDefacedSeal(GuiGraphics g, float cx, float cy, String sealLabel, float alpha) {
        if (alpha < 0.025F) return;
        var font = Minecraft.getInstance().font;
        UiSurface.drawWaxSeal(g, font, cx, cy, 30F, sealLabel, UiSurface.SealStyle.SILVER, 1.0F, 0.40F * alpha);
        int sx = Math.round(cx), sy = Math.round(cy);
        CharaPeace.cross(g, sx - 13, sy - 13, 26, 26);
        g.flush();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        g.setColor(1F, 1F, 1F, alpha);
        HEART_BREAK.draw(g, 0, cx, cy, 0.90F);
        g.setColor(1F, 1F, 1F, 1F);
    }

    /** 点击「合上案卷」后的原地 UT 覆写按钮：保留完整 2px 白边纯黑像素框 + ut_pixel 猩红「♥ 再来一次？」。 */
    public void renderAgainButton(GuiGraphics g, int x, int y, int w, int h, float alpha) {
        if (alpha < 0.025F) return;
        utBox(g, x, y, w, h, WHITE, alpha);
        var font = Minecraft.getInstance().font;
        var text = CharaFont.text(label("again"));
        g.drawString(font, text, x + (w - font.width(text)) / 2, y + (h - 8) / 2, tint(CRIMSON, alpha), false);
    }

    /** 右侧 Chara 胜者卡片纯正 2D UT 像素入侵框（纯黑底 + 2px 纯白外框 + 1px 猩红内边）。 */
    public void renderWinnerUtCardFrame(GuiGraphics g, int x, int y, int w, int h, boolean hovered, float alpha) {
        if (alpha < 0.025F) return;
        utBox(g, x, y, w, h, hovered ? YELLOW : WHITE, alpha);
        g.renderOutline(x + 2, y + 2, w - 4, h - 4, tint(CRIMSON, alpha));
    }

    /**
     * 4.20–5.20s 独显 Chara 期间与 5.20s+ 85ms 交错剥落期间的败者 UT 黑框覆盖层。
     * 返回 {@code true} 表示仍被覆盖，调用方跳过原败者卡片绘制。
     */
    public boolean renderLoserCover(GuiGraphics g, int x, int y, int w, int h, int loserIndex, float alpha) {
        float peelAt = DESK + Math.min(loserIndex, 16) * 0.085F;
        if (time >= peelAt) return false;
        if (alpha < 0.025F) return true;
        boolean jitter = full() && time >= peelAt - 0.055F;
        int jx = jitter ? (((int) (time * 95F) & 1) == 0 ? 2 : -2) : 0;
        utBox(g, x + jx, y, w, h, jitter ? CRIMSON : WHITE, alpha);
        realityTear(g, x + jx + 5, y + 4, w - 10, h - 8, (loserIndex & 1) == 1, alpha * 0.92F);
        var font = Minecraft.getInstance().font;
        var tag = CharaFont.text("999");
        int tw = font.width(tag);
        g.fill(x + jx + w - tw - 8, y + 4, x + jx + w - 4, y + 14, tint(BLACK, alpha * 0.92F));
        g.drawString(font, tag, x + jx + w - tw - 6, y + 5, tint(CRIMSON, alpha), false);
        if (jitter) {
            g.fill(x + jx + 2, y + h / 2, x + jx + w - 2, y + h / 2 + 1, WHITE);
        }
        return true;
    }

    /** 4.20–5.20s Chara 独显停顿期间，底部 2px 白边 UT 小黑框逐字打出「* 看来，他们只记住了我。」。 */
    public void caption(GuiGraphics g, int footerY) {
        if (!owner || time < INVASION + 0.12F || time >= DESK + 0.22F) return;
        float a = fraction(INVASION + 0.12F, INVASION + 0.24F) * (1F - fraction(DESK, DESK + 0.22F));
        if (a < 0.025F) return;
        String text = label("remember");
        var font = Minecraft.getInstance().font;
        int bw = Math.min(g.guiWidth() - 24, font.width(CharaFont.text(text)) + 34);
        int bh = 22;
        int bx = (g.guiWidth() - bw) / 2;
        int by = Math.min(g.guiHeight() - bh - 4, footerY - 1);
        utBox(g, bx, by, bw, bh, WHITE, a);
        ink.type(g, text, (time - (INVASION + 0.14F)) * 1000F, 360F, a, g.guiWidth() / 2, by + 7, 0, false);
    }

    /** 原版 DMG_NUM 满屏鲜红 999999 像素矩阵，1.28–2.05s 按离散黑像素格干净吞噬（无橡皮纵压变形）。 */
    private void matrix(GuiGraphics graphics) {
        int width = graphics.guiWidth(), height = graphics.guiHeight();
        boolean shake = time < 1.28F && CharaClientConfig.full()
                && !io.wifi.starrailexpress.SREClientConfig.instance().disableScreenShake;
        var random = ThreadLocalRandom.current();
        int cellW = Math.max(18, width / 18);
        int cellH = Math.max(20, Math.round(cellW * ((float) DMG_NUM.height / DMG_NUM.width)));
        int jitterX = shake ? random.nextInt(-cellW / 3, cellW / 3 + 1) : 0;
        int jitterY = shake ? random.nextInt(-cellH / 3, cellH / 3 + 1) : 0;
        int cols = width / cellW + 4;
        int rows = height / cellH + 4;
        int originX = -cellW * 2 + jitterX;
        int originY = -cellH * 2 + jitterY;
        graphics.flush();
        if (!DMG_NUM.ensureReady()) return;

        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
        RenderSystem.enableBlend();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, DMG_NUM.texture);
        var mat = graphics.pose().last().pose();
        var buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        float devour = fraction(1.28F, 2.02F);
        int color = 0xFFFF0019;
        int stride = Math.max(1, (rows - 4) / 3);
        int glitch = random.nextInt(stride);
        float halfCols = cols * 0.5F, halfRows = rows * 0.5F;
        for (int row = 0; row < rows; row++) {
            int tear = shake && (row + glitch) % stride == 0 ? random.nextInt(-cellW, cellW + 1) : 0;
            if (devour > 0 && ((row * 31 + (int) (time * 16)) & 7) == 0) {
                tear += ((row & 1) == 0 ? 1 : -1) * (cellW / 2);
            }
            int top = originY + row * cellH;
            int bottom = top + cellH - 2;
            for (int col = 0; col < cols; col++) {
                if (devour > 0) {
                    float edgeBias = Math.max(Math.abs(col - halfCols) / Math.max(1F, halfCols),
                            Math.abs(row - halfRows) / Math.max(1F, halfRows)) * 0.34F;
                    float hash = Math.floorMod(row * 157 + col * 47 + row * col * 13, 101) / 101F;
                    if (hash - edgeBias < devour * 1.18F - 0.16F) continue;
                }
                int left = originX + tear + col * cellW;
                int right = left + cellW - 2;
                buffer.addVertex(mat, left, top, 0).setUv(0.9F, 0F).setColor(color);
                buffer.addVertex(mat, left, bottom, 0).setUv(0.9F, 1F).setColor(color);
                buffer.addVertex(mat, right, bottom, 0).setUv(1F, 1F).setColor(color);
                buffer.addVertex(mat, right, top, 0).setUv(1F, 0F).setColor(color);
            }
        }
        var mesh = buffer.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
        RenderSystem.disableBlend();
    }
}
