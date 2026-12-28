package org.agmas.noellesroles.client;

import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedInventoryScreen;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.event.OnGetInstinctHighlight;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.client.event.CommonHudRenderCallback;
import org.agmas.noellesroles.client.screen.ZhensouzheLinkScreen;
import org.agmas.noellesroles.client.screen.ZhensouzheWatchScreen;
import org.agmas.noellesroles.game.roles.innocence.zhensouzhe.ZhensouzheHandler;
import org.agmas.noellesroles.packet.UnifiedSkillInputC2SPacket;
import org.agmas.noellesroles.packet.ZhensouzheLinkPacket;
import org.agmas.noellesroles.role.ModRoles;

import java.util.Objects;
import java.util.UUID;

/** 仅接管本地镜头，不让服务端移动侦搜者本体或控制目标。 */
public final class ZhensouzheClient {
    private static Player camera;
    private static UUID outline;

    private ZhensouzheClient() {}

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(ZhensouzheLinkPacket.ID, (packet, context) -> {
            var client = context.client();
            if (client.screen instanceof LimitedInventoryScreen && active(client)) {
                client.setScreen(new ZhensouzheLinkScreen(packet));
            }
        });
        OnGetInstinctHighlight.EVENT.register((entity, instinct) ->
                outline != null && entity instanceof Player && outline.equals(entity.getUUID()) ? 0xFF59EBE1 : -1);
        ClientTickEvents.END_CLIENT_TICK.register(ZhensouzheClient::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> reset(client));
        CommonHudRenderCallback.EVENT.register((g, delta) -> {
            var client = Minecraft.getInstance();
            var data = ZhensouzheHandler.of(client.player);
            if (data == null || data.target() == null || !active(client)) return;
            if (!data.watching()) {
                var target = client.level.getPlayerByUUID(data.target());
                var signal = data.signal();
                if (signal == null || StormClient.blocksSight()
                        || (target != null && target.shouldRenderAtSqrDistance(client.player.distanceToSqr(target)))) return;
                // 超出实体追踪或渲染范围时，用目标所在位置的透视框代替模型描边。
                var point = AgentListenStepHandler.worldToScreen(signal.x, signal.y + 0.9, signal.z);
                if (Float.isFinite(point.x) && Float.isFinite(point.y)) {
                    int x = Math.round(point.x), y = Math.round(point.y);
                    g.renderOutline(x - 4, y - 7, 9, 15, 0xFF182527);
                    g.renderOutline(x - 3, y - 6, 7, 13, 0xFF59EBE1);
                }
                return;
            }
            var info = client.player.connection.getPlayerInfo(data.target());
            var name = info == null ? "..." : info.getProfile().getName();
            var hint = Component.translatable("hud.zhensouzhe.watching", name, (data.remaining() + 19) / 20,
                    NoellesrolesClient.abilityBind.getTranslatedKeyMessage());
            int x = g.guiWidth() / 2;
            int half = client.font.width(hint) / 2 + 8;
            g.fill(x - half, 26, x + half, 43, 0xDD19130E);
            g.fill(x - half, 42, x - half + 2 * half * data.remaining() / ZhensouzheHandler.WATCH_TICKS, 43, SRETheme.GOLD);
            g.drawCenteredString(client.font, hint, x, 30, SRETheme.IVORY);
        });
    }

    public static boolean active(Minecraft client) {
        if (client.player == null || client.level == null || client.player.isSpectator() || !client.player.isAlive()) return false;
        var game = SREGameWorldComponent.KEY.get(client.level);
        return game.getGameStatus() == SREGameWorldComponent.GameStatus.ACTIVE && game.isRole(client.player, ModRoles.ZHENSOUZHE);
    }

    public static boolean cameraBound() {
        return camera != null;
    }

    public static boolean watching() {
        var data = ZhensouzheHandler.of(Minecraft.getInstance().player);
        return data != null && data.watching();
    }

    public static void press(Minecraft client) {
        if (watching()) {
            select(null);
        } else if (active(client)) {
            client.setScreen(new ZhensouzheWatchScreen());
        }
    }

    public static void select(UUID target) {
        ClientPlayNetworking.send(new UnifiedSkillInputC2SPacket(-1, RoleSkill.Phase.PRESS, target));
    }

    private static void tick(Minecraft client) {
        var data = ZhensouzheHandler.of(client.player);
        if (data == null || data.target() == null || !active(client)) {
            if (camera != null || outline != null) reset(client);
            return;
        }
        setOutline(data.watching() ? null : data.target());
        if (!data.watching()) return;
        Player target = client.level.getPlayerByUUID(data.target());
        if (target == null || target.isRemoved()) {
            restoreCamera(client);
        } else if (client.getCameraEntity() == client.player || client.getCameraEntity() == camera) {
            if (camera != target || client.getCameraEntity() != target) {
                camera = target;
                client.setCameraEntity(target);
            }
        }
    }

    private static void setOutline(UUID next) {
        if (Objects.equals(outline, next)) return;
        if (outline != null) SREClient.cachedHighLightMap.remove(outline);
        outline = next;
        if (outline != null) SREClient.cachedHighLightMap.remove(outline);
    }

    private static void restoreCamera(Minecraft client) {
        if (camera != null && client.getCameraEntity() == camera && client.player != null) {
            client.setCameraEntity(client.player);
        }
        camera = null;
    }

    private static void reset(Minecraft client) {
        restoreCamera(client);
        setOutline(null);
    }
}
