package org.agmas.noellesroles.client.hud.roles;

import io.wifi.starrailexpress.client.SREClient;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.client.event.CommonHudRenderCallback;
import org.agmas.noellesroles.game.roles.neutral.kidnapper.KidnappedCCA;

/**
 * 人质 HUD（屏幕左下角）：被绑架期间显示救援/挣脱倒计时。
 * 狼（杀手）被绑 90 秒解锁后，主手持撬锁器保持 5 秒可自行挣脱，此处显示撬锁倒计时；
 * 平民在被绑 60 秒后等待队友潜行右键救援；
 * 中立在被绑 120 秒后等待任意玩家潜行右键解绳。
 * 挂全局 CommonHudRenderCallback：人质可能是任何角色。
 */
public class KidnappedHud {

    public static void register() {
        CommonHudRenderCallback.EVENT.register((context, deltaTracker) -> {
            Minecraft client = Minecraft.getInstance();
            if (client.player == null || SREClient.isPlayerSpectator())
                return;

            KidnappedCCA comp = KidnappedCCA.KEY.get(client.player);
            if (!comp.isKidnapped)
                return;

            Font textRenderer = client.font;
            int screenHeight = client.getWindow().getGuiScaledHeight();
            int x = 10;
            int y = screenHeight - (comp.charaDuration > 0 ? 54 : 40);

            Component title = Component.translatable("hud.noellesroles.kidnapped.title")
                    .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD);
            context.drawString(textRenderer, title, x, y, 0xFFFFFF);
            y += 12;

            if (comp.charaDuration > 0) {
                int unlock = comp.charaUnlock;
                String prefix = "hud.noellesroles.kidnapped.chara_";
                Component escape;
                if (comp.kidnappedTicks < unlock) {
                    escape = Component.translatable(prefix + "wait", (unlock - comp.kidnappedTicks + 19) / 20);
                } else if (!comp.boundIdle && comp.kidnappedTicks < 800) {
                    escape = Component.translatable(prefix + "drag", (800 - comp.kidnappedTicks + 19) / 20);
                } else if (comp.charaProgress == 0) {
                    escape = Component.translatable(prefix + (comp.charaStar ? "mercy" : "knife"), comp.charaDuration / 20);
                } else {
                    escape = Component.translatable(prefix + (comp.charaStar ? "load" : "cut"),
                            (comp.charaDuration - comp.charaProgress + 19) / 20);
                }
                context.drawString(textRenderer, escape, x, y, comp.charaStar ? 0xFFDD55 : 0xFF5555);
                y += 12;
            }
            if (comp.isKillerTarget && !comp.usedSelfEscape) {
                if (comp.escapeTicks >= KidnappedCCA.KILLER_ESCAPE_TICKS) {
                    // 时间已到：主手持撬锁器显示撬锁倒计时，否则提示拿出撬锁器
                    boolean holding = client.player.getMainHandItem()
                            .is(io.wifi.starrailexpress.index.TMMItems.LOCKPICK);
                    Component cd;
                    if (holding) {
                        int remain = (KidnappedCCA.LOCKPICK_ESCAPE_TICKS - comp.lockpickTicks + 19) / 20;
                        cd = Component.translatable("hud.noellesroles.kidnapped.escape_ready", remain)
                                .withStyle(ChatFormatting.GOLD);
                    } else {
                        cd = Component.translatable("hud.noellesroles.kidnapped.escape_need_lockpick")
                                .withStyle(ChatFormatting.RED);
                    }
                    context.drawString(textRenderer, cd, x, y, 0xFFFFFF);
                } else {
                    // 狼：显示自行挣脱倒计时
                    int remain = (KidnappedCCA.KILLER_ESCAPE_TICKS - comp.escapeTicks + 19) / 20;
                    Component cd = Component.translatable("hud.noellesroles.kidnapped.escape_cd", remain)
                            .withStyle(ChatFormatting.GOLD);
                    context.drawString(textRenderer, cd, x, y, 0xFFFFFF);
                }
                // 杀手同样可以在 60 秒后被队友解救：自行挣脱信息之外再单独显示救援状态，
                // 否则狼人玩家只会看到「自行挣脱」，误以为队友无法救援。
                y += 10;
            }
            if (comp.canBeRescued()) {
                if (comp.rescuer != null) {
                    // 有人正在解绳：显示剩余秒数
                    int remain = (KidnappedCCA.RESCUE_DURATION_TICKS - comp.rescueTicks + 19) / 20;
                    Component progress = Component.translatable("hud.noellesroles.kidnapped.rescue_progress", remain)
                            .withStyle(ChatFormatting.GREEN);
                    context.drawString(textRenderer, progress, x, y, 0xFFFFFF);
                } else {
                    // 中立显示「任意玩家」文案，其余显示「队友」文案
                    Component ready = Component.translatable(
                                    comp.isNeutralTarget ? "hud.noellesroles.kidnapped.neutral_rescue_ready"
                                            : "hud.noellesroles.kidnapped.rescue_ready")
                            .withStyle(ChatFormatting.GREEN);
                    context.drawString(textRenderer, ready, x, y, 0xFFFFFF);
                }
            } else {
                int remain = (comp.rescueUnlockTicks() - comp.kidnappedTicks + 19) / 20;
                Component cd = Component.translatable(
                        comp.isNeutralTarget ? "hud.noellesroles.kidnapped.neutral_rescue_cd"
                                : "hud.noellesroles.kidnapped.rescue_cd", remain);
                context.drawString(textRenderer, cd, x, y, 0xFFFF55);
            }
        });
    }
}
