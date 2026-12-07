package org.agmas.noellesroles.game.economy;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BooleanSupplier;

/**
 * 金币收支账本（仅服务端）。
 * <p>
 * 会计的「收入」/「支出」技能需要知道目标玩家最近一次的金币从哪来、花到哪去，
 * 而主模组本身不记录金币流水，因此这里维护一份轻量账本。
 * <p>
 * 每次实际变动记一笔。调用方可指定收支类别，普通变动在施法者的技能处理期间归入技能，
 * 其他普通变动归入其它收支。
 */
public final class MoneyFlow {

    /** 收入来源分类 */
    public enum IncomeType {
        /** 被动收入（杀手自带、警长、富豪等随时间自然增长的金币） */
        PASSIVE,
        /** 任务收入 */
        TASK,
        /** 击杀玩家获得的金币 */
        KILL,
        /** 扒窃（扒手被动向周围玩家扒窃） */
        PICKPOCKET,
        /** 偷窃（小偷技能偷钱） */
        STEAL,
        /** 掠夺（强盗击杀额外获得） */
        PLUNDER,
        /** 存折收入（从存折里取钱） */
        PASSBOOK,
        /** 技能收入（明星等释放技能获得） */
        SKILL,
        /** 其它收入 */
        OTHER,
        /** 无收入 */
        NONE
    }

    /** 支出渠道分类 */
    public enum ExpenseType {
        /** 在商店中购买物品 */
        SHOP,
        /** 在售货机中进行购物 */
        VENDING,
        /** 技能支出（释放技能消耗金币） */
        SKILL,
        /** 被小偷偷取 */
        STOLEN,
        /** 存折支出（把钱存进存折） */
        PASSBOOK,
        /** 其它支出 */
        OTHER,
        /** 无支出 */
        NONE
    }

    /** 一条收入流水 */
    public record IncomeEntry(IncomeType type, int amount, long gameTime) {
    }

    /** 一条支出流水；{@code detail} 为可选的补充信息（如商店商品名） */
    public record ExpenseEntry(ExpenseType type, int amount, Component detail, long gameTime) {
    }

    /** 每名玩家保留的流水条数上限（防止长局无限增长） */
    private static final int MAX_ENTRIES = 16;

    private static final Map<UUID, List<IncomeEntry>> INCOME_LOG = new HashMap<>();
    private static final Map<UUID, List<ExpenseEntry>> EXPENSE_LOG = new HashMap<>();

    private static final ThreadLocal<ServerPlayer> SKILL_ACTOR = new ThreadLocal<>();

    private MoneyFlow() {
    }

    // ==================== 记录（分类埋点） ====================

    /**
     * 记录一笔已发生的金币收入。仅在服务端生效。
     *
     * @param player 收入获得者
     * @param type   收入来源分类
     * @param amount 正数表示实际增加的金币
     */
    public static void recordIncome(Player player, IncomeType type, int amount) {
        if (player == null || type == null || type == IncomeType.NONE || amount <= 0 || player.level().isClientSide())
            return;
        List<IncomeEntry> log = INCOME_LOG.computeIfAbsent(player.getUUID(), k -> new ArrayList<>());
        log.add(new IncomeEntry(type, amount, player.level().getGameTime()));
        trim(log, MAX_ENTRIES);
    }

    /**
     * 记录一笔已发生的金币支出。仅在服务端生效。
     *
     * @param player 支出者
     * @param type   支出渠道分类
     * @param amount 正数表示实际扣除的金币
     * @param detail 补充信息，可为 null
     */
    public static void recordExpense(Player player, ExpenseType type, int amount, Component detail) {
        if (player == null || type == null || type == ExpenseType.NONE || amount <= 0 || player.level().isClientSide())
            return;
        List<ExpenseEntry> log = EXPENSE_LOG.computeIfAbsent(player.getUUID(), k -> new ArrayList<>());
        log.add(new ExpenseEntry(type, amount, detail, player.level().getGameTime()));
        trim(log, MAX_ENTRIES);
    }

    private static void trim(List<?> log, int max) {
        while (log.size() > max) {
            log.remove(0);
        }
    }

    public static boolean withSkillUse(ServerPlayer actor, BooleanSupplier action) {
        ServerPlayer previous = SKILL_ACTOR.get();
        SKILL_ACTOR.set(actor);
        try {
            return action.getAsBoolean();
        } finally {
            if (previous == null) {
                SKILL_ACTOR.remove();
            } else {
                SKILL_ACTOR.set(previous);
            }
        }
    }

    public static void onBalanceChange(Player player, int amount) {
        boolean isSkill = player == SKILL_ACTOR.get();
        if (amount > 0) {
            recordIncome(player, isSkill ? IncomeType.SKILL : IncomeType.OTHER, amount);
        } else if (amount < 0) {
            recordExpense(player, isSkill ? ExpenseType.SKILL : ExpenseType.OTHER, -amount, null);
        }
    }

    // ==================== 查询 ====================

    /**
     * 查询最近一次收入来源。
     * <p>
     * 规则：若存在扒窃 / 偷窃 / 掠夺记录，则优先展示其中最近的一条
     * （同一 tick 内按 扒窃 &gt; 偷窃 &gt; 掠夺 排序）；否则返回最近一条收入。
     *
     * @return 收入流水；没有任何记录时为空
     */
    public static Optional<IncomeEntry> queryIncome(Player player) {
        if (player == null || player.level().isClientSide())
            return Optional.empty();
        List<IncomeEntry> log = INCOME_LOG.get(player.getUUID());
        if (log == null || log.isEmpty())
            return Optional.empty();
        IncomeEntry theft = null;
        for (IncomeEntry entry : log) {
            if (!isTheft(entry.type()))
                continue;
            if (theft == null || isBetterTheft(entry, theft))
                theft = entry;
        }
        if (theft != null)
            return Optional.of(theft);
        return Optional.of(log.get(log.size() - 1));
    }

    private static boolean isTheft(IncomeType type) {
        return type == IncomeType.PICKPOCKET || type == IncomeType.STEAL || type == IncomeType.PLUNDER;
    }

    private static boolean isBetterTheft(IncomeEntry candidate, IncomeEntry current) {
        if (candidate.gameTime() != current.gameTime())
            return candidate.gameTime() > current.gameTime();
        return theftRank(candidate.type()) < theftRank(current.type());
    }

    private static int theftRank(IncomeType type) {
        return switch (type) {
            case PICKPOCKET -> 0;
            case STEAL -> 1;
            default -> 2;
        };
    }

    /**
     * 查询指定 tick 窗口内的支出渠道。
     * <p>
     * 规则：商店购买优先展示（并带上商品名），其余按
     * 售货机 &gt; 技能 &gt; 被小偷 &gt; 存折 &gt; 其它 排序；同级取最近一条。
     *
     * @param player   目标玩家
     * @param fromTick 窗口起点（含）
     * @param toTick   窗口终点（含）
     * @return 支出流水；窗口内没有任何记录时为空
     */
    public static Optional<ExpenseEntry> queryExpense(Player player, long fromTick, long toTick) {
        if (player == null || player.level().isClientSide())
            return Optional.empty();
        List<ExpenseEntry> log = EXPENSE_LOG.get(player.getUUID());
        if (log == null || log.isEmpty())
            return Optional.empty();
        ExpenseEntry best = null;
        for (ExpenseEntry entry : log) {
            long time = entry.gameTime();
            if (time < fromTick || time > toTick)
                continue;
            if (best == null || isBetterExpense(entry, best))
                best = entry;
        }
        return Optional.ofNullable(best);
    }

    private static boolean isBetterExpense(ExpenseEntry candidate, ExpenseEntry current) {
        int candidateRank = expenseRank(candidate.type());
        int currentRank = expenseRank(current.type());
        if (candidateRank != currentRank)
            return candidateRank < currentRank;
        return candidate.gameTime() >= current.gameTime();
    }

    private static int expenseRank(ExpenseType type) {
        return switch (type) {
            case SHOP -> 0;
            case VENDING -> 1;
            case SKILL -> 2;
            case STOLEN -> 3;
            case PASSBOOK -> 4;
            default -> 5;
        };
    }

    // ==================== 清理 ====================

    /** 清空单个玩家的流水 */
    public static void reset(UUID playerId) {
        if (playerId == null)
            return;
        INCOME_LOG.remove(playerId);
        EXPENSE_LOG.remove(playerId);
    }

    /** 清空全部流水（开局 / 结束时调用） */
    public static void resetAll() {
        INCOME_LOG.clear();
        EXPENSE_LOG.clear();
    }
}
