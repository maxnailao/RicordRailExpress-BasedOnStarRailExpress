package io.wifi.starrailexpress.battlepass.client;

import io.wifi.starrailexpress.battlepass.network.PassAdminDataS2CPayload;
import io.wifi.starrailexpress.battlepass.network.PassDossierRevealS2CPayload;
import io.wifi.starrailexpress.battlepass.network.PassSeasonConfigS2CPayload;
import io.wifi.starrailexpress.battlepass.network.PassToastS2CPayload;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

/**
 * 赛季通行证客户端网络接收器与 HUD 注册（统一由 {@code SREClient} 调用）。
 */
@Environment(EnvType.CLIENT)
public final class BattlePassClientNetwork {
    private static boolean registered = false;

    private BattlePassClientNetwork() {
    }

    public static void register() {
        if (registered) return;
        registered = true;

        PassToastHud.register();

        ClientPlayNetworking.registerGlobalReceiver(PassSeasonConfigS2CPayload.ID, (payload, ctx) ->
                ctx.client().execute(() -> BattlePassClientCache.updateConfig(payload.seasonJson(), payload.globalJson())));

        ClientPlayNetworking.registerGlobalReceiver(PassToastS2CPayload.ID, (payload, ctx) ->
                ctx.client().execute(() -> PassToastHud.push(payload)));

        ClientPlayNetworking.registerGlobalReceiver(PassDossierRevealS2CPayload.ID, (payload, ctx) ->
                ctx.client().execute(() -> {
                    BattlePassClientCache.onDossierReveal(payload);
                    if (ctx.client().screen instanceof BattlePassScreen passScreen) {
                        passScreen.onDossierRevealed(payload);
                    }
                }));

        ClientPlayNetworking.registerGlobalReceiver(PassAdminDataS2CPayload.ID, (payload, ctx) ->
                ctx.client().execute(() -> {
                    BattlePassClientCache.AdminSnapshot snap = BattlePassClientCache.updateAdminData(payload);
                    if (ctx.client().screen instanceof BattlePassAdminScreen adminScreen) {
                        adminScreen.applySnapshot(snap);
                    } else if (payload.openScreen()) {
                        ctx.client().setScreen(new BattlePassAdminScreen(ctx.client().screen, snap));
                    }
                }));

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            BattlePassClientCache.clear();
            PassToastHud.reset();
        });
    }
}
