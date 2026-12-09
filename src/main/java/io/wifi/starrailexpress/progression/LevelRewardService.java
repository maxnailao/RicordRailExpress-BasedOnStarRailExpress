package io.wifi.starrailexpress.progression;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.backpack.BackpackManager;
import io.wifi.starrailexpress.progression.ProgressionState.FactionCardType;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * 等级奖励发放。
 *
 * <h2>奖励表</h2>
 * <ul>
 *   <li>1 级：每种阵营卡各 1 张；</li>
 *   <li>2、6 级：平民卡 ×1；</li>
 *   <li>3、8 级：警长卡 ×1 —— 本分支没有“警长卡”类型，暂不发放（按“先不发警长卡”处理）；</li>
 *   <li>4 级：杀手卡 ×1；</li>
 *   <li>5、7、9 级：无；</li>
 *   <li>10 级：每种阵营卡各 1 张；</li>
 *   <li>10 级以上：无。</li>
 * </ul>
 *
 * <h2>资格</h2>
 * 只有「首次登录时间 &gt;= 2026-12-01 00:00（服务器本地时区）」的玩家可以领取。
 * 首次登录时间记录在背包数据里：新玩家取首次进服时间，老玩家回填 MySQL 中最早一条数据记录的
 * {@code created_at}。
 *
 * <h2>补发</h2>
 * 每次评估都会从 1 级补到 {@code min(当前等级, 10)}，已领过的等级用位图跳过，
 * 因此已经升到 10 级以上的玩家登录时会一次性拿到全部奖励。
 */
public final class LevelRewardService {

    /** 资格线：2026-12-01 00:00（服务器本地时区，含当天）。 */
    public static final long ELIGIBLE_SINCE_MS = LocalDate.of(2026, 12, 1)
            .atStartOfDay(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli();

    private static final int MAX_REWARD_LEVEL = 10;

    private LevelRewardService() {
    }

    /**
     * 发放该玩家当前等级下所有尚未领取的等级奖励。
     *
     * <p>需要通行证与背包两侧数据都加载完成；不满足资格时什么也不做。
     * 可重复调用（幂等）。
     */
    public static void grantPending(ServerPlayer player) {
        if (player == null) {
            return;
        }
        // 等级系统关闭时不发等级奖励（否则默认配置下所有符合资格的玩家会白拿 1 级奖励）
        if (!SREConfig.instance().enableProgressionSystem) {
            return;
        }
        if (!BackpackManager.isLoaded(player.getUUID()) || !ProgressionDataManager.isLoaded(player.getUUID())) {
            return;
        }
        long firstJoinAt = BackpackManager.getFirstJoinAt(player);
        if (firstJoinAt <= 0L || firstJoinAt < ELIGIBLE_SINCE_MS) {
            return;
        }
        int level = ProgressionDataManager.get(player).level;
        int maxLevel = Math.min(level, MAX_REWARD_LEVEL);
        Map<FactionCardType, Integer> granted = new EnumMap<>(FactionCardType.class);
        List<Integer> claimedLevels = new ArrayList<>();
        for (int targetLevel = 1; targetLevel <= maxLevel; targetLevel++) {
            if (BackpackManager.hasLevelReward(player, targetLevel)) {
                continue;
            }
            Map<FactionCardType, Integer> need = rewardsFor(targetLevel);
            // 仓库已满时整级跳过、不标记，等腾出空间后下次再补发，避免只发一半
            if (!hasRoomFor(player, need)) {
                continue;
            }
            for (Map.Entry<FactionCardType, Integer> entry : need.entrySet()) {
                granted.merge(entry.getKey(), entry.getValue(), Integer::sum);
            }
            claimedLevels.add(targetLevel);
        }
        // 批量写入：一次落库/同步，避免 1~10 级补发时连发几十个进度包
        if (!granted.isEmpty()) {
            BackpackManager.addCardsBulk(player, granted);
        }
        if (!claimedLevels.isEmpty()) {
            BackpackManager.markLevelRewards(player, claimedLevels);
        }
        if (!granted.isEmpty()) {
            notifyGranted(player, granted);
        }
    }

    /** 某等级对应的奖励；空 Map 表示该等级无奖励。 */
    private static Map<FactionCardType, Integer> rewardsFor(int level) {
        return switch (level) {
            case 1, 10 -> allFactionCards();
            case 2, 6 -> single(FactionCardType.CIVILIAN);
            case 4 -> single(FactionCardType.KILLER);
            // 3、8 级原本是警长卡：当前分支没有该卡类型，暂时空过；5、7、9 级无奖励
            default -> Map.of();
        };
    }

    private static Map<FactionCardType, Integer> allFactionCards() {
        Map<FactionCardType, Integer> map = new EnumMap<>(FactionCardType.class);
        for (FactionCardType type : FactionCardType.values()) {
            if (type != FactionCardType.NONE) {
                map.put(type, 1);
            }
        }
        return map;
    }

    private static Map<FactionCardType, Integer> single(FactionCardType type) {
        Map<FactionCardType, Integer> map = new EnumMap<>(FactionCardType.class);
        map.put(type, 1);
        return map;
    }

    private static boolean hasRoomFor(ServerPlayer player, Map<FactionCardType, Integer> need) {
        int cap = BackpackManager.getMaxCardsPerType();
        if (cap <= 0) {
            return true;
        }
        for (Map.Entry<FactionCardType, Integer> entry : need.entrySet()) {
            int have = BackpackManager.getCardCount(player, entry.getKey());
            if (have + entry.getValue() > cap) {
                return false;
            }
        }
        return true;
    }

    private static void notifyGranted(ServerPlayer player, Map<FactionCardType, Integer> granted) {
        StringBuilder cards = new StringBuilder();
        for (Map.Entry<FactionCardType, Integer> entry : granted.entrySet()) {
            if (cards.length() > 0) {
                cards.append("、");
            }
            cards.append(Component.translatable(entry.getKey().displayName).getString())
                    .append("×")
                    .append(entry.getValue());
        }
        String summary = cards.toString();
        player.sendSystemMessage(Component.translatable(
                "message.sre.progression.level_rewards_granted", summary));
        SRE.LOGGER.info("[LevelReward] 已向 {} 发放等级奖励：{}", player.getGameProfile().getName(), summary);
    }
}
