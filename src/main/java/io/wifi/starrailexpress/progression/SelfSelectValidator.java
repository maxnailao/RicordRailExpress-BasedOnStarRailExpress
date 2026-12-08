package io.wifi.starrailexpress.progression;

import io.wifi.starrailexpress.api.GameMode;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import org.agmas.harpymodloader.Harpymodloader;
import org.agmas.harpymodloader.modded_murder.RoleAssignmentManager;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.init.InitModRolesMax;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 自选职业卡与平民卡指定职业的「开始前权威复查与阵营配额裁决」。
 *
 * <p>严格对齐自然刷新规则：
 * <ol>
 * <li><b>游戏模式门禁</b>：不支持职业卡或该模式下禁用的职业（如职业变换禁傀儡师、躲猫猫禁杀手/中立/魔术师、邪恶战争仅限非禁选杀手）立即退卡；</li>
 * <li><b>禁用表与绑定同伴门禁</b>：预设自动切换或管理员禁用了目标职业或其必需的绑定职业时立即退卡；</li>
 * <li><b>人数与地图门禁</b>：含彩蛋/东方/特殊警长/智障组/坠木组门槛、特殊地图、spawnInfo 地图以及红美铃可跳跃地图限制；</li>
 * <li><b>阵营预算与特殊警长上限</b>：严格按先来后到顺序扣减本局杀手位、警长位、中立位及特殊警长名额（计入 {@code occupiedRoleCount}），超额者自动退卡并说明原因。</li>
 * </ol>
 */
public final class SelfSelectValidator {

    private SelfSelectValidator() {
    }

    public static Map<UUID, SRERole> selectForRound(ServerLevel level, List<ServerPlayer> players) {
        Map<UUID, SRERole> accepted = new LinkedHashMap<>();
        if (players == null || players.isEmpty()) {
            return accepted;
        }
        SREGameWorldComponent gameComp = SREGameWorldComponent.KEY.get(level);
        GameMode mode = gameComp == null ? null : gameComp.getGameMode();
        String map = AreasWorldComponent.KEY.get(level).mapName;

        // 按先来后到（PendingRoleCards.claimOrder）排在前面，其余管理员 /forceRole 紧随其后
        Map<UUID, ServerPlayer> participantById = new LinkedHashMap<>();
        for (ServerPlayer player : players) {
            participantById.put(player.getUUID(), player);
        }
        Set<UUID> orderedClaimants = new LinkedHashSet<>();
        for (UUID uuid : PendingRoleCards.claimOrder()) {
            if (participantById.containsKey(uuid) && Harpymodloader.FORCED_MODDED_ROLE_FLIP.containsKey(uuid)) {
                orderedClaimants.add(uuid);
            }
        }
        for (ServerPlayer player : players) {
            if (Harpymodloader.FORCED_MODDED_ROLE_FLIP.containsKey(player.getUUID())) {
                orderedClaimants.add(player.getUUID());
            }
        }

        boolean expandCompanions = mode == null || mode.shouldExpandSelfSelectCompanions();
        for (UUID uuid : orderedClaimants) {
            ServerPlayer player = participantById.get(uuid);
            SRERole role = Harpymodloader.FORCED_MODDED_ROLE_FLIP.get(uuid);
            if (player == null || role == null) {
                continue;
            }
            List<SRERole> proposed = new ArrayList<>(accepted.values());
            proposed.add(role);

            SelfSelectGate.Deny singleDeny = SelfSelectGate.checkForRound(level, mode, role, players, map, proposed);
            if (singleDeny != SelfSelectGate.Deny.NONE) {
                refundOrRelease(player, role, refundMessage(role, singleDeny, mode, map, players.size()));
                continue;
            }

            List<SRERole> required = resolveRequiredRoles(proposed, expandCompanions);
            if (required.isEmpty()) {
                refundOrRelease(player, role,
                        Component.translatable("message.sre.pass.selfselect_opposing", Harpymodloader.getRoleName(role)));
                continue;
            }
            if (proposed.stream().filter(r -> r == role).count() > Harpymodloader.getRoleCapacity(role)) {
                refundOrRelease(player, role,
                        Component.translatable("message.sre.pass.selfselect_claimed_self",
                                Harpymodloader.getRoleName(role), Harpymodloader.getRoleCapacity(role)));
                continue;
            }

            SelfSelectGate.Deny groupDeny = SelfSelectGate.checkGroupMembersForRound(level, mode, required, players, map);
            if (groupDeny != SelfSelectGate.Deny.NONE) {
                refundOrRelease(player, role, refundMessage(role, groupDeny, mode, map, players.size()));
                continue;
            }

            if (!withinRoundBudgets(mode, required, players.size(), expandCompanions)) {
                refundOrRelease(player, role,
                        Component.translatable("message.sre.pass.selfselect_faction_full",
                                Harpymodloader.getRoleName(role)));
                continue;
            }

            accepted.put(uuid, role);
        }

        // 平民卡指定的具体平民职业：同职业多人时随机抽取（不是先来后到）。
        // 自选职业卡的占位先处理，因此热门职业或配额被自选先占满时，平民卡选择者会失败退卡。
        resolveCivilianChoices(level, mode, players, map, accepted, expandCompanions);
        return accepted;
    }

    private static List<SRERole> resolveRequiredRoles(List<SRERole> proposed, boolean expandCompanions) {
        if (expandCompanions) {
            return RoleAssignmentManager.getRequiredRoles(proposed);
        }
        // 不展开同伴的模式（如邪恶战争）：仅校验自身之间是否存在互斥冲突
        for (int i = 0; i < proposed.size(); i++) {
            for (int j = i + 1; j < proposed.size(); j++) {
                if (RoleAssignmentManager.areOpposing(proposed.get(i), proposed.get(j))) {
                    return List.of();
                }
            }
        }
        return new ArrayList<>(proposed);
    }

    /**
     * 校验提议的完整必需职业组是否满足本局的总名额、各阵营预算、特殊警长上限与最少好人存活位要求。
     */
    private static boolean withinRoundBudgets(@Nullable GameMode mode, List<SRERole> required,
            int playerCount, boolean expandCompanions) {
        int maxTotal = mode != null ? mode.getSelfSelectMaxTotalRoles(playerCount) : playerCount;
        if (required.size() > playerCount || required.size() > maxTotal) {
            return false;
        }
        int budgetK = mode != null ? mode.getSelfSelectKillerBudget(playerCount)
                : org.agmas.harpymodloader.commands.RoleCountManager.getKillerCount(playerCount);
        int budgetV = mode != null ? mode.getSelfSelectVigilanteBudget(playerCount)
                : org.agmas.harpymodloader.commands.RoleCountManager.getVigilanteCount(playerCount);
        int budgetN = mode != null ? mode.getSelfSelectNeutralBudget(playerCount)
                : org.agmas.harpymodloader.commands.RoleCountManager.getNeutralCount(playerCount);

        int specialVigilanteLimit = Integer.MAX_VALUE;
        try {
            NoellesRolesConfig cfg = NoellesRolesConfig.instance();
            if (cfg != null) {
                specialVigilanteLimit = InitModRolesMax.getSpecialVigilanteLimit(playerCount, cfg);
            }
        } catch (Throwable ignored) {
        }

        int usedK = 0;
        int usedV = 0;
        int usedN = 0;
        int usedSpecialVigilante = 0;
        int nonInnocentHeads = 0;

        for (SRERole member : required) {
            int cost = expandCompanions ? SelfSelectGate.getExpandedSlotCost(member) : 1;
            if (SelfSelectGate.isKillerPoolRole(member) || (!expandCompanions && member.canUseKiller())) {
                usedK += cost;
            } else if (SelfSelectGate.isVigilantePoolRole(member)) {
                usedV += cost;
            } else if (SelfSelectGate.isNeutralPoolRole(member)) {
                usedN += cost;
            }
            if (member.isSpecialVigilante()) {
                usedSpecialVigilante++;
            }
            if (!member.isInnocent()) {
                nonInnocentHeads++;
            }
        }

        if (usedK > budgetK || usedV > budgetV || usedN > budgetN || usedSpecialVigilante > specialVigilanteLimit) {
            return false;
        }
        // 谋杀体系必须至少保留 1 个好人（平民或警长）名额，避免开局即因场上无好人而直接判杀手获胜
        if (expandCompanions && playerCount > 0 && nonInnocentHeads >= playerCount) {
            return false;
        }
        return true;
    }

    private static void refundOrRelease(ServerPlayer player, SRERole role, Component reason) {
        if (!SelfSelectClaimService.refundAndNotify(player, role, reason)) {
            Harpymodloader.releaseSelfForcedRole(role, player.getUUID());
        }
    }

    /**
     * 把平民卡选择的职业落成本局的强制职业。
     *
     * <p>多人选择同一职业时，名额按 {@code ROLE_MAX} 用**随机顺序**分配，输家退卡并提示。
     */
    private static void resolveCivilianChoices(ServerLevel level, @Nullable GameMode mode,
            List<ServerPlayer> players, @Nullable String map,
            Map<UUID, SRERole> accepted, boolean expandCompanions) {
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

            SelfSelectGate.Deny singleDeny = SelfSelectGate.checkForRound(level, mode, role, players, map, proposed);
            if (singleDeny != SelfSelectGate.Deny.NONE) {
                PendingRoleCards.refundFaction(player,
                        Component.translatable("message.sre.pass.faction.civilian_invalid",
                                Harpymodloader.getRoleName(role)));
                continue;
            }

            List<SRERole> required = resolveRequiredRoles(proposed, expandCompanions);
            if (required.isEmpty()
                    || SelfSelectGate.checkGroupMembersForRound(level, mode, required, players, map) != SelfSelectGate.Deny.NONE
                    || !withinRoundBudgets(mode, required, players.size(), expandCompanions)) {
                PendingRoleCards.refundFaction(player,
                        Component.translatable("message.sre.pass.faction.civilian_invalid",
                                Harpymodloader.getRoleName(role)));
                continue;
            }
            if (proposed.stream().filter(r -> r == role).count() > Harpymodloader.getRoleCapacity(role)) {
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

    private static <T> void shuffle(List<T> list, RandomSource random) {
        for (int i = list.size() - 1; i > 0; i--) {
            Collections.swap(list, i, random.nextInt(i + 1));
        }
    }

    /**
     * 复查并撤销无效的自选占位，同时退还自选卡（在 {@code InitModRolesMax} 切完预设与地图后第一时间执行）。
     */
    public static int revalidate(ServerLevel serverLevel, @Nullable String currentMap,
            List<ServerPlayer> players) {
        if (players == null || players.isEmpty()) {
            return 0;
        }
        SREGameWorldComponent gameComp = SREGameWorldComponent.KEY.get(serverLevel);
        GameMode mode = gameComp == null ? null : gameComp.getGameMode();
        var forced = new ArrayList<>(Harpymodloader.FORCED_MODDED_ROLE_FLIP.entrySet());
        List<SRERole> currentForcedRoles = new ArrayList<>(Harpymodloader.FORCED_MODDED_ROLE_FLIP.values());
        int revoked = 0;
        for (var entry : forced) {
            UUID uuid = entry.getKey();
            SRERole role = entry.getValue();
            if (role == null) {
                continue;
            }
            SelfSelectGate.Deny deny = SelfSelectGate.checkForRound(
                    serverLevel, mode, role, players, currentMap, currentForcedRoles);
            if (deny == SelfSelectGate.Deny.NONE) {
                continue;
            }
            revoked++;
            ServerPlayer player = findPlayer(players, uuid);
            ServerPlayer target = player != null ? player : findOnline(serverLevel, uuid);
            boolean refunded = SelfSelectClaimService.refundAndNotify(target, role,
                    refundMessage(role, deny, mode, currentMap, players.size()));
            if (!refunded) {
                Harpymodloader.releaseSelfForcedRole(role, uuid);
            }
            Noellesroles.LOGGER.info(
                    "[SelfSelect] 撤销 {} 的自选职业 {}（原因 {}，模式 {}，地图 {}，人数 {}），退款={}",
                    uuid, role.identifier(), deny,
                    mode == null ? "?" : mode.identifier, currentMap, players.size(), refunded);
        }
        return revoked;
    }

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
            @Nullable GameMode mode, @Nullable String map, int playerCount) {
        return switch (deny) {
            case WRONG_MAP -> Component.translatable("message.sre.pass.selfselect_wrong_map",
                    Harpymodloader.getRoleName(role),
                    map == null ? "?" : map);
            case PLAYER_COUNT -> Component.translatable("message.sre.pass.selfselect_player_count",
                    Harpymodloader.getRoleName(role),
                    SelfSelectGate.describeRequirement(role),
                    playerCount);
            case DISABLED -> Component.translatable("message.sre.pass.selfselect_not_selectable",
                    Harpymodloader.getRoleName(role));
            case WRONG_MODE -> Component.translatable("message.sre.pass.selfselect_wrong_mode",
                    Harpymodloader.getRoleName(role),
                    mode == null ? Component.literal("?") : mode.getName());
            case FACTION_FULL -> Component.translatable("message.sre.pass.selfselect_faction_full",
                    Harpymodloader.getRoleName(role));
            default -> Component.translatable("message.sre.pass.selfselect_not_selectable",
                    Harpymodloader.getRoleName(role));
        };
    }
}
