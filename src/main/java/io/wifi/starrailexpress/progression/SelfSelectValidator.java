package io.wifi.starrailexpress.progression;

import io.wifi.starrailexpress.api.SRERole;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.harpymodloader.Harpymodloader;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.agmas.harpymodloader.modded_murder.RoleAssignmentManager;

/**
 * 自选职业卡的「开始前复查」。
 *
 * <p>玩家用自选卡选职业发生在开局之前，而两件事可能在那之后才确定/变化：
 * <ol>
 * <li><b>地图</b>：特殊地图职业（雪原猎手、重刑犯…）只在特定地图刷新。
 * 选卡后地图若被换掉，这个选择就不该再生效，自选卡要退还；</li>
 * <li><b>人数</b>：开局瞬间的人数才是最终值，可能和选卡时不同。</li>
 * </ol>
 *
 * <p>因此在真正分配角色之前统一复查一遍：不满足就**撤销占位 + 退还自选卡 + 广播说明**。
 * 这样无论"选卡时判断"还是"开局时判断"，最终结果都由实际地图/人数决定。
 */
public final class SelfSelectValidator {

    private SelfSelectValidator() {
    }

    public static Map<UUID, SRERole> selectForRound(ServerLevel level, List<ServerPlayer> players) {
        Map<UUID, SRERole> accepted = new LinkedHashMap<>();
        String map = io.wifi.starrailexpress.cca.AreasWorldComponent.KEY.get(level).mapName;
        for (ServerPlayer player : players) {
            SRERole role = Harpymodloader.FORCED_MODDED_ROLE_FLIP.get(player.getUUID());
            if (role == null) {
                continue;
            }
            List<SRERole> proposed = new ArrayList<>(accepted.values());
            proposed.add(role);
            List<SRERole> required = RoleAssignmentManager.getRequiredRoles(proposed);
            if (SelfSelectGate.checkForRound(role, players, map) != SelfSelectGate.Deny.NONE
                    || required.isEmpty() || required.size() > players.size()
                    || proposed.stream().filter(r -> r == role).count() > Harpymodloader.getRoleCapacity(role)) {
                SelfSelectClaimService.refundAndNotify(player, role, null);
                continue;
            }
            accepted.put(player.getUUID(), role);
        }
        // 平民卡指定的具体平民职业：同职业多人时随机抽取（不是先来后到）。
        // 自选职业卡的占位先处理，因此热门职业被自选先占满时，平民卡选择者会失败退卡。
        resolveCivilianChoices(level, players, map, accepted);
        return accepted;
    }

    /**
     * 把平民卡选择的职业落成本局的强制职业。
     *
     * <p>多人选择同一职业时，名额按 {@code ROLE_MAX} 用**随机顺序**分配，输家退卡并提示。
     */
    private static void resolveCivilianChoices(ServerLevel level, List<ServerPlayer> players, @Nullable String map,
            Map<UUID, SRERole> accepted) {
        List<ServerPlayer> pickers = new ArrayList<>();
        for (ServerPlayer player : players) {
            if (PendingRoleCards.civilianChoice(player.getUUID()) != null
                    && Harpymodloader.FORCED_MODDED_ROLE_FLIP.get(player.getUUID()) == null) {
                pickers.add(player);
            }
        }
        if (pickers.isEmpty()) {
            return;
        }
        shuffle(pickers, level.random);
        for (ServerPlayer player : pickers) {
            SRERole role = PendingRoleCards.civilianChoice(player.getUUID());
            if (role == null) {
                continue;
            }
            List<SRERole> proposed = new ArrayList<>(accepted.values());
            proposed.add(role);
            List<SRERole> required = RoleAssignmentManager.getRequiredRoles(proposed);
            if (SelfSelectGate.checkForRound(role, players, map) != SelfSelectGate.Deny.NONE
                    || required.isEmpty() || required.size() > players.size()) {
                PendingRoleCards.refundFaction(player,
                        Component.translatable("message.sre.pass.faction.civilian_invalid",
                                Harpymodloader.getRoleName(role)));
                continue;
            }
            if (proposed.stream().filter(r -> r == role).count() > Harpymodloader.getRoleCapacity(role)) {
                // 名额被抢先（可能来自自选卡，也可能是同职业的平民卡随机抽输了）
                PendingRoleCards.refundFaction(player,
                        Component.translatable("message.sre.pass.faction.civilian_lost",
                                Harpymodloader.getRoleName(role)));
                continue;
            }
            accepted.put(player.getUUID(), role);
            // 轮抽模式后续按 FORCED_MODDED_ROLE_FLIP 找强制职业，这里同步进去
            Harpymodloader.addToForcedRoles(role, player);
        }
    }

    private static <T> void shuffle(List<T> list, net.minecraft.util.RandomSource random) {
        for (int i = list.size() - 1; i > 0; i--) {
            java.util.Collections.swap(list, i, random.nextInt(i + 1));
        }
    }

    /**
     * 复查并撤销无效的自选占位，同时退还自选卡。
     *
     * @param serverLevel 本局所在世界（用于取地图）
     * @param currentMap  本局实际地图名
     * @param players     本局玩家
     * @return 被撤销的占位数量
     */
    public static int revalidate(ServerLevel serverLevel, @Nullable String currentMap,
            List<ServerPlayer> players) {
        if (players == null || players.isEmpty()) {
            return 0;
        }
        // 复制一份遍历：下面会改动 FORCED_MODDED_ROLE_FLIP
        var forced = new ArrayList<>(Harpymodloader.FORCED_MODDED_ROLE_FLIP.entrySet());
        int revoked = 0;
        for (var entry : forced) {
            UUID uuid = entry.getKey();
            SRERole role = entry.getValue();
            if (role == null) {
                continue;
            }
            SelfSelectGate.Deny deny = SelfSelectGate.checkForRound(role, players, currentMap);
            if (deny == SelfSelectGate.Deny.NONE) {
                continue;
            }
            revoked++;
            ServerPlayer player = findPlayer(players, uuid);
            // 统一退还入口：撤销占位 + 退卡 + 用「阵营卡同款」提示通知玩家。
            // 注意：**即使玩家不在本局名单里也要退还**（他可能中途离线/被移出 ready），
            // 所以这里用 server 的玩家列表再兜一次，避免"卡被吃了但没人退"。
            ServerPlayer target = player != null ? player : findOnline(serverLevel, uuid);
            boolean refunded = SelfSelectClaimService.refundAndNotify(target, role,
                    refundMessage(role, deny, currentMap, players.size()));
            if (target == null) {
                Harpymodloader.releaseSelfForcedRole(role, uuid);
            }
            org.agmas.noellesroles.Noellesroles.LOGGER.info(
                    "[SelfSelect] 撤销 {} 的自选职业 {}（原因 {}，地图 {}，人数 {}），退款={}",
                    uuid, role.identifier(), deny, currentMap, players.size(), refunded);
        }
        return revoked;
    }

    /** 在本局名单之外，再从服务器在线列表里找一次（玩家可能中途离线/被移出 ready） */
    @Nullable
    private static ServerPlayer findOnline(ServerLevel level, UUID uuid) {
        if (level == null || level.getServer() == null) {
            return null;
        }
        return level.getServer().getPlayerList().getPlayer(uuid);
    }

    @Nullable
    private static ServerPlayer findPlayer(List<ServerPlayer> players, UUID uuid) {
        for (ServerPlayer p : players) {
            if (p.getUUID().equals(uuid)) {
                return p;
            }
        }
        return null;
    }

    private static Component refundMessage(SRERole role, SelfSelectGate.Deny deny,
            @Nullable String map, int playerCount) {
        if (deny == SelfSelectGate.Deny.WRONG_MAP) {
            return Component.translatable("message.sre.pass.selfselect_wrong_map",
                    Harpymodloader.getRoleName(role),
                    map == null ? "?" : map);
        }
        if (deny == SelfSelectGate.Deny.PLAYER_COUNT) {
            return Component.translatable("message.sre.pass.selfselect_player_count",
                    Harpymodloader.getRoleName(role),
                    SelfSelectGate.describeRequirement(role),
                    playerCount);
        }
        return Component.translatable("message.sre.pass.selfselect_not_selectable",
                Harpymodloader.getRoleName(role));
    }
}
