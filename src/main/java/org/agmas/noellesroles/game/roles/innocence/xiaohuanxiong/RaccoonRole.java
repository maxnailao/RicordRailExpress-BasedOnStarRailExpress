package org.agmas.noellesroles.game.roles.innocence.xiaohuanxiong;

import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.api.replay.GameReplayUtils;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.event.OnGameStarted;
import io.wifi.starrailexpress.event.OnPlayerDeathWithKiller;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.game.economy.MoneyFlow;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role.RoleSeries;

import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;

public final class RaccoonRole extends NormalRole {
    public static final int ALLY_COLOR = 0xFFFFB638;
    private static final int COST = 100;
    private static final String MESSAGE = "message.noellesroles.xiaohuanxiong.";
    private static final Map<ServerLevel, Report> LATEST = new WeakHashMap<>();

    public RaccoonRole(ResourceLocation id) {
        super(id, 0xC69C79, true, false, MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false);
    }

    public static void registerEvents() {
        OnGameStarted.EVENT.register(LATEST::remove);
        OnGameEnd.EVENT.register((level, game) -> LATEST.remove(level));
        OnPlayerDeathWithKiller.EVENT.register(RaccoonRole::recordDeath);
    }

    private static boolean active(Player player, SREGameWorldComponent game) {
        return game.isRunning() && game.isRole(player, ModRoles.XIAOHUANXIONG)
                && player.isAlive() && GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player);
    }

    public static boolean canSee(Player self, Player member) {
        if (self == null || self == member) return false;
        var game = SREGameWorldComponent.getInstance(self);
        return active(self, game) && RoleSeries.ZAPI_ALLIANCE.contains(game.getRole(member))
                && member.isAlive() && GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(member);
    }

    /** 只记录确认死亡的事件；在后续转职、复活或离线前截取职业名，不保留凶手身份。 */
    private static void recordDeath(Player victim, Player killer, ResourceLocation cause) {
        if (!(victim.level() instanceof ServerLevel level)) return;
        var game = SREGameWorldComponent.KEY.get(level);
        if (!game.isRunning()) return;

        var killerRole = killer == null ? null : game.getRole(killer);
        Component roleName;
        if (killer == null) roleName = Component.translatable(MESSAGE + "none");
        else if (killer == victim) roleName = Component.translatable(MESSAGE + "self");
        else if (killerRole == null) roleName = Component.translatable(MESSAGE + "unknown");
        else roleName = killerRole.getName().copy();

        String name = victim.getGameProfile().getName();
        LATEST.put(level, new Report(name, GameUtils.getTicksFromGameStart(level), cause, roleName));
        var member = game.getRole(victim);
        if (!RoleSeries.ZAPI_ALLIANCE.contains(member)) return;
        for (var observer : level.players()) {
            if (observer != victim && active(observer, game)) {
                observer.sendSystemMessage(Component.translatable(MESSAGE + "alert", name, member.getName())
                        .withStyle(ChatFormatting.GOLD));
            }
        }
    }

    public static boolean query(ServerPlayer player) {
        var game = SREGameWorldComponent.getInstance(player);
        if (!active(player, game) || !game.isSkillAvailable || player.hasEffect(ModEffects.SKILL_BANED)
                || player.hasEffect(ModEffects.SAFE_TIME)) return false;
        Report report = LATEST.get(player.serverLevel());
        if (report == null) {
            player.displayClientMessage(Component.translatable(MESSAGE + "empty"), true);
            return false;
        }
        var shop = SREPlayerShopComponent.KEY.get(player);
        if (shop.balance < COST) {
            player.displayClientMessage(Component.translatable("message.noellesroles.insufficient_funds_money", COST), true);
            return false;
        }
        Component message = report.message();
        shop.spendCoins(COST, MoneyFlow.ExpenseType.SKILL);
        player.sendSystemMessage(message);
        return true;
    }

    private record Report(String victim, long tick, ResourceLocation cause, Component killerRole) {
        Component message() {
            long seconds = Math.max(0, tick / 20);
            String time = String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60);
            Component reason = cause == null ? Component.translatable(MESSAGE + "unknown")
                    : GameReplayUtils.getItemDisplayName(cause);
            return Component.translatable(MESSAGE + "report", victim, time, reason, killerRole)
                    .withStyle(ChatFormatting.AQUA);
        }
    }
}
