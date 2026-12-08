package org.agmas.noellesroles.client.hud.roles;

import io.wifi.starrailexpress.client.SREClient;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.agmas.noellesroles.client.NoellesrolesClient;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import org.agmas.noellesroles.game.roles.killer.jialekiller.JiaLeAbility;
import org.agmas.noellesroles.game.roles.killer.jialekiller.JiaLeKillerRoleData;
import org.agmas.noellesroles.role.ModRoles;

/**
 * JiaLe 杀手 HUD：击杀进度、剩余选择次数、当前能力与冷却。
 */
public class JiaLeKillerHud {

    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.JIALE_KILLER_ID, (context, tickCounter) -> {
            Minecraft client = Minecraft.getInstance();
            if (client.player == null || SREClient.isPlayerSpectator()) {
                return;
            }
            JiaLeKillerRoleData data = JiaLeKillerRoleData.of(client.player);
            if (data == null) {
                return;
            }
            int color = ModRoles.JIALE_KILLER.color();
            int y = context.guiHeight() - 12;

            // 假死技能：以尸体形态出现时，提示按技能键结束
            boolean fakeDeath = org.agmas.noellesroles.game.roles.killer.insane_killer.InsaneKillerPlayerComponent.KEY
                    .get(client.player).isActive;
            if (fakeDeath) {
                Component fake = Component.translatable("hud.noellesroles.jiale_killer.fake_death_active",
                        NoellesrolesClient.abilityBind.getTranslatedKeyMessage())
                        .withStyle(ChatFormatting.GOLD);
                context.drawString(client.font, fake, context.guiWidth() - client.font.width(fake) - 10, y,
                        color);
                y -= 12;
            }

            JiaLeAbility active = data.activeAbility();
            MutableComponent activeLine;
            if (active == null) {
                activeLine = Component.translatable("hud.noellesroles.jiale_killer.no_active")
                        .withStyle(ChatFormatting.GRAY);
            } else {
                activeLine = Component.translatable("hud.noellesroles.jiale_killer.active",
                        Component.translatable(active.nameKey()));
                if (data.clientActiveCooldown > 0) {
                    activeLine.append(Component.literal(" (").withStyle(ChatFormatting.GRAY))
                            .append(Component.translatable("hud.noellesroles.jiale_killer.cd",
                                    String.valueOf(data.clientActiveCooldown)).withStyle(ChatFormatting.RED))
                            .append(Component.literal(")").withStyle(ChatFormatting.GRAY));
                }
            }
            context.drawString(client.font, activeLine, context.guiWidth() - client.font.width(activeLine) - 10,
                    y, color);

            Component killLine = Component.translatable("hud.noellesroles.jiale_killer.kills",
                    String.valueOf(data.kills),
                    data.nextMilestone() < 0 ? "-" : String.valueOf(data.nextMilestone()),
                    String.valueOf(data.choices));
            y -= 12;
            context.drawString(client.font, killLine, context.guiWidth() - client.font.width(killLine) - 10,
                    y, color);

            Component hint = Component.translatable("hud.noellesroles.jiale_killer.hint",
                    NoellesrolesClient.abilityBind.getTranslatedKeyMessage(),
                    client.options.keyShift.getTranslatedKeyMessage(),
                    NoellesrolesClient.abilityBind.getTranslatedKeyMessage(),
                    NoellesrolesClient.nextAbilityBind.getTranslatedKeyMessage())
                    .withStyle(ChatFormatting.DARK_GRAY);
            y -= 11;
            context.drawString(client.font, hint, context.guiWidth() - client.font.width(hint) - 10, y, 0xFF6B5B66);
        });
    }
}
