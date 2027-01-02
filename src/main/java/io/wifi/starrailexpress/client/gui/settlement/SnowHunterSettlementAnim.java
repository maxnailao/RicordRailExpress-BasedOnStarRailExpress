package io.wifi.starrailexpress.client.gui.settlement;

import com.mojang.blaze3d.systems.RenderSystem;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.index.TMMSounds;
import net.exmo.sre.loading.CinemaUiBridge;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 被雪原猎手击杀的玩家专属对局结算头像演出动画：
 * <ol>
 *     <li><b>0.00s – 0.88s（狙击瞄准镜瞄准锁定）</b>：光学瞄准镜十字与红色激光点从侧上方平滑移入并微晃锁定头像中心，锁定完成瞬间红圈爆闪；</li>
 *     <li><b>0.72s – 1.40s（狙击枪现身射击 + 弹孔）</b>：右侧滑入 XM-20 狙击枪剪影，0.92s 瞬间枪口喷出金白枪口焰与弹道火光、播放狙击枪声、头像受击震颤并炸出金火星与焦黑弹孔（伴随余烬与青烟）；</li>
 *     <li><b>1.38s+（猩红 “X” 符号重压盖章）</b>：在弹孔清晰定格之后，醒目红 “X” 符号以冲击弹性重重砸落在头像上，弹孔仍保留在红叉中心。</li>
 * </ol>
 */
@Environment(EnvType.CLIENT)
public final class SnowHunterSettlementAnim {

    private static final float START_DELAY = 0.30F;
    private static final float STAGGER_STEP = 0.32F;
    private static final float T_LOCK_START = 0.00F;
    private static final float T_RIFLE_IN = 0.64F;
    private static final float T_SHOT = 0.92F;
    private static final float T_RIFLE_OUT = 1.38F;
    private static final float T_CROSS_STAMP = 1.38F;
    private static final float T_CROSS_DONE = 1.66F;

    private final Map<UUID, Integer> victimOrder = new HashMap<>();
    private final Set<UUID> lockSoundPlayed = new HashSet<>();
    private final Set<UUID> shotSoundPlayed = new HashSet<>();
    private final Set<UUID> crossSoundPlayed = new HashSet<>();
    private float elapsed = 0.0F;
    private boolean started = false;

    public void reset() {
        victimOrder.clear();
        lockSoundPlayed.clear();
        shotSoundPlayed.clear();
        crossSoundPlayed.clear();
        elapsed = 0.0F;
        started = false;
    }

    public void tick(float dt, boolean deskReady) {
        if (!deskReady) {
            return;
        }
        started = true;
        elapsed += Math.min(dt, 0.08F);
    }

    private int getOrAssignOrder(UUID uuid) {
        return victimOrder.computeIfAbsent(uuid, k -> victimOrder.size());
    }

    /**
     * 渲染被雪原猎手击杀玩家的结算头像及完整狙击处决演出（底图 + 覆盖层一次完成，适用于 MVP 等独立相框）。
     *
     * @param playAudio 是否允许本次渲染触发音效（主证物相片墙为 true，MVP 小框避免重复播音可为 false）
     */
    public void renderVictimAvatar(GuiGraphics g, ResourceLocation skin, UUID uuid,
                                   int x, int y, int size, float alpha, boolean playAudio) {
        renderVictimAvatarBase(g, skin, uuid, x, y, size, alpha);
        renderVictimOverlay(g, uuid, x, y, size, alpha, playAudio);
    }

    /** 仅绘制玩家头像底图（开枪前彩色、中弹瞬间转冷灰阵亡态 + 受击震颤），用于卡片文字下层。 */
    public void renderVictimAvatarBase(GuiGraphics g, ResourceLocation skin, UUID uuid,
                                       int x, int y, int size, float alpha) {
        if (size <= 0 || alpha <= 0.01F) {
            return;
        }
        int order = getOrAssignOrder(uuid);
        boolean motion = CinemaUiBridge.motionEnabled();
        float localT = computeLocalT(order, motion);
        boolean shotFired = localT >= T_SHOT;

        float shakeX = 0.0F;
        float shakeY = 0.0F;
        if (motion && shotFired && localT < T_SHOT + 0.20F) {
            float decay = 1.0F - (localT - T_SHOT) / 0.20F;
            float amp = Math.max(1.4F, size * 0.085F) * decay * decay;
            shakeX = Mth.sin((localT - T_SHOT) * 105.0F) * amp;
            shakeY = Mth.cos((localT - T_SHOT) * 130.0F) * amp * 0.75F;
        }
        drawAvatarBase(g, skin, x + Math.round(shakeX), y + Math.round(shakeY), size, alpha, shotFired);
    }

    /** 绘制瞄准镜锁定、XM-20 狙击枪射击、焦黑弹孔、火花与猩红 “X” 覆盖层（置于卡片顶层不被文字遮挡）。 */
    public void renderVictimOverlay(GuiGraphics g, UUID uuid,
                                    int x, int y, int size, float alpha, boolean playAudio) {
        if (size <= 0 || alpha <= 0.01F) {
            return;
        }
        int order = getOrAssignOrder(uuid);
        boolean motion = CinemaUiBridge.motionEnabled();
        float localT = computeLocalT(order, motion);

        boolean shotFired = localT >= T_SHOT;
        boolean crossStarted = localT >= T_CROSS_STAMP;

        // 音效触发（严格一次）
        if (playAudio && motion && started) {
            Minecraft mc = Minecraft.getInstance();
            if (mc != null && mc.getSoundManager() != null) {
                if (localT >= 0.58F && lockSoundPlayed.add(uuid)) {
                    mc.getSoundManager().play(SimpleSoundInstance.forUI(
                            SoundEvents.NOTE_BLOCK_BIT.value(), 1.88F, 0.22F));
                }
                if (shotFired && shotSoundPlayed.add(uuid)) {
                    mc.getSoundManager().play(SimpleSoundInstance.forUI(
                            TMMSounds.ITEM_SNIPER_RIFLE_SHOOT, 1.04F, 0.36F));
                }
                if (crossStarted && crossSoundPlayed.add(uuid)) {
                    mc.getSoundManager().play(SimpleSoundInstance.forUI(
                            SoundEvents.UI_BUTTON_CLICK.value(), 0.72F, 0.38F));
                }
            }
        }

        // 受击瞬间震颤偏移
        float shakeX = 0.0F;
        float shakeY = 0.0F;
        if (motion && shotFired && localT < T_SHOT + 0.20F) {
            float decay = 1.0F - (localT - T_SHOT) / 0.20F;
            float amp = Math.max(1.4F, size * 0.085F) * decay * decay;
            shakeX = Mth.sin((localT - T_SHOT) * 105.0F) * amp;
            shakeY = Mth.cos((localT - T_SHOT) * 130.0F) * amp * 0.75F;
        }

        float cx = x + size * 0.5F + shakeX;
        float cy = y + size * 0.5F + shakeY;
        // 弹着点略偏头像额心（让焦黑弹孔在红 “X” 盖章后依然清晰可辨）
        float hitX = cx + size * 0.04F;
        float hitY = cy - size * 0.08F;

        // 1. 阶段 ①：瞄准镜瞄准与锁定（0.00s ~ 1.06s）
        if (motion && localT >= T_LOCK_START && localT < T_SHOT + 0.14F) {
            drawScopeAimOverlay(g, hitX, hitY, size, localT, alpha);
        }

        // 2. 阶段 ②：中弹瞬间弹孔（持久保留）+ 爆闪/火星 + 狙击枪射击演出
        if (shotFired) {
            float sinceShot = Math.max(0.0F, localT - T_SHOT);
            drawBulletHole(g, hitX, hitY, size, sinceShot, alpha);
            if (motion && sinceShot < 0.45F) {
                drawShotImpactBurst(g, hitX, hitY, size, sinceShot, alpha);
            }
        }

        // 狙击枪从右下切入、开火后坐力与退场（0.64s ~ 1.50s）
        if (motion && localT >= T_RIFLE_IN && localT < T_RIFLE_OUT + 0.12F) {
            drawSniperRifleShot(g, hitX, hitY, size, localT, alpha);
        }

        // 3. 阶段 ③：弹孔之后出现醒目红 “X” 符号（1.38s+）
        if (crossStarted) {
            float crossT = motion ? Mth.clamp((localT - T_CROSS_STAMP) / (T_CROSS_DONE - T_CROSS_STAMP), 0.0F, 1.0F) : 1.0F;
            drawRedCrossStamp(g, cx, cy, size, crossT, alpha);
        }
    }

    private float computeLocalT(int order, boolean motion) {
        return motion
                ? (started ? (elapsed - (START_DELAY + order * STAGGER_STEP)) : -1.0F)
                : 3.0F;
    }

    private static void drawAvatarBase(GuiGraphics g, ResourceLocation skin, int x, int y, int size,
                                       float alpha, boolean deadTone) {
        g.flush();
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        if (deadTone) {
            RenderSystem.setShaderColor(0.54F, 0.59F, 0.68F, Mth.clamp(alpha * 0.90F, 0.0F, 1.0F));
        } else {
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, Mth.clamp(alpha, 0.0F, 1.0F));
        }
        try {
            g.blit(skin, x, y, size, size, 8.0F, 8.0F, 8, 8, 64, 64);
            g.blit(skin, x, y, size, size, 40.0F, 8.0F, 8, 8, 64, 64);
        } finally {
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            RenderSystem.enableDepthTest();
        }
        if (deadTone) {
            g.fill(x, y, x + size, y + size, SRETheme.withAlpha(0xFF141822, 0.24F * alpha));
        }
    }

    /** 阶段 ①：瞄准镜从偏角滑入、呼吸微晃并紧缩锁定头像中心 */
    private static void drawScopeAimOverlay(GuiGraphics g, float cx, float cy, int size, float localT, float alpha) {
        float enterT = SRETheme.easeOutCubic(Mth.clamp(localT / 0.52F, 0.0F, 1.0F));
        float exitFade = localT > T_SHOT ? (1.0F - Mth.clamp((localT - T_SHOT) / 0.14F, 0.0F, 1.0F)) : 1.0F;
        float vis = Mth.clamp(localT / 0.16F, 0.0F, 1.0F) * exitFade * alpha;
        if (vis <= 0.02F) return;

        // 瞄准镜初始在右上偏移，平滑套向目标中心并带微幅自然晃动
        float swayDamp = (1.0F - Mth.clamp((localT - 0.30F) / 0.55F, 0.0F, 1.0F));
        float offX = (1.0F - enterT) * size * 0.48F + Mth.sin(localT * 14.0F) * size * 0.07F * swayDamp;
        float offY = -(1.0F - enterT) * size * 0.36F + Mth.cos(localT * 11.0F) * size * 0.06F * swayDamp;
        float sx = cx + offX;
        float sy = cy + offY;

        boolean locked = localT >= 0.58F;
        float lockT = locked ? Mth.clamp((localT - 0.58F) / 0.26F, 0.0F, 1.0F) : 0.0F;
        float radius = Mth.lerp(enterT, size * 0.72F, size * 0.48F) - lockT * size * 0.04F;

        var buf = CinemaUiBridge.quads(g, false);
        Matrix4f m = g.pose().last().pose();

        // 外圈暗黑镜筒环 + 内圈冰青/锁定猩红细框
        int rimCol = locked ? SRETheme.blendColors(0xFF4BE0FF, 0xFFFF2B38, lockT) : 0xFF56E2FF;
        CinemaUiBridge.putRing(buf, m, sx, sy, radius - 0.8F, radius + 1.8F, SRETheme.withAlpha(0xFF060A10, 0.92F * vis), 28);
        CinemaUiBridge.putRing(buf, m, sx, sy, radius - 0.9F, radius + 0.35F, SRETheme.withAlpha(rimCol, 0.92F * vis), 28);

        // 十字狙击密位线（留出极细中心瞄准空隙）
        float gap = Math.max(1.6F, size * 0.07F);
        int lineCol = SRETheme.withAlpha(0xFF0A1018, 0.90F * vis);
        int accentLine = SRETheme.withAlpha(rimCol, 0.75F * vis);
        CinemaUiBridge.putStrokeSegment(buf, m, sx - radius, sy, sx - gap, sy, 0.95F, lineCol);
        CinemaUiBridge.putStrokeSegment(buf, m, sx + gap, sy, sx + radius, sy, 0.95F, lineCol);
        CinemaUiBridge.putStrokeSegment(buf, m, sx, sy - radius, sx, sy - gap, 0.95F, lineCol);
        CinemaUiBridge.putStrokeSegment(buf, m, sx, sy + gap, sx, sy + radius, 0.95F, lineCol);

        // 密位刻度小横杠
        float tickStep = radius * 0.45F;
        CinemaUiBridge.putStrokeSegment(buf, m, sx - tickStep, sy - 1.6F, sx - tickStep, sy + 1.6F, 0.8F, accentLine);
        CinemaUiBridge.putStrokeSegment(buf, m, sx + tickStep, sy - 1.6F, sx + tickStep, sy + 1.6F, 0.8F, accentLine);
        CinemaUiBridge.putStrokeSegment(buf, m, sx - 1.6F, sy - tickStep, sx + 1.6F, sy - tickStep, 0.8F, accentLine);
        CinemaUiBridge.putStrokeSegment(buf, m, sx - 1.6F, sy + tickStep, sx + 1.6F, sy + tickStep, 0.8F, accentLine);

        // 中心红色激光锁定点
        CinemaUiBridge.putDiamond(buf, m, sx, sy, Math.max(1.6F, size * 0.068F) + lockT * 0.7F,
                SRETheme.withAlpha(0xFFFF242E, 0.96F * vis));
        CinemaUiBridge.putDiamond(buf, m, sx, sy, Math.max(0.8F, size * 0.032F),
                SRETheme.withAlpha(0xFFFFD8D8, vis));

        // 锁定完成脉冲扩张圈
        if (locked && lockT < 1.0F) {
            float pr = radius * (1.0F + lockT * 0.42F);
            CinemaUiBridge.putRing(buf, m, sx, sy, pr - 0.9F, pr,
                    SRETheme.withAlpha(0xFFFF3038, (1.0F - lockT) * 0.85F * vis), 24);
        }
    }

    /** 阶段 ②：XM-20 狙击枪剪影从右下入场、开火喷焰弹道与后坐力退场 */
    private static void drawSniperRifleShot(GuiGraphics g, float cx, float cy, int size, float localT, float alpha) {
        float enterT = SRETheme.easeOutCubic(Mth.clamp((localT - T_RIFLE_IN) / 0.22F, 0.0F, 1.0F));
        float exitT = localT > T_RIFLE_OUT - 0.16F
                ? Mth.clamp((localT - (T_RIFLE_OUT - 0.16F)) / 0.26F, 0.0F, 1.0F)
                : 0.0F;
        float vis = enterT * (1.0F - exitT) * alpha;
        if (vis <= 0.02F) return;

        // 后坐力向右下回弹再复位
        float recoil = 0.0F;
        if (localT >= T_SHOT) {
            float rt = Mth.clamp((localT - T_SHOT) / 0.24F, 0.0F, 1.0F);
            recoil = Mth.sin(rt * Mth.PI) * (1.0F - rt * 0.45F) * Math.max(3.5F, size * 0.16F);
        }

        // 枪口对准头像中心，枪身位于头像右下方 32° 斜向指向左上
        float aimAngle = (float) Math.toRadians(32.0);
        float cosA = Mth.cos(aimAngle);
        float sinA = Mth.sin(aimAngle);
        float muzzleDist = size * 0.44F + (1.0F - enterT) * size * 0.50F + exitT * size * 0.35F + recoil;
        float muzzleX = cx + cosA * muzzleDist;
        float muzzleY = cy + sinA * muzzleDist;

        // 开火瞬间金白枪口焰 + 弹道光束（0.92s ~ 1.08s）
        if (localT >= T_SHOT && localT < T_SHOT + 0.16F) {
            float ft = (localT - T_SHOT) / 0.16F;
            float fa = (1.0F - ft) * (1.0F - ft) * alpha;
            var fx = CinemaUiBridge.quads(g, true);
            Matrix4f fm = g.pose().last().pose();
            // 金黄弹道光束从枪口直穿头像中心
            CinemaUiBridge.putStrokeSegment(fx, fm, muzzleX, muzzleY, cx, cy,
                    Math.max(2.2F, size * 0.095F) * (1.0F - ft * 0.4F),
                    SRETheme.withAlpha(0xFFFFB028, 0.85F * fa));
            CinemaUiBridge.putStrokeSegment(fx, fm, muzzleX, muzzleY, cx, cy,
                    Math.max(1.0F, size * 0.042F),
                    SRETheme.withAlpha(0xFFFFFCE0, fa));
            // 枪口耀斑
            CinemaUiBridge.putDiamond(fx, fm, muzzleX, muzzleY, Math.max(3.2F, size * 0.14F) * (1.0F - ft * 0.3F),
                    SRETheme.withAlpha(0xFFFFD85A, 0.92F * fa));
        }

        // 绘制高辨识度 XM-20 狙击步枪矢量轮廓（局部坐标系：原点在枪口，+X 指向枪托，-Y 指向倍镜上方）
        float s = Math.max(0.72F, size / 30.0F);
        var pose = g.pose();
        pose.pushPose();
        pose.translate(muzzleX, muzzleY, 0.0F);
        pose.mulPose(new Quaternionf().rotationZ(aimAngle));
        pose.scale(s, s, 1.0F);

        var buf = CinemaUiBridge.quads(g, false);
        Matrix4f m = pose.last().pose();
        int darkMetal = SRETheme.withAlpha(0xFF141B24, 0.96F * vis);
        int steelBody = SRETheme.withAlpha(0xFF334354, 0.96F * vis);
        int frostTrim = SRETheme.withAlpha(0xFF7AD8F5, 0.92F * vis);
        int scopeGlass = SRETheme.withAlpha(0xFF42C6F0, 0.92F * vis);

        // 制退器 + 长狙击枪管
        CinemaUiBridge.putRect(buf, m, -1.5F, -1.3F, 1.2F, 1.3F, darkMetal);
        CinemaUiBridge.putRect(buf, m, 1.2F, -0.75F, 11.5F, 0.75F, steelBody);
        // 护木 + 机匣主体
        CinemaUiBridge.putRect(buf, m, 7.0F, -1.4F, 17.5F, 1.8F, darkMetal);
        CinemaUiBridge.putRect(buf, m, 8.2F, -0.4F, 16.5F, 0.6F, frostTrim);
        // 弹匣 + 握把
        CinemaUiBridge.putRect(buf, m, 12.2F, 1.7F, 14.8F, 4.3F, steelBody);
        CinemaUiBridge.putRect(buf, m, 16.2F, 1.6F, 18.2F, 4.4F, darkMetal);
        // 镂空狙击枪托
        CinemaUiBridge.putRect(buf, m, 17.5F, -1.1F, 24.0F, 1.7F, steelBody);
        CinemaUiBridge.putRect(buf, m, 22.8F, -1.3F, 24.5F, 2.5F, darkMetal);
        // 顶部 8x 瞄准镜 + 物镜蓝光
        CinemaUiBridge.putRect(buf, m, 10.0F, -2.5F, 11.2F, -1.3F, steelBody);
        CinemaUiBridge.putRect(buf, m, 14.8F, -2.5F, 16.0F, -1.3F, steelBody);
        CinemaUiBridge.putRect(buf, m, 8.2F, -4.3F, 17.2F, -2.3F, darkMetal);
        CinemaUiBridge.putRect(buf, m, 7.4F, -4.6F, 8.8F, -2.0F, scopeGlass);

        pose.popPose();
    }

    /** 中弹后永久保留在头像中心的焦黑弹孔 + 放射微裂纹 + 冷却红热余烬 */
    private static void drawBulletHole(GuiGraphics g, float cx, float cy, int size, float sinceShot, float alpha) {
        float holeR = Math.max(2.2F, size * 0.115F);
        var buf = CinemaUiBridge.quads(g, false);
        Matrix4f m = g.pose().last().pose();

        // 外圈烟熏焦痕 + 崩裂灰白边缘 + 漆黑弹孔中心
        CinemaUiBridge.putRing(buf, m, cx, cy, 0.0F, holeR * 1.95F,
                SRETheme.withAlpha(0xFF0A080C, 0.56F * alpha), 16);
        CinemaUiBridge.putRing(buf, m, cx, cy, holeR * 0.85F, holeR * 1.25F,
                SRETheme.withAlpha(0xFFB8BFC8, 0.62F * alpha), 16);
        CinemaUiBridge.putRing(buf, m, cx, cy, 0.0F, holeR * 0.90F,
                SRETheme.withAlpha(0xFF030305, 0.96F * alpha), 14);

        // 5 条细小放射状弹孔裂纹
        for (int i = 0; i < 5; i++) {
            float a = i * (Mth.TWO_PI / 5.0F) + 0.35F;
            float r1 = holeR * 0.85F;
            float r2 = holeR * (1.85F + (i % 2) * 0.55F);
            CinemaUiBridge.putStrokeSegment(buf, m,
                    cx + Mth.cos(a) * r1, cy + Mth.sin(a) * r1,
                    cx + Mth.cos(a) * r2, cy + Mth.sin(a) * r2,
                    0.85F, SRETheme.withAlpha(0xFF100E14, 0.84F * alpha));
        }

        // 中弹后前 0.65 秒内炽热红橙余烬缓缓冷却
        if (sinceShot < 0.65F) {
            float ember = 1.0F - sinceShot / 0.65F;
            var glow = CinemaUiBridge.quads(g, true);
            CinemaUiBridge.putDiamond(glow, m, cx, cy, holeR * (0.95F + 0.45F * ember),
                    SRETheme.withAlpha(0xFFFF681A, 0.90F * ember * alpha));
        }
    }

    /** 中弹瞬间 2D 金白冲击星芒 + 8 道迸溅火星 */
    private static void drawShotImpactBurst(GuiGraphics g, float cx, float cy, int size, float sinceShot, float alpha) {
        float t = Mth.clamp(sinceShot / 0.45F, 0.0F, 1.0F);
        float fade = (1.0F - t) * (1.0F - t) * alpha;
        var buf = CinemaUiBridge.quads(g, true);
        Matrix4f m = g.pose().last().pose();

        // 冲击扩散光环
        if (t < 0.55F) {
            float rt = t / 0.55F;
            float r = size * (0.12F + 0.46F * SRETheme.easeOutCubic(rt));
            CinemaUiBridge.putRing(buf, m, cx, cy, Math.max(0.5F, r - 1.4F), r,
                    SRETheme.withAlpha(0xFFFFCC52, (1.0F - rt) * 0.88F * alpha), 20);
        }

        // 8 道高速四散金白火花
        for (int i = 0; i < 8; i++) {
            float a = i * (Mth.TWO_PI / 8.0F) + 0.22F;
            float speed = size * (0.38F + (i % 3) * 0.14F);
            float dist = speed * SRETheme.easeOutCubic(t);
            float tail = Math.max(0.0F, dist - size * 0.16F * (1.0F - t));
            float x0 = cx + Mth.cos(a) * tail;
            float y0 = cy + Mth.sin(a) * tail + t * t * size * 0.12F;
            float x1 = cx + Mth.cos(a) * dist;
            float y1 = cy + Mth.sin(a) * dist + t * t * size * 0.16F;
            CinemaUiBridge.putStrokeSegment(buf, m, x0, y0, x1, y1, 1.15F,
                    SRETheme.withAlpha(0xFFFFD45A, 0.94F * fade));
        }
    }

    /** 阶段 ③：在弹孔之上重重盖下的醒目猩红 “X” 符号（带弹性缩放与暗红描边） */
    private static void drawRedCrossStamp(GuiGraphics g, float cx, float cy, int size, float t, float alpha) {
        float ease = SRETheme.easeOutCubic(t);
        float scale = Mth.lerp(ease, 1.75F, 1.0F);
        float vis = Mth.clamp(t * 2.6F, 0.0F, 1.0F) * alpha;
        float half = size * 0.37F * scale;
        float thick = Math.max(1.8F, size * 0.090F);

        var buf = CinemaUiBridge.quads(g, false);
        Matrix4f m = g.pose().last().pose();

        // 暗红立体阴影底边
        int shadowCol = SRETheme.withAlpha(0xFF420409, 0.88F * vis);
        CinemaUiBridge.putStrokeSegment(buf, m, cx - half, cy - half + 1.0F, cx + half, cy + half + 1.0F, thick + 1.2F, shadowCol);
        CinemaUiBridge.putStrokeSegment(buf, m, cx + half, cy - half + 1.0F, cx - half, cy + half + 1.0F, thick + 1.2F, shadowCol);

        // 醒目猩红 “X” 主笔
        int redCol = SRETheme.withAlpha(0xFFF21E2C, 0.96F * vis);
        CinemaUiBridge.putStrokeSegment(buf, m, cx - half, cy - half, cx + half, cy + half, thick, redCol);
        CinemaUiBridge.putStrokeSegment(buf, m, cx + half, cy - half, cx - half, cy + half, thick, redCol);

        // 盖章瞬间红光微环
        if (t < 0.85F) {
            float rt = t / 0.85F;
            float r = size * (0.28F + 0.36F * rt);
            CinemaUiBridge.putRing(buf, m, cx, cy, Math.max(0.5F, r - 1.1F), r,
                    SRETheme.withAlpha(0xFFFF3644, (1.0F - rt) * 0.65F * alpha), 20);
        }
    }
}
