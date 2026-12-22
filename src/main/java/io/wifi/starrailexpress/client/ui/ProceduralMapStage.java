package io.wifi.starrailexpress.client.ui;

import com.mojang.blaze3d.vertex.BufferBuilder;
import io.wifi.starrailexpress.api.AreasSettingUtils.MapSpecialFeatures;
import io.wifi.starrailexpress.network.MapDisplayInfo;
import net.exmo.sre.loading.CinemaUiBridge;
import net.exmo.sre.loading.CinemaUiBridge.SpriteId;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

/**
 * <b>零地图背景图 · 程序化 2D 月夜铁道星图与动态地貌气象舞台 + 5 节 Art-Deco 列车发车引擎</b>。
 *
 * <p>
 * 彻底抛弃逐图上传静态背景图，直接读取 {@link MapDisplayInfo} 中已同步的气象、地貌、重力、水域、
 * 坠机与主题色元数据，在运行时生成带有双层视差剪影、动态天气粒子、星轨铁道舆图底纹与
 * 7 大 Skija 3× 车站纹章的纯 2D 影院背景；同时内置复刻主标题屏同源工艺的 5 节高精矢量列车发车演出。
 * </p>
 */
@Environment(EnvType.CLIENT)
public final class ProceduralMapStage {

    private static final float CAR_W = 240.0F;
    private static final float CAR_H = 100.0F;
    private static final float TAIL_LAMP_X = 11.0F;
    private static final float TAIL_LAMP_Y = 55.0F;
    private static final float HEAD_LAMP_X = 228.0F;
    private static final float HEAD_LAMP_Y = 52.0F;
    private static final float CHIMNEY_X = 166.0F;
    private static final float CHIMNEY_Y = 15.0F;

    private static final SpriteId[] CAR_SPRITES = {
            SpriteId.CAR_CABOOSE,
            SpriteId.CAR_DISPATCH,
            SpriteId.CAR_DINING,
            SpriteId.CAR_SLEEPER,
            SpriteId.CAR_LOCOMOTIVE
    };

    public enum BiomeKind {
        SNOW(CinemaSculptAssets.Art.MAP_CREST_SNOW, 0xFF0A1221, 0xFF16283E, 0xFF9AD9FF, 0xFF7EC8F0),
        SAND(CinemaSculptAssets.Art.MAP_CREST_SAND, 0xFF1A110E, 0xFF342117, 0xFFF3BA6B, 0xFFE6A24C),
        OCEAN(CinemaSculptAssets.Art.MAP_CREST_OCEAN, 0xFF06161F, 0xFF0E2D3C, 0xFF66D7E5, 0xFF49B8CC),
        CRASH(CinemaSculptAssets.Art.MAP_CREST_CRASH, 0xFF160B0E, 0xFF2B1418, 0xFFE95C59, 0xFFD94A4E),
        GRAVITY(CinemaSculptAssets.Art.MAP_CREST_GRAVITY, 0xFF0D0A1E, 0xFF1E173B, 0xFFB896FF, 0xFF9F7CE8),
        EXPRESS(CinemaSculptAssets.Art.MAP_CREST_EXPRESS, 0xFF0A0D18, 0xFF171E2E, 0xFFF0C674, 0xFFD9A441),
        RANDOM(CinemaSculptAssets.Art.MAP_CREST_RANDOM, 0xFF0D0B14, 0xFF1D1827, 0xFFF5D488, 0xFFD9A441);

        public final CinemaSculptAssets.Art crest;
        public final int skyTop;
        public final int skyHorizon;
        public final int glowColor;
        public final int accentColor;

        BiomeKind(CinemaSculptAssets.Art crest, int skyTop, int skyHorizon, int glowColor, int accentColor) {
            this.crest = crest;
            this.skyTop = skyTop;
            this.skyHorizon = skyHorizon;
            this.glowColor = glowColor;
            this.accentColor = accentColor;
        }
    }

    public record StageTheme(
            BiomeKind kind,
            int skyTop,
            int skyHorizon,
            int glowColor,
            int accentColor,
            boolean heavyStorm,
            boolean rainStreaks) {
    }

    private StageTheme current = defaultTheme();
    private StageTheme target = defaultTheme();
    private float themeBlend = 1.0F;
    private float time;
    private float scrollDistance;
    private float smoothMouseX;
    private float smoothMouseY;

    public static StageTheme defaultTheme() {
        return new StageTheme(BiomeKind.EXPRESS, BiomeKind.EXPRESS.skyTop, BiomeKind.EXPRESS.skyHorizon,
                BiomeKind.EXPRESS.glowColor, BiomeKind.EXPRESS.accentColor, false, false);
    }

    /** 根据 {@link MapDisplayInfo}（允许 null 或 random）自动推导动态气象地貌主题。 */
    public static StageTheme themeFor(@Nullable String mapId, @Nullable MapDisplayInfo info) {
        if (info == null || "random".equalsIgnoreCase(mapId)) {
            return new StageTheme(BiomeKind.RANDOM, BiomeKind.RANDOM.skyTop, BiomeKind.RANDOM.skyHorizon,
                    BiomeKind.RANDOM.glowColor, BiomeKind.RANDOM.accentColor, false, false);
        }
        BiomeKind kind;
        boolean heavy = false;
        boolean featSnow = info.features() != null && info.features().contains("SNOW");
        boolean featDesert = info.features() != null && info.features().contains("DESERT");
        if (info.blizzardEnabled() || info.snowEnabled() || featSnow) {
            kind = BiomeKind.SNOW;
            heavy = info.blizzardEnabled();
        } else if (info.sandstormEnabled() || info.sandEnabled() || featDesert) {
            kind = BiomeKind.SAND;
            heavy = info.sandstormEnabled();
        } else if (info.canUnderWater() || info.enableOxygenDrowning() || info.displayCanSwim()
                || info.hasFeature(MapSpecialFeatures.UNDERWATER)) {
            kind = BiomeKind.OCEAN;
            heavy = info.enableOxygenDrowning();
        } else if (info.planeCrashEventEnabled()) {
            kind = BiomeKind.CRASH;
            heavy = true;
        } else if (info.displayGravityChanged() || info.displayGravityLow() || info.hasFeature(MapSpecialFeatures.FLY)) {
            kind = BiomeKind.GRAVITY;
            heavy = info.displayGravityLow();
        } else {
            kind = BiomeKind.EXPRESS;
        }

        int skyTop = kind.skyTop;
        int skyHorizon = kind.skyHorizon;
        int glow = kind.glowColor;
        int accent = kind.accentColor;

        // 融合地图自定义主题色（不喧宾夺主，保持午夜曜石高对比底色）
        if ((info.color() & 0x00FFFFFF) != 0) {
            int custom = 0xFF000000 | (info.color() & 0x00FFFFFF);
            accent = SRETheme.blendColors(accent, custom, 0.42F);
            glow = SRETheme.blendColors(glow, custom, 0.30F);
            skyHorizon = SRETheme.blendColors(skyHorizon, custom, 0.14F);
        }

        // 若地图有自定义时刻（如黎明/黄昏），微调地平线暖度
        if (info.displayCustomTime()) {
            long tod = Math.floorMod(info.time(), 24000L);
            if (tod >= 11500L && tod <= 13800L) { // 黄昏
                skyHorizon = SRETheme.blendColors(skyHorizon, 0xFF42231B, 0.32F);
                glow = SRETheme.blendColors(glow, 0xFFF2A466, 0.35F);
            } else if (tod >= 22500L || tod <= 2000L) { // 破晓
                skyHorizon = SRETheme.blendColors(skyHorizon, 0xFF282D42, 0.28F);
            }
        }

        boolean rain = info.displayHasWeather()
                && ("rain".equalsIgnoreCase(info.weather()) || "thunder".equalsIgnoreCase(info.weather()));
        return new StageTheme(kind, skyTop, skyHorizon, glow, accent, heavy, rain);
    }

    public void setTarget(@Nullable String mapId, @Nullable MapDisplayInfo info, boolean instant) {
        StageTheme next = themeFor(mapId, info);
        if (instant) {
            this.current = next;
            this.target = next;
            this.themeBlend = 1.0F;
            return;
        }
        if (next.kind != this.target.kind || next.accentColor != this.target.accentColor) {
            this.current = blendedTheme();
            this.target = next;
            this.themeBlend = 0.0F;
        }
    }

    public StageTheme activeTheme() {
        return blendedTheme();
    }

    /** 推进动画时钟、鼠标轻微视差与主题交叉淡化。 */
    public void update(float dt, float normalizedMouseX, float normalizedMouseY, float speedMultiplier) {
        float safeDt = Mth.clamp(dt, 0.0F, 0.05F);
        if (CinemaUiBridge.motionEnabled()) {
            time += safeDt;
            scrollDistance += safeDt * (46.0F * Math.max(0.2F, speedMultiplier));
        }
        if (themeBlend < 1.0F) {
            themeBlend = Math.min(1.0F, themeBlend + safeDt * 3.4F);
        }
        smoothMouseX = SRETheme.approach(smoothMouseX, Mth.clamp(normalizedMouseX, -1.0F, 1.0F), safeDt, 5.5F);
        smoothMouseY = SRETheme.approach(smoothMouseY, Mth.clamp(normalizedMouseY, -1.0F, 1.0F), safeDt, 5.5F);
    }

    /** 绘制零贴图动态舞台：天幕渐变 + 辐射月华/灯塔辉光 + 星轨铁道舆图底纹 + 双层地貌视差剪影 + 气象粒子 + 影院暗角。 */
    public void renderStage(GuiGraphics g, int w, int h, float horizonRatio, float alpha) {
        if (w <= 0 || h <= 0 || alpha <= 0.01F) {
            return;
        }
        StageTheme th = blendedTheme();
        float horizonY = h * Mth.clamp(horizonRatio, 0.45F, 0.88F);
        float px = smoothMouseX * 14.0F;
        float py = smoothMouseY * 8.0F;

        // 1. 深邃午夜天幕渐变
        g.fillGradient(0, 0, w, Math.round(horizonY + 12),
                SRETheme.withAlpha(th.skyTop, alpha),
                SRETheme.withAlpha(th.skyHorizon, alpha));
        g.fillGradient(0, Math.round(horizonY), w, h,
                SRETheme.withAlpha(SRETheme.blendColors(th.skyHorizon, 0xFF07080E, 0.55F), alpha),
                SRETheme.withAlpha(0xFF06070C, alpha));

        // 2. 主天体 / 信号灯塔径向冲光
        float beaconX = w * 0.68F - px * 0.65F;
        float beaconY = horizonY * 0.46F - py * 0.5F;
        CinemaUiBridge.fillRadialGlow(g, beaconX, beaconY, w * 0.34F, h * 0.38F,
                SRETheme.withAlpha(th.glowColor, 0.24F * alpha),
                SRETheme.withAlpha(th.glowColor, 0.0F), true);
        CinemaUiBridge.fillRadialGlow(g, beaconX, beaconY, 58.0F, 58.0F,
                SRETheme.withAlpha(0xFFFFF6DE, 0.20F * alpha),
                SRETheme.withAlpha(th.glowColor, 0.0F), true);

        // 地平线微雾带
        CinemaUiBridge.fillRadialGlow(g, w * 0.52F, horizonY, w * 0.65F, h * 0.16F,
                SRETheme.withAlpha(th.accentColor, 0.14F * alpha),
                SRETheme.withAlpha(th.accentColor, 0.0F), true);

        // 3. 星轨铁道舆图底纹（复古星盘弧线 + 经纬刻线）
        renderAtlasGrid(g, w, h, beaconX, beaconY, th.accentColor, alpha);

        // 4. 双层视差动态地貌剪影
        renderTerrainSilhouettes(g, w, h, horizonY, px, th, alpha);

        // 5. 实时气象与环境微粒
        renderWeatherParticles(g, w, h, th, alpha);

        // 6. 柔和影院暗角
        CinemaUiBridge.drawCinemaVignette(g, w, h, 0.72F * alpha);
    }

    /**
     * <b>5 节 Art-Deco 午夜特快发车演出</b>：高架石拱桥 + 飞驰枕木双铜轨 + 5 节 Skija 3× 雕塑车厢 +
     * 车头体光束与车尾红灯 + 暖色透窗灯光与斜向窗光束 + 旋转辐条车轮与连杆 + 烟囱蒸汽与火星 + 抵达冲光。
     *
     * @param trainOffsetX   列车车尾 X 坐标（像素；可从左侧滑入再加速向右驰出画面）
     * @param speed          当前行进速度倍数（0=待发，1=巡航，2.6=全速离站）
     * @param headlightSurge 抵达前车头暖金冲光强度 0~1
     */
    public void renderExpressDeparture(GuiGraphics g, int w, int h, int railY,
                                       float trainOffsetX, float speed, float headlightSurge, float alpha) {
        if (w <= 0 || h <= 0 || alpha <= 0.01F) {
            return;
        }
        float effectiveSpeed = Math.max(0.0F, speed);
        float carH = Mth.clamp(h * 0.215F, 56.0F, 108.0F);
        float carW = carH * (CAR_W / CAR_H);
        float gap = carW * 0.032F;

        // 1. 高架石拱桥与双黄铜铁轨
        renderViaduct(g, w, h, railY, effectiveSpeed, alpha);

        float[] xs = new float[5];
        for (int i = 0; i < 5; i++) {
            xs[i] = trainOffsetX + i * (carW + gap);
        }
        float carTopY = railY - carH * (99.0F / CAR_H);

        // 2. 车头体积探照光束与车尾绯红警示光锥
        BufferBuilder beams = CinemaUiBridge.beginQuads(g);
        drawCarTransform(g, xs[4], carTopY, carW, carH, m -> {
            float reach = 300.0F + headlightSurge * 280.0F;
            float intensity = (0.52F + headlightSurge * 0.44F) * alpha;
            putLightCone(beams, m, HEAD_LAMP_X, HEAD_LAMP_Y, HEAD_LAMP_X + reach, 60.0F,
                    6.0F, 56.0F + headlightSurge * 45.0F, 0xFFFFCB75, intensity);
            putLightCone(beams, m, HEAD_LAMP_X, HEAD_LAMP_Y, HEAD_LAMP_X + reach * 0.62F, 56.0F,
                    2.5F, 18.0F, 0xFFFFF5D4, intensity * 0.50F);
        });
        drawCarTransform(g, xs[0], carTopY, carW, carH, m -> {
            putLightCone(beams, m, TAIL_LAMP_X, TAIL_LAMP_Y, -135.0F, 60.0F,
                    4.5F, 38.0F, 0xFFFF3644, 0.38F * alpha);
        });
        CinemaUiBridge.finishBatch(beams, true);

        // 3. 旋转辐条车轮 + 机车连杆 + 车窗内部暖色灯景
        BufferBuilder under = CinemaUiBridge.beginQuads(g);
        float wheelSpin = time * (6.0F + effectiveSpeed * 14.0F);
        for (int i = 0; i < 5; i++) {
            int idx = i;
            if (xs[i] + carW < -40 || xs[i] > w + 40) {
                continue;
            }
            drawCarTransform(g, xs[i], carTopY, carW, carH, m -> {
                drawWheels(under, m, idx == 4, wheelSpin, alpha);
                drawWarmWindows(under, m, idx, alpha);
            });
        }
        CinemaUiBridge.finishBatch(under, false);

        // 4. 5 节高精 Skija 3× Art-Deco 车厢主体（镂空窗洞透出暖光）
        int hullTint = SRETheme.withAlpha(0xFFFFFFFF, alpha);
        for (int i = 0; i < 5; i++) {
            if (xs[i] + carW < -40 || xs[i] > w + 40) {
                continue;
            }
            int cx = Math.round(xs[i]);
            int cy = Math.round(carTopY);
            int cw = Math.max(1, Math.round(xs[i] + carW) - cx);
            int ch = Math.max(1, Math.round(carTopY + carH) - cy);
            if (!CinemaUiBridge.drawSprite(g, CAR_SPRITES[i], cx, cy, cw, ch, hullTint)) {
                g.fillGradient(cx, cy + Math.round(ch * 0.3F), cx + cw, cy + Math.round(ch * 0.86F),
                        SRETheme.withAlpha(0xFF1A1518, alpha), SRETheme.withAlpha(0xFF08090F, alpha));
            }
        }

        // 5. 车窗斜向琥珀暖光柱洒向桥面
        BufferBuilder shafts = CinemaUiBridge.beginQuads(g);
        for (int i = 0; i < 4; i++) {
            if (xs[i] + carW < -40 || xs[i] > w + 40) {
                continue;
            }
            int idx = i;
            drawCarTransform(g, xs[i], carTopY, carW, carH, m -> drawWindowShafts(shafts, m, idx, alpha));
        }
        CinemaUiBridge.finishBatch(shafts, true);

        // 6. 烟囱蒸汽云团 + 车头车尾光晕 + 炽金火星
        BufferBuilder halos = CinemaUiBridge.beginTriangles(g);
        drawCarTransform(g, xs[4], carTopY, carW, carH, m -> {
            CinemaUiBridge.putRadialGlow(halos, m, HEAD_LAMP_X, HEAD_LAMP_Y,
                    30.0F + headlightSurge * 42.0F, 24.0F + headlightSurge * 32.0F,
                    SRETheme.withAlpha(0xFFFFF9E4, (0.68F + 0.30F * headlightSurge) * alpha),
                    0x00FFF9E4, 24);
            // 蒸汽羽烟
            int puffCount = 16;
            for (int i = 0; i < puffCount; i++) {
                float age = (time * (0.65F + effectiveSpeed * 0.38F) + i / (float) puffCount) % 1.0F;
                float sx = CHIMNEY_X - age * (90.0F + effectiveSpeed * 55.0F + (i % 4) * 12.0F);
                float sy = CHIMNEY_Y - age * (42.0F + (i % 3) * 8.0F);
                float sr = 5.0F + age * 28.0F;
                CinemaUiBridge.putRadialGlow(halos, m, sx, sy, sr, sr * 0.56F,
                        SRETheme.withAlpha(0xFFA9B7C8, (1.0F - age) * (1.0F - age) * 0.16F * alpha),
                        0x00A9B7C8, 16);
            }
        });
        drawCarTransform(g, xs[0], carTopY, carW, carH, m -> CinemaUiBridge.putRadialGlow(halos, m,
                TAIL_LAMP_X, TAIL_LAMP_Y, 22.0F, 17.0F,
                SRETheme.withAlpha(0xFFFF3644, 0.50F * alpha), 0x00FF3644, 20));
        CinemaUiBridge.finishBatch(halos, true);

        // 烟囱与轮轨火星
        if (effectiveSpeed > 0.2F) {
            BufferBuilder sparks = CinemaUiBridge.beginQuads(g);
            drawCarTransform(g, xs[4], carTopY, carW, carH, m -> {
                for (int i = 0; i < 12; i++) {
                    float age = (time * (1.15F + i * 0.03F) + i * 0.618F) % 1.0F;
                    float sx = CHIMNEY_X - age * (54.0F + effectiveSpeed * 42.0F + (i % 5) * 14.0F);
                    float sy = CHIMNEY_Y - age * (28.0F + (i % 4) * 9.0F);
                    CinemaUiBridge.putStrokeSegment(sparks, m, sx, sy, sx + 4.0F + age * 10.0F, sy + age * 3.5F,
                            0.95F, SRETheme.withAlpha(SRETheme.GILT, (1.0F - age) * 0.85F * alpha));
                }
            });
            CinemaUiBridge.finishBatch(sparks, true);
        }

        // 抵达世界前的暖金探照灯冲光（绝不使用纯黑幕布）
        if (headlightSurge > 0.01F) {
            float sx = Mth.clamp(xs[4] + carW * 0.92F, w * 0.35F, w * 1.05F);
            float sy = carTopY + carH * 0.52F;
            CinemaUiBridge.fillRadialGlow(g, sx, sy, w * (0.55F + headlightSurge * 0.95F),
                    h * (0.48F + headlightSurge * 0.85F),
                    SRETheme.withAlpha(0xFFFFE7B0, headlightSurge * 0.72F * alpha),
                    SRETheme.withAlpha(0xFFD9A441, 0.0F), true);
        }
    }

    // ==================== 内部绘制：舆图星轨、地貌剪影、气象微粒、高架与车厢 ====================

    private void renderAtlasGrid(GuiGraphics g, int w, int h, float cx, float cy, int accent, float alpha) {
        BufferBuilder buf = CinemaUiBridge.beginQuads(g);
        Matrix4f m = g.pose().last().pose();
        int faintLine = SRETheme.withAlpha(accent, 0.09F * alpha);
        int ringLine = SRETheme.withAlpha(SRETheme.GILT, 0.11F * alpha);

        // 同心星盘圆环
        float r1 = Math.min(w, h) * 0.24F;
        float r2 = Math.min(w, h) * 0.42F;
        CinemaUiBridge.putRing(buf, m, cx, cy, r1 - 0.8F, r1, ringLine, 64);
        CinemaUiBridge.putRing(buf, m, cx, cy, r2 - 0.8F, r2, faintLine, 80);

        // 缓慢旋转的星盘象限短刻线
        float rot = time * 0.04F;
        for (int i = 0; i < 12; i++) {
            float a = rot + i * (Mth.TWO_PI / 12.0F);
            float ca = Mth.cos(a), sa = Mth.sin(a);
            float len = (i % 3 == 0) ? 14.0F : 7.0F;
            CinemaUiBridge.putStrokeSegment(buf, m, cx + ca * r1, cy + sa * r1,
                    cx + ca * (r1 + len), cy + sa * (r1 + len), 0.9F, ringLine);
        }

        // 细微水平经纬参考线
        for (int i = 1; i <= 3; i++) {
            float y = h * (i * 0.22F);
            CinemaUiBridge.putRect(buf, m, 0, y, w, y + 0.65F, SRETheme.withAlpha(accent, 0.045F * alpha));
        }
        CinemaUiBridge.finishBatch(buf, true);
    }

    private void renderTerrainSilhouettes(GuiGraphics g, int w, int h, float horizonY, float px,
                                          StageTheme th, float alpha) {
        BufferBuilder tri = CinemaUiBridge.beginTriangles(g);
        Matrix4f m = g.pose().last().pose();
        int farCol = SRETheme.withAlpha(SRETheme.blendColors(th.skyHorizon, 0xFF070910, 0.72F), 0.85F * alpha);
        int nearCol = SRETheme.withAlpha(0xFF080A11, 0.94F * alpha);

        switch (th.kind) {
            case SNOW -> {
                drawMountainLayer(tri, m, w, h, horizonY - 8.0F, 72.0F, 54.0F, px * 0.25F, farCol, 17);
                drawMountainLayer(tri, m, w, h, horizonY + 10.0F, 48.0F, 40.0F, px * 0.55F, nearCol, 31);
            }
            case SAND -> {
                drawRollingWaveLayer(tri, m, w, h, horizonY - 4.0F, 22.0F, 0.0085F, px * 0.30F, farCol);
                drawRollingWaveLayer(tri, m, w, h, horizonY + 14.0F, 15.0F, 0.0135F, px * 0.62F + 2.1F, nearCol);
            }
            case OCEAN -> {
                drawRollingWaveLayer(tri, m, w, h, horizonY - 6.0F, 14.0F, 0.015F, time * 1.1F + px * 0.2F, farCol);
                drawRollingWaveLayer(tri, m, w, h, horizonY + 12.0F, 10.0F, 0.022F, -time * 1.6F + px * 0.5F, nearCol);
            }
            case CRASH -> {
                drawMountainLayer(tri, m, w, h, horizonY - 4.0F, 56.0F, 46.0F, px * 0.28F, farCol, 43);
                drawMountainLayer(tri, m, w, h, horizonY + 12.0F, 34.0F, 32.0F, px * 0.58F, nearCol, 13);
            }
            case GRAVITY -> {
                // 星体地平弧
                drawPlanetArc(tri, m, w, h, horizonY + 26.0F, nearCol);
            }
            default -> {
                // 经典午夜松林山脊
                drawRollingWaveLayer(tri, m, w, h, horizonY - 12.0F, 24.0F, 0.007F, px * 0.22F, farCol);
                drawPineRidges(tri, m, w, horizonY + 12.0F, px * 0.55F, nearCol);
            }
        }
        CinemaUiBridge.finishBatch(tri, false);

        // 水下地图独有：从海面垂下的柔和体积丁达尔水光束
        if (th.kind == BiomeKind.OCEAN) {
            BufferBuilder rays = CinemaUiBridge.beginQuads(g);
            for (int i = 0; i < 5; i++) {
                float rx = w * (0.14F + i * 0.19F) + Mth.sin(time * 0.55F + i * 1.7F) * 26.0F;
                float topW = 24.0F + (i % 2) * 14.0F;
                float botW = topW * 2.5F;
                int cTop = SRETheme.withAlpha(th.glowColor, 0.11F * alpha);
                int cBot = SRETheme.withAlpha(th.glowColor, 0.0F);
                CinemaUiBridge.putQuad(rays, m,
                        rx - topW * 0.5F, 0, cTop,
                        rx + topW * 0.5F, 0, cTop,
                        rx + botW * 0.5F + 38.0F, horizonY + 40.0F, cBot,
                        rx - botW * 0.5F + 38.0F, horizonY + 40.0F, cBot);
            }
            CinemaUiBridge.finishBatch(rays, true);
        }
    }

    private void drawMountainLayer(BufferBuilder tri, Matrix4f m, int w, int h, float baseY,
                                   float maxPeak, float step, float offsetX, int col, int seedMul) {
        for (float x = -step * 2; x < w + step * 2; x += step) {
            int idx = Math.round(x / step);
            float hRand = (Math.floorMod(idx * seedMul + 7, 19) / 19.0F);
            float peakY = baseY - maxPeak * (0.35F + 0.65F * hRand);
            float cx = x - (offsetX % step);
            CinemaUiBridge.putTriangle(tri, m, cx, peakY, col, cx - step * 0.85F, h, col, cx + step * 0.85F, h, col);
        }
    }

    private void drawRollingWaveLayer(BufferBuilder tri, Matrix4f m, int w, int h, float baseY,
                                      float amp, float freq, float phase, int col) {
        int segs = 32;
        float dx = (float) w / segs;
        for (int i = 0; i < segs; i++) {
            float x0 = i * dx;
            float x1 = (i + 1) * dx;
            float y0 = baseY + Mth.sin(x0 * freq + phase) * amp + Mth.cos(x0 * freq * 0.45F - phase * 0.6F) * (amp * 0.45F);
            float y1 = baseY + Mth.sin(x1 * freq + phase) * amp + Mth.cos(x1 * freq * 0.45F - phase * 0.6F) * (amp * 0.45F);
            CinemaUiBridge.putTriangle(tri, m, x0, y0, col, x0, h, col, x1, h, col);
            CinemaUiBridge.putTriangle(tri, m, x0, y0, col, x1, h, col, x1, y1, col);
        }
    }

    private void drawPlanetArc(BufferBuilder tri, Matrix4f m, int w, int h, float horizonY, int col) {
        int segs = 36;
        float dx = (float) w / segs;
        for (int i = 0; i < segs; i++) {
            float u0 = (i / (float) segs) * 2.0F - 1.0F;
            float u1 = ((i + 1) / (float) segs) * 2.0F - 1.0F;
            float y0 = horizonY - (1.0F - u0 * u0) * 32.0F;
            float y1 = horizonY - (1.0F - u1 * u1) * 32.0F;
            CinemaUiBridge.putTriangle(tri, m, i * dx, y0, col, i * dx, h, col, (i + 1) * dx, h, col);
            CinemaUiBridge.putTriangle(tri, m, i * dx, y0, col, (i + 1) * dx, h, col, (i + 1) * dx, y1, col);
        }
    }

    private void drawPineRidges(BufferBuilder tri, Matrix4f m, int w, float baseY, float offsetX, int col) {
        float step = 14.0F;
        float shift = (scrollDistance * 0.22F + offsetX) % (step * 23);
        for (int i = -24; i < w / step + 26; i++) {
            float x = i * step - shift;
            if (x < -30 || x > w + 30) continue;
            int seed = Math.floorMod(i * 19, 23);
            float size = 16.0F + seed * 1.15F;
            for (int b = 0; b < 3; b++) {
                float y = baseY - size * (1.0F - b * 0.24F);
                float half = size * (0.14F + b * 0.08F);
                CinemaUiBridge.putTriangle(tri, m, x, y, col, x - half, y + size * 0.56F, col, x + half, y + size * 0.56F, col);
            }
        }
    }

    private void renderWeatherParticles(GuiGraphics g, int w, int h, StageTheme th, float alpha) {
        BufferBuilder buf = CinemaUiBridge.beginQuads(g);
        Matrix4f m = g.pose().last().pose();
        int count = th.heavyStorm ? 54 : 34;

        for (int i = 0; i < count; i++) {
            float seed = i * 0.6180339F;
            float phase = (seed * 13.7F) % 1.0F;
            float speed = 0.14F + (i % 7) * 0.038F;
            float pAlpha = (0.20F + (i % 5) * 0.10F) * alpha;

            switch (th.kind) {
                case SNOW -> {
                    float t = (time * (th.heavyStorm ? 0.42F : 0.22F) * (0.7F + speed) + phase) % 1.0F;
                    float x = (w + 80) - ((t * (th.heavyStorm ? 1.55F : 0.65F) + seed * 3.1F) % 1.25F) * (w + 80);
                    float y = t * (h + 20) - 10;
                    float r = 1.2F + (i % 3) * 0.75F;
                    CinemaUiBridge.putDiamond(buf, m, x, y, r, SRETheme.withAlpha(0xFFE8F5FF, pAlpha));
                }
                case SAND -> {
                    float t = (time * (th.heavyStorm ? 0.85F : 0.45F) + phase) % 1.0F;
                    float x = w - t * (w + 160) + 80;
                    float y = ((seed * 19.3F + Mth.sin(time + i) * 0.02F) % 1.0F) * h;
                    float len = th.heavyStorm ? 26.0F : 14.0F;
                    CinemaUiBridge.putStrokeSegment(buf, m, x, y, x + len, y + 2.5F, 1.05F,
                            SRETheme.withAlpha(0xFFF3C37A, pAlpha * 0.85F));
                }
                case OCEAN -> {
                    float t = (time * speed + phase) % 1.0F;
                    float x = ((seed * 17.1F) % 1.0F) * w + Mth.sin(time * 1.8F + i) * 9.0F;
                    float y = h - t * (h + 30) + 15;
                    float r = 1.6F + (i % 3) * 0.95F;
                    CinemaUiBridge.putRing(buf, m, x, y, r - 0.8F, r, SRETheme.withAlpha(0xFF9BEBF5, pAlpha), 12);
                }
                case CRASH -> {
                    float t = (time * (0.35F + speed) + phase) % 1.0F;
                    float x = ((seed * 21.7F) % 1.0F) * w + Mth.sin(time * 2.2F + i) * 18.0F;
                    float y = h - t * (h + 24) + 12;
                    CinemaUiBridge.putStrokeSegment(buf, m, x, y, x + 5.0F, y - 4.0F, 1.1F,
                            SRETheme.withAlpha(i % 2 == 0 ? 0xFFFF6D5A : SRETheme.GILT, pAlpha));
                }
                case GRAVITY -> {
                    float t = (time * (0.10F + speed * 0.35F) + phase) % 1.0F;
                    float x = ((seed * 23.3F) % 1.0F) * w;
                    float y = h - t * h;
                    float r = 1.3F + (i % 3) * 0.7F;
                    CinemaUiBridge.putDiamond(buf, m, x, y, r,
                            SRETheme.withAlpha(i % 2 == 0 ? 0xFFD4BEFF : 0xFFF5D89B, pAlpha));
                }
                default -> {
                    float t = (time * (0.14F + speed * 0.55F) + phase) % 1.0F;
                    float x = ((seed * 15.9F + t * 0.16F) % 1.0F) * w;
                    float y = t * h;
                    float r = 1.1F + (i % 3) * 0.65F;
                    CinemaUiBridge.putDiamond(buf, m, x, y, r,
                            SRETheme.withAlpha(i % 3 == 0 ? SRETheme.GILT : 0xFFE6ECF8, pAlpha * 0.85F));
                }
            }
        }

        if (th.rainStreaks) {
            for (int i = 0; i < 28; i++) {
                float t = (time * 1.45F + i * 0.37F) % 1.0F;
                float x = ((i * 0.293F) % 1.0F) * w;
                float y = t * (h + 40) - 20;
                CinemaUiBridge.putStrokeSegment(buf, m, x, y, x - 4.0F, y + 16.0F, 0.85F,
                        SRETheme.withAlpha(0xFF9AC5E8, 0.20F * alpha));
            }
        }
        CinemaUiBridge.finishBatch(buf, true);
    }

    private void renderViaduct(GuiGraphics g, int w, int h, int railY, float speed, float alpha) {
        BufferBuilder stone = CinemaUiBridge.beginQuads(g);
        Matrix4f m = g.pose().last().pose();
        float stride = Math.max(58.0F, h * 0.36F);
        float offset = (scrollDistance * (0.6F + speed * 1.6F)) % stride;

        CinemaUiBridge.putVGradient(stone, m, 0, railY, w, h,
                SRETheme.withAlpha(0xFF10131D, alpha), SRETheme.withAlpha(0xFF05060B, alpha));
        for (float cx = -offset; cx - stride * 0.5F < w; cx += stride) {
            float rx = stride * 0.38F;
            float ry = Math.min(h - railY, h * 0.14F);
            float spring = railY + Math.min(h - railY, h * 0.17F);
            for (int i = 0; i < 18; i++) {
                float a = i * Mth.PI / 18.0F;
                float b = (i + 1) * Mth.PI / 18.0F;
                float x0 = cx - Mth.cos(a) * rx, x1 = cx - Mth.cos(b) * rx;
                float y0 = spring - Mth.sin(a) * ry, y1 = spring - Mth.sin(b) * ry;
                CinemaUiBridge.putQuad(stone, m, x0, y0, SRETheme.withAlpha(0xFF04060B, alpha),
                        x0, h, SRETheme.withAlpha(0xFF080B13, alpha),
                        x1, h, SRETheme.withAlpha(0xFF080B13, alpha),
                        x1, y1, SRETheme.withAlpha(0xFF04060B, alpha));
                CinemaUiBridge.putStrokeSegment(stone, m, x0, y0 - 0.6F, x1, y1 - 0.6F, 0.75F,
                        SRETheme.withAlpha(0xFF5A452E, 0.52F * alpha));
            }
        }
        // 轨枕与双黄铜铁轨
        float tieStep = 11.0F;
        float tieOff = (scrollDistance * (0.8F + speed * 2.2F)) % tieStep;
        for (float x = -tieOff; x < w; x += tieStep) {
            CinemaUiBridge.putRect(stone, m, x, railY + 0.5F, x + 1.6F, railY + 3.6F,
                    SRETheme.withAlpha(0xFF8C6B37, 0.55F * alpha));
        }
        CinemaUiBridge.putHGradient(stone, m, 0, railY - 0.6F, w, railY + 0.6F,
                SRETheme.withAlpha(0xFF7A5C2E, alpha), SRETheme.withAlpha(SRETheme.GILT, alpha));
        CinemaUiBridge.putRect(stone, m, 0, railY + 1.8F, w, railY + 2.5F,
                SRETheme.withAlpha(0xFF8A6732, 0.62F * alpha));
        CinemaUiBridge.finishBatch(stone, false);
    }

    private static void drawCarTransform(GuiGraphics g, float x, float y, float w, float h,
                                         java.util.function.Consumer<Matrix4f> draw) {
        var pose = g.pose();
        pose.pushPose();
        try {
            pose.translate(x, y, 0.0F);
            pose.scale(w / CAR_W, h / CAR_H, 1.0F);
            draw.accept(pose.last().pose());
        } finally {
            pose.popPose();
        }
    }

    private static void drawWheels(BufferBuilder buf, Matrix4f m, boolean locomotive, float spin, float alpha) {
        if (locomotive) {
            drawWheel(buf, m, 38.0F, 7.0F, 8, spin, alpha);
            drawWheel(buf, m, 92.0F, 11.2F, 10, spin, alpha);
            drawWheel(buf, m, 122.0F, 11.2F, 10, spin, alpha);
            drawWheel(buf, m, 152.0F, 11.2F, 10, spin, alpha);
            drawWheel(buf, m, 186.0F, 6.2F, 6, spin, alpha);
            drawWheel(buf, m, 206.0F, 6.2F, 6, spin, alpha);
            float crankX = Mth.cos(spin) * 4.2F;
            float crankY = Mth.sin(spin) * 4.2F;
            float cy = 99.0F - 11.2F + crankY;
            CinemaUiBridge.putStrokeSegment(buf, m, 92.0F + crankX, cy, 152.0F + crankX, cy, 1.9F,
                    SRETheme.withAlpha(0xFF9C723C, alpha));
            CinemaUiBridge.putStrokeSegment(buf, m, 122.0F + crankX, cy, 174.0F, 82.0F, 1.5F,
                    SRETheme.withAlpha(SRETheme.GILT, alpha));
        } else {
            drawWheel(buf, m, 42.0F, 6.8F, 6, spin, alpha);
            drawWheel(buf, m, 64.0F, 6.8F, 6, spin, alpha);
            drawWheel(buf, m, 182.0F, 6.8F, 6, spin, alpha);
            drawWheel(buf, m, 204.0F, 6.8F, 6, spin, alpha);
        }
    }

    private static void drawWheel(BufferBuilder buf, Matrix4f m, float x, float radius, int spokes,
                                  float spin, float alpha) {
        float y = 99.0F - radius;
        CinemaUiBridge.putRing(buf, m, x, y, 0.0F, radius, SRETheme.withAlpha(0xFF090A0F, alpha), 20);
        CinemaUiBridge.putRing(buf, m, x, y, radius - 1.3F, radius, SRETheme.withAlpha(0xFFBA8C46, 0.85F * alpha), 20);
        for (int j = 0; j < spokes; j++) {
            float a = spin + j * (Mth.TWO_PI / spokes);
            CinemaUiBridge.putStrokeSegment(buf, m, x, y,
                    x + Mth.cos(a) * (radius - 1.4F), y + Mth.sin(a) * (radius - 1.4F),
                    0.75F, SRETheme.withAlpha(0xFF8C6B3F, alpha));
        }
        CinemaUiBridge.putDiamond(buf, m, x, y, radius * 0.22F, SRETheme.withAlpha(SRETheme.GILT, alpha));
    }

    private static void drawWarmWindows(BufferBuilder buf, Matrix4f m, int index, float alpha) {
        int upper = SRETheme.withAlpha(0xFFFFD885, alpha);
        int lower = SRETheme.withAlpha(0xFFE38E36, alpha);
        switch (index) {
            case 0 -> {
                CinemaUiBridge.putVGradient(buf, m, 59, 41, 103, 67, upper, lower);
                CinemaUiBridge.putVGradient(buf, m, 113, 41, 157, 67, upper, lower);
                CinemaUiBridge.putVGradient(buf, m, 167, 41, 211, 67, upper, lower);
            }
            case 1 -> {
                CinemaUiBridge.putVGradient(buf, m, 23, 41, 73, 67, upper, lower);
                CinemaUiBridge.putVGradient(buf, m, 85, 41, 135, 67, upper, lower);
                CinemaUiBridge.putVGradient(buf, m, 149, 41, 177, 67, upper, lower);
            }
            case 2 -> {
                CinemaUiBridge.putVGradient(buf, m, 20, 39, 80, 67, upper, lower);
                CinemaUiBridge.putVGradient(buf, m, 90, 39, 150, 67, upper, lower);
                CinemaUiBridge.putVGradient(buf, m, 160, 39, 220, 67, upper, lower);
            }
            case 3 -> {
                for (int i = 0; i < 4; i++) {
                    float wx = 20 + i * 51;
                    CinemaUiBridge.putVGradient(buf, m, wx, 39, wx + 41, 68, upper, lower);
                }
            }
            case 4 -> CinemaUiBridge.putVGradient(buf, m, 21, 38, 55, 63, upper, lower);
            default -> { }
        }
    }

    private static void drawWindowShafts(BufferBuilder buf, Matrix4f m, int index, float alpha) {
        int c0 = SRETheme.withAlpha(0xFFFFC976, 0.14F * alpha);
        int c1 = 0x00FFC976;
        float start = index == 0 ? 60 : (index == 1 ? 24 : 21);
        float pitch = index == 0 ? 54 : (index == 1 ? 62 : (index == 2 ? 70 : 51));
        float width = index == 0 ? 42 : (index == 1 ? 48 : (index == 2 ? 58 : 39));
        int count = index == 1 ? 2 : (index == 3 ? 4 : 3);
        for (int i = 0; i < count; i++) {
            float x = start + i * pitch;
            CinemaUiBridge.putQuad(buf, m,
                    x + 3, 66, c0, x + width - 3, 66, c0,
                    x - 28, 118, c1, x - 68, 114, c1);
        }
    }

    private static void putLightCone(BufferBuilder buf, Matrix4f m, float x, float y, float endX, float endY,
                                     float nearW, float farW, int rgb, float intensity) {
        float px = x, py = y, spread = nearW;
        int edge = rgb & 0x00FFFFFF;
        int core = SRETheme.withAlpha(rgb, intensity);
        for (int i = 1; i <= 10; i++) {
            float t = i / 10.0F;
            float nx = Mth.lerp(t, x, endX);
            float ny = Mth.lerp(t, y, endY);
            float nextSpread = Mth.lerp(t, nearW, farW);
            int nextCore = SRETheme.withAlpha(rgb, intensity * (1.0F - t) * (1.0F - t));
            CinemaUiBridge.putQuad(buf, m, px, py - spread, edge, px, py, core,
                    nx, ny, nextCore, nx, ny - nextSpread, edge);
            CinemaUiBridge.putQuad(buf, m, px, py, core, px, py + spread, edge,
                    nx, ny + nextSpread, edge, nx, ny, nextCore);
            px = nx;
            py = ny;
            spread = nextSpread;
            core = nextCore;
        }
    }

    private StageTheme blendedTheme() {
        if (themeBlend >= 0.999F) {
            return target;
        }
        float k = SRETheme.easeOutCubic(themeBlend);
        return new StageTheme(
                k >= 0.45F ? target.kind : current.kind,
                SRETheme.blendColors(current.skyTop, target.skyTop, k),
                SRETheme.blendColors(current.skyHorizon, target.skyHorizon, k),
                SRETheme.blendColors(current.glowColor, target.glowColor, k),
                SRETheme.blendColors(current.accentColor, target.accentColor, k),
                k >= 0.5F ? target.heavyStorm : current.heavyStorm,
                k >= 0.5F ? target.rainStreaks : current.rainStreaks);
    }
}
