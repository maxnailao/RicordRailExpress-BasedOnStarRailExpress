package org.agmas.noellesroles.client.hud;

import org.agmas.noellesroles.game.roles.killer.miejianguo.MieRole;
import org.agmas.noellesroles.game.roles.innocence.lvguifen.GiantRoleData;
import org.agmas.noellesroles.game.roles.innocence.qiyidazhuan.PortalRoleData;
import org.agmas.noellesroles.game.roles.innocence.gunmugunmu.GunmuRoleData;
import com.mojang.blaze3d.vertex.PoseStack;
import io.wifi.starrailexpress.api.RolePassive;
import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.gui.OpeningPresentationCoordinator;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.client.event.CommonHudRenderCallback;
import org.agmas.noellesroles.client.transition.RoleTransitionClient;
import org.agmas.noellesroles.game.roles.innocence.child.ChildPlayerComponent;
import org.agmas.noellesroles.init.RoleInitialItems;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role_data.killer.AssassinRoleData;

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
    private static CardLayout transitionCards;

    public static void register() {
        CommonHudRenderCallback.EVENT.register((graphics, deltaTracker) -> {
            if (RoleTransitionClient.getSkillRole() == null) {
                var client = Minecraft.getInstance();
                var cards = prepare(client, SREClient.getCachedPlayerRole(), false);
                if (cards != null) {
                    draw(cards, client.font, graphics.guiWidth(), graphics.guiHeight(), graphics.pose(),
                            null, graphics::fill, graphics::drawString);
                }
            }
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            SRERole role = RoleTransitionClient.getSkillRole();
            if (role == null) {
                transitionCards = null;
            } else if (transitionCards == null || transitionCards.role() != role || !transitionCards.loadout()) {
                transitionCards = prepare(client, role, true);
            }
        });
        HudRenderCallback.EVENT.register((graphics, deltaTracker) -> {
            CardLayout cards = transitionCards;
            if (cards == null) {
                return;
            }
            var client = Minecraft.getInstance();
            if (cards.role() == RoleTransitionClient.getSkillRole()
                    && RoleTransitionClient.getSkillCardAlphaMultiplier(0) >= 0.02F
                    && client.screen == null && !client.options.hideGui
                    && !OpeningPresentationCoordinator.shouldSuppressGameplayHud()) {
                draw(cards, client.font, graphics.guiWidth(), graphics.guiHeight(), graphics.pose(),
                        graphics, null, null);
            }
        });
    }

    private static CardLayout prepare(Minecraft client, SRERole role, boolean transitioning) {
        if (client.player == null || client.screen != null || client.options.hideGui || SREClient.gameComponent == null) {
            return null;
        }
        if (role == ModRoles.CHARA) return null;
        // 布袋鬼有自绘的鬼术 HUD，跳过
        if (role != null && role.identifier().equals(org.agmas.noellesroles.role.ModRoles.MA_CHEN_XU_ID)) {
            return null;
        }
        // 小镇做题家有自绘的 HUD，跳过
        if (role != null && role.identifier().equals(org.agmas.noellesroles.role.ModRoles.EXAMPLER_ID)) {
            return null;
        }
        List<RoleSkill.Definition> skills = RoleSkill.getDefinitions(role);
        List<RolePassive.Definition> passives = RolePassive.getDefinitions(role);
        // Filter visible skills
        List<RoleSkill.Definition> visible = skills.stream()
                .filter(RoleSkill.Definition::showOnHud)
                .toList();
        if (visible.isEmpty() && passives.isEmpty()) {
            return transitioning && role != null ? prepareLoadout(client, role) : null;
        }

        // 大厅预览或预览其他职业时，只读技能定义，避免写入玩家的实际技能状态。
        var ability = transitioning && (!SREClient.gameComponent.isRunning()
                || !role.equals(SREClient.getCachedPlayerRole()) || RoleTransitionClient.isSkillPreview())
                ? null : SREAbilityPlayerComponent.KEY.get(client.player);
        if (ability != null) {
            ability.ensureSkills(skills);
        }

        // Build text lines first to measure width
        boolean showSound = role == ModRoles.CHILD && !transitioning;
        int cardCount = visible.size() + (passives.isEmpty() ? 0 : 1) + (showSound ? 1 : 0);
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
            var assassin = role == ModRoles.ASSASSIN && ability != null
                    ? RoleData.getNullable(AssassinRoleData.class, client.player) : null;
            int portalTicks = role == ModRoles.QIYIDAZHUAN ? PortalRoleData.remaining(client.player) : 0;
            int giantTicks = role == ModRoles.LVGUIFEN ? GiantRoleData.remaining(client.player) : 0;
            Component gemState = role == ModRoles.MIEJIANGUO ? MieRole.status(client.player, i) : null;
            if (gemState != null) {
                stateText = gemState;
                color = FG_EMPTY;
                bg = BG_EMPTY;
            } else if (giantTicks > 0) {
                stateText = Component.translatable("hud.noellesroles.lvguifen", (giantTicks + 19) / 20);
                color = 0xFF81EB65;
                bg = BG_READY;
            } else if (portalTicks > 0) {
                stateText = Component.translatable("hud.noellesroles.qiyidazhuan.close", (portalTicks + 19) / 20);
                color = 0xFFFFA240;
                bg = BG_READY;
            } else if (role == ModRoles.GUNMUGUNMU && cooldown <= 0) {
                stateText = GunmuRoleData.status(client.player);
                isReady = GunmuRoleData.ready(client.player);
                color = isReady ? FG_READY : FG_COOLDOWN;
                bg = isReady ? BG_READY : BG_COOLDOWN;
            } else if (assassin != null && cooldown <= 0) {
                stateText = Component.translatable(assassin.isActive()
                        ? "hud.noellesroles.assassin.active" : "hud.noellesroles.assassin.idle",
                        assassin.remainingSeconds());
                color = assassin.isActive() ? FG_READY : CHARGE_FG;
                bg = assassin.isActive() ? BG_READY : BG_EMPTY;
            } else if (cooldown > 0) {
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

        if (showSound) {
            int sound = ChildPlayerComponent.KEY.get(client.player).childSoundIdx;
            Component hint = Component.translatable("hud.noellesroles.child.sound",
                    Component.translatable("hud.noellesroles.child.sound." + sound),
                    client.options.keyShift.getTranslatedKeyMessage(), Component.keybind("key.noellesroles.ability"));
            lines[idx] = hint;
            colors[idx] = 0xFF8BE3EC;
            bgColors[idx] = 0x60102B34;
            maxTextW = Math.max(maxTextW, client.font.width(hint));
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

        return new CardLayout(role, lines, colors, bgColors, selectedIdx, maxTextW + PAD * 2 + DOT_R * 2 + 4, false);
    }

    private static CardLayout prepareLoadout(Minecraft client, SRERole role) {
        var items = RoleInitialItems.getInitialItemsForRole(role, client.player);
        if (items.isEmpty()) {
            items = role.getDefaultItems();
        }
        var line = Component.empty();
        int count = 0;
        for (var item : items) {
            if (!item.isEmpty()) {
                if (count++ != 0) {
                    line.append(" · ");
                }
                line.append(item.getHoverName());
                if (count == 3) {
                    break;
                }
            }
        }
        return count == 0 ? null : new CardLayout(role, new Component[] { line },
                new int[] { PASSIVE_FG }, new int[] {0x30181838}, -1,
                client.font.width(line) + PAD * 2 + DOT_R * 2 + 4, true);
    }

    private static void draw(CardLayout cards, Font font, int screenWidth, int screenHeight, PoseStack pose,
            GuiGraphics graphics, Fill fill, Text text) {
        int cardCount = cards.lines().length;
        boolean transitioning = graphics != null;
        int cardW = cards.width();
        int totalH = cardCount * CARD_H + (cardCount - 1) * GAP;
        int baseX = screenWidth - cardW - 6;
        int baseY = screenHeight - totalH - 20;
        if (cards.role() == ModRoles.CHILD && baseX < screenWidth / 2 + 96) {
            baseY = screenHeight - totalH - 62;
        }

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
            fill(graphics, fill, cx, cy, cx + cardW, cy + CARD_H, multiplyAlpha(cards.backgrounds()[c], alpha));
            if (transitioning) {
                float accentAlpha = RoleTransitionClient.getSkillCardAccentAlpha(c);
                int accent = RoleTransitionClient.getSkillCardAccentColor() | 0xFF000000;
                if (accentAlpha > 0F) {
                    graphics.fill(cx, cy, cx + 2, cy + CARD_H, multiplyAlpha(accent, accentAlpha));
                }
            }

            // Selection indicator dot
            int dotX = cx + PAD + DOT_R;
            int dotY = cy + CARD_H / 2;
            int dotColor = c == cards.selected() ? INDICATOR_ON : INDICATOR_OFF;
            fillCircle(graphics, fill, dotX, dotY, DOT_R, multiplyAlpha(dotColor, alpha));

            // Text
            int textX = cx + PAD + DOT_R * 2 + 4;
            int textY = cy + (CARD_H - font.lineHeight) / 2 + 1;
            int color = multiplyAlpha(cards.colors()[c], alpha);
            if (transitioning) {
                graphics.drawString(font, cards.lines()[c], textX, textY, color, false);
            } else {
                text.draw(font, cards.lines()[c], textX, textY, color, false);
            }
            if (offset != 0F) {
                pose.popPose();
            }
        }
    }

    private static int multiplyAlpha(int color, float alpha) {
        return (color & 0xFFFFFF) | (Math.round((color >>> 24) * alpha) << 24);
    }

    /** Draw a small filled circle. */
    private static void fillCircle(GuiGraphics graphics, Fill fill, int cx, int cy, int r, int color) {
        for (int dy = -r; dy <= r; dy++) {
            int dxMax = (int) Math.sqrt(r * r - dy * dy);
            fill(graphics, fill, cx - dxMax, cy + dy, cx + dxMax + 1, cy + dy + 1, color);
        }
    }

    private static void fill(GuiGraphics graphics, Fill fill, int x1, int y1, int x2, int y2, int color) {
        if (graphics == null) {
            fill.draw(x1, y1, x2, y2, color);
        } else {
            graphics.fill(x1, y1, x2, y2, color);
        }
    }

    private record CardLayout(SRERole role, Component[] lines, int[] colors, int[] backgrounds,
            int selected, int width, boolean loadout) {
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
