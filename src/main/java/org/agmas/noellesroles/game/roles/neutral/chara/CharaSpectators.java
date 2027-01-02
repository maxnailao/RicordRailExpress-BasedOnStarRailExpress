package org.agmas.noellesroles.game.roles.neutral.chara;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.component.DeathPenaltyComponent;
import org.agmas.noellesroles.init.ModEventsRegister;
import pro.fazeclan.river.stupid_express.modifier.refugee.cca.RefugeeComponent;

/** 只登记本次计划内确认死亡的玩家。语音和网络线程只读 UUID，不访问世界组件。 */
public final class CharaSpectators {
    private record Death(ServerLevel level, UUID owner, boolean judge) {}
    private static final ConcurrentHashMap<UUID, Death> deaths = new ConcurrentHashMap<>();

    private CharaSpectators() {}

    public static boolean restricted(UUID id) {
        return deaths.containsKey(id);
    }

    public static boolean follows(UUID id, UUID camera) {
        var death = deaths.get(id);
        return death != null && death.owner.equals(camera);
    }

    public static void beforeSpectating(ServerPlayer player) {
        var level = player.serverLevel();
        var state = RefugeeComponent.KEY.get(level);
        UUID owner = state.charaRewindOwner();
        if (owner == null || owner.equals(player.getUUID())) return;
        var death = new Death(level, owner, CharaMeta.isJudge(player));
        deaths.put(player.getUUID(), death);
        lock(player, death);
    }

    private static void lock(ServerPlayer player, Death death) {
        var penalty = DeathPenaltyComponent.KEY.get(player);
        if (penalty.stickyPenalty || penalty.limitPos != null || penalty.limitCameraUUID != null && penalty.hasPenalty()) return;
        // setCamera 会传送玩家，必须等掉落物在死亡地点生成后再由组件接管镜头。
        penalty.limitCameraUUID = death.owner;
        penalty.setPenalty(-1, true);
    }

    static void enter(ServerPlayer player, boolean reconnect) {
        var death = deaths.get(player.getUUID());
        if (death == null || player.serverLevel() != death.level) return;
        lock(player, death);
        send(player, reconnect ? "resume" : "death", death);
    }

    private static void send(ServerPlayer player, String action, Death death) {
        var tag = new CompoundTag();
        tag.putString("afterlife", action);
        tag.putBoolean("judge", death.judge);
        tag.putUUID("owner", death.owner);
        ServerPlayNetworking.send(player, new CharaPackets.State(tag));
    }

    public static void tick(ServerLevel level) {
        if (deaths.isEmpty()) return;
        deaths.forEach((id, death) -> {
            if (death.level != level) return;
            try {
                var player = level.getServer().getPlayerList().getPlayer(id);
                if (player == null || player.hasDisconnected()) return;
                if (!player.isSpectator()) release(id, death, "revive");
                else lock(player, death);
            } catch (RuntimeException | LinkageError error) {
                Noellesroles.LOGGER.warn("Chara spectator tick {}", id, error);
            }
        });
    }

    public static void finish(ServerLevel level, String action) {
        deaths.forEach((id, death) -> {
            if (death.level == level) release(id, death, action);
        });
    }

    private static void release(UUID id, Death death, String action) {
        if (!deaths.remove(id, death)) return;
        try {
            var player = death.level.getServer().getPlayerList().getPlayer(id);
            if (player == null || player.hasDisconnected()) return;
            var penalty = DeathPenaltyComponent.KEY.get(player);
            if (death.owner.equals(penalty.limitCameraUUID)) {
                penalty.clear();
                if (player.isSpectator() && action.equals("cancel")) ModEventsRegister.handleDeathPenalty(player);
            }
            send(player, action, death);
        } catch (RuntimeException | LinkageError error) {
            Noellesroles.LOGGER.warn("Chara spectator release {}", id, error);
        }
    }
}
