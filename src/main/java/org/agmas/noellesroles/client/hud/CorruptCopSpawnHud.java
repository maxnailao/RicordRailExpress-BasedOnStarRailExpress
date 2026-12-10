package org.agmas.noellesroles.client.hud;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.StatusBarHUD;
import io.wifi.starrailexpress.client.StatusInit;
import io.wifi.starrailexpress.client.gui.HudMoodRenderer;
import io.wifi.starrailexpress.client.gui.OpeningPresentationCoordinator;
import io.wifi.starrailexpress.event.client.OnGameFinishedClient;
import io.wifi.starrailexpress.index.TMMSounds;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.client.hud.roles.BroadcasterHud;
import org.agmas.noellesroles.client.transition.RoleTransitionClient;
import org.agmas.noellesroles.game.roles.neutral.corruptcop.CorruptCopTime;
import org.agmas.noellesroles.packet.CorruptCopSpawnS2CPacket;
import org.agmas.noellesroles.role.ModRoles;
import org.joml.Matrix4f;

/**
 * 黑警诞生专属演出 HUD：
 * <ul>
 *     <li><b>黑警本人（{@code isSelf == true}）</b>：左上角蓝色警察旗帜被飞来的子弹击中震颤，
 *         从弹孔起火蔓延燃烧殆尽化作灰烬与火星，随后黑警旗帜浴火显现并落位，伴随压迫感屏幕边缘暗化；</li>
 *     <li><b>其他所有人（{@code isSelf == false}）</b>：在屏幕上方中央广播栏下方展示
 *         【左侧蓝色警察旗帜  >>>  右侧黑警旗帜】，中间 {@code >>>} 依次逐个亮起（1→2→3）循环三次，
 *         同步播放铁砧砸地音频，所有人屏幕边缘泛起 1.9~2 秒的暗黑压迫暗角。</li>
 * </ul>
 */
public final class CorruptCopSpawnHud {

    private static final ResourceLocation BLUE_POLICE_FLAG = HudMoodRenderer.MOOD_VIG;
    private static final ResourceLocation BLACK_POLICE_FLAG = Noellesroles.id("hud/mood_corrupt_cop");

    private static final int FLAG_W = 14;
    private static final int FLAG_H = 17;

    // 黑警本人左上角旗帜焚毁动画时长（毫秒）
    private static final long SELF_FLAG_TOTAL_MS = 2250L;
    private static final long SELF_IMPACT_MS = 280L;
    private static final long SELF_BURN_START_MS = 320L;
    private static final long SELF_BURN_END_MS = 1520L;

    // 全员可见（含黑警本人）上方中央黑警诞生一体化演出横幅时长：
    // 与广播配置时长（SREClientConfig.broadcasterMessageDuration，默认 10 秒）一致
    private static final long DEFAULT_BANNER_TOTAL_MS = 10_000L;
    private static final long BANNER_EXIT_MS = 780L;
    private static final long CYCLE_START_MS = 520L;
    private static final long CYCLE_DURATION_MS = 840L;

    // 诞生瞬间全员屏幕边缘暗黑压迫持续时长（约 2 秒）
    private static final long SPAWN_VIGNETTE_MS = 2000L;

    private static boolean active = false;
    private static boolean selfMode = false;
    private static long startMs = 0L;
    private static long bannerTotalMs = DEFAULT_BANNER_TOTAL_MS;
    private static boolean impactSoundPlayed = false;
    /** 分段转场音效进度：0=已播起手警徽落地与钢琴重音，1=已播弹跳碎裂，2=已播黑化低频冲击，3=已播左轮上膛与深沉钟鸣 */
    private static int bannerSoundStage = 0;

    /** 黑警时刻持续压迫暗角平滑透明度（0~1），随黑警时刻激活淡入并持续至结束淡出 */
    private static float momentVignetteAlpha = 0.0f;
    private static long lastFrameMs = 0L;
    /** 客户端本地兜底同步黑警处决时刻顶部进度条，确保非黑警与观战者也始终可见 */
    private static boolean syncedMomentBar = false;

    private CorruptCopSpawnHud() {
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(CorruptCopSpawnS2CPacket.ID, (payload, context) ->
                context.client().execute(() -> trigger(payload.isSelf())));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clear());
        OnGameFinishedClient.EVENT.register(CorruptCopSpawnHud::clear);
        HudRenderCallback.EVENT.register((graphics, delta) -> render(graphics));
    }

    private static long resolveBroadcastDurationMs() {
        SREClientConfig cfg = SREClientConfig.HANDLER.instance();
        int sec = (cfg != null && cfg.broadcasterMessageDuration > 0) ? cfg.broadcasterMessageDuration : 10;
        return Math.max(2000L, sec * 1000L);
    }

    public static void trigger(boolean isSelf) {
        active = true;
        selfMode = isSelf;
        startMs = Util.getMillis();
        bannerTotalMs = resolveBroadcastDurationMs();
        impactSoundPlayed = false;
        bannerSoundStage = 0;

        Minecraft mc = Minecraft.getInstance();
        if (isSelf) {
            // 接管左上角旗帜演出，避免与通用转职票动画冲突
            RoleTransitionClient.clearExternal();
        }
        if (mc.getSoundManager() != null) {
            // Stage 0 (0ms)：金属警徽落地清脆撞击 + 悬疑黑色电影钢琴重音（全员一致，彻底告别单调铁砧声）
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.CHAIN_PLACE, 1.65f, 0.72f));
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_BREAK, 0.58f, 0.42f));
            mc.getSoundManager().play(SimpleSoundInstance.forUI(TMMSounds.UI_PIANO_STINGER, 0.88f, 0.76f));
            if (isSelf) {
                // 黑警本人额外叠加左轮枪击起手音，对应左上角飞向警旗的子弹
                mc.getSoundManager().play(SimpleSoundInstance.forUI(TMMSounds.ITEM_REVOLVER_SHOOT, 1.12f, 0.75f));
            }
        }
    }

    public static void clear() {
        active = false;
        selfMode = false;
        startMs = 0L;
        impactSoundPlayed = false;
        bannerSoundStage = 0;
        momentVignetteAlpha = 0.0f;
        lastFrameMs = 0L;
        if (syncedMomentBar) {
            StatusBarHUD.getInstance().removeStatusBar(CorruptCopTime.PROGRESS_BAR_ID);
            syncedMomentBar = false;
        }
    }

    private static boolean isCorruptCopMomentRunning() {
        return SREClient.gameComponent != null
                && SREClient.gameComponent.isRunning()
                && SREClient.gameComponent.isCorruptCopBlackoutActive();
    }

    private static boolean isLocalCorruptCopInMoment(Minecraft mc) {
        if (!isCorruptCopMomentRunning() || mc == null || mc.player == null) {
            return false;
        }
        if (!SREClient.isPlayerAliveAndInSurvival()
                || !SREClient.gameComponent.getGameMode().hasMood()
                || OpeningPresentationCoordinator.shouldSuppressGameplayHud()) {
            return false;
        }
        if (!SREClient.gameComponent.isRole(mc.player, ModRoles.CORRUPT_COP)) {
            return false;
        }
        return SREPlayerPsychoComponent.KEY.get(mc.player).getPsychoTicks() <= 0;
    }

    /** 黑警诞生中弹焚毁变旗动画期间，或黑警时刻黑化旗帜期间，接管原版 Mood 旗帜避免重叠。 */
    public static boolean isControllingMoodFlag() {
        if (active && selfMode && (Util.getMillis() - startMs) < SELF_FLAG_TOTAL_MS) {
            return true;
        }
        return isLocalCorruptCopInMoment(Minecraft.getInstance());
    }

    private static void syncMomentStatusBar(boolean momentActive) {
        if (momentActive) {
            if (!syncedMomentBar || !StatusBarHUD.getInstance().hasStatusBar(CorruptCopTime.PROGRESS_BAR_ID)) {
                StatusInit.StatusBar bar = StatusInit.getStatusBar(CorruptCopTime.PROGRESS_BAR_ID);
                if (bar != null) {
                    StatusBarHUD.getInstance().addStatusBar(bar);
                    syncedMomentBar = true;
                }
            }
        } else if (syncedMomentBar) {
            StatusBarHUD.getInstance().removeStatusBar(CorruptCopTime.PROGRESS_BAR_ID);
            syncedMomentBar = false;
        }
    }

    private static void render(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            syncMomentStatusBar(false);
            return;
        }

        // 无论是否隐藏 HUD，先保持黑警处决时刻顶部进度条与全局状态一致（全员可见）
        boolean momentActive = isCorruptCopMomentRunning();
        syncMomentStatusBar(momentActive);

        if (mc.options.hideGui) {
            return;
        }

        long now = Util.getMillis();
        float dtSec = lastFrameMs == 0L ? 0.016f : Mth.clamp((now - lastFrameMs) / 1000.0f, 0.001f, 0.1f);
        lastFrameMs = now;

        // 更新黑警时刻全局持续暗角包络（淡入 0.55s，持续至结束，淡出 0.55s）
        if (momentActive) {
            momentVignetteAlpha = Math.min(1.0f, momentVignetteAlpha + dtSec * 1.85f);
        } else if (momentVignetteAlpha > 0.0f) {
            momentVignetteAlpha = Math.max(0.0f, momentVignetteAlpha - dtSec * 1.85f);
        }

        boolean spawnRunning = false;
        long elapsed = 0L;
        if (active) {
            elapsed = now - startMs;
            if (elapsed < 0 || elapsed >= bannerTotalMs) {
                active = false;
                selfMode = false;
                impactSoundPlayed = false;
                bannerSoundStage = 0;
            } else {
                spawnRunning = true;
            }
        }

        boolean selfFlagBurnRunning = spawnRunning && selfMode && elapsed < SELF_FLAG_TOTAL_MS;
        boolean showDarkenedFlag = !selfFlagBurnRunning && isLocalCorruptCopInMoment(mc);
        if (!spawnRunning && momentVignetteAlpha <= 0.005f && !showDarkenedFlag) {
            return;
        }

        int screenW = g.guiWidth();
        int screenH = g.guiHeight();

        // 1. 计算压迫感屏幕边缘暗黑强度（诞生演出与黑警时刻取最大值，避免叠加过黑）
        float spawnVignette = spawnRunning
                ? computeSpawnVignetteStrength(elapsed, SPAWN_VIGNETTE_MS)
                : 0.0f;
        float momentVignette = momentVignetteAlpha > 0.005f
                ? momentVignetteAlpha * (0.88f + 0.12f * Mth.sin(now * 0.0055f))
                : 0.0f;
        float combinedStrength = Math.max(spawnVignette, momentVignette);
        if (combinedStrength > 0.01f) {
            renderOppressiveEdgeVignetteStrength(g, screenW, screenH, combinedStrength);
        }

        // 2. 全员可见（含黑警本人）：顶部广播栏下方 6 秒 [蓝旗 >>> 黑警旗] 动画
        if (spawnRunning) {
            renderBannerAnimation(g, mc, screenW, elapsed, selfMode);
        }

        // 3. 左上角旗帜：黑警本人中弹焚毁变旗动画（优先）或黑警时刻黑化旗帜
        if (selfFlagBurnRunning) {
            renderSelfFlagBurnAnimation(g, mc, elapsed);
        } else if (showDarkenedFlag) {
            renderCorruptMomentDarkenedFlag(g, now);
        }
    }

    // ==================== 1. 全员屏幕边缘压迫暗黑效果 ====================

    private static float computeSpawnVignetteStrength(long elapsed, long durationMs) {
        if (elapsed < 0 || elapsed >= durationMs) return 0.0f;
        float fadeIn = Mth.clamp(elapsed / 150.0f, 0.0f, 1.0f);
        float fadeOut = Mth.clamp((durationMs - elapsed) / 380.0f, 0.0f, 1.0f);
        float env = Math.min(fadeIn, fadeOut);
        if (env <= 0.01f) return 0.0f;
        float pulse = 0.86f + 0.14f * Mth.sin(elapsed * 0.012f);
        return env * pulse;
    }

    private static void renderOppressiveEdgeVignetteStrength(GuiGraphics g, int w, int h, float strength) {
        if (strength <= 0.01f) return;

        int edgeX = Math.max(26, Math.round(w * 0.22f));
        int edgeY = Math.max(22, Math.round(h * 0.24f));

        int outerAlpha = Math.round(188 * strength);
        int midAlpha = Math.round(78 * strength);
        int outerDark = (outerAlpha << 24) | 0x050204;
        int midDark = (midAlpha << 24) | 0x0B0407;
        int fadeZero = 0x000B0407;

        // 使用 RenderType.guiOverlay() 关闭深度测试与深度写入，避免被先渲染的高 Z HUD 深度裁切出方框，
        // 也不影响后续 HUD 文本的渲染。
        // 顶部与底部双层暗黑渐变
        g.fillGradient(RenderType.guiOverlay(), 0, 0, w, edgeY / 2, outerDark, midDark, 0);
        g.fillGradient(RenderType.guiOverlay(), 0, edgeY / 2, w, edgeY, midDark, fadeZero, 0);
        g.fillGradient(RenderType.guiOverlay(), 0, h - edgeY, w, h - edgeY / 2, fadeZero, midDark, 0);
        g.fillGradient(RenderType.guiOverlay(), 0, h - edgeY / 2, w, h, midDark, outerDark, 0);

        // 左右两侧分层暗边（更细步长平滑渐隐）
        int steps = 16;
        int stripW = Math.max(1, edgeX / steps);
        for (int i = 0; i < steps; i++) {
            float t = 1.0f - (i / (float) steps);
            int a = Math.round(178 * strength * t * t);
            if (a <= 2) continue;
            int col = (a << 24) | 0x060204;
            int lx = i * stripW;
            g.fill(RenderType.guiOverlay(), lx, 0, lx + stripW, h, col);
            int rx = w - (i + 1) * stripW;
            g.fill(RenderType.guiOverlay(), rx, 0, rx + stripW, h, col);
        }

        // 最外圈极细暗红压迫边框线
        int rimA = Math.round(108 * strength);
        int rimCol = (rimA << 24) | 0x7A131A;
        g.fill(RenderType.guiOverlay(), 0, 0, w, 2, rimCol);
        g.fill(RenderType.guiOverlay(), 0, h - 2, w, h, rimCol);
        g.fill(RenderType.guiOverlay(), 0, 0, 2, h, rimCol);
        g.fill(RenderType.guiOverlay(), w - 2, 0, w, h, rimCol);
    }

    // ==================== 1.5 黑警时刻：左上角极黑「黑化」旗帜 ====================

    private static void renderCorruptMomentDarkenedFlag(GuiGraphics g, long nowMs) {
        var cfg = SREClientConfig.instance();
        int fx = 5 + cfg.moodLeftOffset;
        int fy = 6 + cfg.moodTopOffset + Math.round(3.0f * HudMoodRenderer.moodOffset);

        float pulse = 0.65f + 0.35f * Mth.sin(nowMs * 0.008f);

        // 1. 极黑黑化版黑警旗帜本体（必须在 blitSprite 紧前开启混合，且不受深度缓冲裁剪）
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.setShaderColor(0.08f, 0.06f, 0.07f, 1.0f);
        g.blitSprite(BLACK_POLICE_FLAG, fx, fy, FLAG_W, FLAG_H);
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();

        // 2. 漆黑剪影中若隐若现的两点暗血余烬微光（强化“黑化”质感）
        int eyeA = Math.round(95 + 70 * pulse);
        int eyeCol = (eyeA << 24) | 0x8F101A;
        g.fill(RenderType.guiOverlay(), fx + 4, fy + 6, fx + 6, fy + 8, eyeCol);
        g.fill(RenderType.guiOverlay(), fx + 8, fy + 6, fx + 10, fy + 8, eyeCol);

        // 3. 从黑化旗帜缓缓升腾的黑雾丝缕与偶发暗红余烬
        for (int i = 0; i < 8; i++) {
            float phase = ((nowMs * (0.00075f + (i % 3) * 0.00022f)) + i * 0.41f) % 1.0f;
            float driftX = Mth.sin(phase * 5.0f + i * 2.1f) * 3.0f;
            float riseY = -phase * 14.0f;
            int px = fx + 2 + (i * 3) % (FLAG_W - 3) + Math.round(driftX);
            int py = fy + 2 + Math.round(riseY);
            int a = Math.round(165 * (1.0f - phase));
            if (a <= 8) continue;
            int rgb = (i % 4 == 0) ? 0x6B0F18 : 0x0B0709;
            int sz = (i % 3 == 0) ? 2 : 1;
            g.fill(RenderType.guiOverlay(), px, py, px + sz, py + sz, (a << 24) | rgb);
        }
    }

    // ==================== 2. 黑警本人：左上角旗帜中弹 → 燃烧殆尽 → 变为黑警旗 ====================

    private static void renderSelfFlagBurnAnimation(GuiGraphics g, Minecraft mc, long elapsed) {
        var cfg = SREClientConfig.instance();
        int baseX = 5 + cfg.moodLeftOffset;
        int baseY = 6 + cfg.moodTopOffset + Math.round(3.0f * HudMoodRenderer.moodOffset);

        // 命中瞬间播放警徽击穿碎裂与燃火音效（替代原先铁砧声）
        if (elapsed >= SELF_IMPACT_MS && !impactSoundPlayed) {
            impactSoundPlayed = true;
            if (mc.getSoundManager() != null) {
                mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.SHIELD_BREAK, 0.78f, 0.62f));
                mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.FIRECHARGE_USE, 0.92f, 0.82f));
            }
        }

        // 命中后短暂震颤
        int shakeX = 0;
        int shakeY = 0;
        if (elapsed >= SELF_IMPACT_MS && elapsed < SELF_IMPACT_MS + 220L) {
            float decay = 1.0f - (elapsed - SELF_IMPACT_MS) / 220.0f;
            shakeX = Math.round(Mth.sin(elapsed * 0.13f) * 3.0f * decay);
            shakeY = Math.round(Mth.cos(elapsed * 0.17f) * 2.0f * decay);
        }

        int fx = baseX + shakeX;
        int fy = baseY + shakeY;

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        // ---- 阶段 A：子弹飞来并击中蓝色警察旗帜 (0 ~ 320ms) ----
        if (elapsed < SELF_BURN_START_MS) {
            g.blitSprite(BLUE_POLICE_FLAG, fx, fy, FLAG_W, FLAG_H);

            if (elapsed <= SELF_IMPACT_MS) {
                // 子弹从右侧疾驰射向旗帜中心
                float flyT = Mth.clamp(elapsed / (float) SELF_IMPACT_MS, 0.0f, 1.0f);
                float eased = flyT * flyT; // 加速逼近冲击感
                int bulletX = Math.round(Mth.lerp(eased, baseX + 124, baseX + 6));
                int bulletY = baseY + 8;

                // 弹道尾迹（白金→暖橙渐隐）
                for (int t = 1; t <= 12; t++) {
                    int tx = bulletX + 5 + t * 3;
                    int ta = Math.max(12, 210 - t * 17);
                    int col = (ta << 24) | (t < 4 ? 0xFFF2B8 : 0xFF8B2E);
                    g.fill(tx, bulletY, tx + 3, bulletY + 2, col);
                }
                // 黄铜弹头
                g.fill(bulletX, bulletY - 1, bulletX + 6, bulletY + 3, 0xFF3A2410);
                g.fill(bulletX + 1, bulletY, bulletX + 5, bulletY + 2, 0xFFFFD86B);
                g.fill(bulletX, bulletY, bulletX + 2, bulletY + 2, 0xFFFFFFFF);
            } else {
                // 刚命中：灼热弹孔 + 爆炸闪光
                drawBulletHoleAndImpact(g, fx + 7, fy + 8, elapsed - SELF_IMPACT_MS);
            }
            return;
        }

        // ---- 阶段 B：火焰自弹孔蔓延，蓝色警察旗帜燃烧殆尽 (320 ~ 1520ms) ----
        if (elapsed < SELF_BURN_END_MS) {
            float burnT = Mth.clamp((elapsed - SELF_BURN_START_MS) / (float) (SELF_BURN_END_MS - SELF_BURN_START_MS), 0f, 1f);
            float easedBurn = burnT * burnT * (3.0f - 2.0f * burnT);
            int remainingH = Math.max(0, Math.round(FLAG_H * (1.0f - easedBurn)));

            // 1. 裁剪绘制尚未烧尽的上半截蓝色警察旗帜
            if (remainingH > 0) {
                g.enableScissor(fx - 1, fy - 1, fx + FLAG_W + 1, fy + remainingH);
                g.blitSprite(BLUE_POLICE_FLAG, fx, fy, FLAG_W, FLAG_H);
                // 弹孔仍在未烧尽区域时保留弹孔
                if (remainingH > 8) {
                    g.fill(fx + 5, fy + 6, fx + 9, fy + 10, 0xEE180A08);
                    g.fill(fx + 6, fy + 7, fx + 8, fy + 9, 0xFFFF6A1A);
                }
                g.disableScissor();
            }

            // 2. 燃烧焦边与跳动烈焰
            int burnLineY = fy + remainingH;
            float fireIntensity = burnT < 0.85f ? 1.0f : Mth.clamp((1.0f - burnT) / 0.15f, 0f, 1f);
            if (fireIntensity > 0.02f) {
                // 焦黑炭化边
                if (remainingH > 1) {
                    int scorchA = Math.round(215 * fireIntensity);
                    g.fill(fx, Math.max(fy, burnLineY - 2), fx + FLAG_W, burnLineY + 1, (scorchA << 24) | 0x1A0C0A);
                }
                // 锯齿状跳动火舌
                for (int px = 0; px < FLAG_W; px += 2) {
                    float wave = 0.5f + 0.5f * Mth.sin(elapsed * 0.032f + px * 1.4f);
                    int flameH = Math.max(2, Math.round((3.0f + wave * 6.5f) * fireIntensity));
                    int topY = burnLineY - flameH;
                    int coreA = Math.round(235 * fireIntensity);
                    int midA = Math.round(210 * fireIntensity);
                    // 外焰深红
                    g.fill(fx + px, topY, fx + px + 2, burnLineY + 1, (midA << 24) | 0xD92B16);
                    // 中焰橙黄
                    g.fill(fx + px, topY + 2, fx + px + 2, burnLineY + 1, (coreA << 24) | 0xFF8C1F);
                    // 内焰白炽
                    if (flameH >= 4) {
                        g.fill(fx + px, burnLineY - 2, fx + px + 2, burnLineY, (coreA << 24) | 0xFFF5B8);
                    }
                }
            }

            // 3. 命中火花残影（前 240ms）
            if (elapsed - SELF_IMPACT_MS < 280L) {
                drawBulletHoleAndImpact(g, fx + 7, fy + 8, elapsed - SELF_IMPACT_MS);
            }

            // 4. 飘散的火星与灰烬粒子
            renderBurnEmbers(g, baseX + 7, burnLineY, elapsed - SELF_BURN_START_MS, fireIntensity);
            return;
        }

        // ---- 阶段 C：黑警旗帜浴火显现并落位 (1520 ~ 2250ms) ----
        float emergeT = Mth.clamp((elapsed - SELF_BURN_END_MS) / (float) (SELF_FLAG_TOTAL_MS - SELF_BURN_END_MS), 0f, 1f);
        float popScale = 1.0f + (1.0f - easeOutCubic(emergeT)) * 0.38f;
        float alpha = Mth.clamp(emergeT * 2.2f, 0f, 1f);

        // 红蓝警灯暗光晕
        if (emergeT < 0.85f) {
            float glowFade = (1.0f - emergeT / 0.85f);
            int ga = Math.round(135 * glowFade);
            g.fill(baseX - 3, baseY - 2, baseX + FLAG_W / 2, baseY + FLAG_H + 2, (ga << 24) | 0xC92434);
            g.fill(baseX + FLAG_W / 2, baseY - 2, baseX + FLAG_W + 3, baseY + FLAG_H + 2, (ga << 24) | 0x1F56B8);
        }

        g.pose().pushPose();
        g.pose().translate(baseX + FLAG_W / 2.0f, baseY + FLAG_H / 2.0f, 0);
        g.pose().scale(popScale, popScale, 1.0f);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, alpha);
        g.blitSprite(BLACK_POLICE_FLAG, -FLAG_W / 2, -FLAG_H / 2, FLAG_W, FLAG_H);
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        RenderSystem.disableBlend();
        g.pose().popPose();

        // 余烬消散
        if (emergeT < 0.7f) {
            renderBurnEmbers(g, baseX + 7, baseY + 6, elapsed - SELF_BURN_START_MS, 1.0f - emergeT / 0.7f);
        }
    }

    private static void drawBulletHoleAndImpact(GuiGraphics g, int cx, int cy, long sinceImpactMs) {
        float t = Mth.clamp(sinceImpactMs / 260.0f, 0.0f, 1.0f);
        float inv = 1.0f - t;

        // 焦黑弹孔
        g.fill(cx - 2, cy - 2, cx + 2, cy + 2, 0xEE140808);
        g.fill(cx - 1, cy - 1, cx + 1, cy + 1, 0xFFFFB240);

        // 冲击闪光环
        int flashA = Math.round(230 * inv * inv);
        if (flashA > 6) {
            int r = Math.round(2 + t * 14);
            g.fill(cx - r, cy - 1, cx + r + 1, cy + 1, (flashA << 24) | 0xFFF3C4);
            g.fill(cx - 1, cy - r, cx + 1, cy + r + 1, (flashA << 24) | 0xFFF3C4);
        }

        // 12 颗飞溅金属火花
        for (int i = 0; i < 12; i++) {
            float angle = i * (Mth.TWO_PI / 12.0f) + 0.25f;
            float dist = (3.0f + (i % 3) * 2.5f) + t * (16.0f + (i % 4) * 5.0f);
            int sx = cx + Math.round(Mth.cos(angle) * dist);
            int sy = cy + Math.round(Mth.sin(angle) * dist + t * t * 6.0f);
            int sa = Math.round(240 * inv);
            int col = (sa << 24) | (i % 2 == 0 ? 0xFFFFD466 : 0xFFFF6820);
            g.fill(sx, sy, sx + 2, sy + 2, col);
        }
    }

    private static void renderBurnEmbers(GuiGraphics g, int cx, int cy, long burnElapsedMs, float intensity) {
        if (intensity <= 0.02f) return;
        for (int i = 0; i < 22; i++) {
            float phase = ((burnElapsedMs * (0.0014f + (i % 5) * 0.00035f)) + i * 0.37f) % 1.0f;
            float driftX = Mth.sin(phase * 6.2f + i * 1.9f) * (5.0f + (i % 4) * 2.5f) + phase * 8.0f;
            float riseY = -phase * (22.0f + (i % 5) * 6.0f);
            int px = cx + Math.round(driftX) - 3 + (i % 7);
            int py = cy + Math.round(riseY);
            float lifeAlpha = (1.0f - phase) * intensity;
            int a = Math.round(220 * lifeAlpha);
            if (a <= 8) continue;
            int rgb = (i % 4 == 0) ? 0x332826 : (i % 3 == 0 ? 0xFFE378 : 0xFF5A1F);
            int sz = (i % 5 == 0) ? 2 : 1;
            g.fill(px, py, px + sz, py + sz, (a << 24) | rgb);
        }
    }

    // ==================== 3. 全员可见（含黑警）：黑警诞生一体化电影级横幅演出 ====================

    private static void renderBannerAnimation(GuiGraphics g, Minecraft mc, int screenW, long elapsed, boolean isSelf) {
        // 多阶段黑警诞生电影级音效序列（严格卡点横幅渐入：落地弹跳 → 黑化冲击 → 左轮上膛与深沉钟鸣）
        if (mc.getSoundManager() != null) {
            if (bannerSoundStage < 1 && elapsed >= 135L) {
                bannerSoundStage = 1;
                // Stage 1 (135ms)：警徽落地后的细碎二次弹跳 + 信任碎裂感
                mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.CHAIN_STEP, 1.85f, 0.56f));
                mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.GLASS_BREAK, 0.72f, 0.26f));
            }
            if (bannerSoundStage < 2 && elapsed >= 280L) {
                bannerSoundStage = 2;
                // Stage 2 (280ms)：右侧黑警旗沉重落定 → 低频重压心跳 + 暗黑堕落涌流
                mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.WARDEN_HEARTBEAT, 0.74f, 0.86f));
                mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(), 0.62f, 0.52f));
            }
            if (bannerSoundStage < 3 && elapsed >= 520L) {
                bannerSoundStage = 3;
                // Stage 3 (520ms)：「黑警产生，源自不公」浮现 → 冰冷左轮击锤上膛咔哒声 + 幽暗回荡钟鸣
                mc.getSoundManager().play(SimpleSoundInstance.forUI(TMMSounds.ITEM_REVOLVER_CLICK, 0.86f, 0.80f));
                mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BELL_RESONATE, 0.52f, 0.42f));
            }
        }

        // ---- 阶段时间曲线：渐入（0~760ms） / 存续 / 烬灭收束消失（最后 780ms） ----
        long exitStartMs = Math.max(800L, bannerTotalMs - BANNER_EXIT_MS);
        float exitT = elapsed > exitStartMs
                ? Mth.clamp((elapsed - exitStartMs) / (float) BANNER_EXIT_MS, 0.0f, 1.0f)
                : 0.0f;

        // 1) 背景丝带展开与收拢（先从中心横向斩裂展开，结束时向中心合拢熄灭）
        float bgOpenT = easeOutExpo(Mth.clamp(elapsed / 380.0f, 0.0f, 1.0f));
        float bgCloseT = exitT <= 0.20f ? 1.0f
                : 1.0f - easeInCubic(Mth.clamp((exitT - 0.20f) / 0.80f, 0.0f, 1.0f));
        float ribbonScaleX = Math.min(bgOpenT, bgCloseT);
        float ribbonAlpha = Mth.clamp(elapsed / 220.0f, 0.0f, 1.0f) * bgCloseT;
        if (ribbonAlpha <= 0.01f || ribbonScaleX <= 0.01f) {
            return;
        }

        // 2) 文字与旗帜各自错峰渐入，退出时先于背景柔和飘散
        float contentExitFade = exitT <= 0.0f ? 1.0f : (1.0f - easeInQuad(Mth.clamp(exitT / 0.68f, 0.0f, 1.0f)));
        float titleIn = easeOutCubic(Mth.clamp((elapsed - 110L) / 340.0f, 0.0f, 1.0f));
        float titleAlpha = titleIn * contentExitFade;
        float flagIn = easeOutBack(Mth.clamp((elapsed - 190L) / 400.0f, 0.0f, 1.0f));
        float flagAlpha = Mth.clamp((elapsed - 170L) / 260.0f, 0.0f, 1.0f) * contentExitFade;
        float subIn = easeOutCubic(Mth.clamp((elapsed - 360L) / 360.0f, 0.0f, 1.0f));
        float subAlpha = subIn * contentExitFade;

        // 铁砧落地前 160ms 轻微震颤
        float shakeX = 0.0f;
        float shakeY = 0.0f;
        if (elapsed < 160L) {
            float decay = 1.0f - elapsed / 160.0f;
            shakeX = Mth.sin(elapsed * 0.17f) * 2.2f * decay;
            shakeY = Mth.cos(elapsed * 0.22f) * 1.5f * decay;
        }

        // 位置：因上方旧广播已并入本横幅，可紧贴顶部计时器下方优雅居中（仍自动避让其他并存广播/状态条）
        int broadcastBottom = BroadcasterHud.getOccupiedBottomY();
        int statusBottom = StatusBarHUD.getInstance().getOccupiedBottomEdge();
        int topY = Math.max(22, Math.max(broadcastBottom + 4, statusBottom + 4)) + Math.round(shakeY);

        float cx = screenW / 2.0f + shakeX;
        float ribbonHalfW = 132.0f * ribbonScaleX;
        float ribbonH = 68.0f;
        float topYf = (float) topY;

        Matrix4f matrix = g.pose().last().pose();

        // ---- 1. 两侧平滑羽化的黑曜石暗色电影级丝带（左带极淡警蓝余韵 → 右侵蚀为深罪猩红，彻底告别死板方框） ----
        drawFeatheredRibbon(matrix, cx, topYf, ribbonHalfW, ribbonH, ribbonAlpha);

        // ---- 2. 顶部与底部红蓝双色警灯羽化细饰线（左冷警蓝 / 中央暗金徽光 / 右堕落猩红） ----
        float sirenShift = 0.5f + 0.5f * Mth.sin(elapsed * 0.008f);
        drawDualToneFeatheredLine(matrix, cx, topYf, ribbonHalfW, 1.2f, ribbonAlpha, sirenShift);
        drawDualToneFeatheredLine(matrix, cx, topYf + ribbonH - 1.2f, ribbonHalfW * 0.94f, 1.0f, ribbonAlpha * 0.82f, 1.0f - sirenShift);

        // 底部极细剩余时间暗红收缩微线（仅在存续期间隐约提示剩余存在时间）
        if (exitT <= 0.0f && elapsed > 380L) {
            float lifeRemain = Mth.clamp(1.0f - ((elapsed - 380L) / (float) Math.max(1L, exitStartMs - 380L)), 0.0f, 1.0f);
            float lifeHalfW = ribbonHalfW * 0.52f * lifeRemain;
            if (lifeHalfW > 1.0f) {
                drawFeatheredLine(matrix, cx, topYf + ribbonH - 2.2f, lifeHalfW, 0.9f,
                        0.88f, 0.22f, 0.28f, 0.55f * ribbonAlpha);
            }
        }

        // 展开瞬间中央警徽落地的冷金斩裂闪光（0 ~ 280ms）
        if (elapsed < 280L) {
            float flash = 1.0f - (elapsed / 280.0f);
            float flashSq = flash * flash;
            drawFeatheredLine(matrix, cx, topYf + ribbonH * 0.5f, 118.0f * (1.0f - flash * 0.35f), 2.4f,
                    1.00f, 0.90f, 0.68f, 0.68f * flashSq);
            drawRadialGlow(matrix, cx, topYf + ribbonH * 0.5f, 22.0f + (1.0f - flash) * 28.0f,
                    1.00f, 0.85f, 0.55f, 0.36f * flashSq);
        }

        // ---- 3. 顶部主标题：居中「——传来了警徽落地的声音！——」（警徽暗金高光 + 淡入轻滑落） ----
        if (titleAlpha > 0.02f) {
            float titleOffsetY = (1.0f - titleIn) * -5.0f - exitT * 4.0f;
            int ty = Math.round(topYf + 6.0f + titleOffsetY);
            String coreTitle = "传来了警徽落地的声音！";
            String dash = "——";
            int coreW = mc.font.width(coreTitle);
            int dashW = mc.font.width(dash);
            int gap = 3;
            int totalW = dashW + gap + coreW + gap + dashW;
            int startX = Math.round(cx - totalW / 2.0f);

            int titleA = Math.round(250 * titleAlpha);
            int dashA = Math.round(195 * titleAlpha);
            int dashDrift = Math.round((1.0f - titleIn) * 8.0f + exitT * 10.0f);

            // 左右破折号略带古铜警徽暗金并随渐入/淡出轻微分合
            g.drawString(mc.font, dash, startX - dashDrift, ty, (dashA << 24) | 0xC69348, true);
            g.drawString(mc.font, coreTitle, startX + dashW + gap, ty, (titleA << 24) | 0xF7DC8C, true);
            g.drawString(mc.font, dash, startX + dashW + gap + coreW + gap + dashDrift, ty, (dashA << 24) | 0xC69348, true);

            // 标题正下方极轻暗金星点分割
            float sepHalfW = (coreW * 0.46f) * titleIn * contentExitFade;
            if (sepHalfW > 2.0f) {
                drawFeatheredLine(matrix, cx, ty + 10.5f, sepHalfW, 0.7f, 0.86f, 0.64f, 0.34f, 0.36f * titleAlpha);
            }
        }

        // ---- 4. 中央对峙主视觉：【蓝警旗  >>>  黑警旗】（柔和径向光晕取代丑陋实心方块） ----
        float stageCenterY = topYf + 33.5f - exitT * 2.0f;
        float flagScale = 1.45f;
        float drawW = FLAG_W * flagScale;
        float drawH = FLAG_H * flagScale;
        float slideOffset = (1.0f - flagIn) * 14.0f + exitT * 9.0f;
        float leftCenterX = cx - 48.0f + slideOffset;
        float rightCenterX = cx + 48.0f - slideOffset;

        // 4.1 柔和圆形径向光晕（无任何生硬方框边！）
        if (flagAlpha > 0.02f) {
            // 左侧：冷峻警蓝柔光晕（随侵蚀略显黯淡）
            float blueDim = 0.78f + 0.22f * Mth.sin(elapsed * 0.006f);
            drawRadialGlow(matrix, leftCenterX, stageCenterY, 21.0f,
                    0.18f, 0.50f, 0.94f, 0.34f * flagAlpha * blueDim);

            // 右侧：黑警专属红蓝双侧警灯呼吸柔光晕（左猩红、右深警蓝交错脉动）
            float redBeat = 0.65f + 0.35f * Mth.sin(elapsed * 0.014f);
            float blueBeat = 0.65f + 0.35f * Mth.sin(elapsed * 0.014f + Mth.PI);
            drawRadialGlow(matrix, rightCenterX - 5.5f, stageCenterY, 22.0f,
                    0.86f, 0.14f, 0.22f, 0.44f * flagAlpha * redBeat);
            drawRadialGlow(matrix, rightCenterX + 5.5f, stageCenterY, 20.0f,
                    0.15f, 0.38f, 0.88f, 0.34f * flagAlpha * blueBeat);

            // 右侧黑警旗落位瞬间暗红冲击波纹（190 ~ 620ms）
            if (elapsed >= 190L && elapsed < 620L) {
                float ringT = (elapsed - 190L) / 430.0f;
                float ringR = 8.0f + easeOutCubic(ringT) * 20.0f;
                float ringA = (1.0f - ringT) * (1.0f - ringT) * 0.62f * flagAlpha;
                drawThinRing(matrix, rightCenterX, stageCenterY, ringR - 1.2f, ringR,
                        0.92f, 0.20f, 0.26f, ringA);
            }

            // 4.2 绘制双旗本体（右侧黑警旗入场带轻微沉重落位缩放）
            float rightEntryScale = flagScale * (1.0f + Math.max(0.0f, 1.0f - Mth.clamp((elapsed - 190L) / 300.0f, 0.0f, 1.0f)) * 0.18f);

            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableDepthTest();
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, flagAlpha);

            g.pose().pushPose();
            g.pose().translate(leftCenterX - drawW * 0.5f, stageCenterY - drawH * 0.5f, 0.0f);
            g.pose().scale(flagScale, flagScale, 1.0f);
            g.blitSprite(BLUE_POLICE_FLAG, 0, 0, FLAG_W, FLAG_H);
            g.pose().popPose();

            float rw = FLAG_W * rightEntryScale;
            float rh = FLAG_H * rightEntryScale;
            g.pose().pushPose();
            g.pose().translate(rightCenterX - rw * 0.5f, stageCenterY - rh * 0.5f, 0.0f);
            g.pose().scale(rightEntryScale, rightEntryScale, 1.0f);
            g.blitSprite(BLACK_POLICE_FLAG, 0, 0, FLAG_W, FLAG_H);
            g.pose().popPose();

            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
            RenderSystem.enableDepthTest();
            RenderSystem.disableBlend();

            // 4.3 中央「>>>」流光转化箭头（平滑矢量尖括弧 + 1→2→3 递进流光 + 侵蚀微粒线）
            drawFeatheredLine(matrix, cx, stageCenterY, 27.0f * ribbonScaleX, 0.8f,
                    0.78f, 0.18f, 0.26f, 0.30f * flagAlpha);

            int litCount = 3;
            float surgePulse = 0.0f;
            float stepBlend = 1.0f;
            if (elapsed < CYCLE_START_MS) {
                litCount = 1;
                stepBlend = Mth.clamp((elapsed - 260L) / 260.0f, 0.0f, 1.0f);
            } else if (elapsed < exitStartMs) {
                long local = (elapsed - CYCLE_START_MS) % CYCLE_DURATION_MS;
                if (local < 250L) {
                    litCount = 1;
                    stepBlend = easeOutCubic(Mth.clamp(local / 120.0f, 0.0f, 1.0f));
                } else if (local < 500L) {
                    litCount = 2;
                    stepBlend = easeOutCubic(Mth.clamp((local - 250L) / 120.0f, 0.0f, 1.0f));
                } else {
                    litCount = 3;
                    stepBlend = easeOutCubic(Mth.clamp((local - 500L) / 110.0f, 0.0f, 1.0f));
                    surgePulse = 1.0f - Mth.clamp((local - 500L) / 340.0f, 0.0f, 1.0f);
                }
            } else {
                litCount = 3;
            }

            float spacing = 12.0f;
            float startArrowX = cx - spacing;
            for (int i = 0; i < 3; i++) {
                boolean lit = i < litCount;
                boolean isLead = (i == litCount - 1);
                float arrowAlpha = lit ? (isLead ? stepBlend : 1.0f) * flagAlpha : 0.18f * flagAlpha;
                float pushX = (lit && litCount == 3) ? surgePulse * 2.2f : 0.0f;
                float ax = startArrowX + i * spacing + pushX;

                if (lit && arrowAlpha > 0.02f) {
                    // 暗红流光底晕 + 锐利矢量箭头主体（领头箭头呈炽金白，后继呈猩红）
                    drawRadialGlow(matrix, ax, stageCenterY, 7.5f + surgePulse * 2.0f,
                            0.92f, 0.16f, 0.24f, (0.32f + 0.22f * surgePulse) * arrowAlpha);
                    drawSmoothChevron(matrix, ax - 0.8f, stageCenterY, 5.2f, 5.8f, 2.3f,
                            0.85f, 0.14f, 0.22f, 0.65f * arrowAlpha);
                    if (isLead) {
                        drawSmoothChevron(matrix, ax, stageCenterY, 4.8f, 5.4f, 1.85f,
                                1.00f, 0.93f, 0.76f, arrowAlpha);
                    } else {
                        drawSmoothChevron(matrix, ax, stageCenterY, 4.8f, 5.4f, 1.85f,
                                0.98f, 0.30f, 0.36f, arrowAlpha);
                    }
                } else {
                    drawSmoothChevron(matrix, ax, stageCenterY, 4.6f, 5.1f, 1.5f,
                            0.46f, 0.32f, 0.38f, arrowAlpha);
                }
            }

            // 4.4 持续漂浮的暗红余烬与侵蚀微粒（从蓝旗流向黑警旗 + 黑警旗周围缓缓升腾）
            renderBannerEmbers(g, cx, leftCenterX, rightCenterX, stageCenterY, elapsed, flagAlpha, exitT);
        }

        // ---- 5. 底部副标题：居中「黑警产生，源自不公」 ----
        if (subAlpha > 0.02f) {
            float subOffsetY = (1.0f - subIn) * 4.0f + exitT * 3.0f;
            int sy = Math.round(topYf + 53.0f + subOffsetY);
            String subtitle = "黑警产生，源自不公";
            int subW = mc.font.width(subtitle);
            int subA = Math.round(235 * subAlpha);

            // 左右极细暗红装饰短线
            float wingLen = 14.0f * subIn * contentExitFade;
            if (wingLen > 1.5f) {
                drawFeatheredLine(matrix, cx - subW * 0.5f - 10.0f, sy + 4.0f, wingLen * 0.5f, 0.8f,
                        0.76f, 0.20f, 0.28f, 0.58f * subAlpha);
                drawFeatheredLine(matrix, cx + subW * 0.5f + 10.0f, sy + 4.0f, wingLen * 0.5f, 0.8f,
                        0.76f, 0.20f, 0.28f, 0.58f * subAlpha);
            }
            g.drawCenteredString(mc.font, subtitle, Math.round(cx), sy, (subA << 24) | 0xE6CFD2);
        }
    }

    /** 绘制横幅内的流动侵蚀粒子与退场烬灭火星 */
    private static void renderBannerEmbers(GuiGraphics g, float cx, float leftX, float rightX,
            float centerY, long elapsed, float alpha, float exitT) {
        // 1) 从左蓝旗流向右黑警旗的 6 颗微小侵蚀火星
        for (int i = 0; i < 6; i++) {
            float phase = ((elapsed * (0.00085f + (i % 3) * 0.00018f)) + i * 0.31f) % 1.0f;
            float px = Mth.lerp(phase, leftX + 12.0f, rightX - 10.0f);
            float py = centerY + Mth.sin(phase * Mth.TWO_PI + i * 1.7f) * (3.5f + (i % 3) * 1.6f);
            float env = Mth.sin(phase * Mth.PI);
            int a = Math.round(185 * env * alpha);
            if (a <= 8) continue;
            int rgb = phase < 0.38f ? 0x4E94FF : (i % 2 == 0 ? 0xFF4754 : 0xF5D480);
            g.fill(RenderType.guiOverlay(), Math.round(px), Math.round(py),
                    Math.round(px) + 1, Math.round(py) + 1, (a << 24) | rgb);
        }
        // 2) 右侧黑警旗周围缓慢升腾的暗红余烬（退场时数量与飘散幅度加剧，营造烬灭消失感）
        int count = exitT > 0.01f ? 14 : 7;
        for (int i = 0; i < count; i++) {
            float phase = ((elapsed * (0.00095f + (i % 4) * 0.00022f)) + i * 0.27f) % 1.0f;
            float baseX = (exitT > 0.01f && i >= 7)
                    ? (cx + ((i - 10) * 18.0f))
                    : (rightX + ((i % 5) - 2) * 5.0f);
            float driftX = Mth.sin(phase * 5.5f + i * 2.1f) * (3.0f + exitT * 6.0f);
            float riseY = -phase * (15.0f + exitT * 14.0f) + 8.0f;
            int px = Math.round(baseX + driftX);
            int py = Math.round(centerY + riseY);
            float baseAlpha = exitT > 0.01f ? (1.0f - exitT * 0.85f) : alpha;
            int a = Math.round(190 * (1.0f - phase) * baseAlpha);
            if (a <= 8) continue;
            int rgb = (i % 3 == 0) ? 0xF2B866 : (i % 2 == 0 ? 0xD92B38 : 0x2A1A20);
            int sz = (i % 4 == 0) ? 2 : 1;
            g.fill(RenderType.guiOverlay(), px, py, px + sz, py + sz, (a << 24) | rgb);
        }
    }

    /** 绘制两侧羽化透明、左冷警蓝→中黑曜石→右深暗红渐变过渡的电影级丝带底板 */
    private static void drawFeatheredRibbon(Matrix4f matrix, float cx, float topY, float halfW, float h, float alpha) {
        if (alpha <= 0.005f || halfW <= 1.0f) return;
        float feather = Math.min(44.0f, halfW * 0.36f);
        float x0 = cx - halfW;
        float x1 = cx - halfW + feather;
        float x2 = cx;
        float x3 = cx + halfW - feather;
        float x4 = cx + halfW;
        float y0 = topY;
        float y1 = topY + h;

        float coreA = 0.80f * alpha;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        // 左羽化段：透明 -> 极深蓝黑
        quadHGrad(bb, matrix, x0, x1, y0, y1, 0.03f, 0.05f, 0.10f, 0.0f, 0.03f, 0.05f, 0.10f, coreA);
        // 左内段：极深蓝黑 -> 中央黑曜石
        quadHGrad(bb, matrix, x1, x2, y0, y1, 0.03f, 0.05f, 0.10f, coreA, 0.04f, 0.03f, 0.05f, coreA * 1.04f);
        // 右内段：中央黑曜石 -> 极深罪血黑
        quadHGrad(bb, matrix, x2, x3, y0, y1, 0.04f, 0.03f, 0.05f, coreA * 1.04f, 0.10f, 0.03f, 0.05f, coreA);
        // 右羽化段：极深罪血黑 -> 透明
        quadHGrad(bb, matrix, x3, x4, y0, y1, 0.10f, 0.03f, 0.05f, coreA, 0.10f, 0.03f, 0.05f, 0.0f);

        MeshData mesh = bb.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }

    /** 绘制左冷警蓝、中央暖暗金、右罪血猩红的羽化水平细线 */
    private static void drawDualToneFeatheredLine(Matrix4f matrix, float cx, float y, float halfW,
            float thickness, float alpha, float glintPhase) {
        if (alpha <= 0.005f || halfW <= 1.0f) return;
        float x0 = cx - halfW;
        float x1 = cx - halfW * 0.45f;
        float x2 = cx;
        float x3 = cx + halfW * 0.45f;
        float x4 = cx + halfW;
        float y0 = y;
        float y1 = y + thickness;

        float aMid = 0.85f * alpha;
        float aCenter = (0.85f + 0.15f * glintPhase) * alpha;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        quadHGrad(bb, matrix, x0, x1, y0, y1, 0.22f, 0.56f, 0.96f, 0.0f, 0.24f, 0.56f, 0.94f, aMid);
        quadHGrad(bb, matrix, x1, x2, y0, y1, 0.24f, 0.56f, 0.94f, aMid, 0.94f, 0.78f, 0.44f, aCenter);
        quadHGrad(bb, matrix, x2, x3, y0, y1, 0.94f, 0.78f, 0.44f, aCenter, 0.86f, 0.18f, 0.26f, aMid);
        quadHGrad(bb, matrix, x3, x4, y0, y1, 0.86f, 0.18f, 0.26f, aMid, 0.86f, 0.18f, 0.26f, 0.0f);

        MeshData mesh = bb.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }

    /** 绘制两端羽化渐隐的单色水平细线 */
    private static void drawFeatheredLine(Matrix4f matrix, float cx, float cy, float halfW, float thickness,
            float r, float gr, float b, float a) {
        if (a <= 0.005f || halfW <= 0.5f) return;
        float y0 = cy - thickness * 0.5f;
        float y1 = cy + thickness * 0.5f;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        quadHGrad(bb, matrix, cx - halfW, cx, y0, y1, r, gr, b, 0.0f, r, gr, b, a);
        quadHGrad(bb, matrix, cx, cx + halfW, y0, y1, r, gr, b, a, r, gr, b, 0.0f);
        MeshData mesh = bb.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }

    private static void quadHGrad(BufferBuilder bb, Matrix4f matrix, float x0, float x1, float y0, float y1,
            float r0, float g0, float b0, float a0, float r1, float g1, float b1, float a1) {
        bb.addVertex(matrix, x0, y0, 0.0f).setColor(r0, g0, b0, a0);
        bb.addVertex(matrix, x0, y1, 0.0f).setColor(r0, g0, b0, a0);
        bb.addVertex(matrix, x1, y1, 0.0f).setColor(r1, g1, b1, a1);
        bb.addVertex(matrix, x1, y0, 0.0f).setColor(r1, g1, b1, a1);
    }

    /** 绘制平滑径向柔光圆晕（中心亮、边缘完全羽化至透明，无任何生硬方框感） */
    private static void drawRadialGlow(Matrix4f matrix, float ox, float oy, float radius,
            float r, float gr, float b, float centerAlpha) {
        if (centerAlpha <= 0.005f || radius <= 0.2f) return;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLE_FAN, DefaultVertexFormat.POSITION_COLOR);
        bb.addVertex(matrix, ox, oy, 0.0f).setColor(r, gr, b, centerAlpha);
        int segs = 32;
        for (int i = 0; i <= segs; i++) {
            float angle = (i / (float) segs) * Mth.TWO_PI;
            bb.addVertex(matrix, ox + Mth.cos(angle) * radius, oy + Mth.sin(angle) * radius, 0.0f)
                    .setColor(r, gr, b, 0.0f);
        }
        MeshData mesh = bb.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }

    /** 绘制平滑冲击波细圆环 */
    private static void drawThinRing(Matrix4f matrix, float ox, float oy, float innerR, float outerR,
            float r, float gr, float b, float a) {
        if (a <= 0.005f || outerR <= 0.2f) return;
        float inR = Math.max(0.0f, innerR);
        int segs = 36;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLE_STRIP, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i <= segs; i++) {
            float angle = (i / (float) segs) * Mth.TWO_PI;
            float cos = Mth.cos(angle);
            float sin = Mth.sin(angle);
            bb.addVertex(matrix, ox + cos * outerR, oy + sin * outerR, 0.0f).setColor(r, gr, b, a);
            bb.addVertex(matrix, ox + cos * inR, oy + sin * inR, 0.0f).setColor(r, gr, b, a);
        }
        MeshData mesh = bb.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }

    /** 绘制锐利的矢量右指尖括号 '>'（双臂斜切，无锯齿台阶感） */
    private static void drawSmoothChevron(Matrix4f matrix, float cx, float cy, float halfW, float halfH,
            float stroke, float r, float gr, float b, float a) {
        if (a <= 0.005f) return;
        float xLeft = cx - halfW * 0.55f;
        float xTip = cx + halfW * 0.65f;
        float yTop = cy - halfH;
        float yBot = cy + halfH;

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        // 上臂
        bb.addVertex(matrix, xLeft, yTop, 0.0f).setColor(r, gr, b, a);
        bb.addVertex(matrix, xLeft + stroke, yTop, 0.0f).setColor(r, gr, b, a);
        bb.addVertex(matrix, xTip + stroke * 0.55f, cy, 0.0f).setColor(r, gr, b, a);
        bb.addVertex(matrix, xTip - stroke * 0.55f, cy, 0.0f).setColor(r, gr, b, a);
        // 下臂
        bb.addVertex(matrix, xTip - stroke * 0.55f, cy, 0.0f).setColor(r, gr, b, a);
        bb.addVertex(matrix, xTip + stroke * 0.55f, cy, 0.0f).setColor(r, gr, b, a);
        bb.addVertex(matrix, xLeft + stroke, yBot, 0.0f).setColor(r, gr, b, a);
        bb.addVertex(matrix, xLeft, yBot, 0.0f).setColor(r, gr, b, a);

        MeshData mesh = bb.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }

    private static float easeOutCubic(float t) {
        float inv = 1.0f - Mth.clamp(t, 0.0f, 1.0f);
        return 1.0f - inv * inv * inv;
    }

    private static float easeOutExpo(float t) {
        float clamped = Mth.clamp(t, 0.0f, 1.0f);
        return clamped >= 1.0f ? 1.0f : 1.0f - (float) Math.pow(2.0, -10.0 * clamped);
    }

    private static float easeOutBack(float t) {
        float c1 = 1.45f;
        float c3 = c1 + 1.0f;
        float x = Mth.clamp(t, 0.0f, 1.0f) - 1.0f;
        return 1.0f + c3 * x * x * x + c1 * x * x;
    }

    private static float easeInQuad(float t) {
        float x = Mth.clamp(t, 0.0f, 1.0f);
        return x * x;
    }

    private static float easeInCubic(float t) {
        float x = Mth.clamp(t, 0.0f, 1.0f);
        return x * x * x;
    }
}
