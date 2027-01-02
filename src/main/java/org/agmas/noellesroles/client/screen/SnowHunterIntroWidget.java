package org.agmas.noellesroles.client.screen;

import com.mojang.blaze3d.systems.RenderSystem;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.index.TMMSounds;
import net.exmo.sre.loading.CinemaUiBridge;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.Noellesroles;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

/**
 * 职业介绍界面「雪原猎手」专属交互装饰组件：
 * <ul>
 *     <li><b>狙击镜徽章</b>：用于左侧雪原猎手卡片与右侧标题栏旁（精致光学圆镜 + 冰青镀膜反光 + 密位十字 + 中心红点）；</li>
 *     <li><b>XM-20 狙击枪交互展示框</b>：居中展示 XM-20 贴图与右侧战术靶标，点击播放「瞄准锁定 → 开火后坐力/抛壳/金色弹道 → 弹孔火星 → 红 X 盖章」连贯射击小动画；</li>
 *     <li><b>短促声呐雷达音</b>：进入/点选雪原猎手职业介绍时播放一声利落的声呐 Ping。</li>
 * </ul>
 */
@Environment(EnvType.CLIENT)
public final class SnowHunterIntroWidget {

    private static final ResourceLocation XM20_SLOT_TEX =
            Noellesroles.id("textures/gui/snow_hunter/xm_20_slot.png");

    private static final float T_SHOT = 0.22F;
    private static final float T_CROSS_START = 0.56F;
    private static final float T_CROSS_DONE = 0.78F;
    private static final float T_FADE_OUT = 1.32F;
    private static final float T_TOTAL = 1.58F;

    private long animStartMs = 0L;
    private boolean shotSoundPlayed = false;
    private boolean crossSoundPlayed = false;

    // 缓存最近一次渲染的展示框坐标，供鼠标点击精准命中检测
    private int lastBoxX, lastBoxY, lastBoxW, lastBoxH;
    private boolean lastBoxVisible = false;

    public void reset() {
        animStartMs = 0L;
        shotSoundPlayed = false;
        crossSoundPlayed = false;
        lastBoxVisible = false;
    }

    /** 播放一声简短利落的雪原声呐雷达 Ping（进入雪原猎手职业介绍时调用）。 */
    public static void playEntryRadarPing() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getSoundManager() == null) {
            return;
        }
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BELL.value(), 1.92F, 0.42F));
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BIT.value(), 1.86F, 0.22F));
    }

    /**
     * 绘制经典简洁的普通狙击镜准星图标（矢量锐利绘制，严格以 (cx, cy) 为中心对齐）。
     *
     * @param emphasis 0..1 高亮权重（选中或悬停时微亮）
     */
    public static void drawScopeBadge(GuiGraphics g, float cx, float cy, float radius, float emphasis) {
        if (radius <= 1.0F) {
            return;
        }
        var buf = CinemaUiBridge.quads(g, false);
        Matrix4f m = g.pose().last().pose();

        int rimCol = SRETheme.withAlpha(emphasis > 0.35F ? 0xFFE6F4FF : 0xFFC2D6E6, 0.90F + 0.10F * emphasis);
        int darkOutline = SRETheme.withAlpha(0xFF0A0E14, 0.88F);
        int innerHair = SRETheme.withAlpha(emphasis > 0.35F ? 0xFFD4ECFA : 0xFFAEC4D6, 0.82F);

        // 1. 极淡暗色镜面底衬 + 简洁狙击镜外环
        CinemaUiBridge.putRing(buf, m, cx, cy, 0.0F, radius, SRETheme.withAlpha(0xFF080D14, 0.42F), 28);
        CinemaUiBridge.putRing(buf, m, cx, cy, radius - 1.05F, radius + 0.75F, darkOutline, 28);
        CinemaUiBridge.putRing(buf, m, cx, cy, radius - 0.70F, radius + 0.35F, rimCol, 28);

        // 2. 经典四向狙击十字线（外端略微探出镜环，内侧细丝留出中心准星点）
        float outerEnd = radius + 2.2F;
        float postStart = radius * 0.56F;
        float centerGap = Math.max(1.5F, radius * 0.22F);

        // 外段略粗十字刻度臂
        CinemaUiBridge.putStrokeSegment(buf, m, cx - outerEnd, cy, cx - postStart, cy, 1.15F, rimCol);
        CinemaUiBridge.putStrokeSegment(buf, m, cx + postStart, cy, cx + outerEnd, cy, 1.15F, rimCol);
        CinemaUiBridge.putStrokeSegment(buf, m, cx, cy - outerEnd, cx, cy - postStart, 1.15F, rimCol);
        CinemaUiBridge.putStrokeSegment(buf, m, cx, cy + postStart, cx, cy + outerEnd, 1.15F, rimCol);

        // 内段精细十字准星丝
        CinemaUiBridge.putStrokeSegment(buf, m, cx - postStart, cy, cx - centerGap, cy, 0.70F, innerHair);
        CinemaUiBridge.putStrokeSegment(buf, m, cx + centerGap, cy, cx + postStart, cy, 0.70F, innerHair);
        CinemaUiBridge.putStrokeSegment(buf, m, cx, cy - postStart, cx, cy - centerGap, 0.70F, innerHair);
        CinemaUiBridge.putStrokeSegment(buf, m, cx, cy + centerGap, cx, cy + postStart, 0.70F, innerHair);

        // 3. 中心精致红色瞄准点
        CinemaUiBridge.putDiamond(buf, m, cx, cy, Math.max(1.15F, radius * 0.17F),
                SRETheme.withAlpha(0xFFFF323C, 0.96F));
    }

    /** 触发一次 XM-20 狙击枪射击演出（可在动画结束后或播放中随时点击重播）。 */
    public void triggerShot() {
        animStartMs = Util.getMillis();
        shotSoundPlayed = false;
        crossSoundPlayed = false;
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.getSoundManager() != null) {
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BIT.value(), 1.90F, 0.25F));
        }
    }

    public boolean mouseClicked(double mx, double my, int button) {
        if (button != 0 || !lastBoxVisible) {
            return false;
        }
        if (mx >= lastBoxX && mx < lastBoxX + lastBoxW && my >= lastBoxY && my < lastBoxY + lastBoxH) {
            triggerShot();
            return true;
        }
        return false;
    }

    /** 计算简介页中 XM-20 展示框的推荐宽度（保证与左侧标语保持美观留白）。 */
    public static int computeBoxWidth(int contentWidth) {
        return Mth.clamp(Math.round(contentWidth * 0.36F), 118, 174);
    }

    /**
     * 渲染 XM-20 狙击枪交互展示框（居中摆放、悬停高亮、点击触发狙击射击 + 弹孔 + 红 X 小动画）。
     */
    public void renderShowcaseBox(GuiGraphics g, Font font, int boxX, int boxY, int boxW, int boxH,
                                  int mouseX, int mouseY) {
        lastBoxX = boxX;
        lastBoxY = boxY;
        lastBoxW = boxW;
        lastBoxH = boxH;
        lastBoxVisible = boxW >= 80 && boxH >= 36;
        if (!lastBoxVisible) {
            return;
        }

        long now = Util.getMillis();
        boolean hovered = mouseX >= boxX && mouseX < boxX + boxW && mouseY >= boxY && mouseY < boxY + boxH;
        float animT = -1.0F;
        if (animStartMs > 0L) {
            animT = (now - animStartMs) / 1000.0F;
            if (animT >= T_TOTAL) {
                animStartMs = 0L;
                animT = -1.0F;
            }
        }
        boolean animPlaying = animT >= 0.0F;
        boolean shotFired = animPlaying && animT >= T_SHOT;
        boolean crossStarted = animPlaying && animT >= T_CROSS_START;

        // 触发开火与盖章音效（每次动画严格一次）
        if (animPlaying) {
            Minecraft mc = Minecraft.getInstance();
            if (mc != null && mc.getSoundManager() != null) {
                if (shotFired && !shotSoundPlayed) {
                    shotSoundPlayed = true;
                    mc.getSoundManager().play(SimpleSoundInstance.forUI(
                            TMMSounds.ITEM_SNIPER_RIFLE_SHOOT, 1.04F, 0.38F));
                }
                if (crossStarted && !crossSoundPlayed) {
                    crossSoundPlayed = true;
                    mc.getSoundManager().play(SimpleSoundInstance.forUI(
                            SoundEvents.UI_BUTTON_CLICK.value(), 0.72F, 0.38F));
                }
            }
        }

        float pulse = 0.5F + 0.5F * Mth.sin((now % 2400L) / 2400.0F * Mth.TWO_PI);
        float fadeOutMul = (animPlaying && animT > T_FADE_OUT)
                ? (1.0F - Mth.clamp((animT - T_FADE_OUT) / (T_TOTAL - T_FADE_OUT), 0.0F, 1.0F))
                : 1.0F;

        // 1. 深寒战术底板 + 细微战术网格
        g.fillGradient(boxX, boxY, boxX + boxW, boxY + boxH, 0xCC071320, 0xE2040B14);
        int gridCol = 0x164CC8E8;
        for (int gx = boxX + 16; gx < boxX + boxW - 6; gx += 16) {
            g.fill(gx, boxY + 2, gx + 1, boxY + boxH - 2, gridCol);
        }
        for (int gy = boxY + 14; gy < boxY + boxH - 6; gy += 14) {
            g.fill(boxX + 2, gy, boxX + boxW - 2, gy + 1, gridCol);
        }

        // 悬停或开火时的柔和顶光
        if (hovered || animPlaying) {
            int gAlpha = animPlaying && shotFired && animT < T_SHOT + 0.16F
                    ? Math.round(70 * (1.0F - (animT - T_SHOT) / 0.16F))
                    : (hovered ? Math.round(28 + 14 * pulse) : 20);
            int gRgb = (animPlaying && shotFired && animT < T_SHOT + 0.16F) ? 0xFFC84A : 0x5CE8FF;
            g.fillGradient(boxX + 1, boxY + 1, boxX + boxW - 1, boxY + boxH / 2,
                    (gAlpha << 24) | gRgb, gRgb);
        }

        // 边框 + 四角战术括号
        int borderCol = hovered ? 0xBB7BEBFF : 0x6E3D9EC0;
        g.fill(boxX, boxY, boxX + boxW, boxY + 1, borderCol);
        g.fill(boxX, boxY + boxH - 1, boxX + boxW, boxY + boxH, borderCol);
        g.fill(boxX, boxY + 1, boxX + 1, boxY + boxH - 1, borderCol);
        g.fill(boxX + boxW - 1, boxY + 1, boxX + boxW, boxY + boxH - 1, borderCol);
        int brCol = hovered ? 0xFFA4F6FF : 0xFF6CDCF8;
        drawBrackets(g, boxX, boxY, boxX + boxW, boxY + boxH, 5, brCol);

        // 2. 计算严格居中对齐的枪械与右侧靶标坐标（无底部多余文字，垂直完全居中）
        float centerY = boxY + boxH * 0.50F;
        float floatY = animPlaying ? 0.0F : Mth.sin((now % 3200L) / 3200.0F * Mth.TWO_PI) * 0.9F;

        // 后坐力位移动画（开火瞬间向后坐回弹并轻微枪口上跳）
        float recoilX = 0.0F;
        float recoilKickDeg = 0.0F;
        if (shotFired && animT < T_SHOT + 0.34F) {
            float rt = (animT - T_SHOT) / 0.34F;
            float wave = Mth.sin(rt * Mth.PI) * (1.0F - rt * 0.55F);
            recoilX = -wave * 6.5F;
            recoilKickDeg = -wave * 6.8F;
        }

        float gunCx = boxX + boxW * 0.36F + recoilX;
        float gunCy = centerY + floatY;
        float spriteDraw = Math.min(boxH * 1.02F, boxW * 0.46F);
        float muzzleX = gunCx + spriteDraw * 0.52F;
        float muzzleY = gunCy - 0.5F;

        // 靶标位于右侧偏中，受击瞬间微震颤
        float shakeX = 0.0F;
        float shakeY = 0.0F;
        if (shotFired && animT < T_SHOT + 0.18F) {
            float decay = 1.0F - (animT - T_SHOT) / 0.18F;
            shakeX = Mth.sin((animT - T_SHOT) * 110.0F) * 2.2F * decay * decay;
            shakeY = Mth.cos((animT - T_SHOT) * 135.0F) * 1.6F * decay * decay;
        }
        float targetCx = boxX + boxW * 0.81F + shakeX;
        float targetCy = centerY + shakeY;
        float targetR = Math.min(12.5F, (boxH - 12) * 0.34F);

        // 3. 激光瞄准线（开火前瞄准连线，锁定时变亮红）
        if (!shotFired) {
            float lockBoost = animPlaying ? Mth.clamp(animT / T_SHOT, 0.0F, 1.0F) : 0.0F;
            var laserBuf = CinemaUiBridge.quads(g, true);
            Matrix4f lm = g.pose().last().pose();
            CinemaUiBridge.putStrokeSegment(laserBuf, lm, muzzleX - 2.0F, muzzleY, targetCx, targetCy,
                    0.85F + 0.45F * lockBoost,
                    SRETheme.withAlpha(0xFFFF2E3A, 0.28F + 0.55F * lockBoost + (hovered ? 0.18F : 0.0F)));
        }

        // 4. 绘制真实 XM-20 狙击枪贴图（原图左下→右上 45°，顺时针旋 +45° 后水平朝右精准对齐）
        g.flush();
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        var pose = g.pose();
        pose.pushPose();
        pose.translate(gunCx, gunCy, 0.0F);
        pose.mulPose(new Quaternionf().rotationZ((float) Math.toRadians(45.0F + recoilKickDeg)));
        float halfS = spriteDraw * 0.5F;
        pose.translate(-halfS, -halfS, 0.0F);
        int drawInt = Math.max(16, Math.round(spriteDraw));
        g.blit(XM20_SLOT_TEX, 0, 0, drawInt, drawInt, 0.0F, 0.0F, 64, 64, 64, 64);
        pose.popPose();
        g.flush();
        RenderSystem.enableDepthTest();

        // 5. 开火后抛出的金色弹壳（向上左抛物线飞出）
        if (shotFired && animT < T_SHOT + 0.48F) {
            float st = (animT - T_SHOT) / 0.48F;
            float shellX = gunCx - 4.0F - st * 14.0F;
            float shellY = gunCy - 2.0F - (1.0F - (1.0F - 2.0F * st) * (1.0F - 2.0F * st)) * 9.5F + st * 5.0F;
            float shellA = (1.0F - st) * 0.95F;
            var sBuf = CinemaUiBridge.quads(g, false);
            Matrix4f sm = g.pose().last().pose();
            float ang = st * 9.0F;
            float dx = Mth.cos(ang) * 2.0F;
            float dy = Mth.sin(ang) * 2.0F;
            CinemaUiBridge.putStrokeSegment(sBuf, sm, shellX - dx, shellY - dy, shellX + dx, shellY + dy,
                    1.35F, SRETheme.withAlpha(0xFFFFCA46, shellA));
        }

        // 6. 开火瞬间的金色枪口焰 + 超音速金色弹道火光
        if (shotFired && animT < T_SHOT + 0.16F) {
            float ft = (animT - T_SHOT) / 0.16F;
            float fa = (1.0F - ft) * (1.0F - ft);
            var fx = CinemaUiBridge.quads(g, true);
            Matrix4f fm = g.pose().last().pose();
            CinemaUiBridge.putStrokeSegment(fx, fm, muzzleX, muzzleY, targetCx, targetCy,
                    3.2F * (1.0F - ft * 0.45F), SRETheme.withAlpha(0xFFFFAE28, 0.85F * fa));
            CinemaUiBridge.putStrokeSegment(fx, fm, muzzleX, muzzleY, targetCx, targetCy,
                    1.25F, SRETheme.withAlpha(0xFFFFFCE2, fa));
            CinemaUiBridge.putDiamond(fx, fm, muzzleX + 1.0F, muzzleY, 5.2F * (1.0F - ft * 0.35F),
                    SRETheme.withAlpha(0xFFFFDC66, 0.95F * fa));
        }

        // 7. 绘制右侧战术靶标（含锁定收紧、中弹火花、弹孔裂纹与红 X 盖章）
        drawShowcaseTarget(g, targetCx, targetCy, targetR, animPlaying, animT, shotFired, crossStarted,
                hovered, pulse, fadeOutMul);
    }

    private static void drawShowcaseTarget(GuiGraphics g, float cx, float cy, float r,
                                           boolean animPlaying, float animT, boolean shotFired,
                                           boolean crossStarted, boolean hovered, float pulse, float fadeOutMul) {
        var buf = CinemaUiBridge.quads(g, false);
        Matrix4f m = g.pose().last().pose();

        float lockT = animPlaying ? Mth.clamp(animT / T_SHOT, 0.0F, 1.0F) : 0.0F;
        float curR = r * (1.0F - (animPlaying && !shotFired ? 0.14F * lockT : 0.0F));
        int ringCol = (animPlaying && !shotFired)
                ? SRETheme.blendColors(0xFF56D8F8, 0xFFFF323C, lockT)
                : (hovered ? 0xFF7BEBFF : 0xFF4CAEC8);

        // 靶盘底色与双同心环
        CinemaUiBridge.putRing(buf, m, cx, cy, 0.0F, curR, SRETheme.withAlpha(0xFF0A141E, 0.88F), 24);
        CinemaUiBridge.putRing(buf, m, cx, cy, curR - 0.9F, curR + 0.35F, SRETheme.withAlpha(ringCol, 0.88F), 24);
        CinemaUiBridge.putRing(buf, m, cx, cy, curR * 0.48F - 0.5F, curR * 0.48F + 0.3F,
                SRETheme.withAlpha(ringCol, 0.45F), 20);
        // 靶盘十字线
        CinemaUiBridge.putStrokeSegment(buf, m, cx - curR - 2.0F, cy, cx - 2.2F, cy, 0.75F,
                SRETheme.withAlpha(ringCol, 0.55F));
        CinemaUiBridge.putStrokeSegment(buf, m, cx + 2.2F, cy, cx + curR + 2.0F, cy, 0.75F,
                SRETheme.withAlpha(ringCol, 0.55F));
        CinemaUiBridge.putStrokeSegment(buf, m, cx, cy - curR - 2.0F, cx, cy - 2.2F, 0.75F,
                SRETheme.withAlpha(ringCol, 0.55F));
        CinemaUiBridge.putStrokeSegment(buf, m, cx, cy + 2.2F, cx, cy + curR + 2.0F, 0.75F,
                SRETheme.withAlpha(ringCol, 0.55F));

        if (!shotFired) {
            CinemaUiBridge.putDiamond(buf, m, cx, cy, 1.8F + (hovered ? 0.4F * pulse : 0.0F),
                    SRETheme.withAlpha(0xFFFF2C38, 0.95F));
            return;
        }

        // 中弹焦黑弹孔 + 5 条细裂纹 + 冷却余烬（随末段平滑淡出复位）
        float sinceShot = Math.max(0.0F, animT - T_SHOT);
        float holeR = Math.max(2.1F, r * 0.22F);
        CinemaUiBridge.putRing(buf, m, cx, cy, 0.0F, holeR * 1.85F,
                SRETheme.withAlpha(0xFF0A080C, 0.58F * fadeOutMul), 16);
        CinemaUiBridge.putRing(buf, m, cx, cy, holeR * 0.85F, holeR * 1.25F,
                SRETheme.withAlpha(0xFFC2C9D2, 0.65F * fadeOutMul), 16);
        CinemaUiBridge.putRing(buf, m, cx, cy, 0.0F, holeR * 0.90F,
                SRETheme.withAlpha(0xFF030305, 0.96F * fadeOutMul), 14);
        for (int i = 0; i < 5; i++) {
            float a = i * (Mth.TWO_PI / 5.0F) + 0.35F;
            float r1 = holeR * 0.85F;
            float r2 = holeR * (1.85F + (i % 2) * 0.45F);
            CinemaUiBridge.putStrokeSegment(buf, m,
                    cx + Mth.cos(a) * r1, cy + Mth.sin(a) * r1,
                    cx + Mth.cos(a) * r2, cy + Mth.sin(a) * r2,
                    0.8F, SRETheme.withAlpha(0xFF100E14, 0.84F * fadeOutMul));
        }
        if (sinceShot < 0.50F) {
            float ember = 1.0F - sinceShot / 0.50F;
            var glow = CinemaUiBridge.quads(g, true);
            CinemaUiBridge.putDiamond(glow, m, cx, cy, holeR * (0.95F + 0.45F * ember),
                    SRETheme.withAlpha(0xFFFF6E20, 0.92F * ember));
        }

        // 中弹瞬间 8 道金白火花 + 冲击环
        if (sinceShot < 0.40F) {
            float st = sinceShot / 0.40F;
            float sFade = (1.0F - st) * (1.0F - st);
            var sparkBuf = CinemaUiBridge.quads(g, true);
            if (st < 0.55F) {
                float rt = st / 0.55F;
                float sr = r * (0.25F + 1.05F * SRETheme.easeOutCubic(rt));
                CinemaUiBridge.putRing(sparkBuf, m, cx, cy, Math.max(0.5F, sr - 1.3F), sr,
                        SRETheme.withAlpha(0xFFFFCC52, (1.0F - rt) * 0.88F), 20);
            }
            for (int i = 0; i < 8; i++) {
                float a = i * (Mth.TWO_PI / 8.0F) + 0.25F;
                float speed = r * (0.95F + (i % 3) * 0.30F);
                float dist = speed * SRETheme.easeOutCubic(st);
                float tail = Math.max(0.0F, dist - r * 0.38F * (1.0F - st));
                CinemaUiBridge.putStrokeSegment(sparkBuf, m,
                        cx + Mth.cos(a) * tail, cy + Mth.sin(a) * tail + st * st * 2.5F,
                        cx + Mth.cos(a) * dist, cy + Mth.sin(a) * dist + st * st * 3.2F,
                        1.1F, SRETheme.withAlpha(0xFFFFD862, 0.94F * sFade));
            }
        }

        // 阶段 ③：红 “X” 符号重压盖章（重新获取非加色 Buffer，避免上方切换加色 Buffer 后复用已关闭的 BufferBuilder 崩溃）
        if (crossStarted) {
            var crossBuf = CinemaUiBridge.quads(g, false);
            float ct = Mth.clamp((animT - T_CROSS_START) / (T_CROSS_DONE - T_CROSS_START), 0.0F, 1.0F);
            float scale = Mth.lerp(SRETheme.easeOutCubic(ct), 1.75F, 1.0F);
            float vis = Mth.clamp(ct * 2.6F, 0.0F, 1.0F) * fadeOutMul;
            float half = r * 0.68F * scale;
            float thick = 1.9F;
            int shCol = SRETheme.withAlpha(0xFF420409, 0.88F * vis);
            int rdCol = SRETheme.withAlpha(0xFFF21E2C, 0.96F * vis);
            CinemaUiBridge.putStrokeSegment(crossBuf, m, cx - half, cy - half + 0.9F, cx + half, cy + half + 0.9F,
                    thick + 1.0F, shCol);
            CinemaUiBridge.putStrokeSegment(crossBuf, m, cx + half, cy - half + 0.9F, cx - half, cy + half + 0.9F,
                    thick + 1.0F, shCol);
            CinemaUiBridge.putStrokeSegment(crossBuf, m, cx - half, cy - half, cx + half, cy + half, thick, rdCol);
            CinemaUiBridge.putStrokeSegment(crossBuf, m, cx + half, cy - half, cx - half, cy + half, thick, rdCol);
        }
    }

    private static void drawBrackets(GuiGraphics g, int x0, int y0, int x1, int y1, int len, int color) {
        g.fill(x0, y0, x0 + len, y0 + 1, color);
        g.fill(x0, y0, x0 + 1, y0 + len, color);
        g.fill(x1 - len, y0, x1, y0 + 1, color);
        g.fill(x1 - 1, y0, x1, y0 + len, color);
        g.fill(x0, y1 - 1, x0 + len, y1, color);
        g.fill(x0, y1 - len, x0 + 1, y1, color);
        g.fill(x1 - len, y1 - 1, x1, y1, color);
        g.fill(x1 - 1, y1 - len, x1, y1, color);
    }
}
