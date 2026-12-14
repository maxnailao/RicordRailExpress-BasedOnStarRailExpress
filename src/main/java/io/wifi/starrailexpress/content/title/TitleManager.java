package io.wifi.starrailexpress.content.title;

import io.wifi.starrailexpress.SRE;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 称号 → 玩家名字的实际应用。
 *
 * <h2>为什么用 scoreboard team</h2>
 * MC 里能在名字旁显示自定义文字的**唯一**原版机制就是队伍 prefix/suffix，
 * 而且本模组的客户端已经在用它渲染名字
 * （{@code SREClientEvents.getDisplayName} → {@code PlayerTeam.formatNameForTeam}），
 * 所以这里只要把玩家放进对应队伍、设好 prefix/suffix，显示就自动生效，
 * 不需要碰客户端渲染代码。
 *
 * <h2>一人一队</h2>
 * 一个玩家**同时只能在一个队伍**里，所以"同时只能装备一个称号"天然成立。
 *
 * <p>队伍是按**称号**建的（不是按玩家），颜色/文本写在队伍上，
 * 所以同称号的玩家共用一个队伍，改一次全体生效。
 */
public final class TitleManager {

    /** 队伍名前缀，避免和别的机制（如 zhuimu_pige）撞名 */
    private static final String TEAM_PREFIX = "sre_title_";

    /** 每个称号对应的队伍名缓存：titleId -> teamName */
    private static final Map<String, String> TEAM_NAMES = new ConcurrentHashMap<>();

    private TitleManager() {
    }

    /** 称号对应的队伍名 */
    public static String teamNameFor(Title title) {
        return teamNameFor(title.id());
    }

    /** 称号 id 对应的队伍名 */
    public static String teamNameFor(String titleId) {
        return TEAM_NAMES.computeIfAbsent(titleId, id -> TEAM_PREFIX + id);
    }

    /**
     * 按 id 找称号定义：**先查内置特殊称号**（{@link SpecialTitles}），再查管理员创建的定义表。
     *
     * <p>特殊称号不在 {@link TitleSavedData} 里（它是代码定义的），所以所有"这个 id 是什么称号"
     * 的地方都必须走这里，否则会把特殊称号当成已删除。
     */
    @Nullable
    public static Title resolve(MinecraftServer server, @Nullable String titleId) {
        if (titleId == null) {
            return null;
        }
        SpecialTitle special = SpecialTitles.get(titleId);
        if (special != null) {
            return special.asTitle();
        }
        return TitleSavedData.get(server).get(titleId);
    }

    /**
     * 取玩家**装备中**的称号定义对象（不经过记分板队伍）。
     */
    @Nullable
    public static Title equippedTitle(@Nullable Player player) {
        if (player == null) {
            return null;
        }
        try {
            String id = TitlePlayerComponent.KEY.get(player).getEquipped();
            if (id == null) {
                return null;
            }
            SpecialTitle special = SpecialTitles.get(id);
            if (special != null) {
                return special.asTitle();
            }
            return player instanceof ServerPlayer serverPlayer
                    ? TitleSavedData.get(serverPlayer.getServer()).get(id)
                    : TitleClientCache.get(id);
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** 玩家当前装备的称号是否为后缀（显示在名字后）。 */
    public static boolean isEquippedSuffix(@Nullable Player player) {
        Title title = equippedTitle(player);
        return title != null && title.suffix();
    }

    /**
     * 取玩家**装备中**的称号组件（不经过记分板队伍）。
     *
     * <p>为什么需要它：MC 里一个玩家同时只能在一个队伍里，而
     * {@link SREMurderGameMode} 开局会把所有人拉进 {@code harpymodloader_game}，
     * 称号队伍就被顶掉了 —— 此时队伍前缀读不到称号，但玩家组件里仍记着装备的 id。
     * {@code PlayerPrefixMixin} 用它兜底，保证**聊天（公屏）**里的名字始终带称号。
     *
     * <p>服务端数据最准；客户端因为 CCA 会把玩家组件同步给跟踪者，
     * 对**其他玩家**通常也能读到（还没同步时返回 {@code null}，安全退化）。
     */
    @Nullable
    public static MutableComponent equippedComponent(Player player) {
        if (player == null) {
            return null;
        }
        try {
            String id = TitlePlayerComponent.KEY.get(player).getEquipped();
            if (id == null) {
                return null;
            }
            SpecialTitle special = SpecialTitles.get(id);
            if (special != null) {
                return special.spacedBadge();
            }
            // 普通称号：服务端查存档定义表，客户端查服务端推下来的定义缓存
            Title title = player instanceof ServerPlayer serverPlayer
                    ? TitleSavedData.get(serverPlayer.getServer()).get(id)
                    : TitleClientCache.get(id);
            return title == null ? null : title.spacedComponent();
        } catch (Throwable ignored) {
            // 组件还没挂上（登录早期 / 未同步）时不要影响名字显示
            return null;
        }
    }

    /**
     * 把玩家的称号同步到记分板。
     *
     * <p>幂等：重复调用不会有副作用。玩家没装备称号时会被移出称号队伍。
     *
     * @param server 服务器（拿 Scoreboard）
     * @param player 目标玩家
     * @param data   称号定义表
     */
    public static void apply(MinecraftServer server, ServerPlayer player, TitleSavedData data) {
        if (server == null || player == null || data == null) {
            return;
        }
        Scoreboard scoreboard = server.getScoreboard();
        String playerName = player.getScoreboardName();
        TitlePlayerComponent comp = TitlePlayerComponent.KEY.get(player);
        String equippedId = comp.getEquipped();
        // 特殊称号是代码里注册的，不在 data 里；先查它，再查管理员创建的定义表。
        SpecialTitle special = SpecialTitles.get(equippedId);
        Title title = special != null ? special.asTitle()
                : (equippedId == null ? null : data.get(equippedId));

        // 称号不存在（被管理员删了）→ 当作没装备
        if (title == null) {
            if (equippedId != null) {
                comp.clearEquipped();
            }
            removeFromTitleTeams(scoreboard, playerName);
            return;
        }

        String teamName = teamNameFor(title);
        PlayerTeam team = scoreboard.getPlayerTeam(teamName);
        if (team == null) {
            team = scoreboard.addPlayerTeam(teamName);
        }
        // 文本 + 颜色写在队伍上
        // prefix 显示在名字前，suffix 显示在名字后；方向由创建称号时决定。
        // 特殊称号：前缀换成图片徽章（位图字体字形），文本只用于列表/回执。
        if (special != null) {
            if (special.suffix()) {
                team.setPlayerPrefix(Component.empty());
                team.setPlayerSuffix(special.spacedBadge());
            } else {
                team.setPlayerPrefix(special.spacedBadge());
                team.setPlayerSuffix(Component.empty());
            }
        } else if (title.suffix()) {
            team.setPlayerPrefix(Component.empty());
            team.setPlayerSuffix(title.spacedComponent());
        } else {
            team.setPlayerPrefix(title.spacedComponent());
            team.setPlayerSuffix(Component.empty());
        }

        // 已在这个队伍里就不用再动
        if (team.getPlayers().contains(playerName)) {
            return;
        }
        // 先离开其它称号队伍（scoreboard 会自动把人从旧队移出，但显式做更清楚）
        removeFromTitleTeams(scoreboard, playerName);
        scoreboard.addPlayerToTeam(playerName, team);
    }

    /** 把玩家移出所有**称号**队伍（不动其它机制的队伍，如 zhuimu_pige） */
    public static void removeFromTitleTeams(Scoreboard scoreboard, String playerName) {
        for (PlayerTeam team : new java.util.ArrayList<>(scoreboard.getPlayerTeams())) {
            if (team.getName().startsWith(TEAM_PREFIX) && team.getPlayers().contains(playerName)) {
                scoreboard.removePlayerFromTeam(playerName, team);
            }
        }
    }

    /**
     * 删除称号定义时清理它的队伍，避免残留空队伍。
     */
    public static void removeTeam(MinecraftServer server, Title title) {
        if (server == null || title == null) {
            return;
        }
        Scoreboard scoreboard = server.getScoreboard();
        String teamName = teamNameFor(title);
        PlayerTeam team = scoreboard.getPlayerTeam(teamName);
        if (team != null) {
            scoreboard.removePlayerTeam(team);
        }
        TEAM_NAMES.remove(title.id());
    }

    /**
     * 登录 / 换世界后重新应用一次。
     *
     * <p>记分板是**存档级**的，理论上跨重启保留；但队伍可能被别的插件/指令清掉，
     * 所以玩家加入时补一次，保证显示和组件状态一致。
     */
    public static void reapplyOnJoin(ServerPlayer player) {
        MinecraftServer server = player.getServer();
        if (server == null) {
            return;
        }
        try {
            apply(server, player, TitleSavedData.get(server));
        } catch (Exception e) {
            SRE.LOGGER.warn("[Title] 应用称号失败: {}", player.getName().getString(), e);
        }
    }

    /**
     * 对所有在线玩家重新应用一次称号。
     *
     * <p>用于对局结算：游戏会把玩家拉进 harpymodloader_game 队伍（一人只能在一个队），
     * 结算删队后玩家会脱离称号队伍，需要显式补回来。
     */
    public static void reapplyAll(MinecraftServer server) {
        if (server == null) {
            return;
        }
        try {
            TitleSavedData data = TitleSavedData.get(server);
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                apply(server, p, data);
            }
        } catch (Exception e) {
            SRE.LOGGER.warn("[Title] 批量重新应用称号失败", e);
        }
    }

    /** 供命令/界面把称号文本渲染成带颜色的组件 */
    @Nullable
    public static Component describe(TitleSavedData data, @Nullable String titleId) {
        if (titleId == null) {
            return null;
        }
        SpecialTitle special = SpecialTitles.get(titleId);
        Title t = special != null ? special.asTitle() : (data == null ? null : data.get(titleId));
        return t == null ? null : t.component();
    }

    /**
     * 取出某玩家**当前显示用**的称号文本（含与名字之间的空格）。
     *
     * <p>直接读该玩家所在的**记分板队伍**的 prefix/suffix —— 这份数据服务端和客户端都有，
     * 所以这个方法两边都能调用（{@code PlayerPrefixMixin} 在客户端也要用它渲染准星名字）。
     *
     * <p>只认 {@code sre_title_} 开头的队伍，避免把别的机制（如 {@code zhuimu_pige}）的
     * 前后缀当成称号。
     *
     * @return 带颜色的称号组件；没有则返回 {@code null}
     */
    @Nullable
    public static MutableComponent displayTitleFor(@Nullable Player player) {
        if (player == null) {
            return null;
        }
        try {
            PlayerTeam team = player.getTeam();
            if (team == null || !team.getName().startsWith(TEAM_PREFIX)) {
                return null;
            }
            String titleId = team.getName().substring(TEAM_PREFIX.length());
            SpecialTitle special = SpecialTitles.get(titleId);
            if (special != null) {
                return special.spacedBadge();
            }
            Title cached = player instanceof ServerPlayer serverPlayer
                    ? TitleSavedData.get(serverPlayer.getServer()).get(titleId)
                    : TitleClientCache.get(titleId);
            if (cached != null) {
                return cached.spacedComponent();
            }
            // 我们只往其中一边写称号，另一边是空组件
            Component prefix = team.getPlayerPrefix();
            Component suffix = team.getPlayerSuffix();
            if (prefix != null && !prefix.getString().isEmpty()) {
                return prefix.copy();
            }
            if (suffix != null && !suffix.getString().isEmpty()) {
                return suffix.copy();
            }
        } catch (Throwable ignored) {
            // 记分板还没同步好时不要影响名字显示
        }
        return null;
    }

    /**
     * 从记分板队伍名（{@code sre_title_<id>}）提取称号 id。
     */
    @Nullable
    public static String titleIdFromTeam(@Nullable PlayerTeam team) {
        if (team == null || !team.getName().startsWith(TEAM_PREFIX)) {
            return null;
        }
        String id = team.getName().substring(TEAM_PREFIX.length());
        return id.isEmpty() ? null : id;
    }

    /**
     * 按客户端缓存解析一个称号 id 对应的带色展示组件（不含前后空格，供列表/标记书显示）。
     */
    @Nullable
    public static MutableComponent clientBadgeOrTitleComponent(@Nullable String titleId) {
        if (titleId == null || titleId.isEmpty()) {
            return null;
        }
        SpecialTitle special = SpecialTitles.get(titleId);
        if (special != null) {
            return special.asTitle().component();
        }
        Title title = TitleClientCache.get(titleId);
        return title == null ? null : title.component();
    }

    /**
     * 按客户端缓存解析一个称号 id 对应的带空格展示组件（供拼在玩家名前后）。
     */
    @Nullable
    public static MutableComponent clientSpacedComponent(@Nullable String titleId) {
        if (titleId == null || titleId.isEmpty()) {
            return null;
        }
        SpecialTitle special = SpecialTitles.get(titleId);
        if (special != null) {
            return special.spacedBadge();
        }
        Title title = TitleClientCache.get(titleId);
        return title == null ? null : title.spacedComponent();
    }

    /**
     * 判断客户端缓存中的某个称号 id 是否为后缀位置。
     */
    public static boolean clientIsSuffix(@Nullable String titleId) {
        if (titleId == null || titleId.isEmpty()) {
            return false;
        }
        SpecialTitle special = SpecialTitles.get(titleId);
        if (special != null) {
            return special.suffix();
        }
        Title title = TitleClientCache.get(titleId);
        return title != null && title.suffix();
    }

    /**
     * 解析某玩家在客户端侧已知的称号 id：优先读实体组件，其次读客户端记忆缓存，最后读记分板队伍名。
     */
    @Nullable
    public static String resolveClientTitleId(@Nullable Player loadedPlayer, @Nullable java.util.UUID uuid,
            @Nullable PlayerTeam team) {
        if (loadedPlayer != null) {
            try {
                String eq = TitlePlayerComponent.KEY.get(loadedPlayer).getEquipped();
                if (eq != null && !eq.isEmpty()) {
                    TitleClientCache.rememberEquipped(loadedPlayer.getUUID(), eq);
                    return eq;
                }
            } catch (Throwable ignored) {
            }
        }
        String fromTeam = titleIdFromTeam(team);
        if (fromTeam != null) {
            TitleClientCache.rememberEquipped(uuid, fromTeam);
            return fromTeam;
        }
        return TitleClientCache.getRememberedEquipped(uuid);
    }

    /**
     * 解析某玩家在客户端侧用于搜索的称号纯文本（同时包含原始文本与带括号文本，方便玩家搜索）。
     */
    public static String resolveClientSearchText(@Nullable Player loadedPlayer, @Nullable java.util.UUID uuid,
            @Nullable PlayerTeam team) {
        String id = resolveClientTitleId(loadedPlayer, uuid, team);
        if (id != null) {
            SpecialTitle special = SpecialTitles.get(id);
            if (special != null) {
                Title asTitle = special.asTitle();
                return asTitle.plain() + " " + asTitle.displayText();
            }
            Title title = TitleClientCache.get(id);
            if (title != null) {
                return title.plain() + " " + title.displayText();
            }
        }
        if (team != null && team.getName().startsWith(TEAM_PREFIX)) {
            StringBuilder sb = new StringBuilder();
            Component prefix = team.getPlayerPrefix();
            if (prefix != null && !prefix.getString().isBlank()) {
                sb.append(prefix.getString().trim());
            }
            Component suffix = team.getPlayerSuffix();
            if (suffix != null && !suffix.getString().isBlank()) {
                if (sb.length() > 0) sb.append(' ');
                sb.append(suffix.getString().trim());
            }
            return sb.toString();
        }
        return "";
    }

    /**
     * 解析某玩家在客户端侧用于显示在名字旁的带色称号组件（不含前后空格，供标记书等卡片渲染）。
     */
    @Nullable
    public static MutableComponent resolveClientCardTitle(@Nullable Player loadedPlayer, @Nullable java.util.UUID uuid,
            @Nullable PlayerTeam team) {
        String id = resolveClientTitleId(loadedPlayer, uuid, team);
        MutableComponent byId = clientBadgeOrTitleComponent(id);
        if (byId != null) {
            return byId;
        }
        if (team != null && team.getName().startsWith(TEAM_PREFIX)) {
            Component prefix = team.getPlayerPrefix();
            if (prefix != null && !prefix.getString().isBlank()) {
                return Component.literal(prefix.getString().trim()).withStyle(prefix.getStyle());
            }
            Component suffix = team.getPlayerSuffix();
            if (suffix != null && !suffix.getString().isBlank()) {
                return Component.literal(suffix.getString().trim()).withStyle(suffix.getStyle());
            }
        }
        return null;
    }

    /**
     * 拼出某玩家完整的「带颜色称号 + 玩家名」（供伪装/变形玩家名牌、Tooltip 等使用）。
     */
    public static MutableComponent formatClientDisplayName(@Nullable Player loadedPlayer, @Nullable java.util.UUID uuid,
            @Nullable PlayerTeam team, String playerName) {
        MutableComponent nameComp = Component.literal(playerName);
        String id = resolveClientTitleId(loadedPlayer, uuid, team);
        MutableComponent spaced = clientSpacedComponent(id);
        if (spaced != null) {
            MutableComponent out = Component.empty();
            if (clientIsSuffix(id)) {
                out.append(nameComp);
                out.append(spaced);
            } else {
                out.append(spaced);
                out.append(nameComp);
            }
            return out;
        }
        return PlayerTeam.formatNameForTeam(team, nameComp);
    }
}
