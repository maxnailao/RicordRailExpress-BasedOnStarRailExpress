package io.wifi.starrailexpress.backpack;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.network.CardTradePayload.Result;
import io.wifi.starrailexpress.network.PlayerDataPartSyncPayload;
import io.wifi.starrailexpress.progression.LevelRewardService;
import io.wifi.starrailexpress.progression.PendingRoleCards;
import io.wifi.starrailexpress.progression.ProgressionDataManager;
import io.wifi.starrailexpress.progression.ProgressionState;
import io.wifi.starrailexpress.progression.ProgressionState.FactionCardType;
import net.exmo.sre.sync.MysqlPlayerDataStore;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.harpymodloader.Harpymodloader;
import org.agmas.harpymodloader.modded_murder.ForceTeamInfo;
import org.agmas.harpymodloader.modded_murder.ForceTeamInfo.ForceTeamType;
import org.agmas.harpymodloader.modded_murder.PlayerRoleWeightManager;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 场外背包数据管理器（MySQL 分区 {@code data_key="backpack"}）。
 * 结构镜像 {@link ProgressionDataManager}：内存缓存 + 入服异步加载 + 脏标记周期 flush + 断线/关服阻塞 flush。
 * 是阵营卡牌迁移后的唯一来源；{@code ProgressionDataManager.addFactionCard/activateFactionCard} 委托至此。
 */
public final class BackpackManager {
    public static final String PART = "backpack";
    /** 每种职业卡（含自选卡）的默认持有上限（动态生效值见 {@link #getMaxCardsPerType()}）。 */
    public static final int MAX_CARDS_PER_TYPE = BackpackState.MAX_CARDS_PER_TYPE;

    /** 当前生效的每种职业卡（含自选卡）拥有数量上限；{@code <= 0} 表示不限。 */
    public static int getMaxCardsPerType() {
        return BackpackState.getMaxCardsPerType();
    }
    /** 杀手卡允许使用的最低参战人数。 */
    public static final int KILLER_CARD_MIN_PLAYERS = 18;
    /** 杀手卡生效后的局数冷却。 */
    public static final int KILLER_CARD_COOLDOWN_ROUNDS = 2;
    /** 平民卡生效后的局数冷却。 */
    public static final int CIVILIAN_CARD_COOLDOWN_ROUNDS = 1;
    private static final Gson GSON = new GsonBuilder().create();
    private static final long FLUSH_INTERVAL_MS = 5_000L;
    private static final long FLUSH_TIMEOUT_MS = 4_000L;
    private static final Map<UUID, Entry> ENTRIES = new ConcurrentHashMap<>();

    private BackpackManager() {
    }

    public static void registerEvents() {
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> onJoin(handler.getPlayer()));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> onDisconnect(handler.getPlayer()));
        ServerTickEvents.END_SERVER_TICK.register(BackpackManager::tick);
        ServerLifecycleEvents.SERVER_STOPPING.register(BackpackManager::flushAllBlocking);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> ENTRIES.clear());
    }

    // ====================== 公开服务端 API ======================

    public static Map<FactionCardType, Integer> getCards(ServerPlayer player) {
        return new HashMap<>(getEntry(player.getUUID()).state.cards);
    }

    public static int getCardCount(ServerPlayer player, FactionCardType type) {
        return getEntry(player.getUUID()).state.cards.getOrDefault(type, 0);
    }

    /**
     * 增加职业卡数量（{@code count} 可为负数表示扣减）。
     *
     * <p>正数增加时受 {@link #MAX_CARDS_PER_TYPE} 限制：已经到达上限就不再加，
     * 返回 {@code false} 让调用方（黑市购买/抽奖）决定怎么处理。
     */
    public static boolean addCard(ServerPlayer player, FactionCardType type, int count) {
        if (type == FactionCardType.NONE || count == 0) {
            return false;
        }
        Entry entry = getEntry(player.getUUID());
        int current = entry.state.cards.getOrDefault(type, 0);
        int cap = getMaxCardsPerType();
        if (count > 0) {
            if (cap > 0 && current >= cap) {
                return false;
            }
            int next = cap > 0 ? Math.min(cap, current + count) : (current + count);
            entry.state.cards.put(type, next);
        } else {
            entry.state.cards.put(type, Math.max(0, current + count));
        }
        markDirty(player, entry);
        return true;
    }

    /** 该种职业卡是否还能继续增加（未达存储上限）。 */
    public static boolean canAddCard(ServerPlayer player, FactionCardType type) {
        if (type == FactionCardType.NONE) {
            return false;
        }
        int cap = getMaxCardsPerType();
        return cap <= 0 || getEntry(player.getUUID()).state.cards.getOrDefault(type, 0) < cap;
    }

    /** 扣除职业卡（黑市上架用），数量不足返回 false。 */
    public static boolean removeCard(ServerPlayer player, FactionCardType type, int count) {
        if (type == FactionCardType.NONE || count <= 0) {
            return false;
        }
        Entry entry = getEntry(player.getUUID());
        int current = entry.state.cards.getOrDefault(type, 0);
        if (current < count) {
            return false;
        }
        entry.state.cards.put(type, current - count);
        markDirty(player, entry);
        return true;
    }

    /** 只检查当前玩家，不以申请结果暴露对方库存。 */
    static Result checkTrade(ServerPlayer player, TradeCard give, TradeCard take) {
        Entry entry = ENTRIES.get(player.getUUID());
        if (entry == null || !entry.online || !entry.loaded || entry.loadInFlight) return Result.BUSY;
        if (give == take) return Result.INVALID;
        if (give.count(entry.state) < 1) return Result.STOCK;
        int cap = getMaxCardsPerType();
        int limit = cap > 0 ? cap : Integer.MAX_VALUE;
        if (PendingRoleCards.hasRefundableCard(player.getUUID(), take.faction)) limit--;
        return take.count(entry.state) >= limit ? Result.FULL : Result.NONE;
    }

    /** 仅在服务器主线程成交。先完成双边校验，再一起更新库存，最后同步；不触发用卡和冷却。 */
    static Result exchange(ServerPlayer sender, ServerPlayer receiver, TradeCard give, TradeCard take) {
        if (sender.getUUID().equals(receiver.getUUID())) return Result.INVALID;
        Result check = checkTrade(sender, give, take);
        if (check != Result.NONE) return check;
        check = checkTrade(receiver, take, give);
        if (check != Result.NONE) return check;
        Entry a = ENTRIES.get(sender.getUUID());
        Entry b = ENTRIES.get(receiver.getUUID());
        give.change(a.state, -1);
        give.change(b.state, 1);
        take.change(b.state, -1);
        take.change(a.state, 1);
        markDirty(sender, a);
        markDirty(receiver, b);
        return Result.DONE;
    }

    // ====================== 自选职业卡 ======================

    public static int getSelfSelectCount(ServerPlayer player) {
        return getEntry(player.getUUID()).state.selfSelectCards;
    }

    public static void addSelfSelectCard(ServerPlayer player, int count) {
        if (count == 0) {
            return;
        }
        Entry entry = getEntry(player.getUUID());
        int cap = getMaxCardsPerType();
        if (count > 0 && cap > 0 && entry.state.selfSelectCards >= cap) {
            if (player != null) {
                player.displayClientMessage(
                        Component.translatable("message.sre.pass.storage_full",
                                Component.translatable("sre.pass.card.selfselect"),
                                cap)
                                .withStyle(net.minecraft.ChatFormatting.RED),
                        true);
            }
            return;
        }
        if (count > 0) {
            entry.state.selfSelectCards = cap > 0
                    ? Math.min(cap, entry.state.selfSelectCards + count)
                    : (entry.state.selfSelectCards + count);
        } else {
            entry.state.selfSelectCards = Math.max(0, entry.state.selfSelectCards + count);
        }
        markDirty(player, entry);
    }

    /** 自选职业卡是否还能继续增加（未达存储上限）。 */
    public static boolean canAddSelfSelectCard(ServerPlayer player) {
        int cap = getMaxCardsPerType();
        return cap <= 0 || getEntry(player.getUUID()).state.selfSelectCards < cap;
    }

    /** 使用一张自选职业卡并强制指定职业（写入 {@code FORCED_MODDED_ROLE_FLIP}）。 */
    /**
     * 只扣一张自选卡，不做任何占位判断。
     *
     * <p>占位规则统一由 {@code SelfSelectClaimService} 负责，这里只负责"账"。
     *
     * @return 扣成功返回 true；没有卡返回 false
     */
    public static boolean consumeSelfSelectCard(ServerPlayer player) {
        Entry entry = getEntry(player.getUUID());
        if (entry.state.selfSelectCards < 1) {
            return false;
        }
        // 每日上限：用完就不再扣卡（调用方会转成"今日已用完"的提示）
        if (DailyCardUsage.selfSelectLimitReached(entry.state)) {
            return false;
        }
        entry.state.selfSelectCards -= 1;
        DailyCardUsage.recordSelfSelect(entry.state);
        markDirty(player, entry);
        return true;
    }

    /**
     * 退还一张自选卡。
     *
     * <p>用于"选了但最终没生效"的场景（人数不够 / 地图不对 / 被抢先），
     * 与 {@link #consumeSelfSelectCard} 互为逆操作。
     *
     * <p>同时撤销当天的用量：玩家不该为"系统判定无效"消耗每日额度。
     */
    public static void refundSelfSelectCard(ServerPlayer player) {
        refundSelfSelectCard(player, DailyCardUsage.today());
    }

    public static void refundSelfSelectCard(ServerPlayer player, String usageDay) {
        if (player == null) {
            return;
        }
        Entry entry = getEntry(player.getUUID());
        int cap = getMaxCardsPerType();
        entry.state.selfSelectCards = cap > 0
                ? Math.min(cap, entry.state.selfSelectCards + 1)
                : (entry.state.selfSelectCards + 1);
        if (DailyCardUsage.today().equals(usageDay)) {
            DailyCardUsage.undoSelfSelect(entry.state);
        }
        markDirty(player, entry);
    }

    public static void refundFactionCard(ServerPlayer player, FactionCardType type, String usageDay) {
        Entry entry = getEntry(player.getUUID());
        int cap = getMaxCardsPerType();
        int rawNext = entry.state.cards.getOrDefault(type, 0) + 1;
        int next = cap > 0 ? Math.min(cap, rawNext) : rawNext;
        entry.state.cards.put(type, next);
        if (DailyCardUsage.today().equals(usageDay)) {
            DailyCardUsage.undoFaction(entry.state, type);
        }
        markDirty(player, entry);
    }

    /**
     * 使用一张自选职业卡。
     *
     * <p>占位规则（先到先得 / 每局每种职业只出现一位 / 失败退还）全部交给
     * {@code SelfSelectClaimService}，这里只把结果翻译成布尔值，
     * 避免和命令入口出现两套口径。
     */
    public static boolean useSelfSelectCard(ServerPlayer player, SRERole role) {
        return io.wifi.starrailexpress.progression.SelfSelectClaimService
                .claim(player, role) == io.wifi.starrailexpress.progression.SelfSelectClaimService.Result.OK;
    }

    /**
     * 今天还能用几张自选卡（受 {@code SREConfig.dailySelfSelectCardLimit} 限制）。
     *
     * <p>给界面/命令提示用；真正拦截在 {@link #consumeSelfSelectCard}。
     */
    public static int dailySelfSelectRemaining(ServerPlayer player) {
        if (player == null) {
            return 0;
        }
        return DailyCardUsage.remainingSelfSelect(getEntry(player.getUUID()).state);
    }

    /** 今天自选卡额度是否已用完。 */
    public static boolean isDailySelfSelectLimitReached(ServerPlayer player) {
        if (player == null) {
            return false;
        }
        Entry entry = getEntry(player.getUUID());
        if (DailyCardUsage.rolloverIfNeeded(entry.state)) {
            markDirty(player, entry);
        }
        return DailyCardUsage.selfSelectLimitReached(entry.state);
    }

    /** 今天该种阵营卡还能用几张。 */
    public static int dailyFactionRemaining(ServerPlayer player, FactionCardType type) {
        if (player == null) {
            return 0;
        }
        Entry entry = getEntry(player.getUUID());
        if (DailyCardUsage.rolloverIfNeeded(entry.state)) {
            markDirty(player, entry);
        }
        return DailyCardUsage.remainingFaction(entry.state, type);
    }

    /** 今天该种阵营卡额度是否已用完。 */
    public static boolean isDailyFactionLimitReached(ServerPlayer player, FactionCardType type) {
        if (player == null) {
            return false;
        }
        Entry entry = getEntry(player.getUUID());
        if (DailyCardUsage.rolloverIfNeeded(entry.state)) {
            markDirty(player, entry);
        }
        return DailyCardUsage.factionLimitReached(entry.state, type);
    }

    /** 管理员重置单个玩家的今日职业卡与自选卡已用次数。 */
    public static void resetDailyUsage(ServerPlayer player) {
        if (player == null) {
            return;
        }
        Entry entry = getEntry(player.getUUID());
        DailyCardUsage.resetToday(entry.state);
        markDirty(player, entry);
    }

    /** 管理员重置当前所有在线玩家的今日职业卡与自选卡已用次数。 */
    public static int resetAllOnlineDailyUsage(MinecraftServer server) {
        if (server == null) {
            return 0;
        }
        int count = 0;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            resetDailyUsage(player);
            count++;
        }
        return count;
    }

    /** 获取指定玩家自选卡当前实际生效的每日上限（-1=不限，0=禁用，>0=每日N次）。 */
    public static int getEffectiveSelfSelectLimit(ServerPlayer player) {
        if (player == null) {
            return DailyCardUsage.getSelfSelectLimit();
        }
        return DailyCardUsage.getEffectiveSelfSelectLimit(getEntry(player.getUUID()).state);
    }

    /** 管理员独立设置单个玩家某类卡的每日使用上限覆盖值（{@code type == null} 表示自选卡）。 */
    public static void setDailyCardLimitOverride(ServerPlayer player, FactionCardType type, int override) {
        if (player == null) {
            return;
        }
        Entry entry = getEntry(player.getUUID());
        if (type == null || type == FactionCardType.NONE) {
            DailyCardUsage.setSelfSelectLimitOverride(entry.state, override);
        } else {
            DailyCardUsage.setFactionLimitOverride(entry.state, type, override);
        }
        markDirty(player, entry);
    }

    /** 管理员独立设置单个玩家某类卡今日已用次数（{@code type == null} 表示自选卡）。 */
    public static void setDailyCardUsed(ServerPlayer player, FactionCardType type, int used) {
        if (player == null) {
            return;
        }
        Entry entry = getEntry(player.getUUID());
        if (type == null || type == FactionCardType.NONE) {
            DailyCardUsage.setSelfSelectUsed(entry.state, used);
        } else {
            DailyCardUsage.setFactionUsed(entry.state, type, used);
        }
        markDirty(player, entry);
    }

    /** 管理员清除单个玩家的全部个人每日上限覆盖值（恢复跟随全服配置）。 */
    public static void clearDailyCardLimitOverrides(ServerPlayer player) {
        if (player == null) {
            return;
        }
        Entry entry = getEntry(player.getUUID());
        DailyCardUsage.clearLimitOverrides(entry.state);
        markDirty(player, entry);
    }

    /** 管理员批量写入单个玩家全部 5 种卡的今日已用次数与独立每日上限（顺序：自选/平民/杀手/中立/杀中）。 */
    public static void applyPlayerCardQuota(ServerPlayer player, int[] used, int[] limitOverrides) {
        if (player == null || used == null || limitOverrides == null || used.length < 5 || limitOverrides.length < 5) {
            return;
        }
        Entry entry = getEntry(player.getUUID());
        DailyCardUsage.rolloverIfNeeded(entry.state);
        DailyCardUsage.setSelfSelectUsed(entry.state, used[0]);
        DailyCardUsage.setSelfSelectLimitOverride(entry.state, limitOverrides[0]);
        FactionCardType[] order = {
                FactionCardType.CIVILIAN,
                FactionCardType.KILLER,
                FactionCardType.NEUTRAL,
                FactionCardType.NEUTRAL_FOR_KILLER
        };
        for (int i = 0; i < order.length; i++) {
            DailyCardUsage.setFactionUsed(entry.state, order[i], used[i + 1]);
            DailyCardUsage.setFactionLimitOverride(entry.state, order[i], limitOverrides[i + 1]);
        }
        markDirty(player, entry);
    }

    /** 构建管理员 GUI 所需的在线玩家用卡次数快照条目。 */
    public static io.wifi.starrailexpress.network.PlayerCardQuotaSnapshotS2CPayload.PlayerQuota buildPlayerQuotaSnapshot(
            ServerPlayer player) {
        Entry entry = getEntry(player.getUUID());
        if (DailyCardUsage.rolloverIfNeeded(entry.state)) {
            markDirty(player, entry);
        }
        int[] owned = new int[5];
        int[] used = new int[5];
        int[] overrides = new int[5];
        owned[0] = Math.max(0, entry.state.selfSelectCards);
        used[0] = DailyCardUsage.usedSelfSelect(entry.state);
        overrides[0] = DailyCardUsage.getSelfSelectLimitOverride(entry.state);
        FactionCardType[] order = {
                FactionCardType.CIVILIAN,
                FactionCardType.KILLER,
                FactionCardType.NEUTRAL,
                FactionCardType.NEUTRAL_FOR_KILLER
        };
        for (int i = 0; i < order.length; i++) {
            owned[i + 1] = Math.max(0, entry.state.cards.getOrDefault(order[i], 0));
            used[i + 1] = DailyCardUsage.usedFaction(entry.state, order[i]);
            overrides[i + 1] = DailyCardUsage.getFactionLimitOverride(entry.state, order[i]);
        }
        return new io.wifi.starrailexpress.network.PlayerCardQuotaSnapshotS2CPayload.PlayerQuota(
                player.getUUID(), player.getName().getString(), owned, used, overrides);
    }

    // ====================== 局数冷却（卡片生效后才开始计时） ======================

    /** 该职业卡还差几局才能再次使用；{@code 0} 表示可用。 */
    public static int cooldownRounds(ServerPlayer player, FactionCardType type) {
        if (player == null || type == FactionCardType.NONE) {
            return 0;
        }
        return getEntry(player.getUUID()).state.cooldownRounds(type);
    }

    /** 写入局数冷却（只有卡片真正生效时调用）。 */
    public static void setCooldownRounds(ServerPlayer player, FactionCardType type, int rounds) {
        if (player == null || type == FactionCardType.NONE) {
            return;
        }
        Entry entry = getEntry(player.getUUID());
        if (entry.state.cooldownRounds(type) == Math.max(0, rounds)) {
            return;
        }
        entry.state.setCooldownRounds(type, rounds);
        markDirty(player, entry);
    }

    /**
     * 每局开始时消耗一局冷却。
     *
     * <p>只对参战玩家生效：没打的局不消耗冷却（挂机/观战不能白刷冷却）。
     */
    public static void tickCooldownRounds(List<ServerPlayer> participants) {
        if (participants == null || participants.isEmpty()) {
            return;
        }
        for (ServerPlayer player : participants) {
            Entry entry = ENTRIES.get(player.getUUID());
            if (entry != null && entry.state.tickCooldownRounds()) {
                markDirty(player, entry);
            }
        }
    }

    /** 使用一张职业卡（不带具体职业；平民卡会退化为「随机平民」）。 */
    public static boolean activateCard(ServerPlayer player, FactionCardType type) {
        return activateCard(player, type, null);
    }

    /**
     * 使用一张职业卡。
     *
     * <p>与自选职业卡互斥、每种卡每日额度独立、生效后按「局」冷却。
     *
     * @param civilianRole 平民卡要指定的平民职业；{@code null} 表示不指定（随机平民）
     */
    public static boolean activateCard(ServerPlayer player, FactionCardType type, @Nullable SRERole civilianRole) {
        Entry entry = getEntry(player.getUUID());
        int current = entry.state.cards.getOrDefault(type, 0);
        if (type == FactionCardType.NONE || current < 1
                || PlayerRoleWeightManager.ForcePlayerTeam.containsKey(player.getUUID())
                || PendingRoleCards.hasFaction(player.getUUID())) {
            return false;
        }
        // 与自选职业卡互斥：两张卡同时占位会让「谁生效」变得不可预测
        if (PendingRoleCards.selfSelectedRole(player.getUUID()) != null
                || Harpymodloader.FORCED_MODDED_ROLE_FLIP.containsKey(player.getUUID())) {
            player.displayClientMessage(
                    Component.translatable("message.sre.pass.faction.selfselect_conflict")
                            .withStyle(net.minecraft.ChatFormatting.RED),
                    false);
            return false;
        }
        // 杀手卡：只有 18 人及以上的对局才允许使用
        if (type == FactionCardType.KILLER) {
            int participants = participantCount(player);
            if (participants < KILLER_CARD_MIN_PLAYERS) {
                player.displayClientMessage(
                        Component.translatable("message.sre.pass.faction.killer_need_players",
                                KILLER_CARD_MIN_PLAYERS, participants)
                                .withStyle(net.minecraft.ChatFormatting.RED),
                        false);
                return false;
            }
        }
        // 局数冷却：只有上一张同类卡「生效」过才会写这个计数
        int cooldown = entry.state.cooldownRounds(type);
        if (cooldown > 0) {
            player.displayClientMessage(
                    Component.translatable("message.sre.pass.faction.round_cooldown",
                            Component.translatable(type.displayName), cooldown)
                            .withStyle(net.minecraft.ChatFormatting.RED),
                    false);
            return false;
        }
        // 每日上限（每种阵营卡独立计数）：用完就拦，并告诉他今天还剩几张
        if (DailyCardUsage.factionLimitReached(entry.state, type)) {
            player.displayClientMessage(
                    Component.translatable("message.sre.progression.daily_card_limit_reached",
                            Component.translatable(type.displayName),
                            DailyCardUsage.remainingFaction(entry.state, type))
                            .withStyle(net.minecraft.ChatFormatting.RED),
                    false);
            return false;
        }
        // 平民卡：只能指定平民阵营的具体职业
        if (type == FactionCardType.CIVILIAN && civilianRole != null
                && !PendingRoleCards.matchesFaction(civilianRole, FactionCardType.CIVILIAN)) {
            player.displayClientMessage(
                    Component.translatable("message.sre.pass.faction.civilian_wrong_role",
                            Harpymodloader.getRoleName(civilianRole))
                            .withStyle(net.minecraft.ChatFormatting.RED),
                    false);
            return false;
        }
        PlayerRoleWeightManager.ForcePlayerTeam.put(player.getUUID(),
                new ForceTeamInfo(type.getTypeId(), ForceTeamType.CARD));
        entry.state.cards.put(type, current - 1);
        DailyCardUsage.recordFaction(entry.state, type);
        PendingRoleCards.recordFaction(player, type);
        if (type == FactionCardType.CIVILIAN && civilianRole != null) {
            PendingRoleCards.recordCivilianChoice(player, civilianRole);
        }
        markDirty(player, entry);
        Component message = Component.translatable("message.sre.progression.faction_card_activated",
                Component.translatable(type.displayName));
        player.sendSystemMessage(message);
        player.displayClientMessage(message, true);
        return true;
    }

    /**
     * 本局参与人数：对局进行中用开局人数，大厅中用准备区人数。
     */
    private static int participantCount(ServerPlayer player) {
        try {
            SREGameWorldComponent game = SREGameWorldComponent.KEY.get(player.serverLevel());
            if (game != null && game.getGameStatus() != SREGameWorldComponent.GameStatus.INACTIVE) {
                int count = game.getStartingPlayerCount();
                if (count > 0) {
                    return count;
                }
            }
            return GameUtils.getStartingPlayerCount(player.serverLevel());
        } catch (Throwable throwable) {
            MinecraftServer server = player.getServer();
            return server == null ? 0 : server.getPlayerList().getPlayerCount();
        }
    }

    /** 命令开屏前可调用以保证客户端数据新鲜。 */
    public static void resend(ServerPlayer player) {
        send(player, getEntry(player.getUUID()));
    }

    public static boolean isLoaded(UUID playerUuid) {
        Entry entry = ENTRIES.get(playerUuid);
        return entry != null && entry.loaded;
    }

    public static boolean flushBlocking(UUID playerUuid) {
        Entry entry = ENTRIES.get(playerUuid);
        if (entry == null || !isDatabaseEnabled()) {
            return false;
        }
        boolean success = MysqlPlayerDataStore.saveBatchBlocking(
                playerUuid,
                Map.of(PART, toJson(entry.state, entry.updatedAt)),
                Math.max(1L, entry.updatedAt),
                FLUSH_TIMEOUT_MS);
        if (success) {
            entry.dirty = false;
        }
        return success;
    }

    // ====================== 迁移（移动，一次性） ======================

    /**
     * 把通行证的 {@code factionCards} 计数搬入背包并清零通行证侧。须在背包与通行证两侧 DB 记录都加载完成后调用，
     * 在 {@code ProgressionDataManager#reloadFromDatabase} 与本类 {@link #reloadFromDatabase} 完成时各触发一次。
     * 严格顺序：先落背包并置 migrated，再清/落通行证 —— 任一步失败都不会丢卡或重复计数。
     */
    public static void migrateIfNeeded(ServerPlayer player) {
        UUID uuid = player.getUUID();
        Entry entry = ENTRIES.get(uuid);
        if (entry == null || !entry.loaded || !ProgressionDataManager.isLoaded(uuid)) {
            return; // 等两侧都加载完，由后完成者再触发
        }
        BackpackState bp = entry.state;
        ProgressionState pg = ProgressionDataManager.get(player);

        if (bp.migrated) {
            // 已迁移：清理可能残留的陈旧通行证卡牌（崩溃于清源持久化前的情形）
            boolean stale = false;
            for (FactionCardType type : FactionCardType.values()) {
                if (type != FactionCardType.NONE && pg.factionCards.getOrDefault(type, 0) > 0) {
                    pg.factionCards.put(type, 0);
                    stale = true;
                }
            }
            if (stale) {
                ProgressionDataManager.markFactionCardsCleared(player);
                ProgressionDataManager.flushBlocking(uuid);
            }
            return;
        }

        // 1) 加法合并通行证卡牌进背包
        for (FactionCardType type : FactionCardType.values()) {
            if (type == FactionCardType.NONE) {
                continue;
            }
            int c = pg.factionCards.getOrDefault(type, 0);
            if (c > 0) {
                bp.cards.merge(type, c, Integer::sum);
            }
        }
        // 2) 置 migrated 并先落背包（卡牌绝不会丢）
        // 迁移可能把通行证里的旧卡叠到 10 张以上，这里按上限自动清除多出来的部分
        int cleared = bp.trimOverflowCards();
        bp.overflowCardsCleared = 0;
        if (cleared > 0) {
            int cap = getMaxCardsPerType();
            SRE.LOGGER.info("[Backpack] 迁移时清除 {} 的 {} 张超出存储上限的职业卡", uuid, cleared);
            player.sendSystemMessage(Component.translatable(
                    "message.sre.pass.storage_overflow_cleared", cap, cleared));
        }
        bp.migrated = true;
        markDirty(player, entry);
        flushBlocking(uuid);
        // 3) 清空通行证侧并持久化
        for (FactionCardType type : FactionCardType.values()) {
            if (type != FactionCardType.NONE) {
                pg.factionCards.put(type, 0);
            }
        }
        ProgressionDataManager.markFactionCardsCleared(player);
        ProgressionDataManager.flushBlocking(uuid);
        SRE.LOGGER.info("Migrated faction cards from progression to backpack for {}", uuid);
    }

    // ====================== 等级奖励资格 ======================

    /** 玩家首次登录时间（epoch ms；{@code 0} 表示尚未记录）。 */
    public static long getFirstJoinAt(ServerPlayer player) {
        return getEntry(player.getUUID()).state.firstJoinAt;
    }

    /**
     * 首次登录时间未知时写入（新玩家 / 无法回填时）。已有值不会被覆盖。
     *
     * @return 是否真的写入
     */
    public static boolean setFirstJoinAtIfUnset(ServerPlayer player, long epochMs) {
        Entry entry = getEntry(player.getUUID());
        if (entry.state.firstJoinAt > 0) {
            return false;
        }
        entry.state.firstJoinAt = Math.max(1L, epochMs);
        markDirty(player, entry);
        return true;
    }

    /** 该等级奖励是否已经领取过。 */
    public static boolean hasLevelReward(ServerPlayer player, int level) {
        return getEntry(player.getUUID()).state.hasLevelReward(level);
    }

    /** 标记等级奖励已领取（并落库）。 */
    public static void markLevelReward(ServerPlayer player, int level) {
        Entry entry = getEntry(player.getUUID());
        if (entry.state.hasLevelReward(level)) {
            return;
        }
        entry.state.markLevelReward(level);
        markDirty(player, entry);
    }

    /**
     * 批量增加职业卡（等级奖励补发用）：只触发一次落库/同步，
     * 避免一次补发 10 个等级时连发几十个进度包。
     */
    public static void addCardsBulk(ServerPlayer player, Map<FactionCardType, Integer> counts) {
        if (player == null || counts == null || counts.isEmpty()) {
            return;
        }
        Entry entry = getEntry(player.getUUID());
        boolean changed = false;
        int cap = getMaxCardsPerType();
        for (Map.Entry<FactionCardType, Integer> e : counts.entrySet()) {
            FactionCardType type = e.getKey();
            int count = e.getValue() == null ? 0 : e.getValue();
            if (type == FactionCardType.NONE || count <= 0) {
                continue;
            }
            int current = entry.state.cards.getOrDefault(type, 0);
            int next = cap > 0 ? Math.min(cap, current + count) : (current + count);
            if (next != current) {
                entry.state.cards.put(type, next);
                changed = true;
            }
        }
        if (changed) {
            markDirty(player, entry);
        }
    }

    /** 批量标记等级奖励已领取：只触发一次落库/同步。 */
    public static void markLevelRewards(ServerPlayer player, java.util.Collection<Integer> levels) {
        if (player == null || levels == null || levels.isEmpty()) {
            return;
        }
        Entry entry = getEntry(player.getUUID());
        boolean changed = false;
        for (Integer level : levels) {
            if (level != null && level >= 1 && level <= 10 && !entry.state.hasLevelReward(level)) {
                entry.state.markLevelReward(level);
                changed = true;
            }
        }
        if (changed) {
            markDirty(player, entry);
        }
    }

    /** 「本局首个死亡」累计次数（0/1，到 2 时发卡并清零）。 */
    public static int getFirstDeathCount(ServerPlayer player) {
        return getEntry(player.getUUID()).state.firstDeathCount;
    }

    /** 写入「本局首个死亡」累计次数（钳制在 0..1）。 */
    public static void setFirstDeathCount(ServerPlayer player, int count) {
        Entry entry = getEntry(player.getUUID());
        int clamped = Math.max(0, Math.min(1, count));
        if (entry.state.firstDeathCount == clamped) {
            return;
        }
        entry.state.firstDeathCount = clamped;
        markDirty(player, entry);
    }

    // ====================== 生命周期 ======================

    /** 背包加载结果：数据 + 该玩家最早一条 MySQL 记录的创建时间。 */
    private record LoadResult(Map<String, MysqlPlayerDataStore.SyncRecord> records, long firstJoinAt) {
    }

    /**
     * 处理「读取旧存档时裁掉了超出上限的卡」：落库 + 提示玩家 + 清空计数。
     *
     * @return 真的裁过（已经同步过客户端，调用方不必再 {@link #send}）
     */
    private static boolean applyOverflowTrim(ServerPlayer player, Entry entry) {
        int cleared = entry.state.overflowCardsCleared;
        if (cleared <= 0) {
            return false;
        }
        entry.state.overflowCardsCleared = 0;
        markDirty(player, entry);
        int cap = getMaxCardsPerType();
        SRE.LOGGER.info("[Backpack] {} 的职业卡超出存储上限（每种 {} 张），已自动清除 {} 张",
                player.getGameProfile().getName(), cap, cleared);
        player.sendSystemMessage(Component.translatable(
                "message.sre.pass.storage_overflow_cleared", cap, cleared));
        return true;
    }

    private static void lotteryReady(ServerPlayer player, Entry entry) {
        if (entry.state.fillLottery(getMaxCardsPerType())) markDirty(player, entry);
        io.wifi.starrailexpress.leaderboard.LotteryBridge.onLoaded(player, entry.state.lotteryReceipt);
    }

    public static void receiveLottery(ServerPlayer player, String receipt, int normal, int big) {
        Entry entry = ENTRIES.get(player.getUUID());
        if (entry == null || !entry.online || !entry.loaded || !entry.state.queueLottery(receipt, normal, big)) return;
        entry.state.fillLottery(getMaxCardsPerType());
        markDirty(player, entry);
        boolean reserve = !entry.state.lotteryReserve.isEmpty() || entry.state.lotterySelectReserve > 0;
        player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                "§6[彩票] §f已收到普通奖励 " + normal + " 份、大型奖励 " + big + " 份。"
                + (reserve ? "超出上限的卡已保留，下次登录时自动补发。" : "")));
    }

    private static void onJoin(ServerPlayer player) {
        Entry entry = getEntry(player.getUUID());
        entry.online = true;
        if (!isDatabaseEnabled()) {
            // 未启用 MySQL：从本地 NBT 持久化组件加载（同 CS 仓库，随玩家存档保存，重进不丢）
            entry.state = BackpackState.createDefault();
            entry.state.copyFrom(BackpackPersistenceComponent.KEY.get(player).getState());
            entry.updatedAt = Math.max(entry.updatedAt, entry.state.version);
            boolean firstJoinResolved = entry.state.firstJoinAt <= 0;
            if (firstJoinResolved) {
                // 本地模式没有历史记录可查，只能把本次登录当作首次登录
                entry.state.firstJoinAt = System.currentTimeMillis();
            }
            entry.loaded = true;
            entry.dirty = false;
            boolean trimmed = applyOverflowTrim(player, entry);
            if (!trimmed) {
                if (firstJoinResolved) {
                    markDirty(player, entry);
                } else {
                    send(player, entry);
                }
            }
            migrateIfNeeded(player);
            LevelRewardService.grantPending(player);
            lotteryReady(player, entry);
            return;
        }
        send(player, entry);
        reloadFromDatabase(player, entry);
    }

    private static void reloadFromDatabase(ServerPlayer player, Entry entry) {
        if (!isDatabaseEnabled() || entry.loadInFlight) {
            return;
        }
        entry.loadInFlight = true;
        // 背包数据与「最早一条数据记录的创建时间」并行查询，后者用于回填首次登录时间。
        // 本地 NBT 镜像里已经有首次登录时间时直接跳过查库（绝大多数进服都是这种情况），
        // 避免每次进服都多占一条数据库连接/线程。
        var recordsFuture = MysqlPlayerDataStore.loadBatchAsync(player.getUUID(), List.of(PART));
        boolean firstJoinKnownLocally = BackpackPersistenceComponent.KEY.get(player).getState().firstJoinAt > 0;
        var firstJoinFuture = firstJoinKnownLocally
                ? CompletableFuture.completedFuture(-1L)
                : MysqlPlayerDataStore.loadEarliestCreatedAtAsync(player.getUUID()).exceptionally(ignored -> -1L);
        recordsFuture.thenCombine(firstJoinFuture, LoadResult::new)
                .whenComplete((result, throwable) -> {
                    MinecraftServer server = player.getServer();
                    if (server == null) {
                        entry.loadInFlight = false;
                        return;
                    }
                    server.execute(() -> {
                        entry.loadInFlight = false;
                        if (ENTRIES.get(player.getUUID()) != entry) {
                            return;
                        }
                        if (throwable != null) {
                            SRE.LOGGER.warn("Failed to load backpack part for {}", player.getUUID(), throwable);
                            return;
                        }
                        MysqlPlayerDataStore.SyncRecord record = result.records().get(PART);
                        boolean hadRecord = record != null && record.payload() != null
                                && !record.payload().isBlank();
                        boolean migratedFromLocal = false;
                        if (hadRecord) {
                            entry.state = fromJson(record.payload());
                            entry.updatedAt = Math.max(entry.updatedAt, record.updatedAt());
                            entry.dirty = false;
                        } else {
                            // 首次启用 MySQL（数据库尚无该玩家记录）时，若本地 NBT 已有历史背包/职业卡，
                            // 自动沿用本地数据并标记脏数据回写 MySQL，禁止用空背包反向覆盖本地存档。
                            BackpackState localState = BackpackPersistenceComponent.KEY.get(player).getState();
                            if (hasMeaningfulLocalData(localState)) {
                                entry.state.copyFrom(localState);
                                entry.updatedAt = Math.max(entry.updatedAt, localState.version);
                                migratedFromLocal = true;
                                SRE.LOGGER.info("[Backpack] 玩家 {} 在 MySQL 尚无记录，已自动从本地存档迁移职业卡数据并写入数据库",
                                        player.getGameProfile().getName());
                            }
                        }
                        boolean firstJoinResolved = false;
                        if (entry.state.firstJoinAt <= 0) {
                            long localFirstJoin = BackpackPersistenceComponent.KEY.get(player).getState().firstJoinAt;
                            long earliest = result.firstJoinAt();
                            if (localFirstJoin > 0L) {
                                // 本地镜像已有记录（数据库可能还没落库成功）：直接沿用
                                entry.state.firstJoinAt = localFirstJoin;
                                firstJoinResolved = true;
                            } else if (earliest > 0L) {
                                // 有历史记录：用最早一条数据记录的创建时间作为「首次登录」
                                entry.state.firstJoinAt = earliest;
                                firstJoinResolved = true;
                            } else if (earliest == 0L && !hadRecord) {
                                // 全新玩家：一条历史记录都没有，本次登录即首次登录
                                entry.state.firstJoinAt = System.currentTimeMillis();
                                firstJoinResolved = true;
                            }
                            // earliest < 0（查询不可用）或有存档但查不到创建时间：保持未知，
                            // 本次不判定资格，下次登录再试，避免把老玩家误判成新玩家
                        }
                        entry.loaded = true;
                        // 本地 NBT 镜像备份：数据库故障时可作兜底
                        BackpackPersistenceComponent.KEY.get(player).setState(entry.state);
                        boolean trimmed = applyOverflowTrim(player, entry);
                        if (!trimmed) {
                            if (migratedFromLocal || firstJoinResolved) {
                                markDirty(player, entry);
                            } else {
                                send(player, entry);
                            }
                        }
                        migrateIfNeeded(player);
                        LevelRewardService.grantPending(player);
                        lotteryReady(player, entry);
                    });
                });
    }

    private static void onDisconnect(ServerPlayer player) {
        io.wifi.starrailexpress.progression.PendingRoleCards.refundAll(player);
        Entry entry = ENTRIES.get(player.getUUID());
        if (entry != null) {
            if (entry.dirty) {
                if (!flushBlocking(player.getUUID())) {
                    SRE.LOGGER.warn("Failed to save backpack for {} on disconnect, data may be lost.", player.getUUID());
                }
            }
            ENTRIES.remove(player.getUUID(), entry);
        }
    }

    private static void tick(MinecraftServer server) {
        long now = System.currentTimeMillis();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            Entry entry = ENTRIES.get(player.getUUID());
            if (entry == null || !entry.online || !entry.dirty || entry.saveInFlight
                    || now - entry.lastFlushAt < FLUSH_INTERVAL_MS) {
                continue;
            }
            flushAsync(player, entry);
        }
    }

    private static void flushAsync(ServerPlayer player, Entry entry) {
        if (!isDatabaseEnabled() || entry.loadInFlight) {
            return;
        }
        entry.saveInFlight = true;
        entry.dirty = false;
        entry.lastFlushAt = System.currentTimeMillis();
        long updatedAt = Math.max(1L, entry.updatedAt);
        MysqlPlayerDataStore.saveBatchAsync(player.getUUID(), Map.of(PART, toJson(entry.state, updatedAt)), updatedAt)
                .whenComplete((success, throwable) -> {
                    entry.saveInFlight = false;
                    if (throwable != null || !Boolean.TRUE.equals(success)) {
                        entry.dirty = true;
                        if (throwable != null) {
                            SRE.LOGGER.warn("Failed to save backpack part for {}", player.getUUID(), throwable);
                        } else {
                            reloadFromDatabase(player, entry);
                        }
                    }
                });
    }

    private static void flushAllBlocking(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            io.wifi.starrailexpress.progression.PendingRoleCards.refundAll(player);
            flushBlocking(player.getUUID());
        }
    }

    private static Entry getEntry(UUID uuid) {
        return ENTRIES.computeIfAbsent(uuid, ignored -> new Entry());
    }

    private static void markDirty(ServerPlayer player, Entry entry) {
        entry.updatedAt = Math.max(System.currentTimeMillis(), entry.updatedAt + 1L);
        entry.state.version = entry.updatedAt;
        entry.dirty = true;
        // 同步写入本地 NBT 组件（同 CS 仓库持久化方式），未启用 MySQL 时即为主存储
        BackpackPersistenceComponent.KEY.get(player).setState(entry.state);
        send(player, entry);
    }

    private static void send(ServerPlayer player, Entry entry) {
        if (player == null || player.connection == null) {
            return;
        }
        ServerPlayNetworking.send(player,
                new PlayerDataPartSyncPayload(player.getUUID(), PART, toJson(entry.state, entry.updatedAt),
                        entry.updatedAt));
    }

    private static boolean hasMeaningfulLocalData(BackpackState state) {
        if (state == null) {
            return false;
        }
        if (state.selfSelectCards > 0 || state.migrated || state.levelRewardMask != 0
                || state.firstDeathCount > 0 || state.firstJoinAt > 0L || state.version > 0L) {
            return true;
        }
        if (state.cards != null) {
            for (Integer count : state.cards.values()) {
                if (count != null && count > 0) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean isDatabaseEnabled() {
        return SREConfig.instance().mysqlPlayerSyncEnabled && MysqlPlayerDataStore.isAvailable();
    }

    private static BackpackState fromJson(String json) {
        try {
            BackpackState state = GSON.fromJson(json, BackpackState.class);
            return state == null ? BackpackState.createDefault() : state.normalized();
        } catch (RuntimeException exception) {
            return BackpackState.createDefault();
        }
    }

    private static String toJson(BackpackState state, long updatedAt) {
        state.version = updatedAt;
        return GSON.toJson(state.normalized());
    }

    private static final class Entry {
        private BackpackState state = BackpackState.createDefault();
        private volatile boolean online;
        private volatile boolean dirty;
        private volatile boolean loaded;
        private volatile boolean loadInFlight;
        private volatile boolean saveInFlight;
        private volatile long updatedAt;
        private volatile long lastFlushAt;
    }
}
