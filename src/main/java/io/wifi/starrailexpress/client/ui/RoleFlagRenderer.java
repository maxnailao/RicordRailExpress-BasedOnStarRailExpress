package io.wifi.starrailexpress.client.ui;

import net.exmo.sre.loading.CinemaLayer;
import com.mojang.blaze3d.vertex.BufferBuilder;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.client.gui.HudMoodRenderer;
import io.wifi.starrailexpress.game.GameUtils;
import net.exmo.sre.loading.CinemaUiBridge;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * <b>全项目 80+ 职业专属暗紫面具旗帜（14×17 像素精绘）统一解析与剧场装帧渲染器</b>。
 *
 * <p>
 * 负责自动发现所有职业的专属 {@code hud/mood_<role_id>} 精灵（同时兼容资源重载缓存与安全回退），
 * 并提供两种核心高工艺装帧形态：
 * <ul>
 * <li>{@link #drawVelvetPennantFlag}：将整数倍像素旗帜（1×~4×）悬挂在 Skija 3× 燕尾丝绒黄铜挂旗上，
 * 配以 OpenGL Additive 阵营光晕与阵亡旧照斜红墨划痕；</li>
 * <li>{@link #drawFramedFlag}：紧凑的曜石黄铜微镶边徽章，用于地图特性条、选角列与航行电报双方对峙。</li>
 * </ul>
 * </p>
 */
@Environment(EnvType.CLIENT)
public final class RoleFlagRenderer {

    public static final int BASE_WIDTH = 14;
    public static final int BASE_HEIGHT = 17;

    private static final Map<String, ResourceLocation> BY_ID = new HashMap<>();
    private static CinemaLayer atlasLayer;
    private static final Map<ResourceLocation, Boolean> EXISTS_CACHE = new HashMap<>();
    private static WeakReference<ResourceManager> cachedManager = new WeakReference<>(null);

    private RoleFlagRenderer() {
    }

    /** 响应客户端资源重载（F3+T），清空旗帜精灵存在性缓存以便重新发现材质包更新。 */
    public static void invalidate() {
        BY_ID.clear();
        atlasLayer = null;
        EXISTS_CACHE.clear();
        cachedManager = new WeakReference<>(null);
    }

    /** 解析某个 {@link SRERole} 对应的专属旗帜精灵；若无专属旗帜则安全回退到阵营默认旗帜。 */
    public static ResourceLocation resolveRoleSprite(@Nullable SRERole role) {
        if (role == null) {
            return HudMoodRenderer.MOOD_HAPPY;
        }
        ResourceLocation id = role.identifier();
        if (id != null) {
            ResourceLocation exact = tryBuildSafe(id.getNamespace(), "hud/mood_" + id.getPath());
            if (exact != null && spriteExists(exact)) {
                return exact;
            }
            if (!"noellesroles".equals(id.getNamespace())) {
                ResourceLocation noelle = tryBuildSafe("noellesroles", "hud/mood_" + id.getPath());
                if (noelle != null && spriteExists(noelle)) {
                    return noelle;
                }
            }
        }
        ResourceLocation fallback = HudMoodRenderer.getMoodIconByTeam(role);
        return fallback != null ? fallback : HudMoodRenderer.MOOD_HAPPY;
    }

    /** 按字符串职业 ID（支持 {@code namespace:path} 或裸 {@code path}）安全解析旗帜精灵，永不抛出非法路径异常。 */
    public static ResourceLocation resolveRoleSpriteById(@Nullable String rawId) {
        if (rawId == null || rawId.isBlank()) {
            return HudMoodRenderer.MOOD_HAPPY;
        }
        ResourceLocation cached = BY_ID.get(rawId);
        if (cached != null) return cached;
        ResourceLocation sprite = lookupSprite(rawId);
        if (BY_ID.size() >= 1024) BY_ID.clear();
        BY_ID.put(rawId, sprite);
        return sprite;
    }

    private static ResourceLocation lookupSprite(String rawId) {
        String trimmed = rawId.trim();
        ResourceLocation parsed = ResourceLocation.tryParse(trimmed);
        if (parsed != null) {
            SRERole exactRole = TMMRoles.ROLES.get(parsed);
            if (exactRole != null) {
                return resolveRoleSprite(exactRole);
            }
            ResourceLocation directSprite = tryBuildSafe(parsed.getNamespace(), "hud/mood_" + parsed.getPath());
            if (directSprite != null && spriteExists(directSprite)) {
                return directSprite;
            }
        }
        // 按 path 匹配所有已注册职业
        String lower = trimmed.toLowerCase(Locale.ROOT);
        int colon = lower.indexOf(':');
        String path = colon >= 0 ? lower.substring(colon + 1) : lower;
        for (SRERole role : TMMRoles.ROLES.values()) {
            if (role != null && role.identifier() != null && path.equals(role.identifier().getPath())) {
                return resolveRoleSprite(role);
            }
        }
        ResourceLocation noelleSprite = tryBuildSafe("noellesroles", "hud/mood_" + path);
        if (noelleSprite != null && spriteExists(noelleSprite)) {
            return noelleSprite;
        }
        return HudMoodRenderer.MOOD_NEU;
    }

    /** 按胜负状态与自定义胜方 ID 安全解析谢幕主旗帜（免疫含中文/空格/大写字母的自定义 ID）。 */
    public static ResourceLocation resolveWinStatusSprite(@Nullable GameUtils.WinStatus status,
                                                          @Nullable String customWinnerId) {
        if (status == null) {
            return HudMoodRenderer.MOOD_HAPPY;
        }
        return switch (status) {
            case KILLERS -> HudMoodRenderer.MOOD_KILLER;
            case PASSENGERS, TIME -> HudMoodRenderer.MOOD_HAPPY;
            case LOOSE_END -> resolveRoleSpriteById("noellesroles:loose_end");
            case GAMBLER -> resolveRoleSpriteById("noellesroles:gambler");
            case RECORDER -> resolveRoleSpriteById("noellesroles:recorder");
            case NIAN_SHOU -> resolveRoleSpriteById("noellesroles:nianshou");
            case LOVERS -> resolveRoleSpriteById("noellesroles:lovers");
            case CUSTOM, CUSTOM_COMPONENT -> resolveCustomWinnerSprite(customWinnerId);
            default -> HudMoodRenderer.MOOD_NEU;
        };
    }

    private static ResourceLocation resolveCustomWinnerSprite(@Nullable String customWinnerId) {
        if (customWinnerId == null || customWinnerId.isBlank()) {
            return HudMoodRenderer.MOOD_NEU;
        }
        String trimmed = customWinnerId.trim();
        ResourceLocation parsed = ResourceLocation.tryParse(trimmed);
        if (parsed != null) {
            SRERole role = TMMRoles.ROLES.get(parsed);
            if (role != null) {
                return resolveRoleSprite(role);
            }
            ResourceLocation exact = tryBuildSafe(parsed.getNamespace(), "hud/mood_" + parsed.getPath());
            if (exact != null && spriteExists(exact)) {
                return exact;
            }
        }
        String normalized = trimmed.toLowerCase(Locale.ROOT);
        int colon = normalized.indexOf(':');
        String path = colon >= 0 ? normalized.substring(colon + 1) : normalized;
        for (SRERole role : TMMRoles.ROLES.values()) {
            if (role != null && role.identifier() != null && path.equals(role.identifier().getPath())) {
                return resolveRoleSprite(role);
            }
        }
        ResourceLocation noelle = tryBuildSafe("noellesroles", "hud/mood_" + path);
        if (noelle != null && spriteExists(noelle)) {
            return noelle;
        }
        return HudMoodRenderer.MOOD_NEU;
    }

    /** 以整数像素倍率（1×/2×/3×/4×）绘制清晰不糊的职业旗帜。 */
    public static void drawFlag(GuiGraphics g, @Nullable SRERole role, int x, int y, int scale, float alpha) {
        drawSprite(g, resolveRoleSprite(role), x, y, BASE_WIDTH * Math.max(1, scale), BASE_HEIGHT * Math.max(1, scale), alpha);
    }

    /** 按职业 ID 绘制清晰整数倍旗帜。 */
    public static void drawFlagById(GuiGraphics g, @Nullable String roleId, int x, int y, int scale, float alpha) {
        drawSprite(g, resolveRoleSpriteById(roleId), x, y, BASE_WIDTH * Math.max(1, scale), BASE_HEIGHT * Math.max(1, scale), alpha);
    }

    /** 绘制指定旗帜精灵（带透明度与可选暗化染色）。 */
    public static void drawSprite(GuiGraphics g, @Nullable ResourceLocation sprite, int x, int y, int w, int h, float alpha) {
        drawSpriteTinted(g, sprite, x, y, w, h, 1.0F, 1.0F, 1.0F, alpha);
    }

    /** 绘制指定旗帜精灵（RGB 染色 + 透明度）。 */
    public static void drawSpriteTinted(GuiGraphics g, @Nullable ResourceLocation sprite, int x, int y, int w, int h,
                                        float r, float gr, float b, float alpha) {
        if (sprite == null || w <= 0 || h <= 0 || alpha <= 0.01F) {
            return;
        }
        var icon = Minecraft.getInstance().getGuiSprites().getSprite(sprite);
        if (atlasLayer == null) atlasLayer = new CinemaLayer(icon.atlasLocation());
        var buf = g.bufferSource().getBuffer(atlasLayer);
        var m = g.pose().last().pose();
        int color = (channel(alpha) << 24) | (channel(r) << 16) | (channel(gr) << 8) | channel(b);
        buf.addVertex(m, x, y, 0).setUv(icon.getU0(), icon.getV0()).setColor(color);
        buf.addVertex(m, x, y + h, 0).setUv(icon.getU0(), icon.getV1()).setColor(color);
        buf.addVertex(m, x + w, y + h, 0).setUv(icon.getU1(), icon.getV1()).setColor(color);
        buf.addVertex(m, x + w, y, 0).setUv(icon.getU1(), icon.getV0()).setColor(color);
    }

    private static int channel(float value) {
        return Math.round(255 * Mth.clamp(value, 0, 1));
    }

    /**
     * <b>Art-Deco 燕尾丝绒黄铜挂旗装帧</b>：在中心 {@code (cx, cy)} 绘制高工艺丝绒挂旗，
     * 并将整数倍 {@code 14×17} 职业专属旗帜正中镶嵌于丝绒旗面之上。
     *
     * @param sprite      旗帜精灵（可用 {@link #resolveRoleSprite} 或 {@link #resolveWinStatusSprite} 获取）
     * @param cx          挂旗视觉中心 X
     * @param cy          挂旗视觉中心 Y
     * @param flagScale   内部像素旗帜整数倍率（1~4）
     * @param accentColor 阵营强调色（用于背后微弱光晕与挂旗微染）
     * @param alpha       整体不透明度 0~1
     * @param dead        阵亡态：旗帜呈冷静旧照片灰蓝调，并叠加一道克制的绯红斜墨划痕
     * @param rotationDeg 挂旗倾角（度；如 MVP 侧挂可传 4~7°）
     */
    public static void drawVelvetPennantFlag(GuiGraphics g, @Nullable ResourceLocation sprite,
                                             float cx, float cy, int flagScale, int accentColor,
                                             float alpha, boolean dead, float rotationDeg) {
        if (sprite == null || alpha <= 0.01F) {
            return;
        }
        int s = Math.max(1, flagScale);
        int flagW = BASE_WIDTH * s;
        int flagH = BASE_HEIGHT * s;
        float pennantW = flagW * 1.82F;
        float pennantH = pennantW * (144.0F / 96.0F);

        int glowColor = dead ? 0xFF566070 : (accentColor == 0 ? SRETheme.GOLD : accentColor);
        CinemaUiBridge.fillRadialGlow(g, cx, cy, pennantW * 0.72F, pennantH * 0.56F,
                SRETheme.withAlpha(glowColor, (dead ? 0.14F : 0.28F) * alpha),
                SRETheme.withAlpha(glowColor, 0.0F), true);

        int pennantTint = dead
                ? SRETheme.withAlpha(0xFFC0C6D4, alpha * 0.92F)
                : SRETheme.withAlpha(SRETheme.blendColors(0xFFFFFFFF, glowColor, 0.16F), alpha);

        boolean drewPennant = CinemaSculptAssets.drawRotated(
                g, CinemaSculptAssets.Art.VELVET_PENNANT, cx, cy, pennantW, pennantH, rotationDeg, pennantTint);

        var pose = g.pose();
        pose.pushPose();
        pose.translate(cx, cy - pennantH * 0.04F, 0.0F);
        if (Math.abs(rotationDeg) > 0.01F) {
            pose.mulPose(new Quaternionf().rotationZ(rotationDeg * Mth.DEG_TO_RAD));
        }
        if (!drewPennant) {
            int pw = Math.round(pennantW * 0.72F);
            int ph = Math.round(pennantH * 0.74F);
            UiSurface.card(g, -pw / 2, -ph / 2, pw, ph,
                    SRETheme.withAlpha(SRETheme.OBSIDIAN, alpha * 0.92F),
                    SRETheme.withAlpha(glowColor, alpha * 0.85F), UiSurface.RADIUS_ROW);
        }
        if (dead) {
            drawSpriteTinted(g, sprite, -flagW / 2, -flagH / 2, flagW, flagH,
                    0.56F, 0.60F, 0.68F, alpha * 0.86F);
            // 克制的绯红斜墨划痕（不遮死整张图）
            BufferBuilder buf = CinemaUiBridge.beginQuads(g);
            Matrix4f m = pose.last().pose();
            float r = flagW * 0.52F;
            CinemaUiBridge.putStrokeSegment(buf, m, -r, -r * 0.9F, r, r * 0.9F,
                    Math.max(1.4F, s * 0.9F), SRETheme.withAlpha(SRETheme.SIGNAL, alpha * 0.85F));
            CinemaUiBridge.finishBatch(buf, false);
        } else {
            drawSprite(g, sprite, -flagW / 2, -flagH / 2, flagW, flagH, alpha);
        }
        pose.popPose();
    }

    /**
     * <b>风动物理挂旗（顶端黄铜杆铰链摆动 + 多谐波微风飘扬 + 丝绒光泽扫动）</b>。
     *
     * <p>相比静置中心旋转，本方法以挂旗顶端横杆为枢轴计算真实钟摆 + 二次谐波微风摆角，
     * 让暴风雪/沙暴里猎猎作响、深海里轻柔慢摇、结算幕布上端庄舒展。</p>
     *
     * @param timeSec      全局连续时钟（秒）
     * @param windStrength 风力强度（0.2=月夜微风，0.5=深海水波，1.0=暴风雪/沙暴）
     * @param phaseSeed    同排多面旗帜的相位错峰种子
     */
    public static void drawWavingVelvetPennantFlag(GuiGraphics g, @Nullable ResourceLocation sprite,
                                                   float rodCenterX, float rodY, int flagScale, int accentColor,
                                                   float alpha, boolean dead, float baseTiltDeg,
                                                   float timeSec, float windStrength, float phaseSeed) {
        if (sprite == null || alpha <= 0.01F) {
            return;
        }
        int s = Math.max(1, flagScale);
        float flagW = BASE_WIDTH * s;
        float pennantW = flagW * 1.82F;
        float pennantH = pennantW * (144.0F / 96.0F);
        float swayDeg = 0.0F;
        float billowX = 1.0F;
        if (CinemaUiBridge.motionEnabled() && windStrength > 0.01F) {
            float freq = 1.65F + windStrength * 2.55F;
            float primary = Mth.sin(timeSec * freq + phaseSeed);
            float harmonic = Mth.sin(timeSec * (freq * 2.07F) + phaseSeed * 1.73F);
            swayDeg = (primary * 3.8F + harmonic * 1.5F) * Mth.clamp(windStrength, 0.15F, 1.55F);
            billowX = 1.0F - Math.abs(primary) * 0.035F * Mth.clamp(windStrength, 0.0F, 1.3F);
        }
        float totalDeg = baseTiltDeg + swayDeg;
        var pose = g.pose();
        pose.pushPose();
        pose.translate(rodCenterX, rodY, 0.0F);
        if (Math.abs(totalDeg) > 0.01F) {
            pose.mulPose(new Quaternionf().rotationZ(totalDeg * Mth.DEG_TO_RAD));
        }
        if (Math.abs(billowX - 1.0F) > 0.002F) {
            pose.scale(billowX, 1.0F, 1.0F);
        }
        drawVelvetPennantFlag(g, sprite, 0.0F, pennantH * 0.5F, s, accentColor, alpha, dead, 0.0F);
        pose.popPose();
    }

    /**
     * <b>紧凑报头 / 顶栏专用微章（1× 旗帜，严格锁死外接盒尺寸 20×23px，绝不溢出顶栏）</b>。
     */
    public static void drawMiniCrestFlag(GuiGraphics g, @Nullable ResourceLocation sprite,
                                         float cx, float cy, int accentColor, float alpha) {
        if (sprite == null || alpha <= 0.01F) {
            return;
        }
        int x = Math.round(cx - (BASE_WIDTH + 6) * 0.5F);
        int y = Math.round(cy - (BASE_HEIGHT + 6) * 0.5F);
        drawFramedFlag(g, sprite, x, y, 1, accentColor, alpha, false);
    }

    /**
     * 紧凑曜石黄铜微镶边旗帜徽章（用于地图特殊职业展架、选角卡片与航行电报行）。
     */
    public static void drawFramedFlag(GuiGraphics g, @Nullable ResourceLocation sprite,
                                      int x, int y, int scale, int accentColor, float alpha, boolean dead) {
        if (sprite == null || alpha <= 0.01F) {
            return;
        }
        int s = Math.max(1, scale);
        int fw = BASE_WIDTH * s;
        int fh = BASE_HEIGHT * s;
        int pad = Math.max(2, s + 1);
        int bw = fw + pad * 2;
        int bh = fh + pad * 2;
        int accent = dead ? 0xFF5D6575 : (accentColor == 0 ? SRETheme.GOLD : accentColor);

        UiSurface.roundRect(g, x, y, x + bw, y + bh, UiSurface.RADIUS_CHIP,
                SRETheme.withAlpha(SRETheme.OBSIDIAN_DEEP, alpha * 0.88F));
        UiSurface.roundBorder(g, x, y, x + bw, y + bh, UiSurface.RADIUS_CHIP, 1,
                SRETheme.withAlpha(accent, alpha * 0.72F));
        // 顶部细鎏金饰沿
        g.fill(x + 2, y + 1, x + bw - 2, y + 2, SRETheme.withAlpha(SRETheme.GILT, alpha * 0.45F));

        if (dead) {
            drawSpriteTinted(g, sprite, x + pad, y + pad, fw, fh, 0.56F, 0.60F, 0.68F, alpha * 0.85F);
            BufferBuilder buf = CinemaUiBridge.beginQuads(g);
            Matrix4f m = g.pose().last().pose();
            CinemaUiBridge.putStrokeSegment(buf, m, x + 2, y + 2, x + bw - 2, y + bh - 2,
                    1.3F, SRETheme.withAlpha(SRETheme.SIGNAL, alpha * 0.85F));
            CinemaUiBridge.finishBatch(buf, false);
        } else {
            drawSprite(g, sprite, x + pad, y + pad, fw, fh, alpha);
        }
    }

    private static boolean spriteExists(ResourceLocation sprite) {
        Minecraft client = Minecraft.getInstance();
        if (client == null) {
            return false;
        }
        ResourceManager manager = client.getResourceManager();
        if (manager != cachedManager.get()) {
            EXISTS_CACHE.clear();
            cachedManager = new WeakReference<>(manager);
        }
        Boolean cached = EXISTS_CACHE.get(sprite);
        if (cached != null) {
            return cached;
        }
        ResourceLocation texturePath = sprite.withPath(p -> "textures/gui/sprites/" + p + ".png");
        boolean exists = manager.getResource(texturePath).isPresent();
        EXISTS_CACHE.put(sprite, exists);
        return exists;
    }

    @Nullable
    private static ResourceLocation tryBuildSafe(String namespace, String path) {
        if (namespace == null || namespace.isBlank() || path == null || path.isBlank()) {
            return null;
        }
        return ResourceLocation.tryBuild(namespace, path);
    }
}
