package io.wifi.starrailexpress.progression;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.backpack.BackpackManager;
import io.wifi.starrailexpress.backpack.DailyCardUsage;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.progression.ProgressionState.FactionCardType;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import org.agmas.harpymodloader.Harpymodloader;
import org.agmas.harpymodloader.commands.RoleCountManager;
import org.agmas.harpymodloader.modded_murder.ForceTeamInfo;
import org.agmas.harpymodloader.modded_murder.ForceTeamInfo.ForceTeamType;
import org.agmas.harpymodloader.modded_murder.PlayerRoleWeightManager;
import org.agmas.noellesroles.commands.BroadcastCommand;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Paid reservations are settled once, against the final roles of their own round. */
public final class PendingRoleCards {
    private record Claim<T>(T target, String usageDay, ServerLevel round) {
        Claim<T> forRound(ServerLevel level) {
            return new Claim<>(target, usageDay, level);
        }
    }

    /** 使用 LinkedHashMap 严格保留玩家先来后到的选卡顺序。 */
    private static final Map<UUID, Claim<SRERole>> SELF_SELECT = new LinkedHashMap<>();
    private static final Map<UUID, Claim<FactionCardType>> FACTION = new LinkedHashMap<>();
    /** 平民卡指定的平民职业（与 {@link #FACTION} 里同一条 CIVILIAN 占位配套）。 */
    private static final Map<UUID, Claim<SRERole>> CIVILIAN_CHOICE = new LinkedHashMap<>();

    private PendingRoleCards() {
    }

    public static void record(ServerPlayer player, SRERole role) {
        Claim<SRERole> previous = SELF_SELECT.remove(player.getUUID());
        SELF_SELECT.put(player.getUUID(), new Claim<>(role,
                previous == null ? DailyCardUsage.today() : previous.usageDay(),
                previous == null ? null : previous.round()));
    }

    /** 按先来后到顺序返回当前所有待生效自选卡的玩家 UUID 快照。 */
    public static List<UUID> claimOrder() {
        return new ArrayList<>(SELF_SELECT.keySet());
    }

    /** 是否有任意玩家通过平民卡预选了指定职业。 */
    public static boolean hasPendingCivilianChoice(@Nullable SRERole role) {
        if (role == null) {
            return false;
        }
        for (Claim<SRERole> claim : CIVILIAN_CHOICE.values()) {
            if (claim != null && claim.target() == role) {
                return true;
            }
        }
        return false;
    }

    public static boolean isPending(UUID uuid, SRERole role) {
        Claim<SRERole> claim = SELF_SELECT.get(uuid);
        return claim != null && claim.target() == role;
    }

    /** 是否存在尚未绑定到正在进行对局（可自由改选/取消）的自选卡占位。 */
    public static boolean isUnboundPending(UUID uuid, @Nullable SRERole role) {
        Claim<SRERole> claim = SELF_SELECT.get(uuid);
        return claim != null && claim.round() == null && claim.target() == role;
    }

    /** 当前玩家的自选卡是否已锁定到正在进行的这一局（例如轮选阶段尚未最终结算），此时不可改选或取消。 */
    public static boolean hasLockedRoundSelfSelect(ServerPlayer player) {
        if (player == null) {
            return false;
        }
        Claim<SRERole> claim = SELF_SELECT.get(player.getUUID());
        if (claim == null || claim.round() == null) {
            return false;
        }
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(player.serverLevel());
        return game != null && game.getGameStatus() != SREGameWorldComponent.GameStatus.INACTIVE;
    }

    public static SRERole selfSelectedRole(UUID uuid) {
        Claim<SRERole> claim = SELF_SELECT.get(uuid);
        return claim == null ? null : claim.target();
    }

    @Nullable
    public static SRERole unboundSelfSelectedRole(UUID uuid) {
        Claim<SRERole> claim = SELF_SELECT.get(uuid);
        return (claim != null && claim.round() == null) ? claim.target() : null;
    }

    public static void recordFaction(ServerPlayer player, FactionCardType type) {
        FACTION.put(player.getUUID(), new Claim<>(type, DailyCardUsage.today(), null));
        if (type != FactionCardType.CIVILIAN) {
            CIVILIAN_CHOICE.remove(player.getUUID());
        }
    }

    public static boolean hasFaction(UUID uuid) {
        return FACTION.containsKey(uuid);
    }

    /** 换卡时为尚有可能退回的职业卡保留一格。 */
    public static boolean hasRefundableCard(UUID uuid, FactionCardType type) {
        if (type == FactionCardType.NONE) return SELF_SELECT.containsKey(uuid);
        Claim<FactionCardType> claim = FACTION.get(uuid);
        return claim != null && claim.target() == type;
    }

    // ========================================================================
    // 平民卡：指定平民职业
    // ========================================================================

    /** 记下平民卡想当的具体平民职业；开局时同职业多人随机抽取。 */
    public static void recordCivilianChoice(ServerPlayer player, SRERole role) {
        if (role == null) {
            return;
        }
        CIVILIAN_CHOICE.put(player.getUUID(), new Claim<>(role, DailyCardUsage.today(), null));
    }

    @Nullable
    public static SRERole civilianChoice(UUID uuid) {
        Claim<SRERole> claim = CIVILIAN_CHOICE.get(uuid);
        return claim == null ? null : claim.target();
    }

    public static void clearCivilianChoice(UUID uuid) {
        CIVILIAN_CHOICE.remove(uuid);
    }

    /** 开局时把平民卡的选择绑定到本局。 */
    private static void bindCivilianChoices(ServerLevel level) {
        bindRound(CIVILIAN_CHOICE, level);
    }

    public static void beginRound(ServerLevel level, List<ServerPlayer> participants) {
        SREGameWorldComponent gameComp = SREGameWorldComponent.KEY.get(level);
        io.wifi.starrailexpress.api.GameMode mode = gameComp == null ? null : gameComp.getGameMode();
        boolean supportsRoleCards = mode == null || mode.supportsRoleCards();

        // A claim bought during an active game belongs to the next round, not its end event.
        bindRound(SELF_SELECT, level);
        bindRound(FACTION, level);
        bindCivilianChoices(level);

        if (!supportsRoleCards) {
            Component modeName = mode.getName();
            Component factionReason = Component.translatable("message.sre.pass.faction.wrong_mode", modeName);
            for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
                Claim<SRERole> self = SELF_SELECT.get(player.getUUID());
                if (self != null && self.round() == level) {
                    Component selfReason = Component.translatable("message.sre.pass.selfselect_wrong_mode",
                            Harpymodloader.getRoleName(self.target()), modeName);
                    SelfSelectClaimService.refundAndNotify(player, self.target(), selfReason);
                }
                Claim<FactionCardType> faction = FACTION.get(player.getUUID());
                if (faction != null && faction.round() == level) {
                    refundFaction(player, factionReason);
                } else {
                    clearStaleCivilianChoice(player.getUUID(), level);
                }
            }
            SELF_SELECT.entrySet().removeIf(e -> e.getValue().round() == level);
            FACTION.entrySet().removeIf(e -> e.getValue().round() == level);
            CIVILIAN_CHOICE.entrySet().removeIf(e -> e.getValue().round() == level);
            // 非支持模式彻底清理强制占位状态，防止跨局残留或误判消耗
            Harpymodloader.FORCED_MODDED_ROLE.clear();
            Harpymodloader.FORCED_MODDED_ROLE_FLIP.clear();
            PlayerRoleWeightManager.ForcePlayerTeam.entrySet()
                    .removeIf(e -> e.getValue() != null && e.getValue().type() == ForceTeamType.CARD);
            restoreNextRoundClaims(level.getServer());
            return;
        }

        // 局数冷却：先消耗上一局留下的 1 局，再处理本局占位
        BackpackManager.tickCooldownRounds(participants);

        // 杀手卡名额：本局杀手人数 - 2，超出者随机淘汰并退卡（不按先来后到）
        applyKillerCardLimit(level, participants);
        for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
            boolean participating = participants.stream().anyMatch(p -> p.getUUID().equals(player.getUUID()));
            if (!participating) {
                refundRound(player, level);
                continue;
            }
            Claim<SRERole> self = SELF_SELECT.get(player.getUUID());
            if (self != null && self.round() == level
                    && Harpymodloader.FORCED_MODDED_ROLE_FLIP.get(player.getUUID()) != self.target()) {
                Harpymodloader.addToForcedRoles(self.target(), player);
            }
            Claim<FactionCardType> faction = FACTION.get(player.getUUID());
            if (faction != null && faction.round() == level) {
                if (mode != null && !mode.isFactionCardAllowed(faction.target())) {
                    refundFaction(player, Component.translatable("message.sre.pass.faction.wrong_mode", mode.getName()));
                    continue;
                }
                // 平民卡已经指定了具体职业：交给 SelfSelectValidator 精确落位，
                // 不再写「强制平民阵营」（否则可能被随机成另一个平民职业）
                boolean hasCivilianChoice = faction.target() == FactionCardType.CIVILIAN
                        && CIVILIAN_CHOICE.containsKey(player.getUUID());
                if (!hasCivilianChoice) {
                    PlayerRoleWeightManager.ForcePlayerTeam.put(player.getUUID(),
                            new ForceTeamInfo(faction.target().getTypeId(), ForceTeamType.CARD));
                }
            }
        }
    }

    /**
     * 杀手卡名额上限：{@code max(0, 本局杀手人数 - 2)}。
     *
     * <p>超出上限时**随机**保留上限人数，其余退卡（不是先来后到）。
     * 被淘汰的玩家不会写强制阵营，也不会产生局数冷却。
     */
    private static void applyKillerCardLimit(ServerLevel level, List<ServerPlayer> participants) {
        if (participants == null || participants.isEmpty()) {
            return;
        }
        List<ServerPlayer> holders = new ArrayList<>();
        for (ServerPlayer player : participants) {
            Claim<FactionCardType> claim = FACTION.get(player.getUUID());
            if (claim != null && claim.round() == level && claim.target() == FactionCardType.KILLER) {
                holders.add(player);
            }
        }
        if (holders.isEmpty()) {
            return;
        }
        int killerCount = RoleCountManager.getKillerCount(participants.size());
        int limit = Math.max(0, killerCount - 2);
        if (holders.size() <= limit) {
            return;
        }
        shuffle(holders, level.random);
        Component reason = Component.translatable("message.sre.pass.faction.killer_cap_refund");
        for (int i = limit; i < holders.size(); i++) {
            ServerPlayer loser = holders.get(i);
            refundFaction(loser, reason);
            org.agmas.noellesroles.Noellesroles.LOGGER.info(
                    "[FactionCard] 杀手卡名额 {} 人，{} 未中签，已退卡",
                    limit, loser.getGameProfile().getName());
        }
    }

    private static <T> void shuffle(List<T> list, RandomSource random) {
        for (int i = list.size() - 1; i > 0; i--) {
            Collections.swap(list, i, random.nextInt(i + 1));
        }
    }

    private static <T> void bindRound(Map<UUID, Claim<T>> claims, ServerLevel level) {
        claims.replaceAll((uuid, claim) -> claim.round() == null ? claim.forRound(level) : claim);
    }

    public static void verifyPending(ServerLevel level) {
        var roles = SREGameWorldComponent.KEY.get(level);
        for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
            UUID uuid = player.getUUID();
            SRERole actual = roles.getRole(uuid);
            Claim<SRERole> self = SELF_SELECT.get(uuid);
            if (self != null && self.round() == level) {
                if (actual == self.target()) {
                    SELF_SELECT.remove(uuid);
                } else {
                    SelfSelectClaimService.refundAndNotify(player, self.target(), null);
                }
            }
            Claim<FactionCardType> faction = FACTION.get(uuid);
            if (faction != null && faction.round() == level) {
                boolean matched = wasApplied(actual, faction.target(), uuid);
                if (matched) {
                    FACTION.remove(uuid);
                    CIVILIAN_CHOICE.remove(uuid);
                    applyRoundCooldown(player, faction.target());
                } else {
                    refundFaction(player);
                }
            } else {
                clearStaleCivilianChoice(uuid, level);
            }
        }
    }

    /** 平民卡指定了职业时必须精确命中；没指定时只要阵营对就算生效。 */
    private static boolean wasApplied(@Nullable SRERole actual, FactionCardType type, UUID uuid) {
        if (actual == null) {
            return false;
        }
        Claim<SRERole> choice = CIVILIAN_CHOICE.get(uuid);
        if (type == FactionCardType.CIVILIAN && choice != null && choice.target() != null) {
            return actual == choice.target();
        }
        return matchesFaction(actual, type);
    }

    /** 卡片生效后才写入局数冷却（没生效退卡不冷却）。 */
    private static void applyRoundCooldown(ServerPlayer player, FactionCardType type) {
        int rounds = switch (type) {
            case KILLER -> BackpackManager.KILLER_CARD_COOLDOWN_ROUNDS;
            case CIVILIAN -> BackpackManager.CIVILIAN_CARD_COOLDOWN_ROUNDS;
            default -> 0;
        };
        if (rounds > 0) {
            BackpackManager.setCooldownRounds(player, type, rounds);
        }
    }

    public static boolean matchesFaction(SRERole role, FactionCardType type) {
        return type != FactionCardType.NONE && role != null
                && PlayerRoleWeightManager.getRoleType(role) == type.getTypeId();
    }

    public static boolean refundSelfSelect(ServerPlayer player, SRERole role) {
        Claim<SRERole> claim = SELF_SELECT.get(player.getUUID());
        if (claim == null || claim.target() != role) {
            return false;
        }
        SELF_SELECT.remove(player.getUUID());
        BackpackManager.refundSelfSelectCard(player, claim.usageDay());
        return true;
    }

    public static boolean refundFaction(ServerPlayer player) {
        return refundFaction(player, null);
    }

    /**
     * 主动取消某张尚未结算的职业卡（撤销占位 + 退卡）。
     *
     * <p>已经绑定到**正在进行的这一局**的占位不允许取消：此时职业分配可能已经用它落位，
     * 取消会变成「卡退了、职业还在」。局内为下一局预买（round 仍为 null）的卡可以取消。
     *
     * @return 确实取消了才返回 true
     */
    public static boolean cancelFaction(ServerPlayer player, FactionCardType type) {
        Claim<FactionCardType> claim = FACTION.get(player.getUUID());
        if (claim == null || claim.target() != type) {
            return false;
        }
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(player.serverLevel());
        if (game != null && game.getGameStatus() != SREGameWorldComponent.GameStatus.INACTIVE
                && claim.round() != null) {
            return false;
        }
        return refundFaction(player, Component.translatable("message.sre.pass.canceled",
                Component.translatable(type.displayName)));
    }

    /**
     * 主动取消尚未进入开局结算的自选职业卡（释放占位 + 退还自选卡 + 返还今日已用次数）。
     */
    public static boolean cancelSelfSelect(ServerPlayer player) {
        if (player == null || hasLockedRoundSelfSelect(player)) {
            return false;
        }
        Claim<SRERole> claim = SELF_SELECT.get(player.getUUID());
        if (claim == null) {
            return false;
        }
        SRERole role = claim.target();
        Component targetLabel = role == null
                ? Component.translatable("sre.pass.card.selfselect")
                : Component.literal("自选职业卡（").append(Harpymodloader.getRoleName(role)).append("）");
        return SelfSelectClaimService.refundAndNotify(player, role,
                Component.translatable("message.sre.pass.canceled", targetLabel));
    }

    /**
     * 退还阵营卡（含平民卡指定的职业），并提示原因。
     *
     * @param reason 自定义原因；{@code null} 用默认的「这局没玩到强制阵营」文案
     */
    public static boolean refundFaction(ServerPlayer player, @Nullable Component reason) {
        UUID uuid = player.getUUID();
        CIVILIAN_CHOICE.remove(uuid);
        Claim<FactionCardType> claim = FACTION.remove(uuid);
        if (claim == null) {
            return false;
        }
        ForceTeamInfo forced = PlayerRoleWeightManager.ForcePlayerTeam.get(uuid);
        if (forced != null && forced.type() == ForceTeamType.CARD
                && forced.roleType() == claim.target().getTypeId()) {
            PlayerRoleWeightManager.ForcePlayerTeam.remove(uuid);
        }
        BackpackManager.refundFactionCard(player, claim.target(), claim.usageDay());
        Component message = reason != null ? reason
                : Component.translatable("message.sre.pass.faction.assign_failed");
        BroadcastCommand.BroadcastMessage(player,
                message.copy().withStyle(net.minecraft.ChatFormatting.RED));
        return true;
    }

    private static void refundRound(ServerPlayer player, ServerLevel level) {
        Claim<SRERole> self = SELF_SELECT.get(player.getUUID());
        if (self != null && self.round() == level) {
            SelfSelectClaimService.refundAndNotify(player, self.target(), null);
        }
        Claim<FactionCardType> faction = FACTION.get(player.getUUID());
        if (faction != null && faction.round() == level) {
            refundFaction(player);
        } else {
            clearStaleCivilianChoice(player.getUUID(), level);
        }
    }

    /** 清掉属于本局、但没有对应阵营卡占位的平民选择（异常兜底，避免跨局残留）。 */
    private static void clearStaleCivilianChoice(UUID uuid, ServerLevel level) {
        Claim<SRERole> choice = CIVILIAN_CHOICE.get(uuid);
        if (choice != null && choice.round() == level) {
            CIVILIAN_CHOICE.remove(uuid);
        }
    }

    public static void cancelRound(ServerLevel level) {
        for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
            refundRound(player, level);
        }
    }

    /** 在本局角色分配完毕并清空强制表后，把局内为「下一局」新购买（round == null）的自选占位重新写回，防止被他人重复抢占。 */
    public static void restoreNextRoundClaims(@Nullable net.minecraft.server.MinecraftServer server) {
        if (server == null) {
            return;
        }
        for (Map.Entry<UUID, Claim<SRERole>> entry : SELF_SELECT.entrySet()) {
            Claim<SRERole> claim = entry.getValue();
            if (claim != null && claim.round() == null && claim.target() != null) {
                ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
                if (player != null) {
                    Harpymodloader.addToForcedRoles(claim.target(), player);
                }
            }
        }
    }

    /** Runs before backpack disconnect/shutdown persistence so refunds survive reconnecting. */
    public static void refundAll(ServerPlayer player) {
        Claim<SRERole> self = SELF_SELECT.get(player.getUUID());
        if (self != null) {
            SelfSelectClaimService.refundAndNotify(player, self.target(), null);
        }
        refundFaction(player);
        CIVILIAN_CHOICE.remove(player.getUUID());
    }
}
