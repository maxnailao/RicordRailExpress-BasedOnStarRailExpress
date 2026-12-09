package org.agmas.noellesroles.client.hud;

import com.mojang.blaze3d.systems.RenderSystem;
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

    // 全员可见（含黑警本人）上方中央 [蓝旗 >>> 黑警旗] 动画时长：
    // 与上方「传来了警徽落地的声音!」广播条（SREClientConfig.broadcasterMessageDuration，默认 10 秒）完全一致
    private static final long DEFAULT_BANNER_TOTAL_MS = 10_000L;
    private static final long BANNER_FADE_OUT_MS = 380L;
    private static final long CYCLE_START_MS = 160L;
    private static final long CYCLE_DURATION_MS = 780L;

    // 诞生瞬间全员屏幕边缘暗黑压迫持续时长（约 2 秒）
    private static final long SPAWN_VIGNETTE_MS = 2000L;

    private static boolean active = false;
    private static boolean selfMode = false;
    private static long startMs = 0L;
    private static long bannerTotalMs = DEFAULT_BANNER_TOTAL_MS;
    private static boolean impactSoundPlayed = false;
    private static boolean echoSoundPlayed = false;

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
        echoSoundPlayed = false;

        Minecraft mc = Minecraft.getInstance();
        if (isSelf) {
            // 接管左上角旗帜演出，避免与通用转职票动画冲突
            RoleTransitionClient.clearExternal();
            if (mc.getSoundManager() != null) {
                // 射出子弹的破空/枪击起手音
                mc.getSoundManager().play(SimpleSoundInstance.forUI(TMMSounds.ITEM_REVOLVER_SHOOT, 1.15f, 0.85f));
            }
        } else {
            // 除黑警外所有人：立刻响起沉重的铁砧砸地音
            if (mc.getSoundManager() != null) {
                mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.ANVIL_LAND, 0.60f, 1.0f));
            }
        }
    }

    public static void clear() {
        active = false;
        selfMode = false;
        startMs = 0L;
        impactSoundPlayed = false;
        echoSoundPlayed = false;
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
                echoSoundPlayed = false;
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

        // 命中瞬间播放铁砧/击穿与点火音效
        if (elapsed >= SELF_IMPACT_MS && !impactSoundPlayed) {
            impactSoundPlayed = true;
            if (mc.getSoundManager() != null) {
                mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.ANVIL_LAND, 0.72f, 0.85f));
                mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.FIRECHARGE_USE, 0.95f, 0.90f));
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

    // ==================== 3. 全员可见（含黑警）：广播栏下方【蓝旗 >>> 黑警旗】6秒循环 ====================

    private static void renderBannerAnimation(GuiGraphics g, Minecraft mc, int screenW, long elapsed, boolean isSelf) {
        // 非黑警玩家在 130ms 时补一声低频回响铁砧砸地音（黑警本人已在 280ms 命中时播放铁砧+起火音）
        if (!isSelf && elapsed >= 130L && !echoSoundPlayed) {
            echoSoundPlayed = true;
            if (mc.getSoundManager() != null) {
                mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.ANVIL_LAND, 0.44f, 0.55f));
            }
        }

        float fadeIn = Mth.clamp(elapsed / 160.0f, 0.0f, 1.0f);
        float fadeOut = Mth.clamp((bannerTotalMs - elapsed) / (float) BANNER_FADE_OUT_MS, 0.0f, 1.0f);
        float alpha = Math.min(fadeIn, fadeOut);
        if (alpha <= 0.02f) return;

        // 铁砧落地前 180ms 轻微冲击抖动
        int shakeX = 0;
        int shakeY = 0;
        if (elapsed < 180L) {
            float decay = 1.0f - elapsed / 180.0f;
            shakeX = Math.round(Mth.sin(elapsed * 0.16f) * 2.5f * decay);
            shakeY = Math.round(Mth.cos(elapsed * 0.21f) * 2.0f * decay);
        }

        // 位于屏幕上方中央广播栏下面一点
        int broadcastBottom = BroadcasterHud.getOccupiedBottomY();
        int statusBottom = StatusBarHUD.getInstance().getOccupiedBottomEdge();
        int topY = Math.max(42, Math.max(broadcastBottom + 6, statusBottom + 6)) + shakeY;

        int bannerW = 122;
        int bannerH = 34;
        int bx = screenW / 2 - bannerW / 2 + shakeX;
        int by = topY;

        // 暗铁底条 + 暗红压迫边线（使用 guiOverlay 避免受高 Z 深度影响）
        int bgA = Math.round(178 * alpha);
        int borderA = Math.round(195 * alpha);
        g.fillGradient(RenderType.guiOverlay(), bx, by, bx + bannerW, by + bannerH,
                (bgA << 24) | 0x120B10, (bgA << 24) | 0x090609, 0);
        g.fill(RenderType.guiOverlay(), bx, by, bx + bannerW, by + 1, (borderA << 24) | 0x9E2630);
        g.fill(RenderType.guiOverlay(), bx, by + bannerH - 1, bx + bannerW, by + bannerH, (borderA << 24) | 0x9E2630);
        g.fill(RenderType.guiOverlay(), bx, by, bx + 1, by + bannerH, (Math.round(130 * alpha) << 24) | 0x5A3A3E);
        g.fill(RenderType.guiOverlay(), bx + bannerW - 1, by, bx + bannerW, by + bannerH, (Math.round(130 * alpha) << 24) | 0x5A3A3E);

        // 左侧：普通蓝色警察阵营旗帜 (1.5x = 21x25)
        float flagScale = 1.5f;
        int drawW = Math.round(FLAG_W * flagScale);
        int drawH = Math.round(FLAG_H * flagScale);
        int leftFlagX = bx + 12;
        int rightFlagX = bx + bannerW - 12 - drawW;
        int flagY = by + (bannerH - drawH) / 2;

        // 蓝旗微弱冷蓝底晕
        g.fill(RenderType.guiOverlay(), leftFlagX - 2, flagY - 2, leftFlagX + drawW + 2, flagY + drawH + 2,
                (Math.round(52 * alpha) << 24) | 0x2B72C8);

        // 右侧黑警旗帜压迫红蓝双色呼吸底晕
        float sirenPulse = 0.65f + 0.35f * Mth.sin(elapsed * 0.015f);
        int sirenA = Math.round(96 * alpha * sirenPulse);
        g.fill(RenderType.guiOverlay(), rightFlagX - 2, flagY - 2, rightFlagX + drawW / 2, flagY + drawH + 2, (sirenA << 24) | 0xC92032);
        g.fill(RenderType.guiOverlay(), rightFlagX + drawW / 2, flagY - 2, rightFlagX + drawW + 2, flagY + drawH + 2, (sirenA << 24) | 0x2258C4);

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, alpha);

        // 绘制左蓝旗
        g.pose().pushPose();
        g.pose().translate(leftFlagX, flagY, 0);
        g.pose().scale(flagScale, flagScale, 1.0f);
        g.blitSprite(BLUE_POLICE_FLAG, 0, 0, FLAG_W, FLAG_H);
        g.pose().popPose();

        // 绘制右黑警旗
        g.pose().pushPose();
        g.pose().translate(rightFlagX, flagY, 0);
        g.pose().scale(flagScale, flagScale, 1.0f);
        g.blitSprite(BLACK_POLICE_FLAG, 0, 0, FLAG_W, FLAG_H);
        g.pose().popPose();

        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();

        // 中间 ">>>" 动画：先显示 1 个，再显示 2 个，再显示 3 个，随上方广播存在期间持续循环直至淡出
        int litCount = 3;
        float surgePulse = 0.0f;
        long cycleEndMs = Math.max(CYCLE_START_MS, bannerTotalMs - BANNER_FADE_OUT_MS);
        if (elapsed < CYCLE_START_MS) {
            litCount = 1;
        } else if (elapsed < cycleEndMs) {
            long local = (elapsed - CYCLE_START_MS) % CYCLE_DURATION_MS;
            if (local < 240L) {
                litCount = 1;
            } else if (local < 480L) {
                litCount = 2;
            } else {
                litCount = 3;
                surgePulse = 1.0f - Mth.clamp((local - 480L) / 300.0f, 0.0f, 1.0f);
            }
        } else {
            litCount = 3;
        }

        int centerX = bx + bannerW / 2;
        int centerY = by + bannerH / 2;
        int spacing = 11;
        int startArrowX = centerX - spacing; // 3 个箭头分别位于 centerX - 11, centerX, centerX + 11

        for (int i = 0; i < 3; i++) {
            boolean lit = i < litCount;
            int ax = startArrowX + i * spacing + (lit && litCount == 3 ? Math.round(surgePulse * 2.0f) : 0);
            if (lit) {
                // 亮起的箭头：暗红阴影 + 炽烈绯红/白金核心
                int glowA = Math.round((155 + 75 * surgePulse) * alpha);
                drawChevron(g, ax + 1, centerY + 1, (Math.round(180 * alpha) << 24) | 0x1A0608);
                drawChevron(g, ax - 1, centerY, (glowA << 24) | 0xD92B38);
                int coreRgb = (i == litCount - 1) ? 0xFFF2D0 : 0xFF4D58;
                drawChevron(g, ax, centerY, (Math.round(255 * alpha) << 24) | coreRgb);
            } else {
                // 未亮起槽位保留微弱暗影，增强逐个点亮的节奏感
                drawChevron(g, ax, centerY, (Math.round(52 * alpha) << 24) | 0x6E484E);
            }
        }
    }

    /** 绘制锐利的像素风右指尖括号 '>'（居中于 cx, cy，高 11px，宽 6px） */
    private static void drawChevron(GuiGraphics g, int cx, int cy, int argb) {
        for (int step = 0; step <= 4; step++) {
            int x = cx - 2 + step;
            int yTop = cy - 4 + step;
            int yBot = cy + 4 - step;
            g.fill(RenderType.guiOverlay(), x, yTop, x + 2, yTop + 2, argb);
            g.fill(RenderType.guiOverlay(), x, yBot - 1, x + 2, yBot + 1, argb);
        }
    }

    private static float easeOutCubic(float t) {
        float inv = 1.0f - Mth.clamp(t, 0.0f, 1.0f);
        return 1.0f - inv * inv * inv;
    }
}
