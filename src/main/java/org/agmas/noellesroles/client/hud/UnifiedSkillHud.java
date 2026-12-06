package org.agmas.noellesroles.client.hud;

import com.mojang.blaze3d.vertex.PoseStack;
import io.wifi.starrailexpress.api.RolePassive;
import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.gui.OpeningPresentationCoordinator;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.client.event.CommonHudRenderCallback;
import org.agmas.noellesroles.client.transition.RoleTransitionClient;

import java.util.List;

/**
 * Modern skill HUD for roles using the unified skill registry.
 *
 * Design principles:
 * - Compact card-style layout with subtle translucent backgrounds
 * - No usage count (castCount) shown
 * - "还可使用X次" only shown when the skill has a usage cap (maxCharges > 0)
 * - Respects the {@code showOnHud} flag on each skill definition
 * - Selected skill highlighted with a bright indicator dot
 */
public final class UnifiedSkillHud {
    private UnifiedSkillHud() {
    }

    // ── Colour palette ──────────────────────────────────────────────
    private static final int BG_READY = 0x40104018; // translucent green
    private static final int BG_COOLDOWN = 0x40402020; // translucent red
    private static final int BG_EMPTY = 0x30202020; // translucent grey
    private static final int FG_READY = 0xFF55FF55;
    private static final int FG_COOLDOWN = 0xFFFF7755;
    private static final int FG_EMPTY = 0xFF888888;
    private static final int FG_MUTED = 0xFFAAAAAA;
    private static final int INDICATOR_ON = 0xFF40E840;
    private static final int INDICATOR_OFF = 0xFF555555;
    private static final int PASSIVE_FG = 0xFF9A9ACD;
    private static final int CHARGE_FG = 0xFFE0C850;

    // ── Layout constants ────────────────────────────────────────────
    private static final int PAD = 4;
    private static final int CARD_H = 14;
    private static final int GAP = 2;
    private static final int DOT_R = 2;

    public static void register() {
        CommonHudRenderCallback.EVENT.register((graphics, deltaTracker) -> {
            if (RoleTransitionClient.getSkillRole() == null) {
                render(graphics.guiWidth(), graphics.guiHeight(), graphics.pose(),
                        graphics::fill, graphics::drawString, false);
            }
        });
        // 转职期间避开游戏刻缓存，位移和透明度按每帧更新。
        HudRenderCallback.EVENT.register((graphics, deltaTracker) -> {
            if (RoleTransitionClient.getSkillRole() != null
                    && RoleTransitionClient.getSkillCardAlphaMultiplier(0) >= 0.02F
                    && !OpeningPresentationCoordinator.shouldSuppressGameplayHud()) {
                render(graphics.guiWidth(), graphics.guiHeight(), graphics.pose(),
                        graphics::fill, graphics::drawString, true);
            }
        });
    }

    private static void render(int screenWidth, int screenHeight, PoseStack pose, Fill fill, Text text,
            boolean transitioning) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.screen != null || client.options.hideGui || SREClient.gameComponent == null) {
            return;
        }
        var currentRole = SREClient.getCachedPlayerRole();
        var role = transitioning ? RoleTransitionClient.getSkillRole() : currentRole;
        // 布袋鬼有自绘的鬼术 HUD，跳过
        if (role != null && role.identifier().equals(org.agmas.noellesroles.role.ModRoles.MA_CHEN_XU_ID)) {
            return;
        }
        // 小镇做题家有自绘的 HUD，跳过
        if (role != null && role.identifier().equals(org.agmas.noellesroles.role.ModRoles.EXAMPLER_ID)) {
            return;
        }
        List<RoleSkill.Definition> skills = RoleSkill.getDefinitions(role);
        List<RolePassive.Definition> passives = RolePassive.getDefinitions(role);
        if (skills.isEmpty() && passives.isEmpty()) {
            return;
        }

        // Filter visible skills
        List<RoleSkill.Definition> visible = skills.stream()
                .filter(RoleSkill.Definition::showOnHud)
                .toList();
        if (visible.isEmpty() && passives.isEmpty()) {
            return;
        }

        // 大厅预览或预览其他职业时，只读技能定义，避免写入玩家的实际技能状态。
        var ability = transitioning && (!SREClient.gameComponent.isRunning() || !role.equals(currentRole))
                ? null : SREAbilityPlayerComponent.KEY.get(client.player);
        if (ability != null) {
            ability.ensureSkills(skills);
        }

        // Build text lines first to measure width
        int cardCount = visible.size() + (passives.isEmpty() ? 0 : 1);
        int maxTextW = 0;
        Component[] lines = new Component[cardCount];
        int[] colors = new int[cardCount];
        int[] bgColors = new int[cardCount];

        int idx = 0;
        int selectedIdx = -1;

        // Skill cards
        for (int i = 0; i < visible.size(); i++) {
            RoleSkill.Definition skill = visible.get(i);
            var state = ability == null ? null : ability.getSkillState(skill.id());
            int cooldown = state == null ? 0 : state.cooldown;
            int maxCharges = state == null ? skill.maxCharges() : state.maxCharges;
            int charges = state == null ? (maxCharges > 0 ? maxCharges : -1) : state.charges;
            int selectedSkill = ability == null ? 0 : ability.getSelectedSkill();
            boolean selected = skill.equals(visible.get(Math.min(selectedSkill, visible.size() - 1)));
            if (selected)
                selectedIdx = idx;

            Component stateText;
            boolean isReady = false;
            int color;
            int bg;
            if (cooldown > 0) {
                stateText = Component.translatable("hud.sre.skill.cooldown",
                        String.format("%.1f", cooldown / 20.0F));
                color = FG_COOLDOWN;
                bg = BG_COOLDOWN;
            } else if (charges == 0) {
                stateText = Component.translatable("hud.sre.skill.empty");
                color = FG_EMPTY;
                bg = BG_EMPTY;
            } else {
                stateText = Component.translatable("hud.sre.skill.ready");
                color = FG_READY;
                bg = BG_READY;
                isReady = true;
            }

            Component line = Component.translatable(skill.nameKey())
                    .append(Component.literal("  "))
                    .append(stateText);

            // Only show charge info when there's a usage cap
            if (maxCharges > 0) {
                line = line.copy().append(Component.literal("  "))
                        .append(Component.translatable("hud.sre.skill.charges_remaining", charges)
                                .withStyle(s -> s.withColor(CHARGE_FG)));
            }
            if (skill.shifted() && isReady) {
                line = line.copy()
                        .append(Component.translatable("hud.sre.skill.shift_to_use"))
                        .withStyle(ChatFormatting.GRAY);
            }

            lines[idx] = line;
            colors[idx] = selected ? color : FG_MUTED;
            bgColors[idx] = bg;
            maxTextW = Math.max(maxTextW, client.font.width(line));
            idx++;
        }

        // Passive line
        if (!passives.isEmpty()) {
            Component passiveLine = Component.translatable("hud.sre.passive_label");
            for (int i = 0; i < passives.size(); i++) {
                passiveLine = passiveLine.copy().append(Component.translatable(passives.get(i).nameKey()));
                if (i < passives.size() - 1) {
                    passiveLine = passiveLine.copy().append(Component.literal(" · "));
                }
            }
            lines[idx] = passiveLine;
            colors[idx] = PASSIVE_FG;
            bgColors[idx] = 0x30181838;
            maxTextW = Math.max(maxTextW, client.font.width(passiveLine));
        }

        // Rendering — anchored to bottom-right
        int cardW = maxTextW + PAD * 2 + DOT_R * 2 + 4;
        int totalH = cardCount * CARD_H + (cardCount - 1) * GAP;
        int baseX = screenWidth - cardW - 6;
        int baseY = screenHeight - totalH - 20;

        for (int c = 0; c < cardCount; c++) {
            float alpha = transitioning ? RoleTransitionClient.getSkillCardAlphaMultiplier(c) : 1F;
            if (alpha < 0.02F) {
                continue;
            }
            int cx = baseX;
            int cy = baseY + c * (CARD_H + GAP);
            float offset = transitioning ? RoleTransitionClient.getSkillCardOffsetX(c) : 0F;
            if (offset != 0F) {
                pose.pushPose();
                pose.translate(offset, 0, 0);
            }

            // Card background
            fill.draw(cx, cy, cx + cardW, cy + CARD_H, multiplyAlpha(bgColors[c], alpha));
            if (transitioning) {
                float accentAlpha = RoleTransitionClient.getSkillCardAccentAlpha(c);
                int accent = RoleTransitionClient.getSkillCardAccentColor() | 0xFF000000;
                if (accentAlpha > 0F) {
                    fill.draw(cx, cy, cx + 2, cy + CARD_H, multiplyAlpha(accent, accentAlpha));
                }
            }

            // Selection indicator dot
            int dotX = cx + PAD + DOT_R;
            int dotY = cy + CARD_H / 2;
            int dotColor = (c == selectedIdx) ? INDICATOR_ON : INDICATOR_OFF;
            fillCircle(fill, dotX, dotY, DOT_R, multiplyAlpha(dotColor, alpha));

            // Text
            int textX = cx + PAD + DOT_R * 2 + 4;
            int textY = cy + (CARD_H - client.font.lineHeight) / 2 + 1;
            text.draw(client.font, lines[c], textX, textY, multiplyAlpha(colors[c], alpha), false);
            if (offset != 0F) {
                pose.popPose();
            }
        }
    }

    private static int multiplyAlpha(int color, float alpha) {
        return (color & 0xFFFFFF) | (Math.round((color >>> 24) * alpha) << 24);
    }

    /** Draw a small filled circle. */
    private static void fillCircle(Fill fill, int cx, int cy, int r, int color) {
        for (int dy = -r; dy <= r; dy++) {
            int dxMax = (int) Math.sqrt(r * r - dy * dy);
            fill.draw(cx - dxMax, cy + dy, cx + dxMax + 1, cy + dy + 1, color);
        }
    }

    @FunctionalInterface
    private interface Fill {
        void draw(int x1, int y1, int x2, int y2, int color);
    }

    @FunctionalInterface
    private interface Text {
        int draw(Font font, Component component, int x, int y, int color, boolean shadow);
    }
}
