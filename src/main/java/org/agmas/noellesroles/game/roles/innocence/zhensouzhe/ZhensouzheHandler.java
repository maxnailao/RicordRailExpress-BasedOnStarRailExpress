package org.agmas.noellesroles.game.roles.innocence.zhensouzhe;

import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.api.data.RoleDataContext;
import io.wifi.starrailexpress.api.impl.SimpleRoleData;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.SecurityCameraChunkTickets;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.packet.ZhensouzheLinkPacket;
import org.agmas.noellesroles.role.ModRoles;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/** 每名侦搜者独立持有一道题和当前侦搜效果，只有本人收到目标信息。 */
public final class ZhensouzheHandler extends SimpleRoleData {
    public static final int QUERY_COST = 75;
    public static final int WATCH_COST = 125;
    public static final int WATCH_TICKS = 8 * 20;
    public static final int LINK_TICKS = 60 * 20;
    private static final String MESSAGE = "message.noellesroles.zhensouzhe.";

    private ZhensouzheLinkPacket puzzle;
    private int puzzleTicks;
    private SecurityCameraChunkTickets.View view;
    private UUID target;
    private Vec3 signal;
    private boolean watching;
    private int remaining;

    public ZhensouzheHandler(RoleDataContext context) {
        super(context);
    }

    public static ZhensouzheHandler of(Player player) {
        return player == null ? null : RoleData.getNullable(ZhensouzheHandler.class, player);
    }

    public UUID target() { return remaining > 0 ? target : null; }
    public boolean watching() { return watching && remaining > 0; }
    public int remaining() { return remaining; }
    public Vec3 signal() { return signal; }

    private static boolean available(ServerPlayer scout) {
        var game = SREGameWorldComponent.KEY.get(scout.level());
        return game.getGameStatus() == SREGameWorldComponent.GameStatus.ACTIVE
                && game.isRole(scout, ModRoles.ZHENSOUZHE) && alive(scout)
                && !scout.hasEffect(ModEffects.SAFE_TIME) && !scout.hasEffect(ModEffects.SKILL_BANED)
                && !scout.hasEffect(ModEffects.SKILL_FREEZED);
    }

    private static boolean alive(Player player) {
        return player != null && player.isAlive() && GameUtils.isPlayerAliveAndSurvival(player);
    }

    private static void error(ServerPlayer scout, String key, Object... args) {
        scout.displayClientMessage(Component.translatable(MESSAGE + key, args).withStyle(ChatFormatting.RED), true);
    }

    private static boolean affordable(ServerPlayer scout, int cost) {
        if (SREPlayerShopComponent.KEY.get(scout).balance >= cost) return true;
        error(scout, "insufficient_gold", cost);
        return false;
    }

    /** 题目绑定目标和一次性编号。完成时重新检查余额和玩家状态，不预先透露生死。 */
    public static void link(ServerPlayer scout, ZhensouzheLinkPacket packet) {
        var data = of(scout);
        if (data == null || data.watching || !available(scout)) return;
        if (packet.session() != 0) {
            var puzzle = data.puzzle;
            if (puzzle == null || packet.session() != puzzle.session() || !packet.target().equals(puzzle.target())) {
                error(scout, "expired");
                return;
            }
            data.puzzle = null;
            if (!matches(puzzle.wires(), packet.wires())) return;
        }
        var target = scout.level().getPlayerByUUID(packet.target());
        if (!(target instanceof ServerPlayer other) || other == scout || other.hasDisconnected()
                || SecurityCameraChunkTickets.getView(scout) != data.view) {
            error(scout, "unavailable");
            return;
        }
        if (!affordable(scout, QUERY_COST)) return;
        if (packet.session() == 0) {
            var labels = new ArrayList<>(List.of("A", "B", "C", "D"));
            do {
                Collections.shuffle(labels);
            } while (String.join("", labels).equals("ABCD"));
            data.puzzle = new ZhensouzheLinkPacket(packet.target(), scout.getRandom().nextLong() | 1L,
                    String.join("", labels));
            data.puzzleTicks = LINK_TICKS;
            ServerPlayNetworking.send(scout, data.puzzle);
            return;
        }

        SREPlayerShopComponent.KEY.get(scout).addToBalance(-QUERY_COST);
        var role = SREGameWorldComponent.KEY.get(scout.level()).getRole(other);
        // 保留布袋鬼和小透明原有的侦搜干扰。
        if (role == ModRoles.MA_CHEN_XU || role == ModRoles.GHOST) {
            scout.displayClientMessage(Component.translatable(MESSAGE +
                    (role == ModRoles.MA_CHEN_XU ? "target_kuroito" : "target_ghost"))
                    .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), true);
            return;
        }
        boolean alive = alive(other);
        scout.displayClientMessage(Component.translatable(MESSAGE + (alive ? "target_alive" : "target_dead"),
                other.getName()).withStyle(alive ? ChatFormatting.GREEN : ChatFormatting.RED), true);
        if (alive) data.start(scout, other, false);
    }

    static boolean matches(String labels, String rows) {
        if (rows.length() != 4) return false;
        for (int i = 0; i < 4; i++) {
            int row = rows.charAt(i) - '0';
            if (row < 0 || row >= 4 || labels.charAt(row) != 'A' + i) return false;
        }
        return true;
    }

    /** 技能键无目标时只结束当前窥视，退出不触发第二次施法或扣费。 */
    public static boolean watch(RoleSkill.RoleSkillContext context) {
        var scout = context.player();
        var data = of(scout);
        if (data == null) return false;
        if (context.target() == null) {
            if (data.watching) data.stop(scout);
            return false;
        }
        if (data.watching || !available(scout) || !affordable(scout, WATCH_COST)) return false;
        if (!(scout.level().getPlayerByUUID(context.target()) instanceof ServerPlayer other)
                || other == scout || !alive(other) || other.isSpectator() || other.hasDisconnected()
                || SecurityCameraChunkTickets.getView(scout) != data.view) {
            error(scout, "unavailable");
            return false;
        }
        SREPlayerShopComponent.KEY.get(scout).addToBalance(-WATCH_COST);
        data.start(scout, other, true);
        return true;
    }

    private void start(ServerPlayer scout, ServerPlayer other, boolean watch) {
        puzzle = null;
        target = other.getUUID();
        watching = watch;
        remaining = watch ? WATCH_TICKS : 2 * 20;
        signal = watch ? null : other.position();
        syncTo(scout); // 先启用客户端远端区块缓存，再下发目标附近区块。
        if (watch) view = SecurityCameraChunkTickets.trackTarget(scout, other);
        other.displayClientMessage(Component.translatable(MESSAGE + (watch ? "watched" : "exposed"))
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), true);
    }

    @Override
    public void serverTick() {
        if (puzzle == null && target == null) return;
        ServerPlayer scout = (ServerPlayer) player;
        if (!available(scout)) {
            clear();
            return;
        }
        if (puzzle != null && --puzzleTicks <= 0) puzzle = null;
        if (target == null) return;
        if (--remaining <= 0 || (watching && SecurityCameraChunkTickets.getView(scout) != view)
                || !(scout.level().getPlayerByUUID(target) instanceof ServerPlayer other)
                || !alive(other) || other.hasDisconnected() || (watching && other.isSpectator())) {
            stop(scout);
        } else if (watching && !other.chunkPosition().equals(new ChunkPos(view.cameraPos()))) {
            view = SecurityCameraChunkTickets.trackTarget(scout, other);
        } else if (!watching && remaining % 4 == 0 && !other.position().equals(signal)) {
            // 描边只同步目标位置，不把远端区块和周围其他玩家一起发给侦搜者。
            signal = other.position();
            syncTo(scout);
        }
    }

    private void stop(ServerPlayer scout) {
        if (view != null && SecurityCameraChunkTickets.getView(scout) == view) {
            SecurityCameraChunkTickets.untrackForPlayer(scout);
        }
        view = null;
        target = null;
        signal = null;
        watching = false;
        remaining = 0;
        if (!scout.hasDisconnected()) syncTo(scout);
    }

    @Override
    public void clear() {
        puzzle = null;
        if (target != null && player instanceof ServerPlayer scout) stop(scout);
    }

    @Override
    public void clientTick() {
        if (remaining > 0) remaining--;
    }

    @Override
    public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        if (target != null) tag.putUUID("target", target);
        if (signal != null) {
            tag.putDouble("x", signal.x);
            tag.putDouble("y", signal.y);
            tag.putDouble("z", signal.z);
        }
        tag.putBoolean("watching", watching);
        tag.putInt("remaining", remaining);
    }

    @Override
    public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        if (!player.level().isClientSide) {
            clear(); // 回溯不恢复临时镜头和已经释放的区块票据。
            return;
        }
        target = tag.hasUUID("target") ? tag.getUUID("target") : null;
        signal = tag.contains("x") ? new Vec3(tag.getDouble("x"), tag.getDouble("y"), tag.getDouble("z")) : null;
        watching = tag.getBoolean("watching");
        remaining = tag.getInt("remaining");
    }
}
