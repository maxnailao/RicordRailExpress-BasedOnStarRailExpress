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

    /** 根据 {@link MapDisplayInfo}（允许 null 或 random）精准推导动态舞台主题（彻底修复默认 canUnderWater=true 误判全变水图与占位绿染天）。 */
    public static StageTheme themeFor(@Nullable String mapId, @Nullable MapDisplayInfo info) {
        if (info == null || "random".equalsIgnoreCase(mapId)) {
            return new StageTheme(BiomeKind.RANDOM, BiomeKind.RANDOM.skyTop, BiomeKind.RANDOM.skyHorizon,
                    BiomeKind.RANDOM.glowColor, BiomeKind.RANDOM.accentColor, false, false);
        }
        String hint = ((mapId == null ? "" : mapId) + " "
                + (info.displayName() == null ? "" : info.displayName())).toLowerCase(java.util.Locale.ROOT);
        BiomeKind kind;
        boolean heavy = false;
        boolean featSnow = info.features() != null && info.features().contains("SNOW");
        boolean featDesert = info.features() != null && info.features().contains("DESERT");
        boolean featUnderwater = info.hasFeature(MapSpecialFeatures.UNDERWATER) || info.enableOxygenDrowning();
        boolean nameSnow = hint.contains("snow") || hint.contains("winter") || hint.contains("research")
                || hint.contains("雪") || hint.contains("冬宫") || hint.contains("科考");
        boolean nameDesert = hint.contains("shamo") || hint.contains("desert") || hint.contains("pyramid")
                || hint.contains("polus") || hint.contains("沙") || hint.contains("金字塔");
        boolean nameOcean = (hint.contains("ship") && !hint.contains("airship"))
                || hint.contains("haixiao") || hint.contains("water")
                || hint.contains("xiashuidao") || hint.contains("sea") || hint.contains("ocean")
                || hint.contains("游轮") || hint.contains("海啸") || hint.contains("池核")
                || hint.contains("下水道") || hint.contains("海边");
        boolean nameCrash = hint.contains("tuogui") || hint.contains("crash") || hint.contains("脱轨") || hint.contains("坠机");
        boolean nameSkyOrSpace = hint.contains("sky") || hint.contains("airship") || hint.contains("feiting")
                || hint.contains("skeld") || hint.contains("valley") || hint.contains("bbt")
                || hint.contains("天空") || hint.contains("飞艇") || hint.contains("骷髅") || hint.contains("巴别塔") || hint.contains("碑谷");
        boolean nameGothic = hint.contains("witch") || hint.contains("prison") || hint.contains("jianyu")
                || hint.contains("scarlet") || hint.contains("guzhai") || hint.contains("ghost")
                || hint.contains("魔女") || hint.contains("监牢") || hint.contains("监狱")
                || hint.contains("红魔") || hint.contains("古宅") || hint.contains("阿兹特克");

        if (info.blizzardEnabled() || info.snowEnabled() || featSnow || nameSnow) {
            kind = BiomeKind.SNOW;
            heavy = info.blizzardEnabled();
        } else if (info.sandstormEnabled() || info.sandEnabled() || featDesert || nameDesert) {
            kind = BiomeKind.SAND;
            heavy = info.sandstormEnabled();
        } else if (info.planeCrashEventEnabled() || nameCrash) {
            kind = BiomeKind.CRASH;
            heavy = true;
        } else if (info.displayGravityChanged() || info.displayGravityLow()
                || info.hasFeature(MapSpecialFeatures.FLY) || nameSkyOrSpace) {
            kind = BiomeKind.GRAVITY;
            heavy = info.displayGravityLow();
        } else if (featUnderwater || nameOcean) {
            // 仅真正声明水下特性/溺水或明确水域主题的地图才进入水域预设，彻底消除 AreasSettings.canUnderWater 默认 true 的全局误判！
            kind = BiomeKind.OCEAN;
            heavy = info.enableOxygenDrowning();
        } else {
            kind = BiomeKind.EXPRESS;
        }

        int skyTop = kind.skyTop;
        int skyHorizon = kind.skyHorizon;
        int glow = kind.glowColor;
        int accent = kind.accentColor;

        // 哥特古宅/监牢类地图赋予克制的暗绯紫月夜氛围
        if (kind == BiomeKind.EXPRESS && nameGothic) {
            skyTop = 0xFF120A16;
            skyHorizon = 0xFF281322;
            glow = 0xFFE86A7A;
            accent = 0xFFD04F62;
        }

        // 仅融合非占位符自定义色（屏蔽 JSON 默认占位纯绿 0x00FF00 / 纯白 / 荧光绿，保护月夜高级感）
        int rgb = info.color() & 0x00FFFFFF;
        if (rgb != 0 && !isPlaceholderMapColor(rgb)) {
            int custom = 0xFF000000 | rgb;
            accent = SRETheme.blendColors(accent, custom, 0.30F);
            glow = SRETheme.blendColors(glow, custom, 0.22F);
            skyHorizon = SRETheme.blendColors(skyHorizon, custom, 0.10F);
        }

        // 若地图有自定义时刻（如黎明/黄昏），微调地平线暖度
        if (info.displayCustomTime()) {
            long tod = Math.floorMod(info.time(), 24000L);
            if (tod >= 11500L && tod <= 13800L) {
                skyHorizon = SRETheme.blendColors(skyHorizon, 0xFF42231B, 0.32F);
                glow = SRETheme.blendColors(glow, 0xFFF2A466, 0.35F);
            } else if (tod >= 22500L || tod <= 2000L) {
                skyHorizon = SRETheme.blendColors(skyHorizon, 0xFF282D42, 0.28F);
            }
        }

        boolean rain = info.displayHasWeather()
                && ("rain".equalsIgnoreCase(info.weather()) || "thunder".equalsIgnoreCase(info.weather()));
        return new StageTheme(kind, skyTop, skyHorizon, glow, accent, heavy, rain);
    }

    /** 过滤地图 JSON 常见的默认占位色（纯绿 0x00FF00、纯白 0xFFFFFF、荧光绿），避免污染午夜色调。 */
    private static boolean isPlaceholderMapColor(int rgb) {
        if (rgb == 0x00FF00 || rgb == 0xFFFFFF || rgb == 0x555555 || rgb == 0x222222) {
            return true;
        }
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        return g >= 220 && r <= 70 && b <= 145;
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

        // 2. 主天体 / 信号灯塔径向冲光 + 7 大奇观专属天穹异象（极光/弯月/行星环/探照灯与闪电/远景微缩夜车）
        float beaconX = w * 0.68F - px * 0.65F;
        float beaconY = horizonY * 0.42F - py * 0.5F;
        CinemaUiBridge.fillRadialGlow(g, beaconX, beaconY, w * 0.36F, h * 0.40F,
                SRETheme.withAlpha(th.glowColor, 0.24F * alpha),
                SRETheme.withAlpha(th.glowColor, 0.0F), true);
        CinemaUiBridge.fillRadialGlow(g, beaconX, beaconY, 58.0F, 58.0F,
                SRETheme.withAlpha(0xFFFFF6DE, 0.22F * alpha),
                SRETheme.withAlpha(th.glowColor, 0.0F), true);

        renderBiomeSkySpectacle(g, w, h, horizonY, beaconX, beaconY, px, th, alpha);

        // 地平线微雾带
        CinemaUiBridge.fillRadialGlow(g, w * 0.52F, horizonY, w * 0.65F, h * 0.16F,
                SRETheme.withAlpha(th.accentColor, 0.14F * alpha),
                SRETheme.withAlpha(th.accentColor, 0.0F), true);

        // 3. 星轨铁道舆图底纹（复古星盘弧线 + 经纬刻线）
        renderAtlasGrid(g, w, h, beaconX, beaconY, th.accentColor, alpha);

        // 4. 双层视差动态地貌剪影（含深海水光/水母、经典图远景高架夜车、星渊浮桥）
        renderTerrainSilhouettes(g, w, h, horizonY, px, th, alpha);

        // 5. 实时气象与环境微粒
        renderWeatherParticles(g, w, h, th, alpha);

        // 6. 观星车厢玻璃物理附着（暴风雪霜花 / 深海潜水舷窗焦散 / 沙暴热浪 / 坠机警示余光）
        renderGlassClimateOverlay(g, w, h, th, alpha);

        // 7. 柔和影院暗角
        CinemaUiBridge.drawCinemaVignette(g, w, h, 0.72F * alpha);
    }

    /** 返回当前地貌气象对应的风速强度（供车厢内专属职业挂旗实时联动摆动）。 */
    public float windIntensity() {
        StageTheme th = blendedTheme();
        return switch (th.kind) {
            case SNOW -> th.heavyStorm ? 1.25F : 0.72F;
            case SAND -> th.heavyStorm ? 1.35F : 0.85F;
            case OCEAN -> 0.48F;
            case CRASH -> 1.05F;
            case GRAVITY -> 0.32F;
            case RANDOM -> 0.60F;
            default -> 0.42F;
        };
    }

    /**
     * <b>全景午夜观星车厢极边缘锻造黄铜拱肋</b>（只勾勒屏幕最外沿，零遮挡内容，营造强烈 2D 建筑景深）。
     */
    public void renderObservationFrame(GuiGraphics g, int w, int h, float alpha) {
        if (w < 320 || h < 200 || alpha <= 0.02F) {
            return;
        }
        StageTheme th = blendedTheme();
        int brass = SRETheme.withAlpha(SRETheme.blendColors(SRETheme.GOLD, th.accentColor, 0.25F), 0.36F * alpha);
        int darkRib = SRETheme.withAlpha(0xFF0A0910, 0.76F * alpha);

        BufferBuilder buf = CinemaUiBridge.beginQuads(g);
        Matrix4f m = g.pose().last().pose();
        float cornerW = Mth.clamp(w * 0.075F, 26.0F, 72.0F);
        float cornerH = Mth.clamp(h * 0.11F, 26.0F, 64.0F);
        // 左右上角弧形车厢穹肋斜切阴影 + 黄铜细肋线
        CinemaUiBridge.putQuad(buf, m, 0, 0, darkRib, cornerW, 0, darkRib, 0, cornerH, darkRib, 0, cornerH, darkRib);
        CinemaUiBridge.putQuad(buf, m, w - cornerW, 0, darkRib, w, 0, darkRib, w, cornerH, darkRib, w, cornerH, darkRib);
        CinemaUiBridge.putStrokeSegment(buf, m, 0, cornerH, cornerW, 0, 1.3F, brass);
        CinemaUiBridge.putStrokeSegment(buf, m, w - cornerW, 0, w, cornerH, 1.3F, brass);
        // 极细外沿框线
        CinemaUiBridge.putRect(buf, m, 0, 0, w, 1.5F, brass);
        CinemaUiBridge.putRect(buf, m, 0, h - 1.5F, w, h, SRETheme.withAlpha(SRETheme.BRONZE, 0.45F * alpha));
        CinemaUiBridge.finishBatch(buf, false);
    }

    /**
     * <b>第三幕发车蒸汽气浪横涌</b>（{@code progress} 0→1 时白金蒸汽从底浪涌掀开再散去，彻底告别黑屏切场）。
     */
    public void renderVolumetricSteamSweep(GuiGraphics g, int w, int h, float progress, float alpha) {
        if (progress <= 0.01F || progress >= 0.99F || alpha <= 0.01F) {
            return;
        }
        float envelope = Mth.sin(progress * Mth.PI);
        float fade = envelope * envelope * alpha;
        BufferBuilder tri = CinemaUiBridge.beginTriangles(g);
        Matrix4f m = g.pose().last().pose();
        int puffs = 18;
        for (int i = 0; i < puffs; i++) {
            float u = i / (float) (puffs - 1);
            float sweepX = u * (w + 180.0F) - 90.0F + (progress - 0.5F) * 140.0F * ((i % 2 == 0) ? 1.0F : -0.7F);
            float baseY = h * (0.88F - progress * 0.28F) + Mth.sin(i * 1.9F + progress * 4.0F) * 28.0F;
            float rx = 74.0F + (i % 4) * 34.0F + progress * 48.0F;
            float ry = rx * 0.56F;
            int core = SRETheme.withAlpha((i % 3 == 0) ? 0xFFFFEED0 : 0xFFDCE6F2, 0.24F * fade);
            CinemaUiBridge.putRadialGlow(tri, m, sweepX, baseY, rx, ry, core, core & 0x00FFFFFF, 18);
        }
        CinemaUiBridge.finishBatch(tri, true);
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

    /**
     * <b>第三幕慢图融合：发光里程进度高架桥 + 终点站黄铜拱门</b>。
     *
     * <p>在高架桥正上方叠加一条从左到右真实推进的鎏金进度铁轨（0%→100%）、4 座里程信号灯塔与右侧终点站发光拱门，
     * 让大地图加载进度自然化为午夜特快驶向终点站的视觉旅程，永不违和。</p>
     */
    public void renderProgressRailOverlay(GuiGraphics g, int w, int h, int railY,
                                          float progress01, int activeStage, float alpha) {
        if (w <= 0 || h <= 0 || alpha <= 0.02F) {
            return;
        }
        float p = Mth.clamp(progress01, 0.0F, 1.0F);
        int left = Math.max(28, Math.round(w * 0.07F));
        int right = Math.min(w - 28, Math.round(w * 0.93F));
        int span = Math.max(80, right - left);
        int barY = railY + 12;
        float litEnd = left + span * p;

        // 1. 终点站右侧黄铜发光拱门（随进度逼近 100% 越来越耀眼！）
        float archH = Mth.clamp(h * 0.25F, 54.0F, 108.0F);
        float archX = right - 4.0F;
        float archTop = railY - archH;
        float portalGlow = 0.20F + p * 0.55F;
        CinemaUiBridge.fillRadialGlow(g, archX, railY - archH * 0.45F, 52.0F + p * 44.0F, archH * 0.75F,
                SRETheme.withAlpha(0xFFFFE4A8, portalGlow * alpha), 0x00FFE4A8, true);

        BufferBuilder buf = CinemaUiBridge.beginQuads(g);
        Matrix4f m = g.pose().last().pose();
        // 拱门柱与顶部冠饰
        CinemaUiBridge.putStrokeSegment(buf, m, archX, archTop, archX, railY + 4.0F, 3.0F,
                SRETheme.withAlpha(SRETheme.GILT, (0.55F + 0.45F * p) * alpha));
        CinemaUiBridge.putStrokeSegment(buf, m, archX - 16.0F, archTop + 12.0F, archX, archTop, 2.0F,
                SRETheme.withAlpha(SRETheme.GOLD, (0.50F + 0.45F * p) * alpha));
        CinemaUiBridge.putDiamond(buf, m, archX, archTop - 2.0F, 4.5F,
                SRETheme.withAlpha(p > 0.92F ? SRETheme.IVORY : SRETheme.GILT, alpha));

        // 2. 桥面下方实感黄铜里程进度轨（底槽 + 实时鎏金光轨 + 脉冲领航菱形）
        CinemaUiBridge.putRect(buf, m, left, barY, right, barY + 3.0F, SRETheme.withAlpha(0xFF1D1714, 0.92F * alpha));
        CinemaUiBridge.putRect(buf, m, left, barY - 1.0F, right, barY, SRETheme.withAlpha(SRETheme.BRONZE, 0.55F * alpha));
        if (litEnd > left + 1.0F) {
            CinemaUiBridge.putHGradient(buf, m, left, barY, litEnd, barY + 3.0F,
                    SRETheme.withAlpha(SRETheme.GOLD, alpha), SRETheme.withAlpha(SRETheme.IVORY, alpha));
        }
        // 4 座里程信号灯塔（0% / 10% / 74% / 94% / 100%）
        float[] marks = {0.0F, 0.12F, 0.74F, 1.0F};
        for (int i = 0; i < marks.length; i++) {
            float mx = left + span * marks[i];
            boolean reached = p >= marks[i] - 0.01F || activeStage > i;
            CinemaUiBridge.putDiamond(buf, m, mx, barY + 1.5F, reached ? 4.2F : 3.0F,
                    SRETheme.withAlpha(reached ? SRETheme.GILT : SRETheme.BRONZE, alpha));
        }
        // 当前进度脉冲领航点
        CinemaUiBridge.putDiamond(buf, m, litEnd, barY + 1.5F, 5.2F, SRETheme.withAlpha(SRETheme.IVORY, alpha));
        CinemaUiBridge.finishBatch(buf, false);

        CinemaUiBridge.fillRadialGlow(g, litEnd, barY + 1.5F, 22.0F, 10.0F,
                SRETheme.withAlpha(SRETheme.GILT, 0.65F * alpha), 0x00F3CF83, true);
    }

    // ==================== 内部绘制：7 大天穹奇观、玻璃气象附着、舆图星轨与地貌 ====================

    private void renderBiomeSkySpectacle(GuiGraphics g, int w, int h, float horizonY, float beaconX, float beaconY,
                                         float px, StageTheme th, float alpha) {
        Matrix4f m = g.pose().last().pose();
        switch (th.kind) {
            case SNOW -> {
                // 多层流动丝绸北极光帷幕
                BufferBuilder aurora = CinemaUiBridge.beginQuads(g);
                for (int band = 0; band < 2; band++) {
                    int segs = 28;
                    int topCol = SRETheme.withAlpha(band == 0 ? 0xFF5AF2D6 : 0xFF7CB6FF, 0.0F);
                    int midCol = SRETheme.withAlpha(band == 0 ? 0xFF68F0DC : 0xFF9AC8FF, (band == 0 ? 0.16F : 0.12F) * alpha);
                    float baseBandY = horizonY * (0.28F + band * 0.16F);
                    for (int i = 0; i < segs; i++) {
                        float u0 = i / (float) segs;
                        float u1 = (i + 1) / (float) segs;
                        float x0 = u0 * w, x1 = u1 * w;
                        float wave0 = Mth.sin(u0 * 6.2F + time * (0.55F + band * 0.25F) + band * 1.9F) * 22.0F;
                        float wave1 = Mth.sin(u1 * 6.2F + time * (0.55F + band * 0.25F) + band * 1.9F) * 22.0F;
                        float y0 = baseBandY + wave0;
                        float y1 = baseBandY + wave1;
                        float tall = 46.0F + Mth.sin(u0 * 9.0F - time * 0.8F) * 14.0F;
                        CinemaUiBridge.putQuad(aurora, m, x0, y0 - tall, topCol, x1, y1 - tall, topCol,
                                x1, y1, midCol, x0, y0, midCol);
                        CinemaUiBridge.putQuad(aurora, m, x0, y0, midCol, x1, y1, midCol,
                                x1, y1 + 18.0F, topCol, x0, y0 + 18.0F, topCol);
                    }
                }
                CinemaUiBridge.finishBatch(aurora, true);
            }
            case SAND -> {
                // 巨型荒漠琥珀弯月 + 地平热浪蜃景光带
                BufferBuilder sky = CinemaUiBridge.beginQuads(g);
                CinemaUiBridge.putRing(sky, m, beaconX, beaconY, 26.0F, 32.0F,
                        SRETheme.withAlpha(0xFFFFD898, 0.34F * alpha), 40);
                CinemaUiBridge.putArc(sky, m, beaconX, beaconY, 18.0F, 26.0F, -120.0F, 180.0F,
                        SRETheme.withAlpha(0xFFFFEBC2, 0.56F * alpha), 32);
                for (int i = 0; i < 4; i++) {
                    float ry = horizonY - 12.0F - i * 11.0F + Mth.sin(time * 1.8F + i) * 2.5F;
                    CinemaUiBridge.putRect(sky, m, 0, ry, w, ry + 1.4F,
                            SRETheme.withAlpha(0xFFF3BA6B, (0.09F - i * 0.018F) * alpha));
                }
                CinemaUiBridge.finishBatch(sky, true);
            }
            case CRASH -> {
                // 交叉扫射的猩红×鎏金应急探照光束 + 偶发递归分叉闪电
                BufferBuilder beams = CinemaUiBridge.beginQuads(g);
                float a1 = -1.18F + Mth.sin(time * 0.72F) * 0.34F;
                float a2 = -1.96F + Mth.cos(time * 0.58F + 1.1F) * 0.36F;
                putSearchlight(beams, m, w * 0.22F, horizonY + 18.0F, a1, h * 1.15F, 10.0F, 78.0F,
                        SRETheme.withAlpha(0xFFFF595E, 0.14F * alpha));
                putSearchlight(beams, m, w * 0.78F, horizonY + 18.0F, a2, h * 1.15F, 10.0F, 82.0F,
                        SRETheme.withAlpha(0xFFF3CF83, 0.12F * alpha));
                // 偶发高空分叉闪电（每 5.4s 闪亮 0.18s）
                float cycle = time % 5.4F;
                if (CinemaUiBridge.motionEnabled() && cycle < 0.18F) {
                    float flash = (1.0F - cycle / 0.18F) * alpha;
                    float lx = w * (0.28F + ((int) (time / 5.4F) * 0.37F) % 0.48F);
                    drawLightningBolt(beams, m, lx, 0.0F, lx + 24.0F, horizonY * 0.88F, flash);
                    CinemaUiBridge.finishBatch(beams, true);
                    CinemaUiBridge.fillRadialGlow(g, lx, horizonY * 0.35F, w * 0.45F, h * 0.45F,
                            SRETheme.withAlpha(0xFFFFDDD8, 0.22F * flash), 0x00FFDDD8, true);
                } else {
                    CinemaUiBridge.finishBatch(beams, true);
                }
            }
            case GRAVITY -> {
                // 斜挂天际的紫金土星行星光环
                var pose = g.pose();
                pose.pushPose();
                pose.translate(beaconX, beaconY, 0.0F);
                pose.mulPose(new org.joml.Quaternionf().rotationZ(-22.0F * Mth.DEG_TO_RAD));
                pose.scale(1.0F, 0.30F, 1.0F);
                BufferBuilder ringBuf = CinemaUiBridge.beginQuads(g);
                Matrix4f rm = pose.last().pose();
                float rOuter = Math.min(w, h) * 0.34F;
                CinemaUiBridge.putRing(ringBuf, rm, 0, 0, rOuter - 5.0F, rOuter,
                        SRETheme.withAlpha(0xFFCBB2FF, 0.24F * alpha), 64);
                CinemaUiBridge.putRing(ringBuf, rm, 0, 0, rOuter * 0.72F - 3.0F, rOuter * 0.72F,
                        SRETheme.withAlpha(0xFFF5D89B, 0.30F * alpha), 56);
                CinemaUiBridge.finishBatch(ringBuf, true);
                pose.popPose();
            }
            case EXPRESS -> {
                // 巨型 Art-Deco 晕轮满月
                BufferBuilder moon = CinemaUiBridge.beginQuads(g);
                CinemaUiBridge.putRing(moon, m, beaconX, beaconY, 0.0F, 24.0F,
                        SRETheme.withAlpha(0xFFFFF5DC, 0.28F * alpha), 36);
                CinemaUiBridge.putRing(moon, m, beaconX, beaconY, 24.5F, 26.2F,
                        SRETheme.withAlpha(SRETheme.GILT, 0.45F * alpha), 44);
                CinemaUiBridge.putRing(moon, m, beaconX, beaconY, 35.0F, 36.0F,
                        SRETheme.withAlpha(SRETheme.GOLD, 0.18F * alpha), 48);
                CinemaUiBridge.finishBatch(moon, true);
            }
            case RANDOM -> {
                // 薛定谔车站：三层逆向旋转黄金浑天仪 + 极光/星环相位幽影
                float spin = CinemaUiBridge.motionEnabled() ? time * 11.0F : 0.0F;
                int dial = Mth.clamp(Math.min(w, h) / 2, 130, 260);
                CinemaUiBridge.drawSpinningSprite(g, SpriteId.OUTER_DIAL, Math.round(beaconX), Math.round(beaconY),
                        dial, spin, SRETheme.withAlpha(SRETheme.GILT, 0.24F * alpha));
                CinemaUiBridge.drawSpinningSprite(g, SpriteId.INNER_DIAL, Math.round(beaconX), Math.round(beaconY),
                        Math.round(dial * 0.72F), -spin * 1.55F, SRETheme.withAlpha(0xFFB896FF, 0.20F * alpha));
                CinemaUiBridge.drawSpinningSprite(g, SpriteId.ARC, Math.round(beaconX), Math.round(beaconY),
                        Math.round(dial * 1.18F), spin * 0.65F, SRETheme.withAlpha(0xFF7EC8F0, 0.16F * alpha));
            }
            default -> { }
        }
    }

    private void renderGlassClimateOverlay(GuiGraphics g, int w, int h, StageTheme th, float alpha) {
        if (alpha <= 0.04F) {
            return;
        }
        switch (th.kind) {
            case SNOW -> {
                // 暴风雪：四角生长的 Skija 3× 半透明冰晶霜花
                float frostAlpha = (th.heavyStorm ? 0.68F : 0.42F) * alpha;
                int cs = Mth.clamp(Math.min(w, h) / 3, 66, 128);
                int col = SRETheme.withAlpha(0xFFE0F6FF, frostAlpha);
                CinemaSculptAssets.draw(g, CinemaSculptAssets.Art.FROST_CORNER, 0, 0, cs, cs, col, false);
                CinemaSculptAssets.draw(g, CinemaSculptAssets.Art.FROST_CORNER, w - cs, 0, cs, cs, col, true);
                var pose = g.pose();
                pose.pushPose();
                pose.translate(0, h, 0);
                pose.scale(1.0F, -1.0F, 1.0F);
                CinemaSculptAssets.draw(g, CinemaSculptAssets.Art.FROST_CORNER, 0, 0, cs, cs,
                        SRETheme.withAlpha(0xFFD0F0FF, frostAlpha * 0.72F), false);
                CinemaSculptAssets.draw(g, CinemaSculptAssets.Art.FROST_CORNER, w - cs, 0, cs, cs,
                        SRETheme.withAlpha(0xFFD0F0FF, frostAlpha * 0.72F), true);
                pose.popPose();
            }
            case OCEAN -> {
                // 深海：潜水舷窗黄铜刻度圆弧 + 顶部青色水波焦散微光
                BufferBuilder ocean = CinemaUiBridge.beginQuads(g);
                Matrix4f m = g.pose().last().pose();
                float r = Math.max(w, h) * 0.56F;
                CinemaUiBridge.putRing(ocean, m, w * 0.5F, h * 0.5F, r - 2.2F, r,
                        SRETheme.withAlpha(0xFF56C9D8, 0.22F * alpha), 72);
                for (int i = 0; i < 7; i++) {
                    float cx = ((i * 0.165F + Mth.sin(time * 0.7F + i) * 0.03F) % 1.0F) * w;
                    CinemaUiBridge.putStrokeSegment(ocean, m, cx - 28.0F, 6.0F + (i % 3) * 4.0F,
                            cx + 28.0F, 9.0F + (i % 2) * 5.0F, 1.4F,
                            SRETheme.withAlpha(0xFF8EF4FF, 0.18F * alpha));
                }
                CinemaUiBridge.finishBatch(ocean, true);
            }
            case SAND -> {
                // 沙尘暴：底部窗沿沉聚与飘散的琥珀流沙光雾
                CinemaUiBridge.fillRadialGlow(g, w * 0.5F, h + 16.0F, w * 0.72F, h * 0.22F,
                        SRETheme.withAlpha(0xFFE5A44E, (th.heavyStorm ? 0.24F : 0.14F) * alpha),
                        0x00E5A44E, true);
            }
            default -> { }
        }
    }

    private static void putSearchlight(BufferBuilder buf, Matrix4f m, float ox, float oy, float angleRad,
                                       float length, float nearW, float farW, int nearCol) {
        float dx = Mth.cos(angleRad), dy = Mth.sin(angleRad);
        float nx = -dy, ny = dx;
        float ex = ox + dx * length, ey = oy + dy * length;
        int farCol = nearCol & 0x00FFFFFF;
        CinemaUiBridge.putQuad(buf, m,
                ox - nx * nearW, oy - ny * nearW, nearCol,
                ox + nx * nearW, oy + ny * nearW, nearCol,
                ex + nx * farW, ey + ny * farW, farCol,
                ex - nx * farW, ey - ny * farW, farCol);
    }

    private static void drawLightningBolt(BufferBuilder buf, Matrix4f m, float x0, float y0,
                                          float x1, float y1, float alpha) {
        int colCore = SRETheme.withAlpha(0xFFFFF4EA, 0.92F * alpha);
        int colGlow = SRETheme.withAlpha(0xFFFF7A70, 0.45F * alpha);
        float px = x0, py = y0;
        int steps = 7;
        for (int i = 1; i <= steps; i++) {
            float t = i / (float) steps;
            float jitter = (i == steps) ? 0.0F : (((i % 2 == 0) ? 1.0F : -1.0F) * (12.0F + (i * 5) % 13));
            float nx = Mth.lerp(t, x0, x1) + jitter;
            float ny = Mth.lerp(t, y0, y1);
            CinemaUiBridge.putStrokeSegment(buf, m, px, py, nx, ny, 3.6F, colGlow);
            CinemaUiBridge.putStrokeSegment(buf, m, px, py, nx, ny, 1.3F, colCore);
            if (i == 3 || i == 5) {
                float bx = nx + ((i == 3) ? -28.0F : 32.0F);
                float by = ny + 34.0F;
                CinemaUiBridge.putStrokeSegment(buf, m, nx, ny, bx, by, 1.0F, colCore);
            }
            px = nx;
            py = ny;
        }
    }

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

        // 水下地图独有：体积丁达尔水光束 + 缓慢漂游的半透明水母/海藻剪影
        if (th.kind == BiomeKind.OCEAN) {
            BufferBuilder rays = CinemaUiBridge.beginQuads(g);
            for (int i = 0; i < 6; i++) {
                float rx = w * (0.10F + i * 0.16F) + Mth.sin(time * 0.52F + i * 1.7F) * 28.0F;
                float topW = 20.0F + (i % 2) * 14.0F;
                float botW = topW * 2.7F;
                int cTop = SRETheme.withAlpha(th.glowColor, 0.12F * alpha);
                int cBot = SRETheme.withAlpha(th.glowColor, 0.0F);
                CinemaUiBridge.putQuad(rays, m,
                        rx - topW * 0.5F, 0, cTop,
                        rx + topW * 0.5F, 0, cTop,
                        rx + botW * 0.5F + 42.0F, horizonY + 46.0F, cBot,
                        rx - botW * 0.5F + 42.0F, horizonY + 46.0F, cBot);
            }
            // 3 只远景微光水母
            for (int j = 0; j < 3; j++) {
                float jx = w * (0.24F + j * 0.27F) + Mth.sin(time * 0.42F + j * 2.3F) * 24.0F;
                float jy = horizonY * (0.44F + (j % 2) * 0.22F) + Mth.cos(time * 0.65F + j) * 14.0F;
                float r = 9.0F + j * 2.5F;
                CinemaUiBridge.putArc(rays, m, jx, jy, 0.0F, r, 180.0F, 180.0F,
                        SRETheme.withAlpha(0xFF7BE8F5, 0.16F * alpha), 14);
                for (int t = -1; t <= 1; t++) {
                    float sway = Mth.sin(time * 2.2F + j + t) * 4.0F;
                    CinemaUiBridge.putStrokeSegment(rays, m, jx + t * (r * 0.45F), jy,
                            jx + t * (r * 0.45F) + sway, jy + r * 1.9F, 0.9F,
                            SRETheme.withAlpha(0xFF6CDCEB, 0.12F * alpha));
                }
            }
            CinemaUiBridge.finishBatch(rays, true);
        }

        // 低重力独有：半空漂浮的失重断桥拱残片
        if (th.kind == BiomeKind.GRAVITY) {
            BufferBuilder shards = CinemaUiBridge.beginQuads(g);
            for (int i = 0; i < 4; i++) {
                float sx = w * (0.18F + i * 0.21F) - px * 0.35F;
                float sy = horizonY * (0.58F + (i % 2) * 0.16F) + Mth.sin(time * 0.8F + i * 1.8F) * 9.0F;
                float sw = 28.0F + (i % 3) * 10.0F;
                CinemaUiBridge.putRect(shards, m, sx, sy, sx + sw, sy + 4.5F,
                        SRETheme.withAlpha(0xFF282046, 0.72F * alpha));
                CinemaUiBridge.putRect(shards, m, sx, sy, sx + sw, sy + 1.2F,
                        SRETheme.withAlpha(0xFFD6BEFF, 0.42F * alpha));
            }
            CinemaUiBridge.finishBatch(shards, true);
        }

        // 经典午夜特快独有：远山石拱高架桥上静静驶过的微缩暖灯夜车灯带！
        if (th.kind == BiomeKind.EXPRESS) {
            BufferBuilder mini = CinemaUiBridge.beginQuads(g);
            float bridgeY = horizonY - 12.0F;
            CinemaUiBridge.putRect(mini, m, 0, bridgeY, w, bridgeY + 2.0F,
                    SRETheme.withAlpha(0xFF151722, 0.70F * alpha));
            float trainSpan = w + 180.0F;
            float tx = ((time * 24.0F) % trainSpan) - 140.0F;
            // 5 节微缩暖金车窗
            for (int car = 0; car < 5; car++) {
                float cx = tx + car * 22.0F;
                CinemaUiBridge.putRect(mini, m, cx, bridgeY - 5.0F, cx + 19.0F, bridgeY - 0.5F,
                        SRETheme.withAlpha(0xFF18141C, 0.85F * alpha));
                for (int win = 0; win < 3; win++) {
                    CinemaUiBridge.putRect(mini, m, cx + 2.5F + win * 5.2F, bridgeY - 3.6F,
                            cx + 5.8F + win * 5.2F, bridgeY - 1.6F,
                            SRETheme.withAlpha(0xFFFFD885, 0.78F * alpha));
                }
            }
            // 微缩车头小探照光锥
            putLightCone(mini, m, tx + 110.0F, bridgeY - 3.0F, tx + 158.0F, bridgeY - 1.0F,
                    1.2F, 8.5F, 0xFFFFD885, 0.30F * alpha);
            CinemaUiBridge.finishBatch(mini, true);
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
