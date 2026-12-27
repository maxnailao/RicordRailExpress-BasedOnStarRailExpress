package org.agmas.noellesroles.client.handcuffs;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.content.item.ConvictHandcuffsItem;
import org.agmas.noellesroles.content.item.HandCuffsItem;

/**
 * 手铐束缚与挣脱 HUD 演出：
 * <ul>
 *   <li>被铐时在快捷栏上方显示紧凑的锻钢风格状态条：明确标示<b>前铐</b> / <b>后铐</b> / <b>重刑犯重铐</b>，
 *       并实时展示平滑挣脱进度条、Shift 挣扎拉扯高光与受限按键警示闪光。</li>
 *   <li>挣脱或被他人解开后显示短暂的解锁确认提示后平滑淡出。</li>
 * </ul>
 */
@Environment(EnvType.CLIENT)
public final class HandcuffsHudRenderer {
    private static boolean registered = false;

    private HandcuffsHudRenderer() {}

    public static void register() {
        if (registered) return;
        registered = true;
        HudRenderCallback.EVENT.register((guiGraphics, deltaTracker) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.level == null || mc.options.hideGui || mc.player.isSpectator()) {
                return;
            }
            float partialTick = deltaTracker.getGameTimeDeltaPartialTick(true);
            if (HandCuffsItem.hasHandCuff(mc.player)) {
                renderCuffedHud(guiGraphics, mc, partialTick);
            } else if (HandcuffsClientState.getLocalReleaseBannerTicks() > 0) {
                renderReleaseBanner(guiGraphics, mc, partialTick);
            }
        });
    }

    private static void renderCuffedHud(GuiGraphics g, Minecraft mc, float partialTick) {
        boolean front = HandCuffsItem.isCuffedFromFront(mc.player);
        boolean convict = ConvictHandcuffsItem.hasConvictHandCuff(mc.player);
        HandcuffsClientState.PlayerCuffVisual visual = HandcuffsClientState.get(mc.player);

        float struggle = visual != null ? visual.struggle(partialTick) : 0.0F;
        float pulse = visual != null ? visual.pulse(partialTick) : 0.0F;
        float progress = visual != null ? visual.progress(partialTick) : 0.0F;
        float phase = visual != null ? visual.phase(partialTick) : 0.0F;
        boolean flash = visual != null && visual.restrainedHintFlashTicks > 0;

        int sw = g.guiWidth();
        int sh = g.guiHeight();
        int cx = sw / 2;
        int baseY = sh - 74;

        // 仅在音效脉冲或禁用按键触发瞬间轻微震一下（1~2px）
        int jitterX = (pulse > 0.05F || flash)
                ? Math.round(Mth.sin(phase * 2.8F) * (1.5F * pulse + (flash ? 1.2F : 0.0F)))
                : 0;
        int x = cx + jitterX;

        // 顶部状态标签（统一提示被铐住，不显示前铐/后铐）
        Component title = Component.translatable("hud.noellesroles.handcuffs.cuffed");
        int titleColor = flash ? 0xFFFF6B6B : (convict ? 0xFFFFAA44 : 0xFFE6EEF8);
        g.drawCenteredString(mc.font, title, x, baseY - 12, titleColor);

        // 锻钢风格进度条（宽 124px，高 7px）
        int barW = 124;
        int barH = 7;
        int bx = x - barW / 2;
        int by = baseY;

        int borderCol = flash ? 0xFFE85A5A : (struggle > 0.1F ? 0xFFD8B064 : 0xFF7C8C9E);
        int bgCol = 0xC8141921;
        g.fill(bx - 1, by - 1, bx + barW + 1, by + barH + 1, borderCol);
        g.fill(bx, by, bx + barW, by + barH, bgCol);

        if (convict) {
            // 重刑犯不可自行挣脱：显示暗红锁死斜纹感横条 + 提示文案
            int lockBarCol = flash ? 0xD0C83A3A : 0xA0782828;
            g.fill(bx + 1, by + 1, bx + barW - 1, by + barH - 1, lockBarCol);
            Component sub = Component.translatable("hud.noellesroles.handcuffs.convict_hint");
            g.drawCenteredString(mc.font, sub, x, by + 10, 0xFFCC9966);
        } else {
            int fillW = Math.round((barW - 2) * Mth.clamp(progress, 0.0F, 1.0F));
            if (fillW > 0) {
                int fillTop = struggle > 0.1F ? 0xFFE8C476 : 0xFFB8CCE0;
                int fillBot = struggle > 0.1F ? 0xFFBC8A3A : 0xFF6B7F96;
                g.fillGradient(bx + 1, by + 1, bx + 1 + fillW, by + barH - 1, fillTop, fillBot);
            }
            // 刻度线（每 25% 一道金属铆钉刻度）
            for (int k = 1; k <= 3; k++) {
                int tickX = bx + (barW * k) / 4;
                g.fill(tickX, by + 1, tickX + 1, by + barH - 1, 0x70141921);
            }

            Component sub = struggle > 0.15F
                    ? Component.translatable("hud.noellesroles.handcuffs.struggling", Math.round(progress * 100.0F))
                    : Component.translatable("hud.noellesroles.handcuffs.struggle_hint");
            int subColor = struggle > 0.15F ? 0xFFFFDC88 : 0xFFB8C6D6;
            g.drawCenteredString(mc.font, sub, x, by + 10, subColor);
        }

        // 后铐且正在挣扎时，屏幕边缘叠加极轻微的暗金属压迫暗角脉冲
        if (!front && (struggle > 0.08F || flash)) {
            int alpha = Mth.clamp(Math.round((struggle * 42.0F) + (flash ? 28.0F : 0.0F)), 0, 72);
            int edgeCol = (alpha << 24) | 0x0A0E14;
            int band = 18;
            g.fill(0, 0, sw, band, edgeCol);
            g.fill(0, sh - band, sw, sh, edgeCol);
            g.fill(0, band, band, sh - band, edgeCol);
            g.fill(sw - band, band, sw, sh - band, edgeCol);
        }
    }

    private static void renderReleaseBanner(GuiGraphics g, Minecraft mc, float partialTick) {
        int ticks = HandcuffsClientState.getLocalReleaseBannerTicks();
        float alphaF = Mth.clamp(ticks / 12.0F, 0.0F, 1.0F);
        int alpha = Math.round(alphaF * 255.0F);
        if (alpha <= 8) return;

        int cx = g.guiWidth() / 2;
        int y = g.guiHeight() - 78;
        Component msg = Component.translatable(HandcuffsClientState.isLocalReleasedByBreak()
                ? "hud.noellesroles.handcuffs.broke_free"
                : "hud.noellesroles.handcuffs.unlocked");
        int color = (alpha << 24) | 0x78F0A8;
        g.drawCenteredString(mc.font, msg, cx, y, color);
    }
}
