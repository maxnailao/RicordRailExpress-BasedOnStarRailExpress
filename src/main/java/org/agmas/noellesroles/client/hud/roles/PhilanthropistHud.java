package org.agmas.noellesroles.client.hud.roles;

import io.wifi.starrailexpress.client.SREClient;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import org.agmas.noellesroles.game.roles.innocence.philanthropist.PhilanthropistPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;

import static org.agmas.noellesroles.game.roles.innocence.philanthropist.PhilanthropistPlayerComponent.BLACKOUT_IMMUNITY_COST;
import static org.agmas.noellesroles.game.roles.innocence.philanthropist.PhilanthropistPlayerComponent.DONATE_REPUTATION;

public final class PhilanthropistHud {
    private static final int SEGMENTS = BLACKOUT_IMMUNITY_COST / DONATE_REPUTATION;
    private static final int GOLD = 0xFFFFD760;

    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.PHILANTHROPIST_ID, (gui, tick) -> {
            var client = Minecraft.getInstance();
            if (client.player == null || !SREClient.isPlayerAliveAndInSurvival()) return;

            int points = PhilanthropistPlayerComponent.KEY.get(client.player).getReputation();
            int charges = points / BLACKOUT_IMMUNITY_COST;
            var value = Component.translatable("hud.noellesroles.philanthropist.reputation", points);
            var protection = Component.translatable("hud.noellesroles.philanthropist.protection", charges);
            var font = client.font;
            int width = Math.max(102, font.width(value) + font.width(protection) + 16);
            int right = gui.guiWidth() - 10;
            int left = right - width;
            int y = gui.guiHeight() - (left - 5 < gui.guiWidth() / 2 + 96 ? 82 : 54);
            int accent = charges > 0 ? GOLD : 0xFFB8A98B;
            gui.fill(left - 5, y - 4, right + 5, y + 20, 0xA0191712);
            gui.fill(left - 5, y - 4, left - 3, y + 20, accent);
            gui.drawString(font, value, left, y, GOLD, false);
            gui.drawString(font, protection, right - font.width(protection), y, accent, false);

            // 满一轮时保留满格，下一次捐赠再显示下一轮进度。
            int progress = points == 0 ? 0 : (points - 1) % BLACKOUT_IMMUNITY_COST + 1;
            for (int i = 0; i < SEGMENTS; i++) {
                int x = left + i * (width + 2) / SEGMENTS;
                int end = left + (i + 1) * (width + 2) / SEGMENTS - 2;
                int filled = Math.clamp(progress - i * DONATE_REPUTATION, 0, DONATE_REPUTATION);
                gui.fill(x, y + 12, end, y + 16, 0xFF514937);
                gui.fill(x, y + 12, x + (end - x) * filled / DONATE_REPUTATION, y + 16, GOLD);
            }
        });
    }
}
