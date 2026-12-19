package org.agmas.noellesroles.client.hud;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedInventoryScreen;
import io.wifi.starrailexpress.client.gui.screen.ingame.MenuHubScreen;
import io.wifi.starrailexpress.event.OnOpenInventory;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.client.screen.CS2WarehouseScreen;
import org.joml.Matrix4f;

/**
 * 大厅 / 游戏内 / 死亡观战时长按「E（物品栏键）」打开仓库界面的交互与 HUD 演出：
 * <ul>
 *     <li>短按（&lt; 320ms 松开）：保持原有 E 键打开背包/商店/主菜单行为不变；</li>
 *     <li>持续按住 1 秒：屏幕中央下方浮现复古箱子标志；</li>
 *     <li>继续按住 1 秒（1s ~ 2s）：围绕箱子顺时针绘制圆形黄铜进度条；</li>
 *     <li>按满 2 秒：打开 {@link CS2WarehouseScreen} 仓库界面；</li>
 *     <li>未按满提前松开：箱子标志与当前进度条平滑渐进消失。</li>
 * </ul>
 */
public final class WarehouseHoldKeyHud {

    private static final long SHORT_TAP_MAX_MS = 480L;
    private static final long APPEAR_DELAY_MS = 1000L;
    private static final long CHARGE_DURATION_MS = 1000L;
    private static final long TOTAL_HOLD_MS = APPEAR_DELAY_MS + CHARGE_DURATION_MS;
    private static final long APPEAR_FADE_IN_MS = 180L;
    private static final long ABORT_FADE_OUT_MS = 420L;

    private static final int RING_SEGMENTS = 64;

    private static boolean holding = false;
    private static long holdStartMs = 0L;
    private static boolean shortTapEligible = false;
    private static Screen deferredVanillaScreen = null;
    private static boolean appearSoundPlayed = false;
    private static boolean waitForRelease = false;
    private static boolean wasScreenOpen = false;

    private static boolean fadingOut = false;
    private static long fadeOutStartMs = 0L;
    private static float fadeOutProgress = 0.0f;
    private static float fadeOutStartAlpha = 1.0f;

    private WarehouseHoldKeyHud() {
    }

    public static void register() {
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> reset());
        ClientTickEvents.END_CLIENT_TICK.register(WarehouseHoldKeyHud::tick);
        HudRenderCallback.EVENT.register((graphics, delta) -> render(graphics));
    }

    public static void reset() {
        holding = false;
        holdStartMs = 0L;
        shortTapEligible = false;
        deferredVanillaScreen = null;
        appearSoundPlayed = false;
        waitForRelease = false;
        wasScreenOpen = false;
        fadingOut = false;
        fadeOutStartMs = 0L;
        fadeOutProgress = 0.0f;
        fadeOutStartAlpha = 1.0f;
    }

    /**
     * 在 {@code Minecraft.handleKeybinds()} 响应 E 键打开背包时调用。
     * 延后普通背包的打开时机：短按松开照常打开原背包/菜单，长按满 2 秒则打开仓库界面。
     */
    public static boolean beginHoldFromKeybind(Minecraft mc, Screen vanillaScreen) {
        if (mc == null || mc.player == null || mc.level == null || mc.screen != null) {
            return false;
        }
        if (waitForRelease) {
            return true;
        }
        // 极速单点（在 tick 到达前 E 键就已松开）：立即放行给原版/模组打开界面，避免吞键或延迟
        if (!mc.options.keyInventory.isDown()) {
            holding = false;
            shortTapEligible = false;
            deferredVanillaScreen = null;
            fadingOut = false;
            return false;
        }
        if (!holding) {
            holding = true;
            holdStartMs = Util.getMillis();
            appearSoundPlayed = false;
            fadingOut = false;
        }
        // 即使渲染帧先一步触发了兜底 holding，tick 中的 handleKeybinds 仍必须把本次按压标记为可短按打开背包
        shortTapEligible = true;
        deferredVanillaScreen = vanillaScreen;
        return true;
    }

    private static void tick(Minecraft mc) {
        if (mc == null || mc.player == null || mc.level == null) {
            reset();
            return;
        }
        updateState(mc, Util.getMillis(), false);
    }

    private static void updateState(Minecraft mc, long now, boolean fromRender) {
        boolean keyDown = mc.options.keyInventory.isDown();

        // 若当前打开了任意界面（聊天/菜单/仓库等），中止长按蓄力并记录界面曾打开
        if (mc.screen != null) {
            wasScreenOpen = true;
            if (holding) {
                holding = false;
                shortTapEligible = false;
                deferredVanillaScreen = null;
            }
            fadingOut = false;
            return;
        }

        // 刚关闭任意界面时若 E 键仍处于按住状态，等待松开后再响应新的长按/短按
        if (wasScreenOpen) {
            wasScreenOpen = false;
            if (keyDown) {
                waitForRelease = true;
            }
        }

        if (waitForRelease) {
            if (!keyDown) {
                waitForRelease = false;
            }
            return;
        }

        // 兜底检测：即使在旁观/死亡/大厅某些状态未触发 handleKeybinds，只要长按 E 也能正常启动
        if (keyDown && !holding) {
            holding = true;
            holdStartMs = now;
            shortTapEligible = false;
            deferredVanillaScreen = null;
            appearSoundPlayed = false;
            fadingOut = false;
        }

        if (!holding) {
            return;
        }

        long heldMs = Math.max(0L, now - holdStartMs);

        if (!keyDown) {
            // 提前松开 E 键
            boolean wasShortTap = shortTapEligible && heldMs < SHORT_TAP_MAX_MS;
            Screen fallback = deferredVanillaScreen;
            holding = false;
            shortTapEligible = false;
            deferredVanillaScreen = null;

            if (wasShortTap) {
                if (fromRender) {
                    mc.execute(() -> openDefaultInventoryScreen(mc, fallback));
                } else {
                    openDefaultInventoryScreen(mc, fallback);
                }
                return;
            }

            if (heldMs >= APPEAR_DELAY_MS) {
                float visibleMs = heldMs - APPEAR_DELAY_MS;
                float currentAlpha = Mth.clamp(visibleMs / (float) APPEAR_FADE_IN_MS, 0.0f, 1.0f);
                fadeOutProgress = Mth.clamp(visibleMs / (float) CHARGE_DURATION_MS, 0.0f, 1.0f);
                fadeOutStartAlpha = currentAlpha;
                fadeOutStartMs = now;
                fadingOut = true;
            }
            return;
        }

        // 满 1 秒箱子刚出现时，播放一声轻脆的按键提示音
        if (heldMs >= APPEAR_DELAY_MS && !appearSoundPlayed) {
            appearSoundPlayed = true;
            if (mc.getSoundManager() != null) {
                mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.25f, 0.32f));
            }
        }

        // 按满 2 秒：打开仓库界面
        if (heldMs >= TOTAL_HOLD_MS) {
            holding = false;
            shortTapEligible = false;
            deferredVanillaScreen = null;
            fadingOut = false;
            waitForRelease = true;

            if (mc.getSoundManager() != null) {
                mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.CHEST_OPEN, 1.18f, 0.42f));
            }
            if (fromRender) {
                mc.execute(() -> {
                    if (mc.player != null && mc.screen == null) {
                        mc.setScreen(new CS2WarehouseScreen());
                    }
                });
            } else {
                mc.setScreen(new CS2WarehouseScreen());
            }
        }
    }

    /** 与 {@code MinecraftClientMixin} 原有逻辑一致的短按 E 打开背包/主菜单行为 */
    private static void openDefaultInventoryScreen(Minecraft mc, Screen vanillaScreen) {
        if (mc.player == null || mc.screen != null) {
            return;
        }
        Screen fallback = vanillaScreen != null ? vanillaScreen : new InventoryScreen(mc.player);

        if (SREClient.isInLobby) {
            // 大厅短按 E 使用大厅主菜单，避免回退到原版背包而绕过大厅功能入口。
            mc.setScreen(new MenuHubScreen());
            return;
        }

        SREGameWorldComponent gameComponent = SREClient.gameComponent;
        if (gameComponent != null && gameComponent.getFade() > 0) {
            return;
        }

        boolean aliveSurvival = SREClient.isPlayerAliveAndInSurvival();
        boolean flag = aliveSurvival || OnOpenInventory.EVENT.invoker().needOpenLimittedInventory(mc.player, fallback);
        if (!flag) {
            mc.setScreen(fallback);
            return;
        }

        boolean inRound = gameComponent != null && gameComponent.isRunning();
        if (inRound) {
            mc.setScreen(new LimitedInventoryScreen(mc.player));
        } else {
            mc.setScreen(new MenuHubScreen());
        }
    }

    private static void render(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }

        long now = Util.getMillis();
        updateState(mc, now, true);

        if (mc.options.hideGui || mc.screen != null) {
            return;
        }

        float alpha = 0.0f;
        float progress = 0.0f;
        float scale = 1.0f;

        if (holding) {
            long heldMs = now - holdStartMs;
            if (heldMs < APPEAR_DELAY_MS) {
                return;
            }
            float visibleMs = heldMs - APPEAR_DELAY_MS;
            float inT = Mth.clamp(visibleMs / (float) APPEAR_FADE_IN_MS, 0.0f, 1.0f);
            float easedIn = easeOutCubic(inT);
            alpha = easedIn;
            progress = Mth.clamp(visibleMs / (float) CHARGE_DURATION_MS, 0.0f, 1.0f);
            scale = 0.78f + 0.22f * easedIn;
        } else if (fadingOut) {
            long fadeElapsed = now - fadeOutStartMs;
            if (fadeElapsed >= ABORT_FADE_OUT_MS) {
                fadingOut = false;
                return;
            }
            float outT = Mth.clamp(fadeElapsed / (float) ABORT_FADE_OUT_MS, 0.0f, 1.0f);
            float inv = 1.0f - outT * outT;
            alpha = fadeOutStartAlpha * inv;
            progress = fadeOutProgress;
            scale = 0.88f + 0.12f * inv;
        } else {
            return;
        }

        if (alpha <= 0.01f) {
            return;
        }

        int screenW = g.guiWidth();
        int screenH = g.guiHeight();
        float cx = screenW / 2.0f;
        // 屏幕中央下方：清晰避开正中准星与底部快捷栏/体力条
        float cy = Math.max(screenH / 2.0f + 34.0f, Math.min(screenH - 72.0f, screenH * 0.68f));

        g.pose().pushPose();
        g.pose().translate(cx, cy, 0.0f);
        g.pose().scale(scale, scale, 1.0f);

        Matrix4f matrix = g.pose().last().pose();

        // 1. 圆形暗底徽章 + 细黄铜外环
        drawFilledDisc(matrix, 19.5f, 0.09f, 0.07f, 0.055f, 0.66f * alpha);
        drawCircularRing(matrix, 19.0f, 20.1f, 0.0f, 1.0f, 0.78f, 0.61f, 0.34f, 0.36f * alpha);

        // 2. 圆形进度条背景轨道（360°）
        drawCircularRing(matrix, 14.4f, 17.8f, 0.0f, 1.0f, 0.20f, 0.16f, 0.12f, 0.58f * alpha);

        // 3. 顺时针动态圆形进度条（从 12 点钟方向开始）
        if (progress > 0.002f) {
            // 颜色随进度从暖黄铜过渡到亮金光
            float r = Mth.lerp(progress, 0.88f, 1.00f);
            float gr = Mth.lerp(progress, 0.68f, 0.91f);
            float b = Mth.lerp(progress, 0.32f, 0.62f);

            // 微弱外辉光弧
            drawCircularRing(matrix, 13.6f, 18.6f, 0.0f, progress, r, gr, b, 0.24f * alpha);
            // 清晰主进度弧
            drawCircularRing(matrix, 14.2f, 18.0f, 0.0f, progress, r, gr, b, 0.95f * alpha);

            // 进度前沿高光点
            float headAngle = -Mth.HALF_PI + progress * Mth.TWO_PI;
            float headR = 16.1f;
            float hx = Mth.cos(headAngle) * headR;
            float hy = Mth.sin(headAngle) * headR;
            drawFilledDiscAt(matrix, hx, hy, 2.1f, 1.0f, 0.96f, 0.80f, 0.95f * alpha);
        }

        // 4. 中心复古黄铜箱子标志（完整支持透明渐显/渐隐）
        drawChestIcon(g, alpha, progress);

        g.pose().popPose();

        // 5. 圆环正下方细小标签「仓库」
        int labelA = Math.round(220 * alpha);
        if (labelA > 8) {
            int textY = Math.round(cy + 23.0f * scale);
            int color = (labelA << 24) | 0xF2E4C8;
            g.drawCenteredString(mc.font, "仓库", Math.round(cx), textY, color);
        }
    }

    /** 绘制居中于 (0, 0) 的 14×13 像素复古木箱标志（随 alpha 平滑渐显/渐隐） */
    private static void drawChestIcon(GuiGraphics g, float alpha, float progress) {
        int aFull = Math.round(255 * alpha);
        if (aFull <= 4) {
            return;
        }
        int aSoft = Math.round(165 * alpha);

        int x = -7;
        int y = -6;

        // 底部柔和阴影
        g.fill(RenderType.guiOverlay(), x + 1, y + 12, x + 13, y + 14, (Math.round(105 * alpha) << 24) | 0x050302);

        // 深胡桃木外框 (14×13)
        g.fill(RenderType.guiOverlay(), x, y, x + 14, y + 13, (aFull << 24) | 0x2B190C);

        // 箱盖（上方暖橡木，随蓄力略微提亮）
        int lidRgb = progress > 0.75f ? 0xBD8144 : 0xAC7238;
        g.fill(RenderType.guiOverlay(), x + 1, y + 1, x + 13, y + 5, (aFull << 24) | lidRgb);
        // 箱盖顶部高光边
        g.fill(RenderType.guiOverlay(), x + 1, y + 1, x + 13, y + 2, (aFull << 24) | 0xD39957);

        // 箱身（下方深橡木）
        g.fill(RenderType.guiOverlay(), x + 1, y + 6, x + 13, y + 12, (aFull << 24) | 0x8B5828);
        // 箱身木板纹理阴影
        g.fill(RenderType.guiOverlay(), x + 1, y + 10, x + 13, y + 12, (aSoft << 24) | 0x623B18);

        // 箱盖接缝暗线
        g.fill(RenderType.guiOverlay(), x + 1, y + 5, x + 13, y + 6, (aFull << 24) | 0x26150A);

        // 左右竖向黄铜加固包边
        int brassRgb = 0xD9A952;
        g.fill(RenderType.guiOverlay(), x + 1, y + 1, x + 2, y + 12, (aFull << 24) | brassRgb);
        g.fill(RenderType.guiOverlay(), x + 12, y + 1, x + 13, y + 12, (aFull << 24) | brassRgb);

        // 中央黄铜锁扣
        g.fill(RenderType.guiOverlay(), x + 5, y + 4, x + 9, y + 8, (aFull << 24) | 0x3B2310);
        g.fill(RenderType.guiOverlay(), x + 6, y + 4, x + 8, y + 7, (aFull << 24) | 0xF5D98C);
        g.fill(RenderType.guiOverlay(), x + 6, y + 4, x + 8, y + 5, (aFull << 24) | 0xFFF5CC);
    }

    private static void drawFilledDisc(Matrix4f matrix, float radius, float r, float g, float b, float a) {
        drawFilledDiscAt(matrix, 0.0f, 0.0f, radius, r, g, b, a);
    }

    private static void drawFilledDiscAt(Matrix4f matrix, float ox, float oy, float radius,
            float r, float g, float b, float a) {
        if (a <= 0.005f || radius <= 0.1f) {
            return;
        }
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLE_FAN, DefaultVertexFormat.POSITION_COLOR);
        bb.addVertex(matrix, ox, oy, 0.0f).setColor(r, g, b, a);
        int segs = radius > 8.0f ? 40 : 14;
        for (int i = 0; i <= segs; i++) {
            float angle = (i / (float) segs) * Mth.TWO_PI;
            float px = ox + Mth.cos(angle) * radius;
            float py = oy + Mth.sin(angle) * radius;
            bb.addVertex(matrix, px, py, 0.0f).setColor(r, g, b, a);
        }
        MeshData mesh = bb.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }

        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }

    /** 绘制从 12 点钟方向顺时针延伸的平滑圆弧/圆环 */
    private static void drawCircularRing(Matrix4f matrix, float innerR, float outerR,
            float startFraction, float endFraction,
            float r, float g, float b, float a) {
        float span = Mth.clamp(endFraction - startFraction, 0.0f, 1.0f);
        if (span <= 0.001f || a <= 0.005f) {
            return;
        }
        int steps = Math.max(4, Math.round(RING_SEGMENTS * span));
        float startAngle = -Mth.HALF_PI + startFraction * Mth.TWO_PI;
        float sweepAngle = span * Mth.TWO_PI;

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLE_STRIP, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i <= steps; i++) {
            float t = i / (float) steps;
            float angle = startAngle + sweepAngle * t;
            float cos = Mth.cos(angle);
            float sin = Mth.sin(angle);
            bb.addVertex(matrix, cos * outerR, sin * outerR, 0.0f).setColor(r, g, b, a);
            bb.addVertex(matrix, cos * innerR, sin * innerR, 0.0f).setColor(r, g, b, a);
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
}
