package org.agmas.harpymodloader.modded_murder;

import io.wifi.starrailexpress.rateup.RoundRateUpPlan;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import net.minecraft.resources.ResourceLocation;
import org.agmas.harpymodloader.Harpymodloader;
import org.agmas.harpymodloader.SREDisableManager;
import org.agmas.harpymodloader.WeightedUtil;
import org.agmas.harpymodloader.config.HarpyModLoaderConfig;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/**
 * 模块化角色分配池 - 处理通用的角色选择和计数逻辑
 * 避免重复代码，提高可维护性
 */
public class RoleAssignmentPool {
    private final WeightedUtil<SRERole> roleWeights;
    private final Map<ResourceLocation, Integer> roleCountMap;
    private final List<SRERole> priorityRoles;
    private final Set<SRERole> usedPriorityRoles = new HashSet<>();
    private final String poolName;
    private final boolean allowUnlimitedRepeats;
    public boolean ignoreeRoleOccupiedCount = false;

    private RoleAssignmentPool(String poolName, WeightedUtil<SRERole> roleWeights,
            Map<ResourceLocation, Integer> roleCountMap, List<SRERole> priorityRoles,
            boolean allowUnlimitedRepeats) {
        this.poolName = poolName;
        this.roleWeights = roleWeights;
        this.roleCountMap = roleCountMap;
        this.priorityRoles = priorityRoles;
        this.allowUnlimitedRepeats = allowUnlimitedRepeats;
    }

    /**
     * 创建一个角色分配池
     * 
     * @param poolName 池的名称（用于日志）
     * @param filter   角色过滤条件（返回true表示该角色应该被包含在池中）
     * @return 创建的RoleAssignmentPool实例
     */
    public static RoleAssignmentPool create(String poolName, Predicate<SRERole> filter) {
        return createInternal(poolName, filter, false, true);
    }

    /** 补位按当前名单计算余量，不重新授予本局 UP 优先权。 */
    public static SRERole pickReplacementCivilianRole(Collection<SRERole> assigned) {
        List<SRERole> existing = assigned.stream().filter(java.util.Objects::nonNull).toList();
        RoleAssignmentPool pool = createInternal("FallbackCivilian",
                role -> role != TMMRoles.CIVILIAN && !Harpymodloader.VANNILA_ROLES.contains(role)
                        && !Harpymodloader.SPECIAL_ROLES.contains(role) && !role.isOtherModeRole()
                        && role.isInnocent() && !role.isVigilanteTeam() && !role.isNeutrals() && !role.canUseKiller()
                        && role.occupationRoles.isEmpty() && role.occupationedRoles.isEmpty()
                        && existing.stream().filter(other -> other.identifier().equals(role.identifier())).count()
                                < Harpymodloader.ROLE_MAX.getOrDefault(role.identifier(), 1)
                        && existing.stream().noneMatch(other -> RoleAssignmentManager.areOpposing(role, other)),
                false, false);
        SRERole replacement = pool.selectRole();
        return replacement != null ? replacement : TMMRoles.CIVILIAN;
    }

    /**
     * 创建一个支持无限重复的角色分配池
     * 同一个角色可以被多次选中
     * 
     * @param poolName 池的名称（用于日志）
     * @param filter   角色过滤条件（返回true表示该角色应该被包含在池中）
     * @return 创建的RoleAssignmentPool实例
     */
    public static RoleAssignmentPool createUnlimited(String poolName, Predicate<SRERole> filter) {
        return createInternal(poolName, filter, true, true);
    }

    /**
     * 内部方法：创建角色分配池
     */
    private static RoleAssignmentPool createInternal(String poolName, Predicate<SRERole> filter,
            boolean allowUnlimitedRepeats, boolean useRateUpPriority) {
        // 获取所有符合条件的角色
        ArrayList<SRERole> availableRoles = new ArrayList<>(TMMRoles.ROLES.values());
        availableRoles.removeIf(role -> {
            if (role.identifier().equals(TMMRoles.DISCOVERY_CIVILIAN.identifier())
                    || role.identifier().equals(TMMRoles.LOOSE_END.identifier())
                    || !filter.test(role)) {
                return true;
            }
            // 统一API处理
            return SREDisableManager.isRoleDisabled(role);
        });

        // 构建权重映射
        HashMap<SRERole, Float> roleWeights = new HashMap<>();
        for (SRERole role : availableRoles) {
            // 本局权重覆盖（地图限定职业等）优先于用户配置权重
            Float override = Harpymodloader.ROLE_WEIGHT.get(role.identifier());
            float weight = override != null
                    ? override
                    : (HarpyModLoaderConfig.HANDLER.instance().useCustomRoleWeights
                            ? ModdedWeights.getRoleWeight(role)
                            : 1f);
            if (weight <= 0)
                continue;
            roleWeights.put(role, weight);
        }

        // 构建计数映射
        Map<ResourceLocation, Integer> countMap = new HashMap<>();
        for (SRERole role : availableRoles) {
            if (allowUnlimitedRepeats) {
                // 无限模式：使用大数字表示无限
                countMap.put(role.identifier(), Integer.MAX_VALUE);
            } else {
                // 正常模式：使用ROLE_MAX配置或默认值1
                countMap.put(role.identifier(), Harpymodloader.ROLE_MAX.getOrDefault(role.identifier(), 1));
            }
        }

        List<SRERole> priorityRoles = useRateUpPriority ? new ArrayList<>(availableRoles) : new ArrayList<>();
        priorityRoles.removeIf(role -> !RoundRateUpPlan.isRoleTriggered(role)
                || !roleWeights.containsKey(role) || Harpymodloader.ROLE_MAX.getOrDefault(role.identifier(), 1) <= 0);
        Collections.shuffle(priorityRoles);
        priorityRoles.sort(Comparator.comparingInt(RoundRateUpPlan::getTriggeredRoleRate).reversed());
        return new RoleAssignmentPool(poolName, new WeightedUtil<>(roleWeights), countMap, priorityRoles,
                allowUnlimitedRepeats);
    }

    /**
     * 从池中选择一个角色
     * 
     * @return 选中的角色，如果池为空则返回null
     */
    public SRERole selectRole() {
        return selectRole((r) -> true);
    }

    /**
     * 从池中选择一个角色
     * 
     * @return 选中的角色，如果池为空则返回null
     */
    public SRERole selectRole(Predicate<SRERole> condition) {
        SRERole priorityRole = selectPriorityRole(condition, 1);
        return priorityRole != null ? priorityRole : selectRoleWithCountCheck(condition);
    }

    /**
     * 从池中批量选择角色
     * 
     * @param count 要选择的角色数量
     * @return 选中的角色列表
     */
    public List<SRERole> selectRoles(int count) {
        return selectRoles(count, (r) -> true);
    }

    public List<SRERole> selectRoles(int count, Predicate<SRERole> condition) {
        final int maxTrial = 3;
        int needCount = count;
        List<SRERole> selected = new ArrayList<>();
        while (needCount > 0) {
            SRERole priorityRole = selectPriorityRole(role -> condition.test(role)
                    && selected.stream().noneMatch(other -> RoleAssignmentManager.areOpposing(role, other)), needCount);
            if (priorityRole == null) {
                break;
            }
            selected.add(priorityRole);
            needCount -= getOccupiedSlots(priorityRole);
        }
        int priorityCount = selected.size();
        for (int i = 0; i < needCount; i++) {
            for (int j = 0; j < maxTrial; j++) {
                SRERole role = selectRoleWithCountCheck(candidate -> condition.test(candidate)
                        && selected.subList(0, priorityCount).stream()
                                .noneMatch(other -> RoleAssignmentManager.areOpposing(candidate, other)));
                if (role != null) {
                    int roleOccupiedCount = role.getOccupiedRoleCount();
                    // 额外逻辑：occupiedRoleCount <= 0 表示不占用角色槽位（如迷失杀手）
                    // 选中此角色但 needCount 不变，使其不占用正常杀手名额
                    if (roleOccupiedCount <= 0) {
                        selected.add(role);
                        break;
                    }
                    if (ignoreeRoleOccupiedCount)
                        roleOccupiedCount = 1;
                    if (i + roleOccupiedCount <= needCount) {
                        selected.add(role);
                        needCount = needCount - (roleOccupiedCount - 1);
                        break;
                    } else {
                        if (selected.size() - priorityCount > roleOccupiedCount - 1) {
                            for (int k = 0; k < roleOccupiedCount - 1; k++) {
                                selected.remove(priorityCount);
                            }
                            selected.add(role);
                            break;
                        }
                    }
                }
            }
        }
        return selected;
    }

    public boolean usedPriority(SRERole role) {
        return usedPriorityRoles.contains(role);
    }

    private int getOccupiedSlots(SRERole role) {
        int occupied = Math.max(0, role.getOccupiedRoleCount());
        return ignoreeRoleOccupiedCount && occupied > 0 ? 1 : occupied;
    }

    private SRERole selectPriorityRole(Predicate<SRERole> condition, int remainingSlots) {
        for (SRERole role : priorityRoles) {
            if (usedPriorityRoles.contains(role) || !roleWeights.getKeys().contains(role)
                    || roleCountMap.getOrDefault(role.identifier(), 0) <= 0
                    || getOccupiedSlots(role) > remainingSlots
                    || !condition.test(role)) {
                continue;
            }
            usedPriorityRoles.add(role);
            removeRoleCount(role, 1);
            return role;
        }
        return null;
    }

    /**
     * 检查池中是否还有可用的角色
     */
    public boolean isEmpty() {
        return roleWeights.isEmpty();
    }

    /**
     * 获取池中剩余的角色数量
     */
    public int getRemainingCount() {
        return roleCountMap.values().stream().mapToInt(Integer::intValue).sum();
    }

    /**
     * 获取池的名称
     */
    public String getPoolName() {
        return poolName;
    }

    public Map<ResourceLocation, Integer> getRoleCountMap() {
        return roleCountMap;
    }

    /**
     * 内部方法：根据权重和计数限制选择角色
     */
    private SRERole selectRoleWithCountCheck(Predicate<SRERole> condition) {
        if (isEmpty()) {
            return null;
        }
        var roleWeights2 = roleWeights.filter(condition);
        SRERole selectedRole = roleWeights2.selectRandomKeyBasedOnWeights();
        if (selectedRole == null) {
            return null;
        }

        int remainingCount = roleCountMap.getOrDefault(selectedRole.identifier(), 1);
        if (remainingCount > 0) {
            // 在无限重复模式下，不减少计数
            if (!allowUnlimitedRepeats) {
                removeRoleCount(selectedRole, 1);
            }
            return selectedRole;
        } else {
            removeRoleCount(selectedRole, 1);
            return selectRoleWithCountCheck(condition);
        }
    }

    public void setIgnoreRoleOccupiedCount(boolean b) {
        this.ignoreeRoleOccupiedCount = b;
    }

    public void addRoleCount(SRERole role, int i) {
        if (role == null)
            return;
        long remaining = (long) roleCountMap.getOrDefault(role.identifier(), 1) + i;
        if (remaining <= 0) {
            roleCountMap.put(role.identifier(), 0);
            roleWeights.removeKey(role);
            priorityRoles.remove(role);
        } else if (!allowUnlimitedRepeats) {
            roleCountMap.put(role.identifier(), (int) Math.min(Integer.MAX_VALUE, remaining));
        }
    }

    public void removeRoleCount(SRERole role, int i) {
        addRoleCount(role, -i);
    }
}
