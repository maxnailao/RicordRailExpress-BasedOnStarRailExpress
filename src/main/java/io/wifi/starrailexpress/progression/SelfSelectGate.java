package io.wifi.starrailexpress.progression;

import io.wifi.starrailexpress.api.EggRole;
import io.wifi.starrailexpress.api.GameMode;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.api.TouhouRole;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.harpymodloader.Harpymodloader;
import org.agmas.harpymodloader.SREDisableManager;
import org.agmas.harpymodloader.modded_murder.RoleAssignmentManager;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.init.InitModRolesMax;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role.touhou.RedHouseRoles;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.List;
import java.util.Set;

/**
 * 自选职业卡（及平民卡指定职业）的「能不能选、当前对局是否符合自然刷新规则」统一裁决入口。
 */
public final class SelfSelectGate {

    /** 不可选的原因；{@link #NONE} 表示可选 */
    public enum Deny {
        /** 可以选 */
        NONE,
        /** 人数不满足该职业（或其绑定职业）的自然刷新门槛 */
        PLAYER_COUNT,
        /** 地图不匹配（特殊地图职业、spawnInfo 地图限制、红美铃跳跃图限制等） */
        WRONG_MAP,
        /** 该职业本身不允许自选（局内转化 / 召唤 / 事件专属 / 其他模式职业等） */
        NOT_SELECTABLE,
        /** 该职业（或其必需的绑定职业）在本局已被禁用 */
        DISABLED,
        /** 当前游戏模式不支持职业卡或禁止该职业 */
        WRONG_MODE,
        /** 所在阵营名额或特殊警长名额已满 */
        FACTION_FULL
    }

    private SelfSelectGate() {
    }

    /** 与 {@link TMMRoles#SELF_SELECT_DENY_PATHS} 共用同一份权威派生/禁选名单。 */
    private static final Set<String> GENERATED_ONLY_PATHS = TMMRoles.SELF_SELECT_DENY_PATHS;

    /** 是否为彩蛋职业 */
    public static boolean isEggRole(SRERole role) {
        return role instanceof EggRole;
    }

    /** 该职业是否属于「只能由别的职业/事件在局内产生」而不能开局自选。 */
    public static boolean isGeneratedOnly(@Nullable SRERole role) {
        if (role == null) {
            return false;
        }
        if (!role.isSelfSelectable()) {
            return true;
        }
        return GENERATED_ONLY_PATHS.contains(role.identifier().getPath());
    }

    /** 职业本身（不考虑本局禁用、地图、人数、模式）是否允许进入自选卡列表。 */
    public static boolean isBaseSelectable(@Nullable SRERole role) {
        if (role == null || isGeneratedOnly(role)) {
            return false;
        }
        return TMMRoles.isSelfSelectableRole(role);
    }

    /** 是否属于谋杀模式杀手池角色 */
    public static boolean isKillerPoolRole(@Nullable SRERole role) {
        return role != null
                && !role.isVigilanteTeam()
                && role.canUseKiller()
                && !role.isNeutrals()
                && !role.isNeutralForKiller()
                && !role.isInnocent()
                && role != TMMRoles.CIVILIAN;
    }

    /** 是否属于谋杀模式警长池角色 */
    public static boolean isVigilantePoolRole(@Nullable SRERole role) {
        return role != null && role.isVigilanteTeam();
    }

    /** 是否属于谋杀模式中立池角色（含预备魔女这类 isInnocent && isNeutrals 的特殊中立） */
    public static boolean isNeutralPoolRole(@Nullable SRERole role) {
        return role != null
                && !role.isVigilanteTeam()
                && (role.isNeutrals() || (!role.canUseKiller() && !role.isInnocent()))
                && role != TMMRoles.CIVILIAN;
    }

    /**
     * 展开后的单个角色实例占用的阵营槽位数：
     * <ul>
     * <li>{@code occupiedRoleCount <= 0}（迷失杀手 / 坠木 / 皮革嘎的）：不占杀手/中立预算，返回 0（仅占普通玩家位）；</li>
     * <li>自我成对职业（初学者 {@code occupiedRoleCount=2}，展开后有 2 个实例）：按实例均摊，每名占 1，合起来占 2；</li>
     * <li>其余职业（如迪奥/布袋鬼/诡客=2、教父=3、普通职业=1）：按 {@code occupiedRoleCount} 计。</li>
     * </ul>
     */
    public static int getExpandedSlotCost(@Nullable SRERole role) {
        if (role == null) {
            return 0;
        }
        int raw = role.getOccupiedRoleCount();
        if (raw <= 0) {
            return 0;
        }
        if (Harpymodloader.isSelfPaired(role)) {
            return Math.max(1, (raw + 1) / 2);
        }
        return raw;
    }

    /** 单个职业自身的自然刷新最低人数门槛（不含绑定同伴传导）。 */
    public static int singleRoleMinPlayers(@Nullable SRERole role) {
        if (role == null) {
            return 0;
        }
        int min = Math.max(0, role.spawnInfo.minEnabledPlayer);
        try {
            NoellesRolesConfig cfg = NoellesRolesConfig.instance();
            if (cfg != null) {
                if (role instanceof EggRole) {
                    min = Math.max(min, cfg.minPlayerForEggRoles);
                }
                if (role instanceof TouhouRole) {
                    min = Math.max(min, cfg.minPlayerForTouhouRoles);
                }
                if (role.isSpecialVigilante()) {
                    min = Math.max(min, cfg.minPlayerForSpecialPolice1);
                }
                if (role == ModRoles.ZHIZHANG || role == ModRoles.GUARDIAN) {
                    min = Math.max(min, cfg.minPlayerForZhizhang);
                }
            }
        } catch (Throwable ignored) {
        }
        if (role == ModRoles.ZHUIMU || role == ModRoles.PIGE) {
            min = Math.max(min, 8);
        }
        if (Harpymodloader.isSelfPaired(role)) {
            min = Math.max(min, 2);
        }
        return min;
    }

    /** 单个职业自身的人数上限；{@code <0} 表示无上限 */
    public static int singleRoleMaxPlayers(@Nullable SRERole role) {
        return role == null ? -1 : role.spawnInfo.maxEnabledPlayer;
    }

    /** 该职业（含开局必需的双向绑定同伴）的人数门槛；{@code <=0} 表示无门槛 */
    public static int minPlayers(@Nullable SRERole role) {
        return minPlayers(role, true);
    }

    public static int minPlayers(@Nullable SRERole role, boolean expandCompanions) {
        if (role == null) {
            return 0;
        }
        int min = singleRoleMinPlayers(role);
        if (expandCompanions && RoleAssignmentManager.hasCompanionRole(role)) {
            List<SRERole> group = RoleAssignmentManager.getCompatibleCompanionGroup(role, List.of());
            if (!group.isEmpty()) {
                int headCount = 0;
                for (SRERole member : group) {
                    min = Math.max(min, singleRoleMinPlayers(member));
                    headCount += Harpymodloader.isSelfPaired(member) ? 2 : 1;
                }
                min = Math.max(min, headCount);
            }
        }
        return min;
    }

    /** 该职业（含开局必需的双向绑定同伴）的人数上限；{@code <0} 表示无上限 */
    public static int maxPlayers(@Nullable SRERole role) {
        return maxPlayers(role, true);
    }

    public static int maxPlayers(@Nullable SRERole role, boolean expandCompanions) {
        if (role == null) {
            return -1;
        }
        int max = singleRoleMaxPlayers(role);
        if (expandCompanions && RoleAssignmentManager.hasCompanionRole(role)) {
            List<SRERole> group = RoleAssignmentManager.getCompatibleCompanionGroup(role, List.of());
            for (SRERole member : group) {
                int m = singleRoleMaxPlayers(member);
                if (m >= 0) {
                    max = (max < 0) ? m : Math.min(max, m);
                }
            }
        }
        return max;
    }

    /**
     * 该职业的地图名称门禁是否满足（地图未知时放行，交给开局复查）。
     */
    public static boolean mapMatches(@Nullable SRERole role, @Nullable String mapName) {
        if (role == null) {
            return true;
        }
        if (mapName == null || mapName.isBlank() || "unknown".equalsIgnoreCase(mapName)) {
            return true;
        }
        try {
            NoellesRolesConfig cfg = NoellesRolesConfig.instance();
            if (role.isSpecialMapRole() && !InitModRolesMax.isSpecialMapRoleEnabled(role, mapName, cfg)) {
                return false;
            }
            if (role.spawnInfo.map != null && !role.spawnInfo.map.isEmpty()
                    && !NoellesRolesConfig.matchesMapList(role.spawnInfo.map, mapName)) {
                return false;
            }
            return true;
        } catch (Throwable t) {
            return true;
        }
    }

    private static boolean checkSingleMapForRound(@Nullable ServerLevel level, SRERole role, @Nullable String mapName) {
        boolean hasMapNameLimit = role.isSpecialMapRole()
                || (role.spawnInfo.map != null && !role.spawnInfo.map.isEmpty());
        boolean mapUnknown = mapName == null || mapName.isBlank() || "unknown".equalsIgnoreCase(mapName);
        if (hasMapNameLimit && mapUnknown) {
            return false;
        }
        if (!mapMatches(role, mapName)) {
            return false;
        }
        // 红美铃仅在允许跳跃的地图自然刷新（对齐 InitModRolesMax）
        if (role == RedHouseRoles.HOAN_MEIRIN && level != null) {
            try {
                AreasWorldComponent areas = AreasWorldComponent.KEY.get(level);
                if (areas == null || !areas.areasSettings.canJump) {
                    return false;
                }
            } catch (Throwable ignored) {
            }
        }
        return true;
    }

    /**
     * 选卡阶段（大厅）的可选性判定：不判地图与尚未投票确定的游戏模式，但严格检查职业可选性、禁用列表、绑定同伴与人数门槛。
     */
    public static Deny check(@Nullable SRERole role, List<ServerPlayer> players) {
        if (!isBaseSelectable(role)) {
            return Deny.NOT_SELECTABLE;
        }
        if (SREDisableManager.isRoleDisabled(role)) {
            return Deny.DISABLED;
        }
        if (RoleAssignmentManager.hasCompanionRole(role)) {
            List<SRERole> group = RoleAssignmentManager.getCompatibleCompanionGroup(role, List.of());
            if (group.isEmpty()) {
                return Deny.NOT_SELECTABLE;
            }
            for (SRERole member : group) {
                if (!isBaseSelectable(member)) {
                    return Deny.NOT_SELECTABLE;
                }
                if (SREDisableManager.isRoleDisabled(member)) {
                    return Deny.DISABLED;
                }
            }
        }
        int count = players == null ? 0 : players.size();
        int min = minPlayers(role, true);
        if (min > 0 && count < min) {
            return Deny.PLAYER_COUNT;
        }
        int max = maxPlayers(role, true);
        if (max >= 0 && count > max) {
            return Deny.PLAYER_COUNT;
        }
        return Deny.NONE;
    }

    /** 开局前的单角色复查（无 ServerLevel/GameMode 上下文时回退）。 */
    public static Deny checkForRound(@Nullable SRERole role, List<ServerPlayer> players,
            @Nullable String mapName) {
        return checkForRound(null, null, role, players, mapName, List.of());
    }

    /**
     * 开局前的权威复查：结合实际世界（跳跃属性）、实际游戏模式、实际地图、最新禁用表与参战人数，
     * 同时校验该角色及其开局必需的双向绑定同伴。
     */
    public static Deny checkForRound(@Nullable ServerLevel level, @Nullable GameMode mode,
            @Nullable SRERole role, List<ServerPlayer> players,
            @Nullable String mapName, @Nullable Collection<SRERole> preferredContext) {
        if (!isBaseSelectable(role)) {
            return Deny.NOT_SELECTABLE;
        }
        if (mode != null && (!mode.supportsRoleCards() || !mode.isSelfSelectRoleAllowed(role))) {
            return Deny.WRONG_MODE;
        }
        if (SREDisableManager.isRoleDisabled(role)) {
            return Deny.DISABLED;
        }
        boolean expandCompanions = mode == null || mode.shouldExpandSelfSelectCompanions();
        List<SRERole> group = List.of(role);
        if (expandCompanions && RoleAssignmentManager.hasCompanionRole(role)) {
            Collection<SRERole> preferred = (preferredContext == null || preferredContext.isEmpty())
                    ? List.of(role)
                    : preferredContext;
            group = RoleAssignmentManager.getCompatibleCompanionGroup(role, List.of(role), preferred);
            if (group.isEmpty()) {
                return Deny.NOT_SELECTABLE;
            }
        }
        return checkGroupMembersForRound(level, mode, group, players, mapName);
    }

    /** 对已展开的完整必需角色列表逐一执行模式、禁用、人数与地图校验。 */
    public static Deny checkGroupMembersForRound(@Nullable ServerLevel level, @Nullable GameMode mode,
            Collection<SRERole> members, List<ServerPlayer> players, @Nullable String mapName) {
        if (members == null || members.isEmpty()) {
            return Deny.NOT_SELECTABLE;
        }
        int count = players == null ? 0 : players.size();
        if (count < members.size()) {
            return Deny.PLAYER_COUNT;
        }
        for (SRERole member : members) {
            if (!isBaseSelectable(member)) {
                return Deny.NOT_SELECTABLE;
            }
            if (mode != null && (!mode.supportsRoleCards() || !mode.isSelfSelectRoleAllowed(member))) {
                return Deny.WRONG_MODE;
            }
            if (SREDisableManager.isRoleDisabled(member)) {
                return Deny.DISABLED;
            }
            int min = singleRoleMinPlayers(member);
            if (min > 0 && count < min) {
                return Deny.PLAYER_COUNT;
            }
            int max = singleRoleMaxPlayers(member);
            if (max >= 0 && count > max) {
                return Deny.PLAYER_COUNT;
            }
            if (!checkSingleMapForRound(level, member, mapName)) {
                return Deny.WRONG_MAP;
            }
        }
        return Deny.NONE;
    }

    /** 便捷判断：该职业此刻是否可选 */
    public static boolean isSelectable(@Nullable SRERole role, List<ServerPlayer> players) {
        return check(role, players) == Deny.NONE;
    }

    /** 人数门槛提示文案用的参数（{@code -1} 表示无上限） */
    public static String describeRequirement(SRERole role) {
        int min = minPlayers(role);
        int max = maxPlayers(role);
        if (min > 0 && max >= 0) {
            return min + "-" + max + " 人";
        }
        if (min > 0) {
            return min + " 人及以上";
        }
        if (max >= 0) {
            return max + " 人及以下";
        }
        return "任意人数";
    }

    /** 绑定职业：选了该职业时要一起生成的关联职业。 */
    public static List<SRERole> companionsOf(@Nullable SRERole role) {
        if (role == null) {
            return List.of();
        }
        var list = Harpymodloader.getOccupationRoles(role);
        return list == null ? List.of() : list;
    }
}
