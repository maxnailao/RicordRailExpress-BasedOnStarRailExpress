package org.agmas.noellesroles.client.hud.modifiers;

import io.wifi.starrailexpress.client.SREClient;
import org.agmas.noellesroles.game.roles.neutral.chara.client.*;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.client.event.CommonHudRenderCallback;
import org.agmas.noellesroles.client.transition.LooseEndCinematicClient;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;
import pro.fazeclan.river.stupid_express.modifier.refugee.cca.RefugeeComponent;

public abstract class RefugeeHud {

    public static void register() {
        CommonHudRenderCallback.EVENT.register((context, deltaTracker) -> {
            if (LooseEndCinematicClient.isHandlingRefugeeCountdown()) {
                return;
            }
            final var client = Minecraft.getInstance();
            if (client.player == null || client.level == null)
                return;

            // 检查玩家是否有难民modifier
            WorldModifierComponent worldModifierComponent = WorldModifierComponent.KEY.get(client.level);
            if (!worldModifierComponent.isModifier(client.player.getUUID(), SEModifiers.REFUGEE)) {
                return;
            }

            // 检查玩家是否为旁观者模式
            if (!SREClient.isPlayerSpectator()) {
                return;
            }

            // 获取难民组件
            RefugeeComponent refugeeComponent = RefugeeComponent.KEY.get(client.level);
            if (refugeeComponent == null) {
                return;
            }

            if (refugeeComponent.isCharaHijackActive && SREClient.gameComponent != null
                    && SREClient.gameComponent.getRole(client.player) == org.agmas.noellesroles.role.ModRoles.CHARA) return;

            // 计算剩余时间
            long currentTime = client.level.getGameTime();
            long revivalTime = refugeeComponent.getRevivalTime(client.player.getUUID());

            if (revivalTime == -1) {
                return;
            }

            long ticksRemaining = revivalTime - currentTime;
            int secondsRemaining = (int) ((ticksRemaining + 19) / 20);

            Component text = Component.translatable("gui.stupid_express.refugee.revival", secondsRemaining);
            int color = 0x55ff55; // 绿色

            int screenWidth = client.getWindow().getGuiScaledWidth();
            int screenHeight = client.getWindow().getGuiScaledHeight();
            int textWidth = client.font.width(text);

            // 右下角显示
            int x = screenWidth - textWidth - 10;
            int y = screenHeight - 20;

            long now = net.minecraft.Util.getMillis();
            long age = now % 4200;
            if (CharaClientConfig.full() && !CharaMetaMemory.inCalm() && CharaHud.isNativeCharaRefugeeCountdown() && age < 750) {
                String from = text.getString();
                String to = CharaClientArchive.text(CharaClientArchive.pickVariantKey("refugee_hud_glitch", now / 4200L)).getString();
                int width = Math.min(screenWidth - 20, Math.max(client.font.width(CharaFont.text(from)), client.font.width(CharaFont.text(to))));
                float scale = Math.min(1F, (screenWidth - 20F) / Math.max(1, Math.max(client.font.width(CharaFont.text(from)), client.font.width(CharaFont.text(to)))));
                CharaFont.overwrite(context.getDefaultGuiGraphics(), from, to, age / 750F, age, screenWidth - 10 - width / 2, y,
                        scale, 0xFFED2539, false, Math.max(1, width));
            } else context.drawString(client.font, text, x, y, color);
        });
    }
}
