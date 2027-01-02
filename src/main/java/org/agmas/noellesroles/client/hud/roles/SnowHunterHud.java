package org.agmas.noellesroles.client.hud.roles;

import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.utils.client.betterrender.FakeGuiGraphics;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.game.roles.innocence.blackke.BlackkePlayerComponent;
import org.agmas.noellesroles.game.roles.killer.snow_hunter.SnowHunterPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;

/**
 * 雪原猎手战术寒霜技能 HUD（右下角）：
 * 采用与顶部雪原声呐雷达统一的极地战术光学风格（深寒半透明底板、冰青战术四角括弧、
 * 像素瞄准镜/声呐图标、动态进度条与清晰的状态及冷却缩减提示）。
 */
public abstract class SnowHunterHud {

    private static final int BG_TOP = 0xC6071320;
    private static final int BG_BOTTOM = 0xDE040B14;
    private static final int BORDER_BASE = 0x6E3D9EC0;
    private static final int BRACKET_ICE = 0xFF7BE8FF;
    private static final int DIVIDER_COLOR = 0x425CC8E8;
    private static final int KEYCAP_BG = 0xAA10283C;
    private static final int KEYCAP_BORDER = 0x9965C8E8;
    private static final int BAR_BG = 0x990A1A28;

    private static final int TEXT_TITLE = 0xFFEAF8FF;
    private static final int TEXT_SUB_MUTED = 0xFF8EB6CA;
    private static final int TEXT_SUB_ACTIVE = 0xFF9DF0FF;
    private static final int TEXT_SUB_CHARGE = 0xFFFFE28A;

    private static final int COLOR_ICE_ACTIVE = 0xFF5CEBFF;
    private static final int COLOR_GOLD_CHARGE = 0xFFFFCA45;
    private static final int COLOR_READY = 0xFF5CF2A8;
    private static final int COLOR_COOLDOWN = 0xFFFF646E;
    private static final int COLOR_SIGNAL_LOST = 0xFFFF3640;
    private static final int COLOR_NO_RADAR = 0xFFFFD24A;
    private static final int COLOR_WARN = 0xFFFFB74D;
    private static final int COLOR_MUTED = 0xFF8A9CA8;

    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.SNOW_HUNTER_ID, (context, tickCounter) -> {
            Minecraft client = Minecraft.getInstance();
            if (client.player == null) return;
            if (SREClient.gameComponent == null) return;
            if (!SREClient.isPlayerAliveAndInSurvival()) return;

            SnowHunterPlayerComponent comp = ModComponents.SNOW_HUNTER.get(client.player);
            if (comp == null) return;

            Font font = client.font;
            int screenWidth = context.guiWidth();
            int screenHeight = context.guiHeight();
            float pulse = 0.5f + 0.5f * Mth.sin((Util.getMillis() % 2400L) / 2400.0f * Mth.TWO_PI);

            // ==================== 1. 准备「狙击姿态」状态文案与进度 ====================
            Component stanceKey = Component.translatable("hud.noellesroles.snow_hunter.key_stance");
            Component stanceName = Component.translatable("skill.noellesroles.snow_hunter.sniper_stance");
            Component stanceStatus;
            Component stanceDetail;
            int stanceAccent;
            int stanceDetailColor;
            float stanceProgress;
            boolean stanceActiveGlow = false;

            if (comp.isSniperStance()) {
                stanceActiveGlow = true;
                if (comp.isCamouflaged()) {
                    stanceStatus = Component.translatable("hud.noellesroles.snow_hunter.stance_state_camo");
                    stanceDetail = Component.translatable("hud.noellesroles.snow_hunter.stance_detail_camo");
                    stanceAccent = COLOR_ICE_ACTIVE;
                    stanceDetailColor = TEXT_SUB_ACTIVE;
                    stanceProgress = 1.0f;
                } else {
                    int camoSeconds = (comp.getCamouflageRemainingTicks() + 19) / 20;
                    stanceStatus = Component.translatable("hud.noellesroles.snow_hunter.stance_state_charging", camoSeconds);
                    stanceDetail = Component.translatable("hud.noellesroles.snow_hunter.stance_detail_active");
                    stanceAccent = COLOR_GOLD_CHARGE;
                    stanceDetailColor = TEXT_SUB_CHARGE;
                    stanceProgress = Mth.clamp(
                            comp.sniperStanceTicks / (float) SnowHunterPlayerComponent.CAMOUFLAGE_DELAY_TICKS,
                            0.0f, 1.0f);
                }
            } else if (comp.sniperStanceCooldownTicks > 0) {
                int cdSec = (comp.sniperStanceCooldownTicks + 19) / 20;
                stanceStatus = Component.translatable("hud.noellesroles.snow_hunter.stance_state_cooldown", cdSec);
                stanceDetail = Component.translatable("hud.noellesroles.snow_hunter.stance_detail_idle");
                stanceAccent = COLOR_COOLDOWN;
                stanceDetailColor = TEXT_SUB_MUTED;
                stanceProgress = Mth.clamp(
                        comp.sniperStanceCooldownTicks / (float) SnowHunterPlayerComponent.SNIPER_STANCE_SKILL_COOLDOWN,
                        0.0f, 1.0f);
            } else if (!SnowHunterPlayerComponent.hasSniperRifleInInventory(client.player)) {
                stanceStatus = Component.translatable("hud.noellesroles.snow_hunter.stance_state_no_rifle");
                stanceDetail = Component.translatable("hud.noellesroles.snow_hunter.stance_detail_idle");
                stanceAccent = COLOR_MUTED;
                stanceDetailColor = TEXT_SUB_MUTED;
                stanceProgress = 0.0f;
            } else {
                stanceStatus = Component.translatable("hud.noellesroles.snow_hunter.stance_state_ready");
                stanceDetail = Component.translatable("hud.noellesroles.snow_hunter.stance_detail_idle");
                stanceAccent = COLOR_READY;
                stanceDetailColor = TEXT_SUB_MUTED;
                stanceProgress = 1.0f;
            }

            // ==================== 2. 准备「声呐雷达」状态文案与进度 ====================
            boolean radarDeployed = comp.isRadarDeployed();
            boolean radarNoConn = !radarDeployed;
            boolean radarJammed = radarDeployed && BlackkePlayerComponent.isHacked(client.player);
            Component radarKey = Component.translatable("hud.noellesroles.snow_hunter.key_radar");
            Component radarName = Component.translatable("skill.noellesroles.snow_hunter.vision");
            Component radarStatus;
            int radarAccent;
            float radarProgress;
            boolean radarActiveGlow = false;

            if (radarNoConn) {
                radarStatus = Component.translatable("hud.noellesroles.snow_hunter.radar_state_no_radar");
                radarAccent = COLOR_NO_RADAR;
                radarProgress = 1.0f;
            } else if (radarJammed) {
                radarStatus = Component.translatable("hud.noellesroles.snow_hunter.radar_state_signal_lost");
                radarAccent = COLOR_SIGNAL_LOST;
                radarProgress = 1.0f;
            } else if (comp.isSkillActive()) {
                int seconds = (comp.skillActiveTicks + 19) / 20;
                radarStatus = Component.translatable("hud.noellesroles.snow_hunter.radar_state_active", seconds);
                radarAccent = COLOR_ICE_ACTIVE;
                radarProgress = Mth.clamp(
                        comp.skillActiveTicks / (float) SnowHunterPlayerComponent.SKILL_DURATION,
                        0.0f, 1.0f);
                radarActiveGlow = true;
            } else if (comp.skillCooldownTicks > 0) {
                int seconds = (comp.skillCooldownTicks + 19) / 20;
                radarStatus = Component.translatable("hud.noellesroles.snow_hunter.radar_state_cooldown", seconds);
                radarAccent = COLOR_COOLDOWN;
                radarProgress = Mth.clamp(
                        comp.skillCooldownTicks / (float) SnowHunterPlayerComponent.SKILL_COOLDOWN,
                        0.0f, 1.0f);
            } else {
                SREPlayerShopComponent shop = SREPlayerShopComponent.KEY.get(client.player);
                if (shop.balance < SnowHunterPlayerComponent.SKILL_COST) {
                    radarStatus = Component.translatable("hud.noellesroles.snow_hunter.no_coins",
                            SnowHunterPlayerComponent.SKILL_COST);
                    radarAccent = COLOR_WARN;
                    radarProgress = Mth.clamp(shop.balance / (float) SnowHunterPlayerComponent.SKILL_COST, 0.0f, 1.0f);
                } else {
                    radarStatus = Component.translatable("hud.noellesroles.snow_hunter.radar_state_ready",
                            SnowHunterPlayerComponent.SKILL_COST);
                    radarAccent = COLOR_READY;
                    radarProgress = 1.0f;
                }
            }

            // ==================== 3. 计算自适应卡片尺寸 ====================
            int padX = 8;
            int padY = 6;
            int iconSize = 9;
            int iconGap = 5;

            int stanceKeyW = font.width(stanceKey) + 6;
            int radarKeyW = font.width(radarKey) + 6;
            int stanceTopW = iconSize + iconGap + font.width(stanceName) + 5 + stanceKeyW + 10 + font.width(stanceStatus);
            int stanceSubW = iconSize + iconGap + font.width(stanceDetail);
            int radarTopW = iconSize + iconGap + font.width(radarName) + 5 + radarKeyW + 10 + font.width(radarStatus);

            int contentW = Math.max(162, Math.max(Math.max(stanceTopW, stanceSubW), radarTopW));
            int panelW = contentW + padX * 2;
            int panelH = padY + 11 + 10 + 4 + 5 + 11 + 4 + padY; // 狙击姿态(两行+条) + 分隔 + 雷达(一行+条)

            int x0 = screenWidth - 10 - panelW;
            int y0 = screenHeight - 12 - panelH;
            int x1 = x0 + panelW;
            int y1 = y0 + panelH;

            // ==================== 4. 绘制寒霜战术面板底框 ====================
            context.fillGradient(x0, y0, x1, y1, BG_TOP, BG_BOTTOM);

            // 激活态顶部微弱冰青呼吸光晕
            if (stanceActiveGlow || radarActiveGlow) {
                int glowAlpha = Math.round((0x18 + 0x16 * pulse));
                int glowCol = (glowAlpha << 24) | 0x4CE4FF;
                context.fillGradient(x0 + 1, y0 + 1, x1 - 1, y0 + 14, glowCol, 0x004CE4FF);
            }

            // 细边框 + 顶部寒霜高光条
            int borderCol = stanceActiveGlow ? withAlpha(0xFF56D8FF, 0.55f + 0.25f * pulse) : BORDER_BASE;
            drawBorder(context, x0, y0, x1, y1, borderCol);
            context.fill(x0 + 8, y0, x1 - 8, y0 + 1, 0xCC9AF2FF);

            // 四角战术括弧（与顶部雷达风格呼应）
            drawCornerBrackets(context, x0, y0, x1, y1, 5, BRACKET_ICE);

            // ==================== 5. 绘制第一区：狙击姿态 ====================
            int curX = x0 + padX;
            int curY = y0 + padY;
            drawScopeIcon(context, curX, curY, stanceAccent, stanceActiveGlow ? pulse : 0.0f);

            int textX = curX + iconSize + iconGap;
            context.drawString(font, stanceName, textX, curY + 1, TEXT_TITLE, true);
            drawKeyPill(context, font, stanceKey, textX + font.width(stanceName) + 4, curY);
            context.drawString(font, stanceStatus, x1 - padX - font.width(stanceStatus), curY + 1, stanceAccent, true);

            // 详细效果提示行（含“狙击枪冷却缩减至20s”）
            int subY = curY + 11;
            context.drawString(font, stanceDetail, textX, subY, stanceDetailColor, true);

            // 狙击姿态进度条
            int barY1 = subY + 10;
            drawProgressBar(context, curX, barY1, contentW, 2, stanceProgress, stanceAccent,
                    stanceActiveGlow ? pulse : 0.0f);

            // ==================== 6. 寒霜分隔线 ====================
            int divY = barY1 + 5;
            context.fill(curX, divY, x1 - padX, divY + 1, DIVIDER_COLOR);
            int midX = (x0 + x1) / 2;
            context.fill(midX - 10, divY, midX + 10, divY + 1, 0x888AEBFF);

            // ==================== 7. 绘制第二区：声呐雷达 ====================
            int radarY = divY + 4;
            if (radarNoConn) {
                int warnAlpha = Math.round(0x20 + 0x16 * pulse);
                context.fill(curX - 3, radarY - 2, x1 - padX + 3, radarY + 14, (warnAlpha << 24) | 0xD8A218);
            } else if (radarJammed) {
                int jamAlpha = Math.round(0x28 + 0x1C * pulse);
                context.fill(curX - 3, radarY - 2, x1 - padX + 3, radarY + 14, (jamAlpha << 24) | 0xD81822);
            }
            boolean radarAlertPulse = radarActiveGlow || radarJammed || radarNoConn;
            drawRadarIcon(context, curX, radarY, radarAccent, radarAlertPulse ? pulse : 0.0f);
            int radarTitleCol = radarNoConn ? 0xFFFFDC66 : (radarJammed ? 0xFFFF525A : TEXT_TITLE);
            context.drawString(font, radarName, textX, radarY + 1, radarTitleCol, true);
            if (radarNoConn) {
                drawKeyPillStyled(context, font, radarKey, textX + font.width(radarName) + 4, radarY,
                        0xAA382A0B, 0xCCFFD24A, 0xFFFFEBA0);
            } else if (radarJammed) {
                drawKeyPillStyled(context, font, radarKey, textX + font.width(radarName) + 4, radarY,
                        0xAA380B10, 0xCCFF4852, 0xFFFFA8AE);
            } else {
                drawKeyPill(context, font, radarKey, textX + font.width(radarName) + 4, radarY);
            }
            context.drawString(font, radarStatus, x1 - padX - font.width(radarStatus), radarY + 1, radarAccent, true);

            int barY2 = radarY + 11;
            drawProgressBar(context, curX, barY2, contentW, 2, radarProgress, radarAccent,
                    radarAlertPulse ? pulse : 0.0f);
        });
    }

    private static void drawBorder(FakeGuiGraphics g, int x0, int y0, int x1, int y1, int color) {
        g.fill(x0, y0, x1, y0 + 1, color);
        g.fill(x0, y1 - 1, x1, y1, color);
        g.fill(x0, y0 + 1, x0 + 1, y1 - 1, color);
        g.fill(x1 - 1, y0 + 1, x1, y1 - 1, color);
    }

    private static void drawCornerBrackets(FakeGuiGraphics g, int x0, int y0, int x1, int y1, int len, int color) {
        // 左上
        g.fill(x0, y0, x0 + len, y0 + 1, color);
        g.fill(x0, y0, x0 + 1, y0 + len, color);
        // 右上
        g.fill(x1 - len, y0, x1, y0 + 1, color);
        g.fill(x1 - 1, y0, x1, y0 + len, color);
        // 左下
        g.fill(x0, y1 - 1, x0 + len, y1, color);
        g.fill(x0, y1 - len, x0 + 1, y1, color);
        // 右下
        g.fill(x1 - len, y1 - 1, x1, y1, color);
        g.fill(x1 - 1, y1 - len, x1, y1, color);
    }

    private static void drawKeyPill(FakeGuiGraphics g, Font font, Component keyText, int x, int y) {
        drawKeyPillStyled(g, font, keyText, x, y, KEYCAP_BG, KEYCAP_BORDER, 0xFFC8EEFF);
    }

    private static void drawKeyPillStyled(FakeGuiGraphics g, Font font, Component keyText, int x, int y,
            int bg, int border, int textColor) {
        int w = font.width(keyText) + 6;
        int h = 10;
        g.fill(x, y, x + w, y + h, bg);
        drawBorder(g, x, y, x + w, y + h, border);
        g.drawString(font, keyText, x + 3, y + 1, textColor, false);
    }

    private static void drawProgressBar(FakeGuiGraphics g, int x, int y, int width, int height,
            float progress, int accentColor, float pulse) {
        g.fill(x, y, x + width, y + height, BAR_BG);
        int fillW = Math.round(width * Mth.clamp(progress, 0.0f, 1.0f));
        if (fillW > 0) {
            int barCol = pulse > 0.0f
                    ? withAlpha(accentColor, 0.78f + 0.22f * pulse)
                    : accentColor;
            g.fill(x, y, x + fillW, y + height, barCol);
            // 进度端头亮白微光
            if (fillW >= 2 && fillW < width) {
                g.fill(x + fillW - 1, y, x + fillW, y + height, 0xFFFFFFFF);
            }
        }
    }

    /** 9x9 像素战术瞄准镜图标（极地狙击十字分划）。 */
    private static void drawScopeIcon(FakeGuiGraphics g, int x, int y, int color, float pulse) {
        int ring = withAlpha(color, 0.78f);
        // 环框
        g.fill(x + 2, y + 1, x + 7, y + 2, ring);
        g.fill(x + 2, y + 7, x + 7, y + 8, ring);
        g.fill(x + 1, y + 2, x + 2, y + 7, ring);
        g.fill(x + 7, y + 2, x + 8, y + 7, ring);
        // 四向十字刻度
        g.fill(x + 4, y, x + 5, y + 3, color);
        g.fill(x + 4, y + 6, x + 5, y + 9, color);
        g.fill(x, y + 4, x + 3, y + 5, color);
        g.fill(x + 6, y + 4, x + 9, y + 5, color);
        // 中心红/青准星点
        int dot = pulse > 0.0f ? 0xFFFFFFFF : withAlpha(color, 0.95f);
        g.fill(x + 4, y + 4, x + 5, y + 5, dot);
    }

    /** 9x9 像素声呐雷达图标。 */
    private static void drawRadarIcon(FakeGuiGraphics g, int x, int y, int color, float pulse) {
        int outer = withAlpha(color, 0.65f);
        g.fill(x + 2, y, x + 7, y + 1, outer);
        g.fill(x + 2, y + 8, x + 7, y + 9, outer);
        g.fill(x, y + 2, x + 1, y + 7, outer);
        g.fill(x + 8, y + 2, x + 9, y + 7, outer);
        g.fill(x + 1, y + 1, x + 2, y + 2, outer);
        g.fill(x + 7, y + 1, x + 8, y + 2, outer);
        g.fill(x + 1, y + 7, x + 2, y + 8, outer);
        g.fill(x + 7, y + 7, x + 8, y + 8, outer);
        // 中心声呐点与斜向扫描针
        g.fill(x + 4, y + 4, x + 5, y + 5, 0xFFFFFFFF);
        g.fill(x + 5, y + 3, x + 6, y + 4, color);
        g.fill(x + 6, y + 2, x + 7, y + 3, pulse > 0.0f ? 0xFFFFFFFF : color);
    }

    private static int withAlpha(int argb, float alpha) {
        int a = Mth.clamp(Math.round(255 * Mth.clamp(alpha, 0.0f, 1.0f)), 0, 255);
        return (a << 24) | (argb & 0x00FFFFFF);
    }
}
