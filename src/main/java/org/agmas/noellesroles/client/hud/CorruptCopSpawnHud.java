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
import net.minecraft.network.chat.Component;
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

/** 焚旗与车票共用转职包的时间原点，全服横幅独立计时。 */
public final class CorruptCopSpawnHud {
    public static final int BURN_MS = 1550;
    private static final ResourceLocation BLUE_POLICE_FLAG = HudMoodRenderer.MOOD_VIG;
    private static final ResourceLocation BLACK_POLICE_FLAG = Noellesroles.id("hud/mood_corrupt_cop");
    private static final int FLAG_W = 14, FLAG_H = 17;
    private static long burnStart = -1, bannerStart = -1, lastFrameMs;
    private static boolean injustice, syncedMomentBar;
    private static final Component TITLE = Component.translatable("hud.noellesroles.corrupt_cop.title");
    private static final Component INJUSTICE = Component.translatable("hud.noellesroles.corrupt_cop.injustice");
    private static final Component CHOICE = Component.translatable("hud.noellesroles.corrupt_cop.choice");
    private static float momentVignetteAlpha;
    private static int soundStage;

    private CorruptCopSpawnHud() {}

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(CorruptCopSpawnS2CPacket.ID, (packet, context) -> {
            long now = Util.getMillis();
            injustice = packet.hadInjustice();
            bannerStart = now;
            if (packet.isSelf() && !burning(now)) beginBurn(now);
            soundStage = 0;
            sounds(context.client(), 0);
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(CorruptCopSpawnHud::clear));
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientWorldEvents.AFTER_CLIENT_WORLD_CHANGE
                .register((client, world) -> clear());
        OnGameFinishedClient.EVENT.register(CorruptCopSpawnHud::clear);
        HudRenderCallback.EVENT.register((graphics, delta) -> render(graphics));
    }

    public static void beginBurn(long now) {
        burnStart = now;
    }

    private static boolean burning(long now) {
        return burnStart >= 0 && now - burnStart < BURN_MS;
    }

    public static float cameraShake(float partialTick) {
        if (burnStart < 0 || SREClientConfig.instance().disableScreenShake) return 0;
        float remaining = unit(1 - (Util.getMillis() - burnStart) / 450F);
        return 2.15F * remaining * remaining;
    }

    private static void clear() {
        burnStart = bannerStart = -1;
        lastFrameMs = 0;
        momentVignetteAlpha = 0;
        syncMomentStatusBar(false);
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

    public static boolean isControllingMoodFlag() {
        return burning(Util.getMillis()) || isLocalCorruptCopInMoment(Minecraft.getInstance())
                && !RoleTransitionClient.isControllingMoodFlag();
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

    private static void sounds(Minecraft mc, long t) {
        var audio = mc.getSoundManager();
        if (soundStage == 0) {
            audio.play(SimpleSoundInstance.forUI(SoundEvents.CHAIN_PLACE, 1.65F, .72F));
            audio.play(SimpleSoundInstance.forUI(TMMSounds.UI_PIANO_STINGER, .88F, .76F));
            soundStage++;
        }
        if (soundStage == 1 && t >= 160) {
            audio.play(SimpleSoundInstance.forUI(SoundEvents.SHIELD_BREAK, .78F, .62F));
            audio.play(SimpleSoundInstance.forUI(SoundEvents.CHAIN_STEP, 1.85F, .56F));
            soundStage++;
        }
        if (soundStage == 2 && t >= 380) {
            audio.play(SimpleSoundInstance.forUI(SoundEvents.FIRECHARGE_USE, .92F, .7F));
            audio.play(SimpleSoundInstance.forUI(SoundEvents.WARDEN_HEARTBEAT, .74F, .86F));
            soundStage++;
        }
        if (soundStage == 3 && t >= 920) {
            audio.play(SimpleSoundInstance.forUI(TMMSounds.ITEM_REVOLVER_CLICK, .86F, .8F));
            audio.play(SimpleSoundInstance.forUI(SoundEvents.BELL_RESONATE, .52F, .42F));
            soundStage++;
        }
    }

    private static void advance(Minecraft mc, long now) {
        boolean moment = isCorruptCopMomentRunning();
        syncMomentStatusBar(moment);
        float dt = Mth.clamp((now - lastFrameMs) / 550F, 0, .18F);
        lastFrameMs = now;
        momentVignetteAlpha = unit(momentVignetteAlpha + (moment ? dt : -dt));
        long t = now - bannerStart;
        if (t >= 5800) bannerStart = -1;
        if (bannerStart >= 0) sounds(mc, t);
        if (burnStart >= 0 && now - burnStart >= 2400) burnStart = -1;
    }

    public static void renderBackdrop(GuiGraphics g) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        long now = Util.getMillis();
        advance(mc, now);
        if (mc.options.hideGui) return;

        long age = now - burnStart;
        float pressure = momentVignetteAlpha * (.88F + .12F * Mth.sin(now * .0055F));
        if (burnStart >= 0) {
            pressure = Math.max(pressure, (1 - smooth(age / 2400F)) * (.87F + .13F * Mth.cos(age * .009F)));
        }
        boolean flash = burnStart >= 0 && age < 180;
        if (flash) {
            g.fill(RenderType.guiOverlay(), 0, 0, g.guiWidth(), g.guiHeight(),
                    color(0x930717, .23F * (1 - age / 180F)));
        }
        if (pressure > 0.01F) {
            renderOppressiveEdgeVignetteStrength(g, g.guiWidth(), g.guiHeight(), pressure);
        } else if (!flash) {
            return;
        }
        // LayeredDraw 不会逐层提交，延迟提交的 guiOverlay 会盖住后绘制的快捷栏。
        g.flush();
    }

    private static void render(GuiGraphics g) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        long now = Util.getMillis();
        advance(mc, now);
        if (mc.options.hideGui) return;

        if (burning(now)) burn(g, now - burnStart);
        else if (isLocalCorruptCopInMoment(mc) && !RoleTransitionClient.isControllingMoodFlag())
            renderCorruptMomentDarkenedFlag(g, now);
        if (bannerStart >= 0) banner(g, mc, now - bannerStart);
    }

    private static void renderOppressiveEdgeVignetteStrength(GuiGraphics g, int w, int h, float strength) {
        int edgeX = Math.max(26, Math.round(w * 0.22f));
        int edgeY = Math.max(22, Math.round(h * 0.24f));

        int outerAlpha = Math.round(188 * strength);
        int midAlpha = Math.round(78 * strength);
        int outerDark = (outerAlpha << 24) | 0x050204;
        int midDark = (midAlpha << 24) | 0x510914;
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
            int col = (a << 24) | 0x200409;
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

    private static void burn(GuiGraphics g, long t) {
        var cfg = SREClientConfig.instance();
        boolean active = SREClient.gameComponent != null && SREClient.gameComponent.isRunning();
        int x = 5 + (active ? cfg.moodLeftOffset : 0);
        int y = 6 + (active ? cfg.moodTopOffset + Math.round(3 * HudMoodRenderer.moodOffset) : 0);
        float crack = unit(t / 380F);
        float fire = unit((t - 380) / 1170F);
        int shift = Math.round(crack * (1.4F + .65F * Mth.sin(t * .066F)));
        for (int i = 0; i < FLAG_W; i++) {
            int px = x + i;
            int cut = y + 8 + Math.round((i - 6.5F) * .7F) + (i % 4 == 0 ? 1 : 0);
            boolean split = Math.abs(i - 6.5F) < 7 * crack;
            int spread = Math.round(fire * 15 + Math.min(1, fire * 8) * Mth.sin(i * 4 + t * .026F) * 1.35F);
            int top = cut - spread, bottom = cut + spread;
            if (top > y) {
                g.enableScissor(px, y - 2, px + 1, top);
                g.blitSprite(BLUE_POLICE_FLAG, x + (split ? shift : 0), y - (split ? 1 : 0), FLAG_W, FLAG_H);
                g.disableScissor();
            }
            if (bottom < y + FLAG_H) {
                g.enableScissor(px, bottom, px + 1, y + FLAG_H);
                g.blitSprite(BLUE_POLICE_FLAG, x, y, FLAG_W, FLAG_H);
                g.disableScissor();
            }
            if (!split) continue;
            if (t < 380) g.fill(px, cut - 1, px + 1, cut + 1, 0xFFFFF5DF);
            else {
                flame(g, px, top, -1, y, fire);
                flame(g, px, bottom, 1, y, fire);
            }
        }
        if (fire > 0) {
            for (int i = 0; i < 32; i++) {
                float p = (fire * 1.7F + i * .618F) % 1;
                int px = x + i % 14 + Math.round(Mth.sin(i * 6.7F + p * 3) * 7 * p);
                int py = y + 9 + (i % 2 == 0 ? 1 : -1) * Math.round(7 * fire + p * 12);
                g.fill(px, py, px + 1, py + 1, color(i % 3 == 0 ? 0x241519 : 0xFF962C,
                        (1 - p) * unit((1 - fire) * 5)));
            }
        }
    }

    private static void flame(GuiGraphics g, int x, int edge, int dir, int y, float fire) {
        if (edge < y - 2 || edge > y + FLAG_H + 1) return;
        float alpha = unit((1 - fire) * 7);
        for (int k = -1; k <= 2; k++) {
            int py = edge + k * dir;
            int rgb = switch (k) {
                case -1 -> 0xFFF7D2;
                case 0 -> 0xFF9818;
                case 1 -> 0xB41219;
                default -> 0x220D12;
            };
            g.fill(x, py, x + 1, py + 1, color(rgb, alpha));
        }
    }

    private static void banner(GuiGraphics g, Minecraft mc, long t) {
        float dock = smooth((t - 1750) / 650F);
        float alpha = unit(t / 110F) * (1 - smooth((t - 5160) / 640F));
        int safe = Math.max(BroadcasterHud.getOccupiedBottomY(), StatusBarHUD.getInstance().getOccupiedBottomEdge());
        if (RoleTransitionClient.isControllingMoodFlag()) safe = Math.max(safe, 28 + SREClientConfig.instance().moodTopOffset);
        float room = g.guiHeight() * .5F - safe - 12;
        float scale = Math.min(g.guiWidth() / 260F, Math.min(room / 52F, Mth.lerp(dock, 1.23F, .86F)));
        if (scale <= 0 || alpha < .01F) return;
        float cy = safe + 4 + 17 * scale;
        cy = Mth.lerp(dock, Math.min(g.guiHeight() * .5F - 12 - 26 * scale,
                Math.max(g.guiHeight() * .24F, safe + 26 * scale)), cy);
        var pose = g.pose();
        pose.pushPose();
        pose.translate(g.guiWidth() * .5F, cy, 320);
        pose.scale(scale, scale, 1);
        float open = easeOutCubic(t / 340F);
        int half = Math.round((118 - 12 * dock) * open);
        int height = Math.round(16 - dock * 3);
        for (int y = -height; y <= height; y++) {
            int skew = Math.round(y * .36F);
            int left = -half - skew, right = half - skew;
            boolean rim = Math.abs(y) == height;
            g.fill(left, y, right, y + 1, color(rim ? 0x8A1B2B : y < 0 ? 0x17121D : 0x090A10,
                    alpha * (rim ? .95F : .89F)));
            g.fill(left, y, left + 2, y + 1, color(0x4085D6, alpha * (1 - dock)));
            g.fill(right - 2, y, right, y + 1, color(0xD42A39, alpha));
        }
        if (t < 540) {
            pose.pushPose();
            pose.translate(Mth.lerp(unit(t / 480F), -128F, 128F), 0, 0);
            pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(20));
            float flash = alpha * (1 - smooth((t - 300) / 240F));
            for (int k = 0; k < 9; k++) {
                float a = flash * (1 - k / 9F);
                g.fill(-k - 1, -20, -k, 20, color(0x337DFF, a));
                g.fill(k, -20, k + 1, 20, color(0xF31930, a));
            }
            g.fill(-1, -21, 1, 21, color(0xFFF4DF, flash));
            pose.popPose();
        }
        // 先冲刷斜切背景与撕裂光刃，避免延迟提交的 g.fill 反过来盖住立即提交的 blitSprite 旗帜。
        g.flush();
        float fracture = smooth((t - 160) / 570F);
        if (fracture < 1) {
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            pose.pushPose();
            pose.translate(0, 0, 1);
            g.setColor(1 - fracture, 1 - fracture, 1, alpha * (1 - fracture));
            for (int i = 0; i < 7; i++) {
                int x = -105 + i * 2 - Math.round(fracture * (i % 3) * 5);
                int y = -9 + Math.round(fracture * ((i * 7) % 17 - 8));
                g.blitSprite(BLUE_POLICE_FLAG, 14, 17, i * 2, 0, x, y, 2, 17);
            }
            g.setColor(1, 1, 1, 1);
            pose.popPose();
            RenderSystem.disableBlend();
        }
        float impact = unit((t - 380) / 620F);
        if (t >= 380 && impact < 1) {
            Matrix4f matrix = pose.last().pose();
            float radius = 5 + 20 * easeOutCubic(impact);
            drawRadialGlow(matrix, 97, 0, radius, .9F, .06F, .13F, .62F * (1 - impact));
            drawThinRing(matrix, 97, 0, radius - 1, radius, 1, .2F, .16F, 1 - impact);
            drawThinRing(matrix, 97, 0, radius * .7F - .65F, radius * .7F, 1, .82F, .52F, 1 - impact);
            for (int i = 0; i < 23; i++) {
                float a = i * 2.4F;
                int x = 97 + Math.round(Mth.cos(a) * radius);
                int y = Math.round(Mth.sin(a) * radius * .8F);
                g.fill(x, y, x + 2, y + 1, color(i % 2 == 0 ? 0xFFCE85 : 0xCC2235, 1 - impact));
            }
            g.flush();
        }
        if (t >= 155) {
            float fall = easeOutBack((t - 155) / 300F);
            float size = Mth.lerp(dock, 1.38F, 1F) * (1 + .5F * (1 - fall));
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            pose.pushPose();
            pose.translate(Mth.lerp(dock, 97F, -91F), (fall - 1) * 21 - 18 * Mth.sin(dock * Mth.PI), 1);
            pose.scale(size, size, 1);
            g.setColor(1, 1, 1, alpha * unit(fall));
            g.blitSprite(BLACK_POLICE_FLAG, -7, -9, FLAG_W, FLAG_H);
            g.setColor(1, 1, 1, 1);
            pose.popPose();
            RenderSystem.disableBlend();
        }
        for (int i = 0; i < 5; i++) {
            int x = 82 + i * 4;
            float blink = .48F + .23F * Mth.sin(t * .014F + i * 1.4F);
            g.fill(x, -2, x + 3, 2, color(i < 2 ? 0x377DDE : 0xEA223B, dock * alpha * blink));
        }
        String title = TITLE.getString();
        String subtitle = (injustice ? INJUSTICE : CHOICE).getString();
        int center = Math.round(dock * 2);
        float textAlpha = alpha * smooth((t - 280) / 200F);
        label(g, mc, title, center, -10, 1.13F, 0xF4F7FF, textAlpha);
        if (t > 500 && t < 1450) {
            float cx = g.guiWidth() * .5F;
            float sweep = center - 90 + 180F * (t - 500) / 950F;
            g.enableScissor(
                    Math.round(cx + (sweep - 12) * scale),
                    Math.round(cy - 14 * scale),
                    Math.round(cx + (sweep + 12) * scale),
                    Math.round(cy + 2 * scale));
            label(g, mc, title, center, -10, 1.13F, 0xEDBB69, textAlpha);
            g.disableScissor();
        }
        label(g, mc, subtitle, center, 3, .83F, 0xD4B69C, alpha * smooth((t - 540) / 280F));
        pose.popPose();
    }

    private static void label(GuiGraphics g, Minecraft mc, String text, int x, int y, float scale, int rgb, float alpha) {
        if (alpha <= .02F) return;
        int width = mc.font.width(text);
        scale = Math.min(scale, 151F / Math.max(1, width));
        g.pose().pushPose();
        g.pose().translate(x, y, 2);
        g.pose().scale(scale, scale, 1);
        g.drawString(mc.font, text, -width / 2, 0, color(rgb, alpha), false);
        g.pose().popPose();
    }

    private static int color(int rgb, float alpha) {
        return Math.round(unit(alpha) * 255) << 24 | rgb;
    }

    private static float unit(float value) {
        return Mth.clamp(value, 0F, 1F);
    }

    private static float smooth(float value) {
        float t = unit(value);
        return t * t * (3 - 2 * t);
    }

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

    private static float easeOutCubic(float t) {
        float inv = 1.0f - Mth.clamp(t, 0.0f, 1.0f);
        return 1.0f - inv * inv * inv;
    }

    private static float easeOutBack(float t) {
        float c1 = 1.45f;
        float c3 = c1 + 1.0f;
        float x = Mth.clamp(t, 0.0f, 1.0f) - 1.0f;
        return 1.0f + c3 * x * x * x + c1 * x * x;
    }
}
