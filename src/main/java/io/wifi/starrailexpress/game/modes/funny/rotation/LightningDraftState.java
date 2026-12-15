package io.wifi.starrailexpress.game.modes.funny.rotation;

import java.util.*;
import java.util.Map.Entry;
import java.util.stream.Collectors;

import org.agmas.harpymodloader.Harpymodloader;
import org.agmas.harpymodloader.commands.RoleCountManager;
import org.agmas.harpymodloader.config.HarpyModLoaderConfig;
import org.agmas.harpymodloader.modded_murder.ForceTeamInfo;
import org.agmas.harpymodloader.modded_murder.PlayerRoleWeightManager;
import org.agmas.harpymodloader.modded_murder.RoleAssignmentPool;
import org.agmas.harpymodloader.modded_murder.ForceTeamInfo.ForceTeamType;
import org.agmas.noellesroles.utils.RoleUtils;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.game.modes.SREMurderGameMode;
import io.wifi.starrailexpress.game.roles.SpecialGameModeRoles;
import io.wifi.starrailexpress.game.utils.RoleInstance;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

public class LightningDraftState {
    public static HashMap<UUID, Integer> PLAYER_SORT_WEIGHT = new HashMap<>();
    public static final Random random = new Random();
    public static final int PLAYER_SELECT_COUNT = 3;
    public final List<ServerPlayer> allPlayers;
    public final int totalPlayers;
    // 锁定本轮已展示给玩家的具体角色实例（按UUID），防止随机选择时抢走
    private final Set<UUID> lockedInstanceIds = new HashSet<>();
    private final Map<UUID, RoleInstance> forcedInstances = new HashMap<>();

    // ===== 职业池与结果 =====
    public final Set<SRERole> canReplaceRole = new LinkedHashSet<>(); // 可替换职业类型集合（去重）
    public final ArrayList<RoleInstance> rolePool = new ArrayList<>(); // 当前未被选走的角色实例池
    public final Map<UUID, SRERole> selectedRoles = new LinkedHashMap<>();
    public final Set<UUID> randomChoosers = new HashSet<>();

    // ===== 玩家顺序（按阵营权重降序，同权重随机）=====
    public final List<UUID> playerOrder = new ArrayList<>();

    // ===== 轮次控制 =====
    public int remainingPlayerCount;
    public int currentRoundIndex = 0;
    public int playersInThisRound = 0;
    public Map<UUID, List<RoleInstance>> roundCandidates = new HashMap<>();
    public long roundStartTime;
    public int perPlayerTimeLimit;
    public boolean isSelecting = false;
    public int confirmCountdown = -1;

    // ===== 卡片追踪 =====
    private final Map<Integer, Integer> cardUsedCount = new HashMap<>();
    private final Map<Integer, Integer> cardMaxPerType = new HashMap<>();

    public LightningDraftState(List<ServerPlayer> players) {
        this.allPlayers = new ArrayList<>(players);
        this.totalPlayers = players.size();
        this.remainingPlayerCount = totalPlayers;
    }

    /**
     * 处理已离线的、尚未选择职业的玩家。
     */
    public boolean handleOfflinePlayers(ServerLevel world) {
        List<UUID> offlineUnselected = new ArrayList<>();
        for (UUID uuid : playerOrder) {
            if (!selectedRoles.containsKey(uuid)) {
                ServerPlayer player = world.getServer().getPlayerList().getPlayer(uuid);
                if (player == null || player.isRemoved()) {
                    offlineUnselected.add(uuid);
                }
            }
        }
        if (offlineUnselected.isEmpty())
            return false;

        for (UUID uuid : offlineUnselected) {
            List<RoleInstance> oldCandidates = roundCandidates.remove(uuid);
            if (oldCandidates != null) {
                oldCandidates.forEach(ri -> lockedInstanceIds.remove(ri.uuid()));
            }
            RoleInstance randomInstance = selectRandomRole(world, uuid);
            selectedRoles.put(uuid, randomInstance.role());
            rolePool.remove(randomInstance);
            remainingPlayerCount--;
            randomChoosers.add(uuid);
        }

        if (isSelecting && roundCandidates.isEmpty()) {
            finishRound(world);
        }
        return true;
    }

    // ---------- 初始化角色池 ----------
    public void initializeRolePool(ServerLevel world) {
        rolePool.clear();
        canReplaceRole.clear();

        int killerCount = Math.max(1, RoleCountManager.getKillerCount(totalPlayers));
        int vigilanteCount = Math.max(0, RoleCountManager.getVigilanteCount(totalPlayers));
        int neutralsCount = Math.max(0, RoleCountManager.getNeutralCount(totalPlayers));
        SRE.LOGGER.info("[RolePool] 玩家 {} 人：狼位={} 警长位={} 中立位={}",
                totalPlayers, killerCount, vigilanteCount, neutralsCount);

        HarpyModLoaderConfig config = HarpyModLoaderConfig.HANDLER.instance();
        boolean enableCivilianInPool = config.enableCivilianInPool;

        RoleAssignmentPool killerPool = RoleAssignmentPool.create("Killer",
                role -> !Harpymodloader.VANNILA_ROLES.contains(role) &&
                        !role.isOtherModeRole() &&
                        role.canUseKiller() && !role.isNeutrals() && !role.isNeutralForKiller() &&
                        !role.isInnocent() &&
                        role != TMMRoles.CIVILIAN);
        RoleAssignmentPool vigilantePool = RoleAssignmentPool.create("Vigilante",
                role -> !Harpymodloader.VANNILA_ROLES.contains(role) &&
                        role.isVigilanteTeam() &&
                        !role.isOtherModeRole());
        RoleAssignmentPool neutralsPool = RoleAssignmentPool.create("Neutrals",
                role -> !Harpymodloader.VANNILA_ROLES.contains(role) &&
                        !role.isOtherModeRole() &&
                        ((!role.canUseKiller() && !role.isInnocent()) || role.isNeutrals()) &&
                        role != TMMRoles.CIVILIAN);
        RoleAssignmentPool civilianPool = RoleAssignmentPool.create("Civilian",
                role -> !Harpymodloader.VANNILA_ROLES.contains(role) &&
                        !role.isOtherModeRole() &&
                        !role.isVigilanteTeam() &&
                        !role.canUseKiller() &&
                        !role.isNeutrals() &&
                        role.isInnocent() &&
                        (enableCivilianInPool || role != TMMRoles.CIVILIAN));
        civilianPool.ignoreeRoleOccupiedCount = true;

        forcedInstances.clear();
        var forced = io.wifi.starrailexpress.progression.SelfSelectValidator.selectForRound(world, allPlayers);
        List<SRERole> forcedRoles = new ArrayList<>(forced.values());
        for (var entry : forced.entrySet()) {
            RoleInstance instance = new RoleInstance(UUID.randomUUID(), entry.getValue());
            forcedInstances.put(entry.getKey(), instance);
            rolePool.add(instance);
        }
        for (SRERole role : org.agmas.harpymodloader.modded_murder.RoleAssignmentManager.getRequiredRoles(forcedRoles)) {
            int occupied = io.wifi.starrailexpress.progression.SelfSelectGate.getExpandedSlotCost(role);
            if (io.wifi.starrailexpress.progression.SelfSelectGate.isKillerPoolRole(role)) {
                killerCount -= occupied;
            } else if (io.wifi.starrailexpress.progression.SelfSelectGate.isVigilantePoolRole(role)) {
                vigilanteCount -= occupied;
            } else if (io.wifi.starrailexpress.progression.SelfSelectGate.isNeutralPoolRole(role)) {
                neutralsCount -= occupied;
            }
        }
        rolePool.addAll(SREMurderGameMode.getAllRoles(
                Math.max(0, killerCount), Math.max(0, vigilanteCount), Math.max(0, neutralsCount),
                totalPlayers, forcedRoles.size(), killerPool, neutralsPool, vigilantePool, civilianPool,
                true, forcedRoles));

        List<SRERole> replaceable = civilianPool.selectRoles(PLAYER_SELECT_COUNT - 1,
                role -> role.canBeRandomed() && !isSpecialInnocent(role)
                        && rolePool.stream().noneMatch(instance ->
                                org.agmas.harpymodloader.modded_murder.RoleAssignmentManager.areOpposing(role, instance.role())));
        for (int i = 0; i < PLAYER_SELECT_COUNT - 1; i++) {
            SRERole role = i < replaceable.size() ? replaceable.get(i) : TMMRoles.CIVILIAN;
            canReplaceRole.add(role);
            rolePool.add(new RoleInstance(UUID.randomUUID(), role));
        }

        Set<net.minecraft.resources.ResourceLocation> protect = new HashSet<>();
        forcedRoles.forEach(role -> protect.add(role.identifier()));
        for (RoleInstance instance : rolePool) {
            SRERole role = instance.role();
            if (org.agmas.harpymodloader.modded_murder.RoleAssignmentManager.hasCompanionRole(role)) {
                org.agmas.harpymodloader.modded_murder.RoleAssignmentManager
                        .getCompatibleCompanionGroup(role, rolePool.stream().map(RoleInstance::role).toList())
                        .forEach(member -> protect.add(member.identifier()));
            }
        }
        trimFaction(protect, io.wifi.starrailexpress.progression.SelfSelectGate::isKillerPoolRole,
                Math.max(1, RoleCountManager.getKillerCount(totalPlayers)), "杀手");
        trimFaction(protect, io.wifi.starrailexpress.progression.SelfSelectGate::isVigilantePoolRole,
                Math.max(0, RoleCountManager.getVigilanteCount(totalPlayers)), "警长");
        trimFaction(protect, io.wifi.starrailexpress.progression.SelfSelectGate::isNeutralPoolRole,
                Math.max(0, RoleCountManager.getNeutralCount(totalPlayers)), "中立");
        while (rolePool.size() < totalPlayers) {
            SRERole filler = civilianPool.selectRole(candidate -> candidate != null
                    && candidate != TMMRoles.CIVILIAN
                    && candidate.canBeRandomed()
                    && !org.agmas.harpymodloader.modded_murder.RoleAssignmentManager.hasCompanionRole(candidate)
                    && rolePool.stream().noneMatch(instance -> instance.role() != null
                            && org.agmas.harpymodloader.modded_murder.RoleAssignmentManager.areOpposing(candidate, instance.role()))
                    && rolePool.stream().filter(instance -> instance.role() != null
                            && instance.role().identifier().equals(candidate.identifier())).count()
                            < Math.max(1, Harpymodloader.getRoleCapacity(candidate)));
            rolePool.add(new RoleInstance(UUID.randomUUID(), filler != null ? filler : TMMRoles.CIVILIAN));
        }

        initializeCardTracking();
    }

    // Linked groups keep their heads; their extra occupied slots reduce the remaining budget.
    private void trimFaction(java.util.Set<net.minecraft.resources.ResourceLocation> protect,
            java.util.function.Predicate<SRERole> belongs, int budget, String label) {
        int normalSlots = 0;
        int protectedSlots = 0;
        for (var ri : rolePool) {
            SRERole r = ri.role();
            if (r == null || !belongs.test(r)) {
                continue;
            }
            int cost = io.wifi.starrailexpress.progression.SelfSelectGate.getExpandedSlotCost(r);
            if (protect.contains(r.identifier())) {
                protectedSlots += cost;
            } else {
                normalSlots += cost;
            }
        }
        int allowNormalSlots = Math.max(0, budget - protectedSlots);
        int over = normalSlots - allowNormalSlots;
        if (over <= 0) {
            return;
        }
        SRE.LOGGER.warn(
                "[RolePool] {} 阵营普通占额 {} + 保护占额 {} > 预算 {}，需摘掉 {} 个普通名额",
                label, normalSlots, protectedSlots, budget, over);

        for (int i = rolePool.size() - 1; i >= 0 && over > 0; i--) {
            SRERole r = rolePool.get(i).role();
            if (r == null || !belongs.test(r) || protect.contains(r.identifier())) {
                continue;
            }
            int cost = io.wifi.starrailexpress.progression.SelfSelectGate.getExpandedSlotCost(r);
            if (cost <= 0) {
                continue;
            }
            SRE.LOGGER.warn("[RolePool]   摘掉 {}", r.identifier());
            rolePool.remove(i);
            over -= cost;
        }
        if (over > 0) {
            SRE.LOGGER.warn("[RolePool]   {} 阵营仍有 {} 个超出（全是被保护的），不再强摘", label, over);
        }
    }

    /**
     * 把自选卡退还给指定玩家，并提示原因。
     *
     * <p>用于「自选卡选了但这一局没生效」的各种情况：强制职业未找到已预留的、
     * 绑定职业挤不进池子等。统一走这里，避免有的路径退、有的路径不退。
     */
    private void refundSelfSelect(UUID playerId, SRERole role) {
        MinecraftServer server = SRE.SERVER;
        if (server == null) {
            return;
        }
        // 统一退还入口：撤销占位 + 退卡 + 「阵营卡同款」红色提示。
        // 以前这里各自 displayClientMessage + 各自退卡，容易漏（玩家体感就是"卡被吃了"）。
        io.wifi.starrailexpress.progression.SelfSelectClaimService.refundAndNotify(
                server.getPlayerList().getPlayer(playerId), role, null);
    }

    private void initializeCardTracking() {
        cardUsedCount.clear();
        cardMaxPerType.clear();
        int limit = Math.max(1, totalPlayers / 10);
        cardMaxPerType.put(4, limit);
        cardMaxPerType.put(2, limit);

        Map<Integer, List<UUID>> byType = new HashMap<>();
        final var ppps = new ArrayList<>(allPlayers);
        Collections.shuffle(ppps);
        ppps.sort((a, b) -> {
            int a_team = forceTeamType(PlayerRoleWeightManager.ForcePlayerTeam.getOrDefault(a.getUUID(), null));
            int b_team = forceTeamType(PlayerRoleWeightManager.ForcePlayerTeam.getOrDefault(b.getUUID(), null));
            return -Integer.compare(a_team, b_team);
        });
        for (ServerPlayer p : ppps) {
            var t = PlayerRoleWeightManager.ForcePlayerTeam.get(p.getUUID());
            if (t == null)
                continue;
            Integer forcedType = t.roleType();
            if (forcedType != null) {
                int normalized = normalizeCardType(forcedType);
                byType.computeIfAbsent(normalized, k -> new ArrayList<>()).add(p.getUUID());
            }
        }
        for (Map.Entry<Integer, List<UUID>> entry : byType.entrySet()) {
            int type = entry.getKey();
            List<UUID> uuids = entry.getValue();
            int max = cardMaxPerType.getOrDefault(type, uuids.size());
            cardUsedCount.put(type, Math.min(uuids.size(), max));
            for (int i = max; i < uuids.size(); i++) {
                UUID uid = uuids.get(i);
                ForceTeamInfo info = PlayerRoleWeightManager.ForcePlayerTeam.remove(uid);
                if (info == null)
                    continue;
                ServerPlayer sp = allPlayers.stream().filter(p -> p.getUUID().equals(uid)).findFirst().orElse(null);
                if (sp != null) {
                    if (info.type() == ForceTeamType.CARD) {
                        io.wifi.starrailexpress.progression.PendingRoleCards.refundFaction(sp,
                                Component.translatable("message.sre.role_rotation.card_limit"));
                    } else {
                        sp.displayClientMessage(Component.translatable("message.sre.role_rotation.no_force_team")
                                .withStyle(ChatFormatting.RED), true);
                    }
                }
            }
        }
    }

    private int forceTeamType(ForceTeamInfo b) {
        if (b == null)
            return 0; // 或其他默认值
        return switch (b.type()) {
            case CARD -> 1;
            case COMMAND -> 3;
            case ROLE_WEIGHTS -> 2;
            default -> 0;
        };
    }

    private boolean roleMatchesFaction(SRERole role, int type) {
        return role != null && PlayerRoleWeightManager.getRoleType(role) == type;
    }

    private static int normalizeCardType(int rawType) {
        return switch (rawType) {
            case 5 -> 1;
            case 3 -> 2;
            default -> rawType;
        };
    }

    // ---------- 玩家顺序 ----------
    public void assignRotationOrder() {
        List<ServerPlayer> sorted = new ArrayList<>(allPlayers);
        Collections.shuffle(sorted);
        sorted.sort((a, b) -> {
            int aW = PLAYER_SORT_WEIGHT.getOrDefault(a.getUUID(), 0);
            int bW = PLAYER_SORT_WEIGHT.getOrDefault(b.getUUID(), 0);
            if (aW != bW)
                return -Integer.compare(aW, bW);

            boolean a_force = Harpymodloader.FORCED_MODDED_ROLE_FLIP.containsKey(a.getUUID());
            boolean b_force = Harpymodloader.FORCED_MODDED_ROLE_FLIP.containsKey(b.getUUID());
            int a_team = normalizeForceRoleSortType(
                    roleType(PlayerRoleWeightManager.ForcePlayerTeam.getOrDefault(a.getUUID(), null)));
            int b_team = normalizeForceRoleSortType(
                    roleType(PlayerRoleWeightManager.ForcePlayerTeam.getOrDefault(b.getUUID(), null)));
            if (a_force && b_force)
                return 0;
            if (a_force)
                return -1;
            if (b_force)
                return 1;
            return -Integer.compare(a_team, b_team);
        });
        playerOrder.clear();
        for (ServerPlayer p : sorted) {
            playerOrder.add(p.getUUID());
        }
        PLAYER_SORT_WEIGHT.clear();
    }

    private int roleType(ForceTeamInfo a) {
        if (a == null)
            return 0;
        return a.roleType();
    }

    private static int normalizeForceRoleSortType(int type) {
        if (type == 1)
            type = -2;
        if (type == 5)
            type = 0;
        return type;
    }

    // ---------- 轮次计算 ----------
    public void startNextRound(ServerLevel world) {
        if (remainingPlayerCount <= 0) {
            adjustRoles(world);
            startConfirmCountdown();
            return;
        }
        if (rolePool.isEmpty()) {
            for (UUID uuid : playerOrder) {
                if (!selectedRoles.containsKey(uuid)) {
                    selectedRoles.put(uuid, TMMRoles.CIVILIAN);
                    remainingPlayerCount--;
                }
            }
            adjustRoles(world);
            startConfirmCountdown();
            return;
        }
        roundCandidates.clear();
        lockedInstanceIds.clear();

        int b = Math.max(1, rolePool.size() / PLAYER_SELECT_COUNT);
        playersInThisRound = b;

        // 本轮参选玩家
        List<UUID> roundPlayers = new ArrayList<>();
        for (UUID uuid : playerOrder) {
            if (!selectedRoles.containsKey(uuid)) {
                roundPlayers.add(uuid);
                if (roundPlayers.size() >= playersInThisRound)
                    break;
            }
        }

        int need = Math.min(rolePool.size(), playersInThisRound * PLAYER_SELECT_COUNT);
        List<RoleInstance> drawn = rolePool.stream()
                .filter(instance -> !forcedInstances.containsValue(instance))
                .collect(Collectors.toCollection(ArrayList::new));
        Collections.shuffle(drawn, random);
        drawn = new ArrayList<>(drawn.subList(0, Math.min(need, drawn.size())));

        List<RoleInstance> remainingDrawn = new ArrayList<>(drawn); // 可分配池
        Map<UUID, List<RoleInstance>> candidateMap = new LinkedHashMap<>();
        for (UUID id : roundPlayers) {
            candidateMap.put(id, new ArrayList<>());
        }

        // 1. 强制职业预分配
        for (UUID playerId : roundPlayers) {
            SRERole forcedRole = Harpymodloader.FORCED_MODDED_ROLE_FLIP.get(playerId);
            if (forcedRole != null) {
                Optional<RoleInstance> match = Optional.ofNullable(forcedInstances.get(playerId))
                        .filter(rolePool::contains);
                if (match.isPresent()) {
                    RoleInstance ri = match.get();
                    candidateMap.get(playerId).add(ri);
                    remainingDrawn.remove(ri);
                } else {
                    // 本轮抽签没抽到这个强制职业 → 自选卡本局无法生效。
                    // 以前这里是 ifPresent 静默失败：卡被扣了、职业没拿到，玩家还得自己发现。
                    // 现在走统一退入口（撤销占位 + 退卡 + 阵营卡同款红色提示）。
                    refundSelfSelect(playerId, forcedRole);
                }
            }
        }

        // 2. 强制阵营预分配
        for (UUID playerId : roundPlayers) {
            var t = PlayerRoleWeightManager.ForcePlayerTeam.get(playerId);
            if (t == null)
                continue;
            Integer forcedType = t.roleType();
            if (forcedType == null || forcedType < 1 || forcedType > 5)
                continue;
            int type = forcedType;
            if (!candidateMap.get(playerId).isEmpty())
                continue;

            Optional<RoleInstance> match = rolePool.stream()
                    .filter(ri -> !forcedInstances.containsValue(ri))
                    .filter(ri -> candidateMap.values().stream().noneMatch(list -> list.contains(ri)))
                    .filter(ri -> roleMatchesFaction(ri.role(), type)).findFirst();
            if (match.isPresent()) {
                RoleInstance ri = match.get();
                candidateMap.get(playerId).add(ri);
                remainingDrawn.remove(ri);
            } else {
                // 无法提供匹配职业，移除强制要求，退还卡片
                PlayerRoleWeightManager.ForcePlayerTeam.remove(playerId);
                ServerPlayer sp = world.getServer().getPlayerList().getPlayer(playerId);
                if (sp != null) {
                    if (t.type() == ForceTeamType.CARD) {
                        io.wifi.starrailexpress.progression.PendingRoleCards.refundFaction(sp,
                                Component.translatable("message.sre.role_rotation.card_limit"));
                    } else {
                        sp.displayClientMessage(Component.translatable("message.sre.role_rotation.no_force_team")
                                .withStyle(ChatFormatting.RED), true);
                    }
                }
            }
        }

        // 3. 剩余实例依次分配给玩家，每人最多 PLAYER_SELECT_COUNT 个；
        //    已锁定具体职业（自选卡 / 平民卡指定职业）的玩家只展示其锁定职业，不能再抽额外候选改选白嫖顺位；
        //    硬性强制阵营（职业卡/命令）的玩家只补发本阵营职业，确保卡牌真正生效
        for (UUID playerId : roundPlayers) {
            List<RoleInstance> candidates = candidateMap.get(playerId);
            if (forcedInstances.containsKey(playerId) && !candidates.isEmpty()) {
                continue;
            }
            Iterator<RoleInstance> iter = remainingDrawn.iterator();
            ForceTeamInfo force = PlayerRoleWeightManager.ForcePlayerTeam.get(playerId);
            int hardForcedType = -1;
            if (force != null && force.type() != ForceTeamType.ROLE_WEIGHTS
                    && force.roleType() >= 1 && force.roleType() <= 5) {
                hardForcedType = force.roleType();
            }
            while (candidates.size() < PLAYER_SELECT_COUNT && iter.hasNext()) {
                RoleInstance next = iter.next();
                if (candidateMap.values().stream().anyMatch(list -> list.contains(next))) {
                    iter.remove();
                    continue;
                }
                if (hardForcedType >= 0 && !roleMatchesFaction(next.role(), hardForcedType)) {
                    // 非本阵营职业不提供给硬性强制玩家，使其只能选本阵营
                    continue;
                }
                candidates.add(next);
                iter.remove();
            }
        }

        // 过滤出非空候选列表，并记录锁定实例
        for (Map.Entry<UUID, List<RoleInstance>> entry : candidateMap.entrySet()) {
            if (!entry.getValue().isEmpty()) {
                roundCandidates.put(entry.getKey(), entry.getValue());
                entry.getValue().forEach(ri -> lockedInstanceIds.add(ri.uuid()));
            }
        }

        currentRoundIndex++;
        roundStartTime = world.getGameTime();

        int maxCandidates = roundCandidates.values().stream().mapToInt(List::size).max().orElse(0);
        int baseTime = maxCandidates * SREConfig.instance().roleRotationPerPlayerPerRoleTime * 20;
        perPlayerTimeLimit = currentRoundIndex == 1 ? baseTime + 60 : baseTime;

        isSelecting = true;
        confirmCountdown = -1;
    }

    // ---------- 处理玩家选择 ----------
    public boolean processSelection(ServerLevel world, UUID playerUuid, int choiceIndex) {
        if (!isSelecting || !roundCandidates.containsKey(playerUuid))
            return false;

        List<RoleInstance> candidates = roundCandidates.remove(playerUuid);
        candidates.forEach(ri -> lockedInstanceIds.remove(ri.uuid()));

        RoleInstance chosen = null;
        RoleInstance lockedForced = forcedInstances.get(playerUuid);
        if (lockedForced != null && candidates.contains(lockedForced)) {
            chosen = lockedForced;
        } else {
            if (choiceIndex >= 0 && choiceIndex < candidates.size()) {
                chosen = candidates.get(choiceIndex);
            }
            if (chosen == null || choiceIndex == PLAYER_SELECT_COUNT) { // 随机
                chosen = selectRandomRole(world, playerUuid);
                randomChoosers.add(playerUuid);
            }
        }

        if (chosen == null)
            return false;

        forcedInstances.remove(playerUuid);
        selectedRoles.put(playerUuid, chosen.role());
        rolePool.remove(chosen);
        remainingPlayerCount--;

        ServerPlayer player = world.getServer().getPlayerList().getPlayer(playerUuid);
        if (player != null) {
            if (canReplaceRole.contains(chosen.role())) {
                player.displayClientMessage(
                        Component.translatable("gui.sre.role_rotation.selected_adjust",
                                RoleUtils.getRoleName(chosen.role()).withColor(chosen.role().getColor()))
                                .withStyle(ChatFormatting.GREEN),
                        true);
            } else {
                player.displayClientMessage(
                        Component.translatable("gui.sre.role_rotation.selected",
                                RoleUtils.getRoleName(chosen.role()).withColor(chosen.role().getColor()))
                                .withStyle(ChatFormatting.GREEN),
                        true);
            }
        }
        RoleUtils.playSound(player, SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.MASTER, 1.0f, 1.2f);

        if (roundCandidates.isEmpty()) {
            finishRound(world);
        }
        return true;
    }

    private void finishRound(ServerLevel world) {
        isSelecting = false;
        lockedInstanceIds.clear();
        if (remainingPlayerCount > 0) {
            for (ServerPlayer p : world.players()) {
                RoleUtils.playSound(p, SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.MASTER, 1.0f, 1.5f);
            }
            startNextRound(world);
        } else {
            for (ServerPlayer p : world.players()) {
                RoleUtils.playSound(p, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.MASTER, 1f, 1f);
            }
            adjustRoles(world);
            startConfirmCountdown();
        }
    }

    private void startConfirmCountdown() {
        isSelecting = false;
        confirmCountdown = 6 * 20;
    }

    private RoleInstance selectRandomRole(ServerLevel world, UUID playerId) {
        RoleInstance forced = forcedInstances.remove(playerId);
        if (forced != null && rolePool.contains(forced)) {
            return forced;
        }
        ForceTeamInfo force = PlayerRoleWeightManager.ForcePlayerTeam.get(playerId);
        List<RoleInstance> factionRoles = rolePool.stream()
                .filter(ri -> !lockedInstanceIds.contains(ri.uuid()) && !forcedInstances.containsValue(ri))
                .filter(ri -> force != null && roleMatchesFaction(ri.role(), force.roleType()))
                .toList();
        if (!factionRoles.isEmpty()) {
            return factionRoles.get(random.nextInt(factionRoles.size()));
        }
        List<RoleInstance> available = rolePool.stream()
                .filter(ri -> !lockedInstanceIds.contains(ri.uuid()) && !forcedInstances.containsValue(ri))
                .collect(Collectors.toList());
        if (available.isEmpty()) {
            // 极端情况：从整个池子随机，若池子为空则生成一个平民实例
            RoleInstance civilian = new RoleInstance(UUID.randomUUID(), TMMRoles.CIVILIAN);
            rolePool.add(civilian);
            SRE.LOGGER.warn("No available role for random selection, assigning civilian.");
            return civilian;
        }
        return available.get(random.nextInt(available.size()));
    }

    public void timeoutUnfinishedPlayers(ServerLevel world) {
        if (!isSelecting)
            return;
        List<UUID> unfinished = new ArrayList<>(roundCandidates.keySet());
        for (UUID uuid : unfinished) {
            List<RoleInstance> oldCandidates = roundCandidates.remove(uuid);
            if (oldCandidates != null) {
                oldCandidates.forEach(ri -> lockedInstanceIds.remove(ri.uuid()));
            }
            ServerPlayer player = world.getServer().getPlayerList().getPlayer(uuid);
            RoleInstance randomInstance = selectRandomRole(world, uuid);
            selectedRoles.put(uuid, randomInstance.role());
            rolePool.remove(randomInstance);
            remainingPlayerCount--;
            randomChoosers.add(uuid);
            if (player != null) {
                player.displayClientMessage(
                        Component.translatable("gui.sre.role_rotation.selection_timeout_noargs")
                                .withStyle(ChatFormatting.RED),
                        true);
            }
        }
        finishRound(world);
    }

    public void adjustRoles(ServerLevel serverWorld) {
        var canReplacePlayers = new ArrayList<UUID>();
        for (Entry<UUID, SRERole> entrySet : selectedRoles.entrySet()) {
            UUID owner = entrySet.getKey();
            if (Harpymodloader.FORCED_MODDED_ROLE_FLIP.get(owner) == entrySet.getValue()
                    || PlayerRoleWeightManager.ForcePlayerTeam.containsKey(owner)) {
                continue;
            }
            if (canReplaceRole.contains(entrySet.getValue()) || entrySet.getValue().equals(TMMRoles.CIVILIAN)) {
                canReplacePlayers.addFirst(entrySet.getKey());
            }
        }
        var needToReplaceRole = new ArrayList<SRERole>();
        boolean roleRotationForceRoleSettings = SREConfig.instance().roleRotationForceRoleSettings;
        for (RoleInstance ri : rolePool) {
            SRERole role = ri.role();
            if (canReplaceRole.contains(role) || role.equals(TMMRoles.CIVILIAN)) {
                continue;
            }
            if (role.isInnocent() && !isSpecialInnocent(role) && !roleRotationForceRoleSettings) {
                continue;
            }
            needToReplaceRole.add(role);
        }
        if (needToReplaceRole.isEmpty())
            return;

        Collections.shuffle(needToReplaceRole);
        int t = 0;
        for (SRERole r : needToReplaceRole) {
            if (canReplacePlayers.isEmpty()) {
                SRE.LOGGER.error("Need {} more innocent player.", needToReplaceRole.size() - t);
                break;
            }
            var p = canReplacePlayers.getFirst();
            canReplacePlayers.removeFirst();
            var old = selectedRoles.getOrDefault(p, SpecialGameModeRoles.CUSTOM_PENDING);
            selectedRoles.put(p, r);
            var pp = serverWorld.getPlayerByUUID(p);
            SRE.LOGGER.info("Replace {}'s old role {} with new role {}",
                    pp == null ? "null" : pp.getName().getString(), old.getName().getString(),
                    r.getName().getString());
            t++;
        }
    }

    private static boolean isSpecialInnocent(SRERole role) {
        if (!role.occupationRoles.isEmpty())
            return true;
        if (!role.occupationedRoles.isEmpty())
            return true;
        return false;
    }

    public Map<UUID, List<String>> getRoundCandidatesAsStrings() {
        return roundCandidates.entrySet().stream()
                .collect(Collectors.toMap(
                        Map.Entry::getKey,
                        e -> e.getValue().stream().map(ri -> ri.role().identifier().toString()).toList()));
    }

    public Map<UUID, String> getSelectedRolesAsStrings() {
        return selectedRoles.entrySet().stream()
                .collect(Collectors.toMap(
                        Map.Entry::getKey,
                        e -> e.getValue().identifier().toString()));
    }
}
