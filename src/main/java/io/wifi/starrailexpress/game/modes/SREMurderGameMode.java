package io.wifi.starrailexpress.game.modes;

import io.wifi.starrailexpress.rateup.RoundRateUpPlan;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.GameMode;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.*;
import io.wifi.starrailexpress.event.AllowGameEnd;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.utils.RoleInstance;
import io.wifi.starrailexpress.network.original.AnnounceWelcomePayload;
import io.wifi.starrailexpress.progression.ProgressionDataManager;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.impl.util.log.Log;
import net.fabricmc.loader.impl.util.log.LogCategory;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import org.agmas.harpymodloader.Harpymodloader;
import org.agmas.harpymodloader.RoleWeightedUtil;
import org.agmas.harpymodloader.SREDisableManager;
import org.agmas.harpymodloader.commands.RoleCountManager;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.harpymodloader.config.HarpyModLoaderConfig;
import org.agmas.harpymodloader.events.ModdedRoleAssigned;
import org.agmas.harpymodloader.events.ModifierAssigned;
import org.agmas.harpymodloader.events.OnGamePlayerRolesConfirm;
import org.agmas.harpymodloader.modded_murder.ForceTeamInfo.ForceTeamType;
import org.agmas.harpymodloader.modded_murder.PlayerRoleAssigner;
import org.agmas.harpymodloader.modded_murder.PlayerRoleWeightManager;
import org.agmas.harpymodloader.modded_murder.RoleAssignmentManager;
import org.agmas.harpymodloader.modded_murder.RoleAssignmentPool;
import org.agmas.harpymodloader.modifiers.HMLModifiers;
import org.agmas.harpymodloader.modifiers.SREModifier;
import org.agmas.noellesroles.role.ModRoles;

import java.util.*;
import java.util.stream.Collectors;

public class SREMurderGameMode extends GameMode {
    private static final int VIGILANTE_PASSIVE_MONEY_AMOUNT = 5;
    private static final int VIGILANTE_PASSIVE_MONEY_INTERVAL_TICKS = 15 * 20;

    public SREMurderGameMode(ResourceLocation identifier) {
        super(identifier, SREConfig.instance().defaultStartTimeForMurder, 6);
    }

    @Override
    public boolean shouldRecordPlayerStats() {
        return true;
    }

    public SREMurderGameMode(ResourceLocation identifier, int defaultStartTime, int minPlayerCount) {
        super(identifier, defaultStartTime, minPlayerCount);
    }

    @Override
    public void finalizeGame(ServerLevel serverWorld, SREGameWorldComponent gameWorldComponent) {
        // 执行游戏结束时的函数
        executeFunction(serverWorld.getServer().createCommandSourceStack(), "harpymodloader:end_game");
        MurderTimeEventComponent.KEY.get(serverWorld).clear();

        // 将玩家从队伍中移除
        removePlayersFromTeam(serverWorld.getServer().createCommandSourceStack(), "harpymodloader_game");
        // 删除游戏队伍会把玩家一并挤出称号队伍（一人只能在一个队），结算后补回称号显示
        io.wifi.starrailexpress.content.title.TitleManager.reapplyAll(serverWorld.getServer());
        super.finalizeGame(serverWorld, gameWorldComponent);
    }

    @Override
    public void initializeGame(ServerLevel serverWorld, SREGameWorldComponent gameWorldComponent,
            List<ServerPlayer> players) {
        // if (!Harpymodloader.isMojangVerify) {
        // return;
        // }

        Harpymodloader.refreshRoles();

        gameWorldComponent.clearRoleMap();

        // 将所有玩家添加到队伍中
        addPlayersToTeam(serverWorld.getServer().createCommandSourceStack(), players, "harpymodloader_game");

        // 执行游戏开始时的函数
        executeFunction(serverWorld.getServer().createCommandSourceStack(), "harpymodloader:start_game");
        MurderTimeEventComponent.KEY.get(serverWorld).initializeDefaults();

        Harpymodloader.setRoleMaximum(ModRoles.SHERIFF_ID, 100);
        assignRole(serverWorld, gameWorldComponent, players);
    }

    public static void assignRole(ServerLevel serverWorld, SREGameWorldComponent gameWorldComponent,
            List<ServerPlayer> players) {
        // 新的模块化角色分配流程
        Map<Player, SRERole> roleAssignments = assignRolesToPlayers(serverWorld, players);
        OnGamePlayerRolesConfirm.EVENT.invoker().beforeAssignRole(serverWorld, roleAssignments);
        // 计算有特殊角色的玩家数量（用于AnnounceWelcomePayload）
        long killCount = roleAssignments.values().stream()
                .filter(role -> role != null && role != TMMRoles.CIVILIAN && role.canUseKiller())
                .count();

        // ── 诊断日志：定位"13 人局刷出 3 个杀手位/3 个警长" ──
        // 把"预算"（各阵营该分几个）和"实得"（实际分到几个）一起打出来，
        // 下次复现直接把这几行发出来即可定位差距来自哪一步。
        {
            int n = players.size();
            int budgetK = RoleCountManager.getKillerCount(n);
            int budgetV = RoleCountManager.getVigilanteCount(n);
            int budgetN = RoleCountManager.getNeutralCount(n);
            long gotK = roleAssignments.values().stream()
                    .filter(r -> r != null && r.canUseKiller()).count();
            long gotV = roleAssignments.values().stream()
                    .filter(r -> r != null && r.isVigilanteTeam()).count();
            long gotN = roleAssignments.values().stream()
                    .filter(r -> r != null && !r.isInnocent() && !r.canUseKiller()
                            && !r.isVigilanteTeam()).count();
            io.wifi.starrailexpress.SRE.LOGGER.info(
                    "[RoleCount] 玩家 {} 预算(杀手={} 警长={} 中立={}) 实得(杀手={} 警长={} 中立={}) 强制职业={}",
                    n, budgetK, budgetV, budgetN, gotK, gotV, gotN,
                    Harpymodloader.FORCED_MODDED_ROLE_FLIP.size());
            // 逐个列出实际分配，便于核对到底谁多出来了
            roleAssignments.forEach((p, r) -> {
                if (r == null) {
                    return;
                }
                if (r.canUseKiller() || r.isVigilanteTeam() || !r.isInnocent()) {
                    io.wifi.starrailexpress.SRE.LOGGER.info(
                            "[RoleCount]   {} -> {}（杀手={} 警长={} 中立={} 占位={}）",
                            p.getName().getString(), r.identifier(), r.canUseKiller(),
                            r.isVigilanteTeam(), !r.isInnocent() && !r.canUseKiller() && !r.isVigilanteTeam(),
                            r.getOccupiedRoleCount());
                }
            });
        }

        // 统一应用角色分配并触发相应事件
        for (Map.Entry<Player, SRERole> entry : roleAssignments.entrySet()) {
            final var key = entry.getKey();
            final var value = entry.getValue();
            if (value != null) {
                gameWorldComponent.addRole(key, value, false);
                // 所有职业的初始物品已通过 INITIAL_ITEMS_MAP 在 assignModdedRole 事件中发放，此处跳过避免重复
                Harpymodloader.LOGGER.debug("Assigned role " + value.getIdentifier() + " to " + key.getName());
                if (value.canUseKiller()) {
                    SREPlayerShopComponent playerShopComponent = SREPlayerShopComponent.KEY.get(key);
                    if (playerShopComponent.balance < GameConstants.getMoneyStart())
                        playerShopComponent.setBalance(GameConstants.getMoneyStart());
                }
            } else {
                // 如果没有分配角色，则分配默认平民角色
                gameWorldComponent.addRole(key, TMMRoles.CIVILIAN, false);
                Harpymodloader.LOGGER
                        .debug("Assigned role " + TMMRoles.CIVILIAN.getIdentifier() + " to " + key.getName());
            }
        }

        gameWorldComponent.syncRoles();
        // 同步职业

        for (ServerPlayer player : players) {
            var role = gameWorldComponent.getRole(player);
            var roleType = PlayerRoleWeightManager.getRoleType(role);
            PlayerRoleWeightManager.addWeight(player, roleType, 1);
            // PlayerRoleWeightManager.
            ServerPlayNetworking.send(player,
                    new AnnounceWelcomePayload(role.getIdentifier().toString(), (int) killCount,
                            (int) (players.size() - killCount)));
            ModdedRoleAssigned.EVENT.invoker().assignModdedRole(player, role);
        }
        // 分配修饰符（修饰符放在职业分配后）

        int modifierRoleCount = (int) ((float) players.size()
                * HarpyModLoaderConfig.HANDLER.instance().modifierMultiplier);
        assignModifiers(modifierRoleCount, serverWorld, gameWorldComponent, players);

        Harpymodloader.FORCED_MODDED_ROLE.clear();
        Harpymodloader.FORCED_MODDED_ROLE_FLIP.clear();
        Harpymodloader.FORCED_MODDED_MODIFIER.clear();
        PlayerRoleWeightManager.ForcePlayerTeam.clear();
        io.wifi.starrailexpress.progression.PendingRoleCards.restoreNextRoundClaims(serverWorld.getServer());
    }

    // 执行指定函数的辅助方法
    public void executeFunction(CommandSourceStack source, String function) {
        try {
            source.getServer().getCommands().performPrefixedCommand(source, "function " + function);
        } catch (Exception e) {
            Log.warn(LogCategory.GENERAL, "Failed to execute function: " + function + ", error: " + e.getMessage());
        }
    }

    // 将玩家添加到队伍的辅助方法
    public void addPlayersToTeam(CommandSourceStack source, List<ServerPlayer> players, String teamName) {
        try {
            var cmd = source.getServer().getCommands();
            // 首先尝试创建队伍（如果不存在）
            cmd.performPrefixedCommand(source,
                    "team add " + teamName);

            // 将所有玩家添加到队伍中
            cmd.performPrefixedCommand(source,
                    "team join " + teamName + " @a");

            cmd.performPrefixedCommand(source,
                    "team modify " + teamName + " seeFriendlyInvisibles false");
        } catch (Exception e) {
            Log.warn(LogCategory.GENERAL, "Failed to manage team: " + teamName + ", error: " + e.getMessage());
        }
    }

    // 将玩家从队伍中移除的辅助方法
    public void removePlayersFromTeam(CommandSourceStack source, String teamName) {
        try {
            // 将所有玩家从队伍中移除
            source.getServer().getCommands().performPrefixedCommand(source, "team empty " + teamName);

            // 删除队伍
            source.getServer().getCommands().performPrefixedCommand(source, "team remove " + teamName);
        } catch (Exception e) {
            Log.warn(LogCategory.GENERAL, "Failed to remove team: " + teamName + ", error: " + e.getMessage());
        }
    }

    public static void assignModifiers(int desiredModifierCount, ServerLevel serverWorld,
            SREGameWorldComponent gameWorldComponent,
            List<ServerPlayer> players) {
        WorldModifierComponent worldModifierComponent = WorldModifierComponent.KEY.get(serverWorld);
        worldModifierComponent.getModifiers().clear();

        // 使用临时映射存储要添加的修饰符，避免在遍历过程中修改数据结构
        Map<UUID, List<SREModifier>> tempModifierAssignments = new HashMap<>();
        int maxModifiersPerPlayer = Math.max(0, HarpyModLoaderConfig.HANDLER.instance().modifierMaximum);
        var allModifiers = new ArrayList<>(HMLModifiers.snapshot());
        int killerMods = (int) allModifiers.stream().filter(modifier -> modifier.killerOnly).count();
        Collections.shuffle(allModifiers);

        allModifiers.sort(Comparator.comparingInt(mod -> {
            if (mod.canOnlyBeAppliedTo != null && !mod.canOnlyBeAppliedTo.isEmpty()) {
                return mod.canOnlyBeAppliedTo.size();
            }
            return Integer.MAX_VALUE;
        }));

        // 修饰符轮换名单接管：仅当名单启用且管理员已在名单中配置了至少一个修饰符时，
        // 才由名单决定修饰符的启用/禁用（取代 disabledModifiers），但数量仍沿用 MODIFIER_MAX，
        // 地图限制也仍然生效。未配置任何修饰符时保持原有行为，避免老名单升级后修饰符全部消失。

        ArrayList<ServerPlayer> shuffledPlayers = new ArrayList<>(players);
        for (var mod : allModifiers) {
            if (mod.boundRoles.isEmpty() || SREDisableManager.isModifierDisabled(mod)) continue;
            for (ServerPlayer player : players) {
                if (mod.boundRoles.contains(gameWorldComponent.getRole(player))
                        && canAssignModifierToPlayer(mod, player, gameWorldComponent,
                                tempModifierAssignments, maxModifiersPerPlayer)) {
                    addModifierAssignment(tempModifierAssignments, player.getUUID(), mod);
                }
            }
        }
        List<SREModifier> priorityModifiers = new ArrayList<>();
        allModifiers.removeIf(modifier -> {
            if (!RoundRateUpPlan.isModifierTriggered(modifier)) {
                return false;
            }
            priorityModifiers.add(modifier);
            return true;
        });
        Collections.shuffle(priorityModifiers);
        priorityModifiers.sort(Comparator.comparingInt(RoundRateUpPlan::getTriggeredModifierRate).reversed());
        allModifiers.addAll(0, priorityModifiers);
        for (var mod : allModifiers) {
            Collections.shuffle(shuffledPlayers);

            int playersAssigned = (int) tempModifierAssignments.values().stream()
                    .filter(assigned -> assigned.contains(mod)).count();
            int specificDesiredRoleCount = desiredModifierCount;

            if (mod.killerOnly) {
                specificDesiredRoleCount = (int) Math.floor(Math.floor((double) players.size() / 7) / killerMods);
                specificDesiredRoleCount = Math.max(specificDesiredRoleCount, 1);
            }
            if (Harpymodloader.FORCED_MODDED_MODIFIER.containsKey(mod)) {
                for (ServerPlayer player : shuffledPlayers) {
                    if (Harpymodloader.FORCED_MODDED_MODIFIER.get(mod).contains(player.getUUID())) {
                        if (getAssignedModifierCount(tempModifierAssignments,
                                player.getUUID()) >= maxModifiersPerPlayer) {
                            continue;
                        }
                        // 临时存储，稍后统一添加
                        if (addModifierAssignment(tempModifierAssignments, player.getUUID(), mod)) {
                            // ModifierAssigned.EVENT.invoker().assignModifier(player, mod);
                            playersAssigned++;
                        }
                    }
                }
            }
            if (SREDisableManager.isModifierDisabled(mod)) {
                continue;
            }

            // 名单只决定修饰符是否启用（上面的过滤），数量始终沿用 MODIFIER_MAX，名单不再接管数量。
            int m_max = Harpymodloader.MODIFIER_MAX.getOrDefault(mod.identifier(), 1);
            int targetAssignments = specificDesiredRoleCount;

            if (m_max == -1 || m_max == 0)
                continue;
            if (m_max != -2) {
                targetAssignments = Math.min(targetAssignments, m_max);
            }
            if (playersAssigned >= targetAssignments) {
                continue;
            }

            List<ServerPlayer> candidates = new ArrayList<>(shuffledPlayers);
            candidates.removeIf(player -> !canAssignModifierToPlayer(mod, player, gameWorldComponent,
                    tempModifierAssignments, maxModifiersPerPlayer));
            Collections.shuffle(candidates);
            candidates.sort(Comparator.comparingInt(
                    player -> getAssignedModifierCount(tempModifierAssignments, player.getUUID())));

            for (ServerPlayer player : candidates) {
                if (playersAssigned >= targetAssignments) {
                    break;
                }
                // 临时存储，稍后统一添加
                if (addModifierAssignment(tempModifierAssignments, player.getUUID(), mod)) {
                    playersAssigned++;
                }
            }
        }

        // 统一将临时存储的修饰符添加到组件中
        for (Map.Entry<UUID, List<SREModifier>> entry : tempModifierAssignments.entrySet()) {
            UUID playerUuid = entry.getKey();
            for (SREModifier mod : entry.getValue()) {
                var p = serverWorld.getPlayerByUUID(playerUuid);
                worldModifierComponent.addModifier(playerUuid, mod, false);
                ModifierAssigned.EVENT.invoker().assignModifier(p, mod);
            }
        }

        // 等所有修饰符都添加完成后，再同步整个组件
        worldModifierComponent.sync();

        for (ServerPlayer player : players) {
            var modifiers = worldModifierComponent.getDisplayableModifiers(player);
            if (!modifiers.isEmpty()) {
                MutableComponent modifiersText = Component.translatable("announcement.star.modifier")
                        .withStyle(ChatFormatting.GRAY)
                        .append(ComponentUtils.formatList(modifiers, Component.literal(", "),
                                modifier -> modifier.getName(false).withColor(modifier.color)));
                player.displayClientMessage(modifiersText, true);
            } else {
                if (!HMLModifiers.MODIFIERS.isEmpty()) {
                    player.displayClientMessage(
                            Component.translatable("announcement.star.no_modifiers")
                                    .withStyle(ChatFormatting.DARK_GRAY),
                            true);
                }
            }
        }
    }

    private static boolean addModifierAssignment(Map<UUID, List<SREModifier>> modifierAssignments, UUID playerUuid,
            SREModifier modifier) {
        List<SREModifier> playerModifiers = modifierAssignments.computeIfAbsent(playerUuid, k -> new ArrayList<>());
        if (playerModifiers.contains(modifier) || playerModifiers.stream().anyMatch(modifier::conflictsWith)) {
            return false;
        }
        playerModifiers.add(modifier);
        return true;
    }

    private static boolean canAssignModifierToPlayer(SREModifier modifier, ServerPlayer player,
            SREGameWorldComponent gameWorldComponent, Map<UUID, List<SREModifier>> modifierAssignments,
            int maxModifiersPerPlayer) {
        UUID playerUuid = player.getUUID();
        if (getAssignedModifierCount(modifierAssignments, playerUuid) >= maxModifiersPerPlayer) {
            return false;
        }
        List<SREModifier> playerModifiers = modifierAssignments.get(playerUuid);
        if (playerModifiers != null) {
            if (playerModifiers.contains(modifier) || playerModifiers.stream().anyMatch(modifier::conflictsWith)) {
                return false;
            }
        }

        var role = gameWorldComponent.getRole(player);
        if (!modifier.allowsRoleTeam(role)) return false;
        if (modifier.canOnlyBeAppliedTo != null && !modifier.canOnlyBeAppliedTo.isEmpty() && role != null
                && !modifier.canOnlyBeAppliedTo.contains(role)) {
            return false;
        }
        if (modifier.cannotBeAppliedTo != null && role != null && modifier.cannotBeAppliedTo.contains(role)) {
            return false;
        }
        if (modifier.killerOnly && (role == null || !role.canUseKiller())) {
            return false;
        }
        if (modifier.civilianOnly && !gameWorldComponent.isInnocent(player)) {
            return false;
        }
        if (modifier.notVigilante && gameWorldComponent.isVigilanteTeam(player)) {
            return false;
        }
        return true;
    }

    private static int getAssignedModifierCount(Map<UUID, List<SREModifier>> modifierAssignments, UUID playerUuid) {
        List<SREModifier> playerModifiers = modifierAssignments.get(playerUuid);
        return playerModifiers == null ? 0 : playerModifiers.size();
    }

    public static List<RoleInstance> getAllRoles(int killerCount, int vigilanteCount, int neutralsCount, int playerSize,
            int forcedRoleSize) {
        return getAllRoles(killerCount, vigilanteCount, neutralsCount, playerSize, forcedRoleSize, List.of());
    }

    /** 创建阵营职业池，自选职业在绑定展开时一并计数。 */
    public static List<RoleInstance> getAllRoles(int killerCount, int vigilanteCount, int neutralsCount, int playerSize,
            int forcedRoleSize, List<SRERole> forcedRoles) {
        HarpyModLoaderConfig config = HarpyModLoaderConfig.HANDLER.instance();
        boolean enableCivilianInPool = config.enableCivilianInPool;
        RoleAssignmentPool killerPool = RoleAssignmentPool.create("Killer",
                role -> !Harpymodloader.VANNILA_ROLES.contains(role) &&
                        !role.isOtherModeRole() &&
                        !role.isNeutrals() && !role.isNeutralForKiller() &&
                        role.canUseKiller() &&
                        !role.isInnocent() &&
                        role != TMMRoles.CIVILIAN);
        RoleAssignmentPool vigilantePool = RoleAssignmentPool.create("Vigilante",
                role -> !Harpymodloader.VANNILA_ROLES.contains(role) &&
                        role.isVigilanteTeam() && !role.isOtherModeRole());
        // 中立池
        RoleAssignmentPool neutralsPool = RoleAssignmentPool.create("Neutrals",
                role -> (!Harpymodloader.VANNILA_ROLES.contains(role) &&
                        !role.isOtherModeRole() &&
                        ((!role.canUseKiller() &&
                                !role.isInnocent()) || role.isNeutrals())
                        &&
                        role != TMMRoles.CIVILIAN));
        // 平民池（只包含真正的"平民"角色，例如医生等）
        // 当 enableCivilianInPool 开启时，允许 sre:civilian 进入池中
        RoleAssignmentPool civilianPool = RoleAssignmentPool.create("Civilian",
                role -> !Harpymodloader.VANNILA_ROLES.contains(role) &&
                        !role.isOtherModeRole() &&
                        !role.isVigilanteTeam() &&
                        !role.canUseKiller() &&
                        !role.isNeutrals() &&
                        role.isInnocent() &&
                        (enableCivilianInPool || role != TMMRoles.CIVILIAN));
        // 如果开启 civilian 进池，设置最大数量为 1
        if (enableCivilianInPool) {
            Harpymodloader.setRoleMaximum(TMMRoles.CIVILIAN.getIdentifier(), 1);
        }
        return getAllRoles(killerCount, vigilanteCount, neutralsCount, playerSize, forcedRoleSize, killerPool,
                neutralsPool, vigilantePool, civilianPool, true, forcedRoles);
    }

    public static List<RoleInstance> getAllRoles(int killerCount, int vigilanteCount, int neutralsCount, int playerSize,
            int forcedRoleSize, RoleAssignmentPool killerPool, RoleAssignmentPool neutralsPool,
            RoleAssignmentPool vigilantePool, RoleAssignmentPool civilianPool, boolean haveOccupationRoles) {
        return getAllRoles(killerCount, vigilanteCount, neutralsCount, playerSize, forcedRoleSize, killerPool,
                neutralsPool, vigilantePool, civilianPool, haveOccupationRoles, List.of());
    }

    public static List<RoleInstance> getAllRoles(int killerCount, int vigilanteCount, int neutralsCount, int playerSize,
            int forcedRoleSize, RoleAssignmentPool killerPool, RoleAssignmentPool neutralsPool,
            RoleAssignmentPool vigilantePool, RoleAssignmentPool civilianPool, boolean haveOccupationRoles,
            List<SRERole> forcedRoles) {
        return getAllRoles(killerCount, vigilanteCount, neutralsCount, playerSize, forcedRoleSize, killerPool,
                neutralsPool, vigilantePool, civilianPool, haveOccupationRoles, forcedRoles, 10);
    }

    /**
     * 新的模块化角色分配方法
     * 处理强制角色、计算各类型角色数量、创建角色池、分配角色以及处理关联角色
     */
    public static List<RoleInstance> getAllRoles(int killerCount, int vigilanteCount, int neutralsCount, int playerSize,
            int forcedRoleSize, RoleAssignmentPool killerPool, RoleAssignmentPool neutralsPool,
            RoleAssignmentPool vigilantePool, RoleAssignmentPool civilianPool, boolean haveOccupationRoles,
            List<SRERole> forcedRoles,
            int maxDepth) {
        // 第一步，从各池中扣除强制职业及其双向绑定同伴与互斥职业，防止随机池抽到重复同伴或与强制组互斥的职业
        List<SRERole> reservedForPools = List.of();
        if (forcedRoles != null && !forcedRoles.isEmpty()) {
            reservedForPools = haveOccupationRoles
                    ? RoleAssignmentManager.getRequiredRoles(forcedRoles)
                    : forcedRoles;
            if (reservedForPools.isEmpty()) {
                reservedForPools = forcedRoles;
            }
            for (var role : reservedForPools) {
                killerPool.removeRoleCount(role, 1);
                neutralsPool.removeRoleCount(role, 1);
                vigilantePool.removeRoleCount(role, 1);
                civilianPool.removeRoleCount(role, 1);
                for (var opposing : role.opposingRoles) {
                    if (opposing != null) {
                        killerPool.removeRoleCount(opposing, 1000);
                        neutralsPool.removeRoleCount(opposing, 1000);
                        vigilantePool.removeRoleCount(opposing, 1000);
                        civilianPool.removeRoleCount(opposing, 1000);
                    }
                }
            }
        }
        // 第二步：创建角色池并分配角色
        // 杀手池
        if (playerSize - forcedRoleSize <= 0)
            return List.of();
        List<SRERole> assignedKillers = killerPool.selectRoles(killerCount);

        // 警卫池 - 使用无限重复模式，因为警卫职业数量有限
        Harpymodloader.setRoleMaximum(ModRoles.SHERIFF_ID, 100);

        List<SRERole> assignedVigilantes = vigilantePool.selectRoles(vigilanteCount);

        List<SRERole> assignedNatures = neutralsPool.selectRoles(neutralsCount);

        // 处理 setOccupiedRoleCount(0) 的职业：这些职业不占用原有杀手/中立/警长名额，
        // 而是替换一个平民位。统计各阵营中 occupied=0 的数量，额外补充同阵营职业并减少平民数。
        // 注意：平民（非警长阵营）不应该设置 occupiedRoleCount(0)，此处做安全兜底改为1，避免平民自己"替换"平民。
        long zeroKillers = assignedKillers.stream().filter(r -> r.getOccupiedRoleCount() <= 0 && !killerPool.usedPriority(r)).count();
        long zeroVigilantes = assignedVigilantes.stream().filter(r -> r.getOccupiedRoleCount() <= 0 && !vigilantePool.usedPriority(r)).count();
        long zeroNeutrals = assignedNatures.stream().filter(r -> r.getOccupiedRoleCount() <= 0 && !neutralsPool.usedPriority(r)).count();

        if (zeroKillers > 0) {
            assignedKillers.addAll(killerPool.selectRoles((int) zeroKillers));
        }
        if (zeroVigilantes > 0) {
            assignedVigilantes.addAll(vigilantePool.selectRoles((int) zeroVigilantes));
        }
        if (zeroNeutrals > 0) {
            assignedNatures.addAll(neutralsPool.selectRoles((int) zeroNeutrals));
        }

        // ===== 领袖特判 =====
        // 领袖需要非杀手方中立（type 2）职业作为追随者。
        // 若本次抽选出的中立职业中，除领袖外没有其它 type 2 职业，说明本局领袖没有可招募对象，
        // 将其从池中移除，并补抽等量的中立职业（排除领袖），保证中立名额数量不变。
        long leaderDrawn = assignedNatures.stream()
                .filter(r -> r != null && ModRoles.LEADER_ID.equals(r.identifier())).count();
        if (leaderDrawn > 0) {
            boolean hasOtherNonKillerNeutral = assignedNatures.stream()
                    .anyMatch(r -> r != null && !ModRoles.LEADER_ID.equals(r.identifier())
                            && PlayerRoleWeightManager.getRoleType(r) == 2)
                    || reservedForPools.stream()
                            .anyMatch(r -> r != null && !ModRoles.LEADER_ID.equals(r.identifier())
                                    && PlayerRoleWeightManager.getRoleType(r) == 2);
            if (!hasOtherNonKillerNeutral) {
                assignedNatures.removeIf(r -> r != null && ModRoles.LEADER_ID.equals(r.identifier()));
                assignedNatures.addAll(neutralsPool.selectRoles((int) leaderDrawn,
                        r -> r != null && !ModRoles.LEADER_ID.equals(r.identifier())));
            }
        }

        // 第三步：计算平民数量（扣除所有特殊阵营抽选数，以及强制职业和它们已预留的绑定同伴人头数）
        int assignedSpecialCount = assignedKillers.size() + assignedVigilantes.size() + assignedNatures.size();
        int reservedHeadCount = Math.max(forcedRoleSize, reservedForPools.size());
        int civilianCount = Math.max(0, playerSize - assignedSpecialCount - reservedHeadCount);

        civilianPool.setIgnoreRoleOccupiedCount(true);
        List<SRERole> assignedCivilians = civilianPool.selectRoles(civilianCount);

        // 平民（非警长阵营）如果设置了 setOccupiedRoleCount(0)，兜底改为1，避免平民自身触发"替换平民"逻辑
        for (SRERole civilian : assignedCivilians) {
            if (!civilian.isVigilanteTeam() && civilian.getOccupiedRoleCount() <= 0) {
                civilian.setOccupiedRoleCount(1);
            }
        }

        // 第四步：合并所有分配的角色（包括处理关联角色）
        List<SRERole> allRoles = new ArrayList<>();
        allRoles.addAll(assignedKillers);
        allRoles.addAll(assignedVigilantes);
        allRoles.addAll(assignedNatures);
        allRoles.addAll(assignedCivilians);

        // 同档 UP 职业在所有阵营的组合竞争中使用随机顺序。
        List<SRERole> priorityRoles = new ArrayList<>();
        allRoles.removeIf(role -> {
            if (!RoundRateUpPlan.isRoleTriggered(role)) {
                return false;
            }
            priorityRoles.add(role);
            return true;
        });
        Collections.shuffle(priorityRoles);
        priorityRoles.sort(Comparator.comparingInt(RoundRateUpPlan::getTriggeredRoleRate).reversed());
        allRoles.addAll(0, priorityRoles);

        // 展开关联角色
        List<RoleInstance> roleInstantList = new ArrayList<>();

        for (SRERole role : allRoles) {
            roleInstantList.add(new RoleInstance(UUID.randomUUID(), role));
        }
        List<RoleInstance> resultRoleInstances;
        if (haveOccupationRoles) {
            // 互斥与绑定在同一次选择中判定，预先删除单个职业会拆散绑定组合。
            resultRoleInstances = RoleAssignmentManager.expandWithCompanionRoles(roleInstantList,
                    forcedRoles == null ? List.of() : forcedRoles, playerSize);
        } else {
            resultRoleInstances = RoleAssignmentManager.removeOpposingJobs(roleInstantList, killerPool,
                    neutralsPool, vigilantePool, civilianPool, false, maxDepth);
        }

        int needCivilian = (playerSize - forcedRoleSize) - resultRoleInstances.size();
        if (needCivilian > 0) {
            List<SRERole> existingRoles = new ArrayList<>();
            if (forcedRoles != null) {
                existingRoles.addAll(forcedRoles);
            }
            for (RoleInstance instance : resultRoleInstances) {
                if (instance != null && instance.role() != null) {
                    existingRoles.add(instance.role());
                }
            }
            for (int i = 0; i < needCivilian; i++) {
                SRERole filler = civilianPool.selectRole(candidate -> candidate != null
                        && candidate != TMMRoles.CIVILIAN
                        && candidate.canBeRandomed()
                        && !RoleAssignmentManager.hasCompanionRole(candidate)
                        && existingRoles.stream().noneMatch(other -> RoleAssignmentManager.areOpposing(candidate, other))
                        && existingRoles.stream().filter(other -> other.identifier().equals(candidate.identifier())).count()
                                < Math.max(1, Harpymodloader.getRoleCapacity(candidate)));
                if (filler == null) {
                    filler = TMMRoles.CIVILIAN;
                }
                existingRoles.add(filler);
                resultRoleInstances.add(new RoleInstance(UUID.randomUUID(), filler));
            }
        }
        return resultRoleInstances;
    }

    public static Map<Player, SRERole> assignRolesToPlayers(ServerLevel serverWorld, List<ServerPlayer> players) {
        Map<Player, SRERole> roleAssignments = new HashMap<>();
        for (Player player : players) {
            roleAssignments.put(player, null);
        }

        // 第一步：处理强制分配的角色
        Map<UUID, SRERole> forcedRolesMap = io.wifi.starrailexpress.progression.SelfSelectValidator
                .selectForRound(serverWorld, players);
        List<SRERole> reservedRoles = RoleAssignmentManager.getRequiredRoles(forcedRolesMap.values());
        List<SRERole> forcedRoles = new ArrayList<>();
        int killerCount = RoleCountManager.getKillerCount(players.size());
        int vigilanteCount = RoleCountManager.getVigilanteCount(players.size());
        int neutralsCount = RoleCountManager.getNeutralCount(players.size());
        for (var entry : forcedRolesMap.entrySet()) {
            Player player = serverWorld.getPlayerByUUID(entry.getKey());
            forcedRoles.add(entry.getValue());
            roleAssignments.put(player, entry.getValue());
        }
        // Required roles include shared companions once and both heads of self-bound roles.
        for (SRERole role : reservedRoles) {
            int occupied = io.wifi.starrailexpress.progression.SelfSelectGate.getExpandedSlotCost(role);
            if (io.wifi.starrailexpress.progression.SelfSelectGate.isKillerPoolRole(role)) {
                killerCount -= occupied;
            } else if (io.wifi.starrailexpress.progression.SelfSelectGate.isVigilantePoolRole(role)) {
                vigilanteCount -= occupied;
            } else if (io.wifi.starrailexpress.progression.SelfSelectGate.isNeutralPoolRole(role)) {
                neutralsCount -= occupied;
            }
        }

        // 确保数量不为负数
        killerCount = Math.max(0, killerCount);
        vigilanteCount = Math.max(0, vigilanteCount);
        neutralsCount = Math.max(0, neutralsCount);

        List<RoleInstance> expandedRoles = getAllRoles(killerCount, vigilanteCount, neutralsCount, players.size(),
                forcedRolesMap.size(), forcedRoles);
        RandomSource random = serverWorld.random;
        // 第五步：为未分配的玩家分配角色
        List<ServerPlayer> unassignedPlayers = new ArrayList<>();
        for (ServerPlayer player : players) {
            if (roleAssignments.get(player) == null) {
                unassignedPlayers.add(player);
            }
        }
        // 保底
        for (var p : players) {
            if (PlayerRoleWeightManager.ForcePlayerTeam.containsKey(p.getUUID()))
                continue;
            var manager = PlayerRoleWeightManager.playerWeights.get(p.getUUID());
            if (manager != null) {
                if (manager.getStreakCount() >= random.nextInt(4, 7)) {
                    int highestWeightType = PlayerRoleWeightManager.getHighestScoredType(p.getUUID());
                    if (highestWeightType == manager.getLastAssignedFactionGroup())
                        continue;
                    PlayerRoleWeightManager.forceTeam(p.getUUID(), highestWeightType, ForceTeamType.ROLE_WEIGHTS);
                }
            }
        }
        // 创建权重分布用于分配展开后的角色
        List<Map.Entry<RoleInstance, Float>> roleWeights = new ArrayList<>();

        for (var role : expandedRoles) {
            roleWeights.add(new AbstractMap.SimpleEntry<>(role,
                    HarpyModLoaderConfig.HANDLER.instance().useCustomRoleWeights
                            ? org.agmas.harpymodloader.modded_murder.ModdedWeights.getRoleWeight(role.role()) : 1f));
        }
        Collections.shuffle(roleWeights);
        final var collect = roleWeights
                .stream()
                .collect(Collectors.toMap(
                        a -> a.getKey(),
                        a -> a.getValue(),
                        (existing, replacement) -> existing, // 如果键重复，保留第一个值
                        LinkedHashMap::new));
        var hashMap = new LinkedHashMap<>(collect);
        {
            var roleSelectors = new HashMap<Integer, RoleWeightedUtil>();
            {
                var roleIdToRoleMaps = new HashMap<Integer, HashMap<RoleInstance, Float>>();
                for (var entry : hashMap.entrySet()) {
                    var role = entry.getKey();
                    Float roleWeight = entry.getValue();
                    int roleType = PlayerRoleWeightManager.getRoleType(role.role());
                    if (!roleIdToRoleMaps.containsKey(roleType)) {
                        roleIdToRoleMaps.put(roleType, new HashMap<>());
                    }
                    roleIdToRoleMaps.get(roleType).put(role, roleWeight);
                }
                for (var entry : roleIdToRoleMaps.entrySet()) {
                    roleSelectors.putIfAbsent(entry.getKey(), new RoleWeightedUtil(entry.getValue()));
                }
            }
            {
                // 分配forceTeam
                for (var entry : new java.util.ArrayList<>(PlayerRoleWeightManager.ForcePlayerTeam.entrySet())) {
                    UUID playerUid = entry.getKey();
                    var selectedPlayer = unassignedPlayers.stream().filter((p) -> p.getUUID().equals(playerUid))
                            .findFirst().orElse(null);
                    if (selectedPlayer == null)
                        continue;
                    var forceTeamInfo = entry.getValue();
                    int roleType = forceTeamInfo.roleType();
                    var roleSelector = roleSelectors.get(roleType);
                    RoleInstance roleInstant = null;
                    if (roleSelector != null) {
                        roleInstant = roleSelector.selectRandomKeyBasedOnWeightsAndRemoved();
                    }
                    SRERole selectedRole = null;
                    if (roleInstant != null) {
                        hashMap.remove(roleInstant);
                        selectedRole = roleInstant.role();
                        roleAssignments.put(selectedPlayer, selectedRole);
                        unassignedPlayers.remove(selectedPlayer);
                        Harpymodloader.LOGGER.debug(
                                "Assign player [{}] to {} ({})",
                                playerUid, selectedRole.getIdentifier().toString(),
                                roleType);
                    } else {
                        PlayerRoleWeightManager.boostKillerSideAfterForceFailure(playerUid);
                        Harpymodloader.LOGGER.warn(
                                "Couldn't force player [{}]'s role to {} because there are no roles available for him.",
                                playerUid,
                                roleType);
                    }
                }
            }
        }
        RoleWeightedUtil roleSelector = new RoleWeightedUtil(hashMap);
        // 分配展开后的角色给未分配的玩家

        Collections.shuffle(unassignedPlayers);
        while (unassignedPlayers.size() > 0 && roleSelector.size() > 0) {
            RoleInstance roleInstant = roleSelector.selectRandomKeyBasedOnWeightsAndRemoved();
            SRERole selectedRole = null;
            if (roleInstant != null) {
                selectedRole = roleInstant.role();
            }
            if (selectedRole != null) {
                int selectedRoleType = PlayerRoleWeightManager.getRoleType(selectedRole);
                Player selectedPlayer = pickPlayerWithProgressBias(serverWorld, unassignedPlayers, selectedRoleType);
                if (selectedPlayer != null) {
                    unassignedPlayers.remove(selectedPlayer);
                    roleAssignments.put(selectedPlayer, selectedRole);
                    ProgressionDataManager.onRoleAssigned((ServerPlayer) selectedPlayer, selectedRole);
                }
            }
        }
        for (var up : unassignedPlayers) {
            // 职业不够时优先补抽未出场的普通好人职业，仅在平民池耗尽时回退白板平民
            SRERole fallback = pickReplacementCivilianRole(roleAssignments);
            roleAssignments.put(up, fallback);
            ProgressionDataManager.onRoleAssigned((ServerPlayer) up, fallback);
        }

        // ── 终局校验①：同一职业的人数不得超过它的名额上限（ROLE_MAX）──
        //
        // "使用自选卡也要满足职业刷新规则"：迪奥 / 布袋鬼 这类名额上限为 1 的职业，
        // 一局里只能有一个。绑定展开、自选占位、自然抽取三条路径都可能导致重复
        //（实测：自选迪奥 → 场上两个迪奥），这里统一兜底收敛。
        // 自选占位者与成对职业不动：自选是玩家花卡换来的；成对职业拆开就等于拆配对。
        {
            Map<net.minecraft.resources.ResourceLocation, Integer> counts = new HashMap<>();
            for (SRERole r : roleAssignments.values()) {
                if (r != null) {
                    counts.merge(r.identifier(), 1, Integer::sum);
                }
            }
            for (var e : new ArrayList<>(roleAssignments.entrySet())) {
                SRERole r = e.getValue();
                if (r == null || r == TMMRoles.CIVILIAN) {
                    continue;
                }
                int cap = Math.max(1, Harpymodloader.getRoleCapacity(r));
                int count = counts.getOrDefault(r.identifier(), 0);
                if (count <= cap) {
                    continue;
                }
                if (forcedRolesMap.containsKey(e.getKey().getUUID())) {
                    continue; // 自选的保留（玩家花了卡）
                }
                // 注意：这里**不做成对保护**。
                // 名额上限（ROLE_MAX）是权威规则 —— 迪奥上限 1 就只允许 1 个。
                // 如果因为"承太郎在场"就认为迪奥成对、可以被豁免，那第二个迪奥
                // 就会躲过收敛，等于这个兜底形同虚设（推演直接暴露过这一点）。
                // 成对保护只用于校验②的阵营预算（那里多 1 个人不拆配对更重要）。
                counts.merge(r.identifier(), -1, Integer::sum);
                SRERole replacement = pickReplacementCivilianRole(roleAssignments);
                roleAssignments.put(e.getKey(), replacement);
                counts.merge(replacement.identifier(), 1, Integer::sum);
                Harpymodloader.LOGGER.warn("[RoleCount] {} 超出名额上限 {}（共 {} 个），已替换为 {}",
                        r.identifier(), cap, count, replacement.identifier());
            }
        }

        // ── 终局校验②：各阵营实际人数不得超过预算 ──
        //
        // 这是轮选模式的思路搬到谋杀模式：轮选靠 rolePool 的总量约束住人数，
        // 谋杀模式以前没有任何终局校验，于是可能出现"13 人局 3 个杀手 / 3 个警长"。
        // 杀手/警长是**独立**取池的，池内又有 occupiedRoleCount(2) 的职业（布袋鬼/诡客/迪奥），
        // 加上绑定补位腾位，最终可能多出一个人。这里兜底：超出的降级为平民。
        {
            int n = players.size();
            int budgetKiller = RoleCountManager.getKillerCount(n);
            int budgetVigilante = RoleCountManager.getVigilanteCount(n);
            int budgetNeutral = RoleCountManager.getNeutralCount(n);

            int overK = (int) roleAssignments.values().stream()
                    .filter(r -> r != null && r.canUseKiller())
                    .mapToInt(r -> Math.max(1, r.getOccupiedRoleCount())).sum() - budgetKiller;
            int overV = (int) roleAssignments.values().stream()
                    .filter(r -> r != null && r.isVigilanteTeam())
                    .mapToInt(r -> Math.max(1, r.getOccupiedRoleCount())).sum() - budgetVigilante;
            int overN = (int) roleAssignments.values().stream()
                    .filter(r -> r != null && !r.isInnocent() && !r.canUseKiller() && !r.isVigilanteTeam())
                    .mapToInt(r -> Math.max(1, r.getOccupiedRoleCount())).sum() - budgetNeutral;

            if (overK > 0 || overV > 0 || overN > 0) {
                Harpymodloader.LOGGER.warn(
                        "[RoleCount] 超标(杀手+{} 警长+{} 中立+{})，按预算 {}/{}/{} 裁剪超出的部分",
                        Math.max(0, overK), Math.max(0, overV), Math.max(0, overN),
                        budgetKiller, budgetVigilante, budgetNeutral);
                // 阵营裁剪必须保留绑定双方，单向绑定的主职业也不能移除。
                java.util.Set<SRERole> allCompanions = new java.util.HashSet<>();
                for (SRERole r0 : roleAssignments.values()) {
                    if (r0 == null) {
                        continue;
                    }
                    var occ0 = Harpymodloader.getOccupationRoles(r0);
                    if (occ0 != null) {
                        for (SRERole c0 : occ0) {
                            if (c0 != null) {
                                allCompanions.add(c0);
                            }
                        }
                    }
                }
                var trimOrder = new ArrayList<>(roleAssignments.entrySet());
                trimOrder.sort(Comparator.comparingInt(entry -> RoundRateUpPlan.getTriggeredRoleRate(entry.getValue())));
                for (var e : trimOrder) {
                    SRERole r = e.getValue();
                    if (r == null || r == TMMRoles.CIVILIAN) {
                        continue;
                    }
                    if (forcedRolesMap.containsKey(e.getKey().getUUID())) {
                        continue; // 自选的保留
                    }
                    // 绑定职业也保留：它是主职业的硬依赖（布袋鬼→诡客、悍匪→钳工、
                    // 毒师→医生、迪奥→承太郎、重刑犯→狱警…），降级成平民就等于
                    // "主职业没有绑定职业"。宁可某阵营多 1 个，也不能把配对拆掉。
                    if (RoleAssignmentManager.hasCompanionRole(r)
                            || allCompanions.stream().anyMatch(c -> c != null
                                    && c.identifier().equals(r.identifier()))) {
                        continue;
                    }
                    boolean killer = r.canUseKiller();
                    boolean vigil = r.isVigilanteTeam();
                    boolean neutral = !r.isInnocent() && !killer && !vigil;
                    if (killer && overK > 0) {
                        overK -= Math.max(1, r.getOccupiedRoleCount());
                    } else if (vigil && overV > 0) {
                        overV -= Math.max(1, r.getOccupiedRoleCount());
                    } else if (neutral && overN > 0) {
                        overN -= Math.max(1, r.getOccupiedRoleCount());
                    } else {
                        continue;
                    }
                    SRERole replacement = pickReplacementCivilianRole(roleAssignments);
                    roleAssignments.put(e.getKey(), replacement);
                    Harpymodloader.LOGGER.warn("[RoleCount]   超标的 {} 已替换为 {}", r.identifier(), replacement.identifier());
                }
            }
        }
        return roleAssignments;
    }

    /**
     * 为超标降级或人数兜底挑选一个未达本局上限、无绑定同伴且不与场上互斥的普通平民阵营职业；
     * 仅在所有普通平民职业均不可用时才回退为白板平民（{@link TMMRoles#CIVILIAN}）。
     */
    private static SRERole pickReplacementCivilianRole(Map<Player, SRERole> currentAssignments) {
        Map<net.minecraft.resources.ResourceLocation, Integer> assignedCounts = new HashMap<>();
        List<SRERole> existingRoles = new ArrayList<>();
        for (SRERole assigned : currentAssignments.values()) {
            if (assigned != null) {
                assignedCounts.merge(assigned.identifier(), 1, Integer::sum);
                existingRoles.add(assigned);
            }
        }
        RoleAssignmentPool fallbackPool = RoleAssignmentPool.create("FallbackCivilian",
                role -> !Harpymodloader.VANNILA_ROLES.contains(role)
                        && !role.isOtherModeRole()
                        && !role.isVigilanteTeam()
                        && !role.canUseKiller()
                        && !role.isNeutrals()
                        && role.isInnocent()
                        && role != TMMRoles.CIVILIAN
                        && role.canBeRandomed()
                        && Harpymodloader.ROLE_MAX.getOrDefault(role.identifier(), 1) > 0
                        && !RoleAssignmentManager.hasCompanionRole(role));
        fallbackPool.setIgnoreRoleOccupiedCount(true);
        SRERole replacement = fallbackPool.selectRole(candidate -> candidate != null
                && assignedCounts.getOrDefault(candidate.identifier(), 0) < Math.max(1, Harpymodloader.getRoleCapacity(candidate))
                && existingRoles.stream().noneMatch(other -> RoleAssignmentManager.areOpposing(candidate, other)));
        return replacement != null ? replacement : TMMRoles.CIVILIAN;
    }

    public static Player pickPlayerWithProgressBias(ServerLevel serverWorld, List<ServerPlayer> unassignedPlayers,
            int selectedRoleType) {
        // 目前采用forceTeam逻辑所以无需判断
        return PlayerRoleAssigner.pickByInverseWeight(unassignedPlayers, selectedRoleType);
    }

    @Override
    public void tickServerGameLoop(ServerLevel serverWorld, SREGameWorldComponent gameWorldComponent) {
        super.tickServerGameLoop(serverWorld, gameWorldComponent);
        GameUtils.WinStatus winStatus = GameUtils.WinStatus.NONE;

        boolean pausePassiveIncome = SREGameTimeComponent.KEY.get(serverWorld).isTimeFrozen();
        boolean civilianAlive = false;
        boolean anyAlive = false;
        for (ServerPlayer player : serverWorld.players()) {
            if (!pausePassiveIncome) {
                // passive money
                if (gameWorldComponent.canAutoAddMoney(player)) {
                    Integer balanceToAdd = GameConstants.getPassiveMoneyTicker().apply(serverWorld.getGameTime());
                    if (balanceToAdd > 0) {
                        SREPlayerShopComponent.KEY.get(player).addToBalance(balanceToAdd,
                                org.agmas.noellesroles.game.economy.MoneyFlow.IncomeType.PASSIVE);
                    }
                }
                if (gameWorldComponent.isRole(player, TMMRoles.VIGILANTE)
                        && !GameUtils.isPlayerEliminated(player)
                        && serverWorld.getGameTime() % VIGILANTE_PASSIVE_MONEY_INTERVAL_TICKS == 0) {
                    SREPlayerShopComponent.KEY.get(player).addToBalance(VIGILANTE_PASSIVE_MONEY_AMOUNT,
                            org.agmas.noellesroles.game.economy.MoneyFlow.IncomeType.PASSIVE);
                }
            }
            anyAlive |= GameUtils.isPlayerAliveAndSurvival(player);

            // check if some civilians are still alive
            if (gameWorldComponent.isInnocent(player) && !GameUtils.isPlayerEliminated(player)) {
                civilianAlive = true;
            }
        }

        if (pausePassiveIncome && !anyAlive) {
            return;
        }

        // check killer win condition (killed all civilians)
        if (!civilianAlive) {
            winStatus = GameUtils.WinStatus.KILLERS;
        }

        // check passenger win condition (all killers are dead)
        if (winStatus == GameUtils.WinStatus.NONE) {
            winStatus = GameUtils.WinStatus.PASSENGERS;
            for (UUID player : gameWorldComponent.getAllKillerPlayers()) {
                if (!GameUtils.isPlayerEliminated(serverWorld.getPlayerByUUID(player))) {
                    winStatus = GameUtils.WinStatus.NONE;
                }
            }
        }

        // check if out of time
        // 注意：亡命徒（含变体）在场时会把 winStatus 重置为 NONE 让游戏继续，
        // 因此超时判定必须放在亡命徒检查之前，避免覆盖掉亡命徒的拦截结果
        if (!SREGameTimeComponent.KEY.get(serverWorld).hasTime())
            winStatus = GameUtils.WinStatus.TIME;

        // 检查场上是否存在亡命徒（含屠夫、清算者等变体）
        if (winStatus != GameUtils.WinStatus.NONE) {
            boolean hasLooseEndAlive = false;
            List<ServerPlayer> lastLooseEnds = new ArrayList<>();

            for (ServerPlayer player : serverWorld.players()) {
                if (ModRoles.isLooseEndVariant(gameWorldComponent.getRole(player))
                        && !GameUtils.isPlayerEliminated(player)) {
                    hasLooseEndAlive = true;
                    lastLooseEnds.add(player);
                }
            }

            // 如果只有亡命徒存活，且没有其他存活玩家，触发亡命徒获胜
            if (hasLooseEndAlive) {
                // 检查是否有其他非亡命徒的存活玩家
                // 注意：坠木(dream)和皮革嘎的(piggod)不计入亡命徒击杀目标，
                // 亡命徒只需击杀除这两个角色外的其他人即可获胜
                boolean hasOtherAlive = false;
                for (ServerPlayer player : serverWorld.players()) {
                    if (!ModRoles.isLooseEndVariant(gameWorldComponent.getRole(player))
                            && !gameWorldComponent.isRole(player, ModRoles.ZHUIMU)
                            && !gameWorldComponent.isRole(player, ModRoles.PIGE)
                            && !gameWorldComponent.isRole(player, ModRoles.MONOKUMA)
                            && !GameUtils.isPlayerEliminated(player)) {
                        hasOtherAlive = true;
                        break;
                    }
                }
                if (!hasOtherAlive) {
                    winStatus = GameUtils.WinStatus.LOOSE_END;
                    // 补充 CustomWinnerID: loose_end
                    var roundEnd = SREGameRoundEndComponent.KEY.get(serverWorld);
                    roundEnd.CustomWinnerID = "loose_end";
                    for (ServerPlayer looseEnd : lastLooseEnds)
                        roundEnd.CustomWinnerPlayers.add(looseEnd.getUUID());
                } else {
                    // 有其他玩家存活，游戏继续
                    winStatus = GameUtils.WinStatus.NONE;
                }
            }
        }

        // game end on win and display
        GameUtils.WinStatus modifiedWinStatus = allowGameEnd(serverWorld, winStatus, false, gameWorldComponent);
        if (!modifiedWinStatus.equals(GameUtils.WinStatus.NOT_MODIFY)) {
            winStatus = modifiedWinStatus;
        }
        if (winStatus != GameUtils.WinStatus.NONE
                && gameWorldComponent.getGameStatus() == SREGameWorldComponent.GameStatus.ACTIVE) {
            SREGameRoundEndComponent.KEY.get(serverWorld).setRoundEndData(serverWorld.players(), winStatus);
            GameUtils.stopGame(serverWorld);
        }
    }

    public GameUtils.WinStatus allowGameEnd(ServerLevel serverWorld, GameUtils.WinStatus winStatus,
            boolean isLooseEndsMode, SREGameWorldComponent gameWorldComponent) {
        return AllowGameEnd.EVENT.invoker().allowGameEnd(serverWorld,
                winStatus, false);
    }
}
