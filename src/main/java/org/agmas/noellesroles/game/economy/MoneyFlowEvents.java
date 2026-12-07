package org.agmas.noellesroles.game.economy;

import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.event.OnGameStarted;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;

/** 金币账本随对局和玩家连接清理。 */
public final class MoneyFlowEvents {

    private MoneyFlowEvents() {
    }

    public static void register() {
        // 一局一份账本
        OnGameStarted.EVENT.register(serverLevel -> MoneyFlow.resetAll());
        OnGameEnd.EVENT.register((serverLevel, gameWorldComponent) -> MoneyFlow.resetAll());

        // 玩家断线即丢弃其流水，避免长局累积（每局还会 resetAll，双保险）
        ServerPlayConnectionEvents.DISCONNECT.register(
                (handler, server) -> MoneyFlow.reset(handler.getPlayer().getUUID()));
    }
}
