package io.wifi.starrailexpress.mixin.chat;

import net.exmo.sre.nametag.NameTagInventoryComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.scores.PlayerTeam;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 让 {@code Player#getDisplayName()} 带上「名片」（原有行为）与「称号」。
 *
 * <h2>为什么要改这里，而不是只靠 scoreboard team</h2>
 * 队伍 prefix/suffix 只在**渲染头顶名字牌 / 玩家列表**时生效。
 * 但聊天、瞄准准星上的名字、各种 {@code getDisplayName()} 文本都**不走**那条渲染路径，
 * 所以在这些地方看不到称号 —— 这就是"装备了称号但发消息时名字前没有"的原因。
 *
 * <p>称号来源按优先级：
 * <ol>
 * <li><b>玩家组件</b>（{@link TitleManager#equippedComponent}）—— 最可靠：
 *     服务端永远有数据；客户端靠 CCA 同步（可能晚一两 tick）。聊天（公屏）名字是
 *     **服务端**用这个结果拼出来的，所以服务端不会受"队伍被顶掉"影响；</li>
 * <li><b>记分板队伍</b>（{@link TitleManager#displayTitleFor}）—— 客户端没同步到组件时的兜底，
 *     也是头顶名牌 / 玩家列表的同款数据。</li>
 * </ol>
 *
 * <p>两者只会用其中一个，不会重复显示。
 *
 * <p>客户端也要生效：准星上的目标名是客户端渲染的，只在服务端加就没用。
 */
@Mixin(Player.class)
public class PlayerPrefixMixin {

    @Inject(method = "getDisplayName", at = @At("HEAD"), cancellable = true)
    public void getDisplayName(CallbackInfoReturnable<Component> cir) {
        Player self = (Player) (Object) this;

        // 1) 组件（最可靠，服务端一定有）
        MutableComponent equippedTitle = io.wifi.starrailexpress.content.title.TitleManager
                .equippedComponent(self);
        // 2) 组件读不到时退回队伍前缀（客户端还没同步到其他玩家的组件）
        MutableComponent teamTitle = equippedTitle == null
                ? io.wifi.starrailexpress.content.title.TitleManager.displayTitleFor(self)
                : null;

        // 原有「名片」：只在服务端有组件数据。原来就是**放在名字前面**，这里保持同样位置。
        MutableComponent nametag = null;
        if (self instanceof ServerPlayer serverPlayer) {
            try {
                nametag = NameTagInventoryComponent.KEY.get(serverPlayer).generate();
            } catch (Throwable ignored) {
                // 组件还没就绪时不影响名字显示
            }
        }

        // 什么都没有：保持原样，不要多包一层
        if (equippedTitle == null && teamTitle == null && nametag == null) {
            return;
        }

        MutableComponent out = Component.empty();
        if (nametag != null) {
            out.append(nametag);
        }
        if (equippedTitle != null) {
            // 组件里的称号（含名字前后的空格）+ 名字；严格按 prefix/suffix 顺序拼接。
            // 不能用 formatNameForTeam：对局中玩家的队伍是 harpymodloader_game，里面没有称号。
            if (io.wifi.starrailexpress.content.title.TitleManager.isEquippedSuffix(self)) {
                out.append(self.getName());
                out.append(equippedTitle);
            } else {
                out.append(equippedTitle);
                out.append(self.getName());
            }
        } else if (teamTitle != null) {
            // 优先使用带完整 RGB 颜色的 teamTitle，兼容旧档记分板队伍可能缺少颜色的情况
            PlayerTeam team = self.getTeam();
            String teamTitleId = io.wifi.starrailexpress.content.title.TitleManager.titleIdFromTeam(team);
            boolean isSuffix = teamTitleId != null
                    ? io.wifi.starrailexpress.content.title.TitleManager.clientIsSuffix(teamTitleId)
                    : (team != null && team.getPlayerSuffix() != null && !team.getPlayerSuffix().getString().isEmpty());
            if (isSuffix) {
                out.append(self.getName());
                out.append(teamTitle);
            } else {
                out.append(teamTitle);
                out.append(self.getName());
            }
        } else {
            Component base = cir.getReturnValue();
            if (base == null) {
                base = Component.literal(self.getName().getString());
            }
            out.append(base);
        }
        cir.setReturnValue(out);
    }
}
